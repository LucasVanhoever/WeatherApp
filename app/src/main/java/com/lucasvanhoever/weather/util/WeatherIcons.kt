package com.lucasvanhoever.weather.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector

enum class WeatherIntensity { LIGHT, MODERATE, HEAVY }

data class WeatherIcon(
    val icon: ImageVector,
    val intensity: WeatherIntensity = WeatherIntensity.MODERATE,
    val isPrecipitation: Boolean = false,
)

/**
 * Maps WMO weather codes to icons with intensity levels.
 * Intensity is used by the UI to scale icon size and opacity —
 * light precip gets a smaller, more transparent icon.
 */
fun weatherCodeToIcon(code: Int): WeatherIcon = when (code) {
    // Clear / clouds — no precip
    0 -> WeatherIcon(Icons.Rounded.WbSunny)
    1 -> WeatherIcon(Icons.Rounded.WbSunny)
    2 -> WeatherIcon(Icons.Rounded.FilterDrama)
    3 -> WeatherIcon(Icons.Rounded.Cloud)

    // Fog
    45 -> WeatherIcon(Icons.Rounded.Air)
    48 -> WeatherIcon(Icons.Rounded.Air, WeatherIntensity.HEAVY)

    // Drizzle
    51 -> WeatherIcon(Icons.Rounded.Grain, WeatherIntensity.LIGHT, isPrecipitation = true)
    53 -> WeatherIcon(Icons.Rounded.Grain, WeatherIntensity.MODERATE, isPrecipitation = true)
    55 -> WeatherIcon(Icons.Rounded.Grain, WeatherIntensity.HEAVY, isPrecipitation = true)

    // Freezing drizzle
    56 -> WeatherIcon(Icons.Rounded.Grain, WeatherIntensity.LIGHT, isPrecipitation = true)
    57 -> WeatherIcon(Icons.Rounded.Grain, WeatherIntensity.HEAVY, isPrecipitation = true)

    // Rain
    61 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.LIGHT, isPrecipitation = true)
    63 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.MODERATE, isPrecipitation = true)
    65 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.HEAVY, isPrecipitation = true)

    // Freezing rain
    66 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.LIGHT, isPrecipitation = true)
    67 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.HEAVY, isPrecipitation = true)

    // Snow
    71 -> WeatherIcon(Icons.Rounded.AcUnit, WeatherIntensity.LIGHT, isPrecipitation = true)
    73 -> WeatherIcon(Icons.Rounded.AcUnit, WeatherIntensity.MODERATE, isPrecipitation = true)
    75 -> WeatherIcon(Icons.Rounded.AcUnit, WeatherIntensity.HEAVY, isPrecipitation = true)
    77 -> WeatherIcon(Icons.Rounded.AcUnit, WeatherIntensity.LIGHT, isPrecipitation = true)

    // Rain showers
    80 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.LIGHT, isPrecipitation = true)
    81 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.MODERATE, isPrecipitation = true)
    82 -> WeatherIcon(Icons.Rounded.WaterDrop, WeatherIntensity.HEAVY, isPrecipitation = true)

    // Snow showers
    85 -> WeatherIcon(Icons.Rounded.AcUnit, WeatherIntensity.LIGHT, isPrecipitation = true)
    86 -> WeatherIcon(Icons.Rounded.AcUnit, WeatherIntensity.HEAVY, isPrecipitation = true)

    // Thunderstorms
    95 -> WeatherIcon(Icons.Rounded.Thunderstorm, WeatherIntensity.MODERATE, isPrecipitation = true)
    96 -> WeatherIcon(Icons.Rounded.Thunderstorm, WeatherIntensity.HEAVY, isPrecipitation = true)
    99 -> WeatherIcon(Icons.Rounded.Thunderstorm, WeatherIntensity.HEAVY, isPrecipitation = true)

    else -> WeatherIcon(Icons.Rounded.WbCloudy)
}

/**
 * For daily forecast: if precipitation probability is below threshold,
 * downgrade the icon to the non-precip "base" sky condition.
 * This prevents showing a snowflake for an 18% chance day.
 */
private const val PRECIP_ICON_THRESHOLD = 30

fun dailyWeatherIcon(weatherCode: Int, precipProbability: Int): WeatherIcon {
    val icon = weatherCodeToIcon(weatherCode)
    if (icon.isPrecipitation && precipProbability < PRECIP_ICON_THRESHOLD) {
        // Downgrade to cloudy — if it might precip at all, it's at least cloudy
        return WeatherIcon(Icons.Rounded.WbCloudy)
    }
    return icon
}
