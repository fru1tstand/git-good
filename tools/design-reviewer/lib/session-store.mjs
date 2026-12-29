/**
 * Disk-backed `.design-review/` session store shared by HTTP and MCP servers.
 */

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { buildFeedbackJson, buildFeedbackMarkdown } from '../layout-parser.mjs';
import { createSourceResolver } from '../source-resolver.mjs';
import {
  assertSafeId,
  createCodedError,
  DATA_URL_PNG_PREFIX,
  decodePngDataUrl,
  getPaths,
  readPngDimensionsFromBuffer,
  resolveJailedSnapshotPath,
  writeFileAtomic,
} from './paths.mjs';

export { readPngDimensionsFromBuffer };

const EMPTY_SESSION = () => ({ snapshots: [], comments: [], lastTimeMachine: null, debugOverlayEnabled: true });

function normalizeSession(raw) {
  return {
    snapshots: Array.isArray(raw?.snapshots) ? raw.snapshots : [],
    comments: Array.isArray(raw?.comments) ? raw.comments : [],
    lastTimeMachine: raw?.lastTimeMachine && typeof raw.lastTimeMachine === 'object' ? raw.lastTimeMachine : null,
    debugOverlayEnabled: typeof raw?.debugOverlayEnabled === 'boolean' ? raw.debugOverlayEnabled : true,
  };
}

function toCompactSnapshotMeta(snap) {
  return {
    id: snap.id, capturedAt: snap.capturedAt || '',
    activeRoute: snap.activeRoute || 'UnknownScreen', activePackage: snap.activePackage || '',
    deviceModel: snap.deviceModel || snap.deviceSerial || '', deviceSerial: snap.deviceSerial || '',
    screenSize: snap.screenSize || { width: 0, height: 0 }, density: snap.density ?? 2.75,
    captureMethod: snap.captureMethod || '', imageRelPath: snap.imageRelPath || '',
    annotatedImageRelPath: snap.annotatedImageRelPath || '', layoutWarning: snap.layoutWarning ?? null,
    nodeCount: Array.isArray(snap.nodes) ? snap.nodes.length : 0, stateContext: snap.stateContext ?? null,
  };
}

function applyCommentPatch(target, { text, resolved, resolutionNote }) {
  if (text !== undefined) {
    const trimmed = String(text).trim();
    if (!trimmed) throw createCodedError('Comment text cannot be empty', 'INVALID_ARGUMENT');
    target.text = trimmed;
    target.updatedAt = new Date().toISOString();
  }
  if (resolved !== undefined) {
    target.resolved = Boolean(resolved);
    if (target.resolved) target.resolvedAt = new Date().toISOString();
    else delete target.resolvedAt;
  }
  if (resolutionNote !== undefined) {
    const note = String(resolutionNote).trim();
    if (note) target.resolutionNote = note;
    else if (target.resolved === false || resolutionNote === '') delete target.resolutionNote;
  }
}

export function createSessionStore({ repoRoot, reviewDir } = {}) {
  const basePaths = getPaths(repoRoot);
  const absReview = reviewDir ? path.resolve(reviewDir) : null;
  const paths = absReview
    ? {
        ...basePaths, reviewDir: absReview,
        snapshotsDir: path.join(absReview, 'snapshots'),
        sessionFile: path.join(absReview, 'session.json'),
        feedbackMdFile: path.join(absReview, 'feedback.md'),
        feedbackJsonFile: path.join(absReview, 'feedback.json'),
      }
    : basePaths;

  const sourceResolver = createSourceResolver({ repoRoot: paths.repoRoot });
  const resolveOpts = { resolveTarget: sourceResolver.resolveTarget };
  const pendingSnapshots = new Map();
  const MAX_PENDING_SNAPSHOTS = 6;
  const ensureDirs = () => fs.mkdirSync(paths.snapshotsDir, { recursive: true });

  function safeResolveTarget(target) {
    try { return sourceResolver.resolveTarget(target) || {}; }
    catch { return {}; }
  }

  function enrichComments(session) {
    const snapsById = new Map((session.snapshots || []).map((s) => [s.id, s]));
    return (session.comments || []).map((c) => {
      const snap = snapsById.get(c.snapshotId);
      const meta = safeResolveTarget({
        routeName: c.routeName || snap?.activeRoute || 'UnknownScreen',
        testTag: c.testTag || null, ancestorTags: c.ancestorTags || [], designId: c.designId || '',
      });
      return {
        ...c,
        sourceLocation: meta.sourceLocation || c.sourceLocation || null,
        sourceMatchKind: meta.sourceMatchKind || c.sourceMatchKind || null,
        module: meta.module || c.module || null,
      };
    });
  }

  function readSession() {
    if (!fs.existsSync(paths.sessionFile)) return EMPTY_SESSION();
    try { return normalizeSession(JSON.parse(fs.readFileSync(paths.sessionFile, 'utf8'))); }
    catch { return EMPTY_SESSION(); }
  }

  function writeSession(session) {
    ensureDirs();
    const normalized = normalizeSession(session);
    writeFileAtomic(paths.sessionFile, JSON.stringify(normalized, null, 2));
    return normalized;
  }

  function syncFeedbackFiles(session) {
    const target = session || readSession();
    ensureDirs();
    const feedbackMarkdown = buildFeedbackMarkdown(target, resolveOpts);
    const feedbackJson = buildFeedbackJson(target, resolveOpts);
    writeFileAtomic(paths.feedbackMdFile, feedbackMarkdown);
    writeFileAtomic(paths.feedbackJsonFile, JSON.stringify(feedbackJson, null, 2));
    return { feedbackMarkdown, feedbackJson };
  }

  const persistAndSync = (session) => syncFeedbackFiles(writeSession(session));

  function getSessionSummary() {
    const session = readSession();
    return {
      snapshots: session.snapshots, comments: enrichComments(session),
      feedbackMarkdown: buildFeedbackMarkdown(session, resolveOpts),
      feedbackJson: buildFeedbackJson(session, resolveOpts),
      lastTimeMachine: session.lastTimeMachine,
      debugOverlayEnabled: session.debugOverlayEnabled,
    };
  }

  function getSnapshotInfo({ snapshotId } = {}) {
    if (snapshotId !== undefined && snapshotId !== null && snapshotId !== '') assertSafeId(snapshotId, 'snapshotId');
    const session = readSession();
    const matches = snapshotId ? session.snapshots.filter((s) => s.id === snapshotId) : session.snapshots;
    return { snapshots: matches.map(toCompactSnapshotMeta) };
  }

  function getSnapshotImage({ snapshotId, variant = 'raw' } = {}) {
    assertSafeId(snapshotId, 'snapshotId');
    if (variant !== 'raw' && variant !== 'annotated') {
      throw createCodedError(`Invalid image variant '${variant}': expected 'raw' or 'annotated'`, 'INVALID_ARGUMENT');
    }
    if (variant === 'raw' && pendingSnapshots.has(snapshotId)) {
      const pending = pendingSnapshots.get(snapshotId);
      const dims = readPngDimensionsFromBuffer(pending.pngBuffer);
      return {
        snapshotId, variant, mimeType: 'image/png',
        dataUrl: `${DATA_URL_PNG_PREFIX}${pending.pngBuffer.toString('base64')}`,
        width: dims.width || pending.snapshot.screenSize?.width || 0,
        height: dims.height || pending.snapshot.screenSize?.height || 0,
        byteLength: pending.pngBuffer.length, relPath: null, ephemeral: true,
      };
    }
    const snap = readSession().snapshots.find((s) => s.id === snapshotId);
    if (!snap) throw createCodedError(`Snapshot '${snapshotId}' not found`, 'NOT_FOUND');
    const fileName = variant === 'annotated' ? `${snapshotId}.annotated.png` : `${snapshotId}.png`;
    const imgPath = resolveJailedSnapshotPath(paths.snapshotsDir, fileName);
    if (!fs.existsSync(imgPath)) throw createCodedError(`Snapshot image file not found: ${fileName}`, 'NOT_FOUND');
    const buf = fs.readFileSync(imgPath);
    const dims = readPngDimensionsFromBuffer(buf);
    return {
      snapshotId, variant, mimeType: 'image/png',
      dataUrl: `${DATA_URL_PNG_PREFIX}${buf.toString('base64')}`,
      width: dims.width || snap.screenSize?.width || 0,
      height: dims.height || snap.screenSize?.height || 0,
      byteLength: buf.length, relPath: `.design-review/snapshots/${fileName}`,
    };
  }

  function buildSnapshotRecord({ id, pngBuffer, parsedLayout, device, screenSize, density, captureMethod, layoutWarning = null, stateContext, sessionLastTimeMachine }) {
    if (!Buffer.isBuffer(pngBuffer) || pngBuffer.length === 0) {
      throw createCodedError('pngBuffer must be a non-empty Buffer', 'INVALID_ARGUMENT');
    }
    const snapId = id ? assertSafeId(id, 'snapshotId') : `snap_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
    const pngDims = readPngDimensionsFromBuffer(pngBuffer);
    const resolvedSize =
      screenSize?.width > 0 && screenSize?.height > 0 ? screenSize
        : pngDims.width > 0 && pngDims.height > 0 ? pngDims
          : parsedLayout?.screenSize || { width: 0, height: 0 };

    return {
      id: snapId, capturedAt: new Date().toISOString(),
      deviceSerial: device?.serial || '', deviceModel: device?.model || device?.serial || '',
      captureMethod: captureMethod || '', activeRoute: parsedLayout?.activeRoute || 'UnknownScreen',
      routeFallback: Boolean(parsedLayout?.routeFallback),
      activePackage: parsedLayout?.activePackage || '', screenSize: resolvedSize,
      density: Number.isFinite(density) && density > 0 ? density : device?.density || 2.75,
      imageRelPath: `.design-review/snapshots/${snapId}.png`, annotatedImageRelPath: null, layoutWarning,
      debugState: parsedLayout?.debugState ?? null,
      stateContext: stateContext !== undefined ? stateContext : sessionLastTimeMachine ?? null,
      nodes: Array.isArray(parsedLayout?.nodes) ? parsedLayout.nodes : [],
    };
  }

  function writeSnapshotFiles(snapId, pngBuffer, layoutRawJson) {
    ensureDirs();
    fs.writeFileSync(resolveJailedSnapshotPath(paths.snapshotsDir, `${snapId}.png`), pngBuffer);
    if (layoutRawJson !== undefined && layoutRawJson !== null) {
      const text = typeof layoutRawJson === 'string' ? layoutRawJson : JSON.stringify(layoutRawJson, null, 2);
      fs.writeFileSync(resolveJailedSnapshotPath(paths.snapshotsDir, `${snapId}.layout.json`), text, 'utf8');
    }
  }

  function stageSnapshot({ id, pngBuffer, layoutRawJson, parsedLayout, device, screenSize, density, captureMethod, layoutWarning = null, stateContext }) {
    const session = readSession();
    const snapshot = buildSnapshotRecord({
      id, pngBuffer, parsedLayout, device, screenSize, density, captureMethod, layoutWarning,
      stateContext, sessionLastTimeMachine: session.lastTimeMachine,
    });
    if (pendingSnapshots.has(snapshot.id)) pendingSnapshots.delete(snapshot.id);
    pendingSnapshots.set(snapshot.id, { snapshot, pngBuffer: Buffer.from(pngBuffer), layoutRawJson });
    while (pendingSnapshots.size > MAX_PENDING_SNAPSHOTS) {
      pendingSnapshots.delete(pendingSnapshots.keys().next().value);
    }
    return { snapshot, imageDataUrl: `${DATA_URL_PNG_PREFIX}${pngBuffer.toString('base64')}`, ephemeral: true };
  }

  function discardPendingSnapshot({ snapshotId } = {}) {
    assertSafeId(snapshotId, 'snapshotId');
    const discarded = pendingSnapshots.delete(snapshotId);
    return { ok: true, snapshotId, discarded };
  }

  function addSnapshot({ id, pngBuffer, layoutRawJson, parsedLayout, device, screenSize, density, captureMethod, layoutWarning = null, stateContext }) {
    const session = readSession();
    const snapshot = buildSnapshotRecord({
      id, pngBuffer, parsedLayout, device, screenSize, density, captureMethod, layoutWarning,
      stateContext, sessionLastTimeMachine: session.lastTimeMachine,
    });
    writeSnapshotFiles(snapshot.id, pngBuffer, layoutRawJson);
    pendingSnapshots.delete(snapshot.id);
    session.snapshots.unshift(snapshot);
    const { feedbackMarkdown } = persistAndSync(session);
    return { snapshot, imageDataUrl: `${DATA_URL_PNG_PREFIX}${pngBuffer.toString('base64')}`, feedbackMarkdown };
  }

  function deleteSnapshot({ snapshotId }) {
    assertSafeId(snapshotId, 'snapshotId');
    pendingSnapshots.delete(snapshotId);
    const session = readSession();
    session.snapshots = session.snapshots.filter((s) => s.id !== snapshotId);
    session.comments = session.comments.filter((c) => c.snapshotId !== snapshotId);
    for (const suffix of ['.png', '.annotated.png', '.layout.json']) {
      const target = resolveJailedSnapshotPath(paths.snapshotsDir, `${snapshotId}${suffix}`);
      if (fs.existsSync(target)) fs.unlinkSync(target);
    }
    return { ok: true, snapshotId, ...persistAndSync(session) };
  }

  function listComments({ includeResolved = false } = {}) {
    const session = readSession();
    const enriched = enrichComments(session);
    const openComments = enriched.filter((c) => !c.resolved);
    return {
      feedbackJson: buildFeedbackJson(session, { includeResolved: Boolean(includeResolved), ...resolveOpts }),
      openCount: openComments.length, totalCount: enriched.length,
      comments: includeResolved ? enriched : openComments,
    };
  }

  function saveComment(input) {
    const snapshotId = assertSafeId(input?.snapshotId, 'snapshotId');
    const designId = typeof input?.designId === 'string' ? input.designId.trim() : '';
    const text = String(input?.text ?? '').trim();
    if (!designId || !text) throw createCodedError('snapshotId, designId, and non-empty text are required', 'INVALID_ARGUMENT');
    const session = readSession();
    let committedSnapshot = null;
    if (pendingSnapshots.has(snapshotId)) {
      const pending = pendingSnapshots.get(snapshotId);
      writeSnapshotFiles(snapshotId, pending.pngBuffer, pending.layoutRawJson);
      pendingSnapshots.delete(snapshotId);
      session.snapshots = [pending.snapshot, ...session.snapshots.filter((s) => s.id !== snapshotId)];
      committedSnapshot = pending.snapshot;
    }
    const snap = session.snapshots.find((s) => s.id === snapshotId);
    const routeName = input.routeName || snap?.activeRoute || 'UnknownScreen';
    const ancestorTags = Array.isArray(input.ancestorTags) ? input.ancestorTags.map(String) : [];
    const resolved = safeResolveTarget({ routeName, testTag: input.testTag || null, ancestorTags, designId });
    const comment = {
      uid: `c_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`,
      snapshotId, routeName, designId, testTag: input.testTag || null, ancestorTags,
      component: input.component || 'View', label: input.label || designId,
      textSnippet: input.textSnippet || '', bounds: input.bounds || null,
      sourceLocation: input.sourceLocation || resolved.sourceLocation || null,
      sourceMatchKind: input.sourceMatchKind || resolved.sourceMatchKind || null,
      module: input.module || resolved.module || null,
      text, createdAt: new Date().toISOString(), resolved: false,
    };
    session.comments.push(comment);
    return { comment, ...(committedSnapshot ? { committedSnapshot } : {}), ...persistAndSync(session) };
  }

  function findCommentOrThrow(session, uid) {
    if (typeof uid !== 'string' || !uid.trim()) throw createCodedError('Comment uid is required', 'INVALID_ARGUMENT');
    const target = session.comments.find((c) => c.uid === uid);
    if (!target) throw createCodedError(`Comment uid '${uid}' not found.`, 'NOT_FOUND');
    return target;
  }

  function updateComment({ uid, text, resolved, resolutionNote } = {}) {
    const session = readSession();
    const target = findCommentOrThrow(session, uid);
    applyCommentPatch(target, { text, resolved, resolutionNote });
    return { comment: target, ...persistAndSync(session) };
  }

  function markCommentResolved({ uid, resolved = true, resolutionNote = '' } = {}) {
    const session = readSession();
    const target = findCommentOrThrow(session, uid);
    applyCommentPatch(target, { resolved: Boolean(resolved), resolutionNote });
    return { ok: true, uid: target.uid, resolved: target.resolved, comment: target, ...persistAndSync(session) };
  }

  function deleteComment({ uid } = {}) {
    if (typeof uid !== 'string' || !uid.trim()) throw createCodedError('Comment uid is required', 'INVALID_ARGUMENT');
    const session = readSession();
    session.comments = session.comments.filter((c) => c.uid !== uid);
    return { ok: true, uid, ...persistAndSync(session) };
  }

  function clearComments({ resolvedOnly = false } = {}) {
    const session = readSession();
    const before = session.comments.length;
    session.comments = resolvedOnly ? session.comments.filter((c) => !c.resolved) : [];
    return { ok: true, removedCount: before - session.comments.length, ...persistAndSync(session) };
  }

  function saveAnnotatedPng({ snapshotId, dataUrl } = {}) {
    assertSafeId(snapshotId, 'snapshotId');
    const buf = decodePngDataUrl(dataUrl);
    ensureDirs();
    fs.writeFileSync(resolveJailedSnapshotPath(paths.snapshotsDir, `${snapshotId}.annotated.png`), buf);
    const relPath = `.design-review/snapshots/${snapshotId}.annotated.png`;
    const session = readSession();
    const snap = session.snapshots.find((s) => s.id === snapshotId);
    if (snap) snap.annotatedImageRelPath = relPath;
    return { ok: true, snapshotId, path: relPath, ...persistAndSync(session) };
  }

  function deleteAnnotatedPng({ snapshotId } = {}) {
    assertSafeId(snapshotId, 'snapshotId');
    const target = resolveJailedSnapshotPath(paths.snapshotsDir, `${snapshotId}.annotated.png`);
    if (fs.existsSync(target)) fs.unlinkSync(target);
    const session = readSession();
    const snap = session.snapshots.find((s) => s.id === snapshotId);
    if (snap) snap.annotatedImageRelPath = null;
    return { ok: true, snapshotId, ...persistAndSync(session) };
  }

  function setLastTimeMachine(tmState) {
    const session = readSession();
    session.lastTimeMachine = tmState && typeof tmState === 'object' ? tmState : null;
    writeSession(session);
    return session.lastTimeMachine;
  }

  function setDebugOverlayEnabled(enabled) {
    const session = readSession();
    session.debugOverlayEnabled = Boolean(enabled);
    writeSession(session);
    return session.debugOverlayEnabled;
  }

  return {
    paths, ensureDirs, readSession, writeSession, syncFeedbackFiles,
    getSessionSummary, getSnapshotInfo, getSnapshotImage, stageSnapshot, discardPendingSnapshot,
    addSnapshot, deleteSnapshot,
    listComments, saveComment, updateComment, markCommentResolved, deleteComment,
    clearComments, saveAnnotatedPng, deleteAnnotatedPng,
    invalidateSourceCache: () => sourceResolver.invalidateCache(), setLastTimeMachine, setDebugOverlayEnabled,
  };
}
