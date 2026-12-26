/**
 * Path resolution, atomic file writes, and PII/path sanitization helpers
 * for skill-retro. Strictly independent of tools/design-reviewer.
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_REPO_ROOT = path.resolve(__dirname, '../../..');

export const SAFE_ID_RE = /^[a-zA-Z0-9_-]{1,64}$/;
export const BATCH_ID_RE = /^batch_\d+_[0-9a-f]{4,12}$/i;
const RETRYABLE_RENAME_CODES = new Set(['EPERM', 'EACCES', 'EBUSY']);
const WAIT_BUF = new Int32Array(new SharedArrayBuffer(4));

export function createCodedError(message, code = 'ERROR') {
  const err = new Error(message);
  err.code = code;
  return err;
}

export function normalizeComparePath(p) {
  if (!p || typeof p !== 'string') return '';
  const cleaned = path.resolve(p).replace(/\\/g, '/').replace(/\/+$/, '');
  return process.platform === 'win32' ? cleaned.toLowerCase() : cleaned;
}

export function normalizeSlashPath(p) {
  return String(p || '').replace(/\\/g, '/');
}

export function renameWithRetrySync(src, dest, { retries = 4, delayMs = 20 } = {}) {
  let attempt = 0;
  while (true) {
    try {
      fs.renameSync(src, dest);
      return;
    } catch (err) {
      if (!RETRYABLE_RENAME_CODES.has(err?.code) || attempt >= retries) throw err;
      attempt += 1;
      Atomics.wait(WAIT_BUF, 0, 0, delayMs);
    }
  }
}

export function writeFileAtomic(filePath, content) {
  const dir = path.dirname(filePath);
  fs.mkdirSync(dir, { recursive: true });
  const tmpPath = `${filePath}.${process.pid}.${crypto.randomBytes(3).toString('hex')}.tmp`;
  try {
    fs.writeFileSync(tmpPath, content, 'utf8');
    renameWithRetrySync(tmpPath, filePath);
  } catch (err) {
    try {
      if (fs.existsSync(tmpPath)) fs.unlinkSync(tmpPath);
    } catch {
      /* ignore cleanup error */
    }
    throw err;
  }
}

export function resolveRepoRoot(override, env = process.env) {
  const raw =
    typeof override === 'string' && override.trim()
      ? override.trim()
      : env?.SKILL_RETRO_REPO_ROOT && env.SKILL_RETRO_REPO_ROOT.trim()
        ? env.SKILL_RETRO_REPO_ROOT.trim()
        : DEFAULT_REPO_ROOT;
  return path.resolve(raw);
}

export function resolveAppDataDir(override, env = process.env) {
  const raw =
    typeof override === 'string' && override.trim()
      ? override.trim()
      : env?.ANTIGRAVITY_APP_DATA_DIR && env.ANTIGRAVITY_APP_DATA_DIR.trim()
        ? env.ANTIGRAVITY_APP_DATA_DIR.trim()
        : path.join(os.homedir(), '.gemini', 'antigravity');
  return path.resolve(raw);
}

export function resolveBrainDir(override, { appDataDir, env = process.env } = {}) {
  const raw =
    typeof override === 'string' && override.trim()
      ? override.trim()
      : env?.SKILL_RETRO_BRAIN_DIR && env.SKILL_RETRO_BRAIN_DIR.trim()
        ? env.SKILL_RETRO_BRAIN_DIR.trim()
        : path.join(resolveAppDataDir(appDataDir, env), 'brain');
  return path.resolve(raw);
}

export function resolveProjectsDir(override, env = process.env) {
  if (override === null || override === '__none__') return null;
  if (typeof override === 'string' && override.trim()) {
    return path.resolve(override.trim());
  }
  const envVal = String(env?.SKILL_RETRO_PROJECTS_DIR || '').trim();
  if (envVal === '__none__') return null;
  if (envVal) return path.resolve(envVal);
  return path.join(os.homedir(), '.gemini', 'config', 'projects');
}

export function resolvePluginDataDir({ pluginDataDir, argv = process.argv, env = process.env, appDataDir } = {}) {
  const candidates = [];
  if (typeof pluginDataDir === 'string') candidates.push(pluginDataDir);
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg.startsWith('--data-dir=')) candidates.push(arg.slice('--data-dir='.length));
    else if (arg.startsWith('--data_dir=')) candidates.push(arg.slice('--data_dir='.length));
    else if ((arg === '--data-dir' || arg === '--data_dir') && argv[i + 1]) candidates.push(argv[i + 1]);
  }
  if (typeof env?.SKILL_RETRO_DATA_DIR === 'string') candidates.push(env.SKILL_RETRO_DATA_DIR);
  if (typeof env?.PLUGIN_DATA === 'string') candidates.push(env.PLUGIN_DATA);

  for (const raw of candidates) {
    const trimmed = String(raw || '').trim();
    if (!trimmed) continue;
    if (trimmed.includes('${PLUGIN_DATA}') || trimmed.includes('$PLUGIN_DATA')) continue;
    return path.resolve(trimmed);
  }
  return path.join(resolveAppDataDir(appDataDir, env), 'plugin_data', 'skill-retro');
}

export function resolveBatchesDir(repoRoot) {
  return path.join(resolveRepoRoot(repoRoot), '.design-review', 'batches');
}

export function getPaths(options = {}) {
  const env = options.env || process.env;
  const repoRoot = resolveRepoRoot(options.repoRoot, env);
  const appDataDir = resolveAppDataDir(options.appDataDir, env);
  const brainDir = resolveBrainDir(options.brainDir, { appDataDir, env });
  const projectsDir = resolveProjectsDir(options.projectsDir, env);
  const pluginDataDir = resolvePluginDataDir({
    pluginDataDir: options.pluginDataDir,
    argv: options.argv || process.argv,
    env,
    appDataDir,
  });
  const batchesDir = options.batchesDir ? path.resolve(options.batchesDir) : resolveBatchesDir(repoRoot);
  const sidecarDir = options.sidecarDir ? path.resolve(options.sidecarDir) : path.join(pluginDataDir, 'sidecar');
  const pkgRoot = path.resolve(__dirname, '..');
  return {
    pkgRoot,
    repoRoot,
    appDataDir,
    brainDir,
    projectsDir,
    pluginDataDir,
    batchesDir,
    sidecarDir,
    sidecarStatusFile: path.join(sidecarDir, 'status.json'),
    sidecarRequestsDir: path.join(sidecarDir, 'requests'),
    sidecarResponsesDir: path.join(sidecarDir, 'responses'),
    dbPath: path.join(pluginDataDir, 'index.sqlite'),
    pricingPath: path.join(pluginDataDir, 'pricing.json'),
    distAppHtml: path.join(pkgRoot, 'dist', 'app.html'),
  };
}

function buildPathRegex(rawPath) {
  const escaped = String(rawPath || '')
    .replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    .replace(/(?:\\\\|\/)+/g, '[\\\\/]+');
  return new RegExp(escaped, 'gi');
}

export function sanitizeSignature(rawText, { maxLen = 140, repoRoot = '', appDataDir = '' } = {}) {
  let s = String(rawText || '').replace(/\r?\n+/g, ' ').replace(/\s+/g, ' ').trim();
  if (!s) return 'error';
  if (appDataDir) {
    s = s.replace(buildPathRegex(appDataDir), '<appDataDir>');
  }
  if (repoRoot) {
    s = s.replace(buildPathRegex(repoRoot), '<repo>');
  }
  s = s
    .replace(/[A-Za-z]:[\\/]Users[\\/][^\\/\s]+/gi, '<home>')
    .replace(/\/(?:Users|home)\/[^/\s]+/gi, '<home>');
  if (s.length > maxLen) {
    s = `${s.slice(0, maxLen - 3)}...`;
  }
  return s;
}
