/**
 * Durable server-side draft queue store for Git Good Lab MCP App.
 *
 * Antigravity MCP App iframes run on isolated, ephemeral origins (browser storage
 * like localStorage/IndexedDB is discarded on reload or plugin update). This store
 * persists queued comments and their snapshots atomically on disk under `${PLUGIN_DATA}`
 * (falling back to `.design-review/drafts/` for standalone runs), completely isolated
 * from `.design-review/feedback.json` and `.design-review/session.json` so concurrent
 * Swarm fix runs never clash with ongoing feedback capture.
 */

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import {
  assertSafeId,
  computeRepoKey,
  createCodedError,
  DATA_URL_PNG_PREFIX,
  decodePngDataUrl,
  getPaths,
  resolveJailedSnapshotPath,
  resolvePluginDataDir,
  writeFileAtomic,
} from './paths.mjs';

export { resolvePluginDataDir } from './paths.mjs';

const DRAFT_SCHEMA = 'gitgood-draft-queue/v1';

const COMPUTED_STYLE_KEYS = [
  'display',
  'position',
  'width',
  'height',
  'padding',
  'gap',
  'fontSize',
  'color',
  'backgroundColor',
  'borderColor',
];

function sanitizePluginMeta(raw) {
  if (!raw || typeof raw !== 'object') return null;
  const rawStyles = raw.computedStyles && typeof raw.computedStyles === 'object' ? raw.computedStyles : {};
  const computedStyles = {};
  for (const key of COMPUTED_STYLE_KEYS) {
    computedStyles[key] = String(rawStyles[key] ?? '').trim().slice(0, 80);
  }
  const rawVp = raw.viewport && typeof raw.viewport === 'object' ? raw.viewport : {};
  const vpW = Number(rawVp.width);
  const vpH = Number(rawVp.height);
  return {
    selector: String(raw.selector ?? '').trim().slice(0, 240),
    domId: raw.domId != null && String(raw.domId).trim() ? String(raw.domId).trim().slice(0, 120) : null,
    domTag: String(raw.domTag ?? '').trim().slice(0, 40),
    classes: Array.isArray(raw.classes)
      ? raw.classes.map((c) => String(c ?? '').trim().slice(0, 60)).filter(Boolean).slice(0, 8)
      : [],
    panel: String(raw.panel ?? '').trim().slice(0, 80),
    htmlSnippet: String(raw.htmlSnippet ?? '').trim().slice(0, 400),
    computedStyles,
    viewport: {
      width: Number.isFinite(vpW) ? vpW : 0,
      height: Number.isFinite(vpH) ? vpH : 0,
      layoutMode: rawVp.layoutMode === 'compact' ? 'compact' : 'wide',
      compactTab: rawVp.compactTab != null && String(rawVp.compactTab).trim() ? String(rawVp.compactTab).trim().slice(0, 40) : null,
      viewMode: rawVp.viewMode != null && String(rawVp.viewMode).trim() ? String(rawVp.viewMode).trim().slice(0, 40) : null,
      tmStripOpen: Boolean(rawVp.tmStripOpen),
    },
  };
}

export function resolveDraftStorageLocation({ repoRoot, pluginDataDir, draftDir } = {}) {
  const paths = getPaths(repoRoot);
  if (typeof draftDir === 'string' && draftDir.trim()) {
    const dir = path.resolve(draftDir.trim());
    return { draftDir: dir, storageKind: 'custom' };
  }
  const resolvedPluginData = resolvePluginDataDir({ pluginDataDir });
  if (resolvedPluginData) {
    const repoKey = computeRepoKey(paths.repoRoot);
    return {
      draftDir: path.join(resolvedPluginData, 'drafts', repoKey),
      storageKind: 'plugin-data',
    };
  }
  return {
    draftDir: path.join(paths.reviewDir, 'drafts'),
    storageKind: 'repo-review-dir',
  };
}

function toCompactDraftSnapshot(snap) {
  const { nodes: _omit, ...rest } = snap || {};
  return {
    id: rest.id,
    capturedAt: rest.capturedAt || new Date().toISOString(),
    deviceSerial: rest.deviceSerial || '',
    deviceModel: rest.deviceModel || rest.deviceSerial || '',
    captureMethod: rest.captureMethod || '',
    activeRoute: rest.activeRoute || 'UnknownScreen',
    activePackage: rest.activePackage || '',
    screenSize: rest.screenSize || { width: 0, height: 0 },
    density: Number.isFinite(Number(rest.density)) && Number(rest.density) > 0 ? Number(rest.density) : 2.75,
    layoutWarning: rest.layoutWarning ?? null,
    debugState: rest.debugState ?? null,
    stateContext: rest.stateContext ?? null,
    nodeCount: Array.isArray(snap?.nodes) ? snap.nodes.length : Number(rest.nodeCount || 0),
  };
}

function normalizeDraftQueue(raw) {
  const comments = Array.isArray(raw?.comments)
    ? raw.comments
        .filter((c) => c && typeof c === 'object')
        .map((c) => ({
          ...c,
          targetScope: c.targetScope === 'plugin' ? 'plugin' : 'app',
          snapshotId: c.snapshotId ?? null,
          noteGroupId: c.noteGroupId ? String(c.noteGroupId).trim().slice(0, 64) : null,
          noteGroupTitle: c.noteGroupTitle ? String(c.noteGroupTitle).trim().slice(0, 140) : null,
          noteKind: c.noteKind ? String(c.noteKind).trim().slice(0, 48) : null,
        }))
    : [];
  return {
    schema: DRAFT_SCHEMA,
    updatedAt: typeof raw?.updatedAt === 'string' ? raw.updatedAt : null,
    snapshots: Array.isArray(raw?.snapshots) ? raw.snapshots : [],
    comments,
  };
}

export function createDraftStore({ repoRoot, pluginDataDir, draftDir } = {}) {
  const { draftDir: rootDir, storageKind } = resolveDraftStorageLocation({ repoRoot, pluginDataDir, draftDir });
  const snapshotsDir = path.join(rootDir, 'snapshots');
  const queueFile = path.join(rootDir, 'draft-queue.json');

  const ensureDirs = () => fs.mkdirSync(snapshotsDir, { recursive: true });

  function readQueue() {
    if (!fs.existsSync(queueFile)) return normalizeDraftQueue({});
    try {
      return normalizeDraftQueue(JSON.parse(fs.readFileSync(queueFile, 'utf8')));
    } catch {
      return normalizeDraftQueue({});
    }
  }

  function writeQueue(queue) {
    ensureDirs();
    const payload = {
      schema: DRAFT_SCHEMA,
      updatedAt: new Date().toISOString(),
      snapshots: Array.isArray(queue.snapshots) ? queue.snapshots : [],
      comments: Array.isArray(queue.comments) ? queue.comments : [],
    };
    writeFileAtomic(queueFile, JSON.stringify(payload, null, 2));
    return payload;
  }

  function removeSnapshotFiles(snapshotId) {
    for (const suffix of ['.png', '.nodes.json']) {
      try {
        const target = resolveJailedSnapshotPath(snapshotsDir, `${snapshotId}${suffix}`);
        if (fs.existsSync(target)) fs.unlinkSync(target);
      } catch { /* ignore */ }
    }
  }

  function getDraftState() {
    const queue = readQueue();
    return {
      schema: DRAFT_SCHEMA,
      updatedAt: queue.updatedAt,
      storageDir: rootDir,
      storageKind,
      snapshots: queue.snapshots,
      comments: queue.comments,
    };
  }

  function getDraftSnapshotAssets({ snapshotId, includeNodes = true } = {}) {
    assertSafeId(snapshotId, 'snapshotId');
    const pngPath = resolveJailedSnapshotPath(snapshotsDir, `${snapshotId}.png`);
    const nodesPath = resolveJailedSnapshotPath(snapshotsDir, `${snapshotId}.nodes.json`);
    let dataUrl = null;
    if (fs.existsSync(pngPath)) {
      const buf = fs.readFileSync(pngPath);
      dataUrl = `${DATA_URL_PNG_PREFIX}${buf.toString('base64')}`;
    }
    let nodes = [];
    if (includeNodes && fs.existsSync(nodesPath)) {
      try {
        const parsed = JSON.parse(fs.readFileSync(nodesPath, 'utf8'));
        if (Array.isArray(parsed)) nodes = parsed;
      } catch { /* ignore */ }
    }
    return {
      snapshotId,
      hasImage: Boolean(dataUrl),
      dataUrl,
      ...(includeNodes ? { nodes } : {}),
    };
  }

  function saveDraftComment({ comment, snapshot = null, imageDataUrl = null } = {}) {
    if (!comment || typeof comment !== 'object') {
      throw createCodedError('comment object is required', 'INVALID_ARGUMENT');
    }
    const targetScope = comment.targetScope === 'plugin' ? 'plugin' : 'app';
    const rawSnapId = comment.snapshotId || snapshot?.id || null;
    const snapshotId = rawSnapId ? assertSafeId(rawSnapId, 'snapshotId') : null;
    const noteGroupId = comment.noteGroupId ? assertSafeId(String(comment.noteGroupId).trim(), 'noteGroupId') : null;
    const noteGroupTitle = comment.noteGroupTitle ? String(comment.noteGroupTitle).trim().slice(0, 140) : null;
    const noteKind = comment.noteKind ? String(comment.noteKind).trim().slice(0, 48) : null;
    const designId = typeof comment.designId === 'string' ? comment.designId.trim() : '';
    const text = String(comment.text ?? '').trim();
    if (!designId || !text) {
      throw createCodedError('designId and non-empty text are required', 'INVALID_ARGUMENT');
    }

    const uid =
      typeof comment.uid === 'string' && comment.uid.trim()
        ? comment.uid.trim()
        : `c_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;

    const queue = readQueue();
    ensureDirs();

    let savedSnapshot = snapshotId ? queue.snapshots.find((s) => s.id === snapshotId) || null : null;
    if (snapshotId && snapshot && typeof snapshot === 'object') {
      const compact = toCompactDraftSnapshot({ ...snapshot, id: snapshotId });
      if (Array.isArray(snapshot.nodes) && snapshot.nodes.length > 0) {
        writeFileAtomic(
          resolveJailedSnapshotPath(snapshotsDir, `${snapshotId}.nodes.json`),
          JSON.stringify(snapshot.nodes),
        );
      }
      queue.snapshots = [compact, ...queue.snapshots.filter((s) => s.id !== snapshotId)];
      savedSnapshot = compact;
    }

    if (snapshotId && typeof imageDataUrl === 'string' && imageDataUrl) {
      const buf = decodePngDataUrl(imageDataUrl);
      fs.writeFileSync(resolveJailedSnapshotPath(snapshotsDir, `${snapshotId}.png`), buf);
    }

    const normalizedComment = {
      uid,
      targetScope,
      snapshotId,
      routeName: comment.routeName || savedSnapshot?.activeRoute || (targetScope === 'plugin' ? 'Plugin · Shell' : 'UnknownScreen'),
      designId,
      testTag: comment.testTag || null,
      ancestorTags: Array.isArray(comment.ancestorTags) ? comment.ancestorTags.map(String) : [],
      component: comment.component || (targetScope === 'plugin' ? 'HTMLElement' : 'View'),
      label: comment.label || designId,
      textSnippet: comment.textSnippet || '',
      bounds: comment.bounds || null,
      noteGroupId,
      noteGroupTitle,
      noteKind,
      ...(targetScope === 'plugin' ? { pluginMeta: sanitizePluginMeta(comment.pluginMeta) } : {}),
      text,
      createdAt: comment.createdAt || new Date().toISOString(),
      ...(comment.updatedAt ? { updatedAt: comment.updatedAt } : {}),
    };

    const existingIdx = queue.comments.findIndex((c) => c.uid === uid);
    if (existingIdx !== -1) {
      queue.comments[existingIdx] = {
        ...queue.comments[existingIdx],
        ...normalizedComment,
        updatedAt: new Date().toISOString(),
      };
    } else {
      queue.comments.push(normalizedComment);
    }

    const saved = writeQueue(queue);
    return {
      ok: true,
      comment: existingIdx !== -1 ? saved.comments[existingIdx] : normalizedComment,
      snapshot: savedSnapshot,
      commentCount: saved.comments.length,
      snapshotCount: saved.snapshots.length,
      storageDir: rootDir,
      storageKind,
    };
  }

  function updateDraftComment({ uid, text } = {}) {
    if (typeof uid !== 'string' || !uid.trim()) {
      throw createCodedError('Comment uid is required', 'INVALID_ARGUMENT');
    }
    const trimmed = String(text ?? '').trim();
    if (!trimmed) throw createCodedError('Comment text cannot be empty', 'INVALID_ARGUMENT');

    const queue = readQueue();
    const target = queue.comments.find((c) => c.uid === uid);
    if (!target) throw createCodedError(`Draft comment '${uid}' not found`, 'NOT_FOUND');
    target.text = trimmed;
    target.updatedAt = new Date().toISOString();
    const saved = writeQueue(queue);
    return {
      ok: true,
      comment: target,
      commentCount: saved.comments.length,
    };
  }

  function deleteDraftComment({ uid } = {}) {
    if (typeof uid !== 'string' || !uid.trim()) {
      throw createCodedError('Comment uid is required', 'INVALID_ARGUMENT');
    }
    const queue = readQueue();
    const target = queue.comments.find((c) => c.uid === uid);
    queue.comments = queue.comments.filter((c) => c.uid !== uid);

    let removedSnapshotId = null;
    if (target?.snapshotId && !queue.comments.some((c) => c.snapshotId === target.snapshotId)) {
      removedSnapshotId = target.snapshotId;
      queue.snapshots = queue.snapshots.filter((s) => s.id !== removedSnapshotId);
      removeSnapshotFiles(removedSnapshotId);
    }

    const saved = writeQueue(queue);
    return {
      ok: true,
      uid,
      removedSnapshotId,
      commentCount: saved.comments.length,
      snapshotCount: saved.snapshots.length,
    };
  }

  function deleteDraftSnapshot({ snapshotId } = {}) {
    assertSafeId(snapshotId, 'snapshotId');
    const queue = readQueue();
    queue.snapshots = queue.snapshots.filter((s) => s.id !== snapshotId);
    queue.comments = queue.comments.filter((c) => c.snapshotId !== snapshotId);
    removeSnapshotFiles(snapshotId);
    const saved = writeQueue(queue);
    return {
      ok: true,
      snapshotId,
      commentCount: saved.comments.length,
      snapshotCount: saved.snapshots.length,
    };
  }

  function removeDraftComments({ uids } = {}) {
    if (!Array.isArray(uids) || uids.length === 0) {
      throw createCodedError('Non-empty uids array is required', 'INVALID_ARGUMENT');
    }
    const targetSet = new Set(uids.map((u) => String(u ?? '').trim()).filter(Boolean));
    if (targetSet.size === 0) {
      throw createCodedError('At least one valid uid is required', 'INVALID_ARGUMENT');
    }
    const queue = readQueue();
    const touchedSnapIds = new Set();
    const remaining = [];
    let removedComments = 0;
    for (const c of queue.comments) {
      if (targetSet.has(c.uid)) {
        removedComments += 1;
        if (c.snapshotId) touchedSnapIds.add(c.snapshotId);
      } else {
        remaining.push(c);
      }
    }
    queue.comments = remaining;
    const remainingSnapIds = new Set(remaining.map((c) => c.snapshotId).filter(Boolean));
    const removedSnapshotIds = [];
    for (const snapId of touchedSnapIds) {
      if (!remainingSnapIds.has(snapId)) {
        removedSnapshotIds.push(snapId);
        removeSnapshotFiles(snapId);
      }
    }
    if (removedSnapshotIds.length > 0) {
      const removedSnapSet = new Set(removedSnapshotIds);
      queue.snapshots = queue.snapshots.filter((s) => !removedSnapSet.has(s.id));
    }
    const saved = writeQueue(queue);
    return {
      ok: true,
      removedComments,
      removedSnapshotIds,
      commentCount: saved.comments.length,
      snapshotCount: saved.snapshots.length,
    };
  }

  function clearDraftQueue() {
    const queue = readQueue();
    const removedComments = queue.comments.length;
    const removedSnapshots = queue.snapshots.length;
    for (const snap of queue.snapshots) {
      if (snap?.id) removeSnapshotFiles(snap.id);
    }
    writeQueue({ snapshots: [], comments: [] });
    return { ok: true, removedComments, removedSnapshots };
  }

  function readDraftSnapshotBuffer(snapshotId) {
    try {
      assertSafeId(snapshotId, 'snapshotId');
      const pngPath = resolveJailedSnapshotPath(snapshotsDir, `${snapshotId}.png`);
      return fs.existsSync(pngPath) ? fs.readFileSync(pngPath) : null;
    } catch {
      return null;
    }
  }

  return {
    draftDir: rootDir,
    snapshotsDir,
    queueFile,
    storageKind,
    getDraftState,
    getDraftSnapshotAssets,
    saveDraftComment,
    updateDraftComment,
    deleteDraftComment,
    removeDraftComments,
    deleteDraftSnapshot,
    clearDraftQueue,
    readDraftSnapshotBuffer,
  };
}
