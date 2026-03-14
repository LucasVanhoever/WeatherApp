package com.lucasvanhoever.weather.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lucasvanhoever.weather.data.local.PreferencesStore
import com.lucasvanhoever.weather.data.model.ForecastModel
import com.lucasvanhoever.weather.data.model.LocationResult
import com.lucasvanhoever.weather.data.model.NwsAlert
import com.lucasvanhoever.weather.data.model.WeatherData
import com.lucasvanhoever.weather.data.repository.GeocodingRepository
import com.lucasvanhoever.weather.data.repository.NwsRepository
import com.lucasvanhoever.weather.data.repository.WeatherRepository
import com.lucasvanhoever.weather.location.LocationProvider
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(
        val weather: WeatherData,
        val locationName: String,
    ) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
    /** No location selected yet — show the search UI */
    data object NoLocation : WeatherUiState
}

/**
 * Uses AndroidViewModel (not plain ViewModel) because we need the app
 * Context to access DataStore. This is the standard way to get Context
 * in a ViewModel without holding an Activity reference.
 */
@OptIn(FlowPreview::class)
class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val weatherRepository = WeatherRepository()
    private val geocodingRepository = GeocodingRepository()
    private val nwsRepository = NwsRepository()
    private val preferencesStore = PreferencesStore(application)
    private val locationProvider = LocationProvider(application)

    private val _uiState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val uiState: StateFlow<WeatherUiState> = _uiState

    /** The current text in the search field */
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    /** Autocomplete suggestions from the geocoding API */
    private val _searchResults = MutableStateFlow<List<LocationResult>>(emptyList())
    val searchResults: StateFlow<List<LocationResult>> = _searchResults

    /** Whether the search/autocomplete dropdown is showing */
    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive

    /** Currently selected forecast model */
    private val _selectedModel = MutableStateFlow(ForecastModel.BEST_MATCH)
    val selectedModel: StateFlow<ForecastModel> = _selectedModel

    /** Advanced Mode — shows all models including quirky ones */
    private val _advancedMode = MutableStateFlow(false)
    val advancedMode: StateFlow<Boolean> = _advancedMode

    // Track current location so we can re-fetch when model changes
    private var currentLocationName: String? = null
    private var currentLatitude: Double? = null
    private var currentLongitude: Double? = null

    /** Active NWS alerts for the current location */
    private val _alerts = MutableStateFlow<List<NwsAlert>>(emptyList())
    val alerts: StateFlow<List<NwsAlert>> = _alerts

    /** Favorite locations list */
    private val _favorites = MutableStateFlow<List<PreferencesStore.SavedLocation>>(emptyList())
    val favorites: StateFlow<List<PreferencesStore.SavedLocation>> = _favorites

    /** Whether the current location is in the favorites list */
    private val _isCurrentFavorite = MutableStateFlow(false)
    val isCurrentFavorite: StateFlow<Boolean> = _isCurrentFavorite

    init {
        // Load saved preferences
        viewModelScope.launch {
            val endpoint = preferencesStore.forecastModel.firstOrNull() ?: "forecast"
            _selectedModel.value = ForecastModel.fromEndpoint(endpoint)
        }
        viewModelScope.launch {
            val advanced = preferencesStore.advancedMode.firstOrNull() ?: false
            _advancedMode.value = advanced
        }

        // Keep favorites list in sync with DataStore
        viewModelScope.launch {
            preferencesStore.favorites.collect { favs ->
                _favorites.value = favs
                updateFavoriteStatus()
            }
        }

        // Try to load last location on startup
        viewModelScope.launch {
            val saved = preferencesStore.lastLocation.firstOrNull()
            if (saved != null) {
                _searchQuery.value = saved.name
                fetchWeather(saved.name, saved.latitude, saved.longitude)
            } else {
                _uiState.value = WeatherUiState.NoLocation
            }
        }

        // Debounce search input — wait 300ms after the user stops typing
        // before hitting the geocoding API.
        viewModelScope.launch {
            _searchQuery
                .debounce(300)
                .distinctUntilChanged()
                .filter { it.length >= 2 }
                .collectLatest { query ->
                    if (!_isSearchActive.value) return@collectLatest
                    try {
                        val results = geocodingRepository.search(query)
                        _searchResults.value = results
                    } catch (_: Exception) {
                        _searchResults.value = emptyList()
                    }
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        _isSearchActive.value = true
        if (query.length < 2) {
            _searchResults.value = emptyList()
        }
    }

    fun onLocationSelected(location: LocationResult) {
        _isSearchActive.value = false
        _searchQuery.value = location.displayName
        _searchResults.value = emptyList()

        // Save to DataStore so it loads on next app open
        viewModelScope.launch {
            preferencesStore.saveLastLocation(
                name = location.displayName,
                latitude = location.latitude,
                longitude = location.longitude,
            )
        }

        fetchWeather(location.displayName, location.latitude, location.longitude)
    }

    fun onSearchBarTapped() {
        _isSearchActive.value = true
    }

    fun onModelSelected(model: ForecastModel) {
        _selectedModel.value = model

        // Persist the choice
        viewModelScope.launch {
            preferencesStore.saveForecastModel(model.endpoint)
        }

        // Re-fetch with the new model if we have a location
        val name = currentLocationName
        val lat = currentLatitude
        val lon = currentLongitude
        if (name != null && lat != null && lon != null) {
            fetchWeather(name, lat, lon)
        }
    }

    fun onAdvancedModeToggled() {
        val newValue = !_advancedMode.value
        _advancedMode.value = newValue
        viewModelScope.launch {
            preferencesStore.saveAdvancedMode(newValue)
        }
        // If turning off advanced mode and current model is advanced-only,
        // reset to Best Match
        if (!newValue && _selectedModel.value.advanced) {
            onModelSelected(ForecastModel.BEST_MATCH)
        }
    }

    /**
     * Uses coarse GPS to detect the device's approximate location,
     * reverse-geocodes it to a city name, then loads weather.
     * Caller must ensure ACCESS_COARSE_LOCATION is granted first.
     */
    fun useDeviceLocation() {
        viewModelScope.launch {
            _uiState.value = WeatherUiState.Loading
            val loc = locationProvider.getLocation()
            if (loc == null) {
                _uiState.value = WeatherUiState.Error("Could not determine location")
                return@launch
            }
            val name = loc.cityName ?: "%.2f, %.2f".format(loc.latitude, loc.longitude)
            _searchQuery.value = name

            // Persist as last location
            preferencesStore.saveLastLocation(name, loc.latitude, loc.longitude)
            fetchWeather(name, loc.latitude, loc.longitude)
        }
    }

    fun toggleFavorite() {
        val name = currentLocationName ?: return
        val lat = currentLatitude ?: return
        val lon = currentLongitude ?: return

        viewModelScope.launch {
            if (_isCurrentFavorite.value) {
                preferencesStore.removeFavorite(lat, lon)
            } else {
                preferencesStore.addFavorite(name, lat, lon)
            }
        }
    }

    fun onFavoriteSelected(favorite: PreferencesStore.SavedLocation) {
        _isSearchActive.value = false
        _searchQuery.value = favorite.name
        _searchResults.value = emptyList()

        viewModelScope.launch {
            preferencesStore.saveLastLocation(favorite.name, favorite.latitude, favorite.longitude)
        }

        fetchWeather(favorite.name, favorite.latitude, favorite.longitude)
    }

    private fun updateFavoriteStatus() {
        val lat = currentLatitude
        val lon = currentLongitude
        _isCurrentFavorite.value = if (lat != null && lon != null) {
            _favorites.value.any { it.latitude == lat && it.longitude == lon }
        } else {
            false
        }
    }

    private fun fetchWeather(locationName: String, latitude: Double, longitude: Double) {
        // Track current location for model-switch re-fetches
        currentLocationName = locationName
        currentLatitude = latitude
        currentLongitude = longitude
        updateFavoriteStatus()

        // Fetch NWS alerts in parallel — non-blocking, non-critical
        viewModelScope.launch {
            _alerts.value = nwsRepository.getAlerts(latitude, longitude)
        }

        viewModelScope.launch {
            _uiState.value = WeatherUiState.Loading
            try {
                // Step 1: Fetch just the primary model — show results immediately
                val primaryWeather = weatherRepository.getPrimaryWeather(
                    latitude = latitude,
                    longitude = longitude,
                    model = _selectedModel.value,
                )
                _uiState.value = WeatherUiState.Success(
                    weather = primaryWeather,
                    locationName = locationName,
                )

                // Step 2: Fetch confidence models in the background and
                // enrich the already-displayed data when they arrive
                try {
                    val enriched = weatherRepository.enrichWithConfidence(
                        primaryWeather = primaryWeather,
                        latitude = latitude,
                        longitude = longitude,
                    )
                    // Only update if the user hasn't navigated away or changed location
                    if (currentLatitude == latitude &&
                        currentLongitude == longitude &&
                        _selectedModel.value == primaryWeather.model
                    ) {
                        _uiState.value = WeatherUiState.Success(
                            weather = enriched,
                            locationName = locationName,
                        )
                    }
                } catch (_: Exception) {
                    // Confidence enrichment is non-critical — primary data is already showing
                }
            } catch (e: Exception) {
                _uiState.value = WeatherUiState.Error(
                    e.message ?: "Unknown error fetching weather",
                )
            }
        }
    }
}
