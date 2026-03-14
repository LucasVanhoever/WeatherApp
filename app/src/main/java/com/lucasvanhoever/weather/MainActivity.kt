package com.lucasvanhoever.weather

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.foundation.background
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lucasvanhoever.weather.data.model.CurrentConditions
import com.lucasvanhoever.weather.data.model.DailyForecast
import com.lucasvanhoever.weather.data.model.ForecastModel
import com.lucasvanhoever.weather.data.model.HourlyConfidence
import com.lucasvanhoever.weather.data.model.HourlyForecast
import com.lucasvanhoever.weather.data.model.LocationResult
import com.lucasvanhoever.weather.data.model.NwsAlert
import com.lucasvanhoever.weather.data.model.WeatherData
import com.lucasvanhoever.weather.data.local.PreferencesStore
import com.lucasvanhoever.weather.ui.learn.LearnScreen
import com.lucasvanhoever.weather.ui.main.WeatherUiState
import com.lucasvanhoever.weather.ui.main.WeatherViewModel
import com.lucasvanhoever.weather.ui.theme.WeatherAppTheme
import com.lucasvanhoever.weather.util.WeatherIcon
import com.lucasvanhoever.weather.util.WeatherIntensity
import com.lucasvanhoever.weather.util.dailyWeatherIcon
import com.lucasvanhoever.weather.util.weatherCodeToIcon

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Request native refresh rate (120Hz, 90Hz, etc.)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.also {
                it.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        window.attributes = window.attributes.also {
            it.preferredDisplayModeId = display?.supportedModes
                ?.maxByOrNull { it.refreshRate }?.modeId ?: 0
        }
        setContent {
            WeatherAppTheme {
                WeatherApp()
            }
        }
    }
}

/**
 * Top-level app layout. Switches between Weather and Learn screens.
 * The Learn screen is accessed via an icon button next to the search bar
 * and scrolls with the content (not fixed).
 */
@Composable
fun WeatherApp() {
    var showLearn by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        val insets = WindowInsets.systemBars
        if (showLearn) {
            LearnScreen(
                onBack = { showLearn = false },
                modifier = Modifier.windowInsetsPadding(insets),
            )
        } else {
            WeatherScreen(
                onNavigateToLearn = { showLearn = true },
                modifier = Modifier.windowInsetsPadding(insets),
            )
        }
    }
}

// ─── Main Screen ───────────────────────────────────────────────

@Composable
fun WeatherScreen(
    modifier: Modifier = Modifier,
    onNavigateToLearn: () -> Unit = {},
    viewModel: WeatherViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearchActive by viewModel.isSearchActive.collectAsState()
    val selectedModel by viewModel.selectedModel.collectAsState()
    val advancedMode by viewModel.advancedMode.collectAsState()
    val alerts by viewModel.alerts.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val isCurrentFavorite by viewModel.isCurrentFavorite.collectAsState()
    var debugMode by remember { mutableStateOf(false) }

    // Permission launcher for coarse location
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.useDeviceLocation()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        SearchBar(
            query = searchQuery,
            onQueryChange = viewModel::onSearchQueryChanged,
            onTap = viewModel::onSearchBarTapped,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Start,
        ) {
            IconButton(onClick = onNavigateToLearn) {
                Icon(
                    Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = "Learn",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = {
                    locationPermissionLauncher.launch(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    )
                },
            ) {
                Icon(
                    Icons.Rounded.MyLocation,
                    contentDescription = "Use my location",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Favorite toggle — only show when viewing a location
            if (uiState is WeatherUiState.Success) {
                IconButton(onClick = viewModel::toggleFavorite) {
                    Icon(
                        if (isCurrentFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isCurrentFavorite) "Remove from favorites" else "Add to favorites",
                        tint = if (isCurrentFavorite) Color(0xFFFFD600) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Favorites bar — quick-switch between saved locations
        if (favorites.isNotEmpty()) {
            FavoritesBar(
                favorites = favorites,
                onSelect = viewModel::onFavoriteSelected,
            )
        }

        if (isSearchActive && searchResults.isNotEmpty()) {
            SearchResults(
                results = searchResults,
                onSelect = viewModel::onLocationSelected,
            )
        }

        // Model picker always visible when we have a location (any state except NoLocation)
        if (uiState !is WeatherUiState.NoLocation) {
            ModelPicker(
                selectedModel = selectedModel,
                onModelSelected = viewModel::onModelSelected,
                enabled = uiState !is WeatherUiState.Loading,
                advancedMode = advancedMode,
                onAdvancedToggle = viewModel::onAdvancedModeToggled,
            )
        }

        when (val state = uiState) {
            is WeatherUiState.NoLocation -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Search for a city to get started",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            is WeatherUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.dp,
                    )
                }
            }
            is WeatherUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            is WeatherUiState.Success -> {
                WeatherContent(
                    weather = state.weather,
                    locationName = state.locationName,
                    alerts = alerts,
                    debugMode = debugMode,
                )
            }
        }

        // Debug mode toggle — always at the bottom
        Spacer(Modifier.height(24.dp))
        DebugToggle(
            debugMode = debugMode,
            onToggle = { debugMode = !debugMode },
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun DebugToggle(
    debugMode: Boolean,
    onToggle: () -> Unit,
) {
    val tint = if (debugMode) Color(0xFFEF9A9A) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.BugReport,
            contentDescription = "Toggle debug mode",
            modifier = Modifier
                .size(24.dp)
                .clickable(onClick = onToggle),
            tint = tint,
        )
    }
}

// ─── Search ────────────────────────────────────────────────────

@Composable
fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                "Search city...",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        leadingIcon = {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        singleLine = true,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier
            .clickable { onTap() },
    )
}

@Composable
fun SearchResults(
    results: List<LocationResult>,
    onSelect: (LocationResult) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            results.forEach { location ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(location) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = location.name,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = listOfNotNull(location.state, location.country)
                                .joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (location.population > 0) {
                        Text(
                            text = "%,d".format(location.population),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                }
            }
        }
    }
}

// ─── Favorites Bar ────────────────────────────────────────────

@Composable
fun FavoritesBar(
    favorites: List<PreferencesStore.SavedLocation>,
    onSelect: (PreferencesStore.SavedLocation) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        favorites.forEach { fav ->
            Surface(
                onClick = { onSelect(fav) },
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = Color(0xFFFFD600),
                    )
                    Text(
                        text = fav.name.substringBefore(","),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ─── Weather Content ───────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherContent(
    weather: WeatherData,
    locationName: String,
    alerts: List<NwsAlert> = emptyList(),
    debugMode: Boolean = false,
) {
    // Track which day is selected for the detail sheet
    var selectedDay by remember { mutableStateOf<DailyForecast?>(null) }

    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))

        // Hero: big temp + condition icon + location
        HeroSection(
            current = weather.current,
            locationName = locationName,
            today = weather.dailyForecast.firstOrNull(),
        )

        Spacer(Modifier.height(24.dp))

        // Detail grid
        DetailGrid(weather.current)

        // NWS Alerts (only shown when there are active alerts)
        if (alerts.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            AlertsSection(alerts)
        }

        Spacer(Modifier.height(24.dp))

        // Today summary
        weather.dailyForecast.firstOrNull()?.let { today ->
            SectionLabel("TODAY")
            TodayCard(today)
            Spacer(Modifier.height(20.dp))
        }

        // Yesterday
        weather.yesterday?.let { yesterday ->
            SectionLabel("YESTERDAY")
            YesterdayCard(yesterday)
            Spacer(Modifier.height(20.dp))
        }

        // Hourly with temperature sparkline (first 48 hours only)
        if (weather.hourlyForecast.isNotEmpty()) {
            val next48 = weather.hourlyForecast.take(48)
            SectionLabel("NEXT 48 HOURS")
            TemperatureChart(next48)
            Spacer(Modifier.height(8.dp))
            HourlyRow(next48)
            Spacer(Modifier.height(20.dp))
        }

        // 10-day forecast — tap a day for detail
        if (weather.dailyForecast.isNotEmpty()) {
            SectionLabel("10-DAY FORECAST")
            DailyList(
                daily = weather.dailyForecast,
                onDayClick = { day -> selectedDay = day },
            )
            Spacer(Modifier.height(32.dp))
        }
    }

    // Day detail bottom sheet
    selectedDay?.let { day ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val hoursForDay = weather.hourlyForecast.filter { it.date == day.date }
        val confidenceForDay = weather.hourlyConfidence?.filter { it.date == day.date }

        ModalBottomSheet(
            onDismissRequest = { selectedDay = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
            dragHandle = {
                Surface(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(2.dp),
                ) {
                    Spacer(Modifier.size(width = 32.dp, height = 4.dp))
                }
            },
        ) {
            DayDetailSheet(
                day = day,
                hourly = hoursForDay,
                hourlyConfidence = confidenceForDay,
                debugMode = debugMode,
                modelHourlyData = weather.modelHourlyData,
            )
        }
    }
}

// ─── Hero Section ──────────────────────────────────────────────

@Composable
fun HeroSection(
    current: CurrentConditions,
    locationName: String,
    today: DailyForecast?,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = locationName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            WeatherIconView(
                weatherIcon = weatherCodeToIcon(current.weatherCode),
                contentDescription = current.condition,
                baseSize = 48f,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${current.temperature.toInt()}°",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = current.condition,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (today != null) {
            Text(
                text = "H:${today.highTemp.toInt()}°  L:${today.lowTemp.toInt()}°  Feels like ${current.feelsLike.toInt()}°",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

// ─── Detail Grid ───────────────────────────────────────────────

@Composable
fun DetailGrid(current: CurrentConditions) {
    // 2 columns, 3 rows
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DetailCell(
                icon = Icons.Rounded.WaterDrop,
                label = "Humidity",
                value = current.humidity?.let { "$it%" } ?: "No data",
                modifier = Modifier.weight(1f),
            )
            DetailCell(
                icon = Icons.Rounded.Air,
                label = "Wind",
                value = "${current.windSpeed.toInt()} mph ${current.windDirection}",
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DetailCell(
                icon = Icons.Rounded.Thermostat,
                label = "Dew Point",
                value = current.dewPoint?.let { "${it.toInt()}°F" } ?: "No data",
                modifier = Modifier.weight(1f),
            )
            DetailCell(
                icon = Icons.Rounded.Compress,
                label = "Pressure",
                value = current.pressure?.let { "${it.toInt()} hPa" } ?: "No data",
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DetailCell(
                icon = Icons.Rounded.Visibility,
                label = "Visibility",
                value = current.visibility?.let { "${"%.1f".format(it / 5280)} mi" } ?: "No data",
                modifier = Modifier.weight(1f),
            )
            DetailCell(
                icon = Icons.Rounded.WbSunny,
                label = "UV Index",
                value = current.uvIndex?.let { "$it" } ?: "No data",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun DetailCell(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

// ─── NWS Alerts ───────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsSection(alerts: List<NwsAlert>) {
    var expandedAlert by remember { mutableStateOf<NwsAlert?>(null) }

    SectionLabel("ALERTS")
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Scrollable column so multiple alerts don't blow out the layout
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .heightIn(max = 200.dp)
                .verticalScroll(scrollState),
        ) {
            alerts.forEachIndexed { index, alert ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedAlert = alert }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Severity color dot
                    val dotColor = when (alert.severity) {
                        "Extreme" -> Color(0xFFFF1744)
                        "Severe" -> Color(0xFFFF9100)
                        "Moderate" -> Color(0xFFFFD600)
                        else -> MaterialTheme.colorScheme.outline
                    }
                    Canvas(modifier = Modifier.size(8.dp)) {
                        drawCircle(color = dotColor)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = alert.event,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = "View details",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (index < alerts.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                }
            }
        }
    }

    // Alert detail bottom sheet
    expandedAlert?.let { alert ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { expandedAlert = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
            dragHandle = {
                Surface(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(2.dp),
                ) {
                    Spacer(Modifier.size(width = 32.dp, height = 4.dp))
                }
            },
        ) {
            AlertDetailSheet(alert)
        }
    }
}

@Composable
fun AlertDetailSheet(alert: NwsAlert) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .padding(bottom = 32.dp),
    ) {
        Text(
            text = alert.event,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = alert.headline,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AlertChip(label = alert.severity)
            AlertChip(label = alert.urgency)
            AlertChip(label = alert.certainty)
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
        Spacer(Modifier.height(16.dp))
        Text(
            text = alert.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun AlertChip(label: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

// ─── Section Label ─────────────────────────────────────────────

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

// ─── Today Card ────────────────────────────────────────────────

@Composable
fun TodayCard(today: DailyForecast) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        "High ${today.highTemp.toInt()}°",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        today.feelsLikeHigh?.let { "Feels ${it.toInt()}°" } ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "Low ${today.lowTemp.toInt()}°",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        today.feelsLikeLow?.let { "Feels ${it.toInt()}°" } ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DetailLabel("Precip", today.precipitationProbability?.let { "$it%" } ?: "—")
                DetailLabel("Wind", "${today.windSpeedMax.toInt()} mph")
                DetailLabel("Gusts", today.windGustsMax?.let { "${it.toInt()} mph" } ?: "—")
                DetailLabel("UV", today.uvIndexMax?.let { "$it" } ?: "—")
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.WbSunny,
                        contentDescription = "Sunrise",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        today.sunrise,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.WbTwilight,
                        contentDescription = "Sunset",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        today.sunset,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun DetailLabel(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ─── Yesterday Card ────────────────────────────────────────────

@Composable
fun YesterdayCard(yesterday: DailyForecast) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeatherIconView(
                weatherIcon = weatherCodeToIcon(yesterday.weatherCode),
                contentDescription = yesterday.condition,
                baseSize = 28f,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = yesterday.condition,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Precip: ${yesterday.precipitationSum?.let { "$it in" } ?: "—"}  Wind: ${yesterday.windSpeedMax.toInt()} mph",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${yesterday.highTemp.toInt()}° / ${yesterday.lowTemp.toInt()}°",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

// ─── Model Picker ─────────────────────────────────────────────

@Composable
fun ModelPicker(
    selectedModel: ForecastModel,
    onModelSelected: (ForecastModel) -> Unit,
    enabled: Boolean = true,
    advancedMode: Boolean = false,
    onAdvancedToggle: () -> Unit = {},
) {
    val visibleModels = ForecastModel.entries.filter { !it.advanced || advancedMode }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        visibleModels.forEach { model ->
            val isSelected = model == selectedModel
            FilterChip(
                selected = isSelected,
                onClick = { if (enabled) onModelSelected(model) },
                enabled = enabled,
                label = {
                    Text(
                        text = model.displayName,
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                    containerColor = Color.Transparent,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = Color.Transparent,
                    disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                    disabledSelectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = enabled,
                    selected = isSelected,
                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                    disabledSelectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                ),
            )
        }
        // Advanced mode toggle — always at the end of the row
        FilterChip(
            selected = advancedMode,
            onClick = onAdvancedToggle,
            enabled = enabled,
            label = {
                Text(
                    text = if (advancedMode) "Less" else "More",
                    style = MaterialTheme.typography.labelMedium,
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = Color(0xFFFFAB40).copy(alpha = 0.15f),
                selectedLabelColor = Color(0xFFFFAB40),
                containerColor = Color.Transparent,
                labelColor = MaterialTheme.colorScheme.outline,
                disabledContainerColor = Color.Transparent,
                disabledLabelColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f),
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = enabled,
                selected = advancedMode,
                borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                selectedBorderColor = Color(0xFFFFAB40).copy(alpha = 0.4f),
                disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f),
                disabledSelectedBorderColor = Color(0xFFFFAB40).copy(alpha = 0.12f),
            ),
        )
    }
}

// ─── Temperature Chart ────────────────────────────────────────

@Composable
fun TemperatureChart(hourly: List<HourlyForecast>) {
    val temps = hourly.map { it.temperature }
    if (temps.isEmpty()) return

    val minTemp = temps.min()
    val maxTemp = temps.max()
    val tempRange = (maxTemp - minTemp).coerceAtLeast(1.0) // avoid div by zero

    val lineColor = MaterialTheme.colorScheme.primary
    val dotColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .padding(start = 36.dp, end = 12.dp, top = 12.dp, bottom = 20.dp),
        ) {
            val w = size.width
            val h = size.height
            val pointCount = temps.size
            val stepX = w / (pointCount - 1).coerceAtLeast(1)

            // Y-axis labels (min and max temp)
            val paint = android.graphics.Paint().apply {
                color = labelColor.hashCode()
                textSize = 24f
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.RIGHT
            }
            drawContext.canvas.nativeCanvas.drawText(
                "${maxTemp.toInt()}°",
                -8f,
                paint.textSize,
                paint,
            )
            drawContext.canvas.nativeCanvas.drawText(
                "${minTemp.toInt()}°",
                -8f,
                h,
                paint,
            )

            // Horizontal grid lines (top, middle, bottom)
            for (fraction in listOf(0f, 0.5f, 1f)) {
                val y = h * fraction
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f,
                )
            }

            // Temperature line path
            val path = Path()
            val points = temps.mapIndexed { i, temp ->
                val x = i * stepX
                val y = h - ((temp - minTemp) / tempRange * h).toFloat()
                Offset(x, y)
            }

            if (points.isNotEmpty()) {
                path.moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    path.lineTo(points[i].x, points[i].y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 2.5f),
                )

                // Dots every 6 hours for readability
                points.forEachIndexed { i, point ->
                    if (i % 6 == 0) {
                        drawCircle(
                            color = dotColor,
                            radius = 3f,
                            center = point,
                        )
                    }
                }
            }

            // Time labels along the bottom (every 12 hours)
            val timePaint = android.graphics.Paint().apply {
                color = labelColor.hashCode()
                textSize = 20f
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
            }
            hourly.forEachIndexed { i, hour ->
                if (i % 12 == 0) {
                    val x = i * stepX
                    val label = hour.time.substringBefore(":").let { hStr ->
                        val hourInt = hStr.toIntOrNull() ?: 0
                        when {
                            hourInt == 0 -> "12a"
                            hourInt < 12 -> "${hourInt}a"
                            hourInt == 12 -> "12p"
                            else -> "${hourInt - 12}p"
                        }
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        x,
                        h + timePaint.textSize + 4f,
                        timePaint,
                    )
                }
            }
        }
    }
}

// ─── Hourly Row ────────────────────────────────────────────────

@Composable
fun HourlyRow(hourly: List<HourlyForecast>) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 12.dp, horizontal = 4.dp),
        ) {
            hourly.forEach { hour ->
                HourlyCell(hour)
            }
        }
    }
}

@Composable
fun HourlyCell(hour: HourlyForecast) {
    Column(
        modifier = Modifier
            .width(64.dp)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = hour.time.substringBefore(":").let { h ->
                val hourInt = h.toIntOrNull() ?: 0
                when {
                    hourInt == 0 -> "12a"
                    hourInt < 12 -> "${hourInt}a"
                    hourInt == 12 -> "12p"
                    else -> "${hourInt - 12}p"
                }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        WeatherIconView(
            weatherIcon = weatherCodeToIcon(hour.weatherCode),
            contentDescription = hour.condition,
            baseSize = 20f,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${hour.temperature.toInt()}°",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val precipProb = hour.precipitationProbability
        if (precipProb != null && precipProb > 0) {
            Text(
                text = "$precipProb%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 10.sp,
            )
        }
    }
}

// ─── Daily List ────────────────────────────────────────────────

@Composable
fun DailyList(
    daily: List<DailyForecast>,
    onDayClick: (DailyForecast) -> Unit = {},
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            daily.forEach { day ->
                DailyRow(
                    day = day,
                    onClick = { onDayClick(day) },
                )
            }
        }
    }
}

@Composable
fun DailyRow(
    day: DailyForecast,
    onClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Day name + date
        Column(modifier = Modifier.width(72.dp)) {
            Text(
                text = formatDayName(day.date),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = formatShortDate(day.date),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        WeatherIconView(
            weatherIcon = dailyWeatherIcon(day.weatherCode, day.precipitationProbability ?: 0),
            contentDescription = day.condition,
            baseSize = 20f,
        )
        Spacer(Modifier.width(8.dp))
        val dayPrecipProb = day.precipitationProbability
        if (dayPrecipProb != null && dayPrecipProb > 0) {
            Text(
                text = "$dayPrecipProb%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(32.dp),
                textAlign = TextAlign.End,
            )
        } else {
            Spacer(Modifier.width(32.dp))
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "${day.lowTemp.toInt()}°",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(32.dp),
            textAlign = TextAlign.End,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = "${day.highTemp.toInt()}°",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(32.dp),
            textAlign = TextAlign.End,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "${day.windSpeedMax.toInt()}mph",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(48.dp),
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = "View details",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

// ─── Day Detail Sheet ─────────────────────────────────────────

@Composable
fun DayDetailSheet(
    day: DailyForecast,
    hourly: List<HourlyForecast>,
    hourlyConfidence: List<HourlyConfidence>?,
    debugMode: Boolean = false,
    modelHourlyData: Map<ForecastModel, List<HourlyForecast>>? = null,
) {
    val confidenceMap = hourlyConfidence?.associateBy { it.time } ?: emptyMap()
    // Selected hour for model comparison dialog (available to all users)
    var selectedComparisonHour by remember { mutableStateOf<HourlyForecast?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
    ) {
        // Day header
        Text(
            text = "${formatDayName(day.date)}, ${formatLongDate(day.date)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherIconView(
                weatherIcon = dailyWeatherIcon(day.weatherCode, day.precipitationProbability ?: 0),
                contentDescription = day.condition,
                baseSize = 28f,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = day.condition,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DetailLabel("High", "${day.highTemp.toInt()}°")
            DetailLabel("Low", "${day.lowTemp.toInt()}°")
            DetailLabel("Precip", day.precipitationProbability?.let { "$it%" } ?: "—")
            DetailLabel("Wind", "${day.windSpeedMax.toInt()} mph")
            DetailLabel("UV", day.uvIndexMax?.let { "${it.toInt()}" } ?: "—")
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.WbSunny,
                    contentDescription = "Sunrise",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    day.sunrise,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.WbTwilight,
                    contentDescription = "Sunset",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    day.sunset,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (hourly.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            SectionLabel("HOURLY DETAIL")

            // Confidence legend
            if (hourlyConfidence != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    ConfidenceLegendItem(Color(0xFFA5D6A7), "Models agree")
                    ConfidenceLegendItem(Color(0xFFFFAB40), "Some spread")
                    ConfidenceLegendItem(Color(0xFFEF9A9A), "Uncertain")
                    ConfidenceLegendItem(Color(0xFF616161), "No data")
                }
            }

            // Column headers
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(40.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Temp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                    Text("Wind", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                    Text("Gusts", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                    Text("Precip", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                }
            }

            // Hourly rows
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    hourly.forEachIndexed { index, hour ->
                        val conf = confidenceMap[hour.time]
                        if (index > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                        HourlyDetailRow(
                            hour = hour,
                            confidence = conf,
                            debugMode = debugMode,
                            onClick = if (modelHourlyData != null) {
                                { selectedComparisonHour = hour }
                            } else null,
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.height(20.dp))
            Text(
                text = "No hourly data available for this day",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // Model comparison dialog — tap any hour to see per-model predictions
    selectedComparisonHour?.let { hour ->
        ModelComparisonDialog(
            hour = hour,
            modelHourlyData = modelHourlyData,
            confidenceMap = confidenceMap,
            onDismiss = { selectedComparisonHour = null },
        )
    }
}

@Composable
fun HourlyDetailRow(
    hour: HourlyForecast,
    confidence: HourlyConfidence?,
    debugMode: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Time
        Text(
            text = formatHourShort(hour.time),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(40.dp),
        )
        Spacer(Modifier.width(4.dp))

        // Temperature + confidence dot
        Row(
            modifier = Modifier.width(52.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${hour.temperature.toInt()}°",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (confidence != null) {
                Spacer(Modifier.width(4.dp))
                ConfidenceDot(confidence.temperatureConfidence)
            }
        }

        // Wind speed + confidence dot
        Row(
            modifier = Modifier.width(56.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${hour.windSpeed.toInt()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (confidence != null) {
                Spacer(Modifier.width(4.dp))
                ConfidenceDot(confidence.windSpeedConfidence)
            }
        }

        // Gusts + confidence dot
        Row(
            modifier = Modifier.width(56.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = hour.windGusts?.let { "${it.toInt()}" } ?: "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (confidence != null) {
                Spacer(Modifier.width(4.dp))
                ConfidenceDot(confidence.windGustsConfidence)
            }
        }

        // Precipitation + confidence dot
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val hrPrecipProb = hour.precipitationProbability
            if (hrPrecipProb != null && hrPrecipProb > 0) {
                Text(
                    text = "$hrPrecipProb%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                Text(
                    text = hrPrecipProb?.let { "0%" } ?: "—",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
            if (confidence != null) {
                Spacer(Modifier.width(4.dp))
                ConfidenceDot(confidence.precipConfidence)
            }
        }
    }
}

/**
 * Small colored dot indicating confidence level for a single variable.
 * Green (80+) = models agree, orange (50-79) = some spread, red (<50) = uncertain.
 * Gray (-1) = too few models reported this variable to compare.
 */
@Composable
fun ConfidenceDot(confidence: Int) {
    val color = when {
        confidence < 0 -> Color(0xFF616161) // gray — insufficient data
        confidence >= 80 -> Color(0xFFA5D6A7) // soft green
        confidence >= 50 -> Color(0xFFFFAB40) // warm orange
        else -> Color(0xFFEF9A9A) // soft red
    }
    Surface(
        modifier = Modifier.size(6.dp),
        color = color,
        shape = CircleShape,
    ) {}
}

@Composable
fun ConfidenceLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            modifier = Modifier.size(6.dp),
            color = color,
            shape = CircleShape,
        ) {}
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp,
        )
    }
}

// ─── Debug: Model Comparison Dialog ─────────────────────────────

/**
 * Shows all model predictions for a specific hour in a table.
 * Displays: model name, temp, wind, gusts, precip prob.
 * The "Average" row (if applicable) is shown at the bottom with emphasis.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelComparisonDialog(
    hour: HourlyForecast,
    modelHourlyData: Map<ForecastModel, List<HourlyForecast>>?,
    confidenceMap: Map<String, HourlyConfidence>,
    onDismiss: () -> Unit,
) {
    val confidence = confidenceMap[hour.time]

    // Find each model's prediction for the same date+time, keeping ForecastModel for outlier lookup
    val modelPredictions: List<Triple<ForecastModel, String, HourlyForecast>> = modelHourlyData
        ?.mapNotNull { (model, hourlyList) ->
            hourlyList.firstOrNull { it.date == hour.date && it.time == hour.time }
                ?.let { Triple(model, model.displayName, it) }
        }
        ?.sortedBy { it.second }
        ?: emptyList()

    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // Header
                Text(
                    text = "Model Comparison — ${formatHourShort(hour.time)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = hour.date,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))

                // Confidence summary
                if (confidence != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                "Confidence Scores",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            ConfidenceRow("Temp", confidence.temperatureConfidence, "±%.1f°F".format(confidence.temperatureSpread))
                            ConfidenceRow("Wind", confidence.windSpeedConfidence, "±%.1f mph".format(confidence.windSpeedSpread))
                            ConfidenceRow("Gusts", confidence.windGustsConfidence, "±%.1f mph".format(confidence.windGustsSpread))
                            ConfidenceRow("Precip", confidence.precipConfidence, "±${confidence.precipSpread}pp")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                if (modelPredictions.isEmpty()) {
                    Text(
                        "No per-model data available.\nModel data is only stored when confidence is calculated.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // Table header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text("Model", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.2f))
                        Text("Temp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
                        Text("Wind", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
                        Text("Gust", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
                        Text("Prcp", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.7f), textAlign = TextAlign.End)
                    }

                    // Model rows
                    modelPredictions.forEach { (model, name, prediction) ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                        ModelPredictionRow(
                            name = name,
                            prediction = prediction,
                            isAverage = false,
                            tempOutlier = confidence?.temperatureOutliers?.contains(model) == true,
                            windOutlier = confidence?.windSpeedOutliers?.contains(model) == true,
                            gustOutlier = confidence?.windGustsOutliers?.contains(model) == true,
                            precipOutlier = confidence?.precipOutliers?.contains(model) == true,
                        )
                    }

                    // Average row at the bottom (the displayed hour IS the average/primary value)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    ModelPredictionRow(
                        name = "Displayed",
                        prediction = hour,
                        isAverage = true,
                    )
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Tap outside to close",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun ModelPredictionRow(
    name: String,
    prediction: HourlyForecast,
    isAverage: Boolean,
    tempOutlier: Boolean = false,
    windOutlier: Boolean = false,
    gustOutlier: Boolean = false,
    precipOutlier: Boolean = false,
) {
    val baseColor = if (isAverage) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val outlierColor = Color(0xFFEF5350) // bright red for outlier cells
    val textStyle = if (isAverage) {
        MaterialTheme.typography.bodySmall.copy(
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
        )
    } else {
        MaterialTheme.typography.bodySmall
    }

    // If any cell is an outlier, show the model name in red too (with strikethrough)
    val anyOutlier = tempOutlier || windOutlier || gustOutlier || precipOutlier
    val nameColor = if (anyOutlier && !isAverage) outlierColor else baseColor

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, style = textStyle, color = nameColor, modifier = Modifier.weight(1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${prediction.temperature.toInt()}°", style = textStyle, color = if (tempOutlier) outlierColor else baseColor, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
        Text("${prediction.windSpeed.toInt()}", style = textStyle, color = if (windOutlier) outlierColor else baseColor, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
        Text(prediction.windGusts?.let { "${it.toInt()}" } ?: "—", style = textStyle, color = if (gustOutlier) outlierColor else baseColor, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
        Text(prediction.precipitationProbability?.let { "$it%" } ?: "—", style = textStyle, color = if (precipOutlier) outlierColor else baseColor, modifier = Modifier.weight(0.7f), textAlign = TextAlign.End)
    }
}

@Composable
fun ConfidenceRow(label: String, confidence: Int, spread: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ConfidenceDot(confidence)
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(48.dp),
        )
        Text(
            text = if (confidence >= 0) "$confidence%" else "N/A",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(40.dp),
            textAlign = TextAlign.End,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = spread,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ─── Helpers ───────────────────────────────────────────────────

fun formatDayName(dateStr: String): String {
    return try {
        val date = java.time.LocalDate.parse(dateStr)
        val today = java.time.LocalDate.now()
        when (date) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            else -> date.dayOfWeek.name.lowercase()
                .replaceFirstChar { it.uppercase() }
        }
    } catch (_: Exception) {
        dateStr
    }
}

/**
 * Renders a weather icon with size and opacity based on intensity.
 * Heavy precip = larger + fully opaque. Light = smaller + more transparent.
 */
@Composable
fun WeatherIconView(
    weatherIcon: WeatherIcon,
    contentDescription: String?,
    baseSize: Float = 20f,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val (sizeDp, alpha) = when (weatherIcon.intensity) {
        WeatherIntensity.LIGHT -> (baseSize * 0.85f) to 0.55f
        WeatherIntensity.MODERATE -> baseSize to 0.85f
        WeatherIntensity.HEAVY -> (baseSize * 1.15f) to 1.0f
    }
    Icon(
        imageVector = weatherIcon.icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(sizeDp.dp),
        tint = tint.copy(alpha = alpha),
    )
}

fun formatShortDate(dateStr: String): String {
    return try {
        val date = java.time.LocalDate.parse(dateStr)
        val month = date.month.name.take(3).lowercase()
            .replaceFirstChar { it.uppercase() }
        "$month ${date.dayOfMonth}"
    } catch (_: Exception) {
        ""
    }
}

fun formatLongDate(dateStr: String): String {
    return try {
        val date = java.time.LocalDate.parse(dateStr)
        val month = date.month.name.lowercase().replaceFirstChar { it.uppercase() }
        "$month ${date.dayOfMonth}"
    } catch (_: Exception) {
        dateStr
    }
}

fun formatHourShort(timeStr: String): String {
    val hourInt = timeStr.substringBefore(":").toIntOrNull() ?: 0
    return when {
        hourInt == 0 -> "12a"
        hourInt < 12 -> "${hourInt}a"
        hourInt == 12 -> "12p"
        else -> "${hourInt - 12}p"
    }
}
