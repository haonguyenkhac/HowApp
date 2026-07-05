# Project Brief — HowAPP

> Auto-generated from codebase analysis (no manual brief was provided). Please review and correct.

## Business Overview

HowAPP ("Đạo Hữu Tu Tiên" / cultivation companion) is a single-user Android app that gamifies personal health data as a **Xianxia (Chinese cultivation fantasy) RPG**. It reads real biometric data (steps, heart rate, sleep, SpO2, calories, stress proxy) from **Google Health Connect** and converts it into RPG progression: EXP, 10 character stats (STR/DEX/CON/INT/WIS/WIL/CHA/LUK/PER/RES), five-element "Qi" (Ngũ Hành: Fire/Water/Wood/Metal/Earth), Yin/Yang energy balance, a cultivation "path" (Orthodox/Demonic/Chaos), and level-based "realms" with an in-app breakthrough ("Tribulation") mini-game.

There is no backend/server component — this is a fully local, offline-first single-Activity Android app persisting state in `SharedPreferences`.

## System's Position

Standalone consumer mobile app. It does not belong to a larger microservice ecosystem; it is a personal side/hobby project. It integrates with:
- **Google Health Connect** (primary data source for health metrics)
- **Open-Meteo public weather API** (`api.open-meteo.com`, no key) for ambient weather → Qi-element flavor
- Optional **Bluetooth LE** direct connection to a wearable/smart bracelet as an alternate sync path (experimental, partially implemented)

## Core Business Functions

- Sync real health data (Health Connect or BLE) into "cultivation" progress on a manual button tap or a 15-minute periodic WorkManager job
- Convert hourly step deltas + weather + time-of-day into elemental Qi and stat gains, using per-hour absorption logic so re-syncs don't double count
- Track and display 10 RPG stats, HP/MP/SP vitality bars, active "buffs" derived from today's health thresholds
- Level up via EXP threshold; on reaching 100%, trigger a "Tribulation" (breakthrough) event with path-dependent success odds
- Show historical stats (day/week/month/year) for steps, heart rate, SpO2, stress proxy, sleep, and Qi accumulation
- Admin/debug panel to force stats, EXP, buffs, and path for testing without waiting on real health data
- "Rebirth" (Luân Hồi): wipe and recompute character build from the last 30 days of Health Connect history

## Upstream/Downstream Integrations

- **Upstream (data sources):** Health Connect API, Open-Meteo weather API, Bluetooth GATT (wearable device), device SharedPreferences (local persistence)
- **Downstream (data consumers):** None external — all consumption is within the app UI (Jetpack Compose screens)

## Supporting Infrastructure

- Gradle/Kotlin Android app, single `:app` module, no CI config present, no backend/API server, no database beyond SharedPreferences.
