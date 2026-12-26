# Skill Retro (`skill-retro`)

Local-first Antigravity conversation telemetry, prompt-cache analytics, swarm tree rollups, right-click UI feedback dispatch, and 1-click `swarm-harder` Normal/Deep/Compare Retro launcher for **Git Good**.

## 1. Architecture & Storage

- **Engine & CLI (`tools/skill-retro/`):** Pure Node ESM (`node >= 22.5`, built-in `node:sqlite`, zero native compilation, zero imports from `tools/design-reviewer/`).
- **Plugin Bundle (`.agents/plugins/skill-retro/`):** Portable workspace plugin (`plugin.json`, `mcp_config.json`, `launch.mjs`, `sidecars/metadata-sync/{sidecar.json,run.mjs}`, `assets/logo.svg`, `skills/skill-retro/SKILL.md`). Linked into `~/.gemini/config/plugins/skill-retro` automatically by `node tools/scripts/doctor.mjs --fix`.
- **Out-of-Repo Data (`${PLUGIN_DATA}`):** Defaults to `~/.gemini/antigravity/plugin_data/skill-retro/`:
  - `index.sqlite` (WAL mode): derived numeric metrics (~1 KB/conversation), `cache_spikes`, `tool_failures`, `run_annotations` (`normal_retro_at`, `deep_retro_at`, `normal_override`, `deep_override`, legacy `excluded`, `force_include`), `imported_metrics` (`retro-metrics/v1`), and `ui_feedback_comments`.
  - `pricing.json`: editable relative/estimated per-1M-token rates (`unpricedModels` are surfaced explicitly, never guessed).
  - `sidecar/`: atomic file-queue IPC (`status.json`, `requests/`, `responses/`) between `mcp-server.mjs` and `sidecar-sync.mjs`.

## 2. Sidecar (`Skill Retro Sync & Launcher`)

Enable the `Skill Retro Sync & Launcher` sidecar under **Plugins → Skill Retro** in Antigravity to get:
- Automatic `ConversationService/ListConversations` hydration (exact conversation titles, `archived` flags, `projectId`, and authoritative `parentConversationId`/`rootConversationId`) on `retro_sync` and dashboard loads.
- 1-click `UpdateConversation` archiving via `retro_archive_runs` (atomic Antigravity + SQLite sync).
- 1-click `CreateConversation` launch for **Run Retro**, **Run Deep Retro**, and **Address UI Feedback** directly from both **Global** sidebar and **`aux_pane`** views (falls back cleanly to `app.sendMessage` in `aux_pane` or clipboard copy when the sidecar is off).

## 3. Retro Workflow (`swarm-harder`) & Ride-Along

- **Swarm-Harder Retros:** **Run Retro**, **Run Deep Retro**, and **Compare** prompts all run through `swarm-harder` (Step 1 slice-verified audit + LGTM gate, `TRIVIAL` fast-path when zero fixes are needed, Step 4 independent review, and **Step 5 scoped auto-commit** + `retro_annotate` + `retro_archive_runs`).
- **`Swarm · Retro` Ride-Along:** Retro runs are classified as `swarm-retro` (`Swarm · Retro` badge) and **always** remain eligible for both Normal and Deep retros so prior retro findings and fixes are verified alongside the next feature batch (or click **Run Retro** immediately for a 1-click meta-retro).

## 4. Privacy & Zero-PII Guarantee

- Derived telemetry stores **only** counts, timestamps, model/skill names, sanitized titles/signatures (`<= 80`/`140` chars, local home paths stripped), and token numbers.
- Raw prompt bodies, thinking text, and file contents from `transcript.jsonl` are **never** stored in SQLite; bounded windows are read on demand only via `retro_fetch_slice`.
- All checked-in tests use 100% synthetic fixtures (`projectsDir: '__none__'` or temp dirs) and never read live `~/.gemini/` transcripts.

## 5. Interactive MCP App (`ui://skill-retro/app.html`)

- Open via `open_skill_retro`, the side-pane **`+`** menu (`aux_pane`), or the left sidebar (`global`).
- **Action Strip:** **Run Retro** shows `quickFeatureRuns + quickRetroRuns` ride-along counts; **Run Deep Retro** covers longitudinal eligible runs (`Only since last deep` toggle).
- **Overview & Trends:** Per-conversation trend chart (`conversationPoints`, max 100 most recent eligible runs ordered oldest → newest), failure-mode Pareto, feedback batch ROI, and skill/model scorecards.
- **Runs & Selection Tab:** Segmented pills (`Normal (N)` | `Deep (M)` | `Not Selected (U)` | `All (T)`), split color-coded `Normal` (green) and `Deep` (cyan) inclusion checkboxes (non-eligible runs unchecked by default; independent per-kind manual overrides), `Swarm · Feedback` / `Swarm · Retro` / `Swarm` / `Other` badges, independent `Normal ✓` / `Deep ✓` badges, and `apiErrorSummary` + diagnostics in the drilldown.
- **Right-Click UI Feedback:** Right-click any UI element (outside text inputs) to inspect its `data-ui-target` chain, attach a comment, and dispatch via **`💬 Feedback (N)`** as a `swarm-harder` polish pass.

## 6. MCP Tools (`mcp-server.mjs`)

- **Model-visible (11):** `open_skill_retro`, `retro_sync`, `retro_list_runs`, `retro_inspect_run`, `retro_trends`, `retro_compare`, `retro_fetch_slice`, `retro_annotate`, `retro_import_metrics`, `retro_sync_metadata`, `retro_archive_runs`.
- **App-only (`visibility: ["app"]`, 12):** `app_get_dashboard`, `app_sync_now`, `app_inspect_run`, `app_prepare_retro_prompt`, `app_compare_cohorts`, `app_update_annotation`, `app_launch_conversation`, `app_list_ui_comments`, `app_save_ui_comment`, `app_delete_ui_comment`, `app_clear_ui_comments`, `app_prepare_ui_feedback_prompt`.

## 7. Permanent Allowlist (`/permissions`) & Hot-Restart

Add these 4 rules once under Antigravity **`/permissions`** (Global or Project Allowlist) to eliminate mid-retro approval prompts, and use `node tools/scripts/restart-mcp.mjs` after backend/UI edits:

```text
mcp(skill-retro_skill-retro/*)
command(node tools/scripts/restart-mcp.mjs)
command(git add)
command(git commit)
```

## 8. CLI, Build & Test

```powershell
node tools/skill-retro/bin/skill-retro.mjs sync [--force]
node tools/skill-retro/bin/skill-retro.mjs counts [--only-since-last-deep]
node tools/skill-retro/bin/skill-retro.mjs runs [--normal-eligible] [--deep-eligible] [--limit 20] [--batch-only]
node tools/skill-retro/bin/skill-retro.mjs inspect <runId>
node tools/skill-retro/bin/skill-retro.mjs trends [--bucket day|week|run] [--batch-only]
node tools/skill-retro/bin/skill-retro.mjs compare --before <tag> --after <tag>
node tools/skill-retro/bin/skill-retro.mjs slice <conversationId> --step <n> [--window 3]
node tools/skill-retro/bin/skill-retro.mjs annotate <runId> --retro-kind normal --reviewed [--notes "<text>"]
node tools/skill-retro/bin/skill-retro.mjs annotate <runId> --normal-override <include|exclude|auto> [--deep-override <include|exclude|auto>]
node tools/skill-retro/bin/skill-retro.mjs annotate <runId> --exclude
node tools/skill-retro/bin/skill-retro.mjs import-metrics <path>
node tools/skill-retro/bin/skill-retro.mjs export-metrics [--out <path>]

npm --prefix tools/skill-retro install
npm --prefix tools/skill-retro run build:ui
npm --prefix tools/skill-retro test
```
