/**
 * Persistent dispatch preferences, cached model catalog, and atomic file-queue IPC
 * client for the Git Good Lab Antigravity plugin sidecar.
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';
import {
  computeRepoKey,
  createCodedError,
  getPaths,
  resolvePluginDataDir,
  SAFE_MODEL_RE,
  writeFileAtomic,
} from './paths.mjs';

const MODELS_SCHEMA = 'gitgood-models-cache/v1';
const PREFS_SCHEMA = 'gitgood-dispatch-prefs/v1';
const POINTER_FILENAME = '.plugin-data-dir';

function normalizeFsPathForCompare(p) {
  const resolved = path.resolve(String(p || ''));
  return process.platform === 'win32' ? resolved.toLowerCase() : resolved;
}

function tryFileUriToPath(uri) {
  const raw = String(uri || '').trim();
  if (!raw) return '';
  if (!/^file:\/\//i.test(raw)) return path.resolve(raw);
  try {
    return path.resolve(fileURLToPath(raw));
  } catch {
    return '';
  }
}

export function resolveAntigravityProjectsDir(projectsDir) {
  if (projectsDir === null) return null;
  if (typeof projectsDir === 'string' && projectsDir.trim()) {
    return path.resolve(projectsDir.trim());
  }
  const envDir = String(process.env.GITGOOD_PROJECTS_DIR || '').trim();
  if (envDir === '__none__') return null;
  if (envDir) return path.resolve(envDir);
  return path.join(os.homedir(), '.gemini', 'config', 'projects');
}

export function readLocalAntigravityProjects({ projectsDir, repoRoot } = {}) {
  const dir = resolveAntigravityProjectsDir(projectsDir);
  if (!dir || !fs.existsSync(dir)) {
    return { projects: [], sidecarProjectIds: [], repoProjectId: '' };
  }
  const normalizedRepo = repoRoot ? normalizeFsPathForCompare(repoRoot) : '';
  const projects = [];
  const sidecarProjectIds = [];
  let repoProjectId = '';

  let entries = [];
  try {
    entries = fs.readdirSync(dir);
  } catch {
    return { projects: [], sidecarProjectIds: [], repoProjectId: '' };
  }

  for (const name of entries) {
    if (!name.endsWith('.json')) continue;
    const full = path.join(dir, name);
    let parsed = null;
    try {
      parsed = JSON.parse(fs.readFileSync(full, 'utf8'));
    } catch {
      continue;
    }
    if (!parsed || typeof parsed !== 'object') continue;
    const id = String(parsed.id || name.replace(/\.json$/i, '')).trim();
    if (!id) continue;

    if (parsed.sidecar) {
      sidecarProjectIds.push(id);
      continue;
    }

    const displayName = String(parsed.name || '').trim();
    const resources = Array.isArray(parsed?.projectResources?.resources)
      ? parsed.projectResources.resources
      : [];
    const folderPaths = [];
    for (const r of resources) {
      const uri =
        r?.gitFolder?.folderUri ||
        r?.localFolder?.folderUri ||
        r?.folder?.folderUri ||
        r?.folderUri ||
        '';
      const fsPath = tryFileUriToPath(uri);
      if (fsPath) folderPaths.push(fsPath);
    }

    const matchesRepo = Boolean(
      normalizedRepo &&
        folderPaths.some((fp) => normalizeFsPathForCompare(fp) === normalizedRepo),
    );
    if (matchesRepo && !repoProjectId) repoProjectId = id;

    projects.push({
      id,
      name: displayName || id,
      folderPaths,
      matchesRepo,
    });
  }

  return { projects, sidecarProjectIds, repoProjectId };
}

export const DEFAULT_MODEL_ID = 'gemini-4-hydrogen-high';
export const DEFAULT_MODELS_MAP = {
  'gemini-4-neon-high': 'Gemini Neon (High)',
  'gemini-4-neon-xhigh': 'Gemini Neon (XHigh)',
  'gemini-4-neon-medium': 'Gemini Neon (Medium)',
  'gemini-4-neon-low': 'Gemini Neon (Low)',
  'gemini-4-carbon-high': 'Gemini Carbon (High)',
  'gemini-4-carbon-medium': 'Gemini Carbon (Medium)',
  'gemini-4-carbon-low': 'Gemini Carbon (Low)',
  'gemini-4-hydrogen-high': 'Gemini Hydrogen (High)',
  'gemini-4-hydrogen-xhigh': 'Gemini Hydrogen (XHigh)',
  'gemini-4-hydrogen-medium': 'Gemini Hydrogen (Medium)',
  'gemini-4-hydrogen-low': 'Gemini Hydrogen (Low)',
  'gemini-helium-high': 'Gemini Helium (High)',
  'gemini-helium-xhigh': 'Gemini Helium (XHigh)',
  'gemini-helium-medium': 'Gemini Helium (Medium)',
  'gemini-helium-low': 'Gemini Helium (Low)',
  'gemini-pro-orchestrator-neon': 'Orchestrator (Neon)',
  'gemini-pro-orchestrator': 'Orchestrator (Carbon)',
  'claude-opus-5-5-high': 'Claude Opus 5.5 (High)',
  'claude-opus-5-5-medium': 'Claude Opus 5.5 (Medium)',
  'claude-opus-5-5-low': 'Claude Opus 5.5 (Low)',
  'claude-sonnet-5-5-high': 'Claude Sonnet 5.5 (High)',
  'claude-sonnet-5-5-medium': 'Claude Sonnet 5.5 (Medium)',
  'claude-sonnet-5-5-low': 'Claude Sonnet 5.5 (Low)',
};

export function readRepoPluginDataPointer(repoRoot) {
  const paths = getPaths(repoRoot);
  const pointerPath = path.join(paths.reviewDir, POINTER_FILENAME);
  if (!fs.existsSync(pointerPath)) return null;
  try {
    const raw = fs.readFileSync(pointerPath, 'utf8').trim();
    if (!raw || raw.includes('${PLUGIN_DATA}') || raw.includes('$PLUGIN_DATA')) return null;
    const resolved = path.resolve(raw);
    if (fs.existsSync(resolved) && fs.statSync(resolved).isDirectory()) {
      return resolved;
    }
  } catch { /* ignore */ }
  return null;
}

export function resolveDispatchBaseDir({
  repoRoot,
  pluginDataDir,
  dispatchDir,
  preferRepoPointer = false,
  writeRepoPointer = false,
  disableRepoPointer = false,
} = {}) {
  if (typeof dispatchDir === 'string' && dispatchDir.trim()) {
    return path.resolve(dispatchDir.trim());
  }
  const pointerDisabled = disableRepoPointer || process.env.GITGOOD_DISABLE_REPO_POINTER === '1';
  const paths = getPaths(repoRoot);
  if (preferRepoPointer && !pointerDisabled) {
    const pointerDir = readRepoPluginDataPointer(paths.repoRoot);
    if (pointerDir) return pointerDir;
  }
  const resolvedPluginData = resolvePluginDataDir({ pluginDataDir });
  if (resolvedPluginData) {
    if (writeRepoPointer && !pointerDisabled) {
      try {
        fs.mkdirSync(resolvedPluginData, { recursive: true });
        fs.mkdirSync(paths.reviewDir, { recursive: true });
        writeFileAtomic(path.join(paths.reviewDir, POINTER_FILENAME), resolvedPluginData);
      } catch { /* non-fatal */ }
    }
    return resolvedPluginData;
  }
  return paths.reviewDir;
}

function isPidAlive(pid) {
  if (!Number.isInteger(pid) || pid <= 0) return false;
  try {
    process.kill(pid, 0);
    return true;
  } catch (err) {
    return err?.code === 'EPERM';
  }
}

function sleepMs(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function normalizePrefs(raw) {
  const aliases = {};
  if (raw?.projectAliases && typeof raw.projectAliases === 'object' && !Array.isArray(raw.projectAliases)) {
    for (const [k, v] of Object.entries(raw.projectAliases)) {
      const id = String(k || '').trim();
      const label = String(v || '').trim();
      if (id && label) aliases[id] = label.slice(0, 120);
    }
  }
  const customProjects = [];
  const seenCustom = new Set();
  if (Array.isArray(raw?.customProjects)) {
    for (const item of raw.customProjects) {
      const id = String(item?.id || '').trim();
      if (!id || seenCustom.has(id)) continue;
      seenCustom.add(id);
      customProjects.push({
        id: id.slice(0, 128),
        label: String(item?.label || id).trim().slice(0, 120) || id.slice(0, 128),
      });
    }
  }
  const recentDispatches = Array.isArray(raw?.recentDispatches)
    ? raw.recentDispatches.filter((d) => d && typeof d === 'object').slice(0, 5)
    : [];

  return {
    schema: PREFS_SCHEMA,
    updatedAt: typeof raw?.updatedAt === 'string' ? raw.updatedAt : null,
    selectedProjectId: typeof raw?.selectedProjectId === 'string' ? raw.selectedProjectId.trim().slice(0, 128) : '',
    selectedModelId:
      typeof raw?.selectedModelId === 'string' && raw.selectedModelId.trim()
        ? raw.selectedModelId.trim().slice(0, 80)
        : DEFAULT_MODEL_ID,
    autoInstallAndSnap: raw?.autoInstallAndSnap !== undefined ? Boolean(raw.autoInstallAndSnap) : true,
    projectAliases: aliases,
    customProjects,
    recentDispatches,
  };
}

export function createDispatchStore({
  repoRoot,
  pluginDataDir,
  dispatchDir,
  draftDir,
  projectsDir,
  preferRepoPointer = false,
  writeRepoPointer = false,
  disableRepoPointer = false,
} = {}) {
  const paths = getPaths(repoRoot);
  const baseDir = resolveDispatchBaseDir({
    repoRoot: paths.repoRoot,
    pluginDataDir,
    dispatchDir,
    preferRepoPointer,
    writeRepoPointer,
    disableRepoPointer,
  });
  const repoKey = computeRepoKey(paths.repoRoot);
  const prefsDir = typeof draftDir === 'string' && draftDir.trim()
    ? path.resolve(draftDir.trim())
    : path.join(baseDir, 'drafts', repoKey);

  const modelsCacheFile = path.join(baseDir, 'models-cache.json');
  const prefsFile = path.join(prefsDir, 'dispatch-prefs.json');
  const ipcDir = path.join(baseDir, 'dispatch');
  const statusFile = path.join(ipcDir, 'status.json');
  const requestsDir = path.join(ipcDir, 'requests');
  const responsesDir = path.join(ipcDir, 'responses');

  const ensureIpcDirs = () => {
    fs.mkdirSync(requestsDir, { recursive: true });
    fs.mkdirSync(responsesDir, { recursive: true });
  };

  function validateModelsMap(models) {
    if (!models || typeof models !== 'object' || Array.isArray(models)) {
      throw createCodedError('models must be a non-empty object mapping modelId to displayName', 'INVALID_ARGUMENT');
    }
    const entries = Object.entries(models);
    if (entries.length === 0) {
      throw createCodedError('models map cannot be empty', 'INVALID_ARGUMENT');
    }
    const cleaned = {};
    for (const [rawId, rawLabel] of entries) {
      const id = String(rawId || '').trim();
      const label = String(rawLabel ?? '').trim().slice(0, 120);
      if (!SAFE_MODEL_RE.test(id) || !label) {
        throw createCodedError(`Invalid model entry '${rawId}': ID must match ${SAFE_MODEL_RE.source} and displayName must be non-empty`, 'INVALID_ARGUMENT');
      }
      cleaned[id] = label;
    }
    return cleaned;
  }

  function readModelsCache() {
    if (fs.existsSync(modelsCacheFile)) {
      try {
        const parsed = JSON.parse(fs.readFileSync(modelsCacheFile, 'utf8'));
        const models = validateModelsMap(parsed?.models);
        return {
          schema: MODELS_SCHEMA,
          updatedAt: typeof parsed?.updatedAt === 'string' ? parsed.updatedAt : new Date().toISOString(),
          source: typeof parsed?.source === 'string' ? parsed.source : 'cache',
          models,
        };
      } catch { /* fall through to re-seed */ }
    }
    const seeded = {
      schema: MODELS_SCHEMA,
      updatedAt: new Date().toISOString(),
      source: 'seed',
      models: { ...DEFAULT_MODELS_MAP },
    };
    fs.mkdirSync(baseDir, { recursive: true });
    writeFileAtomic(modelsCacheFile, JSON.stringify(seeded, null, 2));
    return seeded;
  }

  function saveModelsCache({ models, source = 'agent-refresh' } = {}) {
    const cleaned = validateModelsMap(models);
    let prevMs = 0;
    if (fs.existsSync(modelsCacheFile)) {
      try {
        const prev = JSON.parse(fs.readFileSync(modelsCacheFile, 'utf8'));
        const parsedPrev = Date.parse(prev?.updatedAt);
        if (Number.isFinite(parsedPrev)) prevMs = parsedPrev;
      } catch { /* ignore */ }
    }
    const nextMs = Math.max(Date.now(), prevMs + 1);
    const updatedAt = new Date(nextMs).toISOString();
    const payload = {
      schema: MODELS_SCHEMA,
      updatedAt,
      source: String(source || 'agent-refresh'),
      models: cleaned,
    };
    fs.mkdirSync(baseDir, { recursive: true });
    writeFileAtomic(modelsCacheFile, JSON.stringify(payload, null, 2));
    return {
      ok: true,
      count: Object.keys(cleaned).length,
      updatedAt,
      source: payload.source,
      cachePath: modelsCacheFile,
      models: cleaned,
    };
  }

  function isKnownModel(modelId) {
    if (typeof modelId !== 'string' || !modelId.trim()) return false;
    const { models } = readModelsCache();
    return Object.prototype.hasOwnProperty.call(models, modelId.trim());
  }

  function readPrefs() {
    if (!fs.existsSync(prefsFile)) return normalizePrefs({});
    try {
      return normalizePrefs(JSON.parse(fs.readFileSync(prefsFile, 'utf8')));
    } catch {
      return normalizePrefs({});
    }
  }

  function savePrefs(patch = {}) {
    const current = readPrefs();
    const next = normalizePrefs(current);

    if (typeof patch.selectedProjectId === 'string') {
      next.selectedProjectId = patch.selectedProjectId.trim().slice(0, 128);
    }
    if (typeof patch.selectedModelId === 'string' && patch.selectedModelId.trim()) {
      next.selectedModelId = patch.selectedModelId.trim().slice(0, 80);
    }
    if (patch.autoInstallAndSnap !== undefined) {
      next.autoInstallAndSnap = Boolean(patch.autoInstallAndSnap);
    }
    if (patch.projectAlias && typeof patch.projectAlias === 'object') {
      const id = String(patch.projectAlias.id || '').trim().slice(0, 128);
      const label = String(patch.projectAlias.label ?? '').trim().slice(0, 120);
      if (id) {
        if (label) next.projectAliases[id] = label;
        else delete next.projectAliases[id];
      }
    }
    if (patch.customProject && typeof patch.customProject === 'object') {
      const id = String(patch.customProject.id || '').trim().slice(0, 128);
      const label = String(patch.customProject.label ?? '').trim().slice(0, 120);
      if (id) {
        const entry = { id, label: label || id };
        next.customProjects = [entry, ...next.customProjects.filter((p) => p.id !== id)];
        if (label) next.projectAliases[id] = label;
      }
    }
    if (typeof patch.removeCustomProjectId === 'string' && patch.removeCustomProjectId.trim()) {
      const targetId = patch.removeCustomProjectId.trim();
      next.customProjects = next.customProjects.filter((p) => p.id !== targetId);
    }
    if (patch.recordDispatch && typeof patch.recordDispatch === 'object') {
      const entry = {
        conversationId: patch.recordDispatch.conversationId || null,
        title: String(patch.recordDispatch.title || '').slice(0, 140),
        modelId: String(patch.recordDispatch.modelId || ''),
        projectId: String(patch.recordDispatch.projectId || ''),
        batchId: String(patch.recordDispatch.batchId || ''),
        commentCount: Number(patch.recordDispatch.commentCount || 0),
        dispatchedAt: patch.recordDispatch.dispatchedAt || new Date().toISOString(),
      };
      next.recentDispatches = [entry, ...next.recentDispatches].slice(0, 5);
    }

    next.updatedAt = new Date().toISOString();
    fs.mkdirSync(prefsDir, { recursive: true });
    writeFileAtomic(prefsFile, JSON.stringify(next, null, 2));
    return next;
  }

  function readSidecarStatus() {
    if (!fs.existsSync(statusFile)) return null;
    try {
      const parsed = JSON.parse(fs.readFileSync(statusFile, 'utf8'));
      return parsed && typeof parsed === 'object' ? parsed : null;
    } catch {
      return null;
    }
  }

  function isSidecarAlive({ maxAgeMs = 90_000 } = {}) {
    const status = readSidecarStatus();
    if (!status) return false;
    if (status.lsConfigured !== true || status.hasCsrfToken !== true) return false;
    if (!isPidAlive(status.pid)) return false;
    const hb = Date.parse(status.heartbeatAt);
    if (!Number.isFinite(hb)) return false;
    return (Date.now() - hb) <= maxAgeMs;
  }

  async function sendSidecarRequest(action, payload = {}, { timeoutMs = 15_000, pollMs = 50 } = {}) {
    if (typeof action !== 'string' || !action.trim()) {
      throw createCodedError('Sidecar action is required', 'INVALID_ARGUMENT');
    }
    ensureIpcDirs();
    const reqId = `req_${Date.now()}_${crypto.randomBytes(4).toString('hex')}`;
    const reqFile = path.join(requestsDir, `${reqId}.json`);
    const respFile = path.join(responsesDir, `${reqId}.json`);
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
        try { fs.unlinkSync(respFile); } catch { /* ignore */ }
        if (!resp?.ok) {
          throw createCodedError(resp?.error || `Sidecar action '${action}' failed`, resp?.code || 'SIDECAR_ERROR');
        }
        return resp;
      }
      await sleepMs(pollMs);
    }

    try { if (fs.existsSync(reqFile)) fs.unlinkSync(reqFile); } catch { /* ignore */ }
    throw createCodedError(`Sidecar request '${action}' timed out after ${timeoutMs}ms`, 'SIDECAR_TIMEOUT');
  }

  function readLocalProjects() {
    return readLocalAntigravityProjects({ projectsDir, repoRoot: paths.repoRoot });
  }

  async function getDispatchCatalog({ refreshProjects = false } = {}) {
    const modelsCache = readModelsCache();
    const prefs = readPrefs();
    const sidecarAlive = isSidecarAlive();

    if (refreshProjects && sidecarAlive) {
      await sendSidecarRequest('list_projects', {}, { timeoutMs: 2_500 }).catch(() => null);
    }

    const status = readSidecarStatus();
    const local = readLocalProjects();
    const sidecarIdSet = new Set(local.sidecarProjectIds);
    const statusDefaultId = String(status?.defaultProjectId || '').trim();
    const defaultProjectId =
      local.repoProjectId ||
      (statusDefaultId && !sidecarIdSet.has(statusDefaultId) ? statusDefaultId : '');

    const byId = new Map();

    for (const lp of local.projects) {
      byId.set(lp.id, {
        id: lp.id,
        name: lp.name,
        label: prefs.projectAliases[lp.id] || lp.name || lp.id,
        recentTitle: '',
        conversationCount: 0,
        lastUpdatedAt: null,
        source: lp.matchesRepo ? 'repo-match' : 'local-project',
        isDefault: lp.id === defaultProjectId,
      });
    }

    if (Array.isArray(status?.projects)) {
      for (const p of status.projects) {
        const id = String(p?.id || '').trim();
        if (!id || sidecarIdSet.has(id)) continue;
        const recentTitle = String(p?.recentTitle || '').trim();
        const remoteName = String(p?.name || '').trim();
        const existing = byId.get(id);
        if (existing) {
          existing.conversationCount = Number(p?.conversationCount || existing.conversationCount || 0);
          existing.lastUpdatedAt = p?.lastUpdatedAt || existing.lastUpdatedAt;
          if (recentTitle) existing.recentTitle = recentTitle;
          if (!existing.name && remoteName) {
            existing.name = remoteName;
            existing.label = prefs.projectAliases[id] || remoteName;
          }
        } else {
          byId.set(id, {
            id,
            name: remoteName,
            label: prefs.projectAliases[id] || remoteName || recentTitle || id,
            recentTitle,
            conversationCount: Number(p?.conversationCount || 0),
            lastUpdatedAt: p?.lastUpdatedAt || null,
            source: id === defaultProjectId ? 'env-default' : 'discovered',
            isDefault: id === defaultProjectId,
          });
        }
      }
    }

    if (defaultProjectId && !byId.has(defaultProjectId)) {
      byId.set(defaultProjectId, {
        id: defaultProjectId,
        name: '',
        label: prefs.projectAliases[defaultProjectId] || defaultProjectId,
        recentTitle: '',
        conversationCount: 0,
        lastUpdatedAt: null,
        source: 'env-default',
        isDefault: true,
      });
    }

    const customSet = new Set();
    for (const cp of prefs.customProjects) {
      customSet.add(cp.id);
      const existing = byId.get(cp.id);
      if (existing) {
        if (prefs.projectAliases[cp.id]) existing.label = prefs.projectAliases[cp.id];
      } else {
        byId.set(cp.id, {
          id: cp.id,
          name: cp.label || '',
          label: prefs.projectAliases[cp.id] || cp.label || cp.id,
          recentTitle: '',
          conversationCount: 0,
          lastUpdatedAt: null,
          source: 'custom',
          isDefault: cp.id === defaultProjectId,
        });
      }
    }

    const projects = [...byId.values()].sort((a, b) => {
      if (a.isDefault !== b.isDefault) return a.isDefault ? -1 : 1;
      const ta = a.lastUpdatedAt ? Date.parse(a.lastUpdatedAt) : 0;
      const tb = b.lastUpdatedAt ? Date.parse(b.lastUpdatedAt) : 0;
      if (ta !== tb) return tb - ta;
      return a.label.localeCompare(b.label);
    });

    const selectedProjectMissing = Boolean(
      prefs.selectedProjectId &&
      !byId.has(prefs.selectedProjectId) &&
      !customSet.has(prefs.selectedProjectId),
    );
    const selectedModelAvailable = Object.prototype.hasOwnProperty.call(
      modelsCache.models,
      prefs.selectedModelId,
    );

    return {
      sidecar: {
        alive: sidecarAlive,
        lsConfigured: Boolean(status?.lsConfigured),
        hasCsrfToken: Boolean(status?.hasCsrfToken),
        defaultProjectId,
        heartbeatAt: status?.heartbeatAt || null,
        projectsUpdatedAt: status?.projectsUpdatedAt || null,
      },
      projects,
      models: modelsCache.models,
      modelsUpdatedAt: modelsCache.updatedAt,
      modelsSource: modelsCache.source,
      prefs,
      selectedProjectMissing,
      selectedModelAvailable,
    };
  }

  return {
    baseDir,
    prefsDir,
    ipcDir,
    statusFile,
    requestsDir,
    responsesDir,
    modelsCacheFile,
    prefsFile,
    readLocalProjects,
    readModelsCache,
    saveModelsCache,
    isKnownModel,
    readPrefs,
    savePrefs,
    readSidecarStatus,
    isSidecarAlive,
    sendSidecarRequest,
    getDispatchCatalog,
  };
}
