# Product — HowAPP

## Purpose

HowAPP turns mundane daily health metrics (steps, sleep, heart rate, SpO2) into a persistent Xianxia-style RPG cultivation journey, so that the user is intrinsically motivated to stay active and sleep well by watching a character build up stats, elemental Qi, and cultivation "realm" levels in response to real biometric behavior. It exists purely as a personal gamification/motivation tool, not a commercial product.

## Problems Solved

- **Challenge:** Fitness/health apps show raw numbers (steps, BPM) that don't feel rewarding day to day.
  **Solution:** Every synced health delta is translated into EXP, stat growth, and Qi elements with flavored Vietnamese cultivation narration (e.g., "Thiên địa bình lặng, chưa có linh khí mới để luyện hóa").

- **Challenge:** A single aggregate "you walked X steps today" hides *when* activity happened.
  **Solution:** `HealthManager` buckets steps hour-by-hour; `CultivationUtils.determineQiType(hour, weather)` assigns a different Wu Xing element per hour based on time-of-day + real weather, so morning walks produce different in-game rewards than an evening walk in the rain.

- **Challenge:** Re-syncing the same day's data repeatedly must not double-award progress.
  **Solution:** `CultivationViewModel.processRpgCultivationWithHistory` stores the last-seen per-hour step count (`HOURLY_STEPS_<hour>`) and only awards the **delta**, reset when `LAST_SYNC_DATE` changes.

- **Challenge:** Users have differing health goals/routines that should lead to different play styles.
  **Solution:** A dual Yin/Yang energy accumulator plus stress/sleep signals drive `updateCultivationPath()`, branching the player into Orthodox (safe, balanced), Demonic (higher EXP multiplier x3 but risky breakthroughs, triggered by high stress/poor sleep/imbalance), or Chaos (both energies very high and balanced) paths — each with different UI theming and Tribulation success odds.

- **Challenge:** New users have no history, so their character would start from zero despite months of real activity.
  **Solution:** "Rebirth" (`performRebirth()`) fetches 30 days of Health Connect history and back-calculates a starting level/stats/Qi so returning or upgrading users get a fair initial build.

- **Challenge:** Testing RPG balance requires real biometric data, which is slow to produce.
  **Solution:** A hidden "Thử nghiệm" (Admin/Test) settings tab exposes direct stat/path/buff/EXP overrides (`adminAddExp`, `adminSetStat`, `adminSetPath`, `adminToggleBuff`, `adminForceTribulation`) for manual QA.

- **Challenge:** Health Connect requires the user to grant several permission categories, and background reads can silently fail on Android 14+.
  **Solution:** UI checks `hasAllPermissions()` and shows an explicit "CẤP QUYỀN TRUY CẬP DỮ LIỆU" call-to-action; `SyncWorker` swallows `SecurityException` from background reads and logs rather than crashing.

## How It Should Work

1. **Input flow:** App launches → `MainActivity` initializes `HealthConnectClient` (if available) and `BluetoothAdapter`, constructs `HealthManager`/`BleManager`, and schedules a `SyncWorker` every 15 minutes via `WorkManager`.
2. **Sync/processing flow:** User taps "Vận Công Luyện Khí" (or the periodic worker fires) → `CultivationViewModel.triggerSync()` → `HealthManager.fetchHealthData()` + `fetchHourlySteps()` → `processRpgCultivationWithHistory()` computes deltas, absorbs Qi per hour based on weather/time, updates 10 stats, Yin/Yang, EXP, buffs, vitality (HP/MP/SP), and cultivation path → persists everything to `SharedPreferences`.
3. **Output/delivery flow:** `CultivationScreen` (Compose) renders the current tab (Tu Luyện / Cảnh Giới / Túi Đồ / Cài Đặt / Thuộc Tính popup) reactively from `CultivationUiState` (a `StateFlow`). Detail screens (heart rate, sleep, SpO2, stress, Qi history, realm list) show day/week/month/year charts drawn with Compose `Canvas`.
4. **Error/exception flow:** Any Health Connect/network/BLE failure is caught and returns null/empty defaults rather than throwing; the UI shows "--" placeholders or an explicit permission/installation prompt instead of crashing.

## User Experience Goals

Since this is a single-user personal app, "user types" map to app modes rather than distinct people:

- **Everyday player (Tu Luyện tab):** frictionless single-tap sync, immediate visual feedback (particle aura, progress ring, buffs), a short Vietnamese narrative dialog summarizing what was gained each sync.
- **Progression-focused player (Cảnh Giới tab):** clear view of upcoming realm names and the current EXP-to-next-level progress bar; obvious "ĐỘ KIẾP" (breakthrough) CTA once EXP is full.
- **Analyst/self-quantifier (Detail/History screens):** period switcher (Day/Week/Month/Year) on every metric, consistent bar/line chart treatment, raw numeric call-outs (max/min/avg).
- **Configurator (Cài Đặt tab):** control over profile (name/avatar), sync source (Health Connect vs BLE), and destructive "cấm thuật" actions (Rebirth) gated behind a confirmation dialog.
- **Developer/QA (Thử nghiệm tab):** instant override of any RPG state without needing real sensor data or waiting on Health Connect aggregation windows.

## Success Criteria

- A sync accurately reflects only *new* activity since the last sync (no duplicate awards, verified by the hourly-delta bucketing).
- The cultivation path (Orthodox/Demonic/Chaos) responds sensibly to sustained good vs. poor health signals (low stress + good sleep → Orthodox; high stress/poor sleep → Demonic).
- The app never crashes when Health Connect is unavailable, permissions are missing, or Bluetooth/network calls fail — it degrades to placeholder/zero states.
- Historical charts (day/week/month/year) render correctly across all tracked metrics (steps, HR, SpO2, stress, sleep, Qi) without extra network/Health Connect round-trips beyond what's needed for the selected period.

---

> Generated by: skill memory-bank v1.0.0
> AI agent: Claude Code | model: claude-sonnet-5
> Generated at: 2026-07-05
