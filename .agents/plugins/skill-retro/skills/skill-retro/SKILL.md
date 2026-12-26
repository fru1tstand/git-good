---
name: skill-retro
description: >-
  Audits Git Good Antigravity conversations, swarm trees, prompt-cache efficiency,
  tool/sandbox failures, and workflow trends using local SQLite telemetry (`skill-retro`
  MCP server) — supporting Normal Retros (all non-excluded Swarm runs not yet in a normal
  retro), Deep Retros (longitudinal trends & before/after comparisons), repo hygiene checks,
  and optional archiving.
---

# Skill Retro & Optimization Runbook (`skill-retro`)

Use this skill for **Normal Retros** (all eligible `Swarm · Feedback` and `Swarm` runs with `normal_retro_at IS NULL`), **Deep Retros** (longitudinal trends, skill scorecards, feedback-batch ROI, or before/after comparisons across 100+ runs), or whenever launched via **Run Retro** / **Run Deep Retro** in the **Skill Retro** MCP App.

## 1. Sync & Inspect Telemetry First (Zero Context Bloat)

Never bulk-read raw `transcript.jsonl` files into coordinator context. Query the pre-indexed SQLite metrics via `skill-retro` MCP tools (or `node tools/skill-retro/bin/skill-retro.mjs`):

1. **Refresh the local index:**
   - Call `retro_sync` (`{}` for incremental, `{ force: true }` only if needed).
   - **Sidecar metadata hydration:** When the `Skill Retro Sync & Launcher` sidecar (`sidecars/metadata-sync`) is enabled in **Plugins → Skill Retro**, `app_get_dashboard` and `app_sync_now` automatically hydrate conversation titles, `archived` flags, `projectId`, and authoritative `parentConversationId`/`rootConversationId` via `ConversationService/ListConversations`.
   - *(Manual fallback if sidecar is off)* Query `ConversationService/ListConversations` via `curl.exe` (`BypassSandbox: true` after sandbox block; never `Invoke-RestMethod` without `-TimeoutSec`), and pass the compact list to `retro_sync_metadata`:
     ```powershell
     $body = "{`"pageSize`":100,`"includeArchived`":true}"
     $body | curl.exe -sS --max-time 10 -X POST "http://$env:ANTIGRAVITY_LS_ADDRESS/product.v1.ConversationService/ListConversations" `
       -H "Content-Type: application/json" -H "Connect-Protocol-Version: 1" `
       -H "x-antigravity-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN" --data-binary "@-"
     ```
2. **Choose scope by mode:**
   - **Normal Retro (`Run Retro`):** Call `retro_list_runs({ normalEligibleOnly: true })` (includes all non-excluded `Swarm · Feedback` and `Swarm` runs, including archived conversations, that have `normal_retro_at IS NULL`, plus manual `force_include` runs). Call `retro_inspect_run({ runId })` on each target run to inspect coordinator + worker rollups, `scratch/self-eval.json` catches/friction, `.design-review/batches/` context, `cacheSpikes`, and `topFailures`.
   - **Deep Retro (`Run Deep Retro`):** Call `retro_list_runs({ deepEligibleOnly: true })` and `retro_trends({ bucket: "week" })` (plus `batchOnly: true` when auditing `gitgood-lab` feedback ROI, and `retro_compare({ beforeTag, afterTag, cutoffDate })` to quantify before/after workflow or skill changes). Pass `onlySinceLastDeep: true` when auditing only runs added since the previous deep retro.

## 2. Targeted Outlier Investigation (Bounded Slices Only)

- When `retro_inspect_run` or `retro_trends` highlights an unexplained non-cold cache spike, `api_error` retry, `sandbox_denied` burst, or `spuriousWakeupTurns`, call `retro_fetch_slice({ conversationId, stepIndex, window: 3, maxCharsPerStep: 1500 })`.
- Only escalate to parallel `research` subagents if a deep root-cause trace spans multiple full worker transcripts (always reading compact `transcript.jsonl` ranges first, never `transcript_full.jsonl` unless `truncated_fields` requires it).

## 3. Cross-Check Live Repo Hygiene

Run the deterministic hygiene and doc-drift audit alongside telemetry:
```bash
node tools/scripts/audit-hygiene.mjs
```
Also inspect:
- `git status --short` for stray untracked files or dirty working-tree collisions.
- `AGENTS.md` line count (`<= 120` lines — push verbose playbooks into on-demand `.agents/skills/*/SKILL.md` files).
- `tools/scripts/doctor.mjs` health if toolchain or plugin link issues surfaced in `tool_failures`.

## 4. Propose High-ROI Wins & Persist `retroKind` Annotations

Present a concise report linking reviewed conversations (`[Title](conversation://<id>)`) grouped into:
1. **Verified bugs / config fixes** (scripts, hooks, Gradle, Scoped Storage, timeouts, PowerShell 5.1 traps).
2. **Token & cache-efficiency wins** (non-cold cache spike causes, spurious board wakeups, context bloat, model/slice balance).
3. **Rule & skill updates** (keep `AGENTS.md` crisp; fold recurring catches into `.agents/skills/*/SKILL.md` or `.agents/plugins/*/skills/*/SKILL.md`).
4. **Feedback-batch & swarm-harder ROI** (tokens/active-time per comment, `planReviewCatches`, `fixRounds`, oversized files flagged by `audit-hygiene.mjs`).

After reviewing each run, persist the matching retro kind independently:
- **Normal Retro:** `retro_annotate({ runId, retroKind: "normal", markNormalRetro: true, addTags: [...], baselineLabel, outcome, notes })` (sets `normal_retro_at` so future Normal Retros skip it without affecting Deep Retro).
- **Deep Retro:** `retro_annotate({ runId, retroKind: "deep", markDeepRetro: true, addTags: [...], baselineLabel, outcome, notes })` (sets `deep_retro_at` without touching `normal_retro_at`).
- To exclude an unwanted chat permanently from both Normal and Deep retros, pass `excluded: true` (or toggle the row checkbox in **Runs & Selection**).

## 5. Archive Reviewed Conversations (Optional — Ask First)

Once the user approves and fixes land, offer to archive the reviewed conversations via `ConversationService/UpdateConversation` (`"annotations": {"archived": true}`), keeping `skill-retro`'s SQLite history intact (archived runs remain eligible for future retros unless marked `normal_retro_at` or `excluded`).

## 6. MCP App, Sidecar & Hot-Restart Reference

- Open interactive dashboard via `open_skill_retro` (Global sidebar or `aux_pane`).
- Enable the **Skill Retro Sync & Launcher** sidecar in **Plugins → Skill Retro** for automatic conversation title/archived sync and 1-click launch from **Global** view.
- Right-click any UI element inside Skill Retro to attach target-anchored comments (`💬 Feedback (N)` drawer) and launch a `swarm-harder` polish pass against `tools/skill-retro/`.
- After backend edits in `tools/skill-retro/`, hot-restart the MCP server:
  ```powershell
  curl.exe --max-time 5 -sS -X POST "http://$env:ANTIGRAVITY_LS_ADDRESS/exa.language_server_pb.LanguageServerService/RefreshMcpServers" `
    -H "Content-Type: application/json" `
    -H "x-codeium-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN" `
    -d '{\"serverName\":\"skill-retro_skill-retro\"}'
  ```
