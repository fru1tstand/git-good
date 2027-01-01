export function initViewport(ctx) {
  const {
    state, el, showToast, runSerialized, callTool,
    cacheSnapshotImage, ensureSnapshotImage, hasOnlineDevice, activeSnapshot,
  } = ctx;

  let wheelTimer = null;
  let wheelAccumY = 0;
  let lastWheelPoint = null;
  let pointerState = null;
  let moveRafId = null;
  let queuedMovePoint = null;
  let lastMoveSentAt = 0;
  const MOVE_MIN_INTERVAL_MS = 18;

  function renderLiveStatus() {
    if (state.viewMode !== 'live') return;
    const m = state.liveMeta;
    const tag = m.transport === 'mcp'
      ? 'FALLBACK'
      : m.backend === 'device-hub'
        ? 'DEVICE-HUB'
        : m.backend === 'screenrecord'
          ? 'SCREENRECORD'
          : (m.backend === 'png' || m.mode === 'png')
            ? 'PNG'
            : 'H264';
    const fpsSuffix = m.fps > 0 ? ` · ${m.fps}fps` : '';
    el.metaLiveText.textContent = m.state === 'restarting'
      ? 'RESTARTING'
      : m.state === 'connecting'
        ? 'CONNECTING'
        : m.state === 'resyncing'
          ? 'RESYNCING'
          : m.state === 'reconnecting'
            ? 'RECONNECTING'
            : `LIVE · ${tag}${fpsSuffix}`;
    if (el.metaLivePill) {
      const isDegraded =
        m.transport === 'mcp' ||
        m.backend === 'screenrecord' ||
        m.backend === 'png' ||
        m.mode === 'png' ||
        m.state === 'error';
      const detail = m.degradedReason || m.lastError || m.statusMessage || '';
      el.metaLivePill.title = [
        tag,
        m.codec,
        detail,
        m.state === 'restarting'
          ? 'Plugin restarting…'
          : isDegraded
            ? 'Click to retry Device Hub H.264'
            : 'Click to resync live stream',
      ].filter(Boolean).join(' · ');
      el.metaLivePill.classList.toggle('resyncing', m.state === 'resyncing' || m.state === 'reconnecting' || m.state === 'restarting');
      el.metaLivePill.classList.toggle('degraded', isDegraded);
    }
    const dev = state.devices.find((d) => d.serial === state.selectedDevice);
    const dims = m.deviceWidth && m.deviceHeight ? `${m.deviceWidth}×${m.deviceHeight}` : '';
    el.metaDevice.textContent = [dev?.model || m.model || state.selectedDevice || 'Device', dims].filter(Boolean).join(' · ');

    const showConnecting = !m.hasFrame && !state.capturingSnapshot && hasOnlineDevice();
    el.liveConnectingOverlay.classList.toggle('hidden', !showConnecting);
    if (showConnecting) {
      el.liveConnectingText.textContent =
        m.state === 'restarting'
          ? 'Restarting plugin…'
          : m.state === 'error' && m.statusMessage
            ? `Live mirror error: ${m.statusMessage}`
            : m.state === 'resyncing'
              ? 'Resyncing live mirror…'
              : m.state === 'reconnecting'
                ? 'Reconnecting live mirror…'
                : 'Connecting live mirror…';
    }
    ctx.syncLiveSlotStatus?.();
  }

  function renderStage() {
    const online = hasOnlineDevice();
    const isLive = state.viewMode === 'live';
    const snap = activeSnapshot();
    const showStage = (isLive && online) || (!isLive && Boolean(snap));

    el.stageEmpty.classList.toggle('hidden', showStage);
    el.stageCanvasWrap.classList.toggle('hidden', !showStage);
    if (!showStage) return;

    el.screenFrame.classList.toggle('live-mode', isLive);
    el.liveCanvas.classList.toggle('hidden', !isLive);
    el.screenImg.classList.toggle('hidden', isLive);

    el.backToLiveBtn.classList.toggle('hidden', isLive || !online);
    el.metaLivePill.classList.toggle('hidden', !isLive);

    if (isLive) {
      el.metaEphemeralPill.classList.add('hidden');
      el.metaRoute.classList.add('hidden');
      el.metaNodeCount.classList.add('hidden');
      el.metaWarning.classList.add('hidden');
      const tm = state.lastTimeMachine;
      if (tm?.pinnedClockDate || tm?.scenario) {
        el.metaStateBadge.textContent = tm.pinnedClockDate ? `Day T: ${tm.pinnedClockDate}` : `Scenario: ${tm.scenario}`;
        el.metaStateBadge.classList.remove('hidden');
      } else {
        el.metaStateBadge.classList.add('hidden');
      }
      renderLiveStatus();
      ctx.syncFrameBounds?.();
      return;
    }

    // Snapshot inspection & commenting mode
    const isEphemeral = Boolean(state.ephemeralSnapshot && state.ephemeralSnapshot.id === snap.id);
    el.liveConnectingOverlay.classList.add('hidden');
    el.metaEphemeralPill.classList.toggle('hidden', !isEphemeral);
    el.metaRoute.classList.remove('hidden');
    el.metaRoute.textContent = snap.activeRoute || 'UnknownScreen';
    el.metaDevice.textContent = `${snap.deviceModel || snap.deviceSerial || 'Device'} · ${snap.screenSize?.width || '?'}×${snap.screenSize?.height || '?'}`;
    const taggedCount = (snap.nodes || []).filter((n) => n.testTag).length;
    el.metaNodeCount.classList.remove('hidden');
    el.metaNodeCount.textContent = `${snap.nodes?.length || 0} nodes (${taggedCount} tags)`;

    const sc = snap.stateContext;
    if (sc?.pinnedClockDate || sc?.scenario) {
      el.metaStateBadge.textContent = sc.pinnedClockDate ? `Day T: ${sc.pinnedClockDate}` : `Scenario: ${sc.scenario}`;
      el.metaStateBadge.classList.remove('hidden');
    } else {
      el.metaStateBadge.classList.add('hidden');
    }

    el.metaWarning.classList.toggle('hidden', !snap.layoutWarning);
    if (snap.layoutWarning) {
      el.metaWarning.textContent = '⚠ Layout unavailable';
      el.metaWarning.title = snap.layoutWarning;
    }

    const imgUrl = state.imageCache.get(snap.id);
    if (imgUrl && el.screenImg.src !== imgUrl) {
      el.screenImg.onload = () => ctx.syncFrameBounds?.();
      el.screenImg.src = imgUrl;
    } else if (!imgUrl) {
      ensureSnapshotImage(snap.id).then((loaded) => {
        if (loaded && state.viewMode === 'snapshot' && state.activeSnapshotId === snap.id) {
          el.screenImg.onload = () => ctx.syncFrameBounds?.();
          el.screenImg.src = loaded;
        }
      }).catch(() => {});
    } else {
      ctx.syncFrameBounds?.();
    }
  }

  async function captureEphemeralAndComment(clientX, clientY) {
    if (state.capturingSnapshot || !hasOnlineDevice()) return;
    const canvasRect = el.liveCanvas.getBoundingClientRect();
    if (!canvasRect.width || !canvasRect.height) return;

    const normX = Math.max(0, Math.min(1, (clientX - canvasRect.left) / canvasRect.width));
    const normY = Math.max(0, Math.min(1, (clientY - canvasRect.top) / canvasRect.height));
    const frameRect = el.screenFrame.getBoundingClientRect();

    state.capturingSnapshot = true;
    ctx.liveMirror?.setFrozen(true);
    el.captureReticle.style.left = `${clientX - frameRect.left}px`;
    el.captureReticle.style.top = `${clientY - frameRect.top}px`;
    el.captureReticle.classList.remove('hidden');
    el.captureOverlay.classList.remove('hidden');

    const capturedDevice = state.selectedDevice;
    try {
      const res = await runSerialized(() => callTool('snap_screen', {
        device: capturedDevice,
        includeNodes: true,
        stateless: true,
      }));
      if (!res?.snapshot) throw new Error('Snapshot capture returned empty response');

      // Guard if user switched device or left live mode mid-capture
      if (state.selectedDevice !== capturedDevice || state.viewMode !== 'live') {
        if (state.viewMode === 'live') ctx.liveMirror?.setFrozen(false);
        return;
      }

      if (res.imageDataUrl) cacheSnapshotImage(res.snapshot.id, res.imageDataUrl);
      state.ephemeralSnapshot = res.snapshot;
      state.viewMode = 'snapshot';
      state.activeSnapshotId = res.snapshot.id;
      state.selectedBounds = null;
      state.hoverTarget = null;
      ctx.renderAll();

      const devW = res.snapshot.screenSize?.width || state.liveMeta.deviceWidth || 1080;
      const devH = res.snapshot.screenSize?.height || state.liveMeta.deviceHeight || 2400;
      const devX = Math.round(devW * normX);
      const devY = Math.round(devH * normY);
      const candidates = ctx.candidatesAtDevicePoint?.(res.snapshot, devX, devY) || [];
      if (candidates.length > 0) {
        ctx.openPopover?.(candidates, clientX, clientY);
      } else {
        ctx.enterLiveMode();
      }
    } catch (err) {
      ctx.liveMirror?.setFrozen(false);
      showToast(err.message || 'Snapshot capture failed', 'error');
    } finally {
      state.capturingSnapshot = false;
      el.captureOverlay.classList.add('hidden');
      el.captureReticle.classList.add('hidden');
    }
  }

  async function refreshDevices() {
    try {
      const res = await callTool('list_devices', {});
      const list = Array.isArray(res) ? res : res?.devices || [];
      const prevSerial = state.selectedDevice;
      state.devices = list;
      if (!list.some((d) => d.serial === state.selectedDevice && d.state === 'device')) {
        state.selectedDevice = (list.find((d) => d.state === 'device') || list[0])?.serial || '';
      }
      if (hasOnlineDevice()) {
        if (state.viewMode === 'live' || state.selectedDevice !== prevSerial) {
          ctx.enterLiveMode({ forceReconnect: state.selectedDevice !== prevSerial });
          return;
        }
      } else {
        ctx.liveMirror?.disconnect({ clearCanvas: true });
      }
      ctx.renderAll();
    } catch (err) {
      showToast(`ADB error: ${err.message}`, 'error');
    }
  }

  function toNorm(m, clientX, clientY) {
    return {
      nx: Math.max(0, Math.min(1, (clientX - m.rect.left) / m.rect.width)),
      ny: Math.max(0, Math.min(1, (clientY - m.rect.top) / m.rect.height)),
    };
  }

  function cancelPendingMove() {
    if (moveRafId !== null) {
      cancelAnimationFrame(moveRafId);
      moveRafId = null;
    }
    queuedMovePoint = null;
  }

  function flushLiveMove() {
    moveRafId = null;
    if (!pointerState?.liveTouch || !queuedMovePoint || state.viewMode !== 'live') {
      queuedMovePoint = null;
      return;
    }
    const now = performance.now();
    if (now - lastMoveSentAt < MOVE_MIN_INTERVAL_MS) {
      moveRafId = requestAnimationFrame(flushLiveMove);
      return;
    }
    const pt = queuedMovePoint;
    queuedMovePoint = null;
    if (Math.hypot(pt.x - pointerState.lastX, pt.y - pointerState.lastY) < 2) return;
    pointerState.lastX = pt.x;
    pointerState.lastY = pt.y;
    pointerState.lastNx = pt.nx;
    pointerState.lastNy = pt.ny;
    lastMoveSentAt = now;
    void ctx.liveMirror.sendCommand({ type: 'touch', action: 'MOVE', x: pt.x, y: pt.y, nx: pt.nx, ny: pt.ny });
  }

  el.screenFrame.addEventListener('pointerdown', (e) => {
    if (e.button !== 0 || state.viewMode !== 'live' || state.capturingSnapshot || state.popover) return;
    if (!hasOnlineDevice()) return;
    const m = ctx.getScaleMetrics?.();
    if (!m) return;
    try { el.screenFrame.setPointerCapture?.(e.pointerId); } catch {}
    const startX = Math.round(m.toDeviceX(e.clientX));
    const startY = Math.round(m.toDeviceY(e.clientY));
    const { nx, ny } = toNorm(m, e.clientX, e.clientY);
    const liveTouch = Boolean(ctx.liveMirror.isWsOpen?.());
    pointerState = {
      id: e.pointerId, startClientX: e.clientX, startClientY: e.clientY,
      startX, startY, lastX: startX, lastY: startY, lastNx: nx, lastNy: ny,
      startTime: performance.now(), liveTouch,
    };
    state.isDragging = true;
    if (liveTouch) {
      lastMoveSentAt = performance.now();
      void ctx.liveMirror.sendCommand({ type: 'touch', action: 'DOWN', x: startX, y: startY, nx, ny });
    }
  });

  el.screenFrame.addEventListener('pointermove', (e) => {
    if (!pointerState || e.pointerId !== pointerState.id || !pointerState.liveTouch) return;
    if (state.viewMode !== 'live' || !hasOnlineDevice()) return;
    const m = ctx.getScaleMetrics?.();
    if (!m) return;
    const { nx, ny } = toNorm(m, e.clientX, e.clientY);
    queuedMovePoint = {
      x: Math.round(m.toDeviceX(e.clientX)),
      y: Math.round(m.toDeviceY(e.clientY)),
      nx,
      ny,
    };
    if (moveRafId === null) moveRafId = requestAnimationFrame(flushLiveMove);
  });

  el.screenFrame.addEventListener('pointerup', async (e) => {
    if (!pointerState || e.pointerId !== pointerState.id) return;
    const p = pointerState;
    pointerState = null;
    state.isDragging = false;
    cancelPendingMove();
    try { el.screenFrame.releasePointerCapture?.(e.pointerId); } catch {}
    if (state.viewMode !== 'live' || !hasOnlineDevice()) return;
    const m = ctx.getScaleMetrics?.();
    if (!m) return;

    const endX = Math.round(m.toDeviceX(e.clientX));
    const endY = Math.round(m.toDeviceY(e.clientY));
    const { nx, ny } = toNorm(m, e.clientX, e.clientY);
    try {
      if (p.liveTouch) {
        await ctx.liveMirror.sendCommand({ type: 'touch', action: 'UP', x: endX, y: endY, nx, ny });
        return;
      }
      // MCP fallback (when WebSocket is unavailable)
      const dist = Math.hypot(e.clientX - p.startClientX, e.clientY - p.startClientY);
      const elapsed = Math.round(performance.now() - p.startTime);
      if (dist < 16) {
        await ctx.liveMirror.sendCommand({ type: 'tap', x: p.startX, y: p.startY });
      } else {
        const durationMs = Math.max(150, Math.min(800, elapsed));
        await ctx.liveMirror.sendCommand({
          type: 'swipe', x1: p.startX, y1: p.startY, x2: endX, y2: endY, durationMs,
        });
      }
    } catch (err) { showToast(err.message, 'error'); }
  });

  el.screenFrame.addEventListener('pointercancel', (e) => {
    const p = pointerState;
    pointerState = null;
    state.isDragging = false;
    cancelPendingMove();
    if (p?.liveTouch) {
      void ctx.liveMirror.sendCommand({ type: 'touch', action: 'CANCEL', x: p.lastX, y: p.lastY, nx: p.lastNx, ny: p.lastNy });
    }
    try { el.screenFrame.releasePointerCapture?.(e.pointerId); } catch {}
  });

  el.screenFrame.addEventListener('wheel', (e) => {
    if (state.viewMode !== 'live' || !hasOnlineDevice() || state.capturingSnapshot) return;
    const m = ctx.getScaleMetrics?.();
    if (!m) return;
    e.preventDefault();
    if (ctx.liveMirror.isWsOpen?.()) {
      const x = Math.round(m.toDeviceX(e.clientX));
      const y = Math.round(m.toDeviceY(e.clientY));
      const { nx, ny } = toNorm(m, e.clientX, e.clientY);
      void ctx.liveMirror.sendCommand({
        type: 'scroll', x, y, nx, ny, deltaX: e.deltaX, deltaY: e.deltaY, deltaMode: e.deltaMode,
      });
      return;
    }
    wheelAccumY += e.deltaY;
    lastWheelPoint = { natW: m.natW, natH: m.natH };
    clearTimeout(wheelTimer);
    wheelTimer = setTimeout(async () => {
      const delta = wheelAccumY;
      const dims = lastWheelPoint;
      wheelAccumY = 0;
      if (!delta || !dims || state.viewMode !== 'live') return;
      const W = dims.natW, H = dims.natH, x = Math.round(W * 0.5);
      const y1 = delta > 0 ? Math.round(H * 0.7) : Math.round(H * 0.3);
      const y2 = delta > 0 ? Math.round(H * 0.3) : Math.round(H * 0.7);
      try {
        await ctx.liveMirror.sendCommand({ type: 'swipe', x1: x, y1, x2: x, y2, durationMs: 260 });
      } catch (err) { showToast(err.message, 'error'); }
    }, 180);
  }, { passive: false });

  el.screenFrame.addEventListener('mousemove', (e) => {
    if (state.viewMode !== 'snapshot' || state.popover || state.isDragging) return;
    const top = ctx.candidatesAtPoint?.(e.clientX, e.clientY)?.[0] || null;
    state.hoverTarget = top;
    if (!top) {
      el.hoverBoxLabel?.classList.add('hidden');
      return el.hoverBox.classList.add('hidden');
    }
    const tagText = top.testTag || top.designId || '';
    if (el.hoverBoxLabel) {
      el.hoverBoxLabel.textContent = tagText;
      el.hoverBoxLabel.classList.toggle('hidden', !tagText);
    }
    ctx.positionBox?.(el.hoverBox, top.bounds);
  });

  el.screenFrame.addEventListener('mouseleave', () => {
    el.hoverBoxLabel?.classList.add('hidden');
    el.hoverBox.classList.add('hidden');
  });

  el.screenFrame.addEventListener('contextmenu', (e) => {
    e.preventDefault();
    if (pointerState) {
      const p = pointerState;
      pointerState = null;
      state.isDragging = false;
      cancelPendingMove();
      if (p.liveTouch) {
        void ctx.liveMirror.sendCommand({ type: 'touch', action: 'CANCEL', x: p.lastX, y: p.lastY, nx: p.lastNx, ny: p.lastNy });
      }
    }
    if (state.viewMode === 'live') {
      void captureEphemeralAndComment(e.clientX, e.clientY);
      return;
    }
    const candidates = ctx.candidatesAtPoint?.(e.clientX, e.clientY) || [];
    if (candidates.length === 0) return;
    el.hoverBox.classList.add('hidden');
    ctx.openPopover?.(candidates, e.clientX, e.clientY);
  });

  for (const btn of document.querySelectorAll('.hw-key-btn')) {
    btn.addEventListener('click', async () => {
      if (!hasOnlineDevice()) return showToast('No online ADB device selected', 'error');
      try {
        await ctx.liveMirror.sendCommand({ type: 'key', keycode: btn.dataset.keycode });
      } catch (err) { showToast(err.message, 'error'); }
    });
  }

  el.sendTextForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const text = el.sendTextInput.value;
    if (!text || !hasOnlineDevice()) return;
    try {
      await ctx.liveMirror.sendCommand({ type: 'text', text });
      el.sendTextInput.value = '';
    } catch (err) { showToast(err.message, 'error'); }
  });

  el.deviceSelect.addEventListener('change', (e) => {
    state.selectedDevice = e.target.value;
    ctx.enterLiveMode({ forceReconnect: true });
  });
  el.refreshDevicesBtn.addEventListener('click', refreshDevices);
  el.heroRefreshBtn.addEventListener('click', refreshDevices);
  el.backToLiveBtn.addEventListener('click', () => ctx.enterLiveMode());
  el.metaLivePill?.addEventListener('click', () => {
    if (state.viewMode !== 'live' || !hasOnlineDevice()) return;
    ctx.liveMirror?.resync({ reason: 'manual_pill', forceDeviceHub: true });
  });

  const toggleBoxes = () => { state.showBoxes = !state.showBoxes; ctx.renderAll(); };
  const togglePins = () => { state.showPins = !state.showPins; ctx.renderAll(); };
  [el.toggleBoxesBtn, el.compactBoxesBtn].forEach((b) => b.addEventListener('click', toggleBoxes));
  [el.togglePinsBtn, el.compactPinsBtn].forEach((b) => b.addEventListener('click', togglePins));

  Object.assign(ctx, { renderStage, renderLiveStatus, refreshDevices });
}
