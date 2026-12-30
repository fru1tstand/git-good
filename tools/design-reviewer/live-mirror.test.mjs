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
} from './lib/device-hub-bridge.mjs';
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

test('createDeviceHubManager reuses healthy sidecar from log and lazy-spawns + sync-kills owned sidecar', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hub-mgr-'));
  let healthServer = null;
  try {
    healthServer = http.createServer((req, res) => {
      if (req.url === '/api/status') {
        res.writeHead(200, { 'Content-Type': 'application/json' });
        res.end(JSON.stringify({ status: 'ok' }));
        return;
      }
      res.writeHead(404);
      res.end();
    });
    await new Promise((r) => healthServer.listen(0, '127.0.0.1', r));
    const livePort = healthServer.address().port;

    const logFile = path.join(tmpDir, 'sidecar.log');
    fs.writeFileSync(logFile, `boot\nDevice Hub listening on http://localhost:${livePort}\n`, 'utf8');

    let spawnCount = 0;
    const mgrReuse = createDeviceHubManager({
      logPaths: [logFile],
      spawnFn: () => { spawnCount += 1; throw new Error('Should not spawn'); },
    });
    const ep1 = await mgrReuse.ensureReady();
    assert.equal(ep1.port, livePort);
    assert.equal(ep1.owned, false);
    assert.equal(spawnCount, 0);
    mgrReuse.stop();

    // Missing log -> lazy spawn + sync kill on stop()
    const syncKills = [];
    const fakeSpawn = (_bin, _args, opts) => {
      const child = new EventEmitter();
      child.pid = 42424;
      child.stdout = new PassThrough();
      child.stderr = new PassThrough();
      const targetPort = opts.env.ANTIGRAVITY_SIDECAR_WEB_PORT;
      assert.equal(opts.env.ANDROID_CLI_SIDECAR, '1');
      assert.ok(Number(targetPort) > 0);
      setTimeout(() => {
        child.stdout.write(`Device Hub listening on http://localhost:${livePort}\n`);
      }, 15);
      return child;
    };
    const mgrSpawn = createDeviceHubManager({
      logPaths: [path.join(tmpDir, 'missing.log')],
      spawnFn: fakeSpawn,
      spawnSyncFn: (cmd, args) => { syncKills.push({ cmd, args }); },
    });
    const ep2 = await mgrSpawn.ensureReady();
    assert.equal(ep2.port, livePort);
    assert.equal(ep2.owned, true);
    mgrSpawn.stop();
    if (process.platform === 'win32') {
      assert.equal(syncKills.length, 1);
      assert.equal(syncKills[0].cmd, 'taskkill');
      assert.deepEqual(syncKills[0].args, ['/PID', '42424', '/T', '/F']);
    }
  } finally {
    if (healthServer) await new Promise((r) => healthServer.close(r));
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
      ws.send(JSON.stringify({ type: 'request_png_fallback' }));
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

test('live-mirror-server retries with private device-hub sidecar when shared sidecar rejects with another view error', async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hub-priv-'));
  const mockExec = async (_cmd, args) => {
    const joined = args.join(' ');
    if (joined === 'devices -l') return { stdout: 'List of devices attached\nFOLD7 device model:SM_F966Q\n', stderr: '' };
    return { stdout: '', stderr: '' };
  };

  const calls = [];
  const adb = createAdbService({ repoRoot: root, execRunner: mockExec, sleepFn: async () => {} });
  const mirror = createLiveMirrorServer({
    adbService: adb,
    enableDeviceHub: true,
    deviceHubManager: {
      ensureReady: async ({ forcePrivate = false } = {}) => {
        calls.push(forcePrivate);
        return forcePrivate
          ? { port: 22222, wsUrl: 'ws://127.0.0.1:22222/mirror/ws', owned: true }
          : { port: 11111, wsUrl: 'ws://127.0.0.1:11111/mirror/ws', owned: false };
      },
      stop: () => {},
    },
    openDeviceHubSessionFn: ({ wsUrl, onConnected, onConfig, onFrame, onError }) => {
      if (wsUrl.includes('11111')) {
        setTimeout(() => {
          onConnected?.();
          onError?.(new Error('Mirroring was opened in another view'));
        }, 10);
      } else {
        setTimeout(() => {
          onConnected?.();
          onConfig?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            codec: 'avc1.640034', timestampMs: 0,
            payload: Buffer.from([0, 0, 0, 1, 0x67, 0x64, 0x00, 0x34, 0, 0, 0, 1, 0x68, 0xee]),
          });
          onFrame?.({
            displayId: 0, width: 1080, height: 2520,
            displayOrientation: 0, displayOrientationCorrection: 0,
            isKeyframe: true, timestampMs: 16,
            payload: Buffer.from([0, 0, 0, 1, 0x65, 0xb8, 0x40]),
          });
        }, 15);
      }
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
      const timeout = setTimeout(() => reject(new Error('Timed out waiting for private hub frame')), 3000);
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

    assert.deepEqual(calls, [false, true]);
    assert.equal(metas[metas.length - 1].backend, 'device-hub');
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

function createClientHarness({ onDecodeChunk } = {}) {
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
      fps: 0, orientationCorrection: 0,
    },
  };

  const statuses = [];
  const toasts = [];
  const ctx = {
    state,
    el: { liveCanvas: canvas },
    callTool: async () => ({}),
    showToast: (msg, kind) => toasts.push({ msg, kind }),
    renderLiveStatus: () => statuses.push({ ...state.liveMeta }),
    syncFrameBounds: () => {},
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
    decoders,
    decodedChunks,
    createdFrames,
    bitmapDraws,
    clientOptions: {
      resyncCooldownMs: 30,
      stallTimeoutMs: 60,
      manualEscalateTimeoutMs: 90,
      reconnectCloseWaitMs: 50,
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
    await client.disconnect();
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
    await client.disconnect();
    await mirror.stop();
  }
});

test('client+server integration: persistent decode errors escalate resync -> WS reconnect -> PNG fallback and retain frozen PNG', async () => {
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
      () => harness.state.liveMeta.mode === 'png' && harness.drawCalls.length >= 1,
      4000,
      'Escalated to PNG fallback and painted PNG',
    );
    assert.equal(harness.bitmapDraws.length >= 1, true);
    assert.equal(harness.drawCalls[0].src.kind, 'png-bitmap');

    // Verify frozen PNG blob retention paints on setFrozen(false)
    const drawsBeforeFreeze = harness.drawCalls.length;
    client.setFrozen(true);
    await new Promise((r) => setTimeout(r, 80));
    assert.equal(harness.drawCalls.length, drawsBeforeFreeze);
    client.setFrozen(false);
    await waitForCondition(() => harness.drawCalls.length > drawsBeforeFreeze, 2000, 'Retained PNG painted on unfreeze');
  } finally {
    await client.disconnect();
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
    await client.disconnect();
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
  assert.deepEqual(events, ['enterLiveMode', ['resync', { reason: 'manual' }]]);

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
