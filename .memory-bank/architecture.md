# Architecture — HowAPP

## System Architecture

Single-Activity Android app using Jetpack Compose, following a light MVVM pattern with one root ViewModel holding a flat UI state, and no repository/DI layer — data access classes (`HealthManager`, `BleManager`) are constructed directly in `MainActivity` and injected into the ViewModel via a manual `ViewModelProvider.Factory`.

```
MainActivity (Activity host, permission/BT/HealthConnect bootstrap, WorkManager scheduling)
        │
        ▼
CultivationViewModel (single StateFlow<CultivationUiState>, all business logic)
        │                                   │
        ▼                                   ▼
HealthManager (Health Connect +      BleManager (Bluetooth LE scan/
Open-Meteo weather client)           connect/GATT auth-key write)
        │
        ▼
SharedPreferences ("CultivationPrefs") ── persisted RPG state, no DB

CultivationScreen (Compose root)
   ├─ TabTuLuyen / TabCanhGioi / TabTuiDo / TabCaiDat   (TabsContent.kt)
   ├─ Detail screens (HeartRate/Sleep/SpO2/Stress/Qi/Realm/History)  (DetailScreens.kt)
   ├─ Shared widgets (cards, bars, nav)                  (Components.kt)
   ├─ Particle/shader effects                            (EffectsLibrary.kt)
   └─ LibGDX-backed central visualization                (gdx/*, GdxComposeView.kt)
```

Background sync path runs independently of the UI:

```
WorkManager (15-min PeriodicWorkRequest, network-connected constraint)
        │
        ▼
SyncWorker (CoroutineWorker) → HealthManager.fetchHealthData() → SharedPreferences (REAL_* keys)
```

Note: `SyncWorker` writes raw `REAL_*` fields directly to prefs but does **not** run the RPG stat/Qi conversion logic (`processRpgCultivationWithHistory`) — that only happens when the ViewModel's `triggerSync()` runs in the foreground. The background worker keeps raw health numbers fresh; actual cultivation progress is computed on next app open/manual sync.

## Core Architectural Patterns

### 1. Single flat UI state (StateFlow + data class `copy`)
- **Location:** `viewmodel/CultivationViewModel.kt`
- **Key files:** `CultivationViewModel.kt` (defines `CultivationUiState`, ~90 fields)
- **Pattern:** One `MutableStateFlow<CultivationUiState>` for the entire app; every mutation is `_uiState.value = _uiState.value.copy(...)`. All Compose screens read via `viewModel.uiState.collectAsState()`.
- **Design principle:** Simplicity over modularity — appropriate for a single-user, single-screen-tree app; avoids the overhead of multiple ViewModels/reducers, at the cost of one large state class.

### 2. SharedPreferences as the only persistence layer
- **Location:** `data/SyncWorker.kt`, `viewmodel/CultivationViewModel.kt` (`loadDataFromPrefs`, `saveAllDataToPrefs`)
- **Pattern:** Every RPG stat, energy value, and daily/hourly snapshot is a discrete `SharedPreferences` key. Keys are namespaced by convention (`STAT_<CODE>`, `REAL_<METRIC>`, `ACCUMULATED_QI_<Type>`, `DAILY_QI_<yyyy-MM-dd>_<Type>`, `HOURLY_STEPS_<hour>`).
- **Example:**
  ```kotlin
  prefs.edit().putFloat("STAT_STR", s.statSTR).apply()
  ```
- **Design principle:** No schema migrations needed for a key/value store; trades query-ability (e.g., can't easily range-query "last 90 days of Qi") for simplicity — mitigated by `estimateQiHistoryFromSteps` falling back to deriving history from step buckets when explicit daily snapshots are missing.

### 3. Hourly-delta absorption to prevent double-counting
- **Location:** `viewmodel/CultivationViewModel.kt` → `processRpgCultivationWithHistory`
- **Pattern:** For each Health-Connect-reported hour bucket, compare against the last stored value for that hour (`HOURLY_STEPS_<hour>`), take only the positive delta, and reset all 24 buckets when the calendar day rolls over (`isNewDay`).
- **Design principle:** Idempotent-ish sync — repeated syncs within the same hour before new steps occur produce zero reward, preventing exploit/double-award from spamming the sync button.

### 4. Path-based theming and gameplay branching
- **Location:** `viewmodel/CultivationViewModel.kt` → `updateCultivationPath()`; consumed throughout `ui/TabsContent.kt`, `ui/DetailScreens.kt`, `ui/Components.kt`
- **Pattern:** A pure function of accumulated Yin/Yang energy + current stress/sleep decides `CultivationPath` (ORTHODOX/DEMONIC/CHAOS), which UI layers key their theme color (`OrthodoxColor`/`DemonicColor`/`ChaosColor`) and gameplay modifiers (EXP multiplier, Tribulation success chance) off of.
- **Design principle:** Single source of truth for "which build is the player on" avoids scattering path-conditional logic; every consumer does `when(uiState.currentPath) { ... }`.

### 5. Graceful hardware/permission degradation
- **Location:** `data/HealthManager.kt`, `data/BleManager.kt`, `MainActivity.kt`
- **Pattern:** Every Health Connect/BLE/network call is wrapped in try/catch returning `null`/empty defaults rather than propagating exceptions; UI renders "--" or an explicit permission/install CTA instead of crashing.
- **Design principle:** The app must never crash due to missing Health Connect, denied permissions, or unavailable Bluetooth — these are expected states, not error states.

## Critical Implementation Paths

### A. Foreground manual sync → RPG progression
```
User taps "Vận Công Luyện Khí" (TuLuyenButtonArea)
  → CultivationViewModel.triggerSync()
    → (if syncMode == 0) syncHealthConnectData()
      → HealthManager.fetchHealthData() + fetchHourlySteps() + fetchHourlySPO2() + fetchHourlyStress()
      → processRpgCultivationWithHistory(hourlySteps, result)
          → for each hour: delta steps → CultivationUtils.determineQiType(hour, weather) → absorbedQi + stat deltas
          → sleep/SpO2/heart-rate/stress bonuses layered on top
          → expMultiplier = 3.0 if path == DEMONIC else 1.0
          → updateVitalityStats() (HP/MP/SP from CON/INT/spo2/sleep/stress)
          → updateActiveBuffs() (BuffType set from today's thresholds)
          → updateCultivationPath() (re-evaluate Yin/Yang balance)
          → saveAllDataToPrefs()
  → uiState updated → CultivationReportDialog shown with per-element Qi gained
```

### B. Level-up / Tribulation (breakthrough)
```
totalExp >= expGoal (expGoal = level² × 100)
  → TabCanhGioi shows "ĐỘ KIẾP" FAB
  → user taps → startTribulation() → showTribulation = true
  → TribulationScreen (full-screen modal) → user taps "NGHỊCH THIÊN CẢI MỆNH"
  → resolveTribulation():
      ORTHODOX  → always succeeds
      DEMONIC   → 40% success
      CHAOS     → 25% success
      success: level += 1, totalExp resets to 0, statCON += 1.0
      failure:  statCON -= 0.5 (floored at 10)
  → saveAllDataToPrefs()
```

### C. Background periodic sync (data freshness only)
```
WorkManager fires SyncWorker every 15 min (network required)
  → HealthConnectClient.getSdkStatus() check
  → HealthManager.fetchHealthData() (may throw SecurityException on Android 14+ if background-read permission missing → caught, logged, no crash)
  → writes REAL_* keys directly to SharedPreferences (steps/HR/calories/SpO2/distance/elevation/sleep/exercise/speed)
  → does NOT run RPG conversion — that happens next time the ViewModel loads/syncs in foreground
```

### D. Rebirth (full recompute from 30-day history)
```
User confirms "LUÂN HỒI CHUYỂN KIẾP" dialog
  → performRebirth()
    → HealthManager.fetchHistoricalSummary(30)  [30-day aggregate via Health Connect]
    → derive level from sqrt(steps × 0.05), stats from calories/steps/sleep ratios
    → reset Yin/Yang to 0, redistribute accumulated Qi evenly across 5 elements
    → clear all HOURLY_STEPS_* buckets, set LAST_SYNC_DATE = today
    → saveAllDataToPrefs()
```

## Data Flow Architecture

- **Persistence:** Single `SharedPreferences` file (`"CultivationPrefs"`, `MODE_PRIVATE`) — no relational or NoSQL database. Effectively a flat key/value document.
- **Caching:** `HealthManager.cachedHourlyWeather` is an in-memory `Map<Int, WeatherInfo>` populated by a best-effort fetch from Open-Meteo; falls back to a static heuristic (`getWeatherForHour`) keyed only by hour-of-day when the network call fails or hasn't run yet.
- **No database relationships** — all "history" is either (a) explicit per-day/per-hour prefs keys, or (b) re-derived on demand from Health Connect's own aggregation APIs (`aggregateGroupByPeriod`, `aggregateGroupByDuration`).

```
Health Connect ─┬─> HealthManager ─> HealthDataResult ─┬─> CultivationViewModel (stat math)
                │                                       └─> SharedPreferences (raw REAL_* mirror)
Open-Meteo API ─┘
Bluetooth GATT ──> BleManager ──> connection state / discovered devices (UI only, no stat impact yet)
```

## Component Relationships

- **No middleware chain** (no networking framework/interceptors beyond raw `HttpURLConnection` in `HealthManager.fetchRealWeather`).
- **Background job processing:** WorkManager `SyncWorker`, the only asynchronous job outside of ViewModel coroutine scope work.
- **Event-driven communication:** `BleManager` exposes Kotlin lambda callbacks (`onDeviceDiscovered`, `onConnectionStateChanged`, `onAuthSent`) that the ViewModel wires into `_uiState` updates — a minimal observer pattern, not a formal event bus.

## Integration Points

- **Upstream (data sources):**
  - Google Health Connect (`androidx.health.connect.client`) — steps, heart rate, calories, sleep, SpO2, distance, elevation, exercise, speed, resting heart rate.
  - Open-Meteo (`api.open-meteo.com/v1/forecast`) — hourly temperature + precipitation probability for Hanoi coordinates (hardcoded lat/long `21.02, 105.85`).
  - Bluetooth LE GATT — direct wearable pairing (experimental alternate sync source).
- **Downstream:** none (no server, no analytics/telemetry pipeline visible in the code).
- **Infrastructure services:** Android `WorkManager` for periodic background sync; Android `Vibrator`/`VibratorManager` for haptics on high-stress warnings and Tribulation.

## Design Decisions

- **No database, no DI framework:** appropriate given this is a single-user, single-Activity hobby app; adding Room/Hilt would be overhead without a corresponding functional need at current scope. Flagged in `context.md` as tech debt only if the app grows (e.g., multi-profile support).
- **Hourly-bucketed delta tracking instead of transaction log:** simpler to implement than an append-only ledger of "sync events," but means historical Qi/stat gains can only be reconstructed exactly for the current day; the app compensates with `estimateQiHistoryFromSteps` as a best-effort backfill for older periods.
- **LibGDX for the central visualization, with an AGSL shader fallback:** chosen for richer particle effects than Compose Canvas alone could easily achieve, at the cost of native-library-loading complexity (Android 14 crash workaround) — the shader fallback (`LinhCanShaderVisualization`) exists specifically to keep the app functional if GDX fails to load.
- **Simulated stress metric:** since Health Connect has no first-class "stress" record type, the app derives a proxy from resting heart rate thresholds (`stress = if (restHR > 80) random(60..90) else ...`) rather than blocking the feature entirely — an intentional approximation, not an oversight.

---

> Generated by: skill memory-bank v1.0.0
> AI agent: Claude Code | model: claude-sonnet-5
> Generated at: 2026-07-05
