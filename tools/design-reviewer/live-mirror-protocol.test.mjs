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
  computeCappedScreenrecordSize,
  createDeviceHubManager,
  dispatchDeviceHubInput,
  KEYCODE_TO_ANDROID_INT,
  mapCanvasPointToDevice,
  parseDeviceHubVideoPacket,
  readLastListeningPort,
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
import {
  VALID_PNG,
  buildDeviceHubPacket,
  waitForCondition,
} from './live-mirror-test-helpers.mjs';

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
