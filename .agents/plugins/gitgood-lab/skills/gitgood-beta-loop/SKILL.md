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
- **Hot-restart MCP server after backend edits:**
  ```powershell
  curl.exe --max-time 5 -sS -X POST "http://$env:ANTIGRAVITY_LS_ADDRESS/exa.language_server_pb.LanguageServerService/RefreshMcpServers" `
    -H "Content-Type: application/json" `
    -H "x-codeium-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN" `
    -d '{\"serverName\":\"gitgood-lab_gitgood-lab\"}'
  ```

## 2. Inspect & Resolve Open Feedback

- **Self-contained batches dispatched from Git Good Lab (`Address comments`):** All feedback items, pre-resolved source/doc/prototype pointers, and annotated screenshot paths (`.design-review/batches/<batchId>/`) are inline in the prompt (`swarm-harder` stores the living plan out-of-repo in `scratch/plan.md`). Emit the requested 1-line immediate ack alongside reading `swarm-harder/SKILL.md`, do **NOT** read `.design-review/feedback.json`, and do **NOT** call `mark_comment_resolved`.
- **Legacy shared `.design-review/feedback.json` sessions:**
  1. Call `list_open_comments` and `get_snapshot_info` (or read `.design-review/feedback.json` and `.design-review/feedback.md`).
  2. Inspect any referenced `.annotated.png` or raw `.png` under `.design-review/snapshots/`.
  3. Resolve `gg_route:<Route>` and `testTag` values using `docs/CODEBASE_MAP.md` and `.agents/skills/iterate-feedback/SKILL.md`, apply fixes under `:feature:*` / `:core:ui-common`, verify with `node tools/scripts/gradle.mjs` and `node tools/scripts/audit-hygiene.mjs`, and deploy with `:app:installDebug` if an online ADB device is attached.
  4. Call `mark_comment_resolved` (`{ uid, resolved: true, resolutionNote }`) for each addressed comment so `.design-review/feedback.json` and `.design-review/feedback.md` stay synchronized.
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

Inside the **Git Good Lab** drawer (both **Global** and **aux_pane** views), enabling **Git Good Lab Dispatcher** under **Plugins → Git Good Lab** (`[gitgood-lab](customization://gitgood-lab)`) enables 1-click dispatch with explicit **Project** and **Model** dropdowns (default `gemini-4-neon-high`, no silent model fallback) and optional **Auto-install & snap on phone**.

When spawning from an agent CLI, **always use the built-in `agentapi` CLI** with an explicit valid `--model` ID to spawn a true root-level interactive conversation (`parentConversationId: ""`, `nestingDepth: 0`, bound to the active workspace):

```powershell
agentapi new-conversation --model=gemini-4-neon-high --title="Git Good Lab — UI Feedback Swarm Fix" -- "Run the swarm-harder skill (.agents/skills/swarm-harder/SKILL.md) to address all open feedback following .agents/skills/iterate-feedback/SKILL.md, compose-mvvm-slice, and verify-module. Use the smart LGTM gate (auto-proceed on CLEAR UI tweaks; pause for LGTM if ambiguous/creative/cross-layer). In Step 3 run a single combined node tools/scripts/gradle.mjs verify + :app:installDebug pass when an online device is attached and snap a verification screenshot with node tools/scripts/adb-snap.mjs for reviewer in Step 4. After reviewer PASS and cleanup, stage only the files touched by the run (never .design-review/, training_data/, build/sim-reports/, or .retros/) and create a scoped conventional git commit on the current branch."
```

> **Windows Sandbox Note:** `agentapi` connects over loopback to the local Language Server. If loopback is blocked inside the terminal sandbox, rerun only the `agentapi` command with `BypassSandbox: true`.

Link the returned conversation ID as `[Git Good Lab Swarm Fix](conversation://<id>)`.

### Low-Level Fallback Reference (`agentapi` Unavailable Only)

Use `product.v1.ConversationService/CreateConversation` via `curl.exe --max-time 5` **only** when the `agentapi` CLI is unavailable (retry only the `curl.exe` step with `BypassSandbox: true` if loopback HTTP is blocked inside the sandbox):

```powershell
$payload = @{
  projectId = $env:ANTIGRAVITY_PROJECT_ID
  title     = "Git Good Lab — UI Feedback Swarm Fix"
  model     = "gemini-4-neon-high"
  tags      = @("gitgood-lab", "iterate-feedback", "swarm-harder")
  prompt    = @(@{ text = "Run the swarm-harder skill (.agents/skills/swarm-harder/SKILL.md) to address all open feedback following .agents/skills/iterate-feedback/SKILL.md, compose-mvvm-slice, and verify-module. Use the smart LGTM gate (auto-proceed on CLEAR UI tweaks; pause for LGTM if ambiguous/creative/cross-layer). In Step 3 run a single combined node tools/scripts/gradle.mjs verify + :app:installDebug pass when an online device is attached and snap a verification screenshot with node tools/scripts/adb-snap.mjs for reviewer in Step 4. After reviewer PASS and cleanup, stage only the files touched by the run (never .design-review/, training_data/, build/sim-reports/, or .retros/) and create a scoped conventional git commit on the current branch." })
} | ConvertTo-Json -Depth 4 -Compress

curl.exe --max-time 5 -sS -X POST `
  "http://$env:ANTIGRAVITY_LS_ADDRESS/product.v1.ConversationService/CreateConversation" `
  -H "Content-Type: application/json" `
  -H "Connect-Protocol-Version: 1" `
  -H "x-antigravity-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN" `
  -d $payload
```

Verify the headers (`Connect-Protocol-Version: 1` + `x-antigravity-csrf-token`) and link the returned `conversation.id` as `[Git Good Lab Swarm Fix](conversation://<id>)`.
