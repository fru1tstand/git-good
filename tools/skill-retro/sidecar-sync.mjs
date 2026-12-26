#!/usr/bin/env node
/**
 * Lightweight Antigravity plugin sidecar daemon for Skill Retro.
 * Keeps ANTIGRAVITY_LS_ADDRESS, ANTIGRAVITY_CSRF_TOKEN, and ANTIGRAVITY_PROJECT_ID
 * strictly in closure memory and serves `sync_conversations`, `create_conversation`,
 * and `archive_conversations` over an atomic file queue under `${PLUGIN_DATA}/sidecar/`.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createCodedError, getPaths, renameWithRetrySync, writeFileAtomic } from './lib/paths.mjs';
import { readProjectsIndex } from './lib/self-eval-reader.mjs';
import { createSidecarHandlers } from './lib/sidecar-handlers.mjs';

const STALE_RESPONSE_AGE_MS = 5 * 60 * 1000;

export function createSidecarSync({
  repoRoot,
  pluginDataDir,
  brainDir,
  projectsDir,
  sidecarDir,
  env = process.env,
  fetchImpl = globalThis.fetch,
  heartbeatIntervalMs = 30_000,
  pollIntervalMs = 150,
} = {}) {
  const paths = getPaths({ repoRoot, pluginDataDir, brainDir, projectsDir, sidecarDir, env });
  const lsAddress = String(env?.ANTIGRAVITY_LS_ADDRESS || '').trim();
  const csrfToken = String(env?.ANTIGRAVITY_CSRF_TOKEN || '').trim();
  const envProjectId = String(env?.ANTIGRAVITY_PROJECT_ID || '').trim();
  const lsConfigured = Boolean(lsAddress);
  const hasCsrfToken = Boolean(csrfToken);

  let started = false;
  let stopped = false;
  let watcher = null;
  let heartbeatTimer = null;
  let pollTimer = null;
  let startedAtIso = new Date().toISOString();
  const claiming = new Set();

  const ensureDirs = () => {
    fs.mkdirSync(paths.sidecarRequestsDir, { recursive: true });
    fs.mkdirSync(paths.sidecarResponsesDir, { recursive: true });
  };

  function resolveDefaultProjectId() {
    const { repoProjectId, sidecarProjectIds = [] } = readProjectsIndex(paths.projectsDir, paths.repoRoot);
    if (repoProjectId) return repoProjectId;
    if (envProjectId && !sidecarProjectIds.includes(envProjectId)) return envProjectId;
    return '';
  }

  function writeStatus() {
    ensureDirs();
    const payload = {
      pid: process.pid,
      startedAt: startedAtIso,
      heartbeatAt: new Date().toISOString(),
      lsConfigured,
      hasCsrfToken,
      defaultProjectId: resolveDefaultProjectId(),
    };
    writeFileAtomic(paths.sidecarStatusFile, JSON.stringify(payload, null, 2));
  }

  function cleanupStaleResponses() {
    try {
      if (!fs.existsSync(paths.sidecarResponsesDir)) return;
      const now = Date.now();
      for (const name of fs.readdirSync(paths.sidecarResponsesDir)) {
        const full = path.join(paths.sidecarResponsesDir, name);
        try {
          const st = fs.statSync(full);
          if (st.isFile() && now - st.mtimeMs > STALE_RESPONSE_AGE_MS) fs.unlinkSync(full);
        } catch { /* ignore */ }
      }
    } catch { /* ignore */ }
  }

  const handlers = createSidecarHandlers({ lsAddress, csrfToken, resolveDefaultProjectId, fetchImpl });

  async function dispatchAction(action, payload) {
    if (action === 'sync_conversations') return handlers.handleSyncConversations(payload);
    if (action === 'create_conversation') return handlers.handleCreateConversation(payload);
    if (action === 'archive_conversations') return handlers.handleArchiveConversations(payload);
    throw createCodedError(`Unsupported sidecar action: ${action}`, 'UNSUPPORTED_ACTION');
  }

  async function processRequestFile(fileName) {
    const reqPath = path.join(paths.sidecarRequestsDir, fileName);
    const processingPath = `${reqPath}.processing`;
    if (claiming.has(fileName)) return;
    claiming.add(fileName);
    try {
      try {
        renameWithRetrySync(reqPath, processingPath);
      } catch {
        return;
      }
      let reqObj = null;
      let respPayload;
      try {
        reqObj = JSON.parse(fs.readFileSync(processingPath, 'utf8'));
        const result = await dispatchAction(reqObj?.action, reqObj?.payload);
        respPayload = { ok: true, id: reqObj?.id || fileName.replace(/\.json$/, ''), ...result };
      } catch (err) {
        respPayload = {
          ok: false,
          id: reqObj?.id || fileName.replace(/\.json$/, ''),
          code: err?.code || 'SIDECAR_ERROR',
          error: err?.message || String(err),
        };
      } finally {
        try { if (fs.existsSync(processingPath)) fs.unlinkSync(processingPath); } catch { /* ignore */ }
      }
      const respId = String(respPayload.id || fileName.replace(/\.json$/, '')).replace(/[^a-zA-Z0-9_-]/g, '_');
      writeFileAtomic(path.join(paths.sidecarResponsesDir, `${respId}.json`), JSON.stringify(respPayload));
    } finally {
      claiming.delete(fileName);
    }
  }

  async function scanRequests() {
    if (stopped) return;
    let files = [];
    try { files = fs.readdirSync(paths.sidecarRequestsDir); } catch { return; }
    for (const f of files) {
      if (stopped) return;
      if (f.endsWith('.json')) await processRequestFile(f);
    }
  }

  function start() {
    if (started && !stopped) return;
    started = true;
    stopped = false;
    startedAtIso = new Date().toISOString();
    ensureDirs();
    cleanupStaleResponses();
    writeStatus();
    process.stderr.write(`[skill-retro sidecar] Started (sidecarDir=${paths.sidecarDir}, lsConfigured=${lsConfigured}, hasCsrfToken=${hasCsrfToken})\n`);

    try {
      watcher = fs.watch(paths.sidecarRequestsDir, () => {
        if (!stopped) void scanRequests();
      });
      watcher.on('error', () => {});
    } catch {
      watcher = null;
    }

    heartbeatTimer = setInterval(() => {
      if (!stopped) writeStatus();
    }, heartbeatIntervalMs);

    pollTimer = setInterval(() => {
      if (!stopped) void scanRequests();
    }, pollIntervalMs);

    void scanRequests();
  }

  function stop() {
    stopped = true;
    if (heartbeatTimer) { clearInterval(heartbeatTimer); heartbeatTimer = null; }
    if (pollTimer) { clearInterval(pollTimer); pollTimer = null; }
    if (watcher) { try { watcher.close(); } catch { /* ignore */ } watcher = null; }
  }

  return { start, stop, scanRequests, getPaths: () => paths };
}

function isEntrypoint(importMetaUrl) {
  if (!process.argv[1]) return false;
  try {
    const entry = fs.realpathSync(path.resolve(process.argv[1]));
    const self = fs.realpathSync(fileURLToPath(importMetaUrl));
    return process.platform === 'win32' ? entry.toLowerCase() === self.toLowerCase() : entry === self;
  } catch { return false; }
}

if (isEntrypoint(import.meta.url)) {
  const sidecar = createSidecarSync();
  sidecar.start();
  const shutdown = () => { sidecar.stop(); process.exit(0); };
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);
}
