package com.lucasvanhoever.weather.data.repository

import com.lucasvanhoever.weather.data.api.GeocodingService
import com.lucasvanhoever.weather.data.model.LocationResult
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class GeocodingRepository {

    private val service: GeocodingService = Retrofit.Builder()
        .baseUrl("https://geocoding-api.open-meteo.com/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GeocodingService::class.java)

    suspend fun search(query: String): List<LocationResult> {
        if (query.isBlank()) return emptyList()

        val response = service.searchLocations(query)
        val results = response.results ?: return emptyList()

        return results
            .map { dto ->
                LocationResult(
                    id = dto.id,
                    name = dto.name,
                    state = dto.admin1,
                    country = dto.country,
                    latitude = dto.latitude,
                    longitude = dto.longitude,
                    population = dto.population ?: 0,
                )
            }
            .sortedByDescending { it.population }
    }
}
