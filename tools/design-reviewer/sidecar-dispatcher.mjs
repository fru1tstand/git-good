#!/usr/bin/env node
/**
 * Long-running Antigravity plugin sidecar daemon for Git Good Lab.
 *
 * Keeps ANTIGRAVITY_LS_ADDRESS, ANTIGRAVITY_CSRF_TOKEN, and ANTIGRAVITY_PROJECT_ID
 * strictly in closure memory (never written to disk or logs) and serves 3 atomic
 * file-queue IPC actions (`list_projects`, `create_conversation`, `refresh_models`)
 * under `${PLUGIN_DATA}/dispatch/`.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  createCodedError,
  getPaths,
  renameWithRetrySync,
  resolveRepoRoot,
  SAFE_MODEL_RE,
  writeFileAtomic,
} from './lib/paths.mjs';
import { createDispatchStore, readRepoPluginDataPointer } from './lib/dispatch-store.mjs';

const STALE_RESPONSE_AGE_MS = 5 * 60 * 1000;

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

export function createSidecarDispatcher({
  repoRoot,
  pluginDataDir,
  dispatchDir,
  projectsDir,
  disableRepoPointer = false,
  keepAlive = false,
  env = process.env,
  fetchImpl = globalThis.fetch,
  heartbeatIntervalMs = 30_000,
  pollIntervalMs = 150,
  modelRefreshTimeoutMs = 45_000,
  modelRefreshPollMs = 1_000,
} = {}) {
  const paths = getPaths(resolveRepoRoot(repoRoot));
  const lsAddress = String(env?.ANTIGRAVITY_LS_ADDRESS || '').trim();
  const csrfToken = String(env?.ANTIGRAVITY_CSRF_TOKEN || '').trim();
  const envProjectId = String(env?.ANTIGRAVITY_PROJECT_ID || '').trim();
  const lsConfigured = Boolean(lsAddress);
  const hasCsrfToken = Boolean(csrfToken);

  let dispatchStore = createDispatchStore({
    repoRoot: paths.repoRoot,
    pluginDataDir,
    dispatchDir,
    projectsDir,
    preferRepoPointer: true,
    disableRepoPointer,
  });

  let started = false;
  let stopped = false;
  let watcher = null;
  let heartbeatTimer = null;
  let pollTimer = null;
  let activeModelRefresh = null;
  let cachedProjects = [];
  let cachedProjectsUpdatedAt = null;
  let pointerCheckCounter = 0;
  const claiming = new Set();

  function logInfo(msg) {
    process.stderr.write(`[gitgood-lab sidecar] ${msg}\n`);
  }

  function ensureDirs() {
    fs.mkdirSync(dispatchStore.requestsDir, { recursive: true });
    fs.mkdirSync(dispatchStore.responsesDir, { recursive: true });
  }

  function resolveEffectiveDefaultProjectId(local = dispatchStore.readLocalProjects()) {
    if (local.repoProjectId) return local.repoProjectId;
    const sidecarSet = new Set(local.sidecarProjectIds);
    if (envProjectId && !sidecarSet.has(envProjectId)) return envProjectId;
    return '';
  }

  function writeStatus() {
    ensureDirs();
    const local = dispatchStore.readLocalProjects();
    const effectiveDefaultProjectId = resolveEffectiveDefaultProjectId(local);
    const payload = {
      pid: process.pid,
      startedAt: startedAtIso,
      heartbeatAt: new Date().toISOString(),
      lsConfigured,
      hasCsrfToken,
      defaultProjectId: effectiveDefaultProjectId,
      projects: cachedProjects,
      projectsUpdatedAt: cachedProjectsUpdatedAt,
    };
    writeFileAtomic(dispatchStore.statusFile, JSON.stringify(payload, null, 2));
  }

  let startedAtIso = new Date().toISOString();

  function cleanupStaleResponses() {
    try {
      if (!fs.existsSync(dispatchStore.responsesDir)) return;
      const now = Date.now();
      for (const name of fs.readdirSync(dispatchStore.responsesDir)) {
        const full = path.join(dispatchStore.responsesDir, name);
        try {
          const st = fs.statSync(full);
          if (st.isFile() && now - st.mtimeMs > STALE_RESPONSE_AGE_MS) {
            fs.unlinkSync(full);
          }
        } catch { /* ignore */ }
      }
    } catch { /* ignore */ }
  }

  function stopWatcher() {
    if (watcher) {
      try { watcher.close(); } catch { /* ignore */ }
      watcher = null;
    }
  }

  function startWatcher() {
    stopWatcher();
    try {
      watcher = fs.watch(dispatchStore.requestsDir, () => {
        if (!stopped) void scanRequests();
      });
      watcher.on('error', () => { /* rely on pollTimer fallback */ });
      if (!keepAlive) watcher.unref?.();
    } catch {
      watcher = null;
    }
  }

  function rebindIfPointerChanged() {
    if (dispatchDir || disableRepoPointer) return;
    const pointerDir = readRepoPluginDataPointer(paths.repoRoot);
    if (pointerDir && path.resolve(pointerDir) !== path.resolve(dispatchStore.baseDir)) {
      dispatchStore = createDispatchStore({
        repoRoot: paths.repoRoot,
        pluginDataDir,
        dispatchDir: pointerDir,
        projectsDir,
        disableRepoPointer: true,
      });
      ensureDirs();
      cleanupStaleResponses();
      writeStatus();
      startWatcher();
      logInfo(`Rebound dispatch baseDir via pointer -> ${dispatchStore.baseDir}`);
    }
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
    timer.unref?.();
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
        const detail = tryParseJsonError(text) || `HTTP ${resp.status}`;
        throw createCodedError(`ConversationService/${method} failed: ${detail}`, 'SPAWN_FAILED');
      }
      return text ? JSON.parse(text) : {};
    } finally {
      clearTimeout(timer);
    }
  }

  async function archiveConversation(conversationId) {
    if (!conversationId) return false;
    try {
      await callConversationService(
        'UpdateConversation',
        { conversationId, annotations: { archived: true } },
        { timeoutMs: 8_000 },
      );
      return true;
    } catch {
      return false;
    }
  }

  async function handleListProjects() {
    const local = dispatchStore.readLocalProjects();
    const sidecarIdSet = new Set(local.sidecarProjectIds);
    const effectiveDefaultProjectId = resolveEffectiveDefaultProjectId(local);

    const data = await callConversationService('ListConversations', {
      pageSize: 100,
      includeArchived: false,
    });
    const list = Array.isArray(data?.conversations) ? data.conversations : [];
    const byId = new Map();

    for (const lp of local.projects) {
      byId.set(lp.id, {
        id: lp.id,
        name: lp.name,
        conversationCount: 0,
        lastUpdatedAt: null,
        _lastMs: 0,
        recentTitle: '',
      });
    }

    for (const conv of list) {
      const projectId = String(conv?.metadata?.projectId || conv?.projectId || '').trim();
      if (!projectId || sidecarIdSet.has(projectId)) continue;
      const updated =
        String(
          conv?.state?.updateTime ||
            conv?.updateTime ||
            conv?.metadata?.createTime ||
            conv?.createTime ||
            '',
        ).trim() || null;
      const updatedMs = updated ? Date.parse(updated) : 0;
      const title = String(conv?.annotations?.title || conv?.state?.summary || conv?.title || '').trim();

      const existing = byId.get(projectId);
      if (!existing) {
        byId.set(projectId, {
          id: projectId,
          name: '',
          conversationCount: 1,
          lastUpdatedAt: updated,
          _lastMs: Number.isFinite(updatedMs) ? updatedMs : 0,
          recentTitle: title,
        });
      } else {
        existing.conversationCount += 1;
        if (Number.isFinite(updatedMs) && updatedMs >= existing._lastMs) {
          existing._lastMs = updatedMs;
          existing.lastUpdatedAt = updated;
          if (title) existing.recentTitle = title;
        }
      }
    }

    if (effectiveDefaultProjectId && !byId.has(effectiveDefaultProjectId)) {
      byId.set(effectiveDefaultProjectId, {
        id: effectiveDefaultProjectId,
        name: '',
        conversationCount: 0,
        lastUpdatedAt: null,
        _lastMs: 0,
        recentTitle: '',
      });
    }

    cachedProjects = [...byId.values()]
      .sort((a, b) => b._lastMs - a._lastMs || (a.name || a.id).localeCompare(b.name || b.id))
      .map(({ _lastMs: _omit, ...rest }) => rest);
    cachedProjectsUpdatedAt = new Date().toISOString();
    writeStatus();
    return { ok: true, projects: cachedProjects, defaultProjectId: effectiveDefaultProjectId };
  }

  async function handleCreateConversation(payload = {}) {
    const prompt = String(payload.prompt ?? '').trim();
    if (!prompt) throw createCodedError('Non-empty prompt is required', 'INVALID_ARGUMENT');

    const model = String(payload.model ?? '').trim();
    if (!model || !SAFE_MODEL_RE.test(model)) {
      throw createCodedError(
        'A valid model ID is required (no silent fallback). Select a model in Git Good Lab.',
        'INVALID_MODEL',
      );
    }

    if (!payload.allowUnlistedModel && !dispatchStore.isKnownModel(model)) {
      throw createCodedError(
        `Model '${model}' is not in cached models-cache.json. Click ↻ to refresh models.`,
        'MODEL_UNAVAILABLE',
      );
    }

    const title = String(payload.title || 'Git Good Lab — UI Feedback Swarm Fix')
      .replace(/[\r\n\0]+/g, ' ')
      .trim()
      .slice(0, 140);
    const projectId = String(payload.projectId || '').trim() || resolveEffectiveDefaultProjectId();

    const reqBody = {
      title,
      model,
      tags: ['gitgood-lab', 'iterate-feedback', 'swarm-harder'],
      prompt: [{ text: prompt }],
    };
    if (projectId) reqBody.projectId = projectId;

    const data = await callConversationService('CreateConversation', reqBody, { timeoutMs: 20_000 });
    const conv = data?.conversation || {};
    const conversationId = conv?.id || null;
    const resolvedModel = String(
      conv?.metadata?.model || conv?.state?.model || conv?.model || '',
    ).trim();

    if (resolvedModel && resolvedModel !== model) {
      await archiveConversation(conversationId);
      throw createCodedError(
        `Antigravity downgraded model '${model}' to '${resolvedModel}' — aborted loudly instead of falling back. Click ↻ to refresh models.`,
        'MODEL_UNAVAILABLE',
      );
    }

    return {
      ok: true,
      conversationId,
      resolvedModel: resolvedModel || null,
      via: 'sidecar',
    };
  }

  function clearActiveModelRefresh() {
    if (!activeModelRefresh) return;
    if (activeModelRefresh.timer) clearInterval(activeModelRefresh.timer);
    activeModelRefresh = null;
  }

  async function handleRefreshModels(payload = {}) {
    if (activeModelRefresh) {
      return {
        ok: true,
        alreadyRunning: true,
        conversationId: activeModelRefresh.conversationId,
        beforeUpdatedAt: activeModelRefresh.beforeUpdatedAt,
      };
    }

    const beforeUpdatedAt = dispatchStore.readModelsCache().updatedAt;
    const projectId = String(payload.projectId || '').trim() || resolveEffectiveDefaultProjectId();
    const reqBody = {
      title: 'Git Good Lab — Refresh Model Catalog',
      model: 'flash',
      tags: ['gitgood-lab', 'model-refresh'],
      prompt: [
        {
          text:
            'Use the gitgood-lab refresh-models skill (.agents/plugins/gitgood-lab/skills/refresh-models/SKILL.md if in git-good): ' +
            '1) Call swarm(action="models", all=true) to get the live display_names map of available models. ' +
            '2) Call the gitgood-lab MCP tool update_model_catalog({ models: display_names }). ' +
            '3) Reply with a 1-line count confirmation and stop immediately (do not read repo files or spawn workers).',
        },
      ],
    };
    if (projectId) reqBody.projectId = projectId;

    const data = await callConversationService('CreateConversation', reqBody, { timeoutMs: 20_000 });
    const conversationId = data?.conversation?.id || null;
    const deadline = Date.now() + modelRefreshTimeoutMs;

    const refreshState = { conversationId, beforeUpdatedAt, timer: null };
    activeModelRefresh = refreshState;

    const timer = setInterval(() => {
      if (stopped || activeModelRefresh !== refreshState) {
        clearInterval(timer);
        return;
      }
      let updated = false;
      try {
        updated = dispatchStore.readModelsCache().updatedAt !== beforeUpdatedAt;
      } catch { /* ignore */ }
      if (updated || Date.now() >= deadline) {
        clearActiveModelRefresh();
        if (conversationId) {
          void archiveConversation(conversationId);
        }
      }
    }, modelRefreshPollMs);
    timer.unref?.();
    refreshState.timer = timer;

    return {
      ok: true,
      alreadyRunning: false,
      conversationId,
      beforeUpdatedAt,
    };
  }

  async function dispatchAction(action, payload) {
    if (action === 'list_projects') return handleListProjects(payload);
    if (action === 'create_conversation') return handleCreateConversation(payload);
    if (action === 'refresh_models') return handleRefreshModels(payload);
    throw createCodedError(`Unsupported sidecar action: ${action}`, 'UNSUPPORTED_ACTION');
  }

  async function processRequestFile(fileName) {
    const reqPath = path.join(dispatchStore.requestsDir, fileName);
    const processingPath = `${reqPath}.processing`;
    if (claiming.has(fileName)) return;
    claiming.add(fileName);
    try {
      try {
        renameWithRetrySync(reqPath, processingPath);
      } catch (err) {
        if (err?.code === 'ENOENT') return;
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
      writeFileAtomic(
        path.join(dispatchStore.responsesDir, `${respId}.json`),
        JSON.stringify(respPayload),
      );
    } finally {
      claiming.delete(fileName);
    }
  }

  async function scanRequests() {
    if (stopped) return;
    let files = [];
    try {
      files = fs.readdirSync(dispatchStore.requestsDir);
    } catch {
      return;
    }
    for (const f of files) {
      if (stopped) return;
      if (!f.endsWith('.json')) continue;
      await processRequestFile(f);
    }
  }

  function start() {
    if (started && !stopped) return;
    started = true;
    stopped = false;
    startedAtIso = new Date().toISOString();
    ensureDirs();
    cleanupStaleResponses();
    dispatchStore.readModelsCache();
    const initialLocal = dispatchStore.readLocalProjects();
    if (initialLocal.projects.length > 0 && cachedProjects.length === 0) {
      cachedProjects = initialLocal.projects.map((lp) => ({
        id: lp.id,
        name: lp.name,
        conversationCount: 0,
        lastUpdatedAt: null,
        recentTitle: '',
      }));
    }
    writeStatus();
    logInfo(`Started (baseDir=${dispatchStore.baseDir}, lsConfigured=${lsConfigured}, hasCsrfToken=${hasCsrfToken})`);
    startWatcher();

    heartbeatTimer = setInterval(() => {
      if (stopped) return;
      rebindIfPointerChanged();
      writeStatus();
    }, heartbeatIntervalMs);
    if (!keepAlive) heartbeatTimer.unref?.();

    pollTimer = setInterval(() => {
      if (stopped) return;
      pointerCheckCounter += 1;
      if (pointerCheckCounter % 4 === 0) rebindIfPointerChanged();
      void scanRequests();
    }, pollIntervalMs);
    if (!keepAlive) pollTimer.unref?.();

    void scanRequests();
    if (lsConfigured && hasCsrfToken && keepAlive) {
      void handleListProjects().catch(() => {});
    }
  }

  function stop() {
    stopped = true;
    clearActiveModelRefresh();
    if (heartbeatTimer) {
      clearInterval(heartbeatTimer);
      heartbeatTimer = null;
    }
    if (pollTimer) {
      clearInterval(pollTimer);
      pollTimer = null;
    }
    stopWatcher();
  }

  return {
    start,
    stop,
    getBaseDir: () => dispatchStore.baseDir,
    getDispatchStore: () => dispatchStore,
    scanRequests,
  };
}

function isEntrypoint(importMetaUrl) {
  if (!process.argv[1]) return false;
  try {
    const entry = fs.realpathSync(path.resolve(process.argv[1]));
    const self = fs.realpathSync(fileURLToPath(importMetaUrl));
    return process.platform === 'win32' ? entry.toLowerCase() === self.toLowerCase() : entry === self;
  } catch {
    return false;
  }
}

if (isEntrypoint(importMetaUrlOrSelf())) {
  const dispatcher = createSidecarDispatcher({ keepAlive: true });
  dispatcher.start();
  const shutdown = () => {
    dispatcher.stop();
    process.exit(0);
  };
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);
}

function importMetaUrlOrSelf() {
  return import.meta.url;
}
