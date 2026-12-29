/**
 * Pre-git doc-freshness auto-refresher & CODEBASE_MAP.md drift gate.
 * Invoked by `.agents/scripts/guard-git-stage.mjs` on `PreToolUse` (`run_command`).
 */

import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { refreshDocsIndexIfStale } from '../../tools/scripts/docs-index.mjs';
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
    fs.existsSync(path.join(dir, 'tools', 'scripts', 'docs-index.mjs'))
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

function parsePorcelainStatus(statusOut) {
  let docsOtherStaged = false;
  let protoHtmlStaged = false;
  let docsIndexStatus = { x: ' ', y: ' ', xy: '  ' };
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
    if (filePath === 'docs/INDEX.md') {
      docsIndexStatus = { x, y, xy };
    } else if (filePath.startsWith('docs/') && filePath.toLowerCase().endsWith('.md') && isStaged) {
      docsOtherStaged = true;
    } else if (filePath === 'design-prototype/INDEX.md') {
      protoIndexStatus = { x, y, xy };
    } else if (filePath === 'design-prototype/index.html' && isStaged) {
      protoHtmlStaged = true;
    }
  }

  return { docsOtherStaged, protoHtmlStaged, docsIndexStatus, protoIndexStatus };
}

function extractAddSegments(cmd) {
  return cmd
    .split(/(?:&&|\|\||[;\n|])/)
    .filter((seg) => GIT_ADD_RE.test(seg))
    .join(' ');
}

/**
 * Refreshes `docs/INDEX.md` and `design-prototype/INDEX.md` before `git add`/`git commit`,
 * blocks `git commit` when a refreshed index is left unstaged alongside doc/prototype changes,
 * and prompts with `force_ask` if `docs/CODEBASE_MAP.md` has structural drift.
 */
export function handlePreGitDocsHook(payload, cmd, options = {}) {
  const stderr = options.stderr ?? process.stderr;
  const isGitAdd = GIT_ADD_RE.test(cmd);
  const isGitCommit = GIT_COMMIT_RE.test(cmd);
  if (!isGitAdd && !isGitCommit) return null;

  const repoRoot = options.repoRoot ?? resolveRepoRoot(payload, cmd);
  if (!repoRoot || !fs.existsSync(path.join(repoRoot, 'docs', 'CODEBASE_MAP.md'))) return null;

  let docsRes = { changed: false };
  let protoRes = { changed: false };
  try {
    const docsDir = path.join(repoRoot, 'docs');
    if (fs.existsSync(docsDir)) {
      docsRes = refreshDocsIndexIfStale(docsDir, path.join(docsDir, 'INDEX.md'));
    }
    protoRes = refreshPrototypeIndexIfStale(repoRoot);
  } catch (err) {
    logStderr(stderr, `[auto-refresh-docs] index refresh failed: ${err?.message || err}`);
  }

  if (!isGitCommit) {
    return { decision: 'allow' };
  }

  let statusOut = '';
  try {
    const gitArgs = ['-C', repoRoot, 'status', '--porcelain', '--', 'docs', 'design-prototype'];
    statusOut = options.execGit
      ? options.execGit(gitArgs, repoRoot)
      : execFileSync('git', gitArgs, { encoding: 'utf8', windowsHide: true, timeout: 4000 });
  } catch (err) {
    logStderr(stderr, `[auto-refresh-docs] git status failed: ${err?.message || err}`);
  }

  const { docsOtherStaged, protoHtmlStaged, docsIndexStatus, protoIndexStatus } =
    parsePorcelainStatus(statusOut);
  const docsIndexDirty = docsIndexStatus.y !== ' ' || docsIndexStatus.xy === '??';
  const protoIndexDirty = protoIndexStatus.y !== ' ' || protoIndexStatus.xy === '??';

  const commitAllFlag =
    /\bgit\b[^;\n|&]*\bcommit\b[^;\n|&]*(?:\s-[a-zA-Z]*a[a-zA-Z]*\b|\s--all\b)/.test(cmd);
  const addSeg = isGitAdd ? extractAddSegments(cmd) : '';
  const addStagesAll =
    /(?:^|\s)(?:-A|--all|-u|--update|\.(?=\s|$|;|&|\|))/.test(addSeg);
  const addStagesDocsIndex =
    addStagesAll ||
    /(?:^|[\s"'`])docs(?:[\\/]INDEX\.md|[\\/]?)(?=$|[\s"'`;|&])/i.test(addSeg);
  const addStagesProtoIndex =
    addStagesAll ||
    /(?:^|[\s"'`])design-prototype(?:[\\/]INDEX\.md|[\\/]?)(?=$|[\s"'`;|&])/i.test(addSeg);

  const unstagedIndexes = [];
  if (
    docsIndexDirty &&
    (docsOtherStaged || docsRes.changed || (isGitAdd && /(?:^|[\s"'`])docs[\\/]/i.test(addSeg))) &&
    !(isGitAdd && addStagesDocsIndex) &&
    !(!isGitAdd && commitAllFlag && docsIndexStatus.xy !== '??')
  ) {
    unstagedIndexes.push('docs/INDEX.md');
  }
  if (
    protoIndexDirty &&
    (protoHtmlStaged ||
      protoRes.changed ||
      (isGitAdd && /(?:^|[\s"'`])design-prototype[\\/]/i.test(addSeg))) &&
    !(isGitAdd && addStagesProtoIndex) &&
    !(!isGitAdd && commitAllFlag && protoIndexStatus.xy !== '??')
  ) {
    unstagedIndexes.push('design-prototype/INDEX.md');
  }

  if (unstagedIndexes.length > 0) {
    return {
      decision: 'deny',
      reason:
        `Auto-refreshed ${unstagedIndexes.join(', ')} to match your doc changes. ` +
        `Please stage with \`git add ${unstagedIndexes.join(' ')}\` and re-run git commit.`,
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
