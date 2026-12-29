#!/usr/bin/env node
/**
 * Cross-platform foldable-aware ADB launcher, UI-tag tapper, and screenshot capture helper for Git Good.
 *
 * Usage:
 *   node tools/scripts/adb-snap.mjs [--device <serial>] [--route <NavRoute>]
 *     [--scenario <empty|mid_workout_pr|stale_draft|pending_debrief>]
 *     [--clock-date <YYYY-MM-DD>] [--snapshot-path <device-path>]
 *     [--workout-queue-path <device-path>] [--out-dir <path>]
 *     [--name <basename> | --prefix <basename>] [--delay-ms 1500]
 *     [--disable-animations] [--tap-tag <testTag> ...] [--tap-delay-ms 800]
 *     [--dump-layout] [--no-capture] [--help]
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
const DUMP_REMOTE_PATH = '/data/local/tmp/gg_window_dump.xml';
const ANIMATION_KEYS = ['window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'];
const MAX_INT32 = 2147483647;

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function isEntrypoint(importMetaUrl) {
  if (!process.argv[1]) return false;
  try {
    const entry = fs.realpathSync(path.resolve(process.argv[1]));
    const self = fs.realpathSync(fileURLToPath(importMetaUrl));
    return IS_WIN ? entry.toLowerCase() === self.toLowerCase() : entry === self;
  } catch { return false; }
}

export function parseArgs(argv) {
  const opts = {
    device: '', route: '', scenario: '', clockDate: '', snapshotPath: '', workoutQueuePath: '',
    outDir: path.join('.design-review', 'shots'), name: '', delayMs: 1500, tapDelayMs: 800,
    disableAnimations: false, tapTags: [], dumpLayout: false, noCapture: false, help: false,
  };
  const strFlags = {
    '--device': 'device', '-Device': 'device', '--route': 'route', '-Route': 'route',
    '--scenario': 'scenario', '-Scenario': 'scenario', '--clock-date': 'clockDate', '-ClockDate': 'clockDate',
    '--snapshot-path': 'snapshotPath', '-SnapshotPath': 'snapshotPath',
    '--workout-queue-path': 'workoutQueuePath', '-WorkoutQueuePath': 'workoutQueuePath',
    '--name': 'name', '-Name': 'name', '--prefix': 'name', '-Prefix': 'name',
  };
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (a === '--help' || a === '-h') opts.help = true;
    else if (strFlags[a]) opts[strFlags[a]] = argv[++i] || '';
    else if (a === '--out-dir' || a === '-OutDir') opts.outDir = argv[++i] || opts.outDir;
    else if (a === '--delay-ms' || a === '-DelayMs') {
      const n = Number.parseInt(argv[++i], 10); if (Number.isFinite(n) && n >= 0) opts.delayMs = n;
    } else if (a === '--tap-delay-ms' || a === '-TapDelayMs') {
      const n = Number.parseInt(argv[++i], 10); if (Number.isFinite(n) && n >= 0) opts.tapDelayMs = n;
    } else if (a === '--disable-animations' || a === '-DisableAnimations') opts.disableAnimations = true;
    else if (a === '--tap-tag' || a === '-TapTag') { const tag = argv[++i]; if (tag) opts.tapTags.push(tag); }
    else if (a === '--dump-layout' || a === '-DumpLayout') opts.dumpLayout = true;
    else if (a === '--no-capture' || a === '-NoCapture') opts.noCapture = true;
  }
  return opts;
}

export function buildAnimationRestoreArgs(key, priorValue) {
  const trimmed = priorValue == null ? '' : String(priorValue).trim();
  if (!trimmed || trimmed.toLowerCase() === 'null' || trimmed.toLowerCase() === 'undefined') {
    return ['shell', 'settings', 'delete', 'global', key];
  }
  return ['shell', 'settings', 'put', 'global', key, trimmed];
}

export function parseActiveDisplayIds(dumpsysDisplayStdout, surfaceFlingerStdout = '') {
  let physicalDisplayId = '';
  let logicalDisplayId = 0;
  const displayOut = String(dumpsysDisplayStdout || '');

  for (const vpMatch of displayOut.matchAll(/DisplayViewport\{([^}]+)\}/g)) {
    const vp = vpMatch[1];
    if (!/\bisActive=true\b/.test(vp) || !/\bvalid=true\b/.test(vp)) continue;
    const uid = /uniqueId='?local:(\d+)'?/.exec(vp)?.[1];
    const did = /\bdisplayId=(\d+)/.exec(vp)?.[1];
    if (uid) physicalDisplayId = uid;
    if (did !== undefined) {
      const parsed = Number(did);
      if (Number.isInteger(parsed) && parsed >= 0 && parsed <= MAX_INT32) logicalDisplayId = parsed;
    }
    if (physicalDisplayId) break;
  }

  if (!physicalDisplayId) {
    for (const block of displayOut.split(/Display\s*Device\s*Info/).slice(1)) {
      if (/(?:^|[\s,{])(?:mState|state)[\s=]+ON\b/.test(block)) {
        const uid = /uniqueId[\s=]+"?local:(\d+)"?/.exec(block)?.[1];
        if (uid) { physicalDisplayId = uid; break; }
      }
    }
  }
  if (!physicalDisplayId && surfaceFlingerStdout) {
    physicalDisplayId = /^Display\s+(\d+)\s+\(HWC/m.exec(String(surfaceFlingerStdout))?.[1] || '';
  }

  if (logicalDisplayId === 0) {
    const logicalIdx = displayOut.indexOf('Logical Displays:');
    const logicalSource = logicalIdx !== -1 ? displayOut.slice(logicalIdx) : displayOut;
    for (const block of logicalSource.split(/(?=LogicalDisplay\{|^\s*Display\s+\d+:)/m)) {
      const idMatch = /(?:mDisplayId|displayId)[=\s]+(\d+)/.exec(block);
      if (!idMatch) continue;
      const isEnabled = !/mIsEnabled=false/.test(block) && !/(?:^|[\s,{])(?:mState|state)[\s=]+OFF\b/.test(block);
      const isOn = /(?:^|[\s,{])(?:mState|state)[\s=]+ON\b/.test(block) || /mIsEnabled=true/.test(block);
      const parsed = Number(idMatch[1]);
      if (isEnabled && isOn && Number.isInteger(parsed) && parsed >= 0 && parsed <= MAX_INT32) {
        logicalDisplayId = parsed;
        break;
      }
    }
  }
  return { physicalDisplayId, logicalDisplayId };
}

const decodeXmlEntities = (s) => String(s || '')
  .replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');

export function parseUiAutomatorXmlNodes(xmlString) {
  const nodes = [];
  for (const nodeMatch of String(xmlString || '').matchAll(/<node\b([^>]*?)\/?>/g)) {
    const attrs = {};
    for (const am of nodeMatch[1].matchAll(/([a-zA-Z0-9_:-]+)="([^"]*)"/g)) attrs[am[1]] = decodeXmlEntities(am[2]);
    const bm = /^\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]\[\s*(-?\d+)\s*,\s*(-?\d+)\s*\]$/.exec((attrs.bounds || '').trim());
    if (!bm) continue;
    const [left, top, right, bottom] = [Number(bm[1]), Number(bm[2]), Number(bm[3]), Number(bm[4])];
    if (right <= left || bottom <= top) continue;
    nodes.push({
      resourceId: attrs['resource-id'] || '', text: attrs.text || '', contentDesc: attrs['content-desc'] || '',
      className: attrs.class || '', clickable: attrs.clickable === 'true',
      bounds: { left, top, right, bottom, width: right - left, height: bottom - top },
    });
  }
  return nodes;
}

export function findNodeByTestTag(nodes, tag) {
  const target = String(tag || '').trim();
  if (!target || !Array.isArray(nodes)) return null;
  return nodes.find((n) => {
    const b = n?.bounds;
    const rid = String(n?.resourceId || '');
    return b && b.right > b.left && b.bottom > b.top && rid &&
      (rid === target || rid.endsWith(`:id/${target}`) || rid === `gg_route:${target}` || rid.endsWith(`:id/gg_route:${target}`));
  }) || null;
}

export const computeTapCenter = (bounds) => ({
  x: Math.round((bounds.left + bounds.right) / 2),
  y: Math.round((bounds.top + bounds.bottom) / 2),
});

function findAdbBinary() {
  const exe = IS_WIN ? 'adb.exe' : 'adb';
  const roots = [
    process.env.ANDROID_HOME, process.env.ANDROID_SDK_ROOT,
    IS_WIN ? path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk') : null,
    path.join(os.homedir(), 'Android', 'Sdk'), path.join(os.homedir(), 'Library', 'Android', 'sdk'),
  ].filter(Boolean);
  try { execFileSync('adb', ['version'], { stdio: 'ignore', windowsHide: true, timeout: 5000 }); return 'adb'; } catch { /* fallback */ }
  for (const r of roots) {
    const candidate = path.join(r, 'platform-tools', exe);
    if (fs.existsSync(candidate)) return candidate;
  }
  return 'adb';
}

function runAdb(adbBin, device, args, opts = {}) {
  const prefix = device ? ['-s', device] : [];
  return execFileSync(adbBin, [...prefix, ...args], { windowsHide: true, timeout: 20_000, maxBuffer: 40 * 1024 * 1024, ...opts });
}

function getActiveDisplayIds(adbBin, device) {
  try {
    const dump = runAdb(adbBin, device, ['shell', 'dumpsys', 'display'], { encoding: 'utf8' });
    const initial = parseActiveDisplayIds(dump);
    if (initial.physicalDisplayId) return initial;
    const sf = runAdb(adbBin, device, ['shell', 'dumpsys', 'SurfaceFlinger', '--display-id'], { encoding: 'utf8' });
    return parseActiveDisplayIds(dump, sf);
  } catch { return { physicalDisplayId: '', logicalDisplayId: 0 }; }
}

function dumpUiXml(adbBin, device) {
  runAdb(adbBin, device, ['shell', 'uiautomator', 'dump', DUMP_REMOTE_PATH], { encoding: 'utf8' });
  return runAdb(adbBin, device, ['shell', 'cat', DUMP_REMOTE_PATH], { encoding: 'utf8' });
}

function tapCoords(adbBin, device, logicalDisplayId, x, y) {
  if (Number.isInteger(logicalDisplayId) && logicalDisplayId > 0) {
    try { runAdb(adbBin, device, ['shell', 'input', '-d', String(logicalDisplayId), 'tap', String(x), String(y)], { encoding: 'utf8' }); return; } catch { /* fallback */ }
  }
  runAdb(adbBin, device, ['shell', 'input', 'tap', String(x), String(y)], { encoding: 'utf8' });
}

const formatRelPath = (target) => {
  const rel = path.relative(repoRoot, target);
  return !rel.startsWith('..') && !path.isAbsolute(rel) ? rel.replace(/\\/g, '/') : target;
};

function formatTimestamp() {
  const d = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}_${pad(d.getHours())}${pad(d.getMinutes())}${pad(d.getSeconds())}`;
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.help) {
    console.log('Usage: node tools/scripts/adb-snap.mjs [--device S] [--route R] [--scenario S] [--clock-date YYYY-MM-DD] [--snapshot-path P] [--workout-queue-path P] [--out-dir D] [--name N] [--delay-ms 1500] [--disable-animations] [--tap-tag T ...] [--tap-delay-ms 800] [--dump-layout] [--no-capture]');
    return;
  }

  const adbBin = findAdbBinary();
  const priorScales = opts.disableAnimations
    ? ANIMATION_KEYS.map((k) => [k, runAdb(adbBin, opts.device, ['shell', 'settings', 'get', 'global', k], { encoding: 'utf8' })])
    : [];
  let restored = !opts.disableAnimations;
  let dumpedRemoteXml = false;
  const restoreAnimations = () => {
    if (restored) return;
    restored = true;
    for (const [k, v] of priorScales) { try { runAdb(adbBin, opts.device, buildAnimationRestoreArgs(k, v), { encoding: 'utf8' }); } catch { /* ignore */ } }
  };
  const onSignal = () => { restoreAnimations(); process.exit(130); };
  process.once('SIGINT', onSignal);
  process.once('SIGTERM', onSignal);

  try {
    if (opts.disableAnimations) for (const k of ANIMATION_KEYS) runAdb(adbBin, opts.device, ['shell', 'settings', 'put', 'global', k, '0'], { encoding: 'utf8' });
    if (opts.scenario) process.stderr.write(`[adb-snap] WARNING: Passing debug_scenario='${opts.scenario}' WIPES and reseeds the debug app database.\n`);
    const extras = [
      ['debug_scenario', opts.scenario], ['debug_clock_date', opts.clockDate], ['debug_snapshot_path', opts.snapshotPath],
      ['debug_workout_queue_path', opts.workoutQueuePath], ['debug_route', opts.route],
    ].flatMap(([k, v]) => (v ? ['--es', k, v] : []));
    if (extras.length > 0) {
      runAdb(adbBin, opts.device, ['shell', 'am', 'start', '-S', '-W', '-n', MAIN_ACTIVITY, ...extras], { encoding: 'utf8' });
      if (opts.delayMs > 0) await sleep(opts.delayMs);
    }

    const { physicalDisplayId, logicalDisplayId } = getActiveDisplayIds(adbBin, opts.device);
    for (const tag of opts.tapTags) {
      dumpedRemoteXml = true;
      const node = findNodeByTestTag(parseUiAutomatorXmlNodes(dumpUiXml(adbBin, opts.device)), tag);
      if (!node) throw new Error(`UI element with testTag/resource-id '${tag}' not found (or zero-area).`);
      const { x, y } = computeTapCenter(node.bounds);
      console.log(`[adb-snap] Tapping '${tag}' at (${x}, ${y}) on logical display ${logicalDisplayId}`);
      tapCoords(adbBin, opts.device, logicalDisplayId, x, y);
      if (opts.tapDelayMs > 0) await sleep(opts.tapDelayMs);
    }

    const outFullDir = path.isAbsolute(opts.outDir) ? opts.outDir : path.resolve(repoRoot, opts.outDir);
    const baseName = opts.name || (opts.route ? `${opts.route}_${formatTimestamp()}` : `snap_${formatTimestamp()}`);
    if (opts.dumpLayout) {
      dumpedRemoteXml = true;
      const xml = dumpUiXml(adbBin, opts.device);
      const nodes = parseUiAutomatorXmlNodes(xml);
      fs.mkdirSync(outFullDir, { recursive: true });
      const xmlPath = path.join(outFullDir, `${baseName.replace(/\.png$/i, '')}.layout.xml`);
      fs.writeFileSync(xmlPath, xml, 'utf8');
      console.log(`[adb-snap] Saved layout ${formatRelPath(xmlPath)} (${nodes.length} bounded nodes)`);
    }
    if (opts.noCapture) return;

    fs.mkdirSync(outFullDir, { recursive: true });
    const localPng = path.join(outFullDir, baseName.endsWith('.png') ? baseName : `${baseName}.png`);
    let pngBuf = null;
    if (physicalDisplayId) {
      console.log(`[adb-snap] Capturing active display ID: ${physicalDisplayId}`);
      try { pngBuf = runAdb(adbBin, opts.device, ['exec-out', 'screencap', '-d', physicalDisplayId, '-p']); } catch { pngBuf = null; }
    }
    if (!pngBuf || pngBuf.length === 0) pngBuf = runAdb(adbBin, opts.device, ['exec-out', 'screencap', '-p']);

    fs.writeFileSync(localPng, pngBuf);
    console.log(`[adb-snap] Saved ${formatRelPath(localPng)} (${pngBuf.length} bytes)`);
    if (pngBuf.length < 30_000) process.stderr.write(`[adb-snap] WARNING: PNG is unusually small (${pngBuf.length} bytes) — check whether the phone screen is awake/unlocked or on the expected foldable display.\n`);
  } finally {
    process.removeListener('SIGINT', onSignal);
    process.removeListener('SIGTERM', onSignal);
    if (dumpedRemoteXml) try { runAdb(adbBin, opts.device, ['shell', 'rm', '-f', DUMP_REMOTE_PATH], { encoding: 'utf8' }); } catch { /* ignore */ }
    restoreAnimations();
  }
}

if (isEntrypoint(import.meta.url)) {
  main().catch((err) => {
    process.stderr.write(`[adb-snap] Error: ${err?.stderr?.toString?.().trim() || err?.message || err}\n`);
    process.exit(1);
  });
}
