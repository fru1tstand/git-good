export function initPopover(ctx) {
  const { state, el, escapeHtml, showToast, showBanner, callTool } = ctx;
  let pointerDownOnInput = false;

  function currentTarget() {
    if (!state.popover) return null;
    return state.popover.candidates[state.popover.activeIndex] || null;
  }

  function measureTextareaMetrics() {
    const cs = getComputedStyle(el.popoverInput);
    const fontSize = parseFloat(cs.fontSize) || 12;
    const rawLH = parseFloat(cs.lineHeight);
    const lineHeight = Number.isFinite(rawLH) ? rawLH : fontSize * 1.45;
    const padY = (parseFloat(cs.paddingTop) || 0) + (parseFloat(cs.paddingBottom) || 0);
    const borderY = (parseFloat(cs.borderTopWidth) || 0) + (parseFloat(cs.borderBottomWidth) || 0);
    const minHeightPx = Math.ceil(lineHeight * 3 + padY + borderY);
    const maxAutoHeightPx = Math.ceil(lineHeight * 10 + padY + borderY);
    return { lineHeight, padY, borderY, minHeightPx, maxAutoHeightPx };
  }

  function clampPopoverToViewport({ keepPosition = false } = {}) {
    if (!state.popover || el.commentPopover.classList.contains('hidden')) return;

    const chromeH = Math.max(0, el.commentPopover.offsetHeight - el.popoverInput.offsetHeight);
    const maxAllowedInputH = Math.max(state.popover.minHeightPx || 60, window.innerHeight - 20 - chromeH);
    el.popoverInput.style.maxHeight = `${maxAllowedInputH}px`;

    const popW = el.commentPopover.offsetWidth || Math.min(330, window.innerWidth - 20);
    const popH = el.commentPopover.offsetHeight || 240;

    if (keepPosition && state.popover.positioned) {
      const curLeft = parseFloat(el.commentPopover.style.left) || 10;
      const curTop = parseFloat(el.commentPopover.style.top) || 48;
      const left = Math.max(10, Math.min(window.innerWidth - popW - 10, curLeft));
      const top = Math.max(10, Math.min(window.innerHeight - popH - 10, curTop));
      el.commentPopover.style.left = `${left}px`;
      el.commentPopover.style.top = `${top}px`;
      return;
    }

    const left = Math.max(10, Math.min(window.innerWidth - popW - 10, state.popover.clientX + 10));
    const top = Math.max(48, Math.min(window.innerHeight - popH - 10, state.popover.clientY - 20));
    el.commentPopover.style.left = `${left}px`;
    el.commentPopover.style.top = `${top}px`;
    state.popover.positioned = true;
  }

  function autoGrowInput() {
    if (!state.popover || state.popover.manualSized) return;
    const metrics = state.popover.metrics || measureTextareaMetrics();
    const needed = Math.ceil(el.popoverInput.scrollHeight + metrics.borderY);
    const nextH = Math.min(state.popover.maxAutoHeightPx, Math.max(state.popover.highWaterHeightPx, needed));
    if (nextH > state.popover.highWaterHeightPx) {
      state.popover.highWaterHeightPx = nextH;
      state.popover.expectedHeightPx = nextH;
      el.popoverInput.style.height = `${nextH}px`;
      clampPopoverToViewport({ keepPosition: true });
    }
  }

  function syncPopoverWidthToTextarea(textareaBorderBoxW) {
    if (!state.popover) return;
    const desiredPopW = Math.max(
      280,
      Math.min(window.innerWidth - 20, Math.round(textareaBorderBoxW + state.popover.popoverChromeW)),
    );
    el.commentPopover.style.width = `${desiredPopW}px`;
    clampPopoverToViewport({ keepPosition: true });
  }

  function renderPopover() {
    if (!state.popover) {
      el.popoverBackdrop.classList.add('hidden');
      el.commentPopover.classList.add('hidden');
      return;
    }

    const target = currentTarget();
    const isPlugin = target?.targetScope === 'plugin';
    state.popover.targetScope = isPlugin ? 'plugin' : 'app';

    if (isPlugin) {
      ctx.highlightPluginElement?.(target.pluginMeta?.selector || target.bounds);
    } else {
      ctx.clearPluginHighlight?.();
      state.selectedBounds = target?.bounds || null;
      ctx.renderOverlays?.();
    }

    if (el.popoverScopeBadge) {
      el.popoverScopeBadge.textContent = isPlugin ? 'PLUGIN' : 'APP';
      el.popoverScopeBadge.className = `scope-pill ${isPlugin ? 'scope-plugin' : 'scope-app'}`;
    }
    el.commentPopover.classList.toggle('plugin-scope', isPlugin);

    el.popoverDesignId.textContent = target.designId;
    el.popoverLabel.textContent = `${target.routeName} · ${target.label}`;

    // Clickable leaf-to-parent target chips
    el.popoverChips.innerHTML = '';
    const visibleCandidates = state.popover.candidates.slice(0, 8);
    if (visibleCandidates.length > 1) {
      visibleCandidates.forEach((cand, idx) => {
        const chip = document.createElement('button');
        chip.type = 'button';
        chip.className = `target-chip ${idx === state.popover.activeIndex ? 'active' : ''}`;
        chip.textContent = cand.testTag || cand.label;
        chip.title = `${cand.designId} (${cand.bounds?.width || '?'}×${cand.bounds?.height || '?'})`;
        chip.addEventListener('click', () => {
          state.popover.activeIndex = idx;
          state.popover.editingUid = null;
          renderPopover();
        });
        el.popoverChips.appendChild(chip);
      });
    }

    // Existing in-memory comments scoped strictly to app vs plugin (and per-run noteGroupId for snapshot-less App notes)
    const isSnapshotlessApp = !isPlugin && target.snapshotId === null;
    const existing = state.comments.filter((c) => {
      if (isPlugin) return c.targetScope === 'plugin' && c.designId === target.designId;
      if (isSnapshotlessApp) {
        if (state.popover.editingUid) return c.uid === state.popover.editingUid;
        if (target.noteGroupId) return c.targetScope !== 'plugin' && c.snapshotId == null && c.noteGroupId === target.noteGroupId;
        return c.targetScope !== 'plugin' && c.snapshotId == null && c.designId === target.designId;
      }
      return c.targetScope !== 'plugin' && c.snapshotId === state.activeSnapshotId && c.designId === target.designId;
    });
    el.popoverExisting.innerHTML = '';
    for (const item of existing) {
      const row = document.createElement('div');
      row.className = 'popover-existing-item';
      row.innerHTML = `
        <span style="flex:1;word-break:break-word">${escapeHtml(item.text)}</span>
        <div style="display:flex;gap:3px;flex-shrink:0">
          <button type="button" class="btn btn-ghost btn-sm pop-edit">Edit</button>
          <button type="button" class="btn btn-ghost btn-sm pop-del">Del</button>
        </div>
      `;
      row.querySelector('.pop-edit').addEventListener('click', () => {
        state.popover.editingUid = item.uid;
        el.popoverInput.value = item.text;
        el.popoverSaveBtn.textContent = 'Update';
        autoGrowInput();
        el.popoverInput.focus();
      });
      row.querySelector('.pop-del').addEventListener('click', () => {
        ctx.deleteComment?.(item.uid, item.snapshotId);
        if (state.popover?.editingUid === item.uid) {
          state.popover.editingUid = null;
          el.popoverInput.value = '';
        }
        if (!isPlugin && state.viewMode === 'live') {
          closePopover({ skipReturnToLive: true });
          return;
        }
        renderPopover();
      });
      el.popoverExisting.appendChild(row);
    }

    el.popoverSaveBtn.textContent = state.popover.editingUid ? 'Update' : 'Save';
    el.popoverBackdrop.classList.remove('hidden');
    el.commentPopover.classList.remove('hidden');

    clampPopoverToViewport({ keepPosition: state.popover.positioned });
  }

  function openPopover(candidates, clientX, clientY, editingUid = null, initialText = '') {
    el.commentPopover.style.width = '';
    el.popoverInput.style.width = '';
    el.popoverInput.style.height = '';
    el.popoverInput.style.maxHeight = '';

    const initialScope = candidates?.[0]?.targetScope === 'plugin' ? 'plugin' : 'app';
    state.popover = {
      candidates,
      activeIndex: 0,
      editingUid,
      clientX,
      clientY,
      manualSized: false,
      positioned: false,
      targetScope: initialScope,
      metrics: null,
      popoverChromeW: 24,
      minHeightPx: 66,
      maxAutoHeightPx: 190,
      highWaterHeightPx: 66,
      expectedWidthPx: 0,
      expectedHeightPx: 66,
    };

    renderPopover();

    const metrics = measureTextareaMetrics();
    const popoverChromeW = Math.max(0, el.commentPopover.offsetWidth - el.popoverInput.offsetWidth);
    state.popover.metrics = metrics;
    state.popover.popoverChromeW = popoverChromeW;
    state.popover.minHeightPx = metrics.minHeightPx;
    state.popover.maxAutoHeightPx = metrics.maxAutoHeightPx;
    state.popover.highWaterHeightPx = metrics.minHeightPx;
    state.popover.expectedHeightPx = metrics.minHeightPx;

    el.popoverInput.style.height = `${metrics.minHeightPx}px`;
    el.popoverInput.value = initialText;
    autoGrowInput();
    clampPopoverToViewport({ keepPosition: false });
    state.popover.expectedWidthPx = el.popoverInput.offsetWidth;
    state.popover.expectedHeightPx = el.popoverInput.offsetHeight;

    setTimeout(() => el.popoverInput.focus(), 10);
  }

  function closePopover({ skipReturnToLive = false } = {}) {
    const prevScope = currentTarget()?.targetScope || state.popover?.targetScope || 'app';
    const shouldDiscardAndResume =
      !skipReturnToLive &&
      prevScope !== 'plugin' &&
      Boolean(state.ephemeralSnapshot) &&
      state.activeSnapshotId === state.ephemeralSnapshot.id;

    state.popover = null;
    ctx.clearPluginHighlight?.();
    if (prevScope !== 'plugin') {
      state.selectedBounds = null;
    }
    el.popoverBackdrop.classList.add('hidden');
    el.commentPopover.classList.add('hidden');

    if (shouldDiscardAndResume) {
      ctx.enterLiveMode?.();
      return;
    }
    if (prevScope !== 'plugin') {
      ctx.renderOverlays?.();
    }
  }

  el.popoverInput.addEventListener('input', () => autoGrowInput());
  el.popoverInput.addEventListener('pointerdown', () => {
    pointerDownOnInput = true;
  });
  window.addEventListener('pointerup', () => {
    pointerDownOnInput = false;
  });
  window.addEventListener('pointercancel', () => {
    pointerDownOnInput = false;
  });

  if (typeof ResizeObserver !== 'undefined') {
    const ro = new ResizeObserver(() => {
      if (!state.popover || el.commentPopover.classList.contains('hidden')) return;
      const obsW = el.popoverInput.offsetWidth;
      const obsH = el.popoverInput.offsetHeight;
      if (obsW === 0 || obsH === 0) return;

      const manualDetected =
        Boolean(el.popoverInput.style.width) ||
        (pointerDownOnInput && Math.abs(obsH - state.popover.expectedHeightPx) > 2);

      if (!state.popover.manualSized && !manualDetected) return;

      state.popover.manualSized = true;
      state.popover.expectedWidthPx = obsW;
      state.popover.expectedHeightPx = obsH;
      syncPopoverWidthToTextarea(obsW);
    });
    ro.observe(el.popoverInput);
  }

  el.popoverForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const text = el.popoverInput.value.trim();
    const target = currentTarget();
    const isPlugin = target?.targetScope === 'plugin';
    const editingUid = state.popover.editingUid;
    if (!text || !target || (!isPlugin && !editingUid && !state.activeSnapshotId)) return;

    const snapId = isPlugin ? null : state.activeSnapshotId;
    let savedComment = null;
    let snapshotToPersist = null;
    let imageToPersist = null;

    if (editingUid) {
      const existing = state.comments.find((c) => c.uid === editingUid);
      if (existing) {
        existing.text = text;
        existing.updatedAt = new Date().toISOString();
        savedComment = existing;
      }
    } else if (isPlugin) {
      savedComment = {
        uid: `c_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        targetScope: 'plugin',
        snapshotId: null,
        routeName: target.routeName,
        designId: target.designId,
        testTag: target.testTag || null,
        ancestorTags: Array.isArray(target.ancestorTags) ? [...target.ancestorTags] : [],
        component: target.component || 'element',
        label: target.label || target.designId,
        textSnippet: target.textSnippet || '',
        bounds: target.bounds || null,
        pluginMeta: target.pluginMeta || null,
        text,
        createdAt: new Date().toISOString(),
      };
      state.comments.push(savedComment);
    } else {
      const isNewSnapshot = Boolean(state.ephemeralSnapshot && state.ephemeralSnapshot.id === snapId);
      if (isNewSnapshot) {
        const promoted = state.ephemeralSnapshot;
        state.snapshots = [promoted, ...state.snapshots.filter((s) => s.id !== promoted.id)];
        state.ephemeralSnapshot = null;
        snapshotToPersist = promoted;
        imageToPersist = state.imageCache.get(snapId) || null;
      } else {
        snapshotToPersist = state.snapshots.find((s) => s.id === snapId) || null;
      }
      savedComment = {
        uid: `c_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        targetScope: 'app',
        snapshotId: snapId,
        routeName: target.routeName,
        designId: target.designId,
        testTag: target.testTag || null,
        ancestorTags: Array.isArray(target.ancestorTags) ? [...target.ancestorTags] : [],
        component: target.component || 'View',
        label: target.label || target.designId,
        textSnippet: target.textSnippet || '',
        bounds: target.bounds || null,
        pluginMeta: null,
        text,
        createdAt: new Date().toISOString(),
      };
      state.comments.push(savedComment);
    }

    closePopover({ skipReturnToLive: true });
    ctx.renderAll();

    try {
      if (editingUid) {
        await callTool('update_draft_comment', { uid: editingUid, text }, { silentErrorBanner: true });
        showToast('Comment updated & saved', 'ok');
      } else if (savedComment) {
        await callTool(
          'save_draft_comment',
          {
            comment: savedComment,
            snapshot: snapshotToPersist,
            imageDataUrl: imageToPersist,
          },
          { silentErrorBanner: true },
        );
        showToast(
          isPlugin
            ? 'Plugin comment saved'
            : 'Comment saved · click Back to Live (or Esc) to resume',
          'ok',
        );
      }
    } catch (err) {
      showBanner(`Warning: comment kept in view but failed to persist to disk: ${err.message}`, 'error', {
        action: 'Save Comment',
        triggerEl: el.popoverSaveBtn,
      });
    }
  });

  el.popoverInput.addEventListener('keydown', (e) => {
    if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') {
      e.preventDefault();
      el.popoverForm.requestSubmit();
    } else if (e.key === 'Escape') {
      e.preventDefault();
      closePopover();
    }
  });

  el.popoverCloseBtn.addEventListener('click', () => closePopover());
  el.popoverCancelBtn.addEventListener('click', () => closePopover());
  el.popoverBackdrop.addEventListener('click', () => closePopover());

  ctx.openPopover = openPopover;
  ctx.closePopover = closePopover;
}
