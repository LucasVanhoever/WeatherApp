package com.lucasvanhoever.weather.data.api

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface OpenMeteoService {

    /**
     * Fetches forecast data from any Open-Meteo model endpoint.
     * The [endpoint] parameter selects the model:
     *   "forecast" → best-match blend (default)
     *   "gfs"      → NOAA GFS
     *   "ecmwf"    → European ECMWF
     *   "dwd-icon" → German ICON
     *   etc.
     * All endpoints use the same query params and response format.
     */
    @GET("v1/{endpoint}")
    suspend fun getForecast(
        @Path("endpoint", encoded = true) endpoint: String = "forecast",
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,surface_pressure,cloud_cover,visibility,uv_index,dew_point_2m",
        @Query("hourly") hourly: String = "temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m",
        @Query("daily") daily: String = "temperature_2m_max,temperature_2m_min,apparent_temperature_max,apparent_temperature_min,precipitation_sum,precipitation_probability_max,weather_code,sunrise,sunset,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,uv_index_max",
        @Query("temperature_unit") temperatureUnit: String = "fahrenheit",
        @Query("wind_speed_unit") windSpeedUnit: String = "mph",
        @Query("precipitation_unit") precipitationUnit: String = "inch",
        @Query("timezone") timezone: String = "auto",
        @Query("past_days") pastDays: Int = 1,
        @Query("forecast_days") forecastDays: Int = 10,
        @Query("forecast_hours") forecastHours: Int = 240,
    ): OpenMeteoResponse

    /**
     * Fetches daily + hourly data from confidence models for multi-model comparison.
     * Includes hourly temp, wind, gusts, and precip probability for per-variable confidence.
     */
    @GET("v1/{endpoint}")
    suspend fun getConfidenceData(
        @Path("endpoint", encoded = true) endpoint: String,
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = "temperature_2m,wind_speed_10m,wind_gusts_10m,precipitation_probability",
        @Query("daily") daily: String = "temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code",
        @Query("temperature_unit") temperatureUnit: String = "fahrenheit",
        @Query("wind_speed_unit") windSpeedUnit: String = "mph",
        @Query("precipitation_unit") precipitationUnit: String = "inch",
        @Query("timezone") timezone: String = "auto",
        @Query("forecast_days") forecastDays: Int = 10,
    ): OpenMeteoResponse
}
