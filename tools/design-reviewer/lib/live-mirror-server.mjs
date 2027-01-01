/**
 * Loopback WebSocket live device mirroring server:
 *   Tier 1: Android CLI Device Hub (`screen-sharing-agent`) H.264 + low-latency input
 *   Tier 2: Resolution-capped `adb exec-out screenrecord` H.264 + persistent shell input
 *   Tier 3: `adb exec-out screencap -p` PNG loop
 */

import http from 'node:http';
import crypto from 'node:crypto';
import path from 'node:path';
import { spawn } from 'node:child_process';
import {
  computeCappedScreenrecordSize,
  createDeviceHubManager,
  dispatchDeviceHubInput,
  openDeviceHubMirrorSession,
} from './device-hub-bridge.mjs';
import { AnnexBParser } from './h264-parser.mjs';
import { createLiveInputShell } from './live-input-shell.mjs';
import { createLiveMirrorLogger } from './live-mirror-log.mjs';
import { getPaths } from './paths.mjs';
import { acceptWebSocketUpgrade, rejectUpgrade } from './ws-frame.mjs';

export const FRAME_KIND_H264 = 0x01;
export const FRAME_KIND_PNG = 0x02;
export const FRAME_FLAG_KEYFRAME = 0x01;
export const FRAME_FLAG_CONFIG = 0x02;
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

function packH264Flags({ isKeyframe = false, isConfig = false, correction = 0 }) {
  return (
    (isKeyframe ? FRAME_FLAG_KEYFRAME : 0) |
    (isConfig ? FRAME_FLAG_CONFIG : 0) |
    ((correction & 0x03) << 2)
  );
}

function tokensEqual(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string') return false;
  const ba = Buffer.from(a, 'utf8');
  const bb = Buffer.from(b, 'utf8');
  return ba.length === bb.length && crypto.timingSafeEqual(ba, bb);
}

export function createLiveMirrorServer({
  adbService,
  repoRoot,
  logFilePath,
  spawnFn = spawn,
  displayWatchIntervalMs = 2500,
  pngFallbackIntervalMs = 260,
  enableDeviceHub = true,
  deviceHubManager,
  openDeviceHubSessionFn = openDeviceHubMirrorSession,
  resyncCooldownMs = 1500,
  backpressureResyncDelayMs = 1500,
  screenrecordRetryBaseMs = 500,
  screenrecordRetryMaxMs = 5000,
} = {}) {
  const authToken = crypto.randomBytes(24).toString('hex');
  const sessions = new Map();
  const resolvedLogPath = logFilePath !== undefined
    ? logFilePath
    : (repoRoot ? path.join(getPaths(repoRoot).reviewDir, 'live-mirror.log') : null);
  const logger = createLiveMirrorLogger({ logFilePath: resolvedLogPath });
  const hubManager = deviceHubManager || (enableDeviceHub
    ? createDeviceHubManager({
        onLog: (ev, d) => logger.log(ev, { source: 'server', ...d }),
      })
    : null);
  let server = null;
  let boundPort = 0;

  function createDeviceSession(serial) {
    const clients = new Set();
    let mode = 'h264';
    let backend = enableDeviceHub && hubManager ? 'device-hub' : 'screenrecord';
    let deviceHubSession = null;
    let proc = null;
    let parser = null;
    let displayTimer = null;
    let restartTimer = null;
    let deviceHubRetryTimer = null;
    let streamStarting = false;
    let streamGen = 0;
    let pngLoopRunning = false;
    let stopped = false;
    let startTime = Date.now();
    let useZeroTimeLimit = true;
    let useSizeCap = true;
    let consecutiveH264Failures = 0;
    let receivedAnyH264Frame = false;
    let deviceHubRetried = false;
    let degradedReason = '';
    let lastConfigPacket = null;
    let lastKeyframePacket = null;
    let lastPngFrame = null;
    let lastResyncAt = 0;
    let pendingResyncTimer = null;
    let backpressureResyncTimer = null;
    let lastFrameSeq = 0;
    let lastKeyframeFrameSeq = 0;
    let isResyncing = false;
    let hasEverReceivedDeviceHubFrame = false;
    let displayMeta = {
      serial, model: serial, deviceWidth: 0, deviceHeight: 0,
      physicalDisplayId: '', logicalDisplayId: 0, activeDisplayId: 0,
      orientation: 0, orientationCorrection: 0, density: 2.75, codec: null,
    };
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
      orientationCorrection: displayMeta.orientationCorrection || 0,
      density: displayMeta.density || 2.75,
      codec: displayMeta.codec || parser?.codec || null,
      mode,
      backend,
      degradedReason,
    });

    const stopDisplayWatcher = () => {
      if (displayTimer) {
        clearInterval(displayTimer);
        displayTimer = null;
      }
    };

    const stopActiveStream = () => {
      streamGen += 1;
      if (restartTimer) { clearTimeout(restartTimer); restartTimer = null; }
      if (deviceHubRetryTimer) { clearTimeout(deviceHubRetryTimer); deviceHubRetryTimer = null; }
      if (deviceHubSession) {
        const oldHub = deviceHubSession;
        deviceHubSession = null;
        try { oldHub.close(); } catch { /* ignore */ }
      }
      if (parser) { parser.destroy(); parser = null; }
      if (proc) {
        const old = proc;
        proc = null;
        try { old.kill('SIGKILL'); } catch { /* ignore */ }
      }
      streamStarting = false;
    };

    async function refreshDisplayMeta() {
      try {
        const [info, devList] = await Promise.all([
          adbService.getActiveDisplayInfo(serial, { fresh: true }),
          adbService.listDevices().catch(() => ({ devices: [] })),
        ]);
        const match = (devList.devices || []).find((d) => d.serial === serial);
        const next = {
          ...displayMeta,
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

    function sendH264Config(payload, codec, {
      width = displayMeta.deviceWidth,
      height = displayMeta.deviceHeight,
      timestampMs = 0,
      correction = displayMeta.orientationCorrection,
    } = {}) {
      const packet = packMirrorFrame({
        kind: FRAME_KIND_H264,
        flags: packH264Flags({ isConfig: true, correction }),
        width,
        height,
        timestampMs,
        payload,
      });
      lastConfigPacket = packet;
      lastKeyframePacket = null;
      broadcastJson(currentMetaPayload());
      for (const c of clients) {
        if (!c.conn.isOpen()) continue;
        c.sentCodec = codec || displayMeta.codec || null;
        c.conn.sendBinary(packet);
      }
    }

    function sendH264Frame({
      isKeyframe,
      data,
      codec,
      width = displayMeta.deviceWidth,
      height = displayMeta.deviceHeight,
      timestampMs = Date.now() - startTime,
      correction = displayMeta.orientationCorrection,
    }) {
      receivedAnyH264Frame = true;
      consecutiveH264Failures = 0;
      if (backend === 'device-hub') {
        hasEverReceivedDeviceHubFrame = true;
        deviceHubRetried = false;
        if (degradedReason) {
          degradedReason = '';
          broadcastJson(currentMetaPayload());
        }
      }
      lastFrameSeq += 1;
      const packet = packMirrorFrame({
        kind: FRAME_KIND_H264,
        flags: packH264Flags({ isKeyframe, correction }),
        width,
        height,
        timestampMs,
        payload: data,
      });
      if (isKeyframe) {
        lastKeyframePacket = packet;
        lastKeyframeFrameSeq = lastFrameSeq;
        if (backpressureResyncTimer) {
          clearTimeout(backpressureResyncTimer);
          backpressureResyncTimer = null;
        }
      }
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
      if (isKeyframe && isResyncing) {
        isResyncing = false;
        broadcastJson({ type: 'status', state: 'streaming', mode: 'h264', backend });
      }
      const anyNeedsKeyframe = [...clients].some((c) => c.conn.isOpen() && c.needsKeyframe);
      if (anyNeedsKeyframe) {
        if (!backpressureResyncTimer && backpressureResyncDelayMs > 0) {
          backpressureResyncTimer = setTimeout(() => {
            backpressureResyncTimer = null;
            if (stopped || mode !== 'h264') return;
            if ([...clients].some((c) => c.conn.isOpen() && c.needsKeyframe)) {
              requestResync('backpressure_keyframe_timeout');
            }
          }, backpressureResyncDelayMs);
          backpressureResyncTimer.unref?.();
        }
      } else if (backpressureResyncTimer) {
        clearTimeout(backpressureResyncTimer);
        backpressureResyncTimer = null;
      }
    }

    async function runPngLoop() {
      if (pngLoopRunning || stopped) return;
      pngLoopRunning = true;
      broadcastJson(currentMetaPayload());
      broadcastJson({ type: 'status', state: 'streaming', mode: 'png', backend: 'png' });
      try {
        while (!stopped && mode === 'png' && clients.size > 0) {
          const t0 = Date.now();
          try {
            const frame = await adbService.captureLiveFrame({ device: serial, rawBuffer: true, skipDeviceCheck: true });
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
            broadcastJson({ type: 'status', state: 'error', backend: 'png', message: err?.message || 'Screen capture failed' });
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
      backend = 'png';
      degradedReason = reason || 'PNG stream fallback';
      if (pendingResyncTimer) { clearTimeout(pendingResyncTimer); pendingResyncTimer = null; }
      if (backpressureResyncTimer) { clearTimeout(backpressureResyncTimer); backpressureResyncTimer = null; }
      isResyncing = false;
      stopActiveStream();
      ensureDisplayWatcher();
      logger.log('png_fallback_entered', { source: 'server', serial, reason: degradedReason });
      broadcastJson(currentMetaPayload());
      broadcastJson({ type: 'status', state: 'streaming', mode: 'png', backend: 'png', message: degradedReason });
      void runPngLoop();
    }

    function upgradeToH264(reason = 'manual_upgrade') {
      if (stopped || clients.size === 0) return;
      mode = 'h264';
      consecutiveH264Failures = 0;
      deviceHubRetried = false;
      isResyncing = true;
      degradedReason = '';
      if (pendingResyncTimer) { clearTimeout(pendingResyncTimer); pendingResyncTimer = null; }
      if (backpressureResyncTimer) { clearTimeout(backpressureResyncTimer); backpressureResyncTimer = null; }
      stopActiveStream();
      hubManager?.invalidateEndpoint?.(reason);
      for (const c of clients) c.needsKeyframe = true;
      logger.log('h264_upgrade_requested', { source: 'server', serial, reason });
      if (enableDeviceHub && hubManager) {
        void startDeviceHubStream({ isResync: true });
      } else {
        ensureDisplayWatcher();
        void startH264ScreenrecordStream({ isResync: true });
      }
    }

    function requestResync(reason = 'client', { preferDeviceHub = false } = {}) {
      if (stopped || clients.size === 0) return;
      if (mode !== 'h264' || (preferDeviceHub && backend !== 'device-hub' && enableDeviceHub && hubManager)) {
        upgradeToH264(reason);
        return;
      }
      if (streamStarting) return;
      const elapsed = Date.now() - lastResyncAt;
      if (lastResyncAt > 0 && elapsed < resyncCooldownMs) {
        if (!pendingResyncTimer) {
          pendingResyncTimer = setTimeout(() => {
            pendingResyncTimer = null;
            requestResync(reason, { preferDeviceHub });
          }, Math.max(1, resyncCooldownMs - elapsed));
          pendingResyncTimer.unref?.();
        }
        return;
      }
      if (pendingResyncTimer) { clearTimeout(pendingResyncTimer); pendingResyncTimer = null; }
      if (backpressureResyncTimer) { clearTimeout(backpressureResyncTimer); backpressureResyncTimer = null; }
      lastResyncAt = Date.now();
      isResyncing = true;
      for (const c of clients) c.needsKeyframe = true;
      broadcastJson({ type: 'status', state: 'resyncing', mode: 'h264', backend, message: reason });
      if (backend === 'device-hub') {
        void startDeviceHubStream({ isResync: true });
      } else {
        void startH264ScreenrecordStream({ isResync: true });
      }
    }

    function downgradeToScreenrecord(reason) {
      if (stopped || clients.size === 0 || mode !== 'h264') return;
      stopActiveStream();
      backend = 'screenrecord';
      degradedReason = reason || 'Using screenrecord fallback';
      ensureDisplayWatcher();
      broadcastJson(currentMetaPayload());
      broadcastJson({ type: 'status', state: 'streaming', mode: 'h264', backend: 'screenrecord', message: degradedReason });
      void startH264ScreenrecordStream();
    }

    function handleDeviceHubFailure(reason) {
      if (stopped || clients.size === 0 || mode !== 'h264' || backend !== 'device-hub') return;
      logger.log('device_hub_failure', {
        source: 'server',
        serial,
        reason,
        receivedAnyH264Frame,
        deviceHubRetried,
      });
      hubManager?.invalidateEndpoint?.(reason);
      if ((receivedAnyH264Frame || (isResyncing && hasEverReceivedDeviceHubFrame)) && !deviceHubRetried && !/another view/i.test(String(reason || ''))) {
        deviceHubRetried = true;
        stopActiveStream();
        broadcastJson({ type: 'status', state: 'reconnecting', mode: 'h264', backend: 'device-hub', message: reason });
        deviceHubRetryTimer = setTimeout(() => {
          deviceHubRetryTimer = null;
          if (!stopped && clients.size > 0 && mode === 'h264' && backend === 'device-hub') {
            void startDeviceHubStream({ isResync: isResyncing });
          }
        }, 500);
        deviceHubRetryTimer.unref?.();
        return;
      }
      isResyncing = false;
      degradedReason = reason || 'Device Hub unavailable';
      downgradeToScreenrecord(degradedReason);
    }

    async function startDeviceHubStream({ isResync = false } = {}) {
      if (stopped || clients.size === 0 || mode !== 'h264' || !hubManager) return;
      stopActiveStream();
      const myGen = streamGen;
      stopDisplayWatcher();
      backend = 'device-hub';
      streamStarting = true;
      isResyncing = Boolean(isResync);
      startTime = Date.now();
      receivedAnyH264Frame = false;
      lastConfigPacket = null;
      lastKeyframePacket = null;
      lastFrameSeq = 0;
      lastKeyframeFrameSeq = 0;
      broadcastJson(currentMetaPayload());
      broadcastJson({ type: 'status', state: isResync ? 'resyncing' : 'connecting', mode: 'h264', backend: 'device-hub' });

      void adbService.listDevices().then(({ devices }) => {
        const match = (devices || []).find((d) => d.serial === serial);
        if (match?.model && match.model !== displayMeta.model && !stopped && backend === 'device-hub' && myGen === streamGen) {
          displayMeta.model = match.model;
          broadcastJson(currentMetaPayload());
        }
      }).catch(() => {});

      try {
        const endpoint = await hubManager.ensureReady();
        if (myGen !== streamGen || stopped || clients.size === 0 || mode !== 'h264' || backend !== 'device-hub') {
          if (myGen === streamGen) streamStarting = false;
          return;
        }
        let sessionRef = null;
        const isCurrentSession = () => myGen === streamGen && !stopped && backend === 'device-hub' && (!sessionRef || deviceHubSession === sessionRef);
        sessionRef = openDeviceHubSessionFn({
          wsUrl: endpoint.wsUrl,
          serial,
          codec: 'avc',
          onConnected: () => {
            if (!isCurrentSession() || isResyncing) return;
            broadcastJson({ type: 'status', state: 'streaming', mode: 'h264', backend: 'device-hub' });
          },
          onMeta: (msg) => {
            if (!isCurrentSession() || !msg?.codec) return;
            if (displayMeta.codec !== msg.codec) {
              displayMeta.codec = msg.codec;
              broadcastJson(currentMetaPayload());
            }
          },
          onConfig: (pkt) => {
            if (!isCurrentSession()) return;
            displayMeta = {
              ...displayMeta,
              activeDisplayId: pkt.displayId,
              deviceWidth: pkt.width || displayMeta.deviceWidth,
              deviceHeight: pkt.height || displayMeta.deviceHeight,
              orientation: pkt.displayOrientation,
              orientationCorrection: pkt.displayOrientationCorrection,
              codec: pkt.codec || displayMeta.codec,
            };
            sendH264Config(pkt.payload, displayMeta.codec, {
              width: pkt.width,
              height: pkt.height,
              timestampMs: pkt.timestampMs,
              correction: pkt.displayOrientationCorrection,
            });
          },
          onFrame: (pkt) => {
            if (!isCurrentSession()) return;
            const changed =
              pkt.displayId !== displayMeta.activeDisplayId ||
              (pkt.width > 0 && pkt.width !== displayMeta.deviceWidth) ||
              (pkt.height > 0 && pkt.height !== displayMeta.deviceHeight) ||
              pkt.displayOrientation !== displayMeta.orientation ||
              pkt.displayOrientationCorrection !== displayMeta.orientationCorrection;
            if (changed) {
              displayMeta = {
                ...displayMeta,
                activeDisplayId: pkt.displayId,
                deviceWidth: pkt.width || displayMeta.deviceWidth,
                deviceHeight: pkt.height || displayMeta.deviceHeight,
                orientation: pkt.displayOrientation,
                orientationCorrection: pkt.displayOrientationCorrection,
              };
              broadcastJson(currentMetaPayload());
            }
            sendH264Frame({
              isKeyframe: pkt.isKeyframe,
              data: pkt.payload,
              codec: displayMeta.codec,
              width: pkt.width || displayMeta.deviceWidth,
              height: pkt.height || displayMeta.deviceHeight,
              timestampMs: pkt.timestampMs,
              correction: pkt.displayOrientationCorrection,
            });
          },
          onDisconnected: () => {
            if (!isCurrentSession()) return;
            handleDeviceHubFailure('Device Hub disconnected');
          },
          onError: (err) => {
            if (!isCurrentSession()) return;
            handleDeviceHubFailure(err?.message || 'Device Hub stream error');
          },
        });
        if (myGen !== streamGen || stopped || backend !== 'device-hub' || clients.size === 0) {
          try { sessionRef?.close?.(); } catch { /* ignore */ }
          return;
        }
        deviceHubSession = sessionRef;
        streamStarting = false;
      } catch (err) {
        if (myGen !== streamGen) return;
        streamStarting = false;
        handleDeviceHubFailure(err?.message || 'Device Hub unavailable');
      }
    }

    async function startH264ScreenrecordStream({ isResync = false } = {}) {
      if (stopped || clients.size === 0 || mode !== 'h264') return;
      stopActiveStream();
      const myGen = streamGen;
      backend = 'screenrecord';
      streamStarting = true;
      isResyncing = Boolean(isResync);
      ensureDisplayWatcher();
      await refreshDisplayMeta();
      if (myGen !== streamGen || stopped || clients.size === 0 || mode !== 'h264' || backend !== 'screenrecord') {
        if (myGen === streamGen) streamStarting = false;
        return;
      }

      startTime = Date.now();
      receivedAnyH264Frame = false;
      lastConfigPacket = null;
      lastKeyframePacket = null;
      lastFrameSeq = 0;
      lastKeyframeFrameSeq = 0;
      displayMeta.orientationCorrection = 0;
      displayMeta.codec = null;

      const adbBin = adbService.getAdbBinaryPath?.() || 'adb';
      const sizeArg = useSizeCap ? computeCappedScreenrecordSize(displayMeta.deviceWidth, displayMeta.deviceHeight) : null;
      const srArgs = [
        '-s', serial, 'exec-out', 'screenrecord',
        '--output-format=h264',
        '--bit-rate=4000000',
        `--time-limit=${useZeroTimeLimit ? '0' : '180'}`,
      ];
      if (sizeArg) srArgs.push(`--size=${sizeArg}`);
      if (displayMeta.physicalDisplayId) srArgs.push(`--display-id=${displayMeta.physicalDisplayId}`);
      srArgs.push('-');

      parser = new AnnexBParser({
        onCodec: (codec) => {
          displayMeta.codec = codec;
          broadcastJson(currentMetaPayload());
        },
        onConfig: ({ data, codec }) => {
          if (codec) displayMeta.codec = codec;
          sendH264Config(data, displayMeta.codec, {
            timestampMs: Date.now() - startTime,
            correction: 0,
          });
        },
        onFrame: (frame) => sendH264Frame({ ...frame, correction: 0 }),
      });

      let stderrText = '';
      let childHandled = false;
      const child = spawnFn(adbBin, srArgs, { windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'] });
      proc = child;
      streamStarting = false;
      broadcastJson(currentMetaPayload());
      broadcastJson({ type: 'status', state: isResync ? 'resyncing' : 'streaming', mode: 'h264', backend: 'screenrecord', message: degradedReason });

      const scheduleScreenrecordRetry = (delayMs, fn) => {
        if (restartTimer) {
          clearTimeout(restartTimer);
          restartTimer = null;
        }
        restartTimer = setTimeout(() => {
          restartTimer = null;
          fn();
        }, delayMs);
        restartTimer.unref?.();
      };

      const handleScreenrecordTermination = ({ isError = false, code = null, err = null } = {}) => {
        if (childHandled || proc !== child || stopped || clients.size === 0 || mode !== 'h264') return;
        childHandled = true;
        proc = null;
        if (!isError) parser?.flush();
        const elapsedMs = Date.now() - startTime;
        const detail = isError ? (err?.message || 'ADB screenrecord spawn error') : stderrText.trim();
        logger.log(isError ? 'screenrecord_error' : 'screenrecord_exit', {
          source: 'server',
          serial,
          code: isError ? (err?.code || 'SPAWN_ERROR') : code,
          elapsedMs,
          receivedAnyH264Frame,
          stderr: detail,
        });
        if (!isError && !receivedAnyH264Frame && useSizeCap && /size|resolution|invalid/i.test(stderrText)) {
          useSizeCap = false;
          scheduleScreenrecordRetry(120, () => void startH264ScreenrecordStream({ isResync: true }));
          return;
        }
        if (!isError && !receivedAnyH264Frame && useZeroTimeLimit && /time-limit|invalid|range/i.test(stderrText)) {
          useZeroTimeLimit = false;
          scheduleScreenrecordRetry(120, () => void startH264ScreenrecordStream({ isResync: true }));
          return;
        }
        if (!receivedAnyH264Frame || isError) {
          consecutiveH264Failures += 1;
          const delay = Math.min(screenrecordRetryMaxMs, screenrecordRetryBaseMs * (2 ** Math.min(4, consecutiveH264Failures - 1)));
          const statusMsg = detail || 'H.264 screenrecord restarting…';
          degradedReason = statusMsg;
          broadcastJson({ type: 'status', state: 'reconnecting', mode: 'h264', backend: 'screenrecord', message: statusMsg });
          if (consecutiveH264Failures % 3 === 0 && enableDeviceHub && hubManager) {
            deviceHubRetried = false;
            hubManager.invalidateEndpoint?.('screenrecord_periodic_hub_retry');
            scheduleScreenrecordRetry(delay, () => void startDeviceHubStream({ isResync: true }));
          } else {
            scheduleScreenrecordRetry(delay, () => void startH264ScreenrecordStream({ isResync: true }));
          }
          return;
        }
        scheduleScreenrecordRetry(200, () => void startH264ScreenrecordStream({ isResync: true }));
      };

      child.stdout?.on('data', (chunk) => {
        if (proc !== child || stopped) return;
        parser?.push(chunk);
      });
      child.stderr?.on('data', (chunk) => {
        if (stderrText.length < 2048) stderrText += chunk.toString('utf8');
      });
      child.on('error', (err) => handleScreenrecordTermination({ isError: true, err }));
      child.on('close', (code) => handleScreenrecordTermination({ isError: false, code }));
    }

    function ensureDisplayWatcher() {
      if (displayTimer || displayWatchIntervalMs <= 0 || backend === 'device-hub') return;
      displayTimer = setInterval(async () => {
        if (stopped || clients.size === 0 || backend === 'device-hub') return;
        const changed = await refreshDisplayMeta();
        if (changed && !stopped && clients.size > 0 && backend !== 'device-hub') {
          broadcastJson(currentMetaPayload());
          if (mode === 'h264' && backend === 'screenrecord') void startH264ScreenrecordStream();
        }
      }, displayWatchIntervalMs);
      displayTimer.unref?.();
    }

    async function handleClientCommand(client, rawText) {
      let msg;
      try { msg = JSON.parse(rawText); } catch { return; }
      if (!msg || typeof msg !== 'object') return;
      try {
        if (msg.type === 'request_resync') {
          const reason = typeof msg.reason === 'string' && msg.reason.trim()
            ? msg.reason.trim().slice(0, 64)
            : 'client';
          requestResync(reason, { preferDeviceHub: Boolean(msg.preferDeviceHub) });
          return;
        }
        if (msg.type === 'request_upgrade_h264') {
          const reason = typeof msg.reason === 'string' && msg.reason.trim()
            ? msg.reason.trim().slice(0, 64)
            : 'client_upgrade';
          upgradeToH264(reason);
          return;
        }
        if (msg.type === 'request_png_fallback') {
          const reason = typeof msg.reason === 'string' && msg.reason.trim()
            ? msg.reason.trim().slice(0, 120)
            : 'WebCodecs unsupported';
          if (msg.permanent !== true) {
            logger.log('client_png_fallback_ignored', { source: 'server', serial, reason });
            return;
          }
          logger.log('client_png_fallback_requested', { source: 'server', serial, reason });
          switchToPngMode(reason);
          return;
        }
        if (msg.type === 'client_diag') {
          const rawEvent = typeof msg.event === 'string' ? msg.event.trim() : '';
          if (!/^[a-zA-Z0-9_.-]{1,48}$/.test(rawEvent)) return;
          const detail = msg.detail && typeof msg.detail === 'object' && !Array.isArray(msg.detail) ? msg.detail : {};
          logger.log(`client_${rawEvent}`, { ...detail, source: 'client', serial, backend, mode });
          return;
        }
        if (backend === 'device-hub' && deviceHubSession?.isOpen() && ['touch', 'scroll', 'tap', 'key', 'text'].includes(msg.type)) {
          dispatchDeviceHubInput(deviceHubSession, msg, displayMeta);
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
        if (lastConfigPacket) conn.sendBinary(lastConfigPacket);
        if (lastKeyframePacket && lastKeyframeFrameSeq === lastFrameSeq && lastFrameSeq > 0) {
          client.sentCodec = displayMeta.codec || parser?.codec || null;
          client.needsKeyframe = false;
          conn.sendBinary(lastKeyframePacket);
        } else if (deviceHubSession || proc) {
          client.needsKeyframe = true;
          requestResync('new_client_join');
        } else if (!streamStarting && !restartTimer && !deviceHubRetryTimer) {
          if (enableDeviceHub && hubManager) {
            void startDeviceHubStream();
          } else {
            ensureDisplayWatcher();
            void startH264ScreenrecordStream();
          }
        }
      } else {
        if (lastPngFrame) conn.sendBinary(lastPngFrame);
        ensureDisplayWatcher();
        void runPngLoop();
      }
    }

    function destroy({ notifyRestartReason = null } = {}) {
      stopped = true;
      if (notifyRestartReason) {
        broadcastJson({
          type: 'status',
          state: 'restarting',
          mode,
          backend,
          message: notifyRestartReason,
        });
      }
      if (pendingResyncTimer) { clearTimeout(pendingResyncTimer); pendingResyncTimer = null; }
      if (backpressureResyncTimer) { clearTimeout(backpressureResyncTimer); backpressureResyncTimer = null; }
      isResyncing = false;
      stopDisplayWatcher();
      inputShell.destroy();
      stopActiveStream();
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

  function getInfo() {
    if (!boundPort) return null;
    return {
      port: boundPort,
      token: authToken,
      wsOrigin: `ws://127.0.0.1:${boundPort}`,
      httpOrigin: `http://127.0.0.1:${boundPort}`,
      wsUrl: `ws://127.0.0.1:${boundPort}/mirror`,
      logFilePath: logger.logFilePath,
    };
  }

  function stopSessions(reason = 'server_restarting') {
    for (const session of [...sessions.values()]) {
      session.destroy({ notifyRestartReason: reason });
    }
    sessions.clear();
    hubManager?.invalidateEndpoint?.(reason);
  }

  async function stop() {
    for (const session of [...sessions.values()]) session.destroy();
    sessions.clear();
    hubManager?.stop?.();
    if (server) {
      const target = server;
      server = null;
      boundPort = 0;
      await new Promise((resolve) => target.close(() => resolve()));
    }
  }

  return { start, stop, stopSessions, getInfo, getActiveSessionCount: () => sessions.size };
}
