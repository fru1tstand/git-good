#!/usr/bin/env node
/**
 * Cross-platform foldable-aware ADB launcher and screenshot capture helper for Git Good.
 *
 * Usage:
 *   node tools/scripts/adb-snap.mjs [--device <serial>] [--route <NavRoute>]
 *     [--scenario <empty|mid_workout_pr|stale_draft|pending_debrief>]
 *     [--clock-date <YYYY-MM-DD>] [--snapshot-path <device-path>]
 *     [--workout-queue-path <device-path>] [--out-dir <path>]
 *     [--name <basename> | --prefix <basename>] [--delay-ms 1500] [--no-capture]
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const repoRoot = path.resolve(path.dirname(__filename), '../..');
const IS_WIN = process.platform === 'win32';
const MAIN_ACTIVITY = 'me.fru1t.gitgood/.MainActivity';

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function parseArgs(argv) {
  const opts = {
    device: '',
    route: '',
    scenario: '',
    clockDate: '',
    snapshotPath: '',
    workoutQueuePath: '',
    outDir: path.join('.design-review', 'shots'),
    name: '',
    delayMs: 1500,
    noCapture: false,
  };
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (a === '--help' || a === '-h') {
      console.log('Usage: node tools/scripts/adb-snap.mjs [--device S] [--route R] [--scenario S] [--clock-date YYYY-MM-DD] [--snapshot-path P] [--workout-queue-path P] [--out-dir D] [--name N] [--delay-ms 1500] [--no-capture]');
      process.exit(0);
    } else if (a === '--device' || a === '-Device') opts.device = argv[++i] || '';
    else if (a === '--route' || a === '-Route') opts.route = argv[++i] || '';
    else if (a === '--scenario' || a === '-Scenario') opts.scenario = argv[++i] || '';
    else if (a === '--clock-date' || a === '-ClockDate') opts.clockDate = argv[++i] || '';
    else if (a === '--snapshot-path' || a === '-SnapshotPath') opts.snapshotPath = argv[++i] || '';
    else if (a === '--workout-queue-path' || a === '-WorkoutQueuePath') opts.workoutQueuePath = argv[++i] || '';
    else if (a === '--out-dir' || a === '-OutDir') opts.outDir = argv[++i] || opts.outDir;
    else if (a === '--name' || a === '-Name' || a === '--prefix' || a === '-Prefix') opts.name = argv[++i] || '';
    else if (a === '--delay-ms' || a === '-DelayMs') {
      const n = Number.parseInt(argv[++i], 10);
      if (Number.isFinite(n) && n >= 0) opts.delayMs = n;
    } else if (a === '--no-capture' || a === '-NoCapture') opts.noCapture = true;
  }
  return opts;
}

function findAdbBinary() {
  const exe = IS_WIN ? 'adb.exe' : 'adb';
  const roots = [
    process.env.ANDROID_HOME,
    process.env.ANDROID_SDK_ROOT,
    IS_WIN ? path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk') : null,
    path.join(os.homedir(), 'Android', 'Sdk'),
    path.join(os.homedir(), 'Library', 'Android', 'sdk'),
  ].filter(Boolean);
  try {
    execFileSync('adb', ['version'], { stdio: 'ignore', windowsHide: true, timeout: 5000 });
    return 'adb';
  } catch { /* fall through to SDK locations */ }
  for (const r of roots) {
    const candidate = path.join(r, 'platform-tools', exe);
    if (fs.existsSync(candidate)) return candidate;
  }
  return 'adb';
}

function runAdb(adbBin, device, args, opts = {}) {
  const prefix = device ? ['-s', device] : [];
  return execFileSync(adbBin, [...prefix, ...args], {
    windowsHide: true,
    timeout: 20_000,
    maxBuffer: 40 * 1024 * 1024,
    ...opts,
  });
}

function getActiveDisplayId(adbBin, device) {
  try {
    const dump = runAdb(adbBin, device, ['shell', 'dumpsys', 'display'], { encoding: 'utf8' });
    for (const m of dump.matchAll(/DisplayViewport\{([^}]+)\}/g)) {
      const vp = m[1];
      if (!/\bisActive=true\b/.test(vp) || !/\bvalid=true\b/.test(vp)) continue;
      const uid = /uniqueId='?local:(\d+)'?/.exec(vp)?.[1];
      if (uid) return uid;
    }
    for (const block of dump.split(/Display\s*Device\s*Info/).slice(1)) {
      if (/(?:^|[\s,{])(?:mState|state)[\s=]+ON\b/.test(block)) {
        const uid = /uniqueId[\s=]+"?local:(\d+)"?/.exec(block)?.[1];
        if (uid) return uid;
      }
    }
    const sf = runAdb(adbBin, device, ['shell', 'dumpsys', 'SurfaceFlinger', '--display-id'], { encoding: 'utf8' });
    const first = /^Display\s+(\d+)\s+\(HWC/m.exec(sf)?.[1];
    if (first) return first;
  } catch { /* fall through to default display */ }
  return '';
}

function formatTimestamp() {
  const d = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}_${pad(d.getHours())}${pad(d.getMinutes())}${pad(d.getSeconds())}`;
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  const adbBin = findAdbBinary();

  const extras = [];
  if (opts.scenario) {
    process.stderr.write(`[adb-snap] WARNING: Passing debug_scenario='${opts.scenario}' WIPES and reseeds the debug app database.\n`);
    extras.push('--es', 'debug_scenario', opts.scenario);
  }
  if (opts.clockDate) extras.push('--es', 'debug_clock_date', opts.clockDate);
  if (opts.snapshotPath) extras.push('--es', 'debug_snapshot_path', opts.snapshotPath);
  if (opts.workoutQueuePath) extras.push('--es', 'debug_workout_queue_path', opts.workoutQueuePath);
  if (opts.route) extras.push('--es', 'debug_route', opts.route);

  if (extras.length > 0) {
    runAdb(adbBin, opts.device, ['shell', 'am', 'start', '-S', '-W', '-n', MAIN_ACTIVITY, ...extras], { encoding: 'utf8' });
    if (opts.delayMs > 0) await sleep(opts.delayMs);
  }

  if (opts.noCapture) return;

  const outFullDir = path.isAbsolute(opts.outDir) ? opts.outDir : path.resolve(repoRoot, opts.outDir);
  fs.mkdirSync(outFullDir, { recursive: true });
  const baseName = opts.name || (opts.route ? `${opts.route}_${formatTimestamp()}` : `snap_${formatTimestamp()}`);
  const localPng = path.join(outFullDir, baseName.endsWith('.png') ? baseName : `${baseName}.png`);

  const displayId = getActiveDisplayId(adbBin, opts.device);
  let pngBuf = null;
  if (displayId) {
    console.log(`[adb-snap] Capturing active display ID: ${displayId}`);
    try {
      pngBuf = runAdb(adbBin, opts.device, ['exec-out', 'screencap', '-d', displayId, '-p']);
    } catch {
      pngBuf = null;
    }
  }
  if (!pngBuf || pngBuf.length === 0) {
    pngBuf = runAdb(adbBin, opts.device, ['exec-out', 'screencap', '-p']);
  }

  fs.writeFileSync(localPng, pngBuf);
  const rel = path.relative(repoRoot, localPng);
  const displayPath = !rel.startsWith('..') && !path.isAbsolute(rel) ? rel.replace(/\\/g, '/') : localPng;
  console.log(`[adb-snap] Saved ${displayPath} (${pngBuf.length} bytes)`);
  if (pngBuf.length < 30_000) {
    process.stderr.write(`[adb-snap] WARNING: PNG is unusually small (${pngBuf.length} bytes) — check whether the phone screen is awake/unlocked or on the expected foldable display.\n`);
  }
}

main().catch((err) => {
  process.stderr.write(`[adb-snap] Error: ${err?.stderr?.toString?.().trim() || err?.message || err}\n`);
  process.exit(1);
});
