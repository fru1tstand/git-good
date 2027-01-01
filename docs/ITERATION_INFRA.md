# Git Good — Iteration Infrastructure (`docs/ITERATION_INFRA.md`)

This document defines the plug-together contracts connecting on-device UI feedback, offline FitNotes simulation (`:tools:sim`), debug Time-Machine replays (`app/src/debug/`), and optional future MCP apps.

---

## 1. Companion On-Device Feedback Bundle Contract (`gitgood-feedback`)

> **Scope note:** This repository does **not** implement an in-app Android feedback overlay UI. It defines the **JSON bundle schema** and debug root tag (`gg_route:<Route>`) so an external companion tool or overlay (or `tools/design-reviewer/`) can hand structured annotations straight to the `iterate-feedback` workspace skill.

### 1.1 How `gg_route:<Route>` Maps to Source Code

In debug builds, `app/src/main/java/me/fru1t/gitgood/nav/AppNavHost.kt` applies `Modifier.debugDesignReviewRoot(currentRouteTag)` from `app/src/debug/java/me/fru1t/gitgood/nav/DebugDesignReviewModifier.kt`. This sets:

- `testTagsAsResourceId = true` so every Compose `Modifier.testTag("<feature>_<element>")` appears as a `resource-id` in UIAutomator / `android layout` dumps.
- A root tag formatted as `gg_route:<Route>`, where `<Route>` is the simple class name of the active `NavRoute` (for example `TodayHub`, `ActiveWorkout`, `Debrief`, `TemplatePicker`).

Release builds replace `debugDesignReviewRoot` with a no-op so neither `testTagsAsResourceId` nor `gg_route:*` ships in production APKs.

Resolution flow for any feedback item:
1. Strip `gg_route:` prefix → match `<Route>` in the `NavRoute` column of [CODEBASE_MAP.md](CODEBASE_MAP.md).
2. Grep the item's `testTag` inside the resolved `:feature:*` module (or `:core:ui-common` for shared primitives).
3. If `testTag` is empty, use `sourceLocation` (if populated) or fall back to text/bounds lookup in that screen's `*Screen.kt` / `*Components.kt`.

### 1.2 `gitgood-feedback` JSON Schema (v1)

A feedback bundle is either a single JSON object or an array of objects under `items` (all captured artifacts belong in gitignored `.design-review/` — never commit screenshots or device data):

```json
{
  "schema": "gitgood-feedback/v1",
  "capturedAt": "2026-12-20T18:30:00Z",
  "appVersion": "1.0.0-debug",
  "deviceModel": "Pixel 9 Pro Fold",
  "items": [
    {
      "route": "gg_route:ActiveWorkout",
      "testTag": "workout_complete_box_0",
      "sourceLocation": "feature/workout/.../ActiveWorkoutSetRow.kt:112",
      "viewport": {
        "widthPx": 1080,
        "heightPx": 2424,
        "widthDp": 390,
        "heightDp": 875,
        "density": 2.75,
        "foldPosture": "folded"
      },
      "stateSnapshot": {
        "scenario": "mid_workout_pr",
        "pinnedClockDate": "2026-10-14",
        "uiStateHint": "PR ready on set 3; rest timer active"
      },
      "comment": "Completion box feels slightly tight against the PR badge on narrow folded width.",
      "screenshotPath": ".design-review/shots/001.png",
      "timestamp": "2026-12-20T18:29:41Z"
    }
  ]
}
```

#### Field Reference

| Field | Required | Description |
| :--- | :---: | :--- |
| `route` | Yes | Active `gg_route:<Route>` value (with or without `gg_route:` prefix). Maps via `docs/CODEBASE_MAP.md`. |
| `testTag` | Cond. | Compose `Modifier.testTag` value from the target node. Provide `testTag` and/or `sourceLocation`. |
| `sourceLocation` | Cond. | Optional repo-relative `path:line` hint when a node lacks a stable `testTag`. |
| `viewport` | Yes | Screen dimensions (`widthDp`, `heightDp`, optional `widthPx`/`heightPx`/`density`/`foldPosture`: `phone` \| `folded` \| `unfolded`). |
| `stateSnapshot` | Yes | Minimal context to reproduce the state (`scenario`, `pinnedClockDate`, `uiStateHint`, or lightweight JSON state summary — **never** secrets or raw PII). |
| `comment` | Yes | Concrete human critique or requested change. |
| `screenshotPath` | No | Repo-relative path to a gitignored PNG (e.g., `.design-review/...`). |
| `timestamp` | No | ISO-8601 capture timestamp. |
| `appVersion` | No | Installed debug build version string. |
| `deviceModel` | No | Hardware/AVD model label for breakpoint triage. |

> **Compatibility with `tools/design-reviewer/` (`Git Good Lab`):** `tools/design-reviewer/mcp-server.mjs` auto-syncs **both** `.design-review/feedback.md` and `.design-review/feedback.json` (`gitgood-feedback/v1`) for legacy comment flows via `lib/session-store.mjs`, while the MCP App's durable draft queue (`lib/draft-store.mjs` under `${PLUGIN_DATA}`, supporting both screenshot-backed and snapshot-less `APP` notes such as FitNotes import drop reports) and immutable per-batch dispatch (`.design-review/batches/<batchId>/` via `lib/feedback-batch.mjs` + `.agents/plugins/gitgood-lab/sidecars/dispatcher/`) isolate concurrent Swarm fix conversations from active feedback capture. The `Auto-install on phone` dispatch toggle (wire key `autoInstallAndSnap` kept backward-compatible) installs `:app:installDebug` onto a connected phone, while static UI verifies via Tier 1 `preview-snap.mjs` (`adb-snap.mjs` runs strictly for interactive/device-only E2E). The `gitgood-lab` Antigravity plugin (`ui://gitgood-lab/app.html`) exposes `open_beta_lab` (`aux_pane` + `global` entrypoints), `list_open_comments`, `get_snapshot_info`, `mark_comment_resolved`, and `update_model_catalog` to agents alongside app-only device control, draft-queue, dispatch-catalog, and FitNotes Time-Machine tools (`set_app_clock`, `apply_fitnotes_workout`, `import_fitnotes_workouts`, `wipe_device_db`, `load_fitnotes_day`, etc.).

---

## 2. Offline Simulation (`:tools:sim`) ↔ Device Time-Machine Loop

`:tools:sim` (pure JVM, zero `android.*`, zero Room) and `app/src/debug/` (on-device Time-Machine + scenario launch extras) share the same real `:core:domain` use cases and `FullDataSnapshot` JSON contract, enabling a tight loop from math tuning to live UI inspection (either via CLI or directly from **Git Good Lab**'s `load_fitnotes_day`, `set_app_clock`, `apply_fitnotes_workout`, `import_fitnotes_workouts`, `wipe_device_db`, `jump_route_or_scenario`, and `clear_device_sim_data` tools):

```text
  .fitnotes backup (or synthetic test DB)
          │
          ▼
   :tools:sim (JVM CLI)  ───────►  build/sim-reports/ (gitignored)
     • replay          → report.html + summary.json (MAE/bias, XP share, curves, drift)
     • trace           → per-set step-by-step prediction / chip / debrief readout
     • diff            → A/B baseline vs XpEconomyConfig override JSON (diff.json + diff.html)
     • export-snapshot --date T
          ├── snapshot.json (FullDataSnapshot through Day T-1)
          └── day_workout.json (schemaVersion = 1: ordered Day T sets/exercises/notes incl. cardio)
     • export-day --date T
          └── day_workout.json (fast single-day extraction without T-1 replay)
          │
          ▼  (staged via `run-as me.fru1t.gitgood` internal `files/sim/`, with `/sdcard/Android/data/me.fru1t.gitgood/files/sim/` fallback)
   app/src/debug/ (Time-Machine + launch extras, launched via am start -S -W or warm --activity-single-top)
     • debug_clock_date=T (persisted in debug SharedPreferences across cold relaunches)
     • debug_clock_clear=true (resets persisted mock clock back to real time)
     • debug_snapshot_path=.../snapshot.json
     • debug_workout_queue_path=.../day_workout.json
     • debug_workout_action=queue | stage | finish_finalized (stage/finish onto today without wiping Room)
     • debug_fitnotes_import_path=.../gg_fitnotes_import.fitnotes (recent-X FitNotes import via ImportFitNotesUseCase)
     • debug_fitnotes_workout_count=<1..365> (most recent logged dates anchored to backup maxDate; default 14)
     • debug_fitnotes_overwrite_dates=true|false (default true; deletes existing commits on matched imported dates)
     • debug_wipe_db=true (wipes Room + reseeds catalog/starter plans + resets streak/layoff prefs; preserves settings & Tink keys)
     • debug_status_out_path=.../gg_last_action_status.json + debug_status_request_id=<id> (two-phase "running" ack -> "ok"|"error" receipt with Log.i("GitGoodDebugReceipt") GG_RECEIPT:<id>:<json> fallback)
     • debug_route=TodayHub | ActiveWorkout | ...
     • debug_scenario=empty | mid_workout_pr | stale_draft | pending_debrief
          │
          ▼
   On-device / Emulator dogfooding + design-reviewer / gitgood-feedback
          │
          ▼
   iterate-feedback skill → Compose fix → Previews → verify-module
```

### Privacy & Storage Rules
- Real `.fitnotes` backups stay strictly in gitignored `training_data/`.
- All `:tools:sim` reports, snapshots, and Day-T queues created from real data live in gitignored `build/sim-reports/` only.
- All device screenshots, layout dumps, and `gitgood-feedback` bundles live in gitignored `.design-review/` only.
- Checked-in tests (in `:tools:sim` and `:app`) use **synthetic** SQLite DBs and fixtures exclusively.

---

## 3. Optional Future MCP Apps (`gitgood-sim-lab`)

Because `:tools:sim` emits self-contained, machine-readable JSON (`summary.json`, `diff.json`, `snapshot.json`, `day_workout.json`) and standalone HTML (`report.html`, `diff.html`), future tooling such as an optional `gitgood-sim-lab` MCP app can wrap `:tools:sim` cleanly without coupling to Android or Gradle internals:

- **Suggested tool surface:** `run_replay(dbPath)`, `trace_day(dbPath, date)`, `diff_config(dbPath, configPatch)`, `export_day_snapshot(dbPath, date)`.
- **Rendering:** Serve or embed `report.html` / `diff.html` directly (no external CDN dependencies) and return compact JSON summaries to the model so context stays lean.
- **Safety boundary:** Reject paths outside approved local directories, never echo raw personal exercise logs/comments into remote telemetry, and write all artifacts to gitignored `build/sim-reports/`.
