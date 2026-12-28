import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import { categorizeExitError } from '../lib/failure-classifier.mjs';
import { parseTranscriptLines } from '../lib/transcript-parser.mjs';
import { createIndexStore } from '../lib/index-store.mjs';
import { createAnalytics } from '../lib/analytics.mjs';
import { prepareRetroPrompt } from '../lib/prompt-builder.mjs';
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
