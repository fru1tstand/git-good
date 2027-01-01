/**
 * SQLite schema v7, idempotent migrations, WAL initializer, shared SQL templates,
 * and tree resolution for skill-retro using built-in node:sqlite.
 */

import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { classifyTreeWorkflow } from './eligibility.mjs';

export const SCHEMA_VERSION = 7;
export const EXTRACTOR_VERSION = 11;

const DDL = `
PRAGMA journal_mode = WAL;
PRAGMA foreign_keys = ON;
PRAGMA busy_timeout = 5000;

CREATE TABLE IF NOT EXISTS conversations (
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
  extractor_version INTEGER NOT NULL DEFAULT 11, indexed_at TEXT NOT NULL,
  prompt_title TEXT, has_feedback INTEGER NOT NULL DEFAULT 0, has_swarm_harder INTEGER NOT NULL DEFAULT 0,
  has_retro INTEGER NOT NULL DEFAULT 0,
  service_parent_id TEXT, service_root_id TEXT,
  called_swarm_tool INTEGER NOT NULL DEFAULT 0, tool_error_count INTEGER NOT NULL DEFAULT 0,
  skill_version TEXT,
  called_retro_mcp INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_conv_root_id ON conversations(root_id);
CREATE INDEX IF NOT EXISTS idx_conv_repo_started ON conversations(is_repo_match, started_at);
CREATE INDEX IF NOT EXISTS idx_conv_batch_id ON conversations(batch_id);
CREATE INDEX IF NOT EXISTS idx_conv_parent_id ON conversations(parent_id);

CREATE TABLE IF NOT EXISTS cache_spikes (
  conversation_id TEXT NOT NULL, step_index INTEGER NOT NULL, created_at TEXT, model TEXT,
  input_tokens INTEGER NOT NULL, gap_sec INTEGER NOT NULL, likely_cause TEXT NOT NULL,
  PRIMARY KEY (conversation_id, step_index), FOREIGN KEY (conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS tool_failures (
  conversation_id TEXT NOT NULL, step_index INTEGER NOT NULL, created_at TEXT, tool_name TEXT,
  category TEXT NOT NULL, exit_code INTEGER, signature TEXT NOT NULL,
  PRIMARY KEY (conversation_id, step_index), FOREIGN KEY (conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS run_annotations (
  run_id TEXT PRIMARY KEY, tags_json TEXT NOT NULL DEFAULT '[]', baseline_label TEXT, outcome TEXT, notes TEXT,
  reviewed_at TEXT, normal_retro_at TEXT, deep_retro_at TEXT,
  excluded INTEGER NOT NULL DEFAULT 0, force_include INTEGER NOT NULL DEFAULT 0,
  normal_override TEXT, deep_override TEXT, updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS ui_feedback_comments (
  uid TEXT PRIMARY KEY, target_id TEXT NOT NULL, tab TEXT NOT NULL, selector TEXT NOT NULL,
  source_file TEXT, text_snippet TEXT, viewport TEXT, comment_text TEXT NOT NULL, created_at TEXT NOT NULL, updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS imported_metrics (
  run_id TEXT PRIMARY KEY, captured_at TEXT, title TEXT, workflow TEXT, agent_count INTEGER, models_json TEXT,
  wall_clock_sec INTEGER, active_sec INTEGER, turns INTEGER, steps INTEGER,
  uncached_input_tokens INTEGER, cache_read_tokens INTEGER, cache_hit_pct REAL, output_tokens INTEGER,
  peak_context_tokens INTEGER, non_cold_spikes INTEGER, non_cold_spike_tokens INTEGER,
  spurious_wakeup_turns INTEGER, fix_rounds INTEGER, outcome TEXT, tags_json TEXT, source_file TEXT, imported_at TEXT NOT NULL,
  skill_version TEXT
);

CREATE TABLE IF NOT EXISTS sync_meta (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL
);
`;

export const SQL_UPSERT_CONV = `
  INSERT INTO conversations (
    id, parent_id, root_id, role, project_id, project_name, is_repo_match, title, archived,
    workflow, batch_id, started_at, ended_at, wall_clock_sec, active_sec, longest_gap_sec,
    active_intervals_json, turns, steps, uncached_input_tokens, cache_read_tokens, output_tokens,
    peak_context_tokens, cold_start_tokens, non_cold_spikes, non_cold_spike_tokens,
    failed_command_count, sandbox_denial_count, edit_failure_count, duplicate_read_count,
    spurious_wakeup_turns, fan_in_wait_turns, truncated_step_count, models_json, skills_json, self_eval_json,
    batch_meta_json, metadata_source, transcript_mtime_ms, transcript_size, self_eval_mtime_ms,
    extractor_version, indexed_at, prompt_title, has_feedback, has_swarm_harder, has_retro,
    service_parent_id, service_root_id, called_swarm_tool, tool_error_count, skill_version, called_retro_mcp
  ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
  ON CONFLICT(id) DO UPDATE SET
    parent_id = excluded.parent_id, root_id = excluded.root_id, role = excluded.role,
    project_id = CASE WHEN conversations.metadata_source = 'service' AND conversations.project_id IS NOT NULL THEN conversations.project_id ELSE excluded.project_id END,
    project_name = COALESCE(excluded.project_name, conversations.project_name),
    is_repo_match = excluded.is_repo_match,
    title = CASE WHEN conversations.metadata_source = 'service' AND conversations.title IS NOT NULL THEN conversations.title ELSE COALESCE(excluded.title, conversations.title) END,
    archived = CASE WHEN conversations.metadata_source = 'service' THEN conversations.archived ELSE excluded.archived END,
    workflow = excluded.workflow, batch_id = excluded.batch_id,
    started_at = excluded.started_at, ended_at = excluded.ended_at,
    wall_clock_sec = excluded.wall_clock_sec, active_sec = excluded.active_sec, longest_gap_sec = excluded.longest_gap_sec,
    active_intervals_json = excluded.active_intervals_json, turns = excluded.turns, steps = excluded.steps,
    uncached_input_tokens = excluded.uncached_input_tokens, cache_read_tokens = excluded.cache_read_tokens, output_tokens = excluded.output_tokens,
    peak_context_tokens = excluded.peak_context_tokens, cold_start_tokens = excluded.cold_start_tokens,
    non_cold_spikes = excluded.non_cold_spikes, non_cold_spike_tokens = excluded.non_cold_spike_tokens,
    failed_command_count = excluded.failed_command_count, sandbox_denial_count = excluded.sandbox_denial_count,
    edit_failure_count = excluded.edit_failure_count, duplicate_read_count = excluded.duplicate_read_count,
    spurious_wakeup_turns = excluded.spurious_wakeup_turns, fan_in_wait_turns = excluded.fan_in_wait_turns,
    truncated_step_count = excluded.truncated_step_count,
    models_json = excluded.models_json, skills_json = excluded.skills_json,
    self_eval_json = excluded.self_eval_json, batch_meta_json = excluded.batch_meta_json,
    metadata_source = conversations.metadata_source,
    service_parent_id = conversations.service_parent_id, service_root_id = conversations.service_root_id,
    transcript_mtime_ms = excluded.transcript_mtime_ms, transcript_size = excluded.transcript_size,
    self_eval_mtime_ms = excluded.self_eval_mtime_ms, extractor_version = excluded.extractor_version,
    indexed_at = excluded.indexed_at, prompt_title = excluded.prompt_title,
    has_feedback = excluded.has_feedback, has_swarm_harder = excluded.has_swarm_harder,
    has_retro = excluded.has_retro,
    called_swarm_tool = excluded.called_swarm_tool, tool_error_count = excluded.tool_error_count,
    skill_version = excluded.skill_version,
    called_retro_mcp = excluded.called_retro_mcp
`;

export const SQL_UPSERT_IMPORTED = `
  INSERT OR REPLACE INTO imported_metrics (
    run_id, captured_at, title, workflow, agent_count, models_json, wall_clock_sec,
    active_sec, turns, steps, uncached_input_tokens, cache_read_tokens, cache_hit_pct,
    output_tokens, peak_context_tokens, non_cold_spikes, non_cold_spike_tokens,
    spurious_wakeup_turns, fix_rounds, outcome, tags_json, source_file, imported_at, skill_version
  ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
`;

function ensureColumn(db, table, col, ddlDef) {
  const cols = db.prepare(`PRAGMA table_info(${table})`).all();
  if (!cols.some((c) => c.name === col)) {
    db.exec(`ALTER TABLE ${table} ADD COLUMN ${col} ${ddlDef}`);
  }
}

export function migrateDatabase(db) {
  ensureColumn(db, 'conversations', 'prompt_title', 'TEXT');
  ensureColumn(db, 'conversations', 'has_feedback', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'conversations', 'has_swarm_harder', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'conversations', 'has_retro', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'conversations', 'fan_in_wait_turns', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'conversations', 'service_parent_id', 'TEXT');
  ensureColumn(db, 'conversations', 'service_root_id', 'TEXT');
  ensureColumn(db, 'conversations', 'called_swarm_tool', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'conversations', 'tool_error_count', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'conversations', 'skill_version', 'TEXT');
  ensureColumn(db, 'conversations', 'called_retro_mcp', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'imported_metrics', 'skill_version', 'TEXT');

  ensureColumn(db, 'run_annotations', 'normal_retro_at', 'TEXT');
  ensureColumn(db, 'run_annotations', 'deep_retro_at', 'TEXT');
  ensureColumn(db, 'run_annotations', 'excluded', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'run_annotations', 'force_include', 'INTEGER NOT NULL DEFAULT 0');
  ensureColumn(db, 'run_annotations', 'normal_override', 'TEXT');
  ensureColumn(db, 'run_annotations', 'deep_override', 'TEXT');

  const prevRow = db.prepare(`SELECT value FROM sync_meta WHERE key = 'schema_version'`).get();
  const prevSchemaVer = Number(prevRow?.value) || 0;
  if (prevSchemaVer < 4) {
    db.exec(
      "UPDATE run_annotations SET normal_override = 'exclude', deep_override = 'exclude' WHERE excluded = 1 AND normal_override IS NULL AND deep_override IS NULL;",
    );
    db.exec(
      "UPDATE run_annotations SET normal_override = 'include', deep_override = 'include' WHERE force_include = 1 AND excluded = 0 AND normal_override IS NULL AND deep_override IS NULL;",
    );
  }

  db.exec('UPDATE run_annotations SET normal_retro_at = reviewed_at WHERE reviewed_at IS NOT NULL AND normal_retro_at IS NULL;');
  db.prepare(`INSERT OR REPLACE INTO sync_meta (key, value) VALUES ('schema_version', ?)`).run(String(SCHEMA_VERSION));
}

export function openDatabase(dbPath) {
  fs.mkdirSync(path.dirname(dbPath), { recursive: true });
  const db = new DatabaseSync(dbPath);
  db.exec(DDL);
  migrateDatabase(db);
  return db;
}

const parseJsonObject = (raw) => {
  if (!raw || typeof raw !== 'string') return null;
  try {
    const v = JSON.parse(raw);
    return v && typeof v === 'object' ? v : null;
  } catch {
    return null;
  }
};

export function resolveConversationTrees(db, { repoProjectId = null } = {}) {
  const rows = db.prepare(
    'SELECT id, parent_id, service_parent_id, service_root_id, role, project_id, metadata_source, is_repo_match, batch_id, workflow, has_feedback, has_swarm_harder, has_retro, called_swarm_tool, called_retro_mcp, self_eval_json, skill_version FROM conversations',
  ).all();
  const byId = new Map(rows.map((r) => [r.id, r]));
  const groups = new Map();

  const effParent = (r) => {
    const p = r.service_parent_id || r.parent_id || null;
    return p && p !== r.id ? p : null;
  };

  for (const row of rows) {
    let rid = null;
    if (row.service_root_id && byId.has(row.service_root_id)) {
      rid = row.service_root_id;
    } else {
      let cur = row;
      const seen = new Set([cur.id]);
      let ep = effParent(cur);
      while (ep && !seen.has(ep)) {
        const parent = byId.get(ep);
        if (!parent) break;
        seen.add(parent.id);
        cur = parent;
        ep = effParent(cur);
      }
      rid = ep && !byId.has(ep) ? ep : cur.id;
    }
    if (!groups.has(rid)) groups.set(rid, []);
    groups.get(rid).push(row);
  }

  const upd = db.prepare('UPDATE conversations SET root_id = ?, is_repo_match = ?, batch_id = ?, batch_meta_json = CASE WHEN ? = 1 THEN NULL ELSE batch_meta_json END, has_feedback = CASE WHEN ? = 1 THEN 0 ELSE has_feedback END, workflow = ?, role = ?, skill_version = ? WHERE id = ?');
  db.exec('BEGIN');
  try {
    for (const [rid, members] of groups.entries()) {
      const rootRow = members.find((m) => m.id === rid) || members[0];
      const anyRepo = repoProjectId && rootRow.metadata_source === 'service' && rootRow.project_id
        ? (rootRow.project_id === repoProjectId ? 1 : 0)
        : (members.some((m) => m.is_repo_match === 1) ? 1 : 0);
      const selfEval = parseJsonObject(rootRow?.self_eval_json || members.find((m) => m.self_eval_json)?.self_eval_json);
      const treeClass = classifyTreeWorkflow(members, selfEval);
      const isRetroTree = treeClass.runKind === 'swarm-retro' ? 1 : 0;
      const sharedBatch = isRetroTree ? null : (rootRow.batch_id || members.find((m) => m.batch_id)?.batch_id || null);
      const sharedSkillVersion = rootRow.skill_version || members.find((m) => m.skill_version)?.skill_version || null;

      for (const m of members) {
        const wf = !treeClass.anyRetro && !treeClass.anySwarm && m.workflow === 'unknown' ? 'unknown' : treeClass.workflow;
        const role = m.id !== rid && m.role === 'coordinator'
          ? 'worker'
          : m.id === rid && treeClass.anySwarmTool && treeClass.hasWorkers && m.role === 'solo'
            ? 'coordinator'
            : m.role;
        upd.run(rid ?? null, anyRepo, sharedBatch ?? null, isRetroTree, isRetroTree, wf ?? null, role ?? 'solo', sharedSkillVersion ?? null, m.id);
      }
    }
    db.exec('COMMIT');
  } catch (err) {
    db.exec('ROLLBACK');
    throw err;
  }
}

export function buildConvRowParams(id, p, { seData, batchMeta, proj, isRepoMatch, role, workflow, title, tStat, seMtime, batchId, hasFeedback, hasRetro, hasSwarmHarder, calledSwarmTool, calledRetroMcpTool, toolErrorCount, skillVersion }) {
  const retroFlag = hasRetro !== undefined ? (hasRetro ? 1 : 0) : (p.hasRetro ? 1 : 0);
  const resolvedBatchId = batchId !== undefined ? batchId : (retroFlag ? null : (p.batchId || seData?.batchId || null));
  const feedbackFlag = hasFeedback !== undefined ? (hasFeedback ? 1 : 0) : (retroFlag ? 0 : (p.hasFeedback ? 1 : 0));
  const swarmHarderFlag = hasSwarmHarder !== undefined ? (hasSwarmHarder ? 1 : 0) : (p.hasSwarmHarder ? 1 : 0);
  const swarmToolFlag = calledSwarmTool !== undefined ? (calledSwarmTool ? 1 : 0) : (p.calledSwarmTool ? 1 : 0);
  const retroMcpFlag = calledRetroMcpTool !== undefined ? (calledRetroMcpTool ? 1 : 0) : (p.calledRetroMcpTool ? 1 : 0);
  const toolErrVal = toolErrorCount ?? p.toolErrorCount ?? 0;
  return [
    id, p.parentId ?? null, p.parentId ?? id, role ?? 'solo', proj.projectId ?? null,
    proj.projectName ?? null, isRepoMatch, title ?? null, 0, workflow ?? 'standard', resolvedBatchId,
    p.startedAt ?? seData?.capturedAt ?? null, p.endedAt ?? seData?.capturedAt ?? null,
    p.wallClockSec ?? 0, p.activeSec ?? 0, p.longestGapSec ?? 0, JSON.stringify(p.activeIntervals || []),
    p.turns ?? 0, p.steps ?? 0, p.uncachedInputTokens ?? 0, p.cacheReadTokens ?? 0, p.outputTokens ?? 0,
    p.peakContextTokens ?? 0, p.coldStartTokens ?? 0, p.nonColdSpikes ?? 0, p.nonColdSpikeTokens ?? 0,
    p.failedCommandCount ?? 0, p.sandboxDenialCount ?? 0, p.editFailureCount ?? 0, p.duplicateReadCount ?? 0,
    p.spuriousWakeupTurns ?? 0, p.fanInWaitTurns ?? 0, p.truncatedStepCount ?? 0, JSON.stringify(p.models || {}),
    JSON.stringify(p.skillsLoaded || []), seData ? JSON.stringify(seData) : null,
    batchMeta ? JSON.stringify(batchMeta) : null, 'disk', tStat.mtimeMs ?? 0, tStat.size ?? 0,
    seMtime ?? 0, EXTRACTOR_VERSION, new Date().toISOString(),
    p.promptTitle ?? null, feedbackFlag, swarmHarderFlag, retroFlag, null, null,
    swarmToolFlag, toolErrVal, skillVersion ?? null, retroMcpFlag,
  ];
}
