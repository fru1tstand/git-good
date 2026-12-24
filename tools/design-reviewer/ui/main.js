import { App, applyDocumentTheme, applyHostStyleVariables } from '@modelcontextprotocol/ext-apps';
import { createLiveMirrorClient } from './live-mirror.js';
import { initOverlays } from './overlays.js';
import { initViewport } from './viewport.js';
import { initPopover } from './popover.js';
import { initTimeMachineBar } from './timemachine-bar.js';
import { initFeedbackDrawer } from './feedback-drawer.js';

const MAX_IN_FLIGHT = 20;
const MAX_IMAGE_CACHE = 32;

const app = new App({ name: 'Git Good Lab', version: '1.0.0' }, {}, { autoResize: true });
const el = Object.fromEntries([...document.querySelectorAll('[id]')].map((n) => [n.id, n]));

const state = {
  devices: [], selectedDevice: '', snapshots: [], comments: [],
  backups: [], dates: [], selectedBackup: '', selectedDate: '', selectedRoute: '',
  routes: [], scenarios: [], lastTimeMachine: null,
  viewMode: 'live',
  liveMirrorInfo: null,
  liveMeta: {
    serial: '', model: '', deviceWidth: 0, deviceHeight: 0,
    codec: null, mode: '', transport: '', state: 'idle', hasFrame: false, statusMessage: '',
  },
  ephemeralSnapshot: null,
  capturingSnapshot: false,
  activeSnapshotId: null, imageCache: new Map(),
  showBoxes: false, showPins: false,
  compactTab: 'phone', tmStripOpen: true,
  hoverTarget: null, selectedBounds: null, popover: null,
  deploying: false, timeMachineBusy: false, dispatching: false, isDragging: false,
  inFlight: 0, connected: false, lastToolResult: null, pendingInitArgs: null,
};

function escapeHtml(str) {
  return String(str ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

function formatTime(iso) {
  if (!iso) return '';
  try { return new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', second: '2-digit' }); }
  catch { return ''; }
}

let toastTimer = null;
function showToast(msg, kind = '') {
  el.toast.textContent = msg;
  el.toast.className = `toast ${kind}`.trim();
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.toast.classList.add('hidden'), 3600);
}

function showBanner(msg, kind = '') {
  el.statusBannerText.textContent = msg;
  el.statusBanner.className = `status-banner ${kind}`.trim();
}
function hideBanner() { el.statusBanner.classList.add('hidden'); }

let serialChain = Promise.resolve();
function runSerialized(fn) {
  const next = serialChain.then(fn, fn);
  serialChain = next.catch(() => {});
  return next;
}

function extractToolPayload(result) {
  if (result?.structuredContent && typeof result.structuredContent === 'object') return result.structuredContent;
  const text = result?.content?.[0]?.text;
  if (typeof text === 'string' && text.trim()) {
    try { return JSON.parse(text); } catch { return { text }; }
  }
  return {};
}

async function callTool(name, args = {}, options = {}) {
  if (state.inFlight >= MAX_IN_FLIGHT) {
    const err = new Error('Too many pending tool requests; waiting for device response.');
    showBanner(err.message, 'error');
    throw err;
  }
  state.inFlight += 1;
  try {
    const reqOpts = options.timeout ? { timeout: options.timeout } : undefined;
    const result = await app.callServerTool({ name, arguments: args }, reqOpts);
    const payload = extractToolPayload(result);
    if (result?.isError) {
      const errMsg = payload?.error || result?.content?.[0]?.text || `Tool ${name} failed`;
      showBanner(errMsg, 'error');
      throw new Error(errMsg);
    }
    return payload;
  } finally { state.inFlight = Math.max(0, state.inFlight - 1); }
}

function cacheSnapshotImage(snapshotId, dataUrl) {
  if (!snapshotId || !dataUrl) return;
  if (state.imageCache.has(snapshotId)) state.imageCache.delete(snapshotId);
  state.imageCache.set(snapshotId, dataUrl);
  while (state.imageCache.size > MAX_IMAGE_CACHE) state.imageCache.delete(state.imageCache.keys().next().value);
}

async function ensureSnapshotImage(snapshotId) {
  if (!snapshotId) return null;
  return state.imageCache.get(snapshotId) || null;
}

function hasOnlineDevice() {
  return Boolean(
    state.selectedDevice && state.devices.some((d) => d.serial === state.selectedDevice && d.state === 'device'),
  );
}

function activeSnapshot() {
  if (state.viewMode !== 'snapshot') return null;
  if (state.ephemeralSnapshot && state.ephemeralSnapshot.id === state.activeSnapshotId) {
    return state.ephemeralSnapshot;
  }
  return state.snapshots.find((s) => s.id === state.activeSnapshotId) || null;
}

function discardEphemeralSnapshot() {
  const eph = state.ephemeralSnapshot;
  if (!eph) return;
  state.ephemeralSnapshot = null;
  state.imageCache.delete(eph.id);
  if (state.activeSnapshotId === eph.id) state.activeSnapshotId = null;
}

function enterLiveMode({ forceReconnect = false } = {}) {
  ctx.closePopover?.({ skipReturnToLive: true });
  discardEphemeralSnapshot();
  state.viewMode = 'live';
  state.activeSnapshotId = null;
  state.selectedBounds = null;
  state.hoverTarget = null;
  el.hoverBox.classList.add('hidden');
  ctx.liveMirror?.setFrozen(false);
  if (hasOnlineDevice()) {
    ctx.liveMirror?.connect(state.selectedDevice, { force: forceReconnect });
  } else {
    ctx.liveMirror?.disconnect({ clearCanvas: true });
  }
  if (window.innerWidth < 960) setCompactTab('phone');
  ctx.renderAll();
  setTimeout(() => ctx.syncFrameBounds?.(), 20);
}

function clearInMemoryFeedback() {
  ctx.closePopover?.({ skipReturnToLive: true });
  state.comments = [];
  state.snapshots = [];
  state.ephemeralSnapshot = null;
  state.activeSnapshotId = null;
  state.selectedBounds = null;
  state.hoverTarget = null;
  state.imageCache.clear();
  if (hasOnlineDevice()) {
    enterLiveMode();
  } else {
    state.viewMode = 'live';
    ctx.renderAll();
  }
}

async function openSavedSnapshot(snapshotId, { selectedBounds = null } = {}) {
  if (!snapshotId) return;
  ctx.closePopover?.({ skipReturnToLive: true });
  discardEphemeralSnapshot();
  state.viewMode = 'snapshot';
  state.activeSnapshotId = snapshotId;
  state.selectedBounds = selectedBounds;
  if (window.innerWidth < 960) setCompactTab('phone');
  ctx.renderAll();
}

function setCompactTab(tab) {
  const mapped = tab === 'viewport' ? 'phone' : tab;
  if (!['phone', 'timemachine', 'feedback'].includes(mapped)) return;
  state.compactTab = mapped;
  el.appShell.dataset.compactTab = mapped;
  for (const btn of el.compactTabs.querySelectorAll('.compact-tab')) btn.classList.toggle('active', btn.dataset.tab === mapped);
  if (mapped === 'phone') setTimeout(() => ctx.syncFrameBounds?.(), 20);
}

let pendingConfirmAction = null;
function openConfirmModal({ title, body, confirmLabel = 'Confirm', destructive = true, onConfirm }) {
  el.confirmModalTitle.textContent = title;
  el.confirmModalBody.textContent = body;
  el.confirmModalConfirmBtn.textContent = confirmLabel;
  el.confirmModalConfirmBtn.className = `btn ${destructive ? 'btn-destructive' : 'btn-commit'}`;
  pendingConfirmAction = onConfirm;
  el.confirmModalBackdrop.classList.remove('hidden');
}
function closeConfirmModal() { pendingConfirmAction = null; el.confirmModalBackdrop.classList.add('hidden'); }

function applyHostContext(hostCtx) {
  if (!hostCtx) return;
  if (hostCtx.theme) applyDocumentTheme(hostCtx.theme);
  if (hostCtx.styles?.variables) applyHostStyleVariables(hostCtx.styles.variables);
}

function applyToolBootstrap(payload) {
  if (!payload || typeof payload !== 'object') return;
  state.lastToolResult = payload;
  if (payload.initialTab) setCompactTab(payload.initialTab);
  if (payload.device) state.selectedDevice = payload.device;
  if (Array.isArray(payload.availableRoutes) && payload.availableRoutes.length) state.routes = payload.availableRoutes;
  if (Array.isArray(payload.availableScenarios) && payload.availableScenarios.length) state.scenarios = payload.availableScenarios;
  if (payload.route) {
    state.selectedRoute = payload.route;
    if (el.routeSelect.querySelector(`option[value="${CSS.escape(payload.route)}"]`)) {
      el.routeSelect.value = payload.route;
    }
  }
}

function renderDevices() {
  el.deviceSelect.innerHTML = '';
  if (state.devices.length === 0) {
    const opt = document.createElement('option');
    opt.value = '';
    opt.textContent = 'No ADB devices';
    el.deviceSelect.appendChild(opt);
    return;
  }
  for (const d of state.devices) {
    const opt = document.createElement('option');
    opt.value = d.serial;
    opt.textContent = `${d.model || d.serial} (${d.state === 'device' ? d.serial : d.state})`;
    if (d.serial === state.selectedDevice) opt.selected = true;
    el.deviceSelect.appendChild(opt);
  }
}

function renderToolbarStates() {
  const online = hasOnlineDevice();
  const isLive = state.viewMode === 'live';
  el.appShell.dataset.viewMode = state.viewMode;
  el.appShell.dataset.tmOpen = String(state.tmStripOpen);

  el.liveViewBtn.disabled = !online;
  el.liveViewBtn.classList.toggle('active', isLive && online);
  el.liveViewBtn.classList.toggle('return-cta', !isLive && online);
  el.liveViewBtnLabel.textContent = !online ? 'Offline' : isLive ? 'Live' : 'Back to Live';

  el.toggleBoxesBtn.classList.toggle('active', state.showBoxes);
  el.compactBoxesBtn.classList.toggle('active', state.showBoxes);
  el.togglePinsBtn.classList.toggle('active', state.showPins);
  el.compactPinsBtn.classList.toggle('active', state.showPins);
  el.toggleTmStripBtn.classList.toggle('active', state.tmStripOpen);
}

const ctx = {
  app, state, el, escapeHtml, formatTime, showToast, showBanner, hideBanner,
  runSerialized, callTool, cacheSnapshotImage, ensureSnapshotImage,
  hasOnlineDevice, activeSnapshot, discardEphemeralSnapshot, clearInMemoryFeedback,
  enterLiveMode, openSavedSnapshot, setCompactTab, openConfirmModal,
  renderAll: () => {
    renderDevices();
    renderToolbarStates();
    ctx.renderTimeMachine?.();
    ctx.renderFilmstrip?.();
    ctx.renderStage?.();
    ctx.renderDrawer?.();
  },
};

ctx.liveMirror = createLiveMirrorClient(ctx);
initOverlays(ctx);
initViewport(ctx);
initPopover(ctx);
initTimeMachineBar(ctx);
initFeedbackDrawer(ctx);

async function refreshSession() {
  const session = await callTool('get_session_state', {});
  state.lastTimeMachine = session.lastTimeMachine || null;
  if (session.liveMirror) state.liveMirrorInfo = session.liveMirror;

  const rawDevices = Array.isArray(session.devices) ? session.devices : session.devices?.devices || [];
  state.devices = rawDevices;
  if (!state.selectedDevice || !rawDevices.some((d) => d.serial === state.selectedDevice)) {
    state.selectedDevice = (rawDevices.find((d) => d.state === 'device') || rawDevices[0])?.serial || '';
  }

  state.backups = Array.isArray(session.backups) ? session.backups : session.backups?.backups || [];
  state.routes = session.routes || state.routes;
  state.scenarios = session.scenarios || state.scenarios;

  if (hasOnlineDevice()) {
    ctx.liveMirror.connect(state.selectedDevice);
  } else {
    ctx.liveMirror.disconnect({ clearCanvas: true });
  }
}

// Register SDK notification handlers BEFORE app.connect()
app.ontoolinput = ({ arguments: args }) => {
  state.pendingInitArgs = args || null;
  if (args?.initialTab) setCompactTab(args.initialTab);
  if (args?.device) state.selectedDevice = args.device;
  if (args?.route) state.selectedRoute = args.route;
};
app.ontoolresult = async (result) => {
  if (result?.isError) {
    showBanner(extractToolPayload(result)?.error || result?.content?.[0]?.text || 'Launch error', 'error');
    return;
  }
  applyToolBootstrap(extractToolPayload(result));
  if (state.connected) await refreshSession().catch(() => {});
  ctx.renderAll();
};
app.ontoolcancelled = ({ reason }) => showBanner(reason ? `Tool cancelled: ${reason}` : 'Tool execution cancelled', 'error');
app.onhostcontextchanged = (hostCtx) => applyHostContext(hostCtx);

el.statusBannerClose.addEventListener('click', hideBanner);
el.confirmModalCloseBtn.addEventListener('click', closeConfirmModal);
el.confirmModalCancelBtn.addEventListener('click', closeConfirmModal);
el.confirmModalConfirmBtn.addEventListener('click', async () => {
  const fn = pendingConfirmAction;
  closeConfirmModal();
  if (fn) await fn();
});
for (const btn of el.compactTabs.querySelectorAll('.compact-tab')) {
  btn.addEventListener('click', () => setCompactTab(btn.dataset.tab));
}
el.toggleTmStripBtn.addEventListener('click', () => {
  state.tmStripOpen = !state.tmStripOpen;
  renderToolbarStates();
  setTimeout(() => ctx.syncFrameBounds?.(), 20);
});

window.addEventListener('keydown', (e) => {
  const tag = document.activeElement?.tagName;
  if (tag === 'TEXTAREA' || tag === 'INPUT' || tag === 'SELECT') return;
  if (e.key === 'Escape') {
    if (state.popover) {
      ctx.closePopover?.();
    } else if (state.viewMode === 'snapshot' && hasOnlineDevice()) {
      enterLiveMode();
    }
  } else if (e.key === 'b' || e.key === 'B') {
    state.showBoxes = !state.showBoxes;
    ctx.renderAll();
  } else if (e.key === 'p' || e.key === 'P') {
    state.showPins = !state.showPins;
    ctx.renderAll();
  }
});

window.addEventListener('beforeunload', () => {
  ctx.liveMirror?.disconnect();
});

async function bootstrap() {
  try {
    await app.connect();
    state.connected = true;
    applyHostContext(app.getHostContext());
    await refreshSession();
    if (state.pendingInitArgs) applyToolBootstrap(state.pendingInitArgs);
    if (state.lastToolResult) applyToolBootstrap(state.lastToolResult);
    if (hasOnlineDevice()) {
      state.viewMode = 'live';
      ctx.liveMirror.connect(state.selectedDevice);
    }
    ctx.renderAll();
    if (state.backups.length > 0) {
      await ctx.selectBackup?.(state.lastTimeMachine?.backupName || state.backups[0].fileName, state.lastTimeMachine?.pinnedClockDate);
    }
  } catch (err) {
    showBanner(`Git Good Lab init error: ${err.message}`, 'error');
  }
}

bootstrap();
