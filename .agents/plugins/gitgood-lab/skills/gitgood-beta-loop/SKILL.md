---
name: gitgood-beta-loop
description: >-
  Operates the Git Good Lab MCP App, reads/resolves on-device UI critique from
  .design-review/feedback.json, drives FitNotes Time-Machine Day-T replays on
  connected Android devices, and dispatches Swarm UI-fix conversations.
---

# Git Good Beta Loop (`gitgood-lab`)

Use this skill to open **Git Good Lab**, inspect or resolve device UI feedback, drive FitNotes Time-Machine Day-T dogfood sessions, or dispatch a Swarm fix conversation.

## 1. Open Git Good Lab

- **Preferred (inside Antigravity):** Call the `gitgood-lab` MCP tool `open_beta_lab` (all arguments optional: `initialTab`, `device`, `route`). Calling `open_beta_lab` opens or focuses the **Git Good Lab** side pane (`aux_pane`). Users can also open it manually from the side-pane `+` menu or the left sidebar **Git Good Lab** entry.
- **Workspace-bundled plugin:** Lives at `.agents/plugins/gitgood-lab/` (auto-discovered by Antigravity on any workstation; `launch.mjs` bootstraps `tools/design-reviewer` dependencies and `dist/app.html` automatically; `sidecars/dispatcher/` powers 1-click Global dispatch and Project/Model catalog refresh; `skills/refresh-models/SKILL.md` handles `update_model_catalog`).
- **Fallback standalone browser UI:** If running outside Antigravity or testing localhost directly, start:
  ```powershell
  node tools/design-reviewer/server.mjs
  ```
  and open `http://127.0.0.1:4173`.
- **Plugin management link:** `[gitgood-lab](customization://gitgood-lab)`.
- **Hot-restart MCP server after backend/UI edits:** Follow `.agents/skills/restart-mcp/SKILL.md` and run the single whitelistable command (retry with `BypassSandbox: true` on Windows if loopback is blocked in the sandbox):
  ```bash
  node tools/scripts/restart-mcp.mjs
  ```

## 2. Inspect & Resolve Open Feedback

- **Self-contained batches dispatched from Git Good Lab (`Address comments`):** All feedback items, pre-resolved source/doc/prototype pointers, and annotated screenshot paths (`.design-review/batches/<batchId>/`) are inline in the prompt (`swarm-harder` stores the living plan out-of-repo in `scratch/plan.md`). Emit the requested 1-line immediate ack alongside reading `swarm-harder/SKILL.md`, do **NOT** read `.design-review/feedback.json`, and do **NOT** call `mark_comment_resolved`.
- **Legacy shared `.design-review/feedback.json` fallback (non-batch sessions only):** Call `list_open_comments` / `get_snapshot_info`, resolve via `docs/CODEBASE_MAP.md` + `iterate-feedback/SKILL.md`, verify with `gradle.mjs` + `audit-hygiene.mjs`, and mark resolved via `mark_comment_resolved`.
- **Model catalog refresh (`refresh-models` skill):** When refreshing models for Git Good Lab, call `swarm(action="models", all=true)` and pass the `display_names` map to `update_model_catalog({ models })`.

## 3. Run FitNotes Time-Machine Day-T Replays (PII-Safe)

- **Via Git Good Lab UI:** Use the **Time-Machine** bar (`list_fitnotes_backups` -> `list_fitnotes_dates` -> `◀ Prev Day` / `Next Day ▶` -> **Load Day T on Phone**).
- **Via CLI (mirrors `simulate-fitnotes` and `device-dogfood`):**
  1. Export Day T-1 snapshot + Day T workout queue to gitignored `build/sim-reports/day-t`:
     ```bash
     node tools/scripts/sim.mjs export-snapshot --db training_data/<backup>.fitnotes --date <YYYY-MM-DD> --out build/sim-reports/day-t
     ```
  2. Push to app-specific external storage and cold-start `MainActivity` with exact `DebugLaunchExtras` keys:
     ```powershell
     adb shell mkdir -p /sdcard/Android/data/me.fru1t.gitgood/files/sim
     adb push build/sim-reports/day-t/snapshot.json /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_snapshot.json
     adb push build/sim-reports/day-t/day_workout.json /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_day_workout.json
     adb shell am start -S -W -n me.fru1t.gitgood/.MainActivity `
       --es debug_clock_date <YYYY-MM-DD> `
       --es debug_snapshot_path /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_snapshot.json `
       --es debug_workout_queue_path /sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_day_workout.json `
       --es debug_route TodayHub
     ```
- **Cleanup & Safety Guardrails:**
  - `debug_scenario` (`empty`, `mid_workout_pr`, `stale_draft`, `pending_debrief`) **wipes the debug app's Room DB** — confirm explicitly before running it.
  - When done testing Time-Machine replays, clean device sim files via **Clear Sim Data** (`clear_device_sim_data`) or `adb shell rm -rf /sdcard/Android/data/me.fru1t.gitgood/files/sim` and cold-restart `MainActivity` without extras.
  - **Strict PII Hygiene:** Never query, print, copy, or commit raw FitNotes exercise names, weights, reps, comments, `training_data/`, `build/sim-reports/`, or `.design-review/` artifacts.

## 4. Spawn a Swarm Fix Conversation

Inside the **Git Good Lab** drawer (both **Global** and **aux_pane** views), enabling **Git Good Lab Dispatcher** under **Plugins → Git Good Lab** (`[gitgood-lab](customization://gitgood-lab)`) enables 1-click dispatch with explicit **Project** and **Model** dropdowns (default `gemini-4-hydrogen-high` for the coordinator while `architect`/`reviewer` stay on `Gemini Neon (High)`, no silent model fallback) and optional **Auto-install on phone**.

When spawning from an agent CLI, **always use the built-in `agentapi` CLI** with an explicit valid `--model` ID to spawn a true root-level interactive conversation (`parentConversationId: ""`, `nestingDepth: 0`, bound to the active workspace):

```powershell
agentapi new-conversation --model=gemini-4-hydrogen-high --title="Git Good Lab — UI Feedback Swarm Fix" -- "Run the swarm-harder skill (.agents/skills/swarm-harder/SKILL.md) to address all open feedback following .agents/skills/iterate-feedback/SKILL.md, compose-mvvm-slice, and verify-module. Use swarm-harder's orthogonal gate (AUTO_PROCEED vs NEEDS_LGTM) and rigor (LIGHTWEIGHT vs STANDARD). In Step 3 run a single combined node tools/scripts/gradle.mjs --continue verify + :app:installDebug pass when an online device is attached (launching MainActivity), verify static UI via Tier 1 node tools/scripts/preview-snap.mjs (posting exact full absolute PNG paths) and reserve adb-snap.mjs strictly for interactive/device-only E2E. After reviewer PASS and cleanup, stage only the files touched by the run (never .design-review/, training_data/, or build/sim-reports/) and create a scoped conventional git commit on the current branch."
```

> **Windows Sandbox Note:** `agentapi` connects over loopback to the local Language Server. If loopback is blocked inside the terminal sandbox, rerun only the `agentapi` command with `BypassSandbox: true`.

Link the returned conversation ID as `[Git Good Lab Swarm Fix](conversation://<id>)`.

- **Low-level fallback (`agentapi` unavailable only):** `POST http://$env:ANTIGRAVITY_LS_ADDRESS/product.v1.ConversationService/CreateConversation` with headers `Connect-Protocol-Version: 1` and `x-antigravity-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN` (`curl.exe --max-time 5`, `BypassSandbox: true` if loopback is blocked) and JSON `{ projectId, title, model, tags, prompt: [{ text }] }`.
