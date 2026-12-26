import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import { parseTranscriptFile, parseTranscriptLines, unwrapArg } from '../lib/transcript-parser.mjs';
import { createTempWorkspace, writeTranscript } from './fixtures.mjs';

test('unwrapArg decodes JSON-encoded stringified arguments and falls back cleanly', () => {
  assert.equal(unwrapArg('"C:\\\\repo\\\\SKILL.md"'), 'C:\\repo\\SKILL.md');
  assert.deepEqual(unwrapArg('{"Path":"a.kt"}'), { Path: 'a.kt' });
  assert.deepEqual(unwrapArg('[1,2]'), [1, 2]);
  assert.equal(unwrapArg('plain/path.kt'), 'plain/path.kt');
  assert.equal(unwrapArg('"{bad json'), '"{bad json');
});

test('parseTranscriptLines extracts spikes, tool failures, strict edit_fail gating, wakeups, and intervals', () => {
  const repoRoot = path.resolve('/tmp/fake-repo');
  const appDataDir = path.resolve('/tmp/fake-appdata');
  const skillPath = path.join(repoRoot, '.agents', 'skills', 'swarm-harder', 'SKILL.md');
  const codePath = path.join(repoRoot, 'feature', 'Home.kt');
  const coordUuid = 'aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee';

  const lines = [
    JSON.stringify({
      step_index: 0,
      type: 'SYSTEM_MESSAGE',
      created_at: '2026-12-24T10:00:00Z',
      content: `sender=${coordUuid} batch_1735000000_cafe12`,
    }),
    // Turn 1: cold start + duplicate read_file + skill load
    JSON.stringify({
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-24T10:00:10Z',
      model: 'gemini-4-hydrogen-high',
      input_tokens: 10000,
      cache_read_tokens: 0,
      output_tokens: 200,
      tool_calls: [
        { name: 'read_file', args: { Path: JSON.stringify(skillPath), StartLine: 1, EndLine: 50 } },
        { name: 'read_file', args: { Path: skillPath.replace(/\\/g, '/'), StartLine: 1, EndLine: 50 } },
        { name: 'read_file', args: { Path: codePath } },
        { name: 'edit_file', args: { Path: codePath } },
        { name: 'run_command', args: { CommandLine: 'npm test' } },
      ],
    }),
    JSON.stringify({ step_index: 2, type: 'GENERIC', created_at: '2026-12-24T10:00:12Z', content: 'skill body' }),
    JSON.stringify({ step_index: 3, type: 'GENERIC', created_at: '2026-12-24T10:00:13Z', content: 'skill body' }),
    // read_file returning source code that mentions "Error: Target not found" must NOT trigger edit_fail
    JSON.stringify({
      step_index: 4,
      type: 'GENERIC',
      created_at: '2026-12-24T10:00:14Z',
      content: 'Error: Target not found inside sample source text',
      truncated_fields: ['content'],
    }),
    // Actual edit_file failure
    JSON.stringify({
      step_index: 5,
      type: 'GENERIC',
      created_at: '2026-12-24T10:00:15Z',
      content: `Created At: 2026-12-24T10:00:15Z\nTarget not found in file ${codePath}`,
    }),
    // Sandbox denied command error + path sanitization
    JSON.stringify({
      step_index: 6,
      type: 'GENERIC',
      created_at: '2026-12-24T10:00:20Z',
      exit_code: 1,
      content: `EPERM: Access denied at C:\\Users\\ExampleUser\\secret\\file.txt inside ${repoRoot}`,
    }),
    // API error followed by non-cold zero-cache retry spike
    JSON.stringify({
      step_index: 7,
      type: 'ERROR_MESSAGE',
      created_at: '2026-12-24T10:00:30Z',
      error_code: 4,
      error: 'API error: transient stream reset',
    }),
    JSON.stringify({
      step_index: 8,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-24T10:00:35Z',
      model: 'gemini-4-hydrogen-high',
      input_tokens: 14000,
      cache_read_tokens: 0,
      output_tokens: 50,
      tool_calls: [{ name: 'run_command', args: { CommandLine: 'gradle test' } }],
    }),
    JSON.stringify({
      step_index: 9,
      type: 'GENERIC',
      created_at: '2026-12-24T10:00:40Z',
      status: 'CANCELLED',
      content: 'Command cancelled',
    }),
    // Idle gap (> 300s) + board wakeup that only calls read_board + swarm_wait -> spuriousWakeupTurns = 1
    JSON.stringify({
      step_index: 10,
      type: 'SYSTEM_MESSAGE',
      created_at: '2026-12-24T10:07:00Z',
      content: '[swarm] new board message from @coordinator',
    }),
    JSON.stringify({
      step_index: 11,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-24T10:07:05Z',
      model: 'gemini-4-hydrogen-high',
      input_tokens: 16000,
      cache_read_tokens: 0,
      output_tokens: 40,
      tool_calls: [{ name: 'read_board', args: {} }, { name: 'swarm_wait', args: { since: 3 } }],
    }),
    // Partial trailing line (active conversation) should be tolerated cleanly
    '{"step_index":12,"type":"PLANNER_RESPO',
  ];

  const parsed = parseTranscriptLines(lines, { repoRoot, appDataDir });
  assert.equal(parsed.role, 'worker');
  assert.equal(parsed.parentId, coordUuid);
  assert.equal(parsed.batchId, 'batch_1735000000_cafe12');
  assert.equal(parsed.workflow, 'feedback-batch+swarm-harder');
  assert.equal(parsed.turns, 3);
  assert.equal(parsed.steps, 12);
  assert.equal(parsed.coldStartTokens, 10000);
  assert.equal(parsed.nonColdSpikes, 2);
  assert.equal(parsed.nonColdSpikeTokens, 30000);
  assert.equal(parsed.cacheSpikes[0].likely_cause, 'api_error_retry');
  assert.equal(parsed.cacheSpikes[1].likely_cause, 'idle_gap');
  assert.equal(parsed.duplicateReadCount, 1);
  assert.equal(parsed.truncatedStepCount, 1);
  assert.equal(parsed.editFailureCount, 1);
  assert.equal(parsed.failedCommandCount, 1);
  assert.equal(parsed.sandboxDenialCount, 1);
  assert.equal(parsed.spuriousWakeupTurns, 1);
  assert.deepEqual(parsed.skillsLoaded, ['swarm-harder']);
  assert.equal(parsed.activeIntervals.length, 2);
  assert.equal(parsed.activeSec, 45);
  assert.equal(parsed.wallClockSec, 425);

  const sandboxFail = parsed.toolFailures.find((f) => f.category === 'sandbox_denied');
  assert.ok(sandboxFail);
  assert.ok(!sandboxFail.signature.includes('ExampleUser'));
  assert.ok(sandboxFail.signature.includes('<home>'));
  assert.ok(parsed.toolFailures.some((f) => f.category === 'api_error' && f.exit_code === 4));
  assert.ok(parsed.toolFailures.some((f) => f.category === 'cancelled'));
});

test('parseTranscriptFile classifies empty/unknown and reads from disk', () => {
  const ws = createTempWorkspace();
  try {
    const p = writeTranscript(ws.brainDir, 'conv-empty', [], { trailingGarbage: '{"partial":' });
    const parsed = parseTranscriptFile(p, { repoRoot: ws.repoRoot, appDataDir: ws.appDataDir });
    assert.equal(parsed.workflow, 'unknown');
    assert.equal(parsed.steps, 0);
  } finally {
    ws.cleanup();
  }
});

test('parseTranscriptLines ignores task-XX self-parenting, late sender= messages, and extracts promptTitle/flags', () => {
  const ownId = 'aaaaaaaa-1111-4111-8111-111111111111';
  const otherUuid = 'bbbbbbbb-2222-4222-8222-222222222222';
  const lines = [
    JSON.stringify({
      step_index: 0,
      type: 'SYSTEM_MESSAGE',
      created_at: '2026-12-25T10:00:00Z',
      content: `sender=${ownId}/task-9 finished`,
    }),
    JSON.stringify({
      step_index: 1,
      type: 'USER_INPUT',
      created_at: '2026-12-25T10:00:01Z',
      content: 'Run the `swarm-harder` skill.\nUser request:\n# Fix `TodayHub` alignment on folded viewport',
    }),
    JSON.stringify({
      step_index: 2,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-25T10:00:05Z',
      model: 'gemini-4-neon-high',
      input_tokens: 5000,
      cache_read_tokens: 0,
      output_tokens: 100,
      tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }],
    }),
    // Late SYSTEM_MESSAGE with another UUID after sawPlanner must NOT turn coordinator into worker
    JSON.stringify({
      step_index: 3,
      type: 'SYSTEM_MESSAGE',
      created_at: '2026-12-25T10:00:10Z',
      content: `sender=${otherUuid} feedback batch follow-up`,
    }),
  ];

  const parsed = parseTranscriptLines(lines, { conversationId: ownId });
  assert.equal(parsed.parentId, null);
  assert.equal(parsed.role, 'coordinator');
  assert.equal(parsed.promptTitle, 'Fix TodayHub alignment on folded viewport');
  assert.equal(parsed.hasSwarmHarder, true);
  assert.equal(parsed.hasFeedback, false);

  // Also reject ownId even on step_index 0 without /task-
  const selfParsed = parseTranscriptLines(
    [JSON.stringify({ step_index: 0, type: 'SYSTEM_MESSAGE', content: `sender=${ownId}` })],
    { conversationId: ownId },
  );
  assert.equal(selfParsed.parentId, null);
  assert.equal(selfParsed.role, 'solo');
});
