# Context — HowAPP

## Current State

Pre-release / hobby-project maturity (`versionName = "1.0"`, but an in-app "Phiên bản: 1.2.0-RPG" label in Settings suggests the RPG layer is a newer iteration on an earlier base). No CI config, no release build signing config beyond defaults, `isMinifyEnabled = false`. Not published to Play Store as far as the repo shows.

## Recent Focus Areas

1. **LibGDX integration for the central "Linh Căn" visualization** — `LibGdxInitializer`, `CultivationGdxRenderer`, `GdxComposeView` exist specifically to work around a documented Android 14 native-library-loading crash (see comments in `MainActivity.kt` and `LibGdxInitializer.kt`), with an AGSL `RuntimeShader` fallback (`LinhCanShaderVisualization` in `TabsContent.kt`) for devices where GDX fails to load or pre-Android-13 devices.
2. **Health Connect aggregation correctness** — `HealthManager.fetchHealthData()` was rewritten to use the `AggregateRequest` API (comment: "Sử dụng Aggregate API cho các chỉ số tổng") instead of summing raw records, for accuracy and performance.
3. **RPG stat/path/buff system ("Master Design")** — inline comments in `CultivationViewModel.kt` reference a "Master Design" spec (sections 2.2, 2.4, 2.5, 3.1, 6) governing sleep/SpO2/stress → stat mappings; this suggests an external design doc (not in-repo) is the source of truth for balance tuning.
4. **BLE direct-sync as an alternate path** — `BleManager` supports scanning/connecting/GATT auth-key writing to a wearable, gated behind a "BLE Direct" toggle in Settings; appears less mature than the Health Connect path (fixed 32-hex-char auth key, hardcoded service/characteristic UUIDs).
5. **Diagnostics/QA tooling** — a "Kính Chiếu Yêu" (magic mirror) raw-data viewer and a full Admin Test Panel were added to let a developer inspect/override state without waiting on real Health Connect data.

## Active Development Patterns

- Single `CultivationViewModel` owns one large `MutableStateFlow<CultivationUiState>`; all UI reads via `collectAsState()` and all writes go through `.copy()` on `_uiState.value`.
- All persistence is manual `SharedPreferences` key/value pairs (no Room/DB), with keys following a `PREFIX_NAME` or `CATEGORY_TYPE` convention (`STAT_STR`, `REAL_STEPS`, `ACCUMULATED_QI_<QiType>`, `DAILY_QI_<date>_<QiType>`, `HOURLY_STEPS_<hour>`).
- Feature screens are plain `@Composable` functions grouped by file topic (`TabsContent.kt`, `DetailScreens.kt`, `Components.kt`, `EffectsLibrary.kt`) rather than one-file-per-composable.
- Business logic (stat math, Qi typing, delta calculation) lives directly in the ViewModel rather than separate use-case/interactor classes; `CultivationUtils`/`RealmSystem` hold the few pure, stateless helpers.

## Current Challenges

- **Integration:** Weather API (`api.open-meteo.com`) response is parsed with manual string search/substring (`parseWeatherJson` in `HealthManager.kt`) instead of a JSON library — brittle if the API response shape changes.
- **Data quality:** SpO2 and "stress" have no true aggregate metric in Health Connect; SpO2 falls back to "last raw reading" and stress is *simulated* from resting heart rate via a random range (`(60..90).random()` / `(10..40).random()`) rather than a real measurement — this is a known approximation, not a bug.
- **Hardware coupling:** `BleManager`'s GATT service/characteristic UUIDs (`0000fe95-...`, `00000016-...`) and 16-byte auth-key format look specific to one wearable vendor/model; not generalized.
- **Native library risk:** LibGDX native loading is manually invoked in multiple places (`MainActivity.onCreate`, `GdxComposeView`) specifically to avoid a crash on Android 14 — a regression here would silently fall back to the shader visualization rather than fail loudly.

## Next Steps

- **Short-term Priorities:** none explicitly tracked in-repo (no issue tracker, TODO list, or backlog file found).
- **Long-term Goals:** not documented in-repo; infer from "Túi Đồ" (inventory) tab currently being an empty placeholder ("Túi đồ trống không") and "Nhiệm Vụ" (quests)/"Khiêu Chiến Tâm Ma" (challenge) buttons in `TabsContent.kt`/`Components.kt` having no `onClick` handlers yet — inventory items and challenge battles appear to be planned but unimplemented features.

## Technical Debt

- No automated test coverage: `app/src/test` and `app/src/androidTest` contain only the default Android Studio boilerplate (`ExampleUnitTest`, `ExampleInstrumentedTest`) — none of the cultivation math, Qi typing, or path logic is unit tested.
- Simulated stress metric could mislead the user into thinking it's a real biometric reading.
- Manual JSON substring parsing for weather instead of `kotlinx.serialization`/`org.json`.
- `HealthManager`, `BleManager`, and `SyncWorker` are constructed manually with `ViewModelProvider.Factory` in `MainActivity` — no DI framework (Hilt/Koin), which will get unwieldy if more dependencies are added.

## Dependencies

- **Google Health Connect** (`androidx.health.connect:connect-client:1.1.0-alpha11`) — primary data source; an alpha-versioned dependency, API surface may still change.
- **Open-Meteo** public weather API — free, keyless, but no SLA; used for ambient Qi flavor only (non-critical path, has fallback heuristic in `getWeatherForHour`).
- **LibGDX 1.13.1/1.14.0** (version mismatch: `libs.versions.toml` declares `gdx = "1.14.0"` but `app/build.gradle.kts` hardcodes `gdxVersion = "1.13.1"` for the actual dependency strings) — used only for the central particle visualization.
- **Coil 2.7.0** — avatar image/GIF loading from local URI or arbitrary user-pasted URL.

## Operational Notes

- No CI/CD pipeline files found in the repo.
- Background sync relies on Android `WorkManager` (`PeriodicWorkRequestBuilder`, 15-minute interval, `KEEP` policy) — subject to standard Android Doze/battery-optimization throttling; not guaranteed to run exactly every 15 minutes.
- All state is device-local; there is no server, so there is nothing to deploy/monitor beyond the APK itself.

---

> Generated by: skill memory-bank v1.0.0
> AI agent: Claude Code | model: claude-sonnet-5
> Generated at: 2026-07-05
