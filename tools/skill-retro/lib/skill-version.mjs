/**
 * Deterministic git-based skill_version resolution for `.agents/` and `AGENTS.md`.
 * Zero external dependencies.
 */

import fs from 'node:fs';
import path from 'node:path';
import { execFileSync } from 'node:child_process';

export const SKILL_VERSION_PATHS = ['.agents/', 'AGENTS.md'];

const SKILL_VERSION_RE = /^([0-9a-f]{7,40})(-dirty)?$/i;
const GIT_HASH_RE = /^[0-9a-f]{7,40}$/i;

export function normalizeSkillVersion(raw) {
  if (typeof raw !== 'string') return null;
  const trimmed = raw.trim();
  const match = SKILL_VERSION_RE.exec(trimmed);
  if (!match) return null;
  return `${match[1].toLowerCase()}${match[2] ? '-dirty' : ''}`;
}

export function parseGitSkillLog(stdout) {
  if (!stdout || typeof stdout !== 'string') return [];
  const entries = [];
  for (const line of stdout.split(/\r?\n/)) {
    if (!line || !line.trim()) continue;
    const parts = line.split('\t');
    if (parts.length < 2) continue;
    const rawHash = parts[0].trim();
    const committedAt = parts[1].trim();
    const subject = parts.slice(2).join('\t').trim();
    if (!GIT_HASH_RE.test(rawHash)) continue;
    const committedMs = Date.parse(committedAt);
    if (!Number.isFinite(committedMs)) continue;
    entries.push({
      hash: rawHash.toLowerCase(),
      committedAt,
      committedMs,
      subject,
    });
  }
  entries.sort((a, b) => b.committedMs - a.committedMs);
  return entries;
}

function defaultExecGit(repoRoot, args) {
  return execFileSync('git', args, {
    cwd: repoRoot,
    encoding: 'utf8',
    windowsHide: true,
    timeout: 5000,
  });
}

export function loadSkillVersionHistory(repoRoot, { execGit } = {}) {
  if (!execGit) {
    if (!repoRoot || !fs.existsSync(path.join(repoRoot, '.git'))) return [];
  }
  const runGit = execGit || ((args) => defaultExecGit(repoRoot, args));
  try {
    const stdout = runGit(['log', '--format=%h%x09%cI%x09%s', '--', ...SKILL_VERSION_PATHS]);
    return parseGitSkillLog(stdout);
  } catch {
    return [];
  }
}

export function getCurrentSkillVersion(repoRoot, { execGit } = {}) {
  if (!execGit) {
    if (!repoRoot || !fs.existsSync(path.join(repoRoot, '.git'))) return null;
  }
  const runGit = execGit || ((args) => defaultExecGit(repoRoot, args));
  try {
    const rawHash = String(runGit(['log', '-1', '--format=%h', '--', ...SKILL_VERSION_PATHS]) || '').trim();
    if (!GIT_HASH_RE.test(rawHash)) return null;
    const hash = rawHash.toLowerCase();
    const statusOut = String(runGit(['status', '--porcelain', '--', ...SKILL_VERSION_PATHS]) || '').trim();
    const dirty = statusOut.length > 0;
    return {
      hash,
      dirty,
      value: dirty ? `${hash}-dirty` : hash,
    };
  } catch {
    return null;
  }
}

export function resolveSkillVersionAt(history, isoTimestamp) {
  if (!Array.isArray(history) || history.length === 0 || !isoTimestamp) return null;
  const targetMs = Date.parse(isoTimestamp);
  if (!Number.isFinite(targetMs)) return null;
  const sorted = [...history].sort((a, b) => b.committedMs - a.committedMs);
  for (const entry of sorted) {
    if (Number.isFinite(entry?.committedMs) && entry.committedMs <= targetMs) {
      return entry.hash ? String(entry.hash).toLowerCase() : null;
    }
  }
  return null;
}
