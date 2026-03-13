package com.lucasvanhoever.weather.data.model

/**
 * A weather alert from the National Weather Service.
 * Contains only the fields we display in the app.
 */
data class NwsAlert(
    /** Short headline, e.g. "Tornado Warning" */
    val event: String,
    /** One-line summary */
    val headline: String,
    /** Full description text */
    val description: String,
    /** Urgency: Immediate, Expected, Future, Unknown */
    val urgency: String,
    /** Severity: Extreme, Severe, Moderate, Minor, Unknown */
    val severity: String,
    /** Certainty: Observed, Likely, Possible, Unlikely, Unknown */
    val certainty: String,
)
