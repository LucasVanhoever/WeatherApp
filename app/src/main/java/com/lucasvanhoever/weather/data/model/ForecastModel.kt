package com.lucasvanhoever.weather.data.model

/**
 * Forecast models available via Open-Meteo.
 * Each model has a different endpoint but uses the same query params and response format.
 *
 * @param displayName Human-readable name for the UI
 * @param endpoint The Open-Meteo API path segment (e.g., "gfs" → /v1/gfs)
 * @param description Short description of the model's strength
 * @param source Organization that produces this model
 * @param supportsCurrent Whether the endpoint supports the "current" query param
 * @param supportsPastDays Whether the endpoint supports the "past_days" query param
 * @param advanced If true, only shown in Advanced Mode (models that may have quirks or less data)
 */
enum class ForecastModel(
    val displayName: String,
    val endpoint: String,
    val description: String,
    val source: String,
    val supportsCurrent: Boolean = true,
    val supportsPastDays: Boolean = true,
    val advanced: Boolean = false,
) {
    /** Open-Meteo's own best-match blend — the default */
    BEST_MATCH(
        displayName = "Best Match",
        endpoint = "forecast",
        description = "Open-Meteo's optimized blend",
        source = "Open-Meteo",
    ),
    /** Averages all major global models — fetches multiple models in parallel and blends them */
    MODEL_AVERAGE(
        displayName = "Model Average",
        endpoint = "model_average",
        description = "Average of major global models",
        source = "Multi-model",
    ),
    GFS(
        displayName = "GFS",
        endpoint = "gfs",
        description = "US global model, 16-day",
        source = "NOAA",
    ),
    ECMWF(
        displayName = "ECMWF",
        endpoint = "ecmwf",
        description = "Best global model",
        source = "European Centre",
        supportsCurrent = false,
        supportsPastDays = false,
    ),
    ICON(
        displayName = "ICON",
        endpoint = "dwd-icon",
        description = "German global model",
        source = "DWD",
    ),
    GEM(
        displayName = "GEM",
        endpoint = "gem",
        description = "Canadian model",
        source = "Environment Canada",
    ),
    JMA(
        displayName = "JMA",
        endpoint = "jma",
        description = "Japanese model",
        source = "JMA",
        advanced = true,
    ),
    MET_NORWAY(
        displayName = "MET Norway",
        endpoint = "metno",
        description = "High-res Nordic model",
        source = "Norwegian Met",
        supportsPastDays = false,
        advanced = true,
    ),
    ARPEGE(
        displayName = "ARPEGE",
        endpoint = "meteofrance",
        description = "French global model",
        source = "Météo-France",
        advanced = true,
    ),
    ;

    companion object {
        /** Models used for confidence calculation — the 3 big global models */
        val CONFIDENCE_MODELS = listOf(GFS, ECMWF, ICON)

        /** Models included in MODEL_AVERAGE — all real models, failed ones are excluded at runtime */
        val AVERAGE_MODELS = entries.filter { it != MODEL_AVERAGE }

        fun fromEndpoint(endpoint: String): ForecastModel =
            entries.firstOrNull { it.endpoint == endpoint } ?: BEST_MATCH
    }
}
