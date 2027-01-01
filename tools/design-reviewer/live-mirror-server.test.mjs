import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { EventEmitter } from 'node:events';
import { PassThrough } from 'node:stream';

import {
  createLiveMirrorServer,
  FRAME_FLAG_CONFIG,
  FRAME_FLAG_KEYFRAME,
  FRAME_KIND_H264,
  FRAME_KIND_PNG,
} from './lib/live-mirror-server.mjs';
import { computeSidecarSnapshot, createPluginStatusService } from './lib/plugin-status.mjs';
import { createAdbService } from './lib/adb-service.mjs';
import {
  SAMPLE_P_FRAME,
  VALID_PNG,
  createFakeAdb,
  createFakeScreenrecordSpawn,
  emitSampleHubStream,
  waitForCondition,
} from './live-mirror-test-helpers.mjs';

test('live-mirror-server uses device-hub primary with config/keyframe framing, dynamic displayId, and downgrades on failure', async () => {
  const adb = createFakeAdb();
  const sentHubMsgs = [];
  let hubClosed = false;
  const fakeOpenHub = (cbs) => {
    setTimeout(() => emitSampleHubStream(cbs, {
      displayId: 2,
      width: 1968,
      height: 2184,
      correction: 1,
      timestampMs: 16,
      configPayload: Buffer.from([0, 0, 0, 1, 0x67, 0x64, 0x00, 0x34, 0, 0, 0, 1, 0x68, 0xee]),
      framePayload: Buffer.from([0, 0, 0, 1, 0x65, 0xb8, 0x40]),
    }), 20);
    return {
      isOpen: () => !hubClosed,
      sendJson: (obj) => { sentHubMsgs.push(obj); return true; },
      close: () => { hubClosed = true; },
    };
  };

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: fakeOpenHub,
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws.binaryType = 'arraybuffer';

    const metas = [];
    const bins = [];
    await new Promise((resolve, reject) => {
      const timeout = setTimeout(() => reject(new Error('Timed out waiting for Device Hub packets')), 3000);
      ws.addEventListener('message', (evt) => {
        if (typeof evt.data === 'string') {
          metas.push(JSON.parse(evt.data));
        } else {
          const view = new DataView(evt.data);
          bins.push({ kind: view.getUint8(0), flags: view.getUint8(1), w: view.getUint32(2, false), h: view.getUint32(6, false) });
          if (bins.length >= 2) {
            clearTimeout(timeout);
            resolve();
          }
        }
      });
      ws.addEventListener('error', (err) => { clearTimeout(timeout); reject(err); });
    });

    assert.equal(bins[0].kind, FRAME_KIND_H264);
    assert.equal(bins[0].flags, FRAME_FLAG_CONFIG | (1 << 2));
    assert.equal(bins[1].flags, FRAME_FLAG_KEYFRAME | (1 << 2));
    assert.ok(metas.some((m) => m.type === 'meta' && m.backend === 'device-hub' && m.orientationCorrection === 1));

    ws.send(JSON.stringify({ type: 'touch', action: 'DOWN', nx: 0.5, ny: 0.5 }));
    await new Promise((r) => setTimeout(r, 40));
    assert.deepEqual(sentHubMsgs[0], { type: 'motion', x: 984, y: 1092, action: 0, displayId: 2, isMouse: false });

    ws.close();
    await new Promise((r) => setTimeout(r, 40));
    assert.equal(hubClosed, true);
  } finally {
    await mirror.stop();
  }
});

test('live-mirror-server authenticates WebSocket, streams capped screenrecord H.264 + PNG fallback, forwards input, and tears down cleanly', async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-mirror-test-'));
  const adbCalls = [];
  const spawnCalls = [];
  let spawnedProc = null;
  let killed = false;

  const mockExec = async (cmd, args) => {
    adbCalls.push({ cmd, args });
    const joined = args.join(' ');
    if (joined === 'devices -l') {
      return { stdout: 'List of devices attached\nFOLD7 device model:SM_F966Q\n', stderr: '' };
    }
    if (joined.includes('dumpsys display')) {
      return {
        stdout: "DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=0, uniqueId='local:4630946872173396372', orientation=0, densityDpi=420, deviceWidth=1080, deviceHeight=2520}",
        stderr: '',
      };
    }
    if (joined.includes('screencap')) return { stdout: VALID_PNG, stderr: '' };
    return { stdout: '', stderr: '' };
  };

  const fakeSpawn = (cmd, args) => {
    spawnCalls.push({ cmd, args });
    const child = new EventEmitter();
    child.stdout = new PassThrough();
    child.stderr = new PassThrough();
    child.kill = () => {
      killed = true;
      child.emit('close', 0);
    };
    spawnedProc = child;
    setTimeout(() => {
      const sc = Buffer.from([0x00, 0x00, 0x00, 0x01]);
      const sps = Buffer.from([0x67, 0x64, 0x00, 0x34, 0xac, 0xb4]);
      const pps = Buffer.from([0x68, 0xee, 0x06, 0xf2, 0xc0]);
      const idr = Buffer.from([0x65, 0xb8, 0x40, 0xf7, 0xfe, 0x5a]);
      child.stdout.write(Buffer.concat([sc, sps, sc, pps, sc, idr]));
    }, 25);
    return child;
  };

  const adb = createAdbService({ repoRoot: root, execRunner: mockExec, sleepFn: async () => {} });
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: false,
    spawnFn: fakeSpawn,
    displayWatchIntervalMs: 0,
    pngFallbackIntervalMs: 50,
  });

  try {
    const info = await mirror.start();
    assert.ok(info.port > 0);
    assert.ok(info.wsUrl.startsWith('ws://127.0.0.1:'));

    await assert.rejects(
      () => new Promise((resolve, reject) => {
        const badWs = new WebSocket(`${info.wsUrl}?device=FOLD7&token=wrong`);
        badWs.addEventListener('open', () => { badWs.close(); resolve(); });
        badWs.addEventListener('error', () => reject(new Error('rejected')));
      }),
    );

    const receivedTexts = [];
    const receivedKinds = [];

    const ws = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws.binaryType = 'arraybuffer';

    await new Promise((resolve, reject) => {
      const timeout = setTimeout(() => reject(new Error('Timed out waiting for H.264 frame')), 3000);
      ws.addEventListener('message', (evt) => {
        if (typeof evt.data === 'string') {
          receivedTexts.push(JSON.parse(evt.data));
        } else {
          const view = new DataView(evt.data);
          const kind = view.getUint8(0);
          const flags = view.getUint8(1);
          const w = view.getUint32(2, false);
          const h = view.getUint32(6, false);
          receivedKinds.push({ kind, flags, w, h });
          if (kind === FRAME_KIND_H264 && (flags & FRAME_FLAG_KEYFRAME) !== 0) {
            clearTimeout(timeout);
            resolve();
          }
        }
      });
      ws.addEventListener('error', (err) => { clearTimeout(timeout); reject(err); });
    });

    assert.equal(receivedKinds[0].kind, FRAME_KIND_H264);
    assert.equal(receivedKinds[0].flags, FRAME_FLAG_CONFIG);
    assert.equal(receivedKinds[1].kind, FRAME_KIND_H264);
    assert.equal(receivedKinds[1].flags, FRAME_FLAG_KEYFRAME);
    assert.equal(receivedKinds[1].w, 1080);
    assert.equal(receivedKinds[1].h, 2520);
    assert.ok(receivedTexts.some((m) => m.type === 'meta' && m.codec === 'avc1.640034' && m.backend === 'screenrecord'));
    assert.ok(spawnCalls.some((c) => c.args.includes('--size=544x1280')));

    ws.send(JSON.stringify({ type: 'tap', x: 540, y: 1200 }));
    await new Promise((r) => setTimeout(r, 80));
    assert.ok(adbCalls.some((c) => c.args.includes('tap') && c.args.includes('540') && c.args.includes('1200')));

    // Non-permanent request_png_fallback must be ignored (never auto-downgrade transient errors)
    ws.send(JSON.stringify({ type: 'request_png_fallback', reason: 'transient' }));
    await new Promise((r) => setTimeout(r, 60));
    assert.equal(receivedTexts.some((m) => m.mode === 'png'), false);

    await new Promise((resolve, reject) => {
      const timeout = setTimeout(() => reject(new Error('Timed out waiting for PNG fallback frame')), 3000);
      const onMsg = (evt) => {
        if (evt.data instanceof ArrayBuffer && new DataView(evt.data).getUint8(0) === FRAME_KIND_PNG) {
          clearTimeout(timeout);
          ws.removeEventListener('message', onMsg);
          resolve();
        }
      };
      ws.addEventListener('message', onMsg);
      ws.send(JSON.stringify({ type: 'request_png_fallback', permanent: true, reason: 'test' }));
    });

    ws.close();
    await new Promise((r) => setTimeout(r, 80));
    assert.equal(mirror.getActiveSessionCount(), 0);
    assert.ok(spawnedProc);
    assert.equal(killed, true);
  } finally {
    await mirror.stop();
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('live-mirror-server automatically downgrades to screenrecord when device-hub fails before first frame', async () => {
  const adb = createFakeAdb();
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: { ensureReady: async () => { throw new Error('android CLI missing'); }, stop: () => {} },
    spawnFn: createFakeScreenrecordSpawn(),
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws.binaryType = 'arraybuffer';
    const metas = [];

    await new Promise((resolve, reject) => {
      const timeout = setTimeout(() => reject(new Error('Timed out waiting for screenrecord fallback')), 3000);
      ws.addEventListener('message', (evt) => {
        if (typeof evt.data === 'string') {
          metas.push(JSON.parse(evt.data));
        } else {
          const view = new DataView(evt.data);
          if (view.getUint8(0) === FRAME_KIND_H264 && (view.getUint8(1) & FRAME_FLAG_KEYFRAME) !== 0) {
            clearTimeout(timeout);
            resolve();
          }
        }
      });
      ws.addEventListener('error', (err) => { clearTimeout(timeout); reject(err); });
    });

    assert.ok(metas.some((m) => m.type === 'meta' && m.backend === 'screenrecord'));
    ws.close();
    await new Promise((r) => setTimeout(r, 40));
  } finally {
    await mirror.stop();
  }
});

test('live-mirror-server invalidates shared endpoint and falls back to screenrecord H.264 on another view rejection', async () => {
  const adb = createFakeAdb();
  let ensureReadyCalls = 0;
  let invalidateCount = 0;
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    spawnFn: createFakeScreenrecordSpawn(),
    deviceHubManager: {
      ensureReady: async () => {
        ensureReadyCalls += 1;
        return { port: 11111, wsUrl: 'ws://127.0.0.1:11111/mirror/ws', owned: false };
      },
      invalidateEndpoint: () => { invalidateCount += 1; },
      stop: () => {},
    },
    openDeviceHubSessionFn: ({ onConnected, onError }) => {
      setTimeout(() => {
        onConnected?.();
        onError?.(new Error('Mirroring was opened in another view'));
      }, 10);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws.binaryType = 'arraybuffer';
    const metas = [];
    await new Promise((resolve, reject) => {
      const timeout = setTimeout(() => reject(new Error('Timed out waiting for screenrecord H.264 fallback')), 3000);
      ws.addEventListener('message', (evt) => {
        if (typeof evt.data === 'string') {
          metas.push(JSON.parse(evt.data));
        } else {
          const view = new DataView(evt.data);
          if (view.getUint8(0) === FRAME_KIND_H264 && (view.getUint8(1) & FRAME_FLAG_KEYFRAME) !== 0) {
            clearTimeout(timeout);
            resolve();
          }
        }
      });
      ws.addEventListener('error', (err) => { clearTimeout(timeout); reject(err); });
    });

    assert.equal(ensureReadyCalls, 1);
    assert.ok(invalidateCount >= 1);
    const lastMeta = metas.filter((m) => m.type === 'meta').pop();
    assert.equal(lastMeta.backend, 'screenrecord');
    assert.equal(lastMeta.mode, 'h264');
    assert.match(lastMeta.degradedReason, /another view/i);
    ws.close();
    await new Promise((r) => setTimeout(r, 40));
  } finally {
    await mirror.stop();
  }
});

test('live-mirror-server handles request_resync without downgrading device-hub or burning deviceHubRetried', async () => {
  const adb = createFakeAdb();
  const sessions = [];
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      const sess = { closed: false, id: sessions.length + 1 };
      sessions.push(sess);
      setTimeout(() => {
        if (!sess.closed) emitSampleHubStream(cbs, { timestampMs: sess.id * 16 });
      }, 15);
      return { isOpen: () => !sess.closed, sendJson: () => true, close: () => { sess.closed = true; } };
    },
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws.binaryType = 'arraybuffer';
    const statuses = [];
    const frames = [];
    ws.addEventListener('message', (evt) => {
      if (typeof evt.data === 'string') {
        const msg = JSON.parse(evt.data);
        if (msg.type === 'status') statuses.push(msg);
      } else {
        const view = new DataView(evt.data);
        frames.push({ kind: view.getUint8(0), flags: view.getUint8(1), ts: view.getUint32(10, false) });
      }
    });

    await waitForCondition(() => frames.length >= 2, 2000, 'Initial config + keyframe');
    assert.equal(sessions.length, 1);

    ws.send(JSON.stringify({ type: 'request_resync', reason: 'manual' }));
    await waitForCondition(() => frames.length >= 4 && statuses.some((s) => s.state === 'streaming' && s.backend === 'device-hub'), 2000, 'Resync 1');
    assert.equal(sessions.length, 2);
    assert.equal(sessions[0].closed, true);
    assert.ok(statuses.some((s) => s.state === 'resyncing' && s.backend === 'device-hub'));
    assert.equal(frames[2].flags & FRAME_FLAG_CONFIG, FRAME_FLAG_CONFIG);
    assert.equal(frames[3].flags & FRAME_FLAG_KEYFRAME, FRAME_FLAG_KEYFRAME);

    await new Promise((r) => setTimeout(r, 30));
    ws.send(JSON.stringify({ type: 'request_resync', reason: 'manual' }));
    await waitForCondition(() => frames.length >= 6, 2000, 'Resync 2');
    assert.equal(sessions.length, 3);
    assert.equal(sessions[1].closed, true);
    assert.equal(statuses.every((s) => s.backend === 'device-hub'), true);

    ws.close();
    await new Promise((r) => setTimeout(r, 40));
  } finally {
    await mirror.stop();
  }
});

test('live-mirror-server triggers resync for late-joining client when only a delta frame is recent', async () => {
  const adb = createFakeAdb();
  const sessions = [];
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 10,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      const sess = { closed: false, id: sessions.length + 1 };
      sessions.push(sess);
      setTimeout(() => {
        if (sess.closed) return;
        emitSampleHubStream(cbs, { timestampMs: 10 });
        if (sess.id === 1) {
          cbs.onFrame?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            isKeyframe: false, timestampMs: 26, payload: SAMPLE_P_FRAME,
          });
        }
      }, 15);
      return { isOpen: () => !sess.closed, sendJson: () => true, close: () => { sess.closed = true; } };
    },
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws1 = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws1.binaryType = 'arraybuffer';
    const ws1Bins = [];
    ws1.addEventListener('message', (evt) => {
      if (evt.data instanceof ArrayBuffer) ws1Bins.push(new DataView(evt.data).getUint8(1));
    });
    await waitForCondition(() => ws1Bins.length >= 3, 2000, 'Client 1 config + IDR + P');

    const ws2 = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws2.binaryType = 'arraybuffer';
    const ws2Frames = [];
    ws2.addEventListener('message', (evt) => {
      if (evt.data instanceof ArrayBuffer) {
        const view = new DataView(evt.data);
        ws2Frames.push({ flags: view.getUint8(1), ts: view.getUint32(10, false) });
      }
    });

    await waitForCondition(() => sessions.length >= 2 && ws2Frames.some((f) => (f.flags & FRAME_FLAG_KEYFRAME) !== 0), 2000, 'Client 2 fresh keyframe');
    // Client 2 must NOT receive a non-config delta frame before a keyframe
    const nonConfigFrames = ws2Frames.filter((f) => (f.flags & FRAME_FLAG_CONFIG) === 0);
    assert.ok(nonConfigFrames.length >= 1);
    assert.notEqual(nonConfigFrames[0].flags & FRAME_FLAG_KEYFRAME, 0);

    ws1.close();
    ws2.close();
    await new Promise((r) => setTimeout(r, 40));
  } finally {
    await mirror.stop();
  }
});

test('live-mirror-server deduplicates screenrecord error+close, retries H.264 with backoff, and retries shared Device Hub on 3rd failure', async () => {
  const adb = createFakeAdb();
  let spawnCount = 0;
  let hubEnsureCount = 0;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    screenrecordRetryBaseMs: 20,
    screenrecordRetryMaxMs: 40,
    deviceHubManager: {
      ensureReady: async () => {
        hubEnsureCount += 1;
        if (hubEnsureCount === 1) throw new Error('hub temporarily unavailable');
        return { port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false };
      },
      invalidateEndpoint: () => {},
      stop: () => {},
    },
    openDeviceHubSessionFn: (cbs) => {
      setTimeout(() => emitSampleHubStream(cbs, { timestampMs: 16 }), 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    spawnFn: () => {
      spawnCount += 1;
      const child = new EventEmitter();
      child.stdout = new PassThrough();
      child.stderr = new PassThrough();
      child.kill = () => {};
      setTimeout(() => {
        // Emit BOTH error and close back-to-back to verify single handling
        child.emit('error', new Error('spawn ENOENT'));
        child.emit('close', 1);
      }, 10);
      return child;
    },
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws.binaryType = 'arraybuffer';
    const statuses = [];
    const frames = [];
    ws.addEventListener('message', (evt) => {
      if (typeof evt.data === 'string') statuses.push(JSON.parse(evt.data));
      else frames.push(new DataView(evt.data).getUint8(0));
    });

    await waitForCondition(() => frames.length >= 2 && hubEnsureCount >= 2, 3000, '3rd screenrecord failure retried Device Hub');
    assert.equal(spawnCount, 3);
    assert.equal(statuses.some((m) => m.mode === 'png'), false);
    assert.ok(frames.every((k) => k === FRAME_KIND_H264));

    ws.close();
    await new Promise((r) => setTimeout(r, 40));
  } finally {
    await mirror.stop();
  }
});

test('live-mirror-server upgrades degraded screenrecord back to device-hub via request_upgrade_h264 (with streamGen overlap guard) and logs client_diag', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-upgrade-test-'));
  const logPath = path.join(tmpDir, 'live-mirror.log');
  const adb = createFakeAdb();
  let allowHub = false;
  let hubEnsureResolve = null;
  let openedHubSessions = 0;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    logFilePath: logPath,
    enableDeviceHub: true,
    deviceHubManager: {
      ensureReady: () => {
        if (!allowHub) return Promise.reject(new Error('hub down initially'));
        return new Promise((resolve) => {
          hubEnsureResolve = () => resolve({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false });
        });
      },
      invalidateEndpoint: () => {},
      stop: () => {},
    },
    openDeviceHubSessionFn: (cbs) => {
      openedHubSessions += 1;
      setTimeout(() => emitSampleHubStream(cbs, { timestampMs: 25 }), 10);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    spawnFn: createFakeScreenrecordSpawn({ delayMs: 15 }),
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws1 = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    const ws2 = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    ws1.binaryType = 'arraybuffer';
    ws2.binaryType = 'arraybuffer';
    const metas1 = [];
    ws1.addEventListener('message', (evt) => {
      if (typeof evt.data === 'string') metas1.push(JSON.parse(evt.data));
    });

    await waitForCondition(
      () => metas1.some((m) => m.type === 'meta' && m.backend === 'screenrecord'),
      2000,
      'Initially degraded to screenrecord',
    );

    // Send valid + malformed client_diag events
    ws1.send(JSON.stringify({ type: 'client_diag', event: 'bad event!', detail: { message: 'ignored' } }));
    ws1.send(JSON.stringify({ type: 'client_diag', event: 'decoder_init_error', detail: { message: 'codec reset', source: 'spoofed' } }));

    // Trigger two rapid upgrades while ensureReady is still in-flight -> streamGen cancels first
    allowHub = true;
    ws1.send(JSON.stringify({ type: 'request_upgrade_h264', reason: 'manual_pill' }));
    await waitForCondition(() => typeof hubEnsureResolve === 'function', 1000, 'First ensureReady started');
    const resolveStale = hubEnsureResolve;
    hubEnsureResolve = null;

    ws1.send(JSON.stringify({ type: 'request_upgrade_h264', reason: 'manual_pill_2' }));
    await waitForCondition(() => typeof hubEnsureResolve === 'function', 1000, 'Second ensureReady started');
    const resolveFresh = hubEnsureResolve;
    resolveStale();
    resolveFresh();

    await waitForCondition(
      () => metas1.some((m) => m.type === 'meta' && m.backend === 'device-hub' && m.degradedReason === ''),
      2000,
      'Upgraded to device-hub and cleared degradedReason',
    );
    assert.equal(openedHubSessions, 1);

    const logLines = fs.readFileSync(logPath, 'utf8').trim().split('\n').map((l) => JSON.parse(l));
    assert.equal(logLines.some((e) => e.event === 'client_bad event!'), false);
    const diagEntry = logLines.find((e) => e.event === 'client_decoder_init_error');
    assert.ok(diagEntry);
    assert.equal(diagEntry.source, 'client');
    assert.equal(diagEntry.serial, 'FOLD7');

    ws1.close();
    ws2.close();
    await new Promise((r) => setTimeout(r, 40));
  } finally {
    await mirror.stop();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('mirrorServer.stopSessions notifies restarting, releases Device Hub, and plugin-status runs onBeforeRestart before restart_mcp', async () => {
  const adb = createFakeAdb();
  let hubClosed = false;
  let invalidatedReason = null;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: {
      ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }),
      invalidateEndpoint: (r) => { invalidatedReason = r; },
      stop: () => {},
    },
    openDeviceHubSessionFn: (cbs) => {
      setTimeout(() => emitSampleHubStream(cbs, { includeFrame: false }), 15);
      return { isOpen: () => !hubClosed, sendJson: () => true, close: () => { hubClosed = true; } };
    },
    displayWatchIntervalMs: 0,
  });

  try {
    const info = await mirror.start();
    const ws = new WebSocket(`${info.wsUrl}?device=FOLD7&token=${info.token}`);
    const statuses = [];
    let closeCode = null;
    ws.addEventListener('message', (evt) => {
      if (typeof evt.data === 'string') statuses.push(JSON.parse(evt.data));
    });
    ws.addEventListener('close', (evt) => { closeCode = evt.code; });

    await waitForCondition(() => mirror.getActiveSessionCount() === 1 && statuses.some((m) => m.type === 'meta'), 2000, 'Session active');
    mirror.stopSessions('plugin_restarting');
    await waitForCondition(() => closeCode === 1001, 2000, 'Client closed with 1001');

    assert.equal(mirror.getActiveSessionCount(), 0);
    assert.equal(hubClosed, true);
    assert.equal(invalidatedReason, 'plugin_restarting');
    assert.ok(statuses.some((m) => m.type === 'status' && m.state === 'restarting' && m.message === 'plugin_restarting'));
  } finally {
    await mirror.stop();
  }

  // Verify onBeforeRestart fires before restart_mcp
  const callOrder = [];
  const tmpRepo = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-ps-order-'));
  try {
    const distHtml = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist', 'app.html');
    fs.mkdirSync(path.dirname(distHtml), { recursive: true });
    fs.writeFileSync(distHtml, '<html>data-ui-build="0000000000000000"</html>', 'utf8');
    const sidecarFp = computeSidecarSnapshot(tmpRepo).hash;
    const ps = createPluginStatusService({
      repoRoot: tmpRepo,
      appHtmlPath: distHtml,
      sidecarRespawnTimeoutMs: 500,
      execRunner: async () => ({ stdout: '', stderr: '' }),
      dispatchStore: {
        isSidecarAlive: () => true,
        readSidecarStatus: () => ({ pid: process.pid + 1000, sidecarFingerprint: sidecarFp }),
        sendSidecarRequest: async (action) => {
          callOrder.push(`ipc:${action}`);
          return { serverName: 'gitgood-lab_gitgood-lab', alreadyRunning: true };
        },
      },
      onBeforeRestart: async ({ reason }) => {
        callOrder.push(`before:${reason}`);
      },
    });
    await ps.restartPlugin();
    const beforeIdx = callOrder.indexOf('before:plugin_restarting');
    const restartIdx = callOrder.indexOf('ipc:restart_mcp');
    assert.ok(beforeIdx >= 0 && restartIdx > beforeIdx, `Expected onBeforeRestart before restart_mcp: ${JSON.stringify(callOrder)}`);
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});
