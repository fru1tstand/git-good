/**
 * Atomic file-queue IPC client & liveness check for skill-retro sidecar
 * under ${PLUGIN_DATA}/sidecar/.
 */

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { createCodedError, writeFileAtomic } from './paths.mjs';

function isPidAlive(pid) {
  if (!Number.isInteger(pid) || pid <= 0) return false;
  try {
    process.kill(pid, 0);
    return true;
  } catch (err) {
    return err?.code === 'EPERM';
  }
}

const sleepMs = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function getLatestSidecarSourceMtimeMs(pkgRoot) {
  if (!pkgRoot) return 0;
  let maxMs = 0;
  for (const rel of ['sidecar-sync.mjs', path.join('lib', 'sidecar-handlers.mjs')]) {
    try {
      const st = fs.statSync(path.join(pkgRoot, rel));
      if (Number.isFinite(st.mtimeMs) && st.mtimeMs > maxMs) maxMs = st.mtimeMs;
    } catch {
      /* missing optional file */
    }
  }
  return maxMs;
}

export function createSidecarIpc(paths) {
  const ensureDirs = () => {
    fs.mkdirSync(paths.sidecarRequestsDir, { recursive: true });
    fs.mkdirSync(paths.sidecarResponsesDir, { recursive: true });
  };

  function readStatus() {
    if (!paths?.sidecarStatusFile || !fs.existsSync(paths.sidecarStatusFile)) return null;
    try {
      const parsed = JSON.parse(fs.readFileSync(paths.sidecarStatusFile, 'utf8'));
      return parsed && typeof parsed === 'object' ? parsed : null;
    } catch {
      return null;
    }
  }

  function isAlive({ maxAgeMs = 90_000 } = {}) {
    const status = readStatus();
    if (!status) return false;
    if (status.lsConfigured !== true || status.hasCsrfToken !== true) return false;
    if (!isPidAlive(status.pid)) return false;
    const hb = Date.parse(status.heartbeatAt);
    if (!Number.isFinite(hb)) return false;
    return Date.now() - hb <= maxAgeMs;
  }

  function getStatusSummary(lastMetadataSyncAt = null) {
    const status = readStatus();
    const alive = isAlive();
    const startedAt = status?.startedAt || null;
    const startedMs = startedAt ? Date.parse(startedAt) : NaN;
    const sourceMtimeMs = getLatestSidecarSourceMtimeMs(paths?.pkgRoot);
    return {
      alive,
      stale: Boolean(alive && Number.isFinite(startedMs) && sourceMtimeMs > startedMs),
      startedAt,
      lsConfigured: Boolean(status?.lsConfigured),
      hasCsrfToken: Boolean(status?.hasCsrfToken),
      heartbeatAt: status?.heartbeatAt || null,
      lastMetadataSyncAt: lastMetadataSyncAt || null,
    };
  }

  async function sendRequest(action, payload = {}, { timeoutMs = 15_000, pollMs = 50 } = {}) {
    if (typeof action !== 'string' || !action.trim()) {
      throw createCodedError('Sidecar action is required', 'INVALID_ARGUMENT');
    }
    ensureDirs();
    const reqId = `req_${Date.now()}_${crypto.randomBytes(4).toString('hex')}`;
    const reqFile = path.join(paths.sidecarRequestsDir, `${reqId}.json`);
    const respFile = path.join(paths.sidecarResponsesDir, `${reqId}.json`);
    writeFileAtomic(
      reqFile,
      JSON.stringify({ id: reqId, action: action.trim(), payload, createdAt: new Date().toISOString() }),
    );

    const deadline = Date.now() + timeoutMs;
    while (Date.now() < deadline) {
      if (fs.existsSync(respFile)) {
        let resp = null;
        try {
          resp = JSON.parse(fs.readFileSync(respFile, 'utf8'));
        } catch {
          await sleepMs(pollMs);
          continue;
        }
        try {
          fs.unlinkSync(respFile);
        } catch {
          /* ignore */
        }
        if (!resp?.ok) {
          throw createCodedError(resp?.error || `Sidecar action '${action}' failed`, resp?.code || 'SIDECAR_ERROR');
        }
        return resp;
      }
      await sleepMs(pollMs);
    }

    try {
      if (fs.existsSync(reqFile)) fs.unlinkSync(reqFile);
    } catch {
      /* ignore */
    }
    throw createCodedError(`Sidecar request '${action}' timed out after ${timeoutMs}ms`, 'SIDECAR_TIMEOUT');
  }

  return { readStatus, isAlive, getStatusSummary, sendRequest };
}
