#!/usr/bin/env node
/**
 * Portable, zero-dependency launcher for the workspace-scoped `gitgood-lab` MCP App plugin.
 *
 * Automatically bootstraps `tools/design-reviewer` (`npm ci` + `scripts/build-app.mjs`) on
 * fresh workstations before handing stdio directly to `mcp-server.mjs`. All bootstrap logs
 * go strictly to stderr so the MCP stdio channel on stdout stays clean.
 */

import fs from 'node:fs';
import path from 'node:path';
import { spawn, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fs.realpathSync(fileURLToPath(import.meta.url));
const pluginRoot = path.dirname(__filename);
const derivedRepoRoot = path.resolve(pluginRoot, '../../..');
const envRepoRoot = process.env.GITGOOD_REPO_ROOT ? path.resolve(process.env.GITGOOD_REPO_ROOT) : '';
const repoRoot =
  envRepoRoot && fs.existsSync(path.join(envRepoRoot, 'tools', 'design-reviewer', 'mcp-server.mjs'))
    ? envRepoRoot
    : derivedRepoRoot;
const reviewerDir = path.join(repoRoot, 'tools', 'design-reviewer');
const mcpServerPath = path.join(reviewerDir, 'mcp-server.mjs');
const sdkMarker = path.join(reviewerDir, 'node_modules', '@modelcontextprotocol', 'sdk', 'package.json');
const distHtmlPath = path.join(reviewerDir, 'dist', 'app.html');
const uiDir = path.join(reviewerDir, 'ui');
const buildScriptPath = path.join(reviewerDir, 'scripts', 'build-app.mjs');

function log(msg) {
  process.stderr.write(`[gitgood-lab launcher] ${msg}\n`);
}

function runBootstrapStep(cmd, args, opts = {}) {
  const res = spawnSync(cmd, args, {
    cwd: reviewerDir,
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
    const hasLock = fs.existsSync(path.join(reviewerDir, 'package-lock.json'));
    const npmArgs = [hasLock ? 'ci' : 'install', '--no-audit', '--no-fund'];
    const isWin = process.platform === 'win32';
    const cmd = isWin ? (process.env.ComSpec || 'cmd.exe') : 'npm';
    const args = isWin ? ['/d', '/s', '/c', 'npm.cmd', ...npmArgs] : npmArgs;
    log(`Installing dependencies in ${reviewerDir} (npm ${npmArgs.join(' ')})...`);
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
    GITGOOD_REPO_ROOT: repoRoot,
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
