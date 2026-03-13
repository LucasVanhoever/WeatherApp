package com.lucasvanhoever.weather.ui.radar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.lucasvanhoever.weather.util.ApiKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// ─── Data Layer ───────────────────────────────────────────────

/**
 * Overlay layers available on the map.
 * Radar uses RainViewer (free, no key). The rest use OpenWeatherMap tiles (free API key).
 */
enum class MapLayer(
    val displayName: String,
    val owmLayerName: String?,
) {
    RADAR("Radar", null),
    TEMPERATURE("Temp", "temp_new"),
    WIND("Wind", "wind_new"),
    CLOUDS("Clouds", "clouds_new"),
    PRESSURE("Pressure", "pressure_new"),
    PRECIPITATION("Precip", "precipitation_new"),
}

/** A single radar frame (past observation or nowcast forecast). */
private data class RadarFrame(
    val time: Long,
    val path: String,
    val isForecast: Boolean,
)

/** Parsed RainViewer data ready for the UI. */
private data class RadarTimeline(
    val host: String,
    val frames: List<RadarFrame>,
    /** Index of the last past (observed) frame — everything after is forecast. */
    val nowIndex: Int,
)

// ─── RainViewer API DTOs (parsed by Gson) ─────────────────────

private data class RainViewerResponse(
    val host: String?,
    val radar: RainViewerRadar?,
)

private data class RainViewerRadar(
    val past: List<RainViewerFrame>?,
    val nowcast: List<RainViewerFrame>?,
)

private data class RainViewerFrame(
    val time: Long?,
    val path: String?,
)

// ─── Screen ───────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadarScreen(
    latitude: Double?,
    longitude: Double?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeLayers by remember { mutableStateOf(setOf(MapLayer.RADAR)) }
    val owmKeyAvailable = ApiKeys.OPEN_WEATHER_MAP.isNotBlank()

    Box(modifier = modifier.fillMaxSize()) {
        if (latitude == null || longitude == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Search for a location first to view radar",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            RadarMapContent(
                latitude = latitude,
                longitude = longitude,
                activeLayers = activeLayers,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Top bar + layer chips overlay on top of the map
        // (AndroidView eats z-order in a Column, so we overlay instead)
        Column {
            TopAppBar(
                title = { Text("Radar & Overlays") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )

            // Layer picker chips
            Surface(color = MaterialTheme.colorScheme.background) {
                LayerPicker(
                    activeLayers = activeLayers,
                    owmKeyAvailable = owmKeyAvailable,
                    onToggle = { layer ->
                        activeLayers = if (layer in activeLayers) {
                            activeLayers - layer
                        } else {
                            activeLayers + layer
                        }
                    },
                )
            }
        }
    }
}

// ─── Layer Picker ─────────────────────────────────────────────

@Composable
private fun LayerPicker(
    activeLayers: Set<MapLayer>,
    owmKeyAvailable: Boolean,
    onToggle: (MapLayer) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MapLayer.entries.forEach { layer ->
            val needsKey = layer.owmLayerName != null
            val enabled = !needsKey || owmKeyAvailable
            val selected = layer in activeLayers

            FilterChip(
                selected = selected,
                onClick = { if (enabled) onToggle(layer) },
                enabled = enabled,
                label = {
                    Text(
                        text = if (!enabled) "${layer.displayName} (key)" else layer.displayName,
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                    containerColor = Color.Transparent,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = Color.Transparent,
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = enabled,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                    disabledSelectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                ),
            )
        }
    }
}

// ─── Map Content ──────────────────────────────────────────────

@Composable
private fun RadarMapContent(
    latitude: Double,
    longitude: Double,
    activeLayers: Set<MapLayer>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var timeline by remember { mutableStateOf<RadarTimeline?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var frameIndex by remember { mutableIntStateOf(0) }
    var mapView by remember { mutableStateOf<MapView?>(null) }

    // Track overlays imperatively — not reactive state, just references for cleanup
    val radarOverlayRef = remember { arrayOfNulls<TilesOverlay>(1) }
    val owmOverlayRefs = remember { mutableMapOf<MapLayer, TilesOverlay>() }

    // Configure osmdroid
    LaunchedEffect(Unit) {
        Configuration.getInstance().apply {
            userAgentValue = "WeatherApp/1.0"
            osmdroidTileCache = context.cacheDir.resolve("osmdroid")
        }
    }

    // Fetch radar frames from RainViewer
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            try {
                val url = URL("https://api.rainviewer.com/public/weather-maps.json")
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                val json = conn.inputStream.bufferedReader().readText()
                conn.disconnect()

                val response = Gson().fromJson(json, RainViewerResponse::class.java)
                val host = response.host ?: error("No host in RainViewer response")
                val radar = response.radar

                val pastFrames = radar?.past
                    ?.filter { it.time != null && it.path != null }
                    ?.map { RadarFrame(it.time!!, it.path!!, isForecast = false) }
                    ?: emptyList()

                val nowcastFrames = radar?.nowcast
                    ?.filter { it.time != null && it.path != null }
                    ?.map { RadarFrame(it.time!!, it.path!!, isForecast = true) }
                    ?: emptyList()

                val allFrames = pastFrames + nowcastFrames
                if (allFrames.isEmpty()) error("No radar frames available")

                val nowIdx = (pastFrames.size - 1).coerceAtLeast(0)
                timeline = RadarTimeline(host, allFrames, nowIdx)
                // Start at "now" (latest observed frame)
                frameIndex = nowIdx
            } catch (e: Exception) {
                error = "Failed to load radar: ${e.message}"
            }
        }
    }

    // Update radar overlay when frame or radar-active state changes
    LaunchedEffect(frameIndex, timeline, activeLayers.contains(MapLayer.RADAR), mapView) {
        val map = mapView ?: return@LaunchedEffect

        // Remove current radar overlay
        radarOverlayRef[0]?.let { map.overlayManager.remove(it) }
        radarOverlayRef[0] = null

        if (MapLayer.RADAR !in activeLayers) {
            map.invalidate()
            return@LaunchedEffect
        }

        val data = timeline ?: return@LaunchedEffect
        if (data.frames.isEmpty()) return@LaunchedEffect
        val frame = data.frames[frameIndex.coerceIn(data.frames.indices)]
        val tileUrl = "${data.host}${frame.path}/256"

        val tileSource = object : OnlineTileSourceBase(
            "RainViewer", 0, 12, 256, ".png", arrayOf(tileUrl),
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val z = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                // Color scheme 6 = Universal Blue, smooth=1, snow=1
                return "$tileUrl/$z/$x/$y/6/1_1.png"
            }
        }

        val provider = MapTileProviderBasic(context, tileSource)
        val overlay = TilesOverlay(provider, context).apply {
            loadingBackgroundColor = android.graphics.Color.TRANSPARENT
            loadingLineColor = android.graphics.Color.TRANSPARENT
        }
        radarOverlayRef[0] = overlay
        map.overlayManager.add(overlay)
        map.invalidate()
    }

    // Sync OWM overlays when active layers or map change
    LaunchedEffect(activeLayers, mapView) {
        val map = mapView ?: return@LaunchedEffect
        val apiKey = ApiKeys.OPEN_WEATHER_MAP
        if (apiKey.isBlank()) return@LaunchedEffect

        // Remove deactivated layers
        val toRemove = owmOverlayRefs.keys.filter { it !in activeLayers }
        toRemove.forEach { layer ->
            owmOverlayRefs[layer]?.let { map.overlayManager.remove(it) }
            owmOverlayRefs.remove(layer)
        }

        // Add newly activated layers
        val owmLayers = activeLayers.filter { it.owmLayerName != null && it !in owmOverlayRefs }
        owmLayers.forEach { layer ->
            val layerName = layer.owmLayerName ?: return@forEach
            val baseUrl = "https://tile.openweathermap.org/map/$layerName/"

            val tileSource = object : OnlineTileSourceBase(
                "OWM_$layerName", 0, 18, 256, ".png", arrayOf(baseUrl),
            ) {
                override fun getTileURLString(pMapTileIndex: Long): String {
                    val z = MapTileIndex.getZoom(pMapTileIndex)
                    val x = MapTileIndex.getX(pMapTileIndex)
                    val y = MapTileIndex.getY(pMapTileIndex)
                    return "${baseUrl}$z/$x/$y.png?appid=$apiKey"
                }
            }

            val provider = MapTileProviderBasic(context, tileSource)
            val overlay = TilesOverlay(provider, context).apply {
                loadingBackgroundColor = android.graphics.Color.TRANSPARENT
                loadingLineColor = android.graphics.Color.TRANSPARENT
            }
            owmOverlayRefs[layer] = overlay
            map.overlayManager.add(overlay)
        }

        map.invalidate()
    }

    Box(modifier = modifier) {
        // Loading
        if (timeline == null && error == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        // Error
        error?.let { msg ->
            Text(
                text = msg,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        }

        // osmdroid map
        AndroidView(
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(object : OnlineTileSourceBase(
                        "CartoDB_DarkMatter", 0, 19, 256, ".png",
                        arrayOf(
                            "https://a.basemaps.cartocdn.com/dark_all/",
                            "https://b.basemaps.cartocdn.com/dark_all/",
                            "https://c.basemaps.cartocdn.com/dark_all/",
                            "https://d.basemaps.cartocdn.com/dark_all/",
                        ),
                    ) {
                        override fun getTileURLString(pMapTileIndex: Long): String {
                            val z = MapTileIndex.getZoom(pMapTileIndex)
                            val x = MapTileIndex.getX(pMapTileIndex)
                            val y = MapTileIndex.getY(pMapTileIndex)
                            return "${baseUrl}$z/$x/$y.png"
                        }
                    })
                    setMultiTouchControls(true)
                    controller.setZoom(7.0)
                    controller.setCenter(GeoPoint(latitude, longitude))
                    mapView = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Timeline scrubber
        timeline?.let { data ->
            if (data.frames.isNotEmpty()) {
                TimelineScrubber(
                    timeline = data,
                    currentIndex = frameIndex,
                    onIndexChange = { frameIndex = it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
            }
        }
    }

    // Cleanup
    DisposableEffect(Unit) {
        onDispose {
            mapView?.onDetach()
        }
    }
}

// ─── Timeline Scrubber ────────────────────────────────────────

@Composable
private fun TimelineScrubber(
    timeline: RadarTimeline,
    currentIndex: Int,
    onIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val frames = timeline.frames
    val maxIndex = (frames.size - 1).coerceAtLeast(0)
    val currentFrame = frames[currentIndex.coerceIn(frames.indices)]

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Black.copy(alpha = 0.8f),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            // Current frame time + relative label
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatAbsoluteTime(currentFrame.time),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                )
                val relativeLabel = formatRelativeTime(currentFrame.time)
                val labelColor = if (currentFrame.isForecast) {
                    Color(0xFF81D4FA) // light blue for forecast
                } else {
                    Color(0xFFA5D6A7) // light green for observed
                }
                Text(
                    text = if (currentFrame.isForecast) "Forecast · $relativeLabel" else relativeLabel,
                    color = labelColor,
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            Spacer(Modifier.height(4.dp))

            // Slider with "now" marker drawn on the track
            Box(modifier = Modifier.fillMaxWidth()) {
                // Draw "now" marker on the track
                val nowFraction = if (maxIndex > 0) {
                    timeline.nowIndex.toFloat() / maxIndex
                } else {
                    0.5f
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp), // match slider height
                ) {
                    val markerX = size.width * nowFraction
                    // Vertical line at "now"
                    drawLine(
                        color = Color.White.copy(alpha = 0.6f),
                        start = Offset(markerX, 8f),
                        end = Offset(markerX, size.height - 8f),
                        strokeWidth = 2f,
                    )
                }

                Slider(
                    value = currentIndex.toFloat(),
                    onValueChange = { onIndexChange(it.roundToInt()) },
                    valueRange = 0f..maxIndex.toFloat(),
                    steps = (maxIndex - 1).coerceAtLeast(0),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    ),
                )
            }

            // Range labels: oldest time ... NOW ... newest time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatRelativeTime(frames.first().time),
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 10.sp,
                )

                // "NOW" label positioned roughly where the now marker is
                // (centered between the endpoints if there's both past and forecast)
                if (timeline.nowIndex > 0 && timeline.nowIndex < frames.lastIndex) {
                    Text(
                        text = "NOW",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }

                val lastLabel = if (frames.last().isForecast) {
                    "Forecast ${formatRelativeTime(frames.last().time)}"
                } else {
                    formatRelativeTime(frames.last().time)
                }
                Text(
                    text = lastLabel,
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 10.sp,
                )
            }
        }
    }
}

// ─── Formatting Helpers ───────────────────────────────────────

private fun formatAbsoluteTime(epochSeconds: Long): String {
    val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
    return fmt.format(Date(epochSeconds * 1000))
}

private fun formatRelativeTime(epochSeconds: Long): String {
    val nowSeconds = System.currentTimeMillis() / 1000
    val diff = epochSeconds - nowSeconds
    val absDiff = abs(diff)
    val hours = absDiff / 3600
    val minutes = (absDiff % 3600) / 60

    return when {
        absDiff < 300 -> "Now"
        diff < 0 -> {
            if (hours > 0) "${hours}h ${minutes}m ago" else "${minutes}m ago"
        }
        else -> {
            if (hours > 0) "in ${hours}h ${minutes}m" else "in ${minutes}m"
        }
    }
}
