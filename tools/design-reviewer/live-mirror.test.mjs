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
