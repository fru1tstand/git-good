const REDACT_KEY_RE = /dataUrl|annotatedPngs|prompt|token|csrf|secret|password/i;
const MAX_ARG_STRING_LEN = 120;
const MAX_ARGS_JSON_LEN = 300;
const MAX_DETAILS_LEN = 240;
const TOOL_ERROR_TTL_MS = 10_000;

function sanitizeValue(value, depth = 0) {
  if (value === null || value === undefined) return value;
  if (typeof value === 'string') {
    if (value.length <= MAX_ARG_STRING_LEN) return value;
    return `${value.slice(0, MAX_ARG_STRING_LEN)}… [len=${value.length}]`;
  }
  if (typeof value === 'number' || typeof value === 'boolean') return value;
  if (depth >= 3) return '[nested]';
  if (Array.isArray(value)) {
    const items = value.slice(0, 10).map((item) => sanitizeValue(item, depth + 1));
    if (value.length > 10) items.push(`… (+${value.length - 10} more)`);
    return items;
  }
  if (typeof value === 'object') {
    const out = {};
    const keys = Object.keys(value).slice(0, 16);
    for (const key of keys) {
      const val = value[key];
      if (REDACT_KEY_RE.test(key)) {
        out[key] = typeof val === 'string' ? `[redacted len=${val.length}]` : '[redacted]';
      } else {
        out[key] = sanitizeValue(val, depth + 1);
      }
    }
    const extra = Object.keys(value).length - keys.length;
    if (extra > 0) out._extraKeys = `+${extra}`;
    return out;
  }
  return String(value);
}

export function sanitizeToolArgs(args) {
  if (!args || typeof args !== 'object') return null;
  try {
    const sanitized = sanitizeValue(args, 0);
    if (!Array.isArray(sanitized) && Object.keys(sanitized).length === 0) return null;
    const json = JSON.stringify(sanitized);
    if (!json || json === '{}') return null;
    if (json.length <= MAX_ARGS_JSON_LEN) return json;
    return `${json.slice(0, MAX_ARGS_JSON_LEN - 1)}…`;
  } catch {
    return null;
  }
}

export function summarizeErrorDetails(details) {
  if (details === null || details === undefined) return null;
  if (typeof details === 'string') {
    const trimmed = details.trim();
    if (!trimmed) return null;
    return trimmed.length <= MAX_DETAILS_LEN ? trimmed : `${trimmed.slice(0, MAX_DETAILS_LEN - 1)}…`;
  }
  try {
    const sanitized = sanitizeValue(details, 0);
    const json = JSON.stringify(sanitized);
    if (!json || json === '{}') return null;
    return json.length <= MAX_DETAILS_LEN ? json : `${json.slice(0, MAX_DETAILS_LEN - 1)}…`;
  } catch {
    return null;
  }
}

export function formatBannerErrorComment(context = {}) {
  const lines = [`[Plugin Error] ${String(context.message || 'Unknown error').trim()}`, '', 'Context:'];
  if (context.action || context.tool || context.errorCode) {
    const targetLabel = context.action && context.tool
      ? `${context.action} / ${context.tool}`
      : (context.action || context.tool || '(unknown)');
    const codePart = context.errorCode ? ` (code=${context.errorCode})` : '';
    lines.push(`- Action / Tool: ${targetLabel}${codePart}`);
  }
  if (context.toolArgs) lines.push(`- Args: ${context.toolArgs}`);
  if (context.device) lines.push(`- Device: ${context.device}`);
  if (context.stateSummary) lines.push(`- State: ${context.stateSummary}`);
  if (context.details) lines.push(`- Details: ${context.details}`);
  if (context.timestamp) lines.push(`- Captured: ${context.timestamp}`);
  return lines.join('\n');
}

function buildRuntimeSnapshot(state) {
  const devices = Array.isArray(state?.devices) ? state.devices : [];
  const selectedSerial = state?.selectedDevice || '';
  const dev = devices.find((d) => d.serial === selectedSerial);
  const device = selectedSerial
    ? `${dev?.model || selectedSerial} (${selectedSerial}, ${dev?.state === 'device' ? 'online' : (dev?.state || 'offline')})`
    : 'none (no device selected)';

  const live = state?.liveMeta || {};
  const mirrorStr = `${live.backend || 'none'}/${live.mode || 'none'}/${live.state || 'idle'}`;
  const clockStr = state?.lastTimeMachine?.pinnedClockDate ? `pinned:${state.lastTimeMachine.pinnedClockDate}` : 'real';
  const sidecarStr = state?.dispatch?.sidecar?.alive ? 'on' : 'off';
  const routeStr = state?.selectedRoute || 'none';
  const modelStr = state?.dispatch?.prefs?.selectedModelId || 'none';
  const bootStr = state?.pluginStatus?.serverBootId || 'unknown';
  const winW = typeof window !== 'undefined' && Number.isFinite(window.innerWidth) ? window.innerWidth : 1280;
  const layoutStr = winW < 960 ? 'compact' : winW < 1280 ? 'medium' : 'wide';

  const stateSummary = [
    `view=${state?.viewMode || 'live'}`,
    `mirror=${mirrorStr}`,
    `route=${routeStr}`,
    `clock=${clockStr}`,
    `sidecar=${sidecarStr}`,
    `model=${modelStr}`,
    `layout=${layoutStr}`,
    `boot=${bootStr}`,
  ].join(' · ');

  return { device, stateSummary };
}

export function initStatusBanner(ctx) {
  const { state, el, showToast } = ctx;
  let lastToolError = null;
  let activeBannerContext = null;

  function recordToolError({ tool, args, code, details, message } = {}) {
    lastToolError = {
      tool: tool || null,
      args: sanitizeToolArgs(args),
      code: code || null,
      details: summarizeErrorDetails(details),
      message: String(message || '').trim(),
      recordedAt: Date.now(),
    };
  }

  function showBanner(msg, kind = '', meta = null) {
    const full = String(msg ?? '');
    const isError = kind === 'error' && Boolean(full.trim());
    if (el.statusBannerText) el.statusBannerText.textContent = full;

    if (isError) {
      const canMergeToolError = Boolean(
        !meta?.tool &&
        lastToolError &&
        Date.now() - lastToolError.recordedAt <= TOOL_ERROR_TTL_MS &&
        (meta?.fromToolError || (lastToolError.message && full.includes(lastToolError.message))),
      );
      const matched = canMergeToolError ? lastToolError : null;
      const runtime = buildRuntimeSnapshot(state);
      activeBannerContext = {
        message: full,
        action: meta?.action || null,
        tool: meta?.tool || matched?.tool || null,
        toolArgs: meta?.toolArgs !== undefined ? sanitizeToolArgs(meta.toolArgs) : (matched?.args || null),
        errorCode: meta?.errorCode || matched?.code || null,
        details: meta?.details !== undefined ? summarizeErrorDetails(meta.details) : (matched?.details || null),
        triggerEl: meta?.triggerEl || null,
        triggerDomId: meta?.triggerDomId || null,
        device: runtime.device,
        stateSummary: runtime.stateSummary,
        timestamp: new Date().toISOString(),
        added: false,
      };
      if (el.statusBanner) {
        el.statusBanner.className = 'status-banner error commentable';
        el.statusBanner.setAttribute?.('tabindex', '0');
        el.statusBanner.setAttribute?.('title', 'Click to add error + background context as a plugin comment');
      }
      if (el.statusBannerCommentHint) {
        el.statusBannerCommentHint.textContent = 'Click to add comment';
        el.statusBannerCommentHint.className = 'status-banner-comment-hint';
      }
      return;
    }

    activeBannerContext = null;
    if (el.statusBanner) {
      el.statusBanner.className = `status-banner ${kind}`.trim();
      el.statusBanner.removeAttribute?.('tabindex');
      el.statusBanner.setAttribute?.('title', full);
    }
    if (el.statusBannerCommentHint) {
      el.statusBannerCommentHint.className = 'status-banner-comment-hint hidden';
    }
  }

  function hideBanner() {
    activeBannerContext = null;
    el.statusBanner?.classList?.add('hidden');
  }

  async function addBannerErrorComment() {
    if (!activeBannerContext || activeBannerContext.added) return null;
    activeBannerContext.added = true;

    const doc = typeof document !== 'undefined' ? document : null;
    const triggerNode =
      activeBannerContext.triggerEl ||
      (activeBannerContext.triggerDomId && doc?.getElementById?.(activeBannerContext.triggerDomId)) ||
      el.statusBanner;

    const resolvedTarget = ctx.buildPluginTargetMeta?.(triggerNode) || {
      designId: 'plugin:#statusBanner',
      testTag: '#statusBanner',
      ancestorTags: ['appShell'],
      component: 'div',
      label: 'Status Banner',
      bounds: { left: 0, top: 0, right: 1, bottom: 1, width: 1, height: 1 },
      routeName: 'Plugin · Status Banner',
      pluginMeta: {
        selector: '#statusBanner',
        domId: 'statusBanner',
        domTag: 'div',
        panel: 'Plugin · Status Banner',
      },
    };

    const comment = {
      uid: `c_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      targetScope: 'plugin',
      snapshotId: null,
      routeName: resolvedTarget.routeName,
      designId: resolvedTarget.designId,
      testTag: resolvedTarget.testTag || null,
      ancestorTags: Array.isArray(resolvedTarget.ancestorTags) ? [...resolvedTarget.ancestorTags] : [],
      component: resolvedTarget.component || 'element',
      label: resolvedTarget.label || resolvedTarget.designId,
      textSnippet: activeBannerContext.message.slice(0, 120),
      bounds: resolvedTarget.bounds || null,
      pluginMeta: resolvedTarget.pluginMeta || null,
      text: formatBannerErrorComment(activeBannerContext),
      createdAt: activeBannerContext.timestamp,
    };

    el.statusBanner?.classList?.remove('commentable');
    if (el.statusBannerCommentHint) {
      el.statusBannerCommentHint.textContent = 'Added to feedback ✓';
      el.statusBannerCommentHint.className = 'status-banner-comment-hint added';
    }
    await ctx.addPluginComment?.(comment);
    showToast?.('Error added as plugin comment', 'ok');
    return comment;
  }

  el.statusBannerClose?.addEventListener?.('click', (e) => {
    e?.stopPropagation?.();
    hideBanner();
  });
  el.statusBanner?.addEventListener?.('click', () => {
    void addBannerErrorComment();
  });
  el.statusBanner?.addEventListener?.('keydown', (e) => {
    if (e?.key === 'Enter' || e?.key === ' ') {
      e?.preventDefault?.();
      void addBannerErrorComment();
    }
  });

  ctx.showBanner = showBanner;
  ctx.hideBanner = hideBanner;
  ctx.recordToolError = recordToolError;
  ctx.addBannerErrorComment = addBannerErrorComment;
}
