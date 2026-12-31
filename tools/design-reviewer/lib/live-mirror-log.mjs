/**
 * Bounded rolling JSONL diagnostic logger for live device mirroring.
 * Keeps an in-memory ring buffer and rotates `.design-review/live-mirror.log` at `maxBytes`.
 */

import fs from 'node:fs';
import path from 'node:path';

const ALLOWED_DIAG_KEYS = new Set([
  'source',
  'serial',
  'backend',
  'mode',
  'codec',
  'state',
  'reason',
  'message',
  'code',
  'port',
  'elapsedMs',
  'attempt',
  'count',
  'receivedAnyH264Frame',
  'deviceHubRetried',
  'stderr',
  'checkedLogs',
]);

const MAX_STRING_LEN = 300;

function sanitizeString(value) {
  return String(value).replace(/[\x00-\x1f\x7f]+/g, ' ').trim().slice(0, MAX_STRING_LEN);
}

export function sanitizeDetails(details) {
  if (!details || typeof details !== 'object' || Array.isArray(details)) return {};
  const out = {};
  for (const key of ALLOWED_DIAG_KEYS) {
    if (!Object.prototype.hasOwnProperty.call(details, key)) continue;
    const val = details[key];
    if (val === undefined || val === null) continue;
    if (typeof val === 'string') {
      const cleaned = sanitizeString(val);
      if (cleaned) out[key] = cleaned;
    } else if (typeof val === 'number') {
      if (Number.isFinite(val)) out[key] = val;
    } else if (typeof val === 'boolean') {
      out[key] = val;
    }
  }
  return out;
}

export function createLiveMirrorLogger({ logFilePath = null, maxBytes = 256 * 1024, maxRecent = 40 } = {}) {
  const recent = [];
  const safeMaxBytes = Math.max(1024, Number(maxBytes) || 256 * 1024);
  const safeMaxRecent = Math.max(1, Number(maxRecent) || 40);

  function log(event, details = {}) {
    const entry = {
      ts: new Date().toISOString(),
      event: sanitizeString(event || 'unknown') || 'unknown',
      ...sanitizeDetails(details),
    };
    recent.push(entry);
    while (recent.length > safeMaxRecent) recent.shift();

    if (typeof logFilePath === 'string' && logFilePath.trim()) {
      try {
        fs.mkdirSync(path.dirname(logFilePath), { recursive: true });
        fs.appendFileSync(logFilePath, `${JSON.stringify(entry)}\n`, 'utf8');
        const size = fs.statSync(logFilePath).size;
        if (size > safeMaxBytes) {
          const buf = fs.readFileSync(logFilePath);
          const cut = Math.max(0, buf.length - Math.floor(safeMaxBytes / 2));
          const nl = buf.indexOf(0x0a, cut);
          const trimmed = nl !== -1 && nl + 1 < buf.length
            ? buf.subarray(nl + 1)
            : Buffer.alloc(0);
          fs.writeFileSync(logFilePath, trimmed);
        }
      } catch {
        /* ignore diagnostic logging failures */
      }
    }
    return entry;
  }

  function getRecentEvents(limit = 10) {
    const n = Math.max(0, Math.trunc(Number(limit) || 0));
    if (n === 0) return [];
    return recent.slice(-n).map((e) => ({ ...e }));
  }

  return { log, getRecentEvents, logFilePath };
}
