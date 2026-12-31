---
name: device-dogfood
description: >-
  Drives live debug builds on Android devices or emulators via `android-device-hub`,
  `adb`, and `app/src/debug/` launch extras (`debug_route`, `debug_scenario`,
  `debug_snapshot_path`, `debug_clock_date`, `debug_workout_queue_path`) to test
  real screens, Z Fold/phone breakpoints, gestures, and Day-T FitNotes replays.
---

# Device Dogfood Runbook (Debug Builds)

Use this skill strictly for live interactive E2E, cross-screen nav, Room/timer/permissions, or Day-T Time-Machine replays on a connected Android device or emulator. For static layout, token, or breakpoint verification, use Tier 1 `preview-snap.mjs` (never `adb-snap.mjs`).

## 1. Install Debug Build
```bash
node tools/scripts/gradle.mjs :app:installDebug
```
Debug builds enable two debug-only hooks stripped to no-ops in release:
- `Modifier.debugDesignReviewRoot(routeTag)` (`testTagsAsResourceId = true` + `gg_route:<Route>`).
- `app/src/debug/java/me/fru1t/gitgood/debug/` Time-Machine clock override, synthetic scenario seeder, `FullDataSnapshot` loader, and `day_workout.json` queue player.

Prefer **Android CLI** (`android layout --diff`, `android screen capture`, `android-device-hub`) or `node tools/scripts/adb-snap.mjs` over raw `adb exec-out` redirects. Use the **Git Good Lab** MCP App (`open_beta_lab`) for interactive Snap & Annotate.

## 2. Supported `adb` Launch Extras
Target `me.fru1t.gitgood/.MainActivity` with **`am start -S -W`** (required so an already-running `MainActivity` cold-restarts and applies new extras):

| Extra (`--es`) | Side Effect | Values / Purpose |
| :--- | :---: | :--- |
| `debug_route` | Non-destructive | Direct route jump (`TodayHub`, `ActiveWorkout`, `Debrief`, `TemplatePicker`, `BranchesHub`, `DataLabOverview`, `WorkoutHistory`, `CharacterSheet`, `ExerciseLibrary`, `Settings`, etc. — see `NavRoute.kt`). |
| `debug_scenario` | **Wipes DB!** | Canned synthetic state: `empty`, `mid_workout_pr`, `stale_draft`, `pending_debrief` (zero PII). Do not pass on a phone holding personal dogfood data you want to keep! |
| `debug_clock_date` | Clock pin | Pins `DebugClockProvider` to `YYYY-MM-DD` for Time-Machine testing. |
| `debug_snapshot_path` | **Replaces DB!** | Device path inside app-specific external files (`/sdcard/Android/data/me.fru1t.gitgood/files/...`) to a `FullDataSnapshot` JSON (`snapshot.json` from `:tools:sim export-snapshot`). |
| `debug_workout_queue_path` | Queue load | Device path inside `/sdcard/Android/data/me.fru1t.gitgood/files/...` to a Day-T `day_workout.json` (`schemaVersion = 1`). |

### Foldable-Safe Quick Launch & Screenshot (`tools/scripts/adb-snap.mjs`)
On multi-display foldables (e.g., Galaxy Z Fold `SM-F966Q`), always pass `-d <active-display-id>` to `screencap` (and never redirect binary stdout with shell `>`). `tools/scripts/adb-snap.mjs` handles `am start -S -W`, active display detection, and binary-safe PNG capture automatically:
```bash
node tools/scripts/adb-snap.mjs --route TemplatePicker --name template_picker
node tools/scripts/adb-snap.mjs --scenario mid_workout_pr --route ActiveWorkout --name active_pr
```

### Day-T FitNotes Time-Machine Replay (Scoped-Storage Safe for API 30–36)
Export via `simulate-fitnotes` into gitignored `build/sim-reports/day-t/`, push to app-specific external storage (`/sdcard/Android/data/me.fru1t.gitgood/files/sim/` — never `/sdcard/Download/`), and launch pinned to Day `T` (or use `gitgood-beta-loop`'s `load_fitnotes_day`):
```powershell
adb shell mkdir -p /sdcard/Android/data/me.fru1t.gitgood/files/sim
adb push build/sim-reports/day-t/snapshot.json /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_snapshot.json
adb push build/sim-reports/day-t/day_workout.json /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_day_workout.json
adb shell am start -S -W -n me.fru1t.gitgood/.MainActivity --es debug_clock_date 2026-01-15 --es debug_snapshot_path /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_snapshot.json --es debug_workout_queue_path /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_day_workout.json --es debug_route TodayHub
```
Use the collapsed debug queue pill (**Simulate Next Set** / **Simulate Next Workout**) to watch live predictions, chips, rest timers, and Debrief react set-by-set.

## 3. Breakpoint & Gesture Checklist
Test across target widths (`344dp` Z Fold folded, `390dp` standard phone, `674dp` Z Fold unfolded via emulator resize or foldable posture):
- [ ] Layout fits without clipped completion boxes, overflowing badges, or overlap with system bars / Floating Footer.
- [ ] Swipe and press-and-hold actions work smoothly **and** remain reachable via visible `⋮` overflow menus (except Views 5 & 8 today-set cards per ADR-016/017 and View 14 drag-only reordering per ADR-020 [superset-only `⋮`], which expose actions via TalkBack `customActions`).
- [ ] System Back inside `ActiveWorkout` opens the pause guard rather than silently discarding active work.
- [ ] Rest timer notification and foreground service survive backgrounding.
- [ ] Capture UI critiques as `.design-review/feedback.json` (`gitgood-feedback/v1`) or `.design-review/feedback.md` and hand off to `iterate-feedback`.

## 4. Cleanup & Hygiene
- Clear pushed personal snapshot files from device storage when finished (`adb shell rm -rf /sdcard/Android/data/me.fru1t.gitgood/files/sim`).
- Never commit `.design-review/` screenshots, layout dumps, or `build/sim-reports/` outputs.
