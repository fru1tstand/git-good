#!/usr/bin/env node
/**
 * Git Good — Fallback Standalone HTTP Android Design Reviewer Server
 *
 * Delegates session CRUD, PNG/annotated PNG storage, ADB device inspection,
 * foldable-safe snapping, input routing, and `:app:installDebug` deploys to
 * shared `./lib/*` services while preserving all existing `/api/*` endpoints
 * and `public/*` static assets.
 *
 * Usage:
 *   node tools/design-reviewer/server.mjs [--port 4173]
 */

import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { assertSafeId, getPaths, resolveJailedSnapshotPath, resolveRepoRoot } from './lib/paths.mjs';
import { ALLOWED_KEYCODES } from './lib/route-catalog.mjs';
import { createSessionStore } from './lib/session-store.mjs';
import { createAdbService } from './lib/adb-service.mjs';
import { createLiveMirrorServer } from './lib/live-mirror-server.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const PUBLIC_DIR = path.join(__dirname, 'public');

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
  '.json': 'application/json; charset=utf-8',
};

function resolvePort() {
  const idx = process.argv.indexOf('--port');
  if (idx !== -1 && process.argv[idx + 1]) {
    const parsed = Number(process.argv[idx + 1]);
    if (Number.isInteger(parsed) && parsed > 0 && parsed < 65536) return parsed;
  }
  const envPort = Number(process.env.PORT);
  if (Number.isInteger(envPort) && envPort > 0 && envPort < 65536) return envPort;
  return 4173;
}

async function readJsonBody(req, maxBytes = 25 * 1024 * 1024) {
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    total += chunk.length;
    if (total > maxBytes) {
      const err = new Error('Request body too large');
      err.code = 'PAYLOAD_TOO_LARGE';
      throw err;
    }
    chunks.push(chunk);
  }
  if (chunks.length === 0) return {};
  try {
    return JSON.parse(Buffer.concat(chunks).toString('utf8'));
  } catch {
    const err = new Error('Invalid JSON request body');
    err.code = 'INVALID_ARGUMENT';
    throw err;
  }
}

function sendJson(res, status, data) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(JSON.stringify(data));
}

function serveStaticFile(res, filePath) {
  if (!fs.existsSync(filePath) || !fs.statSync(filePath).isFile()) {
    res.writeHead(404);
    res.end('Not Found');
    return;
  }
  const ext = path.extname(filePath).toLowerCase();
  res.writeHead(200, {
    'Content-Type': MIME_TYPES[ext] || 'application/octet-stream',
    'Cache-Control': 'no-store',
  });
  fs.createReadStream(filePath).pipe(res);
}

function mapErrorStatus(err) {
  switch (err?.code) {
    case 'NOT_FOUND':
      return 404;
    case 'BUSY':
      return 409;
    case 'PAYLOAD_TOO_LARGE':
      return 413;
    case 'INVALID_ID':
    case 'INVALID_PATH':
    case 'INVALID_ARGUMENT':
    case 'INVALID_KEYCODE':
    case 'NO_DEVICE':
    case 'DEVICE_UNAVAILABLE':
      return 400;
    default:
      return 500;
  }
}

export function createServer({ repoRoot, reviewDir, sessionStore, adbService, execRunner, sleepFn } = {}) {
  const paths = getPaths(resolveRepoRoot(repoRoot));
  const store = sessionStore || createSessionStore({ repoRoot: paths.repoRoot, reviewDir });
  const adb =
    adbService || createAdbService({ repoRoot: paths.repoRoot, sessionStore: store, execRunner, sleepFn });
  const mirror = createLiveMirrorServer({ adbService: adb });

  store.ensureDirs();
  store.syncFeedbackFiles();

  const httpServer = http.createServer(async (req, res) => {
    const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
    const pathname = reqUrl.pathname;

    try {
      // Static assets
      if (req.method === 'GET' && (pathname === '/' || pathname === '/index.html')) {
        return serveStaticFile(res, path.join(PUBLIC_DIR, 'index.html'));
      }
      if (req.method === 'GET' && (pathname === '/app.js' || pathname === '/styles.css')) {
        return serveStaticFile(res, path.join(PUBLIC_DIR, pathname.slice(1)));
      }
      if (req.method === 'GET' && pathname === '/layout-parser.mjs') {
        return serveStaticFile(res, path.join(__dirname, 'layout-parser.mjs'));
      }

      // Health & session
      if (req.method === 'GET' && pathname === '/api/health') {
        return sendJson(res, 200, {
          ok: true,
          repoRoot: paths.repoRoot,
          feedbackPath: '.design-review/feedback.md',
          feedbackJsonPath: '.design-review/feedback.json',
        });
      }
      if (req.method === 'GET' && pathname === '/api/devices') {
        return sendJson(res, 200, await adb.listDevices());
      }
      if (req.method === 'GET' && pathname === '/api/session') {
        const summary = store.getSessionSummary();
        return sendJson(res, 200, {
          ...summary,
          feedbackPath: '.design-review/feedback.md',
        });
      }

      // Capture & device control
      if (req.method === 'POST' && pathname === '/api/snap') {
        const body = await readJsonBody(req);
        const snap = await adb.snapScreen({
          device: body.device,
          stateContext: store.readSession().lastTimeMachine ?? null,
        });
        return sendJson(res, 200, { snapshot: snap.snapshot, feedbackMarkdown: snap.feedbackMarkdown });
      }
      if (req.method === 'POST' && pathname === '/api/tap') {
        const { device, x, y } = await readJsonBody(req);
        if (!device || !Number.isFinite(x) || !Number.isFinite(y)) {
          return sendJson(res, 400, { error: 'device, x, and y are required' });
        }
        await adb.sendTap({ device: String(device), x, y });
        return sendJson(res, 200, { ok: true });
      }
      if (req.method === 'POST' && pathname === '/api/key') {
        const { device, keycode } = await readJsonBody(req);
        if (!device || !ALLOWED_KEYCODES.has(keycode)) {
          return sendJson(res, 400, { error: 'Valid device and keycode are required' });
        }
        await adb.sendKey({ device: String(device), keycode });
        return sendJson(res, 200, { ok: true });
      }
      if (req.method === 'POST' && pathname === '/api/deploy') {
        const body = await readJsonBody(req);
        const result = await adb.deployDebug({ device: body.device, autoSnap: Boolean(body.autoSnap) });
        return sendJson(res, 200, { ...result, output: result.outputTail });
      }

      // Snapshot PNGs & deletion
      const snapImgMatch = /^\/api\/snapshots\/([a-zA-Z0-9_-]+)\/image$/.exec(pathname);
      if (req.method === 'GET' && snapImgMatch) {
        const snapId = assertSafeId(snapImgMatch[1], 'snapshotId');
        return serveStaticFile(res, resolveJailedSnapshotPath(store.paths.snapshotsDir, `${snapId}.png`));
      }
      const snapAnnotatedMatch = /^\/api\/snapshots\/([a-zA-Z0-9_-]+)\/annotated-image$/.exec(pathname);
      if (req.method === 'POST' && snapAnnotatedMatch) {
        const snapId = assertSafeId(snapAnnotatedMatch[1], 'snapshotId');
        const { dataUrl } = await readJsonBody(req);
        const result = store.saveAnnotatedPng({ snapshotId: snapId, dataUrl });
        return sendJson(res, 200, { ok: true, path: result.path });
      }
      if (req.method === 'DELETE' && snapAnnotatedMatch) {
        const snapId = assertSafeId(snapAnnotatedMatch[1], 'snapshotId');
        const result = store.deleteAnnotatedPng({ snapshotId: snapId });
        return sendJson(res, 200, { ok: true, feedbackMarkdown: result.feedbackMarkdown });
      }
      const snapDeleteMatch = /^\/api\/snapshots\/([a-zA-Z0-9_-]+)$/.exec(pathname);
      if (req.method === 'DELETE' && snapDeleteMatch) {
        const result = store.deleteSnapshot({ snapshotId: snapDeleteMatch[1] });
        return sendJson(res, 200, { ok: true, feedbackMarkdown: result.feedbackMarkdown });
      }

      // Comment CRUD
      if (req.method === 'POST' && pathname === '/api/comments') {
        const body = await readJsonBody(req);
        if (!body.snapshotId || !body.designId || !String(body.text || '').trim()) {
          return sendJson(res, 400, { error: 'snapshotId, designId, and text are required' });
        }
        const result = store.saveComment(body);
        return sendJson(res, 201, { comment: result.comment, feedbackMarkdown: result.feedbackMarkdown });
      }
      const commentMatch = /^\/api\/comments\/([a-zA-Z0-9_-]+)$/.exec(pathname);
      if (req.method === 'PATCH' && commentMatch) {
        const body = await readJsonBody(req);
        if (body.text === undefined && body.resolved === undefined && body.resolutionNote === undefined) {
          return sendJson(res, 400, { error: 'text, resolved, or resolutionNote is required' });
        }
        const result = store.updateComment({ uid: commentMatch[1], ...body });
        return sendJson(res, 200, { comment: result.comment, feedbackMarkdown: result.feedbackMarkdown });
      }
      if (req.method === 'DELETE' && commentMatch) {
        const result = store.deleteComment({ uid: commentMatch[1] });
        return sendJson(res, 200, { ok: true, feedbackMarkdown: result.feedbackMarkdown });
      }
      if (req.method === 'DELETE' && pathname === '/api/comments') {
        const result = store.clearComments({ resolvedOnly: false });
        return sendJson(res, 200, { ok: true, feedbackMarkdown: result.feedbackMarkdown });
      }

      return sendJson(res, 404, { error: `Unknown route: ${req.method} ${pathname}` });
    } catch (err) {
      return sendJson(res, mapErrorStatus(err), {
        error: err?.stderr?.toString?.() || err?.message || String(err),
      });
    }
  });

  mirror.attachToHttpServer(httpServer, { requireAuth: false });
  httpServer.on('close', () => { void mirror.stop().catch(() => {}); });
  return httpServer;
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

if (isEntrypoint(import.meta.url)) {
  const port = resolvePort();
  const paths = getPaths(resolveRepoRoot());
  const server = createServer();
  server.listen(port, '127.0.0.1', () => {
    console.log(`\n  Git Good — Android Design Reviewer`);
    console.log(`  URL:      http://127.0.0.1:${port}`);
    console.log(`  Feedback: ${paths.feedbackMdFile}`);
    console.log(`  Press Ctrl+C to stop.\n`);
  });
}
