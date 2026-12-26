#!/usr/bin/env node
/**
 * Portable, zero-dependency launcher for the workspace-scoped `skill-retro` MCP App plugin.
 *
 * Resolves the repository root through symlinks/junctions (`fs.realpathSync`), bootstraps
 * `tools/skill-retro` (`npm ci`/`install` + `scripts/build-app.mjs`) when needed, and hands
 * stdio directly to `mcp-server.mjs`. All bootstrap logs go strictly to stderr.
 */

import fs from 'node:fs';
import path from 'node:path';
import { spawn, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fs.realpathSync(fileURLToPath(import.meta.url));
const pluginRoot = path.dirname(__filename);
const derivedRepoRoot = path.resolve(pluginRoot, '../../..');
const envRepoRoot = process.env.SKILL_RETRO_REPO_ROOT ? path.resolve(process.env.SKILL_RETRO_REPO_ROOT) : '';
const repoRoot =
  envRepoRoot && fs.existsSync(path.join(envRepoRoot, 'tools', 'skill-retro', 'mcp-server.mjs'))
    ? envRepoRoot
    : derivedRepoRoot;
const toolDir = path.join(repoRoot, 'tools', 'skill-retro');
const mcpServerPath = path.join(toolDir, 'mcp-server.mjs');
const sdkMarker = path.join(toolDir, 'node_modules', '@modelcontextprotocol', 'sdk', 'package.json');
const distHtmlPath = path.join(toolDir, 'dist', 'app.html');
const uiDir = path.join(toolDir, 'ui');
const buildScriptPath = path.join(toolDir, 'scripts', 'build-app.mjs');

function log(msg) {
  process.stderr.write(`[skill-retro launcher] ${msg}\n`);
}

function runBootstrapStep(cmd, args, opts = {}) {
  const res = spawnSync(cmd, args, {
    cwd: toolDir,
    stdio: ['ignore', 'pipe', 'pipe'],
    windowsHide: true,
    ...opts,
  });
  if (res.stdout?.length) process.stderr.write(res.stdout);
  if (res.stderr?.length) process.stderr.write(res.stderr);
  if (res.error) throw res.error;
  if (res.status !== 0) {
    throw new Error(`${cmd} ${args.join(' ')} exited with code ${res.status}`);
  }
}

function newestMtimeMs(dir) {
  if (!fs.existsSync(dir)) return 0;
  let max = 0;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      max = Math.max(max, newestMtimeMs(full));
    } else if (entry.isFile()) {
      max = Math.max(max, fs.statSync(full).mtimeMs);
    }
  }
  return max;
}

function ensureBootstrapped() {
  if (!fs.existsSync(sdkMarker)) {
    const hasLock = fs.existsSync(path.join(toolDir, 'package-lock.json'));
    const npmArgs = [hasLock ? 'ci' : 'install', '--no-audit', '--no-fund'];
    const isWin = process.platform === 'win32';
    const cmd = isWin ? (process.env.ComSpec || 'cmd.exe') : 'npm';
    const args = isWin ? ['/d', '/s', '/c', 'npm.cmd', ...npmArgs] : npmArgs;
    log(`Installing dependencies in ${toolDir} (npm ${npmArgs.join(' ')})...`);
    runBootstrapStep(cmd, args);
  }

  const distMtime = fs.existsSync(distHtmlPath) ? fs.statSync(distHtmlPath).mtimeMs : 0;
  const uiMtime = Math.max(
    newestMtimeMs(uiDir),
    fs.existsSync(buildScriptPath) ? fs.statSync(buildScriptPath).mtimeMs : 0,
  );
  if (!distMtime || uiMtime > distMtime) {
    log('Building self-contained UI bundle (dist/app.html)...');
    runBootstrapStep(process.execPath, [buildScriptPath]);
  }
}

try {
  ensureBootstrapped();
} catch (err) {
  log(`Bootstrap failed: ${err?.message || err}`);
  process.exit(1);
}

const child = spawn(process.execPath, [mcpServerPath, ...process.argv.slice(2)], {
  cwd: repoRoot,
  stdio: 'inherit',
  windowsHide: true,
  env: {
    ...process.env,
    SKILL_RETRO_REPO_ROOT: repoRoot,
  },
});

for (const sig of ['SIGINT', 'SIGTERM']) {
  process.on(sig, () => {
    if (!child.killed) child.kill(sig);
  });
}

child.on('error', (err) => {
  log(`Failed to start mcp-server.mjs: ${err?.message || err}`);
  process.exit(1);
});

child.on('exit', (code, signal) => {
  if (signal) process.kill(process.pid, signal);
  process.exit(code ?? 0);
});
