/**
 * SQLite incremental sync, swarm tree rollups, v3 annotations, and run queries.
 */

import fs from 'node:fs';
import path from 'node:path';
import { createCodedError, getPaths } from './paths.mjs';
import {
  buildConvRowParams, EXTRACTOR_VERSION, openDatabase, resolveConversationTrees, SQL_UPSERT_CONV, SQL_UPSERT_IMPORTED,
} from './schema.mjs';
import { loadOrInitPricing } from './pricing.mjs';
import { DEEP_RETRO_RECOMMENDED_RUNS, isInFlightRun, resolveNextAnnotationOverrides } from './eligibility.mjs';
import { classifySingleWorkflow } from './failure-classifier.mjs';
import { parseTranscriptFile } from './transcript-parser.mjs';
import { buildSingleRunRecord, inspectRunById } from './run-inspector.mjs';
import {
  mapImportedRow, matchWorkspaceToProjects, parseJsonSafe, readBatchMeta, readProjectsIndex, readSelfEval, rollupLiveGroup,
} from './self-eval-reader.mjs';
import { loadSkillVersionHistory, normalizeSkillVersion, resolveSkillVersionAt } from './skill-version.mjs';

const EMPTY_PARSED = {
  role: 'coordinator', parentId: null, batchId: null, workflow: 'swarm-harder',
  promptTitle: null, hasFeedback: false, hasSwarmHarder: true, hasRetro: false, calledSwarmTool: true, calledRetroMcpTool: false,
  startedAt: null, endedAt: null, wallClockSec: 0, activeSec: 0, longestGapSec: 0,
  activeIntervals: [], turns: 0, steps: 0, uncachedInputTokens: 0, cacheReadTokens: 0,
  outputTokens: 0, peakContextTokens: 0, coldStartTokens: 0, nonColdSpikes: 0, nonColdSpikeTokens: 0,
  failedCommandCount: 0, sandboxDenialCount: 0, editFailureCount: 0, toolErrorCount: 0, duplicateReadCount: 0,
  spuriousWakeupTurns: 0, fanInWaitTurns: 0, truncatedStepCount: 0, models: {}, skillsLoaded: [], workspacePaths: [],
  cacheSpikes: [], toolFailures: [],
};

const normOptStr = (v) => (typeof v === 'string' && v.trim() ? v.trim() : null);

export function createIndexStore(options = {}) {
  const paths = getPaths(options);
  const db = openDatabase(paths.dbPath);

  const getMeta = (key) => db.prepare('SELECT value FROM sync_meta WHERE key = ?').get(key)?.value ?? null;
  const setMeta = (key, val) => db.prepare('INSERT OR REPLACE INTO sync_meta (key, value) VALUES (?, ?)').run(key, String(val ?? ''));
  const withTx = (fn) => { db.exec('BEGIN'); try { const r = fn(); db.exec('COMMIT'); return r; } catch (err) { db.exec('ROLLBACK'); throw err; } };

  function sync({ force = false, allowPartial = false } = {}) {
    const startMs = Date.now();
    const projectsIndex = readProjectsIndex(paths.projectsDir, paths.repoRoot);
    const skillVersionHistory = loadSkillVersionHistory(paths.repoRoot, { execGit: options.execGit });
    const existing = new Map(
      db.prepare('SELECT id, transcript_mtime_ms, transcript_size, self_eval_mtime_ms, extractor_version FROM conversations')
        .all().map((r) => [r.id, r]),
    );

    let scanned = 0, updated = 0, skipped = 0, selfEvalsFound = 0, batchesJoined = 0;
    if (fs.existsSync(paths.brainDir)) {
      const dirEntries = fs.readdirSync(paths.brainDir, { withFileTypes: true }).filter((e) => e.isDirectory());
      let visibleCount = 0;
      for (const ent of dirEntries) {
        const d = path.join(paths.brainDir, ent.name);
        if (fs.existsSync(path.join(d, '.system_generated', 'logs', 'transcript.jsonl')) || fs.existsSync(path.join(d, 'scratch', 'self-eval.json'))) visibleCount += 1;
      }
      if (!allowPartial && dirEntries.length >= 5 && existing.size >= 5 && visibleCount <= Math.max(2, Math.floor(existing.size * 0.05))) {
        throw createCodedError(
          `Sandbox-restricted brain scan detected (${visibleCount}/${dirEntries.length} dirs readable vs ${existing.size} indexed). Run MCP retro_sync or retry CLI with BypassSandbox: true.`,
          'SANDBOX_RESTRICTED',
        );
      }

      const upsertConv = db.prepare(SQL_UPSERT_CONV);
      const delSpikes = db.prepare('DELETE FROM cache_spikes WHERE conversation_id = ?');
      const insSpike = db.prepare('INSERT INTO cache_spikes (conversation_id, step_index, created_at, model, input_tokens, gap_sec, likely_cause) VALUES (?,?,?,?,?,?,?)');
      const delFailures = db.prepare('DELETE FROM tool_failures WHERE conversation_id = ?');
      const insFailure = db.prepare('INSERT INTO tool_failures (conversation_id, step_index, created_at, tool_name, category, exit_code, signature) VALUES (?,?,?,?,?,?,?)');

      for (const ent of dirEntries) {
        const convDir = path.join(paths.brainDir, ent.name);
        const transcriptPath = path.join(convDir, '.system_generated', 'logs', 'transcript.jsonl');
        const hasTranscript = fs.existsSync(transcriptPath);
        const evalRes = readSelfEval(convDir);
        if (!hasTranscript && !evalRes) continue;
        scanned += 1;

        const tStat = hasTranscript ? fs.statSync(transcriptPath) : { mtimeMs: 0, size: 0 };
        const seMtime = evalRes?.mtimeMs ?? 0;
        const prev = existing.get(ent.name);
        if (!force && prev && prev.extractor_version === EXTRACTOR_VERSION && prev.transcript_mtime_ms === tStat.mtimeMs && prev.transcript_size === tStat.size && prev.self_eval_mtime_ms === seMtime) {
          skipped += 1;
          continue;
        }

        const p = hasTranscript
          ? parseTranscriptFile(transcriptPath, { conversationId: ent.name, repoRoot: paths.repoRoot, appDataDir: paths.appDataDir })
          : { ...EMPTY_PARSED, hasFeedback: Boolean(evalRes?.data?.batchId) };
        const seData = evalRes?.data ?? null;
        if (seData) selfEvalsFound += 1;
        const calledRetroMcpTool = Boolean(p.calledRetroMcpTool);
        const explicitNonRetroSe = Boolean(seData?.workflow && !/retro/i.test(seData.workflow));
        const hasRetro = Boolean(calledRetroMcpTool || /retro/i.test(seData?.workflow || '') || (!explicitNonRetroSe && p.hasRetro));
        const batchId = hasRetro ? null : (p.batchId || seData?.batchId || null);
        const batchMeta = batchId ? readBatchMeta(paths.batchesDir, batchId) : null;
        if (batchMeta) batchesJoined += 1;
        const proj = matchWorkspaceToProjects(p.workspacePaths, { repoRoot: paths.repoRoot, projectsIndex });
        const isRepoMatch = proj.isRepoMatch || Boolean(seData || batchMeta) ? 1 : 0;
        const role = seData && p.role === 'solo' ? 'coordinator' : p.role;
        const hasSwarmHarder = Boolean(p.hasSwarmHarder || seData);
        const calledSwarmTool = Boolean(p.calledSwarmTool || seData);
        const hasFeedback = Boolean(!hasRetro && (p.hasFeedback || batchId || (seData?.workflow && /feedback/i.test(seData.workflow))));
        const workflow = p.steps === 0 && !seData
          ? 'unknown'
          : classifySingleWorkflow({ steps: Math.max(1, p.steps || 0), role, calledSwarmTool, hasRetro, hasSwarmHarder, hasFeedback });
        const title = seData?.title || batchMeta?.title || null;
        const resolvedSkillVersion =
          normalizeSkillVersion(seData?.skillVersion) ||
          normalizeSkillVersion(batchMeta?.skillVersion) ||
          resolveSkillVersionAt(skillVersionHistory, p.startedAt ?? seData?.capturedAt);

        withTx(() => {
          upsertConv.run(...buildConvRowParams(ent.name, p, { seData, batchId, batchMeta, proj, isRepoMatch, role, workflow, title, tStat, seMtime, hasFeedback, hasRetro, hasSwarmHarder, calledSwarmTool, calledRetroMcpTool, toolErrorCount: p.toolErrorCount ?? 0, skillVersion: resolvedSkillVersion }));
          delSpikes.run(ent.name);
          for (const sp of p.cacheSpikes) insSpike.run(ent.name, sp.step_index, sp.created_at ?? null, sp.model ?? null, sp.input_tokens ?? 0, sp.gap_sec ?? 0, sp.likely_cause ?? 'replica_cache_miss');
          delFailures.run(ent.name);
          for (const tf of p.toolFailures) insFailure.run(ent.name, tf.step_index, tf.created_at ?? null, tf.tool_name ?? null, tf.category ?? 'command_error', tf.exit_code ?? null, tf.signature ?? 'error');
          updated += 1;
        });
      }
    }

    resolveConversationTrees(db, { repoProjectId: projectsIndex.repoProjectId });
    const lastSyncAt = new Date().toISOString();
    const stats = { scanned, updated, skipped, selfEvalsFound, batchesJoined, durationMs: Date.now() - startMs, lastSyncAt };
    setMeta('last_sync_at', lastSyncAt);
    setMeta('last_sync_stats_json', JSON.stringify(stats));
    return stats;
  }

  function listRuns(filters = {}) {
    const includeExcluded = filters.includeExcluded !== false;
    const onlySinceLastDeep = Boolean(filters.onlySinceLastDeep);
    const pricing = loadOrInitPricing(paths.pricingPath);
    const convs = db.prepare('SELECT * FROM conversations').all();
    const annMap = new Map(db.prepare('SELECT * FROM run_annotations').all().map((a) => [a.run_id, a]));
    const impRows = db.prepare('SELECT * FROM imported_metrics').all();
    const impMap = new Map(impRows.map((im) => [im.run_id, im]));
    const tagSet = new Set();
    const skillVersionMaxStarted = new Map();
    const groups = new Map();
    for (const c of convs) { const rid = c.root_id || c.id; if (!groups.has(rid)) groups.set(rid, []); groups.get(rid).push(c); }
    const runs = [];
    const trackRun = (run) => {
      run.tags.forEach((t) => tagSet.add(t));
      if (run.skillVersion) {
        const cur = skillVersionMaxStarted.get(run.skillVersion) || '';
        const ts = run.startedAt || '';
        if (ts >= cur) skillVersionMaxStarted.set(run.skillVersion, ts);
      }
      runs.push(run);
    };
    for (const [runId, members] of groups.entries()) trackRun(rollupLiveGroup(runId, members, { imp: impMap.get(runId), ann: annMap.get(runId), pricing, onlySinceLastDeep, nowMs: filters.nowMs }));
    for (const imp of impRows) if (!groups.has(imp.run_id)) trackRun(mapImportedRow(imp, annMap.get(imp.run_id), { onlySinceLastDeep }));

    const filtered = runs.filter((r) => {
      if (!filters.allProjects && !r.isRepoMatch && !r.forceInclude) return false;
      if (!includeExcluded && r.excluded) return false;
      if (filters.runKind && r.runKind !== filters.runKind) return false;
      if (filters.normalEligibleOnly && !r.normalIncluded) return false;
      if (filters.deepEligibleOnly && !r.deepIncluded) return false;
      if (filters.workflow && r.workflow !== filters.workflow) return false;
      if (filters.batchOnly && !r.batchId) return false;
      if (filters.verdict && r.verdict !== filters.verdict) return false;
      if (filters.skill && !r.skillsLoaded.includes(filters.skill)) return false;
      if (filters.skillVersion && r.skillVersion !== filters.skillVersion) return false;
      if (filters.tag && !r.tags.includes(filters.tag)) return false;
      if (filters.unreviewedOnly && r.reviewed) return false;
      if (filters.since && r.startedAt && r.startedAt < filters.since) return false;
      if (filters.until && r.startedAt && r.startedAt > filters.until) return false;
      return true;
    });

    const sorters = {
      uncachedTokens: (a, b) => b.uncachedInputTokens - a.uncachedInputTokens,
      uncachedInputTokens: (a, b) => b.uncachedInputTokens - a.uncachedInputTokens,
      cacheHitPct: (a, b) => a.cacheHitPct - b.cacheHitPct,
      activeSec: (a, b) => b.activeSec - a.activeSec,
      failures: (a, b) => b.failedCommandCount - a.failedCommandCount,
      spikes: (a, b) => b.nonColdSpikes - a.nonColdSpikes,
    };
    filtered.sort(sorters[filters.sortBy || 'startedAt'] || ((a, b) => String(b.startedAt || '').localeCompare(String(a.startedAt || ''))));

    const availableSkillVersions = Array.from(skillVersionMaxStarted.entries())
      .sort((a, b) => String(b[1] || '').localeCompare(String(a[1] || '')) || b[0].localeCompare(a[0])).map(([sv]) => sv);
    const limit = filters.limit != null ? Math.max(1, Number(filters.limit)) : 50;
    return {
      runs: filtered.slice(0, limit), totalRuns: filtered.length,
      totalConversations: filtered.reduce((s, r) => s + (r.agentCount || 1), 0),
      availableTags: Array.from(tagSet).sort(), availableSkillVersions,
    };
  }

  function getActionCounts(filters = {}) {
    const onlySinceLastDeep = Boolean(filters.onlySinceLastDeep);
    const nowMs = filters.nowMs ?? Date.now();
    const { runs } = listRuns({ ...filters, includeExcluded: true, unreviewedOnly: false, deepEligibleOnly: false, normalEligibleOnly: false, onlySinceLastDeep, limit: 2000, nowMs });
    const normalRuns = runs.filter((r) => r.normalIncluded), deepRunsList = runs.filter((r) => r.deepIncluded);
    const quickRuns = normalRuns.length, quickConversations = normalRuns.reduce((s, r) => s + (r.agentCount || 1), 0);
    const quickRetroList = normalRuns.filter((r) => r.runKind === 'swarm-retro'), deepRetroRuns = deepRunsList.filter((r) => r.runKind === 'swarm-retro').length;
    const deepReadyProductRuns = runs.filter((r) => r.isRepoMatch && (r.runKind === 'swarm' || r.runKind === 'swarm-feedback') && !r.deepRetroAt && r.deepOverride !== 'exclude' && !(r.excluded && r.deepOverride !== 'include') && !isInFlightRun(r, nowMs)).length;
    return {
      quickRuns, quickConversations, quickFeatureRuns: quickRuns - quickRetroList.length, quickRetroRuns: quickRetroList.length,
      quickRetroConversations: quickRetroList.reduce((s, r) => s + (r.agentCount || 1), 0),
      unreviewedRuns: quickRuns, unreviewedConversations: quickConversations,
      deepRuns: deepRunsList.length, deepConversations: deepRunsList.reduce((s, r) => s + (r.agentCount || 1), 0),
      deepFeatureRuns: deepRunsList.length - deepRetroRuns, deepRetroRuns,
      deepReadyProductRuns, deepRecommendedRuns: DEEP_RETRO_RECOMMENDED_RUNS, deepReady: deepReadyProductRuns >= DEEP_RETRO_RECOMMENDED_RUNS,
      excludedRuns: runs.filter((r) => r.excluded).length, otherRuns: runs.filter((r) => r.runKind === 'other').length,
      alreadyNormalRetroRuns: runs.filter((r) => r.normalOverride !== 'exclude' && r.runKind !== 'other' && Boolean(r.normalRetroAt)).length,
      unDeepRetroRuns: runs.filter((r) => r.deepOverride !== 'exclude' && r.runKind !== 'other' && !r.deepRetroAt).length,
      totalGitGoodRuns: runs.filter((r) => r.isRepoMatch).length, onlySinceLastDeep, isReCheckFallback: false,
    };
  }

  function annotateRun(args) {
    const { runId, tags, addTags, removeTags, baselineLabel, outcome, notes, markReviewed, retroKind, markNormalRetro, markDeepRetro, excluded, forceInclude, normalOverride, deepOverride, onlySinceLastDeep } = args || {};
    if (!runId) throw createCodedError('runId is required', 'INVALID_ARGUMENT');
    const existing = db.prepare('SELECT * FROM run_annotations WHERE run_id = ?').get(runId);
    let currentTags = existing ? parseJsonSafe(existing.tags_json, []) : [...(buildSingleRunRecord(db, paths, runId)?.tags || [])];
    if (Array.isArray(tags)) currentTags = tags.map(String).filter(Boolean);
    if (Array.isArray(addTags)) for (const t of addTags) if (t && !currentTags.includes(String(t))) currentTags.push(String(t));
    if (Array.isArray(removeTags)) { const rem = new Set(removeTags.map(String)); currentTags = currentTags.filter((t) => !rem.has(t)); }

    const nowIso = new Date().toISOString();
    const nextBaseline = baselineLabel !== undefined ? baselineLabel : existing?.baseline_label ?? null;
    const nextOutcome = outcome !== undefined ? outcome : existing?.outcome ?? null;
    const nextNotes = notes !== undefined ? notes : existing?.notes ?? null;
    const applyNormal = markNormalRetro !== undefined ? markNormalRetro : retroKind === 'normal' ? true : markReviewed;
    const applyDeep = markDeepRetro !== undefined ? markDeepRetro : retroKind === 'deep' ? true : undefined;
    const nextNormal = applyNormal === true ? nowIso : applyNormal === false ? null : (existing?.normal_retro_at ?? existing?.reviewed_at ?? null);
    const nextReviewed = applyNormal === true ? nowIso : applyNormal === false ? null : (existing?.reviewed_at ?? null);
    const nextDeep = applyDeep === true ? nowIso : applyDeep === false ? null : (existing?.deep_retro_at ?? null);
    const ov = resolveNextAnnotationOverrides(existing, { excluded, forceInclude, normalOverride, deepOverride, applyNormal, applyDeep });

    db.prepare(`INSERT OR REPLACE INTO run_annotations (run_id, tags_json, baseline_label, outcome, notes, reviewed_at, normal_retro_at, deep_retro_at, excluded, force_include, normal_override, deep_override, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)`)
      .run(runId, JSON.stringify(currentTags), nextBaseline ?? null, nextOutcome ?? null, nextNotes ?? null, nextReviewed ?? null, nextNormal ?? null, nextDeep ?? null, ov.excluded, ov.forceInclude, ov.normalOverride ?? null, ov.deepOverride ?? null, nowIso);
    return {
      runId,
      annotations: { runId, tags: currentTags, baselineLabel: nextBaseline, outcome: nextOutcome, notes: nextNotes, reviewedAt: nextReviewed, normalRetroAt: nextNormal, deepRetroAt: nextDeep, excluded: Boolean(ov.excluded), forceInclude: Boolean(ov.forceInclude), normalOverride: ov.normalOverride, deepOverride: ov.deepOverride, updatedAt: nowIso },
      actionCounts: getActionCounts({ onlySinceLastDeep: Boolean(onlySinceLastDeep) }),
    };
  }

  function upsertImportedMetrics(rows) {
    const stmt = db.prepare(SQL_UPSERT_IMPORTED);
    const nowIso = new Date().toISOString();
    withTx(() => {
      for (const r of rows) stmt.run(r.run_id ?? null, r.captured_at ?? null, r.title ?? null, r.workflow ?? null, r.agent_count ?? null, r.models_json ?? null, r.wall_clock_sec ?? null, r.active_sec ?? null, r.turns ?? null, r.steps ?? null, r.uncached_input_tokens ?? null, r.cache_read_tokens ?? null, r.cache_hit_pct ?? null, r.output_tokens ?? null, r.peak_context_tokens ?? null, r.non_cold_spikes ?? null, r.non_cold_spike_tokens ?? null, r.spurious_wakeup_turns ?? null, r.fix_rounds ?? null, r.outcome ?? null, r.tags_json ?? '[]', r.source_file ?? null, r.imported_at ?? nowIso, r.skill_version ?? null);
    });
    return rows.length;
  }

  function syncMetadata({ conversations = [] } = {}) {
    const upd = db.prepare(`UPDATE conversations SET title = COALESCE(?, title), project_id = COALESCE(?, project_id), archived = CASE WHEN ? IS NOT NULL THEN ? ELSE archived END, service_parent_id = COALESCE(?, service_parent_id), service_root_id = COALESCE(?, service_root_id), metadata_source = 'service' WHERE id = ?`);
    let updated = 0;
    withTx(() => {
      for (const c of conversations) {
        const id = normOptStr(c?.id);
        if (!id) continue;
        const arch = typeof c.archived === 'boolean' ? (c.archived ? 1 : 0) : null;
        updated += upd.run(normOptStr(c.title), normOptStr(c.projectId), arch, arch, normOptStr(c.parentConversationId), normOptStr(c.rootConversationId), id).changes || 0;
        if (Array.isArray(c.tags) && c.tags.length) annotateRun({ runId: normOptStr(c.rootConversationId) || id, addTags: c.tags });
      }
    });
    resolveConversationTrees(db, { repoProjectId: readProjectsIndex(paths.projectsDir, paths.repoRoot).repoProjectId });
    setMeta('last_metadata_sync_at', new Date().toISOString());
    return { updated };
  }

  function setArchivedFlags(runIds, archived = true) {
    const ids = [...new Set((runIds || []).map((x) => normOptStr(x)).filter(Boolean))];
    if (!ids.length) return { updated: 0 };
    const ph = ids.map(() => '?').join(',');
    const sql = `UPDATE conversations SET archived = ?, metadata_source = 'service' WHERE id IN (${ph}) OR root_id IN (${ph})`;
    return withTx(() => ({ updated: db.prepare(sql).run(archived ? 1 : 0, ...ids, ...ids).changes || 0 }));
  }

  return {
    db, paths, sync, listRuns, getActionCounts,
    inspectRun: (runId, opts) => inspectRunById(db, paths, runId, opts),
    annotateRun, upsertImportedMetrics, syncMetadata, setArchivedFlags,
    getFailuresByConversationIds: (convIds) =>
      convIds.length ? db.prepare(`SELECT category, signature FROM tool_failures WHERE conversation_id IN (${convIds.map(() => '?').join(',')})`).all(...convIds) : [],
    getSyncStatus: () => {
      const p = parseJsonSafe(getMeta('last_sync_stats_json'), {});
      return {
        lastSyncAt: getMeta('last_sync_at'), lastMetadataSyncAt: getMeta('last_metadata_sync_at'),
        scanned: p.scanned ?? 0, updated: p.updated ?? 0,
        selfEvalsFound: db.prepare('SELECT COUNT(*) AS c FROM conversations WHERE self_eval_json IS NOT NULL').get()?.c ?? 0,
        batchesJoined: db.prepare('SELECT COUNT(DISTINCT batch_id) AS c FROM conversations WHERE batch_meta_json IS NOT NULL').get()?.c ?? 0,
      };
    },
    getPricingInfo: () => { const pr = loadOrInitPricing(paths.pricingPath); return { path: pr.path, isEstimate: pr.isEstimate, currencySymbol: pr.currencySymbol, models: pr.models }; },
    close: () => { try { db.close(); } catch { /* already closed */ } },
  };
}
