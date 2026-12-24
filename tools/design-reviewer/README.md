# Git Good Lab — Antigravity MCP App & Design Reviewer

Interactive Android beta-testing cockpit (`gitgood-lab`) for **Git Good**: snap and drive connected Android/Z Fold devices, run PII-safe FitNotes Time-Machine Day-T replays, inspect Compose `testTag` trees, drop anchored UI feedback (`gitgood-feedback/v1`), and dispatch Swarm fixes directly inside Antigravity.

## 1. Workspace Plugin & Build (Portable Across Workstations)

The Antigravity plugin bundle lives directly inside the repository at `.agents/plugins/gitgood-lab/` (`plugin.json`, `mcp_config.json`, `launch.mjs`, `assets/logo.svg`, and `skills/gitgood-beta-loop/SKILL.md`), with zero hardcoded machine paths.

On first launch (or whenever `ui/*` changes), `.agents/plugins/gitgood-lab/launch.mjs` resolves the repo root through symlinks (`fs.realpathSync`), automatically runs `npm ci` (if `node_modules/` is missing), and builds `dist/app.html` (if missing or stale) before starting `mcp-server.mjs`.

Antigravity auto-discovers `.agents/plugins/gitgood-lab/` (skills & manifest) automatically on any clone. Because Antigravity's MCP server manager currently only auto-boots MCP servers present under `~/.gemini/config/plugins/`, link the workspace plugin once per new workstation (zero file duplication — edits in `.agents/plugins/gitgood-lab/` apply live):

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
- **Standalone HTTP Fallback:**
  ```powershell
  node tools/design-reviewer/server.mjs
  ```
  Opens at `http://127.0.0.1:4173` (reuses the same shared `lib/*` backend services and `.design-review/` storage).

## 3. Capabilities & Shortcuts

- **Live Mirrored Phone Viewport (`ui/live-mirror.js`, `ui/viewport.js`):**
  - Automatically streams the selected online device live via loopback WebSocket H.264 (`adb exec-out screenrecord` -> WebCodecs `VideoDecoder`, with automatic WebSocket PNG and MCP frame fallbacks) and follows foldable display/orientation switches.
  - Left-click tap, click-and-drag swipe, wheel scroll, hardware keys (`Back`, `Home`, `Recents`, `Enter`, `Del`), and inline text input control the live device directly without creating snapshots.
  - **Right-click** anywhere on the live screen freezes the frame, captures an **ephemeral** (in-memory) screenshot + Compose `testTag` hierarchy (`gg_route:<Route>`, pixel bounds, ancestor chain), and opens the comment popover at the clicked element (`Ctrl+Enter` save, `Esc` cancel).
  - Cancelling or closing the popover without adding a comment discards the ephemeral snapshot (nothing written to disk) and returns immediately to the live view. Saving a comment commits the snapshot to `.design-review/snapshots/`, renders amber numbered pins onto `<id>.annotated.png`, and stays on the snapshot so you can add more comments or click **Back to Live** (`Esc`).
- **FitNotes Time-Machine & Scenario Bar (`ui/timemachine-bar.js`):**
  - Lists `.fitnotes` backups in `training_data/` and aggregates **only** workout dates + exercise/set counts via read-only `node:sqlite` (`ZERO` exercise names or comments).
  - `◀ Prev Day` / `Next Day ▶` stepper + 1-click **Load Day T on Phone** (`node tools/scripts/sim.mjs export-snapshot` -> `adb push` -> `am start -S -W`).
  - Non-destructive Route Jumper (`TodayHub`, `ActiveWorkout`, etc.), DB-wipe-guarded Scenario Launcher (`empty`, `mid_workout_pr`, `stale_draft`, `pending_debrief`), **Rebuild & Install (`:app:installDebug`)**, and **Clear Sim**.
- **In-Memory Feedback Drawer (`ui/feedback-drawer.js`):**
  - Comments and right-click snapshots stay purely in memory (pins default to hidden; toggle with `P`).
  - Clicking **Address comments** resolves Kotlin source locations, screen/preview files, prototype refs, and docs, writes immutable per-batch annotated screenshots under `.design-review/batches/<batchId>/`, launches a new Jetski **`swarm-harder`** conversation (smart LGTM gate, Neon `architect`/`reviewer` + Hydrogen `impl`, single-pass Gradle verify + `:app:installDebug` + `adb-snap.mjs` visual proof for `@reviewer`, and scoped auto-commit on the current branch), and immediately clears memory so you can continue queuing new feedback batches without clashing with running sessions.
- **Keyboard Shortcuts:** `Esc` (Cancel comment / Return to Live), `B` (Boxes in snapshot mode), `P` (Pins in snapshot mode, off by default).

## 4. MCP Tool Surface (`mcp-server.mjs`)

- **Model-visible:** `open_beta_lab`, `list_open_comments`, `get_snapshot_info`, `mark_comment_resolved`.
- **App-only (`visibility: ["app"]`):** `get_session_state`, `get_live_mirror_info`, `get_live_frame`, `get_snapshot_image`, `discard_ephemeral_snapshot`, `delete_snapshot`, `list_devices`, `snap_screen`, `send_tap`, `send_swipe`, `send_text`, `send_key`, `save_comment`, `update_comment`, `delete_comment`, `clear_comments`, `save_annotated_png`, `deploy_debug`, `list_fitnotes_backups`, `list_fitnotes_dates`, `load_fitnotes_day`, `jump_route_or_scenario`, `clear_device_sim_data`.

## 5. Spawning a Swarm Fix Conversation (CLI)

- **Primary, required CLI method:**
  ```powershell
  agentapi new-conversation --model=pro --title="Git Good Lab — UI Feedback Swarm Fix" -- "<prompt>"
  ```
  On Windows, `agentapi` connects over loopback to the local Language Server; if blocked inside the terminal sandbox, rerun only the `agentapi` command with `BypassSandbox: true`.
- **Low-level fallback reference (only when `agentapi` is unavailable):** Use `curl.exe --max-time 5` against `http://$env:ANTIGRAVITY_LS_ADDRESS/product.v1.ConversationService/CreateConversation` with headers `Connect-Protocol-Version: 1` and `x-antigravity-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN` (see `plugin/skills/gitgood-beta-loop/SKILL.md` Section 4).

## 6. Privacy & Hygiene

All captured screenshots, layout dumps, `.design-review/feedback.json`, `.design-review/feedback.md`, `training_data/*.fitnotes`, and `build/sim-reports/` remain strictly gitignored and are never committed or packaged in APKs.

## 7. Tests

```powershell
Push-Location tools/design-reviewer
npm test
Pop-Location
```
