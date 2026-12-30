/**
 * On-demand bounded raw transcript.jsonl window reader for outlier step inspection.
 */

import fs from 'node:fs';
import path from 'node:path';
import { createCodedError, normalizeComparePath, sanitizeSignature, writeFileAtomic } from './paths.mjs';

const CONV_ID_RE = /^[a-zA-Z0-9_-]{4,128}$/;
const MAX_TOTAL_BYTES = 24 * 1024;
export const MAX_BATCH_REQUESTS = 100;

function clipText(val, maxChars) {
  const s = typeof val === 'string' ? val : JSON.stringify(val ?? '');
  if (s.length <= maxChars) return s;
  return `${s.slice(0, maxChars - 15)}...[truncated]`;
}

export function fetchTranscriptSlice({
  brainDir,
  conversationId,
  stepIndex,
  window = 3,
  maxCharsPerStep = 1500,
  repoRoot = '',
  appDataDir = '',
}) {
  if (!conversationId || !CONV_ID_RE.test(String(conversationId))) {
    throw createCodedError('Invalid conversationId', 'INVALID_ARGUMENT');
  }
  const targetStep = Number(stepIndex);
  if (!Number.isInteger(targetStep) || targetStep < 0) {
    throw createCodedError('stepIndex must be a non-negative integer', 'INVALID_ARGUMENT');
  }
  const win = Math.max(0, Math.min(10, Number.isInteger(Number(window)) ? Number(window) : 3));
  const charCap = Math.max(200, Math.min(4000, Number(maxCharsPerStep) || 1500));

  const transcriptPath = path.join(brainDir, String(conversationId), '.system_generated', 'logs', 'transcript.jsonl');
  if (!fs.existsSync(transcriptPath)) {
    throw createCodedError(
      `Transcript not found for conversation ${conversationId} (worker sandbox hides other conversations' brain dirs; fetch via coordinator MCP retro_fetch_slice)`,
      'ENOENT',
    );
  }

  const lines = fs.readFileSync(transcriptPath, 'utf8').split(/\r?\n/);
  const minStep = Math.max(0, targetStep - win);
  const maxStep = targetStep + win;
  const steps = [];
  let totalParsedSteps = 0;
  let runningBytes = 0;
  let truncatedOutput = false;

  for (let i = 0; i < lines.length; i += 1) {
    const raw = lines[i];
    if (!raw || !raw.trim()) continue;
    let parsed;
    try {
      parsed = JSON.parse(raw);
    } catch {
      continue;
    }
    totalParsedSteps += 1;
    const idx = Number.isInteger(parsed.step_index) ? parsed.step_index : i;
    if (idx < minStep || idx > maxStep) continue;

    const entry = {
      stepIndex: idx,
      type: parsed.type || 'UNKNOWN',
      status: parsed.status || null,
      createdAt: parsed.created_at || null,
      model: parsed.model || null,
      inputTokens: parsed.input_tokens ?? null,
      cacheReadTokens: parsed.cache_read_tokens ?? null,
      outputTokens: parsed.output_tokens ?? null,
      exitCode: parsed.exit_code ?? null,
      errorCode: parsed.error_code ?? null,
      error: parsed.error
        ? sanitizeSignature(parsed.error, { maxLen: charCap, repoRoot, appDataDir })
        : null,
      toolCalls: Array.isArray(parsed.tool_calls)
        ? parsed.tool_calls.map((tc) => ({
            name: tc?.name || 'unknown',
            args: clipText(tc?.args || {}, Math.min(400, charCap)),
          }))
        : undefined,
      content: parsed.content ? clipText(parsed.content, charCap) : undefined,
    };

    const approxSize = Buffer.byteLength(JSON.stringify(entry), 'utf8');
    if (runningBytes + approxSize > MAX_TOTAL_BYTES) {
      truncatedOutput = true;
      break;
    }
    runningBytes += approxSize;
    steps.push(entry);
  }

  return {
    conversationId: String(conversationId),
    centerStep: targetStep,
    window: win,
    totalSteps: totalParsedSteps,
    truncatedOutput,
    steps,
  };
}

export function validateSliceOutputPath(outputPath, { brainDir }) {
  if (typeof outputPath !== 'string' || !outputPath.trim()) {
    throw createCodedError('outputPath must be a non-empty string', 'INVALID_ARGUMENT');
  }
  if (!brainDir || typeof brainDir !== 'string') {
    throw createCodedError('brainDir is required to validate outputPath', 'INVALID_ARGUMENT');
  }

  const trimmed = outputPath.trim();
  if (trimmed.includes('\0')) {
    throw createCodedError('outputPath must not contain null bytes', 'INVALID_OUTPUT_PATH');
  }
  if (!path.isAbsolute(trimmed)) {
    throw createCodedError(`outputPath must be an absolute path (got: ${outputPath})`, 'INVALID_OUTPUT_PATH');
  }
  if (/[\\/]$/.test(trimmed)) {
    throw createCodedError(`outputPath must target a file, not a directory (got: ${outputPath})`, 'INVALID_OUTPUT_PATH');
  }

  const resolvedBrain = path.resolve(brainDir);
  const resolvedOut = path.resolve(trimmed);
  const normBrain = normalizeComparePath(resolvedBrain);
  const normOut = normalizeComparePath(resolvedOut);
  if (!normOut.startsWith(`${normBrain}/`)) {
    throw createCodedError(
      `outputPath must target a file inside an existing conversation directory under ${resolvedBrain} (got: ${outputPath})`,
      'INVALID_OUTPUT_PATH',
    );
  }

  const rel = path.relative(resolvedBrain, resolvedOut);
  const segments = rel.split(/[/\\]+/).filter(Boolean);
  if (segments.length < 2 || segments.some((s) => s === '.' || s === '..')) {
    throw createCodedError(
      `outputPath must specify a file path inside a conversation brain directory (got: ${outputPath})`,
      'INVALID_OUTPUT_PATH',
    );
  }

  const convId = segments[0];
  const convDir = path.join(resolvedBrain, convId);

  // Fail fast on missing conversation dir BEFORE creating subdirs or checking .system_generated
  if (!CONV_ID_RE.test(convId) || !fs.existsSync(convDir) || !fs.statSync(convDir).isDirectory()) {
    throw createCodedError(
      `Conversation brain directory does not exist for "${convId}" under ${resolvedBrain} — possible Conversation ID typo. Verify <id> character-by-character against Artifact Directory Path before retrying.`,
      'INVALID_OUTPUT_PATH',
    );
  }

  if (segments[1].toLowerCase() === '.system_generated') {
    throw createCodedError(
      `Refusing to write inside protected .system_generated directory for conversation "${convId}"`,
      'INVALID_OUTPUT_PATH',
    );
  }

  // Symlink and junction confinement guard (convDir + deepest existing ancestor + leaf)
  const realBrain = normalizeComparePath(fs.realpathSync(resolvedBrain));
  const realConv = normalizeComparePath(fs.realpathSync(convDir));
  if (!realConv.startsWith(`${realBrain}/`)) {
    throw createCodedError(
      `Conversation directory symlink escapes brainDir for "${convId}"`,
      'INVALID_OUTPUT_PATH',
    );
  }

  let cur = path.dirname(resolvedOut);
  while (cur && !fs.existsSync(cur)) {
    const parent = path.dirname(cur);
    if (parent === cur) break;
    cur = parent;
  }
  const realAncestor = normalizeComparePath(fs.realpathSync(cur));
  if (realAncestor !== realConv && !realAncestor.startsWith(`${realConv}/`)) {
    throw createCodedError(
      `outputPath ancestor symlink/junction escapes conversation directory "${convId}" (got: ${outputPath})`,
      'INVALID_OUTPUT_PATH',
    );
  }
  if (realAncestor === `${realConv}/.system_generated` || realAncestor.startsWith(`${realConv}/.system_generated/`)) {
    throw createCodedError(
      `Refusing to write inside protected .system_generated directory via symlink/junction for conversation "${convId}"`,
      'INVALID_OUTPUT_PATH',
    );
  }

  try {
    const leafStat = fs.lstatSync(resolvedOut);
    if (leafStat.isSymbolicLink() || leafStat.isDirectory()) {
      throw createCodedError(
        `outputPath must not target a symlink or directory (got: ${outputPath})`,
        'INVALID_OUTPUT_PATH',
      );
    }
  } catch (err) {
    if (err?.code !== 'ENOENT') throw err;
  }

  return { resolvedOutputPath: resolvedOut, conversationDir: convDir, outputConversationId: convId };
}

function toManifestItem(index, slice) {
  return {
    index,
    ok: true,
    conversationId: slice.conversationId,
    centerStep: slice.centerStep,
    window: slice.window,
    stepCount: slice.steps.length,
    totalSteps: slice.totalSteps,
    truncatedOutput: slice.truncatedOutput,
    bytes: Buffer.byteLength(JSON.stringify(slice), 'utf8'),
  };
}

export function handleFetchTranscriptSlice({
  brainDir,
  repoRoot = '',
  appDataDir = '',
  conversationId,
  stepIndex,
  window,
  maxCharsPerStep,
  requests,
  outputPath,
}) {
  const hasRequests = requests !== undefined;
  const hasSingle = conversationId !== undefined || stepIndex !== undefined;
  if (outputPath !== undefined && (typeof outputPath !== 'string' || !outputPath.trim())) {
    throw createCodedError('outputPath must be a non-empty string when provided', 'INVALID_ARGUMENT');
  }
  const hasOutputPath = typeof outputPath === 'string' && outputPath.trim().length > 0;

  if (hasRequests && hasSingle) {
    throw createCodedError('Provide either (conversationId + stepIndex) OR requests, not both', 'INVALID_ARGUMENT');
  }
  if (!hasRequests && !hasSingle) {
    throw createCodedError('Provide either (conversationId + stepIndex) or (requests + outputPath)', 'INVALID_ARGUMENT');
  }

  // Mode A: Single slice, no outputPath (backward-compatible inline response)
  if (hasSingle && !hasOutputPath) {
    return fetchTranscriptSlice({
      brainDir,
      repoRoot,
      appDataDir,
      conversationId,
      stepIndex,
      window,
      maxCharsPerStep,
    });
  }

  // Mode B: Single slice WITH outputPath
  if (hasSingle && hasOutputPath) {
    const { resolvedOutputPath } = validateSliceOutputPath(outputPath, { brainDir });
    const slice = fetchTranscriptSlice({
      brainDir,
      repoRoot,
      appDataDir,
      conversationId,
      stepIndex,
      window,
      maxCharsPerStep,
    });
    const jsonText = `${JSON.stringify(slice, null, 2)}\n`;
    writeFileAtomic(resolvedOutputPath, jsonText);
    return {
      ok: true,
      mode: 'single',
      outputPath: resolvedOutputPath,
      totalRequested: 1,
      succeeded: 1,
      failed: 0,
      totalBytes: Buffer.byteLength(jsonText, 'utf8'),
      items: [toManifestItem(0, slice)],
    };
  }

  // Mode C: Batch mode
  if (!Array.isArray(requests) || requests.length === 0) {
    throw createCodedError('requests must be a non-empty array', 'INVALID_ARGUMENT');
  }
  if (requests.length > MAX_BATCH_REQUESTS) {
    throw createCodedError(`requests exceeds maximum batch size of ${MAX_BATCH_REQUESTS}`, 'INVALID_ARGUMENT');
  }
  if (!hasOutputPath) {
    throw createCodedError(
      'outputPath is required when using batched requests mode (prevents inline context bloat)',
      'INVALID_ARGUMENT',
    );
  }

  const { resolvedOutputPath } = validateSliceOutputPath(outputPath, { brainDir });
  const writtenSlices = [];
  const manifestItems = [];
  let succeeded = 0;
  let failed = 0;

  for (let i = 0; i < requests.length; i += 1) {
    const req = requests[i];
    if (!req || typeof req !== 'object' || Array.isArray(req)) {
      const failure = {
        index: i,
        ok: false,
        conversationId: null,
        stepIndex: null,
        code: 'INVALID_ARGUMENT',
        error: 'Each batch request must be an object with conversationId and stepIndex',
      };
      writtenSlices.push(failure);
      manifestItems.push(failure);
      failed += 1;
      continue;
    }

    try {
      const slice = fetchTranscriptSlice({
        brainDir,
        repoRoot,
        appDataDir,
        conversationId: req.conversationId,
        stepIndex: req.stepIndex,
        window: req.window ?? window,
        maxCharsPerStep: req.maxCharsPerStep ?? maxCharsPerStep,
      });
      writtenSlices.push({ index: i, ok: true, ...slice });
      manifestItems.push(toManifestItem(i, slice));
      succeeded += 1;
    } catch (err) {
      const failure = {
        index: i,
        ok: false,
        conversationId: req.conversationId ?? null,
        stepIndex: req.stepIndex ?? null,
        code: err?.code || 'ERROR',
        error: err?.message || String(err),
      };
      writtenSlices.push(failure);
      manifestItems.push(failure);
      failed += 1;
    }
  }

  const filePayload = {
    schema: 'retro-slice-batch/v1',
    generatedAt: new Date().toISOString(),
    totalRequested: requests.length,
    succeeded,
    failed,
    slices: writtenSlices,
  };
  const jsonText = `${JSON.stringify(filePayload, null, 2)}\n`;
  writeFileAtomic(resolvedOutputPath, jsonText);

  return {
    ok: failed === 0,
    mode: 'batch',
    outputPath: resolvedOutputPath,
    totalRequested: requests.length,
    succeeded,
    failed,
    totalBytes: Buffer.byteLength(jsonText, 'utf8'),
    items: manifestItems,
  };
}
