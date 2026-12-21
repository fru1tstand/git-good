---
name: simulate-fitnotes
description: >-
  Runs the pure-JVM `:tools:sim` FitNotes simulation CLI (`replay`, `trace`,
  `diff`, and `export-snapshot`) against real `:core:domain` use cases and
  `:engine:*` implementations while enforcing strict PII hygiene.
---

# Simulate FitNotes Runbook (`:tools:sim`)

Use this skill to evaluate predictions, XP economy balance, calibration drift, or Day-T snapshots offline using the pure-JVM `:tools:sim` module (no emulator, no Room, zero `android.*`).

## 1. Strict PII Hygiene (Non-Negotiable)
- **Personal backups** live exclusively in gitignored `training_data/` (never commit, copy, or quote real exercise logs, comments, names, or dates into checked-in code, tests, docs, or PRs).
- **Simulation outputs** (`report.html`, `summary.json`, `diff.json`, `diff.html`, `snapshot.json`, `day_workout.json`) MUST be written under gitignored **`build/sim-reports/`** only (e.g., `build/sim-reports/baseline`).
- **Checked-in tests** inside `tools/sim/src/test/` MUST construct synthetic SQLite DBs in temp directories — zero rows copied from `training_data/`.

## 2. CLI Modes (Fast `installDist` Wrapper)

Prefer `tools/scripts/sim.ps1` — it builds `:tools:sim:installDist` once (rebuilding automatically only when `tools/sim`, `core`, or `engine` sources change) and executes the installed JVM binary directly in **~3–5s** instead of paying ~30s Gradle startup per call. Pass `-Rebuild` to force a rebuild.

### Full Replay (`replay`)
Replays full FitNotes history and prints MAE/bias by tier & rep range, XP Effort-vs-Nominal share, Seasonal/Lifetime level curves, calibration drift, and Cold Start / Neglect / Freshness stats.
```powershell
powershell -NoProfile -File tools/scripts/sim.ps1 replay --db training_data/<backup>.fitnotes --out build/sim-reports/replay
```
Outputs: `build/sim-reports/replay/report.html` (standalone dark-mode HTML) and `summary.json`.

### Single-Day Trace (`trace`)
Prints a step-by-step trace of every set on `YYYY-MM-DD` (predicted target vs. actual, Live Adjustment chips, PR flags, auto-`[F]`, stimulus, debrief receipt, calibration diff).
```powershell
powershell -NoProfile -File tools/scripts/sim.ps1 trace --db training_data/<backup>.fitnotes --date 2026-01-15
```

### Economy Config A/B Diff (`diff`)
Compares baseline `XpEconomyConfig` against a JSON override file on the exact same history.
```powershell
powershell -NoProfile -File tools/scripts/sim.ps1 diff --db training_data/<backup>.fitnotes --config build/sim-reports/override.json --out build/sim-reports/diff
```
Outputs: `build/sim-reports/diff/diff.json` and `diff.html`. Keep override JSON files inside `build/sim-reports/` when testing locally; only modify `core/model/.../XpEconomyConfig.kt` when explicitly asked.

### Day-T Snapshot Export (`export-snapshot`)
Replays through day `T-1`, writes a `FullDataSnapshot` JSON (`snapshot.json`) directly importable by `ImportDataFileUseCase`, and writes an ordered Day-`T` queue (`day_workout.json`, `schemaVersion = 1` with `exercises[]` and ordered `sets[]` sharing matching `exerciseId`s) for `app/src/debug/` Time-Machine replay:
```powershell
powershell -NoProfile -File tools/scripts/sim.ps1 export-snapshot --db training_data/<backup>.fitnotes --date 2026-01-15 --out build/sim-reports/day-t
```
Hand off `snapshot.json` and `day_workout.json` to the `device-dogfood` skill to watch Day `T` play live on device.

## 3. Verifying Changes to `:tools:sim` or Engines
When editing `tools/sim/`, `engine/*`, or `core/model/.../XpEconomyConfig.kt`:
```powershell
powershell -NoProfile -File tools/scripts/gradle-safe.ps1 :checkModuleBoundaries :tools:sim:test
powershell -NoProfile -File tools/scripts/audit-hygiene.ps1 -Path tools/sim
```
