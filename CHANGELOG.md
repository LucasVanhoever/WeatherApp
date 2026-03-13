# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- **NWS Alerts panel** — Active weather alerts from the National Weather Service now appear between the detail grid and today's summary. Shows each alert's short title (e.g. "Tornado Warning") with a severity-colored dot. Panel scrolls when there are multiple alerts. Tap any alert to open a bottom sheet with the full headline, description, severity/urgency/certainty chips. Alerts fetch in parallel with weather data and gracefully degrade to empty for non-US locations.
- **Radar screen v2 — multi-layer overlays + timeline scrubber** — Complete rewrite of the radar screen. Timeline scrubber replaces play/pause, letting you scrub from past radar observations through nowcast forecasts (as far as RainViewer provides). Layer picker chips toggle overlays: Radar (RainViewer, free), plus Temperature, Wind, Clouds, Pressure, and Precipitation overlays (OpenWeatherMap tiles, free API key required — set in `util/ApiKeys.kt`). "NOW" marker on the scrubber separates observed vs forecast frames. Proper Gson-based JSON parsing replaces fragile regex. Dark CartoDB base map, pinch-zoom, pan.
- **Debug mode: model comparison dialog** — When debug mode is active (bug icon at bottom of screen), tapping any hour in the day detail sheet opens a dialog showing every model's raw prediction for that hour (temp, wind, gusts, precip probability) plus the displayed value, alongside per-variable confidence scores and spreads.
- `modelHourlyData` field on `WeatherData` — stores raw per-model hourly predictions so the debug dialog can display them without additional API calls.
- `ModelComparisonDialog`, `ModelPredictionRow`, `ConfidenceRow` composables for the debug UI.
- Null-safe averaging helpers (`averageOrNull`, `averageDoubleOrNull`, `roundTo`) in `WeatherRepository`.

### Fixed
- **Critical: time misalignment in confidence calculations** — The primary model fetched with `past_days=1` (hourly data starts from yesterday) while confidence models used `getConfidenceData()` with no past_days (starts from today). Comparing by array index meant completely different hours were being compared, producing nonsensical spread values (e.g., ±100pp precip spread when all models agreed at 0%). All confidence and averaging functions now match by `date+time` string instead of array index.
- **Model averaging includes models that lack data** — Models like MET Norway that don't provide certain fields (precip probability, wind gusts, feels-like) had their missing values mapped to 0, dragging averages down. Now these fields are nullable in domain models (`HourlyForecast`, `DailyForecast`, `CurrentConditions`) and only non-null values are included in averages.
- **Unrounded averaged values** — Model Average mode produced long decimal values (e.g., UV index of 3.7142857142857144). All averaged values are now rounded appropriately (1 decimal for temps/wind, 2 for precipitation amounts, integers for percentages).
- **Fake zeros for missing data** — Selecting a model that doesn't support a variable (e.g., ECMWF humidity, MET Norway precip probability) showed "0" instead of indicating missing data. UI now shows "No data" in detail grid cells and "—" in tables/inline values for null fields.

### Removed
- Bottom navigation bar — Learn is now accessed via a book icon next to the search bar that scrolls with content instead of being fixed on screen

### Changed
- **Progressive weather loading** — Primary model data now displays immediately while confidence models (GFS, ECMWF, ICON comparison) load in the background. Reduces time-to-first-temperature significantly. Confidence scores and model comparison data appear seamlessly once ready. `WeatherRepository.getWeather()` split into `getPrimaryWeather()` (fast, single model) and `enrichWithConfidence()` (background, multi-model). Model Average mode is unchanged since it inherently requires all models.
- **Learn button moved below search bar** — Search bar now spans the full width of the screen. Learn icon sits in a tab row underneath, leaving room for additional tab icons in the future.
- `CurrentConditions` — `humidity`, `windGusts`, `pressure`, `cloudCover`, `visibility`, `uvIndex`, `dewPoint` are now nullable (`Int?`/`Double?`).
- `HourlyForecast` — `feelsLike`, `precipitationProbability`, `precipitation`, `windGusts` are now nullable.
- `DailyForecast` — `feelsLikeHigh`, `feelsLikeLow`, `precipitationSum`, `precipitationProbability`, `windGustsMax`, `uvIndexMax` are now nullable.
- `WeatherRepository` mapping functions (`mapCurrentConditions`, `synthesizeCurrentFromHourly`, `mapHourlyForecast`, `mapDailyAtIndex`) now pass through nulls instead of defaulting to 0.
- `computeHourlyConfidence` and `computeDailyConfidence` now match forecasts by date/time key instead of array index and skip null values when computing spreads.
- `averageHourlyForecasts`, `averageDailyForecasts`, `averageCurrentConditions` now use time/date-based matching and exclude null values per-variable.
- `DayDetailSheet` and `HourlyDetailRow` accept debug mode params; rows are clickable in debug mode.
