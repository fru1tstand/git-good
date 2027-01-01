/**
 * Live Android device mirror client:
 *   Tier 1: Loopback WebSocket H.264 (Device Hub / capped screenrecord) -> AVCC WebCodecs + rAF coalescing
 *   Tier 2: Loopback WebSocket PNG frames -> createImageBitmap -> <canvas>
 *   Tier 3: MCP `get_live_frame` fallback loop (if WebSocket is unavailable/blocked)
 */

import {
  buildAvcDecoderConfigurationRecord,
  computeOrientedDimensions,
  convertAnnexBToAvcc,
  drawOrientedFrame,
} from './avcc-decoder.js';

const FRAME_KIND_H264 = 0x01;
const FRAME_KIND_PNG = 0x02;
const FRAME_FLAG_KEYFRAME = 0x01;
const FRAME_FLAG_CONFIG = 0x02;
const HEADER_BYTES = 14;
const MAX_PENDING_CHUNKS = 60;
const MAX_FRAME_CORRECTION_ENTRIES = 120;

export function createLiveMirrorClient(ctx, options = {}) {
  const { state, el, callTool, showToast } = ctx;
  const {
    resyncCooldownMs = 1500,
    stallTimeoutMs = 2500,
    resyncTimeoutMs = 8000,
    manualEscalateTimeoutMs = 2500,
    maxResyncAttemptsBeforeReconnect = 2,
    reconnectBackoffBaseMs = 1500,
    reconnectBackoffMaxMs = 5000,
    healthyPaintResetCount = 3,
    WebSocketCtor = globalThis.WebSocket,
    VideoDecoderCtor = globalThis.VideoDecoder,
    EncodedVideoChunkCtor = globalThis.EncodedVideoChunk,
    requestAnimationFrameFn = globalThis.requestAnimationFrame,
    cancelAnimationFrameFn = globalThis.cancelAnimationFrame,
    createImageBitmapFn = globalThis.createImageBitmap,
    reconnectCloseWaitMs = 150,
    getDocumentHiddenFn = () => (typeof document !== 'undefined' && document.visibilityState === 'hidden'),
    visibilityTarget = (typeof document !== 'undefined' ? document : null),
  } = options;
  const WS_OPEN = WebSocketCtor?.OPEN ?? 1;
  const WS_CONNECTING = WebSocketCtor?.CONNECTING ?? 0;
  const canvas = el.liveCanvas;
  const ctx2d = canvas.getContext('2d');

  let activeSerial = '';
  let activeWsUrl = '';
  let activeToken = '';
  let ws = null;
  let decoder = null;
  let configureSeq = 0;
  let configuringPromise = null;
  let configuringKey = null;
  let configuredAvccKey = null;
  let lastSps = null;
  let lastPps = null;
  let pendingChunks = [];
  const frameCorrectionMap = new Map();
  let pendingVideoFrame = null;
  let rafId = null;

  let waitingForKeyframe = true;
  let recoveryInFlight = false;
  let consecutiveRecoveryFailures = 0;
  let paintedSinceRecovery = 0;
  let lastClientResyncSentAt = 0;
  let stallTimer = null;
  let manualResyncPending = false;
  let manualResyncTimer = null;
  let reconnectOpenTimer = null;
  let pendingCloseFinish = null;
  let frozen = false;
  let reconnectTimer = null;
  let connectGuardTimer = null;
  let mcpFallbackActive = false;
  let mcpPollTimer = null;
  let pngDecodeBusy = false;
  let pendingPngBlob = null;
  let connectionSeq = 0;
  let permanentPngOnly = !VideoDecoderCtor || !EncodedVideoChunkCtor;
  let needsResyncOnVisible = false;
  let recoveryFailureTimestamps = [];
  const reportedDegradedReasons = new Set();
  let suspendedForRestart = false;
  let destroyed = false;

  const frameTimes = [];
  let lastFpsReportAt = 0;
  let fpsDecayTimer = null;

  function sendDiag(event, detail = {}) {
    if (!ws || ws.readyState !== WS_OPEN) return;
    try {
      ws.send(JSON.stringify({ type: 'client_diag', event, detail }));
    } catch { /* ignore */ }
  }

  function isDeviceOnline() {
    if (typeof ctx.hasOnlineDevice === 'function') return ctx.hasOnlineDevice();
    return Boolean(
      state.selectedDevice &&
      state.devices?.some((d) => d.serial === state.selectedDevice && d.state === 'device'),
    );
  }

  function maybeReportMirrorIssue({ reason, detail } = {}) {
    if (destroyed || suspendedForRestart || getDocumentHiddenFn() || !isDeviceOnline()) return;
    if (/another view/i.test(String(detail || ''))) return;
    ctx.reportMirrorIssue?.({
      reason,
      backend: state.liveMeta.backend,
      mode: state.liveMeta.mode,
      detail,
    });
  }

  function updateMeta(patch) {
    Object.assign(state.liveMeta, patch);
    ctx.renderLiveStatus?.();
  }

  function resizeCanvasIfNeeded(w, h) {
    if (!w || !h) return;
    if (canvas.width !== w || canvas.height !== h) {
      canvas.width = w;
      canvas.height = h;
      ctx.syncFrameBounds?.();
    }
  }

  function stopFpsMeter() {
    clearTimeout(fpsDecayTimer);
    fpsDecayTimer = null;
    frameTimes.length = 0;
    lastFpsReportAt = 0;
  }

  function recordPaintedFrame() {
    const now = performance.now();
    frameTimes.push(now);
    const cutoff = now - 1000;
    while (frameTimes.length > 0 && frameTimes[0] < cutoff) frameTimes.shift();
    if (now - lastFpsReportAt >= 500 || !state.liveMeta.hasFrame) {
      lastFpsReportAt = now;
      updateMeta({ fps: frameTimes.length });
    }
    clearTimeout(fpsDecayTimer);
    fpsDecayTimer = setTimeout(() => {
      fpsDecayTimer = null;
      frameTimes.length = 0;
      if (state.liveMeta.fps !== 0) updateMeta({ fps: 0 });
    }, 1500);
  }

  function clearStallWatchdog() {
    if (stallTimer !== null) {
      clearTimeout(stallTimer);
      stallTimer = null;
    }
  }

  function clearManualResyncTimer() {
    if (manualResyncTimer !== null) {
      clearTimeout(manualResyncTimer);
      manualResyncTimer = null;
    }
  }

  function clearPendingVideoFrame() {
    if (rafId !== null) {
      cancelAnimationFrameFn(rafId);
      rafId = null;
    }
    if (pendingVideoFrame) {
      try { pendingVideoFrame.frame.close(); } catch { /* ignore */ }
      pendingVideoFrame = null;
    }
  }

  function markFramePainted() {
    clearStallWatchdog();
    clearManualResyncTimer();
    manualResyncPending = false;
    recoveryInFlight = false;
    paintedSinceRecovery += 1;
    if (paintedSinceRecovery >= healthyPaintResetCount) {
      consecutiveRecoveryFailures = 0;
      recoveryFailureTimestamps = [];
    }
    const isHealthyDeviceHub =
      state.liveMeta.mode === 'h264' &&
      state.liveMeta.backend === 'device-hub' &&
      state.liveMeta.transport === 'ws';
    if (isHealthyDeviceHub) {
      reportedDegradedReasons.clear();
      if (paintedSinceRecovery >= healthyPaintResetCount) {
        ctx.clearAutoMirrorIssue?.();
        ctx.resetMirrorIssueDismissal?.();
      }
    }
    const patch = {};
    if (!state.liveMeta.hasFrame) patch.hasFrame = true;
    if (state.liveMeta.state !== 'streaming') patch.state = 'streaming';
    if (state.liveMeta.statusMessage) patch.statusMessage = '';
    if (isHealthyDeviceHub && (state.liveMeta.degradedReason || state.liveMeta.lastError)) {
      patch.degradedReason = '';
      patch.lastError = '';
    }
    if (Object.keys(patch).length > 0) {
      updateMeta(patch);
    }
  }

  function paintPendingFrame() {
    rafId = null;
    const item = pendingVideoFrame;
    pendingVideoFrame = null;
    if (!item) return;
    try {
      if (frozen) return;
      const frameW = item.frame.displayWidth || item.frame.codedWidth;
      const frameH = item.frame.displayHeight || item.frame.codedHeight;
      if (!frameW || !frameH) return;
      const { width: drawW, height: drawH } = computeOrientedDimensions(frameW, frameH, item.correction);
      resizeCanvasIfNeeded(drawW, drawH);
      drawOrientedFrame(ctx2d, item.frame, frameW, frameH, item.correction);
      recordPaintedFrame();
      markFramePainted();
    } finally {
      try { item.frame.close(); } catch { /* ignore */ }
    }
  }

  function closeDecoder() {
    configureSeq += 1;
    configuringPromise = null;
    configuringKey = null;
    configuredAvccKey = null;
    pendingChunks = [];
    frameCorrectionMap.clear();
    clearPendingVideoFrame();
    if (decoder) {
      try { if (decoder.state !== 'closed') decoder.close(); } catch { /* ignore */ }
      decoder = null;
    }
    waitingForKeyframe = true;
  }

  function requestPngFallback(reason, { permanent = true } = {}) {
    if (!permanent) return;
    permanentPngOnly = true;
    clearStallWatchdog();
    clearManualResyncTimer();
    manualResyncPending = false;
    recoveryInFlight = false;
    closeDecoder();
    if (ws && ws.readyState === WS_OPEN) {
      try {
        ws.send(JSON.stringify({ type: 'request_png_fallback', permanent: true, reason }));
      } catch { /* ignore */ }
    }
    updateMeta({
      mode: 'png',
      backend: 'png',
      statusMessage: reason || '',
      degradedReason: reason || 'WebCodecs unsupported',
      lastError: reason || '',
    });
    maybeReportMirrorIssue({ reason: 'png_permanent_fallback', detail: reason || 'WebCodecs unsupported' });
  }

  function sendResyncMessage(reason, { bypassCooldown = false } = {}) {
    if (!ws || ws.readyState !== WS_OPEN) return false;
    const now = Date.now();
    if (!bypassCooldown && lastClientResyncSentAt > 0 && now - lastClientResyncSentAt < resyncCooldownMs) {
      return false;
    }
    lastClientResyncSentAt = now;
    try {
      ws.send(JSON.stringify({ type: 'request_resync', reason }));
      return true;
    } catch {
      return false;
    }
  }

  function armStallWatchdog(reason, timeoutMs = stallTimeoutMs) {
    if (destroyed || suspendedForRestart || frozen || manualResyncPending || stallTimer !== null || getDocumentHiddenFn()) return;
    if (!ws || ws.readyState !== WS_OPEN || state.liveMeta.mode !== 'h264') return;
    stallTimer = setTimeout(() => {
      stallTimer = null;
      if (destroyed || suspendedForRestart || frozen || manualResyncPending || getDocumentHiddenFn()) return;
      if (!ws || ws.readyState !== WS_OPEN || state.liveMeta.mode !== 'h264') return;
      recoveryInFlight = false;
      triggerRecovery(reason || 'resync_timeout');
    }, timeoutMs);
  }

  function triggerRecovery(reason = 'decode_error') {
    if (destroyed || suspendedForRestart || frozen || mcpFallbackActive || !activeSerial) return;
    if (state.liveMeta.mode && state.liveMeta.mode !== 'h264') return;
    if (recoveryInFlight) return;
    if (getDocumentHiddenFn()) {
      needsResyncOnVisible = true;
      recoveryInFlight = false;
      clearStallWatchdog();
      sendDiag('hidden_recovery_deferred', { reason });
      return;
    }

    consecutiveRecoveryFailures += 1;
    paintedSinceRecovery = 0;
    sendDiag('recovery_triggered', { reason, attempt: consecutiveRecoveryFailures });

    if (consecutiveRecoveryFailures <= maxResyncAttemptsBeforeReconnect) {
      recoveryInFlight = true;
      waitingForKeyframe = true;
      clearStallWatchdog();
      if (!configuringPromise && (!decoder || decoder.state !== 'configured') && lastSps && lastPps) {
        void configureDecoderWithAvcc(lastSps, lastPps);
      }
      sendResyncMessage(reason);
      updateMeta({ state: 'resyncing', statusMessage: reason, lastError: reason });
      armStallWatchdog('resync_timeout', resyncTimeoutMs);
      return;
    }

    const now = Date.now();
    recoveryFailureTimestamps = recoveryFailureTimestamps.filter((t) => now - t < 60_000);
    recoveryFailureTimestamps.push(now);
    if (recoveryFailureTimestamps.length >= 3) {
      maybeReportMirrorIssue({
        reason: 'repeated_recovery_failures',
        detail: `${reason} (${recoveryFailureTimestamps.length} failures in 60s)`,
      });
    }

    const reconnectAttempt = consecutiveRecoveryFailures - maxResyncAttemptsBeforeReconnect;
    recoveryInFlight = true;
    clearStallWatchdog();
    if (reconnectAttempt <= 1) {
      void connect(activeSerial, { force: true, preserveEscalation: true });
      return;
    }
    const delay = Math.min(
      reconnectBackoffMaxMs,
      reconnectBackoffBaseMs * (2 ** Math.min(3, reconnectAttempt - 2)),
    );
    const targetSerial = activeSerial;
    updateMeta({ state: 'reconnecting', statusMessage: reason, lastError: reason });
    clearTimeout(reconnectTimer);
    reconnectTimer = setTimeout(() => {
      reconnectTimer = null;
      if (!destroyed && activeSerial === targetSerial && state.selectedDevice === targetSerial) {
        void connect(targetSerial, { force: true, preserveEscalation: true });
      }
    }, delay);
  }

  function submitChunk({ type, timestampUs, data, correction }) {
    if (!decoder || decoder.state !== 'configured') {
      if (!configuringPromise && !recoveryInFlight) {
        closeDecoder();
        triggerRecovery('decoder_not_configured');
      }
      return;
    }
    if (waitingForKeyframe && type !== 'key') return;
    if (type !== 'key' && decoder.decodeQueueSize > 30) {
      waitingForKeyframe = true;
      triggerRecovery('queue_overflow');
      return;
    }
    try {
      if (frameCorrectionMap.size >= MAX_FRAME_CORRECTION_ENTRIES) {
        const oldest = frameCorrectionMap.keys().next().value;
        frameCorrectionMap.delete(oldest);
      }
      frameCorrectionMap.set(timestampUs, correction);
      decoder.decode(new EncodedVideoChunkCtor({ type, timestamp: timestampUs, data }));
      if (type === 'key') waitingForKeyframe = false;
    } catch {
      frameCorrectionMap.delete(timestampUs);
      waitingForKeyframe = true;
      if (!decoder || decoder.state !== 'configured') closeDecoder();
      triggerRecovery('decode_throw');
    }
  }

  function configureDecoderWithAvcc(sps, pps) {
    if (!VideoDecoderCtor || !EncodedVideoChunkCtor) {
      requestPngFallback('WebCodecs unavailable', { permanent: true });
      return null;
    }
    const avcc = buildAvcDecoderConfigurationRecord(sps, pps);
    if (!avcc) return null;
    if (configuredAvccKey === avcc.key && decoder && decoder.state === 'configured') {
      return Promise.resolve(true);
    }
    if (configuringKey === avcc.key && configuringPromise) {
      return configuringPromise;
    }

    closeDecoder();
    const seq = configureSeq;
    configuringKey = avcc.key;

    const promise = (async () => {
      try {
        const support = await VideoDecoderCtor.isConfigSupported({
          codec: avcc.codec,
          description: avcc.description,
          optimizeForLatency: true,
        });
        if (seq !== configureSeq) return false;
        if (!support.supported) {
          requestPngFallback(`Codec ${avcc.codec} unsupported`, { permanent: true });
          return false;
        }
        const nextDecoder = new VideoDecoderCtor({
          output: (frame) => {
            clearStallWatchdog();
            const correction = frameCorrectionMap.get(frame.timestamp) ?? (state.liveMeta.orientationCorrection ?? 0);
            frameCorrectionMap.delete(frame.timestamp);
            if (pendingVideoFrame) {
              try { pendingVideoFrame.frame.close(); } catch { /* ignore */ }
            }
            pendingVideoFrame = { frame, correction };
            if (!frozen && !getDocumentHiddenFn() && rafId === null) {
              rafId = requestAnimationFrameFn(paintPendingFrame);
            }
          },
          error: () => {
            if (seq !== configureSeq) return;
            closeDecoder();
            recoveryInFlight = false;
            triggerRecovery('decode_error');
          },
        });
        nextDecoder.configure({
          codec: avcc.codec,
          description: avcc.description,
          optimizeForLatency: true,
        });
        if (seq !== configureSeq) {
          try { if (nextDecoder.state !== 'closed') nextDecoder.close(); } catch { /* ignore */ }
          return false;
        }
        decoder = nextDecoder;
        configuredAvccKey = avcc.key;
        configuringKey = null;
        configuringPromise = null;
        waitingForKeyframe = true;
        updateMeta({ codec: avcc.codec });

        const queued = pendingChunks;
        pendingChunks = [];
        for (const chunk of queued) {
          submitChunk(chunk);
        }
        return true;
      } catch (err) {
        if (seq === configureSeq) {
          configuringKey = null;
          configuringPromise = null;
          sendDiag('decoder_init_error', { message: err?.message || 'Decoder init failed' });
          triggerRecovery('decoder_init_error');
        }
        return false;
      }
    })();

    configuringPromise = promise;
    return promise;
  }

  async function drainPngQueue() {
    if (frozen || pngDecodeBusy) return;
    pngDecodeBusy = true;
    try {
      while (pendingPngBlob && !frozen) {
        const blob = pendingPngBlob;
        pendingPngBlob = null;
        const bmp = await createImageBitmapFn(blob);
        try {
          if (!frozen) {
            resizeCanvasIfNeeded(bmp.width, bmp.height);
            ctx2d.drawImage(bmp, 0, 0, canvas.width, canvas.height);
            recordPaintedFrame();
            markFramePainted();
          }
        } finally {
          bmp.close?.();
        }
      }
    } catch { /* ignore transient decode errors */ }
    finally {
      pngDecodeBusy = false;
    }
  }

  function drawPngBytes(uint8) {
    pendingPngBlob = new Blob([uint8], { type: 'image/png' });
    if (frozen || pngDecodeBusy) return;
    void drainPngQueue();
  }

  function handleBinaryPacket(arrayBuffer) {
    if (arrayBuffer.byteLength <= HEADER_BYTES) return;
    const view = new DataView(arrayBuffer);
    const kind = view.getUint8(0);
    const flags = view.getUint8(1);
    const devW = view.getUint32(2, false);
    const devH = view.getUint32(6, false);
    const tsMs = view.getUint32(10, false);

    const metaPatch = {};
    if (devW > 0 && devH > 0 && (devW !== state.liveMeta.deviceWidth || devH !== state.liveMeta.deviceHeight)) {
      metaPatch.deviceWidth = devW;
      metaPatch.deviceHeight = devH;
    }
    const correction = (flags >> 2) & 0x03;
    if (kind === FRAME_KIND_H264 && correction !== (state.liveMeta.orientationCorrection ?? 0)) {
      metaPatch.orientationCorrection = correction;
    }
    if (Object.keys(metaPatch).length > 0) updateMeta(metaPatch);

    const payload = new Uint8Array(arrayBuffer, HEADER_BYTES);
    if (kind === FRAME_KIND_PNG) {
      drawPngBytes(payload);
      return;
    }
    if (kind !== FRAME_KIND_H264) return;

    const isConfig = (flags & FRAME_FLAG_CONFIG) !== 0;
    const isKeyframeFlag = (flags & FRAME_FLAG_KEYFRAME) !== 0;
    const { avccData, isKey, sps, pps } = convertAnnexBToAvcc(payload);

    if (sps && pps) {
      lastSps = new Uint8Array(sps);
      lastPps = new Uint8Array(pps);
      void configureDecoderWithAvcc(lastSps, lastPps);
    }
    if (isConfig || avccData.byteLength === 0) return;

    const chunk = {
      type: (isKey || isKeyframeFlag) ? 'key' : 'delta',
      timestampUs: tsMs * 1000,
      data: avccData,
      correction,
    };

    if (configuringPromise) {
      if (chunk.type === 'key') {
        pendingChunks = [chunk];
      } else if (pendingChunks.length > 0 && pendingChunks[0].type === 'key' && pendingChunks.length < MAX_PENDING_CHUNKS) {
        pendingChunks.push(chunk);
      }
      return;
    }

    if (decoder && decoder.state === 'configured') {
      submitChunk(chunk);
    } else if (!configuringPromise) {
      triggerRecovery('decoder_closed');
    }

    if (!frozen && !manualResyncPending && !recoveryInFlight) {
      armStallWatchdog(waitingForKeyframe ? 'waiting_for_keyframe' : 'packet_without_paint');
    }
  }

  function stopMcpFallback() {
    mcpFallbackActive = false;
    clearTimeout(mcpPollTimer);
    mcpPollTimer = null;
  }

  function startMcpFallback(serial, seq, reason = 'WebSocket mirror unavailable') {
    if (mcpFallbackActive || seq !== connectionSeq || serial !== activeSerial) return;
    mcpFallbackActive = true;
    updateMeta({
      transport: 'mcp',
      mode: 'png',
      backend: 'png',
      state: 'streaming',
      degradedReason: reason,
      lastError: reason,
    });
    maybeReportMirrorIssue({ reason: 'mcp_fallback', detail: reason });

    const tick = async () => {
      if (!mcpFallbackActive || seq !== connectionSeq || serial !== activeSerial) return;
      const shouldFetch =
        !frozen && state.viewMode === 'live' && !state.capturingSnapshot &&
        !state.deploying && !state.timeMachineBusy && state.inFlight < 4 &&
        (window.innerWidth >= 960 || state.compactTab === 'phone');
      if (shouldFetch) {
        try {
          const res = await callTool('get_live_frame', { device: serial });
          if (res?.dataUrl && !frozen && seq === connectionSeq) {
            const img = new Image();
            img.src = res.dataUrl;
            await new Promise((resolve, reject) => { img.onload = resolve; img.onerror = reject; });
            if (!frozen && seq === connectionSeq) {
              resizeCanvasIfNeeded(img.naturalWidth, img.naturalHeight);
              ctx2d.drawImage(img, 0, 0, canvas.width, canvas.height);
              recordPaintedFrame();
              updateMeta({
                deviceWidth: res.width || img.naturalWidth,
                deviceHeight: res.height || img.naturalHeight,
                hasFrame: true,
                state: 'streaming',
              });
            }
          }
        } catch (err) {
          updateMeta({ state: 'error', statusMessage: err?.message || 'Frame capture failed' });
        }
      }
      if (mcpFallbackActive && seq === connectionSeq) {
        mcpPollTimer = setTimeout(tick, 350);
      }
    };
    void tick();
  }

  function disconnect({ clearCanvas = false, preserveEscalation = false } = {}) {
    connectionSeq += 1;
    clearTimeout(reconnectTimer);
    clearTimeout(connectGuardTimer);
    clearStallWatchdog();
    clearManualResyncTimer();
    pendingCloseFinish?.();
    pendingCloseFinish = null;
    if (reconnectOpenTimer !== null) {
      clearTimeout(reconnectOpenTimer);
      reconnectOpenTimer = null;
    }
    reconnectTimer = null;
    connectGuardTimer = null;
    manualResyncPending = false;
    recoveryInFlight = false;
    paintedSinceRecovery = 0;
    if (!preserveEscalation) {
      consecutiveRecoveryFailures = 0;
      recoveryFailureTimestamps = [];
      reportedDegradedReasons.clear();
      needsResyncOnVisible = false;
      permanentPngOnly = !VideoDecoderCtor || !EncodedVideoChunkCtor;
    }
    stopMcpFallback();
    stopFpsMeter();
    let closePromise = Promise.resolve();
    if (ws) {
      const old = ws;
      ws = null;
      old.onopen = null;
      old.onmessage = null;
      old.onerror = null;
      old.onclose = null;
      const needsWait = old.readyState === WS_OPEN || old.readyState === WS_CONNECTING;
      if (needsWait) {
        closePromise = new Promise((resolve) => {
          let settled = false;
          const finish = () => {
            if (settled) return;
            settled = true;
            if (pendingCloseFinish === finish) pendingCloseFinish = null;
            if (reconnectOpenTimer !== null) {
              clearTimeout(reconnectOpenTimer);
              reconnectOpenTimer = null;
            }
            old.removeEventListener?.('close', finish);
            resolve();
          };
          pendingCloseFinish = finish;
          old.addEventListener?.('close', finish, { once: true });
          reconnectOpenTimer = setTimeout(finish, reconnectCloseWaitMs);
        });
      }
      try { old.close(); } catch { /* ignore */ }
    }
    closeDecoder();
    lastSps = null;
    lastPps = null;
    pendingPngBlob = null;
    activeSerial = '';
    activeWsUrl = '';
    activeToken = '';
    if (clearCanvas && canvas.width && canvas.height) {
      ctx2d.clearRect(0, 0, canvas.width, canvas.height);
    }
    const metaReset = {
      state: 'idle',
      hasFrame: false,
      statusMessage: '',
      backend: '',
      fps: 0,
      orientationCorrection: 0,
      mode: '',
      transport: '',
      codec: null,
    };
    if (!preserveEscalation) {
      metaReset.degradedReason = '';
      metaReset.lastError = '';
    }
    updateMeta(metaReset);
    return closePromise;
  }

  function connect(serial, { force = false, preserveEscalation = false } = {}) {
    if (destroyed || suspendedForRestart) return Promise.resolve();
    if (!serial) {
      return disconnect({ clearCanvas: true, preserveEscalation: false });
    }
    const mirror = state.liveMirrorInfo;
    const endpointChanged = Boolean(mirror?.wsUrl && (mirror.wsUrl !== activeWsUrl || mirror.token !== activeToken));
    if (!force && !endpointChanged && serial === activeSerial && (ws?.readyState === WS_OPEN || ws?.readyState === WS_CONNECTING || mcpFallbackActive)) {
      return Promise.resolve();
    }
    const prevSocketOpen = Boolean(ws && (ws.readyState === WS_OPEN || ws.readyState === WS_CONNECTING));
    const closePromise = disconnect({ clearCanvas: serial !== activeSerial, preserveEscalation });
    activeSerial = serial;
    const seq = connectionSeq;
    const devObj = state.devices.find((d) => d.serial === serial);
    updateMeta({
      serial,
      model: devObj?.model || serial,
      state: 'connecting',
      hasFrame: false,
      statusMessage: '',
      backend: '',
      fps: 0,
      orientationCorrection: 0,
    });

    if (!mirror?.available || !mirror.wsUrl || !mirror.token) {
      startMcpFallback(serial, seq, 'WebSocket mirror info unavailable');
      return Promise.resolve();
    }

    const openSocket = () => {
      if (seq !== connectionSeq || destroyed || suspendedForRestart) return;
      const wantPng = permanentPngOnly || !VideoDecoderCtor || !EncodedVideoChunkCtor;
      const url = `${mirror.wsUrl}?device=${encodeURIComponent(serial)}&token=${encodeURIComponent(mirror.token)}${wantPng ? '&mode=png' : ''}`;
      let opened = false;
      let serverRestarting = false;

      try {
        activeWsUrl = mirror.wsUrl;
        activeToken = mirror.token;
        const sock = new WebSocketCtor(url);
        sock.binaryType = 'arraybuffer';
        ws = sock;

        connectGuardTimer = setTimeout(() => {
          if (!opened && seq === connectionSeq) {
            try { sock.close(); } catch { /* ignore */ }
            startMcpFallback(serial, seq, 'WebSocket mirror handshake timed out');
          }
        }, 3000);

        sock.onopen = () => {
          if (seq !== connectionSeq) { sock.close(); return; }
          opened = true;
          clearTimeout(connectGuardTimer);
          updateMeta({ transport: 'ws', mode: wantPng ? 'png' : 'h264', state: 'connecting' });
        };

        sock.onmessage = (evt) => {
          if (seq !== connectionSeq) return;
          if (typeof evt.data === 'string') {
            let msg;
            try { msg = JSON.parse(evt.data); } catch { return; }
            if (msg.type === 'meta') {
              const metaPatch = {
                model: msg.model || state.liveMeta.model,
                deviceWidth: msg.deviceWidth || state.liveMeta.deviceWidth,
                deviceHeight: msg.deviceHeight || state.liveMeta.deviceHeight,
                codec: msg.codec || state.liveMeta.codec,
                mode: msg.mode || state.liveMeta.mode,
                backend: msg.backend || state.liveMeta.backend,
                orientationCorrection: Number.isInteger(msg.orientationCorrection)
                  ? msg.orientationCorrection
                  : (state.liveMeta.orientationCorrection ?? 0),
              };
              if (typeof msg.degradedReason === 'string' && msg.degradedReason) {
                metaPatch.degradedReason = msg.degradedReason;
              }
              updateMeta(metaPatch);
            } else if (msg.type === 'status') {
              const nextState = msg.state || 'streaming';
              if (nextState === 'restarting') {
                serverRestarting = true;
                updateMeta({
                  state: 'restarting',
                  statusMessage: msg.message || 'Restarting plugin…',
                });
                return;
              }
              const nextBackend = msg.backend || state.liveMeta.backend;
              const nextMode = msg.mode || state.liveMeta.mode;
              const isDegradedBackend = nextBackend === 'screenrecord' || nextMode === 'png' || nextBackend === 'png';
              const patch = {
                mode: nextMode,
                backend: nextBackend,
              };
              if (isDegradedBackend && msg.message) {
                patch.degradedReason = msg.message;
                patch.lastError = msg.message;
              }
              if (!(nextState === 'streaming' && (manualResyncPending || recoveryInFlight))) {
                patch.state = nextState;
                patch.statusMessage = msg.message || '';
              }
              updateMeta(patch);
              if (
                nextBackend === 'screenrecord' &&
                nextState !== 'reconnecting' &&
                nextState !== 'resyncing' &&
                msg.message &&
                !/another view/i.test(msg.message)
              ) {
                const sig = `screenrecord|${msg.message}`;
                if (!reportedDegradedReasons.has(sig)) {
                  reportedDegradedReasons.add(sig);
                  maybeReportMirrorIssue({ reason: 'device_hub_degraded', detail: msg.message });
                }
              }
            } else if (msg.type === 'input_error' && msg.message) {
              showToast(msg.message, 'error');
            }
            return;
          }
          if (evt.data instanceof ArrayBuffer) {
            handleBinaryPacket(evt.data);
          }
        };

        sock.onerror = () => {
          if (seq !== connectionSeq) return;
          if (!opened) {
            clearTimeout(connectGuardTimer);
            startMcpFallback(serial, seq, 'WebSocket mirror connection error');
          }
        };

        sock.onclose = () => {
          if (seq !== connectionSeq || ws !== sock) return;
          ws = null;
          clearTimeout(connectGuardTimer);
          clearStallWatchdog();
          clearManualResyncTimer();
          manualResyncPending = false;
          recoveryInFlight = false;
          if (suspendedForRestart || serverRestarting) {
            if (serverRestarting && !suspendedForRestart) {
              updateMeta({
                state: 'restarting',
                statusMessage: state.liveMeta.statusMessage || 'Restarting plugin…',
              });
            }
            return;
          }
          if (!opened) {
            startMcpFallback(serial, seq, 'WebSocket mirror closed before opening');
            return;
          }
          updateMeta({ state: 'reconnecting' });
          reconnectTimer = setTimeout(() => {
            if (!destroyed && !suspendedForRestart && seq === connectionSeq && activeSerial === serial && state.selectedDevice === serial) {
              void connect(serial, { force: true, preserveEscalation: true });
            }
          }, reconnectBackoffBaseMs);
        };
      } catch {
        startMcpFallback(serial, seq, 'WebSocket mirror initialization failed');
      }
    };

    if (prevSocketOpen) {
      return closePromise.then(() => {
        if (seq !== connectionSeq || destroyed) return;
        openSocket();
      });
    }
    openSocket();
    return Promise.resolve();
  }

  function setFrozen(nextFrozen) {
    frozen = Boolean(nextFrozen);
    if (frozen) {
      if (rafId !== null) {
        cancelAnimationFrameFn(rafId);
        rafId = null;
      }
      clearStallWatchdog();
      return;
    }
    if (pendingVideoFrame) {
      paintPendingFrame();
    }
    if (pendingPngBlob && !pngDecodeBusy) {
      void drainPngQueue();
    }
    if (ws && ws.readyState === WS_OPEN && state.liveMeta.mode === 'h264') {
      if (!configuringPromise && (!decoder || decoder.state !== 'configured')) {
        triggerRecovery('decoder_missing_on_unfreeze');
      } else if (waitingForKeyframe) {
        armStallWatchdog('waiting_for_keyframe');
      }
    }
  }

  function resync({ reason = 'manual', forceDeviceHub = false } = {}) {
    if (destroyed || suspendedForRestart || frozen) return;
    if (!activeSerial) {
      if (state.selectedDevice) {
        void connect(state.selectedDevice, { force: true });
      }
      return;
    }
    if (permanentPngOnly) {
      void connect(activeSerial, { force: true, preserveEscalation: true });
      return;
    }
    if (mcpFallbackActive || !ws || ws.readyState !== WS_OPEN) {
      void connect(activeSerial, { force: true });
      return;
    }
    if (manualResyncPending) {
      manualResyncPending = false;
      clearManualResyncTimer();
      void connect(activeSerial, { force: true });
      return;
    }

    const wantUpgrade = forceDeviceHub || state.liveMeta.mode !== 'h264' || state.liveMeta.backend !== 'device-hub';
    clearStallWatchdog();
    manualResyncPending = true;
    recoveryInFlight = false;
    paintedSinceRecovery = 0;

    closeDecoder();
    if (lastSps && lastPps) {
      void configureDecoderWithAvcc(lastSps, lastPps);
    }
    waitingForKeyframe = true;

    if (wantUpgrade) {
      try {
        ws.send(JSON.stringify({ type: 'request_upgrade_h264', reason }));
      } catch {
        manualResyncPending = false;
        void connect(activeSerial, { force: true });
        return;
      }
    } else {
      sendResyncMessage(reason, { bypassCooldown: true });
    }
    updateMeta({
      state: 'resyncing',
      statusMessage: wantUpgrade ? 'Upgrading to Device Hub H.264…' : 'Resyncing live stream…',
    });

    clearManualResyncTimer();
    manualResyncTimer = setTimeout(() => {
      manualResyncTimer = null;
      if (!manualResyncPending || frozen || destroyed) return;
      manualResyncPending = false;
      if (getDocumentHiddenFn()) {
        needsResyncOnVisible = true;
        return;
      }
      void connect(activeSerial, { force: true });
    }, manualEscalateTimeoutMs);
  }

  function onVisibilityChange() {
    if (destroyed || suspendedForRestart) return;
    if (getDocumentHiddenFn()) {
      clearStallWatchdog();
      if (rafId !== null) {
        cancelAnimationFrameFn(rafId);
        rafId = null;
      }
      return;
    }
    if (frozen || !activeSerial) return;
    if (pendingVideoFrame) {
      paintPendingFrame();
    }
    if (needsResyncOnVisible) {
      needsResyncOnVisible = false;
      resync({ reason: 'visibility_resume' });
      return;
    }
    if (
      !permanentPngOnly &&
      ws?.readyState === WS_OPEN &&
      state.liveMeta.mode === 'h264' &&
      state.liveMeta.backend === 'screenrecord' &&
      !/another view/i.test(state.liveMeta.degradedReason || '')
    ) {
      try {
        ws.send(JSON.stringify({ type: 'request_upgrade_h264', reason: 'visibility_upgrade' }));
      } catch { /* ignore */ }
    }
  }
  visibilityTarget?.addEventListener?.('visibilitychange', onVisibilityChange);

  function suspendForRestart() {
    if (destroyed) return Promise.resolve();
    suspendedForRestart = true;
    const closePromise = disconnect({ clearCanvas: false, preserveEscalation: false });
    updateMeta({ state: 'restarting', statusMessage: 'Restarting plugin…' });
    return closePromise;
  }

  function resumeAfterRestart({ serial = state.selectedDevice, force = true } = {}) {
    suspendedForRestart = false;
    if (destroyed) return Promise.resolve();
    if (serial && isDeviceOnline()) {
      return connect(serial, { force });
    }
    updateMeta({ state: 'idle', statusMessage: '' });
    return Promise.resolve();
  }

  function destroy() {
    if (destroyed) return Promise.resolve();
    destroyed = true;
    suspendedForRestart = false;
    visibilityTarget?.removeEventListener?.('visibilitychange', onVisibilityChange);
    return disconnect({ clearCanvas: false, preserveEscalation: false });
  }

  function isWsOpen() {
    return Boolean(ws && ws.readyState === WS_OPEN);
  }

  async function sendCommand(cmd) {
    if (!state.selectedDevice) return;
    if (isWsOpen()) {
      ws.send(JSON.stringify(cmd));
      return;
    }
    if (cmd.type === 'tap') {
      await callTool('send_tap', { device: state.selectedDevice, x: cmd.x, y: cmd.y });
    } else if (cmd.type === 'swipe') {
      await callTool('send_swipe', {
        device: state.selectedDevice, x1: cmd.x1, y1: cmd.y1, x2: cmd.x2, y2: cmd.y2, durationMs: cmd.durationMs,
      });
    } else if (cmd.type === 'key') {
      await callTool('send_key', { device: state.selectedDevice, keycode: cmd.keycode });
    } else if (cmd.type === 'text') {
      await callTool('send_text', { device: state.selectedDevice, text: cmd.text });
    }
  }

  return {
    connect,
    disconnect,
    suspendForRestart,
    resumeAfterRestart,
    destroy,
    setFrozen,
    resync,
    isWsOpen,
    sendCommand,
    getActiveSerial: () => activeSerial,
  };
}
