package com.lucasvanhoever.weather.data.api

import retrofit2.http.GET
import retrofit2.http.Query

interface GeocodingService {

    @GET("v1/search")
    suspend fun searchLocations(
        @Query("name") query: String,
        @Query("count") count: Int = 5,
        @Query("language") language: String = "en",
    ): GeocodingResponse
}
