import { App, applyDocumentTheme, applyHostStyleVariables } from '@modelcontextprotocol/ext-apps';
import { createLiveMirrorClient } from './live-mirror.js';
import { initOverlays } from './overlays.js';
import { initViewport } from './viewport.js';
import { initPopover } from './popover.js';
import { initTimeMachineBar } from './timemachine-bar.js';
import { initDispatchControls } from './dispatch-controls.js';
import { initFeedbackDrawer } from './feedback-drawer.js';
import { initPluginInspector } from './plugin-inspector.js';
import { initPluginRestart } from './plugin-restart.js';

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
  activeSnapshotId: null, imageCache: new Map(), pendingAssetLoads: new Map(),
  showBoxes: false, showPins: false,
  compactTab: 'phone', tmStripOpen: true,
  hoverTarget: null, selectedBounds: null, popover: null,
  deploying: false, timeMachineBusy: false, dispatching: false, isDragging: false,
  spawnCapabilities: { sidecarAlive: false, cliAvailable: false, hasCsrfToken: false, hasProjectId: false },
  dispatch: {
    sidecar: { alive: false, lsConfigured: false, hasCsrfToken: false, defaultProjectId: '', heartbeatAt: null, projectsUpdatedAt: null },
    projects: [],
    models: {},
    modelsUpdatedAt: null,
    modelsSource: 'seed',
    prefs: {
      selectedProjectId: '',
      selectedModelId: 'gemini-4-neon-high',
      autoInstallAndSnap: true,
      projectAliases: {},
      customProjects: [],
      recentDispatches: [],
    },
    selectedProjectMissing: false,
    selectedModelAvailable: true,
    refreshingCatalog: false,
    lastDispatch: null,
  },
  pluginStatus: {
    serverBootId: '',
    pending: false,
    uiChanged: false,
    uiBuildStale: false,
    backendChanged: false,
    sidecarChanged: false,
    needsViewReload: false,
    changedFiles: { ui: [], backend: [], sidecar: [] },
    restarting: false,
  },
  draftStorage: null,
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

async function copyTextToClipboard(text) {
  const value = String(text ?? '');
  if (!value) return false;
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
      return true;
    }
  } catch { /* fall back to execCommand */ }
  try {
    const ta = document.createElement('textarea');
    ta.value = value;
    ta.setAttribute('readonly', '');
    ta.style.position = 'fixed';
    ta.style.left = '-9999px';
    ta.style.top = '0';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.focus();
    ta.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(ta);
    return Boolean(ok);
  } catch {
    return false;
  }
}

let bannerFullText = '';
let bannerCopyable = false;
let bannerCopyResetTimer = null;

function showBanner(msg, kind = '') {
  const full = String(msg ?? '');
  bannerFullText = full;
  bannerCopyable = kind === 'error' && Boolean(full.trim());
  clearTimeout(bannerCopyResetTimer);

  el.statusBannerText.textContent = full;
  el.statusBanner.className = `status-banner ${kind}${bannerCopyable ? ' copyable' : ''}`.trim();
  if (bannerCopyable) {
    el.statusBanner.setAttribute('tabindex', '0');
    el.statusBanner.setAttribute('title', `Click to copy full error:\n\n${full}`);
    el.statusBannerCopyHint.textContent = 'Click to copy';
    el.statusBannerCopyHint.className = 'status-banner-copy-hint';
  } else {
    el.statusBanner.removeAttribute('tabindex');
    el.statusBanner.setAttribute('title', full);
    el.statusBannerCopyHint.className = 'status-banner-copy-hint hidden';
  }
}

function hideBanner() {
  bannerFullText = '';
  bannerCopyable = false;
  clearTimeout(bannerCopyResetTimer);
  el.statusBanner.classList.add('hidden');
}

async function copyBannerError() {
  if (!bannerCopyable || !bannerFullText) return;
  const ok = await copyTextToClipboard(bannerFullText);
  if (ok) {
    el.statusBannerCopyHint.textContent = 'Copied ✓';
    el.statusBannerCopyHint.className = 'status-banner-copy-hint copied';
    clearTimeout(bannerCopyResetTimer);
    bannerCopyResetTimer = setTimeout(() => {
      if (bannerCopyable) {
        el.statusBannerCopyHint.textContent = 'Click to copy';
        el.statusBannerCopyHint.className = 'status-banner-copy-hint';
      }
    }, 2000);
    showToast('Error copied to clipboard', 'ok');
  } else {
    showToast('Could not access clipboard in this frame', 'error');
  }
}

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
      const err = new Error(errMsg);
      if (payload?.code) err.code = payload.code;
      if (!options.silentErrorBanner) showBanner(errMsg, 'error');
      throw err;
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

async function ensureSnapshotAssets(snapshotId, { includeNodes = false } = {}) {
  if (!snapshotId) return { dataUrl: null, nodes: [] };
  const existingImg = state.imageCache.get(snapshotId) || null;
  const snap = state.snapshots.find((s) => s.id === snapshotId) || null;
  const hasNodes = !includeNodes || (Array.isArray(snap?.nodes) && snap.nodes.length > 0) || snap?._nodesLoaded;
  if (existingImg && hasNodes) {
    return { dataUrl: existingImg, nodes: snap?.nodes || [] };
  }

  const key = `${snapshotId}:${includeNodes ? 'full' : 'img'}`;
  if (state.pendingAssetLoads.has(key)) return state.pendingAssetLoads.get(key);

  const loadPromise = (async () => {
    try {
      const res = await callTool(
        'get_draft_snapshot_assets',
        { snapshotId, includeNodes },
        { silentErrorBanner: true },
      );
      if (res?.dataUrl) cacheSnapshotImage(snapshotId, res.dataUrl);
      if (includeNodes && snap) {
        snap.nodes = Array.isArray(res?.nodes) ? res.nodes : [];
        snap._nodesLoaded = true;
      }
      return { dataUrl: res?.dataUrl || state.imageCache.get(snapshotId) || null, nodes: snap?.nodes || [] };
    } catch {
      return { dataUrl: state.imageCache.get(snapshotId) || null, nodes: snap?.nodes || [] };
    } finally {
      state.pendingAssetLoads.delete(key);
    }
  })();

  state.pendingAssetLoads.set(key, loadPromise);
  return loadPromise;
}

async function ensureSnapshotImage(snapshotId) {
  if (!snapshotId) return null;
  const cached = state.imageCache.get(snapshotId);
  if (cached) return cached;
  const { dataUrl } = await ensureSnapshotAssets(snapshotId, { includeNodes: false });
  return dataUrl;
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

async function clearInMemoryFeedback({ persist = false } = {}) {
  ctx.closePopover?.({ skipReturnToLive: true });
  state.comments = [];
  state.snapshots = [];
  state.ephemeralSnapshot = null;
  state.activeSnapshotId = null;
  state.selectedBounds = null;
  state.hoverTarget = null;
  state.imageCache.clear();
  if (persist) {
    await callTool('clear_draft_queue', {}).catch(() => {});
  }
  if (hasOnlineDevice()) {
    enterLiveMode();
  } else {
    state.viewMode = 'live';
    ctx.renderAll();
  }
}

function removeDispatchedFeedback(uids) {
  const targetSet = new Set((Array.isArray(uids) ? uids : []).map(String));
  if (targetSet.size === 0) return;
  const removed = state.comments.filter((c) => targetSet.has(c.uid));
  if (removed.length === 0) return;
  const removedHadSnapshot = removed.some((c) => Boolean(c.snapshotId));
  const activeSnapBefore = state.activeSnapshotId;
  state.comments = state.comments.filter((c) => !targetSet.has(c.uid));
  if (removedHadSnapshot) {
    const remainingSnapIds = new Set(state.comments.map((c) => c.snapshotId).filter(Boolean));
    const prunedSnapIds = new Set();
    state.snapshots = state.snapshots.filter((s) => {
      if (remainingSnapIds.has(s.id)) return true;
      prunedSnapIds.add(s.id);
      state.imageCache.delete(s.id);
      return false;
    });
    if (activeSnapBefore && prunedSnapIds.has(activeSnapBefore)) {
      ctx.closePopover?.({ skipReturnToLive: true });
      state.selectedBounds = null;
      state.hoverTarget = null;
      if (hasOnlineDevice()) {
        enterLiveMode();
        return;
      }
      state.activeSnapshotId = state.snapshots[0]?.id || null;
      if (!state.activeSnapshotId) state.viewMode = 'live';
    }
  }
  ctx.renderAll();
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
  await ensureSnapshotAssets(snapshotId, { includeNodes: true });
  if (state.viewMode === 'snapshot' && state.activeSnapshotId === snapshotId) {
    ctx.renderStage?.();
    ctx.renderOverlays?.();
  }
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
  app, state, el, escapeHtml, formatTime, showToast, showBanner, hideBanner, copyTextToClipboard,
  runSerialized, callTool, cacheSnapshotImage, ensureSnapshotImage, ensureSnapshotAssets,
  hasOnlineDevice, activeSnapshot, discardEphemeralSnapshot, clearInMemoryFeedback, removeDispatchedFeedback,
  enterLiveMode, openSavedSnapshot, setCompactTab, openConfirmModal,
  renderAll: () => {
    renderDevices();
    renderToolbarStates();
    ctx.renderRestartButton?.();
    ctx.renderTimeMachine?.();
    ctx.renderFilmstrip?.();
    ctx.renderStage?.();
    ctx.renderDispatchControls?.();
    ctx.renderDrawer?.();
  },
};

ctx.liveMirror = createLiveMirrorClient(ctx);
initOverlays(ctx);
initViewport(ctx);
initPopover(ctx);
initTimeMachineBar(ctx);
initDispatchControls(ctx);
initFeedbackDrawer(ctx);
initPluginInspector(ctx);
initPluginRestart(ctx);

async function refreshSession(preloadedSession = null) {
  const session = preloadedSession || await callTool('get_session_state', {
    loadedUiFingerprint: ctx.getLoadedUiFingerprint?.() || '',
  });
  state.lastTimeMachine = session.lastTimeMachine || null;
  if (session.liveMirror) state.liveMirrorInfo = session.liveMirror;
  if (session.spawnCapabilities) state.spawnCapabilities = session.spawnCapabilities;
  if (session.dispatchConfig) ctx.applyDispatchCatalog?.(session.dispatchConfig);
  if (session.draftStorage) state.draftStorage = session.draftStorage;
  if (session.pluginStatus) ctx.applyPluginStatus?.(session.pluginStatus);

  // Hydrate durable server-side draft queue (preserving in-memory nodes for already-loaded snapshots)
  if (Array.isArray(session.draftSnapshots)) {
    const existingById = new Map(state.snapshots.map((s) => [s.id, s]));
    state.snapshots = session.draftSnapshots.map((s) => {
      const prev = existingById.get(s.id);
      return prev?.nodes?.length ? { ...s, nodes: prev.nodes, _nodesLoaded: true } : s;
    });
  }
  if (Array.isArray(session.draftComments)) {
    state.comments = session.draftComments;
  }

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

ctx.refreshSession = refreshSession;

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

el.statusBannerClose.addEventListener('click', (e) => {
  e.stopPropagation();
  hideBanner();
});
el.statusBanner.addEventListener('click', () => {
  void copyBannerError();
});
el.statusBanner.addEventListener('keydown', (e) => {
  if (e.key === 'Enter' || e.key === ' ') {
    e.preventDefault();
    void copyBannerError();
  }
});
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
