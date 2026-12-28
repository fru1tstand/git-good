import { hitTestLayout, buildTargetDescriptor } from '../layout-parser.mjs';
import { computeOrientedDimensions } from './avcc-decoder.js';

export function initOverlays(ctx) {
  const { state, el, escapeHtml, formatTime, hasOnlineDevice, activeSnapshot, ensureSnapshotImage, callTool } = ctx;

  function getScaleMetrics() {
    const isLive = state.viewMode === 'live';
    const mediaEl = isLive ? el.liveCanvas : el.screenImg;
    const mediaRect = mediaEl.getBoundingClientRect();
    const frameRect = el.screenFrame.getBoundingClientRect();
    if (!mediaRect.width || !mediaRect.height) return null;

    let natW = 1;
    let natH = 1;
    if (isLive) {
      if (state.liveMeta.deviceWidth > 0 && state.liveMeta.deviceHeight > 0) {
        const oriented = computeOrientedDimensions(
          state.liveMeta.deviceWidth,
          state.liveMeta.deviceHeight,
          state.liveMeta.orientationCorrection ?? 0,
        );
        natW = oriented.width || 1080;
        natH = oriented.height || 2400;
      } else {
        natW = el.liveCanvas.width || 1080;
        natH = el.liveCanvas.height || 2400;
      }
    } else {
      const snap = activeSnapshot();
      natW = snap?.screenSize?.width || el.screenImg.naturalWidth || 1;
      natH = snap?.screenSize?.height || el.screenImg.naturalHeight || 1;
    }

    const offX = mediaRect.left - frameRect.left - (el.screenFrame.clientLeft || 0);
    const offY = mediaRect.top - frameRect.top - (el.screenFrame.clientTop || 0);
    return {
      rect: mediaRect, natW, natH,
      toDeviceX: (cx) => Math.max(0, Math.min(natW, ((cx - mediaRect.left) / mediaRect.width) * natW)),
      toDeviceY: (cy) => Math.max(0, Math.min(natH, ((cy - mediaRect.top) / mediaRect.height) * natH)),
      toCssRect: (b) => ({
        left: offX + (b.left / natW) * mediaRect.width,
        top: offY + (b.top / natH) * mediaRect.height,
        width: (b.width / natW) * mediaRect.width,
        height: (b.height / natH) * mediaRect.height,
      }),
    };
  }

  function positionBox(nodeEl, bounds) {
    const m = getScaleMetrics();
    if (!m || !bounds) return nodeEl.classList.add('hidden');
    const r = m.toCssRect(bounds);
    nodeEl.style.left = `${r.left}px`;
    nodeEl.style.top = `${r.top}px`;
    nodeEl.style.width = `${Math.max(4, r.width)}px`;
    nodeEl.style.height = `${Math.max(4, r.height)}px`;
    nodeEl.classList.remove('hidden');
  }

  function syncFrameBounds() {
    if (!el.stageFrameSlot) return;
    const slotRect = el.stageFrameSlot.getBoundingClientRect();
    if (slotRect.width > 40 && slotRect.height > 40) {
      const maxW = Math.floor(slotRect.width - 4);
      const maxH = Math.floor(slotRect.height - 4);
      if (el.screenImg) {
        el.screenImg.style.maxHeight = `${maxH}px`;
        el.screenImg.style.maxWidth = `${maxW}px`;
      }
      if (el.liveCanvas) {
        const oriented = state.liveMeta.deviceWidth > 0 && state.liveMeta.deviceHeight > 0
          ? computeOrientedDimensions(
              state.liveMeta.deviceWidth,
              state.liveMeta.deviceHeight,
              state.liveMeta.orientationCorrection ?? 0,
            )
          : { width: 1080, height: 2400 };
        const cw = el.liveCanvas.width || oriented.width;
        const ch = el.liveCanvas.height || oriented.height;
        const aspect = cw / ch;
        let fitW = maxW;
        let fitH = fitW / aspect;
        if (fitH > maxH) {
          fitH = maxH;
          fitW = fitH * aspect;
        }
        el.liveCanvas.style.width = `${Math.max(120, Math.floor(fitW))}px`;
        el.liveCanvas.style.height = `${Math.max(160, Math.floor(fitH))}px`;
      }
    }
    renderOverlays();
  }

  function candidatesAtDevicePoint(snap, x, y) {
    if (!snap) return [];
    const hits = hitTestLayout({ activeRoute: snap.activeRoute, screenSize: snap.screenSize, nodes: snap.nodes || [] }, x, y);

    const byId = new Map(hits.map((h) => [h.designId, h]));
    const nodesByTag = new Map();
    for (const n of snap.nodes || []) {
      if (n.testTag && !nodesByTag.has(n.testTag)) nodesByTag.set(n.testTag, n);
    }
    for (const h of hits.slice(0, 3)) {
      for (const tag of h.ancestorTags || []) {
        if (!byId.has(tag) && nodesByTag.has(tag)) {
          byId.set(tag, buildTargetDescriptor(nodesByTag.get(tag), snap.activeRoute));
        }
      }
    }
    const combined = Array.from(byId.values());
    if (combined.length > 0) return combined;

    const pad = Math.round(Math.max(36, (snap.screenSize?.width || 1080) * 0.04));
    const left = Math.max(0, x - pad);
    const top = Math.max(0, y - pad);
    const right = Math.min(snap.screenSize?.width || x + pad, x + pad);
    const bottom = Math.min(snap.screenSize?.height || y + pad, y + pad);
    return [{
      designId: `${snap.activeRoute}.point:${x}x${y}`, testTag: null, ancestorTags: [],
      component: 'Point', label: `Point (${x}, ${y})`, textSnippet: '',
      bounds: { left, top, right, bottom, width: right - left, height: bottom - top },
      routeName: snap.activeRoute,
    }];
  }

  function candidatesAtPoint(clientX, clientY) {
    const snap = activeSnapshot();
    const m = getScaleMetrics();
    if (!snap || !m) return [];
    return candidatesAtDevicePoint(snap, Math.round(m.toDeviceX(clientX)), Math.round(m.toDeviceY(clientY)));
  }

  function renderOverlays() {
    el.boxesLayer.innerHTML = '';
    el.pinsLayer.innerHTML = '';
    if (state.viewMode !== 'snapshot') {
      el.boxesLayer.classList.add('hidden');
      el.hoverBox.classList.add('hidden');
      el.selectedBox.classList.add('hidden');
      return;
    }
    const snap = activeSnapshot();
    const m = getScaleMetrics();
    if (!snap || !m) return;

    el.boxesLayer.classList.toggle('hidden', !state.showBoxes);
    if (state.showBoxes) {
      for (const node of (snap.nodes || []).filter((n) => n.testTag || n.text || n.interactions?.length)) {
        const box = document.createElement('div');
        box.className = 'debug-box';
        const r = m.toCssRect(node.bounds);
        Object.assign(box.style, { left: `${r.left}px`, top: `${r.top}px`, width: `${r.width}px`, height: `${r.height}px` });
        el.boxesLayer.appendChild(box);
      }
    }

    if (state.selectedBounds) positionBox(el.selectedBox, state.selectedBounds);
    else el.selectedBox.classList.add('hidden');
    if (!state.showPins) return;

    const grouped = new Map();
    state.comments.forEach((c, idx) => {
      const num = idx + 1;
      if (c.snapshotId !== snap.id) return;
      if (!grouped.has(c.designId)) grouped.set(c.designId, []);
      grouped.get(c.designId).push({ c, num });
    });

    for (const [, items] of grouped) {
      const sample = items[0].c;
      if (!sample.bounds) continue;
      const r = m.toCssRect(sample.bounds);
      const pin = document.createElement('button');
      pin.type = 'button';
      pin.className = 'comment-pin';
      pin.style.left = `${Math.max(16, Math.min(m.rect.width - 16, r.left + r.width))}px`;
      pin.style.top = `${Math.max(14, Math.min(m.rect.height - 14, r.top))}px`;
      pin.textContent = `💬 ${items.map((i) => i.num).join(',')}`;
      pin.title = `${items.length} comment(s) on ${sample.designId}`;
      pin.addEventListener('click', (e) => {
        e.stopPropagation();
        ctx.openPopover?.([{
          designId: sample.designId, testTag: sample.testTag, ancestorTags: sample.ancestorTags || [],
          component: sample.component, label: sample.label, textSnippet: sample.textSnippet || '',
          bounds: sample.bounds, routeName: sample.routeName || snap.activeRoute,
        }], e.clientX, e.clientY);
      });
      el.pinsLayer.appendChild(pin);
    }
  }

  function renderFilmstrip() {
    const countStr = String(state.snapshots.length);
    el.snapCountLabel.textContent = countStr;
    if (el.compactSnapBadge) el.compactSnapBadge.textContent = countStr;
    el.filmstripList.innerHTML = '';

    if (hasOnlineDevice()) {
      const dev = state.devices.find((d) => d.serial === state.selectedDevice);
      const liveCard = document.createElement('div');
      liveCard.className = `snap-card live-card ${state.viewMode === 'live' ? 'active' : ''}`;
      liveCard.innerHTML = `
        <div class="live-card-icon">▶</div>
        <div class="snap-info">
          <div class="snap-route">Live Device</div>
          <div class="snap-time">${escapeHtml(dev?.model || state.selectedDevice)}</div>
        </div>
      `;
      liveCard.addEventListener('click', () => ctx.enterLiveMode());
      el.filmstripList.appendChild(liveCard);
    }

    if (state.snapshots.length === 0) {
      const hint = document.createElement('div');
      hint.className = 'empty-hint';
      hint.innerHTML = '<strong>Right-click</strong> on the live device screen to snapshot and add comments.';
      el.filmstripList.appendChild(hint);
      return;
    }

    for (const snap of state.snapshots) {
      const commentCount = state.comments.filter((c) => c.snapshotId === snap.id).length;
      const cachedUrl = state.imageCache.get(snap.id) || '';
      const card = document.createElement('div');
      card.className = `snap-card ${state.viewMode === 'snapshot' && snap.id === state.activeSnapshotId ? 'active' : ''}`;
      card.innerHTML = `
        <img class="snap-thumb" src="${cachedUrl}" alt="" />
        <div class="snap-info">
          <div>
            <div class="snap-route" title="${escapeHtml(snap.activeRoute)}">${escapeHtml(snap.activeRoute)}</div>
            <div class="snap-time tabular">${formatTime(snap.capturedAt)}</div>
          </div>
          <div class="snap-badges">
            ${commentCount > 0 ? `<span class="snap-comment-pill tabular">💬 ${commentCount}</span>` : `<span class="snap-time tabular">${snap.screenSize?.width || '?'}×${snap.screenSize?.height || '?'}</span>`}
          </div>
        </div>
        <button class="snap-delete" type="button" title="Remove snapshot from batch">✕</button>
      `;
      card.addEventListener('click', async (e) => {
        if (e.target.closest('.snap-delete')) return;
        await ctx.openSavedSnapshot(snap.id);
      });
      card.querySelector('.snap-delete').addEventListener('click', (e) => {
        e.stopPropagation();
        state.snapshots = state.snapshots.filter((s) => s.id !== snap.id);
        state.comments = state.comments.filter((c) => c.snapshotId !== snap.id);
        state.imageCache.delete(snap.id);
        void callTool('delete_draft_snapshot', { snapshotId: snap.id }, { silentErrorBanner: true }).catch(() => {});
        if (state.activeSnapshotId === snap.id) {
          if (hasOnlineDevice()) {
            ctx.enterLiveMode();
            return;
          }
          state.activeSnapshotId = state.snapshots[0]?.id || null;
          if (!state.activeSnapshotId) state.viewMode = 'live';
        }
        ctx.renderAll();
      });
      if (!cachedUrl) {
        const thumbEl = card.querySelector('.snap-thumb');
        void ensureSnapshotImage(snap.id).then((loadedUrl) => {
          if (loadedUrl && thumbEl.isConnected) thumbEl.src = loadedUrl;
        });
      }
      el.filmstripList.appendChild(card);
    }
  }

  async function renderAnnotatedPngDataUrl(snapshotId) {
    const dataUrlRaw = state.imageCache.get(snapshotId) || (await ensureSnapshotImage(snapshotId));
    if (!dataUrlRaw) return null;
    const indexed = state.comments
      .map((c, idx) => ({ c, num: idx + 1 }))
      .filter(({ c }) => c.snapshotId === snapshotId);
    if (indexed.length === 0) return null;

    const img = new Image();
    img.src = dataUrlRaw;
    await new Promise((resolve, reject) => { img.onload = resolve; img.onerror = reject; });
    const canvas = document.createElement('canvas');
    canvas.width = img.naturalWidth;
    canvas.height = img.naturalHeight;
    const c2d = canvas.getContext('2d');
    c2d.drawImage(img, 0, 0);

    const scale = Math.max(1, img.naturalWidth / 420);
    for (const { c, num } of indexed) {
      if (!c.bounds) continue;
      const { left, top, width, height } = c.bounds;
      c2d.save();
      c2d.fillStyle = 'rgba(245, 158, 11, 0.16)';
      c2d.fillRect(left, top, width, height);
      c2d.strokeStyle = '#FBBF24';
      c2d.lineWidth = Math.round(3 * scale);
      c2d.strokeRect(left, top, width, height);
      const badgeR = Math.round(15 * scale);
      const bx = Math.max(badgeR + 4, Math.min(canvas.width - badgeR - 4, left + width));
      const by = Math.max(badgeR + 4, Math.min(canvas.height - badgeR - 4, top));
      c2d.beginPath(); c2d.arc(bx, by, badgeR, 0, Math.PI * 2);
      c2d.fillStyle = '#F59E0B'; c2d.fill();
      c2d.lineWidth = Math.round(2 * scale); c2d.strokeStyle = '#FEF3C7'; c2d.stroke();
      c2d.fillStyle = '#090D14'; c2d.font = `800 ${Math.round(13 * scale)}px monospace`;
      c2d.textAlign = 'center'; c2d.textBaseline = 'middle';
      c2d.fillText(String(num), bx, by + 1);
      c2d.restore();
    }

    return canvas.toDataURL('image/png');
  }

  if (typeof ResizeObserver !== 'undefined' && el.stageFrameSlot) {
    new ResizeObserver(() => syncFrameBounds()).observe(el.stageFrameSlot);
  }
  window.addEventListener('resize', syncFrameBounds);

  Object.assign(ctx, {
    getScaleMetrics, positionBox, syncFrameBounds,
    candidatesAtDevicePoint, candidatesAtPoint,
    renderOverlays, renderFilmstrip, renderAnnotatedPngDataUrl,
  });
}
