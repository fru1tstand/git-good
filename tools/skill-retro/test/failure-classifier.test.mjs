import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import {
  categorizeExitError,
  classifyGenericStepError,
  extractPrimaryErrorLine,
  reclassifyExpectedSandboxRetries,
  stripCommandBoilerplate,
} from '../lib/failure-classifier.mjs';
import { classifyTreeWorkflow, computeRunEligibility } from '../lib/eligibility.mjs';
import { parseTranscriptLines } from '../lib/transcript-parser.mjs';

test('extractPrimaryErrorLine skips boilerplate and finds actionable errors', () => {
  const npmOutput = stripCommandBoilerplate(
    'Command exited with code 1.\nCommand output:\n> skill-retro@1.0.0 test\nnpm warn config optional\n✖ failure-classifier handles edge case (12ms)\n  AssertionError: expected 1 to equal 2',
  );
  assert.equal(categorizeExitError(npmOutput), 'build_test_fail');
  assert.equal(extractPrimaryErrorLine(npmOutput), '✖ failure-classifier handles edge case (12ms)');

  const hygieneOutput = stripCommandBoilerplate(
    'Command exited with code 1.\nCommand output:\nChecking 48 source files...\nChecked 48 files\nFAIL: tools/skill-retro/lib/example.mjs exceeds 300 lines (303L)',
  );
  assert.match(extractPrimaryErrorLine(hygieneOutput), /^FAIL: tools\/skill-retro\/lib\/example\.mjs exceeds 300 lines/);

  const psFilterErr = stripCommandBoilerplate(
    "Command exited with code 1.\nAttempting to perform the InitializeDefaultDrives operation on the 'FileSystem' provider failed.\r\nGet-ChildItem : Cannot bind parameter 'Filter'.\nParameterBindingException: Cannot convert 'System.Object[]' to 'System.String'",
  );
  assert.match(extractPrimaryErrorLine(psFilterErr), /ParameterBindingException: Cannot convert/);

  const gitLock = stripCommandBoilerplate(
    "Command exited with code 1.\nfatal: Unable to create 'C:/repo/.git/index.lock': Permission denied",
  );
  assert.equal(categorizeExitError(gitLock), 'sandbox_denied');
  assert.equal(extractPrimaryErrorLine(gitLock), "fatal: Unable to create 'C:/repo/.git/index.lock': Permission denied");
});

test('classifyGenericStepError captures step.status=ERROR with step.error and edit_file failures', () => {
  const cmdErr = classifyGenericStepError(
    { status: 'ERROR', error: 'Subprocess aborted with exit 2' },
    'run_command',
    'Encountered error in step execution',
    { maxLen: 140 },
  );
  assert.deepEqual(cmdErr, {
    category: 'tool_error',
    isEditFail: false,
    signature: 'Subprocess aborted with exit 2',
  });

  const editErr = classifyGenericStepError(
    { status: 'ERROR' },
    'edit_file',
    'Target not found in file src/Foo.kt',
    { maxLen: 140 },
  );
  assert.equal(editErr.category, 'edit_fail');
  assert.equal(editErr.isEditFail, true);
  assert.match(editErr.signature, /Target not found in file/);

  // Bug 3: permission check failed (step.error and body-only) -> sandbox_denied
  const permStepErr = classifyGenericStepError(
    { status: 'ERROR', error: 'permission check failed for unsandboxed "node tools/scripts/gradle.mjs :app:testDebugUnitTest"' },
    'run_command',
    'Encountered error in step execution',
    { maxLen: 140 },
  );
  assert.equal(permStepErr.category, 'sandbox_denied');
  assert.equal(permStepErr.isEditFail, false);

  const permBodyOnly = classifyGenericStepError(
    { status: 'ERROR' },
    'run_command',
    'Created At: 2026-12-28T10:00:00Z\npermission check failed for unsandboxed "node tools/scripts/gradle.mjs :app:testDebugUnitTest"',
    { maxLen: 140 },
  );
  assert.equal(permBodyOnly.category, 'sandbox_denied');
  assert.equal(permBodyOnly.isEditFail, false);

  const boundaryBodyOnly = classifyGenericStepError(
    { status: 'ERROR' },
    'read_file',
    'permission check failed for read_file "C:/secret/foo.txt": Matches hardcoded system protection boundary rule.',
    { maxLen: 140 },
  );
  assert.equal(boundaryBodyOnly.category, 'sandbox_denied');
  assert.equal(boundaryBodyOnly.isEditFail, false);

  // Bug 3: pre-tool hook denials (step.error and body-only) -> hook_denied
  const hookStepErr = classifyGenericStepError(
    { status: 'ERROR', error: 'tool call denied by pre-tool hook: Blocked staging protected path' },
    'run_command',
    '',
    { maxLen: 140 },
  );
  assert.equal(hookStepErr.category, 'hook_denied');
  assert.equal(hookStepErr.isEditFail, false);

  const hookBodyOnly = classifyGenericStepError(
    { status: 'ERROR' },
    'run_command',
    'tool call denied by pre-tool hook: Blocked staging protected path .design-review/',
    { maxLen: 140 },
  );
  assert.equal(hookBodyOnly.category, 'hook_denied');
  assert.equal(hookBodyOnly.isEditFail, false);

  // Bug 3: step.status === 'INVALID' with body-only args error -> tool_error
  const invalidBodyOnly = classifyGenericStepError(
    { status: 'INVALID' },
    'read_file',
    "invalid arguments: - missing property 'Path'",
    { maxLen: 140 },
  );
  assert.equal(invalidBodyOnly.category, 'tool_error');
  assert.equal(invalidBodyOnly.isEditFail, false);
});

test('2-turn wakeup state machine distinguishes normal wakeups, fan-in waits, and spurious wakeups', () => {
  const mkWakeup = (stepIndex, content = '[swarm] new board message from @worker') =>
    JSON.stringify({ step_index: stepIndex, type: 'SYSTEM_MESSAGE', created_at: '2026-12-26T10:00:00Z', content });
  const mkTurn = (stepIndex, toolCalls, content = '') =>
    JSON.stringify({
      step_index: stepIndex,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-26T10:00:05Z',
      model: 'gemini-4-neon-high',
      input_tokens: 1000,
      cache_read_tokens: 9000,
      output_tokens: 50,
      content,
      tool_calls: toolCalls,
    });
  const mkBoard = (stepIndex, content) =>
    JSON.stringify({ step_index: stepIndex, type: 'GENERIC', created_at: '2026-12-26T10:00:06Z', content });

  const lines = [
    // 1. Normal wakeup: read_board -> act (edit_file) => 0 spurious, 0 fanIn
    mkWakeup(0),
    mkTurn(1, [{ name: 'read_board', args: { since: 0 } }]),
    mkBoard(2, '#1 @worker working'),
    mkTurn(3, [{ name: 'edit_file', args: { Path: 'a.kt' } }]),
    mkBoard(4, 'edited'),
    // 2. Healthy parallel wave fan-in: read_board([done]) -> swarm_wait => 0 spurious, 1 fanIn
    mkWakeup(5),
    mkTurn(6, [{ name: 'read_board', args: { since: 1 } }]),
    mkBoard(7, '#2 @impl-1 [done] finished slice'),
    mkTurn(8, [{ name: 'swarm_wait', args: { since: 2 } }]),
    // 3. True spurious wakeup: read_board(chatter) -> swarm_wait => 1 spurious, 0 fanIn
    mkWakeup(9),
    mkTurn(10, [{ name: 'read_board', args: { since: 2 } }]),
    mkBoard(11, '#3 @impl-2 still running tests'),
    mkTurn(12, [{ name: 'swarm_wait', args: { since: 3 } }]),
    // 4. Single-turn [read_board, swarm_wait] => +1 spurious
    mkWakeup(13),
    mkTurn(14, [{ name: 'read_board', args: { since: 3 } }, { name: 'swarm_wait', args: { since: 3 } }]),
  ];

  const parsed = parseTranscriptLines(lines);
  assert.equal(parsed.spuriousWakeupTurns, 2);
  assert.equal(parsed.fanInWaitTurns, 1);
});

test('structural classification avoids skill-name false positives and classifies swarm-retro cleanly', () => {
  const repoRoot = path.resolve('/tmp/fake-repo');
  const swarmSkill = path.join(repoRoot, '.agents', 'skills', 'swarm-harder', 'SKILL.md');
  const fbSkill = path.join(repoRoot, '.agents', 'skills', 'iterate-feedback', 'SKILL.md');
  const retroSkill = path.join(repoRoot, '.agents', 'plugins', 'skill-retro', 'skills', 'skill-retro', 'SKILL.md');

  // Solo chat reading swarm-harder/SKILL.md -> other
  const solo = parseTranscriptLines([
    JSON.stringify({ step_index: 0, type: 'USER_INPUT', content: 'Explain how LGTM works' }),
    JSON.stringify({ step_index: 1, type: 'PLANNER_RESPONSE', model: 'gemini-4-neon-high', tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }] }),
  ], { repoRoot });
  assert.equal(solo.hasSwarmHarder, false);
  assert.equal(classifyTreeWorkflow([{ id: 's1', role: 'solo', workflow: solo.workflow }]).runKind, 'other');

  // Meta-eval swarm reading iterate-feedback/SKILL.md without feedback prompt -> swarm
  const metaSwarm = parseTranscriptLines([
    JSON.stringify({ step_index: 0, type: 'USER_INPUT', content: 'Audit transcript classifier accuracy' }),
    JSON.stringify({
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      model: 'gemini-4-neon-high',
      tool_calls: [
        { name: 'read_file', args: { Path: fbSkill } },
        { name: 'swarm', args: { action: 'add', name: 'reviewer' } },
      ],
    }),
  ], { repoRoot });
  assert.equal(metaSwarm.hasSwarmHarder, false);
  assert.equal(metaSwarm.calledSwarmTool, true);
  assert.equal(metaSwarm.workflow, 'plain-swarm');
  assert.equal(metaSwarm.hasFeedback, false);
  assert.equal(classifyTreeWorkflow([{ id: 'm1', role: metaSwarm.role, workflow: metaSwarm.workflow, called_swarm_tool: 1 }]).runKind, 'swarm');

  // Retro swarm via call_mcp_tool -> swarm-retro
  const retroCall = parseTranscriptLines([
    JSON.stringify({ step_index: 0, type: 'USER_INPUT', content: 'Inspect recent runs' }),
    JSON.stringify({
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      model: 'gemini-4-neon-high',
      tool_calls: [
        { name: 'call_mcp_tool', args: { ServerName: 'skill-retro_skill-retro', ToolName: 'retro_inspect_run' } },
        { name: 'swarm', args: { action: 'add', name: 'impl' } },
      ],
    }),
  ], { repoRoot });
  assert.equal(retroCall.hasRetro, true);
  assert.equal(retroCall.workflow, 'retro+plain-swarm');
  assert.equal(classifyTreeWorkflow([{ id: 'r1', role: retroCall.role, workflow: retroCall.workflow, has_retro: 1, called_swarm_tool: 1 }]).runKind, 'swarm-retro');

  // Plugin build swarm reading skill-retro/SKILL.md and calling retro_sync only -> swarm (NOT swarm-retro)
  const buildSwarm = parseTranscriptLines([
    JSON.stringify({ step_index: 0, type: 'USER_INPUT', content: '/swarm-harder Fix skill-retro UI filter dropdown' }),
    JSON.stringify({
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      model: 'gemini-4-neon-high',
      tool_calls: [
        { name: 'read_file', args: { Path: retroSkill } },
        { name: 'mcp_skill-retro_skill-retro_retro_sync', args: { force: false } },
        { name: 'swarm', args: { action: 'add', name: 'impl' } },
      ],
    }),
  ], { repoRoot });
  assert.equal(buildSwarm.hasRetro, false);
  assert.equal(classifyTreeWorkflow([{ id: 'b1', role: buildSwarm.role, workflow: buildSwarm.workflow, has_swarm_harder: 1 }]).runKind, 'swarm');

  // swarm-retro eligibility stays ride-along included for both normal & deep retros
  const elig = computeRunEligibility({ runKind: 'swarm-retro', isRepoMatch: true, archived: false });
  assert.equal(elig.normalIncluded, true);
  assert.equal(elig.deepIncluded, true);
  assert.match(elig.normalReason, /retro ride-along/);
});

test('reclassifyExpectedSandboxRetries reclassifies preview-snap android binary spawn denial only with BypassSandbox retry', () => {
  const errText = '[preview-snap] Error: android preview render failed (1): Error: Failed to spawn android binary\nCaused by:\n    Access is denied. (os error 5)';
  const makeFailure = () => ([{
    step_index: 4,
    tool_name: 'run_command',
    category: 'sandbox_denied',
    exit_code: 1,
    signature: '[preview-snap] Error: android preview render failed (1): Error: Failed to spawn android binary',
  }]);

  const failuresWithRetry = makeFailure();
  const resWithRetry = reclassifyExpectedSandboxRetries(failuresWithRetry, [
    { stepIndex: 4, bypassSandbox: false, succeeded: false, rawText: errText },
    { stepIndex: 5, bypassSandbox: true, succeeded: true, rawText: 'Background task started' },
  ]);
  assert.equal(resWithRetry.reclassifiedCount, 1);
  assert.equal(resWithRetry.reclassifiedExitCount, 1);
  assert.equal(failuresWithRetry[0].category, 'sandbox_expected_retry');

  const failuresNoRetry = makeFailure();
  const resNoRetry = reclassifyExpectedSandboxRetries(failuresNoRetry, [
    { stepIndex: 4, bypassSandbox: false, succeeded: false, rawText: errText },
  ]);
  assert.equal(resNoRetry.reclassifiedCount, 0);
  assert.equal(failuresNoRetry[0].category, 'sandbox_denied');
});

test('benign zero-match standalone git grep is not counted as failure, while error output or chained commands still count', () => {
  const mkTurn = (stepIndex, commandLine) =>
    JSON.stringify({
      step_index: stepIndex,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-30T10:00:00Z',
      model: 'gemini-4-hydrogen-high',
      input_tokens: 1000,
      cache_read_tokens: 0,
      output_tokens: 20,
      tool_calls: [{ name: 'run_command', args: { CommandLine: commandLine } }],
    });
  const mkGeneric = (stepIndex, exitCode, content) =>
    JSON.stringify({
      step_index: stepIndex,
      type: 'GENERIC',
      created_at: '2026-12-30T10:00:01Z',
      exit_code: exitCode,
      content,
    });

  // (a) Standalone zero-match git grep with PowerShell banner only -> 0 failedCommandCount, 0 toolFailures
  const benign = parseTranscriptLines([
    mkTurn(0, 'git grep -n NonExistentSymbol -- feature/'),
    mkGeneric(
      1,
      1,
      "Command exited with code 1.\nCommand output:\nAttempting to perform the InitializeDefaultDrives operation on the 'FileSystem' provider failed.\r\n",
    ),
  ]);
  assert.equal(benign.failedCommandCount, 0);
  assert.equal(benign.toolFailures.length, 0);

  // (b) git grep with real fatal error output -> still recorded as command_error
  const fatalGrep = parseTranscriptLines([
    mkTurn(0, 'git grep -n Foo -- feature/'),
    mkGeneric(1, 1, 'Command exited with code 1.\nCommand output:\nfatal: unable to resolve revision'),
  ]);
  assert.equal(fatalGrep.failedCommandCount, 1);
  assert.equal(fatalGrep.toolFailures[0].category, 'command_error');

  // (c) semicolon-chained and multi-line commands ending in empty exit 1 -> still recorded as command_error
  const chained = parseTranscriptLines([
    mkTurn(0, 'git grep -n Foo -- feature/; echo done'),
    mkGeneric(1, 1, 'Command exited with code 1.\nCommand output:\n'),
    mkTurn(2, 'git grep -n Foo -- feature/\nWrite-Host done'),
    mkGeneric(3, 1, 'Command exited with code 1.\nCommand output:\n'),
  ]);
  assert.equal(chained.failedCommandCount, 2);
  assert.equal(chained.toolFailures.length, 2);
});

test('reclassifyExpectedSandboxRetries handles parallel 5-call annotate-snap/preview-snap EPERM batch retried +12 steps later', () => {
  const failures = [];
  const runCmdEvents = [];
  for (let i = 0; i < 5; i += 1) {
    const stepIndex = 10 + i;
    const rawText = i % 2 === 0
      ? '[annotate-snap] Error: EPERM: operation not permitted, mkdir C:\\tmp\\out'
      : '[preview-snap] Error: EPERM: operation not permitted, mkdir C:\\tmp\\out';
    failures.push({
      step_index: stepIndex,
      tool_name: 'run_command',
      category: 'sandbox_denied',
      exit_code: 1,
      signature: rawText,
    });
    runCmdEvents.push({ stepIndex, bypassSandbox: false, succeeded: false, rawText });
  }
  // Retried unsandboxed +12 steps later (outside old +6 window, inside +20 window)
  runCmdEvents.push({ stepIndex: 22, bypassSandbox: true, succeeded: true, rawText: 'Annotated 5 images' });

  const res = reclassifyExpectedSandboxRetries(failures, runCmdEvents);
  assert.equal(res.reclassifiedCount, 5);
  assert.equal(res.reclassifiedExitCount, 5);
  for (const f of failures) {
    assert.equal(f.category, 'sandbox_expected_retry');
  }
});
