/**
 * Deterministic tool/command failure classification and primary error-line extraction.
 */

import { sanitizeSignature } from './paths.mjs';

const PS_SANDBOX_BANNER_RE =
  /^Attempting to perform the InitializeDefaultDrives operation on the 'FileSystem' provider failed\.\r?\n?/gim;
const CMD_EXIT_HEADER_RE = /^Command exited with code -?\d+\.\s*(?:Command output:\s*)?/i;
const SANDBOX_RE =
  /EPERM|EACCES|not allowed for HTTP|Access is denied|Permission denied|connectex:\s*No connection could be made|Failed to connect to (?:localhost|127\.0\.0\.1|\[::1\])|sandbox(?:ed)?\s+(?:denied|blocked|violation|restriction)|(?:inside|outside) the (?:terminal )?sandbox|BypassSandbox:\s*true|permission check failed for unsandboxed/i;
const TIMEOUT_RE = /timed out|ETIMEDOUT|AbortError/i;
const BUILD_TEST_RE = /(?:FAILURE:|AssertionError|BUILD FAILED|\bFAILED\b|e: file:|not ok \d+|✖ )/;
const EDIT_FAIL_RE =
  /^(?:Encountered error in (?:tool|step) execution|Error:|Target not found|Failed to (?:edit|write))|\bTarget not found in file\b/i;
const FS_LOCK_TRANSIENT_RE = /user-mapped section open|ERROR_USER_MAPPED_FILE/i;
const HOOK_DENIED_RE = /tool call denied by pre-tool hook/i;
const PERM_DENIED_RE = /permission check failed for\b/i;
const EXPECTED_SANDBOX_LOCK_RE =
  /\.git[\\/]index\.lock|gradle-[\w.-]+-bin.*\.lck|\.gradle[\\/]wrapper[\\/]dists[\\/]gradle-|FileNotFoundException:.*\.gradle[\\/]wrapper|connectex:\s*No connection could be made|Failed to connect to (?:localhost|127\.0\.0\.1|\[::1\])|not allowed for HTTP|\[restart-mcp\]\s+FAIL\b.*fetch failed|\[(?:preview-snap|annotate-snap)\]\s+Error:\s*(?:EPERM|EACCES)|inside the (?:terminal )?sandbox.*BypassSandbox:\s*true|Failed to spawn android binary|android preview render failed[\s\S]{0,160}(?:Failed to spawn android binary|Access is denied|os error 5|EACCES)/i;
const PRIMARY_ERROR_RE =
  /(?:^fatal:|Error:|Exception\b|SyntaxError:|AssertionError|FAILURE:|BUILD FAILED|\be: file:|✖ |^not ok \d+|CommandNotFoundException|ParameterBindingException|FAIL:|curl:\s*\(\d+\)|Cannot convert |not recognized as the name of a cmdlet|Permission denied|Access is denied|EPERM|EACCES|connectex:)/i;

export const stripStepHeader = (text) =>
  String(text || '').replace(/^(?:(?:Created At|Completed At):[^\n]*\n)+/i, '').trimStart();

export const stripCommandBoilerplate = (text) =>
  stripStepHeader(text)
    .replace(CMD_EXIT_HEADER_RE, '')
    .replace(PS_SANDBOX_BANNER_RE, '')
    .trimStart();

export function categorizeExitError(text) {
  const s = stripCommandBoilerplate(text);
  if (SANDBOX_RE.test(s)) return 'sandbox_denied';
  if (TIMEOUT_RE.test(s)) return 'timeout';
  if (BUILD_TEST_RE.test(s)) return 'build_test_fail';
  return 'command_error';
}

export function extractPrimaryErrorLine(cleanedText) {
  const lines = String(cleanedText || '')
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);
  if (!lines.length) return '';

  for (let i = 0; i < lines.length; i += 1) {
    if (PRIMARY_ERROR_RE.test(lines[i])) {
      if (lines[i].length < 40 && i + 1 < lines.length) {
        return `${lines[i]} ${lines[i + 1]}`;
      }
      return lines[i];
    }
  }
  return lines.join(' ');
}

export function classifyGenericStepError(step, pendingTool, content, sanitizeOpts) {
  if (step?.status === 'ERROR' || step?.status === 'INVALID' || pendingTool === 'edit_file' || pendingTool === 'write_file') {
    const body = stripStepHeader(content);
    const explicitErr = typeof step?.error === 'string' && step.error.trim() ? step.error.trim() : '';
    if (
      explicitErr ||
      EDIT_FAIL_RE.test(body) ||
      FS_LOCK_TRANSIENT_RE.test(body) ||
      HOOK_DENIED_RE.test(body) ||
      PERM_DENIED_RE.test(body) ||
      (step?.status === 'ERROR' && SANDBOX_RE.test(body)) ||
      (step?.status === 'INVALID' && Boolean(body))
    ) {
      const rawErr = explicitErr || body;
      const signature = sanitizeSignature(explicitErr || extractPrimaryErrorLine(body) || body, sanitizeOpts);
      if (FS_LOCK_TRANSIENT_RE.test(rawErr)) {
        return { category: 'fs_lock_transient', isEditFail: false, signature };
      }
      if (HOOK_DENIED_RE.test(rawErr)) {
        return { category: 'hook_denied', isEditFail: false, signature };
      }
      if (SANDBOX_RE.test(rawErr) || PERM_DENIED_RE.test(rawErr)) {
        return { category: 'sandbox_denied', isEditFail: false, signature };
      }
      const isEditTool =
        pendingTool === 'edit_file' || pendingTool === 'write_file' || /\bTarget not found\b/i.test(body);
      return {
        category: isEditTool ? 'edit_fail' : 'tool_error',
        isEditFail: isEditTool,
        signature,
      };
    }
  }
  return null;
}

export function classifyCacheSpikeCause({ sawApiError, sawCompaction, sawToolSchemaChange, sawModelSwitch, gapSec }) {
  if (sawApiError) return 'api_error_retry';
  if (sawCompaction) return 'compaction';
  if (sawToolSchemaChange) return 'tool_schema_change';
  if (sawModelSwitch) return 'model_switch';
  if (gapSec >= 240) return 'idle_gap';
  if (gapSec >= 60) return 'wait_cache_expiry';
  return 'replica_cache_miss';
}

export function classifySingleWorkflow({ steps, role, calledSwarmTool, hasRetro, hasSwarmHarder, hasFeedback }) {
  if (steps === 0) return 'unknown';
  const isSwarm = Boolean(calledSwarmTool || role === 'coordinator');
  if (hasRetro && (isSwarm || hasSwarmHarder || role === 'worker')) {
    return hasSwarmHarder ? 'retro+swarm-harder' : 'retro+plain-swarm';
  }
  if (hasRetro) return 'skill-retro';
  if (hasSwarmHarder && hasFeedback) return 'feedback-batch+swarm-harder';
  if (hasSwarmHarder) return 'swarm-harder';
  if (isSwarm && hasFeedback) return 'feedback+plain-swarm';
  if (isSwarm) return 'plain-swarm';
  if (role === 'worker') return 'subagent';
  return 'standard';
}

export function reclassifyExpectedSandboxRetries(toolFailures, runCmdEvents) {
  if (!Array.isArray(toolFailures) || !Array.isArray(runCmdEvents) || !toolFailures.length || !runCmdEvents.length) {
    return { reclassifiedCount: 0, reclassifiedExitCount: 0 };
  }
  const eventByStep = new Map();
  for (const ev of runCmdEvents) {
    if (ev && Number.isInteger(ev.stepIndex)) eventByStep.set(ev.stepIndex, ev);
  }
  let reclassifiedCount = 0;
  let reclassifiedExitCount = 0;
  for (const f of toolFailures) {
    if (f?.category !== 'sandbox_denied' || f?.tool_name !== 'run_command') continue;
    const cur = eventByStep.get(f.step_index);
    if (!cur || cur.bypassSandbox !== false) continue;
    if (!EXPECTED_SANDBOX_LOCK_RE.test(cur.rawText || f.signature || '')) continue;
    const hasRecovery = runCmdEvents.some(
      (n) => n.stepIndex > f.step_index && n.stepIndex <= f.step_index + 20 && n.bypassSandbox === true && n.succeeded === true,
    );
    if (!hasRecovery) continue;
    f.category = 'sandbox_expected_retry';
    reclassifiedCount += 1;
    if (f.exit_code != null && f.exit_code !== 0) reclassifiedExitCount += 1;
  }
  return { reclassifiedCount, reclassifiedExitCount };
}
