import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {
  getCurrentSkillVersion,
  loadSkillVersionHistory,
  normalizeSkillVersion,
  parseGitSkillLog,
  resolveSkillVersionAt,
} from '../lib/skill-version.mjs';
import { createIndexStore } from '../lib/index-store.mjs';
import { createAnalytics } from '../lib/analytics.mjs';
import { createTempWorkspace, writeBatchJson, writeSelfEval, writeTranscript } from './fixtures.mjs';

test('normalizeSkillVersion validates 7-40 hex hashes with optional -dirty and rejects invalid inputs', () => {
  assert.equal(normalizeSkillVersion('AbC1234'), 'abc1234');
  assert.equal(normalizeSkillVersion('  0123456789abcdef0123456789abcdef01234567-DIRTY  '), '0123456789abcdef0123456789abcdef01234567-dirty');
  assert.equal(normalizeSkillVersion('abc123'), null);
  assert.equal(normalizeSkillVersion('zzzzzzz'), null);
  assert.equal(normalizeSkillVersion("abc1234'; DROP TABLE conversations;--"), null);
  assert.equal(normalizeSkillVersion(null), null);
});

test('parseGitSkillLog and resolveSkillVersionAt resolve commits deterministically by timestamp', () => {
  const logOut = [
    'aaaa111\t2026-12-20T10:00:00Z\tfeat: init skills',
    'invalid-line-without-tabs',
    'nothex\t2026-12-21T10:00:00Z\tbad hash',
    'bbbb222\t2026-12-25T12:00:00Z\tfeat: update swarm-harder',
    'cccc333\t2026-12-27T08:30:00Z\tfix: prune rules',
  ].join('\n');

  const history = parseGitSkillLog(logOut);
  assert.equal(history.length, 3);
  assert.equal(history[0].hash, 'cccc333');
  assert.equal(history[2].hash, 'aaaa111');

  assert.equal(resolveSkillVersionAt(history, '2026-12-25T12:00:00Z'), 'bbbb222');
  assert.equal(resolveSkillVersionAt(history, '2026-12-26T00:00:00Z'), 'bbbb222');
  assert.equal(resolveSkillVersionAt(history, '2026-12-28T00:00:00Z'), 'cccc333');
  assert.equal(resolveSkillVersionAt(history, '2026-12-19T23:59:59Z'), null);
  assert.equal(resolveSkillVersionAt(history, 'not-a-date'), null);
});

test('loadSkillVersionHistory and getCurrentSkillVersion short-circuit without .git and honor injected execGit', () => {
  const ws = createTempWorkspace();
  try {
    assert.deepEqual(loadSkillVersionHistory(ws.repoRoot), []);
    assert.equal(getCurrentSkillVersion(ws.repoRoot), null);

    const clean = getCurrentSkillVersion(ws.repoRoot, {
      execGit: (args) => (args[0] === 'log' ? 'DeadBeef\n' : ''),
    });
    assert.deepEqual(clean, { hash: 'deadbeef', dirty: false, value: 'deadbeef' });

    const dirty = getCurrentSkillVersion(ws.repoRoot, {
      execGit: (args) => (args[0] === 'log' ? 'DeadBeef\n' : ' M .agents/skills/swarm-harder/SKILL.md\n'),
    });
    assert.deepEqual(dirty, { hash: 'deadbeef', dirty: true, value: 'deadbeef-dirty' });
  } finally {
    ws.cleanup();
  }
});

test('index-store resolves skillVersion from selfEval, batch.json, and git history, propagates unconditionally across tree, and aggregates cohorts newest-first', () => {
  const ws = createTempWorkspace();
  const gitLogOut = [
    '1111aaa\t2026-12-20T09:00:00Z\tskill v1',
    '2222bbb\t2026-12-25T09:00:00Z\tskill v2',
  ].join('\n');

  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
    execGit: () => gitLogOut,
  });

  try {
    const swarmSkill = path.join(ws.repoRoot, '.agents', 'skills', 'swarm-harder', 'SKILL.md');
    fs.mkdirSync(path.dirname(swarmSkill), { recursive: true });
    fs.writeFileSync(swarmSkill, '# skill', 'utf8');

    // Run 1 (oldest): resolved retroactively from git history (1111aaa); worker starts after v2 commit
    // so worker would resolve to 2222bbb individually, verifying unconditional tree propagation from root.
    const r1Coord = '11111111-aaaa-4111-8111-000000000001';
    const r1Worker = '11111111-aaaa-4111-8111-000000000002';
    writeTranscript(ws.brainDir, r1Coord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-22T10:00:00Z', content: '/swarm-harder Old skill run' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-22T10:00:10Z', model: 'gemini-4-neon-high', input_tokens: 20000, cache_read_tokens: 80000, output_tokens: 200, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }] },
    ]);
    writeTranscript(ws.brainDir, r1Worker, [
      { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-25T10:00:00Z', content: `sender=${r1Coord} role=impl` },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-25T10:00:10Z', model: 'gemini-4-hydrogen-high', input_tokens: 10000, cache_read_tokens: 40000, output_tokens: 150, tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }] },
    ]);

    // Run 2 (middle): explicit batch.json skillVersion (2222bbb)
    const r2Coord = '22222222-bbbb-4222-8222-000000000001';
    const b2Id = 'batch_1735100000_beef01';
    writeTranscript(ws.brainDir, r2Coord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-24T11:00:00Z', content: `Run batch ${b2Id} via /swarm-harder` },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-24T11:00:10Z', model: 'gemini-4-neon-high', input_tokens: 10000, cache_read_tokens: 90000, output_tokens: 150, tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }] },
    ]);
    writeBatchJson(ws.batchesDir, b2Id, { skillVersion: '2222bbb', createdAt: '2026-12-24T10:59:00Z' });

    // Run 3 (newest): explicit selfEval.skillVersion ('3333ccc-dirty') overrides batch/git, and propagates to worker
    const r3Coord = '33333333-cccc-4333-8333-000000000001';
    const r3Worker = '33333333-cccc-4333-8333-000000000002';
    writeTranscript(ws.brainDir, r3Coord, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-27T12:00:00Z', content: '/swarm-harder New dirty run' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T12:00:10Z', model: 'gemini-4-neon-high', input_tokens: 5000, cache_read_tokens: 95000, output_tokens: 100, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }] },
    ]);
    writeTranscript(ws.brainDir, r3Worker, [
      { step_index: 0, type: 'SYSTEM_MESSAGE', created_at: '2026-12-27T12:00:15Z', content: `sender=${r3Coord} role=impl` },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T12:00:25Z', model: 'gemini-4-hydrogen-high', input_tokens: 5000, cache_read_tokens: 45000, output_tokens: 100, tool_calls: [{ name: 'read_file', args: { Path: swarmSkill } }] },
    ]);
    writeSelfEval(ws.brainDir, r3Coord, {
      capturedAt: '2026-12-27T12:01:00Z',
      skillVersion: '3333ccc-dirty',
      workflow: 'swarm-harder',
      title: 'Dirty Skill Run',
    });

    store.sync();

    // Unconditional tree propagation in SQLite
    const r1WorkerRow = store.db.prepare('SELECT skill_version FROM conversations WHERE id = ?').get(r1Worker);
    const r3WorkerRow = store.db.prepare('SELECT skill_version FROM conversations WHERE id = ?').get(r3Worker);
    assert.equal(r1WorkerRow.skill_version, '1111aaa');
    assert.equal(r3WorkerRow.skill_version, '3333ccc-dirty');

    // availableSkillVersions ordered newest-first by max startedAt
    const listed = store.listRuns();
    assert.deepEqual(listed.availableSkillVersions, ['3333ccc-dirty', '2222bbb', '1111aaa']);

    // Filter by skillVersion
    const filtered = store.listRuns({ skillVersion: '2222bbb' });
    assert.equal(filtered.totalRuns, 1);
    assert.equal(filtered.runs[0].runId, r2Coord);

    // Analytics skillVersionBreakdown (chronological) & compareCohorts
    const analytics = createAnalytics(store);
    const trends = analytics.computeTrends({});
    assert.deepEqual(
      trends.skillVersionBreakdown.map((b) => b.skillVersion),
      ['1111aaa', '2222bbb', '3333ccc-dirty'],
    );
    assert.equal(trends.skillVersionBreakdown[0].avgUncachedTokens, 30000);
    assert.equal(trends.skillVersionBreakdown[2].cacheHitPct, 93.3);

    const cmp = analytics.compareCohorts({
      beforeSkillVersion: '1111aaa',
      afterSkillVersion: '3333ccc-dirty',
    });
    assert.equal(cmp.beforeLabel, 'sv:1111aaa');
    assert.equal(cmp.afterLabel, 'sv:3333ccc-dirty');
    assert.equal(cmp.before.runs, 1);
    assert.equal(cmp.after.runs, 1);
    assert.ok(cmp.deltas.cacheHitPct > 0);
    assert.ok(cmp.deltas.avgUncachedTokensPct < 0);
  } finally {
    store.close();
    ws.cleanup();
  }
});
