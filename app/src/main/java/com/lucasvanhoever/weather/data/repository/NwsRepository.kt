package com.lucasvanhoever.weather.data.repository

import com.lucasvanhoever.weather.data.api.NwsService
import com.lucasvanhoever.weather.data.model.NwsAlert
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class NwsRepository {

    private val service: NwsService = Retrofit.Builder()
        .baseUrl("https://api.weather.gov/")
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(NwsService::class.java)

    /**
     * Fetches active NWS alerts for a lat/lon point.
     * Returns an empty list if the API fails or the location
     * is outside NWS coverage (non-US locations).
     */
    suspend fun getAlerts(latitude: Double, longitude: Double): List<NwsAlert> {
        return try {
            val point = "$latitude,$longitude"
            val response = service.getActiveAlerts(point)
            response.features.mapNotNull { feature ->
                val props = feature.properties
                val event = props.event ?: return@mapNotNull null
                NwsAlert(
                    event = event,
                    headline = props.headline ?: event,
                    description = props.description ?: "",
                    urgency = props.urgency ?: "Unknown",
                    severity = props.severity ?: "Unknown",
                    certainty = props.certainty ?: "Unknown",
                )
            }
        } catch (_: Exception) {
            // NWS only covers US territories — non-US locations will 404
            emptyList()
        }
    }
}
