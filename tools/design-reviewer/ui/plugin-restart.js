const POLL_INTERVAL_MS = 60_000;
const FOCUS_THROTTLE_MS = 5_000;
const REBOOT_INITIAL_DELAY_MS = 700;
const REBOOT_POLL_INTERVAL_MS = 750;
const REBOOT_MAX_POLLS = 16;

function basename(relPath) {
  const parts = String(relPath || '').split('/');
  return parts[parts.length - 1] || relPath;
}

export function initPluginRestart(ctx) {
  const { state, el, callTool, showToast, showBanner } = ctx;
  let lastCheckedAt = 0;

  function getLoadedUiFingerprint() {
    return String(el.appShell?.dataset?.uiBuild || '').trim();
  }

  function buildRestartTooltip(ps) {
    if (ps.restarting) return 'Restarting Git Good Lab MCP server…';
    if (!ps.pending) return 'Plugin up to date — click to force rebuild & restart';

    const sections = [];
    const uiFiles = ps.changedFiles?.ui || [];
    const backendFiles = ps.changedFiles?.backend || [];
    const sidecarFiles = ps.changedFiles?.sidecar || [];

    if (ps.uiChanged || ps.uiBuildStale || uiFiles.length > 0) {
      const names = uiFiles.slice(0, 4).map(basename).join(', ');
      const suffix = uiFiles.length > 4 ? ` +${uiFiles.length - 4}` : '';
      sections.push(`UI${names ? `: ${names}${suffix}` : ' (build stale)'}`);
    }
    if (ps.backendChanged || backendFiles.length > 0) {
      const names = backendFiles.slice(0, 4).map(basename).join(', ');
      const suffix = backendFiles.length > 4 ? ` +${backendFiles.length - 4}` : '';
      sections.push(`Backend${names ? `: ${names}${suffix}` : ''}`);
    }
    if (ps.sidecarChanged || sidecarFiles.length > 0) {
      const names = sidecarFiles.slice(0, 3).map(basename).join(', ');
      sections.push(`Sidecar${names ? `: ${names}` : ''}`);
    }

    const hints = ['Click to rebuild & restart Git Good Lab'];
    if (ps.needsViewReload) hints.push('View reload needed (close & reopen tab)');
    if (ps.sidecarChanged) hints.push('Sidecar changed — click Restart Plugin to auto-recycle sidecar & MCP server');

    return `${sections.join(' | ') || 'Pending plugin changes'}\n${hints.join(' · ')}`;
  }

  function renderRestartButton() {
    const btn = el.restartPluginBtn;
    if (!btn) return;
    const ps = state.pluginStatus || {};
    const restarting = Boolean(ps.restarting);
    const pending = Boolean(ps.pending);

    btn.disabled = restarting;
    btn.classList.toggle('restarting', restarting);
    btn.classList.toggle('pending', pending && !restarting);

    const fullLabel = btn.querySelector('.btn-label-full');
    const shortLabel = btn.querySelector('.btn-label-short');
    if (fullLabel) fullLabel.textContent = restarting ? 'Restarting…' : 'Restart Plugin';
    if (shortLabel) shortLabel.textContent = restarting ? '…' : 'Restart';
    btn.title = buildRestartTooltip(ps);
  }

  function applyPluginStatus(status) {
    if (!status || typeof status !== 'object') return;
    const restarting = Boolean(state.pluginStatus?.restarting);
    state.pluginStatus = {
      ...state.pluginStatus,
      ...status,
      restarting,
    };
    renderRestartButton();
  }

  async function checkPluginStatus({ force = false } = {}) {
    if (!state.connected || state.pluginStatus?.restarting) return null;
    const now = Date.now();
    if (!force && now - lastCheckedAt < FOCUS_THROTTLE_MS) return state.pluginStatus;
    lastCheckedAt = now;
    try {
      const status = await callTool(
        'get_plugin_status',
        { loadedUiFingerprint: getLoadedUiFingerprint() },
        { silentErrorBanner: true },
      );
      applyPluginStatus(status);
      return status;
    } catch {
      return null;
    }
  }

  el.restartPluginBtn?.addEventListener('click', async () => {
    if (state.pluginStatus?.restarting) return;

    const hadUiChange = Boolean(state.pluginStatus?.uiChanged || state.pluginStatus?.uiBuildStale);
    const hadSidecarChange = Boolean(state.pluginStatus?.sidecarChanged);

    state.pluginStatus.restarting = true;
    renderRestartButton();
    await ctx.liveMirror?.suspendForRestart?.();

    let restartRes = null;
    try {
      restartRes = await callTool('restart_plugin', {}, { silentErrorBanner: true, timeout: 65_000 });
    } catch (err) {
      state.pluginStatus.restarting = false;
      renderRestartButton();
      await ctx.liveMirror?.resumeAfterRestart?.({ force: true });
      showBanner(`Restart Plugin failed: ${err.message}`, 'error', {
        action: 'Restart Plugin',
        triggerEl: el.restartPluginBtn,
      });
      return;
    }

    const previousBootId = restartRes?.previousBootId || state.pluginStatus?.serverBootId || '';
    const uiChangedDuringRestart = hadUiChange || Boolean(restartRes?.uiChanged || restartRes?.rebuiltUi);

    await new Promise((r) => setTimeout(r, REBOOT_INITIAL_DELAY_MS));

    let reconnectedSession = null;
    for (let attempt = 0; attempt < REBOOT_MAX_POLLS; attempt += 1) {
      try {
        const session = await callTool(
          'get_session_state',
          { loadedUiFingerprint: getLoadedUiFingerprint() },
          { silentErrorBanner: true },
        );
        const nextBootId = session?.pluginStatus?.serverBootId || '';
        if (nextBootId && nextBootId !== previousBootId) {
          reconnectedSession = session;
          break;
        }
      } catch {
        // Expected briefly while MCP server process restarts
      }
      await new Promise((r) => setTimeout(r, REBOOT_POLL_INTERVAL_MS));
    }

    if (!reconnectedSession) {
      state.pluginStatus.restarting = false;
      renderRestartButton();
      await ctx.liveMirror?.resumeAfterRestart?.({ force: true });
      void checkPluginStatus({ force: true });
      showBanner(
        'Plugin restart timed out waiting for new server instance — check Plugins → Git Good Lab or run node tools/scripts/restart-mcp.mjs.',
        'error',
        { action: 'Restart Plugin', triggerEl: el.restartPluginBtn },
      );
      return;
    }

    state.pluginStatus.restarting = false;
    await ctx.refreshSession?.(reconnectedSession, { forceMirrorReconnect: true });
    ctx.renderAll?.();

    const sidecarRecycled = Boolean(restartRes?.sidecarRecycled);
    const sidecarStillChanged = Boolean(state.pluginStatus?.sidecarChanged) || (!sidecarRecycled && (hadSidecarChange || Boolean(restartRes?.sidecarChanged)));

    if (uiChangedDuringRestart || state.pluginStatus?.uiChanged || state.pluginStatus?.needsViewReload) {
      const prefix = sidecarRecycled ? 'Sidecar recycled, plugin restarted & UI rebuilt' : 'Plugin restarted & UI rebuilt';
      showBanner(`${prefix} — close & reopen the Git Good Lab tab to load updated UI.`, 'ok');
      showToast(sidecarRecycled ? 'Sidecar recycled & restarted · reopen tab' : 'Plugin restarted · reopen tab for updated UI', 'ok');
    } else if (sidecarStillChanged) {
      showBanner(
        "MCP server restarted. Sidecar changed — toggle 'Git Good Lab Dispatcher' off/on under Plugins → Git Good Lab.",
        'ok',
      );
    } else if (sidecarRecycled) {
      showToast('Sidecar recycled & plugin restarted', 'ok');
    } else {
      showToast('Plugin restarted & reconnected', 'ok');
    }
  });

  setInterval(() => {
    if (document.visibilityState === 'visible' && state.connected && !state.pluginStatus?.restarting) {
      void checkPluginStatus();
    }
  }, POLL_INTERVAL_MS);

  window.addEventListener('focus', () => {
    if (state.connected && !state.pluginStatus?.restarting) {
      void checkPluginStatus();
    }
  });

  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && state.connected && !state.pluginStatus?.restarting) {
      void checkPluginStatus();
    }
  });

  ctx.getLoadedUiFingerprint = getLoadedUiFingerprint;
  ctx.applyPluginStatus = applyPluginStatus;
  ctx.renderRestartButton = renderRestartButton;
  ctx.checkPluginStatus = checkPluginStatus;
}
