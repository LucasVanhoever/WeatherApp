package com.lucasvanhoever.weather.data.api

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query

/**
 * Retrofit interface for the NWS Alerts API.
 * Requires a User-Agent header (NWS policy — no API key needed).
 */
interface NwsService {

    @Headers("User-Agent: WeatherApp/1.0 (lucasvanhoever@gmail.com)")
    @GET("alerts/active")
    suspend fun getActiveAlerts(
        @Query("point") point: String,
    ): NwsAlertsResponse
}

/** Top-level GeoJSON response from /alerts/active */
data class NwsAlertsResponse(
    val features: List<NwsAlertFeature>,
)

data class NwsAlertFeature(
    val properties: NwsAlertProperties,
)

data class NwsAlertProperties(
    val event: String?,
    val headline: String?,
    val description: String?,
    val urgency: String?,
    val severity: String?,
    val certainty: String?,
)
