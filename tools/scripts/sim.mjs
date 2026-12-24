#!/usr/bin/env node
/**
 * Cross-platform fast `:tools:sim` distribution runner for Git Good.
 *
 * Automatically installs `:tools:sim:installDist` once (and whenever watched JVM
 * sources change or `--rebuild` is passed) via `tools/scripts/gradle.mjs`, then
 * invokes `tools/sim/build/install/sim/bin/sim(.bat)` directly with `SIM_OPTS`.
 */

import fs from 'node:fs';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const scriptDir = path.dirname(__filename);
const repoRoot = path.resolve(scriptDir, '../..');
const IS_WIN = process.platform === 'win32';
const simBin = path.join(repoRoot, 'tools', 'sim', 'build', 'install', 'sim', 'bin', IS_WIN ? 'sim.bat' : 'sim');
const gradleRunner = path.join(scriptDir, 'gradle.mjs');
const catalogPath = path.join(repoRoot, 'core', 'database', 'src', 'main', 'assets', 'catalog', 'curated_exercises.json');

const WATCH_ROOTS = [
  'tools/sim/src',
  'tools/sim/build.gradle.kts',
  'core/model/src',
  'core/contracts/src',
  'core/domain/src',
  'core/testing/src',
  'engine',
];
const IGNORED_DIRS = new Set(['build', '.gradle', '.git']);

function hasNewerFile(target, cutoffMs) {
  if (!fs.existsSync(target)) return false;
  const stat = fs.statSync(target);
  if (stat.isFile()) return stat.mtimeMs > cutoffMs;
  for (const entry of fs.readdirSync(target, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      if (IGNORED_DIRS.has(entry.name)) continue;
      if (hasNewerFile(path.join(target, entry.name), cutoffMs)) return true;
    } else if (entry.isFile()) {
      if (fs.statSync(path.join(target, entry.name)).mtimeMs > cutoffMs) return true;
    }
  }
  return false;
}

function isSimDistStale(forceRebuild) {
  if (forceRebuild || !fs.existsSync(simBin)) return true;
  const distMs = fs.statSync(simBin).mtimeMs;
  return WATCH_ROOTS.some((rel) => hasNewerFile(path.join(repoRoot, rel), distMs));
}

function main() {
  let forceRebuild = false;
  const simArgs = [];
  for (const arg of process.argv.slice(2)) {
    if (arg === '--rebuild' || arg === '-Rebuild') forceRebuild = true;
    else simArgs.push(arg);
  }

  if (isSimDistStale(forceRebuild)) {
    process.stderr.write('[sim] Installing :tools:sim distribution (one-time or after code change)...\n');
    const buildRes = spawnSync(process.execPath, [gradleRunner, ':tools:sim:installDist'], {
      cwd: repoRoot,
      stdio: 'inherit',
      windowsHide: true,
    });
    if (buildRes.error) {
      process.stderr.write(`[sim] Failed to run gradle.mjs: ${buildRes.error.message}\n`);
      process.exit(1);
    }
    if (buildRes.status !== 0) process.exit(buildRes.status ?? 1);
  }

  const spawnCmd = IS_WIN ? (process.env.ComSpec || 'cmd.exe') : simBin;
  const spawnArgs = IS_WIN ? ['/d', '/s', '/c', simBin, ...simArgs] : simArgs;
  const res = spawnSync(spawnCmd, spawnArgs, {
    cwd: repoRoot,
    stdio: 'inherit',
    windowsHide: true,
    env: {
      ...process.env,
      SIM_OPTS: `-Dgitgood.catalog.path=${catalogPath}`,
    },
  });
  if (res.error) {
    process.stderr.write(`[sim] Failed to run ${simBin}: ${res.error.message}\n`);
    process.exit(1);
  }
  process.exit(res.status ?? 0);
}

main();
