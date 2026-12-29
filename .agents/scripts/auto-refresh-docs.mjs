/**
 * Pre-git prototype-index auto-refresher & CODEBASE_MAP.md drift gate.
 * Invoked by `.agents/scripts/guard-git-stage.mjs` on `PreToolUse` (`run_command`).
 */

import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { refreshPrototypeIndexIfStale } from '../../tools/scripts/generate-prototype-index.mjs';
import { checkCodebaseMapDrift } from '../../tools/scripts/codebase-map-check.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_REPO_ROOT = path.resolve(__dirname, '../..');

export const GIT_ADD_RE = /\bgit\b[^;\n|&]*\b(add|stage)\b/i;
export const GIT_COMMIT_RE = /\bgit\b[^;\n|&]*\bcommit\b/i;

function logStderr(stderr, message) {
  try {
    stderr?.write?.(`${message}\n`);
  } catch {
    // Ignore logging errors
  }
}

function isGitGoodRepo(dir) {
  return (
    fs.existsSync(path.join(dir, 'docs', 'CODEBASE_MAP.md')) &&
    fs.existsSync(path.join(dir, 'tools', 'scripts', 'codebase-map-check.mjs'))
  );
}

function extractGitCPath(cmd, baseCwd) {
  const m = /\bgit(?:\s+(?:--no-pager|--literal-pathspecs|-c\s+\S+))*\s+-C\s+(?:"([^"]+)"|'([^']+)'|([^\s;|&]+))/i.exec(
    cmd,
  );
  if (!m) return '';
  const raw = m[1] ?? m[2] ?? m[3] ?? '';
  if (!raw) return '';
  return path.isAbsolute(raw) ? raw : path.resolve(baseCwd || process.cwd(), raw);
}

/**
 * Resolves the Git Good repository root from `-C`, `payload.cwd`, or `workspacePaths[0]`.
 * Returns `null` if a `.git` root is found for a different repository.
 */
export function resolveRepoRoot(payload, cmd = '') {
  const baseCwd = payload?.cwd ? path.resolve(String(payload.cwd)) : '';
  const gitCPath = extractGitCPath(cmd, baseCwd);
  const wsPath = payload?.workspacePaths?.[0] ? path.resolve(String(payload.workspacePaths[0])) : '';
  const candidates = [gitCPath, baseCwd, wsPath].filter(Boolean);

  for (const candidate of candidates) {
    let cur = path.resolve(candidate);
    while (true) {
      if (fs.existsSync(path.join(cur, '.git'))) {
        return isGitGoodRepo(cur) ? cur : null;
      }
      const parent = path.dirname(cur);
      if (parent === cur) break;
      cur = parent;
    }
  }

  return fs.existsSync(path.join(DEFAULT_REPO_ROOT, 'docs', 'CODEBASE_MAP.md'))
    ? DEFAULT_REPO_ROOT
    : null;
}

function parsePrototypePorcelain(statusOut) {
  let protoHtmlStaged = false;
  let protoIndexStatus = { x: ' ', y: ' ', xy: '  ' };

  for (const line of String(statusOut || '').split(/\r?\n/)) {
    if (line.length < 4) continue;
    const x = line[0];
    const y = line[1];
    const xy = line.slice(0, 2);
    let filePath = line.slice(3).trim();
    if (filePath.includes(' -> ')) {
      filePath = filePath.split(' -> ').pop().trim();
    }
    if (filePath.startsWith('"') && filePath.endsWith('"')) {
      filePath = filePath.slice(1, -1);
    }
    filePath = filePath.replace(/\\/g, '/');

    const isStaged = /[AMDRC]/.test(x);
    if (filePath === 'design-prototype/INDEX.md') {
      protoIndexStatus = { x, y, xy };
    } else if (filePath === 'design-prototype/index.html' && isStaged) {
      protoHtmlStaged = true;
    }
  }

  return { protoHtmlStaged, protoIndexStatus };
}

function extractAddSegments(cmd) {
  return cmd
    .split(/(?:&&|\|\||[;\n|])/)
    .filter((seg) => GIT_ADD_RE.test(seg))
    .join(' ');
}

/**
 * Refreshes `design-prototype/INDEX.md` before `git add`/`git commit`,
 * blocks `git commit` when a refreshed `design-prototype/INDEX.md` is left unstaged alongside
 * prototype changes, and prompts with `force_ask` if `docs/CODEBASE_MAP.md` has structural drift.
 */
export function handlePreGitDocsHook(payload, cmd, options = {}) {
  const stderr = options.stderr ?? process.stderr;
  const isGitAdd = GIT_ADD_RE.test(cmd);
  const isGitCommit = GIT_COMMIT_RE.test(cmd);
  if (!isGitAdd && !isGitCommit) return null;

  const repoRoot = options.repoRoot ?? resolveRepoRoot(payload, cmd);
  if (!repoRoot || !fs.existsSync(path.join(repoRoot, 'docs', 'CODEBASE_MAP.md'))) return null;

  let protoRes = { changed: false };
  try {
    protoRes = refreshPrototypeIndexIfStale(repoRoot);
  } catch (err) {
    logStderr(stderr, `[auto-refresh-docs] index refresh failed: ${err?.message || err}`);
  }

  if (!isGitCommit) {
    return { decision: 'allow' };
  }

  let statusOut = '';
  try {
    const gitArgs = ['-C', repoRoot, 'status', '--porcelain', '--', 'design-prototype'];
    statusOut = options.execGit
      ? options.execGit(gitArgs, repoRoot)
      : execFileSync('git', gitArgs, { encoding: 'utf8', windowsHide: true, timeout: 4000 });
  } catch (err) {
    logStderr(stderr, `[auto-refresh-docs] git status failed: ${err?.message || err}`);
  }

  const { protoHtmlStaged, protoIndexStatus } = parsePrototypePorcelain(statusOut);
  const protoIndexDirty = protoIndexStatus.y !== ' ' || protoIndexStatus.xy === '??';

  const commitAllFlag =
    /\bgit\b[^;\n|&]*\bcommit\b[^;\n|&]*(?:\s-[a-zA-Z]*a[a-zA-Z]*\b|\s--all\b)/.test(cmd);
  const addSeg = isGitAdd ? extractAddSegments(cmd) : '';
  const addStagesAll =
    /(?:^|\s)(?:-A|--all|-u|--update|\.(?=\s|$|;|&|\|))/.test(addSeg);
  const addStagesProtoIndex =
    addStagesAll ||
    /(?:^|[\s"'`])design-prototype(?:[\\/]INDEX\.md|[\\/]?)(?=$|[\s"'`;|&])/i.test(addSeg);

  if (
    protoIndexDirty &&
    (protoHtmlStaged ||
      protoRes.changed ||
      (isGitAdd && /(?:^|[\s"'`])design-prototype[\\/]/i.test(addSeg))) &&
    !(isGitAdd && addStagesProtoIndex) &&
    !(!isGitAdd && commitAllFlag && protoIndexStatus.xy !== '??')
  ) {
    return {
      decision: 'deny',
      reason:
        'Auto-refreshed design-prototype/INDEX.md to match your prototype changes. ' +
        'Please stage with `git add design-prototype/INDEX.md` and re-run git commit.',
    };
  }

  try {
    const drift = checkCodebaseMapDrift(repoRoot);
    if (drift.length > 0) {
      return {
        decision: 'force_ask',
        reason:
          'CODEBASE_MAP.md drift detected before git commit:\n' +
          drift.map((w) => `- ${w}`).join('\n') +
          '\nApprove to commit anyway (e.g. multi-wave WIP), or deny to update docs/CODEBASE_MAP.md first (.agents/skills/maintain-codebase-map/SKILL.md).',
      };
    }
  } catch (err) {
    logStderr(stderr, `[auto-refresh-docs] drift check failed: ${err?.message || err}`);
  }

  return { decision: 'allow' };
}
