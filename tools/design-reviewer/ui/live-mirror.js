/**
 * Live Android device mirror client:
 *   Tier 1: Loopback WebSocket H.264 Annex-B -> WebCodecs VideoDecoder -> <canvas>
 *   Tier 2: Loopback WebSocket PNG frames -> createImageBitmap -> <canvas>
 *   Tier 3: MCP `get_live_frame` fallback loop (if WebSocket is unavailable/blocked)
 */

const FRAME_KIND_H264 = 0x01;
const FRAME_KIND_PNG = 0x02;
const FRAME_FLAG_KEYFRAME = 0x01;
const HEADER_BYTES = 14;

export function createLiveMirrorClient(ctx) {
  const { state, el, callTool, showToast } = ctx;
  const canvas = el.liveCanvas;
  const ctx2d = canvas.getContext('2d');

  let activeSerial = '';
  let ws = null;
  let decoder = null;
  let configuredCodec = null;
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

  function closeDecoder() {
    if (decoder) {
      try { if (decoder.state !== 'closed') decoder.close(); } catch { /* ignore */ }
      decoder = null;
    }
    configuredCodec = null;
    waitingForKeyframe = true;
  }

  function requestPngFallback(reason) {
    closeDecoder();
    if (ws && ws.readyState === WebSocket.OPEN) {
      try { ws.send(JSON.stringify({ type: 'request_png_fallback' })); } catch { /* ignore */ }
      updateMeta({ mode: 'png', statusMessage: reason || '' });
    }
  }

  async function ensureDecoder(codec) {
    if (typeof VideoDecoder === 'undefined' || typeof EncodedVideoChunk === 'undefined') {
      requestPngFallback('WebCodecs unavailable');
      return false;
    }
    const targetCodec = codec || 'avc1.42e01e';
    if (decoder && decoder.state === 'configured' && configuredCodec === targetCodec) return true;

    closeDecoder();
    try {
      const support = await VideoDecoder.isConfigSupported({
        codec: targetCodec,
        optimizeForLatency: true,
      });
      if (!support.supported) {
        requestPngFallback(`Codec ${targetCodec} unsupported`);
        return false;
      }
      decoder = new VideoDecoder({
        output: (frame) => {
          try {
            if (!frozen) {
              h264ErrorCount = 0;
              resizeCanvasIfNeeded(frame.displayWidth || frame.codedWidth, frame.displayHeight || frame.codedHeight);
              ctx2d.drawImage(frame, 0, 0, canvas.width, canvas.height);
              if (!state.liveMeta.hasFrame) {
                updateMeta({ hasFrame: true, state: 'streaming' });
              }
            }
          } finally {
            frame.close();
          }
        },
        error: () => {
          h264ErrorCount += 1;
          closeDecoder();
          if (h264ErrorCount >= 2) {
            requestPngFallback('Video decode error');
          }
        },
      });
      decoder.configure({ codec: targetCodec, optimizeForLatency: true });
      configuredCodec = targetCodec;
      waitingForKeyframe = true;
      return true;
    } catch {
      requestPngFallback('Decoder init failed');
      return false;
    }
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
            if (!state.liveMeta.hasFrame) {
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
    if (devW > 0 && devH > 0 && (devW !== state.liveMeta.deviceWidth || devH !== state.liveMeta.deviceHeight)) {
      updateMeta({ deviceWidth: devW, deviceHeight: devH });
    }
    const payload = new Uint8Array(arrayBuffer, HEADER_BYTES);

    if (kind === FRAME_KIND_PNG) {
      void drawPngBytes(payload);
      return;
    }

    if (kind === FRAME_KIND_H264) {
      const isKeyframe = (flags & FRAME_FLAG_KEYFRAME) !== 0;
      if (!decoder || decoder.state !== 'configured') {
        if (!isKeyframe) return;
        void ensureDecoder(state.liveMeta.codec).then((ok) => {
          if (!ok || !decoder || decoder.state !== 'configured') return;
          try {
            decoder.decode(new EncodedVideoChunk({ type: 'key', timestamp: tsMs * 1000, data: payload }));
            waitingForKeyframe = false;
          } catch { /* ignore */ }
        });
        return;
      }
      if (waitingForKeyframe && !isKeyframe) return;
      // Avoid decoder queue buildup on slow frames
      if (!isKeyframe && decoder.decodeQueueSize > 4) {
        waitingForKeyframe = true;
        return;
      }
      try {
        decoder.decode(new EncodedVideoChunk({
          type: isKeyframe ? 'key' : 'delta',
          timestamp: tsMs * 1000,
          data: payload,
        }));
        if (isKeyframe) waitingForKeyframe = false;
      } catch {
        waitingForKeyframe = true;
      }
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
    updateMeta({ transport: 'mcp', mode: 'png', state: 'streaming' });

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
    updateMeta({ state: 'idle', hasFrame: false, statusMessage: '' });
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
            });
            if (msg.mode === 'h264' && msg.codec) void ensureDecoder(msg.codec);
          } else if (msg.type === 'status') {
            updateMeta({ state: msg.state || 'streaming', mode: msg.mode || state.liveMeta.mode, statusMessage: msg.message || '' });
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
    if (!frozen && decoder) waitingForKeyframe = false;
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
