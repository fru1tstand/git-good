#!/usr/bin/env node
/**
 * Cross-platform Antigravity MCP server hot-restart helper for Git Good.
 *
 * Designed as a single, zero-shell-expansion, safely whitelistable command:
 *   node tools/scripts/restart-mcp.mjs                # Restart all workspace plugin MCP servers
 *   node tools/scripts/restart-mcp.mjs gitgood-lab    # Restart only gitgood-lab_gitgood-lab
 *   node tools/scripts/restart-mcp.mjs skill-retro    # Restart only skill-retro_skill-retro
 *   node tools/scripts/restart-mcp.mjs --status       # List workspace servers & live LS states
 *
 * Security invariants:
 * - Talks strictly to loopback (`localhost`, `127.0.0.1`, `[::1]`) from ANTIGRAVITY_LS_ADDRESS.
 * - Reads ANTIGRAVITY_CSRF_TOKEN directly from process.env and never logs it.
 * - Spawns zero child processes and modifies zero files.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const DEFAULT_REPO_ROOT = path.resolve(path.dirname(__filename), '../..');
const SERVER_NAME_RE = /^[A-Za-z0-9][A-Za-z0-9_-]{0,127}$/;
const REFRESH_PATH = '/exa.language_server_pb.LanguageServerService/RefreshMcpServers';
const STATES_PATH = '/exa.language_server_pb.LanguageServerService/GetMcpServerStates';
const DEFAULT_TIMEOUT_MS = 15_000;

/**
 * Discovers workspace-bundled Antigravity plugin MCP servers under `.agents/plugins/`.
 * Antigravity namespaces plugin servers as `<pluginName>_<serverKey>`.
 */
export function discoverWorkspaceMcpServers(repoRoot = DEFAULT_REPO_ROOT) {
  const pluginsDir = path.join(repoRoot, '.agents', 'plugins');
  if (!fs.existsSync(pluginsDir)) return [];

  const discovered = [];
  const entries = fs.readdirSync(pluginsDir, { withFileTypes: true })
    .filter((e) => e.isDirectory())
    .sort((a, b) => a.name.localeCompare(b.name));

  for (const entry of entries) {
    const pluginDir = path.join(pluginsDir, entry.name);
    const mcpConfigPath = path.join(pluginDir, 'mcp_config.json');
    if (!fs.existsSync(mcpConfigPath)) continue;

    let pluginName = entry.name;
    const pluginJsonPath = path.join(pluginDir, 'plugin.json');
    if (fs.existsSync(pluginJsonPath)) {
      try {
        const meta = JSON.parse(fs.readFileSync(pluginJsonPath, 'utf8'));
        if (typeof meta?.name === 'string' && meta.name.trim()) {
          pluginName = meta.name.trim();
        }
      } catch {
        // Fall back to directory name if plugin.json is unreadable.
      }
    }

    let mcpConfig;
    try {
      mcpConfig = JSON.parse(fs.readFileSync(mcpConfigPath, 'utf8'));
    } catch (err) {
      throw new Error(`Invalid JSON in ${path.relative(repoRoot, mcpConfigPath)}: ${err?.message || err}`);
    }

    const servers = mcpConfig?.mcpServers;
    if (!servers || typeof servers !== 'object') continue;

    const serverKeys = Object.keys(servers).sort();
    for (const serverKey of serverKeys) {
      const canonicalName = `${pluginName}_${serverKey}`;
      const aliases = new Set([canonicalName]);
      if (serverKeys.length === 1) aliases.add(pluginName);
      discovered.push({
        pluginName,
        serverKey,
        canonicalName,
        aliases: [...aliases],
      });
    }
  }

  return discovered;
}

/**
 * Validates ANTIGRAVITY_LS_ADDRESS and enforces loopback-only targets so
 * ANTIGRAVITY_CSRF_TOKEN can never be sent to a non-local host.
 */
export function validateLoopbackAddress(rawAddress) {
  const trimmed = String(rawAddress ?? '').trim();
  if (!trimmed) {
    throw new Error('ANTIGRAVITY_LS_ADDRESS is not set. Run this command inside an Antigravity session.');
  }

  const withScheme = /^https?:\/\//i.test(trimmed) ? trimmed : `http://${trimmed}`;
  let parsed;
  try {
    parsed = new URL(withScheme);
  } catch {
    throw new Error(`Invalid ANTIGRAVITY_LS_ADDRESS: "${trimmed}"`);
  }

  if (parsed.protocol !== 'http:') {
    throw new Error(`Unsupported ANTIGRAVITY_LS_ADDRESS protocol "${parsed.protocol}" (expected http loopback).`);
  }

  const host = parsed.hostname.toLowerCase();
  const isLoopback = host === 'localhost' || host === '127.0.0.1' || host === '::1' || host === '[::1]';
  if (!isLoopback) {
    throw new Error(`Refusing non-loopback ANTIGRAVITY_LS_ADDRESS host "${parsed.hostname}".`);
  }

  const port = Number(parsed.port);
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error(`ANTIGRAVITY_LS_ADDRESS must include a valid port (got "${trimmed}").`);
  }

  const normalizedHost = host === '::1' ? '[::1]' : host;
  return `http://${normalizedHost}:${port}`;
}

export function parseArgs(argv) {
  const opts = {
    help: false,
    status: false,
    all: false,
    verify: true,
    targets: [],
  };

  for (const arg of argv) {
    if (arg === '-h' || arg === '--help') {
      opts.help = true;
    } else if (arg === '--status' || arg === '--list') {
      opts.status = true;
    } else if (arg === '--all') {
      opts.all = true;
    } else if (arg === '--no-verify') {
      opts.verify = false;
    } else if (arg.startsWith('-')) {
      throw new Error(`Unknown option: ${arg}`);
    } else {
      opts.targets.push(arg);
    }
  }

  return opts;
}

export function resolveTargets(requestedTargets, discoveredServers) {
  if (!requestedTargets.length) {
    if (!discoveredServers.length) {
      throw new Error('No workspace MCP servers found under .agents/plugins/*/mcp_config.json.');
    }
    return discoveredServers.map((s) => ({
      canonicalName: s.canonicalName,
      workspacePlugin: true,
    }));
  }

  const aliasMap = new Map();
  for (const server of discoveredServers) {
    for (const alias of server.aliases) {
      aliasMap.set(alias.toLowerCase(), server.canonicalName);
    }
  }

  const seen = new Set();
  const resolved = [];
  for (const raw of requestedTargets) {
    const trimmed = String(raw ?? '').trim();
    const mapped = aliasMap.get(trimmed.toLowerCase());
    const canonicalName = mapped || trimmed;
    if (!SERVER_NAME_RE.test(canonicalName)) {
      throw new Error(`Invalid MCP server name "${raw}". Expected alphanumeric/hyphen/underscore characters.`);
    }
    if (!seen.has(canonicalName)) {
      seen.add(canonicalName);
      resolved.push({
        canonicalName,
        workspacePlugin: Boolean(mapped),
      });
    }
  }

  return resolved;
}

function isLikelySandboxLoopbackError(err) {
  const code = String(err?.cause?.code || err?.code || '').toUpperCase();
  const name = String(err?.name || '');
  const msg = String(err?.message || '');
  return (
    code === 'UND_ERR_CONNECT_TIMEOUT' ||
    code === 'ECONNREFUSED' ||
    code === 'EACCES' ||
    code === 'EPERM' ||
    code === 'ETIMEDOUT' ||
    name === 'TimeoutError' ||
    name === 'AbortError' ||
    /fetch failed|connect timeout/i.test(msg)
  );
}

async function postLanguageServerRpc({ baseUrl, csrfToken, rpcPath, body, timeoutMs = DEFAULT_TIMEOUT_MS, fetchImpl = globalThis.fetch }) {
  const res = await fetchImpl(`${baseUrl}${rpcPath}`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'x-codeium-csrf-token': csrfToken,
    },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(timeoutMs),
  });
  const text = await res.text();
  let json = null;
  if (text.trim()) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { ok: res.ok, status: res.status, text, json };
}

export async function refreshMcpServer({ baseUrl, csrfToken, serverName, timeoutMs = DEFAULT_TIMEOUT_MS, fetchImpl = globalThis.fetch }) {
  const res = await postLanguageServerRpc({
    baseUrl,
    csrfToken,
    rpcPath: REFRESH_PATH,
    body: { serverName },
    timeoutMs,
    fetchImpl,
  });
  if (!res.ok) {
    const detail = res.json?.message || res.json?.error || res.text.trim() || `HTTP ${res.status}`;
    throw new Error(`RefreshMcpServers failed for ${serverName} (HTTP ${res.status}): ${detail}`);
  }
  return res.json ?? {};
}

export async function fetchMcpServerStates({ baseUrl, csrfToken, timeoutMs = 5_000, fetchImpl = globalThis.fetch }) {
  try {
    const res = await postLanguageServerRpc({
      baseUrl,
      csrfToken,
      rpcPath: STATES_PATH,
      body: {},
      timeoutMs,
      fetchImpl,
    });
    if (!res.ok || !res.json) return null;
    const list = Array.isArray(res.json.states)
      ? res.json.states
      : Array.isArray(res.json.mcpServerStates)
        ? res.json.mcpServerStates
        : Array.isArray(res.json.servers)
          ? res.json.servers
          : null;
    if (!list) return null;

    const byName = new Map();
    for (const item of list) {
      const name = item?.spec?.serverName || item?.serverName || item?.name;
      if (typeof name === 'string' && name) {
        byName.set(name, item);
      }
    }
    return byName;
  } catch {
    return null;
  }
}

function formatStateSummary(state) {
  if (!state) return '';
  const parts = [];
  const rawStatus = state.status ?? state.state;
  if (rawStatus !== undefined && rawStatus !== null && String(rawStatus).trim()) {
    parts.push(`status=${String(rawStatus).replace(/^MCP_SERVER_STATUS_/, '')}`);
  }
  if (Array.isArray(state.tools)) {
    parts.push(`${state.tools.length} tools`);
  }
  if (typeof state.error === 'string' && state.error.trim()) {
    parts.push(`error="${state.error.trim()}"`);
  }
  return parts.length ? ` (${parts.join(', ')})` : '';
}

function formatHelp(discoveredServers) {
  const serverList = discoveredServers.length
    ? discoveredServers.map((s) => `  - ${s.pluginName} -> ${s.canonicalName}`).join('\n')
    : '  (none discovered under .agents/plugins/)';
  return [
    'Usage: node tools/scripts/restart-mcp.mjs [options] [server...]',
    '',
    'Restarts Antigravity MCP servers via the local Language Server RefreshMcpServers RPC.',
    'With no arguments, restarts all workspace plugin MCP servers.',
    '',
    'Options:',
    '  --all         Restart all workspace plugin MCP servers (default when no server given)',
    '  --status      List workspace plugin MCP servers and query live Language Server state',
    '  --no-verify   Skip post-restart GetMcpServerStates verification',
    '  -h, --help    Show this help message',
    '',
    'Workspace plugin MCP servers:',
    serverList,
  ].join('\n');
}

export async function runRestartMcp({
  argv = process.argv.slice(2),
  env = process.env,
  repoRoot = DEFAULT_REPO_ROOT,
  fetchImpl = globalThis.fetch,
  stdout = process.stdout,
  stderr = process.stderr,
  timeoutMs = DEFAULT_TIMEOUT_MS,
} = {}) {
  const discovered = discoverWorkspaceMcpServers(repoRoot);
  let opts;
  try {
    opts = parseArgs(argv);
  } catch (err) {
    stderr.write(`[restart-mcp] ${err?.message || err}\n`);
    return 1;
  }

  if (opts.help) {
    stdout.write(`${formatHelp(discovered)}\n`);
    return 0;
  }

  let baseUrl;
  try {
    baseUrl = validateLoopbackAddress(env.ANTIGRAVITY_LS_ADDRESS);
  } catch (err) {
    stderr.write(`[restart-mcp] ${err?.message || err}\n`);
    return 1;
  }

  const csrfToken = String(env.ANTIGRAVITY_CSRF_TOKEN ?? '').trim();
  if (!csrfToken) {
    stderr.write('[restart-mcp] ANTIGRAVITY_CSRF_TOKEN is not set. Run this command inside an Antigravity session.\n');
    return 1;
  }

  if (opts.status) {
    stdout.write(`Workspace MCP servers (${discovered.length}):\n`);
    let states = null;
    try {
      states = await fetchMcpServerStates({ baseUrl, csrfToken, timeoutMs: Math.min(timeoutMs, 5_000), fetchImpl });
    } catch {
      states = null;
    }
    for (const s of discovered) {
      const summary = formatStateSummary(states?.get(s.canonicalName));
      stdout.write(`  - ${s.canonicalName} (alias: ${s.pluginName})${summary}\n`);
    }
    if (!states) {
      stdout.write('  (Live GetMcpServerStates unavailable — if on Windows inside the sandbox, retry outside the sandbox.)\n');
    }
    return 0;
  }

  let targets;
  try {
    targets = resolveTargets(opts.all ? [] : opts.targets, discovered);
  } catch (err) {
    stderr.write(`[restart-mcp] ${err?.message || err}\n`);
    return 1;
  }

  let hadFailure = false;
  const refreshedNames = [];
  for (const target of targets) {
    try {
      await refreshMcpServer({
        baseUrl,
        csrfToken,
        serverName: target.canonicalName,
        timeoutMs,
        fetchImpl,
      });
      refreshedNames.push(target.canonicalName);
    } catch (err) {
      hadFailure = true;
      stderr.write(`[restart-mcp] FAIL ${target.canonicalName}: ${err?.message || err}\n`);
      if (isLikelySandboxLoopbackError(err)) {
        stderr.write(
          '[restart-mcp] Hint: Loopback HTTP to ANTIGRAVITY_LS_ADDRESS timed out or was refused. ' +
          'On Windows inside the terminal sandbox, retry the exact same command with BypassSandbox: true.\n',
        );
        return 1;
      }
    }
  }

  const states = opts.verify && refreshedNames.length > 0
    ? await fetchMcpServerStates({ baseUrl, csrfToken, timeoutMs: Math.min(timeoutMs, 5_000), fetchImpl })
    : null;

  for (const name of refreshedNames) {
    const state = states?.get(name);
    const summary = formatStateSummary(state);
    const rawStatus = String(state?.status ?? state?.state ?? '');
    const hasStateError = Boolean(
      (typeof state?.error === 'string' && state.error.trim()) ||
      /ERROR|FAILED/i.test(rawStatus),
    );
    if (hasStateError) {
      hadFailure = true;
      stderr.write(`[restart-mcp] FAIL ${name}${summary}\n`);
    } else {
      stdout.write(`[restart-mcp] OK ${name}${summary}\n`);
    }
  }

  return hadFailure ? 1 : 0;
}

function isDirectExecution() {
  if (!process.argv[1]) return false;
  try {
    const a = fs.realpathSync(__filename);
    const b = fs.realpathSync(path.resolve(process.argv[1]));
    return process.platform === 'win32' ? a.toLowerCase() === b.toLowerCase() : a === b;
  } catch {
    return false;
  }
}

if (isDirectExecution()) {
  runRestartMcp().then((code) => process.exit(code));
}
