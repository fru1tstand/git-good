---
name: device-dogfood
description: >-
  Drives live debug builds on Android devices or emulators via `android-device-hub`,
  `adb`, and `app/src/debug/` launch extras (`debug_route`, `debug_scenario`,
  `debug_snapshot_path`, `debug_clock_date`, `debug_workout_queue_path`) to test
  real screens, Z Fold/phone breakpoints, gestures, and Day-T FitNotes replays.
---

# Device Dogfood Runbook (Debug Builds)

Use this skill to exercise real screens, gestures, responsive breakpoints, and Day-T Time-Machine replays on a connected Android device or emulator.

## 1. Install Debug Build
```powershell
powershell -NoProfile -File tools/scripts/gradle-safe.ps1 :app:installDebug
```
Debug builds enable two debug-only hooks stripped to no-ops in release:
- `Modifier.debugDesignReviewRoot(routeTag)` (`testTagsAsResourceId = true` + `gg_route:<Route>`).
- `app/src/debug/java/me/fru1t/gitgood/debug/` Time-Machine clock override, synthetic scenario seeder, `FullDataSnapshot` loader, and `day_workout.json` queue player.

Prefer **Android CLI** (`android layout --diff`, `android screen capture`, `android-device-hub`) or `tools/scripts/adb-snap.ps1` over raw `adb exec-out` redirects. Run `node tools/design-reviewer/server.mjs` for interactive Snap & Annotate.

## 2. Supported `adb` Launch Extras
Target `me.fru1t.gitgood/.MainActivity` with **`am start -S -W`** (required so an already-running `MainActivity` cold-restarts and applies new extras):

| Extra (`--es`) | Side Effect | Values / Purpose |
| :--- | :---: | :--- |
| `debug_route` | Non-destructive | Direct route jump (`TodayHub`, `ActiveWorkout`, `Debrief`, `TemplatePicker`, `BranchesHub`, `DataLabOverview`, `WorkoutHistory`, `CharacterSheet`, `ExerciseLibrary`, `Settings`, etc. — see `NavRoute.kt`). |
| `debug_scenario` | **Wipes DB!** | Canned synthetic state: `empty`, `mid_workout_pr`, `stale_draft`, `pending_debrief` (zero PII). Do not pass on a phone holding personal dogfood data you want to keep! |
| `debug_clock_date` | Clock pin | Pins `DebugClockProvider` to `YYYY-MM-DD` for Time-Machine testing. |
| `debug_snapshot_path` | **Replaces DB!** | Device path inside app-specific external files (`/sdcard/Android/data/me.fru1t.gitgood/files/...`) to a `FullDataSnapshot` JSON (`snapshot.json` from `:tools:sim export-snapshot`). |
| `debug_workout_queue_path` | Queue load | Device path inside `/sdcard/Android/data/me.fru1t.gitgood/files/...` to a Day-T `day_workout.json` (`schemaVersion = 1`). |

### Foldable-Safe Quick Launch & Screenshot (`tools/scripts/adb-snap.ps1`)
On multi-display foldables (e.g., Galaxy Z Fold `SM-F966Q`), always pass `-d <active-display-id>` to `screencap` (and never use PowerShell `>` on binary stdout). `tools/scripts/adb-snap.ps1` handles `am start -S -W`, active display detection, and safe pull automatically:
```powershell
powershell -NoProfile -File tools/scripts/adb-snap.ps1 -Route TemplatePicker -Name template_picker
powershell -NoProfile -File tools/scripts/adb-snap.ps1 -Scenario mid_workout_pr -Route ActiveWorkout -Name active_pr
```

### Day-T FitNotes Time-Machine Replay (Scoped-Storage Safe for API 30–36)
1. Export via the `simulate-fitnotes` skill into gitignored `build/sim-reports/day-t/`.
2. Push both files into **app-specific external storage** (works on Android 11–16 with zero storage permissions; do **not** push to `/sdcard/Download/`):
   ```powershell
   adb shell mkdir -p /sdcard/Android/data/me.fru1t.gitgood/files/sim
   adb push build/sim-reports/day-t/snapshot.json /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_snapshot.json
   adb push build/sim-reports/day-t/day_workout.json /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_day_workout.json
   ```
3. Launch pinned to Day `T`:
   ```powershell
   adb shell am start -S -W -n me.fru1t.gitgood/.MainActivity --es debug_clock_date 2026-01-15 --es debug_snapshot_path /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_snapshot.json --es debug_workout_queue_path /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_day_workout.json --es debug_route TodayHub
   ```
4. Use the collapsed debug queue pill (**Simulate Next Set** / **Simulate Next Workout**) to watch live predictions, chips, rest timers, and Debrief react set-by-set.

## 3. Breakpoint & Gesture Checklist
Test across target widths (`344dp` Z Fold folded, `390dp` standard phone, `674dp` Z Fold unfolded via emulator resize or foldable posture):
- [ ] Layout fits without clipped completion boxes, overflowing badges, or overlap with system bars / Floating Footer.
- [ ] Swipe and press-and-hold actions work smoothly **and** remain reachable via visible `⋮` overflow menus.
- [ ] System Back inside `ActiveWorkout` opens the pause guard rather than silently discarding active work.
- [ ] Rest timer notification and foreground service survive backgrounding.
- [ ] Capture UI critiques as `.design-review/feedback.json` (`gitgood-feedback/v1`) or `.design-review/feedback.md` and hand off to `iterate-feedback`.

## 4. Cleanup & Hygiene
- Clear pushed personal snapshot files from device storage when finished (`adb shell rm -rf /sdcard/Android/data/me.fru1t.gitgood/files/sim`).
- Never commit `.design-review/` screenshots, layout dumps, or `build/sim-reports/` outputs.
