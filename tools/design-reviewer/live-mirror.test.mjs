import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { EventEmitter } from 'node:events';
import { PassThrough } from 'node:stream';

import { AnnexBParser, extractAvcCodecFromSps } from './lib/h264-parser.mjs';
import { createLiveInputShell } from './lib/live-input-shell.mjs';
import {
  createLiveMirrorServer,
  FRAME_FLAG_KEYFRAME,
  FRAME_KIND_H264,
  FRAME_KIND_PNG,
} from './lib/live-mirror-server.mjs';
import { createSessionStore } from './lib/session-store.mjs';
import { createAdbService, parseActiveDisplayInfo } from './lib/adb-service.mjs';

const VALID_PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=',
  'base64',
);

test('AnnexBParser frames split SPS/PPS/IDR/P chunks, extracts AVC codec, and flushes trailing frame on idle', async () => {
  const frames = [];
  const codecs = [];
  const parser = new AnnexBParser({
    idleFlushMs: 20,
    onCodec: (c) => codecs.push(c),
    onFrame: (f) => frames.push(f),
  });

  const sps = Buffer.from([0x67, 0x64, 0x00, 0x34, 0xac, 0xb4]);
  const pps = Buffer.from([0x68, 0xee, 0x06, 0xf2, 0xc0]);
  const idr = Buffer.from([0x65, 0xb8, 0x40, 0xf7, 0xfe, 0x5a]);
  const pFrame = Buffer.from([0x41, 0xe2, 0x20, 0x8b, 0xff]);
  const sc = Buffer.from([0x00, 0x00, 0x00, 0x01]);

  assert.equal(extractAvcCodecFromSps(sps), 'avc1.640034');

  // Feed split across arbitrary chunk boundaries (just like adb stdout)
  const fullStream = Buffer.concat([sc, sps, sc, pps, sc, idr]);
  parser.push(fullStream.subarray(0, 8));
  parser.push(fullStream.subarray(8, 17));
  parser.push(fullStream.subarray(17));

  // Wait for idle flush to emit trailing IDR frame even when screen is static
  await new Promise((r) => setTimeout(r, 50));
  assert.deepEqual(codecs, ['avc1.640034']);
  assert.equal(frames.length, 1);
  assert.equal(frames[0].isKeyframe, true);
  assert.ok(frames[0].data.includes(sps));
  assert.ok(frames[0].data.includes(pps));
  assert.ok(frames[0].data.includes(idr));

  // Push a P-frame and flush explicitly
  parser.push(Buffer.concat([sc, pFrame]));
  parser.flush();
  assert.equal(frames.length, 2);
  assert.equal(frames[1].isKeyframe, false);
  assert.ok(frames[1].data.includes(pFrame));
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

    // Can read staged raw image from memory
    const memImg = store.getSnapshotImage({ snapshotId: 'snap_eph_1', variant: 'raw' });
    assert.equal(memImg.ephemeral, true);
    assert.ok(memImg.dataUrl.startsWith('data:image/png;base64,'));

    // Discarding an unused ephemeral snapshot leaves zero files on disk
    const discarded = store.discardPendingSnapshot({ snapshotId: 'snap_eph_1' });
    assert.equal(discarded.discarded, true);
    assert.equal(store.getSessionSummary().snapshots.length, 0);
    assert.throws(() => store.getSnapshotImage({ snapshotId: 'snap_eph_1', variant: 'raw' }), /not found/);

    // Staging a second snapshot and saving a comment commits it atomically to disk + session + feedback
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
    // DOWN executes immediately
    shell.sendTouch({ action: 'DOWN', x: 500, y: 1200 });
    assert.ok(written.some((w) => w.includes('motionevent DOWN 500 1200')));

    // Rapid MOVE burst while DOWN is still in-flight coalesces to ONLY the latest coordinate
    shell.sendTouch({ action: 'MOVE', x: 500, y: 1180 });
    shell.sendTouch({ action: 'MOVE', x: 500, y: 1150 });
    shell.sendTouch({ action: 'MOVE', x: 500, y: 1100 });
    assert.equal(written.some((w) => w.includes('motionevent MOVE')), false);

    // Ack DOWN -> only the latest MOVE (500, 1100) is sent, intermediate 1180/1150 dropped
    childRef.stdout.write('__GG_INP_ACK__\n');
    await new Promise((r) => setTimeout(r, 15));
    const moves = written.filter((w) => w.includes('motionevent MOVE'));
    assert.equal(moves.length, 1);
    assert.ok(moves[0].includes('motionevent MOVE 500 1100'));

    // UP is queued as discrete and fires right after MOVE acks
    shell.sendTouch({ action: 'UP', x: 500, y: 1080 });
    childRef.stdout.write('__GG_INP_ACK__\n');
    await new Promise((r) => setTimeout(r, 15));
    assert.ok(written.some((w) => w.includes('motionevent UP 500 1080')));

    // Native mouse wheel scroll
    shell.sendScroll({ x: 540, y: 900, deltaY: 300 });
    childRef.stdout.write('__GG_INP_ACK__\n');
    await new Promise((r) => setTimeout(r, 15));
    assert.ok(written.some((w) => w.includes('mouse scroll 540 900 --axis VSCROLL,-3')));
  } finally {
    shell.destroy();
  }
});

test('live-mirror-server authenticates WebSocket, streams H.264 + PNG fallback, forwards input, and tears down cleanly', async () => {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-mirror-test-'));
  const adbCalls = [];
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

  const fakeSpawn = () => {
    const child = new EventEmitter();
    child.stdout = new PassThrough();
    child.stderr = new PassThrough();
    child.kill = () => {
      killed = true;
      child.emit('close', 0);
    };
    spawnedProc = child;
    // Emit SPS + PPS + IDR shortly after spawn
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
    spawnFn: fakeSpawn,
    displayWatchIntervalMs: 0,
    pngFallbackIntervalMs: 50,
  });

  try {
    const info = await mirror.start();
    assert.ok(info.port > 0);
    assert.ok(info.wsUrl.startsWith('ws://127.0.0.1:'));

    // Reject bad token
    await assert.rejects(
      () => new Promise((resolve, reject) => {
        const badWs = new WebSocket(`${info.wsUrl}?device=FOLD7&token=wrong`);
        badWs.addEventListener('open', () => { badWs.close(); resolve(); });
        badWs.addEventListener('error', () => reject(new Error('rejected')));
      }),
    );

    // Connect valid client and verify meta + H.264 binary frame + tap forwarding + PNG fallback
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
          if (kind === FRAME_KIND_H264) {
            clearTimeout(timeout);
            resolve();
          }
        }
      });
      ws.addEventListener('error', (err) => { clearTimeout(timeout); reject(err); });
    });

    assert.equal(receivedKinds[0].kind, FRAME_KIND_H264);
    assert.equal(receivedKinds[0].flags, FRAME_FLAG_KEYFRAME);
    assert.equal(receivedKinds[0].w, 1080);
    assert.equal(receivedKinds[0].h, 2520);
    assert.ok(receivedTexts.some((m) => m.type === 'meta' && m.codec === 'avc1.640034'));

    // Forward tap over WebSocket
    ws.send(JSON.stringify({ type: 'tap', x: 540, y: 1200 }));
    await new Promise((r) => setTimeout(r, 80));
    assert.ok(adbCalls.some((c) => c.args.includes('tap') && c.args.includes('540') && c.args.includes('1200')));

    // Switch to PNG fallback over WebSocket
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

    // Closing last client tears down session and kills screenrecord process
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
