# PROJECT_GOALS.md — Weather App

## Why This Exists

Weather.com and every major weather app are ad delivery platforms that occasionally show weather data. The actual weather information comes from free government APIs (NOAA, NWS) and free open-source services (Open-Meteo). This app exists to present that free data in a clean, fast, ad-free interface. No tracking, no analytics SDKs, no bloat. Fetch JSON, draw weather. That's it.

---

## Project Context

- **Developer background:** Embedded/FPGA engineer (GNSS, RF, signal processing). No prior Android, web, or mobile dev experience. Learning as we go.
- **Development workflow:** VS Code with Claude Code extension for writing code. Android Studio for building, emulator testing, and deploying to device.
- **This is a learning project first.** If it becomes a real product later, it will be rebuilt properly. For now, prioritize getting it working and understanding the stack.

---

## Technical Foundation

| Setting | Value |
|---|---|
| Package name | `com.lucasvanhoever.weather` |
| Min SDK | Android 16 (latest — only needs to run on developer's device) |
| Language | Kotlin |
| UI framework | Jetpack Compose |
| Build config | Kotlin DSL (`build.gradle.kts`) |
| Architecture | MVVM — ViewModel holds state, Compose UI observes, repository layer fetches data |

---

## Data Sources (All Free, No API Keys Required Unless Noted)

### Open-Meteo (Primary Forecast)
- **What:** Current conditions, hourly forecast, 16-day daily forecast, historical weather data
- **URL:** `https://api.open-meteo.com/v1/forecast`
- **Auth:** None
- **Limits:** Free for non-commercial use
- **Use for:** Temperature, wind, humidity, feels-like, conditions, sunrise/sunset, hourly/daily forecasts

### NWS API (Alerts + US Weather)
- **What:** Active watches, warnings, advisories with full detail text
- **URL:** `https://api.weather.gov`
- **Auth:** None (requests a User-Agent header, that's it)
- **Use for:** Severe weather alerts, tornado warnings, shelter-in-place events

### RainViewer (Radar + Precipitation Maps)
- **What:** Radar tile overlays, precipitation/cloud maps
- **URL:** `https://www.rainviewer.com/api.html`
- **Auth:** None
- **Use for:** Radar imagery, rain mapping, fog mapping, general weather visualization layers

### NOAA Climate Data (Historical)
- **What:** Decades of historical weather records
- **Use for:** Climate trends tab, historical averages, year-over-year comparisons
- **Storage strategy:** Pull from API once, store locally in a database. Don't re-fetch historical data that won't change.

---

## V1 — Core App (Day One Target)

### Main Screen
Front and center, no scrolling required to see the essentials:
- **Current temperature** (largest element on screen)
- **Feels-like temperature**
- **Conditions** (sunny, cloudy, rain, etc. with icon)
- **Wind speed + direction**
- **Humidity**
- **Active NWS alerts** (if any, prominently displayed)

This screen should load fast and show real data within a second of opening the app. No splash screens, no loading animations that exist for branding purposes. Show cached data immediately, refresh in background.

### Home Screen Widget
Designed to take up roughly 1/3 of the phone screen. Dense with useful info:
- Current temperature
- Wind speed
- Humidity
- High/low temperature for today
- High/low for yesterday and tomorrow (context for "is today unusual?")
- Sunrise and sunset times
- Expected time of daily high temperature (e.g., "High of 78° at 3 PM")

If this is too much info for the widget real estate, trim based on what actually fits. Start ambitious, cut what looks cluttered.

### Alerts
- **In-app:** Show all active NWS alerts for current location
- **Push notifications:** ONLY for shelter-in-place severity events (tornado warning, etc.). Not blizzards, not thunderstorm watches. Only "you might die if you don't act" events.
- Rationale: Phone already buzzes for lesser alerts via wireless emergency alerts. This app's notifications should mean "stop everything and look at this."

### Settings
- Dark mode (on by default, clean modern style)
- Metric / Imperial toggle (default to US standard: °F, mph, inches)
- Saved locations manager (unlimited locations, searchable)

### Location Handling
- Use Android approximate (coarse) location permission by default — city-level is fine for weather
- Support saving named locations (home, family, travel destinations, etc.)
- Saved locations list is unlimited and user-managed
- Can check weather for any saved location from within the app
- **Location search:** Uses Open-Meteo Geocoding API for city lookup with autocomplete
- **Search ranking (current):** Results sorted by population (highest first)
- **Search ranking (future improvement):** Weight results by distance from user's current GPS location first, then population second. This solves the "Fargo problem" — if you're in Oklahoma, Fargo OK (pop 375) should rank above Fargo ND (pop 118k). Requires coarse location permission to be granted first, so this gets wired in when GPS flow is built.

### Offline Behavior
- Cache last fetched data locally
- When offline, display cached data with a visible indicator showing offline status and timestamp of last successful data pull
- When connectivity returns, refresh automatically

---

## V2+ — Extended Features (Post Day-One)

### 10-Day Forecast
- Daily high/low, conditions, precipitation chance, wind
- Tap a day to expand to hourly breakdown for that day
- **Model confidence indicator:** Query multiple forecast models (GFS, ECMWF, ICON, GEM, etc.) for the same location and timeframe. When all models agree (e.g., 100% chance of snow across every model), show high confidence. When models diverge (GFS says rain, ECMWF says snow), show lower confidence. Display as a simple confidence percentage or visual indicator next to each day's forecast. This gives the user a gut-check: "every model agrees it's going to snow Tuesday" vs "models are split on Thursday, take the forecast with a grain of salt"

### Hourly Forecast
- Next 24-48 hours, scrollable
- Temperature, conditions, wind, precipitation probability

### Previous Day Weather
- What actually happened yesterday (useful for "was it really that cold?" verification)

### Radar & Weather Mapping
This is a priority feature but needs to be smooth and responsive — better to ship it polished in v2 than janky in v1:
- Animated radar loop (precipitation)
- Rain mapping overlay
- Fog mapping overlay
- Cloud cover overlay
- Layered on a real map (OpenStreetMap or similar)
- Smooth pan/zoom, not laggy tile loading
- This is the foundation that the tornado alert mode builds on

### Climate Tracker Tab
The "am I crazy or has it been really warm lately?" feature:
- Pull historical data from NOAA for the user's location
- Plot average temperature over years — see macro trends
- Compare current week/month to historical averages
- Support precipitation, snowfall, wind patterns — all available data
- The user loves data. Go deep. Charts, trends, anomaly detection, seasonal comparisons.
- Historical data gets pulled from API once and stored locally. Don't re-fetch what won't change.

### Tornado Alert Mode
Triggered when NWS issues a tornado warning or watch for the user's area. This becomes a dedicated screen/experience:

- **Radar:** Full-screen radar centered on user's location
- **Tornado tracking:** If location/path of tornado is known, show a dot with direction of travel arrow and projected path
- **Path visualization:** Standard tornado path boxes/polygons from NWS data
- **Proximity detection:** App requests temporary high-precision (fine) location permission. If user is in the projected path, display an unmistakable urgent "TAKE COVER NOW" warning
- **Storm info:** Category/severity (EF scale if estimated), estimated size, speed of travel
- **News feed:** Aggregated relevant information — NWS bulletins, any available real-time data about the event
- **Goal:** Everything you need to understand the path of the tornado and make a survival decision, on one screen, updated in real-time

### Commute-Aware Weather (Smart Icons & Alerts)
This is the "show me weather that matters" system. Most weather apps treat every hour equally — this app should understand *when you're outside* and filter accordingly.

**Core concept:** User sets a weekly schedule of time windows they care about (commute, outdoor activities, etc.). Weather icons and alerts are driven by what happens *during those windows*, not across the full 24-hour day.

**Schedule system:**
- Per-day-of-week time windows (e.g., Mon-Fri: 8-9am, 4:30-5:30pm; Sat: 10am-2pm; Sun: off)
- Multiple windows per day allowed
- Stored locally on device (DataStore or Room), never leaves the phone
- If no schedule is set, falls back to probability-threshold icon logic

**Icon logic (when schedule is active):**
- Daily forecast icon reflects weather *during scheduled hours only*
- If Monday is sunny all day but blizzard at 5pm commute → show snow icon
- Show a "travel impact" flag when any scheduled hour has significant precip/ice
- In the hourly scroll, subtly highlight scheduled hours so your eyes find them faster

**Nuance to handle later:**
- Cascading hazards: rain at 10pm → freeze overnight → ice at 5pm commute = flag even though the rain itself doesn't overlap your schedule
- Intensity matters: light drizzle at commute time ≠ heavy snow at commute time. Don't cry wolf.
- Indoor workers: "I don't have windows, I don't care about 3pm rain" — the schedule inherently handles this, only flag weather during outdoor windows
- Road conditions: freezing rain followed by sub-freezing temps should flag even if the precip stops before your drive

**Data storage:**
- All schedule/preference data is local-only (DataStore for simple prefs, Room if schema gets complex)
- No external server, no sync — this is per-phone personal info
- Cache weather responses locally for offline use

### Multi-Model Forecasting & Data Source Switcher
The app queries multiple free forecast models via Open-Meteo and lets the user choose which one(s) to use. This is the "which model do you trust?" feature that weather nerds love.

**Available models (all free via Open-Meteo, same query params, different endpoints):**

| Model | Source | Endpoint | Resolution | Strength |
|---|---|---|---|---|
| **GFS** | NOAA (US) | `/v1/gfs` | 0.25° / hourly | Workhorse US global model, 16-day |
| **ECMWF (IFS)** | European Centre | `/v1/ecmwf` | 0.1° / hourly | Generally considered the best global model |
| **HRRR** | NOAA (US) | `/v1/hrrr` | 3km / 15-min | Best short-term (18hr), amazing for convective storms |
| **ICON** | DWD (Germany) | `/v1/dwd-icon` | 0.125° | Strong European coverage, good globally |
| **GEM** | Environment Canada | `/v1/gem` | 0.25° | Good North American model |
| **JMA** | Japan Met Agency | `/v1/jma` | 0.05° | Best Asian-Pacific coverage |
| **MET Norway** | Norwegian Met | `/v1/metno` | 1km | Extremely high-res for Scandinavia |
| **NBM** | NOAA Blend | `/v1/nbm` | 0.25° | Blends multiple models — often most accurate for US |
| **ARPEGE** | Météo-France | `/v1/meteofrance` | 0.1° | Strong European model |

**User-facing features:**
- **Data source picker in Settings:** Choose a primary forecast model (default: Open-Meteo's own best-match blend). Clean, modern UI — not buried in a debug menu
- **Model comparison view:** Select 2+ models and overlay their predictions on one chart. See where GFS and ECMWF agree vs diverge for the next 10 days. Spaghetti-plot style for temperature, precip probability, wind
- **Feeds into confidence scoring:** The 10-day forecast confidence indicator is powered by querying multiple models and measuring agreement (see 10-Day Forecast section above)

**Implementation note:** All Open-Meteo model endpoints use the same request/response schema — the API client just needs to swap the base path. Minimal code duplication.

### Future Considerations
- Possible Play Store release ($25 one-time developer fee)
- Possible donation model (not ad-supported, ever)
- If published: will want to rebuild with production-quality architecture, proper testing, CI/CD
- iOS version would require a Mac + $99/year Apple Developer account — not currently planned

---

## Design Principles

1. **No ads. Ever.** The entire reason this app exists.
2. **Performance is a feature.** No bloated dependencies. The app should feel instant. If weather.com takes 8 seconds to show you the temperature behind 3 interstitial ads, this app shows it in under 1 second.
3. **Data density over whitespace.** The user is an engineer who loves data. Don't hide information behind taps and expandable sections unless the screen is genuinely full. Show numbers.
4. **Dark mode, modern, clean.** Standard Material Design 3 dark theme as starting point. Will iterate on visual style over time.
5. **Honest about data freshness.** Always show when data was last updated. Never present stale data as current without indicating it.
6. **Free data, free app.** Every data source is free for non-commercial use. No API keys required for core functionality (Open-Meteo, NWS, RainViewer).

---

## Architecture Notes for Claude Code

- Use Retrofit or Ktor for HTTP clients to each API
- Use Room (SQLite wrapper) for local storage of historical climate data and cached forecasts
- Use WorkManager for background widget refresh and periodic data fetches
- Use Kotlin coroutines for async operations (API calls, database reads)
- ViewModels hold UI state, Compose screens observe via StateFlow or similar
- Repository pattern: each data source gets a repository that abstracts the API/database layer
- Widget uses AppWidgetProvider + RemoteViews (Compose Glance if stable enough on Android 16)
- Navigation: Jetpack Navigation Compose for moving between screens
- Dependency injection: Hilt or manual DI — keep it simple

---

## File Structure Suggestion

```
com.lucasvanhoever.weather/
├── data/
│   ├── api/            # Retrofit/Ktor service interfaces
│   ├── db/             # Room database, DAOs, entities
│   ├── repository/     # Repository classes per data source
│   └── model/          # Data classes for weather, alerts, forecasts
├── ui/
│   ├── theme/          # Colors, typography, Material theme
│   ├── main/           # Main weather screen
│   ├── alerts/         # NWS alerts screen
│   ├── forecast/       # 10-day, hourly forecast screens
│   ├── radar/          # Radar/map screen
│   ├── climate/        # Climate trends tab
│   ├── tornado/        # Tornado alert mode
│   ├── settings/       # Settings screen
│   └── widget/         # Home screen widget
├── location/           # Location manager, permissions handling
├── notifications/      # Push notification logic for severe alerts
└── util/               # Constants, extensions, helpers
```

---

## Build Order (Suggested)

1. **Data layer first:** Open-Meteo client + NWS alerts client. Confirm you can fetch and parse weather data.
2. **Main screen:** Display current conditions from real API data. This is the "it works" moment.
3. **Location:** Add GPS permission flow, fetch weather for actual location instead of hardcoded coords.
4. **Alerts screen:** Display active NWS alerts with full detail text.
5. **Widget:** Home screen widget with current conditions. Start this early — widget dev has quirks.
6. **Settings:** Dark mode toggle, units toggle, saved locations.
7. **Forecast screens:** 10-day and hourly views.
8. **Radar/mapping:** RainViewer integration with map overlays.
9. **Climate tracker:** NOAA historical data, charting, trends.
10. **Tornado alert mode:** The capstone feature. Builds on radar + alerts infrastructure.

---

## Debug Mode

Activated by tapping the app version number 7 times in Settings (same pattern as Android's developer options). Only available in debug builds (`BuildConfig.DEBUG`). Not for end users — this is for the developer and friends who want to poke at internals.

### Test Location
- **Search trigger:** Typing "TEST" in the location search returns a fake city: **Test, Test, Testland** with a population of 1 billion (always sorts to the top)
- **Synthetic weather data:** Selecting this location generates weather data that covers **every possible weather condition** the app can display — sun, clouds, rain, snow, sleet, freezing rain, fog, thunderstorms, hail, tornado warning, extreme heat, extreme cold, wind advisory, etc.
- **Randomize button:** A visible button on the main screen (only for this location) that regenerates all weather values randomly, cycling through all icon states, alert types, and edge cases
- **Purpose:** Visually verify every icon, condition label, alert banner, and UI state without waiting for real weather events

### Debug Tools
- **Raw API response viewer:** See the actual JSON coming back from any data source
- **Cache controls:** Force refresh, clear cache, view cache age per data source
- **Model response diff:** Side-by-side raw comparison of what different models returned for the same query
- **Network logger:** See all outgoing API requests and response times

---

*Last updated: March 12, 2026*
*This is a living document. Update as features are added, priorities shift, or new ideas emerge.*