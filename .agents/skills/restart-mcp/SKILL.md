---
name: restart-mcp
description: >-
  Hot-restarts Git Good's workspace Antigravity MCP servers (`gitgood-lab_gitgood-lab`,
  `skill-retro_skill-retro`, and any future `.agents/plugins/*` servers) using the
  single whitelistable command `node tools/scripts/restart-mcp.mjs`. Use after editing
  MCP server backends, UI bundles, or plugin launchers under `tools/design-reviewer/`,
  `tools/skill-retro/`, or `.agents/plugins/`.
---

# Restart Antigravity MCP Servers (`restart-mcp`)

Run after backend, UI, or launcher edits under `tools/design-reviewer/`, `tools/skill-retro/`, or `.agents/plugins/`.

## 1. Single Whitelistable Command

```bash
node tools/scripts/restart-mcp.mjs
```

- **Exact command shape only:** No flags, quotes, `$env:ANTIGRAVITY_*`, `${ANTIGRAVITY_*}`, `curl.exe`, `Invoke-RestMethod`, or inline `node -e`.
- **Windows sandbox rule:** Run sandboxed first; if loopback to `ANTIGRAVITY_LS_ADDRESS` fails, retry the exact command with `BypassSandbox: true` and `toolSummary: "Restart workspace MCP servers"`.
- **Permanent allowlist:** Add `"unsandboxed(node tools/scripts/restart-mcp.mjs)"` in `/permissions` (`settings.json`).

## 2. Pre-Restart Verification (Inside Sandbox)

```bash
npm --prefix tools/design-reviewer run build:ui
npm --prefix tools/design-reviewer test
```
```bash
npm --prefix tools/skill-retro run build:ui
npm --prefix tools/skill-retro test
```
*(Both `launch.mjs` launchers also auto-rebuild stale `dist/app.html` on launch.)*

## 3. Targeted & Status Forms (Optional)

```bash
node tools/scripts/restart-mcp.mjs gitgood-lab    # Restart gitgood-lab_gitgood-lab only
node tools/scripts/restart-mcp.mjs skill-retro    # Restart skill-retro_skill-retro only
node tools/scripts/restart-mcp.mjs --status       # Print discovered servers + live LS state
```

## 4. Verification & Sidecars

- Expect `[restart-mcp] OK <server> (status=READY, <N> tools)`; errors print to stderr and exit `1`.
- Reopen/refresh the **Git Good Lab** or **Skill Retro** pane to fetch updated `ui://` HTML.
- **Sidecars** (`sidecar-dispatcher.mjs`, `sidecar-sync.mjs`) are NOT restarted by `RefreshMcpServers` alone — `skill-retro`'s `sidecar-sync.mjs` still requires toggling off/on under **Plugins → Skill Retro** (`[skill-retro](customization://skill-retro)`), whereas **Git Good Lab**'s **Restart Plugin** button auto-recycles stale `sidecar-dispatcher.mjs` instances via `restart_policy: "always"` (with manual toggle under **Plugins → Git Good Lab** `[gitgood-lab](customization://gitgood-lab)` as fallback).
- Missing servers: run `node tools/scripts/doctor.mjs` to check `~/.gemini/config/plugins/` links.
