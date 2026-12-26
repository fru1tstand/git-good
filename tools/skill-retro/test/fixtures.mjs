/**
 * 100% synthetic fixture factory for skill-retro tests.
 * Never reads live brain transcripts or ~/.gemini/config/projects.
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

export function createTempWorkspace(prefix = 'skill-retro-test-') {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), prefix));
  const repoRoot = path.join(root, 'repo');
  const appDataDir = path.join(root, 'appdata');
  const brainDir = path.join(appDataDir, 'brain');
  const pluginDataDir = path.join(appDataDir, 'plugin_data', 'skill-retro');
  const batchesDir = path.join(repoRoot, '.design-review', 'batches');
  const projectsDir = path.join(root, 'projects');

  fs.mkdirSync(repoRoot, { recursive: true });
  fs.mkdirSync(brainDir, { recursive: true });
  fs.mkdirSync(pluginDataDir, { recursive: true });
  fs.mkdirSync(batchesDir, { recursive: true });
  fs.mkdirSync(projectsDir, { recursive: true });

  return {
    root,
    repoRoot,
    appDataDir,
    brainDir,
    pluginDataDir,
    batchesDir,
    projectsDir,
    cleanup() {
      for (let i = 0; i < 4; i += 1) {
        try {
          fs.rmSync(root, { recursive: true, force: true });
          return;
        } catch {
          /* retry Windows handle release */
        }
      }
      fs.rmSync(root, { recursive: true, force: true });
    },
  };
}

export function writeTranscript(brainDir, convId, steps, { trailingGarbage = '' } = {}) {
  const dir = path.join(brainDir, convId, '.system_generated', 'logs');
  fs.mkdirSync(dir, { recursive: true });
  const lines = steps.map((s) => JSON.stringify(s));
  if (trailingGarbage) lines.push(trailingGarbage);
  const p = path.join(dir, 'transcript.jsonl');
  fs.writeFileSync(p, `${lines.join('\n')}\n`, 'utf8');
  return p;
}

export function writeSelfEval(brainDir, convId, overrides = {}) {
  const dir = path.join(brainDir, convId, 'scratch');
  fs.mkdirSync(dir, { recursive: true });
  const payload = {
    schema: 'swarm-self-eval/v1',
    capturedAt: '2026-12-24T12:00:00Z',
    coordinatorId: convId,
    title: 'Synthetic Swarm Run',
    workflow: 'swarm-harder',
    batchId: null,
    classification: 'STANDARD',
    lgtmRounds: 1,
    planReviewCatches: ['Narrowed edit scope'],
    waveCount: 2,
    workers: [{ name: 'impl', model: 'gemini-4-hydrogen-high', workspace: 'inherit' }],
    deviationsFromPlan: [],
    fixRounds: 0,
    finalVerdict: 'PASS',
    changedFilesCount: 2,
    commitSha: 'abc1234',
    nits: [],
    frictionNotes: ['Minor gradle warmup delay'],
    tags: ['swarm-harder'],
    ...overrides,
  };
  const p = path.join(dir, 'self-eval.json');
  fs.writeFileSync(p, JSON.stringify(payload, null, 2), 'utf8');
  return p;
}

export function writeBatchJson(batchesDir, batchId, overrides = {}) {
  const dir = path.join(batchesDir, batchId);
  fs.mkdirSync(dir, { recursive: true });
  const payload = {
    schema: 'gitgood-feedback-batch/v1',
    batchId,
    autoInstallAndSnap: true,
    createdAt: '2026-12-24T11:55:00Z',
    title: `Synthetic Batch ${batchId}`,
    commentCount: 2,
    snapshots: [{ id: 's1', activeRoute: 'TodayHub' }],
    comments: [{ uid: 'c1', routeName: 'gg_route:TodayHub' }, { uid: 'c2', routeName: 'History' }],
    ...overrides,
  };
  const p = path.join(dir, 'batch.json');
  fs.writeFileSync(p, JSON.stringify(payload, null, 2), 'utf8');
  return p;
}

export function seedSyntheticSwarmTree(ws, {
  coordId = '11111111-1111-4111-8111-111111111111',
  worker1Id = '22222222-2222-4222-8222-222222222222',
  worker2Id = '33333333-3333-4333-8333-333333333333',
  batchId = 'batch_1735000000_abcd12',
  day = '2026-12-24',
} = {}) {
  const skillPath = path.join(ws.repoRoot, '.agents', 'skills', 'swarm-harder', 'SKILL.md');
  const featureFile = path.join(ws.repoRoot, 'feature', 'today', 'TodayScreen.kt');

  writeTranscript(ws.brainDir, coordId, [
    {
      step_index: 0,
      type: 'USER_INPUT',
      created_at: `${day}T10:00:00Z`,
      content: `Address feedback batch ${batchId} using swarm-harder`,
    },
    {
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      created_at: `${day}T10:00:10Z`,
      model: 'gemini-4-neon-high',
      input_tokens: 15000,
      cache_read_tokens: 0,
      output_tokens: 300,
      tool_calls: [
        { name: 'read_file', args: { Path: JSON.stringify(skillPath) } },
        { name: 'swarm', args: { action: 'add', name: 'impl-a' } },
      ],
    },
    { step_index: 2, type: 'GENERIC', created_at: `${day}T10:00:15Z`, content: 'skill text' },
    { step_index: 3, type: 'GENERIC', created_at: `${day}T10:00:20Z`, content: 'spawned impl-a' },
    {
      step_index: 4,
      type: 'PLANNER_RESPONSE',
      created_at: `${day}T10:05:30Z`,
      model: 'gemini-4-neon-high',
      input_tokens: 18000,
      cache_read_tokens: 0,
      output_tokens: 400,
      tool_calls: [],
    },
  ]);

  writeTranscript(ws.brainDir, worker1Id, [
    {
      step_index: 0,
      type: 'SYSTEM_MESSAGE',
      created_at: `${day}T10:00:25Z`,
      content: `sender=${coordId} role=impl-a`,
    },
    {
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      created_at: `${day}T10:00:40Z`,
      model: 'gemini-4-hydrogen-high',
      input_tokens: 12000,
      cache_read_tokens: 0,
      output_tokens: 500,
      tool_calls: [
        { name: 'edit_file', args: { Path: JSON.stringify(featureFile) } },
        { name: 'run_command', args: { CommandLine: 'node tools/scripts/gradle.mjs :app:assembleDebug' } },
      ],
    },
    {
      step_index: 2,
      type: 'GENERIC',
      created_at: `${day}T10:01:00Z`,
      content: 'Target not found in file',
    },
    {
      step_index: 3,
      type: 'GENERIC',
      created_at: `${day}T10:01:30Z`,
      exit_code: 1,
      content: 'EPERM: operation not permitted inside sandbox',
    },
    {
      step_index: 4,
      type: 'SYSTEM_MESSAGE',
      created_at: `${day}T10:02:00Z`,
      content: '[swarm] new board message for @impl-a',
    },
    {
      step_index: 5,
      type: 'PLANNER_RESPONSE',
      created_at: `${day}T10:02:05Z`,
      model: 'gemini-4-hydrogen-high',
      input_tokens: 1000,
      cache_read_tokens: 20000,
      output_tokens: 120,
      tool_calls: [{ name: 'read_board', args: {} }, { name: 'swarm_wait', args: { since: 2 } }],
    },
  ]);

  writeTranscript(ws.brainDir, worker2Id, [
    {
      step_index: 0,
      type: 'SYSTEM_MESSAGE',
      created_at: `${day}T10:00:30Z`,
      content: `sender=${coordId} role=reviewer`,
    },
    {
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      created_at: `${day}T10:03:00Z`,
      model: 'gemini-4-neon-high',
      input_tokens: 10000,
      cache_read_tokens: 90000,
      output_tokens: 350,
      tool_calls: [{ name: 'read_file', args: { Path: featureFile } }],
    },
    { step_index: 2, type: 'GENERIC', created_at: `${day}T10:03:10Z`, content: 'ok' },
  ]);

  writeSelfEval(ws.brainDir, coordId, {
    capturedAt: `${day}T10:06:00Z`,
    batchId,
    workflow: 'feedback-batch+swarm-harder',
    title: 'Synthetic TodayHub Fix',
  });
  writeBatchJson(ws.batchesDir, batchId, { createdAt: `${day}T09:58:00Z` });

  return { coordId, worker1Id, worker2Id, batchId };
}

export function seedV2Cohorts(ws) {
  const swarmFbCoord = '11111111-0000-4000-8000-000000000001';
  const swarmFbWorker = '11111111-0000-4000-8000-000000000002';
  const swarmPlainCoord = '22222222-0000-4000-8000-000000000001';
  const otherChatId = '33333333-0000-4000-8000-000000000001';

  const swarmSkill = path.join(ws.repoRoot, '.agents', 'skills', 'swarm-harder', 'SKILL.md');
  const fbSkill = path.join(ws.repoRoot, '.agents', 'skills', 'iterate-feedback', 'SKILL.md');
  const repoFile = path.join(ws.repoRoot, 'feature', 'Home.kt');

  // 1. Swarm · Feedback via explicit feedback prompt (and iterate-feedback skill on worker), plus late /task- self-message
  writeTranscript(ws.brainDir, swarmFbCoord, [
    { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-25T10:00:00Z', content: 'Run the `swarm-harder` skill\nAddress .design-review/feedback.md — Fix Today card padding' },
    { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-25T10:00:10Z', model: 'gemini-4-neon-high', input_tokens: 10000, cache_read_tokens: 0, output_tokens: 200, tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }, { name: 'swarm', args: { action: 'add', name: 'impl' } }] },
    { step_index: 2, type: 'SYSTEM_MESSAGE', created_at: '2026-12-25T10:00:20Z', content: `sender=${swarmFbCoord}/task-7 finished` },
  ]);
  writeTranscript(ws.brainDir, swarmFbWorker, [
    { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-25T10:00:15Z', content: `sender=${swarmFbCoord} role=impl` },
    { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-25T10:00:30Z', model: 'gemini-4-hydrogen-high', input_tokens: 8000, cache_read_tokens: 0, output_tokens: 300, tool_calls: [{ name: 'read_file', args: { Path: fbSkill } }, { name: 'edit_file', args: { Path: repoFile } }] },
  ]);

  // 2. Plain Swarm (explicit /swarm-harder, no feedback)
  writeTranscript(ws.brainDir, swarmPlainCoord, [
    { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-25T11:00:00Z', content: '/swarm-harder Refactor database indices' },
    { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-25T11:00:10Z', model: 'gemini-4-neon-high', input_tokens: 9000, cache_read_tokens: 0, output_tokens: 150, tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }] },
  ]);

  // 3. Non-swarm ad-hoc chat (Other)
  writeTranscript(ws.brainDir, otherChatId, [
    { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-25T12:00:00Z', content: 'Explain gradle build cache' },
    { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-25T12:00:10Z', model: 'gemini-4-neon-high', input_tokens: 4000, cache_read_tokens: 0, output_tokens: 100, tool_calls: [{ name: 'read_file', args: { Path: repoFile } }] },
  ]);

  return { swarmFbCoord, swarmFbWorker, swarmPlainCoord, otherChatId };
}

export function seedV3Cohorts(ws) {
  const retroRunId = '44444444-0000-4000-8000-000000000001';
  const retroWorkerId = '44444444-0000-4000-8000-000000000002';
  const soloSwarmDocId = '55555555-0000-4000-8000-000000000001';

  const swarmSkill = path.join(ws.repoRoot, '.agents', 'skills', 'swarm-harder', 'SKILL.md');
  const repoFile = path.join(ws.repoRoot, 'feature', 'Home.kt');

  writeTranscript(ws.brainDir, retroRunId, [
    { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T09:00:00Z', content: 'Run the `swarm-harder` skill for a Quick Skill Retro' },
    {
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-26T09:00:10Z',
      model: 'gemini-4-neon-high',
      input_tokens: 11000,
      cache_read_tokens: 0,
      output_tokens: 250,
      tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'architect' } }],
    },
  ]);
  writeTranscript(ws.brainDir, retroWorkerId, [
    { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-26T09:00:15Z', content: `sender=${retroRunId} role=architect` },
    {
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-26T09:00:25Z',
      model: 'gemini-4-neon-high',
      input_tokens: 9000,
      cache_read_tokens: 0,
      output_tokens: 200,
      tool_calls: [
        { name: 'mcp_skill-retro_skill-retro_retro_inspect_run', args: { runId: '11111111-0000-4000-8000-000000000001' } },
        { name: 'read_file', args: { Path: repoFile } },
      ],
    },
  ]);
  writeSelfEval(ws.brainDir, retroRunId, {
    capturedAt: '2026-12-26T09:05:00Z',
    workflow: 'retro+swarm-harder',
    tags: ['swarm-harder', 'skill-retro'],
    title: 'Quick Skill Retro',
  });

  // Solo Q&A chat that reads swarm-harder/SKILL.md must stay 'other' (not 'swarm')
  writeTranscript(ws.brainDir, soloSwarmDocId, [
    { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T10:00:00Z', content: 'How does swarm-harder gate LGTM?' },
    {
      step_index: 1,
      type: 'PLANNER_RESPONSE',
      created_at: '2026-12-26T10:00:10Z',
      model: 'gemini-4-neon-high',
      input_tokens: 6000,
      cache_read_tokens: 0,
      output_tokens: 180,
      tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }],
    },
  ]);

  return { retroRunId, retroWorkerId, soloSwarmDocId };
}
