package com.lucasvanhoever.weather.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Wraps FusedLocationProviderClient to get a one-shot coarse location.
 * Uses ACCESS_COARSE_LOCATION only — city-level accuracy is fine for weather.
 */
class LocationProvider(private val context: Context) {

    data class DeviceLocation(
        val latitude: Double,
        val longitude: Double,
        val cityName: String?,
    )

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Returns the device's approximate location, or null if permission
     * is missing or location unavailable. Caller must check/request
     * permission before calling this.
     */
    suspend fun getLocation(): DeviceLocation? {
        if (!hasPermission()) return null

        val location = getCurrentLocation() ?: return null
        val cityName = reverseGeocode(location.latitude, location.longitude)

        return DeviceLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            cityName = cityName,
        )
    }

    @SuppressWarnings("MissingPermission")
    private suspend fun getCurrentLocation(): android.location.Location? {
        return suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }

            fusedClient.getCurrentLocation(
                Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                cts.token,
            ).addOnSuccessListener { location ->
                cont.resume(location)
            }.addOnFailureListener {
                cont.resume(null)
            }
        }
    }

    /**
     * Reverse-geocode lat/lon to a city name like "Fargo, North Dakota, US".
     * Falls back to null if geocoding fails (network issue, no results, etc.).
     */
    private fun reverseGeocode(latitude: Double, longitude: Double): String? {
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(latitude, longitude, 1)
            val address = addresses?.firstOrNull() ?: return null
            listOfNotNull(
                address.locality,
                address.adminArea,
                address.countryCode,
            ).joinToString(", ").ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }
}
