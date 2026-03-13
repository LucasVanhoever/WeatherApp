package com.lucasvanhoever.weather.data.api

import com.google.gson.annotations.SerializedName

/**
 * DTOs matching the Open-Meteo /v1/forecast JSON response.
 * Field names use @SerializedName to map from the API's snake_case.
 *
 * Many fields are nullable because not all model endpoints return all data.
 * For example, ECMWF doesn't support "current", and some models don't return
 * precipitation_probability. Gson will set missing fields to null.
 */

data class OpenMeteoResponse(
    val latitude: Double,
    val longitude: Double,
    val timezone: String? = null,
    val elevation: Double? = null,
    val current: CurrentWeatherDto?,
    val hourly: HourlyWeatherDto?,
    val daily: DailyWeatherDto?,
)

data class CurrentWeatherDto(
    val time: String,
    @SerializedName("temperature_2m") val temperature: Double,
    @SerializedName("relative_humidity_2m") val humidity: Int? = null,
    @SerializedName("apparent_temperature") val feelsLike: Double? = null,
    val precipitation: Double? = null,
    @SerializedName("weather_code") val weatherCode: Int? = null,
    @SerializedName("wind_speed_10m") val windSpeed: Double? = null,
    @SerializedName("wind_direction_10m") val windDirection: Int? = null,
    @SerializedName("wind_gusts_10m") val windGusts: Double? = null,
    @SerializedName("surface_pressure") val pressure: Double? = null,
    @SerializedName("cloud_cover") val cloudCover: Int? = null,
    val visibility: Double? = null,
    @SerializedName("uv_index") val uvIndex: Double? = null,
    @SerializedName("dew_point_2m") val dewPoint: Double? = null,
)

data class HourlyWeatherDto(
    val time: List<String>,
    @SerializedName("temperature_2m") val temperature: List<Double?>,
    @SerializedName("apparent_temperature") val feelsLike: List<Double?>? = null,
    @SerializedName("precipitation_probability") val precipitationProbability: List<Int?>? = null,
    val precipitation: List<Double?>? = null,
    @SerializedName("weather_code") val weatherCode: List<Int?>? = null,
    @SerializedName("wind_speed_10m") val windSpeed: List<Double?>? = null,
    @SerializedName("wind_direction_10m") val windDirection: List<Int?>? = null,
    @SerializedName("wind_gusts_10m") val windGusts: List<Double?>? = null,
)

data class DailyWeatherDto(
    val time: List<String>,
    @SerializedName("temperature_2m_max") val temperatureMax: List<Double?>,
    @SerializedName("temperature_2m_min") val temperatureMin: List<Double?>,
    @SerializedName("apparent_temperature_max") val feelsLikeMax: List<Double?>? = null,
    @SerializedName("apparent_temperature_min") val feelsLikeMin: List<Double?>? = null,
    @SerializedName("precipitation_sum") val precipitationSum: List<Double?>? = null,
    @SerializedName("precipitation_probability_max") val precipitationProbabilityMax: List<Int?>? = null,
    @SerializedName("weather_code") val weatherCode: List<Int?>? = null,
    val sunrise: List<String?>? = null,
    val sunset: List<String?>? = null,
    @SerializedName("wind_speed_10m_max") val windSpeedMax: List<Double?>? = null,
    @SerializedName("wind_gusts_10m_max") val windGustsMax: List<Double?>? = null,
    @SerializedName("wind_direction_10m_dominant") val windDirectionDominant: List<Int?>? = null,
    @SerializedName("uv_index_max") val uvIndexMax: List<Double?>? = null,
)
