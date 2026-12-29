/**
 * On-demand bounded raw transcript.jsonl window reader for outlier step inspection.
 */

import fs from 'node:fs';
import path from 'node:path';
import { createCodedError, sanitizeSignature } from './paths.mjs';

const CONV_ID_RE = /^[a-zA-Z0-9_-]{4,128}$/;
const MAX_TOTAL_BYTES = 24 * 1024;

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
