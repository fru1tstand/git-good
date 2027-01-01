# Git Good Lab — Antigravity MCP App & Design Reviewer

Interactive Android beta-testing cockpit (`gitgood-lab`) for **Git Good**: snap and drive connected Android/Z Fold devices, run PII-safe FitNotes Time-Machine Day-T replays, inspect Compose `testTag` trees, drop anchored UI feedback (`gitgood-feedback/v1`), and dispatch Swarm fixes directly inside Antigravity.

## 1. Workspace Plugin & Build (Portable Across Workstations)

The Antigravity plugin bundle lives directly inside the repository at `.agents/plugins/gitgood-lab/` (`plugin.json`, `mcp_config.json`, `launch.mjs`, `sidecars/dispatcher/`, `assets/logo.svg`, and `skills/{gitgood-beta-loop,refresh-models}/SKILL.md`), with zero hardcoded machine paths.

On first launch (or whenever `ui/*` changes), `.agents/plugins/gitgood-lab/launch.mjs` resolves the repo root through symlinks (`fs.realpathSync`), automatically runs `npm ci` (if `node_modules/` is missing), and builds `dist/app.html` (if missing or stale) before starting `mcp-server.mjs`.

Antigravity auto-discovers `.agents/plugins/gitgood-lab/` (skills, sidecar manifest, & plugin metadata) automatically on any clone. Because Antigravity's MCP server manager currently only auto-boots MCP servers present under `~/.gemini/config/plugins/`, link the workspace plugin once per new workstation (zero file duplication — edits in `.agents/plugins/gitgood-lab/` apply live), and enable **Git Good Lab Dispatcher** under **Plugins → Git Good Lab** (`[gitgood-lab](customization://gitgood-lab)`):

```powershell
# Windows (PowerShell)
New-Item -ItemType Junction -Path "$env:USERPROFILE\.gemini\config\plugins\gitgood-lab" -Target "$PWD\.agents\plugins\gitgood-lab"
```

```bash
# macOS / Linux
ln -s "$PWD/.agents/plugins/gitgood-lab" "$HOME/.gemini/config/plugins/gitgood-lab"
```

To build or test manually:

```powershell
Push-Location tools/design-reviewer
npm install
npm run build:ui
npm test
Pop-Location
```

Manage or toggle the plugin via `[gitgood-lab](customization://gitgood-lab)`.

## 2. Launching Git Good Lab

- **Inside Antigravity:**
  - Call the `open_beta_lab` MCP tool (auto-opens the **Git Good Lab** side pane `aux_pane`), or
  - Open **Git Good Lab** from the side-pane **`+`** menu or left sidebar (**`global`** view).

## 3. Capabilities & Shortcuts

- **Live Mirrored Phone Viewport (`ui/live-mirror.js`, `ui/avcc-decoder.js`, `ui/viewport.js`, `ui/overlays.js`):**
  - Requires Android CLI (`android`) on the workstation. Streams the selected online device at up to 60fps via Antigravity's shared **Android CLI Device Hub** (`screen-sharing-agent`, never spawning a competing private sidecar; discovered via backward chunked `sidecar.log` scan up to 2 MiB) into a WebCodecs AVCC + `requestAnimationFrame`-coalesced `<canvas>` pipeline, with a clickable `LIVE · <BACKEND> · <N>fps` status pill (`#metaLivePill` — turns amber when degraded to `SCREENRECORD`, `PNG`, or `FALLBACK` with full error details in its tooltip, and clicks force-retry shared Device Hub H.264). Transient decode/stream stalls never auto-downgrade to 1fps PNG (reserving PNG strictly for permanent WebCodecs-unsupported environments) and automatically degrade to resolution-capped `adb exec-out screenrecord` H.264 when Device Hub is unavailable or busy. Diagnostics log to gitignored `.design-review/live-mirror.log` (256 KB rolling JSONL) and auto-upsert a deduplicated `PLUGIN` diagnostic comment on unrecovered mirror errors (automatically clearing unedited auto-comments once healthy Device Hub H.264 resumes). Follows foldable display/orientation transitions automatically.
  - Left-click tap, click-and-drag swipe, wheel scroll, hardware keys (`Back`, `Home`, `Recents`, `Enter`, `Del`), and inline text input control the live device directly without creating snapshots.
  - **Right-click (Phone)** anywhere on the live screen freezes the frame, captures an **ephemeral** (in-memory) screenshot + Compose `testTag` hierarchy (`gg_route:<Route>`, pixel bounds, ancestor chain), and opens the comment popover at the clicked element (`Ctrl+Enter` save, `Esc` cancel). In snapshot mode, hovering elements displays an edge-clamped monospace `testTag`/`designId` pill directly on the `#hoverBox`.
  - Cancelling or closing the popover without adding a comment discards the ephemeral snapshot (nothing written to disk) and returns immediately to the live view. Saving a comment commits the snapshot to `.design-review/snapshots/`, renders amber numbered pins onto `<id>.annotated.png`, and stays on the snapshot so you can add more comments or click **Back to Live** (`Esc`).
- **Plugin Self-Feedback & Resizable Popover (`ui/plugin-inspector.js`, `ui/popover.js`):**
  - **Right-click (Plugin UI)** any Git Good Lab element inside `#appShell` outside `#screenFrame` (excluding `#commentPopover`, confirmation modals, and focused text inputs; hold `Shift+Right-click` for the native browser menu) to queue `PLUGIN` feedback — even when zero Android devices are connected.
  - Clicking an error `#statusBanner` (**Click to add comment**, `ui/status-banner.js`) one-click queues the error message, sanitized failing MCP tool/args/errorCode, live device/mirror/route/clock/sidecar/layout state, and trigger element metadata directly into `#feedbackDrawer` as a `PLUGIN` comment.
  - Captures structured DOM/CSS/layout metadata (`selector`, `domId`, `classes`, `panel`, computed styles, viewport state, HTML snippet — no PNG screenshot) and resolves exact `tools/design-reviewer/ui/{template.html,styles.css,*.js}:line` pointers server-side.
  - Comment `<textarea>` auto-grows monotonically up to 10 lines as typed (never shrinking on delete) and supports manual width/height resizing (`resize: both`) with `#commentPopover` resizing in lockstep.
- **Left Controls & FitNotes Time-Machine Shelf (`ui/timemachine-bar.js`, `ui/date-utils.js`):**
  - Headerless 3-column wide layout (`>= 1280px`) puts device selection, **Restart Plugin**, **Rebuild & Install**, and the **Debug Overlay: On/Off** toggle in `#leftShelf` alongside App Clock, FitNotes, and Navigation & Scenarios, with the expanded unified **Feedback & Snapshots** drawer (`#rightDock` / `#feedbackDrawer`) on the right. On medium viewports (`960–1279px`), `#rightDock` presents the unified **Feedback & Snapshots** drawer in a compact single column; on compact (`< 960px`), segmented tabs switch between Phone, Controls, and Feedback.
  - Lists `.fitnotes` backups in `training_data/` and aggregates **only** workout dates + exercise/set counts via read-only `node:sqlite` (`ZERO` exercise names or comments).
  - `◀` / `▶` workout date stepper + 1-click **Load Day T (Wipe & Replay)** (`node tools/scripts/sim.mjs export-snapshot` -> `run-as me.fru1t.gitgood` internal `files/sim/` staging with `/sdcard/Android/data/me.fru1t.gitgood/files/sim/` fallback -> `am start -S -W`).
  - Flanked App Clock stepper (`-1M`, `-1W`, `-1D`, `[date]`, `+1D`, `+1W`, `+1M`, pre-filled to local today when unpinned) + non-destructive **Set Date** / **Reset Clock** (`set_app_clock`), warm-launched **Stage to Today** / **Simulate Workout** (`apply_fitnotes_workout`), and **Import `<X>` Workouts** (`import_fitnotes_workouts`, anchoring to the backup's latest workout date, overwriting existing commits on matched dates, and queuing a consolidated editable snapshot-less `APP` note in `#feedbackDrawer` whenever unmatched exercises are dropped by import, stage, or simulate).
  - Non-destructive Route Jumper (`TodayHub`, `ActiveWorkout`, etc.), DB-wipe-guarded Scenario Launcher (`empty`, `mid_workout_pr`, `stale_draft`, `pending_debrief`), **Rebuild & Install (`:app:installDebug`)**, **Clear Sim**, and 1-click **Wipe Git Good DB** (`wipe_device_db`, wiping Room + reseeding catalog/starter plans while preserving unit/audio prefs and Tink API keys).
- **1-Click Restart Plugin Button (`ui/plugin-restart.js`, `lib/plugin-status.mjs`):**
  - Positioned in the Left Shelf immediately left of **Rebuild & Install**. Dimmed when up-to-date (still clickable anytime to force rebuild & restart) and highlighted when pending UI, backend, or sidecar changes are detected via SHA-256 build/boot fingerprints (`data-ui-build`) on 60s visible-tab polls and throttled `focus`/`visibilitychange` checks.
  - Gracefully suspends the live mirror (`suspendForRestart` / `stopSessions('plugin_restarting')` without triggering fallback or false diagnostics), rebuilds `dist/app.html` if stale, auto-recycles a stale or legacy `sidecar-dispatcher.mjs` process (via `restart_sidecar` IPC or safe PID termination relying on `sidecar.json` `restart_policy: "always"`) and waits for the fresh sidecar, then triggers `restart_mcp` (`RefreshMcpServers`), polls `get_session_state` until the new `serverBootId` reconnects, and resumes the live mirror onto the fresh `wsUrl`/`token`.
- **Connected Right Dock — Unified Snapshots & Durable Feedback Drawer (`ui/feedback-drawer.js`, `ui/dispatch-controls.js`):**
  - When an online device is connected, **Live Device** stays pinned at the top of `#feedbackDrawer` (`#liveDeviceSlot`) with a one-click **Back to Live ↩** control; clicking **Live Device** while already in Live mode resyncs/restarts the active live stream (and automatically escalates to a full reconnect if stalled). Commented APP snapshots render directly inline as grouped cards (thumbnail + nested `.comment-card`s with global pin numbers, route header, and per-snapshot delete), followed by any `PLUGIN` comments grouped under **Git Good Lab UI**. Comments (`APP` and `PLUGIN`) and right-click snapshots persist atomically in a server-side draft queue (`${PLUGIN_DATA}/drafts/` or `.design-review/drafts/`) isolated from `.design-review/feedback.json` and surviving reloads/plugin updates (`Boxes [B]` and `Pins [P]` toggles sit in the Feedback header; pins default to hidden).
  - **Dispatch Controls:** Displays live **Sidecar On/Off** status, a **Project** dropdown (discovered via `ListConversations` on view open / `↻` plus `+` inline Project UUID/alias form), a **Model** dropdown backed by `${PLUGIN_DATA}/models-cache.json` (default `gemini-4-hydrogen-high`; fails loudly if unavailable/downgraded with zero silent fallback), manual **`↻`** refresh (refreshes projects immediately and spawns a lightweight `flash` helper running `.agents/plugins/gitgood-lab/skills/refresh-models/SKILL.md` to update `models-cache.json`, then auto-archives it), and an **Auto-install on phone** checkbox (default `ON` for app batches; installs `:app:installDebug` when connected while static visuals verify via Tier 1 `preview-snap.mjs`).
  - Clicking **Address comments** partitions queued comments into `app` and `plugin` scopes and launches up to 2 separate `swarm-harder` conversations (only for non-empty scopes; `['gitgood-lab', 'iterate-feedback', 'swarm-harder']` for app vs `['gitgood-lab', 'plugin-feedback', 'swarm-harder']` for plugin). Plugin-fix batches skip Gradle/`:app:installDebug`/`adb-snap.mjs` and skip auto-running `restart-mcp.mjs`, leaving restarts to **Restart Plugin**. Only dispatched comment UIDs are removed via `remove_draft_comments`, keeping concurrent feedback and failed scopes intact.
- **Keyboard Shortcuts:** `Esc` (Cancel comment / Return to Live), `B` (Boxes in snapshot mode), `P` (Pins in snapshot mode, off by default).

## 4. MCP Tool Surface (`mcp-server.mjs`)

- **Model-visible (5):** `open_beta_lab`, `list_open_comments`, `get_snapshot_info`, `mark_comment_resolved`, `update_model_catalog`.
- **App-only (`visibility: ["app"]`, 42):** `get_session_state`, `get_live_mirror_info`, `get_live_frame`, `get_snapshot_image`, `discard_ephemeral_snapshot`, `delete_snapshot`, `list_devices`, `snap_screen`, `send_tap`, `send_swipe`, `send_text`, `send_key`, `save_comment`, `update_comment`, `delete_comment`, `clear_comments`, `save_annotated_png`, `get_draft_snapshot_assets`, `save_draft_comment`, `update_draft_comment`, `delete_draft_comment`, `remove_draft_comments`, `delete_draft_snapshot`, `clear_draft_queue`, `save_dispatch_prefs`, `refresh_dispatch_catalog`, `get_dispatch_catalog`, `prepare_feedback_batch`, `spawn_swarm_conversation`, `get_plugin_status`, `restart_plugin`, `deploy_debug`, `list_fitnotes_backups`, `list_fitnotes_dates`, `load_fitnotes_day`, `set_app_clock`, `set_debug_overlay`, `apply_fitnotes_workout`, `import_fitnotes_workouts`, `wipe_device_db`, `jump_route_or_scenario`, `clear_device_sim_data`.

## 5. Spawning a Swarm Fix Conversation

- **1-Click Global & Side Pane Dispatch (Primary):** Enable **Git Good Lab Dispatcher** (`sidecars/dispatcher/sidecar.json`) under **Plugins → Git Good Lab** (`[gitgood-lab](customization://gitgood-lab)`). The sidecar keeps `ANTIGRAVITY_LS_ADDRESS` & `ANTIGRAVITY_CSRF_TOKEN` strictly in memory and dispatches `CreateConversation` / `ListConversations` via atomic file-queue IPC under `${PLUGIN_DATA}/dispatch/`.
- **Agent CLI Method:**
  ```powershell
  agentapi new-conversation --model=gemini-4-hydrogen-high --title="Git Good Lab — UI Feedback Swarm Fix" -- "<prompt>"
  ```
  On Windows, `agentapi` connects over loopback to the local Language Server; if blocked inside the terminal sandbox, rerun only the `agentapi` command with `BypassSandbox: true`.
- **Low-level fallback reference (only when `agentapi` is unavailable):** Use `curl.exe --max-time 5` against `http://$env:ANTIGRAVITY_LS_ADDRESS/product.v1.ConversationService/CreateConversation` with headers `Connect-Protocol-Version: 1` and `x-antigravity-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN` (see `.agents/plugins/gitgood-lab/skills/gitgood-beta-loop/SKILL.md` Section 4).

## 6. Privacy & Hygiene

All captured screenshots, layout dumps, `.design-review/feedback.json`, `.design-review/feedback.md`, `training_data/*.fitnotes`, and `build/sim-reports/` remain strictly gitignored and are never committed or packaged in APKs.

## 7. Tests

```powershell
Push-Location tools/design-reviewer
npm test
Pop-Location
```
