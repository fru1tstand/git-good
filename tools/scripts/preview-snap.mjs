#!/usr/bin/env node
/**
 * Cross-platform headless Compose @Preview renderer wrapping `android preview render`.
 * Shares `build/logs/.gradle.lock` with `tools/scripts/gradle.mjs` so preview renders
 * never collide with concurrent Gradle builds.
 *
 * Usage:
 *   node tools/scripts/preview-snap.mjs --module <:feature:...> --fqn <pkg.FileKt.PreviewFn>
 *     [--fqn ...] [--out-dir <path>] [--no-daemon] [--no-component-tree] [--timeout-ms 180000]
 *   node tools/scripts/preview-snap.mjs --list | --release | --help
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync, spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const repoRoot = path.resolve(path.dirname(__filename), '../..');
const IS_WIN = process.platform === 'win32';
const DEFAULT_LOCK_FILE = path.join(repoRoot, 'build', 'logs', '.gradle.lock');
const LOCK_TIMEOUT_MS = 10 * 60 * 1000;
const STALE_LOCK_MS = 15 * 60 * 1000;

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function isEntrypoint(importMetaUrl) {
  if (!process.argv[1]) return false;
  try {
    const entry = fs.realpathSync(path.resolve(process.argv[1]));
    const self = fs.realpathSync(fileURLToPath(importMetaUrl));
    return IS_WIN ? entry.toLowerCase() === self.toLowerCase() : entry === self;
  } catch { return false; }
}

export function parseArgs(argv) {
  const opts = {
    module: '', fqns: [], outDir: path.join('build', 'preview-snaps'),
    daemon: true, componentTree: true, timeoutMs: 180_000, list: false, release: false, help: false,
  };
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (a === '--help' || a === '-h') opts.help = true;
    else if (a === '--module' || a === '-Module') opts.module = argv[++i] || '';
    else if (a.startsWith('--module=')) opts.module = a.slice('--module='.length);
    else if (a === '--fqn' || a === '-Fqn') { const f = argv[++i]; if (f) opts.fqns.push(f); }
    else if (a.startsWith('--fqn=')) { const f = a.slice('--fqn='.length); if (f) opts.fqns.push(f); }
    else if (a === '--out-dir' || a === '-OutDir') opts.outDir = argv[++i] || opts.outDir;
    else if (a.startsWith('--out-dir=')) opts.outDir = a.slice('--out-dir='.length) || opts.outDir;
    else if (a === '--no-daemon' || a === '-NoDaemon') opts.daemon = false;
    else if (a === '--no-component-tree' || a === '-NoComponentTree') opts.componentTree = false;
    else if (a === '--timeout-ms' || a === '-TimeoutMs') {
      const n = Number.parseInt(argv[++i], 10);
      if (Number.isFinite(n) && n > 0) opts.timeoutMs = n;
    } else if (a.startsWith('--timeout-ms=')) {
      const n = Number.parseInt(a.slice('--timeout-ms='.length), 10);
      if (Number.isFinite(n) && n > 0) opts.timeoutMs = n;
    } else if (a === '--list' || a === '-List') opts.list = true;
    else if (a === '--release' || a === '-Release') opts.release = true;
    else throw new Error(`Unknown option: ${a}`);
  }
  return opts;
}

export function buildAndroidPreviewArgs(opts, outFullDir = opts.outDir) {
  if (opts.list) return ['preview', 'list'];
  if (opts.release) return ['preview', 'release'];
  return [
    'preview', 'render', opts.module,
    ...(opts.daemon ? ['--daemon'] : []),
    ...(opts.componentTree ? ['--component-tree'] : []),
    ...opts.fqns.flatMap((f) => [`--fqn=${f}`]),
    '-o', outFullDir,
  ];
}

export function parseRenderedOutputs(stdout, { verifyExists = false, cwd = repoRoot } = {}) {
  const pngs = [];
  const jsons = [];
  const seen = new Set();
  for (const rawLine of String(stdout || '').split(/\r?\n/)) {
    const trimmed = rawLine.trim();
    if (!trimmed) continue;
    const direct = verifyExists && /\.(?:png|json)$/i.test(trimmed) && fs.existsSync(path.resolve(cwd, trimmed));
    const match = direct
      ? [trimmed, trimmed]
      : /([A-Za-z]:[\\/][^"'`]*?\.(?:png|json))$/i.exec(trimmed)
        || /(\/[^"'`]*?\.(?:png|json))$/i.exec(trimmed)
        || /([^\s"'`]+?\.(?:png|json))$/i.exec(trimmed);
    const candidate = match ? match[1] : trimmed;
    const lower = candidate.toLowerCase();
    if (!lower.endsWith('.png') && !lower.endsWith('.json')) continue;
    const resolved = path.resolve(cwd, candidate);
    if (seen.has(resolved) || (verifyExists && !fs.existsSync(resolved))) continue;
    seen.add(resolved);
    if (lower.endsWith('.png')) pngs.push(resolved);
    else jsons.push(resolved);
  }
  return { pngs, jsons };
}

export function scanRenderedDir(outDir, sinceMs = 0) {
  const pngs = [];
  const jsons = [];
  const root = path.resolve(outDir);
  if (!fs.existsSync(root)) return { pngs, jsons };
  const threshold = sinceMs > 0 ? sinceMs - 2000 : 0;

  function walk(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) {
        walk(full);
      } else if (entry.isFile()) {
        const lower = entry.name.toLowerCase();
        if (!lower.endsWith('.png') && !lower.endsWith('.json')) continue;
        if (threshold > 0) {
          const stat = fs.statSync(full);
          if (stat.mtimeMs < threshold) continue;
        }
        const resolved = path.resolve(full);
        if (lower.endsWith('.png')) pngs.push(resolved);
        else jsons.push(resolved);
      }
    }
  }

  walk(root);
  pngs.sort();
  jsons.sort();
  return { pngs, jsons };
}

export function formatRenderedSummary(pngs, jsons = []) {
  const absPngs = pngs.map((p) => path.resolve(p));
  const absJsons = jsons.map((p) => path.resolve(p));
  const lines = [`[preview-snap] Rendered ${absPngs.length} PNG(s): ${absPngs.join(', ')}`];
  if (absJsons.length > 0) {
    lines.push(`[preview-snap] Component tree(s): ${absJsons.join(', ')}`);
  }
  return lines.join('\n');
}

function mergeRenderedOutputs(primary, scanned) {
  const dedupe = (list) => {
    const out = [];
    const seen = new Set();
    for (const raw of list) {
      const resolved = path.resolve(raw);
      const key = IS_WIN ? resolved.toLowerCase() : resolved;
      if (seen.has(key)) continue;
      seen.add(key);
      out.push(resolved);
    }
    return out;
  };
  return {
    pngs: dedupe([...primary.pngs, ...scanned.pngs]),
    jsons: dedupe([...primary.jsons, ...scanned.jsons]),
  };
}

function isPidAlive(pid) {
  if (!Number.isInteger(pid) || pid <= 0) return false;
  try { process.kill(pid, 0); return true; } catch (err) { return err?.code === 'EPERM'; }
}

function tryBreakStaleLock(lockFilePath, staleMs) {
  try {
    const stat = fs.statSync(lockFilePath);
    let pid = null;
    try { pid = Number(JSON.parse(fs.readFileSync(lockFilePath, 'utf8'))?.pid); } catch { /* ignore */ }
    if ((pid && !isPidAlive(pid)) || Date.now() - stat.mtimeMs > staleMs) {
      fs.unlinkSync(lockFilePath);
      return true;
    }
  } catch { /* already removed */ }
  return false;
}

export async function acquireGradleLock(
  lockFilePath = DEFAULT_LOCK_FILE,
  { timeoutMs = LOCK_TIMEOUT_MS, staleMs = STALE_LOCK_MS, pollMs = 250 } = {},
) {
  fs.mkdirSync(path.dirname(lockFilePath), { recursive: true });
  const deadline = Date.now() + timeoutMs;
  let announced = false;
  while (Date.now() < deadline) {
    try {
      const fd = fs.openSync(lockFilePath, 'wx');
      try { fs.writeFileSync(fd, JSON.stringify({ pid: process.pid, startedAt: new Date().toISOString() }), 'utf8'); }
      finally { fs.closeSync(fd); }
      return true;
    } catch (err) {
      if (err?.code !== 'EEXIST') throw err;
      if (tryBreakStaleLock(lockFilePath, staleMs)) continue;
      if (!announced) {
        process.stderr.write('[preview-snap] Waiting for another Gradle invocation to release build/logs/.gradle.lock...\n');
        announced = true;
      }
      await sleep(pollMs);
    }
  }
  return false;
}

export function releaseGradleLock(lockFilePath = DEFAULT_LOCK_FILE, pid = process.pid) {
  try {
    if (fs.existsSync(lockFilePath)) {
      const parsed = JSON.parse(fs.readFileSync(lockFilePath, 'utf8'));
      if (Number(parsed?.pid) === pid) fs.unlinkSync(lockFilePath);
    }
  } catch { /* ignore */ }
}

function findAndroidCliBinary() {
  try { execFileSync('android', ['--help'], { stdio: 'ignore', windowsHide: true, timeout: 5000 }); return 'android'; } catch { /* fallback */ }
  const candidates = IS_WIN
    ? [
        path.join(process.env.USERPROFILE || os.homedir(), 'AppData', 'AndroidCLI', 'android.exe'),
        path.join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk', 'platform-tools', 'android.exe'),
        process.env.ANDROID_HOME ? path.join(process.env.ANDROID_HOME, 'platform-tools', 'android.exe') : '',
        process.env.ANDROID_SDK_ROOT ? path.join(process.env.ANDROID_SDK_ROOT, 'platform-tools', 'android.exe') : '',
      ]
    : [path.join(os.homedir(), '.local', 'bin', 'android')];
  return candidates.filter(Boolean).find((c) => fs.existsSync(c)) || 'android';
}

function runAndroidAsync(androidBin, args, timeoutMs) {
  return new Promise((resolve, reject) => {
    const useCmd = IS_WIN && /\.(?:bat|cmd)$/i.test(androidBin);
    const cmd = useCmd ? (process.env.ComSpec || 'cmd.exe') : androidBin;
    const cmdArgs = useCmd ? ['/d', '/s', '/c', androidBin, ...args] : args;
    const child = spawn(cmd, cmdArgs, { cwd: repoRoot, stdio: ['ignore', 'pipe', 'pipe'], windowsHide: true });
    let stdout = '';
    let stderr = '';
    let settled = false;
    let drainTimer = null;
    child.stdout.on('data', (d) => { stdout += d.toString('utf8'); });
    child.stderr.on('data', (d) => { stderr += d.toString('utf8'); });
    const cleanupStreams = () => {
      try { child.stdout?.destroy(); } catch { /* ignore */ }
      try { child.stderr?.destroy(); } catch { /* ignore */ }
    };
    const clear = () => {
      clearTimeout(timer);
      if (drainTimer) clearTimeout(drainTimer);
      process.removeListener('SIGINT', onSignal);
      process.removeListener('SIGTERM', onSignal);
    };
    const finishResolve = (code) => {
      if (settled) return;
      settled = true;
      clear();
      cleanupStreams();
      resolve({ code: code ?? 1, stdout, stderr });
    };
    const finishReject = (err) => {
      if (settled) return;
      settled = true;
      clear();
      cleanupStreams();
      reject(err);
    };
    const timer = setTimeout(() => {
      if (!child.killed) {
        try { child.kill(); } catch { /* ignore */ }
      }
      finishReject(new Error(`android ${args.slice(0, 2).join(' ')} timed out after ${timeoutMs}ms.`));
    }, timeoutMs);
    const onSignal = (sig) => {
      if (!child.killed) {
        try { child.kill(sig); } catch { /* ignore */ }
      }
      const err = new Error(`Interrupted by ${sig}`);
      err.exitCode = 130;
      finishReject(err);
    };
    process.once('SIGINT', onSignal);
    process.once('SIGTERM', onSignal);
    child.on('error', finishReject);
    // Use `exit` (not `close`) so persistent Gradle daemons inheriting stdout/stderr pipes don't hang Node.
    child.on('exit', (code) => {
      drainTimer = setTimeout(() => finishResolve(code), 75);
    });
    child.on('close', (code) => finishResolve(code));
  });
}

export function formatOutDirErrorHint(err) {
  if (err?.code === 'EPERM' || err?.code === 'EACCES') {
    return '[preview-snap] Hint: Output path failed inside the terminal sandbox; retry the exact same command with BypassSandbox: true.\n';
  }
  return '';
}

export function formatAndroidCliError(subcmd, code, stdout, stderr, errCode = null) {
  const cleanSubcmd = String(subcmd || 'preview').trim() || 'preview';
  const rawDetail = String(stderr || '').trim() || String(stdout || '').trim();
  const detail = rawDetail || (code != null ? `exit code ${code}` : 'spawn error');
  const base = code != null
    ? `android ${cleanSubcmd} failed (${code}): ${detail}`
    : `android ${cleanSubcmd} failed: ${detail}`;
  const isWinSandbox = /Failed to spawn android binary|os error 5|Access is denied|EACCES|EPERM/i.test(detail)
    || errCode === 'EACCES'
    || errCode === 'EPERM';
  return isWinSandbox
    ? `${base}\nHint: android CLI requires BypassSandbox: true on Windows.`
    : base;
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.help) {
    console.log(
      'Usage: node tools/scripts/preview-snap.mjs --module <:feature:...> --fqn <pkg.FileKt.PreviewFn> [--fqn ...] [--out-dir <path>] [--no-daemon] [--no-component-tree] [--timeout-ms 180000]\n' +
      '       node tools/scripts/preview-snap.mjs --list | --release | --help',
    );
    return;
  }
  const isRender = !opts.list && !opts.release;
  if (isRender) {
    if (!opts.module || !opts.module.startsWith(':')) throw new Error('Missing or invalid --module (expected Gradle path starting with ":", e.g. :feature:today).');
    if (opts.fqns.length === 0) throw new Error('At least one --fqn <pkg.FileKt.PreviewFn> is required when rendering previews.');
  }
  const outFullDir = path.isAbsolute(opts.outDir) ? opts.outDir : path.resolve(repoRoot, opts.outDir);
  if (isRender) {
    try {
      fs.mkdirSync(outFullDir, { recursive: true });
    } catch (err) {
      const hint = formatOutDirErrorHint(err);
      if (hint) process.stderr.write(hint);
      throw err;
    }
  }
  const androidArgs = buildAndroidPreviewArgs(opts, outFullDir);
  if (!(await acquireGradleLock(DEFAULT_LOCK_FILE))) throw new Error('Timed out waiting for build/logs/.gradle.lock.');

  try {
    const startedMs = Date.now();
    const subcmd = androidArgs.slice(0, 2).join(' ');
    let result;
    try {
      result = await runAndroidAsync(findAndroidCliBinary(), androidArgs, opts.timeoutMs);
    } catch (err) {
      const wrapped = new Error(formatAndroidCliError(subcmd, null, '', err?.message || String(err), err?.code));
      if (err?.exitCode !== undefined) wrapped.exitCode = err.exitCode;
      throw wrapped;
    }
    const { code, stdout, stderr } = result;
    if (code !== 0) throw new Error(formatAndroidCliError(subcmd, code, stdout, stderr));
    if (!isRender) { if (stdout.trim()) process.stdout.write(`${stdout.trimEnd()}\n`); return; }
    const fromStdout = parseRenderedOutputs(stdout, { verifyExists: true, cwd: outFullDir });
    const fromDisk = scanRenderedDir(outFullDir, startedMs);
    const { pngs, jsons } = mergeRenderedOutputs(fromStdout, fromDisk);
    if (pngs.length === 0) throw new Error(`0 PNG(s) rendered by android preview render.\nStdout:\n${stdout.trim()}`);
    console.log(formatRenderedSummary(pngs, jsons));
  } finally {
    releaseGradleLock(DEFAULT_LOCK_FILE);
  }
}

if (isEntrypoint(import.meta.url)) {
  main().catch((err) => {
    process.stderr.write(`[preview-snap] Error: ${err?.message || err}\n`);
    process.exit(err?.exitCode || 1);
  });
}
