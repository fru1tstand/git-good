#!/usr/bin/env node
/**
 * Git Good — Local Android Design Reviewer Server (zero dependencies)
 *
 * Bridges `android` CLI + `adb` to a local Snap & Annotate web UI so you can
 * right-click Compose UI elements on snapped device screens, attach comments
 * anchored to `testTag` + `NavRoute`, and auto-sync `.design-review/feedback.md`.
 *
 * Usage:
 *   node tools/design-reviewer/server.mjs [--port 4173]
 */

import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';
import { parseLayoutDump, buildFeedbackMarkdown, buildFeedbackJson } from './layout-parser.mjs';

const execFileAsync = promisify(execFile);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const REPO_ROOT = path.resolve(__dirname, '../..');
const PUBLIC_DIR = path.join(__dirname, 'public');
const REVIEW_DIR = path.join(REPO_ROOT, '.design-review');
const SNAPSHOTS_DIR = path.join(REVIEW_DIR, 'snapshots');
const SESSION_FILE = path.join(REVIEW_DIR, 'session.json');
const FEEDBACK_MD_FILE = path.join(REVIEW_DIR, 'feedback.md');
const FEEDBACK_JSON_FILE = path.join(REVIEW_DIR, 'feedback.json');

const SAFE_ID_RE = /^[a-zA-Z0-9_-]{1,64}$/;
const IS_WIN = process.platform === 'win32';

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

function ensureReviewDirs() {
  fs.mkdirSync(SNAPSHOTS_DIR, { recursive: true });
}

function loadSession() {
  ensureReviewDirs();
  if (!fs.existsSync(SESSION_FILE)) {
    return { snapshots: [], comments: [] };
  }
  try {
    const parsed = JSON.parse(fs.readFileSync(SESSION_FILE, 'utf8'));
    return {
      snapshots: Array.isArray(parsed.snapshots) ? parsed.snapshots : [],
      comments: Array.isArray(parsed.comments) ? parsed.comments : [],
    };
  } catch {
    return { snapshots: [], comments: [] };
  }
}

function saveSession(session) {
  ensureReviewDirs();
  fs.writeFileSync(SESSION_FILE, JSON.stringify(session, null, 2), 'utf8');
  const markdown = buildFeedbackMarkdown(session);
  fs.writeFileSync(FEEDBACK_MD_FILE, markdown, 'utf8');
  const jsonBundle = buildFeedbackJson(session);
  fs.writeFileSync(FEEDBACK_JSON_FILE, JSON.stringify(jsonBundle, null, 2), 'utf8');
  return markdown;
}

function parseAdbDevices(stdout) {
  const lines = stdout.split(/\r?\n/).slice(1);
  const devices = [];
  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) continue;
    const parts = line.split(/\s+/);
    const serial = parts[0];
    const state = parts[1] || 'unknown';
    const kv = {};
    for (const token of parts.slice(2)) {
      const eq = token.indexOf(':');
      if (eq !== -1) kv[token.slice(0, eq)] = token.slice(eq + 1);
    }
    devices.push({
      serial,
      state,
      model: (kv.model || serial).replace(/_/g, ' '),
      product: kv.product || '',
      device: kv.device || '',
    });
  }
  return devices;
}

async function listDevices() {
  const { stdout } = await execFileAsync('adb', ['devices', '-l'], { timeout: 10000 });
  return parseAdbDevices(stdout);
}

async function captureScreenshot(serial, pngPath) {
  try {
    await execFileAsync(
      'android',
      ['screen', 'capture', '--device', serial, '--output', pngPath],
      { timeout: 20000 },
    );
    if (fs.existsSync(pngPath) && fs.statSync(pngPath).size > 0) return 'android-cli';
  } catch {
    // Fall back to raw adb exec-out screencap
  }

  const { stdout } = await execFileAsync('adb', ['-s', serial, 'exec-out', 'screencap', '-p'], {
    encoding: 'buffer',
    maxBuffer: 40 * 1024 * 1024,
    timeout: 15000,
  });
  if (!stdout || stdout.length === 0) {
    throw new Error('Failed to capture PNG screenshot from device');
  }
  fs.writeFileSync(pngPath, stdout);
  return 'adb-screencap';
}

async function captureLayout(serial, layoutPath) {
  // Use --no-idle first so animated screens (rest timer, PR shimmer) never stall
  const attempts = [
    ['layout', '--device', serial, '--full', '--no-idle', '--output', layoutPath],
    ['layout', '--device', serial, '--full', '--output', layoutPath],
  ];
  let lastError = null;
  for (const args of attempts) {
    try {
      await execFileAsync('android', args, { timeout: 20000, maxBuffer: 20 * 1024 * 1024 });
      if (fs.existsSync(layoutPath) && fs.statSync(layoutPath).size > 0) {
        const raw = fs.readFileSync(layoutPath, 'utf8');
        return { parsed: parseLayoutDump(raw), warning: null };
      }
    } catch (err) {
      lastError = err;
    }
  }
  return {
    parsed: {
      activeRoute: 'UnknownScreen',
      activePackage: '',
      screenSize: { width: 0, height: 0 },
      nodes: [],
    },
    warning: lastError ? String(lastError.stderr || lastError.message || lastError) : 'Layout dump unavailable',
  };
}

function readPngDimensions(pngPath) {
  try {
    const fd = fs.openSync(pngPath, 'r');
    const buf = Buffer.alloc(24);
    fs.readSync(fd, buf, 0, 24, 0);
    fs.closeSync(fd);
    // PNG IHDR width/height sit at bytes 16..23 big-endian
    if (buf.subarray(0, 8).equals(Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]))) {
      return { width: buf.readUInt32BE(16), height: buf.readUInt32BE(20) };
    }
  } catch {
    // Ignore
  }
  return { width: 0, height: 0 };
}

async function readJsonBody(req, maxBytes = 25 * 1024 * 1024) {
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    total += chunk.length;
    if (total > maxBytes) throw new Error('Request body too large');
    chunks.push(chunk);
  }
  if (chunks.length === 0) return {};
  return JSON.parse(Buffer.concat(chunks).toString('utf8'));
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.png': 'image/png',
  '.svg': 'image/svg+xml',
  '.json': 'application/json; charset=utf-8',
};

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

let deployInProgress = false;

export function createServer() {
  ensureReviewDirs();
  // Ensure feedback.md exists on startup if session already has comments
  saveSession(loadSession());

  return http.createServer(async (req, res) => {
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

      // API: Health & paths
      if (req.method === 'GET' && pathname === '/api/health') {
        return sendJson(res, 200, {
          ok: true,
          repoRoot: REPO_ROOT,
          feedbackPath: '.design-review/feedback.md',
          feedbackJsonPath: '.design-review/feedback.json',
        });
      }

      // API: Devices
      if (req.method === 'GET' && pathname === '/api/devices') {
        const devices = await listDevices();
        return sendJson(res, 200, { devices });
      }

      // API: Session state
      if (req.method === 'GET' && pathname === '/api/session') {
        const session = loadSession();
        return sendJson(res, 200, {
          ...session,
          feedbackMarkdown: buildFeedbackMarkdown(session),
          feedbackPath: '.design-review/feedback.md',
        });
      }

      // API: Snap current phone screen + layout tree
      if (req.method === 'POST' && pathname === '/api/snap') {
        const body = await readJsonBody(req);
        const devices = await listDevices();
        const online = devices.filter((d) => d.state === 'device');
        const chosen = body.device
          ? online.find((d) => d.serial === body.device)
          : online[0];
        if (!chosen) {
          return sendJson(res, 400, {
            error: 'No online ADB device found. Connect your phone via USB/ADB and unlock it.',
          });
        }

        ensureReviewDirs();
        const snapId = `snap_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
        const pngPath = path.join(SNAPSHOTS_DIR, `${snapId}.png`);
        const layoutPath = path.join(SNAPSHOTS_DIR, `${snapId}.layout.json`);

        const captureMethod = await captureScreenshot(chosen.serial, pngPath);
        const { parsed, warning } = await captureLayout(chosen.serial, layoutPath);
        const pngSize = readPngDimensions(pngPath);
        const screenSize =
          pngSize.width > 0 && pngSize.height > 0 ? pngSize : parsed.screenSize;

        const snapshot = {
          id: snapId,
          capturedAt: new Date().toISOString(),
          deviceSerial: chosen.serial,
          deviceModel: chosen.model,
          captureMethod,
          activeRoute: parsed.activeRoute,
          activePackage: parsed.activePackage,
          screenSize,
          imageRelPath: `.design-review/snapshots/${snapId}.png`,
          annotatedImageRelPath: null,
          layoutWarning: warning,
          nodes: parsed.nodes,
        };

        const session = loadSession();
        session.snapshots.unshift(snapshot);
        const feedbackMarkdown = saveSession(session);
        return sendJson(res, 200, { snapshot, feedbackMarkdown });
      }

      // API: Optional pass-through tap / keyevent to drive the phone
      if (req.method === 'POST' && pathname === '/api/tap') {
        const { device, x, y } = await readJsonBody(req);
        if (!device || !Number.isFinite(x) || !Number.isFinite(y)) {
          return sendJson(res, 400, { error: 'device, x, and y are required' });
        }
        await execFileAsync(
          'adb',
          ['-s', String(device), 'shell', 'input', 'tap', String(Math.round(x)), String(Math.round(y))],
          { timeout: 8000 },
        );
        return sendJson(res, 200, { ok: true });
      }

      if (req.method === 'POST' && pathname === '/api/key') {
        const { device, keycode } = await readJsonBody(req);
        const allowed = new Set(['KEYCODE_BACK', 'KEYCODE_HOME', 'KEYCODE_APP_SWITCH']);
        if (!device || !allowed.has(keycode)) {
          return sendJson(res, 400, { error: 'Valid device and keycode are required' });
        }
        await execFileAsync('adb', ['-s', String(device), 'shell', 'input', 'keyevent', keycode], {
          timeout: 8000,
        });
        return sendJson(res, 200, { ok: true });
      }

      // API: Rebuild & install debug APK + launch MainActivity
      if (req.method === 'POST' && pathname === '/api/deploy') {
        if (deployInProgress) {
          return sendJson(res, 409, { error: 'A build & deploy is already running.' });
        }
        const body = await readJsonBody(req);
        const devices = await listDevices();
        const online = devices.filter((d) => d.state === 'device');
        const chosen = body.device ? online.find((d) => d.serial === body.device) : online[0];
        if (!chosen) {
          return sendJson(res, 400, { error: 'No online ADB device connected.' });
        }

        deployInProgress = true;
        try {
          const gradleCmd = IS_WIN ? path.join(REPO_ROOT, 'gradlew.bat') : path.join(REPO_ROOT, 'gradlew');
          const { stdout, stderr } = await execFileAsync(
            gradleCmd,
            [':app:installDebug'],
            {
              cwd: REPO_ROOT,
              env: { ...process.env, ANDROID_SERIAL: chosen.serial },
              timeout: 5 * 60 * 1000,
              maxBuffer: 10 * 1024 * 1024,
              shell: IS_WIN,
            },
          );
          await execFileAsync(
            'adb',
            ['-s', chosen.serial, 'shell', 'am', 'start', '-n', 'me.fru1t.gitgood/.MainActivity'],
            { timeout: 10000 },
          );
          return sendJson(res, 200, {
            ok: true,
            output: `${stdout}\n${stderr}`.trim().split(/\r?\n/).slice(-25).join('\n'),
          });
        } finally {
          deployInProgress = false;
        }
      }

      // API: Snapshot PNG retrieval
      const snapImgMatch = /^\/api\/snapshots\/([a-zA-Z0-9_-]+)\/image$/.exec(pathname);
      if (req.method === 'GET' && snapImgMatch) {
        const snapId = snapImgMatch[1];
        if (!SAFE_ID_RE.test(snapId)) return sendJson(res, 400, { error: 'Invalid snapshot id' });
        return serveStaticFile(res, path.join(SNAPSHOTS_DIR, `${snapId}.png`));
      }

      // API: Save rendered annotated PNG (with highlight boxes + numbered callouts)
      const snapAnnotatedMatch = /^\/api\/snapshots\/([a-zA-Z0-9_-]+)\/annotated-image$/.exec(pathname);
      if (req.method === 'POST' && snapAnnotatedMatch) {
        const snapId = snapAnnotatedMatch[1];
        if (!SAFE_ID_RE.test(snapId)) return sendJson(res, 400, { error: 'Invalid snapshot id' });
        const { dataUrl } = await readJsonBody(req);
        if (typeof dataUrl !== 'string' || !dataUrl.startsWith('data:image/png;base64,')) {
          return sendJson(res, 400, { error: 'Expected PNG dataUrl' });
        }
        const buf = Buffer.from(dataUrl.slice('data:image/png;base64,'.length), 'base64');
        const outPath = path.join(SNAPSHOTS_DIR, `${snapId}.annotated.png`);
        fs.writeFileSync(outPath, buf);

        const session = loadSession();
        const snap = session.snapshots.find((s) => s.id === snapId);
        if (snap) {
          snap.annotatedImageRelPath = `.design-review/snapshots/${snapId}.annotated.png`;
          saveSession(session);
        }
        return sendJson(res, 200, { ok: true, path: `.design-review/snapshots/${snapId}.annotated.png` });
      }

      // API: Delete snapshot (and its comments)
      const snapDeleteMatch = /^\/api\/snapshots\/([a-zA-Z0-9_-]+)$/.exec(pathname);
      if (req.method === 'DELETE' && snapDeleteMatch) {
        const snapId = snapDeleteMatch[1];
        const session = loadSession();
        session.snapshots = session.snapshots.filter((s) => s.id !== snapId);
        session.comments = session.comments.filter((c) => c.snapshotId !== snapId);
        for (const suffix of ['.png', '.annotated.png', '.layout.json']) {
          const f = path.join(SNAPSHOTS_DIR, `${snapId}${suffix}`);
          if (fs.existsSync(f)) fs.unlinkSync(f);
        }
        const feedbackMarkdown = saveSession(session);
        return sendJson(res, 200, { ok: true, feedbackMarkdown });
      }

      // API: Add comment
      if (req.method === 'POST' && pathname === '/api/comments') {
        const body = await readJsonBody(req);
        if (!body.snapshotId || !body.designId || !String(body.text || '').trim()) {
          return sendJson(res, 400, { error: 'snapshotId, designId, and text are required' });
        }
        const session = loadSession();
        const comment = {
          uid: `c_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`,
          snapshotId: body.snapshotId,
          routeName: body.routeName || 'UnknownScreen',
          designId: body.designId,
          testTag: body.testTag || null,
          ancestorTags: Array.isArray(body.ancestorTags) ? body.ancestorTags : [],
          component: body.component || 'View',
          label: body.label || body.designId,
          textSnippet: body.textSnippet || '',
          bounds: body.bounds || null,
          text: String(body.text).trim(),
          createdAt: new Date().toISOString(),
        };
        session.comments.push(comment);
        const feedbackMarkdown = saveSession(session);
        return sendJson(res, 201, { comment, feedbackMarkdown });
      }

      // API: Update comment
      const commentMatch = /^\/api\/comments\/([a-zA-Z0-9_-]+)$/.exec(pathname);
      if (req.method === 'PATCH' && commentMatch) {
        const uid = commentMatch[1];
        const { text } = await readJsonBody(req);
        if (!String(text || '').trim()) {
          return sendJson(res, 400, { error: 'text is required' });
        }
        const session = loadSession();
        const target = session.comments.find((c) => c.uid === uid);
        if (!target) return sendJson(res, 404, { error: 'Comment not found' });
        target.text = String(text).trim();
        target.updatedAt = new Date().toISOString();
        const feedbackMarkdown = saveSession(session);
        return sendJson(res, 200, { comment: target, feedbackMarkdown });
      }

      // API: Delete single comment
      if (req.method === 'DELETE' && commentMatch) {
        const uid = commentMatch[1];
        const session = loadSession();
        session.comments = session.comments.filter((c) => c.uid !== uid);
        const feedbackMarkdown = saveSession(session);
        return sendJson(res, 200, { ok: true, feedbackMarkdown });
      }

      // API: Clear all comments
      if (req.method === 'DELETE' && pathname === '/api/comments') {
        const session = loadSession();
        session.comments = [];
        const feedbackMarkdown = saveSession(session);
        return sendJson(res, 200, { ok: true, feedbackMarkdown });
      }

      return sendJson(res, 404, { error: `Unknown route: ${req.method} ${pathname}` });
    } catch (err) {
      return sendJson(res, 500, {
        error: err?.stderr?.toString?.() || err?.message || String(err),
      });
    }
  });
}

// Start server when executed directly
if (process.argv[1] && path.resolve(process.argv[1]) === __filename) {
  const port = resolvePort();
  const server = createServer();
  server.listen(port, '127.0.0.1', () => {
    console.log(`\n  Git Good — Android Design Reviewer`);
    console.log(`  URL:      http://127.0.0.1:${port}`);
    console.log(`  Feedback: ${FEEDBACK_MD_FILE}`);
    console.log(`  Press Ctrl+C to stop.\n`);
  });
}
