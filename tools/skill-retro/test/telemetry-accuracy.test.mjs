import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { categorizeExitError, classifyGenericStepError } from '../lib/failure-classifier.mjs';
import { parseTranscriptLines } from '../lib/transcript-parser.mjs';
import { createIndexStore } from '../lib/index-store.mjs';
import { createAnalytics, isInFlightRun } from '../lib/analytics.mjs';
import { prepareRetroPrompt } from '../lib/prompt-builder.mjs';
import { computeCostFromModels, loadOrInitPricing } from '../lib/pricing.mjs';
import { readSelfEval } from '../lib/self-eval-reader.mjs';
import { createTempWorkspace, writeSelfEval, writeTranscript } from './fixtures.mjs';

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
