/**
 * Deterministic line-by-line Antigravity transcript.jsonl parser (v5).
 * Produces ~1 KB of derived metrics without retaining prompt, thinking, or file bodies.
 */

import fs from 'node:fs';
import { normalizeSlashPath, sanitizeSignature } from './paths.mjs';
import {
  categorizeExitError,
  classifyGenericStepError,
  extractPrimaryErrorLine,
  stripCommandBoilerplate,
  stripStepHeader,
} from './failure-classifier.mjs';

const SENDER_UUID_RE = /\bsender=([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})(?!\/task-)\b/i;
const SENDER_TASK_RE = /\bsender=[0-9a-f-]+\/task-/i;
const BATCH_ID_RE = /\b(batch_\d+_[0-9a-f]{4,12})\b/i;
const SKILL_PATH_RE = /(?:^|[\\/])skills[\\/]([^\\/]+)[\\/]SKILL\.md$/i;
const WAKEUP_RE = /\[(?:swarm|board)\]\s*(?:new board message|the latest message)/i;
const SWARM_WRAPPER_RE = /^(?:run|use)\s+the\s+[`'"]?swarm-harder[`'"]?\s+skill\b/i;
const SWARM_PROMPT_RE = /(?:^|\s)\/swarm-harder\b|swarm-harder\/SKILL\.md|\brun\s+the\s+[`'"]?swarm-harder[`'"]?\s+skill\b/i;
const FEEDBACK_PROMPT_RE = /\b(?:feedback batch|gitgood-feedback|on-device UI feedback)\b|(?:^|[\s`'"(])\.design-review\/feedback\.(?:json|md)\b/i;
const RETRO_PROMPT_RE = /\b(?:(?:quick|deep(?:\s+longitudinal)?|cohort\s+comparison)\s+(?:skill\s+)?retro|meta-?retro)\b|\brun\s+(?:a\s+|the\s+)?(?:[`'"]?skill-retro[`'"]?|retro\b)/i;
const RETRO_MCP_TOOL_RE = /(?:^|[/:_])retro_(?:inspect_run|trends|compare|annotate|archive_runs)\b/i;
const IDLE_GAP_MS = 300_000;

export function unwrapArg(val) {
  if (typeof val !== 'string') return val;
  const t = val.trim();
  if (!t || (!t.startsWith('"') && !t.startsWith('{') && !t.startsWith('['))) return val;
  try {
    return JSON.parse(t);
  } catch {
    return val;
  }
}

function unwrapArgsMap(rawArgs) {
  const out = {};
  if (!rawArgs || typeof rawArgs !== 'object') return out;
  for (const [k, v] of Object.entries(rawArgs)) out[k] = unwrapArg(v);
  return out;
}

function extractPromptTitle(rawText, sanitizeOpts) {
  const lines = String(rawText || '')
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter((l) => l && !/^<\/?[A-Z_]+>$/.test(l));
  if (!lines.length) return null;

  let idx = 0;
  if (SWARM_WRAPPER_RE.test(lines[0]) && lines.length > 1) idx = 1;
  if (/^user request:\s*$/i.test(lines[idx]) && lines.length > idx + 1) idx += 1;

  const cleaned = lines[idx]
    .replace(/^#+\s*/, '')
    .replace(/^user request:\s*/i, '')
    .replace(/`/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  if (!cleaned) return null;
  return sanitizeSignature(cleaned, { ...sanitizeOpts, maxLen: 80 });
}

function computeIntervals(timestampsMs) {
  if (!timestampsMs.length) return { activeIntervals: [], activeSec: 0, wallClockSec: 0, longestGapSec: 0 };
  const sorted = [...timestampsMs].sort((a, b) => a - b);
  const intervals = [[sorted[0], sorted[0]]];
  let longestGapMs = 0;
  for (let i = 1; i < sorted.length; i += 1) {
    const gap = sorted[i] - sorted[i - 1];
    if (gap > longestGapMs) longestGapMs = gap;
    if (gap <= IDLE_GAP_MS) intervals[intervals.length - 1][1] = sorted[i];
    else intervals.push([sorted[i], sorted[i]]);
  }
  const activeMs = intervals.reduce((sum, [s, e]) => sum + Math.max(0, e - s), 0);
  return {
    activeIntervals: intervals,
    activeSec: Math.round(activeMs / 1000),
    wallClockSec: Math.round(Math.max(0, sorted[sorted.length - 1] - sorted[0]) / 1000),
    longestGapSec: Math.round(longestGapMs / 1000),
  };
}

export function parseTranscriptLines(lines, { conversationId = '', repoRoot = '', appDataDir = '' } = {}) {
  const ownId = String(conversationId || '').trim().toLowerCase();
  const sanitizeOpts = { maxLen: 140, repoRoot, appDataDir };
  const s = {
    role: 'solo', parentId: null, batchId: null, turns: 0, steps: 0,
    uncachedInputTokens: 0, cacheReadTokens: 0, outputTokens: 0, peakContextTokens: 0,
    coldStartTokens: 0, nonColdSpikes: 0, nonColdSpikeTokens: 0,
    failedCommandCount: 0, sandboxDenialCount: 0, editFailureCount: 0,
    duplicateReadCount: 0, spuriousWakeupTurns: 0, fanInWaitTurns: 0, truncatedStepCount: 0,
  };
  const models = {};
  const skillsLoaded = new Set();
  const workspacePaths = new Set();
  const readKeys = new Set();
  const cacheSpikes = [];
  const toolFailures = [];
  const timestampsMs = [];
  let startedAt = null, endedAt = null, sawColdStart = false, sawPlanner = false;
  let pendingToolQueue = [], sawApiError = false, sawCompaction = false, sawToolSchemaChange = false;
  let wakeupState = 'none', lastReadBoardHadDone = false;
  let calledSwarmTool = false, calledRetroMcpTool = false;
  let lastStepMs = null, lastPlannerMs = null, firstUserText = '', promptTitle = null;

  for (let idx = 0; idx < lines.length; idx += 1) {
    const raw = lines[idx];
    if (!raw || !raw.trim()) continue;
    let step;
    try { step = JSON.parse(raw); } catch { if (idx === lines.length - 1) break; continue; }
    if (!step || typeof step !== 'object') continue;
    s.steps += 1;

    const stepIndex = Number.isInteger(step.step_index) ? step.step_index : idx;
    const createdAt = typeof step.created_at === 'string' ? step.created_at : null;
    const parsedMs = createdAt ? Date.parse(createdAt) : NaN;
    const stepMs = Number.isFinite(parsedMs) ? parsedMs : null;
    if (stepMs != null) {
      timestampsMs.push(stepMs);
      if (!startedAt || stepMs < Date.parse(startedAt)) startedAt = createdAt;
      if (!endedAt || stepMs > Date.parse(endedAt)) endedAt = createdAt;
    }

    if (step.type === 'PLANNER_RESPONSE') {
      sawPlanner = true;
      pendingToolQueue = [];
      s.turns += 1;
      const inTok = Number(step.input_tokens || 0) || 0;
      const cacheTok = Number(step.cache_read_tokens || 0) || 0;
      const outTok = Number(step.output_tokens || 0) || 0;
      const modelName = typeof step.model === 'string' && step.model.trim() ? step.model.trim() : 'unknown';

      s.uncachedInputTokens += inTok;
      s.cacheReadTokens += cacheTok;
      s.outputTokens += outTok;
      s.peakContextTokens = Math.max(s.peakContextTokens, inTok + cacheTok);

      if (!models[modelName]) models[modelName] = { turns: 0, uncachedInput: 0, cacheRead: 0, output: 0 };
      models[modelName].turns += 1;
      models[modelName].uncachedInput += inTok;
      models[modelName].cacheRead += cacheTok;
      models[modelName].output += outTok;

      if (!sawColdStart && inTok > 0) {
        s.coldStartTokens = inTok;
        sawColdStart = true;
      } else if (sawColdStart && cacheTok === 0 && inTok > 0) {
        const prevMs = lastPlannerMs ?? lastStepMs;
        const gapSec = prevMs != null && stepMs != null ? Math.max(0, Math.round((stepMs - prevMs) / 1000)) : 0;
        const likelyCause = sawApiError ? 'api_error_retry' : sawCompaction ? 'compaction'
          : sawToolSchemaChange ? 'tool_schema_change' : gapSec >= 240 ? 'idle_gap' : 'post_wait_or_burst';
        s.nonColdSpikes += 1;
        s.nonColdSpikeTokens += inTok;
        cacheSpikes.push({ step_index: stepIndex, created_at: createdAt, model: modelName, input_tokens: inTok, gap_sec: gapSec, likely_cause: likelyCause });
      }
      sawApiError = sawCompaction = sawToolSchemaChange = false;

      const toolCalls = Array.isArray(step.tool_calls) ? step.tool_calls : [];
      const hasRead = toolCalls.some((tc) => tc?.name === 'read_board');
      const hasWait = toolCalls.some((tc) => tc?.name === 'swarm_wait');
      const onlyBoardWait = toolCalls.length > 0 && toolCalls.every((tc) => tc?.name === 'read_board' || tc?.name === 'swarm_wait');
      const hasUserReply = typeof step.content === 'string' && step.content.trim().length > 0;

      if (wakeupState === 'woken') {
        if (onlyBoardWait && hasWait && !hasUserReply) { s.spuriousWakeupTurns += 1; wakeupState = 'none'; }
        else if (onlyBoardWait && hasRead && !hasWait && !hasUserReply) { wakeupState = 'after_read'; }
        else { wakeupState = 'none'; }
      } else if (wakeupState === 'after_read') {
        if (onlyBoardWait && hasWait && !hasUserReply) {
          if (lastReadBoardHadDone) s.fanInWaitTurns += 1;
          else s.spuriousWakeupTurns += 1;
        }
        wakeupState = 'none';
        lastReadBoardHadDone = false;
      }

      for (const tc of toolCalls) {
        const name = typeof tc?.name === 'string' && tc.name ? tc.name : 'unknown';
        pendingToolQueue.push(name);
        const args = unwrapArgsMap(tc?.args);
        if (name === 'read_file' && typeof args.Path === 'string') {
          workspacePaths.add(args.Path);
          const sm = args.Path.match(SKILL_PATH_RE);
          if (sm?.[1]) skillsLoaded.add(sm[1]);
          const rKey = `${normalizeSlashPath(args.Path).toLowerCase()}|${args.StartLine ?? ''}|${args.EndLine ?? ''}|${args.ByteOffset ?? ''}`;
          if (readKeys.has(rKey)) s.duplicateReadCount += 1;
          else readKeys.add(rKey);
        } else if ((name === 'edit_file' || name === 'write_file') && typeof args.Path === 'string') {
          workspacePaths.add(args.Path);
          const editedPrefix = `${normalizeSlashPath(args.Path).toLowerCase()}|`;
          for (const k of readKeys) if (k.startsWith(editedPrefix)) readKeys.delete(k);
        } else if (name === 'run_command' && typeof args.CommandLine === 'string') {
          const repoBase = repoRoot ? normalizeSlashPath(repoRoot).split('/').pop() : '';
          if (repoBase && normalizeSlashPath(args.CommandLine).toLowerCase().includes(repoBase.toLowerCase())) {
            workspacePaths.add(repoRoot);
          }
        } else if (name === 'swarm' && (args.action === 'add' || args.action === 'title')) {
          calledSwarmTool = true;
          if (args.action === 'add') s.role = 'coordinator';
        }
        if (
          RETRO_MCP_TOOL_RE.test(name) ||
          (name === 'call_mcp_tool' &&
            /^skill-retro/i.test(String(args.ServerName || '')) &&
            RETRO_MCP_TOOL_RE.test(String(args.ToolName || '')))
        ) {
          calledRetroMcpTool = true;
        }
      }
      if (stepMs != null) lastPlannerMs = stepMs;
    } else if (step.type === 'ERROR_MESSAGE') {
      sawApiError = true;
      toolFailures.push({
        step_index: stepIndex, created_at: createdAt, tool_name: 'api', category: 'api_error',
        exit_code: step.error_code != null ? Number(step.error_code) : null,
        signature: sanitizeSignature(step.error || step.content || 'API error', sanitizeOpts),
      });
    } else if (step.type === 'GENERIC') {
      const pendingTool = pendingToolQueue.shift() || 'unknown';
      const content = typeof step.content === 'string' ? step.content : '';
      if (pendingTool === 'read_board' && wakeupState === 'after_read' && /\[\s*done\s*\]/i.test(content)) {
        lastReadBoardHadDone = true;
      }
      const exitCode = step.exit_code != null ? Number(step.exit_code) : null;
      if (exitCode != null && exitCode !== 0) {
        s.failedCommandCount += 1;
        const cleaned = stripCommandBoilerplate(content);
        const category = categorizeExitError(cleaned);
        if (category === 'sandbox_denied') s.sandboxDenialCount += 1;
        const sig = sanitizeSignature(extractPrimaryErrorLine(cleaned) || `exit ${exitCode}`, sanitizeOpts);
        toolFailures.push({ step_index: stepIndex, created_at: createdAt, tool_name: pendingTool, category, exit_code: exitCode, signature: sig });
      } else if (step.status === 'CANCELLED') {
        toolFailures.push({ step_index: stepIndex, created_at: createdAt, tool_name: pendingTool, category: 'cancelled', exit_code: null, signature: sanitizeSignature(stripStepHeader(content) || 'Cancelled', sanitizeOpts) });
      } else if (exitCode == null) {
        const genericErr = classifyGenericStepError(step, pendingTool, content, sanitizeOpts);
        if (genericErr) {
          if (genericErr.isEditFail) s.editFailureCount += 1;
          toolFailures.push({ step_index: stepIndex, created_at: createdAt, tool_name: pendingTool, category: genericErr.category, exit_code: null, signature: genericErr.signature });
        }
      }
      if (Array.isArray(step.truncated_fields) && step.truncated_fields.length > 0) s.truncatedStepCount += 1;
    } else if (step.type === 'CHECKPOINT') {
      sawCompaction = true;
    } else if (step.type === 'SYSTEM_MESSAGE' || step.type === 'USER_INPUT') {
      const content = typeof step.content === 'string' ? step.content : '';
      if (step.type === 'SYSTEM_MESSAGE') {
        if (/\b(?:un)?installed the plugin\b/i.test(content)) sawToolSchemaChange = true;
        if (!sawPlanner && stepIndex <= 1) {
          if (!s.parentId && !SENDER_TASK_RE.test(content)) {
            const matchedUuid = content.match(SENDER_UUID_RE)?.[1]?.toLowerCase() || '';
            if (matchedUuid && matchedUuid !== ownId) { s.parentId = matchedUuid; s.role = 'worker'; }
          }
          if (!s.batchId) s.batchId = content.match(BATCH_ID_RE)?.[1] ?? null;
        }
        if (WAKEUP_RE.test(content)) { wakeupState = 'woken'; lastReadBoardHadDone = false; }
      } else if (!firstUserText && content.trim()) {
        firstUserText = content;
        promptTitle = extractPromptTitle(content, sanitizeOpts);
        if (!s.batchId) s.batchId = content.match(BATCH_ID_RE)?.[1] ?? null;
      }
      if (repoRoot && content.toLowerCase().includes(repoRoot.toLowerCase())) workspacePaths.add(repoRoot);
    }
    if (stepMs != null) lastStepMs = stepMs;
  }

  const timing = computeIntervals(timestampsMs);
  const skillsArr = Array.from(skillsLoaded).sort();
  const hasRetro = Boolean(RETRO_PROMPT_RE.test(firstUserText) || calledRetroMcpTool);
  const hasSwarmHarder = Boolean(s.role === 'coordinator' || calledSwarmTool || SWARM_PROMPT_RE.test(firstUserText));
  const hasFeedback = Boolean(!hasRetro && (s.batchId || FEEDBACK_PROMPT_RE.test(firstUserText)));

  let workflow = 'standard';
  if (s.steps === 0) workflow = 'unknown';
  else if (hasRetro && (hasSwarmHarder || s.role === 'worker')) workflow = 'retro+swarm-harder';
  else if (hasRetro) workflow = 'skill-retro';
  else if ((hasSwarmHarder || s.role === 'worker') && hasFeedback) workflow = 'feedback-batch+swarm-harder';
  else if (hasSwarmHarder || s.role === 'worker') workflow = 'swarm-harder';

  return {
    ...s, workflow, promptTitle, hasSwarmHarder, hasFeedback, hasRetro,
    startedAt, endedAt, wallClockSec: timing.wallClockSec, activeSec: timing.activeSec,
    longestGapSec: timing.longestGapSec, activeIntervals: timing.activeIntervals, models,
    skillsLoaded: skillsArr, workspacePaths: Array.from(workspacePaths), cacheSpikes, toolFailures,
  };
}

export const parseTranscriptFile = (filePath, opts = {}) =>
  parseTranscriptLines(fs.readFileSync(filePath, 'utf8').split(/\r?\n/), opts);
