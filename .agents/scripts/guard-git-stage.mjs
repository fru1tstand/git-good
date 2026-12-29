/**
 * PreToolUse (`run_command`) hook: blocks staging protected PII/secret paths,
 * then runs deterministic pre-git doc index refresh & CODEBASE_MAP.md drift check.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { GIT_ADD_RE, GIT_COMMIT_RE, handlePreGitDocsHook } from './auto-refresh-docs.mjs';

const ALLOW = JSON.stringify({ decision: 'allow' });

const PROTECTED_RE =
  /(^|[\s"'`;=/\\])(training_data|secrets\.properties|local\.properties|build[\\/]sim-reports|\.design-review|[^\s"'`;=/\\]+\.fitnotes)($|[\s"'`;=/\\])/i;

export function evaluateHookPayload(raw, options = {}) {
  if (!raw || !raw.trim()) return { decision: 'allow' };
  let payload;
  try {
    payload = JSON.parse(raw);
  } catch {
    return { decision: 'allow' };
  }

  const toolName = String(payload?.toolCall?.name ?? '');
  if (toolName !== 'run_command') return { decision: 'allow' };

  const cmd = String(payload?.toolCall?.args?.CommandLine ?? '');
  if (GIT_ADD_RE.test(cmd) && PROTECTED_RE.test(cmd)) {
    return {
      decision: 'deny',
      reason:
        'Blocked staging protected path (training_data/, secrets.properties, local.properties, build/sim-reports/, .design-review/, or *.fitnotes). Keep personal backups, local review artifacts, and secrets out of git.',
    };
  }

  if (GIT_ADD_RE.test(cmd) || GIT_COMMIT_RE.test(cmd)) {
    try {
      const result = handlePreGitDocsHook(payload, cmd, options);
      if (result) return result;
    } catch (err) {
      const stderr = options.stderr ?? process.stderr;
      try {
        stderr?.write?.(`[guard-git-stage] pre-git doc hook failed: ${err?.message || err}\n`);
      } catch {
        // Ignore logging errors
      }
    }
  }

  return { decision: 'allow' };
}

const __filename = fileURLToPath(import.meta.url);
const isMain =
  process.argv[1] &&
  path.resolve(process.argv[1]).toLowerCase() === __filename.toLowerCase();

if (isMain) {
  try {
    const raw = fs.readFileSync(0, 'utf8');
    process.stdout.write(JSON.stringify(evaluateHookPayload(raw)) + '\n');
  } catch {
    process.stdout.write(ALLOW + '\n');
  }
}
