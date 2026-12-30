import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { categorizeExitError, classifyGenericStepError } from '../lib/failure-classifier.mjs';
import { EXTRACTOR_VERSION } from '../lib/schema.mjs';
import { parseTranscriptLines } from '../lib/transcript-parser.mjs';
import { createIndexStore } from '../lib/index-store.mjs';
import { createAnalytics, isInFlightRun } from '../lib/analytics.mjs';
import { prepareRetroPrompt } from '../lib/prompt-builder.mjs';
import { fetchTranscriptSlice } from '../lib/outlier-slicer.mjs';
import { computeCostFromModels, loadOrInitPricing } from '../lib/pricing.mjs';
import { readSelfEval, rollupLiveGroup } from '../lib/self-eval-reader.mjs';
import { normalizeSelfEval } from '../lib/eligibility.mjs';
import { createTempWorkspace, writeBatchJson, writeSelfEval, writeTranscript } from './fixtures.mjs';

test('categorizeExitError avoids sibling test banner false match and keeps host-hint gating', () => {
  const testOutputWithSibling = [
    '✔ strips PowerShell sandbox banner, classifies sandbox/build/command (1.2ms)',
    '✖ index-store v2 migration failed (3.4ms)',
    'AssertionError: expected 4 to equal 5',
  ].join('\n');
  assert.equal(categorizeExitError(testOutputWithSibling), 'build_test_fail');

  const mcpLoopbackHint = 'timed out or was refused. On Windows inside the terminal sandbox, retry the exact same command with BypassSandbox: true.';
  assert.equal(categorizeExitError(mcpLoopbackHint), 'sandbox_denied');

  const lockDeny = "fatal: Unable to create '.git/index.lock': Permission denied";
  assert.equal(categorizeExitError(lockDeny), 'sandbox_denied');
});

test('parseTranscriptLines distinguishes ByteOffset chunks and invalidates readKeys on edit or write', () => {
  const repoRoot = path.resolve('/tmp/fake-repo');
  const filePath = path.join(repoRoot, 'feature', 'Target.kt');

  const lines = [
    JSON.stringify({
      step_index: 0,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-27T10:00:00Z',
      model: 'gemini-4-hydrogen-high',
      input_tokens: 4000,
      cache_read_tokens: 0,
      output_tokens: 100,
      tool_calls: [
        { name: 'read_file', args: { Path: filePath, StartLine: 1, EndLine: 800, ByteOffset: 0 } },
        { name: 'read_file', args: { Path: filePath, StartLine: 1, EndLine: 800, ByteOffset: 46080 } },
        { name: 'edit_file', args: { Path: filePath } },
        { name: 'read_file', args: { Path: filePath, StartLine: 1, EndLine: 800, ByteOffset: 0 } },
        { name: 'write_file', args: { Path: filePath } },
        { name: 'read_file', args: { Path: filePath, StartLine: 1, EndLine: 800, ByteOffset: 0 } },
        { name: 'read_file', args: { Path: filePath, StartLine: 1, EndLine: 800, ByteOffset: 0 } },
      ],
    }),
    JSON.stringify({ step_index: 1, type: 'GENERIC', created_at: '2026-12-27T10:00:01Z', content: 'chunk 1' }),
    JSON.stringify({ step_index: 2, type: 'GENERIC', created_at: '2026-12-27T10:00:02Z', content: 'chunk 2' }),
    JSON.stringify({ step_index: 3, type: 'GENERIC', created_at: '2026-12-27T10:00:03Z', content: 'edited' }),
    JSON.stringify({ step_index: 4, type: 'GENERIC', created_at: '2026-12-27T10:00:04Z', content: 're-read after edit' }),
    JSON.stringify({ step_index: 5, type: 'GENERIC', created_at: '2026-12-27T10:00:05Z', content: 'written' }),
    JSON.stringify({ step_index: 6, type: 'GENERIC', created_at: '2026-12-27T10:00:06Z', content: 're-read after write' }),
    JSON.stringify({ step_index: 7, type: 'GENERIC', created_at: '2026-12-27T10:00:07Z', content: 'actual duplicate' }),
  ];

  const parsed = parseTranscriptLines(lines, { repoRoot });
  assert.equal(parsed.duplicateReadCount, 1);
});

test('parseTranscriptLines classifies CHECKPOINT and plugin install/uninstall cache resets', () => {
  const lines = [
    JSON.stringify({ step_index: 0, type: 'USER_INPUT', created_at: '2026-12-27T10:00:00Z', content: 'Run check' }),
    JSON.stringify({ step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:05Z', model: 'gemini-4-neon-high', input_tokens: 5000, cache_read_tokens: 0, output_tokens: 50 }),
    JSON.stringify({ step_index: 2, type: 'CHECKPOINT', created_at: '2026-12-27T10:00:10Z', content: 'Compacted history' }),
    JSON.stringify({ step_index: 3, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:15Z', model: 'gemini-4-neon-high', input_tokens: 12000, cache_read_tokens: 0, output_tokens: 60 }),
    JSON.stringify({ step_index: 4, type: 'SYSTEM_MESSAGE', created_at: '2026-12-27T10:00:20Z', content: 'The user installed the plugin "GitHub"' }),
    JSON.stringify({ step_index: 5, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:25Z', model: 'gemini-4-neon-high', input_tokens: 14000, cache_read_tokens: 0, output_tokens: 70 }),
    JSON.stringify({ step_index: 6, type: 'SYSTEM_MESSAGE', created_at: '2026-12-27T10:00:30Z', content: 'The user uninstalled the plugin "GitHub"' }),
    JSON.stringify({ step_index: 7, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:35Z', model: 'gemini-4-neon-high', input_tokens: 15000, cache_read_tokens: 0, output_tokens: 80 }),
  ];

  const parsed = parseTranscriptLines(lines);
  assert.equal(parsed.nonColdSpikes, 3);
  assert.equal(parsed.cacheSpikes[0].likely_cause, 'compaction');
  assert.equal(parsed.cacheSpikes[1].likely_cause, 'tool_schema_change');
  assert.equal(parsed.cacheSpikes[2].likely_cause, 'tool_schema_change');
});

test('index-store keeps UI-feedback swarms as swarm-feedback despite tag and exposes failureCountsByCategory', () => {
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
    const fbCoord = '77777777-0000-4000-8000-000000000001';
    const ktPath = path.join(ws.repoRoot, 'feature', 'Missing.kt');
    writeTranscript(ws.brainDir, fbCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-27T12:00:00Z', content: 'Run the swarm-harder skill to address 3 Skill Retro UI feedback item(s) batch_1735000002_beef01' },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-27T12:00:05Z',
        model: 'gemini-4-hydrogen-high',
        input_tokens: 5000,
        cache_read_tokens: 0,
        output_tokens: 100,
        tool_calls: [
          { name: 'swarm', args: { action: 'add', name: 'impl' } },
          { name: 'read_file', args: { Path: ktPath } },
          { name: 'read_file', args: { Path: ktPath } },
          { name: 'read_file', args: { Path: ktPath } },
          { name: 'edit_file', args: { Path: ktPath } },
        ],
      },
      { step_index: 2, type: 'GENERIC', created_at: '2026-12-27T12:00:06Z', content: 'added' },
      { step_index: 3, type: 'GENERIC', status: 'ERROR', error: 'ENOENT: missing', created_at: '2026-12-27T12:00:07Z', content: '' },
      { step_index: 4, type: 'GENERIC', status: 'ERROR', error: 'ENOENT: missing', created_at: '2026-12-27T12:00:08Z', content: '' },
      { step_index: 5, type: 'GENERIC', status: 'ERROR', error: 'ENOENT: missing', created_at: '2026-12-27T12:00:09Z', content: '' },
      { step_index: 6, type: 'GENERIC', status: 'ERROR', error: 'Target not found', created_at: '2026-12-27T12:00:10Z', content: '' },
      { step_index: 7, type: 'ERROR_MESSAGE', created_at: '2026-12-27T12:00:11Z', error: 'upstream 503' },
      { step_index: 8, type: 'ERROR_MESSAGE', created_at: '2026-12-27T12:00:12Z', error: 'upstream 503' },
    ]);
    writeSelfEval(ws.brainDir, fbCoord, {
      workflow: 'feedback-batch+swarm-harder',
      batchId: 'batch_1735000002_beef01',
      tags: ['swarm-harder', 'skill-retro', 'ui-feedback'],
    });

    store.sync();
    const run = store.listRuns().runs.find((r) => r.runId === fbCoord);
    assert.equal(run.runKind, 'swarm-feedback');
    assert.equal(run.workflow, 'feedback-batch+swarm-harder');

    const detail = store.inspectRun(fbCoord);
    assert.deepEqual(detail.failureCountsByCategory, { tool_error: 3, edit_fail: 1 });
    assert.equal(detail.apiErrorSummary.total, 2);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('prepareRetroPrompt summarizes deep runIdsHint when more than 15 runs are eligible', () => {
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
    for (let i = 1; i <= 18; i += 1) {
      const id = `88888888-0000-4000-8000-${String(i).padStart(12, '0')}`;
      writeTranscript(ws.brainDir, id, [
        { step_index: 0, type: 'USER_INPUT', created_at: `2026-12-27T10:${String(i).padStart(2, '0')}:00Z`, content: '/swarm-harder Task' },
        { step_index: 1, type: 'PLANNER_RESPONSE', created_at: `2026-12-27T10:${String(i).padStart(2, '0')}:05Z`, model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }] },
      ]);
      writeSelfEval(ws.brainDir, id, { title: `Run ${i}`, workflow: 'swarm-harder' });
    }
    store.sync();

    const res = prepareRetroPrompt(store, createAnalytics(store), { mode: 'deep' });
    assert.equal(res.runCount, 18);
    assert.match(res.prompt, /\.\.\. \(\+3 more; query retro_list_runs\(\{ deepEligibleOnly: true \}\)\)/);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('Bundle C: disentangles subagent vs plain-swarm vs swarm-harder, ad5c8eb5 feedback false positive, and retro-conversations skill', () => {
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
    const repoFile = path.join(ws.repoRoot, 'feature', 'Sub.kt');
    const swarmSkill = path.join(ws.repoRoot, '.agents', 'skills', 'swarm-harder', 'SKILL.md');
    const retroConvSkill = path.join(ws.repoRoot, '.agents', 'plugins', 'skill-retro', 'skills', 'retro-conversations', 'SKILL.md');

    // 1. Subagent-only (parent + child worker, zero swarm tool calls) -> workflow='subagent', runKind='other'
    const subParent = 'aaaaaaaa-0000-4000-8000-000000000001';
    const subChild = 'aaaaaaaa-0000-4000-8000-000000000002';
    writeTranscript(ws.brainDir, subParent, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T08:00:00Z', content: 'Refactor Sub.kt via subagent' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T08:00:05Z', model: 'gemini-4-neon-high', input_tokens: 3000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }] },
    ]);
    writeTranscript(ws.brainDir, subChild, [
      { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-26T08:00:06Z', content: `sender=${subParent} role=subagent` },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T08:00:10Z', model: 'gemini-4-hydrogen-high', input_tokens: 2000, cache_read_tokens: 0, output_tokens: 40, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }] },
    ]);

    // 2. Plain /swarm ("Build feedback plugin" without feedback batch or swarm-harder) -> workflow='plain-swarm', hasFeedback=false
    const plainCoord = 'bbbbbbbb-0000-4000-8000-000000000001';
    writeTranscript(ws.brainDir, plainCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T09:00:00Z', content: '/swarm Build feedback plugin drawer' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T09:00:05Z', model: 'gemini-4-neon-high', input_tokens: 4000, cache_read_tokens: 0, output_tokens: 60, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }, { name: 'swarm', args: { action: 'add', name: 'impl' } }] },
    ]);

    // 3. True swarm-harder + retro-conversations skill -> hasRetro=true, workflow='retro+swarm-harder'
    const shCoord = 'cccccccc-0000-4000-8000-000000000001';
    writeTranscript(ws.brainDir, shCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T10:00:00Z', content: '/swarm-harder Run audit' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T10:00:05Z', model: 'gemini-4-neon-high', input_tokens: 4000, cache_read_tokens: 0, output_tokens: 60, tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }, { name: 'swarm', args: { action: 'add', name: 'arch' } }] },
    ]);

    const retroConvCoord = 'dddddddd-0000-4000-8000-000000000001';
    writeTranscript(ws.brainDir, retroConvCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T11:00:00Z', content: 'Review recent conversations' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T11:00:05Z', model: 'gemini-4-neon-high', input_tokens: 4000, cache_read_tokens: 0, output_tokens: 60, tool_calls: [{ name: 'read_file', args: { Path: retroConvSkill } }, { name: 'read_file', args: { Path: repoFile } }] },
    ]);

    store.sync();
    const { runs } = store.listRuns({ limit: 50 });
    const rSub = runs.find((r) => r.runId === subParent);
    const rPlain = runs.find((r) => r.runId === plainCoord);
    const rSh = runs.find((r) => r.runId === shCoord);
    const rRetro = runs.find((r) => r.runId === retroConvCoord);

    assert.equal(rSub.workflow, 'subagent');
    assert.equal(rSub.runKind, 'other');
    assert.equal(rPlain.workflow, 'plain-swarm');
    assert.equal(rPlain.runKind, 'swarm');
    assert.equal(rSh.workflow, 'swarm-harder');
    assert.equal(rSh.runKind, 'swarm');
    assert.equal(rRetro.workflow, 'skill-retro');
    assert.equal(rRetro.runKind, 'swarm-retro');
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('Bundle C: 6-bucket cache spikes, worker wakeup/adb-snap readKeys reset, and fs_lock_transient', () => {
  const repoRoot = path.resolve('/tmp/fake-repo');
  const codeFile = path.join(repoRoot, 'feature', 'Target.kt');
  const pngFile = path.join(repoRoot, '.design-review', 'snaps', 'after.png');
  const coordUuid = 'eeeeeeee-0000-4000-8000-000000000001';

  const lines = [
    JSON.stringify({ step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-27T10:00:00Z', content: `sender=${coordUuid} role=reviewer` }),
    // Cold start on neon-high
    JSON.stringify({
      step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:05Z',
      model: 'gemini-4-neon-high', input_tokens: 5000, cache_read_tokens: 0, output_tokens: 50,
      tool_calls: [{ name: 'read_file', args: { Path: codeFile } }, { name: 'read_file', args: { Path: pngFile } }],
    }),
    // 10s gap, same model, cacheTok === 0 -> replica_cache_miss
    JSON.stringify({
      step_index: 2, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:15Z',
      model: 'gemini-4-neon-high', input_tokens: 6000, cache_read_tokens: 0, output_tokens: 50,
      tool_calls: [{ name: 'run_command', args: { CommandLine: 'node tools/scripts/adb-snap.mjs --name after' } }],
    }),
    // 120s gap, same model, cacheTok === 0 -> wait_cache_expiry
    JSON.stringify({
      step_index: 3, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:02:15Z',
      model: 'gemini-4-neon-high', input_tokens: 7000, cache_read_tokens: 0, output_tokens: 50,
      tool_calls: [{ name: 'read_file', args: { Path: pngFile } }], // re-read PNG after adb-snap -> NOT duplicate
    }),
    // Model switch to hydrogen-high -> model_switch
    JSON.stringify({
      step_index: 4, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:02:25Z',
      model: 'gemini-4-hydrogen-high', input_tokens: 8000, cache_read_tokens: 0, output_tokens: 50,
    }),
    // Worker wakeup resets readKeys so Step 4 re-read of codeFile is NOT duplicate
    JSON.stringify({ step_index: 5, type: 'SYSTEM_MESSAGE', created_at: '2026-12-27T10:02:30Z', content: '[swarm] new board message from @impl' }),
    JSON.stringify({
      step_index: 6, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:02:35Z',
      model: 'gemini-4-hydrogen-high', input_tokens: 500, cache_read_tokens: 7500, output_tokens: 50,
      tool_calls: [{ name: 'read_file', args: { Path: codeFile } }, { name: 'edit_file', args: { Path: codeFile } }],
    }),
    JSON.stringify({
      step_index: 7, type: 'GENERIC', status: 'ERROR', created_at: '2026-12-27T10:02:36Z',
      error: 'The requested operation cannot be performed on a file with a user-mapped section open',
      content: '',
    }),
  ];

  const parsed = parseTranscriptLines(lines, { repoRoot });
  assert.deepEqual(parsed.cacheSpikes.map((c) => c.likely_cause), ['replica_cache_miss', 'wait_cache_expiry', 'model_switch']);
  assert.equal(parsed.duplicateReadCount, 0);
  assert.equal(parsed.editFailureCount, 0);
  assert.equal(parsed.toolFailures[0].category, 'fs_lock_transient');

  const lockErr = classifyGenericStepError({ status: 'ERROR' }, 'edit_file', 'ERROR_USER_MAPPED_FILE', { maxLen: 140 });
  assert.equal(lockErr.category, 'fs_lock_transient');
  assert.equal(lockErr.isEditFail, false);
});

test('Bundle C: legacy schemaVersion self-eval recovery, null fixRounds excluded from avgFixRounds, family pricing, and in-flight exclusion', () => {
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
    // 1. Legacy self-eval with schemaVersion + conversationId + PASS WITH NITS + integer planReviewCatches
    const legacyId = 'ffffffff-0000-4000-8000-000000000001';
    const seDir = path.join(ws.brainDir, legacyId, 'scratch');
    fs.mkdirSync(seDir, { recursive: true });
    fs.writeFileSync(
      path.join(seDir, 'self-eval.json'),
      JSON.stringify({
        schemaVersion: 'swarm-self-eval/v1',
        conversationId: legacyId,
        workflow: 'feedback-batch+swarm-harder',
        finalVerdict: 'PASS WITH NITS',
        planReviewCatches: 3,
        fixRounds: 2,
        commentCount: 4,
      }),
      'utf8',
    );
    const seRes = readSelfEval(path.join(ws.brainDir, legacyId));
    assert.ok(seRes);
    assert.equal(seRes.data.schema, 'swarm-self-eval/v1');
    assert.equal(seRes.data.coordinatorId, legacyId);
    assert.equal(seRes.data.finalVerdict, 'PASS_WITH_NITS');
    assert.equal(seRes.data.planReviewCatchesCount, 3);
    assert.deepEqual(seRes.data.planReviewCatches, []);

    // 2. Pricing family fallback & unpricedTokenPct
    const pricing = loadOrInitPricing(path.join(ws.pluginDataDir, 'pricing.json'));
    const cost = computeCostFromModels(
      {
        'gemini-4-hydrogen-tiered-high': { turns: 1, uncachedInput: 1_000_000, cacheRead: 0, output: 0 },
        'unpriced-x': { turns: 1, uncachedInput: 1_000_000, cacheRead: 0, output: 0 },
      },
      pricing,
    );
    assert.equal(cost.estimatedCost, 1.25);
    assert.deepEqual(cost.unpricedModels, ['unpriced-x']);
    assert.equal(cost.unpricedTokenPct, 50);

    // 3. Seed legacyId (fixRounds=2) + missing-self-eval run (fixRounds=null) + in-flight run (turns<=2, recent endedAt)
    const repoFile = path.join(ws.repoRoot, 'feature', 'A.kt');
    writeTranscript(ws.brainDir, legacyId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T10:00:00Z', content: '/swarm-harder Fix layout' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T10:00:10Z', model: 'gemini-4-hydrogen-tiered-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: repoFile } }] },
    ]);
    const noSeId = 'ffffffff-0000-4000-8000-000000000002';
    writeTranscript(ws.brainDir, noSeId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-27T10:00:00Z', content: '/swarm-harder No self eval' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: repoFile } }] },
    ]);
    const inFlightId = 'ffffffff-0000-4000-8000-000000000003';
    writeTranscript(ws.brainDir, inFlightId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T10:00:00Z', content: '/swarm-harder Active run' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T10:01:00Z', model: 'gemini-4-hydrogen-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: repoFile } }] },
    ]);

    store.sync();
    const list = store.listRuns();
    const rLegacy = list.runs.find((r) => r.runId === legacyId);
    const rNoSe = list.runs.find((r) => r.runId === noSeId);
    const rInFlight = list.runs.find((r) => r.runId === inFlightId);

    assert.equal(rLegacy.fixRounds, 2);
    assert.equal(rLegacy.batchSummary.commentCount, 4);
    assert.equal(rLegacy.batchSummary.source, 'self_eval');
    assert.equal(rNoSe.fixRounds, null);

    const nowMs = Date.parse('2026-12-28T10:05:00Z');
    assert.equal(isInFlightRun(rInFlight, nowMs), true);
    assert.equal(isInFlightRun(rNoSe, nowMs), false);

    const analytics = createAnalytics(store);
    const trends = analytics.computeTrends({ nowMs });
    assert.equal(trends.totalEligibleRuns, 2); // inFlightId excluded
    assert.deepEqual(trends.unpricedModels, []); // hydrogen-tiered priced by family fallback

    const cmp = analytics.compareCohorts({ cutoffDate: '2026-12-25', nowMs });
    // avgFixRounds averages ONLY rLegacy (2) and ignores rNoSe (null) -> 2, NOT 1
    assert.equal(cmp.after.avgFixRounds, 2);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('Bugs 1-4 regressions and v6 -> v7 non-force auto-reindex migration', () => {
  const ws = createTempWorkspace();
  const dbPath = path.join(ws.pluginDataDir, 'index.sqlite');
  const repoFile = path.join(ws.repoRoot, 'feature', 'BugFix.kt');

  // Seed a v6 DB (extractor_version = 7, missing called_retro_mcp) to test non-force auto-reindex
  const v6Db = new DatabaseSync(dbPath);
  v6Db.exec(`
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
      spurious_wakeup_turns INTEGER NOT NULL DEFAULT 0, fan_in_wait_turns INTEGER NOT NULL DEFAULT 0,
      truncated_step_count INTEGER NOT NULL DEFAULT 0,
      models_json TEXT NOT NULL DEFAULT '{}', skills_json TEXT NOT NULL DEFAULT '[]',
      self_eval_json TEXT, batch_meta_json TEXT, metadata_source TEXT NOT NULL DEFAULT 'disk',
      transcript_mtime_ms REAL NOT NULL DEFAULT 0, transcript_size INTEGER NOT NULL DEFAULT 0, self_eval_mtime_ms REAL NOT NULL DEFAULT 0,
      extractor_version INTEGER NOT NULL DEFAULT 7, indexed_at TEXT NOT NULL,
      prompt_title TEXT, has_feedback INTEGER NOT NULL DEFAULT 0, has_swarm_harder INTEGER NOT NULL DEFAULT 0,
      has_retro INTEGER NOT NULL DEFAULT 0, service_parent_id TEXT, service_root_id TEXT,
      called_swarm_tool INTEGER NOT NULL DEFAULT 0, tool_error_count INTEGER NOT NULL DEFAULT 0,
      skill_version TEXT
    );
    CREATE TABLE run_annotations (
      run_id TEXT PRIMARY KEY, tags_json TEXT NOT NULL DEFAULT '[]', baseline_label TEXT, outcome TEXT, notes TEXT,
      reviewed_at TEXT, normal_retro_at TEXT, deep_retro_at TEXT, excluded INTEGER NOT NULL DEFAULT 0,
      force_include INTEGER NOT NULL DEFAULT 0, normal_override TEXT, deep_override TEXT, updated_at TEXT NOT NULL
    );
    CREATE TABLE sync_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
  `);
  v6Db.prepare("INSERT INTO sync_meta (key, value) VALUES ('schema_version', '6')").run();

  // Bug 1 (d3c1e203): upgrade-note prompt mentioning "deep retro" inside first 400 chars + zero retro_* MCP calls + selfEval.workflow='swarm-harder'
  const upgradeCoord = '99999999-0000-4000-8000-000000000001';
  const upgradePrompt = '/swarm-harder Apply workflow upgrades: fix deep retro prompt handling and plugin skills';
  writeTranscript(ws.brainDir, upgradeCoord, [
    { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T09:00:00Z', content: upgradePrompt },
    { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T09:00:05Z', model: 'gemini-4-neon-high', input_tokens: 3000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }, { name: 'swarm', args: { action: 'add', name: 'impl' } }] },
  ]);
  writeSelfEval(ws.brainDir, upgradeCoord, { title: 'Workflow Upgrades', workflow: 'swarm-harder' });
  const tStat = fs.statSync(path.join(ws.brainDir, upgradeCoord, '.system_generated', 'logs', 'transcript.jsonl'));
  const seStat = fs.statSync(path.join(ws.brainDir, upgradeCoord, 'scratch', 'self-eval.json'));
  v6Db.prepare(
    `INSERT INTO conversations (id, root_id, role, is_repo_match, workflow, extractor_version, transcript_mtime_ms, transcript_size, self_eval_mtime_ms, indexed_at, has_retro, has_swarm_harder, called_swarm_tool)
     VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)`,
  ).run(upgradeCoord, upgradeCoord, 'coordinator', 1, 'retro+swarm-harder', 7, tStat.mtimeMs, tStat.size, seStat.mtimeMs, '2026-12-28T09:01:00Z', 1, 1, 1);
  v6Db.close();

  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    // Verify v6 -> v7 schema migration added called_retro_mcp
    const cols = store.db.prepare('PRAGMA table_info(conversations)').all().map((c) => c.name);
    assert.ok(cols.includes('called_retro_mcp'));
    assert.equal(store.db.prepare("SELECT value FROM sync_meta WHERE key = 'schema_version'").get().value, '7');

    // (1a) Direct parseTranscriptLines check: "deep retro" past char 400 -> hasRetro === false
    const longUpgrade = `${'/swarm-harder Upgrade skills\n'.padEnd(420, 'x')} also support deep retro prompt formatting`;
    const parsedLong = parseTranscriptLines([
      JSON.stringify({ step_index: 0, type: 'USER_INPUT', content: longUpgrade }),
      JSON.stringify({ step_index: 1, type: 'PLANNER_RESPONSE', model: 'gemini-4-neon-high', tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }] }),
    ]);
    assert.equal(parsedLong.hasRetro, false);

    // (1c) Swarm whose selfEval.workflow='swarm-harder' BUT actually called retro_inspect_run -> swarm-retro
    const actualRetroCoord = '99999999-0000-4000-8000-000000000002';
    writeTranscript(ws.brainDir, actualRetroCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T10:00:00Z', content: '/swarm-harder Audit run' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T10:00:05Z', model: 'gemini-4-neon-high', input_tokens: 2000, cache_read_tokens: 0, output_tokens: 40, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }, { name: 'swarm', args: { action: 'add', name: 'arch' } }, { name: 'mcp_skill-retro_skill-retro_retro_inspect_run', args: { runId: 'abc' } }] },
    ]);
    writeSelfEval(ws.brainDir, actualRetroCoord, { title: 'Actual Retro', workflow: 'swarm-harder' });

    // (2 & 3) Bug 2 (worker spawning scouts stays role='worker') + Bug 3 (sandbox_denied + hook_denied without inflating toolErrorCount)
    const bug23Coord = '99999999-0000-4000-8000-000000000003';
    const bug23Worker = '99999999-0000-4000-8000-000000000004';
    writeTranscript(ws.brainDir, bug23Coord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T11:00:00Z', content: '/swarm-harder Fix bugs' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T11:00:05Z', model: 'gemini-4-neon-high', input_tokens: 2000, cache_read_tokens: 0, output_tokens: 40, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }, { name: 'swarm', args: { action: 'add', name: 'architect' } }] },
    ]);
    writeTranscript(ws.brainDir, bug23Worker, [
      { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-28T11:00:06Z', content: `sender=${bug23Coord} role=architect` },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T11:00:10Z', model: 'gemini-4-neon-high', input_tokens: 2000, cache_read_tokens: 0, output_tokens: 40, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'scout-1' } }, { name: 'run_command', args: { CommandLine: 'node tools/scripts/gradle.mjs' } }, { name: 'run_command', args: { CommandLine: 'git add .' } }] },
      { step_index: 2, type: 'GENERIC', created_at: '2026-12-28T11:00:11Z', content: 'added scout-1' },
      { step_index: 3, type: 'GENERIC', status: 'ERROR', created_at: '2026-12-28T11:00:12Z', content: 'permission check failed for unsandboxed "node tools/scripts/gradle.mjs"' },
      { step_index: 4, type: 'GENERIC', status: 'ERROR', created_at: '2026-12-28T11:00:13Z', content: 'tool call denied by pre-tool hook: Blocked staging protected path' },
    ]);

    // Non-force sync must auto-reindex stale extractor_version=7 upgradeCoord without { force: true }
    const syncRes = store.sync();
    assert.ok(syncRes.updated >= 4);
    const staleRow = store.db.prepare('SELECT extractor_version, called_retro_mcp FROM conversations WHERE id = ?').get(upgradeCoord);
    assert.equal(staleRow.extractor_version, EXTRACTOR_VERSION);
    assert.equal(staleRow.called_retro_mcp, 0);

    const runs = store.listRuns({ limit: 50 }).runs;
    const rUpgrade = runs.find((r) => r.runId === upgradeCoord);
    assert.equal(rUpgrade.runKind, 'swarm');
    assert.equal(rUpgrade.workflow, 'swarm-harder');

    const rActualRetro = runs.find((r) => r.runId === actualRetroCoord);
    assert.equal(rActualRetro.runKind, 'swarm-retro');

    const d23 = store.inspectRun(bug23Coord);
    assert.equal(d23.agents.find((a) => a.id === bug23Coord).role, 'coordinator');
    assert.equal(d23.agents.find((a) => a.id === bug23Worker).role, 'worker');
    assert.equal(d23.run.sandboxDenialCount, 1);
    assert.equal(d23.run.toolErrorCount, 0);
    assert.deepEqual(d23.failureCountsByCategory, { sandbox_denied: 1, hook_denied: 1 });

    // (4) Bug 4: prepareRetroPrompt (quick & deep) + fetchTranscriptSlice sandbox ENOENT hint
    const analytics = createAnalytics(store);
    const quickPrompt = prepareRetroPrompt(store, analytics, { mode: 'quick' }).prompt;
    const deepPrompt = prepareRetroPrompt(store, analytics, { mode: 'deep' }).prompt;
    const comparePrompt = prepareRetroPrompt(store, analytics, { mode: 'compare', cutoffDate: '2026-12-24' }).prompt;
    for (const pText of [quickPrompt, deepPrompt, comparePrompt]) {
      assert.match(pText, /retro_sync\(\{\}\)/);
      assert.match(pText, /retro_fetch_slice/);
      assert.match(pText, /<scratchDir>\\slices\.json/);
      assert.match(pText, /outputPath/);
      assert.match(pText, /requests/);
      assert.match(pText, /retro-judgement/);
      assert.match(pText, /retro-test-roi/);
      assert.match(pText, /\[Judgement Tuning\]/);
      assert.match(pText, /VCS-commit-able/);
      assert.match(pText, /Prior-Learning Contradictions/);
      assert.match(pText, /plan\.md/);
      assert.match(pText, /inspect <id> --json/);
      assert.match(pText, /write_file/);
      assert.doesNotMatch(pText, /before calling any tools/);
      assert.doesNotMatch(pText, /needing raw slices/);
    }
    assert.match(deepPrompt, /Deep Retro: \*\*always\*\* spawn both `retro-judgement` and `retro-test-roi`/);
    assert.match(quickPrompt, /Normal Retro smart-trigger: auto-spawn `retro-judgement`.*auto-spawn `retro-test-roi`/);
    assert.throws(
      () => fetchTranscriptSlice({ brainDir: ws.brainDir, conversationId: 'missing-conv-1234', stepIndex: 0 }),
      (err) => err?.code === 'ENOENT' && /coordinator MCP retro_fetch_slice/.test(err.message),
    );
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('sandbox_expected_retry reclassifies expected Rule-1 retries while keeping real denials and failed retries', () => {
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
    const coordId = 'abababab-0000-4000-8000-000000000001';
    const repoFile = path.join(ws.repoRoot, 'feature', 'Retry.kt');
    writeTranscript(ws.brainDir, coordId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T10:00:00Z', content: '/swarm-harder Test retries' },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-28T10:00:05Z',
        model: 'gemini-4-hydrogen-high',
        input_tokens: 2000,
        cache_read_tokens: 0,
        output_tokens: 50,
        tool_calls: [
          { name: 'read_file', args: { Path: repoFile } },
          { name: 'swarm', args: { action: 'add', name: 'impl' } },
          { name: 'run_command', args: { CommandLine: 'git commit -m "ok"', BypassSandbox: false } },
          { name: 'run_command', args: { CommandLine: 'git commit -m "ok"', BypassSandbox: true } },
          { name: 'run_command', args: { CommandLine: 'node tools/scripts/gradle.mjs :app:test', BypassSandbox: false } },
          { name: 'run_command', args: { CommandLine: 'node tools/scripts/gradle.mjs :app:test', BypassSandbox: true } },
          { name: 'run_command', args: { CommandLine: 'node tools/scripts/restart-mcp.mjs', BypassSandbox: false } },
          { name: 'run_command', args: { CommandLine: 'node tools/scripts/restart-mcp.mjs', BypassSandbox: true } },
          { name: 'run_command', args: { CommandLine: 'dir C:\\Users\\x\\scratch', BypassSandbox: false } },
          { name: 'run_command', args: { CommandLine: 'dir C:\\Users\\x\\scratch', BypassSandbox: true } },
          { name: 'run_command', args: { CommandLine: 'git add file.txt', BypassSandbox: false } },
          { name: 'run_command', args: { CommandLine: 'git add file.txt', BypassSandbox: true } },
        ],
      },
      { step_index: 2, type: 'GENERIC', created_at: '2026-12-28T10:00:06Z', content: 'read ok' },
      { step_index: 3, type: 'GENERIC', created_at: '2026-12-28T10:00:07Z', content: 'added impl' },
      { step_index: 4, type: 'GENERIC', created_at: '2026-12-28T10:00:08Z', exit_code: 1, content: "fatal: Unable to create '.git/index.lock': Permission denied" },
      { step_index: 5, type: 'GENERIC', created_at: '2026-12-28T10:00:09Z', exit_code: 0, content: '[main abc] ok' },
      {
        step_index: 6,
        type: 'GENERIC',
        created_at: '2026-12-28T10:00:10Z',
        exit_code: 1,
        content: 'Exception in thread "main" java.io.FileNotFoundException: C:\\Users\\u\\.gradle\\wrapper\\dists\\gradle-9.4.1-bin\\abc1234567890123456789012345678901234567890\\gradle-9.4.1-bin.zip.lck (Access is denied)',
      },
      { step_index: 7, type: 'GENERIC', created_at: '2026-12-28T10:00:11Z', exit_code: 0, content: 'BUILD SUCCESSFUL' },
      {
        step_index: 8,
        type: 'GENERIC',
        created_at: '2026-12-28T10:00:12Z',
        exit_code: 1,
        content: '[restart-mcp] FAIL skill-retro_skill-retro: fetch failed\n[restart-mcp] Hint: Loopback HTTP to ANTIGRAVITY_LS_ADDRESS timed out or was refused. On Windows inside the terminal sandbox, retry the exact same command with BypassSandbox: true.',
      },
      { step_index: 9, type: 'GENERIC', created_at: '2026-12-28T10:00:13Z', exit_code: 0, content: '[restart-mcp] OK skill-retro' },
      // Coordinator-scratch EPERM must stay sandbox_denied even with BypassSandbox retry
      { step_index: 10, type: 'GENERIC', created_at: '2026-12-28T10:00:14Z', exit_code: 1, content: 'EPERM: operation not permitted, mkdir C:\\Users\\u\\.gemini\\antigravity\\brain\\coord\\scratch\\out' },
      { step_index: 11, type: 'GENERIC', created_at: '2026-12-28T10:00:15Z', exit_code: 0, content: 'ok' },
      // .git/index.lock followed by ERROR retry (exit_code: null) must stay sandbox_denied
      { step_index: 12, type: 'GENERIC', created_at: '2026-12-28T10:00:16Z', exit_code: 1, content: "fatal: Unable to create '.git/index.lock': Permission denied" },
      { step_index: 13, type: 'GENERIC', status: 'ERROR', created_at: '2026-12-28T10:00:17Z', content: 'Permission check timed out' },
    ]);

    store.sync();
    const detail = store.inspectRun(coordId);
    assert.equal(detail.expectedSandboxRetryCount, 3);
    assert.equal(detail.run.sandboxDenialCount, 2);
    assert.equal(detail.run.failedCommandCount, 2);
    assert.deepEqual(detail.failureCountsByCategory, { sandbox_denied: 2 });
    assert.equal(detail.topFailures.length, 2);

    const trends = createAnalytics(store).computeTrends();
    assert.equal(trends.failurePareto.length, 1);
    assert.equal(trends.failurePareto[0].category, 'sandbox_denied');
    assert.equal(trends.failurePareto[0].count, 2);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('Q1: swarm-retro runs never inherit batchId, batchMeta, or feedbackBatchRoi from briefs citing a batch', () => {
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
    const realBatchId = 'batch_1735000010_cafe01';
    writeBatchJson(ws.batchesDir, realBatchId, {
      title: 'Real Feedback Batch',
      commentCount: 2,
      comments: [{ uid: 'c1', routeName: 'gg_route:TodayHub' }, { uid: 'c2', routeName: 'History' }],
    });

    const fbCoord = '12121212-0000-4000-8000-000000000001';
    const repoFile = path.join(ws.repoRoot, 'feature', 'TodayScreen.kt');
    writeTranscript(ws.brainDir, fbCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T08:00:00Z', content: `/swarm-harder Address ${realBatchId}` },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-28T08:00:10Z',
        model: 'gemini-4-neon-high',
        input_tokens: 4000,
        cache_read_tokens: 0,
        output_tokens: 100,
        tool_calls: [{ name: 'read_file', args: { Path: repoFile } }, { name: 'swarm', args: { action: 'add', name: 'impl' } }],
      },
    ]);
    writeSelfEval(ws.brainDir, fbCoord, {
      capturedAt: '2026-12-28T08:05:00Z',
      workflow: 'feedback-batch+swarm-harder',
      batchId: realBatchId,
      title: 'Real Feedback Fix',
    });

    const retroCoord = '34343434-0000-4000-8000-000000000001';
    const retroWorker = '34343434-0000-4000-8000-000000000002';
    writeTranscript(ws.brainDir, retroCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T09:00:00Z', content: `Quick Skill Retro reviewing ${realBatchId}` },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-28T09:00:10Z',
        model: 'gemini-4-neon-high',
        input_tokens: 5000,
        cache_read_tokens: 0,
        output_tokens: 120,
        tool_calls: [{ name: 'read_file', args: { Path: repoFile } }, { name: 'swarm', args: { action: 'add', name: 'architect' } }],
      },
    ]);
    writeTranscript(ws.brainDir, retroWorker, [
      { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-28T09:00:15Z', content: `sender=${retroCoord} role=architect brief="Audit ${realBatchId}"` },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-28T09:00:25Z',
        model: 'gemini-4-neon-high',
        input_tokens: 6000,
        cache_read_tokens: 0,
        output_tokens: 150,
        tool_calls: [{ name: 'mcp_skill-retro_skill-retro_retro_inspect_run', args: { runId: fbCoord } }],
      },
    ]);
    writeSelfEval(ws.brainDir, retroCoord, {
      capturedAt: '2026-12-28T09:05:00Z',
      workflow: 'retro+swarm-harder',
      commentCount: 2,
      title: 'Quick Skill Retro',
    });

    const syncRes = store.sync();
    assert.equal(syncRes.batchesJoined, 1);
    assert.equal(store.getSyncStatus().batchesJoined, 1);

    const list = store.listRuns();
    const retroRun = list.runs.find((r) => r.runId === retroCoord);
    assert.equal(retroRun.runKind, 'swarm-retro');
    assert.equal(retroRun.batchId, null);
    assert.equal(retroRun.batchSummary, null);

    const inspected = store.inspectRun(retroCoord);
    assert.equal(inspected.batch, null);

    for (const id of [retroCoord, retroWorker]) {
      const row = store.db.prepare('SELECT batch_id, batch_meta_json, has_feedback FROM conversations WHERE id = ?').get(id);
      assert.equal(row.batch_id, null);
      assert.equal(row.batch_meta_json, null);
      assert.equal(row.has_feedback, 0);
    }

    const trends = createAnalytics(store).computeTrends();
    assert.equal(trends.feedbackBatchRoi.batchRuns, 1);
    assert.equal(trends.feedbackBatchRoi.totalComments, 2);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('Q2: preview-snap.mjs android binary spawn denial followed by BypassSandbox RUNNING retry reclassifies to sandbox_expected_retry', () => {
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
    const previewCoord = '56565656-0000-4000-8000-000000000001';
    const repoFile = path.join(ws.repoRoot, 'feature', 'Preview.kt');
    writeTranscript(ws.brainDir, previewCoord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T11:00:00Z', content: '/swarm-harder Snap preview' },
      {
        step_index: 1,
        type: 'PLANNER_RESPONSE',
        created_at: '2026-12-28T11:00:05Z',
        model: 'gemini-4-hydrogen-high',
        input_tokens: 2000,
        cache_read_tokens: 0,
        output_tokens: 50,
        tool_calls: [
          { name: 'read_file', args: { Path: repoFile } },
          { name: 'swarm', args: { action: 'add', name: 'impl' } },
          { name: 'run_command', args: { CommandLine: 'node tools/scripts/preview-snap.mjs --route TodayHub', BypassSandbox: false } },
          { name: 'run_command', args: { CommandLine: 'node tools/scripts/preview-snap.mjs --route TodayHub', BypassSandbox: true } },
        ],
      },
      { step_index: 2, type: 'GENERIC', created_at: '2026-12-28T11:00:06Z', content: 'read ok' },
      { step_index: 3, type: 'GENERIC', created_at: '2026-12-28T11:00:07Z', content: 'added impl' },
      {
        step_index: 4,
        type: 'GENERIC',
        created_at: '2026-12-28T11:00:08Z',
        exit_code: 1,
        content: '[preview-snap] Error: android preview render failed (1): Error: Failed to spawn android binary\nCaused by:\n    Access is denied. (os error 5)',
      },
      {
        step_index: 5,
        type: 'GENERIC',
        status: 'RUNNING',
        created_at: '2026-12-28T11:00:09Z',
        content: 'Background task started: cmd-123',
      },
    ]);

    store.sync();
    const detail = store.inspectRun(previewCoord);
    assert.equal(detail.run.sandboxDenialCount, 0);
    assert.equal(detail.run.failedCommandCount, 0);
    assert.equal(detail.expectedSandboxRetryCount, 1);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('multi-turn isInFlightRun exclusion and onlySinceLastDeep strict analytics scoping', () => {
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
    const repoFile = path.join(ws.repoRoot, 'feature', 'M.kt');
    // 1. Multi-turn (18 turns) in-flight run ended 2 minutes before nowMs, no self-eval, no verdict
    const multiInFlight = 'cdcdcdcd-0000-4000-8000-000000000001';
    const steps = [{ step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T10:00:00Z', content: '/swarm-harder Multi-turn live run' }];
    for (let t = 1; t <= 18; t += 1) {
      const mm = String(t).padStart(2, '0');
      steps.push({
        step_index: t,
        type: 'PLANNER_RESPONSE',
        created_at: `2026-12-28T10:00:${mm}Z`,
        model: 'gemini-4-hydrogen-high',
        input_tokens: 1000,
        cache_read_tokens: 0,
        output_tokens: 20,
        tool_calls: t === 1 ? [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: repoFile } }] : [],
      });
    }
    writeTranscript(ws.brainDir, multiInFlight, steps);

    // 2. Completed run A (already deep-retroed, BUT normalOverride='include')
    const deepDoneId = 'cdcdcdcd-0000-4000-8000-000000000002';
    writeTranscript(ws.brainDir, deepDoneId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-27T09:00:00Z', content: '/swarm-harder Deep done' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T09:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: repoFile } }, { name: 'edit_file', args: { Path: repoFile } }] },
      { step_index: 2, type: 'GENERIC', created_at: '2026-12-27T09:00:11Z', content: 'added' },
      { step_index: 3, type: 'GENERIC', created_at: '2026-12-27T09:00:12Z', content: 'ok' },
      { step_index: 4, type: 'GENERIC', created_at: '2026-12-27T09:00:13Z', content: 'Target not found in file' },
    ]);
    writeSelfEval(ws.brainDir, deepDoneId, { title: 'Deep Done Run', skillVersion: '111aaaa' });

    // 3. Completed run B (un-deep-retroed)
    const freshDoneId = 'cdcdcdcd-0000-4000-8000-000000000003';
    writeTranscript(ws.brainDir, freshDoneId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T09:00:00Z', content: '/swarm-harder Fresh done' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T09:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: repoFile } }] },
    ]);
    writeSelfEval(ws.brainDir, freshDoneId, { title: 'Fresh Done Run', skillVersion: '222bbbb' });

    store.sync();
    store.annotateRun({ runId: deepDoneId, retroKind: 'deep', markDeepRetro: true, normalOverride: 'include' });

    const nowMs = Date.parse('2026-12-28T10:02:00Z');
    const deepEligible = store.listRuns({ deepEligibleOnly: true, nowMs });
    assert.equal(deepEligible.runs.some((r) => r.runId === multiInFlight), false);
    assert.equal(store.getActionCounts({ nowMs }).deepRuns, 2);

    const analytics = createAnalytics(store);
    const allTrends = analytics.computeTrends({ nowMs });
    assert.equal(allTrends.totalEligibleRuns, 2);

    const cmp = analytics.compareCohorts({ cutoffDate: '2026-12-28', nowMs });
    assert.equal(cmp.before.runs, 1);
    assert.equal(cmp.after.runs, 1); // multiInFlight excluded

    // onlySinceLastDeep excludes deepDoneId (even with normalOverride='include')
    const sinceDeepTrends = analytics.computeTrends({ onlySinceLastDeep: true, nowMs });
    assert.equal(sinceDeepTrends.totalEligibleRuns, 1);
    assert.equal(sinceDeepTrends.failurePareto.length, 0);
    assert.deepEqual(sinceDeepTrends.skillVersionBreakdown.map((sv) => sv.skillVersion), ['222bbbb']);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('normalizeSelfEval and rollupLiveGroup preserve optional Step 3 verify rework metrics and default legacy runs to null', () => {
  const legacy = normalizeSelfEval({ schema: 'swarm-self-eval/v1', finalVerdict: 'PASS' });
  assert.equal('verifyGradleRuns' in legacy, false);
  assert.equal('verifyFixFilesCount' in legacy, false);
  assert.equal('fixerSpawned' in legacy, false);

  const enriched = normalizeSelfEval({
    schema: 'swarm-self-eval/v1',
    finalVerdict: 'PASS',
    verifyGradleRuns: 3.9,
    verifyFixFilesCount: -2,
    fixerSpawned: 1,
  });
  assert.equal(enriched.verifyGradleRuns, 3);
  assert.equal(enriched.verifyFixFilesCount, 0);
  assert.equal(enriched.fixerSpawned, true);

  const ws = createTempWorkspace();
  try {
    const pricing = loadOrInitPricing(path.join(ws.pluginDataDir, 'pricing.json'));
    const baseMember = {
      id: 'coord-1',
      root_id: 'coord-1',
      role: 'coordinator',
      is_repo_match: 1,
      workflow: 'swarm-harder',
      started_at: '2026-12-28T10:00:00Z',
      ended_at: '2026-12-28T10:05:00Z',
      turns: 3,
      steps: 6,
      uncached_input_tokens: 1000,
      cache_read_tokens: 500,
      output_tokens: 100,
      peak_context_tokens: 1500,
      active_sec: 30,
      active_intervals_json: '[]',
      non_cold_spikes: 0,
      failed_command_count: 0,
      models_json: '{}',
      skills_json: '[]',
    };
    const legacyRow = rollupLiveGroup('coord-1', [{ ...baseMember, self_eval_json: JSON.stringify(legacy) }], { pricing });
    assert.equal(legacyRow.verifyGradleRuns, null);
    assert.equal(legacyRow.verifyFixFilesCount, null);
    assert.equal(legacyRow.fixerSpawned, null);

    const enrichedRow = rollupLiveGroup('coord-1', [{ ...baseMember, self_eval_json: JSON.stringify(enriched) }], { pricing });
    assert.equal(enrichedRow.verifyGradleRuns, 3);
    assert.equal(enrichedRow.verifyFixFilesCount, 0);
    assert.equal(enrichedRow.fixerSpawned, true);
  } finally {
    ws.cleanup();
  }
});
