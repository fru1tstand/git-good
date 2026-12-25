/**
 * Repository path resolution and strict path-jail validation helpers.
 */

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DEFAULT_REPO_ROOT = path.resolve(__dirname, '../../..');

export const SAFE_ID_RE = /^[a-zA-Z0-9_-]{1,64}$/;
export const SAFE_MODEL_RE = /^[a-zA-Z0-9._-]{1,80}$/;
export const FITNOTES_FILENAME_RE = /^[a-zA-Z0-9._ -]{1,128}\.fitnotes$/;
export const DATA_URL_PNG_PREFIX = 'data:image/png;base64,';
const PNG_MAGIC = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
const MAX_ANNOTATED_PNG_BYTES = 15 * 1024 * 1024;
const RETRYABLE_RENAME_CODES = new Set(['EPERM', 'EACCES', 'EBUSY']);
const WAIT_BUF = new Int32Array(new SharedArrayBuffer(4));

export function renameWithRetrySync(src, dest, { retries = 4, delayMs = 20 } = {}) {
  let attempt = 0;
  while (true) {
    try {
      fs.renameSync(src, dest);
      return;
    } catch (err) {
      if (!RETRYABLE_RENAME_CODES.has(err?.code) || attempt >= retries) {
        throw err;
      }
      attempt += 1;
      Atomics.wait(WAIT_BUF, 0, 0, delayMs);
    }
  }
}

export function writeFileAtomic(filePath, content) {
  const tmpPath = `${filePath}.${process.pid}.${crypto.randomBytes(3).toString('hex')}.tmp`;
  try {
    fs.writeFileSync(tmpPath, content, 'utf8');
    renameWithRetrySync(tmpPath, filePath);
  } catch (err) {
    try { if (fs.existsSync(tmpPath)) fs.unlinkSync(tmpPath); } catch { /* ignore */ }
    throw err;
  }
}

export function resolvePluginDataDir({ pluginDataDir, argv = process.argv, env = process.env } = {}) {
  const candidates = [];
  if (typeof pluginDataDir === 'string') candidates.push(pluginDataDir);
  for (let i = 0; i < argv.length; i += 1) {
    const arg = argv[i];
    if (arg.startsWith('--data-dir=')) candidates.push(arg.slice('--data-dir='.length));
    else if (arg.startsWith('--data_dir=')) candidates.push(arg.slice('--data_dir='.length));
    else if ((arg === '--data-dir' || arg === '--data_dir') && argv[i + 1]) candidates.push(argv[i + 1]);
  }
  if (typeof env?.GITGOOD_PLUGIN_DATA === 'string') candidates.push(env.GITGOOD_PLUGIN_DATA);
  if (typeof env?.PLUGIN_DATA === 'string') candidates.push(env.PLUGIN_DATA);

  for (const raw of candidates) {
    const trimmed = String(raw || '').trim();
    if (!trimmed) continue;
    // Guard against unexpanded template placeholders like "${PLUGIN_DATA}"
    if (trimmed.includes('${PLUGIN_DATA}') || trimmed.includes('$PLUGIN_DATA')) continue;
    return path.resolve(trimmed);
  }
  return null;
}

export function computeRepoKey(repoRoot) {
  const resolved = resolveRepoRoot(repoRoot);
  return crypto
    .createHash('sha256')
    .update(process.platform === 'win32' ? resolved.toLowerCase() : resolved)
    .digest('hex')
    .slice(0, 12);
}

export function readPngDimensionsFromBuffer(buf) {
  if (!Buffer.isBuffer(buf) || buf.length < 24 || !buf.subarray(0, 8).equals(PNG_MAGIC)) {
    return { width: 0, height: 0 };
  }
  return { width: buf.readUInt32BE(16), height: buf.readUInt32BE(20) };
}

export function decodePngDataUrl(dataUrl) {
  if (typeof dataUrl !== 'string' || !dataUrl.startsWith(DATA_URL_PNG_PREFIX)) {
    throw createCodedError('Expected data:image/png;base64,... dataUrl', 'INVALID_ARGUMENT');
  }
  const b64 = dataUrl.slice(DATA_URL_PNG_PREFIX.length).replace(/\s+/g, '');
  if (!b64 || !/^[A-Za-z0-9+/]+={0,2}$/.test(b64)) {
    throw createCodedError('Invalid base64 PNG payload', 'INVALID_ARGUMENT');
  }
  if (Math.floor((b64.length * 3) / 4) > MAX_ANNOTATED_PNG_BYTES) {
    throw createCodedError('Annotated PNG exceeds 15 MiB limit', 'PAYLOAD_TOO_LARGE');
  }
  const buf = Buffer.from(b64, 'base64');
  if (buf.length === 0 || buf.length > MAX_ANNOTATED_PNG_BYTES) {
    throw createCodedError('Annotated PNG size must be between 1 byte and 15 MiB', 'PAYLOAD_TOO_LARGE');
  }
  return buf;
}

export function createCodedError(message, code) {
  const err = new Error(message);
  err.code = code;
  return err;
}

export function resolveRepoRoot(overrideDir) {
  const candidate =
    typeof overrideDir === 'string' && overrideDir.trim()
      ? overrideDir.trim()
      : process.env.GITGOOD_REPO_ROOT && process.env.GITGOOD_REPO_ROOT.trim()
        ? process.env.GITGOOD_REPO_ROOT.trim()
        : DEFAULT_REPO_ROOT;
  return path.resolve(candidate);
}

export function getPaths(repoRoot) {
  const root = resolveRepoRoot(repoRoot);
  const reviewDir = path.join(root, '.design-review');
  const snapshotsDir = path.join(reviewDir, 'snapshots');
  return {
    repoRoot: root,
    reviewDir,
    snapshotsDir,
    sessionFile: path.join(reviewDir, 'session.json'),
    feedbackMdFile: path.join(reviewDir, 'feedback.md'),
    feedbackJsonFile: path.join(reviewDir, 'feedback.json'),
    trainingDataDir: path.join(root, 'training_data'),
    simDayTDir: path.join(root, 'build', 'sim-reports', 'day-t'),
    distAppHtml: path.join(root, 'tools', 'design-reviewer', 'dist', 'app.html'),
  };
}

export function assertSafeId(id, label = 'id') {
  if (typeof id !== 'string' || !SAFE_ID_RE.test(id)) {
    throw createCodedError(
      `Invalid ${label}: must match ${SAFE_ID_RE.source}`,
      'INVALID_ID',
    );
  }
  return id;
}

export function resolveJailedFitnotesPath(backupName, trainingDataDir) {
  if (typeof backupName !== 'string' || !backupName) {
    throw createCodedError('backupName is required', 'INVALID_PATH');
  }
  if (
    backupName.includes('/') ||
    backupName.includes('\\') ||
    backupName.includes('..') ||
    backupName.includes('\0') ||
    backupName.startsWith('.') ||
    backupName.trim() !== backupName
  ) {
    throw createCodedError(
      `Invalid FitNotes backup name '${backupName}': path separators and traversal are forbidden`,
      'INVALID_PATH',
    );
  }
  if (!FITNOTES_FILENAME_RE.test(backupName)) {
    throw createCodedError(
      `Invalid FitNotes backup name '${backupName}': must match ${FITNOTES_FILENAME_RE.source}`,
      'INVALID_PATH',
    );
  }

  const baseDir = path.resolve(trainingDataDir);
  const resolved = path.resolve(baseDir, backupName);
  if (path.dirname(resolved) !== baseDir || path.basename(resolved) !== backupName) {
    throw createCodedError(
      `FitNotes backup path '${backupName}' escapes training_data directory`,
      'INVALID_PATH',
    );
  }

  if (!fs.existsSync(resolved)) {
    throw createCodedError(`FitNotes backup not found: ${backupName}`, 'NOT_FOUND');
  }

  const realDir = fs.realpathSync(baseDir);
  const realTarget = fs.realpathSync(resolved);
  if (path.dirname(realTarget) !== realDir) {
    throw createCodedError(
      `FitNotes backup symlink '${backupName}' escapes training_data directory`,
      'INVALID_PATH',
    );
  }
  if (!fs.statSync(realTarget).isFile()) {
    throw createCodedError(`FitNotes backup '${backupName}' is not a regular file`, 'INVALID_PATH');
  }

  return resolved;
}

export function resolveJailedSnapshotPath(snapshotsDir, fileName) {
  if (typeof fileName !== 'string' || !fileName) {
    throw createCodedError('Snapshot fileName is required', 'INVALID_PATH');
  }
  if (
    fileName.includes('/') ||
    fileName.includes('\\') ||
    fileName.includes('..') ||
    fileName.includes('\0') ||
    path.isAbsolute(fileName) ||
    /^[a-zA-Z]:/.test(fileName)
  ) {
    throw createCodedError(
      `Invalid snapshot fileName '${fileName}': traversal or path separators forbidden`,
      'INVALID_PATH',
    );
  }

  const baseDir = path.resolve(snapshotsDir);
  const resolved = path.resolve(baseDir, fileName);
  if (
    path.dirname(resolved) !== baseDir ||
    path.basename(resolved) !== fileName ||
    !resolved.startsWith(baseDir + path.sep)
  ) {
    throw createCodedError(
      `Snapshot path '${fileName}' escapes snapshots directory`,
      'INVALID_PATH',
    );
  }

  return resolved;
}
