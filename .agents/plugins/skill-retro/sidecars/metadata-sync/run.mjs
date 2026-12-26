#!/usr/bin/env node
/**
 * Portable symlink-safe launcher for the Skill Retro Sync & Launcher sidecar.
 */

import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fs.realpathSync(fileURLToPath(import.meta.url));
const sidecarDir = path.dirname(__filename);
const derivedRepoRoot = path.resolve(sidecarDir, '../../../../..');
const envRepoRoot = process.env.SKILL_RETRO_REPO_ROOT ? path.resolve(process.env.SKILL_RETRO_REPO_ROOT) : '';
const sidecarRel = path.join('tools', 'skill-retro', 'sidecar-sync.mjs');
const repoRoot =
  envRepoRoot && fs.existsSync(path.join(envRepoRoot, sidecarRel))
    ? envRepoRoot
    : derivedRepoRoot;
const sidecarScript = path.join(repoRoot, sidecarRel);

const child = spawn(process.execPath, [sidecarScript, ...process.argv.slice(2)], {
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
  process.stderr.write(`[skill-retro sidecar launcher] Failed to start ${sidecarScript}: ${err?.message || err}\n`);
  process.exit(1);
});

child.on('exit', (code, signal) => {
  if (signal) process.kill(process.pid, signal);
  process.exit(code ?? 0);
});
