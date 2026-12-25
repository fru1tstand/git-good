/**
 * Hybrid Android CLI Device Hub (`screen-sharing-agent`) lifecycle, binary packet
 * parser, `/mirror/ws` client, orientation-aware input mapper, and size-cap helpers.
 */

import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import { spawn, spawnSync } from 'node:child_process';
import { extractAvcCodecFromSps, findStartCode } from './h264-parser.mjs';
import { assertAllowedKeycode } from './route-catalog.mjs';

const IS_WIN = process.platform === 'win32';
const LISTENING_RE = /Device Hub listening on http:\/\/localhost:(\d+)/g;
const ACTION_TO_INT = Object.freeze({ DOWN: 0, UP: 1, MOVE: 2, CANCEL: 3 });

export const KEYCODE_TO_ANDROID_INT = Object.freeze({
  KEYCODE_HOME: 3,
  KEYCODE_BACK: 4,
  KEYCODE_VOLUME_UP: 24,
  KEYCODE_VOLUME_DOWN: 25,
  KEYCODE_TAB: 61,
  KEYCODE_ENTER: 66,
  KEYCODE_DEL: 67,
  KEYCODE_ESCAPE: 111,
  KEYCODE_APP_SWITCH: 187,
});

function defaultLogPaths() {
  const home = os.homedir();
  return [
    path.join(home, '.gemini', 'antigravity', 'sidecar_data', 'android-cli-plugin', 'device-hub', 'logs', 'sidecar.log'),
    path.join(home, '.gemini', 'jetski', 'sidecar_data', 'android-cli', 'device-hub', 'logs', 'sidecar.log'),
    path.join(home, '.gemini', 'jetski', 'sidecar_data', 'android-cli-plugin', 'device-hub', 'logs', 'sidecar.log'),
  ];
}

function toBuffer(input) {
  if (Buffer.isBuffer(input)) return input;
  if (ArrayBuffer.isView(input)) return Buffer.from(input.buffer, input.byteOffset, input.byteLength);
  if (input instanceof ArrayBuffer) return Buffer.from(input);
  return null;
}

export function parseDeviceHubVideoPacket(arrayBufferOrBuffer) {
  const buf = toBuffer(arrayBufferOrBuffer);
  if (!buf || buf.byteLength < 44) return null;
  const view = new DataView(buf.buffer, buf.byteOffset, buf.byteLength);
  const displayId = view.getInt32(0, true);
  const width = view.getInt32(4, true);
  const height = view.getInt32(8, true);
  const displayOrientation = view.getUint8(12);
  const displayOrientationCorrection = view.getUint8(13);
  const flags = view.getUint16(14, true);
  const bitRate = view.getInt32(16, true);
  const frameNumber = view.getInt32(20, true);
  const originationTimestampUs = view.getBigInt64(24, true);
  const presentationTimestampUs = view.getBigInt64(32, true);
  const packetSize = view.getInt32(40, true);

  const safeSize = Math.max(0, Math.min(packetSize, buf.byteLength - 44));
  const payload = buf.subarray(44, 44 + safeSize);
  const isConfig = presentationTimestampUs === 0n;

  let isKeyframe = false;
  let codec = null;
  let pos = findStartCode(payload, 0);
  while (pos) {
    const nalStart = pos.index + pos.length;
    const next = findStartCode(payload, nalStart);
    const nalEnd = next ? next.index : payload.length;
    if (nalStart < nalEnd) {
      const nalBody = payload.subarray(nalStart, nalEnd);
      const nalType = nalBody[0] & 0x1f;
      if (nalType === 7 && !codec) codec = extractAvcCodecFromSps(nalBody);
      else if (nalType === 5) isKeyframe = true;
    }
    pos = next;
  }

  return {
    displayId,
    width,
    height,
    displayOrientation,
    displayOrientationCorrection,
    flags,
    bitRate,
    frameNumber,
    originationTimestampUs,
    presentationTimestampUs,
    packetSize,
    payload,
    isConfig,
    isKeyframe,
    codec,
    timestampMs: Number(presentationTimestampUs / 1000n) >>> 0,
  };
}

export function mapCanvasPointToDevice({ nx, ny, width, height, orientation = 0, correction = 0 }) {
  const cx = Math.max(0, Math.min(1, Number(nx) || 0));
  const cy = Math.max(0, Math.min(1, Number(ny) || 0));
  const l = ((Math.trunc(orientation || 0) % 4) + 4) % 4;
  const c = ((Math.trunc(correction || 0) % 4) + 4) % 4;
  const w = Math.max(0, Math.trunc(width || 0));
  const h = Math.max(0, Math.trunc(height || 0));

  if (c === 0 && l === 1) return { x: Math.floor((1 - cy) * w), y: Math.floor(cx * h) };
  if (c === 0 && l === 3) return { x: Math.floor(cy * w), y: Math.floor((1 - cx) * h) };
  switch (l) {
    case 1: return { x: Math.floor(cy * w), y: Math.floor((1 - cx) * h) };
    case 2: return { x: Math.floor((1 - cx) * w), y: Math.floor((1 - cy) * h) };
    case 3: return { x: Math.floor((1 - cy) * w), y: Math.floor(cx * h) };
    default: return { x: Math.floor(cx * w), y: Math.floor(cy * h) };
  }
}

export function computeCappedScreenrecordSize(width, height, maxEdge = 1280) {
  const w = Number(width) || 0;
  const h = Number(height) || 0;
  if (w <= 0 || h <= 0 || Math.max(w, h) <= maxEdge) return null;
  const scale = maxEdge / Math.max(w, h);
  const round16 = (v) => Math.max(256, Math.round((v * scale) / 16) * 16);
  return `${round16(w)}x${round16(h)}`;
}

function resolveMotionPoint(msg, displayMeta) {
  const w = displayMeta.deviceWidth || 0;
  const h = displayMeta.deviceHeight || 0;
  const orientation = displayMeta.orientation || 0;
  const correction = displayMeta.orientationCorrection || 0;

  if (Number.isFinite(msg.nx) && Number.isFinite(msg.ny)) {
    return mapCanvasPointToDevice({ nx: msg.nx, ny: msg.ny, width: w, height: h, orientation, correction });
  }
  if (w <= 0 || h <= 0) {
    return { x: Math.max(0, Math.round(Number(msg.x) || 0)), y: Math.max(0, Math.round(Number(msg.y) || 0)) };
  }
  const cNorm = ((Math.trunc(correction) % 4) + 4) % 4;
  const orientedW = cNorm % 2 !== 0 ? h : w;
  const orientedH = cNorm % 2 !== 0 ? w : h;
  return mapCanvasPointToDevice({
    nx: (Number(msg.x) || 0) / Math.max(1, orientedW),
    ny: (Number(msg.y) || 0) / Math.max(1, orientedH),
    width: w,
    height: h,
    orientation,
    correction,
  });
}

export function dispatchDeviceHubInput(session, msg, displayMeta = {}) {
  if (!session || !session.isOpen?.() || !msg || typeof msg !== 'object') return false;
  const displayId = Number.isInteger(displayMeta.activeDisplayId) ? displayMeta.activeDisplayId : 0;

  if (msg.type === 'touch') {
    const action = ACTION_TO_INT[String(msg.action || '').toUpperCase()];
    if (action === undefined) return false;
    const pt = resolveMotionPoint(msg, displayMeta);
    return session.sendJson({ type: 'motion', x: pt.x, y: pt.y, action, displayId, isMouse: false });
  }
  if (msg.type === 'tap') {
    const pt = resolveMotionPoint(msg, displayMeta);
    session.sendJson({ type: 'motion', x: pt.x, y: pt.y, action: 0, displayId, isMouse: false });
    return session.sendJson({ type: 'motion', x: pt.x, y: pt.y, action: 1, displayId, isMouse: false });
  }
  if (msg.type === 'scroll') {
    const deltaY = Number(msg.deltaY) || 0;
    const deltaX = Number(msg.deltaX) || 0;
    if (deltaY === 0 && deltaX === 0) return false;
    const deltaMode = Number(msg.deltaMode) || 0;
    const norm = (d) => (deltaMode === 1 ? d / 3 : deltaMode === 2 ? d : d / 100);
    const corr = ((Math.trunc(displayMeta.orientationCorrection || 0) % 4) + 4) % 4;
    const sign = corr === 2 ? -1 : 1;
    const pt = resolveMotionPoint(msg, displayMeta);
    return session.sendJson({
      type: 'scroll',
      x: pt.x,
      y: pt.y,
      vScroll: -norm(deltaY) * sign,
      hScroll: norm(deltaX) * sign,
      displayId,
    });
  }
  if (msg.type === 'key') {
    assertAllowedKeycode(msg.keycode);
    const keyCode = KEYCODE_TO_ANDROID_INT[msg.keycode];
    session.sendJson({ type: 'key', keyCode, action: 0, metaState: 0, displayId });
    return session.sendJson({ type: 'key', keyCode, action: 1, metaState: 0, displayId });
  }
  if (msg.type === 'text') {
    if (typeof msg.text !== 'string' || msg.text.length < 1 || msg.text.length > 256 || /[\r\n\0]/.test(msg.text)) {
      throw new Error('text must be 1..256 characters with no newlines or null bytes');
    }
    return session.sendJson({ type: 'text', text: msg.text });
  }
  return false;
}

function readLastListeningPort(filePath) {
  try {
    if (!fs.existsSync(filePath)) return null;
    const size = fs.statSync(filePath).size;
    if (size <= 0) return null;
    const readLen = Math.min(size, 16384);
    const buf = Buffer.allocUnsafe(readLen);
    const fd = fs.openSync(filePath, 'r');
    try {
      fs.readSync(fd, buf, 0, readLen, size - readLen);
    } finally {
      fs.closeSync(fd);
    }
    const text = buf.toString('utf8');
    let lastPort = null;
    LISTENING_RE.lastIndex = 0;
    for (const m of text.matchAll(LISTENING_RE)) {
      const p = Number(m[1]);
      if (Number.isInteger(p) && p > 0 && p < 65536) lastPort = p;
    }
    return lastPort;
  } catch {
    return null;
  }
}

async function allocateFreeLoopbackPort() {
  return new Promise((resolve, reject) => {
    const srv = net.createServer();
    srv.unref();
    srv.once('error', reject);
    srv.listen(0, '127.0.0.1', () => {
      const port = srv.address()?.port || 0;
      srv.close((err) => (err ? reject(err) : resolve(port)));
    });
  });
}

export function createDeviceHubManager({
  getAndroidBinary = () => (IS_WIN ? 'android.exe' : 'android'),
  fetchFn = globalThis.fetch,
  spawnFn = spawn,
  spawnSyncFn = spawnSync,
  logPaths,
  healthTimeoutMs = 1500,
  spawnTimeoutMs = 12_000,
} = {}) {
  const candidateLogs = Array.isArray(logPaths) ? logPaths : defaultLogPaths();
  let activeEndpoint = null;
  let startingPromise = null;
  let ownedChild = null;

  function killOwnedChildSync() {
    process.off('exit', killOwnedChildSync);
    const child = ownedChild;
    ownedChild = null;
    if (!child?.pid) return;
    if (IS_WIN) {
      try {
        spawnSyncFn('taskkill', ['/PID', String(child.pid), '/T', '/F'], { windowsHide: true, stdio: 'ignore' });
      } catch { /* ignore */ }
    } else {
      try { process.kill(-child.pid, 'SIGTERM'); }
      catch {
        try { child.kill?.('SIGTERM'); } catch { /* ignore */ }
      }
    }
  }

  async function probeHealth(port) {
    if (!port || typeof fetchFn !== 'function') return false;
    try {
      const res = await fetchFn(`http://127.0.0.1:${port}/api/status`, {
        signal: AbortSignal.timeout(healthTimeoutMs),
      });
      if (!res?.ok) return false;
      const body = await res.json();
      return body?.status === 'ok';
    } catch {
      return false;
    }
  }

  async function spawnPrivateSidecar() {
    const requestedPort = await allocateFreeLoopbackPort();
    const bin = getAndroidBinary();
    const child = spawnFn(bin, ['sidecar', 'run', 'device-hub'], {
      windowsHide: true,
      detached: !IS_WIN,
      stdio: ['ignore', 'pipe', 'pipe'],
      env: {
        ...process.env,
        ANDROID_CLI_SIDECAR: '1',
        ANTIGRAVITY_SIDECAR_WEB_PORT: String(requestedPort),
      },
    });
    ownedChild = child;
    process.once('exit', killOwnedChildSync);

    return new Promise((resolve, reject) => {
      let settled = false;
      let listenedPort = 0;
      let outputTail = '';
      let probing = false;

      const finish = (err, endpoint) => {
        if (settled) return;
        settled = true;
        clearTimeout(timer);
        if (err) {
          killOwnedChildSync();
          reject(err);
        } else {
          resolve(endpoint);
        }
      };

      const timer = setTimeout(() => {
        finish(new Error(`Device Hub sidecar startup timed out after ${spawnTimeoutMs}ms${outputTail ? `: ${outputTail.slice(-300)}` : ''}`));
      }, spawnTimeoutMs);
      timer.unref?.();

      const onOutput = (chunk) => {
        const text = chunk.toString('utf8');
        outputTail = (outputTail + text).slice(-2048);
        LISTENING_RE.lastIndex = 0;
        for (const m of text.matchAll(LISTENING_RE)) {
          const p = Number(m[1]);
          if (Number.isInteger(p) && p > 0) listenedPort = p;
        }
        if (listenedPort && !probing && !settled) {
          probing = true;
          void (async () => {
            for (let i = 0; i < 6 && !settled; i += 1) {
              if (await probeHealth(listenedPort)) {
                finish(null, { port: listenedPort, wsUrl: `ws://127.0.0.1:${listenedPort}/mirror/ws`, owned: true });
                return;
              }
              await new Promise((r) => setTimeout(r, 150));
            }
            probing = false;
          })();
        }
      };

      child.stdout?.on('data', onOutput);
      child.stderr?.on('data', onOutput);
      child.on('error', (err) => finish(err));
      child.on('exit', (code) => {
        if (ownedChild === child) {
          ownedChild = null;
          process.off('exit', killOwnedChildSync);
        }
        if (!settled) {
          finish(new Error(`Device Hub sidecar exited (${code})${outputTail ? `: ${outputTail.trim().slice(-300)}` : ''}`));
        }
      });
    });
  }

  async function ensureReady({ forcePrivate = false } = {}) {
    if (activeEndpoint && (!forcePrivate || activeEndpoint.owned) && await probeHealth(activeEndpoint.port)) {
      return activeEndpoint;
    }
    activeEndpoint = null;
    if (startingPromise) return startingPromise;

    startingPromise = (async () => {
      if (!forcePrivate) {
        for (const logPath of candidateLogs) {
          const port = readLastListeningPort(logPath);
          if (port && await probeHealth(port)) {
            activeEndpoint = { port, wsUrl: `ws://127.0.0.1:${port}/mirror/ws`, owned: false };
            return activeEndpoint;
          }
        }
      }
      activeEndpoint = await spawnPrivateSidecar();
      return activeEndpoint;
    })();

    try {
      return await startingPromise;
    } finally {
      startingPromise = null;
    }
  }

  function stop() {
    killOwnedChildSync();
    activeEndpoint = null;
  }

  return { ensureReady, stop, killOwnedChildSync };
}

export function openDeviceHubMirrorSession({
  wsUrl,
  serial,
  codec = 'avc',
  WebSocketCtor = globalThis.WebSocket,
  handshakeTimeoutMs = 6000,
  onConnected,
  onMeta,
  onConfig,
  onFrame,
  onDisconnected,
  onError,
} = {}) {
  const ws = new WebSocketCtor(wsUrl);
  ws.binaryType = 'arraybuffer';
  let closedByCaller = false;
  let settledHandshake = false;
  let notifiedClose = false;
  let handshakeTimer = null;

  const clearHandshakeTimer = () => {
    if (handshakeTimer) {
      clearTimeout(handshakeTimer);
      handshakeTimer = null;
    }
  };

  handshakeTimer = setTimeout(() => {
    handshakeTimer = null;
    if (settledHandshake || closedByCaller) return;
    notifiedClose = true;
    try { ws.close(); } catch { /* ignore */ }
    onError?.(new Error('Device Hub handshake timed out'));
  }, handshakeTimeoutMs);
  handshakeTimer.unref?.();

  const onOpen = () => {
    if (closedByCaller) return;
    ws.send(JSON.stringify({ type: 'connect', serial, codec }));
  };

  const onMessage = (evt) => {
    if (closedByCaller) return;
    if (typeof evt.data === 'string') {
      let msg;
      try { msg = JSON.parse(evt.data); } catch { return; }
      if (!msg || typeof msg !== 'object') return;
      if (msg.type === 'connected') {
        if (!settledHandshake) {
          settledHandshake = true;
          clearHandshakeTimer();
        }
        onConnected?.();
      } else if (msg.type === 'codec') {
        onMeta?.(msg);
      } else if (msg.type === 'disconnected') {
        notifiedClose = true;
        clearHandshakeTimer();
        onDisconnected?.();
      } else if (msg.type === 'error') {
        notifiedClose = true;
        clearHandshakeTimer();
        onError?.(new Error(msg.message || 'Device Hub error'));
      }
      return;
    }

    const pkt = parseDeviceHubVideoPacket(evt.data);
    if (!pkt) return;
    if (!settledHandshake) {
      settledHandshake = true;
      clearHandshakeTimer();
      onConnected?.();
    }
    if (pkt.isConfig) onConfig?.(pkt);
    else onFrame?.(pkt);
  };

  const onWsError = (evt) => {
    clearHandshakeTimer();
    if (closedByCaller || notifiedClose) return;
    notifiedClose = true;
    onError?.(evt?.error instanceof Error ? evt.error : new Error(evt?.message || 'Device Hub WebSocket error'));
  };

  const onWsClose = () => {
    clearHandshakeTimer();
    if (closedByCaller || notifiedClose) return;
    notifiedClose = true;
    if (!settledHandshake) onError?.(new Error('Device Hub connection closed before handshake'));
    else onDisconnected?.();
  };

  if (typeof ws.addEventListener === 'function') {
    ws.addEventListener('open', onOpen);
    ws.addEventListener('message', onMessage);
    ws.addEventListener('error', onWsError);
    ws.addEventListener('close', onWsClose);
  } else {
    ws.onopen = onOpen;
    ws.onmessage = onMessage;
    ws.onerror = onWsError;
    ws.onclose = onWsClose;
  }

  return {
    isOpen: () => !closedByCaller && ws.readyState === 1,
    sendJson: (obj) => {
      if (closedByCaller || ws.readyState !== 1) return false;
      ws.send(JSON.stringify(obj));
      return true;
    },
    close: () => {
      closedByCaller = true;
      clearHandshakeTimer();
      try { ws.close(); } catch { /* ignore */ }
    },
  };
}
