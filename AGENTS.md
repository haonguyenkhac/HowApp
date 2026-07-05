# AGENTS.md

## Project Overview

HowAPP is a single-user Android app (Kotlin + Jetpack Compose) that turns real health data from Google Health Connect into a Xianxia-style cultivation RPG — steps, sleep, heart rate, and SpO2 become EXP, ten character stats, five-element Qi, and a branching cultivation path (Orthodox/Demonic/Chaos) with level-up "Tribulation" events. It is fully local/offline (SharedPreferences only), with an optional Bluetooth LE sync path and ambient weather flavor from Open-Meteo.

## Memory Bank

This project maintains a `.memory-bank/` directory with documentation for AI agents:

- [brief.md](.memory-bank/brief.md) - Project foundation, core requirements and goals
- [product.md](.memory-bank/product.md) - Purpose, problems solved, user experience
- [context.md](.memory-bank/context.md) - Current state, recent changes, next steps
- [architecture.md](.memory-bank/architecture.md) - System design, patterns, flows
- [tech.md](.memory-bank/tech.md) - Tech stack, dependencies, dev commands

**Start here**: Read `brief.md` first, then load other files as needed for your task.

## Conventions

- Single `CultivationViewModel` with one `MutableStateFlow<CultivationUiState>`; all mutations go through `_uiState.value = _uiState.value.copy(...)`. Do not introduce parallel state holders — add fields to `CultivationUiState`.
- All persistence is `SharedPreferences` ("CultivationPrefs") with key naming conventions: `STAT_<CODE>` (e.g. `STAT_STR`), `REAL_<METRIC>` (raw health data), `ACCUMULATED_QI_<QiType>`, `DAILY_QI_<yyyy-MM-dd>_<QiType>`, `HOURLY_STEPS_<hour>`. Follow these conventions for any new persisted field.
- Composables are grouped by topic in a handful of files (`TabsContent.kt`, `DetailScreens.kt`, `Components.kt`, `EffectsLibrary.kt`) rather than one file per composable — follow the existing file's topic when adding a new screen/widget.
- UI strings are in Vietnamese with cultivation-themed flavor text (e.g., "Vận Công Luyện Khí", "Thiên địa bình lặng..."); match this tone and language for any new user-facing text.
- Any Health Connect, Bluetooth, or network call must be wrapped in try/catch returning null/empty defaults — the app must never crash on missing permissions, unavailable hardware, or network failure.
- No test suite exists yet beyond Android Studio's default templates; there is no established test-writing convention to follow, but `CultivationUtils`, `RealmSystem`, and the delta-calculation logic in `CultivationViewModel.processRpgCultivationWithHistory` are the most valuable/testable pure logic if adding coverage.
