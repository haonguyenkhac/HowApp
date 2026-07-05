# Tech — HowAPP

## Core Technologies

- **Language:** Kotlin 2.2.10
- **Platform:** Android, `minSdk = 26` (Android 8.0), `targetSdk = 34`, `compileSdk = 34`
- **UI framework:** Jetpack Compose (BOM `2026.02.01`), Material 3 (`androidx.compose.material3`), extended Material icons
- **Build system:** Gradle with Kotlin DSL (`build.gradle.kts`), Android Gradle Plugin `9.2.1`, version catalog at `gradle/libs.versions.toml`
- **JVM target:** Java 17 (`sourceCompatibility`/`targetCompatibility = JavaVersion.VERSION_17`)
- **Persistence:** Android `SharedPreferences` only — no Room, no SQLite, no remote database
- **External integrations:**
  - `androidx.health.connect:connect-client:1.1.0-alpha11` — Google Health Connect (steps/HR/sleep/SpO2/calories/distance/elevation/exercise/speed)
  - `com.google.android.gms:play-services-fitness:21.1.0` and `play-services-auth:20.7.0` — present in dependencies but not observed in use in the read source files (legacy/unused Fit integration, or reserved for a future path)
  - Open-Meteo public weather API via raw `java.net.HttpURLConnection` (no SDK, no API key)
  - `com.badlogicgames.gdx:gdx` + `gdx-backend-android` (version `1.13.1` hardcoded in `app/build.gradle.kts`, despite `gdx = "1.14.0"` in the version catalog — catalog entries for gdx exist but aren't actually referenced) + native platform artifacts for `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`

## Internal Platform Packages

Not applicable — single-module app (`:app` only), no internal shared packages/monorepo packages.

## Development Tools

- No linter/formatter config found (no `.editorconfig`, ktlint, or detekt configuration in the repo).
- No `local.properties`-independent CI; Gradle wrapper (`gradlew`/`gradlew.bat`) is present for local builds.
- Android Studio is the primary IDE (evidenced by `.idea/` presence and project layout).

## Development Commands

```bash
# Build debug APK
./gradlew assembleDebug

# Install debug build on connected device/emulator
./gradlew installDebug

# Run unit tests (app/src/test)
./gradlew test

# Run instrumented tests (app/src/androidTest, requires device/emulator)
./gradlew connectedAndroidTest

# Clean build
./gradlew clean
```

On Windows, use `gradlew.bat` in place of `./gradlew`.

## Environment Configuration

- No `.env` files or remote config — all configuration is compile-time (`applicationId = "com.example.howapp"`, `versionCode`/`versionName` in `app/build.gradle.kts`).
- No API keys required (Health Connect uses OS-level permission grants; Open-Meteo is keyless).
- `local.properties` holds the local Android SDK path only (standard Android Studio file, not committed with secrets).
- Single build variant path exercised in the repo: `release` build type has `isMinifyEnabled = false` with default ProGuard files referenced but minification disabled — no separate staging/prod flavor dimensions defined.

## Utility Libraries

- **Image/media:** `coil-compose` + `coil-gif` (v2.7.0) — avatar loading from local URI or arbitrary pasted image/GIF URL, with `ImageDecoderDecoder`/`GifDecoder` chosen based on `Build.VERSION.SDK_INT` in `HowApp.newImageLoader()`.
- **Background work:** `androidx.work:work-runtime-ktx` (v2.11.2) — `SyncWorker` periodic job.
- **Lifecycle/state:** `androidx.lifecycle:lifecycle-runtime-ktx` + `lifecycle-viewmodel-compose` (v2.6.1) — `StateFlow`-based ViewModel.
- **Graphics:** LibGDX (`gdx`, `gdx-backend-android`) for the central particle visualization; Android `RuntimeShader`/AGSL for the shader fallback (Tiramisu+ only).

## Testing

- **Framework present but unused for real coverage:** JUnit 4 (`junit:4.13.2`), AndroidX Test (`androidx.test.ext:junit:1.1.5`, Espresso `3.5.1`), Compose UI test (`ui-test-junit4`, `ui-test-manifest`) are all wired into `app/build.gradle.kts`, but `app/src/test/.../ExampleUnitTest.kt` and `app/src/androidTest/.../ExampleInstrumentedTest.kt` are the unmodified Android Studio template tests — no project-specific tests exist yet.
- **Testing approach:** none established. Business logic worth testing first if adding coverage: `CultivationUtils.determineQiType`/`isYin`/`isYang`, `RealmSystem.getFullRealmName`/`isMajorBreakthrough`, and `CultivationViewModel.processRpgCultivationWithHistory`'s delta/absorption math (would need `SharedPreferences` faking or an interface extraction first, since the ViewModel takes a concrete `SharedPreferences` directly).

## Build & Deployment

- **Packaging:** `packaging { jniLibs { useLegacyPackaging = true } }` in `app/build.gradle.kts` — needed for LibGDX's native `.so` libraries to load correctly, particularly relevant to the documented Android 14 crash workaround.
- **No CI/CD pipeline** (no `.github/workflows`, no other CI config found in the repo).
- **No app signing config** beyond Gradle defaults — release builds are not configured with a keystore in this repo (would need to be supplied externally before a real release build).
- **Distribution:** not published; no Play Store metadata/fastlane config present.

## Database Connections

Not applicable — no database. All "connections" are:
- `HealthConnectClient.getOrCreate(context)` — obtained per-use in `MainActivity` and `SyncWorker` (a new instance in the worker, since it runs in its own execution context).
- `context.getSharedPreferences("CultivationPrefs", Context.MODE_PRIVATE)` — single shared preferences file, opened once in `MainActivity` and passed into the ViewModel factory; `SyncWorker` opens its own reference to the same file by name.

## Performance Considerations

- Health Connect queries prefer the `AggregateRequest`/`aggregateGroupByDuration`/`aggregateGroupByPeriod` APIs over reading and summing raw records client-side, reducing data transferred and computation for totals (steps, calories, distance, heart rate stats, sleep duration).
- `HealthManager.cachedHourlyWeather` avoids re-fetching Open-Meteo data on every `getWeatherForHour` call within the same process lifetime.
- LibGDX visualization is gated by `LibGdxInitializer.isLoaded`; if the native library fails to load, the app falls back to a cheaper Compose `Canvas`/AGSL shader path (`LinhCanShaderVisualization`) rather than repeatedly retrying the native loader.
- `SyncWorker` requires `NetworkType.CONNECTED` as a `WorkManager` constraint, avoiding wasted background wake-ups when offline.

---

> Generated by: skill memory-bank v1.0.0
> AI agent: Claude Code | model: claude-sonnet-5
> Generated at: 2026-07-05
