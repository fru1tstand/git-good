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

Use this skill whenever backend, UI, or launcher edits under `tools/design-reviewer/`, `tools/skill-retro/`, or `.agents/plugins/` need to be loaded into the running Antigravity session.

## 1. Single Whitelistable Command (Always Use This Exact Shape)

Run the dedicated cross-platform helper script directly — **no flags, no arguments, no quotes, no shell variable expansions**:

```bash
node tools/scripts/restart-mcp.mjs
```

### Non-Negotiable Rules
- **NEVER** improvise raw `curl.exe`, `Invoke-RestMethod`, inline `node -e`, backticks, or `$env:ANTIGRAVITY_*` / `${ANTIGRAVITY_*}` shell variable expansions to restart MCP servers. Shell variable expansions and varying flags break Antigravity's permanent **Always Allow** allowlist and force repeated manual approvals.
- **Keep the exact command constant:** Default to `node tools/scripts/restart-mcp.mjs` (zero arguments), which auto-discovers and restarts every workspace plugin MCP server declared under `.agents/plugins/*/mcp_config.json` (`gitgood-lab_gitgood-lab`, `skill-retro_skill-retro`).
- **Windows sandbox note:** Loopback HTTP to `ANTIGRAVITY_LS_ADDRESS` is blocked inside the Windows AppContainer sandbox. Run `node tools/scripts/restart-mcp.mjs` sandboxed first; if it fails with the loopback/sandbox hint, retry the **exact same command** with `BypassSandbox: true` and the **same `toolSummary`** (`Restart workspace MCP servers`).

### Permanent One-Time Whitelisting (For the User)
Because the script contains zero shell expansions, talks strictly to loopback (`localhost` / `127.0.0.1` / `[::1]`), spawns no subprocesses, and never prints `ANTIGRAVITY_CSRF_TOKEN`, it is safe to whitelist once permanently:
- Click **Always Allow** on the approval prompt for `node tools/scripts/restart-mcp.mjs`, **or**
- Add `"command(node tools/scripts/restart-mcp.mjs)"` in Antigravity `/permissions` (or `permissions.allow` in `settings.json`).

## 2. Pre-Restart Verification (Inside Sandbox)

Before restarting, validate your edits inside the sandbox so syntax or UI-bundle failures are caught before reloading the live server:

- **Git Good Lab (`tools/design-reviewer/`):**
  ```bash
  npm --prefix tools/design-reviewer run build:ui
  npm --prefix tools/design-reviewer test
  ```
- **Skill Retro (`tools/skill-retro/`):**
  ```bash
  npm --prefix tools/skill-retro run build:ui
  npm --prefix tools/skill-retro test
  ```

*(Note: Both `.agents/plugins/gitgood-lab/launch.mjs` and `.agents/plugins/skill-retro/launch.mjs` also auto-rebuild `dist/app.html` on launch when `ui/*` is newer, so restarting picks up both backend and UI edits.)*

## 3. Optional Targeted & Status Forms

Only use these when you specifically need to inspect state without restarting or avoid dropping an active live device mirror in the other plugin (covered automatically when `command(node tools/scripts/restart-mcp.mjs)` is prefix-allowlisted):

```bash
node tools/scripts/restart-mcp.mjs gitgood-lab    # Restart only gitgood-lab_gitgood-lab
node tools/scripts/restart-mcp.mjs skill-retro    # Restart only skill-retro_skill-retro
node tools/scripts/restart-mcp.mjs --status       # Print discovered servers + live LS state
```

## 4. Verification & Troubleshooting

- **Success output:**
  ```text
  [restart-mcp] OK gitgood-lab_gitgood-lab (status=READY, 40 tools)
  [restart-mcp] OK skill-retro_skill-retro (status=READY, 22 tools)
  ```
  The script calls `exa.language_server_pb.LanguageServerService/RefreshMcpServers` for each server and then queries `GetMcpServerStates` to confirm `READY` status and tool count. If any server reports `ERROR`/`FAILED`, the script prints the error detail to stderr and exits with code `1`.
- **UI views:** After a successful restart, reopen or refresh the **Git Good Lab** or **Skill Retro** pane so the iframe fetches the newly bundled `ui://` HTML resource.
- **Sidecars:** `RefreshMcpServers` restarts MCP servers only — not plugin sidecars (`Git Good Lab Dispatcher`, `Skill Retro Sync & Launcher`). After editing `sidecar-dispatcher.mjs` or `sidecar-sync.mjs`, toggle the sidecar off/on under **Plugins → Git Good Lab** (`[gitgood-lab](customization://gitgood-lab)`) or **Plugins → Skill Retro** (`[skill-retro](customization://skill-retro)`).
- **Missing plugin links:** If a server is missing from `GetMcpServerStates`, run `node tools/scripts/doctor.mjs` to verify `~/.gemini/config/plugins/{gitgood-lab,skill-retro}` symlinks/junctions exist.
