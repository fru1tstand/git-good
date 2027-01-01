const AUTO_MIRROR_COMMENT_UID = 'plugin_auto_live_mirror_error';
const AUTO_MIRROR_DEFAULT_TEXT_RE = /^\[Auto-logged live mirror issue ×\d+\] .+ See \.design-review\/live-mirror\.log for the full server\+client timeline\.$/;

export function initFeedbackDrawer(ctx) {
  const {
    app, state, el, escapeHtml, formatTime, showToast, showBanner, copyTextToClipboard,
    callTool, hasOnlineDevice, openConfirmModal, ensureSnapshotImage,
  } = ctx;

  let mirrorIssueCount = 0;
  let lastMirrorSig = '';
  let dismissedMirrorSig = '';
  let lastMirrorPersistAt = 0;
  let autoMirrorBaseText = '';

  function reportMirrorIssue({ reason, backend, mode, detail } = {}) {
    if (state.dispatching) return;
    const cleanDetail = String(detail || reason || 'Live mirror error').trim();
    const sig = `${reason || ''}|${backend || ''}|${mode || ''}|${cleanDetail.slice(0, 80)}`;
    if (dismissedMirrorSig && dismissedMirrorSig === sig) return;

    mirrorIssueCount += 1;
    lastMirrorSig = sig;
    const text = `[Auto-logged live mirror issue ×${mirrorIssueCount}] ${cleanDetail} (backend=${backend || 'unknown'}, mode=${mode || 'unknown'}). See .design-review/live-mirror.log for the full server+client timeline.`;
    autoMirrorBaseText = text;
    const existingIdx = state.comments.findIndex((c) => c.uid === AUTO_MIRROR_COMMENT_UID);
    const nowIso = new Date().toISOString();
    const comment = {
      uid: AUTO_MIRROR_COMMENT_UID,
      targetScope: 'plugin',
      routeName: 'Plugin · Stage',
      designId: 'plugin:#metaLiveText',
      testTag: '#metaLiveText',
      label: 'Live Mirror Diagnostics (auto-logged)',
      text,
      createdAt: existingIdx >= 0 ? (state.comments[existingIdx].createdAt || nowIso) : nowIso,
      updatedAt: nowIso,
      pluginMeta: {
        selector: '#metaLiveText',
        domId: 'metaLiveText',
        domTag: 'span',
        panel: 'Plugin · Stage',
      },
    };
    if (existingIdx >= 0) {
      state.comments[existingIdx] = comment;
    } else {
      state.comments.push(comment);
    }
    renderDrawer();

    const now = Date.now();
    if (mirrorIssueCount === 1 || now - lastMirrorPersistAt >= 3000) {
      lastMirrorPersistAt = now;
      void callTool('save_draft_comment', { comment }, { silentErrorBanner: true }).catch(() => {});
    }
  }

  function clearAutoMirrorIssue() {
    const idx = state.comments.findIndex((c) => c.uid === AUTO_MIRROR_COMMENT_UID);
    if (idx === -1) return false;
    const existing = state.comments[idx];
    const isUnedited = autoMirrorBaseText
      ? existing.text === autoMirrorBaseText
      : AUTO_MIRROR_DEFAULT_TEXT_RE.test(String(existing.text || ''));
    if (!isUnedited) return false;

    state.comments.splice(idx, 1);
    mirrorIssueCount = 0;
    lastMirrorSig = '';
    dismissedMirrorSig = '';
    autoMirrorBaseText = '';
    void callTool('delete_draft_comment', { uid: AUTO_MIRROR_COMMENT_UID }, { silentErrorBanner: true }).catch(() => {});
    renderDrawer();
    return true;
  }

  async function addPluginComment(comment) {
    if (!comment || typeof comment !== 'object') return null;
    state.comments.push(comment);
    renderDrawer();
    try {
      await callTool('save_draft_comment', { comment }, { silentErrorBanner: true });
    } catch (err) {
      showToast(`Plugin comment kept in view; failed to persist: ${err?.message || err}`, 'error');
    }
    return comment;
  }

  function deleteSnapshot(snapshotId) {
    if (!snapshotId) return;
    state.snapshots = state.snapshots.filter((s) => s.id !== snapshotId);
    state.comments = state.comments.filter((c) => c.snapshotId !== snapshotId);
    state.imageCache.delete(snapshotId);
    void callTool('delete_draft_snapshot', { snapshotId }, { silentErrorBanner: true }).catch(() => {});
    if (state.activeSnapshotId === snapshotId) {
      if (hasOnlineDevice()) {
        ctx.enterLiveMode?.();
        return;
      }
      ctx.closePopover?.({ skipReturnToLive: true });
      state.selectedBounds = null;
      state.hoverTarget = null;
      const nextId = state.snapshots[0]?.id || null;
      state.activeSnapshotId = nextId;
      if (!nextId) {
        state.viewMode = 'live';
      } else {
        void ctx.ensureSnapshotAssets?.(nextId, { includeNodes: true }).then(() => {
          if (state.viewMode === 'snapshot' && state.activeSnapshotId === nextId) {
            ctx.renderStage?.();
            ctx.renderOverlays?.();
          }
        }).catch(() => {});
      }
    }
    ctx.renderAll();
  }

  function deleteComment(uid, snapshotId) {
    if (uid === AUTO_MIRROR_COMMENT_UID && lastMirrorSig) {
      dismissedMirrorSig = lastMirrorSig;
      mirrorIssueCount = 0;
    }
    state.comments = state.comments.filter((c) => c.uid !== uid);
    void callTool('delete_draft_comment', { uid }, { silentErrorBanner: true }).catch(() => {});
    // Drop snapshot from batch if it no longer has any comments
    if (snapshotId && !state.comments.some((c) => c.snapshotId === snapshotId)) {
      state.snapshots = state.snapshots.filter((s) => s.id !== snapshotId);
      state.imageCache.delete(snapshotId);
      if (state.activeSnapshotId === snapshotId) {
        if (hasOnlineDevice()) {
          ctx.enterLiveMode?.();
          return;
        }
        state.activeSnapshotId = state.snapshots[0]?.id || null;
        if (!state.activeSnapshotId) state.viewMode = 'live';
      }
    }
    ctx.renderAll();
  }

  function canDirectLaunch() {
    const caps = app.getHostCapabilities?.() || {};
    return Boolean(state.dispatch.sidecar?.alive || state.spawnCapabilities?.cliAvailable || caps.message);
  }

  function buildScopeJobs() {
    const appComments = state.comments.filter((c) => (c.targetScope || 'app') !== 'plugin').map((c) => ({ ...c }));
    const pluginComments = state.comments.filter((c) => c.targetScope === 'plugin').map((c) => ({ ...c }));
    const jobs = [];
    if (appComments.length > 0) {
      jobs.push({
        scope: 'app',
        label: 'App',
        comments: appComments,
        tags: ['gitgood-lab', 'iterate-feedback', 'swarm-harder'],
      });
    }
    if (pluginComments.length > 0) {
      jobs.push({
        scope: 'plugin',
        label: 'Plugin',
        comments: pluginComments,
        tags: ['gitgood-lab', 'plugin-feedback', 'swarm-harder'],
      });
    }
    return jobs;
  }

  function getLiveSlotState() {
    const isLive = state.viewMode === 'live';
    const isRestarting = isLive && state.liveMeta.state === 'restarting';
    const isResyncing = isLive && (
      state.liveMeta.state === 'resyncing' ||
      state.liveMeta.state === 'reconnecting' ||
      isRestarting
    );
    const title = isRestarting
      ? 'Restarting Git Good Lab plugin…'
      : isLive
        ? 'Click to resync live device mirror'
        : 'Return to live device mirror (Esc)';
    const statusHtml = isRestarting
      ? '<span class="live-dot" aria-hidden="true"></span>RESTARTING…'
      : isResyncing
        ? '<span class="live-dot" aria-hidden="true"></span>RESYNCING…'
        : isLive
          ? '<span class="live-dot" aria-hidden="true"></span>LIVE'
          : 'Back to Live ↩';
    return { isLive, isResyncing, title, statusHtml };
  }

  function syncLiveSlotStatus() {
    const card = el.liveDeviceSlot?.querySelector('#drawerLiveCard');
    if (!card) return;
    const { isLive, isResyncing, title, statusHtml } = getLiveSlotState();
    card.classList.toggle('active', isLive);
    card.classList.toggle('resyncing', isResyncing);
    card.title = title;
    const statusEl = card.querySelector('.live-card-status');
    if (statusEl) statusEl.innerHTML = statusHtml;
  }

  function renderLiveSlot() {
    if (!el.liveDeviceSlot) return;
    if (!hasOnlineDevice()) {
      el.liveDeviceSlot.innerHTML = '';
      el.liveDeviceSlot.classList.add('hidden');
      return;
    }
    el.liveDeviceSlot.classList.remove('hidden');
    const { isLive, isResyncing, title, statusHtml } = getLiveSlotState();
    const dev = state.devices.find((d) => d.serial === state.selectedDevice);
    const deviceLabel = dev?.model || state.selectedDevice || 'Connected device';
    el.liveDeviceSlot.innerHTML = `
      <button type="button" id="drawerLiveCard" class="live-card-btn ${isLive ? 'active' : ''} ${isResyncing ? 'resyncing' : ''}" title="${title}">
        <span class="live-card-icon" aria-hidden="true">▶</span>
        <span class="live-card-info">
          <span class="snap-route">Live Device</span>
          <span class="snap-time">${escapeHtml(deviceLabel)}</span>
        </span>
        <span class="live-card-status">${statusHtml}</span>
      </button>
    `;
    el.liveDeviceSlot.querySelector('#drawerLiveCard')?.addEventListener('click', () => {
      if (state.viewMode === 'live') {
        ctx.liveMirror?.resync({ reason: 'manual', forceDeviceHub: true });
      } else {
        ctx.enterLiveMode?.();
      }
    });
  }

  function openAppNoteEditPopover(c) {
    ctx.openPopover?.([{
      targetScope: 'app',
      snapshotId: c.snapshotId ?? null,
      designId: c.designId,
      testTag: c.testTag,
      ancestorTags: c.ancestorTags || [],
      component: c.component,
      label: c.label,
      textSnippet: c.textSnippet || '',
      bounds: c.bounds,
      routeName: c.routeName,
      noteGroupId: c.noteGroupId || null,
      noteGroupTitle: c.noteGroupTitle || null,
      noteKind: c.noteKind || null,
    }], Math.max(12, window.innerWidth / 2 - 165), 110, c.uid, c.text);
  }

  async function queueFitnotesImportNotes({
    sourceAction = 'FitNotes Import',
    backupName = '',
    dateLabel = '',
    windowStartDate = null,
    windowEndDate = null,
    requestedWorkoutCount = null,
    importedWorkoutCount = null,
    droppedItems = [],
    droppedExercises = [],
    droppedSetCount = 0,
    importedSummary = '',
  } = {}) {
    const normalizedItems = Array.isArray(droppedItems) && droppedItems.length > 0
      ? droppedItems
          .filter((item) => item && String(item.name || '').trim())
          .map((item) => ({
            name: String(item.name).trim(),
            category: item.category ? String(item.category).trim() : null,
            setCount: Number(item.setCount || 0),
            workoutCount: Number(item.workoutCount || 0),
            reason: typeof item.reason === 'string' && item.reason.trim() ? item.reason.trim() : 'unmatched',
          }))
      : (Array.isArray(droppedExercises) ? droppedExercises : [])
          .map((name) => String(name || '').trim())
          .filter(Boolean)
          .map((name) => ({ name, category: null, setCount: 0, workoutCount: 0, reason: 'unmatched' }));

    if (normalizedItems.length === 0) return null;

    const windowRange = windowStartDate && windowEndDate
      ? (windowStartDate === windowEndDate ? windowEndDate : `${windowStartDate}..${windowEndDate}`)
      : (dateLabel || 'Recent');
    const countNum = Number(requestedWorkoutCount || importedWorkoutCount || 0);
    const windowLabel = countNum > 0
      ? `${countNum} workout${countNum === 1 ? '' : 's'} · ${windowRange}`
      : windowRange;

    const noteGroupId = `fitnotes_${Date.now()}_${Math.random().toString(16).slice(2, 6)}`;
    const noteGroupTitle = `${sourceAction} (${windowLabel})`;

    const bulletLines = normalizedItems.map((item) => {
      const catPart = item.category ? ` [${item.category}]` : '';
      const metricsParts = [];
      if (item.setCount > 0) metricsParts.push(`${item.setCount} set${item.setCount === 1 ? '' : 's'}`);
      if (item.workoutCount > 0) metricsParts.push(`across ${item.workoutCount} workout${item.workoutCount === 1 ? '' : 's'}`);
      const metricsStr = metricsParts.length > 0 ? ` — ${metricsParts.join(' ')}` : '';
      return `- ${item.name}${catPart}${metricsStr} (${item.reason})`;
    });

    const headerContext = [backupName, windowLabel].filter(Boolean).join(' · ');
    const text = [
      `Fix FitNotes exercise mapping / default_catalog.json synonyms for dropped exercises from ${sourceAction}${headerContext ? ` (${headerContext})` : ''}:`,
      ...bulletLines,
    ].join('\n');

    const comment = {
      uid: `c_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      targetScope: 'app',
      snapshotId: null,
      routeName: 'FitNotesImportWizard',
      designId: 'fitnotes_exercise_mapping',
      testTag: null,
      ancestorTags: [],
      component: 'FitNotesImport',
      label: noteGroupTitle,
      textSnippet: importedSummary || `${normalizedItems.length} dropped exercise(s)` + (droppedSetCount > 0 ? ` (${droppedSetCount} sets)` : ''),
      bounds: null,
      noteGroupId,
      noteGroupTitle,
      noteKind: 'fitnotes_import',
      text,
      createdAt: new Date().toISOString(),
    };

    state.comments.push(comment);
    renderDrawer();
    try {
      await callTool('save_draft_comment', { comment }, { silentErrorBanner: true });
    } catch (err) {
      showBanner(`Warning: FitNotes note kept in view but failed to persist to disk: ${err.message}`, 'error');
    }
    return comment;
  }

  function createCommentCard(c, globalNum, { isPlugin = false, hideRoute = false, snapRoute = '', hideScopePill = false } = {}) {
    const card = document.createElement('div');
    card.className = 'comment-card';
    const boundsLine = c.bounds
      ? `[${c.bounds.left},${c.bounds.top}][${c.bounds.right},${c.bounds.bottom}]`
      : '';
    const scopePillHtml = hideScopePill
      ? ''
      : `<span class="scope-pill ${isPlugin ? 'scope-plugin' : 'scope-app'}">${isPlugin ? 'PLUGIN' : 'APP'}</span>`;
    const subText = (hideRoute && (!c.routeName || c.routeName === snapRoute))
      ? (c.label || '')
      : (c.routeName ? `${c.routeName} · ${c.label || ''}` : (c.label || ''));
    card.innerHTML = `
      <div class="comment-card-head">
        <button type="button" class="comment-jump">
          <div class="comment-jump-top">
            <span class="comment-num tabular">${globalNum}</span>
            ${scopePillHtml}
            <span class="comment-id" title="${escapeHtml(c.designId)}">${escapeHtml(c.designId)}</span>
          </div>
          <div class="comment-sub">${escapeHtml(subText)}</div>
        </button>
        <div class="comment-card-actions">
          <button type="button" class="btn btn-ghost btn-sm edit-btn">Edit</button>
          <button type="button" class="btn btn-ghost btn-sm del-btn">Del</button>
        </div>
      </div>
      <p class="comment-body">${escapeHtml(c.text)}</p>
      ${boundsLine ? `<div class="comment-meta-line tabular">${escapeHtml(boundsLine)}</div>` : ''}
    `;

    card.querySelector('.comment-jump').addEventListener('click', async () => {
      if (isPlugin) {
        ctx.highlightPluginElement?.(c.pluginMeta?.selector || c.bounds, { autoReveal: true, flash: true });
        return;
      }
      if (c.snapshotId) {
        await ctx.openSavedSnapshot?.(c.snapshotId, { selectedBounds: c.bounds || null });
        return;
      }
      openAppNoteEditPopover(c);
    });

    card.querySelector('.edit-btn').addEventListener('click', async () => {
      if (isPlugin) {
        ctx.highlightPluginElement?.(c.pluginMeta?.selector || c.bounds, { autoReveal: true });
        ctx.openPopover?.([{
          targetScope: 'plugin',
          designId: c.designId,
          testTag: c.testTag,
          ancestorTags: c.ancestorTags || [],
          component: c.component,
          label: c.label,
          textSnippet: c.textSnippet || '',
          bounds: c.bounds,
          routeName: c.routeName,
          pluginMeta: c.pluginMeta || null,
        }], Math.max(12, window.innerWidth / 2 - 165), 110, c.uid, c.text);
        return;
      }
      if (c.snapshotId) {
        await ctx.openSavedSnapshot?.(c.snapshotId, { selectedBounds: c.bounds || null });
      }
      openAppNoteEditPopover(c);
    });

    card.querySelector('.del-btn').addEventListener('click', () => deleteComment(c.uid, c.snapshotId));
    return card;
  }

  function renderDrawer() {
    const count = state.comments.length;
    const appCount = state.comments.filter((c) => (c.targetScope || 'app') !== 'plugin').length;
    const pluginCount = state.comments.filter((c) => c.targetScope === 'plugin').length;
    const scopeCount = (appCount > 0 ? 1 : 0) + (pluginCount > 0 ? 1 : 0);
    const direct = canDirectLaunch();

    el.drawerOpenBadge.textContent = String(count);
    el.compactFeedbackBadge.textContent = String(count);
    if (el.snapCountBadge) {
      if (state.snapshots.length > 0) {
        el.snapCountBadge.textContent = `${state.snapshots.length} snap${state.snapshots.length === 1 ? '' : 's'}`;
        el.snapCountBadge.classList.remove('hidden');
      } else {
        el.snapCountBadge.classList.add('hidden');
      }
    }
    el.addressCommentsBtn.disabled = count === 0 || state.dispatching;
    el.addressCommentsBtn.textContent = state.dispatching
      ? 'Preparing batch…'
      : count > 0
        ? direct
          ? scopeCount === 2
            ? `Address comments (${count} · 2 chats)`
            : `Address comments (${count})`
          : scopeCount === 2
            ? `Address comments (${count} · 2 prompts)`
            : `Address comments (${count}) · Copy prompt`
        : 'Address comments';
    el.addressCommentsBtn.title = direct
      ? scopeCount === 2
        ? `Build separate App (${appCount}) and Plugin (${pluginCount}) feedback batches and start 2 Swarm Harder conversations`
        : 'Build self-contained feedback batch and launch a new Swarm Harder conversation'
      : "Sidecar offline and no host message bridge: enables 1-click Global launch once 'Git Good Lab Dispatcher' is enabled under Plugins → Git Good Lab. Meanwhile builds batch, saves to .design-review/batches/, and copies the Swarm prompt to clipboard.";
    if (el.copyPromptBtn) el.copyPromptBtn.disabled = count === 0 || state.dispatching;
    if (el.clearDraftsBtn) el.clearDraftsBtn.disabled = count === 0 || state.dispatching;

    renderLiveSlot();

    const indexedComments = state.comments.map((c, idx) => ({ comment: c, num: idx + 1 }));
    const appBySnap = new Map();
    const importNoteGroups = new Map();
    const pluginEntries = [];
    const knownSnapIds = new Set(state.snapshots.map((s) => s.id));
    const orphanAppEntries = [];

    for (const entry of indexedComments) {
      const c = entry.comment;
      if (c.targetScope === 'plugin') {
        pluginEntries.push(entry);
      } else if (c.snapshotId && knownSnapIds.has(c.snapshotId)) {
        if (!appBySnap.has(c.snapshotId)) appBySnap.set(c.snapshotId, []);
        appBySnap.get(c.snapshotId).push(entry);
      } else if (c.noteGroupId) {
        if (!importNoteGroups.has(c.noteGroupId)) importNoteGroups.set(c.noteGroupId, []);
        importNoteGroups.get(c.noteGroupId).push(entry);
      } else {
        orphanAppEntries.push(entry);
      }
    }

    if (state.snapshots.length === 0 && count === 0) {
      el.commentsList.innerHTML =
        '<div class="empty-hint"><strong>Right-click</strong> any Compose element on the phone to snapshot &amp; comment, or right-click any Git Good Lab control to queue plugin feedback.</div>';
      return;
    }

    el.commentsList.innerHTML = '';

    for (const snap of state.snapshots) {
      const routeLabel = snap.activeRoute || 'UnknownScreen';
      const entries = appBySnap.get(snap.id) || [];
      const isActive = state.viewMode === 'snapshot' && snap.id === state.activeSnapshotId;
      const cachedUrl = state.imageCache.get(snap.id) || '';
      const countBadgeHtml = entries.length > 0
        ? `<span class="snap-comment-pill tabular">💬 ${entries.length}</span>`
        : `<span class="snap-time tabular">${snap.screenSize?.width || '?'}×${snap.screenSize?.height || '?'}</span>`;

      const group = document.createElement('article');
      group.className = `snap-group-card ${isActive ? 'active' : ''}`;
      group.dataset.snapshotId = snap.id;
      group.innerHTML = `
        <div class="snap-group-head">
          <button type="button" class="snap-group-open" title="Open ${escapeHtml(routeLabel)} snapshot on stage">
            <span class="scope-pill scope-app">APP</span>
            <span class="snap-route" title="${escapeHtml(routeLabel)}">${escapeHtml(routeLabel)}</span>
            <span class="snap-time tabular">${formatTime(snap.capturedAt)}</span>
            ${countBadgeHtml}
          </button>
          <button type="button" class="snap-delete" aria-label="Remove snapshot and its comments" title="Remove snapshot and its comments">✕</button>
        </div>
        <div class="snap-group-body">
          <button type="button" class="snap-thumb-btn" aria-label="Inspect ${escapeHtml(routeLabel)} snapshot" title="Click to inspect snapshot on stage">
            <img class="snap-thumb ${cachedUrl ? '' : 'is-loading'}" alt="${escapeHtml(routeLabel)} snapshot" />
          </button>
          <div class="snap-comments-stack"></div>
        </div>
      `;

      const thumbEl = group.querySelector('.snap-thumb');
      if (cachedUrl) {
        thumbEl.src = cachedUrl;
      } else {
        void ensureSnapshotImage?.(snap.id).then((loadedUrl) => {
          if (loadedUrl && thumbEl.isConnected) {
            thumbEl.src = loadedUrl;
            thumbEl.classList.remove('is-loading');
          }
        }).catch(() => {});
      }

      const stackEl = group.querySelector('.snap-comments-stack');
      if (entries.length > 0) {
        for (const entry of entries) {
          stackEl.appendChild(
            createCommentCard(entry.comment, entry.num, {
              isPlugin: false,
              hideRoute: true,
              snapRoute: routeLabel,
              hideScopePill: true,
            }),
          );
        }
      } else {
        const emptyNote = document.createElement('div');
        emptyNote.className = 'snap-empty-note';
        emptyNote.textContent = 'No comments on this snapshot — click to inspect or ✕ to remove.';
        stackEl.appendChild(emptyNote);
      }

      const openSnap = async () => {
        await ctx.openSavedSnapshot?.(snap.id);
      };
      group.querySelector('.snap-group-open').addEventListener('click', openSnap);
      group.querySelector('.snap-thumb-btn').addEventListener('click', openSnap);
      group.querySelector('.snap-delete').addEventListener('click', (e) => {
        e.stopPropagation();
        deleteSnapshot(snap.id);
      });

      el.commentsList.appendChild(group);
    }

    for (const [groupId, entries] of importNoteGroups) {
      const first = entries[0]?.comment || {};
      const title = first.noteGroupTitle || first.label || 'FitNotes Import';
      const noteGroup = document.createElement('article');
      noteGroup.className = 'import-note-group-card';
      noteGroup.dataset.noteGroupId = groupId;
      noteGroup.innerHTML = `
        <div class="snap-group-head">
          <span class="scope-pill scope-app">APP</span>
          <span class="snap-route import-note-group-title" title="${escapeHtml(title)}">${escapeHtml(title)}</span>
          <span class="snap-time tabular">${formatTime(first.createdAt)}</span>
          <span class="snap-comment-pill tabular">💬 ${entries.length}</span>
          <button type="button" class="snap-delete" aria-label="Remove ${escapeHtml(title)} notes" title="Remove note group">✕</button>
        </div>
        <div class="snap-comments-stack"></div>
      `;
      const stackEl = noteGroup.querySelector('.snap-comments-stack');
      for (const entry of entries) {
        stackEl.appendChild(
          createCommentCard(entry.comment, entry.num, {
            isPlugin: false,
            hideRoute: false,
            hideScopePill: true,
          }),
        );
      }
      noteGroup.querySelector('.snap-delete').addEventListener('click', (e) => {
        e.stopPropagation();
        const uids = entries.map((item) => item.comment.uid).filter(Boolean);
        ctx.removeDispatchedFeedback?.(uids);
        void callTool('remove_draft_comments', { uids }, { silentErrorBanner: true }).catch(() => {});
      });
      el.commentsList.appendChild(noteGroup);
    }

    if (pluginEntries.length > 0) {
      const pluginGroup = document.createElement('article');
      pluginGroup.className = 'plugin-group-card';
      pluginGroup.innerHTML = `
        <div class="plugin-group-head">
          <span class="scope-pill scope-plugin">PLUGIN</span>
          <span class="plugin-group-title">Git Good Lab UI</span>
          <span class="snap-comment-pill plugin-count-pill tabular">💬 ${pluginEntries.length}</span>
        </div>
        <div class="snap-comments-stack"></div>
      `;
      const stackEl = pluginGroup.querySelector('.snap-comments-stack');
      for (const entry of pluginEntries) {
        stackEl.appendChild(
          createCommentCard(entry.comment, entry.num, {
            isPlugin: true,
            hideRoute: false,
            hideScopePill: true,
          }),
        );
      }
      el.commentsList.appendChild(pluginGroup);
    }

    if (orphanAppEntries.length > 0) {
      const orphanGroup = document.createElement('article');
      orphanGroup.className = 'snap-group-card orphan-group-card';
      orphanGroup.innerHTML = `
        <div class="snap-group-head">
          <span class="scope-pill scope-app">APP</span>
          <span class="snap-route">Detached Comments</span>
          <span class="snap-comment-pill tabular">💬 ${orphanAppEntries.length}</span>
        </div>
        <div class="snap-comments-stack"></div>
      `;
      const stackEl = orphanGroup.querySelector('.snap-comments-stack');
      for (const entry of orphanAppEntries) {
        stackEl.appendChild(
          createCommentCard(entry.comment, entry.num, {
            isPlugin: false,
            hideRoute: false,
            hideScopePill: true,
          }),
        );
      }
      el.commentsList.appendChild(orphanGroup);
    }
  }

  async function buildPreparedBatchForJob(job) {
    const isPlugin = job.scope === 'plugin';
    let compactSnapshots = [];
    const annotatedPngs = {};

    if (!isPlugin) {
      const referencedSnapIds = new Set(job.comments.map((c) => c.snapshotId).filter(Boolean));
      compactSnapshots = state.snapshots
        .filter((s) => referencedSnapIds.has(s.id))
        .map(({ nodes: _omit, _nodesLoaded: _omitLoaded, ...meta }) => meta);

      for (const snapId of referencedSnapIds) {
        const dataUrl = await ctx.renderAnnotatedPngDataUrl?.(snapId).catch(() => null);
        if (dataUrl) annotatedPngs[snapId] = dataUrl;
      }
    }

    const prepared = await callTool(
      'prepare_feedback_batch',
      {
        snapshots: compactSnapshots,
        comments: job.comments,
        annotatedPngs,
        autoInstallAndSnap: isPlugin ? false : state.dispatch.prefs?.autoInstallAndSnap !== false,
        scope: job.scope,
      },
      { silentErrorBanner: true },
    );

    const prompt = prepared?.prompt;
    const title = prepared?.title || (
      isPlugin
        ? `Git Good Lab Plugin Fix (${job.comments.length} comments)`
        : `Git Good UI Fix (${job.comments.length} comments)`
    );
    if (!prompt) throw new Error(`Failed to build ${job.label} Swarm feedback prompt`);
    return { commentsBatch: job.comments, prepared, prompt, title };
  }

  el.addressCommentsBtn.addEventListener('click', async () => {
    if (state.dispatching || state.comments.length === 0) return;

    const selectedModelId = state.dispatch.prefs?.selectedModelId || '';
    const selectedProjectId = state.dispatch.prefs?.selectedProjectId || '';
    if (!selectedModelId || !state.dispatch.selectedModelAvailable) {
      showBanner(
        `Selected model '${selectedModelId || '(none)'}' is unavailable. Click ↻ to refresh models or pick an available model.`,
        'error',
        { action: 'Address comments', triggerEl: el.addressCommentsBtn },
      );
      return;
    }
    if (state.dispatch.selectedProjectMissing) {
      showBanner(
        `Selected project '${selectedProjectId}' is missing from active projects. Pick a valid project, click ↻, or add a custom Project ID.`,
        'error',
        { action: 'Address comments', triggerEl: el.addressCommentsBtn },
      );
      return;
    }

    const jobs = buildScopeJobs();
    if (jobs.length === 0) return;

    state.dispatching = true;
    renderDrawer();

    try {
      const caps = app.getHostCapabilities?.() || {};
      const useDirect = Boolean(state.dispatch.sidecar?.alive || state.spawnCapabilities?.cliAvailable || caps.message);

      if (!useDirect) {
        const preparedList = [];
        for (const job of jobs) {
          const built = await buildPreparedBatchForJob(job);
          preparedList.push({ job, ...built });
        }
        const combinedPrompt = preparedList.length === 1
          ? preparedList[0].prompt
          : preparedList
              .map((p) => `=== CONVERSATION (${p.job.label.toUpperCase()}): ${p.title} ===\n\n${p.prompt}`)
              .join('\n\n---\n\n');
        const pathsText = preparedList.map((p) => p.prepared.promptPath).join(' , ');
        const totalCount = preparedList.reduce((sum, p) => sum + p.commentsBatch.length, 0);
        const copied = await copyTextToClipboard(combinedPrompt);
        state.dispatching = false;
        renderDrawer();
        if (copied) {
          showBanner(
            `Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab (customization://gitgood-lab), then click ↻ for 1-click Global launch. Prompt${preparedList.length > 1 ? 's' : ''} copied to clipboard meanwhile (${pathsText}).`,
            'ok',
          );
          showToast(
            `Copied Swarm prompt${preparedList.length > 1 ? 's' : ''} for ${totalCount} comment${totalCount === 1 ? '' : 's'} — paste into chat`,
            'ok',
          );
          return;
        }
        throw new Error(
          `Global view cannot auto-start a conversation (Sidecar offline and clipboard write failed). Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab, then click ↻. Batch saved to ${pathsText}.`,
        );
      }

      const succeeded = [];
      const failures = [];

      for (const job of jobs) {
        const jobUids = job.comments.map((c) => c.uid).filter(Boolean);
        try {
          const { commentsBatch, prepared, prompt, title } = await buildPreparedBatchForJob(job);
          let convId = null;
          let launched = false;
          let usedHostFallback = false;

          if (state.dispatch.sidecar?.alive || state.spawnCapabilities?.cliAvailable) {
            const spawned = await callTool(
              'spawn_swarm_conversation',
              {
                title,
                prompt,
                model: selectedModelId,
                projectId: selectedProjectId,
                batchId: prepared.batchId,
                tags: job.tags,
              },
              { silentErrorBanner: true },
            );
            convId = spawned?.conversationId || null;
            launched = Boolean(spawned?.ok);
          } else if (caps.message) {
            const res = await app.sendMessage({
              role: 'user',
              content: [{ type: 'text', text: prompt }],
              _meta: { 'com.google.antigravity/message': { target: 'new' } },
            });
            if (!res?.isError) {
              convId = res?._meta?.['com.google.antigravity/message']?.conversationId || null;
              launched = true;
              usedHostFallback = true;
            } else {
              throw new Error(res?.error || 'Host rejected ui/message');
            }
          }

          if (!launched) {
            throw new Error(`Could not start ${job.label} Swarm conversation`);
          }

          const count = commentsBatch.length;
          if (jobUids.includes(AUTO_MIRROR_COMMENT_UID) && lastMirrorSig) {
            dismissedMirrorSig = lastMirrorSig;
            mirrorIssueCount = 0;
          }
          await callTool('remove_draft_comments', { uids: jobUids }, { silentErrorBanner: true }).catch(() => {});
          ctx.removeDispatchedFeedback?.(jobUids);
          void callTool(
            'save_dispatch_prefs',
            {
              recordDispatch: {
                conversationId: convId,
                title,
                modelId: selectedModelId,
                projectId: selectedProjectId,
                batchId: prepared.batchId,
                commentCount: count,
                scope: job.scope,
              },
            },
            { silentErrorBanner: true },
          ).catch(() => {});

          succeeded.push({
            scope: job.scope,
            label: job.label,
            conversationId: convId,
            commentCount: count,
            modelId: selectedModelId,
            usedHostFallback,
          });
        } catch (err) {
          failures.push({
            scope: job.scope,
            label: job.label,
            error: err?.message || String(err),
          });
        }
      }

      state.dispatching = false;
      renderDrawer();

      if (succeeded.length === 1) {
        ctx.setLastDispatch?.(succeeded[0]);
      } else if (succeeded.length > 1) {
        ctx.setLastDispatch?.({ dispatches: succeeded });
      }

      if (failures.length > 0) {
        const failText = failures.map((f) => `${f.label}: ${f.error}`).join('; ');
        const okNote = succeeded.length > 0 ? ` (${succeeded.map((s) => `${s.label} started`).join(', ')})` : '';
        showBanner(`Address comments failed for ${failText}${okNote}`, 'error', {
          action: 'Address comments',
          triggerEl: el.addressCommentsBtn,
        });
      } else if (succeeded.length === 1) {
        const s = succeeded[0];
        const fallbackNote = s.usedHostFallback ? ' (sidecar off — host defaults used)' : '';
        showToast(
          `Started ${s.label} Swarm Harder for ${s.commentCount} comment${s.commentCount === 1 ? '' : 's'}${s.conversationId ? ` (${s.conversationId.slice(0, 8)})` : ''}${fallbackNote}`,
          'ok',
        );
      } else if (succeeded.length > 1) {
        const total = succeeded.reduce((sum, s) => sum + s.commentCount, 0);
        const ids = succeeded.map((s) => `${s.label}: ${s.conversationId ? s.conversationId.slice(0, 8) : 'chat'}`).join(' · ');
        showToast(`Started 2 Swarm Harder conversations for ${total} comments (${ids})`, 'ok');
      }
    } catch (err) {
      state.dispatching = false;
      renderDrawer();
      showBanner(`Address comments failed: ${err.message}`, 'error', {
        action: 'Address comments',
        triggerEl: el.addressCommentsBtn,
      });
    }
  });

  el.copyPromptBtn?.addEventListener('click', async () => {
    if (state.dispatching || state.comments.length === 0) return;
    const jobs = buildScopeJobs();
    if (jobs.length === 0) return;

    state.dispatching = true;
    renderDrawer();
    try {
      const preparedList = [];
      for (const job of jobs) {
        const built = await buildPreparedBatchForJob(job);
        preparedList.push({ job, ...built });
      }
      const combinedPrompt = preparedList.length === 1
        ? preparedList[0].prompt
        : preparedList
            .map((p) => `=== CONVERSATION (${p.job.label.toUpperCase()}): ${p.title} ===\n\n${p.prompt}`)
            .join('\n\n---\n\n');
      const totalCount = preparedList.reduce((sum, p) => sum + p.commentsBatch.length, 0);
      const pathsText = preparedList.map((p) => p.prepared.promptPath).join(' , ');

      const copied = await copyTextToClipboard(combinedPrompt);
      if (copied) {
        showToast(
          `Copied ${preparedList.length > 1 ? '2 Swarm prompts' : 'Swarm prompt'} (${totalCount} comment${totalCount === 1 ? '' : 's'}) · saved to ${pathsText}`,
          'ok',
        );
      } else {
        showBanner(`Could not access clipboard. Full prompt${preparedList.length > 1 ? 's' : ''} saved to ${pathsText}`, 'error', {
          action: 'Copy Swarm prompt',
          triggerEl: el.copyPromptBtn,
        });
      }
    } catch (err) {
      showBanner(`Copy prompt failed: ${err.message}`, 'error', {
        action: 'Copy Swarm prompt',
        triggerEl: el.copyPromptBtn,
      });
    } finally {
      state.dispatching = false;
      renderDrawer();
    }
  });

  el.clearDraftsBtn?.addEventListener('click', () => {
    if (state.dispatching || state.comments.length === 0) return;
    const count = state.comments.length;
    openConfirmModal?.({
      title: `Clear ${count} queued comment${count === 1 ? '' : 's'}?`,
      body: `This removes all ${count} queued draft comment${count === 1 ? '' : 's'} and their draft snapshots from persistent storage.`,
      confirmLabel: 'Clear Queue',
      destructive: true,
      onConfirm: async () => {
        if (lastMirrorSig) {
          dismissedMirrorSig = lastMirrorSig;
          mirrorIssueCount = 0;
        }
        await ctx.clearInMemoryFeedback?.({ persist: true });
        showToast('Cleared queued draft comments', 'ok');
      },
    });
  });

  ctx.renderDrawer = renderDrawer;
  ctx.queueFitnotesImportNotes = queueFitnotesImportNotes;
  ctx.syncLiveSlotStatus = syncLiveSlotStatus;
  ctx.deleteComment = deleteComment;
  ctx.deleteSnapshot = deleteSnapshot;
  ctx.addPluginComment = addPluginComment;
  ctx.reportMirrorIssue = reportMirrorIssue;
  ctx.clearAutoMirrorIssue = clearAutoMirrorIssue;
  ctx.resetMirrorIssueDismissal = () => {
    dismissedMirrorSig = '';
    mirrorIssueCount = 0;
    lastMirrorPersistAt = 0;
    autoMirrorBaseText = '';
  };
}
