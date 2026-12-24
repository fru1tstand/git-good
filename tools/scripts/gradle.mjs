#!/usr/bin/env node
/**
 * Cross-platform serialized Gradle wrapper for Git Good (Windows, macOS, Linux).
 *
 * - Auto-selects `gradlew.bat` (Windows) vs `./gradlew` (macOS/Linux).
 * - Acquires a cross-platform lockfile (`build/logs/.gradle.lock`) with stale-PID
 *   recovery so concurrent Git Good Lab deploys and swarm workers never collide.
 * - Enforces `--console=plain`, tees full output to `build/logs/gradle-last.log`,
 *   and filters noisy `UP-TO-DATE`/`SKIPPED`/`NO-SOURCE`/`FROM-CACHE` task lines.
 */

import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const repoRoot = path.resolve(path.dirname(__filename), '../..');
const logDir = path.join(repoRoot, 'build', 'logs');
const logFile = path.join(logDir, 'gradle-last.log');
const lockFile = path.join(logDir, '.gradle.lock');
const IS_WIN = process.platform === 'win32';
const SKIP_RE = /^> Task .* (UP-TO-DATE|SKIPPED|NO-SOURCE|FROM-CACHE)$/;
const LOCK_TIMEOUT_MS = 10 * 60 * 1000;
const STALE_LOCK_MS = 15 * 60 * 1000;

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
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

function tryBreakStaleLock() {
  try {
    const stat = fs.statSync(lockFile);
    let pid = null;
    try {
      const parsed = JSON.parse(fs.readFileSync(lockFile, 'utf8'));
      pid = Number(parsed?.pid);
    } catch { /* ignore */ }
    const ageMs = Date.now() - stat.mtimeMs;
    if ((pid && !isPidAlive(pid)) || ageMs > STALE_LOCK_MS) {
      fs.unlinkSync(lockFile);
      return true;
    }
  } catch { /* already removed */ }
  return false;
}

async function acquireLock() {
  fs.mkdirSync(logDir, { recursive: true });
  const deadline = Date.now() + LOCK_TIMEOUT_MS;
  let announced = false;
  while (Date.now() < deadline) {
    try {
      const fd = fs.openSync(lockFile, 'wx');
      try {
        fs.writeFileSync(fd, JSON.stringify({ pid: process.pid, startedAt: new Date().toISOString() }), 'utf8');
      } finally {
        fs.closeSync(fd);
      }
      return true;
    } catch (err) {
      if (err?.code !== 'EEXIST') throw err;
      if (tryBreakStaleLock()) continue;
      if (!announced) {
        process.stderr.write('[gradle] Waiting for another Gradle invocation to release build/logs/.gradle.lock...\n');
        announced = true;
      }
      await sleep(250);
    }
  }
  return false;
}

function releaseLock() {
  try {
    if (fs.existsSync(lockFile)) {
      const parsed = JSON.parse(fs.readFileSync(lockFile, 'utf8'));
      if (Number(parsed?.pid) === process.pid) fs.unlinkSync(lockFile);
    }
  } catch { /* ignore */ }
}

async function main() {
  const rawArgs = process.argv.slice(2);
  const hasConsole = rawArgs.some((a) => a === '--console=plain' || a === '--console=rich' || a === '--console=auto' || a.startsWith('--console='));
  const finalArgs = hasConsole ? rawArgs : ['--console=plain', ...rawArgs];

  const acquired = await acquireLock();
  if (!acquired) {
    process.stderr.write('[gradle] Timed out after 10 minutes waiting for Gradle lock.\n');
    process.exit(1);
  }

  let child = null;
  let logStream = null;
  const cleanup = () => {
    try { logStream?.end(); } catch { /* ignore */ }
    releaseLock();
  };

  for (const sig of ['SIGINT', 'SIGTERM']) {
    process.on(sig, () => {
      if (child && !child.killed) child.kill(sig);
      cleanup();
      process.exit(130);
    });
  }

  try {
    logStream = fs.createWriteStream(logFile, { encoding: 'utf8' });
    const gradlew = path.join(repoRoot, IS_WIN ? 'gradlew.bat' : 'gradlew');
    let suppressed = 0;

    const handleStream = (stream, target) => {
      let buf = '';
      stream.on('data', (chunk) => {
        const text = chunk.toString('utf8');
        logStream.write(text);
        buf += text;
        const lines = buf.split(/\r?\n/);
        buf = lines.pop() ?? '';
        for (const line of lines) {
          if (SKIP_RE.test(line)) suppressed += 1;
          else target.write(`${line}\n`);
        }
      });
      stream.on('end', () => {
        if (buf) {
          if (SKIP_RE.test(buf)) suppressed += 1;
          else target.write(`${buf}\n`);
          buf = '';
        }
      });
    };

    const exitCode = await new Promise((resolve, reject) => {
      const spawnCmd = IS_WIN ? (process.env.ComSpec || 'cmd.exe') : gradlew;
      const spawnArgs = IS_WIN ? ['/d', '/s', '/c', gradlew, ...finalArgs] : finalArgs;
      child = spawn(spawnCmd, spawnArgs, {
        cwd: repoRoot,
        stdio: ['inherit', 'pipe', 'pipe'],
        windowsHide: true,
      });
      handleStream(child.stdout, process.stdout);
      handleStream(child.stderr, process.stderr);
      child.on('error', reject);
      child.on('close', (code) => resolve(code ?? 1));
    });

    if (suppressed > 0) {
      process.stdout.write(`[gradle] Filtered ${suppressed} UP-TO-DATE/SKIPPED/NO-SOURCE/FROM-CACHE task lines. Full log: build/logs/gradle-last.log\n`);
    }
    cleanup();
    process.exit(exitCode);
  } catch (err) {
    cleanup();
    process.stderr.write(`[gradle] Failed: ${err?.message || err}\n`);
    process.exit(1);
  }
}

main();
