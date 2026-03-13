package com.lucasvanhoever.weather.data.model

/** Everything returned from a single weather fetch for one location. */
data class WeatherData(
    val current: CurrentConditions,
    val hourlyForecast: List<HourlyForecast>,
    val dailyForecast: List<DailyForecast>,
    val yesterday: DailyForecast?,
    /** Which forecast model produced this data */
    val model: ForecastModel = ForecastModel.BEST_MATCH,
    /** Per-day confidence scores from multi-model comparison (null if not yet calculated) */
    val dailyConfidence: List<DayConfidence>? = null,
    /** Per-hour per-variable confidence from multi-model comparison */
    val hourlyConfidence: List<HourlyConfidence>? = null,
    /** Raw per-model hourly data for debug inspection (model → hourly list) */
    val modelHourlyData: Map<ForecastModel, List<HourlyForecast>>? = null,
)

/**
 * Confidence score for a single forecast day, derived from multi-model agreement.
 * When GFS, ECMWF, and ICON all agree, confidence is high.
 */
data class DayConfidence(
    val date: String,
    /** 0–100 overall confidence percentage */
    val confidence: Int,
    /** How far apart the models are on high temp (in °F), after outlier removal */
    val highTempSpread: Double,
    /** How far apart the models are on low temp (in °F), after outlier removal */
    val lowTempSpread: Double,
    /** How far apart the models are on precip probability (percentage points), after outlier removal */
    val precipSpread: Int,
    /** Models flagged as outliers for high temp */
    val highTempOutliers: Set<ForecastModel> = emptySet(),
    /** Models flagged as outliers for low temp */
    val lowTempOutliers: Set<ForecastModel> = emptySet(),
    /** Models flagged as outliers for precip probability */
    val precipOutliers: Set<ForecastModel> = emptySet(),
)

/**
 * Current weather conditions. Fields that aren't available from
 * certain model endpoints are null (e.g., ECMWF has no "current" block,
 * so humidity/pressure/etc. are synthesized as null).
 */
data class CurrentConditions(
    val temperature: Double,
    val feelsLike: Double,
    val humidity: Int? = null,
    val windSpeed: Double,
    val windGusts: Double? = null,
    val windDirection: String,
    val condition: String,
    val weatherCode: Int,
    val precipitation: Double,
    val pressure: Double? = null,
    val cloudCover: Int? = null,
    val visibility: Double? = null,
    val uvIndex: Double? = null,
    val dewPoint: Double? = null,
)

/**
 * Hourly forecast for a single hour. Nullable fields indicate the model
 * doesn't provide that variable (e.g., MET Norway has no precip probability).
 */
data class HourlyForecast(
    val date: String,
    val time: String,
    val temperature: Double,
    val feelsLike: Double? = null,
    val precipitationProbability: Int? = null,
    val precipitation: Double? = null,
    val condition: String,
    val weatherCode: Int,
    val windSpeed: Double,
    val windGusts: Double? = null,
    val windDirection: String,
)

/**
 * Per-variable confidence for a single hour, derived from multi-model agreement.
 * Each variable gets its own 0–100 score based on how closely the models agree.
 * A value of -1 means too few models reported that variable to calculate confidence.
 */
data class HourlyConfidence(
    val date: String,
    val time: String,
    val temperatureConfidence: Int,
    val temperatureSpread: Double,
    val windSpeedConfidence: Int,
    val windSpeedSpread: Double,
    val windGustsConfidence: Int,
    val windGustsSpread: Double,
    val precipConfidence: Int,
    val precipSpread: Int,
    /** Models flagged as outliers per variable (for debug display) */
    val temperatureOutliers: Set<ForecastModel> = emptySet(),
    val windSpeedOutliers: Set<ForecastModel> = emptySet(),
    val windGustsOutliers: Set<ForecastModel> = emptySet(),
    val precipOutliers: Set<ForecastModel> = emptySet(),
)

data class DailyForecast(
    val date: String,
    val highTemp: Double,
    val lowTemp: Double,
    val feelsLikeHigh: Double? = null,
    val feelsLikeLow: Double? = null,
    val condition: String,
    val weatherCode: Int,
    val precipitationSum: Double? = null,
    val precipitationProbability: Int? = null,
    val windSpeedMax: Double,
    val windGustsMax: Double? = null,
    val windDirection: String,
    val uvIndexMax: Double? = null,
    val sunrise: String,
    val sunset: String,
)
