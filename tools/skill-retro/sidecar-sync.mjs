#!/usr/bin/env node
/**
 * Lightweight Antigravity plugin sidecar daemon for Skill Retro.
 * Keeps ANTIGRAVITY_LS_ADDRESS, ANTIGRAVITY_CSRF_TOKEN, and ANTIGRAVITY_PROJECT_ID
 * strictly in closure memory and serves `sync_conversations` & `create_conversation`
 * over an atomic file queue under `${PLUGIN_DATA}/sidecar/`.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createCodedError, getPaths, renameWithRetrySync, writeFileAtomic } from './lib/paths.mjs';
import { readProjectsIndex } from './lib/self-eval-reader.mjs';

const STALE_RESPONSE_AGE_MS = 5 * 60 * 1000;
const nn = (v) => (typeof v === 'string' && v.trim() ? v.trim() : null);

function tryParseJsonError(raw) {
  const trimmed = String(raw ?? '').trim();
  if (!trimmed) return '';
  try {
    const parsed = JSON.parse(trimmed);
    if (typeof parsed?.error === 'string' && parsed.error.trim()) return parsed.error.trim();
    if (typeof parsed?.message === 'string' && parsed.message.trim()) return parsed.message.trim();
  } catch { /* not JSON */ }
  return trimmed;
}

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

  async function callConversationService(method, body, { timeoutMs = 15_000 } = {}) {
    if (!lsConfigured || !hasCsrfToken || typeof fetchImpl !== 'function') {
      throw createCodedError(
        'ANTIGRAVITY_LS_ADDRESS / ANTIGRAVITY_CSRF_TOKEN not configured in sidecar environment',
        'LS_NOT_CONFIGURED',
      );
    }
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const resp = await fetchImpl(`http://${lsAddress}/product.v1.ConversationService/${method}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Connect-Protocol-Version': '1',
          'x-antigravity-csrf-token': csrfToken,
        },
        body: JSON.stringify(body || {}),
        signal: controller.signal,
      });
      const text = await resp.text();
      if (!resp.ok) {
        throw createCodedError(`ConversationService/${method} failed: ${tryParseJsonError(text) || `HTTP ${resp.status}`}`, 'SERVICE_ERROR');
      }
      return text ? JSON.parse(text) : {};
    } finally {
      clearTimeout(timer);
    }
  }

  async function handleSyncConversations(payload = {}) {
    const includeArchived = payload.includeArchived !== undefined ? Boolean(payload.includeArchived) : true;
    const maxPages = Math.max(1, Math.min(50, Number(payload.maxPages) || 15));
    const seenTokens = new Set();
    const conversations = [];
    let pageToken = null;

    for (let page = 0; page < maxPages; page += 1) {
      const reqBody = {
        pageSize: 100,
        includeArchived,
        ...(pageToken ? { pageToken } : {}),
      };
      const data = await callConversationService('ListConversations', reqBody);
      const list = Array.isArray(data?.conversations) ? data.conversations : [];
      for (const c of list) {
        const id = nn(c?.id);
        if (!id) continue;
        const metaTags = Array.isArray(c?.metadata?.tags) ? c.metadata.tags : [];
        const annTags = Array.isArray(c?.annotations?.tags) ? c.annotations.tags : [];
        conversations.push({
          id,
          title: nn(c?.annotations?.title) || nn(c?.state?.summary) || nn(c?.title) || null,
          summary: nn(c?.state?.summary) || null,
          projectId: nn(c?.metadata?.projectId) || nn(c?.projectId) || null,
          archived: Boolean(c?.annotations?.archived),
          tags: [...metaTags, ...annTags].filter((t) => typeof t === 'string' && t.trim()),
          parentConversationId: nn(c?.metadata?.parentConversationId) || null,
          rootConversationId: nn(c?.metadata?.rootConversationId) || null,
          createTime: nn(c?.metadata?.createTime) || null,
          updateTime: nn(c?.state?.updateTime) || null,
        });
      }
      const next = nn(data?.nextPageToken);
      if (!next || seenTokens.has(next)) break;
      seenTokens.add(next);
      pageToken = next;
    }

    return { ok: true, conversations, count: conversations.length };
  }

  async function handleCreateConversation(payload = {}) {
    const prompt = String(payload.prompt ?? '').trim();
    if (!prompt) throw createCodedError('Non-empty prompt is required', 'INVALID_ARGUMENT');
    const title = String(payload.title || 'Skill Retro').replace(/[\r\n\0]+/g, ' ').trim().slice(0, 140);
    const model = String(payload.model || 'gemini-4-neon-high').trim() || 'gemini-4-neon-high';
    const tags = Array.isArray(payload.tags) ? payload.tags.map(String).filter(Boolean) : [];
    const resolvedProjectId = String(payload.projectId || '').trim() || resolveDefaultProjectId();

    const reqBody = {
      title,
      model,
      tags,
      prompt: [{ text: prompt }],
      ...(resolvedProjectId ? { projectId: resolvedProjectId } : {}),
    };
    const data = await callConversationService('CreateConversation', reqBody, { timeoutMs: 20_000 });
    const conversationId = nn(data?.conversation?.id) || nn(data?.id) || null;
    return { ok: true, conversationId, via: 'sidecar' };
  }

  async function dispatchAction(action, payload) {
    if (action === 'sync_conversations') return handleSyncConversations(payload);
    if (action === 'create_conversation') return handleCreateConversation(payload);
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
