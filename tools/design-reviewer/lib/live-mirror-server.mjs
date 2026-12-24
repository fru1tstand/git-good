/**
 * Loopback WebSocket live device mirroring server (`adb exec-out screenrecord` H.264 + PNG fallback).
 */

import http from 'node:http';
import crypto from 'node:crypto';
import { spawn } from 'node:child_process';
import { AnnexBParser } from './h264-parser.mjs';
import { createLiveInputShell } from './live-input-shell.mjs';
import { acceptWebSocketUpgrade, rejectUpgrade } from './ws-frame.mjs';

export const FRAME_KIND_H264 = 0x01;
export const FRAME_KIND_PNG = 0x02;
export const FRAME_FLAG_KEYFRAME = 0x01;
const FRAME_HEADER_BYTES = 14;
const SAFE_SERIAL_RE = /^[a-zA-Z0-9._:-]{1,128}$/;

export function packMirrorFrame({ kind, flags = 0, width = 0, height = 0, timestampMs = 0, payload }) {
  const body = Buffer.isBuffer(payload) ? payload : Buffer.from(payload || '');
  const header = Buffer.allocUnsafe(FRAME_HEADER_BYTES);
  header[0] = kind & 0xff;
  header[1] = flags & 0xff;
  header.writeUInt32BE(Math.max(0, Math.round(width)) >>> 0, 2);
  header.writeUInt32BE(Math.max(0, Math.round(height)) >>> 0, 6);
  header.writeUInt32BE(Math.max(0, Math.round(timestampMs)) >>> 0, 10);
  return Buffer.concat([header, body]);
}

function tokensEqual(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string') return false;
  const ba = Buffer.from(a, 'utf8');
  const bb = Buffer.from(b, 'utf8');
  return ba.length === bb.length && crypto.timingSafeEqual(ba, bb);
}

export function createLiveMirrorServer({
  adbService,
  spawnFn = spawn,
  displayWatchIntervalMs = 2500,
  pngFallbackIntervalMs = 260,
} = {}) {
  const authToken = crypto.randomBytes(24).toString('hex');
  const sessions = new Map();
  let server = null;
  let boundPort = 0;

  function createDeviceSession(serial) {
    const clients = new Set();
    let mode = 'h264';
    let proc = null;
    let parser = null;
    let displayTimer = null;
    let restartTimer = null;
    let pngLoopRunning = false;
    let stopped = false;
    let startTime = Date.now();
    let useZeroTimeLimit = true;
    let consecutiveH264Failures = 0;
    let receivedAnyH264Frame = false;
    let displayMeta = {
      serial, model: serial, deviceWidth: 0, deviceHeight: 0,
      physicalDisplayId: '', logicalDisplayId: 0, orientation: 0, density: 2.75,
    };
    let lastPngFrame = null;
    const inputShell = createLiveInputShell({
      serial,
      getAdbBinary: () => adbService.getAdbBinaryPath?.() || 'adb',
      getLogicalDisplayId: () => displayMeta.logicalDisplayId || 0,
      spawnFn,
    });

    const broadcastJson = (obj) => {
      for (const c of clients) {
        if (c.conn.isOpen()) c.conn.sendJson(obj);
      }
    };

    const currentMetaPayload = () => ({
      type: 'meta',
      serial,
      model: displayMeta.model || serial,
      deviceWidth: displayMeta.deviceWidth || 0,
      deviceHeight: displayMeta.deviceHeight || 0,
      physicalDisplayId: displayMeta.physicalDisplayId || '',
      logicalDisplayId: displayMeta.logicalDisplayId || 0,
      orientation: displayMeta.orientation || 0,
      density: displayMeta.density || 2.75,
      codec: parser?.codec || null,
      mode,
    });

    const killProc = () => {
      if (restartTimer) { clearTimeout(restartTimer); restartTimer = null; }
      if (parser) { parser.destroy(); parser = null; }
      if (proc) {
        const old = proc;
        proc = null;
        try { old.kill('SIGKILL'); } catch { /* ignore */ }
      }
    };

    async function refreshDisplayMeta() {
      try {
        const [info, devList] = await Promise.all([
          adbService.getActiveDisplayInfo(serial, { fresh: true }),
          adbService.listDevices().catch(() => ({ devices: [] })),
        ]);
        const match = (devList.devices || []).find((d) => d.serial === serial);
        const next = {
          serial,
          model: match?.model || displayMeta.model || serial,
          deviceWidth: info.width || displayMeta.deviceWidth || 0,
          deviceHeight: info.height || displayMeta.deviceHeight || 0,
          physicalDisplayId: info.physicalDisplayId || '',
          logicalDisplayId: info.logicalDisplayId ?? 0,
          orientation: info.orientation ?? 0,
          density: info.density ?? 2.75,
        };
        const changed =
          next.physicalDisplayId !== displayMeta.physicalDisplayId ||
          next.deviceWidth !== displayMeta.deviceWidth ||
          next.deviceHeight !== displayMeta.deviceHeight ||
          next.orientation !== displayMeta.orientation;
        displayMeta = next;
        return changed;
      } catch {
        return false;
      }
    }

    function sendH264Frame({ isKeyframe, data, codec }) {
      receivedAnyH264Frame = true;
      consecutiveH264Failures = 0;
      const packet = packMirrorFrame({
        kind: FRAME_KIND_H264,
        flags: isKeyframe ? FRAME_FLAG_KEYFRAME : 0,
        width: displayMeta.deviceWidth,
        height: displayMeta.deviceHeight,
        timestampMs: Date.now() - startTime,
        payload: data,
      });
      for (const c of clients) {
        if (!c.conn.isOpen()) continue;
        if (c.needsKeyframe && !isKeyframe) continue;
        if (!isKeyframe && c.conn.isBackpressured()) {
          c.needsKeyframe = true;
          continue;
        }
        if (isKeyframe && c.sentCodec !== codec) {
          c.sentCodec = codec;
          c.conn.sendJson(currentMetaPayload());
        }
        c.needsKeyframe = false;
        c.conn.sendBinary(packet);
      }
    }

    async function runPngLoop() {
      if (pngLoopRunning || stopped) return;
      pngLoopRunning = true;
      broadcastJson(currentMetaPayload());
      broadcastJson({ type: 'status', state: 'streaming', mode: 'png' });
      try {
        while (!stopped && mode === 'png' && clients.size > 0) {
          const t0 = Date.now();
          try {
            const frame = await adbService.captureLiveFrame({ device: serial, rawBuffer: true });
            if (frame?.pngBuffer && !stopped && mode === 'png') {
              if (frame.width > 0 && frame.height > 0) {
                if (frame.width !== displayMeta.deviceWidth || frame.height !== displayMeta.deviceHeight) {
                  displayMeta.deviceWidth = frame.width;
                  displayMeta.deviceHeight = frame.height;
                  broadcastJson(currentMetaPayload());
                }
              }
              const packet = packMirrorFrame({
                kind: FRAME_KIND_PNG,
                flags: FRAME_FLAG_KEYFRAME,
                width: displayMeta.deviceWidth || frame.width || 0,
                height: displayMeta.deviceHeight || frame.height || 0,
                timestampMs: Date.now() - startTime,
                payload: frame.pngBuffer,
              });
              lastPngFrame = packet;
              for (const c of clients) {
                if (c.conn.isOpen() && !c.conn.isBackpressured()) c.conn.sendBinary(packet);
              }
            }
          } catch (err) {
            broadcastJson({ type: 'status', state: 'error', message: err?.message || 'Screen capture failed' });
            await new Promise((r) => setTimeout(r, 800));
          }
          const wait = Math.max(40, pngFallbackIntervalMs - (Date.now() - t0));
          await new Promise((r) => setTimeout(r, wait));
        }
      } finally {
        pngLoopRunning = false;
      }
    }

    function switchToPngMode(reason) {
      if (mode === 'png') return;
      mode = 'png';
      killProc();
      broadcastJson({ type: 'status', state: 'streaming', mode: 'png', message: reason || 'PNG stream fallback' });
      void runPngLoop();
    }

    async function startH264Stream() {
      if (stopped || clients.size === 0 || mode !== 'h264') return;
      killProc();
      await refreshDisplayMeta();
      if (stopped || clients.size === 0 || mode !== 'h264') return;

      startTime = Date.now();
      receivedAnyH264Frame = false;
      const adbBin = adbService.getAdbBinaryPath?.() || 'adb';
      const srArgs = [
        '-s', serial, 'exec-out', 'screenrecord',
        '--output-format=h264',
        '--bit-rate=4000000',
        `--time-limit=${useZeroTimeLimit ? '0' : '180'}`,
      ];
      if (displayMeta.physicalDisplayId) {
        srArgs.push(`--display-id=${displayMeta.physicalDisplayId}`);
      }
      srArgs.push('-');

      parser = new AnnexBParser({
        onCodec: () => {
          broadcastJson(currentMetaPayload());
        },
        onFrame: (frame) => sendH264Frame(frame),
      });

      let stderrText = '';
      const child = spawnFn(adbBin, srArgs, { windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] });
      proc = child;
      broadcastJson(currentMetaPayload());
      broadcastJson({ type: 'status', state: 'streaming', mode: 'h264' });

      child.stdout?.on('data', (chunk) => {
        if (proc !== child || stopped) return;
        parser?.push(chunk);
      });
      child.stderr?.on('data', (chunk) => {
        if (stderrText.length < 2048) stderrText += chunk.toString('utf8');
      });
      child.on('error', () => {
        if (proc !== child || stopped) return;
        consecutiveH264Failures += 1;
        switchToPngMode('ADB screenrecord spawn error');
      });
      child.on('close', (code) => {
        if (proc !== child || stopped || clients.size === 0 || mode !== 'h264') return;
        proc = null;
        parser?.flush();
        const elapsed = Date.now() - startTime;
        if (!receivedAnyH264Frame && useZeroTimeLimit && /time-limit|invalid|range/i.test(stderrText)) {
          useZeroTimeLimit = false;
          restartTimer = setTimeout(() => void startH264Stream(), 120);
          return;
        }
        if (!receivedAnyH264Frame) {
          consecutiveH264Failures += 1;
          if (consecutiveH264Failures >= 2 || (code && elapsed < 1500)) {
            switchToPngMode(stderrText.trim() || 'H.264 stream unavailable, using PNG stream');
            return;
          }
        }
        // Clean restart (e.g. 180s cap reached or display mode reset)
        restartTimer = setTimeout(() => void startH264Stream(), 200);
      });
    }

    function ensureDisplayWatcher() {
      if (displayTimer || displayWatchIntervalMs <= 0) return;
      displayTimer = setInterval(async () => {
        if (stopped || clients.size === 0) return;
        const changed = await refreshDisplayMeta();
        if (changed && !stopped && clients.size > 0) {
          broadcastJson(currentMetaPayload());
          if (mode === 'h264') void startH264Stream();
        }
      }, displayWatchIntervalMs);
      displayTimer.unref?.();
    }

    async function handleClientCommand(client, rawText) {
      let msg;
      try { msg = JSON.parse(rawText); } catch { return; }
      if (!msg || typeof msg !== 'object') return;
      try {
        if (msg.type === 'request_png_fallback') {
          switchToPngMode('Client requested PNG stream');
          return;
        }
        if (msg.type === 'touch') {
          inputShell.sendTouch({ action: msg.action, x: msg.x, y: msg.y });
          return;
        }
        if (msg.type === 'scroll') {
          inputShell.sendScroll({ x: msg.x, y: msg.y, deltaY: msg.deltaY });
          return;
        }
        if (msg.type === 'tap') {
          await adbService.sendTap({ device: serial, x: msg.x, y: msg.y });
          return;
        }
        if (msg.type === 'swipe') {
          await adbService.sendSwipe({
            device: serial, x1: msg.x1, y1: msg.y1, x2: msg.x2, y2: msg.y2, durationMs: msg.durationMs,
          });
          return;
        }
        if (msg.type === 'key') {
          inputShell.sendKey({ keycode: msg.keycode });
          return;
        }
        if (msg.type === 'text') {
          inputShell.sendText({ text: msg.text });
        }
      } catch (err) {
        if (client.conn.isOpen()) {
          client.conn.sendJson({ type: 'input_error', message: err?.message || String(err) });
        }
      }
    }

    function addClient(conn, requestedMode) {
      const client = { conn, needsKeyframe: true, sentCodec: null };
      clients.add(client);
      if (requestedMode === 'png' && mode !== 'png') switchToPngMode('PNG mode requested');

      conn.onMessage(({ opcode, data }) => {
        if (opcode === 0x1) void handleClientCommand(client, data.toString('utf8'));
      });
      conn.onClose(() => {
        clients.delete(client);
        if (clients.size === 0) destroy();
      });

      conn.sendJson(currentMetaPayload());
      if (mode === 'h264') {
        if (parser?.lastKeyframe) {
          client.sentCodec = parser.codec;
          client.needsKeyframe = false;
          conn.sendBinary(packMirrorFrame({
            kind: FRAME_KIND_H264,
            flags: FRAME_FLAG_KEYFRAME,
            width: displayMeta.deviceWidth,
            height: displayMeta.deviceHeight,
            timestampMs: Date.now() - startTime,
            payload: parser.lastKeyframe,
          }));
        } else if (!proc) {
          void startH264Stream();
        }
      } else {
        if (lastPngFrame) conn.sendBinary(lastPngFrame);
        void runPngLoop();
      }
      ensureDisplayWatcher();
    }

    function destroy() {
      stopped = true;
      if (displayTimer) { clearInterval(displayTimer); displayTimer = null; }
      inputShell.destroy();
      killProc();
      for (const c of clients) c.conn.close(1001);
      clients.clear();
      sessions.delete(serial);
    }

    return { addClient, destroy, getClientCount: () => clients.size };
  }

  function handleUpgrade(req, socket, head, { requireAuth = true } = {}) {
    const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
    if (reqUrl.pathname !== '/mirror') {
      rejectUpgrade(socket, 404, 'Not Found');
      return;
    }
    if (requireAuth && !tokensEqual(reqUrl.searchParams.get('token') || '', authToken)) {
      rejectUpgrade(socket, 403, 'Forbidden');
      return;
    }
    const serial = reqUrl.searchParams.get('device') || '';
    if (!SAFE_SERIAL_RE.test(serial)) {
      rejectUpgrade(socket, 400, 'Invalid device serial');
      return;
    }
    const requestedMode = reqUrl.searchParams.get('mode') === 'png' ? 'png' : 'h264';
    const conn = acceptWebSocketUpgrade(req, socket, head);
    if (!conn) return;

    let session = sessions.get(serial);
    if (!session) {
      session = createDeviceSession(serial);
      sessions.set(serial, session);
    }
    session.addClient(conn, requestedMode);
  }

  async function start() {
    if (server) return getInfo();
    server = http.createServer((req, res) => {
      const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
      if (req.method === 'GET' && reqUrl.pathname === '/health') {
        res.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
        res.end(JSON.stringify({ ok: true, activeSessions: sessions.size }));
        return;
      }
      res.writeHead(404);
      res.end('Not Found');
    });
    server.on('upgrade', (req, socket, head) => handleUpgrade(req, socket, head, { requireAuth: true }));
    await new Promise((resolve, reject) => {
      server.once('error', reject);
      server.listen(0, '127.0.0.1', () => {
        server.removeListener('error', reject);
        boundPort = server.address().port;
        resolve();
      });
    });
    return getInfo();
  }

  function attachToHttpServer(httpServer, { requireAuth = false } = {}) {
    httpServer.on('upgrade', (req, socket, head) => handleUpgrade(req, socket, head, { requireAuth }));
  }

  function getInfo() {
    if (!boundPort) return null;
    return {
      port: boundPort,
      token: authToken,
      wsOrigin: `ws://127.0.0.1:${boundPort}`,
      httpOrigin: `http://127.0.0.1:${boundPort}`,
      wsUrl: `ws://127.0.0.1:${boundPort}/mirror`,
    };
  }

  async function stop() {
    for (const session of [...sessions.values()]) session.destroy();
    sessions.clear();
    if (server) {
      const target = server;
      server = null;
      boundPort = 0;
      await new Promise((resolve) => target.close(() => resolve()));
    }
  }

  return { start, stop, getInfo, attachToHttpServer, getActiveSessionCount: () => sessions.size };
}
