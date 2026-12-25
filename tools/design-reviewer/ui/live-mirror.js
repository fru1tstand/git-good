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

export function createLiveMirrorClient(ctx) {
  const { state, el, callTool, showToast } = ctx;
  const canvas = el.liveCanvas;
  const ctx2d = canvas.getContext('2d');

  let activeSerial = '';
  let ws = null;
  let decoder = null;
  let configureSeq = 0;
  let configuringPromise = null;
  let configuringKey = null;
  let configuredAvccKey = null;
  let pendingChunks = [];
  const frameCorrectionMap = new Map();
  let pendingVideoFrame = null;
  let rafId = null;

  let waitingForKeyframe = true;
  let h264ErrorCount = 0;
  let frozen = false;
  let reconnectTimer = null;
  let connectGuardTimer = null;
  let mcpFallbackActive = false;
  let mcpPollTimer = null;
  let pngDecodeBusy = false;
  let pendingPngBlob = null;
  let connectionSeq = 0;

  const frameTimes = [];
  let lastFpsReportAt = 0;
  let fpsDecayTimer = null;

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

  function clearPendingVideoFrame() {
    if (rafId !== null) {
      cancelAnimationFrame(rafId);
      rafId = null;
    }
    if (pendingVideoFrame) {
      try { pendingVideoFrame.frame.close(); } catch { /* ignore */ }
      pendingVideoFrame = null;
    }
  }

  function paintPendingFrame() {
    rafId = null;
    const item = pendingVideoFrame;
    pendingVideoFrame = null;
    if (!item) return;
    try {
      if (frozen) return;
      h264ErrorCount = 0;
      const frameW = item.frame.displayWidth || item.frame.codedWidth;
      const frameH = item.frame.displayHeight || item.frame.codedHeight;
      if (!frameW || !frameH) return;
      const { width: drawW, height: drawH } = computeOrientedDimensions(frameW, frameH, item.correction);
      resizeCanvasIfNeeded(drawW, drawH);
      drawOrientedFrame(ctx2d, item.frame, frameW, frameH, item.correction);
      recordPaintedFrame();
      if (!state.liveMeta.hasFrame || state.liveMeta.state !== 'streaming') {
        updateMeta({ hasFrame: true, state: 'streaming' });
      }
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

  function requestPngFallback(reason) {
    closeDecoder();
    if (ws && ws.readyState === WebSocket.OPEN) {
      try { ws.send(JSON.stringify({ type: 'request_png_fallback' })); } catch { /* ignore */ }
      updateMeta({ mode: 'png', backend: 'png', statusMessage: reason || '' });
    }
  }

  function submitChunk({ type, timestampUs, data, correction }) {
    if (!decoder || decoder.state !== 'configured') return;
    if (waitingForKeyframe && type !== 'key') return;
    if (type !== 'key' && decoder.decodeQueueSize > 30) {
      waitingForKeyframe = true;
      return;
    }
    try {
      if (frameCorrectionMap.size >= MAX_FRAME_CORRECTION_ENTRIES) {
        const oldest = frameCorrectionMap.keys().next().value;
        frameCorrectionMap.delete(oldest);
      }
      frameCorrectionMap.set(timestampUs, correction);
      decoder.decode(new EncodedVideoChunk({ type, timestamp: timestampUs, data }));
      if (type === 'key') waitingForKeyframe = false;
    } catch {
      frameCorrectionMap.delete(timestampUs);
      waitingForKeyframe = true;
    }
  }

  function configureDecoderWithAvcc(sps, pps) {
    if (typeof VideoDecoder === 'undefined' || typeof EncodedVideoChunk === 'undefined') {
      requestPngFallback('WebCodecs unavailable');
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
        const support = await VideoDecoder.isConfigSupported({
          codec: avcc.codec,
          description: avcc.description,
          optimizeForLatency: true,
        });
        if (seq !== configureSeq) return false;
        if (!support.supported) {
          requestPngFallback(`Codec ${avcc.codec} unsupported`);
          return false;
        }
        const nextDecoder = new VideoDecoder({
          output: (frame) => {
            const correction = frameCorrectionMap.get(frame.timestamp) ?? (state.liveMeta.orientationCorrection ?? 0);
            frameCorrectionMap.delete(frame.timestamp);
            if (frozen) {
              frame.close();
              return;
            }
            if (pendingVideoFrame) {
              try { pendingVideoFrame.frame.close(); } catch { /* ignore */ }
            }
            pendingVideoFrame = { frame, correction };
            if (rafId === null) {
              rafId = requestAnimationFrame(paintPendingFrame);
            }
          },
          error: () => {
            if (seq !== configureSeq) return;
            h264ErrorCount += 1;
            closeDecoder();
            if (h264ErrorCount >= 2) {
              requestPngFallback('Video decode error');
            }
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
      } catch {
        if (seq === configureSeq) {
          configuringKey = null;
          configuringPromise = null;
          requestPngFallback('Decoder init failed');
        }
        return false;
      }
    })();

    configuringPromise = promise;
    return promise;
  }

  async function drawPngBytes(uint8) {
    if (frozen) return;
    pendingPngBlob = new Blob([uint8], { type: 'image/png' });
    if (pngDecodeBusy) return;
    pngDecodeBusy = true;
    try {
      while (pendingPngBlob && !frozen) {
        const blob = pendingPngBlob;
        pendingPngBlob = null;
        const bmp = await createImageBitmap(blob);
        try {
          if (!frozen) {
            resizeCanvasIfNeeded(bmp.width, bmp.height);
            ctx2d.drawImage(bmp, 0, 0, canvas.width, canvas.height);
            recordPaintedFrame();
            if (!state.liveMeta.hasFrame || state.liveMeta.state !== 'streaming') {
              updateMeta({ hasFrame: true, state: 'streaming' });
            }
          }
        } finally {
          bmp.close();
        }
      }
    } catch { /* ignore transient decode errors */ }
    finally {
      pngDecodeBusy = false;
    }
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
      void drawPngBytes(payload);
      return;
    }
    if (kind !== FRAME_KIND_H264) return;

    const isConfig = (flags & FRAME_FLAG_CONFIG) !== 0;
    const isKeyframeFlag = (flags & FRAME_FLAG_KEYFRAME) !== 0;
    const { avccData, isKey, sps, pps } = convertAnnexBToAvcc(payload);

    if (sps && pps) {
      void configureDecoderWithAvcc(sps, pps);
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
    }
  }

  function stopMcpFallback() {
    mcpFallbackActive = false;
    clearTimeout(mcpPollTimer);
    mcpPollTimer = null;
  }

  function startMcpFallback(serial, seq) {
    if (mcpFallbackActive || seq !== connectionSeq || serial !== activeSerial) return;
    mcpFallbackActive = true;
    updateMeta({ transport: 'mcp', mode: 'png', backend: 'png', state: 'streaming' });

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

  function disconnect({ clearCanvas = false } = {}) {
    connectionSeq += 1;
    clearTimeout(reconnectTimer);
    clearTimeout(connectGuardTimer);
    reconnectTimer = null;
    connectGuardTimer = null;
    stopMcpFallback();
    stopFpsMeter();
    if (ws) {
      const old = ws;
      ws = null;
      old.onopen = null;
      old.onmessage = null;
      old.onerror = null;
      old.onclose = null;
      try { old.close(); } catch { /* ignore */ }
    }
    closeDecoder();
    activeSerial = '';
    if (clearCanvas && canvas.width && canvas.height) {
      ctx2d.clearRect(0, 0, canvas.width, canvas.height);
    }
    updateMeta({
      state: 'idle',
      hasFrame: false,
      statusMessage: '',
      backend: '',
      fps: 0,
      orientationCorrection: 0,
      mode: '',
      transport: '',
      codec: null,
    });
  }

  function connect(serial, { force = false } = {}) {
    if (!serial) {
      disconnect({ clearCanvas: true });
      return;
    }
    if (!force && serial === activeSerial && (ws?.readyState === WebSocket.OPEN || ws?.readyState === WebSocket.CONNECTING || mcpFallbackActive)) {
      return;
    }
    disconnect({ clearCanvas: serial !== activeSerial });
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

    const mirror = state.liveMirrorInfo;
    if (!mirror?.available || !mirror.wsUrl || !mirror.token) {
      startMcpFallback(serial, seq);
      return;
    }

    const wantPng = typeof VideoDecoder === 'undefined';
    const url = `${mirror.wsUrl}?device=${encodeURIComponent(serial)}&token=${encodeURIComponent(mirror.token)}${wantPng ? '&mode=png' : ''}`;
    let opened = false;

    try {
      const sock = new WebSocket(url);
      sock.binaryType = 'arraybuffer';
      ws = sock;

      connectGuardTimer = setTimeout(() => {
        if (!opened && seq === connectionSeq) {
          try { sock.close(); } catch { /* ignore */ }
          startMcpFallback(serial, seq);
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
            updateMeta({
              model: msg.model || state.liveMeta.model,
              deviceWidth: msg.deviceWidth || state.liveMeta.deviceWidth,
              deviceHeight: msg.deviceHeight || state.liveMeta.deviceHeight,
              codec: msg.codec || state.liveMeta.codec,
              mode: msg.mode || state.liveMeta.mode,
              backend: msg.backend || state.liveMeta.backend,
              orientationCorrection: Number.isInteger(msg.orientationCorrection)
                ? msg.orientationCorrection
                : (state.liveMeta.orientationCorrection ?? 0),
            });
          } else if (msg.type === 'status') {
            updateMeta({
              state: msg.state || 'streaming',
              mode: msg.mode || state.liveMeta.mode,
              backend: msg.backend || state.liveMeta.backend,
              statusMessage: msg.message || '',
            });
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
          startMcpFallback(serial, seq);
        }
      };

      sock.onclose = () => {
        if (seq !== connectionSeq || ws !== sock) return;
        ws = null;
        clearTimeout(connectGuardTimer);
        if (!opened) {
          startMcpFallback(serial, seq);
          return;
        }
        updateMeta({ state: 'reconnecting' });
        reconnectTimer = setTimeout(() => {
          if (seq === connectionSeq && activeSerial === serial && state.selectedDevice === serial) {
            connect(serial, { force: true });
          }
        }, 1500);
      };
    } catch {
      startMcpFallback(serial, seq);
    }
  }

  function setFrozen(nextFrozen) {
    frozen = Boolean(nextFrozen);
    if (frozen) {
      clearPendingVideoFrame();
    } else if (decoder) {
      waitingForKeyframe = false;
    }
  }

  function isWsOpen() {
    return Boolean(ws && ws.readyState === WebSocket.OPEN);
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
    setFrozen,
    isWsOpen,
    sendCommand,
    getActiveSerial: () => activeSerial,
  };
}
