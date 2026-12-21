---
name: retro-conversations
description: >-
  Audits non-archived Antigravity conversations in Git Good to spot recurring
  token waste, prompt-cache misses, Gradle/ADB/PowerShell failures, and stale
  docs/skills — then proposes easy-win fixes and offers to archive reviewed threads.
---

# Conversation Retro & Optimization Runbook

Run this skill after a milestone (every ~5–10 feature conversations) in a **fresh conversation** so only recent sessions are scanned.

## 1. List Non-Archived Project Conversations
Query `ConversationService/ListConversations` scoped to `$env:ANTIGRAVITY_PROJECT_ID` (`includeArchived: false`) via `curl.exe` (`BypassSandbox: true` after sandbox block; never use `Invoke-RestMethod` without `-TimeoutSec`):

```powershell
$body = "{`"pageSize`":100,`"includeArchived`":false,`"projectId`":`"$env:ANTIGRAVITY_PROJECT_ID`"}"
$body | curl.exe -sS --max-time 10 -X POST "http://$env:ANTIGRAVITY_LS_ADDRESS/product.v1.ConversationService/ListConversations" `
  -H "Content-Type: application/json" -H "Connect-Protocol-Version: 1" `
  -H "x-antigravity-csrf-token: $env:ANTIGRAVITY_CSRF_TOKEN" --data-binary "@-"
```

Exclude the current conversation (`$env:ANTIGRAVITY_CONVERSATION_ID`).

## 2. Parallel Transcript Audit (Keep Coordinator Context Lean)
For transcripts over ~100 lines, fan out parallel `research` subagents (1–2 transcripts per subagent) reading `<appDataDir>\brain\<conversation-id>\.system_generated\logs\transcript.jsonl` (compact first; only check `transcript_full.jsonl` when needed).

Have each auditor report:
1. **Token & cache stats:** Total steps/turns, sum uncached `input_tokens`, sum `cache_read_tokens`, peak context, and every zero-cache spike (`cache_read_tokens == 0`) with its cause (uploaded files, long idle/build waits, HTTP 503 retries).
2. **Command & test failures:** Every `exit_code != 0`, hung/killed task, sandbox denial, PowerShell 5.1 trap, ADB/foldable quirk, and Compose Robolectric test pitfall.
3. **Swarm & workspace friction:** Dirty working tree collisions, duplicate reads across coordinator/workers, Gradle daemon lock contention, oversized files, and tail-latency imbalances.
4. **Live infra gaps:** Any bugs or friction in `tools/scripts/`, `tools/sim/`, `tools/design-reviewer/`, `.agents/hooks.json`, or workspace skills.

## 3. Cross-Check Against Live Repo Hygiene
Run the deterministic hygiene and doc-drift check:
```powershell
powershell -NoProfile -File tools/scripts/audit-hygiene.ps1
```
Also check `git status --short`, `gradle.properties`, and whether `AGENTS.md` is staying lean (`<= 120` lines — push verbose playbooks into on-demand `.agents/skills/*/SKILL.md` files).

## 4. Propose & Apply High-ROI Wins
Write a concise report artifact linking every reviewed conversation (`[Title](conversation://<id>)`) grouped into:
1. **Verified bugs / config fixes** (scripts, hooks, Gradle, Scoped Storage, timeouts).
2. **Token & speed wins** (cache-miss causes, context bloat, index refreshes, model/slice balance).
3. **Rule & skill updates** (keep `AGENTS.md` crisp; fold new gotchas into skills).
4. **Oversized files or stale docs** flagged by `audit-hygiene.ps1`.

## 5. Archive Reviewed Conversations (Optional, Ask First)
Once the user approves and fixes land, offer to archive the reviewed conversations via `ConversationService/UpdateConversation` (`"annotations": {"archived": true}`) so the next milestone retro only inspects fresh conversations.
