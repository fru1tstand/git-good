import { hitTestLayout } from '/layout-parser.mjs';

const state = {
  devices: [],
  selectedDevice: '',
  snapshots: [],
  comments: [],
  feedbackMarkdown: '',
  activeSnapshotId: null,
  showBoxes: false,
  showPins: true,
  tapThrough: false,
  drawerOpen: true,
  hoverTarget: null,
  selectedBounds: null,
  popover: null, // { candidates, activeIndex, editingUid, clientX, clientY }
  busy: false,
};

const el = {
  deviceSelect: document.getElementById('deviceSelect'),
  refreshDevicesBtn: document.getElementById('refreshDevicesBtn'),
  snapBtn: document.getElementById('snapBtn'),
  heroSnapBtn: document.getElementById('heroSnapBtn'),
  toggleBoxesBtn: document.getElementById('toggleBoxesBtn'),
  togglePinsBtn: document.getElementById('togglePinsBtn'),
  toggleTapBtn: document.getElementById('toggleTapBtn'),
  backKeyBtn: document.getElementById('backKeyBtn'),
  deployBtn: document.getElementById('deployBtn'),
  drawerToggleBtn: document.getElementById('drawerToggleBtn'),
  commentCountBadge: document.getElementById('commentCountBadge'),
  drawerCountBadge: document.getElementById('drawerCountBadge'),
  snapCountLabel: document.getElementById('snapCountLabel'),
  filmstripList: document.getElementById('filmstripList'),
  stageEmpty: document.getElementById('stageEmpty'),
  stageCanvasWrap: document.getElementById('stageCanvasWrap'),
  metaRoute: document.getElementById('metaRoute'),
  metaDevice: document.getElementById('metaDevice'),
  metaNodeCount: document.getElementById('metaNodeCount'),
  metaWarning: document.getElementById('metaWarning'),
  screenFrame: document.getElementById('screenFrame'),
  screenImg: document.getElementById('screenImg'),
  boxesLayer: document.getElementById('boxesLayer'),
  hoverBox: document.getElementById('hoverBox'),
  selectedBox: document.getElementById('selectedBox'),
  pinsLayer: document.getElementById('pinsLayer'),
  inspectorBar: document.getElementById('inspectorBar'),
  feedbackDrawer: document.getElementById('feedbackDrawer'),
  drawerCloseBtn: document.getElementById('drawerCloseBtn'),
  commentsList: document.getElementById('commentsList'),
  promptPreview: document.getElementById('promptPreview'),
  copyPromptBtn: document.getElementById('copyPromptBtn'),
  clearAllBtn: document.getElementById('clearAllBtn'),
  popoverBackdrop: document.getElementById('popoverBackdrop'),
  commentPopover: document.getElementById('commentPopover'),
  popoverDesignId: document.getElementById('popoverDesignId'),
  popoverLabel: document.getElementById('popoverLabel'),
  popoverChips: document.getElementById('popoverChips'),
  popoverExisting: document.getElementById('popoverExisting'),
  popoverForm: document.getElementById('popoverForm'),
  popoverInput: document.getElementById('popoverInput'),
  popoverSaveBtn: document.getElementById('popoverSaveBtn'),
  popoverCloseBtn: document.getElementById('popoverCloseBtn'),
  popoverCancelBtn: document.getElementById('popoverCancelBtn'),
  toast: document.getElementById('toast'),
};

let toastTimer = null;
function showToast(msg, kind = '') {
  el.toast.textContent = msg;
  el.toast.className = `toast ${kind}`.trim();
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.toast.classList.add('hidden'), 3200);
}

async function api(url, options = {}) {
  const res = await fetch(url, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

function activeSnapshot() {
  return state.snapshots.find((s) => s.id === state.activeSnapshotId) || null;
}

function openComments() {
  return (state.comments || []).filter((c) => !c.resolved);
}

function getScaleMetrics() {
  const snap = activeSnapshot();
  const rect = el.screenImg.getBoundingClientRect();
  const natW = snap?.screenSize?.width || el.screenImg.naturalWidth || 1;
  const natH = snap?.screenSize?.height || el.screenImg.naturalHeight || 1;
  if (!rect.width || !rect.height) return null;
  return {
    rect,
    natW,
    natH,
    toDeviceX: (clientX) => ((clientX - rect.left) / rect.width) * natW,
    toDeviceY: (clientY) => ((clientY - rect.top) / rect.height) * natH,
    toCssRect: (b) => ({
      left: (b.left / natW) * rect.width,
      top: (b.top / natH) * rect.height,
      width: (b.width / natW) * rect.width,
      height: (b.height / natH) * rect.height,
    }),
  };
}

function formatTime(iso) {
  try {
    return new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' });
  } catch {
    return '';
  }
}

function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function renderDevices() {
  el.deviceSelect.innerHTML = '';
  if (state.devices.length === 0) {
    const opt = document.createElement('option');
    opt.value = '';
    opt.textContent = 'No ADB devices found';
    el.deviceSelect.appendChild(opt);
    return;
  }
  for (const d of state.devices) {
    const opt = document.createElement('option');
    opt.value = d.serial;
    opt.textContent = `${d.model} (${d.state === 'device' ? d.serial : d.state})`;
    if (d.serial === state.selectedDevice) opt.selected = true;
    el.deviceSelect.appendChild(opt);
  }
}

function renderFilmstrip() {
  el.snapCountLabel.textContent = String(state.snapshots.length);
  if (state.snapshots.length === 0) {
    el.filmstripList.innerHTML =
      '<div class="empty-hint">Click <strong>Snap Screen</strong> (or press <kbd>S</kbd>) to capture your phone.</div>';
    return;
  }

  el.filmstripList.innerHTML = '';
  for (const snap of state.snapshots) {
    const count = openComments().filter((c) => c.snapshotId === snap.id).length;
    const card = document.createElement('div');
    card.className = `snap-card ${snap.id === state.activeSnapshotId ? 'active' : ''}`;
    card.innerHTML = `
      <img class="snap-thumb" src="/api/snapshots/${snap.id}/image" alt="" />
      <div class="snap-info">
        <div>
          <div class="snap-route" title="${escapeHtml(snap.activeRoute)}">${escapeHtml(snap.activeRoute)}</div>
          <div class="snap-time">${formatTime(snap.capturedAt)}</div>
        </div>
        <div class="snap-badges">
          ${count > 0 ? `<span class="snap-comment-pill">💬 ${count}</span>` : `<span class="snap-time">${snap.screenSize?.width || '?'}×${snap.screenSize?.height || '?'}</span>`}
        </div>
      </div>
      <button class="snap-delete" title="Delete snapshot">✕</button>
    `;
    card.addEventListener('click', (e) => {
      if (e.target.closest('.snap-delete')) return;
      state.activeSnapshotId = snap.id;
      state.selectedBounds = null;
      closePopover();
      renderAll();
    });
    card.querySelector('.snap-delete').addEventListener('click', async (e) => {
      e.stopPropagation();
      try {
        const res = await api(`/api/snapshots/${snap.id}`, { method: 'DELETE' });
        state.snapshots = state.snapshots.filter((s) => s.id !== snap.id);
        state.comments = state.comments.filter((c) => c.snapshotId !== snap.id);
        state.feedbackMarkdown = res.feedbackMarkdown;
        if (state.activeSnapshotId === snap.id) {
          state.activeSnapshotId = state.snapshots[0]?.id || null;
        }
        renderAll();
      } catch (err) {
        showToast(err.message, 'error');
      }
    });
    el.filmstripList.appendChild(card);
  }
}

function positionBox(nodeEl, bounds) {
  const m = getScaleMetrics();
  if (!m || !bounds) {
    nodeEl.classList.add('hidden');
    return;
  }
  const r = m.toCssRect(bounds);
  nodeEl.style.left = `${r.left}px`;
  nodeEl.style.top = `${r.top}px`;
  nodeEl.style.width = `${Math.max(4, r.width)}px`;
  nodeEl.style.height = `${Math.max(4, r.height)}px`;
  nodeEl.classList.remove('hidden');
}

function renderOverlays() {
  const snap = activeSnapshot();
  const m = getScaleMetrics();
  el.boxesLayer.innerHTML = '';
  el.pinsLayer.innerHTML = '';

  if (!snap || !m) return;

  // Optional debug bounding boxes for tagged nodes
  el.boxesLayer.classList.toggle('hidden', !state.showBoxes);
  if (state.showBoxes) {
    const tagged = (snap.nodes || []).filter((n) => n.testTag || n.text || n.interactions?.length);
    for (const node of tagged) {
      const box = document.createElement('div');
      box.className = 'debug-box';
      const r = m.toCssRect(node.bounds);
      box.style.left = `${r.left}px`;
      box.style.top = `${r.top}px`;
      box.style.width = `${r.width}px`;
      box.style.height = `${r.height}px`;
      el.boxesLayer.appendChild(box);
    }
  }

  // Selected target highlight
  if (state.selectedBounds) {
    positionBox(el.selectedBox, state.selectedBounds);
  } else {
    el.selectedBox.classList.add('hidden');
  }

  // Floating amber pins grouped by designId on this snapshot (open comments only so numbers match feedback.md)
  if (!state.showPins) return;
  const snapComments = openComments()
    .map((c, globalIdx) => ({ c, num: globalIdx + 1 }))
    .filter(({ c }) => c.snapshotId === snap.id);

  const grouped = new Map();
  for (const item of snapComments) {
    const key = item.c.designId;
    if (!grouped.has(key)) grouped.set(key, []);
    grouped.get(key).push(item);
  }

  for (const [, items] of grouped) {
    const sample = items[0].c;
    if (!sample.bounds) continue;
    const r = m.toCssRect(sample.bounds);
    const pin = document.createElement('button');
    pin.type = 'button';
    pin.className = 'comment-pin';
    const pinLeft = Math.max(18, Math.min(m.rect.width - 18, r.left + r.width));
    const pinTop = Math.max(16, Math.min(m.rect.height - 16, r.top));
    pin.style.left = `${pinLeft}px`;
    pin.style.top = `${pinTop}px`;
    const numbers = items.map((i) => i.num).join(',');
    pin.textContent = `💬 ${numbers}`;
    pin.title = `${items.length} comment(s) on ${sample.designId} — click to edit`;
    pin.addEventListener('click', (e) => {
      e.stopPropagation();
      const target = {
        designId: sample.designId,
        testTag: sample.testTag,
        ancestorTags: sample.ancestorTags || [],
        component: sample.component,
        label: sample.label,
        textSnippet: sample.textSnippet || '',
        bounds: sample.bounds,
        routeName: sample.routeName || snap.activeRoute,
      };
      openPopover([target], e.clientX, e.clientY);
    });
    el.pinsLayer.appendChild(pin);
  }
}

function renderStage() {
  const snap = activeSnapshot();
  el.stageEmpty.classList.toggle('hidden', Boolean(snap));
  el.stageCanvasWrap.classList.toggle('hidden', !snap);
  el.screenFrame.classList.toggle('tap-mode', state.tapThrough);

  if (!snap) return;

  el.metaRoute.textContent = snap.activeRoute || 'UnknownScreen';
  el.metaDevice.textContent = `${snap.deviceModel || snap.deviceSerial} · ${snap.screenSize?.width || '?'}×${snap.screenSize?.height || '?'}`;
  const taggedCount = (snap.nodes || []).filter((n) => n.testTag).length;
  el.metaNodeCount.textContent = `${snap.nodes?.length || 0} nodes (${taggedCount} testTags)`;

  if (snap.layoutWarning) {
    el.metaWarning.textContent = '⚠ Layout unavailable (coordinate mode)';
    el.metaWarning.title = snap.layoutWarning;
    el.metaWarning.classList.remove('hidden');
  } else {
    el.metaWarning.classList.add('hidden');
  }

  const desiredSrc = `/api/snapshots/${snap.id}/image`;
  if (!el.screenImg.src.endsWith(desiredSrc)) {
    el.screenImg.onload = () => renderOverlays();
    el.screenImg.src = desiredSrc;
  } else {
    renderOverlays();
  }
}

function renderDrawer() {
  const open = openComments();
  const count = open.length;
  el.commentCountBadge.textContent = String(count);
  el.drawerCountBadge.textContent = String(count);
  el.feedbackDrawer.classList.toggle('hidden', !state.drawerOpen);
  el.clearAllBtn.classList.toggle('hidden', count === 0);
  el.copyPromptBtn.disabled = count === 0;
  el.promptPreview.value = state.feedbackMarkdown || '';

  if (count === 0) {
    el.commentsList.innerHTML =
      '<div class="empty-hint">Right-click any Compose button, card, metric, or row on the snapped screen to anchor a comment.</div>';
    return;
  }

  el.commentsList.innerHTML = '';
  open.forEach((c, idx) => {
    const card = document.createElement('div');
    card.className = 'comment-card';
    const metaParts = [];
    if (c.sourceLocation) metaParts.push(c.sourceLocation);
    if (c.bounds) metaParts.push(`[${c.bounds.left},${c.bounds.top}][${c.bounds.right},${c.bounds.bottom}]`);
    card.innerHTML = `
      <div class="comment-card-head">
        <button type="button" class="comment-jump">
          <div class="comment-jump-top">
            <span class="comment-num">${idx + 1}</span>
            <span class="comment-id" title="${escapeHtml(c.designId)}">${escapeHtml(c.designId)}</span>
          </div>
          <div class="comment-sub">${escapeHtml(c.routeName)} · ${escapeHtml(c.label)}</div>
        </button>
        <div class="comment-card-actions">
          <button type="button" class="btn btn-ghost btn-sm edit-btn">Edit</button>
          <button type="button" class="btn btn-ghost btn-sm del-btn">Del</button>
        </div>
      </div>
      <p class="comment-body">${escapeHtml(c.text)}</p>
      ${metaParts.length > 0 ? `<div class="comment-meta-line">${escapeHtml(metaParts.join(' · '))}</div>` : ''}
    `;

    card.querySelector('.comment-jump').addEventListener('click', () => {
      state.activeSnapshotId = c.snapshotId;
      state.selectedBounds = c.bounds || null;
      renderAll();
    });

    card.querySelector('.edit-btn').addEventListener('click', () => {
      state.activeSnapshotId = c.snapshotId;
      renderAll();
      const target = {
        designId: c.designId,
        testTag: c.testTag,
        ancestorTags: c.ancestorTags || [],
        component: c.component,
        label: c.label,
        textSnippet: c.textSnippet || '',
        bounds: c.bounds,
        routeName: c.routeName,
      };
      openPopover([target], window.innerWidth / 2 - 170, 140, c.uid, c.text);
    });

    card.querySelector('.del-btn').addEventListener('click', async () => {
      await deleteComment(c.uid, c.snapshotId);
    });

    el.commentsList.appendChild(card);
  });
}

function renderToolbarStates() {
  el.toggleBoxesBtn.classList.toggle('active', state.showBoxes);
  el.togglePinsBtn.classList.toggle('active', state.showPins);
  el.toggleTapBtn.classList.toggle('active', state.tapThrough);
}

function renderAll() {
  renderDevices();
  renderToolbarStates();
  renderFilmstrip();
  renderStage();
  renderDrawer();
}

// Export annotated PNG with amber target boxes + numbered pins for agent visual inspection
async function syncAnnotatedPng(snapshotId) {
  const snap = state.snapshots.find((s) => s.id === snapshotId);
  if (!snap) return;
  const indexed = openComments()
    .map((c, i) => ({ c, num: i + 1 }))
    .filter(({ c }) => c.snapshotId === snapshotId);
  if (indexed.length === 0) {
    if (snap.annotatedImageRelPath) {
      await api(`/api/snapshots/${snapshotId}/annotated-image`, { method: 'DELETE' }).catch(() => {});
      snap.annotatedImageRelPath = null;
    }
    return;
  }

  const img = new Image();
  img.src = `/api/snapshots/${snapshotId}/image?t=${Date.now()}`;
  await new Promise((resolve, reject) => {
    img.onload = resolve;
    img.onerror = reject;
  });

  const canvas = document.createElement('canvas');
  canvas.width = img.naturalWidth;
  canvas.height = img.naturalHeight;
  const ctx = canvas.getContext('2d');
  ctx.drawImage(img, 0, 0);

  const scale = Math.max(1, img.naturalWidth / 420);
  for (const { c, num } of indexed) {
    if (!c.bounds) continue;
    const { left, top, width, height } = c.bounds;

    ctx.save();
    ctx.fillStyle = 'rgba(245, 158, 11, 0.16)';
    ctx.fillRect(left, top, width, height);
    ctx.strokeStyle = '#fbbf24';
    ctx.lineWidth = Math.round(3 * scale);
    ctx.strokeRect(left, top, width, height);

    const badgeR = Math.round(16 * scale);
    const bx = Math.max(badgeR + 4, Math.min(canvas.width - badgeR - 4, left + width));
    const by = Math.max(badgeR + 4, Math.min(canvas.height - badgeR - 4, top));
    ctx.beginPath();
    ctx.arc(bx, by, badgeR, 0, Math.PI * 2);
    ctx.fillStyle = '#f59e0b';
    ctx.fill();
    ctx.lineWidth = Math.round(2 * scale);
    ctx.strokeStyle = '#fef3c7';
    ctx.stroke();

    ctx.fillStyle = '#0f172a';
    ctx.font = `800 ${Math.round(14 * scale)}px monospace`;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(String(num), bx, by + 1);
    ctx.restore();
  }

  const dataUrl = canvas.toDataURL('image/png');
  const res = await api(`/api/snapshots/${snapshotId}/annotated-image`, {
    method: 'POST',
    body: JSON.stringify({ dataUrl }),
  });
  snap.annotatedImageRelPath = res.path;
}

// Popover management
function currentPopoverTarget() {
  if (!state.popover) return null;
  return state.popover.candidates[state.popover.activeIndex] || null;
}

function renderPopover() {
  if (!state.popover) {
    el.popoverBackdrop.classList.add('hidden');
    el.commentPopover.classList.add('hidden');
    return;
  }

  const target = currentPopoverTarget();
  state.selectedBounds = target?.bounds || null;
  renderOverlays();

  el.popoverDesignId.textContent = target.designId;
  el.popoverLabel.textContent = `${target.routeName} · ${target.label}`;

  // Target hierarchy chips (let user pick leaf vs enclosing testTag card)
  el.popoverChips.innerHTML = '';
  const visibleCandidates = state.popover.candidates.slice(0, 6);
  if (visibleCandidates.length > 1) {
    visibleCandidates.forEach((cand, idx) => {
      const chip = document.createElement('button');
      chip.type = 'button';
      chip.className = `target-chip ${idx === state.popover.activeIndex ? 'active' : ''}`;
      chip.textContent = cand.testTag || cand.label;
      chip.title = `${cand.designId} (${cand.bounds.width}×${cand.bounds.height})`;
      chip.addEventListener('click', () => {
        state.popover.activeIndex = idx;
        state.popover.editingUid = null;
        renderPopover();
      });
      el.popoverChips.appendChild(chip);
    });
  }

  // Existing open comments on this target in this snapshot
  const existing = openComments().filter(
    (c) => c.snapshotId === state.activeSnapshotId && c.designId === target.designId,
  );
  el.popoverExisting.innerHTML = '';
  for (const item of existing) {
    const row = document.createElement('div');
    row.className = 'popover-existing-item';
    row.innerHTML = `
      <span style="flex:1;word-break:break-word">${escapeHtml(item.text)}</span>
      <div style="display:flex;gap:4px;flex-shrink:0">
        <button type="button" class="btn btn-ghost btn-sm pop-edit">Edit</button>
        <button type="button" class="btn btn-ghost btn-sm pop-del">Del</button>
      </div>
    `;
    row.querySelector('.pop-edit').addEventListener('click', () => {
      state.popover.editingUid = item.uid;
      el.popoverInput.value = item.text;
      el.popoverSaveBtn.textContent = 'Update';
      el.popoverInput.focus();
    });
    row.querySelector('.pop-del').addEventListener('click', async () => {
      await deleteComment(item.uid, item.snapshotId);
      if (state.popover?.editingUid === item.uid) {
        state.popover.editingUid = null;
        el.popoverInput.value = '';
      }
      renderPopover();
    });
    el.popoverExisting.appendChild(row);
  }

  el.popoverSaveBtn.textContent = state.popover.editingUid ? 'Update' : 'Save';
  el.popoverBackdrop.classList.remove('hidden');
  el.commentPopover.classList.remove('hidden');

  const popW = 340;
  const popH = el.commentPopover.offsetHeight || 260;
  const left = Math.max(12, Math.min(window.innerWidth - popW - 12, state.popover.clientX + 12));
  const top = Math.max(60, Math.min(window.innerHeight - popH - 12, state.popover.clientY - 24));
  el.commentPopover.style.left = `${left}px`;
  el.commentPopover.style.top = `${top}px`;
}

function openPopover(candidates, clientX, clientY, editingUid = null, initialText = '') {
  state.popover = {
    candidates,
    activeIndex: 0,
    editingUid,
    clientX,
    clientY,
  };
  el.popoverInput.value = initialText;
  renderPopover();
  setTimeout(() => el.popoverInput.focus(), 10);
}

function closePopover() {
  state.popover = null;
  state.selectedBounds = null;
  el.popoverBackdrop.classList.add('hidden');
  el.commentPopover.classList.add('hidden');
  renderOverlays();
}

async function deleteComment(uid, snapshotId) {
  try {
    const res = await api(`/api/comments/${uid}`, { method: 'DELETE' });
    state.comments = state.comments.filter((c) => c.uid !== uid);
    state.feedbackMarkdown = res.feedbackMarkdown;
    await syncAnnotatedPng(snapshotId).catch(() => {});
    renderAll();
  } catch (err) {
    showToast(err.message, 'error');
  }
}

async function refreshDevices() {
  try {
    const { devices } = await api('/api/devices');
    state.devices = devices;
    if (!devices.some((d) => d.serial === state.selectedDevice)) {
      const firstOnline = devices.find((d) => d.state === 'device') || devices[0];
      state.selectedDevice = firstOnline?.serial || '';
    }
    renderDevices();
  } catch (err) {
    showToast(`ADB error: ${err.message}`, 'error');
  }
}

async function snapScreen() {
  if (state.busy) return;
  state.busy = true;
  el.snapBtn.disabled = true;
  el.heroSnapBtn.disabled = true;
  const prevLabel = el.snapBtn.innerHTML;
  el.snapBtn.innerHTML = '<span>⏳ Snapping…</span>';
  try {
    const res = await api('/api/snap', {
      method: 'POST',
      body: JSON.stringify({ device: state.selectedDevice || undefined }),
    });
    state.snapshots.unshift(res.snapshot);
    state.activeSnapshotId = res.snapshot.id;
    state.feedbackMarkdown = res.feedbackMarkdown;
    state.selectedBounds = null;
    closePopover();
    renderAll();
    showToast(`Snapped ${res.snapshot.activeRoute}`, 'ok');
  } catch (err) {
    showToast(err.message, 'error');
  } finally {
    state.busy = false;
    el.snapBtn.disabled = false;
    el.heroSnapBtn.disabled = false;
    el.snapBtn.innerHTML = prevLabel;
  }
}

async function deployApp() {
  if (state.busy) return;
  state.busy = true;
  el.deployBtn.disabled = true;
  const prevText = el.deployBtn.textContent;
  el.deployBtn.textContent = '⏳ Building & Installing…';
  showToast('Running :app:installDebug & launching MainActivity…');
  try {
    await api('/api/deploy', {
      method: 'POST',
      body: JSON.stringify({ device: state.selectedDevice || undefined }),
    });
    showToast('Installed & launched! Press S to snap.', 'ok');
  } catch (err) {
    showToast(`Deploy failed: ${err.message}`, 'error');
  } finally {
    state.busy = false;
    el.deployBtn.disabled = false;
    el.deployBtn.textContent = prevText;
  }
}

function candidatesAtEvent(e) {
  const snap = activeSnapshot();
  const m = getScaleMetrics();
  if (!snap || !m) return [];
  const x = Math.round(m.toDeviceX(e.clientX));
  const y = Math.round(m.toDeviceY(e.clientY));
  const hits = hitTestLayout(
    { activeRoute: snap.activeRoute, screenSize: snap.screenSize, nodes: snap.nodes || [] },
    x,
    y,
  );
  if (hits.length > 0) return hits;

  // Fallback synthetic region if layout dump was unavailable or tapped empty canvas
  const pad = Math.round(Math.max(40, (snap.screenSize?.width || 1080) * 0.04));
  const left = Math.max(0, x - pad);
  const top = Math.max(0, y - pad);
  const right = Math.min(snap.screenSize?.width || x + pad, x + pad);
  const bottom = Math.min(snap.screenSize?.height || y + pad, y + pad);
  return [
    {
      designId: `${snap.activeRoute}.point:${x}x${y}`,
      testTag: null,
      ancestorTags: [],
      component: 'Point',
      label: `Point (${x}, ${y})`,
      textSnippet: '',
      bounds: { left, top, right, bottom, width: right - left, height: bottom - top },
      routeName: snap.activeRoute,
    },
  ];
}

// Stage pointer events
el.screenFrame.addEventListener('mousemove', (e) => {
  if (state.popover) return;
  const candidates = candidatesAtEvent(e);
  const top = candidates[0];
  state.hoverTarget = top || null;
  if (!top) {
    el.hoverBox.classList.add('hidden');
    return;
  }
  positionBox(el.hoverBox, top.bounds);
  el.inspectorBar.innerHTML = `
    <span class="mono accent-xp">${escapeHtml(top.designId)}</span>
    <span class="muted">·</span>
    <span>${escapeHtml(top.label)}</span>
    <span class="mono muted" style="margin-left:auto">${top.bounds.width}×${top.bounds.height}px</span>
  `;
});

el.screenFrame.addEventListener('mouseleave', () => {
  el.hoverBox.classList.add('hidden');
});

el.screenFrame.addEventListener('contextmenu', (e) => {
  e.preventDefault();
  const candidates = candidatesAtEvent(e);
  if (candidates.length === 0) return;
  el.hoverBox.classList.add('hidden');
  openPopover(candidates, e.clientX, e.clientY);
});

el.screenFrame.addEventListener('click', async (e) => {
  if (!state.tapThrough || state.busy) return;
  if (e.target.closest('.comment-pin')) return;
  const m = getScaleMetrics();
  if (!m || !state.selectedDevice) return;
  const x = Math.round(m.toDeviceX(e.clientX));
  const y = Math.round(m.toDeviceY(e.clientY));
  try {
    await api('/api/tap', {
      method: 'POST',
      body: JSON.stringify({ device: state.selectedDevice, x, y }),
    });
    setTimeout(() => snapScreen(), 650);
  } catch (err) {
    showToast(err.message, 'error');
  }
});

// Popover form submit
el.popoverForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  const text = el.popoverInput.value.trim();
  const target = currentPopoverTarget();
  if (!text || !target || !state.activeSnapshotId) return;

  try {
    if (state.popover.editingUid) {
      const res = await api(`/api/comments/${state.popover.editingUid}`, {
        method: 'PATCH',
        body: JSON.stringify({ text }),
      });
      const existing = state.comments.find((c) => c.uid === state.popover.editingUid);
      if (existing) existing.text = res.comment.text;
      state.feedbackMarkdown = res.feedbackMarkdown;
    } else {
      const res = await api('/api/comments', {
        method: 'POST',
        body: JSON.stringify({
          snapshotId: state.activeSnapshotId,
          routeName: target.routeName,
          designId: target.designId,
          testTag: target.testTag,
          ancestorTags: target.ancestorTags,
          component: target.component,
          label: target.label,
          textSnippet: target.textSnippet,
          bounds: target.bounds,
          text,
        }),
      });
      state.comments.push(res.comment);
      state.feedbackMarkdown = res.feedbackMarkdown;
    }

    const snapId = state.activeSnapshotId;
    closePopover();
    await syncAnnotatedPng(snapId).catch(() => {});
    // Refresh feedbackMarkdown in case annotatedImageRelPath was just created
    const latest = await api('/api/session');
    state.snapshots = latest.snapshots;
    state.comments = latest.comments;
    state.feedbackMarkdown = latest.feedbackMarkdown;
    renderAll();
    showToast('Saved & synced to .design-review/feedback.md', 'ok');
  } catch (err) {
    showToast(err.message, 'error');
  }
});

el.popoverInput.addEventListener('keydown', (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') {
    e.preventDefault();
    el.popoverForm.requestSubmit();
  } else if (e.key === 'Escape') {
    closePopover();
  }
});

el.popoverCloseBtn.addEventListener('click', closePopover);
el.popoverCancelBtn.addEventListener('click', closePopover);
el.popoverBackdrop.addEventListener('click', closePopover);

// Toolbar actions
el.deviceSelect.addEventListener('change', (e) => {
  state.selectedDevice = e.target.value;
});
el.refreshDevicesBtn.addEventListener('click', refreshDevices);
el.snapBtn.addEventListener('click', snapScreen);
el.heroSnapBtn.addEventListener('click', snapScreen);
el.deployBtn.addEventListener('click', deployApp);

el.toggleBoxesBtn.addEventListener('click', () => {
  state.showBoxes = !state.showBoxes;
  renderToolbarStates();
  renderOverlays();
});
el.togglePinsBtn.addEventListener('click', () => {
  state.showPins = !state.showPins;
  renderToolbarStates();
  renderOverlays();
});
el.toggleTapBtn.addEventListener('click', () => {
  state.tapThrough = !state.tapThrough;
  renderToolbarStates();
  renderStage();
  showToast(state.tapThrough ? 'Tap-Through ON: left-click taps phone & re-snaps' : 'Tap-Through OFF');
});
el.backKeyBtn.addEventListener('click', async () => {
  if (!state.selectedDevice) return;
  try {
    await api('/api/key', {
      method: 'POST',
      body: JSON.stringify({ device: state.selectedDevice, keycode: 'KEYCODE_BACK' }),
    });
    setTimeout(() => snapScreen(), 600);
  } catch (err) {
    showToast(err.message, 'error');
  }
});

el.drawerToggleBtn.addEventListener('click', () => {
  state.drawerOpen = !state.drawerOpen;
  renderDrawer();
  setTimeout(renderOverlays, 20);
});
el.drawerCloseBtn.addEventListener('click', () => {
  state.drawerOpen = false;
  renderDrawer();
  setTimeout(renderOverlays, 20);
});

el.copyPromptBtn.addEventListener('click', async () => {
  try {
    await navigator.clipboard.writeText(state.feedbackMarkdown);
    const prev = el.copyPromptBtn.textContent;
    el.copyPromptBtn.textContent = '✓ Copied Prompt to Clipboard!';
    setTimeout(() => (el.copyPromptBtn.textContent = prev), 1800);
  } catch {
    el.promptPreview.select();
    document.execCommand('copy');
  }
});

el.clearAllBtn.addEventListener('click', async () => {
  if (!confirm('Clear all design comments in this session?')) return;
  try {
    const res = await api('/api/comments', { method: 'DELETE' });
    state.comments = [];
    state.feedbackMarkdown = res.feedbackMarkdown;
    renderAll();
    showToast('Cleared all comments');
  } catch (err) {
    showToast(err.message, 'error');
  }
});

// Keyboard shortcuts (ignored while typing in textarea/input)
window.addEventListener('keydown', (e) => {
  const tag = document.activeElement?.tagName;
  if (tag === 'TEXTAREA' || tag === 'INPUT' || tag === 'SELECT') return;
  if (e.key === 's' || e.key === 'S') {
    e.preventDefault();
    snapScreen();
  } else if (e.key === 'b' || e.key === 'B') {
    state.showBoxes = !state.showBoxes;
    renderToolbarStates();
    renderOverlays();
  } else if (e.key === 'p' || e.key === 'P') {
    state.showPins = !state.showPins;
    renderToolbarStates();
    renderOverlays();
  } else if (e.key === 't' || e.key === 'T') {
    state.tapThrough = !state.tapThrough;
    renderToolbarStates();
    renderStage();
  } else if (e.key === 'f' || e.key === 'F') {
    state.drawerOpen = !state.drawerOpen;
    renderDrawer();
    setTimeout(renderOverlays, 20);
  }
});

window.addEventListener('resize', () => renderOverlays());

// Initial boot
async function init() {
  await refreshDevices();
  try {
    const session = await api('/api/session');
    state.snapshots = session.snapshots || [];
    state.comments = session.comments || [];
    state.feedbackMarkdown = session.feedbackMarkdown || '';
    state.activeSnapshotId = state.snapshots[0]?.id || null;
  } catch (err) {
    showToast(`Failed to load session: ${err.message}`, 'error');
  }
  renderAll();
}

init();
