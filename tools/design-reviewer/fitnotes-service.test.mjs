import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';

import {
  assertSafeId,
  getPaths,
  resolveJailedFitnotesPath,
  resolveJailedSnapshotPath,
} from './lib/paths.mjs';
import {
  ALL_ROUTES,
  PRIMARY_ROUTES,
  SCENARIOS,
  SECONDARY_ROUTES,
  assertAllowedKeycode,
  assertValidRoute,
  assertValidScenario,
} from './lib/route-catalog.mjs';
import { createSessionStore } from './lib/session-store.mjs';
import { createAdbService, escapeAdbInputText, parseActiveDisplayInfo } from './lib/adb-service.mjs';
import { createFitnotesService } from './lib/fitnotes-service.mjs';

const VALID_PNG_BYTES = Buffer.from([
  137, 80, 78, 71, 13, 10, 26, 10,
  0, 0, 0, 13, 73, 72, 68, 82,
  0, 0, 4, 56, 0, 0, 9, 216, 8, 6, 0, 0, 0,
]);

const SAMPLE_LAYOUT_DUMP = JSON.stringify([
  {
    package: 'me.fru1t.gitgood',
    type: 'APPLICATION',
    layer: 1,
    bounds: '[0,0][1080,2520]',
    content: [
      {
        class: 'android.view.View',
        'resource-id': 'gg_route:ActiveWorkout',
        bounds: '[0,0][1080,2520]',
        children: [
          {
            class: 'android.widget.Button',
            'resource-id': 'workout_complete_box_0',
            text: 'Complete',
            bounds: '[900,400][1000,500]',
          },
        ],
      },
    ],
  },
]);

function createTempRepo() {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-lab-test-'));
  fs.mkdirSync(path.join(root, 'training_data'), { recursive: true });
  return root;
}

function createSyntheticFitnotesDb(dbPath, { includeTrainingLog = true } = {}) {
  const db = new DatabaseSync(dbPath);
  try {
    db.exec(`
      CREATE TABLE exercise (
        _id INTEGER PRIMARY KEY,
        name TEXT NOT NULL,
        category_id INTEGER
      );
      INSERT INTO exercise (_id, name, category_id) VALUES
        (1, 'SENSITIVE_EXERCISE_BARBELL_BENCH', 1),
        (2, 'SENSITIVE_EXERCISE_BULGARIAN_SPLIT', 2);
    `);
    if (includeTrainingLog) {
      db.exec(`
        CREATE TABLE training_log (
          _id INTEGER PRIMARY KEY,
          exercise_id INTEGER NOT NULL,
          date TEXT NOT NULL,
          metric_weight REAL,
          reps INTEGER,
          unit INTEGER
        );
        CREATE TABLE Comment (
          _id INTEGER PRIMARY KEY,
          date TEXT,
          owner_type_id INTEGER,
          owner_id INTEGER,
          comment TEXT
        );
        INSERT INTO training_log (_id, exercise_id, date, metric_weight, reps, unit) VALUES
          (10, 1, '2026-10-12 08:15:00', 100.0, 5, 1),
          (11, 1, '2026-10-12 08:20:00', 102.5, 5, 1),
          (12, 2, '2026-10-12', 40.0, 8, 1),
          (13, 1, '2026-10-14', 105.0, 3, 1);
        INSERT INTO Comment (_id, date, owner_type_id, owner_id, comment) VALUES
          (1, '2026-10-14', 1, 13, 'PRIVATE_USER_COMMENT_SHOULD_NEVER_LEAK');
      `);
    }
  } finally {
    db.close();
  }
}

test('paths.mjs enforces SAFE_ID_RE, FitNotes path jail, and snapshot path jail', () => {
  const root = createTempRepo();
  try {
    const paths = getPaths(root);
    const validDb = path.join(paths.trainingDataDir, 'Synth Backup_2026.fitnotes');
    fs.writeFileSync(validDb, 'SQLite format 3\0', 'ascii');
    assert.equal(
      resolveJailedFitnotesPath('Synth Backup_2026.fitnotes', paths.trainingDataDir),
      validDb,
    );

    for (const bad of [
      '../escape.fitnotes',
      'sub/nested.fitnotes',
      'sub\\nested.fitnotes',
      'foo..bar.fitnotes',
      'C:\\evil.fitnotes',
      'not_fitnotes.db',
      '.hidden',
      '',
    ]) {
      assert.throws(() => resolveJailedFitnotesPath(bad, paths.trainingDataDir), /Invalid|required/);
    }

    assert.throws(() => resolveJailedFitnotesPath('missing.fitnotes', paths.trainingDataDir), /not found/);
    assert.throws(() => resolveJailedSnapshotPath(paths.snapshotsDir, '../session.json'), /traversal|Invalid/);
    assert.throws(() => resolveJailedSnapshotPath(paths.snapshotsDir, 'a/b.png'), /traversal|Invalid/);
    assert.equal(
      resolveJailedSnapshotPath(paths.snapshotsDir, 'snap_1.png'),
      path.join(paths.snapshotsDir, 'snap_1.png'),
    );

    assert.equal(assertSafeId('snap_123-abc'), 'snap_123-abc');
    assert.throws(() => assertSafeId('../bad'), /Invalid/);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('route-catalog.mjs exposes all 33 DebugLaunchExtras routes, 4 wiping scenarios, and keycode allowlist', () => {
  assert.equal(PRIMARY_ROUTES.length, 10);
  assert.equal(SECONDARY_ROUTES.length, 23);
  assert.equal(ALL_ROUTES.length, 33);
  assert.equal(SCENARIOS.length, 4);
  assert.ok(SCENARIOS.every((s) => s.wipesDatabase === true));

  assert.equal(assertValidRoute('TodayHub'), 'TodayHub');
  assert.equal(assertValidRoute('SettingsGemini'), 'SettingsGemini');
  assert.throws(() => assertValidRoute('NonExistentRoute'), /Unknown route/);

  assert.equal(assertValidScenario('mid_workout_pr'), 'mid_workout_pr');
  assert.throws(() => assertValidScenario('drop_tables'), /Unknown debug scenario/);

  assert.equal(assertAllowedKeycode('KEYCODE_BACK'), 'KEYCODE_BACK');
  assert.throws(() => assertAllowedKeycode('KEYCODE_POWER'), /Disallowed keycode/);
});

test('fitnotes-service listFitnotesDates reads synthetic node:sqlite DB with strict zero-PII output', () => {
  const root = createTempRepo();
  try {
    const paths = getPaths(root);
    const dbPath = path.join(paths.trainingDataDir, 'synthetic_test.fitnotes');
    createSyntheticFitnotesDb(dbPath, { includeTrainingLog: true });

    const nonSqlite = path.join(paths.trainingDataDir, 'corrupt.fitnotes');
    fs.writeFileSync(nonSqlite, 'not a sqlite database', 'utf8');

    const missingLog = path.join(paths.trainingDataDir, 'missing_log.fitnotes');
    createSyntheticFitnotesDb(missingLog, { includeTrainingLog: false });

    const svc = createFitnotesService({ repoRoot: root });
    const backups = svc.listFitnotesBackups();
    assert.equal(backups.backups.length, 3);
    assert.ok(backups.backups.every((b) => b.fileName.endsWith('.fitnotes')));

    const result = svc.listFitnotesDates({ backupName: 'synthetic_test.fitnotes' });
    assert.equal(result.backupName, 'synthetic_test.fitnotes');
    assert.equal(result.totalDays, 2);
    assert.equal(result.minDate, '2026-10-12');
    assert.equal(result.maxDate, '2026-10-14');
    assert.deepEqual(result.dates, [
      { date: '2026-10-14', setCount: 1, exerciseCount: 1 },
      { date: '2026-10-12', setCount: 3, exerciseCount: 2 },
    ]);

    const serialized = JSON.stringify(result);
    assert.equal(serialized.includes('SENSITIVE_EXERCISE'), false);
    assert.equal(serialized.includes('PRIVATE_USER_COMMENT'), false);

    assert.throws(() => svc.listFitnotesDates({ backupName: 'corrupt.fitnotes' }), /not a valid SQLite 3/);
    assert.throws(() => svc.listFitnotesDates({ backupName: 'missing_log.fitnotes' }), /training_log/);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('session-store handles snapshot CRUD, comment resolution lifecycle, annotated PNG, and stateContext feedback sync', () => {
  const root = createTempRepo();
  try {
    const store = createSessionStore({ repoRoot: root });
    const added = store.addSnapshot({
      id: 'snap_1',
      pngBuffer: VALID_PNG_BYTES,
      layoutRawJson: SAMPLE_LAYOUT_DUMP,
      parsedLayout: {
        activeRoute: 'ActiveWorkout',
        activePackage: 'me.fru1t.gitgood',
        screenSize: { width: 1080, height: 2520 },
        nodes: [{ id: 'n1', testTag: 'workout_complete_box_0' }],
      },
      device: { serial: 'RFCW123', model: 'SM F966Q', density: 2.75 },
      captureMethod: 'adb-screencap',
      stateContext: { pinnedClockDate: '2026-10-14', backupName: 'synthetic.fitnotes', route: 'ActiveWorkout' },
    });
    assert.ok(added.imageDataUrl.startsWith('data:image/png;base64,'));

    const info = store.getSnapshotInfo({ snapshotId: 'snap_1' });
    assert.equal(info.snapshots.length, 1);
    assert.equal(info.snapshots[0].nodeCount, 1);
    assert.equal('nodes' in info.snapshots[0], false);
    assert.equal(info.snapshots[0].stateContext.pinnedClockDate, '2026-10-14');

    const img = store.getSnapshotImage({ snapshotId: 'snap_1', variant: 'raw' });
    assert.equal(img.width, 1080);
    assert.equal(img.height, 2520);

    const saved = store.saveComment({
      snapshotId: 'snap_1',
      designId: 'workout_complete_box_0',
      testTag: 'workout_complete_box_0',
      ancestorTags: ['workout_set_row_0', 'workout_exercise_card'],
      text: 'Increase tap target to 48dp.',
    });
    assert.equal(saved.feedbackJson.items[0].stateSnapshot.pinnedClockDate, '2026-10-14');
    assert.deepEqual(saved.feedbackJson.items[0].ancestorTags, [
      'workout_set_row_0',
      'workout_exercise_card',
    ]);

    const updated = store.updateComment({ uid: saved.comment.uid, text: 'Increase tap target to 52dp.' });
    assert.equal(updated.comment.text, 'Increase tap target to 52dp.');

    const annotated = store.saveAnnotatedPng({
      snapshotId: 'snap_1',
      dataUrl: `data:image/png;base64,${VALID_PNG_BYTES.toString('base64')}`,
    });
    assert.equal(annotated.ok, true);
    assert.equal(store.getSnapshotImage({ snapshotId: 'snap_1', variant: 'annotated' }).variant, 'annotated');

    const resolved = store.markCommentResolved({
      uid: saved.comment.uid,
      resolved: true,
      resolutionNote: 'Widened box to 52dp',
    });
    assert.equal(resolved.resolved, true);
    assert.equal(store.listComments().openCount, 0);
    assert.equal(store.listComments({ includeResolved: true }).comments.length, 1);
    assert.throws(() => store.markCommentResolved({ uid: 'missing_uid' }), /not found/);

    const cleared = store.clearComments({ resolvedOnly: true });
    assert.equal(cleared.removedCount, 1);
    const del = store.deleteSnapshot({ snapshotId: 'snap_1' });
    assert.equal(del.ok, true);
    assert.equal(store.getSnapshotInfo().snapshots.length, 0);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('adb-service routes 64-bit physicalDisplayId to screencap -d and keeps 32-bit logicalDisplayId for input', async () => {
  const root = createTempRepo();
  const recordedCalls = [];
  const foldableDumpsys = `
    Display Device Info{"Built-in Screen": uniqueId "local:4619827677550801152", 1812 x 2176, state ON}
    Display Device Info{"Cover Screen": uniqueId "local:4619827677550801153", 1080 x 2520, state OFF}
    Logical Displays: size=1
      Display 0:
        mDisplayId=0
        mIsEnabled=true
        mInfo=DisplayInfo{"Built-in Screen", displayId 0, state ON}
  `;

  const parsedInfo = parseActiveDisplayInfo(foldableDumpsys, '', 'Physical density: 440\nOverride density: 480');
  assert.equal(parsedInfo.physicalDisplayId, '4619827677550801152');
  assert.equal(parsedInfo.logicalDisplayId, 0);
  assert.equal(parsedInfo.density, 3);

  const mockExec = async (cmd, args) => {
    recordedCalls.push({ cmd, args });
    if (cmd === 'android') {
      const err = new Error('ENOENT');
      err.code = 'ENOENT';
      throw err;
    }
    const joined = args.join(' ');
    if (joined === 'devices -l') {
      return { stdout: 'List of devices attached\nFOLD7  device product:q7q model:SM_F966Q\n', stderr: '' };
    }
    if (joined.includes('dumpsys display')) return { stdout: foldableDumpsys, stderr: '' };
    if (joined.includes('wm density')) return { stdout: 'Physical density: 440', stderr: '' };
    if (joined.includes('screencap')) return { stdout: VALID_PNG_BYTES, stderr: '' };
    return { stdout: '', stderr: '' };
  };

  try {
    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({
      repoRoot: root,
      sessionStore: store,
      execRunner: mockExec,
      sleepFn: async () => {},
    });

    const snap = await adb.snapScreen({ includeNodes: false });
    assert.equal(snap.snapshot.nodes, undefined);
    assert.equal(store.readSession().snapshots[0].captureMethod, 'adb-screencap(d=4619827677550801152)');

    const screencapCall = recordedCalls.find((c) => c.args.includes('screencap'));
    assert.ok(screencapCall.args.includes('-d'));
    assert.ok(screencapCall.args.includes('4619827677550801152'));

    await adb.sendTap({ x: 320, y: 640 });
    await adb.sendText({ text: 'Bench & Press!' });
    await adb.sendKey({ keycode: 'KEYCODE_BACK' });

    const inputCalls = recordedCalls.filter((c) => c.args.includes('input'));
    assert.equal(inputCalls.length, 3);
    for (const call of inputCalls) {
      assert.equal(call.args.includes('4619827677550801152'), false);
      assert.equal(call.args.includes('-d'), false);
    }
    assert.equal(escapeAdbInputText('Bench & Press!'), 'Bench%s\\&%sPress\\!');

    await adb.deployDebug({ autoSnap: false });
    const amStart = recordedCalls.find((c) => c.args.includes('am') && c.args.includes('start'));
    assert.ok(amStart);
    assert.ok(amStart.args.includes('-S'));
    assert.ok(amStart.args.includes('-W'));
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('fitnotes-service loadFitnotesDay, jumpRouteOrScenario confirmWipe guard, and clearDeviceSimData', async () => {
  const root = createTempRepo();
  const paths = getPaths(root);
  const calls = [];

  try {
    const dbPath = path.join(paths.trainingDataDir, 'day_t.fitnotes');
    createSyntheticFitnotesDb(dbPath, { includeTrainingLog: true });

    const mockExec = async (cmd, args) => {
      calls.push({ cmd, args });
      if (args.includes('export-snapshot')) {
        fs.mkdirSync(paths.simDayTDir, { recursive: true });
        fs.writeFileSync(
          path.join(paths.simDayTDir, 'snapshot.json'),
          JSON.stringify({ commits: [{ id: 'c1' }, { id: 'c2' }] }),
          'utf8',
        );
        fs.writeFileSync(
          path.join(paths.simDayTDir, 'day_workout.json'),
          JSON.stringify({
            exercises: [{ exerciseName: 'PRIVATE_EXERCISE_SHOULD_NOT_ECHO' }],
            sets: [{ setIndex: 0 }, { setIndex: 1 }],
          }),
          'utf8',
        );
        return { stdout: 'SENSITIVE_STDOUT_SHOULD_NOT_RETURN', stderr: '' };
      }
      if (args.join(' ') === 'devices -l') {
        return { stdout: 'List of devices attached\nEMU1 device model:Pixel_9_Pro\n', stderr: '' };
      }
      if (args.includes('screencap')) return { stdout: VALID_PNG_BYTES, stderr: '' };
      if (args.includes('layout')) return { stdout: SAMPLE_LAYOUT_DUMP, stderr: '' };
      return { stdout: '', stderr: '' };
    };

    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({ repoRoot: root, sessionStore: store, execRunner: mockExec, sleepFn: async () => {} });
    const svc = createFitnotesService({
      repoRoot: root,
      sessionStore: store,
      adbService: adb,
      execRunner: mockExec,
      sleepFn: async () => {},
    });

    const loaded = await svc.loadFitnotesDay({
      backupName: 'day_t.fitnotes',
      date: '2026-10-14',
      route: 'ActiveWorkout',
    });
    assert.equal(loaded.ok, true);
    assert.deepEqual(loaded.exportSummary, { commitCount: 2, daySetCount: 2, dayExerciseCount: 1 });
    assert.equal(loaded.snapshot.stateContext.pinnedClockDate, '2026-10-14');
    assert.equal(JSON.stringify(loaded).includes('PRIVATE_EXERCISE_SHOULD_NOT_ECHO'), false);
    assert.equal(JSON.stringify(loaded).includes('SENSITIVE_STDOUT_SHOULD_NOT_RETURN'), false);

    const launchCall = calls.find((c) => c.args.includes('debug_snapshot_path'));
    assert.ok(launchCall);
    assert.ok(launchCall.args.includes('--es'));
    assert.ok(launchCall.args.includes('debug_clock_date'));
    assert.ok(launchCall.args.includes('2026-10-14'));
    assert.ok(launchCall.args.includes('/sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_snapshot.json'));

    await assert.rejects(
      () => svc.jumpRouteOrScenario({ scenario: 'mid_workout_pr', route: 'ActiveWorkout' }),
      (err) => err.code === 'SCENARIO_WIPE_CONFIRMATION_REQUIRED',
    );
    await assert.rejects(
      () => svc.jumpRouteOrScenario({ route: 'TodayHub', clockDate: '2026-02-30' }),
      (err) => err.code === 'INVALID_DATE',
    );

    const jumped = await svc.jumpRouteOrScenario({
      scenario: 'mid_workout_pr',
      route: 'ActiveWorkout',
      confirmWipe: true,
    });
    assert.equal(jumped.ok, true);
    assert.equal(jumped.scenario, 'mid_workout_pr');

    const cleared = await svc.clearDeviceSimData({ resetApp: true, clearLocalExport: true });
    assert.equal(cleared.ok, true);
    assert.equal(fs.existsSync(paths.simDayTDir), false);
    assert.equal(store.readSession().lastTimeMachine, null);

    // Non-destructive setAppClock + applyFitnotesWorkout
    const clockSet = await svc.setAppClock({ clockDate: '2026-10-20', autoSnap: false });
    assert.equal(clockSet.ok, true);
    assert.equal(clockSet.clockDate, '2026-10-20');
    assert.equal(store.readSession().lastTimeMachine.pinnedClockDate, '2026-10-20');

    let lastStatusReceipt = null;
    const mockExportDayExec = async (cmd, args) => {
      calls.push({ cmd, args });
      const joined = args.join(' ');
      if (args.includes('export-day')) {
        fs.mkdirSync(paths.simDayTDir, { recursive: true });
        fs.writeFileSync(
          path.join(paths.simDayTDir, 'day_workout.json'),
          JSON.stringify({
            exercises: [{ exerciseName: 'PRIVATE_EXERCISE_SHOULD_NOT_ECHO' }],
            sets: [{ setIndex: 0 }, { setIndex: 1 }, { setIndex: 2 }],
          }),
          'utf8',
        );
        return { stdout: '', stderr: '' };
      }
      if (joined.includes('rm -f') && joined.includes('gg_last_action_status.json')) {
        lastStatusReceipt = null;
        return { stdout: '', stderr: '' };
      }
      if (joined.includes('am') && joined.includes('start')) {
        const reqIdx = args.indexOf('debug_status_request_id');
        if (reqIdx !== -1) {
          lastStatusReceipt = {
            requestId: args[reqIdx + 1],
            action: 'finish_finalized',
            status: 'ok',
            stagedExerciseCount: 1,
            stagedSetCount: 3,
            droppedExercises: [],
            droppedSetCount: 0,
            message: 'Finished 3 sets (1 exercise)',
          };
        }
        return { stdout: 'Status: ok', stderr: '' };
      }
      if (joined.includes('cat') && joined.includes('gg_last_action_status.json')) {
        if (!lastStatusReceipt) throw new Error('cat: No such file or directory');
        return { stdout: JSON.stringify(lastStatusReceipt), stderr: '' };
      }
      return mockExec(cmd, args);
    };
    const svc2 = createFitnotesService({
      repoRoot: root,
      sessionStore: store,
      adbService: createAdbService({ repoRoot: root, sessionStore: store, execRunner: mockExportDayExec, sleepFn: async () => {} }),
      execRunner: mockExportDayExec,
      sleepFn: async () => {},
      statusPollAttempts: 3,
      statusPollIntervalMs: 0,
    });
    const finished = await svc2.applyFitnotesWorkout({
      backupName: 'day_t.fitnotes',
      date: '2026-10-14',
      mode: 'finish',
      autoSnap: false,
    });
    assert.equal(finished.ok, true);
    assert.equal(finished.mode, 'finish');
    assert.equal(finished.appliedClockDate, '2026-10-20');
    assert.equal(finished.setCount, 3);
    assert.equal(finished.exerciseCount, 1);
    assert.deepEqual(finished.droppedExercises, []);
    assert.equal(finished.droppedSetCount, 0);
    assert.equal(JSON.stringify(finished).includes('PRIVATE_EXERCISE_SHOULD_NOT_ECHO'), false);
    const finishLaunch = calls.find((c) => c.args.includes('finish_finalized'));
    assert.ok(finishLaunch);
    assert.equal(finishLaunch.args.includes('-S'), false);
    assert.ok(finishLaunch.args.includes('--activity-single-top'));
    assert.ok(finishLaunch.args.includes('--activity-clear-top'));
    assert.equal(finishLaunch.args.includes('debug_snapshot_path'), false);

    // setDebugOverlay warm launch + session persistence
    const overlayOff = await svc2.setDebugOverlay({ enabled: false });
    assert.equal(overlayOff.ok, true);
    assert.equal(overlayOff.enabled, false);
    assert.equal(store.getSessionSummary().debugOverlayEnabled, false);
    const overlayCall = calls.find((c) => c.args.includes('debug_overlay_visible') && c.args.includes('false'));
    assert.ok(overlayCall);
    assert.equal(overlayCall.args.includes('-S'), false);
    assert.ok(overlayCall.args.includes('--activity-single-top'));
    assert.ok(overlayCall.args.includes('--activity-clear-top'));

    const overlayOn = await svc2.setDebugOverlay({ enabled: true });
    assert.equal(overlayOn.enabled, true);
    assert.equal(store.getSessionSummary().debugOverlayEnabled, true);

    const clockCleared = await svc.setAppClock({ clear: true, autoSnap: false });
    assert.equal(clockCleared.cleared, true);
    assert.equal(store.readSession().lastTimeMachine, null);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('adb-service handles SurfaceFlinger fallback, non-zero logical display -d retry, and single-flight mutexes', async () => {
  const root = createTempRepo();
  const paths = getPaths(root);
  fs.writeFileSync(path.join(paths.trainingDataDir, 'lock.fitnotes'), 'SQLite format 3\0', 'ascii');

  const sfFallback = parseActiveDisplayInfo('no local uniqueId', 'Display 9999999999999 (HWC display 0)');
  assert.equal(sfFallback.physicalDisplayId, '9999999999999');
  assert.equal(sfFallback.logicalDisplayId, 0);

  const nonZeroLogical = parseActiveDisplayInfo(`
    Display Device Info{"Ext": uniqueId "local:111", state ON}
    Logical Displays: size=2
      Display 0:
        mDisplayId=0
        mIsEnabled=false
        state OFF
      Display 2:
        mDisplayId=2
        mIsEnabled=true
        state ON
  `);
  assert.equal(nonZeroLogical.logicalDisplayId, 2);

  let releaseDeploy;
  const deployGate = new Promise((resolve) => { releaseDeploy = resolve; });
  const inputAttempts = [];

  const mockExec = async (cmd, args) => {
    const joined = args.join(' ');
    if (joined === 'devices -l') return { stdout: 'List of devices attached\nDEV1 device model:Pixel\n', stderr: '' };
    if (joined.includes('dumpsys display')) {
      return {
        stdout: 'Logical Displays: size=1\nDisplay 2:\n  mDisplayId=2\n  mIsEnabled=true\n  state ON',
        stderr: '',
      };
    }
    if (joined.includes('input') && args.includes('-d')) {
      inputAttempts.push(args);
      throw new Error('Device rejected -d');
    }
    if (joined.includes('input')) {
      inputAttempts.push(args);
      return { stdout: '', stderr: '' };
    }
    if (joined.includes(':app:installDebug')) {
      await deployGate;
      return { stdout: 'BUILD SUCCESSFUL', stderr: '' };
    }
    return { stdout: '', stderr: '' };
  };

  try {
    const adb = createAdbService({ repoRoot: root, execRunner: mockExec, sleepFn: async () => {} });
    await adb.sendSwipe({ x1: 10, y1: 800, x2: 10, y2: 200, durationMs: 5000 });
    assert.equal(inputAttempts.length, 2);
    assert.ok(inputAttempts[0].includes('-d') && inputAttempts[0].includes('2'));
    assert.equal(inputAttempts[1].includes('-d'), false);
    assert.equal(inputAttempts[1][inputAttempts[1].length - 1], '2000');

    await assert.rejects(() => adb.sendText({ text: 'bad\nline' }), /newlines/);
    await assert.rejects(() => adb.sendText({ text: '' }), /1\.\.256/);

    const firstDeploy = adb.deployDebug({ autoSnap: false });
    await assert.rejects(() => adb.deployDebug({ autoSnap: false }), (err) => err.code === 'BUSY');
    releaseDeploy();
    await firstDeploy;
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('fitnotes-service loadFitnotesDay enforces synchronous single-flight BUSY lock before first await', async () => {
  const root = createTempRepo();
  const paths = getPaths(root);
  fs.writeFileSync(path.join(paths.trainingDataDir, 'lock test.fitnotes'), 'SQLite format 3\0', 'ascii');

  let releaseDevices;
  const devicesGate = new Promise((resolve) => { releaseDevices = resolve; });

  const mockExec = async (cmd, args) => {
    const joined = args.join(' ');
    if (joined === 'devices -l') {
      await devicesGate;
      return { stdout: 'List of devices attached\nDEV1 device model:Pixel\n', stderr: '' };
    }
    if (joined.includes('export-snapshot')) {
      fs.mkdirSync(paths.simDayTDir, { recursive: true });
      fs.writeFileSync(path.join(paths.simDayTDir, 'snapshot.json'), JSON.stringify({ commits: [] }), 'utf8');
      fs.writeFileSync(path.join(paths.simDayTDir, 'day_workout.json'), JSON.stringify({ exercises: [], sets: [] }), 'utf8');
      return { stdout: '', stderr: '' };
    }
    return { stdout: '', stderr: '' };
  };

  try {
    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({ repoRoot: root, sessionStore: store, execRunner: mockExec, sleepFn: async () => {} });
    const svc = createFitnotesService({
      repoRoot: root,
      sessionStore: store,
      adbService: adb,
      execRunner: mockExec,
      sleepFn: async () => {},
    });

    // Fire second call synchronously before devicesGate resolves to prove lock is set before first await
    const firstLoad = svc.loadFitnotesDay({ backupName: 'lock test.fitnotes', date: '2026-10-14', autoSnap: false });
    await assert.rejects(
      () => svc.loadFitnotesDay({ backupName: 'lock test.fitnotes', date: '2026-10-14', autoSnap: false }),
      (err) => err.code === 'BUSY',
    );
    releaseDevices();
    const res = await firstLoad;
    assert.equal(res.ok, true);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('session-store saveComment auto-populates sourceLocation via source-resolver and falls back cleanly when unresolvable', () => {
  const root = createTempRepo();
  try {
    fs.mkdirSync(path.join(root, 'docs'), { recursive: true });
    const todayDir = path.join(root, 'feature', 'today', 'src', 'main', 'kotlin', 'me', 'fru1t', 'gitgood', 'feature', 'today');
    fs.mkdirSync(todayDir, { recursive: true });
    fs.writeFileSync(
      path.join(root, 'docs', 'CODEBASE_MAP.md'),
      '| View | Title | `NavRoute` | Module | Key `*Screen.kt` |\n| ---: | :--- | :--- | :--- | :--- |\n| 1 | Today Hub | `TodayHub` | `:feature:today` | `TodayHubScreen.kt` |\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(todayDir, 'TodayHubScreen.kt'),
      'fun TodayHubScreen() {\n  Button(Modifier.testTag("today_start_cta")) {}\n}\n',
      'utf8',
    );

    const store = createSessionStore({ repoRoot: root });
    store.addSnapshot({
      id: 'snap_src',
      pngBuffer: VALID_PNG_BYTES,
      parsedLayout: { activeRoute: 'TodayHub', screenSize: { width: 1080, height: 2520 }, nodes: [] },
    });

    const resolved = store.saveComment({
      snapshotId: 'snap_src',
      routeName: 'TodayHub',
      designId: 'today_start_cta',
      testTag: 'today_start_cta',
      text: 'Increase contrast.',
    });
    assert.equal(resolved.comment.module, ':feature:today');
    assert.match(resolved.comment.sourceLocation, /TodayHubScreen\.kt:2$/);
    assert.match(resolved.feedbackJson.items[0].sourceLocation, /TodayHubScreen\.kt:2$/);

    const unresolved = store.saveComment({
      snapshotId: 'snap_src',
      routeName: 'UnknownRoute',
      designId: 'missing_tag',
      testTag: 'missing_tag',
      text: 'Fallback cleanly.',
    });
    assert.equal(unresolved.comment.sourceLocation, null);
    assert.equal(unresolved.feedbackJson.items[1].sourceLocation, '');
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('fitnotes-service applyFitnotesWorkout verifies status receipt, retries transient cat ENOENT, reports dropped exercises, and surfaces STAGE_FAILED / STAGE_UNCONFIRMED', async () => {
  const root = createTempRepo();
  const paths = getPaths(root);
  createSyntheticFitnotesDb(path.join(paths.trainingDataDir, 'receipt.fitnotes'), { includeTrainingLog: true });

  try {
    let catAttempts = 0;
    let receiptMode = 'partial_after_retry';
    let lastReqId = '';

    const mockExec = async (cmd, args) => {
      const joined = args.join(' ');
      if (joined === 'devices -l') {
        return { stdout: 'List of devices attached\nDEV1 device model:Pixel\n', stderr: '' };
      }
      if (args.includes('export-day')) {
        fs.mkdirSync(paths.simDayTDir, { recursive: true });
        fs.writeFileSync(
          path.join(paths.simDayTDir, 'day_workout.json'),
          JSON.stringify({
            exercises: [{ exerciseName: 'Bench Press' }, { exerciseName: 'Machine Fly' }],
            sets: [{ setIndex: 0 }, { setIndex: 1 }, { setIndex: 2 }],
          }),
          'utf8',
        );
        return { stdout: '', stderr: '' };
      }
      if (joined.includes('am') && joined.includes('start')) {
        const reqIdx = args.indexOf('debug_status_request_id');
        lastReqId = reqIdx !== -1 ? args[reqIdx + 1] : '';
        catAttempts = 0;
        return { stdout: 'Status: ok', stderr: '' };
      }
      if (joined.includes('cat') && joined.includes('gg_last_action_status.json')) {
        catAttempts += 1;
        if (receiptMode === 'timeout') {
          throw new Error('cat: No such file or directory');
        }
        if (receiptMode === 'partial_after_retry') {
          if (catAttempts < 2) throw new Error('cat: No such file or directory');
          return {
            stdout: JSON.stringify({
              requestId: lastReqId,
              action: 'stage',
              status: 'ok',
              stagedExerciseCount: 1,
              stagedSetCount: 2,
              droppedExercises: ['Machine Fly'],
              droppedSetCount: 1,
              message: 'Staged 2 sets (1 exercise). Dropped 1 unmatched: Machine Fly',
            }),
            stderr: '',
          };
        }
        if (receiptMode === 'error') {
          return {
            stdout: JSON.stringify({
              requestId: lastReqId,
              action: 'stage',
              status: 'error',
              stagedExerciseCount: 0,
              stagedSetCount: 0,
              droppedExercises: ['Machine Fly'],
              droppedSetCount: 3,
              message: 'No catalog exercises matched. Dropped: Machine Fly',
            }),
            stderr: '',
          };
        }
      }
      return { stdout: '', stderr: '' };
    };

    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({ repoRoot: root, sessionStore: store, execRunner: mockExec, sleepFn: async () => {} });
    const svc = createFitnotesService({
      repoRoot: root,
      sessionStore: store,
      adbService: adb,
      execRunner: mockExec,
      sleepFn: async () => {},
      statusPollAttempts: 3,
      statusPollIntervalMs: 0,
    });

    const partial = await svc.applyFitnotesWorkout({
      backupName: 'receipt.fitnotes',
      date: '2026-10-14',
      mode: 'stage',
      autoSnap: false,
    });
    assert.equal(catAttempts, 2);
    assert.equal(partial.setCount, 2);
    assert.equal(partial.exerciseCount, 1);
    assert.deepEqual(partial.droppedExercises, ['Machine Fly']);
    assert.equal(partial.droppedSetCount, 1);

    receiptMode = 'error';
    await assert.rejects(
      () => svc.applyFitnotesWorkout({ backupName: 'receipt.fitnotes', date: '2026-10-14', mode: 'stage', autoSnap: false }),
      (err) => err.code === 'STAGE_FAILED' && /No catalog exercises matched/.test(err.message),
    );

    receiptMode = 'timeout';
    await assert.rejects(
      () => svc.applyFitnotesWorkout({ backupName: 'receipt.fitnotes', date: '2026-10-14', mode: 'stage', autoSnap: false }),
      (err) => err.code === 'STAGE_UNCONFIRMED',
    );
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('adb-service preserves last known route across AlertDialog/SystemUI dumps, retries transient SystemUI dumps without stale file bleed, and tombstones on deployDebug', async () => {
  const root = createTempRepo();
  const sleepCalls = [];
  const makeDump = (pkg, route, btnText, type = 'APPLICATION') => JSON.stringify([
    {
      package: pkg,
      type,
      layer: 1,
      bounds: '[0,0][1080,2520]',
      content: [
        {
          class: 'android.view.View',
          ...(route ? { 'resource-id': `gg_route:${route}` } : {}),
          bounds: '[0,0][1080,2520]',
          children: [
            { class: 'android.widget.Button', 'resource-id': 'btn_ok', text: btnText, bounds: '[100,200][300,280]' },
          ],
        },
      ],
    },
  ]);

  const sysUiDump = makeDump('com.android.systemui', null, 'StatusBar', 'SYSTEM');
  const builderDump = makeDump('me.fru1t.gitgood', 'ManualTemplateBuilder', 'Save');
  const dialogDump = makeDump('me.fru1t.gitgood', null, 'Confirm');
  let mode = 'builder';
  let transientCount = 0;

  const mockExec = async (cmd, args) => {
    const joined = args.join(' ');
    if (joined === 'devices -l') return { stdout: 'List of devices attached\nDEV1 device model:Pixel\n', stderr: '' };
    if (joined.includes('dumpsys display')) return { stdout: '', stderr: '' };
    if (joined.includes('screencap')) return { stdout: VALID_PNG_BYTES, stderr: '' };
    if (cmd === 'android' && args[0] === 'screen') {
      const outIdx = args.indexOf('--output');
      if (outIdx !== -1) fs.writeFileSync(args[outIdx + 1], VALID_PNG_BYTES);
      return { stdout: '', stderr: '' };
    }
    if (cmd === 'android' && args[0] === 'layout') {
      const outIdx = args.indexOf('--output');
      const outPath = outIdx !== -1 ? args[outIdx + 1] : null;
      if (mode === 'builder') {
        if (outPath) fs.writeFileSync(outPath, builderDump, 'utf8');
        return { stdout: '', stderr: '' };
      }
      if (mode === 'dialog') {
        if (outPath) fs.writeFileSync(outPath, dialogDump, 'utf8');
        return { stdout: '', stderr: '' };
      }
      if (mode === 'transient_sysui') {
        transientCount += 1;
        if (transientCount === 1) {
          if (outPath) fs.writeFileSync(outPath, sysUiDump, 'utf8');
          return { stdout: '', stderr: '' };
        }
        // Return valid dump via stdout ONLY to prove stale outPath from attempt 1 was unlinked
        return { stdout: builderDump, stderr: '' };
      }
      if (mode === 'persistent_sysui') {
        if (outPath) fs.writeFileSync(outPath, sysUiDump, 'utf8');
        return { stdout: '', stderr: '' };
      }
    }
    return { stdout: '', stderr: '' };
  };

  try {
    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({
      repoRoot: root,
      sessionStore: store,
      execRunner: mockExec,
      sleepFn: async (ms) => { sleepCalls.push(ms); },
    });

    // 1. Snap 1 on ManualTemplateBuilder -> Snap 2 on AlertDialog (persisted & stateless)
    const snap1 = await adb.snapScreen();
    assert.equal(snap1.snapshot.activeRoute, 'ManualTemplateBuilder');
    assert.equal(snap1.snapshot.routeFallback, false);

    mode = 'dialog';
    const snapDialogPersisted = await adb.snapScreen();
    assert.equal(snapDialogPersisted.snapshot.activeRoute, 'ManualTemplateBuilder');
    assert.equal(snapDialogPersisted.snapshot.routeFallback, true);

    const snapDialogStateless = await adb.snapScreen({ stateless: true });
    assert.equal(snapDialogStateless.snapshot.activeRoute, 'ManualTemplateBuilder');
    assert.equal(snapDialogStateless.snapshot.routeFallback, true);

    // 2. Transient SystemUI-only dump retries after 150ms and recovers stdout dump without stale file bleed
    mode = 'transient_sysui';
    transientCount = 0;
    const snapRecovered = await adb.snapScreen();
    assert.ok(sleepCalls.includes(150));
    assert.equal(snapRecovered.snapshot.activeRoute, 'ManualTemplateBuilder');
    assert.equal(snapRecovered.snapshot.routeFallback, false);
    assert.equal(snapRecovered.snapshot.layoutWarning, null);

    // 3. Persistent SystemUI-only dump preserves last known route with warning
    mode = 'persistent_sysui';
    const snapSysUi = await adb.snapScreen();
    assert.equal(snapSysUi.snapshot.activeRoute, 'ManualTemplateBuilder');
    assert.equal(snapSysUi.snapshot.routeFallback, true);
    assert.match(snapSysUi.snapshot.layoutWarning, /Transient SystemUI-only layout dump/);

    // 4. deployDebug sets null tombstone so post-deploy UnknownScreen does NOT fall back to pre-deploy ManualTemplateBuilder
    await adb.deployDebug({ autoSnap: false });
    mode = 'dialog';
    const postDeploy = await adb.snapScreen();
    assert.equal(postDeploy.snapshot.activeRoute, 'UnknownScreen');
    assert.equal(postDeploy.snapshot.routeFallback, false);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('fitnotes-service two-phase receipt polling supports running ack, logcat fallback, LAUNCH_FAILED, STAGE_UNCONFIRMED, and ACTION_TIMEOUT', async () => {
  const root = createTempRepo();
  const paths = getPaths(root);
  createSyntheticFitnotesDb(path.join(paths.trainingDataDir, 'two_phase.fitnotes'), { includeTrainingLog: true });

  try {
    let scenario = 'running_then_ok';
    let catCount = 0;
    let lastReqId = '';

    const mockExec = async (cmd, args) => {
      const joined = args.join(' ');
      if (joined === 'devices -l') {
        return { stdout: 'List of devices attached\nDEV1 device model:Pixel\n', stderr: '' };
      }
      if (args.includes('export-day')) {
        fs.mkdirSync(paths.simDayTDir, { recursive: true });
        fs.writeFileSync(
          path.join(paths.simDayTDir, 'day_workout.json'),
          JSON.stringify({
            exercises: [{ exerciseName: 'Bench Press' }],
            sets: [{ setIndex: 0 }, { setIndex: 1 }],
          }),
          'utf8',
        );
        return { stdout: '', stderr: '' };
      }
      if (joined.includes('am') && joined.includes('start')) {
        const reqIdx = args.indexOf('debug_status_request_id');
        lastReqId = reqIdx !== -1 ? args[reqIdx + 1] : '';
        catCount = 0;
        if (scenario === 'launch_failed') {
          return { stdout: 'Error: Activity class {me.fru1t.gitgood/.MainActivity} does not exist.', stderr: '' };
        }
        return { stdout: 'Status: ok', stderr: '' };
      }
      if (joined.includes('cat') && joined.includes('gg_last_action_status.json')) {
        catCount += 1;
        if (scenario === 'running_then_ok') {
          if (catCount <= 26) {
            return {
              stdout: JSON.stringify({ requestId: lastReqId, action: 'stage', status: 'running', message: 'Running...' }),
              stderr: '',
            };
          }
          return {
            stdout: JSON.stringify({
              requestId: lastReqId,
              action: 'stage',
              status: 'ok',
              stagedExerciseCount: 1,
              stagedSetCount: 2,
              droppedExercises: [],
              droppedSetCount: 0,
              message: 'Staged 2 sets',
            }),
            stderr: '',
          };
        }
        if (scenario === 'running_never_finishes') {
          return {
            stdout: JSON.stringify({ requestId: lastReqId, action: 'stage', status: 'running', message: 'Still running...' }),
            stderr: '',
          };
        }
        throw new Error('cat: No such file or directory');
      }
      if (joined.includes('logcat') && joined.includes('GitGoodDebugReceipt:I')) {
        if (scenario === 'logcat_fallback') {
          const payload = JSON.stringify({
            requestId: lastReqId,
            action: 'stage',
            status: 'ok',
            stagedExerciseCount: 1,
            stagedSetCount: 2,
            droppedExercises: ['Cable Fly'],
            droppedSetCount: 1,
            droppedItems: [{ name: 'Cable Fly', category: 'Chest', setCount: 1, workoutCount: 1, dates: ['2026-10-14'], reason: 'unmatched' }],
            message: 'Staged via logcat fallback',
          });
          return {
            stdout: `01-01 00:00:00.100 I/GitGoodDebugReceipt(1234): GG_RECEIPT:${lastReqId}:${payload}\n`,
            stderr: '',
          };
        }
        return { stdout: '', stderr: '' };
      }
      return { stdout: '', stderr: '' };
    };

    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({ repoRoot: root, sessionStore: store, execRunner: mockExec, sleepFn: async () => {} });
    const svc = createFitnotesService({
      repoRoot: root,
      sessionStore: store,
      adbService: adb,
      execRunner: mockExec,
      sleepFn: async () => {},
      statusPollAttempts: 30,
      statusPollIntervalMs: 0,
    });

    // 1. Running ack extends polling past 24-attempt ack window up to 30 attempts
    scenario = 'running_then_ok';
    const extendedRes = await svc.applyFitnotesWorkout({
      backupName: 'two_phase.fitnotes',
      date: '2026-10-14',
      mode: 'stage',
      autoSnap: false,
    });
    assert.equal(extendedRes.ok, true);
    assert.equal(catCount, 27);

    // 2. No ack within 24 attempts fast-fails with STAGE_UNCONFIRMED (before reaching 30)
    scenario = 'no_ack';
    await assert.rejects(
      () => svc.applyFitnotesWorkout({ backupName: 'two_phase.fitnotes', date: '2026-10-14', mode: 'stage', autoSnap: false }),
      (err) => err.code === 'STAGE_UNCONFIRMED',
    );
    assert.equal(catCount, 24);

    // 3. Running ack received, but total attempts expire -> ACTION_TIMEOUT
    scenario = 'running_never_finishes';
    await assert.rejects(
      () => svc.applyFitnotesWorkout({ backupName: 'two_phase.fitnotes', date: '2026-10-14', mode: 'stage', autoSnap: false }),
      (err) => err.code === 'ACTION_TIMEOUT',
    );
    assert.equal(catCount, 30);

    // 4. Logcat GG_RECEIPT fallback succeeds when cat fails
    scenario = 'logcat_fallback';
    const logcatRes = await svc.applyFitnotesWorkout({
      backupName: 'two_phase.fitnotes',
      date: '2026-10-14',
      mode: 'stage',
      autoSnap: false,
    });
    assert.equal(logcatRes.ok, true);
    assert.equal(logcatRes.droppedItems.length, 1);
    assert.equal(logcatRes.droppedItems[0].name, 'Cable Fly');

    // 5. am start Error output fast-fails with LAUNCH_FAILED
    scenario = 'launch_failed';
    await assert.rejects(
      () => svc.applyFitnotesWorkout({ backupName: 'two_phase.fitnotes', date: '2026-10-14', mode: 'stage', autoSnap: false }),
      (err) => err.code === 'LAUNCH_FAILED',
    );
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('fitnotes-service importFitnotesWorkouts and wipeDeviceDb handle receipts, cleanup, and error details', async () => {
  const root = createTempRepo();
  const paths = getPaths(root);
  createSyntheticFitnotesDb(path.join(paths.trainingDataDir, 'batch_import.fitnotes'), { includeTrainingLog: true });

  try {
    const calls = [];
    let importMode = 'ok';
    let lastReqId = '';

    const mockExec = async (cmd, args) => {
      calls.push({ cmd, args: [...args] });
      const joined = args.join(' ');
      if (joined === 'devices -l') {
        return { stdout: 'List of devices attached\nDEV1 device model:Pixel\n', stderr: '' };
      }
      if (joined.includes('am') && joined.includes('start')) {
        const reqIdx = args.indexOf('debug_status_request_id');
        lastReqId = reqIdx !== -1 ? args[reqIdx + 1] : '';
        return { stdout: 'Status: ok', stderr: '' };
      }
      if (joined.includes('cat') && joined.includes('gg_last_action_status.json')) {
        if (importMode === 'wipe') {
          return {
            stdout: JSON.stringify({
              requestId: lastReqId,
              action: 'wipe_db',
              status: 'ok',
              message: 'Wiped Git Good DB and reseeded catalog + starter plans.',
            }),
            stderr: '',
          };
        }
        if (importMode === 'all_unmatched') {
          return {
            stdout: JSON.stringify({
              requestId: lastReqId,
              action: 'import_fitnotes',
              status: 'error',
              windowStartDate: '2026-10-12',
              windowEndDate: '2026-10-14',
              droppedExercises: ['Obscure Lift'],
              droppedSetCount: 4,
              droppedItems: [{ name: 'Obscure Lift', category: 'Legs', setCount: 4, workoutCount: 2, dates: ['2026-10-12', '2026-10-14'], reason: 'unmatched' }],
              message: 'No catalog exercises matched.',
            }),
            stderr: '',
          };
        }
        return {
          stdout: JSON.stringify({
            requestId: lastReqId,
            action: 'import_fitnotes',
            status: 'ok',
            importedWorkoutCount: 2,
            importedSetCount: 4,
            overwrittenDates: ['2026-10-14'],
            windowStartDate: '2026-10-12',
            windowEndDate: '2026-10-14',
            droppedExercises: ['Cable Fly'],
            droppedSetCount: 2,
            droppedItems: [{ name: 'Cable Fly', category: 'Chest', setCount: 2, workoutCount: 1, dates: ['2026-10-12'], reason: 'unmatched' }],
            message: 'Imported 2 workouts (4 sets).',
          }),
          stderr: '',
        };
      }
      return { stdout: '', stderr: '' };
    };

    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({ repoRoot: root, sessionStore: store, execRunner: mockExec, sleepFn: async () => {} });
    const svc = createFitnotesService({
      repoRoot: root,
      sessionStore: store,
      adbService: adb,
      execRunner: mockExec,
      sleepFn: async () => {},
      statusPollAttempts: 5,
      statusPollIntervalMs: 0,
    });

    const imported = await svc.importFitnotesWorkouts({
      backupName: 'batch_import.fitnotes',
      workoutCount: 14,
      overwriteDates: true,
      autoSnap: false,
    });
    assert.equal(imported.ok, true);
    assert.equal(imported.requestedWorkoutCount, 14);
    assert.equal(imported.importedWorkoutCount, 2);
    assert.equal(imported.importedSetCount, 4);
    assert.deepEqual(imported.overwrittenDates, ['2026-10-14']);
    assert.equal(imported.windowStartDate, '2026-10-12');
    assert.equal(imported.windowEndDate, '2026-10-14');
    assert.equal(imported.droppedItems.length, 1);
    assert.equal(imported.droppedItems[0].name, 'Cable Fly');
    assert.ok(calls.some((c) => c.args.includes('push') && c.args.some((a) => a.endsWith('gg_fitnotes_import.fitnotes'))));
    assert.ok(calls.some((c) => c.args.includes('debug_fitnotes_workout_count') && c.args.includes('14')));
    assert.ok(calls.some((c) => c.args.includes('debug_fitnotes_overwrite_dates') && c.args.includes('true')));
    assert.ok(calls.some((c) => c.args.includes('rm') && c.args.includes('-f') && c.args.some((a) => a.endsWith('gg_fitnotes_import.fitnotes'))));

    // 100% unmatched error attaches err.details.droppedItems and still cleans up device file
    calls.length = 0;
    importMode = 'all_unmatched';
    await assert.rejects(
      () => svc.importFitnotesWorkouts({ backupName: 'batch_import.fitnotes', workoutCount: 2, autoSnap: false }),
      (err) =>
        err.code === 'IMPORT_FAILED' &&
        err.details?.requestedWorkoutCount === 2 &&
        err.details?.droppedItems?.[0]?.name === 'Obscure Lift',
    );
    assert.ok(calls.some((c) => c.args.includes('rm') && c.args.includes('-f') && c.args.some((a) => a.endsWith('gg_fitnotes_import.fitnotes'))));

    // wipeDeviceDb preserves pinnedClockDate if set, or clears when unpinned
    await svc.setAppClock({ clockDate: '2026-10-20', autoSnap: false });
    importMode = 'wipe';
    const wipedWithClock = await svc.wipeDeviceDb({ route: 'TodayHub', autoSnap: false });
    assert.equal(wipedWithClock.ok, true);
    assert.equal(store.readSession().lastTimeMachine.pinnedClockDate, '2026-10-20');
    assert.ok(calls.some((c) => c.args.includes('debug_wipe_db') && c.args.includes('true')));

    await svc.setAppClock({ clear: true, autoSnap: false });
    const wipedNoClock = await svc.wipeDeviceDb({ route: 'TodayHub', autoSnap: false });
    assert.equal(wipedNoClock.ok, true);
    assert.equal(store.readSession().lastTimeMachine, null);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('fitnotes-service stages via run-as internal files/sim across all 5 sibling methods and cleans up /data/local/tmp on failure', async () => {
  const root = createTempRepo();
  const paths = getPaths(root);
  createSyntheticFitnotesDb(path.join(paths.trainingDataDir, 'runas.fitnotes'), { includeTrainingLog: true });

  try {
    const calls = [];
    let lastReqId = '';
    let failPipe = false;

    const mockExec = async (cmd, args) => {
      calls.push({ cmd, args: [...args] });
      const joined = args.join(' ');
      if (joined === 'devices -l') {
        return { stdout: 'List of devices attached\nDEV1 device model:Pixel\n', stderr: '' };
      }
      if (joined.includes('run-as me.fru1t.gitgood pwd')) {
        return { stdout: '/data/user/0/me.fru1t.gitgood\r\n', stderr: '' };
      }
      if (args.includes('export-snapshot')) {
        fs.mkdirSync(paths.simDayTDir, { recursive: true });
        fs.writeFileSync(path.join(paths.simDayTDir, 'snapshot.json'), JSON.stringify({ commits: [] }), 'utf8');
        fs.writeFileSync(path.join(paths.simDayTDir, 'day_workout.json'), JSON.stringify({ exercises: [], sets: [] }), 'utf8');
        return { stdout: '', stderr: '' };
      }
      if (args.includes('export-day')) {
        fs.mkdirSync(paths.simDayTDir, { recursive: true });
        fs.writeFileSync(
          path.join(paths.simDayTDir, 'day_workout.json'),
          JSON.stringify({ exercises: [{ exerciseName: 'Bench Press' }], sets: [{ setIndex: 0 }] }),
          'utf8',
        );
        return { stdout: '', stderr: '' };
      }
      if (joined.includes('test -s files/sim/') && failPipe) {
        throw new Error('run-as pipe failed');
      }
      if (joined.includes('am') && joined.includes('start')) {
        const reqIdx = args.indexOf('debug_status_request_id');
        lastReqId = reqIdx !== -1 ? args[reqIdx + 1] : '';
        return { stdout: 'Status: ok', stderr: '' };
      }
      if (joined.includes('run-as me.fru1t.gitgood cat files/sim/gg_last_action_status.json')) {
        return {
          stdout: JSON.stringify({
            requestId: lastReqId,
            status: 'ok',
            importedWorkoutCount: 1,
            importedSetCount: 2,
            stagedExerciseCount: 1,
            stagedSetCount: 1,
            droppedExercises: [],
            droppedSetCount: 0,
            message: 'ok',
          }),
          stderr: '',
        };
      }
      return { stdout: '', stderr: '' };
    };

    const store = createSessionStore({ repoRoot: root });
    const adb = createAdbService({ repoRoot: root, sessionStore: store, execRunner: mockExec, sleepFn: async () => {} });
    const svc = createFitnotesService({
      repoRoot: root,
      sessionStore: store,
      adbService: adb,
      execRunner: mockExec,
      sleepFn: async () => {},
      statusPollAttempts: 3,
      statusPollIntervalMs: 0,
    });

    // 1. importFitnotesWorkouts
    const imported = await svc.importFitnotesWorkouts({
      backupName: 'runas.fitnotes',
      workoutCount: 1,
      autoSnap: false,
    });
    assert.equal(imported.ok, true);
    assert.ok(calls.some((c) => c.args.includes('push') && c.args.some((a) => a.startsWith('/data/local/tmp/gg_stage_'))));
    assert.ok(calls.some((c) => c.args.some((a) => a.includes('run-as me.fru1t.gitgood sh -c') && a.includes('files/sim/gg_fitnotes_import.fitnotes') && a.includes('test -s files/sim/gg_fitnotes_import.fitnotes'))));
    assert.ok(calls.some((c) => c.args.includes('rm') && c.args.some((a) => a.startsWith('/data/local/tmp/gg_stage_'))));
    assert.ok(calls.some((c) => c.args.includes('/data/user/0/me.fru1t.gitgood/files/sim/gg_fitnotes_import.fitnotes')));
    assert.ok(calls.some((c) => c.args.includes('/data/user/0/me.fru1t.gitgood/files/sim/gg_last_action_status.json')));
    assert.ok(calls.some((c) => c.args.includes('run-as') && c.args.includes('files/sim/gg_fitnotes_import.fitnotes')));

    // 2. applyFitnotesWorkout
    calls.length = 0;
    const staged = await svc.applyFitnotesWorkout({ backupName: 'runas.fitnotes', date: '2026-10-14', mode: 'stage', autoSnap: false });
    assert.equal(staged.ok, true);
    assert.ok(calls.some((c) => c.args.includes('/data/user/0/me.fru1t.gitgood/files/sim/gg_day_workout.json')));
    assert.ok(calls.some((c) => c.args.includes('/data/user/0/me.fru1t.gitgood/files/sim/gg_last_action_status.json')));

    // 3. loadFitnotesDay
    calls.length = 0;
    const dayLoaded = await svc.loadFitnotesDay({ backupName: 'runas.fitnotes', date: '2026-10-14', autoSnap: false });
    assert.equal(dayLoaded.ok, true);
    assert.ok(calls.some((c) => c.args.includes('/data/user/0/me.fru1t.gitgood/files/sim/gg_snapshot.json')));
    assert.ok(calls.some((c) => c.args.includes('/data/user/0/me.fru1t.gitgood/files/sim/gg_day_workout.json')));

    // 4. wipeDeviceDb
    calls.length = 0;
    const wiped = await svc.wipeDeviceDb({ autoSnap: false });
    assert.equal(wiped.ok, true);
    assert.ok(calls.some((c) => c.args.includes('/data/user/0/me.fru1t.gitgood/files/sim/gg_last_action_status.json')));

    // 5. clearDeviceSimData cleans both internal and legacy sdcard
    calls.length = 0;
    await svc.clearDeviceSimData({ resetApp: false, clearLocalExport: false });
    assert.ok(calls.some((c) => c.args.includes('run-as') && c.args.includes('rm') && c.args.includes('files/sim')));
    assert.ok(calls.some((c) => c.args.includes('rm') && c.args.includes('/sdcard/Android/data/me.fru1t.gitgood/files/sim')));

    // 6. Failed pipe still cleans up /data/local/tmp/gg_stage_* and files/sim/gg_fitnotes_import.fitnotes
    calls.length = 0;
    failPipe = true;
    await assert.rejects(
      () => svc.importFitnotesWorkouts({ backupName: 'runas.fitnotes', workoutCount: 1, autoSnap: false }),
      /run-as pipe failed/,
    );
    assert.ok(calls.some((c) => c.args.includes('rm') && c.args.some((a) => a.startsWith('/data/local/tmp/gg_stage_'))));
    assert.ok(calls.some((c) => c.args.includes('run-as') && c.args.includes('files/sim/gg_fitnotes_import.fitnotes')));
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});
