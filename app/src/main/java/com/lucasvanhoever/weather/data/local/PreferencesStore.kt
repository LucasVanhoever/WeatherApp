package com.lucasvanhoever.weather.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Local-only DataStore for user preferences and last-used state.
 * Nothing here ever leaves the device.
 *
 * Schema:
 *  - last_location_name: Display name of last selected location
 *  - last_location_lat: Latitude of last selected location
 *  - last_location_lon: Longitude of last selected location
 *
 * Future additions (when settings screen is built):
 *  - temperature_unit: "fahrenheit" | "celsius"
 *  - wind_speed_unit: "mph" | "kmh" | "ms" | "knots"
 *  - precipitation_unit: "inch" | "mm"
 *  - commute_schedule: JSON blob of weekly time windows (or migrate to Room)
 */

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "weather_prefs")

class PreferencesStore(private val context: Context) {

    private object Keys {
        val LAST_LOCATION_NAME = stringPreferencesKey("last_location_name")
        val LAST_LOCATION_LAT = doublePreferencesKey("last_location_lat")
        val LAST_LOCATION_LON = doublePreferencesKey("last_location_lon")
        val FORECAST_MODEL = stringPreferencesKey("forecast_model")
        val ADVANCED_MODE = booleanPreferencesKey("advanced_mode")
        val FAVORITES = stringPreferencesKey("favorite_locations")
    }

    data class SavedLocation(
        val name: String,
        val latitude: Double,
        val longitude: Double,
    )

    val lastLocation: Flow<SavedLocation?> = context.dataStore.data.map { prefs ->
        val name = prefs[Keys.LAST_LOCATION_NAME] ?: return@map null
        val lat = prefs[Keys.LAST_LOCATION_LAT] ?: return@map null
        val lon = prefs[Keys.LAST_LOCATION_LON] ?: return@map null
        SavedLocation(name, lat, lon)
    }

    suspend fun saveLastLocation(name: String, latitude: Double, longitude: Double) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_LOCATION_NAME] = name
            prefs[Keys.LAST_LOCATION_LAT] = latitude
            prefs[Keys.LAST_LOCATION_LON] = longitude
        }
    }

    /** The user's selected forecast model endpoint (e.g., "forecast", "gfs", "ecmwf") */
    val forecastModel: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.FORECAST_MODEL] ?: "forecast"
    }

    suspend fun saveForecastModel(endpoint: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.FORECAST_MODEL] = endpoint
        }
    }

    /** Whether Advanced Mode is enabled (shows all models + extra data) */
    val advancedMode: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ADVANCED_MODE] ?: false
    }

    suspend fun saveAdvancedMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ADVANCED_MODE] = enabled
        }
    }

    // ─── Favorite Locations ───────────────────────────────────

    private val gson = Gson()
    private val favoritesType = object : TypeToken<List<SavedLocation>>() {}.type

    val favorites: Flow<List<SavedLocation>> = context.dataStore.data.map { prefs ->
        val json = prefs[Keys.FAVORITES] ?: return@map emptyList()
        try {
            gson.fromJson<List<SavedLocation>>(json, favoritesType)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun addFavorite(name: String, latitude: Double, longitude: Double) {
        context.dataStore.edit { prefs ->
            val current = parseFavorites(prefs[Keys.FAVORITES])
            val newFav = SavedLocation(name, latitude, longitude)
            // Don't add duplicates (same lat/lon)
            if (current.none { it.latitude == latitude && it.longitude == longitude }) {
                prefs[Keys.FAVORITES] = gson.toJson(current + newFav)
            }
        }
    }

    suspend fun removeFavorite(latitude: Double, longitude: Double) {
        context.dataStore.edit { prefs ->
            val current = parseFavorites(prefs[Keys.FAVORITES])
            val updated = current.filter {
                it.latitude != latitude || it.longitude != longitude
            }
            prefs[Keys.FAVORITES] = gson.toJson(updated)
        }
    }

    private fun parseFavorites(json: String?): List<SavedLocation> {
        if (json == null) return emptyList()
        return try {
            gson.fromJson(json, favoritesType)
        } catch (_: Exception) {
            emptyList()
        }
    }
}
