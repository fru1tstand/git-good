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
  if (step?.status === 'ERROR' || pendingTool === 'edit_file' || pendingTool === 'write_file') {
    const body = stripStepHeader(content);
    const explicitErr = typeof step?.error === 'string' && step.error.trim() ? step.error.trim() : '';
    if (explicitErr || EDIT_FAIL_RE.test(body)) {
      const isEditTool =
        pendingTool === 'edit_file' || pendingTool === 'write_file' || /\bTarget not found\b/i.test(body);
      return {
        category: isEditTool ? 'edit_fail' : 'tool_error',
        isEditFail: isEditTool,
        signature: sanitizeSignature(explicitErr || extractPrimaryErrorLine(body) || body, sanitizeOpts),
      };
    }
  }
  return null;
}
