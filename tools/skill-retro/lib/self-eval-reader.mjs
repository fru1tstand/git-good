/**
 * Reads scratch/self-eval.json, .design-review/batches/<batchId>/batch.json,
 * Antigravity projects metadata, and builds pure swarm-tree rollup records.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { BATCH_ID_RE, normalizeComparePath, normalizeSlashPath } from './paths.mjs';
import { computeCostFromModels, mergeModelMaps } from './pricing.mjs';
import { classifyRunKind, classifyTreeWorkflow, computeRunEligibility, isInFlightRun, normalizeSelfEval, resolveOverridesFromRow, resolveRunTitle } from './eligibility.mjs';

export const parseJsonSafe = (raw, fallback) => {
  if (!raw || typeof raw !== 'string') return fallback;
  try {
    return JSON.parse(raw);
  } catch {
    return fallback;
  }
};

export const roundPct = (num, den) => (den > 0 ? Math.round((num / den) * 1000) / 10 : 0);

export function readSelfEval(convBrainDir) {
  if (!convBrainDir) return null;
  const evalPath = path.join(convBrainDir, 'scratch', 'self-eval.json');
  if (!fs.existsSync(evalPath)) return null;
  try {
    const stat = fs.statSync(evalPath);
    if (!stat.isFile()) return null;
    const normalized = normalizeSelfEval(JSON.parse(fs.readFileSync(evalPath, 'utf8')));
    if (!normalized) return null;
    return { data: normalized, mtimeMs: stat.mtimeMs };
  } catch {
    return null;
  }
}

export function readBatchMeta(batchesDir, batchId) {
  if (!batchesDir || !batchId || !BATCH_ID_RE.test(String(batchId))) return null;
  const batchJsonPath = path.join(batchesDir, String(batchId), 'batch.json');
  if (!fs.existsSync(batchJsonPath)) return null;
  try {
    const parsed = JSON.parse(fs.readFileSync(batchJsonPath, 'utf8'));
    if (!parsed || typeof parsed !== 'object') return null;
    const comments = Array.isArray(parsed.comments) ? parsed.comments : [];
    const snapshots = Array.isArray(parsed.snapshots) ? parsed.snapshots : [];
    const routesSet = new Set();
    const routeCommentCounts = {};
    const cleanRoute = (raw) =>
      typeof raw === 'string' ? raw.trim().replace(/^gg_route:/i, '') : '';
    const addRoute = (raw) => {
      const cleaned = cleanRoute(raw);
      if (cleaned) routesSet.add(cleaned);
    };
    if (Array.isArray(parsed.routes)) {
      for (const r of parsed.routes) addRoute(r);
    }
    for (const c of comments) {
      const r = cleanRoute(c?.routeName || c?.route);
      if (r) {
        routesSet.add(r);
        routeCommentCounts[r] = (routeCommentCounts[r] || 0) + 1;
      }
    }
    for (const s of snapshots) addRoute(s?.activeRoute || s?.routeName || s?.route);

    return {
      batchId: String(parsed.batchId || batchId),
      commentCount: typeof parsed.commentCount === 'number' ? parsed.commentCount : comments.length,
      routes: Array.from(routesSet),
      routeCommentCounts,
      snapshotCount: typeof parsed.snapshotCount === 'number' ? parsed.snapshotCount : snapshots.length,
      autoInstallAndSnap: Boolean(parsed.autoInstallAndSnap),
      skillVersion: typeof parsed.skillVersion === 'string' ? parsed.skillVersion : null,
      title: typeof parsed.title === 'string' ? parsed.title : null,
      createdAt: typeof parsed.createdAt === 'string' ? parsed.createdAt : null,
    };
  } catch {
    return null;
  }
}

function tryFileUriToPath(uri) {
  const raw = String(uri || '').trim();
  if (!raw) return '';
  if (!/^file:\/\//i.test(raw)) return path.resolve(raw);
  try {
    return path.resolve(fileURLToPath(raw));
  } catch {
    return '';
  }
}

export function readProjectsIndex(projectsDir, repoRoot) {
  if (!projectsDir || !fs.existsSync(projectsDir)) return { projects: [], repoProjectId: null, sidecarProjectIds: [] };
  const normalizedRepo = repoRoot ? normalizeComparePath(repoRoot) : '';
  const projects = [];
  const sidecarProjectIds = [];
  let repoProjectId = null;

  let entries = [];
  try {
    entries = fs.readdirSync(projectsDir);
  } catch {
    return { projects: [], repoProjectId: null, sidecarProjectIds: [] };
  }

  for (const name of entries) {
    if (!name.endsWith('.json')) continue;
    try {
      const parsed = JSON.parse(fs.readFileSync(path.join(projectsDir, name), 'utf8'));
      if (!parsed || typeof parsed !== 'object') continue;
      const id = String(parsed.id || name.replace(/\.json$/i, '')).trim();
      if (!id) continue;
      if (parsed.sidecar) {
        sidecarProjectIds.push(id);
        continue;
      }
      const resources = Array.isArray(parsed?.projectResources?.resources) ? parsed.projectResources.resources : [];
      const folderPaths = resources
        .map((r) => tryFileUriToPath(r?.gitFolder?.folderUri || r?.localFolder?.folderUri || r?.folder?.folderUri || r?.folderUri || ''))
        .filter(Boolean);
      const normalizedFolders = folderPaths.map((fp) => normalizeComparePath(fp)).filter(Boolean);
      const isRepo = Boolean(
        normalizedRepo &&
          normalizedFolders.some((f) => f === normalizedRepo || f.startsWith(`${normalizedRepo}/`) || normalizedRepo.startsWith(`${f}/`)),
      );
      if (isRepo && !repoProjectId) repoProjectId = id;
      projects.push({ id, name: String(parsed.name || id).trim(), folderPaths, normalizedFolders, isRepo });
    } catch {
      /* skip invalid project json */
    }
  }
  return { projects, repoProjectId, sidecarProjectIds };
}

export function matchWorkspaceToProjects(workspacePaths, { repoRoot, projectsIndex } = {}) {
  const normalizedRepo = repoRoot ? normalizeComparePath(repoRoot) : '';
  const projects = projectsIndex?.projects || [];
  const repoBase = repoRoot ? path.basename(repoRoot).toLowerCase() : '';

  for (const rawPath of workspacePaths || []) {
    const norm = normalizeComparePath(rawPath);
    if (!norm) continue;
    if (normalizedRepo && (norm === normalizedRepo || norm.startsWith(`${normalizedRepo}/`))) {
      return { isRepoMatch: true, projectId: projectsIndex?.repoProjectId || 'repo-root', projectName: path.basename(repoRoot) || 'git-good' };
    }
    if (repoBase && normalizeSlashPath(rawPath).toLowerCase().includes(`/${repoBase}/`)) {
      return { isRepoMatch: true, projectId: projectsIndex?.repoProjectId || 'repo-root', projectName: path.basename(repoRoot) };
    }
    for (const proj of projects) {
      if (proj.normalizedFolders.some((f) => norm === f || norm.startsWith(`${f}/`))) {
        return { isRepoMatch: Boolean(proj.isRepo), projectId: proj.id, projectName: proj.name };
      }
    }
  }
  return { isRepoMatch: false, projectId: null, projectName: null };
}

export function mergeIntervalsSec(intervalLists) {
  const all = [];
  for (const list of intervalLists) {
    if (!Array.isArray(list)) continue;
    for (const pair of list) {
      if (Array.isArray(pair) && pair.length >= 2 && Number.isFinite(pair[0]) && Number.isFinite(pair[1])) {
        all.push([pair[0], Math.max(pair[0], pair[1])]);
      }
    }
  }
  if (!all.length) return 0;
  all.sort((a, b) => a[0] - b[0]);
  let totalMs = 0;
  let [curS, curE] = all[0];
  for (let i = 1; i < all.length; i += 1) {
    const [s, e] = all[i];
    if (s <= curE) curE = Math.max(curE, e);
    else {
      totalMs += curE - curS;
      curS = s;
      curE = e;
    }
  }
  return Math.round((totalMs + curE - curS) / 1000);
}

export function rollupLiveGroup(runId, members, { imp, ann, pricing, onlySinceLastDeep = false, nowMs }) {
  const rootRow = members.find((m) => m.id === runId) || members[0];
  const selfEval = parseJsonSafe(rootRow?.self_eval_json || members.find((m) => m.self_eval_json)?.self_eval_json, null);
  const { runKind } = classifyTreeWorkflow(members, selfEval);
  const isRetroRun = runKind === 'swarm-retro';
  const batchMeta = isRetroRun ? null : parseJsonSafe(rootRow?.batch_meta_json || members.find((m) => m.batch_meta_json)?.batch_meta_json, null);
  const uncached = members.reduce((s, m) => s + m.uncached_input_tokens, 0);
  const cacheRead = members.reduce((s, m) => s + m.cache_read_tokens, 0);
  const mergedModels = mergeModelMaps(members.map((m) => parseJsonSafe(m.models_json, {})));
  const starts = members.map((m) => m.started_at).filter(Boolean).sort();
  const ends = members.map((m) => m.ended_at).filter(Boolean).sort();
  const wallClockSec =
    starts.length && ends.length
      ? Math.max(0, Math.round((Date.parse(ends[ends.length - 1]) - Date.parse(starts[0])) / 1000))
      : 0;
  const tags = ann ? parseJsonSafe(ann.tags_json, []) : Array.isArray(selfEval?.tags) ? selfEval.tags : parseJsonSafe(imp?.tags_json, []);
  const skillsLoaded = Array.from(new Set(members.flatMap((m) => parseJsonSafe(m.skills_json, [])))).sort();
  const isRepoMatch = members.some((m) => m.is_repo_match === 1);
  const archived = Boolean(rootRow?.archived);
  const normalRetroAt = ann?.normal_retro_at || ann?.reviewed_at || null;
  const deepRetroAt = ann?.deep_retro_at || null;
  const { normalOverride, deepOverride, excluded, forceInclude } = resolveOverridesFromRow(ann);
  const metadataSource = rootRow?.metadata_source === 'service' ? 'service' : 'disk';
  const verdict = selfEval?.finalVerdict || ann?.outcome || imp?.outcome || null;
  const turns = members.reduce((s, m) => s + m.turns, 0);
  const endedAt = ends[ends.length - 1] || null;
  const isInFlight = isInFlightRun({ source: 'live', hasSelfEval: Boolean(selfEval), verdict, turns, endedAt }, nowMs ?? Date.now());
  const elig = computeRunEligibility(
    { runKind, isRepoMatch, archived, normalRetroAt, deepRetroAt, excluded, forceInclude, normalOverride, deepOverride },
    { onlySinceLastDeep, isInFlight },
  );

  const activeSec = mergeIntervalsSec(members.map((m) => parseJsonSafe(m.active_intervals_json, [])));
  const agentActiveSec = members.reduce((s, m) => s + (m.active_sec || 0), 0);
  const concurrencyRatio = activeSec > 0 ? Math.round((agentActiveSec / activeSec) * 100) / 100 : 1;
  const costRes = computeCostFromModels(mergedModels, pricing);
  const selfEvalCommentCount = typeof selfEval?.commentCount === 'number' && selfEval.commentCount > 0 ? selfEval.commentCount : null;

  return {
    runId, title: resolveRunTitle({ runId, rootRow, selfEval, batchMeta, imp }),
    workflow: rootRow.workflow || selfEval?.workflow || imp?.workflow || 'standard',
    runKind, source: 'live', metadataSource, isRepoMatch, archived,
    skillVersion: rootRow?.skill_version || members.find((m) => m.skill_version)?.skill_version || selfEval?.skillVersion || batchMeta?.skillVersion || null,
    batchId: isRetroRun ? null : (rootRow?.batch_id || members.find((m) => m.batch_id)?.batch_id || null),
    startedAt: starts[0] || selfEval?.capturedAt || imp?.captured_at || null,
    endedAt,
    agentCount: members.length,
    turns, steps: members.reduce((s, m) => s + m.steps, 0),
    uncachedInputTokens: uncached, cacheReadTokens: cacheRead,
    outputTokens: members.reduce((s, m) => s + m.output_tokens, 0),
    cacheHitPct: roundPct(cacheRead, uncached + cacheRead),
    peakContextTokens: members.reduce((mx, m) => Math.max(mx, m.peak_context_tokens), 0),
    wallClockSec, activeSec, agentActiveSec, concurrencyRatio,
    nonColdSpikes: members.reduce((s, m) => s + m.non_cold_spikes, 0),
    failedCommandCount: members.reduce((s, m) => s + m.failed_command_count, 0),
    sandboxDenialCount: members.reduce((s, m) => s + (m.sandbox_denial_count || 0), 0),
    editFailureCount: members.reduce((s, m) => s + (m.edit_failure_count || 0), 0),
    toolErrorCount: members.reduce((s, m) => s + (m.tool_error_count || 0), 0),
    duplicateReadCount: members.reduce((s, m) => s + (m.duplicate_read_count || 0), 0),
    spuriousWakeupTurns: members.reduce((s, m) => s + m.spurious_wakeup_turns, 0),
    fanInWaitTurns: members.reduce((s, m) => s + (m.fan_in_wait_turns || 0), 0),
    truncatedStepCount: members.reduce((s, m) => s + (m.truncated_step_count || 0), 0),
    estimatedCost: costRes.estimatedCost, unpricedTokenPct: costRes.unpricedTokenPct,
    verdict,
    fixRounds: selfEval?.fixRounds ?? imp?.fix_rounds ?? null,
    verifyGradleRuns: typeof selfEval?.verifyGradleRuns === 'number' ? selfEval.verifyGradleRuns : null,
    verifyFixFilesCount: typeof selfEval?.verifyFixFilesCount === 'number' ? selfEval.verifyFixFilesCount : null,
    fixerSpawned: typeof selfEval?.fixerSpawned === 'boolean' ? selfEval.fixerSpawned : null,
    hasSelfEval: Boolean(selfEval), reviewed: Boolean(normalRetroAt),
    normalRetroAt, deepRetroAt, normalOverride, deepOverride, excluded, forceInclude, ...elig,
    tags, baselineLabel: ann?.baseline_label || null,
    batchSummary: isRetroRun
      ? null
      : batchMeta
        ? {
            commentCount: batchMeta.commentCount,
            routes: batchMeta.routes,
            routeCommentCounts: batchMeta.routeCommentCounts || null,
            autoInstallAndSnap: batchMeta.autoInstallAndSnap,
          }
        : selfEvalCommentCount
          ? { commentCount: selfEvalCommentCount, routes: [], routeCommentCounts: null, autoInstallAndSnap: false, source: 'self_eval' }
          : null,
    models: mergedModels, skillsLoaded, conversationIds: members.map((m) => m.id),
  };
}

export function mapImportedRow(imp, ann, { onlySinceLastDeep = false } = {}) {
  const uncached = imp.uncached_input_tokens ?? 0;
  const cacheRead = imp.cache_read_tokens ?? 0;
  const runKind = classifyRunKind({ workflow: imp.workflow });
  const normalRetroAt = ann?.normal_retro_at || ann?.reviewed_at || null;
  const deepRetroAt = ann?.deep_retro_at || null;
  const { normalOverride, deepOverride, excluded, forceInclude } = resolveOverridesFromRow(ann);
  const elig = computeRunEligibility(
    { runKind, isRepoMatch: true, archived: false, normalRetroAt, deepRetroAt, excluded, forceInclude, normalOverride, deepOverride },
    { onlySinceLastDeep },
  );

  return {
    runId: imp.run_id, title: imp.title || `Run ${String(imp.run_id).slice(0, 8)}`,
    workflow: imp.workflow || 'standard', runKind, source: 'imported', metadataSource: 'imported',
    isRepoMatch: true, archived: false, skillVersion: imp.skill_version || null, batchId: null, startedAt: imp.captured_at || null, endedAt: imp.captured_at || null,
    agentCount: imp.agent_count ?? 1, turns: imp.turns ?? 0, steps: imp.steps ?? 0,
    uncachedInputTokens: uncached, cacheReadTokens: cacheRead, outputTokens: imp.output_tokens ?? 0,
    cacheHitPct: imp.cache_hit_pct ?? roundPct(cacheRead, uncached + cacheRead),
    peakContextTokens: imp.peak_context_tokens ?? 0, wallClockSec: imp.wall_clock_sec ?? 0,
    activeSec: imp.active_sec ?? 0, agentActiveSec: imp.active_sec ?? 0, concurrencyRatio: 1,
    nonColdSpikes: imp.non_cold_spikes ?? 0,
    failedCommandCount: 0, sandboxDenialCount: 0, editFailureCount: 0, toolErrorCount: 0, duplicateReadCount: 0,
    spuriousWakeupTurns: imp.spurious_wakeup_turns ?? 0, fanInWaitTurns: 0, truncatedStepCount: 0,
    estimatedCost: 0, unpricedTokenPct: 0,
    verdict: ann?.outcome || imp.outcome || null, fixRounds: imp.fix_rounds ?? null,
    verifyGradleRuns: null, verifyFixFilesCount: null, fixerSpawned: null,
    hasSelfEval: false, reviewed: Boolean(normalRetroAt), normalRetroAt, deepRetroAt,
    normalOverride, deepOverride, excluded, forceInclude, ...elig,
    tags: ann ? parseJsonSafe(ann.tags_json, []) : parseJsonSafe(imp.tags_json, []),
    baselineLabel: ann?.baseline_label || null, batchSummary: null,
    models: parseJsonSafe(imp.models_json, {}), skillsLoaded: [], conversationIds: [],
  };
}
