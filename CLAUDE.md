# Weather App — Claude Code Project Guide

## Project Overview

Ad-free Android weather app. Fetches free weather data (Open-Meteo, NWS, RainViewer, NOAA) and displays it cleanly. No ads, no tracking, no bloat.

- **Package:** `com.lucasvanhoever.weather`
- **Planning doc:** `docs/goals.md` — full feature spec, data sources, architecture notes, build order

## Developer Context

- Solo developer, embedded/FPGA background, first Android/Kotlin project
- VS Code + Claude Code for writing code, Android Studio for building/emulator/device testing
- Learning project — prioritize working code and understanding over perfection
- When explaining decisions, briefly note *why* (helps the dev learn the ecosystem)

## Tech Stack

| Component | Choice |
|---|---|
| Language | Kotlin 2.2.10 |
| Min/Target SDK | 36 (Android 16) |
| UI | Jetpack Compose + Material 3 |
| Build | Gradle Kotlin DSL, version catalog (`gradle/libs.versions.toml`) |
| Architecture | MVVM (ViewModel + StateFlow + Compose) |
| HTTP | Retrofit or Ktor (TBD) |
| Local DB | Room |
| Background work | WorkManager |
| DI | Hilt (keep simple) |
| Async | Kotlin Coroutines + Flow |
| Navigation | Jetpack Navigation Compose |
| Widget | Glance (Compose-based widgets) |

## Build & Run

```bash
# Build debug APK (run from project root)
./gradlew assembleDebug

# Run unit tests
./gradlew test

# Run instrumented tests (requires emulator/device)
./gradlew connectedAndroidTest

# Clean build
./gradlew clean assembleDebug

# Check for build issues without full build
./gradlew compileDebugKotlin
```

Note: Full builds and emulator testing happen in Android Studio. Claude Code handles code generation and file editing.

## Project Structure

```
app/src/main/java/com/lucasvanhoever/weather/
├── data/
│   ├── api/            # Retrofit/Ktor service interfaces + DTOs
│   ├── db/             # Room database, DAOs, entities
│   ├── repository/     # Repository per data source
│   └── model/          # Domain data classes
├── ui/
│   ├── theme/          # Material 3 theme (Colors, Type, Theme)
│   ├── main/           # Main weather screen
│   ├── alerts/         # NWS alerts
│   ├── forecast/       # Hourly + daily forecasts
│   ├── radar/          # Radar/map (v2)
│   ├── climate/        # Climate trends (v2)
│   ├── tornado/        # Tornado alert mode (v2)
│   ├── settings/       # Settings screen
│   └── widget/         # Home screen widget
├── location/           # Location services + permissions
├── notifications/      # Push notifications for severe alerts
└── util/               # Extensions, constants, helpers
```

## Kotlin Style Conventions

Follow standard Kotlin and Android conventions:

- **Naming:** `PascalCase` for classes/interfaces/objects, `camelCase` for functions/properties/variables, `SCREAMING_SNAKE_CASE` for constants
- **Files:** One top-level class per file, filename matches class name. Data classes and sealed classes can share a file when tightly related
- **Compose:** Composable functions use `PascalCase` (they act like UI components). State hoisting — push state up, events down. Preview functions suffixed with `Preview`
- **Coroutines:** Use `viewModelScope` in ViewModels, `withContext(Dispatchers.IO)` for network/disk. Never block the main thread
- **Null safety:** Prefer non-null types. Use `?.let {}` over null checks when it reads cleaner. Avoid `!!` — if you need it, something is wrong
- **Data classes:** Use for API responses, DB entities, and UI state. Immutable by default (`val` over `var`)
- **Trailing commas:** Use them in parameter lists, it makes diffs cleaner
- **Imports:** No wildcard imports

## Architecture Patterns

- **Repository pattern:** Each data source (Open-Meteo, NWS, RainViewer, NOAA) gets its own repository class that abstracts API/DB access
- **ViewModel:** Holds `StateFlow<UiState>` that Compose screens collect. No Android framework references in ViewModels (keeps them testable)
- **Sealed classes/interfaces:** Use for UI state (`Loading`, `Success`, `Error`) and navigation events
- **Single Activity:** One `MainActivity`, all screens are Compose destinations via Navigation Compose

## Data Sources

| Source | Base URL | Auth | Used For |
|---|---|---|---|
| Open-Meteo | `https://api.open-meteo.com/v1/forecast` | None | Current conditions, hourly/daily forecasts |
| NWS | `https://api.weather.gov` | User-Agent header only | Alerts, watches, warnings |
| RainViewer | `https://www.rainviewer.com/api.html` | None | Radar tiles, precipitation maps (v2) |
| NOAA Climate | TBD | TBD | Historical data, trends (v2) |

## Key Decisions

- **Dark mode by default** — clean modern Material 3 dark theme
- **Coarse location** — city-level is fine for weather, don't request fine location unless tornado mode
- **Cache-first** — show cached data immediately on app open, refresh in background
- **Notifications only for life-threatening events** — tornado warnings, not thunderstorm watches
- **No splash screen** — show real content as fast as possible

## Dependencies

All dependencies go through the version catalog at `gradle/libs.versions.toml`. When adding new libraries:
1. Add the version to `[versions]`
2. Add the library to `[libraries]`
3. Reference in `app/build.gradle.kts` as `libs.library.name`

## Education System

Interactive HTML education files live in `education/`. These are NOT auto-generated — the developer runs `/educate` manually when they want to understand a file.

- **`/educate <file-path>`** — generates an interactive HTML education page for the given file
- **`/educate all`** — generates education pages for all recently changed files
- **Hub:** `education/INDEX.html` — landing page with links to all education files
- **Intro:** `education/kotlin-intro.html` — Kotlin language primer for embedded engineers
- Education files mirror the project structure (e.g., `education/app/.../MainActivity.html` for `app/.../MainActivity.kt`)
- Skill definition: `.claude/skills/educate/SKILL.md`

## Changelog

**MANDATORY:** After every code change, update `CHANGELOG.md` in the project root. Follow [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) format. Add entries under `## [Unreleased]` in the appropriate subsection (Added/Changed/Fixed/Removed). See `.claude/skills/changelog/SKILL.md` for full instructions.

This is non-negotiable — no code change is complete until the changelog is updated.

## What NOT To Do

- Don't add analytics, tracking, or ad SDKs
- Don't over-engineer — this is a learning project, keep it approachable
- Don't create abstractions for things that only happen once
- Don't add features beyond what's being worked on in the current step
- Don't auto-run `/educate` — only run when the developer explicitly invokes it
