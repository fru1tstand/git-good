import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { createIndexStore } from '../lib/index-store.mjs';
import { EXTRACTOR_VERSION, SCHEMA_VERSION } from '../lib/schema.mjs';
import { createTempWorkspace, seedSyntheticSwarmTree, seedV2Cohorts, seedV3Cohorts, writeBatchJson, writeSelfEval, writeTranscript } from './fixtures.mjs';

test('index-store performs incremental sync, tree rollup, interval union, and repo propagation', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const { coordId, worker1Id, worker2Id } = seedSyntheticSwarmTree(ws);

    // Unrelated project conversation should be filtered when allProjects is false
    writeTranscript(ws.brainDir, 'other-proj-conv', [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-24T08:00:00Z', content: 'Other project task' },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-24T08:00:10Z',
        model: 'gemini-4-neon-high',
        input_tokens: 5000,
        cache_read_tokens: 10000,
        output_tokens: 100,
        tool_calls: [{ name: 'read_file', args: { Path: path.join(ws.root, 'other-repo', 'foo.txt') } }],
      },
    ]);

    const s1 = store.sync();
    assert.equal(s1.scanned, 4);
    assert.equal(s1.updated, 4);
    assert.equal(s1.selfEvalsFound, 1);
    assert.equal(s1.batchesJoined, 1);

    // Second sync skips all unchanged files, while getSyncStatus retains DB totals
    const s2 = store.sync();
    assert.equal(s2.scanned, 4);
    assert.equal(s2.updated, 0);
    assert.equal(s2.skipped, 4);
    const statusAfterNoop = store.getSyncStatus();
    assert.equal(statusAfterNoop.selfEvalsFound, 1);
    assert.equal(statusAfterNoop.batchesJoined, 1);
    assert.equal(store.listRuns({ sortBy: 'uncachedTokens' }).totalRuns, 1);
    assert.equal(store.listRuns({ sortBy: 'uncachedInputTokens' }).totalRuns, 1);

    // Repo-only list returns the rolled-up 3-agent swarm run
    const repoRuns = store.listRuns({ allProjects: false });
    assert.equal(repoRuns.totalRuns, 1);
    assert.equal(repoRuns.totalConversations, 3);
    const run = repoRuns.runs[0];
    assert.equal(run.runId, coordId);
    assert.equal(run.agentCount, 3);
    assert.equal(run.workflow, 'feedback-batch+swarm-harder');
    assert.equal(run.verdict, 'PASS');
    assert.equal(run.hasSelfEval, true);
    assert.equal(run.batchSummary.commentCount, 2);
    assert.deepEqual(run.batchSummary.routes, ['TodayHub', 'History']);
    // Coord [10:00:00..10:00:20] (20s) + Worker1/2 union [10:00:25..10:03:10] (165s) = 185s (not 20+100+160=280s!)
    assert.equal(run.activeSec, 185);
    assert.equal(run.spuriousWakeupTurns, 1);
    assert.equal(run.failedCommandCount, 1);

    const allRuns = store.listRuns({ allProjects: true });
    assert.equal(allRuns.totalRuns, 2);

    const detail = store.inspectRun(coordId);
    assert.equal(detail.agents.length, 3);
    assert.ok(detail.agents.some((a) => a.id === worker1Id && a.role === 'worker'));
    assert.ok(detail.agents.some((a) => a.id === worker2Id && a.role === 'worker'));
    assert.equal(detail.topFailures.length, 2); // edit_fail + sandbox_denied

    // Annotations persist across force re-sync & drive v2 Normal/Deep eligibility counts (no silent re-check fallback)
    const acBefore = store.getActionCounts();
    assert.equal(acBefore.quickRuns, 1);
    assert.equal(acBefore.quickConversations, 3);
    assert.equal(acBefore.deepRuns, 1);
    assert.equal(acBefore.isReCheckFallback, false);

    store.annotateRun({ runId: coordId, addTags: ['after-fix'], baselineLabel: 'v2', markReviewed: true, notes: 'Looks clean' });
    const acAfter = store.getActionCounts();
    assert.equal(acAfter.quickRuns, 0);
    assert.equal(acAfter.alreadyNormalRetroRuns, 1);
    assert.equal(acAfter.deepRuns, 1);
    assert.equal(acAfter.isReCheckFallback, false);

    const s3 = store.sync({ force: true });
    assert.equal(s3.updated, 4);
    const detailAfter = store.inspectRun(coordId);
    assert.ok(detailAfter.annotations.tags.includes('after-fix'));
    assert.equal(detailAfter.annotations.baselineLabel, 'v2');
    assert.equal(detailAfter.annotations.notes, 'Looks clean');
    assert.ok(detailAfter.annotations.reviewedAt);

    // Updating self-eval mtime triggers incremental re-index of just coordinator
    const sePath = writeSelfEval(ws.brainDir, coordId, { finalVerdict: 'PASS_WITH_NITS', fixRounds: 1 });
    const future = new Date(Date.now() + 5000);
    fs.utimesSync(sePath, future, future);
    const s4 = store.sync();
    assert.equal(s4.updated, 1);
    assert.equal(store.inspectRun(coordId).run.verdict, 'PASS_WITH_NITS');
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('index-store matches workspace via projects/*.json and hydrates via syncMetadata', () => {
  const ws = createTempWorkspace();
  const customRepo = path.join(ws.root, 'custom-project');
  fs.mkdirSync(customRepo, { recursive: true });
  fs.writeFileSync(
    path.join(ws.projectsDir, 'proj-1.json'),
    JSON.stringify({
      id: 'proj-1',
      name: 'Git Good',
      projectResources: { resources: [{ gitFolder: { folderUri: `file://${customRepo.replace(/\\/g, '/')}` } }] },
    }),
    'utf8',
  );

  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: ws.projectsDir,
    repoRoot: customRepo,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    writeTranscript(ws.brainDir, 'conv-solo-1', [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-24T09:00:00Z', content: 'Check build' },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-24T09:00:10Z',
        model: 'gemini-4-neon-high',
        input_tokens: 4000,
        cache_read_tokens: 16000,
        output_tokens: 100,
        tool_calls: [{ name: 'read_file', args: { Path: path.join(customRepo, 'README.md') } }],
      },
    ]);
    store.sync();
    const res = store.syncMetadata({
      conversations: [{ id: 'conv-solo-1', title: 'Hydrated Solo Title', tags: ['hydrated'] }],
    });
    assert.equal(res.updated, 1);
    const runs = store.listRuns();
    assert.equal(runs.totalRuns, 1);
    assert.equal(runs.runs[0].title, 'Hydrated Solo Title');
    assert.ok(runs.runs[0].tags.includes('hydrated'));
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('index-store v2 migrates v1 DBs, preserves service metadata on force sync, and tracks Normal/Deep/Excluded/Swarm-Feedback', () => {
  const ws = createTempWorkspace();
  const dbPath = path.join(ws.pluginDataDir, 'index.sqlite');
  // Seed a real v1 SQLite DB (v1 conversations + run_annotations, missing v2 columns/table)
  const legacyDb = new DatabaseSync(dbPath);
  legacyDb.exec(`
    CREATE TABLE conversations (
      id TEXT PRIMARY KEY, parent_id TEXT, root_id TEXT, role TEXT NOT NULL,
      project_id TEXT, project_name TEXT, is_repo_match INTEGER NOT NULL DEFAULT 0,
      title TEXT, archived INTEGER NOT NULL DEFAULT 0, workflow TEXT, batch_id TEXT,
      started_at TEXT, ended_at TEXT,
      wall_clock_sec INTEGER NOT NULL DEFAULT 0, active_sec INTEGER NOT NULL DEFAULT 0, longest_gap_sec INTEGER NOT NULL DEFAULT 0,
      active_intervals_json TEXT NOT NULL DEFAULT '[]', turns INTEGER NOT NULL DEFAULT 0, steps INTEGER NOT NULL DEFAULT 0,
      uncached_input_tokens INTEGER NOT NULL DEFAULT 0, cache_read_tokens INTEGER NOT NULL DEFAULT 0, output_tokens INTEGER NOT NULL DEFAULT 0,
      peak_context_tokens INTEGER NOT NULL DEFAULT 0, cold_start_tokens INTEGER NOT NULL DEFAULT 0,
      non_cold_spikes INTEGER NOT NULL DEFAULT 0, non_cold_spike_tokens INTEGER NOT NULL DEFAULT 0,
      failed_command_count INTEGER NOT NULL DEFAULT 0, sandbox_denial_count INTEGER NOT NULL DEFAULT 0,
      edit_failure_count INTEGER NOT NULL DEFAULT 0, duplicate_read_count INTEGER NOT NULL DEFAULT 0,
      spurious_wakeup_turns INTEGER NOT NULL DEFAULT 0, truncated_step_count INTEGER NOT NULL DEFAULT 0,
      models_json TEXT NOT NULL DEFAULT '{}', skills_json TEXT NOT NULL DEFAULT '[]',
      self_eval_json TEXT, batch_meta_json TEXT, metadata_source TEXT NOT NULL DEFAULT 'disk',
      transcript_mtime_ms REAL NOT NULL DEFAULT 0, transcript_size INTEGER NOT NULL DEFAULT 0, self_eval_mtime_ms REAL NOT NULL DEFAULT 0,
      extractor_version INTEGER NOT NULL DEFAULT 1, indexed_at TEXT NOT NULL
    );
    CREATE TABLE run_annotations (run_id TEXT PRIMARY KEY, tags_json TEXT NOT NULL DEFAULT '[]', baseline_label TEXT, outcome TEXT, notes TEXT, reviewed_at TEXT, updated_at TEXT NOT NULL);
    CREATE TABLE sync_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
  `);
  legacyDb.prepare('INSERT INTO run_annotations (run_id, reviewed_at, updated_at) VALUES (?,?,?)').run('legacy-run', '2026-12-20T00:00:00Z', '2026-12-20T00:00:00Z');
  legacyDb.close();

  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    // Legacy reviewed_at backfilled into normal_retro_at
    const migratedAnn = store.db.prepare('SELECT normal_retro_at FROM run_annotations WHERE run_id = ?').get('legacy-run');
    assert.equal(migratedAnn.normal_retro_at, '2026-12-20T00:00:00Z');

    const { swarmFbCoord, swarmPlainCoord, otherChatId } = seedV2Cohorts(ws);
    store.sync();

    // Hydrate service metadata (including archived=true on a swarm run) and ensure force sync preserves it
    store.syncMetadata({
      conversations: [
        { id: swarmFbCoord, title: 'Service Today Padding Fix', archived: true },
        { id: swarmPlainCoord, title: 'Service DB Indices', archived: false },
      ],
    });
    store.sync({ force: true });

    const list = store.listRuns();
    assert.equal(list.totalRuns, 3);
    const fb = list.runs.find((r) => r.runId === swarmFbCoord);
    const plain = list.runs.find((r) => r.runId === swarmPlainCoord);
    const other = list.runs.find((r) => r.runId === otherChatId);

    assert.equal(fb.runKind, 'swarm-feedback');
    assert.equal(fb.title, 'Service Today Padding Fix');
    assert.equal(fb.archived, true);
    assert.equal(fb.normalIncluded, true); // archived swarm runs stay eligible!
    assert.equal(plain.runKind, 'swarm');
    assert.equal(plain.normalIncluded, true);
    assert.equal(other.runKind, 'other');
    assert.equal(other.title, 'Explain gradle build cache'); // first USER_INPUT promptTitle fallback
    assert.equal(other.normalIncluded, false);
    assert.equal(other.deepIncluded, false);

    // Normal counts = 2 (3 convs), Deep counts = 2 (3 convs)
    let ac = store.getActionCounts();
    assert.equal(ac.quickRuns, 2);
    assert.equal(ac.quickConversations, 3);
    assert.equal(ac.deepRuns, 2);

    // Mark plain as Normal retro'd, exclude fb from retros, forceInclude other
    store.annotateRun({ runId: swarmPlainCoord, retroKind: 'normal', markNormalRetro: true });
    store.annotateRun({ runId: swarmFbCoord, excluded: true });
    store.annotateRun({ runId: otherChatId, forceInclude: true });

    ac = store.getActionCounts();
    assert.equal(ac.quickRuns, 1); // only forced 'other'
    assert.equal(ac.deepRuns, 2); // plain + forced 'other' (fb excluded from both!)
    assert.equal(ac.excludedRuns, 1);

    // onlySinceLastDeep excludes deepRetroAt runs unless forced
    store.annotateRun({ runId: swarmPlainCoord, retroKind: 'deep', markDeepRetro: true });
    assert.equal(store.getActionCounts({ onlySinceLastDeep: true }).deepRuns, 1);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('index-store v3 migrates v2 DBs, separates apiErrorSummary from topFailures, exposes diagnostics, and supports ride-along + setArchivedFlags', () => {
  const ws = createTempWorkspace();
  const dbPath = path.join(ws.pluginDataDir, 'index.sqlite');
  // Seed a v2 DB missing v3 columns (fan_in_wait_turns, has_retro)
  const v2Db = new DatabaseSync(dbPath);
  v2Db.exec(`
    CREATE TABLE conversations (
      id TEXT PRIMARY KEY, parent_id TEXT, root_id TEXT, role TEXT NOT NULL,
      project_id TEXT, project_name TEXT, is_repo_match INTEGER NOT NULL DEFAULT 0,
      title TEXT, archived INTEGER NOT NULL DEFAULT 0, workflow TEXT, batch_id TEXT,
      started_at TEXT, ended_at TEXT,
      wall_clock_sec INTEGER NOT NULL DEFAULT 0, active_sec INTEGER NOT NULL DEFAULT 0, longest_gap_sec INTEGER NOT NULL DEFAULT 0,
      active_intervals_json TEXT NOT NULL DEFAULT '[]', turns INTEGER NOT NULL DEFAULT 0, steps INTEGER NOT NULL DEFAULT 0,
      uncached_input_tokens INTEGER NOT NULL DEFAULT 0, cache_read_tokens INTEGER NOT NULL DEFAULT 0, output_tokens INTEGER NOT NULL DEFAULT 0,
      peak_context_tokens INTEGER NOT NULL DEFAULT 0, cold_start_tokens INTEGER NOT NULL DEFAULT 0,
      non_cold_spikes INTEGER NOT NULL DEFAULT 0, non_cold_spike_tokens INTEGER NOT NULL DEFAULT 0,
      failed_command_count INTEGER NOT NULL DEFAULT 0, sandbox_denial_count INTEGER NOT NULL DEFAULT 0,
      edit_failure_count INTEGER NOT NULL DEFAULT 0, duplicate_read_count INTEGER NOT NULL DEFAULT 0,
      spurious_wakeup_turns INTEGER NOT NULL DEFAULT 0, truncated_step_count INTEGER NOT NULL DEFAULT 0,
      models_json TEXT NOT NULL DEFAULT '{}', skills_json TEXT NOT NULL DEFAULT '[]',
      self_eval_json TEXT, batch_meta_json TEXT, metadata_source TEXT NOT NULL DEFAULT 'disk',
      transcript_mtime_ms REAL NOT NULL DEFAULT 0, transcript_size INTEGER NOT NULL DEFAULT 0, self_eval_mtime_ms REAL NOT NULL DEFAULT 0,
      extractor_version INTEGER NOT NULL DEFAULT 3, indexed_at TEXT NOT NULL,
      prompt_title TEXT, has_feedback INTEGER NOT NULL DEFAULT 0, has_swarm_harder INTEGER NOT NULL DEFAULT 0,
      service_parent_id TEXT, service_root_id TEXT
    );
    CREATE TABLE run_annotations (
      run_id TEXT PRIMARY KEY, tags_json TEXT NOT NULL DEFAULT '[]', baseline_label TEXT, outcome TEXT, notes TEXT,
      reviewed_at TEXT, normal_retro_at TEXT, deep_retro_at TEXT, excluded INTEGER NOT NULL DEFAULT 0,
      force_include INTEGER NOT NULL DEFAULT 0, updated_at TEXT NOT NULL
    );
    CREATE TABLE sync_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
  `);
  v2Db.close();

  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    assert.equal(SCHEMA_VERSION, 7);
    assert.equal(EXTRACTOR_VERSION, 10);
    assert.equal(store.db.prepare("SELECT value FROM sync_meta WHERE key = 'schema_version'").get().value, '7');

    const { swarmFbCoord, swarmPlainCoord } = seedV2Cohorts(ws);
    const { retroRunId, soloSwarmDocId } = seedV3Cohorts(ws);

    // Seed a swarm run with 45 HTTP 503 API errors + 2 real failures + fan-in wait + rootRow selfEval precedence
    const spamCoord = '66666666-0000-4000-8000-000000000001';
    const spamWorker = '66666666-0000-4000-8000-000000000002';
    const ktFile = path.join(ws.repoRoot, 'feature', 'Spam.kt');
    writeTranscript(ws.brainDir, spamCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T11:00:00Z', content: '/swarm-harder Fix spam test' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T11:00:05Z', model: 'gemini-4-neon-high', input_tokens: 5000, cache_read_tokens: 0, output_tokens: 100, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }] },
      { step_index: 2, type: 'SYSTEM_MESSAGE', created_at: '2026-12-26T11:01:00Z', content: '[swarm] new board message from @impl' },
      { step_index: 3, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T11:01:05Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 4000, output_tokens: 30, tool_calls: [{ name: 'read_board', args: { since: 1 } }] },
      { step_index: 4, type: 'GENERIC', created_at: '2026-12-26T11:01:06Z', content: '#2 @impl [done] ready' },
      { step_index: 5, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T11:01:08Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 4000, output_tokens: 20, tool_calls: [{ name: 'swarm_wait', args: { since: 2 } }] },
    ]);
    const workerSteps = [
      { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-26T11:00:10Z', content: `sender=${spamCoord} role=impl` },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T11:00:15Z', model: 'gemini-4-hydrogen-high', input_tokens: 4000, cache_read_tokens: 0, output_tokens: 80, tool_calls: [{ name: 'read_file', args: { Path: ktFile } }, { name: 'read_file', args: { Path: ktFile } }, { name: 'edit_file', args: { Path: ktFile } }, { name: 'run_command', args: { CommandLine: 'git status' } }] },
      { step_index: 2, type: 'GENERIC', created_at: '2026-12-26T11:00:16Z', content: 'ok' },
      { step_index: 3, type: 'GENERIC', created_at: '2026-12-26T11:00:17Z', content: 'ok' },
      { step_index: 4, type: 'GENERIC', created_at: '2026-12-26T11:00:18Z', content: `Target not found in file ${ktFile}` },
      { step_index: 5, type: 'GENERIC', created_at: '2026-12-26T11:00:19Z', exit_code: 1, content: "fatal: Unable to create '.git/index.lock': Permission denied" },
    ];
    for (let i = 0; i < 45; i += 1) {
      workerSteps.push({
        step_index: 6 + i,
        type: 'ERROR_MESSAGE',
        created_at: '2026-12-26T11:00:25Z',
        error: 'upstream status 503: Service Unavailable',
      });
    }
    writeTranscript(ws.brainDir, spamWorker, workerSteps);
    writeSelfEval(ws.brainDir, spamWorker, { title: 'Stale Worker SelfEval' });
    writeSelfEval(ws.brainDir, spamCoord, { title: 'Authoritative Coord Title' });
    writeBatchJson(ws.batchesDir, 'batch_1735000001_aaaa11', { title: 'Batch Override' });

    store.sync();
    const list = store.listRuns();
    assert.equal(list.runs.find((r) => r.runId === soloSwarmDocId).runKind, 'other');
    const retroRun = list.runs.find((r) => r.runId === retroRunId);
    assert.equal(retroRun.runKind, 'swarm-retro');
    assert.equal(retroRun.normalIncluded, true);
    assert.equal(retroRun.deepIncluded, true);
    assert.match(retroRun.normalReason, /retro ride-along/);

    const ac = store.getActionCounts();
    // Eligible normal runs: swarmFbCoord (2), swarmPlainCoord (1), spamCoord (2), retroRunId (2) => 3 feature + 1 retro = 4 runs, 7 convs
    assert.equal(ac.quickFeatureRuns, 3);
    assert.equal(ac.quickRetroRuns, 1);
    assert.equal(ac.quickRetroConversations, 2);
    assert.equal(ac.quickRuns, 4);

    // Inspect spamCoord: 45 API 503 errors must NOT crowd out the 2 real non-API failures
    const detail = store.inspectRun(spamCoord);
    assert.equal(detail.selfEval.title, 'Authoritative Coord Title');
    assert.equal(detail.topFailures.length, 2);
    assert.equal(detail.topFailures[0].category, 'edit_fail');
    assert.equal(detail.topFailures[1].category, 'sandbox_denied');
    assert.equal(detail.apiErrorSummary.total, 45);
    assert.equal(detail.apiErrorSummary.byCode['503'], 45);
    assert.match(detail.apiErrorSummary.sampleSignature, /503/);
    assert.equal(detail.run.fanInWaitTurns, 1);
    assert.equal(detail.run.duplicateReadCount, 1);
    assert.equal(detail.run.editFailureCount, 1);
    assert.equal(detail.run.sandboxDenialCount, 1);
    const coordAgent = detail.agents.find((a) => a.id === spamCoord);
    assert.equal(coordAgent.fanInWaitTurns, 1);

    // setArchivedFlags updates SQLite + handles empty array safely
    assert.deepEqual(store.setArchivedFlags([], true), { updated: 0 });
    const archRes = store.setArchivedFlags([retroRunId, swarmPlainCoord], true);
    assert.equal(archRes.updated, 3); // 2 convs in retroRunId + 1 in swarmPlainCoord
    assert.equal(store.inspectRun(retroRunId).run.archived, true);
    assert.equal(store.inspectRun(swarmFbCoord).run.archived, false);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('index-store sync() throws SANDBOX_RESTRICTED without clobbering last_sync_at on sandbox-partial scan', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const ids = [];
    for (let i = 1; i <= 6; i += 1) {
      const id = `77777777-0000-4000-8000-${String(i).padStart(12, '0')}`;
      ids.push(id);
      writeTranscript(ws.brainDir, id, [
        { step_index: 0, type: 'USER_INPUT', created_at: `2026-12-28T0${i}:00:00Z`, content: '/swarm-harder Task' },
        { step_index: 1, type: 'PLANNER_RESPONSE', created_at: `2026-12-28T0${i}:00:10Z`, model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }] },
      ]);
    }
    store.sync();
    const prevSyncAt = store.getSyncStatus().lastSyncAt;
    assert.ok(prevSyncAt);

    // Hide transcripts in 5/6 brain dirs (leaving 1 visible <= max(2, floor(6*0.05)))
    for (const id of ids.slice(1)) {
      fs.rmSync(path.join(ws.brainDir, id, '.system_generated'), { recursive: true, force: true });
    }

    assert.throws(() => store.sync(), (err) => err?.code === 'SANDBOX_RESTRICTED');
    assert.equal(store.getSyncStatus().lastSyncAt, prevSyncAt);
    assert.equal(store.sync({ allowPartial: true }).scanned, 1);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('getActionCounts tracks deepReadyProductRuns, deepRecommendedRuns=20, and deepReady regardless of onlySinceLastDeep', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const repoFile = path.join(ws.repoRoot, 'feature', 'Ready.kt');
    // 20 completed product runs (swarm / swarm-feedback), 1 already deep-retro'd, 1 manually excluded, 1 retro ride-along, 1 other
    const ids = Array.from({ length: 22 }, (_, i) => `12121212-0000-4000-8000-${String(i + 1).padStart(12, '0')}`);
    for (let i = 0; i < 22; i += 1) {
      writeTranscript(ws.brainDir, ids[i], [
        { step_index: 0, type: 'USER_INPUT', created_at: `2026-12-20T${String(i).padStart(2, '0')}:00:00Z`, content: `/swarm-harder Task ${i}` },
        { step_index: 1, type: 'PLANNER_RESPONSE', created_at: `2026-12-20T${String(i).padStart(2, '0')}:00:10Z`, model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: repoFile } }] },
      ]);
      writeSelfEval(ws.brainDir, ids[i], { title: `Prod ${i}`, workflow: i % 2 === 0 ? 'swarm-harder' : 'feedback-batch+swarm-harder' });
    }
    const retroId = '34343434-0000-4000-8000-000000000001';
    writeTranscript(ws.brainDir, retroId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-21T10:00:00Z', content: 'Run retro' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-21T10:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'retro_sync', args: {} }, { name: 'read_file', args: { Path: repoFile } }] },
    ]);
    const otherId = '56565656-0000-4000-8000-000000000001';
    writeTranscript(ws.brainDir, otherId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-21T11:00:00Z', content: 'Solo question' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-21T11:00:10Z', model: 'gemini-4-neon-high', input_tokens: 500, cache_read_tokens: 0, output_tokens: 20, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }] },
    ]);

    store.sync();
    store.annotateRun({ runId: ids[0], retroKind: 'deep', markDeepRetro: true });
    store.annotateRun({ runId: ids[1], deepOverride: 'exclude' });

    const acFalse = store.getActionCounts({ onlySinceLastDeep: false });
    const acTrue = store.getActionCounts({ onlySinceLastDeep: true });
    assert.equal(acFalse.deepRecommendedRuns, 20);
    assert.equal(acFalse.deepReadyProductRuns, 20);
    assert.equal(acFalse.deepReady, true);
    assert.equal(acTrue.deepReadyProductRuns, 20);
    assert.equal(acTrue.deepReady, true);
    assert.equal(acTrue.deepFeatureRuns, 20);
    assert.equal(acTrue.deepRetroRuns, 1);

    // Dropping below 20 resets deepReady to false
    store.annotateRun({ runId: ids[2], retroKind: 'deep', markDeepRetro: true });
    const acBelow = store.getActionCounts({ onlySinceLastDeep: true });
    assert.equal(acBelow.deepReadyProductRuns, 19);
    assert.equal(acBelow.deepReady, false);
  } finally {
    store.close();
    ws.cleanup();
  }
});
