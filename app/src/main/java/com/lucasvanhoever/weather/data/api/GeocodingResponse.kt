package com.lucasvanhoever.weather.data.api

data class GeocodingResponse(
    val results: List<GeocodingResultDto>?,
)

data class GeocodingResultDto(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val elevation: Double?,
    val timezone: String?,
    val population: Int?,
    val country: String?,
    val admin1: String?,
    val admin2: String?,
    val postcodes: List<String>?,
)
