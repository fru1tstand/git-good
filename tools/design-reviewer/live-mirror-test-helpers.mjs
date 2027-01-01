import os from 'node:os';
import { EventEmitter } from 'node:events';
import { PassThrough } from 'node:stream';
import { createAdbService } from './lib/adb-service.mjs';

export const VALID_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=',
  'base64',
);

export const SAMPLE_SPS_PPS = Buffer.from([0, 0, 0, 1, 0x67, 0x64, 0x00, 0x34, 0, 0, 0, 1, 0x68, 0xee]);
export const SAMPLE_IDR = Buffer.from([0, 0, 0, 1, 0x65, 0xb8, 0x40, 0xf7]);
export const SAMPLE_P_FRAME = Buffer.from([0, 0, 0, 1, 0x41, 0xe2, 0x20, 0x8b]);

export function emitSampleHubStream(cbs, {
  displayId = 0,
  width = 1080,
  height = 2520,
  correction = 0,
  timestampMs = 16,
  includeFrame = true,
  isKeyframe = true,
  configPayload = SAMPLE_SPS_PPS,
  framePayload = SAMPLE_IDR,
} = {}) {
  cbs.onConnected?.();
  cbs.onConfig?.({
    displayId,
    width,
    height,
    displayOrientation: 0,
    displayOrientationCorrection: correction,
    codec: 'avc1.640034',
    timestampMs: 0,
    payload: configPayload,
  });
  if (includeFrame) {
    cbs.onFrame?.({
      displayId,
      width,
      height,
      displayOrientation: 0,
      displayOrientationCorrection: correction,
      isKeyframe,
      timestampMs,
      payload: framePayload,
    });
  }
}

export function createFakeScreenrecordSpawn({
  delayMs = 20,
  payload = Buffer.concat([SAMPLE_SPS_PPS, SAMPLE_IDR]),
  onKill,
  onEmit,
} = {}) {
  return (_cmd, _args) => {
    const child = new EventEmitter();
    child.stdout = new PassThrough();
    child.stderr = new PassThrough();
    child.kill = () => {
      onKill?.(child);
      child.emit('close', 0);
    };
    setTimeout(() => {
      if (onEmit) onEmit(child);
      else child.stdout.write(payload);
    }, delayMs);
    return child;
  };
}

export function buildDeviceHubPacket(opts = {}) {
  const {
    displayId = 0, width = 1080, height = 2520, orientation = 0, correction = 0,
    flags = 0, bitRate = 8000000, frameNumber = 1, originationTsUs = 1000n,
    presentationTsUs = 0n, payload = Buffer.alloc(0),
  } = opts;
  const header = Buffer.alloc(44);
  const view = new DataView(header.buffer, header.byteOffset, header.byteLength);
  view.setInt32(0, displayId, true);
  view.setInt32(4, width, true);
  view.setInt32(8, height, true);
  view.setUint8(12, orientation);
  view.setUint8(13, correction);
  view.setUint16(14, flags, true);
  view.setInt32(16, bitRate, true);
  view.setInt32(20, frameNumber, true);
  view.setBigInt64(24, originationTsUs, true);
  view.setBigInt64(32, presentationTsUs, true);
  view.setInt32(40, payload.length, true);
  return Buffer.concat([header, payload]);
}

export function waitForCondition(predicate, timeoutMs = 3000, message = 'Timed out waiting for condition') {
  const deadline = Date.now() + timeoutMs;
  return new Promise((resolve, reject) => {
    const check = () => {
      try {
        const val = predicate();
        if (val) {
          resolve(val);
          return;
        }
      } catch (err) {
        reject(err);
        return;
      }
      if (Date.now() >= deadline) {
        const msg = typeof message === 'function' ? message() : message;
        reject(new Error(msg));
        return;
      }
      setTimeout(check, 10);
    };
    check();
  });
}

export function createFakeAdb({ serial = 'FOLD7', model = 'SM_F966Q', pngBuffer = VALID_PNG } = {}) {
  return createAdbService({
    repoRoot: os.tmpdir(),
    execRunner: async (_cmd, args) => {
      const joined = args.join(' ');
      if (joined === 'devices -l') {
        return { stdout: `List of devices attached\n${serial} device model:${model}\n`, stderr: '' };
      }
      if (joined.includes('dumpsys display')) {
        return {
          stdout: "DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=0, uniqueId='local:123', orientation=0, densityDpi=420, deviceWidth=1080, deviceHeight=2520}",
          stderr: '',
        };
      }
      if (joined.includes('screencap')) {
        return { stdout: pngBuffer, stderr: '' };
      }
      return { stdout: '', stderr: '' };
    },
    sleepFn: async () => {},
  });
}

export function createClientHarness({ onDecodeChunk, getDocumentHiddenFn, isConfigSupportedFn } = {}) {
  const drawCalls = [];
  const canvas = {
    width: 0,
    height: 0,
    getContext: () => ({
      save: () => {},
      translate: () => {},
      rotate: () => {},
      restore: () => {},
      clearRect: () => {},
      drawImage: (src, ...args) => {
        drawCalls.push({ src, args });
      },
    }),
  };

  const state = {
    selectedDevice: 'FOLD7',
    devices: [{ serial: 'FOLD7', model: 'SM_F966Q', state: 'device' }],
    viewMode: 'live',
    capturingSnapshot: false,
    deploying: false,
    timeMachineBusy: false,
    inFlight: 0,
    compactTab: 'phone',
    liveMirrorInfo: null,
    liveMeta: {
      serial: '', model: '', deviceWidth: 0, deviceHeight: 0,
      codec: null, mode: '', transport: '', state: 'idle', hasFrame: false, statusMessage: '',
      degradedReason: '', lastError: '', fps: 0, orientationCorrection: 0,
    },
  };

  const statuses = [];
  const toasts = [];
  const reportedIssues = [];
  let resetDismissalCount = 0;
  const visibilityTarget = new EventTarget();
  const ctx = {
    state,
    el: { liveCanvas: canvas },
    callTool: async () => ({}),
    showToast: (msg, kind) => toasts.push({ msg, kind }),
    renderLiveStatus: () => statuses.push({ ...state.liveMeta }),
    syncFrameBounds: () => {},
    reportMirrorIssue: (issue) => reportedIssues.push(issue),
    resetMirrorIssueDismissal: () => { resetDismissalCount += 1; },
  };

  let nextRafId = 1;
  const rafTimers = new Map();
  const requestAnimationFrameFn = (cb) => {
    const id = nextRafId++;
    const t = setTimeout(() => {
      rafTimers.delete(id);
      cb(Date.now());
    }, 5);
    rafTimers.set(id, t);
    return id;
  };
  const cancelAnimationFrameFn = (id) => {
    const t = rafTimers.get(id);
    if (t) {
      clearTimeout(t);
      rafTimers.delete(id);
    }
  };

  const decoders = [];
  const decodedChunks = [];
  const createdFrames = [];

  class StubEncodedVideoChunk {
    constructor(init) {
      this.type = init.type;
      this.timestamp = init.timestamp;
      this.data = init.data;
    }
  }

  class StubVideoDecoder {
    static async isConfigSupported(cfg) {
      if (isConfigSupportedFn) return isConfigSupportedFn(cfg);
      return { supported: true, config: cfg };
    }
    constructor({ output, error }) {
      this.output = output;
      this.error = error;
      this.state = 'unconfigured';
      this.decodeQueueSize = 0;
      decoders.push(this);
    }
    configure() {
      this.state = 'configured';
    }
    decode(chunk) {
      decodedChunks.push(chunk);
      if (onDecodeChunk) {
        onDecodeChunk(chunk, this, {
          emitFrame: (ts = chunk.timestamp, w = 1080, h = 2520) => {
            const frame = {
              codedWidth: w,
              codedHeight: h,
              displayWidth: w,
              displayHeight: h,
              timestamp: ts,
              closed: false,
              close() { this.closed = true; },
            };
            createdFrames.push(frame);
            this.output(frame);
            return frame;
          },
          emitError: (err = new Error('decode failed')) => {
            this.state = 'closed';
            this.error(err);
          },
        });
        return;
      }
      const frame = {
        codedWidth: 1080,
        codedHeight: 2520,
        displayWidth: 1080,
        displayHeight: 2520,
        timestamp: chunk.timestamp,
        closed: false,
        close() { this.closed = true; },
      };
      createdFrames.push(frame);
      this.output(frame);
    }
    close() {
      this.state = 'closed';
    }
  }

  const bitmapDraws = [];
  const createImageBitmapFn = async () => {
    const bmp = { width: 1080, height: 2520, kind: 'png-bitmap', closed: false, close() { this.closed = true; } };
    bitmapDraws.push(bmp);
    return bmp;
  };

  return {
    ctx,
    state,
    canvas,
    drawCalls,
    statuses,
    toasts,
    reportedIssues,
    getResetDismissalCount: () => resetDismissalCount,
    visibilityTarget,
    decoders,
    decodedChunks,
    createdFrames,
    bitmapDraws,
    clientOptions: {
      resyncCooldownMs: 30,
      stallTimeoutMs: 60,
      resyncTimeoutMs: 60,
      manualEscalateTimeoutMs: 90,
      reconnectBackoffBaseMs: 30,
      reconnectBackoffMaxMs: 60,
      reconnectCloseWaitMs: 50,
      getDocumentHiddenFn: getDocumentHiddenFn || (() => false),
      visibilityTarget,
      VideoDecoderCtor: StubVideoDecoder,
      EncodedVideoChunkCtor: StubEncodedVideoChunk,
      requestAnimationFrameFn,
      cancelAnimationFrameFn,
      createImageBitmapFn,
    },
  };
}

export function makeFeedbackDrawerHarness({ viewMode = 'live', devices = [], hasOnlineDevice = false } = {}) {
  const makeClassList = (initial = []) => {
    const set = new Set(initial);
    return {
      add: (...cls) => cls.forEach((c) => set.add(c)),
      remove: (...cls) => cls.forEach((c) => set.delete(c)),
      toggle: (c, force) => {
        if (force === undefined) {
          if (set.has(c)) { set.delete(c); return false; }
          set.add(c); return true;
        }
        if (force) set.add(c); else set.delete(c);
        return Boolean(force);
      },
      contains: (c) => set.has(c),
    };
  };

  const makeMockNode = () => {
    const node = {
      className: '', innerHTML: '', textContent: '', dataset: {}, children: [],
      classList: makeClassList(),
      addEventListener: () => {},
      appendChild: (c) => { node.children.push(c); return c; },
      querySelector: () => makeMockNode(),
    };
    return node;
  };

  let cardBtn = null;
  let statusSpan = null;
  const liveDeviceSlot = {
    classList: makeClassList(['hidden']),
    _html: '',
    set innerHTML(val) {
      this._html = val;
      if (!val.trim()) {
        cardBtn = null;
        statusSpan = null;
        return;
      }
      const clsMatch = val.match(/class="([^"]*)"/);
      const titleMatch = val.match(/title="([^"]*)"/);
      const statusMatch = val.match(/<span class="live-card-status">([\s\S]*)<\/span>\s*<\/button>/);
      const listeners = {};
      statusSpan = { innerHTML: statusMatch ? statusMatch[1] : '' };
      cardBtn = {
        classList: makeClassList((clsMatch?.[1] || '').split(/\s+/).filter(Boolean)),
        title: titleMatch?.[1] || '',
        addEventListener: (ev, fn) => { listeners[ev] = fn; },
        click: () => listeners.click?.(),
        querySelector: (sel) => (sel === '.live-card-status' ? statusSpan : null),
      };
    },
    get innerHTML() { return this._html; },
    querySelector: (sel) => (sel === '#drawerLiveCard' ? cardBtn : null),
  };

  const events = [];
  const toolCalls = [];
  const deletedUids = [];
  const state = {
    viewMode,
    selectedDevice: 'FOLD7',
    devices,
    snapshots: [],
    comments: [],
    liveMeta: { state: 'streaming' },
    dispatch: { prefs: {}, sidecar: {} },
    dispatching: false,
  };
  const noopBtn = { disabled: false, textContent: '', title: '', addEventListener: () => {} };
  const ctx = {
    app: { getHostCapabilities: () => ({}) },
    state,
    el: {
      liveDeviceSlot,
      drawerOpenBadge: { textContent: '' },
      compactFeedbackBadge: { textContent: '' },
      snapCountBadge: { textContent: '', classList: makeClassList(['hidden']) },
      addressCommentsBtn: { ...noopBtn },
      copyPromptBtn: { ...noopBtn },
      clearDraftsBtn: { ...noopBtn },
      commentsList: makeMockNode(),
    },
    escapeHtml: (s) => String(s ?? ''),
    formatTime: () => '',
    showToast: () => {},
    showBanner: () => {},
    copyTextToClipboard: async () => true,
    callTool: async (name, args) => {
      toolCalls.push({ name, args });
      if (name === 'delete_draft_comment') deletedUids.push(args.uid);
      return {};
    },
    hasOnlineDevice: () => hasOnlineDevice,
    openConfirmModal: () => {},
    ensureSnapshotImage: async () => null,
    enterLiveMode: () => events.push('enterLiveMode'),
    liveMirror: { resync: (opts) => events.push(['resync', opts]) },
    renderAll: () => ctx.renderDrawer?.(),
  };

  const withMockDocument = (fn) => {
    const prevDocument = globalThis.document;
    globalThis.document = { createElement: () => makeMockNode() };
    try {
      return fn();
    } finally {
      globalThis.document = prevDocument;
    }
  };

  return {
    ctx,
    state,
    events,
    toolCalls,
    deletedUids,
    getCardBtn: () => cardBtn,
    getStatusSpan: () => statusSpan,
    withMockDocument,
  };
}
