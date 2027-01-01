import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import http from 'node:http';
import { EventEmitter } from 'node:events';
import { PassThrough } from 'node:stream';

import { AnnexBParser, extractAvcCodecFromSps } from './lib/h264-parser.mjs';
import { createLiveInputShell } from './lib/live-input-shell.mjs';
import { createLiveMirrorLogger } from './lib/live-mirror-log.mjs';
import {
  createLiveMirrorServer,
  FRAME_FLAG_CONFIG,
  FRAME_FLAG_KEYFRAME,
  FRAME_KIND_H264,
  FRAME_KIND_PNG,
} from './lib/live-mirror-server.mjs';
import { createLiveMirrorClient } from './ui/live-mirror.js';
import { initFeedbackDrawer } from './ui/feedback-drawer.js';
import {
  computeCappedScreenrecordSize,
  createDeviceHubManager,
  dispatchDeviceHubInput,
  KEYCODE_TO_ANDROID_INT,
  mapCanvasPointToDevice,
  parseDeviceHubVideoPacket,
  readLastListeningPort,
} from './lib/device-hub-bridge.mjs';
import { computeSidecarSnapshot, createPluginStatusService } from './lib/plugin-status.mjs';
import { ALLOWED_KEYCODES } from './lib/route-catalog.mjs';
import { createSessionStore } from './lib/session-store.mjs';
import { createAdbService, parseActiveDisplayInfo } from './lib/adb-service.mjs';
import {
  buildAvcDecoderConfigurationRecord,
  computeOrientedDimensions,
  convertAnnexBToAvcc,
  drawOrientedFrame,
  extractNalUnits,
} from './ui/avcc-decoder.js';

const VALID_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=',
  'base64',
);

function buildDeviceHubPacket({
  displayId = 0,
  width = 1080,
  height = 2520,
  orientation = 0,
  correction = 0,
  flags = 0,
  bitRate = 8000000,
  frameNumber = 1,
  originationTsUs = 1000n,
  presentationTsUs = 0n,
  payload = Buffer.alloc(0),
} = {}) {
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

test('AnnexBParser frames split SPS/PPS/IDR/P chunks, emits configData once, and flushes trailing frame on idle', async () => {
  const frames = [];
  const codecs = [];
  const configs = [];
  const parser = new AnnexBParser({
    idleFlushMs: 20,
    onCodec: (c) => codecs.push(c),
    onConfig: (cfg) => configs.push(cfg),
    onFrame: (f) => frames.push(f),
  });

  const sps = Buffer.from([0x67, 0x64, 0x00, 0x34, 0xac, 0xb4]);
  const pps = Buffer.from([0x68, 0xee, 0x06, 0xf2, 0xc0]);
  const idr = Buffer.from([0x65, 0xb8, 0x40, 0xf7, 0xfe, 0x5a]);
  const pFrame = Buffer.from([0x41, 0xe2, 0x20, 0x8b, 0xff]);
  const sc = Buffer.from([0x00, 0x00, 0x00, 0x01]);

  assert.equal(extractAvcCodecFromSps(sps), 'avc1.640034');

  const fullStream = Buffer.concat([sc, sps, sc, pps, sc, idr]);
  parser.push(fullStream.subarray(0, 8));
  parser.push(fullStream.subarray(8, 17));
  parser.push(fullStream.subarray(17));

  await new Promise((r) => setTimeout(r, 50));
  assert.deepEqual(codecs, ['avc1.640034']);
  assert.equal(configs.length, 1);
  assert.deepEqual(configs[0].data, Buffer.concat([sc, sps, sc, pps]));
  assert.equal(frames.length, 1);
  assert.equal(frames[0].isKeyframe, true);

  // Repeating identical SPS/PPS does not re-emit config
  parser.push(Buffer.concat([sc, sps, sc, pps, sc, pFrame]));
  parser.flush();
  assert.equal(configs.length, 1);
  assert.equal(frames.length, 2);
  assert.equal(frames[1].isKeyframe, false);
  parser.destroy();
});

test('parseActiveDisplayInfo extracts active DisplayViewport dimensions, orientation, and IDs on foldables', () => {
  const dumpsys = `
    mViewports=[
      DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=0, uniqueId='local:4630946872173396372', orientation=0, densityDpi=420, deviceWidth=1080, deviceHeight=2520},
      DisplayViewport{type=INTERNAL, valid=true, isActive=false, displayId=1, uniqueId='local:4630946449689556883', orientation=0, densityDpi=420, deviceWidth=1968, deviceHeight=2184}
    ]
  `;
  const info = parseActiveDisplayInfo(dumpsys);
  assert.equal(info.physicalDisplayId, '4630946872173396372');
  assert.equal(info.logicalDisplayId, 0);
  assert.equal(info.width, 1080);
  assert.equal(info.height, 2520);
  assert.equal(info.orientation, 0);
  assert.equal(info.density, 2.625);
});

test('session-store stages ephemeral snapshots in memory without disk writes and commits atomically on saveComment', () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-eph-test-'));
  try {
    const store = createSessionStore({ repoRoot: root });
    const staged = store.stageSnapshot({
      id: 'snap_eph_1',
      pngBuffer: VALID_PNG,
      layoutRawJson: '{"nodes":[]}',
      parsedLayout: { activeRoute: 'TodayHub', screenSize: { width: 1080, height: 2520 }, nodes: [] },
      device: { serial: 'DEV1', model: 'Fold7', density: 2.625 },
      captureMethod: 'adb-screencap',
    });

    assert.equal(staged.ephemeral, true);
    assert.equal(store.getSessionSummary().snapshots.length, 0);
    assert.equal(fs.existsSync(path.join(root, '.design-review', 'snapshots', 'snap_eph_1.png')), false);
    assert.equal(fs.existsSync(path.join(root, '.design-review', 'session.json')), false);

    const memImg = store.getSnapshotImage({ snapshotId: 'snap_eph_1', variant: 'raw' });
    assert.equal(memImg.ephemeral, true);
    assert.ok(memImg.dataUrl.startsWith('data:image/png;base64,'));

    const discarded = store.discardPendingSnapshot({ snapshotId: 'snap_eph_1' });
    assert.equal(discarded.discarded, true);
    assert.equal(store.getSessionSummary().snapshots.length, 0);
    assert.throws(() => store.getSnapshotImage({ snapshotId: 'snap_eph_1', variant: 'raw' }), /not found/);

    store.stageSnapshot({
      id: 'snap_eph_2',
      pngBuffer: VALID_PNG,
      layoutRawJson: '{"nodes":[]}',
      parsedLayout: { activeRoute: 'TodayHub', screenSize: { width: 1080, height: 2520 }, nodes: [] },
      device: { serial: 'DEV1', model: 'Fold7', density: 2.625 },
      captureMethod: 'adb-screencap',
    });

    const saved = store.saveComment({
      snapshotId: 'snap_eph_2',
      designId: 'today_start_cta',
      testTag: 'today_start_cta',
      text: 'Align CTA button.',
    });
    assert.equal(saved.committedSnapshot.id, 'snap_eph_2');
    assert.equal(store.getSessionSummary().snapshots.length, 1);
    assert.equal(fs.existsSync(path.join(root, '.design-review', 'snapshots', 'snap_eph_2.png')), true);
    assert.equal(fs.existsSync(path.join(root, '.design-review', 'snapshots', 'snap_eph_2.layout.json')), true);
    assert.equal(saved.feedbackJson.items.length, 1);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('live-input-shell sends DOWN/MOVE/UP live and coalesces in-flight MOVE bursts without queueing', async () => {
  const written = [];
  let childRef = null;
  const fakeSpawn = () => {
    const child = new EventEmitter();
    child.stdout = new PassThrough();
    child.stdin = new PassThrough();
    child.stdin.on('data', (chunk) => {
      written.push(chunk.toString('utf8'));
    });
    child.kill = () => child.emit('close', 0);
    childRef = child;
    return child;
  };

  const shell = createLiveInputShell({ serial: 'FOLD7', spawnFn: fakeSpawn });
  try {
    shell.sendTouch({ action: 'DOWN', x: 500, y: 1200 });
    assert.ok(written.some((w) => w.includes('motionevent DOWN 500 1200')));

    shell.sendTouch({ action: 'MOVE', x: 500, y: 1180 });
    shell.sendTouch({ action: 'MOVE', x: 500, y: 1150 });
    shell.sendTouch({ action: 'MOVE', x: 500, y: 1100 });
    assert.equal(written.some((w) => w.includes('motionevent MOVE')), false);

    childRef.stdout.write('__GG_INP_ACK__\n');
    await new Promise((r) => setTimeout(r, 15));
    const moves = written.filter((w) => w.includes('motionevent MOVE'));
    assert.equal(moves.length, 1);
    assert.ok(moves[0].includes('motionevent MOVE 500 1100'));

    shell.sendTouch({ action: 'UP', x: 500, y: 1080 });
    childRef.stdout.write('__GG_INP_ACK__\n');
    await new Promise((r) => setTimeout(r, 15));
    assert.ok(written.some((w) => w.includes('motionevent UP 500 1080')));

    shell.sendScroll({ x: 540, y: 900, deltaY: 300 });
    childRef.stdout.write('__GG_INP_ACK__\n');
    await new Promise((r) => setTimeout(r, 15));
    assert.ok(written.some((w) => w.includes('mouse scroll 540 900 --axis VSCROLL,-3')));
  } finally {
    shell.destroy();
  }
});

test('parseDeviceHubVideoPacket decodes 44-byte LE header, config SPS codec, and IDR keyframe flag', () => {
  assert.equal(parseDeviceHubVideoPacket(Buffer.alloc(43)), null);

  const sc = Buffer.from([0x00, 0x00, 0x00, 0x01]);
  const sps = Buffer.from([0x67, 0x64, 0x00, 0x34, 0xac, 0xb4]);
  const pps = Buffer.from([0x68, 0xee, 0x06, 0xf2, 0xc0]);
  const cfgPkt = parseDeviceHubVideoPacket(buildDeviceHubPacket({
    displayId: 2,
    width: 1968,
    height: 2184,
    orientation: 1,
    correction: 3,
    frameNumber: 0,
    presentationTsUs: 0n,
    payload: Buffer.concat([sc, sps, sc, pps]),
  }));
  assert.equal(cfgPkt.displayId, 2);
  assert.equal(cfgPkt.width, 1968);
  assert.equal(cfgPkt.height, 2184);
  assert.equal(cfgPkt.displayOrientation, 1);
  assert.equal(cfgPkt.displayOrientationCorrection, 3);
  assert.equal(cfgPkt.isConfig, true);
  assert.equal(cfgPkt.isKeyframe, false);
  assert.equal(cfgPkt.codec, 'avc1.640034');

  const idr = Buffer.from([0x65, 0xb8, 0x40, 0xf7]);
  const framePkt = parseDeviceHubVideoPacket(buildDeviceHubPacket({
    displayId: 2,
    width: 1968,
    height: 2184,
    presentationTsUs: 123_456n,
    payload: Buffer.concat([sc, idr]),
  }));
  assert.equal(framePkt.isConfig, false);
  assert.equal(framePkt.isKeyframe, true);
  assert.equal(framePkt.timestampMs, 123);
});

test('mapCanvasPointToDevice, KEYCODE_TO_ANDROID_INT, computeCappedScreenrecordSize, and dispatchDeviceHubInput', () => {
  assert.deepEqual(mapCanvasPointToDevice({ nx: 0.25, ny: 0.5, width: 1000, height: 2000, orientation: 0, correction: 0 }), { x: 250, y: 1000 });
  assert.deepEqual(mapCanvasPointToDevice({ nx: 0.25, ny: 0.5, width: 1000, height: 2000, orientation: 1, correction: 0 }), { x: 500, y: 500 });
  assert.deepEqual(mapCanvasPointToDevice({ nx: 0.25, ny: 0.5, width: 1000, height: 2000, orientation: 3, correction: 0 }), { x: 500, y: 1500 });
  assert.deepEqual(mapCanvasPointToDevice({ nx: 0.25, ny: 0.5, width: 1000, height: 2000, orientation: 1, correction: 1 }), { x: 500, y: 1500 });
  assert.deepEqual(mapCanvasPointToDevice({ nx: 0.25, ny: 0.5, width: 1000, height: 2000, orientation: 2, correction: 2 }), { x: 750, y: 1000 });
  assert.deepEqual(mapCanvasPointToDevice({ nx: -1, ny: 2, width: 1000, height: 2000, orientation: 0, correction: 0 }), { x: 0, y: 2000 });

  for (const keycode of ALLOWED_KEYCODES) {
    assert.ok(Number.isInteger(KEYCODE_TO_ANDROID_INT[keycode]), `Missing int keycode for ${keycode}`);
  }

  assert.equal(computeCappedScreenrecordSize(1080, 2520), '544x1280');
  assert.equal(computeCappedScreenrecordSize(2184, 1968), '1280x1152');
  assert.equal(computeCappedScreenrecordSize(720, 1280), null);
  assert.equal(computeCappedScreenrecordSize(0, 0), null);

  const sent = [];
  const session = { isOpen: () => true, sendJson: (obj) => sent.push(obj) };
  const meta = { activeDisplayId: 1, deviceWidth: 1000, deviceHeight: 2000, orientation: 0, orientationCorrection: 2 };

  dispatchDeviceHubInput(session, { type: 'touch', action: 'DOWN', nx: 0.2, ny: 0.4 }, meta);
  dispatchDeviceHubInput(session, { type: 'scroll', nx: 0.5, ny: 0.5, deltaX: 100, deltaY: 200, deltaMode: 0 }, meta);
  dispatchDeviceHubInput(session, { type: 'key', keycode: 'KEYCODE_BACK' }, meta);
  dispatchDeviceHubInput(session, { type: 'text', text: 'bench' }, meta);

  assert.deepEqual(sent[0], { type: 'motion', x: 200, y: 800, action: 0, displayId: 1, isMouse: false });
  assert.deepEqual(sent[1], { type: 'scroll', x: 500, y: 1000, vScroll: 2, hScroll: -1, displayId: 1 });
  assert.deepEqual(sent[2], { type: 'key', keyCode: 4, action: 0, metaState: 0, displayId: 1 });
  assert.deepEqual(sent[3], { type: 'key', keyCode: 4, action: 1, metaState: 0, displayId: 1 });
  assert.deepEqual(sent[4], { type: 'text', text: 'bench' });
});

test('avcc-decoder builds valid ISO 14496-15 avcC record, converts Annex-B to AVCC, and computes oriented transforms', () => {
  const sc4 = Uint8Array.from([0x00, 0x00, 0x00, 0x01]);
  const sc3 = Uint8Array.from([0x00, 0x00, 0x01]);
  const sps = Uint8Array.from([0x67, 0x64, 0x00, 0x34, 0xac, 0xb4]);
  const pps = Uint8Array.from([0x68, 0xee, 0x06, 0xf2]);
  const idr = Uint8Array.from([0x65, 0xb8, 0x40, 0xf7, 0xfe]);

  const annexB = new Uint8Array(sc4.length + sps.length + sc3.length + pps.length + sc4.length + idr.length);
  let off = 0;
  for (const part of [sc4, sps, sc3, pps, sc4, idr]) {
    annexB.set(part, off);
    off += part.length;
  }

  const nals = extractNalUnits(annexB);
  assert.deepEqual(nals.map((n) => n.type), [7, 8, 5]);

  const avcc = buildAvcDecoderConfigurationRecord(sps, pps);
  assert.equal(avcc.codec, 'avc1.640034');
  assert.equal(avcc.description.length, 11 + sps.length + pps.length);
  assert.equal(avcc.description[0], 1);
  assert.equal(avcc.description[4], 0xff);
  assert.equal(avcc.description[5], 0xe1);
  assert.equal(avcc.description[7], sps.length);
  assert.equal(avcc.description[8 + sps.length], 1);
  assert.equal(avcc.description[8 + sps.length + 2], pps.length);

  const converted = convertAnnexBToAvcc(annexB);
  assert.equal(converted.isKey, true);
  assert.deepEqual(converted.sps, sps);
  assert.deepEqual(converted.pps, pps);
  assert.equal(converted.avccData.length, 4 + idr.length);
  assert.equal(new DataView(converted.avccData.buffer).getUint32(0, false), idr.length);

  assert.deepEqual(computeOrientedDimensions(1080, 2520, 0), { width: 1080, height: 2520, quadrant: 0 });
  assert.deepEqual(computeOrientedDimensions(1080, 2520, 1), { width: 2520, height: 1080, quadrant: 1 });
  assert.deepEqual(computeOrientedDimensions(1080, 2520, 3), { width: 2520, height: 1080, quadrant: 3 });

  const ops = [];
  const mockCtx = {
    save: () => ops.push(['save']),
    translate: (x, y) => ops.push(['translate', x, y]),
    rotate: (r) => ops.push(['rotate', r]),
    drawImage: (...args) => ops.push(['drawImage', ...args.slice(1)]),
    restore: () => ops.push(['restore']),
  };
  drawOrientedFrame(mockCtx, 'F', 1000, 2000, 1);
  assert.deepEqual(ops, [
    ['save'],
    ['translate', 2000, 0],
    ['rotate', Math.PI / 2],
    ['drawImage', 0, 0, 1000, 2000],
    ['restore'],
  ]);
});

test('createDeviceHubManager reuses shared sidecar from log, invalidates stale endpoints, and fails without spawning', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hub-mgr-'));
  let healthServer1 = null;
  let healthServer2 = null;
  const logEvents = [];
  try {
    const mkHealthServer = () => http.createServer((req, res) => {
      if (req.url === '/api/status') {
        res.writeHead(200, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ status: 'ok' }));
        return;
      }
      res.writeHead(404);
      res.end();
    });
    healthServer1 = mkHealthServer();
    healthServer2 = mkHealthServer();
    await new Promise((r) => healthServer1.listen(0, '127.0.0.1', r));
    await new Promise((r) => healthServer2.listen(0, '127.0.0.1', r));
    const port1 = healthServer1.address().port;
    const port2 = healthServer2.address().port;

    const logFile = path.join(tmpDir, 'sidecar.log');
    fs.writeFileSync(logFile, `boot\nDevice Hub listening on http://localhost:${port1}\n`, 'utf8');

    const mgr = createDeviceHubManager({
      logPaths: [logFile],
      onLog: (ev, d) => logEvents.push({ ev, d }),
    });
    const ep1 = await mgr.ensureReady();
    assert.equal(ep1.port, port1);
    assert.equal(ep1.owned, false);

    // Rotate port in log and invalidate cached endpoint -> must re-read fresh port
    fs.appendFileSync(logFile, `Device Hub listening on http://localhost:${port2}\n`, 'utf8');
    mgr.invalidateEndpoint('test_rotate');
    const ep2 = await mgr.ensureReady();
    assert.equal(ep2.port, port2);
    assert.equal(ep2.owned, false);
    assert.ok(logEvents.some((e) => e.ev === 'device_hub_endpoint_invalidated' && e.d.port === port1));

    // In-flight ensureReady invalidated before probe finishes must NOT cache stale endpoint
    let releaseProbe;
    const slowMgr = createDeviceHubManager({
      logPaths: [logFile],
      fetchFn: async (url) => {
        if (url.includes(`:${port2}/`)) {
          await new Promise((r) => { releaseProbe = r; });
        }
        return { ok: true, json: async () => ({ status: 'ok' }) };
      },
    });
    const inflight = slowMgr.ensureReady();
    await waitForCondition(() => typeof releaseProbe === 'function', 1000, 'Probe started');
    fs.appendFileSync(logFile, `Device Hub listening on http://localhost:${port1}\n`, 'utf8');
    slowMgr.invalidateEndpoint('inflight_cancel');
    releaseProbe();
    await inflight;
    const epFresh = await slowMgr.ensureReady();
    assert.equal(epFresh.port, port1);

    // Missing log -> rejects cleanly without spawning any private process
    const mgrMissing = createDeviceHubManager({
      logPaths: [path.join(tmpDir, 'missing.log')],
      onLog: (ev, d) => logEvents.push({ ev, d }),
    });
    await assert.rejects(() => mgrMissing.ensureReady(), /shared Device Hub sidecar unavailable/i);
    assert.ok(logEvents.some((e) => e.ev === 'device_hub_unavailable'));
  } finally {
    if (healthServer1) await new Promise((r) => healthServer1.close(r));
    if (healthServer2) await new Promise((r) => healthServer2.close(r));
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('live-mirror-server uses device-hub primary with config/keyframe framing, dynamic displayId, and downgrades on failure', async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hub-mirror-'));
  const mockExec = async (_cmd, args) => {
    const joined = args.join(' ');
    if (joined === 'devices -l') return { stdout: 'List of devices attached\nFOLD7 device model:SM_F966Q\n', stderr: '' };
    if (joined.includes('dumpsys display')) {
      return {
        stdout: "DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=0, uniqueId='local:123', orientation=0, densityDpi=420, deviceWidth=1080, deviceHeight=2520}",
        stderr: '',
      };
    }
    return { stdout: '', stderr: '' };
  };

  const sentHubMsgs = [];
  let hubClosed = false;
  const fakeOpenHub = ({ onConnected, onConfig, onFrame }) => {
    setTimeout(() => {
      onConnected?.();
      onConfig?.({
        displayId: 2,
        width: 1968,
        height: 2184,
        displayOrientation: 0,
        displayOrientationCorrection: 1,
        codec: 'avc1.640034',
        timestampMs: 0,
        payload: Buffer.from([0, 0, 0, 1, 0x67, 0x64, 0x00, 0x34, 0, 0, 0, 1, 0x68, 0xee]),
      });
      onFrame?.({
        displayId: 2,
        width: 1968,
        height: 2184,
        displayOrientation: 0,
        displayOrientationCorrection: 1,
        isKeyframe: true,
        timestampMs: 16,
        payload: Buffer.from([0, 0, 0, 1, 0x65, 0xb8, 0x40]),
      });
    }, 20);
    return {
      isOpen: () => !hubClosed,
      sendJson: (obj) => { sentHubMsgs.push(obj); return true; },
      close: () => { hubClosed = true; },
    };
  };

  const adb = createAdbService({ repoRoot: root, execRunner: mockExec, sleepFn: async () => {} });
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
    fs.rmSync(root, { recursive: true, force: true });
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
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hub-fallback-'));
  const mockExec = async (_cmd, args) => {
    const joined = args.join(' ');
    if (joined === 'devices -l') return { stdout: 'List of devices attached\nFOLD7 device model:SM_F966Q\n', stderr: '' };
    if (joined.includes('dumpsys display')) {
      return {
        stdout: "DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=0, uniqueId='local:123', orientation=0, densityDpi=420, deviceWidth=1080, deviceHeight=2520}",
        stderr: '',
      };
    }
    return { stdout: '', stderr: '' };
  };

  const fakeSpawn = () => {
    const child = new EventEmitter();
    child.stdout = new PassThrough();
    child.stderr = new PassThrough();
    child.kill = () => child.emit('close', 0);
    setTimeout(() => {
      const sc = Buffer.from([0x00, 0x00, 0x00, 0x01]);
      const sps = Buffer.from([0x67, 0x64, 0x00, 0x34, 0xac, 0xb4]);
      const pps = Buffer.from([0x68, 0xee, 0x06, 0xf2, 0xc0]);
      const idr = Buffer.from([0x65, 0xb8, 0x40, 0xf7]);
      child.stdout.write(Buffer.concat([sc, sps, sc, pps, sc, idr]));
    }, 20);
    return child;
  };

  const adb = createAdbService({ repoRoot: root, execRunner: mockExec, sleepFn: async () => {} });
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: { ensureReady: async () => { throw new Error('android CLI missing'); }, stop: () => {} },
    spawnFn: fakeSpawn,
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
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('live-mirror-server invalidates shared endpoint and falls back to screenrecord H.264 on another view rejection', async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hub-shared-fallback-'));
  const mockExec = async (_cmd, args) => {
    const joined = args.join(' ');
    if (joined === 'devices -l') return { stdout: 'List of devices attached\nFOLD7 device model:SM_F966Q\n', stderr: '' };
    if (joined.includes('dumpsys display')) {
      return {
        stdout: "DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=0, uniqueId='local:123', orientation=0, densityDpi=420, deviceWidth=1080, deviceHeight=2520}",
        stderr: '',
      };
    }
    return { stdout: '', stderr: '' };
  };

  let ensureReadyCalls = 0;
  let invalidateCount = 0;
  const fakeSpawn = () => {
    const child = new EventEmitter();
    child.stdout = new PassThrough();
    child.stderr = new PassThrough();
    child.kill = () => child.emit('close', 0);
    setTimeout(() => {
      const sc = Buffer.from([0x00, 0x00, 0x00, 0x01]);
      const sps = Buffer.from([0x67, 0x64, 0x00, 0x34, 0xac, 0xb4]);
      const pps = Buffer.from([0x68, 0xee, 0x06, 0xf2, 0xc0]);
      const idr = Buffer.from([0x65, 0xb8, 0x40, 0xf7]);
      child.stdout.write(Buffer.concat([sc, sps, sc, pps, sc, idr]));
    }, 20);
    return child;
  };

  const adb = createAdbService({ repoRoot: root, execRunner: mockExec, sleepFn: async () => {} });
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    spawnFn: fakeSpawn,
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
    fs.rmSync(root, { recursive: true, force: true });
  }
});

function waitForCondition(predicate, timeoutMs = 3000, message = 'Timed out waiting for condition') {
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

function createFakeAdb({ serial = 'FOLD7', model = 'SM_F966Q', pngBuffer = VALID_PNG } = {}) {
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

function createClientHarness({ onDecodeChunk, getDocumentHiddenFn, isConfigSupportedFn } = {}) {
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

const SAMPLE_SPS_PPS = Buffer.from([0, 0, 0, 1, 0x67, 0x64, 0x00, 0x34, 0, 0, 0, 1, 0x68, 0xee]);
const SAMPLE_IDR = Buffer.from([0, 0, 0, 1, 0x65, 0xb8, 0x40, 0xf7]);
const SAMPLE_P_FRAME = Buffer.from([0, 0, 0, 1, 0x41, 0xe2, 0x20, 0x8b]);

test('live-mirror-server handles request_resync without downgrading device-hub or burning deviceHubRetried', async () => {
  const adb = createFakeAdb();
  const sessions = [];
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    resyncCooldownMs: 20,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: ({ onConnected, onConfig, onFrame }) => {
      const sess = { closed: false, id: sessions.length + 1 };
      sessions.push(sess);
      setTimeout(() => {
        if (sess.closed) return;
        onConnected?.();
        onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: sess.id * 16, payload: SAMPLE_IDR,
        });
      }, 15);
      return {
        isOpen: () => !sess.closed,
        sendJson: () => true,
        close: () => { sess.closed = true; },
      };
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
    openDeviceHubSessionFn: ({ onConnected, onConfig, onFrame }) => {
      const sess = { closed: false, id: sessions.length + 1 };
      sessions.push(sess);
      setTimeout(() => {
        if (sess.closed) return;
        onConnected?.();
        onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 10, payload: SAMPLE_IDR,
        });
        if (sess.id === 1) {
          onFrame?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            isKeyframe: false, timestampMs: 26, payload: SAMPLE_P_FRAME,
          });
        }
      }, 15);
      return {
        isOpen: () => !sess.closed,
        sendJson: () => true,
        close: () => { sess.closed = true; },
      };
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
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 10, payload: SAMPLE_IDR,
        });
      }, 15);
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
        cbs.onConnected?.();
        if (sess.id === 1) {
          cbs.onConfig?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
          });
          cbs.onFrame?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            isKeyframe: true, timestampMs: 10, payload: SAMPLE_IDR,
          });
        } else {
          // Delay resynced frames slightly to ensure onConnected didn't clobber 'resyncing'
          setTimeout(() => {
            if (sess.closed) return;
            cbs.onConfig?.({
              displayId: 0, width: 1080, height: 2520,
              displayOrientation: 0, displayOrientationCorrection: 0,
              codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
            });
            cbs.onFrame?.({
              displayId: 0, width: 1080, height: 2520,
              displayOrientation: 0, displayOrientationCorrection: 0,
              isKeyframe: true, timestampMs: 50, payload: SAMPLE_IDR,
            });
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
        if (sess.closed) return;
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: sess.id * 20, payload: SAMPLE_IDR,
        });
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
        if (sess.closed) return;
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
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
        cbs.onConnected?.();
        if (shouldEmit) {
          cbs.onConfig?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
          });
          cbs.onFrame?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            isKeyframe: true, timestampMs: sess.id * 20, payload: SAMPLE_IDR,
          });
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

test('initFeedbackDrawer #drawerLiveCard resyncs when live, returns to live in snapshot mode, and updates status in place', () => {
  function makeClassList(initial = []) {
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
  }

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
  const state = {
    viewMode: 'snapshot',
    selectedDevice: 'FOLD7',
    devices: [{ serial: 'FOLD7', model: 'SM_F966Q', state: 'device' }],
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
      commentsList: { innerHTML: '' },
    },
    escapeHtml: (s) => String(s ?? ''),
    formatTime: () => '',
    showToast: () => {},
    showBanner: () => {},
    copyTextToClipboard: async () => true,
    callTool: async () => ({}),
    hasOnlineDevice: () => true,
    openConfirmModal: () => {},
    ensureSnapshotImage: async () => null,
    enterLiveMode: () => events.push('enterLiveMode'),
    liveMirror: { resync: (opts) => events.push(['resync', opts]) },
  };

  initFeedbackDrawer(ctx);
  ctx.renderDrawer();
  assert.ok(cardBtn);
  assert.equal(statusSpan.innerHTML, 'Back to Live ↩');
  cardBtn.click();
  assert.deepEqual(events, ['enterLiveMode']);

  // Switch to live mode and verify click triggers resync and syncLiveSlotStatus updates in place
  state.viewMode = 'live';
  ctx.renderDrawer();
  const renderedBtnRef = cardBtn;
  assert.equal(cardBtn.classList.contains('active'), true);
  assert.match(statusSpan.innerHTML, /LIVE/);

  cardBtn.click();
  assert.deepEqual(events, ['enterLiveMode', ['resync', { reason: 'manual', forceDeviceHub: true }]]);

  state.liveMeta.state = 'resyncing';
  ctx.syncLiveSlotStatus();
  assert.equal(cardBtn, renderedBtnRef);
  assert.equal(cardBtn.classList.contains('resyncing'), true);
  assert.match(statusSpan.innerHTML, /RESYNCING…/);

  state.liveMeta.state = 'streaming';
  ctx.syncLiveSlotStatus();
  assert.equal(cardBtn, renderedBtnRef);
  assert.equal(cardBtn.classList.contains('resyncing'), false);
  assert.match(statusSpan.innerHTML, /LIVE/);
});

test('createLiveMirrorLogger sanitizes PII, writes JSONL, rotates cleanly at UTF-8 newline boundary, and survives unwritable paths', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-log-test-'));
  try {
    const logPath = path.join(tmpDir, 'live-mirror.log');
    const logger = createLiveMirrorLogger({ logFilePath: logPath, maxBytes: 1024, maxRecent: 3 });

    const e1 = logger.log('device_hub_failure', {
      source: 'server',
      serial: 'FOLD7',
      receivedAnyH264Frame: true,
      deviceHubRetried: false,
      stderr: 'line1\nline2',
      checkedLogs: 3,
      text: 'SECRET_PII_NEVER_LOGGED',
    });
    assert.equal(e1.receivedAnyH264Frame, true);
    assert.equal(e1.deviceHubRetried, false);
    assert.equal(e1.stderr, 'line1 line2');
    assert.equal(e1.checkedLogs, 3);
    assert.equal('text' in e1, false);

    for (let i = 0; i < 30; i += 1) {
      logger.log('heartbeat', { source: 'server', attempt: i, message: `entry-${i}-éé-${'x'.repeat(40)}` });
    }
    assert.equal(logger.getRecentEvents(10).length, 3);
    const diskSize = fs.statSync(logPath).size;
    assert.ok(diskSize <= 1024, `Expected rotated log <= 1024 bytes, got ${diskSize}`);
    const lines = fs.readFileSync(logPath, 'utf8').trim().split('\n');
    for (const line of lines) {
      const parsed = JSON.parse(line);
      assert.ok(parsed.ts && parsed.event);
    }

    // Never throws on invalid path
    const badLogger = createLiveMirrorLogger({ logFilePath: path.join(logPath, 'nested-under-file', 'err.log') });
    assert.doesNotThrow(() => badLogger.log('safe_fail', { message: 'ok' }));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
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
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 16, payload: SAMPLE_IDR,
        });
      }, 15);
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
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 25, payload: SAMPLE_IDR,
        });
      }, 10);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    spawnFn: () => {
      const child = new EventEmitter();
      child.stdout = new PassThrough();
      child.stderr = new PassThrough();
      child.kill = () => child.emit('close', 0);
      setTimeout(() => child.stdout.write(Buffer.concat([SAMPLE_SPS_PPS, SAMPLE_IDR])), 15);
      return child;
    },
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

test('adbService.captureLiveFrame({ skipDeviceCheck: true }) skips adb devices -l while default still runs it', async () => {
  const adbCalls = [];
  const adb = createAdbService({
    repoRoot: os.tmpdir(),
    execRunner: async (_cmd, args) => {
      const joined = args.join(' ');
      adbCalls.push(joined);
      if (joined === 'devices -l') return { stdout: 'List of devices attached\nFOLD7 device model:SM_F966Q\n', stderr: '' };
      if (joined.includes('dumpsys display')) return { stdout: "DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=0, uniqueId='local:1', orientation=0, densityDpi=420, deviceWidth=1080, deviceHeight=2520}", stderr: '' };
      if (joined.includes('screencap')) return { stdout: VALID_PNG, stderr: '' };
      return { stdout: '', stderr: '' };
    },
    sleepFn: async () => {},
  });

  await adb.captureLiveFrame({ device: 'FOLD7', rawBuffer: true });
  assert.equal(adbCalls.filter((c) => c === 'devices -l').length, 1);

  await adb.captureLiveFrame({ device: 'FOLD7', rawBuffer: true, skipDeviceCheck: true });
  assert.equal(adbCalls.filter((c) => c === 'devices -l').length, 1);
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
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 10, payload: SAMPLE_IDR,
        });
      }, 15);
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
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 30, payload: SAMPLE_IDR,
        });
      }, 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    spawnFn: () => {
      const child = new EventEmitter();
      child.stdout = new PassThrough();
      child.stderr = new PassThrough();
      child.kill = () => child.emit('close', 0);
      setTimeout(() => child.stdout.write(Buffer.concat([SAMPLE_SPS_PPS, SAMPLE_IDR])), 15);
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

test('initFeedbackDrawer reportMirrorIssue upserts single deduplicated plugin comment and respects delete/clear dismissal', async () => {
  function makeClassList(initial = []) {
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
  }

  const toolCalls = [];
  const state = {
    viewMode: 'live',
    selectedDevice: 'FOLD7',
    devices: [],
    snapshots: [],
    comments: [],
    liveMeta: { state: 'streaming' },
    dispatch: { prefs: {}, sidecar: {} },
    dispatching: false,
  };
  const noopBtn = { disabled: false, textContent: '', title: '', addEventListener: () => {} };
  const makeMockNode = () => {
    const noopEl = {
      className: '',
      innerHTML: '',
      textContent: '',
      dataset: {},
      children: [],
      classList: makeClassList(),
      addEventListener: () => {},
      appendChild: (c) => { noopEl.children.push(c); return c; },
      querySelector: () => makeMockNode(),
    };
    return noopEl;
  };
  const ctx = {
    app: { getHostCapabilities: () => ({}) },
    state,
    el: {
      liveDeviceSlot: { classList: makeClassList(['hidden']), innerHTML: '', querySelector: () => null },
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
    callTool: async (name, args) => { toolCalls.push({ name, args }); return {}; },
    hasOnlineDevice: () => false,
    openConfirmModal: () => {},
    ensureSnapshotImage: async () => null,
    renderAll: () => ctx.renderDrawer?.(),
  };

  const prevDocument = globalThis.document;
  globalThis.document = { createElement: () => makeMockNode() };
  try {
    initFeedbackDrawer(ctx);

    // Guarded while dispatching
    state.dispatching = true;
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 0);
    state.dispatching = false;

    // Two reports upsert ONE comment (count ×1 -> ×2) and throttle save_draft_comment
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 1);
    assert.equal(state.comments[0].uid, 'plugin_auto_live_mirror_error');
    assert.equal(state.comments[0].targetScope, 'plugin');
    assert.match(state.comments[0].text, /×2/);
    assert.equal(toolCalls.filter((c) => c.name === 'save_draft_comment').length, 1);

    // Deleting suppresses re-upsert for same signature until resetMirrorIssueDismissal
    ctx.deleteComment('plugin_auto_live_mirror_error');
    assert.equal(state.comments.length, 0);
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 0);

    ctx.resetMirrorIssueDismissal();
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 1);
  } finally {
    globalThis.document = prevDocument;
  }
});

test('UI DOM contract & legacy HTTP fallback removal check', () => {
  const drDir = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
  const html = fs.readFileSync(path.join(drDir, 'ui', 'template.html'), 'utf8');
  const css = fs.readFileSync(path.join(drDir, 'ui', 'styles.css'), 'utf8');

  assert.equal(html.includes('id="inspectorBar"'), false);
  assert.match(html, /<button[^>]+id="metaLivePill"/);
  assert.match(html, /<div id="hoverBox"[^>]*><span id="hoverBoxLabel"[^>]*><\/span><\/div>/);

  assert.equal(css.includes('.inspector-bar'), false);
  assert.equal(css.includes('.inspector-ancestors'), false);
  assert.equal(css.includes('.live-pill.degraded'), true);
  assert.equal(css.includes('.hover-box-label'), true);

  assert.equal(fs.existsSync(path.join(drDir, 'server.mjs')), false);
  assert.equal(fs.existsSync(path.join(drDir, 'public')), false);
});

test('readLastListeningPort backward chunked scan handles >16KB tails and chunk boundaries', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hublog-test-'));
  try {
    const bigLog = path.join(tmpDir, 'sidecar-big.log');
    const header = '2026-12-31T00:00:00Z Device Hub listening on http://localhost:43123\n';
    const tail = `${'2026-12-31T01:00:00Z heartbeat frame decoded ok\n'.repeat(3000)}`;
    fs.writeFileSync(bigLog, header + tail, 'utf8');
    assert.ok(fs.statSync(bigLog).size > 128 * 1024);
    assert.equal(readLastListeningPort(bigLog), 43123);

    const mgr = createDeviceHubManager({
      logPaths: [bigLog],
      fetchFn: async (url) => {
        assert.equal(url, 'http://127.0.0.1:43123/api/status');
        return { ok: true, json: async () => ({ status: 'ok' }) };
      },
    });
    const ep = await mgr.ensureReady();
    assert.equal(ep.port, 43123);

    // Chunk boundary straddling test with small chunkBytes=128
    const boundaryLog = path.join(tmpDir, 'sidecar-boundary.log');
    const prefix = 'x'.repeat(105);
    const listening = 'Device Hub listening on http://localhost:51999\n';
    const suffix = 'y'.repeat(130);
    fs.writeFileSync(boundaryLog, prefix + listening + suffix, 'utf8');
    assert.equal(readLastListeningPort(boundaryLog, { chunkBytes: 128, overlapBytes: 64 }), 51999);
  } finally {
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
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
      }, 15);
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

test('client+server integration: suspendForRestart preserves canvas without fallback/issues, rotates wsUrl/token, and secondary pane handles server restarting', async () => {
  const adb = createFakeAdb();
  const mirror1 = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: { ensureReady: async () => ({ port: 12345, wsUrl: 'ws://127.0.0.1:12345/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 10, payload: SAMPLE_IDR,
        });
      }, 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    displayWatchIntervalMs: 0,
  });
  const mirror2 = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: { ensureReady: async () => ({ port: 12346, wsUrl: 'ws://127.0.0.1:12346/mirror/ws', owned: false }), stop: () => {} },
    openDeviceHubSessionFn: (cbs) => {
      setTimeout(() => {
        cbs.onConnected?.();
        cbs.onConfig?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          codec: 'avc1.640034', timestampMs: 0, payload: SAMPLE_SPS_PPS,
        });
        cbs.onFrame?.({
          displayId: 0, width: 1080, height: 2520,
          displayOrientation: 0, displayOrientationCorrection: 0,
          isKeyframe: true, timestampMs: 25, payload: SAMPLE_IDR,
        });
      }, 15);
      return { isOpen: () => true, sendJson: () => true, close: () => {} };
    },
    displayWatchIntervalMs: 0,
  });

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
  const makeClassList = () => {
    const set = new Set();
    return { add: (c) => set.add(c), remove: (c) => set.delete(c), toggle: () => {}, contains: (c) => set.has(c) };
  };
  const makeNode = () => {
    const n = {
      className: '', innerHTML: '', textContent: '', dataset: {}, children: [],
      classList: makeClassList(), addEventListener: () => {},
      appendChild: (c) => { n.children.push(c); return c; },
      querySelector: () => makeNode(),
    };
    return n;
  };
  const deletedUids = [];
  const state = {
    viewMode: 'live', selectedDevice: 'FOLD7', devices: [], snapshots: [], comments: [],
    liveMeta: { state: 'streaming' }, dispatch: { prefs: {}, sidecar: {} }, dispatching: false,
  };
  const noopBtn = { disabled: false, textContent: '', title: '', addEventListener: () => {} };
  const ctx = {
    app: { getHostCapabilities: () => ({}) },
    state,
    el: {
      liveDeviceSlot: { classList: makeClassList(), innerHTML: '', querySelector: () => null },
      drawerOpenBadge: { textContent: '' },
      compactFeedbackBadge: { textContent: '' },
      snapCountBadge: { textContent: '', classList: makeClassList() },
      addressCommentsBtn: { ...noopBtn },
      copyPromptBtn: { ...noopBtn },
      clearDraftsBtn: { ...noopBtn },
      commentsList: makeNode(),
    },
    escapeHtml: (s) => String(s ?? ''),
    formatTime: () => '',
    showToast: () => {},
    showBanner: () => {},
    copyTextToClipboard: async () => true,
    callTool: async (name, args) => { if (name === 'delete_draft_comment') deletedUids.push(args.uid); return {}; },
    hasOnlineDevice: () => false,
    openConfirmModal: () => {},
    ensureSnapshotImage: async () => null,
    renderAll: () => ctx.renderDrawer?.(),
  };

  const prevDoc = globalThis.document;
  globalThis.document = { createElement: () => makeNode() };
  try {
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
  } finally {
    globalThis.document = prevDoc;
  }
});
