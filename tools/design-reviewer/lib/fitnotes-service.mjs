/**
 * PII-safe FitNotes backup date lister and on-device Time-Machine / scenario service.
 */

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { DatabaseSync } from 'node:sqlite';
import { createCodedError, FITNOTES_FILENAME_RE, getPaths, resolveJailedFitnotesPath } from './paths.mjs';
import { assertValidRoute, assertValidScenario } from './route-catalog.mjs';
import { createSessionStore } from './session-store.mjs';
import { createAdbService } from './adb-service.mjs';

const execFileAsync = promisify(execFile);
const SQLITE_MAGIC = Buffer.from('SQLite format 3\0', 'ascii');
const ISO_DATE_RE = /^\d{4}-\d{2}-\d{2}$/;
const APP_PACKAGE = 'me.fru1t.gitgood';
const DEVICE_TMP_DIR = '/data/local/tmp';
const DEVICE_SIM_DIR = `/sdcard/Android/data/${APP_PACKAGE}/files/sim`;
const DEVICE_STATUS_PATH = `${DEVICE_SIM_DIR}/gg_last_action_status.json`;
const MAIN_ACTIVITY = `${APP_PACKAGE}/.MainActivity`;
const SAFE_SIM_FILENAME_RE = /^[a-zA-Z0-9._-]+$/;
const DEFAULT_SLEEP = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function assertIsoDate(value, label = 'date') {
  if (typeof value !== 'string' || !ISO_DATE_RE.test(value)) {
    throw createCodedError(`Invalid ${label} '${value}': expected YYYY-MM-DD`, 'INVALID_DATE');
  }
  const [y, m, d] = value.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  if (dt.getUTCFullYear() !== y || dt.getUTCMonth() + 1 !== m || dt.getUTCDate() !== d) {
    throw createCodedError(`Invalid calendar ${label}: '${value}'`, 'INVALID_DATE');
  }
  return value;
}

function assertSqliteHeader(filePath) {
  const fd = fs.openSync(filePath, 'r');
  try {
    const header = Buffer.alloc(16);
    const bytesRead = fs.readSync(fd, header, 0, 16, 0);
    if (bytesRead < 16 || !header.equals(SQLITE_MAGIC)) {
      throw createCodedError('Selected file is not a valid SQLite 3 .fitnotes backup', 'INVALID_SQLITE');
    }
  } finally {
    fs.closeSync(fd);
  }
}

export function createFitnotesService({
  repoRoot,
  sessionStore,
  adbService,
  execRunner,
  sleepFn,
  statusPollAttempts = 240,
  statusPollIntervalMs = 250,
} = {}) {
  const paths = getPaths(repoRoot);
  const store = sessionStore || createSessionStore({ repoRoot: paths.repoRoot });
  const sleep = sleepFn || DEFAULT_SLEEP;
  const runExec = execRunner || (async (cmd, args, opts = {}) => execFileAsync(cmd, args, { windowsHide: true, ...opts }));
  const adb = adbService || createAdbService({ repoRoot: paths.repoRoot, sessionStore: store, execRunner: runExec, sleepFn: sleep });
  const runAdb = adb.runAdb || ((args, opts) => runExec('adb', args, opts));
  let timeMachineInProgress = false;

  async function resolveSimStorage(serial) {
    try {
      const res = await runAdb(['-s', serial, 'shell', 'run-as', APP_PACKAGE, 'pwd'], { timeout: 5000 });
      const lines = String(res?.stdout || '')
        .split(/\r?\n/)
        .map((line) => line.trim())
        .filter(Boolean);
      const appDataDir = lines.find(
        (line) => /^\/data\/[a-zA-Z0-9._/-]+$/.test(line) && line.includes(APP_PACKAGE),
      );
      if (appDataDir) {
        const simDir = `${appDataDir}/files/sim`;
        return {
          mode: 'run-as',
          appDataDir,
          simDir,
          relSimDir: 'files/sim',
          statusPath: `${simDir}/gg_last_action_status.json`,
          relStatusPath: 'files/sim/gg_last_action_status.json',
        };
      }
    } catch {
      // Fall back to external /sdcard/Android/data/ storage when run-as is unsupported
    }
    return {
      mode: 'sdcard',
      appDataDir: null,
      simDir: DEVICE_SIM_DIR,
      relSimDir: null,
      statusPath: DEVICE_STATUS_PATH,
      relStatusPath: null,
    };
  }

  async function prepareSimDir(serial, storage) {
    if (storage.mode === 'run-as') {
      await runAdb(['-s', serial, 'shell', 'run-as', APP_PACKAGE, 'mkdir', '-p', storage.relSimDir], { timeout: 10000 });
      return;
    }
    await runAdb(['-s', serial, 'shell', 'mkdir', '-p', storage.simDir], { timeout: 10000 });
  }

  async function removeSimFile(serial, storage, fileName) {
    if (!SAFE_SIM_FILENAME_RE.test(String(fileName || ''))) {
      throw createCodedError(`Invalid sim file name '${fileName}'`, 'INVALID_ARGUMENT');
    }
    if (storage.mode === 'run-as') {
      await runAdb(['-s', serial, 'shell', 'run-as', APP_PACKAGE, 'rm', '-f', `${storage.relSimDir}/${fileName}`], { timeout: 5000 });
      return;
    }
    await runAdb(['-s', serial, 'shell', 'rm', '-f', `${storage.simDir}/${fileName}`], { timeout: 5000 });
  }

  async function pushSimFile(serial, storage, localPath, fileName, { timeout = 30000 } = {}) {
    if (!SAFE_SIM_FILENAME_RE.test(String(fileName || ''))) {
      throw createCodedError(`Invalid sim file name '${fileName}'`, 'INVALID_ARGUMENT');
    }
    const destPath = `${storage.simDir}/${fileName}`;
    if (storage.mode !== 'run-as') {
      await runAdb(['-s', serial, 'push', localPath, destPath], { timeout });
      return destPath;
    }
    const tmpPath = `${DEVICE_TMP_DIR}/gg_stage_${Date.now()}_${crypto.randomBytes(3).toString('hex')}.tmp`;
    try {
      await runAdb(['-s', serial, 'push', localPath, tmpPath], { timeout });
      await runAdb([
        '-s', serial, 'shell',
        `cat ${tmpPath} | run-as ${APP_PACKAGE} sh -c 'mkdir -p files/sim && cat > files/sim/${fileName} && test -s files/sim/${fileName}'`,
      ], { timeout });
    } finally {
      await runAdb(['-s', serial, 'shell', 'rm', '-f', tmpPath], { timeout: 5000 }).catch(() => {});
    }
    return destPath;
  }

  async function readStatusReceiptRaw(serial, storage) {
    if (storage?.mode === 'run-as') {
      return runAdb(['-s', serial, 'shell', 'run-as', APP_PACKAGE, 'cat', storage.relStatusPath], { timeout: 5000 });
    }
    return runAdb(['-s', serial, 'shell', 'cat', DEVICE_STATUS_PATH], { timeout: 5000 });
  }

  function normalizeDroppedItems(receipt) {
    if (!Array.isArray(receipt?.droppedItems)) return [];
    return receipt.droppedItems
      .filter((item) => item && typeof item === 'object' && String(item.name || '').trim())
      .map((item) => ({
        name: String(item.name).trim(),
        category: item.category != null && String(item.category).trim() ? String(item.category).trim() : null,
        setCount: Number(item.setCount || 0),
        workoutCount: Number(item.workoutCount || 0),
        dates: Array.isArray(item.dates) ? item.dates.map(String) : [],
        reason: typeof item.reason === 'string' && item.reason.trim() ? item.reason.trim() : 'unmatched',
      }));
  }

  function parseReceiptFromLogcat(logRaw, requestId) {
    const prefix = `GG_RECEIPT:${requestId}:`;
    const lines = String(logRaw || '').split(/\r?\n/);
    for (let i = lines.length - 1; i >= 0; i -= 1) {
      const idx = lines[i].indexOf(prefix);
      if (idx === -1) continue;
      const jsonStr = lines[i].slice(idx + prefix.length).trim();
      if (!jsonStr) continue;
      const candidate = JSON.parse(jsonStr);
      if (candidate?.requestId === requestId) return candidate;
    }
    return null;
  }

  async function waitForActionReceipt({
    serial,
    storage = null,
    requestId,
    actionLabel,
    errorCode = 'STAGE_FAILED',
    ackAttempts = 24,
    totalAttempts = statusPollAttempts,
    amRes = null,
    extraErrorDetails = null,
  }) {
    const amText = `${amRes?.stdout || ''}\n${amRes?.stderr || ''}`.trim();
    if (/^(Error|Exception|SecurityException|Permission Denial):/mi.test(amText)) {
      throw createCodedError(`am start failed for ${actionLabel}: ${amText}`, 'LAUNCH_FAILED');
    }

    const effectiveTotal = Math.max(1, Number(totalAttempts) || 240);
    const effectiveAckAttempts = Math.max(1, Math.min(ackAttempts, effectiveTotal));
    let acknowledged = false;
    let receipt = null;

    for (let attempt = 0; attempt < effectiveTotal; attempt += 1) {
      let parsed = null;
      try {
        const res = await readStatusReceiptRaw(serial, storage);
        const raw = String(res?.stdout || '').trim();
        if (raw) {
          const candidate = JSON.parse(raw);
          if (candidate?.requestId === requestId) parsed = candidate;
        }
      } catch {
        // Receipt may not exist yet or adb cat returned ENOENT; retry or fallback to logcat
      }

      const isLastAckAttempt = !acknowledged && attempt + 1 === effectiveAckAttempts;
      const isLastTotalAttempt = attempt + 1 === effectiveTotal;
      if ((!parsed || (isLastTotalAttempt && parsed.status === 'running')) && (attempt % 4 === 3 || isLastAckAttempt || isLastTotalAttempt)) {
        try {
          const logRes = await runAdb(['-s', serial, 'shell', 'logcat', '-d', '-s', 'GitGoodDebugReceipt:I'], { timeout: 5000 });
          const fromLog = parseReceiptFromLogcat(logRes?.stdout, requestId);
          if (fromLog) parsed = fromLog;
        } catch {
          // Best-effort logcat fallback
        }
      }

      if (parsed) {
        if (parsed.status === 'running') {
          acknowledged = true;
        } else {
          receipt = parsed;
          break;
        }
      }

      if (!acknowledged && attempt + 1 >= effectiveAckAttempts) {
        const ackSec = Math.max(1, Math.round((effectiveAckAttempts * statusPollIntervalMs) / 1000));
        throw createCodedError(
          `App did not acknowledge ${actionLabel} within ${ackSec}s — click Rebuild & Install to update the debug APK and retry.`,
          'STAGE_UNCONFIRMED',
        );
      }

      if (attempt + 1 < effectiveTotal) {
        await sleep(statusPollIntervalMs);
      }
    }

    if (!receipt) {
      const totalSec = Math.max(1, Math.round((effectiveTotal * statusPollIntervalMs) / 1000));
      if (acknowledged) {
        throw createCodedError(
          `${actionLabel} started on device but did not finish within ${totalSec}s — check device or logcat.`,
          'ACTION_TIMEOUT',
        );
      }
      throw createCodedError(
        `App did not acknowledge ${actionLabel} — click Rebuild & Install to update the debug APK and retry.`,
        'STAGE_UNCONFIRMED',
      );
    }

    if (receipt.status === 'error') {
      const droppedExercises = Array.isArray(receipt.droppedExercises) ? receipt.droppedExercises.map(String) : [];
      const droppedSetCount = Number(receipt.droppedSetCount || 0);
      const droppedItems = normalizeDroppedItems(receipt);
      const err = createCodedError(receipt.message || `On-device ${actionLabel} failed.`, errorCode);
      if (droppedItems.length > 0 || droppedExercises.length > 0) {
        err.details = {
          droppedExercises,
          droppedSetCount,
          droppedItems,
          windowStartDate: receipt.windowStartDate ?? null,
          windowEndDate: receipt.windowEndDate ?? null,
          ...(extraErrorDetails || {}),
        };
      }
      throw err;
    }

    return receipt;
  }

  function listFitnotesBackups() {
    if (!fs.existsSync(paths.trainingDataDir)) return { backups: [] };
    const backups = [];
    for (const entry of fs.readdirSync(paths.trainingDataDir, { withFileTypes: true })) {
      if (!entry.isFile() || !FITNOTES_FILENAME_RE.test(entry.name) || entry.name.includes('..')) continue;
      const stat = fs.statSync(path.join(paths.trainingDataDir, entry.name));
      backups.push({ fileName: entry.name, sizeBytes: stat.size, modifiedAt: stat.mtime.toISOString() });
    }
    backups.sort((a, b) => b.modifiedAt.localeCompare(a.modifiedAt));
    return { backups };
  }

  function listFitnotesDates({ backupName } = {}) {
    const dbPath = resolveJailedFitnotesPath(backupName, paths.trainingDataDir);
    assertSqliteHeader(dbPath);
    const db = new DatabaseSync(dbPath, { readOnly: true });
    try {
      const hasLog = db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='training_log'").get();
      if (!hasLog) throw createCodedError('Missing required FitNotes table: training_log', 'INVALID_SCHEMA');

      // Query strictly aggregate date + counts — NEVER exercise names, weights, reps, or comments.
      const rows = db.prepare(
        `SELECT substr(trim(date), 1, 10) AS date, COUNT(*) AS setCount, COUNT(DISTINCT exercise_id) AS exerciseCount
         FROM training_log
         WHERE date IS NOT NULL AND length(trim(date)) >= 10
         GROUP BY substr(trim(date), 1, 10)
         ORDER BY date DESC`,
      ).all();

      const dates = rows
        .filter((r) => typeof r.date === 'string' && ISO_DATE_RE.test(r.date))
        .map((r) => ({ date: r.date, setCount: Number(r.setCount || 0), exerciseCount: Number(r.exerciseCount || 0) }));
      return {
        backupName,
        totalDays: dates.length,
        minDate: dates.length > 0 ? dates[dates.length - 1].date : null,
        maxDate: dates.length > 0 ? dates[0].date : null,
        dates,
      };
    } finally {
      db.close();
    }
  }

  async function loadFitnotesDay({ backupName, date, device, route = 'TodayHub', autoSnap = true } = {}) {
    if (timeMachineInProgress) throw createCodedError('A Time-Machine load is already running.', 'BUSY');
    timeMachineInProgress = true;
    try {
      const dbPath = resolveJailedFitnotesPath(backupName, paths.trainingDataDir);
      assertIsoDate(date, 'date');
      assertValidRoute(route);
      const serial = await adb.resolveTargetSerial(device);

      fs.mkdirSync(paths.simDayTDir, { recursive: true });
      const simCmd = process.execPath;
      const simArgs = [
        path.join(paths.repoRoot, 'tools', 'scripts', 'sim.mjs'),
        'export-snapshot', '--db', dbPath, '--date', date, '--out', paths.simDayTDir,
      ];
      await runExec(simCmd, simArgs, { cwd: paths.repoRoot, timeout: 5 * 60 * 1000, maxBuffer: 10 * 1024 * 1024 });

      const snapshotJsonPath = path.join(paths.simDayTDir, 'snapshot.json');
      const dayWorkoutJsonPath = path.join(paths.simDayTDir, 'day_workout.json');
      if (!fs.existsSync(snapshotJsonPath) || !fs.statSync(snapshotJsonPath).size || !fs.existsSync(dayWorkoutJsonPath) || !fs.statSync(dayWorkoutJsonPath).size) {
        throw createCodedError('sim export-snapshot did not produce snapshot.json and day_workout.json', 'EXPORT_FAILED');
      }

      // Extract strictly aggregate counts — never echo exercise names or workout notes.
      const snapshotData = JSON.parse(fs.readFileSync(snapshotJsonPath, 'utf8'));
      const dayWorkoutData = JSON.parse(fs.readFileSync(dayWorkoutJsonPath, 'utf8'));
      const exportSummary = {
        commitCount: Array.isArray(snapshotData.commits) ? snapshotData.commits.length : 0,
        daySetCount: Array.isArray(dayWorkoutData.sets) ? dayWorkoutData.sets.length : 0,
        dayExerciseCount: Array.isArray(dayWorkoutData.exercises) ? dayWorkoutData.exercises.length : 0,
      };

      const storage = await resolveSimStorage(serial);
      await prepareSimDir(serial, storage);
      const deviceSnapshotPath = await pushSimFile(serial, storage, snapshotJsonPath, 'gg_snapshot.json', { timeout: 30000 });
      const deviceQueuePath = await pushSimFile(serial, storage, dayWorkoutJsonPath, 'gg_day_workout.json', { timeout: 15000 });
      await runAdb([
        '-s', serial, 'shell', 'am', 'start', '-S', '-W', '-n', MAIN_ACTIVITY,
        '--es', 'debug_clock_date', date,
        '--es', 'debug_snapshot_path', deviceSnapshotPath,
        '--es', 'debug_workout_queue_path', deviceQueuePath,
        '--es', 'debug_route', route,
      ], { timeout: 20000 });

      const stateContext = { mode: 'fitnotes_time_machine', backupName, pinnedClockDate: date, route, uiStateHint: `Time-Machine Day-T (${date})` };
      store.setLastTimeMachine(stateContext);
      if (autoSnap !== false) {
        await sleep(1800);
        const snapRes = await adb.snapScreen({ device: serial, stateContext });
        return { ok: true, backupName, date, route, serial, exportSummary, snapshot: snapRes.snapshot, imageDataUrl: snapRes.imageDataUrl };
      }
      return { ok: true, backupName, date, route, serial, exportSummary };
    } finally {
      timeMachineInProgress = false;
    }
  }

  async function setAppClock({ device, clockDate, clear = false, route, autoSnap = false } = {}) {
    const isClear = Boolean(clear);
    if (!isClear) assertIsoDate(clockDate, 'clockDate');
    const hasRoute = typeof route === 'string' && route.trim().length > 0;
    if (hasRoute) assertValidRoute(route);

    const serial = await adb.resolveTargetSerial(device);
    const amArgs = ['-s', serial, 'shell', 'am', 'start', '-S', '-W', '-n', MAIN_ACTIVITY];
    if (isClear) {
      amArgs.push('--es', 'debug_clock_clear', 'true');
    } else {
      amArgs.push('--es', 'debug_clock_date', clockDate);
    }
    if (hasRoute) amArgs.push('--es', 'debug_route', route);
    await runAdb(amArgs, { timeout: 20000 });

    const prev = store.readSession().lastTimeMachine;
    const nextState = isClear
      ? null
      : {
          ...(prev && typeof prev === 'object' ? prev : {}),
          mode: 'app_clock',
          pinnedClockDate: clockDate,
          ...(hasRoute ? { route } : {}),
          uiStateHint: `Clock pinned: ${clockDate}`,
        };
    store.setLastTimeMachine(nextState);

    const baseResult = {
      ok: true,
      serial,
      cleared: isClear,
      clockDate: isClear ? null : clockDate,
      route: hasRoute ? route : null,
    };
    if (autoSnap === true) {
      await sleep(1400);
      const snapRes = await adb.snapScreen({ device: serial, stateContext: nextState });
      return { ...baseResult, snapshot: snapRes.snapshot, imageDataUrl: snapRes.imageDataUrl };
    }
    return baseResult;
  }

  async function applyFitnotesWorkout({ backupName, date, mode = 'stage', device, route, autoSnap = false } = {}) {
    if (mode !== 'stage' && mode !== 'finish') {
      throw createCodedError(`Invalid mode '${mode}': expected 'stage' or 'finish'`, 'INVALID_ARGUMENT');
    }
    if (timeMachineInProgress) throw createCodedError('A Time-Machine load is already running.', 'BUSY');
    timeMachineInProgress = true;
    try {
      const dbPath = resolveJailedFitnotesPath(backupName, paths.trainingDataDir);
      assertIsoDate(date, 'date');
      const targetRoute = (typeof route === 'string' && route.trim().length > 0)
        ? route.trim()
        : (mode === 'finish' ? 'TodayHub' : 'ActiveWorkout');
      assertValidRoute(targetRoute);
      const serial = await adb.resolveTargetSerial(device);

      fs.mkdirSync(paths.simDayTDir, { recursive: true });
      const simCmd = process.execPath;
      const simArgs = [
        path.join(paths.repoRoot, 'tools', 'scripts', 'sim.mjs'),
        'export-day', '--db', dbPath, '--date', date, '--out', paths.simDayTDir,
      ];
      await runExec(simCmd, simArgs, { cwd: paths.repoRoot, timeout: 5 * 60 * 1000, maxBuffer: 10 * 1024 * 1024 });

      const dayWorkoutJsonPath = path.join(paths.simDayTDir, 'day_workout.json');
      if (!fs.existsSync(dayWorkoutJsonPath) || !fs.statSync(dayWorkoutJsonPath).size) {
        throw createCodedError('sim export-day did not produce day_workout.json', 'EXPORT_FAILED');
      }
      const dayWorkoutData = JSON.parse(fs.readFileSync(dayWorkoutJsonPath, 'utf8'));
      const setCount = Array.isArray(dayWorkoutData.sets) ? dayWorkoutData.sets.length : 0;
      const exerciseCount = Array.isArray(dayWorkoutData.exercises) ? dayWorkoutData.exercises.length : 0;
      if (setCount === 0) {
        throw createCodedError(`No workout sets found on ${date}`, 'NO_WORKOUT_ON_DATE');
      }

      const storage = await resolveSimStorage(serial);
      const workoutAction = mode === 'finish' ? 'finish_finalized' : 'stage';
      const requestId = `req_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
      await prepareSimDir(serial, storage);
      try {
        await removeSimFile(serial, storage, 'gg_last_action_status.json');
      } catch {
        // Best-effort cleanup of prior status receipt
      }
      const deviceQueuePath = await pushSimFile(serial, storage, dayWorkoutJsonPath, 'gg_day_workout.json', { timeout: 15000 });
      const amRes = await runAdb([
        '-s', serial, 'shell', 'am', 'start', '-W',
        '--activity-single-top', '--activity-clear-top',
        '-n', MAIN_ACTIVITY,
        '--es', 'debug_workout_queue_path', deviceQueuePath,
        '--es', 'debug_workout_action', workoutAction,
        '--es', 'debug_route', targetRoute,
        '--es', 'debug_status_out_path', storage.statusPath,
        '--es', 'debug_status_request_id', requestId,
      ], { timeout: 20000 });

      const receipt = await waitForActionReceipt({
        serial,
        storage,
        requestId,
        actionLabel: mode === 'finish' ? 'workout simulation' : 'workout staging',
        errorCode: 'STAGE_FAILED',
        amRes,
      });

      const droppedExercises = Array.isArray(receipt.droppedExercises) ? receipt.droppedExercises.map(String) : [];
      const droppedSetCount = Number(receipt.droppedSetCount || 0);
      const droppedItems = normalizeDroppedItems(receipt);
      const stagedSetCount = Number.isFinite(receipt.stagedSetCount) ? Number(receipt.stagedSetCount) : setCount;
      const stagedExerciseCount = Number.isFinite(receipt.stagedExerciseCount) ? Number(receipt.stagedExerciseCount) : exerciseCount;

      const prev = store.readSession().lastTimeMachine;
      const appliedClockDate = prev?.pinnedClockDate || null;
      const stateContext = {
        ...(prev && typeof prev === 'object' ? prev : {}),
        mode: mode === 'finish' ? 'fitnotes_finish_today' : 'fitnotes_stage_today',
        backupName,
        route: targetRoute,
        uiStateHint: `${mode === 'finish' ? 'Simulated' : 'Staged'} FitNotes (${date})`,
      };
      store.setLastTimeMachine(stateContext);

      const baseResult = {
        ok: true,
        mode,
        sourceDate: date,
        appliedClockDate,
        setCount: stagedSetCount,
        exerciseCount: stagedExerciseCount,
        droppedExercises,
        droppedSetCount,
        droppedItems,
        message: typeof receipt.message === 'string' ? receipt.message : '',
        route: targetRoute,
        serial,
      };
      if (autoSnap === true) {
        await sleep(1600);
        const snapRes = await adb.snapScreen({ device: serial, stateContext });
        return { ...baseResult, snapshot: snapRes.snapshot, imageDataUrl: snapRes.imageDataUrl };
      }
      return baseResult;
    } finally {
      timeMachineInProgress = false;
    }
  }

  async function importFitnotesWorkouts({
    backupName,
    workoutCount,
    overwriteDates = true,
    device,
    route = 'TodayHub',
    autoSnap = false,
  } = {}) {
    if (timeMachineInProgress) throw createCodedError('A Time-Machine load is already running.', 'BUSY');
    timeMachineInProgress = true;
    try {
      const dbPath = resolveJailedFitnotesPath(backupName, paths.trainingDataDir);
      assertSqliteHeader(dbPath);
      const parsedCount = Number(workoutCount);
      if (!Number.isInteger(parsedCount) || parsedCount < 1 || parsedCount > 365) {
        throw createCodedError(`Invalid workoutCount '${workoutCount}': expected integer 1..365`, 'INVALID_ARGUMENT');
      }
      const targetRoute = typeof route === 'string' && route.trim() ? route.trim() : 'TodayHub';
      assertValidRoute(targetRoute);
      const overwrite = overwriteDates !== undefined ? Boolean(overwriteDates) : true;
      const serial = await adb.resolveTargetSerial(device);

      const storage = await resolveSimStorage(serial);
      const requestId = `req_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
      let receipt;
      try {
        await prepareSimDir(serial, storage);
        try {
          await removeSimFile(serial, storage, 'gg_last_action_status.json');
        } catch {
          // Best-effort cleanup of prior status receipt
        }
        const deviceImportPath = await pushSimFile(serial, storage, dbPath, 'gg_fitnotes_import.fitnotes', { timeout: 30000 });
        const amRes = await runAdb([
          '-s', serial, 'shell', 'am', 'start', '-W',
          '--activity-single-top', '--activity-clear-top',
          '-n', MAIN_ACTIVITY,
          '--es', 'debug_fitnotes_import_path', deviceImportPath,
          '--es', 'debug_fitnotes_workout_count', String(parsedCount),
          '--es', 'debug_fitnotes_overwrite_dates', overwrite ? 'true' : 'false',
          '--es', 'debug_route', targetRoute,
          '--es', 'debug_status_out_path', storage.statusPath,
          '--es', 'debug_status_request_id', requestId,
        ], { timeout: 20000 });

        receipt = await waitForActionReceipt({
          serial,
          storage,
          requestId,
          actionLabel: 'FitNotes import',
          errorCode: 'IMPORT_FAILED',
          amRes,
          extraErrorDetails: { requestedWorkoutCount: parsedCount },
        });
      } finally {
        try {
          await removeSimFile(serial, storage, 'gg_fitnotes_import.fitnotes');
        } catch {
          // Best-effort cleanup so raw .fitnotes never lingers on device
        }
      }

      const droppedExercises = Array.isArray(receipt.droppedExercises) ? receipt.droppedExercises.map(String) : [];
      const droppedSetCount = Number(receipt.droppedSetCount || 0);
      const droppedItems = normalizeDroppedItems(receipt);
      const overwrittenDates = Array.isArray(receipt.overwrittenDates) ? receipt.overwrittenDates.map(String) : [];
      const importedWorkoutCount = Number(receipt.importedWorkoutCount || 0);
      const importedSetCount = Number(receipt.importedSetCount || 0);
      const windowStartDate = receipt.windowStartDate ?? null;
      const windowEndDate = receipt.windowEndDate ?? null;

      const prev = store.readSession().lastTimeMachine;
      const stateContext = {
        ...(prev && typeof prev === 'object' ? prev : {}),
        mode: 'fitnotes_import',
        backupName,
        route: targetRoute,
        uiStateHint: `Imported ${importedWorkoutCount} FitNotes workout(s)`,
      };
      store.setLastTimeMachine(stateContext);

      const baseResult = {
        ok: true,
        backupName,
        requestedWorkoutCount: parsedCount,
        importedWorkoutCount,
        importedSetCount,
        overwrittenDates,
        windowStartDate,
        windowEndDate,
        droppedExercises,
        droppedSetCount,
        droppedItems,
        message: typeof receipt.message === 'string' ? receipt.message : '',
        route: targetRoute,
        serial,
      };
      if (autoSnap === true) {
        await sleep(1600);
        const snapRes = await adb.snapScreen({ device: serial, stateContext });
        return { ...baseResult, snapshot: snapRes.snapshot, imageDataUrl: snapRes.imageDataUrl };
      }
      return baseResult;
    } finally {
      timeMachineInProgress = false;
    }
  }

  async function wipeDeviceDb({ device, route = 'TodayHub', autoSnap = false } = {}) {
    if (timeMachineInProgress) throw createCodedError('A Time-Machine load is already running.', 'BUSY');
    timeMachineInProgress = true;
    try {
      const targetRoute = typeof route === 'string' && route.trim() ? route.trim() : 'TodayHub';
      assertValidRoute(targetRoute);
      const serial = await adb.resolveTargetSerial(device);
      const storage = await resolveSimStorage(serial);
      const requestId = `req_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
      await prepareSimDir(serial, storage);
      try {
        await removeSimFile(serial, storage, 'gg_last_action_status.json');
      } catch {
        // Best-effort cleanup of prior status receipt
      }
      const amRes = await runAdb([
        '-s', serial, 'shell', 'am', 'start', '-W',
        '--activity-single-top', '--activity-clear-top',
        '-n', MAIN_ACTIVITY,
        '--es', 'debug_wipe_db', 'true',
        '--es', 'debug_route', targetRoute,
        '--es', 'debug_status_out_path', storage.statusPath,
        '--es', 'debug_status_request_id', requestId,
      ], { timeout: 20000 });

      const receipt = await waitForActionReceipt({
        serial,
        storage,
        requestId,
        actionLabel: 'DB wipe',
        errorCode: 'WIPE_FAILED',
        amRes,
      });

      const prev = store.readSession().lastTimeMachine;
      const nextState = prev?.pinnedClockDate
        ? {
            mode: 'app_clock',
            pinnedClockDate: prev.pinnedClockDate,
            route: targetRoute,
            uiStateHint: 'DB wiped (clean starter plans)',
          }
        : null;
      store.setLastTimeMachine(nextState);

      const baseResult = {
        ok: true,
        serial,
        route: targetRoute,
        message: typeof receipt.message === 'string' ? receipt.message : 'Wiped Git Good DB.',
      };
      if (autoSnap === true) {
        await sleep(1600);
        const snapRes = await adb.snapScreen({ device: serial, stateContext: nextState });
        return { ...baseResult, snapshot: snapRes.snapshot, imageDataUrl: snapRes.imageDataUrl };
      }
      return baseResult;
    } finally {
      timeMachineInProgress = false;
    }
  }

  async function jumpRouteOrScenario({ device, route, scenario, clockDate, confirmWipe = false, autoSnap = true } = {}) {
    const hasScenario = typeof scenario === 'string' && scenario.trim().length > 0;
    const hasRoute = typeof route === 'string' && route.trim().length > 0;
    const hasClock = typeof clockDate === 'string' && clockDate.trim().length > 0;
    if (hasScenario) {
      assertValidScenario(scenario);
      if (confirmWipe !== true) {
        throw createCodedError(
          `Seeding debug scenario '${scenario}' wipes the debug app Room database. Re-run with confirmWipe: true to confirm.`,
          'SCENARIO_WIPE_CONFIRMATION_REQUIRED',
        );
      }
    }
    if (hasRoute) assertValidRoute(route);
    if (hasClock) assertIsoDate(clockDate, 'clockDate');
    if (!hasScenario && !hasRoute && !hasClock) throw createCodedError('At least one of route, scenario, or clockDate is required', 'INVALID_ARGUMENT');

    const serial = await adb.resolveTargetSerial(device);
    const amArgs = ['-s', serial, 'shell', 'am', 'start', '-S', '-W', '-n', MAIN_ACTIVITY];
    if (hasScenario) amArgs.push('--es', 'debug_scenario', scenario);
    if (hasClock) amArgs.push('--es', 'debug_clock_date', clockDate);
    if (hasRoute) amArgs.push('--es', 'debug_route', route);
    await runAdb(amArgs, { timeout: 20000 });

    const stateContext = hasScenario || hasClock
      ? {
          mode: hasScenario ? 'debug_scenario' : 'route_jump',
          ...(hasScenario ? { scenario } : {}),
          ...(hasClock ? { pinnedClockDate: clockDate } : {}),
          ...(hasRoute ? { route } : {}),
          uiStateHint: hasScenario ? `Scenario: ${scenario}` : `Clock pinned: ${clockDate}`,
        }
      : { mode: 'route_jump', route, uiStateHint: `Launched ${route}` };
    store.setLastTimeMachine(stateContext);

    const baseResult = { ok: true, serial, route: hasRoute ? route : null, scenario: hasScenario ? scenario : null, clockDate: hasClock ? clockDate : null };
    if (autoSnap !== false) {
      await sleep(1400);
      const snapRes = await adb.snapScreen({ device: serial, stateContext });
      return { ...baseResult, snapshot: snapRes.snapshot, imageDataUrl: snapRes.imageDataUrl };
    }
    return baseResult;
  }

  async function clearDeviceSimData({ device, resetApp = true, clearLocalExport = false } = {}) {
    const serial = await adb.resolveTargetSerial(device);
    await runAdb(['-s', serial, 'shell', 'run-as', APP_PACKAGE, 'rm', '-rf', 'files/sim'], { timeout: 10000 }).catch(() => {});
    await runAdb(['-s', serial, 'shell', 'rm', '-rf', DEVICE_SIM_DIR], { timeout: 10000 });
    if (resetApp) await runAdb(['-s', serial, 'shell', 'am', 'start', '-S', '-W', '-n', MAIN_ACTIVITY], { timeout: 20000 });
    if (clearLocalExport) {
      const simReportsParent = path.resolve(paths.repoRoot, 'build', 'sim-reports');
      const target = path.resolve(paths.simDayTDir);
      if (target.startsWith(simReportsParent + path.sep) && fs.existsSync(target)) fs.rmSync(target, { recursive: true, force: true });
    }
    store.setLastTimeMachine(null);
    return { ok: true, serial, clearedDeviceDir: true, resetApp: Boolean(resetApp), clearedLocalExport: Boolean(clearLocalExport) };
  }

  async function setDebugOverlay({ device, enabled } = {}) {
    if (typeof enabled !== 'boolean') {
      throw createCodedError('enabled must be a boolean', 'INVALID_ARGUMENT');
    }
    const serial = await adb.resolveTargetSerial(device);
    await runAdb([
      '-s', serial, 'shell', 'am', 'start', '-W',
      '--activity-single-top', '--activity-clear-top',
      '-n', MAIN_ACTIVITY,
      '--es', 'debug_overlay_visible', enabled ? 'true' : 'false',
    ], { timeout: 20000 });
    store.setDebugOverlayEnabled(enabled);
    return { ok: true, serial, enabled };
  }

  return {
    listFitnotesBackups,
    listFitnotesDates,
    loadFitnotesDay,
    setAppClock,
    setDebugOverlay,
    applyFitnotesWorkout,
    importFitnotesWorkouts,
    wipeDeviceDb,
    jumpRouteOrScenario,
    clearDeviceSimData,
  };
}
