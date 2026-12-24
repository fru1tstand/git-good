export function initPopover(ctx) {
  const { state, el, escapeHtml, showToast, showBanner, callTool } = ctx;

  function currentTarget() {
    if (!state.popover) return null;
    return state.popover.candidates[state.popover.activeIndex] || null;
  }

  function renderPopover() {
    if (!state.popover) {
      el.popoverBackdrop.classList.add('hidden');
      el.commentPopover.classList.add('hidden');
      return;
    }

    const target = currentTarget();
    state.selectedBounds = target?.bounds || null;
    ctx.renderOverlays?.();

    el.popoverDesignId.textContent = target.designId;
    el.popoverLabel.textContent = `${target.routeName} · ${target.label}`;

    // Clickable leaf-to-parent testTag chips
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

    // Existing in-memory comments on this designId in this snapshot
    const existing = state.comments.filter(
      (c) => c.snapshotId === state.activeSnapshotId && c.designId === target.designId,
    );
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
        el.popoverInput.focus();
      });
      row.querySelector('.pop-del').addEventListener('click', () => {
        ctx.deleteComment?.(item.uid, item.snapshotId);
        if (state.popover?.editingUid === item.uid) {
          state.popover.editingUid = null;
          el.popoverInput.value = '';
        }
        if (state.viewMode === 'live') {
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

    const popW = Math.min(330, window.innerWidth - 20);
    const popH = el.commentPopover.offsetHeight || 240;
    const left = Math.max(10, Math.min(window.innerWidth - popW - 10, state.popover.clientX + 10));
    const top = Math.max(48, Math.min(window.innerHeight - popH - 10, state.popover.clientY - 20));
    el.commentPopover.style.left = `${left}px`;
    el.commentPopover.style.top = `${top}px`;
  }

  function openPopover(candidates, clientX, clientY, editingUid = null, initialText = '') {
    state.popover = { candidates, activeIndex: 0, editingUid, clientX, clientY };
    el.popoverInput.value = initialText;
    renderPopover();
    setTimeout(() => el.popoverInput.focus(), 10);
  }

  function closePopover({ skipReturnToLive = false } = {}) {
    const shouldDiscardAndResume =
      !skipReturnToLive &&
      Boolean(state.ephemeralSnapshot) &&
      state.activeSnapshotId === state.ephemeralSnapshot.id;

    state.popover = null;
    state.selectedBounds = null;
    el.popoverBackdrop.classList.add('hidden');
    el.commentPopover.classList.add('hidden');

    if (shouldDiscardAndResume) {
      ctx.enterLiveMode?.();
      return;
    }
    ctx.renderOverlays?.();
  }

  el.popoverForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const text = el.popoverInput.value.trim();
    const target = currentTarget();
    if (!text || !target || !state.activeSnapshotId) return;

    const snapId = state.activeSnapshotId;
    const editingUid = state.popover.editingUid;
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
        snapshotId: snapId,
        routeName: target.routeName,
        designId: target.designId,
        testTag: target.testTag || null,
        ancestorTags: Array.isArray(target.ancestorTags) ? [...target.ancestorTags] : [],
        component: target.component || 'View',
        label: target.label || target.designId,
        textSnippet: target.textSnippet || '',
        bounds: target.bounds || null,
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
        showToast('Comment saved · click Back to Live (or Esc) to resume', 'ok');
      }
    } catch (err) {
      showBanner(`Warning: comment kept in view but failed to persist to disk: ${err.message}`, 'error');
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
