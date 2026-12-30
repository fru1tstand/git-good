import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { createIndexStore } from '../lib/index-store.mjs';
import { SCHEMA_VERSION } from '../lib/schema.mjs';
import { createTempWorkspace, seedV2Cohorts } from './fixtures.mjs';

function seedV3Db(dbPath) {
  const db = new DatabaseSync(dbPath);
  db.exec(`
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
      extractor_version INTEGER NOT NULL DEFAULT 4, indexed_at TEXT NOT NULL,
      prompt_title TEXT, has_feedback INTEGER NOT NULL DEFAULT 0, has_swarm_harder INTEGER NOT NULL DEFAULT 0,
      has_retro INTEGER NOT NULL DEFAULT 0, service_parent_id TEXT, service_root_id TEXT
    );
    CREATE TABLE run_annotations (
      run_id TEXT PRIMARY KEY, tags_json TEXT NOT NULL DEFAULT '[]', baseline_label TEXT, outcome TEXT, notes TEXT,
      reviewed_at TEXT, normal_retro_at TEXT, deep_retro_at TEXT, excluded INTEGER NOT NULL DEFAULT 0,
      force_include INTEGER NOT NULL DEFAULT 0, updated_at TEXT NOT NULL
    );
    CREATE TABLE sync_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
  `);
  db.prepare("INSERT INTO sync_meta (key, value) VALUES ('schema_version', '3')").run();
  const ins = db.prepare('INSERT INTO run_annotations (run_id, excluded, force_include, updated_at) VALUES (?,?,?,?)');
  ins.run('r-excl', 1, 0, '2026-12-20T00:00:00Z');
  ins.run('r-force', 0, 1, '2026-12-20T00:00:00Z');
  ins.run('r-auto', 0, 0, '2026-12-20T00:00:00Z');
  db.close();
}

test('v3 -> v4 migration backfills excluded and force_include into normal_override and deep_override', () => {
  const ws = createTempWorkspace();
  const dbPath = path.join(ws.pluginDataDir, 'index.sqlite');
  seedV3Db(dbPath);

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
    assert.equal(store.db.prepare("SELECT value FROM sync_meta WHERE key = 'schema_version'").get().value, '7');

    const getAnn = (id) => ({ ...store.db.prepare('SELECT normal_override, deep_override FROM run_annotations WHERE run_id = ?').get(id) });
    assert.deepEqual(getAnn('r-excl'), { normal_override: 'exclude', deep_override: 'exclude' });
    assert.deepEqual(getAnn('r-force'), { normal_override: 'include', deep_override: 'include' });
    assert.deepEqual(getAnn('r-auto'), { normal_override: null, deep_override: null });
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('independent normalOverride and deepOverride, defaults, validation, auto-clear, and onlySinceLastDeep', () => {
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
    const { swarmFbCoord, swarmPlainCoord, otherChatId } = seedV2Cohorts(ws);
    store.sync();

    const list0 = store.listRuns().runs;
    const other0 = list0.find((r) => r.runId === otherChatId);
    assert.equal(other0.normalIncluded, false);
    assert.equal(other0.deepIncluded, false);
    assert.equal(other0.normalDefault, false);
    assert.equal(other0.deepDefault, false);

    // Exclude swarmFbCoord from Normal ONLY -> quickRuns drops from 2 to 1, deepRuns stays 2
    store.annotateRun({ runId: swarmFbCoord, normalOverride: 'exclude' });
    let ac = store.getActionCounts();
    assert.equal(ac.quickRuns, 1);
    assert.equal(ac.deepRuns, 2);
    assert.equal(ac.excludedRuns, 0);

    // Include Other in Normal ONLY -> quickRuns rises to 2, deepRuns stays 2
    const incOther = store.annotateRun({ runId: otherChatId, normalOverride: 'include' });
    assert.equal(incOther.annotations.normalOverride, 'include');
    assert.equal(incOther.annotations.deepOverride, null);
    ac = store.getActionCounts();
    assert.equal(ac.quickRuns, 2);
    assert.equal(ac.deepRuns, 2);

    // markNormalRetro: true auto-clears normalOverride: 'include'
    const markedNormal = store.annotateRun({ runId: otherChatId, markNormalRetro: true });
    assert.equal(markedNormal.annotations.normalOverride, null);
    assert.ok(markedNormal.annotations.normalRetroAt);
    assert.equal(store.inspectRun(otherChatId).run.normalIncluded, false);

    // Reset swarmFbCoord normalOverride via 'auto' -> reverts to natural default (included)
    const autoRes = store.annotateRun({ runId: swarmFbCoord, normalOverride: 'auto' });
    assert.equal(autoRes.annotations.normalOverride, null);
    assert.equal(store.inspectRun(swarmFbCoord).run.normalIncluded, true);

    // Mark swarmPlainCoord as deep-retro'd and verify inspectRun honors onlySinceLastDeep
    store.annotateRun({ runId: swarmPlainCoord, markDeepRetro: true });
    const dOff = store.inspectRun(swarmPlainCoord, { onlySinceLastDeep: false });
    const dOn = store.inspectRun(swarmPlainCoord, { onlySinceLastDeep: true });
    assert.equal(dOff.run.deepDefault, true);
    assert.equal(dOff.run.deepIncluded, true);
    assert.equal(dOn.run.deepDefault, false);
    assert.equal(dOn.run.deepIncluded, false);
    assert.equal(dOn.run.deepReason, 'Already in deep retro');

    // Q3: deepRetroAt != null excludes from default Quick Retro unless normalOverride === 'include'
    assert.equal(dOff.run.normalDefault, false);
    assert.equal(dOff.run.normalIncluded, false);
    assert.equal(dOff.run.normalReason, 'Already in deep retro');
    const ovNormInc = store.annotateRun({ runId: swarmPlainCoord, normalOverride: 'include' });
    assert.equal(ovNormInc.annotations.normalOverride, 'include');
    const dNormInc = store.inspectRun(swarmPlainCoord);
    assert.equal(dNormInc.run.normalIncluded, true);
    assert.equal(dNormInc.run.normalReason, 'Included (manual)');
    store.annotateRun({ runId: swarmPlainCoord, normalOverride: 'auto' });
    assert.equal(store.inspectRun(swarmPlainCoord).run.normalIncluded, false);

    // Deep manual include overrides onlySinceLastDeep and auto-clears on markDeepRetro: true
    store.annotateRun({ runId: swarmPlainCoord, deepOverride: 'include' });
    assert.equal(store.inspectRun(swarmPlainCoord, { onlySinceLastDeep: true }).run.deepIncluded, true);
    const clearedDeep = store.annotateRun({ runId: swarmPlainCoord, markDeepRetro: true });
    assert.equal(clearedDeep.annotations.deepOverride, null);

    // Invalid override values throw INVALID_ARGUMENT
    assert.throws(
      () => store.annotateRun({ runId: swarmFbCoord, normalOverride: 'bogus' }),
      (err) => err?.code === 'INVALID_ARGUMENT',
    );
    assert.throws(
      () => store.annotateRun({ runId: swarmFbCoord, deepOverride: 'invalid' }),
      (err) => err?.code === 'INVALID_ARGUMENT',
    );
  } finally {
    store.close();
    ws.cleanup();
  }
});
