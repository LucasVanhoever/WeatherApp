package com.lucasvanhoever.weather.data.model

data class LocationResult(
    val id: Long,
    val name: String,
    val state: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
    val population: Int,
) {
    /** Display string like "Fargo, North Dakota, United States" */
    val displayName: String
        get() = listOfNotNull(name, state, country).joinToString(", ")
}
