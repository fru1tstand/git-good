import test from 'node:test';
import assert from 'node:assert/strict';
import { EventEmitter } from 'node:events';
import { PassThrough } from 'node:stream';

import { createLiveMirrorServer } from './lib/live-mirror-server.mjs';
import { createLiveMirrorClient } from './ui/live-mirror.js';
import { initFeedbackDrawer } from './ui/feedback-drawer.js';
import {
  SAMPLE_IDR,
  SAMPLE_P_FRAME,
  SAMPLE_SPS_PPS,
  createClientHarness,
  createFakeAdb,
  createFakeScreenrecordSpawn,
  emitSampleHubStream,
  makeFeedbackDrawerHarness,
  waitForCondition,
} from './live-mirror-test-helpers.mjs';

test('client+server integration: freeze/unfreeze preserves latest frame and waitingForKeyframe invariant', async () => {
  const adb = createFakeAdb();
  let hubCallbacks = null;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      hubCallbacks = cbs;
      setTimeout(() => emitSampleHubStream(cbs, { timestampMs: 10 }), 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness();
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');
    await waitForCondition(() => harness.drawCalls.length === 1, 2000, 'Frame 1 painted');

    client.setFrozen(true);
    hubCallbacks.onFrame({
      displayId: 0, width: 1080, height: 2520,
      displayOrientation: 0, displayOrientationCorrection: 0,
      isKeyframe: false, timestampMs: 25, payload: SAMPLE_P_FRAME,
    });
    await waitForCondition(() => harness.createdFrames.length >= 2, 2000, 'Frame 2 decoded while frozen');
    assert.equal(harness.drawCalls.length, 1);
    assert.equal(harness.createdFrames[1].closed, false);

    // Trip decodeQueueSize > 30 while frozen so waitingForKeyframe becomes true
    harness.decoders[0].decodeQueueSize = 35;
    hubCallbacks.onFrame({
      displayId: 0, width: 1080, height: 2520,
      displayOrientation: 0, displayOrientationCorrection: 0,
      isKeyframe: false, timestampMs: 40, payload: SAMPLE_P_FRAME,
    });
    await new Promise((r) => setTimeout(r, 25));
    const decodedCountBeforeUnfreeze = harness.decodedChunks.length;
    harness.decoders[0].decodeQueueSize = 0;

    // Unfreeze: paints retained Frame 2 immediately AND preserves waitingForKeyframe=true
    client.setFrozen(false);
    assert.equal(harness.drawCalls.length, 2);

    // Subsequent delta packet must NOT be decoded before a keyframe arrives
    hubCallbacks.onFrame({
      displayId: 0, width: 1080, height: 2520,
      displayOrientation: 0, displayOrientationCorrection: 0,
      isKeyframe: false, timestampMs: 55, payload: SAMPLE_P_FRAME,
    });
    await new Promise((r) => setTimeout(r, 25));
    assert.equal(harness.decodedChunks.length, decodedCountBeforeUnfreeze);
  } finally {
    await client.destroy();
    await mirror.stop();
  }
});

test('client+server integration: single VideoDecoder error self-heals via cached SPS/PPS + request_resync despite delta burst', async () => {
  const adb = createFakeAdb();
  const sessions = [];
  let onConnectedResyncedSawStreaming = false;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      const sess = { closed: false, id: sessions.length + 1, cbs };
      sessions.push(sess);
      setTimeout(() => {
        if (sess.closed) return;
        if (sess.id === 1) {
          emitSampleHubStream(cbs, { timestampMs: 10 });
        } else {
          cbs.onConnected?.();
          // Delay resynced frames slightly to ensure onConnected didn't clobber 'resyncing'
          setTimeout(() => {
            if (!sess.closed) emitSampleHubStream(cbs, { timestampMs: 50 });
          }, 25);
        }
      }, 15);
      return { isOpen: () => !sess.closed, sendJson: () => true, close: () => { sess.closed = true; } };
    },
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness();
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');
    await waitForCondition(() => harness.drawCalls.length === 1, 2000, 'Frame 1 painted');

    // Simulate 1st VideoDecoder error followed immediately by in-flight delta burst
    const dec1 = harness.decoders[0];
    dec1.state = 'closed';
    dec1.error(new Error('hardware decoder reset'));
    assert.equal(harness.state.liveMeta.state, 'resyncing');

    for (let i = 0; i < 5; i += 1) {
      sessions[0].cbs.onFrame({
        displayId: 0, width: 1080, height: 2520,
        displayOrientation: 0, displayOrientationCorrection: 0,
        isKeyframe: false, timestampMs: 20 + i, payload: SAMPLE_P_FRAME,
      });
    }

    await waitForCondition(() => sessions.length >= 2, 2000, 'Resynced session 2 opened');
    // Before session 2 emits its IDR, state must remain 'resyncing' (not clobbered by onConnected)
    onConnectedResyncedSawStreaming = harness.state.liveMeta.state === 'streaming';
    assert.equal(onConnectedResyncedSawStreaming, false);

    await waitForCondition(() => harness.drawCalls.length >= 2, 2000, 'Frame 2 painted after recovery');
    assert.equal(harness.state.liveMeta.state, 'streaming');
    assert.equal(harness.state.liveMeta.mode, 'h264');
  } finally {
    await client.destroy();
    await mirror.stop();
  }
});

test('client+server integration: persistent decode errors keep retrying H.264 without PNG downgrade and report mirror issue', async () => {
  const adb = createFakeAdb();
  const sessions = [];

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    pngFallbackIntervalMs: 30,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      const sess = { closed: false, id: sessions.length + 1 };
      sessions.push(sess);
      setTimeout(() => {
        if (!sess.closed) emitSampleHubStream(cbs, { timestampMs: sess.id * 20 });
      }, 15);
      return { isOpen: () => !sess.closed, sendJson: () => true, close: () => { sess.closed = true; } };
    },
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness({
    onDecodeChunk: (_chunk, _dec, helpers) => {
      setTimeout(() => helpers.emitError(new Error('persistent decode error')), 5);
    },
  });
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');

    await waitForCondition(
      () => sessions.length >= 4 && harness.reportedIssues.length >= 1,
      4000,
      () => `Expected repeated H.264 retries + reportMirrorIssue (sessions=${sessions.length}, issues=${harness.reportedIssues.length}, mode=${harness.state.liveMeta.mode})`,
    );
    assert.equal(harness.state.liveMeta.mode, 'h264');
    assert.equal(harness.bitmapDraws.length, 0);
    assert.equal(harness.reportedIssues[0].reason, 'repeated_recovery_failures');
  } finally {
    await client.destroy();
    await mirror.stop();
  }
});

test('client+server integration: permanent isConfigSupported=false falls back to PNG and resync stays in PNG mode', async () => {
  const adb = createFakeAdb();
  const sessions = [];

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    pngFallbackIntervalMs: 30,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      const sess = { closed: false, id: sessions.length + 1 };
      sessions.push(sess);
      setTimeout(() => {
        if (!sess.closed) emitSampleHubStream(cbs, { includeFrame: false });
      }, 15);
      return { isOpen: () => !sess.closed, sendJson: () => true, close: () => { sess.closed = true; } };
    },
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness({
    isConfigSupportedFn: async () => ({ supported: false }),
  });
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');

    await waitForCondition(
      () => harness.state.liveMeta.mode === 'png' && harness.drawCalls.length >= 1,
      4000,
      'Permanent PNG fallback painted',
    );
    assert.equal(harness.bitmapDraws.length >= 1, true);
    assert.equal(harness.drawCalls[0].src.kind, 'png-bitmap');

    // Manual resync with forceDeviceHub under permanentPngOnly reconnects in PNG mode without opening new H.264 hub session
    const hubCountBefore = sessions.length;
    client.resync({ reason: 'manual_pill', forceDeviceHub: true });
    await waitForCondition(() => harness.drawCalls.length >= 2, 3000, 'Reconnected in PNG mode');
    assert.equal(harness.state.liveMeta.mode, 'png');
    assert.equal(sessions.length, hubCountBefore);
  } finally {
    await client.destroy();
    await mirror.stop();
  }
});

test('client+server integration: manual resync() on hung upstream stays resyncing, escalates to WS reconnect, and is no-op while frozen', async () => {
  const adb = createFakeAdb();
  const sessions = [];
  let dropAfterFirstFrame = true;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      const sess = { closed: false, connected: false, id: sessions.length + 1 };
      const shouldEmit = sess.id === 1 || !dropAfterFirstFrame;
      sessions.push(sess);
      setTimeout(() => {
        if (sess.closed) return;
        sess.connected = true;
        if (shouldEmit) emitSampleHubStream(cbs, { timestampMs: sess.id * 20 });
        else cbs.onConnected?.();
      }, 15);
      return { isOpen: () => !sess.closed, sendJson: () => true, close: () => { sess.closed = true; } };
    },
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness();
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');
    await waitForCondition(() => harness.drawCalls.length === 1, 2000, 'Frame 1 painted');

    // resync() is a no-op while frozen
    client.setFrozen(true);
    client.resync({ reason: 'manual' });
    assert.equal(sessions.length, 1);
    assert.equal(harness.state.liveMeta.state, 'streaming');
    client.setFrozen(false);

    // Unfrozen manual resync while upstream hangs -> stays 'resyncing', then escalates to full WS reconnect
    client.resync({ reason: 'manual' });
    assert.equal(harness.state.liveMeta.state, 'resyncing');
    await waitForCondition(() => sessions.length >= 2 && sessions[1].connected, 2000, 'Server restarted hub session on request_resync');
    assert.equal(harness.state.liveMeta.state, 'resyncing');

    // Re-enable frames for the escalated WS reconnect (session 3)
    dropAfterFirstFrame = false;
    await waitForCondition(
      () => sessions.length >= 3 && harness.drawCalls.length >= 2,
      3000,
      () => `Escalated WS reconnect painted Frame 2 (sessions=${sessions.length}, draws=${harness.drawCalls.length}, state=${harness.state.liveMeta.state}, mode=${harness.state.liveMeta.mode})`,
    );
    assert.equal(sessions[1].closed, true);
    assert.equal(harness.state.liveMeta.state, 'streaming');
  } finally {
    await client.destroy();
    await mirror.stop();
  }
});

test('client+server integration: hidden tab with stalled rAF never trips stallTimer, coalesces frames, and paints immediately on visible', async () => {
  const adb = createFakeAdb();
  let hubCallbacks = null;
  let isHidden = true;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      hubCallbacks = cbs;
      setTimeout(() => emitSampleHubStream(cbs, { timestampMs: 10 }), 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness({ getDocumentHiddenFn: () => isHidden });
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');

    // Wait past stallTimeoutMs (60ms) while tab is hidden and rAF is not firing
    await waitForCondition(() => harness.createdFrames.length >= 1, 2000, 'IDR decoded while hidden');
    hubCallbacks.onFrame({
      displayId: 0, width: 1080, height: 2520,
      displayOrientation: 0, displayOrientationCorrection: 0,
      isKeyframe: false, timestampMs: 26, payload: SAMPLE_P_FRAME,
    });
    await new Promise((r) => setTimeout(r, 150));

    assert.equal(harness.drawCalls.length, 0);
    assert.equal(harness.createdFrames[0].closed, true);
    assert.equal(harness.createdFrames[1].closed, false);
    assert.equal(harness.state.liveMeta.mode, 'h264');
    assert.notEqual(harness.state.liveMeta.state, 'resyncing');

    // Becoming visible immediately paints the retained frame
    isHidden = false;
    harness.visibilityTarget.dispatchEvent(new Event('visibilitychange'));
    assert.equal(harness.drawCalls.length, 1);
    assert.equal(harness.state.liveMeta.state, 'streaming');
    assert.equal(harness.state.liveMeta.mode, 'h264');
  } finally {
    await client.destroy();
    await mirror.stop();
  }
});

test('client+server integration: degradedReason is preserved across painted screenrecord frames until device-hub resumes', async () => {
  const adb = createFakeAdb();
  let hubUp = false;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: {
      ensureReady: async () => {
        if (!hubUp) throw new Error('Device Hub busy');
        return { port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false };
      },
      invalidateEndpoint: () => {},
      stop: () => {},
    },
    openDeviceHubSessionFn: (cbs) => {
      setTimeout(() => emitSampleHubStream(cbs, { timestampMs: 30 }), 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    spawnFn: createFakeScreenrecordSpawn({ delayMs: 15 }),
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness();
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');

    await waitForCondition(
      () => harness.drawCalls.length >= 1 && harness.state.liveMeta.backend === 'screenrecord',
      2000,
      'Painted degraded screenrecord frame',
    );
    assert.match(harness.state.liveMeta.degradedReason, /Device Hub busy/);

    // Upgrade to device-hub and verify degradedReason clears once healthy frame paints
    hubUp = true;
    client.resync({ reason: 'manual_pill', forceDeviceHub: true });
    await waitForCondition(
      () => harness.state.liveMeta.backend === 'device-hub' && harness.state.liveMeta.degradedReason === '' && harness.drawCalls.length >= 2,
      2000,
      'Upgraded to device-hub and cleared degradedReason',
    );
  } finally {
    await client.destroy();
    await mirror.stop();
  }
});

test('client+server integration: suspendForRestart preserves canvas without fallback/issues, rotates wsUrl/token, and secondary pane handles server restarting', async () => {
  const adb = createFakeAdb();
  const mkRestartMirror = (port, ts) => createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: { ensureReady: async () => ({ port, wsUrl: `ws://127.0.0.1:${port}/mirror/ws`, owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      setTimeout(() => emitSampleHubStream(cbs, { timestampMs: ts }), 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    displayWatchIntervalMs: 0,
  });
  const mirror1 = mkRestartMirror(12345, 10);
  const mirror2 = mkRestartMirror(12346, 25);

  const toolCalls = [];
  const harness1 = createClientHarness();
  harness1.ctx.callTool = async (name) => { toolCalls.push(name); return {}; };
  const client1 = createLiveMirrorClient(harness1.ctx, harness1.clientOptions);

  const harness2 = createClientHarness();
  const client2 = createLiveMirrorClient(harness2.ctx, harness2.clientOptions);

  try {
    const info1 = await mirror1.start();
    const info2 = await mirror2.start();
    harness1.state.liveMirrorInfo = { available: true, wsUrl: info1.wsUrl, token: info1.token };
    harness2.state.liveMirrorInfo = { available: true, wsUrl: info1.wsUrl, token: info1.token };

    await client1.connect('FOLD7');
    await client2.connect('FOLD7');
    await waitForCondition(() => harness1.drawCalls.length >= 1 && harness2.drawCalls.length >= 1, 2000, 'Both clients painted initial frame');

    // Primary pane suspends for restart, secondary pane gets serverRestarting via stopSessions()
    await client1.suspendForRestart();
    assert.equal(harness1.state.liveMeta.state, 'restarting');
    assert.equal(harness1.drawCalls.length, 1);

    mirror1.stopSessions('plugin_restarting');
    await mirror1.stop();
    await new Promise((r) => setTimeout(r, 80));

    assert.equal(harness1.reportedIssues.length, 0);
    assert.equal(toolCalls.includes('get_live_frame'), false);
    assert.equal(harness2.state.liveMeta.state, 'restarting');
    assert.equal(harness2.reportedIssues.length, 0);

    // Resume on rotated wsUrl + token
    harness1.state.liveMirrorInfo = { available: true, wsUrl: info2.wsUrl, token: info2.token };
    await client1.resumeAfterRestart({ serial: 'FOLD7', force: true });
    await waitForCondition(() => harness1.drawCalls.length >= 2, 2000, 'Resumed on new mirror server');
    assert.equal(harness1.state.liveMeta.state, 'streaming');
    assert.equal(harness1.reportedIssues.length, 0);
  } finally {
    await client1.destroy();
    await client2.destroy();
    await mirror1.stop().catch(() => {});
    await mirror2.stop().catch(() => {});
  }
});

test('client+server integration: degraded screenrecord episode (reconnecting -> resyncing -> streaming) deduplicates and clearAutoMirrorIssue respects edits', async () => {
  const adb = createFakeAdb();
  let spawnCount = 0;

  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    screenrecordRetryBaseMs: 20,
    screenrecordRetryMaxMs: 30,
    deviceHubManager: {
      ensureReady: async () => { throw new Error('Jetski shared Device Hub sidecar unavailable'); },
      invalidateEndpoint: () => {},
      stop: () => {},
    },
    spawnFn: () => {
      spawnCount += 1;
      const child = new EventEmitter();
      child.stdout = new PassThrough();
      child.stderr = new PassThrough();
      child.kill = () => {};
      setTimeout(() => {
        if (spawnCount <= 2) {
          child.emit('close', 1);
        } else {
          child.stdout.write(Buffer.concat([SAMPLE_SPS_PPS, SAMPLE_IDR]));
        }
      }, 15);
      return child;
    },
    displayWatchIntervalMs: 0,
  });

  const harness = createClientHarness();
  const client = createLiveMirrorClient(harness.ctx, harness.clientOptions);

  try {
    const info = await mirror.start();
    harness.state.liveMirrorInfo = { available: true, wsUrl: info.wsUrl, token: info.token };
    await client.connect('FOLD7');

    await waitForCondition(
      () => spawnCount >= 3 && harness.drawCalls.length >= 1,
      3000,
      'Screenrecord emitted reconnecting -> resyncing -> streaming',
    );
    assert.equal(harness.reportedIssues.length, 1);
  } finally {
    await client.destroy();
    await mirror.stop();
  }

  // Test clearAutoMirrorIssue on initFeedbackDrawer (unedited vs edited vs hydrated)
  const drawer = makeFeedbackDrawerHarness({ viewMode: 'live', hasOnlineDevice: false });
  drawer.withMockDocument(() => {
    const { ctx, state, deletedUids } = drawer;
    initFeedbackDrawer(ctx);
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub down' });
    assert.equal(state.comments.length, 1);
    assert.equal(ctx.clearAutoMirrorIssue(), true);
    assert.equal(state.comments.length, 0);
    assert.deepEqual(deletedUids, ['plugin_auto_live_mirror_error']);

    // Edited comment is preserved
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub down' });
    state.comments[0].text += '\n\nhuman note: keep me';
    assert.equal(ctx.clearAutoMirrorIssue(), false);
    assert.equal(state.comments.length, 1);

    // Hydrated-after-reload unedited auto-comment (autoMirrorBaseText === '') still clears via regex
    state.comments = [{
      uid: 'plugin_auto_live_mirror_error',
      targetScope: 'plugin',
      text: '[Auto-logged live mirror issue ×3] Hub down (backend=screenrecord, mode=h264). See .design-review/live-mirror.log for the full server+client timeline.',
    }];
    const ctx2 = { ...ctx };
    initFeedbackDrawer(ctx2);
    assert.equal(ctx2.clearAutoMirrorIssue(), true);
    assert.equal(state.comments.length, 0);
  });
});
