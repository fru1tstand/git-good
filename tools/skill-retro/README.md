# Skill Retro (`skill-retro`)

Local-first Antigravity conversation telemetry, prompt-cache analytics, swarm tree rollups, right-click UI feedback dispatch, and 1-click Normal/Deep Retro launcher for **Git Good**.

## 1. Architecture & Storage

- **Engine & CLI (`tools/skill-retro/`):** Pure Node ESM (`node >= 22.5`, built-in `node:sqlite`, zero native compilation, zero imports from `tools/design-reviewer/`).
- **Plugin Bundle (`.agents/plugins/skill-retro/`):** Portable workspace plugin (`plugin.json`, `mcp_config.json`, `launch.mjs`, `sidecars/metadata-sync/{sidecar.json,run.mjs}`, `assets/logo.svg`, `skills/skill-retro/SKILL.md`). Linked into `~/.gemini/config/plugins/skill-retro` automatically by `node tools/scripts/doctor.mjs --fix`.
- **Out-of-Repo Data (`${PLUGIN_DATA}`):** Defaults to `~/.gemini/antigravity/plugin_data/skill-retro/`:
  - `index.sqlite` (WAL mode): derived numeric metrics (~1 KB/conversation), `cache_spikes`, `tool_failures`, `run_annotations` (`normal_retro_at`, `deep_retro_at`, `excluded`, `force_include`), `imported_metrics` (`retro-metrics/v1`), and `ui_feedback_comments`.
  - `pricing.json`: editable relative/estimated per-1M-token rates (`unpricedModels` are surfaced explicitly, never guessed).
  - `sidecar/`: atomic file-queue IPC (`status.json`, `requests/`, `responses/`) between `mcp-server.mjs` and `sidecar-sync.mjs`.

## 2. Sidecar (`Skill Retro Sync & Launcher`)

Enable the `Skill Retro Sync & Launcher` sidecar under **Plugins → Skill Retro** in Antigravity to get:
- Automatic `ConversationService/ListConversations` hydration (exact conversation titles, `archived` flags, `projectId`, and authoritative `parentConversationId`/`rootConversationId`).
- 1-click `CreateConversation` launch for **Run Retro**, **Run Deep Retro**, and **Address UI Feedback** directly from both **Global** sidebar and **`aux_pane`** views (no copy-paste needed; falls back cleanly to `app.sendMessage` in `aux_pane` or clipboard copy when the sidecar is off).

## 3. Privacy & Zero-PII Guarantee

- Derived telemetry stores **only** counts, timestamps, model/skill names, sanitized titles/signatures (`<= 80`/`140` chars, local home paths stripped), and token numbers.
- Raw prompt bodies, thinking text, and file contents from `transcript.jsonl` are **never** stored in SQLite; bounded windows are read on demand only via `retro_fetch_slice`.
- All checked-in tests use 100% synthetic fixtures (`projectsDir: '__none__'` or temp dirs) and never read live `~/.gemini/` transcripts.

## 4. Interactive MCP App (`ui://skill-retro/app.html`)

- Open via `open_skill_retro`, the side-pane **`+`** menu (`aux_pane`), or the left sidebar (`global`).
- **Action Strip:**
  - **Run Retro** — exact count of non-excluded `Swarm · Feedback` and `Swarm` runs (including archived) with `normal_retro_at IS NULL`, plus manual `force_include` runs.
  - **Run Deep Retro** — longitudinal count of non-excluded `Swarm · Feedback` and `Swarm` runs in the active scope (with optional `Only since last deep` toggle).
- **Runs & Selection Tab:** Segmented pills (`Next Retro (N)` | `Excluded / Done (M)` | `All (T)`), per-row `Exclude from retros` checkbox + `+Force` chip, `Swarm · Feedback` / `Swarm` / `Other` badges, independent `Normal ✓` / `Deep ✓` badges, `Archived` indicator, and inclusion reason pills.
- **Right-Click UI Feedback:** Right-click any UI element (outside text inputs) to inspect its `data-ui-target` leaf-to-parent chain and mapped `tools/skill-retro/` source file, attach a comment, and dispatch open comments via the top-bar **`💬 Feedback (N)`** drawer as a `swarm-harder` polish pass.

## 5. MCP Tools (`mcp-server.mjs`)

- **Model-visible (10):** `open_skill_retro`, `retro_sync`, `retro_list_runs`, `retro_inspect_run`, `retro_trends`, `retro_compare`, `retro_fetch_slice`, `retro_annotate`, `retro_import_metrics`, `retro_sync_metadata`.
- **App-only (`visibility: ["app"]`, 12):** `app_get_dashboard`, `app_sync_now`, `app_inspect_run`, `app_prepare_retro_prompt`, `app_compare_cohorts`, `app_update_annotation`, `app_launch_conversation`, `app_list_ui_comments`, `app_save_ui_comment`, `app_delete_ui_comment`, `app_clear_ui_comments`, `app_prepare_ui_feedback_prompt`.

## 6. CLI (`bin/skill-retro.mjs`)

```powershell
node tools/skill-retro/bin/skill-retro.mjs sync [--force]
node tools/skill-retro/bin/skill-retro.mjs counts [--only-since-last-deep]
node tools/skill-retro/bin/skill-retro.mjs runs [--normal-eligible] [--deep-eligible] [--limit 20] [--batch-only]
node tools/skill-retro/bin/skill-retro.mjs inspect <runId>
node tools/skill-retro/bin/skill-retro.mjs trends [--bucket day|week|run] [--batch-only]
node tools/skill-retro/bin/skill-retro.mjs compare --before <tag> --after <tag>
node tools/skill-retro/bin/skill-retro.mjs slice <conversationId> --step <n> [--window 3]
node tools/skill-retro/bin/skill-retro.mjs annotate <runId> --retro-kind normal --reviewed
node tools/skill-retro/bin/skill-retro.mjs annotate <runId> --exclude
node tools/skill-retro/bin/skill-retro.mjs import-metrics <path>
node tools/skill-retro/bin/skill-retro.mjs export-metrics [--out <path>]
```

## 7. Build & Test

```powershell
Push-Location tools/skill-retro
npm install
npm run build:ui
npm test
Pop-Location
```
