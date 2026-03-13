package com.lucasvanhoever.weather.data.repository

import com.lucasvanhoever.weather.data.api.CurrentWeatherDto
import com.lucasvanhoever.weather.data.api.DailyWeatherDto
import com.lucasvanhoever.weather.data.api.HourlyWeatherDto
import com.lucasvanhoever.weather.data.api.OpenMeteoResponse
import com.lucasvanhoever.weather.data.api.OpenMeteoService
import com.lucasvanhoever.weather.data.model.CurrentConditions
import com.lucasvanhoever.weather.data.model.DailyForecast
import com.lucasvanhoever.weather.data.model.DayConfidence
import com.lucasvanhoever.weather.data.model.ForecastModel
import com.lucasvanhoever.weather.data.model.HourlyConfidence
import com.lucasvanhoever.weather.data.model.HourlyForecast
import com.lucasvanhoever.weather.data.model.WeatherData
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class WeatherRepository {

    private val service: OpenMeteoService = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(OpenMeteoService::class.java)

    /**
     * Fetches weather from the selected model only — no confidence data.
     * Returns immediately so the UI can show results while confidence
     * models load in the background.
     *
     * For Model Average, this still fetches all models (inherent to the mode)
     * but returns as soon as the average is computed with confidence included.
     */
    suspend fun getPrimaryWeather(
        latitude: Double,
        longitude: Double,
        model: ForecastModel = ForecastModel.BEST_MATCH,
    ): WeatherData {
        // Model Average needs all models — confidence comes for free
        if (model == ForecastModel.MODEL_AVERAGE) {
            return getModelAverage(latitude, longitude)
        }

        val response = fetchForModel(model, latitude, longitude)
        return mapToWeatherData(response, model)
    }

    /**
     * Enriches already-fetched primary weather data with confidence scores
     * by querying additional models. Called after the UI is already showing
     * the primary data.
     *
     * For Model Average, returns the data as-is (confidence was already included).
     */
    suspend fun enrichWithConfidence(
        primaryWeather: WeatherData,
        latitude: Double,
        longitude: Double,
    ): WeatherData = coroutineScope {
        val model = primaryWeather.model

        // Model Average already has confidence baked in
        if (model == ForecastModel.MODEL_AVERAGE) return@coroutineScope primaryWeather

        // Re-fetch primary response for confidence comparison
        val primaryDeferred = async {
            model to fetchForModel(model, latitude, longitude)
        }

        // Query confidence models (skip any that match the primary)
        val confidenceModels = ForecastModel.CONFIDENCE_MODELS.filter { it != model }
        val confidenceDeferreds = confidenceModels.map { confidenceModel ->
            async {
                try {
                    confidenceModel to service.getConfidenceData(
                        endpoint = confidenceModel.endpoint,
                        latitude = latitude,
                        longitude = longitude,
                    )
                } catch (_: Exception) {
                    null
                }
            }
        }

        val allResponses = mutableListOf(primaryDeferred.await())
        confidenceDeferreds.awaitAll().filterNotNull().forEach { allResponses.add(it) }

        // Need at least 2 models to calculate meaningful confidence
        if (allResponses.size >= 2) {
            val modelHourlyPairs = allResponses.mapNotNull { (m, resp) ->
                resp.hourly?.let { m to mapHourlyForecast(it) }
            }
            val modelDailyPairs = allResponses.mapNotNull { (m, resp) ->
                resp.daily?.let { dto ->
                    m to dto.time.indices.map { i -> mapDailyAtIndex(dto, i) }
                }
            }

            primaryWeather.copy(
                dailyConfidence = computeDailyConfidence(modelDailyPairs),
                hourlyConfidence = computeHourlyConfidence(modelHourlyPairs),
                modelHourlyData = modelHourlyPairs.toMap(),
            )
        } else {
            primaryWeather
        }
    }

    /**
     * Fetches from a model endpoint, adapting request params to what the model supports.
     * Some models (ECMWF) don't support "current" data, and MET Norway doesn't
     * support certain query params — we handle that here.
     */
    private suspend fun fetchForModel(
        model: ForecastModel,
        latitude: Double,
        longitude: Double,
    ): OpenMeteoResponse {
        return when {
            // MET Norway doesn't support past_days, many hourly/daily params,
            // or precipitation_probability. Use a minimal query.
            model == ForecastModel.MET_NORWAY -> {
                service.getForecast(
                    endpoint = model.endpoint,
                    latitude = latitude,
                    longitude = longitude,
                    current = "temperature_2m,weather_code,wind_speed_10m,wind_direction_10m",
                    hourly = "temperature_2m,weather_code,wind_speed_10m,wind_direction_10m",
                    daily = "temperature_2m_max,temperature_2m_min,weather_code",
                    pastDays = 0,
                    forecastDays = 10,
                )
            }
            // ECMWF doesn't support "current" — request without it, we'll synthesize from hourly
            !model.supportsCurrent -> {
                service.getForecast(
                    endpoint = model.endpoint,
                    latitude = latitude,
                    longitude = longitude,
                    current = "",  // empty string = don't request current
                    pastDays = if (model.supportsPastDays) 1 else 0,
                )
            }
            // Models that don't support past_days
            !model.supportsPastDays -> {
                service.getForecast(
                    endpoint = model.endpoint,
                    latitude = latitude,
                    longitude = longitude,
                    pastDays = 0,
                )
            }
            // Standard models — use all defaults
            else -> {
                service.getForecast(
                    endpoint = model.endpoint,
                    latitude = latitude,
                    longitude = longitude,
                )
            }
        }
    }

    // region Outlier detection

    /**
     * Detects outlier values using Median Absolute Deviation (MAD).
     *
     * Why MAD instead of plain stddev? With only 3–6 models, a single outlier
     * inflates the standard deviation so much it hides itself. MAD uses the
     * median as the center and median of deviations as the spread, so one
     * rogue model can't drag the stats to cover itself up.
     *
     * The scaled MAD (MAD × 1.4826) estimates what the standard deviation
     * *would be* if the data were normally distributed, so the zThreshold
     * works like standard deviations — 2.0 means "2 sigma away."
     *
     * @param values Raw values from each model
     * @param absoluteMinDeviation A value must be at least this far from the
     *   median to be flagged — prevents flagging a model that's only 2°F off
     *   just because the other models happen to agree exactly.
     * @param zThreshold How many scaled-MAD units away to consider an outlier.
     * @return Indices into [values] that are outliers (max 2).
     */
    private fun detectOutliers(
        values: List<Double>,
        absoluteMinDeviation: Double,
        zThreshold: Double = 2.0,
    ): Set<Int> {
        if (values.size < 3) return emptySet()

        val sorted = values.sorted()
        val median = if (sorted.size % 2 == 0) {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        } else {
            sorted[sorted.size / 2].toDouble()
        }

        val deviations = values.map { abs(it - median) }

        val sortedDeviations = deviations.sorted()
        val mad = if (sortedDeviations.size % 2 == 0) {
            (sortedDeviations[sortedDeviations.size / 2 - 1] + sortedDeviations[sortedDeviations.size / 2]) / 2.0
        } else {
            sortedDeviations[sortedDeviations.size / 2]
        }

        // Scale MAD to estimate stddev (for normal distributions, stddev ≈ MAD × 1.4826)
        val scaledMad = mad * 1.4826

        return values.indices
            .filter { i ->
                val dev = deviations[i]
                // Must exceed absolute minimum deviation
                dev >= absoluteMinDeviation &&
                    // Must exceed z-score threshold (if MAD ≈ 0, all others agree perfectly,
                    // so any value past the absolute minimum is an outlier)
                    (scaledMad < 0.001 || dev / scaledMad >= zThreshold)
            }
            .sortedByDescending { deviations[it] }
            .take(2)  // never throw out more than 2 models
            .toSet()
    }

    // endregion Outlier detection

    // region Confidence calculation (shared by both API and model-average paths)

    /**
     * Computes daily confidence from multiple models' daily forecasts.
     * Matches by DATE string so models with different past_days settings align correctly.
     * Applies per-variable outlier detection before computing spread and confidence.
     */
    private fun computeDailyConfidence(
        modelDaily: List<Pair<ForecastModel, List<DailyForecast>>>,
    ): List<DayConfidence> {
        if (modelDaily.size < 2) return emptyList()

        // Group forecasts by date across all models, preserving model identity
        val byDate = mutableMapOf<String, MutableList<Pair<ForecastModel, DailyForecast>>>()
        for ((model, dailyList) in modelDaily) {
            for (day in dailyList) {
                byDate.getOrPut(day.date) { mutableListOf() }.add(model to day)
            }
        }

        // Use the first model's date ordering as reference
        val referenceDates = modelDaily.first().second.map { it.date }

        return referenceDates.mapNotNull { date ->
            val entries = byDate[date] ?: return@mapNotNull null
            if (entries.size < 2) return@mapNotNull null

            val models = entries.map { it.first }
            val forecasts = entries.map { it.second }

            // Detect outliers per variable
            val highOutlierIdx = detectOutliers(
                forecasts.map { it.highTemp },
                absoluteMinDeviation = 5.0,
            )
            val lowOutlierIdx = detectOutliers(
                forecasts.map { it.lowTemp },
                absoluteMinDeviation = 5.0,
            )
            val precipWithIndex = forecasts.withIndex().filter { it.value.precipitationProbability != null }
            val precipOutlierIdx = if (precipWithIndex.size >= 3) {
                val rawOutliers = detectOutliers(
                    precipWithIndex.map { it.value.precipitationProbability!!.toDouble() },
                    absoluteMinDeviation = 15.0,
                )
                // Map back to original indices
                rawOutliers.map { precipWithIndex[it].index }.toSet()
            } else {
                emptySet()
            }

            // Map outlier indices to model names
            val highTempOutliers = highOutlierIdx.map { models[it] }.toSet()
            val lowTempOutliers = lowOutlierIdx.map { models[it] }.toSet()
            val precipOutliers = precipOutlierIdx.map { models[it] }.toSet()

            // Compute spread using only non-outlier values
            val cleanHighs = forecasts.filterIndexed { i, _ -> i !in highOutlierIdx }.map { it.highTemp }
            val cleanLows = forecasts.filterIndexed { i, _ -> i !in lowOutlierIdx }.map { it.lowTemp }
            val cleanPrecips = forecasts.filterIndexed { i, _ -> i !in precipOutlierIdx }
                .mapNotNull { it.precipitationProbability }

            val highSpread = if (cleanHighs.size >= 2) cleanHighs.max() - cleanHighs.min() else 0.0
            val lowSpread = if (cleanLows.size >= 2) cleanLows.max() - cleanLows.min() else 0.0
            val precipSpread = if (cleanPrecips.size >= 2) cleanPrecips.max() - cleanPrecips.min() else 0

            val tempPenalty = ((highSpread + lowSpread) / 2.0) * 5.0
            val precipPenalty = precipSpread * 0.5
            val confidence = max(0.0, min(100.0, 100.0 - tempPenalty - precipPenalty))

            DayConfidence(
                date = date,
                confidence = confidence.roundToInt(),
                highTempSpread = highSpread,
                lowTempSpread = lowSpread,
                precipSpread = precipSpread,
                highTempOutliers = highTempOutliers,
                lowTempOutliers = lowTempOutliers,
                precipOutliers = precipOutliers,
            )
        }
    }

    /**
     * Computes per-variable hourly confidence from multiple models' hourly forecasts.
     * Matches by date+time string so models with different past_days settings align correctly.
     * Applies per-variable outlier detection before computing spread and confidence.
     * Returns -1 for any variable where fewer than 2 models reported non-null data.
     *
     * Confidence scaling per variable (after outlier removal):
     *   Temperature: ±5°F spread = 50% confidence, ±10°F = 0%
     *   Wind/Gusts:  ±10 mph spread = 50%, ±20 mph = 0%
     *   Precip prob: ±25 pp spread = 50%, ±50 pp = 0%
     */
    private fun computeHourlyConfidence(
        modelHourly: List<Pair<ForecastModel, List<HourlyForecast>>>,
    ): List<HourlyConfidence> {
        if (modelHourly.size < 2) return emptyList()

        // Group forecasts by date+time across all models, preserving model identity
        val byTimeKey = mutableMapOf<String, MutableList<Pair<ForecastModel, HourlyForecast>>>()
        for ((model, hourlyList) in modelHourly) {
            for (hour in hourlyList) {
                val key = "${hour.date}T${hour.time}"
                byTimeKey.getOrPut(key) { mutableListOf() }.add(model to hour)
            }
        }

        // Use the first model's time ordering as reference
        val referenceKeys = modelHourly.first().second.map { "${it.date}T${it.time}" }

        return referenceKeys.mapNotNull { key ->
            val entries = byTimeKey[key] ?: return@mapNotNull null
            if (entries.size < 2) return@mapNotNull null

            val models = entries.map { it.first }
            val forecasts = entries.map { it.second }

            // Detect outliers per variable
            val tempOutlierIdx = detectOutliers(
                forecasts.map { it.temperature },
                absoluteMinDeviation = 5.0,
            )
            val windOutlierIdx = detectOutliers(
                forecasts.map { it.windSpeed },
                absoluteMinDeviation = 7.0,
            )

            // Gusts and precip are nullable — only detect outliers if enough models report them
            val gustEntries = forecasts.withIndex().filter { it.value.windGusts != null }
            val gustOutlierIdx = if (gustEntries.size >= 3) {
                val gustOutliers = detectOutliers(
                    gustEntries.map { it.value.windGusts!! },
                    absoluteMinDeviation = 10.0,
                )
                // Map back to original indices
                gustOutliers.map { gustEntries[it].index }.toSet()
            } else {
                emptySet()
            }

            val precipEntries = forecasts.withIndex().filter { it.value.precipitationProbability != null }
            val precipOutlierIdx = if (precipEntries.size >= 3) {
                val precipOutliers = detectOutliers(
                    precipEntries.map { it.value.precipitationProbability!!.toDouble() },
                    absoluteMinDeviation = 15.0,
                )
                precipOutliers.map { precipEntries[it].index }.toSet()
            } else {
                emptySet()
            }

            // Map outlier indices to ForecastModel sets
            val tempOutliers = tempOutlierIdx.map { models[it] }.toSet()
            val windOutliers = windOutlierIdx.map { models[it] }.toSet()
            val gustOutliers = gustOutlierIdx.map { models[it] }.toSet()
            val precipOutliers = precipOutlierIdx.map { models[it] }.toSet()

            // Compute spread/confidence using only non-outlier values
            val cleanTemps = forecasts.filterIndexed { i, _ -> i !in tempOutlierIdx }.map { it.temperature }
            val cleanWinds = forecasts.filterIndexed { i, _ -> i !in windOutlierIdx }.map { it.windSpeed }

            val tempSpread = if (cleanTemps.size >= 2) cleanTemps.max() - cleanTemps.min() else 0.0
            val windSpread = if (cleanWinds.size >= 2) cleanWinds.max() - cleanWinds.min() else 0.0

            val tempConf = max(0.0, min(100.0, 100.0 - tempSpread * 10.0)).roundToInt()
            val windConf = max(0.0, min(100.0, 100.0 - windSpread * 5.0)).roundToInt()

            val gustConf: Int
            val gustSpread: Double
            val cleanGusts = forecasts.filterIndexed { i, _ -> i !in gustOutlierIdx }.mapNotNull { it.windGusts }
            if (cleanGusts.size >= 2) {
                gustSpread = cleanGusts.max() - cleanGusts.min()
                gustConf = max(0.0, min(100.0, 100.0 - gustSpread * 5.0)).roundToInt()
            } else {
                gustSpread = 0.0
                gustConf = -1
            }

            val precipConf: Int
            val precipSpreadVal: Int
            val cleanPrecips = forecasts.filterIndexed { i, _ -> i !in precipOutlierIdx }
                .mapNotNull { it.precipitationProbability }
            if (cleanPrecips.size >= 2) {
                precipSpreadVal = cleanPrecips.max() - cleanPrecips.min()
                precipConf = max(0.0, min(100.0, 100.0 - precipSpreadVal * 2.0)).roundToInt()
            } else {
                precipSpreadVal = 0
                precipConf = -1
            }

            val first = forecasts.first()
            HourlyConfidence(
                date = first.date,
                time = first.time,
                temperatureConfidence = tempConf,
                temperatureSpread = tempSpread,
                windSpeedConfidence = windConf,
                windSpeedSpread = windSpread,
                windGustsConfidence = gustConf,
                windGustsSpread = gustSpread,
                precipConfidence = precipConf,
                precipSpread = precipSpreadVal,
                temperatureOutliers = tempOutliers,
                windSpeedOutliers = windOutliers,
                windGustsOutliers = gustOutliers,
                precipOutliers = precipOutliers,
            )
        }
    }

    // endregion Confidence calculation

    /**
     * Fetches all AVERAGE_MODELS in parallel, maps each to WeatherData,
     * then averages numeric fields and majority-votes categorical fields.
     */
    private suspend fun getModelAverage(
        latitude: Double,
        longitude: Double,
    ): WeatherData = coroutineScope {
        val deferreds = ForecastModel.AVERAGE_MODELS.map { model ->
            async {
                try {
                    val response = fetchForModel(model, latitude, longitude)
                    mapToWeatherData(response, model)
                } catch (_: Exception) {
                    null
                }
            }
        }

        val results = deferreds.awaitAll().filterNotNull()
        if (results.size < 2) {
            error("Model Average requires at least 2 models, only ${results.size} responded")
        }

        val averagedCurrent = averageCurrentConditions(results.map { it.current })
        val averagedHourly = averageHourlyForecasts(results.map { it.hourlyForecast })
        val averagedDaily = averageDailyForecasts(results.map { it.dailyForecast })
        val yesterday = results.firstNotNullOfOrNull { it.yesterday }

        WeatherData(
            current = averagedCurrent,
            hourlyForecast = averagedHourly,
            dailyForecast = averagedDaily,
            yesterday = yesterday,
            model = ForecastModel.MODEL_AVERAGE,
            dailyConfidence = computeDailyConfidence(results.map { it.model to it.dailyForecast }),
            hourlyConfidence = computeHourlyConfidence(results.map { it.model to it.hourlyForecast }),
            modelHourlyData = results.associate { it.model to it.hourlyForecast },
        )
    }

    // region Averaging helpers

    /**
     * Averages current conditions across models.
     * Only includes non-null values for each field — if a model doesn't
     * provide humidity, it's excluded from the humidity average rather than
     * contributing a 0 that would drag the average down.
     */
    private fun averageCurrentConditions(conditions: List<CurrentConditions>): CurrentConditions {
        val n = conditions.size
        return CurrentConditions(
            temperature = (conditions.sumOf { it.temperature } / n).roundTo(1),
            feelsLike = (conditions.sumOf { it.feelsLike } / n).roundTo(1),
            humidity = conditions.mapNotNull { it.humidity }.averageOrNull()?.roundToInt(),
            windSpeed = (conditions.sumOf { it.windSpeed } / n).roundTo(1),
            windGusts = conditions.mapNotNull { it.windGusts }.averageDoubleOrNull()?.roundTo(1),
            windDirection = majorityVote(conditions.map { it.windDirection }),
            condition = weatherCodeToDescription(majorityVoteInt(conditions.map { it.weatherCode })),
            weatherCode = majorityVoteInt(conditions.map { it.weatherCode }),
            precipitation = (conditions.sumOf { it.precipitation } / n).roundTo(2),
            pressure = conditions.mapNotNull { it.pressure }.averageDoubleOrNull()?.roundTo(1),
            cloudCover = conditions.mapNotNull { it.cloudCover }.averageOrNull()?.roundToInt(),
            visibility = conditions.mapNotNull { it.visibility }.averageDoubleOrNull()?.roundTo(0),
            uvIndex = conditions.mapNotNull { it.uvIndex }.averageDoubleOrNull()?.roundTo(1),
            dewPoint = conditions.mapNotNull { it.dewPoint }.averageDoubleOrNull()?.roundTo(1),
        )
    }

    /**
     * Averages hourly forecasts across models. Matches by date+time so models
     * with different past_days settings align correctly. Only includes non-null
     * values for optional fields (precip prob, gusts, etc.).
     */
    private fun averageHourlyForecasts(
        allForecasts: List<List<HourlyForecast>>,
    ): List<HourlyForecast> {
        if (allForecasts.isEmpty()) return emptyList()

        // Group by date+time across all models
        val byTimeKey = linkedMapOf<String, MutableList<HourlyForecast>>()
        for (modelForecasts in allForecasts) {
            for (hour in modelForecasts) {
                val key = "${hour.date}T${hour.time}"
                byTimeKey.getOrPut(key) { mutableListOf() }.add(hour)
            }
        }

        // Only include hours reported by at least 2 models
        return byTimeKey.values.filter { it.size >= 2 }.map { atTime ->
            val n = atTime.size
            HourlyForecast(
                date = atTime.first().date,
                time = atTime.first().time,
                temperature = (atTime.sumOf { it.temperature } / n).roundTo(1),
                feelsLike = atTime.mapNotNull { it.feelsLike }.averageDoubleOrNull()?.roundTo(1),
                precipitationProbability = atTime.mapNotNull { it.precipitationProbability }.averageOrNull()?.roundToInt(),
                precipitation = atTime.mapNotNull { it.precipitation }.averageDoubleOrNull()?.roundTo(2),
                condition = weatherCodeToDescription(majorityVoteInt(atTime.map { it.weatherCode })),
                weatherCode = majorityVoteInt(atTime.map { it.weatherCode }),
                windSpeed = (atTime.sumOf { it.windSpeed } / n).roundTo(1),
                windGusts = atTime.mapNotNull { it.windGusts }.averageDoubleOrNull()?.roundTo(1),
                windDirection = majorityVote(atTime.map { it.windDirection }),
            )
        }
    }

    /**
     * Averages daily forecasts across models. Matches by date string.
     */
    private fun averageDailyForecasts(
        allForecasts: List<List<DailyForecast>>,
    ): List<DailyForecast> {
        if (allForecasts.isEmpty()) return emptyList()

        // Group by date across all models
        val byDate = linkedMapOf<String, MutableList<DailyForecast>>()
        for (modelForecasts in allForecasts) {
            for (day in modelForecasts) {
                byDate.getOrPut(day.date) { mutableListOf() }.add(day)
            }
        }

        return byDate.values.filter { it.size >= 2 }.map { atDate ->
            val n = atDate.size
            DailyForecast(
                date = atDate.first().date,
                highTemp = (atDate.sumOf { it.highTemp } / n).roundTo(1),
                lowTemp = (atDate.sumOf { it.lowTemp } / n).roundTo(1),
                feelsLikeHigh = atDate.mapNotNull { it.feelsLikeHigh }.averageDoubleOrNull()?.roundTo(1),
                feelsLikeLow = atDate.mapNotNull { it.feelsLikeLow }.averageDoubleOrNull()?.roundTo(1),
                condition = weatherCodeToDescription(majorityVoteInt(atDate.map { it.weatherCode })),
                weatherCode = majorityVoteInt(atDate.map { it.weatherCode }),
                precipitationSum = atDate.mapNotNull { it.precipitationSum }.averageDoubleOrNull()?.roundTo(2),
                precipitationProbability = atDate.mapNotNull { it.precipitationProbability }.averageOrNull()?.roundToInt(),
                windSpeedMax = (atDate.sumOf { it.windSpeedMax } / n).roundTo(1),
                windGustsMax = atDate.mapNotNull { it.windGustsMax }.averageDoubleOrNull()?.roundTo(1),
                windDirection = majorityVote(atDate.map { it.windDirection }),
                uvIndexMax = atDate.mapNotNull { it.uvIndexMax }.averageDoubleOrNull()?.roundTo(1),
                sunrise = atDate.first().sunrise,
                sunset = atDate.first().sunset,
            )
        }
    }

    /** Most frequent value. Ties broken alphabetically (stable). */
    private fun majorityVote(values: List<String>): String =
        values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ""

    /** Most frequent int. Ties broken by higher value (more severe weather = conservative). */
    private fun majorityVoteInt(values: List<Int>): Int =
        values.groupingBy { it }.eachCount()
            .maxByOrNull { (code, count) -> count * 10000 + code }?.key ?: 0

    /** Average of a List<Int>, or null if empty. */
    private fun List<Int>.averageOrNull(): Double? =
        if (isEmpty()) null else average()

    /** Average of a List<Double>, or null if empty. */
    private fun List<Double>.averageDoubleOrNull(): Double? =
        if (isEmpty()) null else average()

    /** Round a Double to N decimal places. */
    private fun Double.roundTo(places: Int): Double {
        val factor = Math.pow(10.0, places.toDouble())
        return Math.round(this * factor) / factor
    }

    // endregion

    private fun mapToWeatherData(
        response: OpenMeteoResponse,
        model: ForecastModel,
    ): WeatherData {
        val dailyDto = response.daily
        val hourlyDto = response.hourly
        val currentDto = response.current

        // Build current conditions: use API current data if available,
        // otherwise synthesize from the first hourly data point.
        val current = if (currentDto != null) {
            mapCurrentConditions(currentDto)
        } else if (hourlyDto != null && hourlyDto.time.isNotEmpty()) {
            synthesizeCurrentFromHourly(hourlyDto)
        } else {
            error("API returned no current or hourly weather data")
        }

        // Daily forecast — some models don't support past_days,
        // so index 0 might be today (not yesterday)
        val yesterday: DailyForecast?
        val dailyForecast: List<DailyForecast>
        if (dailyDto != null && dailyDto.time.isNotEmpty()) {
            if (model.supportsPastDays && dailyDto.time.size > 1) {
                // index 0 = yesterday, 1+ = today/future
                yesterday = mapDailyAtIndex(dailyDto, 0)
                dailyForecast = (1 until dailyDto.time.size).map { i ->
                    mapDailyAtIndex(dailyDto, i)
                }
            } else {
                // No past days — all entries are today/future
                yesterday = null
                dailyForecast = dailyDto.time.indices.map { i ->
                    mapDailyAtIndex(dailyDto, i)
                }
            }
        } else {
            yesterday = null
            dailyForecast = emptyList()
        }

        val hourlyForecast = if (hourlyDto != null) {
            mapHourlyForecast(hourlyDto)
        } else {
            emptyList()
        }

        return WeatherData(
            current = current,
            hourlyForecast = hourlyForecast,
            dailyForecast = dailyForecast,
            yesterday = yesterday,
            model = model,
        )
    }

    /**
     * Maps current weather DTO. Passes through nulls for fields the API
     * didn't return — these stay null in the domain model rather than
     * becoming fake zeros.
     */
    private fun mapCurrentConditions(dto: CurrentWeatherDto): CurrentConditions {
        return CurrentConditions(
            temperature = dto.temperature,
            feelsLike = dto.feelsLike ?: dto.temperature,
            humidity = dto.humidity,
            windSpeed = dto.windSpeed ?: 0.0,
            windGusts = dto.windGusts,
            windDirection = degreesToCardinal(dto.windDirection ?: 0),
            condition = weatherCodeToDescription(dto.weatherCode ?: 0),
            weatherCode = dto.weatherCode ?: 0,
            precipitation = dto.precipitation ?: 0.0,
            pressure = dto.pressure,
            cloudCover = dto.cloudCover,
            visibility = dto.visibility,
            uvIndex = dto.uvIndex,
            dewPoint = dto.dewPoint,
        )
    }

    /**
     * When a model doesn't support "current" data (e.g., ECMWF),
     * we grab the first hourly data point as a reasonable stand-in.
     * Fields not available in hourly data are left null.
     */
    private fun synthesizeCurrentFromHourly(hourly: HourlyWeatherDto): CurrentConditions {
        val temp = hourly.temperature.getOrNull(0) ?: 0.0
        return CurrentConditions(
            temperature = temp,
            feelsLike = hourly.feelsLike?.getOrNull(0) ?: temp,
            humidity = null,   // not available in hourly
            windSpeed = hourly.windSpeed?.getOrNull(0) ?: 0.0,
            windGusts = hourly.windGusts?.getOrNull(0),
            windDirection = degreesToCardinal(hourly.windDirection?.getOrNull(0) ?: 0),
            condition = weatherCodeToDescription(hourly.weatherCode?.getOrNull(0) ?: 0),
            weatherCode = hourly.weatherCode?.getOrNull(0) ?: 0,
            precipitation = hourly.precipitation?.getOrNull(0) ?: 0.0,
            pressure = null,   // not available in hourly
            cloudCover = null, // not available in hourly
            visibility = null, // not available in hourly
            uvIndex = null,    // not available in hourly
            dewPoint = null,   // not available in hourly
        )
    }

    /**
     * Maps a single day from the daily DTO. Passes through nulls for
     * optional fields so they don't corrupt averages or show as fake zeros.
     */
    private fun mapDailyAtIndex(daily: DailyWeatherDto, index: Int): DailyForecast {
        val high = daily.temperatureMax.getOrNull(index) ?: 0.0
        val low = daily.temperatureMin.getOrNull(index) ?: 0.0
        return DailyForecast(
            date = daily.time[index],
            highTemp = high,
            lowTemp = low,
            feelsLikeHigh = daily.feelsLikeMax?.getOrNull(index),
            feelsLikeLow = daily.feelsLikeMin?.getOrNull(index),
            condition = weatherCodeToDescription(daily.weatherCode?.getOrNull(index) ?: 0),
            weatherCode = daily.weatherCode?.getOrNull(index) ?: 0,
            precipitationSum = daily.precipitationSum?.getOrNull(index),
            precipitationProbability = daily.precipitationProbabilityMax?.getOrNull(index),
            windSpeedMax = daily.windSpeedMax?.getOrNull(index) ?: 0.0,
            windGustsMax = daily.windGustsMax?.getOrNull(index),
            windDirection = degreesToCardinal(daily.windDirectionDominant?.getOrNull(index) ?: 0),
            uvIndexMax = daily.uvIndexMax?.getOrNull(index),
            sunrise = daily.sunrise?.getOrNull(index)?.substringAfter("T") ?: "",
            sunset = daily.sunset?.getOrNull(index)?.substringAfter("T") ?: "",
        )
    }

    /**
     * Maps hourly DTO to domain objects. Passes through nulls for optional
     * fields so they can be excluded from averaging and confidence calculations.
     */
    private fun mapHourlyForecast(hourly: HourlyWeatherDto): List<HourlyForecast> {
        return hourly.time.indices.map { i ->
            val temp = hourly.temperature.getOrNull(i) ?: 0.0
            HourlyForecast(
                date = hourly.time[i].substringBefore("T"),
                time = hourly.time[i].substringAfter("T"),
                temperature = temp,
                feelsLike = hourly.feelsLike?.getOrNull(i),
                precipitationProbability = hourly.precipitationProbability?.getOrNull(i),
                precipitation = hourly.precipitation?.getOrNull(i),
                condition = weatherCodeToDescription(hourly.weatherCode?.getOrNull(i) ?: 0),
                weatherCode = hourly.weatherCode?.getOrNull(i) ?: 0,
                windSpeed = hourly.windSpeed?.getOrNull(i) ?: 0.0,
                windGusts = hourly.windGusts?.getOrNull(i),
                windDirection = degreesToCardinal(hourly.windDirection?.getOrNull(i) ?: 0),
            )
        }
    }
}

/** Converts wind direction in degrees to a cardinal direction string. */
fun degreesToCardinal(degrees: Int): String {
    val directions = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    val index = ((degrees + 11.25) / 22.5).toInt() % 16
    return directions[index]
}

/**
 * Maps WMO weather codes to human-readable descriptions.
 * Full spec: https://www.nodc.noaa.gov/archive/arc0021/0002199/1.1/data/0-data/HTML/WMO-CODE/WMO4677.HTM
 */
fun weatherCodeToDescription(code: Int): String = when (code) {
    0 -> "Clear sky"
    1 -> "Mainly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45 -> "Fog"
    48 -> "Depositing rime fog"
    51 -> "Light drizzle"
    53 -> "Moderate drizzle"
    55 -> "Dense drizzle"
    56 -> "Light freezing drizzle"
    57 -> "Dense freezing drizzle"
    61 -> "Slight rain"
    63 -> "Moderate rain"
    65 -> "Heavy rain"
    66 -> "Light freezing rain"
    67 -> "Heavy freezing rain"
    71 -> "Slight snow"
    73 -> "Moderate snow"
    75 -> "Heavy snow"
    77 -> "Snow grains"
    80 -> "Slight rain showers"
    81 -> "Moderate rain showers"
    82 -> "Violent rain showers"
    85 -> "Slight snow showers"
    86 -> "Heavy snow showers"
    95 -> "Thunderstorm"
    96 -> "Thunderstorm with slight hail"
    99 -> "Thunderstorm with heavy hail"
    else -> "Unknown ($code)"
}
