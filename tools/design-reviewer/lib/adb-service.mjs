/**
 * ADB & Android CLI device service with foldable physical/logical display routing.
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { parseLayoutDump } from '../layout-parser.mjs';
import { createCodedError, DATA_URL_PNG_PREFIX, getPaths, resolveJailedSnapshotPath } from './paths.mjs';
import { assertAllowedKeycode } from './route-catalog.mjs';
import { createSessionStore, readPngDimensionsFromBuffer } from './session-store.mjs';

const execFileAsync = promisify(execFile);
const IS_WIN = process.platform === 'win32';
const DEFAULT_SLEEP = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const MAX_INT32 = 2147483647;

export function parseAdbDevices(stdout) {
  const devices = [];
  for (const rawLine of String(stdout || '').split(/\r?\n/).slice(1)) {
    const line = rawLine.trim();
    if (!line) continue;
    const [serial, state = 'unknown', ...rest] = line.split(/\s+/);
    const kv = {};
    for (const token of rest) {
      const eq = token.indexOf(':');
      if (eq !== -1) kv[token.slice(0, eq)] = token.slice(eq + 1);
    }
    devices.push({ serial, state, model: (kv.model || serial).replace(/_/g, ' '), product: kv.product || '', device: kv.device || '' });
  }
  return devices;
}

export function parseActiveDisplayInfo(dumpsysDisplayStdout, surfaceFlingerStdout = '', wmDensityStdout = '') {
  let physicalDisplayId = '';
  let logicalDisplayId = 0;
  let width = 0;
  let height = 0;
  let orientation = 0;
  let viewportDpi = 0;
  const displayOut = String(dumpsysDisplayStdout || '');

  // Prefer DisplayViewport{... isActive=true ...} which gives active physical/logical IDs + rotated dimensions on Android 12+ foldables
  for (const vpMatch of displayOut.matchAll(/DisplayViewport\{([^}]+)\}/g)) {
    const vp = vpMatch[1];
    if (!/\bisActive=true\b/.test(vp) || !/\bvalid=true\b/.test(vp)) continue;
    const uid = /uniqueId='?local:(\d+)'?/.exec(vp)?.[1];
    const did = /\bdisplayId=(\d+)/.exec(vp)?.[1];
    const dw = /\bdeviceWidth=(\d+)/.exec(vp)?.[1];
    const dh = /\bdeviceHeight=(\d+)/.exec(vp)?.[1];
    const ori = /\borientation=(\d+)/.exec(vp)?.[1];
    const dpi = /\bdensityDpi=(\d+)/.exec(vp)?.[1];
    if (uid) physicalDisplayId = uid;
    if (did !== undefined) {
      const parsed = Number(did);
      if (Number.isInteger(parsed) && parsed >= 0 && parsed <= MAX_INT32) logicalDisplayId = parsed;
    }
    if (dw && dh) { width = Number(dw) || 0; height = Number(dh) || 0; }
    if (ori !== undefined) orientation = Number(ori) || 0;
    if (dpi !== undefined) viewportDpi = Number(dpi) || 0;
    break;
  }

  for (const block of displayOut.split(/Display\s*Device\s*Info/).slice(1)) {
    if (/(?:^|[\s,{])(?:mState|state)[\s=]+ON\b/.test(block)) {
      if (!physicalDisplayId) {
        const match = /uniqueId[\s=]+"?local:(\d+)"?/.exec(block);
        if (match) physicalDisplayId = match[1];
      }
      if (!width || !height) {
        const dimMatch = /,\s*(\d+)\s*x\s*(\d+)\s*,/.exec(block);
        if (dimMatch) { width = Number(dimMatch[1]) || 0; height = Number(dimMatch[2]) || 0; }
      }
      if (physicalDisplayId) break;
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

  const densityOut = String(wmDensityStdout || '');
  const dpi = Number(
    /Override density:\s*(\d+)/i.exec(densityOut)?.[1] ||
    /Physical density:\s*(\d+)/i.exec(densityOut)?.[1] ||
    viewportDpi ||
    0,
  );
  const density = Number.isFinite(dpi) && dpi > 0 ? Number((dpi / 160).toFixed(3)) : 2.75;
  return { physicalDisplayId, logicalDisplayId, density, width, height, orientation };
}

export function escapeAdbInputText(text) {
  let out = '';
  for (const ch of text) {
    if (ch === ' ') out += '%s';
    else if ('"\'()&|;<>$`\\*?[]~#{}!'.includes(ch)) out += `\\${ch}`;
    else out += ch;
  }
  return out;
}

function getFallbackBinaries(kind) {
  if (kind === 'android') {
    const candidates = IS_WIN
      ? [
          path.join(os.homedir(), 'AppData', 'AndroidCLI', 'android.exe'),
          path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk', 'platform-tools', 'android.exe'),
        ]
      : [path.join(os.homedir(), '.local', 'bin', 'android')];
    return candidates.filter((p) => p && fs.existsSync(p));
  }
  const exe = IS_WIN ? 'adb.exe' : 'adb';
  const roots = [
    process.env.ANDROID_HOME, process.env.ANDROID_SDK_ROOT,
    IS_WIN ? path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk') : null,
    path.join(os.homedir(), 'Android', 'Sdk'), path.join(os.homedir(), 'Library', 'Android', 'sdk'),
  ].filter(Boolean);
  return roots.map((r) => path.join(r, 'platform-tools', exe)).filter((p) => fs.existsSync(p));
}

export function createAdbService({ repoRoot, sessionStore, execRunner, sleepFn } = {}) {
  const paths = getPaths(repoRoot);
  const store = sessionStore || createSessionStore({ repoRoot: paths.repoRoot });
  const sleep = sleepFn || DEFAULT_SLEEP;
  const runExec = execRunner || (async (cmd, args, opts = {}) => execFileAsync(cmd, args, { windowsHide: true, ...opts }));
  const cachedBins = { adb: null, android: null };
  const displayInfoCache = new Map();
  const lastKnownRouteBySerial = new Map();
  const DISPLAY_CACHE_TTL_MS = 2000;
  let deployInProgress = false;

  function getFallbackRouteForSerial(serial) {
    if (lastKnownRouteBySerial.has(serial)) return lastKnownRouteBySerial.get(serial);
    const snaps = store.readSession()?.snapshots || [];
    for (const s of snaps) {
      if ((!serial || s.deviceSerial === serial) && s.activeRoute && s.activeRoute !== 'UnknownScreen') {
        return s.activeRoute;
      }
    }
    return null;
  }

  async function execBinary(kind, defaultCmd, args, opts = {}) {
    try { return await runExec(cachedBins[kind] || defaultCmd, args, opts); }
    catch (err) {
      if (err?.code === 'ENOENT' && !cachedBins[kind]) {
        for (const fallback of getFallbackBinaries(kind)) {
          try {
            const res = await runExec(fallback, args, opts);
            cachedBins[kind] = fallback;
            return res;
          } catch (fbErr) { if (fbErr?.code !== 'ENOENT') throw fbErr; }
        }
      }
      throw err;
    }
  }

  const runAdb = (args, opts) => execBinary('adb', 'adb', args, opts);
  const runAndroid = (args, opts) => execBinary('android', 'android', args, opts);

  async function listDevices() {
    const { stdout } = await runAdb(['devices', '-l'], { timeout: 10000 });
    return { devices: parseAdbDevices(stdout) };
  }

  async function resolveTargetDevice(requestedSerial) {
    const { devices } = await listDevices();
    const online = devices.filter((d) => d.state === 'device');
    if (requestedSerial) {
      const match = online.find((d) => d.serial === requestedSerial);
      if (match) return match;
      const present = devices.find((d) => d.serial === requestedSerial);
      if (present) throw createCodedError(`ADB device '${requestedSerial}' is '${present.state}', expected 'device'`, 'DEVICE_UNAVAILABLE');
      throw createCodedError(`ADB device '${requestedSerial}' not found`, 'NO_DEVICE');
    }
    if (online.length === 0) throw createCodedError('No online ADB device found. Connect your phone via USB/ADB and unlock it.', 'NO_DEVICE');
    return online[0];
  }

  const resolveTargetSerial = async (requestedSerial) => (await resolveTargetDevice(requestedSerial)).serial;

  async function tryAdbOut(serial, adbArgs, opts) {
    try { return String((await runAdb(['-s', serial, ...adbArgs], opts))?.stdout || ''); }
    catch { return ''; }
  }

  async function getActiveDisplayInfo(serial, { fresh = false } = {}) {
    const now = Date.now();
    const cached = displayInfoCache.get(serial);
    if (!fresh && cached && now - cached.at < DISPLAY_CACHE_TTL_MS) return cached.info;
    const displayOut = await tryAdbOut(serial, ['shell', 'dumpsys', 'display'], { timeout: 8000, maxBuffer: 10 * 1024 * 1024 });
    if (!displayOut) return { physicalDisplayId: '', logicalDisplayId: 0, density: 2.75, width: 0, height: 0, orientation: 0 };
    const quick = parseActiveDisplayInfo(displayOut);
    const sfOut = quick.physicalDisplayId
      ? ''
      : await tryAdbOut(serial, ['shell', 'dumpsys', 'SurfaceFlinger', '--display-id'], { timeout: 6000 });
    const densityOut = await tryAdbOut(serial, ['shell', 'wm', 'density'], { timeout: 5000 });
    const info = parseActiveDisplayInfo(displayOut, sfOut, densityOut);
    displayInfoCache.set(serial, { at: Date.now(), info });
    return info;
  }

  function getAdbBinaryPath() {
    if (cachedBins.adb) return cachedBins.adb;
    const fallbacks = getFallbackBinaries('adb');
    return fallbacks[0] || 'adb';
  }

  function getAndroidBinaryPath() {
    if (cachedBins.android) return cachedBins.android;
    const fallbacks = getFallbackBinaries('android');
    return fallbacks[0] || (IS_WIN ? 'android.exe' : 'android');
  }

  async function runInputCommand(serial, subArgs) {
    const { logicalDisplayId } = await getActiveDisplayInfo(serial);
    if (Number.isInteger(logicalDisplayId) && logicalDisplayId > 0) {
      try {
        return await runAdb(['-s', serial, 'shell', 'input', '-d', String(logicalDisplayId), ...subArgs], { timeout: 8000 });
      } catch { /* retry without -d */ }
    }
    return runAdb(['-s', serial, 'shell', 'input', ...subArgs], { timeout: 8000 });
  }

  async function captureScreenshot(serial, pngPath, physicalDisplayId, { preferAdbMemory = false } = {}) {
    const tryScreencap = async (withDisplay) => {
      const args = withDisplay && physicalDisplayId
        ? ['-s', serial, 'exec-out', 'screencap', '-d', physicalDisplayId, '-p']
        : ['-s', serial, 'exec-out', 'screencap', '-p'];
      const { stdout } = await runAdb(args, { encoding: 'buffer', maxBuffer: 40 * 1024 * 1024, timeout: 15000 });
      const buf = Buffer.isBuffer(stdout) ? stdout : Buffer.from(stdout || '');
      if (buf.length === 0) throw new Error('Empty screencap output');
      return { pngBuffer: buf, captureMethod: withDisplay && physicalDisplayId ? `adb-screencap(d=${physicalDisplayId})` : 'adb-screencap' };
    };

    if (!preferAdbMemory && pngPath) {
      try {
        await runAndroid(['screen', 'capture', '--device', serial, '--output', pngPath], { timeout: 20000 });
        if (fs.existsSync(pngPath) && fs.statSync(pngPath).size > 0) {
          return { pngBuffer: fs.readFileSync(pngPath), captureMethod: 'android-cli' };
        }
      } catch { /* fall back to adb screencap */ }
    }

    try { return await tryScreencap(Boolean(physicalDisplayId)); }
    catch (err) {
      if (physicalDisplayId) return tryScreencap(false);
      throw err;
    }
  }

  async function captureLayout(serial, layoutPath) {
    async function fetchOnce() {
      let lastError = null;
      for (const extra of [['--no-idle'], []]) {
        try {
          if (layoutPath && fs.existsSync(layoutPath)) {
            try { fs.unlinkSync(layoutPath); } catch { /* ignore stale file */ }
          }
          const outArgs = layoutPath ? ['--output', layoutPath] : [];
          const res = await runAndroid(['layout', '--device', serial, '--full', ...extra, ...outArgs], {
            timeout: 20000, maxBuffer: 20 * 1024 * 1024,
          });
          const raw = layoutPath && fs.existsSync(layoutPath) && fs.statSync(layoutPath).size > 0
            ? fs.readFileSync(layoutPath, 'utf8')
            : res?.stdout ? String(res.stdout) : '';
          if (raw.trim()) return { parsed: parseLayoutDump(raw), rawJson: raw, warning: null };
        } catch (err) { lastError = err; }
      }
      return {
        parsed: { activeRoute: 'UnknownScreen', activePackage: '', systemUiOnly: false, screenSize: { width: 0, height: 0 }, nodes: [] },
        rawJson: null,
        warning: lastError ? String(lastError.stderr || lastError.message || lastError) : 'Layout dump unavailable',
      };
    }

    let res = await fetchOnce();
    if (res.parsed && (res.parsed.systemUiOnly || res.parsed.activePackage === 'com.android.systemui' || res.parsed.nodes.length === 0)) {
      await sleep(150);
      const retry = await fetchOnce();
      if (retry.parsed && !retry.parsed.systemUiOnly && retry.parsed.nodes.length > 0) {
        res = retry;
      }
    }
    if (res.parsed.activeRoute && res.parsed.activeRoute !== 'UnknownScreen') {
      lastKnownRouteBySerial.set(serial, res.parsed.activeRoute);
    } else if (
      res.parsed.activeRoute === 'UnknownScreen' &&
      (res.parsed.activePackage === 'me.fru1t.gitgood' || res.parsed.systemUiOnly || res.parsed.activePackage === 'com.android.systemui' || !res.parsed.activePackage)
    ) {
      const fallbackRoute = getFallbackRouteForSerial(serial);
      if (fallbackRoute) {
        res.parsed.activeRoute = fallbackRoute;
        res.parsed.routeFallback = true;
        if (res.parsed.systemUiOnly || res.parsed.activePackage === 'com.android.systemui') {
          res.warning = res.warning || `Transient SystemUI-only layout dump; preserved last known route ${fallbackRoute}`;
        }
      }
    }
    return res;
  }

  async function captureLiveFrame({ device, rawBuffer = false, skipDeviceCheck = false } = {}) {
    let serial;
    let model;
    if (skipDeviceCheck && device) {
      serial = String(device);
      model = serial;
    } else {
      const chosen = await resolveTargetDevice(device);
      serial = chosen.serial;
      model = chosen.model || chosen.serial;
    }
    const displayInfo = await getActiveDisplayInfo(serial);
    const { pngBuffer } = await captureScreenshot(serial, null, displayInfo.physicalDisplayId, { preferAdbMemory: true });
    const dims = readPngDimensionsFromBuffer(pngBuffer);
    const width = dims.width || displayInfo.width || 0;
    const height = dims.height || displayInfo.height || 0;
    if (rawBuffer) {
      return { pngBuffer, width, height, deviceSerial: serial, deviceModel: model };
    }
    return {
      dataUrl: `${DATA_URL_PNG_PREFIX}${pngBuffer.toString('base64')}`,
      width, height, deviceSerial: serial, deviceModel: model,
    };
  }

  async function snapScreen({ device, includeNodes = true, stateContext, ephemeral = false, stateless = false } = {}) {
    const chosen = await resolveTargetDevice(device);
    const displayInfo = await getActiveDisplayInfo(chosen.serial, { fresh: true });
    const snapId = `snap_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
    const inMemoryOnly = Boolean(ephemeral || stateless);

    let pngPath = null;
    let layoutPath = null;
    let tempDir = null;
    if (inMemoryOnly) {
      tempDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-ephemeral-'));
      layoutPath = path.join(tempDir, `${snapId}.layout.json`);
    } else {
      store.ensureDirs();
      pngPath = resolveJailedSnapshotPath(store.paths.snapshotsDir, `${snapId}.png`);
      layoutPath = resolveJailedSnapshotPath(store.paths.snapshotsDir, `${snapId}.layout.json`);
    }

    try {
      const [{ pngBuffer, captureMethod }, { parsed, rawJson, warning }] = await Promise.all([
        captureScreenshot(chosen.serial, pngPath, displayInfo.physicalDisplayId, { preferAdbMemory: inMemoryOnly }),
        captureLayout(chosen.serial, layoutPath),
      ]);
      const pngSize = readPngDimensionsFromBuffer(pngBuffer);
      const recordInput = {
        id: snapId, pngBuffer, layoutRawJson: rawJson, parsedLayout: parsed,
        device: { ...chosen, density: displayInfo.density },
        screenSize: pngSize.width > 0 && pngSize.height > 0 ? pngSize : parsed.screenSize,
        density: displayInfo.density, captureMethod, layoutWarning: warning, stateContext,
      };
      let added;
      if (stateless) {
        added = {
          snapshot: {
            id: snapId, capturedAt: new Date().toISOString(),
            deviceSerial: chosen.serial || '', deviceModel: chosen.model || chosen.serial || '',
            captureMethod: captureMethod || '', activeRoute: parsed?.activeRoute || 'UnknownScreen',
            routeFallback: Boolean(parsed?.routeFallback),
            activePackage: parsed?.activePackage || '',
            screenSize: recordInput.screenSize,
            density: displayInfo.density || 2.75,
            imageRelPath: null, annotatedImageRelPath: null, layoutWarning: warning,
            debugState: parsed?.debugState ?? null,
            stateContext: stateContext ?? null,
            nodes: Array.isArray(parsed?.nodes) ? parsed.nodes : [],
          },
          imageDataUrl: `${DATA_URL_PNG_PREFIX}${pngBuffer.toString('base64')}`,
          ephemeral: true,
          stateless: true,
        };
      } else {
        added = ephemeral ? store.stageSnapshot(recordInput) : store.addSnapshot(recordInput);
      }
      return includeNodes === false
        ? { snapshot: { ...added.snapshot, nodes: undefined }, imageDataUrl: added.imageDataUrl, feedbackMarkdown: added.feedbackMarkdown, ...(inMemoryOnly ? { ephemeral: true } : {}) }
        : added;
    } finally {
      if (tempDir) {
        try { fs.rmSync(tempDir, { recursive: true, force: true }); } catch { /* ignore */ }
      }
    }
  }

  async function sendTap({ device, x, y } = {}) {
    const nx = Number(x), ny = Number(y);
    if (!Number.isFinite(nx) || !Number.isFinite(ny)) throw createCodedError('Finite numeric x and y coordinates are required', 'INVALID_ARGUMENT');
    const serial = await resolveTargetSerial(device);
    const ix = Math.max(0, Math.round(nx)), iy = Math.max(0, Math.round(ny));
    await runInputCommand(serial, ['tap', String(ix), String(iy)]);
    return { ok: true, serial, x: ix, y: iy };
  }

  async function sendSwipe({ device, x1, y1, x2, y2, durationMs = 280 } = {}) {
    const coords = [x1, y1, x2, y2].map(Number);
    if (coords.some((v) => !Number.isFinite(v))) throw createCodedError('Finite x1, y1, x2, y2 coordinates are required', 'INVALID_ARGUMENT');
    const [ix1, iy1, ix2, iy2] = coords.map((v) => Math.max(0, Math.round(v)));
    const rawDur = Number(durationMs);
    const dur = Math.max(50, Math.min(2000, Math.round(Number.isFinite(rawDur) ? rawDur : 280)));
    const serial = await resolveTargetSerial(device);
    await runInputCommand(serial, ['swipe', String(ix1), String(iy1), String(ix2), String(iy2), String(dur)]);
    return { ok: true, serial, x1: ix1, y1: iy1, x2: ix2, y2: iy2, durationMs: dur };
  }

  async function sendText({ device, text } = {}) {
    if (typeof text !== 'string' || text.length < 1 || text.length > 256 || /[\r\n\0]/.test(text)) {
      throw createCodedError('text must be 1..256 characters with no newlines or null bytes', 'INVALID_ARGUMENT');
    }
    const serial = await resolveTargetSerial(device);
    await runInputCommand(serial, ['text', escapeAdbInputText(text)]);
    return { ok: true, serial, length: text.length };
  }

  async function sendKey({ device, keycode } = {}) {
    assertAllowedKeycode(keycode);
    const serial = await resolveTargetSerial(device);
    await runInputCommand(serial, ['keyevent', keycode]);
    return { ok: true, serial, keycode };
  }

  async function deployDebug({ device, autoSnap = true } = {}) {
    if (deployInProgress) throw createCodedError('A build & deploy is already running.', 'BUSY');
    deployInProgress = true;
    try {
      const chosen = await resolveTargetDevice(device);
      const deployCmd = process.execPath;
      const deployArgs = [path.join(paths.repoRoot, 'tools', 'scripts', 'gradle.mjs'), ':app:installDebug'];
      const { stdout, stderr } = await runExec(deployCmd, deployArgs, {
        cwd: paths.repoRoot,
        env: { ...process.env, ANDROID_SERIAL: chosen.serial },
        timeout: 5 * 60 * 1000,
        maxBuffer: 10 * 1024 * 1024,
      });
      lastKnownRouteBySerial.set(chosen.serial, null);
      await runAdb(['-s', chosen.serial, 'shell', 'am', 'start', '-S', '-W', '-n', 'me.fru1t.gitgood/.MainActivity'], { timeout: 15000 });
      store.invalidateSourceCache?.();
      store.setLastTimeMachine(null);
      const outputTail = `${stdout || ''}\n${stderr || ''}`.trim().split(/\r?\n/).slice(-25).join('\n');
      if (autoSnap !== false) {
        await sleep(1400);
        const snapRes = await snapScreen({ device: chosen.serial });
        return { ok: true, serial: chosen.serial, outputTail, snapshot: snapRes.snapshot, imageDataUrl: snapRes.imageDataUrl };
      }
      return { ok: true, serial: chosen.serial, outputTail };
    } finally { deployInProgress = false; }
  }

  return {
    listDevices, resolveTargetSerial, getActiveDisplayInfo, getAdbBinaryPath, getAndroidBinaryPath,
    captureLiveFrame, snapScreen,
    sendTap, sendSwipe, sendText, sendKey, deployDebug, runAdb,
  };
}
