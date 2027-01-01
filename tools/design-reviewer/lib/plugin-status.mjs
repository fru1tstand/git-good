/**
 * Fingerprint-based change detection and 1-click hot-restart service for Git Good Lab.
 *
 * Computes deterministic SHA-256 content snapshots across three isolated layers:
 *   - ui: `tools/design-reviewer/ui/**`, `scripts/build-app.mjs`, `layout-parser.mjs`
 *   - backend: `mcp-server.mjs`, `layout-parser.mjs`, `source-resolver.mjs`, `lib/*.mjs`, plugin manifests
 *   - sidecar: `sidecar-dispatcher.mjs` and `.agents/plugins/gitgood-lab/sidecars/dispatcher/*`
 */

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { createCodedError, getPaths } from './paths.mjs';

const execFileAsync = promisify(execFile);
const IGNORED_NAMES = new Set(['.DS_Store', 'node_modules', 'dist']);

function toPosix(p) {
  return p.replace(/\\/g, '/');
}

function walkFiles(repoRoot, relDir, filterFn = null, out = []) {
  const absDir = path.join(repoRoot, relDir);
  if (!fs.existsSync(absDir)) return out;
  let stat;
  try {
    stat = fs.statSync(absDir);
  } catch {
    return out;
  }
  if (!stat.isDirectory()) return out;

  for (const entry of fs.readdirSync(absDir, { withFileTypes: true })) {
    if (IGNORED_NAMES.has(entry.name)) continue;
    const childRel = toPosix(path.posix.join(toPosix(relDir), entry.name));
    if (entry.isDirectory()) {
      walkFiles(repoRoot, childRel, filterFn, out);
    } else if (entry.isFile()) {
      if (!filterFn || filterFn(childRel, entry.name)) {
        out.push(childRel);
      }
    }
  }
  return out;
}

function existingSorted(repoRoot, relPaths) {
  const seen = new Set();
  for (const raw of relPaths) {
    const rel = toPosix(raw);
    if (seen.has(rel)) continue;
    const abs = path.join(repoRoot, rel);
    try {
      if (fs.existsSync(abs) && fs.statSync(abs).isFile()) {
        seen.add(rel);
      }
    } catch { /* ignore unreadable */ }
  }
  return [...seen].sort();
}

export function collectUiFiles(repoRoot) {
  const uiFiles = walkFiles(repoRoot, 'tools/design-reviewer/ui');
  return existingSorted(repoRoot, [
    ...uiFiles,
    'tools/design-reviewer/scripts/build-app.mjs',
    'tools/design-reviewer/layout-parser.mjs',
  ]);
}

export function collectBackendFiles(repoRoot) {
  const libFiles = walkFiles(
    repoRoot,
    'tools/design-reviewer/lib',
    (_rel, name) => name.endsWith('.mjs'),
  );
  return existingSorted(repoRoot, [
    'tools/design-reviewer/mcp-server.mjs',
    'tools/design-reviewer/layout-parser.mjs',
    'tools/design-reviewer/source-resolver.mjs',
    ...libFiles,
    '.agents/plugins/gitgood-lab/launch.mjs',
    '.agents/plugins/gitgood-lab/mcp_config.json',
    '.agents/plugins/gitgood-lab/plugin.json',
  ]);
}

export function collectSidecarFiles(repoRoot) {
  return existingSorted(repoRoot, [
    'tools/design-reviewer/sidecar-dispatcher.mjs',
    '.agents/plugins/gitgood-lab/sidecars/dispatcher/run.mjs',
    '.agents/plugins/gitgood-lab/sidecars/dispatcher/sidecar.json',
  ]);
}

export function computeCategorySnapshot(repoRoot, relPaths) {
  const sorted = existingSorted(repoRoot, relPaths);
  const fileHashes = {};
  const lines = [];
  for (const rel of sorted) {
    const abs = path.join(repoRoot, rel);
    let bytes;
    try {
      bytes = fs.readFileSync(abs);
    } catch {
      continue;
    }
    const hex12 = crypto.createHash('sha256').update(bytes).digest('hex').slice(0, 12);
    fileHashes[rel] = hex12;
    lines.push(`${rel}:${hex12}`);
  }
  const hash = crypto.createHash('sha256').update(lines.join('\n'), 'utf8').digest('hex').slice(0, 16);
  return { hash, fileHashes };
}

export function computeUiSnapshot(repoRoot) {
  return computeCategorySnapshot(repoRoot, collectUiFiles(repoRoot));
}

export function computeBackendSnapshot(repoRoot) {
  return computeCategorySnapshot(repoRoot, collectBackendFiles(repoRoot));
}

export function computeSidecarSnapshot(repoRoot) {
  return computeCategorySnapshot(repoRoot, collectSidecarFiles(repoRoot));
}

export function readEmbeddedUiFingerprint(distAppHtmlPath) {
  if (!distAppHtmlPath) return null;
  try {
    if (!fs.existsSync(distAppHtmlPath) || !fs.statSync(distAppHtmlPath).isFile()) {
      return null;
    }
    const html = fs.readFileSync(distAppHtmlPath, 'utf8');
    const match = /data-ui-build="([a-f0-9]{16})"/i.exec(html);
    return match ? match[1].toLowerCase() : null;
  } catch {
    return null;
  }
}

function diffFiles(baseMap, curMap) {
  const keys = new Set([...Object.keys(baseMap || {}), ...Object.keys(curMap || {})]);
  const changed = [];
  for (const k of keys) {
    if (baseMap?.[k] !== curMap?.[k]) changed.push(k);
  }
  return changed.sort();
}

function isUnsupportedActionError(err, actionName) {
  if (err?.code === 'UNSUPPORTED_ACTION') return true;
  const msg = String(err?.message || '');
  return new RegExp(`Unsupported sidecar action:\\s*${actionName}`, 'i').test(msg);
}

function createStaleSidecarError(rebuiltUi) {
  return createCodedError(
    `Running 'Git Good Lab Dispatcher' sidecar is outdated and lacks restart_mcp${rebuiltUi ? ' (UI bundle was rebuilt)' : ''}. Toggle it off/on under Plugins → Git Good Lab (customization://gitgood-lab), or run: node tools/scripts/restart-mcp.mjs`,
    'SIDECAR_STALE',
  );
}

export function createPluginStatusService({
  repoRoot,
  dispatchStore,
  appHtmlPath,
  execRunner,
  killPid,
  sleepFn,
  sidecarRespawnTimeoutMs = 15_000,
  sidecarRespawnPollMs = 200,
  serverName = 'gitgood-lab_gitgood-lab',
  onBeforeRestart = null,
} = {}) {
  const paths = getPaths(repoRoot);
  const resolvedRoot = paths.repoRoot;
  const resolvedHtmlPath = appHtmlPath || paths.distAppHtml;
  const runExec = execRunner || (async (cmd, args, opts = {}) => execFileAsync(cmd, args, { windowsHide: true, ...opts }));
  const terminatePid = killPid || ((pid) => process.kill(pid, 'SIGTERM'));
  const sleep = sleepFn || ((ms) => new Promise((resolve) => setTimeout(resolve, ms)));

  const serverBootId = crypto.randomBytes(4).toString('hex');
  const bootUi = computeUiSnapshot(resolvedRoot);
  const bootBackend = computeBackendSnapshot(resolvedRoot);
  const bootSidecar = computeSidecarSnapshot(resolvedRoot);

  function getPluginStatus({ loadedUiFingerprint = '' } = {}) {
    const curUi = computeUiSnapshot(resolvedRoot);
    const curBackend = computeBackendSnapshot(resolvedRoot);
    const curSidecar = computeSidecarSnapshot(resolvedRoot);

    const trimmedLoaded = String(loadedUiFingerprint || '').trim();
    const cleanLoaded = /^[a-f0-9]{16}$/i.test(trimmedLoaded) ? trimmedLoaded.toLowerCase() : '';
    const embeddedDistHash = readEmbeddedUiFingerprint(resolvedHtmlPath);
    const uiBuildStale = !embeddedDistHash || embeddedDistHash !== curUi.hash;
    const uiChanged = cleanLoaded
      ? cleanLoaded !== curUi.hash
      : (curUi.hash !== bootUi.hash || uiBuildStale);
    const backendChanged = curBackend.hash !== bootBackend.hash;

    const sidecarAlive = Boolean(dispatchStore?.isSidecarAlive?.());
    const sidecarStatus = sidecarAlive ? dispatchStore?.readSidecarStatus?.() : null;
    const rawSidecarFp = typeof sidecarStatus?.sidecarFingerprint === 'string'
      ? sidecarStatus.sidecarFingerprint.trim()
      : '';
    const sidecarChanged = sidecarAlive
      ? (!rawSidecarFp || rawSidecarFp !== curSidecar.hash)
      : curSidecar.hash !== bootSidecar.hash;
    const needsViewReload = uiChanged && !uiBuildStale && !backendChanged;

    let changedUiFiles = diffFiles(bootUi.fileHashes, curUi.fileHashes);
    if (uiChanged && changedUiFiles.length === 0) {
      changedUiFiles = ['tools/design-reviewer/dist/app.html'];
    }
    const changedBackendFiles = diffFiles(bootBackend.fileHashes, curBackend.fileHashes);
    let changedSidecarFiles = diffFiles(bootSidecar.fileHashes, curSidecar.fileHashes);
    if (sidecarChanged && changedSidecarFiles.length === 0) {
      changedSidecarFiles = ['tools/design-reviewer/sidecar-dispatcher.mjs'];
    }

    return {
      serverBootId,
      pending: uiChanged || backendChanged || sidecarChanged,
      uiChanged,
      uiBuildStale,
      backendChanged,
      sidecarChanged,
      needsViewReload,
      changedFiles: {
        ui: changedUiFiles,
        backend: changedBackendFiles,
        sidecar: changedSidecarFiles,
      },
      currentFingerprints: {
        ui: curUi.hash,
        backend: curBackend.hash,
        sidecar: curSidecar.hash,
      },
      bootFingerprints: {
        ui: bootUi.hash,
        backend: bootBackend.hash,
        sidecar: bootSidecar.hash,
      },
      sidecarAlive,
      checkedAt: new Date().toISOString(),
    };
  }

  async function recycleSidecar({ expectedFingerprint, rebuiltUi }) {
    const beforeStatus = dispatchStore?.readSidecarStatus?.() || null;
    let oldPid = Number(beforeStatus?.pid);
    let oldStartedAt = String(beforeStatus?.startedAt || '');

    try {
      await dispatchStore.sendSidecarRequest('restart_sidecar', { delayMs: 100 }, { timeoutMs: 4_000 });
    } catch (err) {
      if (!isUnsupportedActionError(err, 'restart_sidecar')) {
        throw err;
      }

      if (!Number.isInteger(oldPid) || oldPid <= 0) {
        const refreshed = dispatchStore?.readSidecarStatus?.() || null;
        oldPid = Number(refreshed?.pid);
        if (!oldStartedAt) oldStartedAt = String(refreshed?.startedAt || '');
      }

      if (
        !Number.isInteger(oldPid) ||
        oldPid <= 0 ||
        oldPid === process.pid ||
        !dispatchStore?.isSidecarAlive?.()
      ) {
        throw createStaleSidecarError(rebuiltUi);
      }

      try {
        terminatePid(oldPid);
      } catch (killErr) {
        if (killErr?.code !== 'ESRCH') {
          throw createStaleSidecarError(rebuiltUi);
        }
      }
    }

    const deadline = Date.now() + sidecarRespawnTimeoutMs;
    while (Date.now() < deadline) {
      await sleep(sidecarRespawnPollMs);
      if (!dispatchStore?.isSidecarAlive?.()) continue;
      const nextStatus = dispatchStore?.readSidecarStatus?.();
      if (!nextStatus) continue;

      const nextPid = Number(nextStatus.pid);
      const nextStartedAt = String(nextStatus.startedAt || '');
      const nextFp = typeof nextStatus.sidecarFingerprint === 'string'
        ? nextStatus.sidecarFingerprint.trim()
        : '';

      const hasOldPid = Number.isInteger(oldPid) && oldPid > 0;
      const pidChanged = Number.isInteger(nextPid) && nextPid > 0 && hasOldPid && nextPid !== oldPid;
      const startedAtChanged = Boolean(nextStartedAt) && Boolean(oldStartedAt) && nextStartedAt !== oldStartedAt;
      const isNewInstance = pidChanged || startedAtChanged || (!hasOldPid && !oldStartedAt);
      const fpMatches = Boolean(nextFp) && (nextFp === expectedFingerprint || nextFp === computeSidecarSnapshot(resolvedRoot).hash);

      if (isNewInstance && fpMatches) {
        return {
          recycled: true,
          previousPid: hasOldPid ? oldPid : null,
          newPid: Number.isInteger(nextPid) ? nextPid : null,
        };
      }
    }

    throw createCodedError(
      `Recycled outdated 'Git Good Lab Dispatcher' sidecar${rebuiltUi ? ' (UI bundle was rebuilt)' : ''}, but it did not respawn within ${Math.max(1, Math.round(sidecarRespawnTimeoutMs / 1000))}s. Toggle it off/on under Plugins → Git Good Lab (customization://gitgood-lab), or run: node tools/scripts/restart-mcp.mjs`,
      'SIDECAR_RESPAWN_TIMEOUT',
    );
  }

  async function restartPlugin({ forceRebuild = false } = {}) {
    const status = getPluginStatus();
    if (!dispatchStore?.isSidecarAlive?.()) {
      throw createCodedError(
        "Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab (customization://gitgood-lab) for 1-click restart, or run: node tools/scripts/restart-mcp.mjs",
        'SIDECAR_OFFLINE',
      );
    }

    let rebuiltUi = false;
    if (status.uiBuildStale || Boolean(forceRebuild)) {
      const buildScript = path.join(resolvedRoot, 'tools', 'design-reviewer', 'scripts', 'build-app.mjs');
      try {
        await runExec(process.execPath, [buildScript], {
          cwd: resolvedRoot,
          timeout: 30_000,
          maxBuffer: 2 * 1024 * 1024,
        });
        rebuiltUi = true;
      } catch (err) {
        const detail =
          err?.stderr?.toString?.().trim() ||
          err?.stdout?.toString?.().trim() ||
          err?.message ||
          String(err);
        throw createCodedError(`UI bundle build failed before restart: ${detail}`, 'BUILD_FAILED');
      }
    }

    let sidecarRecycled = false;
    if (status.sidecarChanged) {
      await recycleSidecar({ expectedFingerprint: status.currentFingerprints.sidecar, rebuiltUi });
      sidecarRecycled = true;
    }

    await Promise.resolve(onBeforeRestart?.({ reason: 'plugin_restarting' })).catch(() => {});

    let ipcRes;
    try {
      ipcRes = await dispatchStore.sendSidecarRequest(
        'restart_mcp',
        { serverName, delayMs: 200 },
        { timeoutMs: 8_000 },
      );
    } catch (err) {
      if (isUnsupportedActionError(err, 'restart_mcp')) {
        if (!sidecarRecycled) {
          await recycleSidecar({ expectedFingerprint: status.currentFingerprints.sidecar, rebuiltUi });
          sidecarRecycled = true;
          try {
            ipcRes = await dispatchStore.sendSidecarRequest(
              'restart_mcp',
              { serverName, delayMs: 200 },
              { timeoutMs: 8_000 },
            );
          } catch (retryErr) {
            if (isUnsupportedActionError(retryErr, 'restart_mcp')) {
              throw createStaleSidecarError(rebuiltUi);
            }
            throw retryErr;
          }
        } else {
          throw createStaleSidecarError(rebuiltUi);
        }
      } else {
        throw err;
      }
    }

    return {
      ok: true,
      restarting: true,
      previousBootId: serverBootId,
      rebuiltUi,
      sidecarRecycled,
      uiChanged: Boolean(status.uiChanged || rebuiltUi),
      sidecarChanged: sidecarRecycled ? false : status.sidecarChanged,
      serverName: ipcRes?.serverName || serverName,
      alreadyRunning: Boolean(ipcRes?.alreadyRunning),
    };
  }

  return {
    serverBootId,
    getPluginStatus,
    restartPlugin,
  };
}
