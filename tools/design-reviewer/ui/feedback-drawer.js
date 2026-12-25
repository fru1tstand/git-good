export function initFeedbackDrawer(ctx) {
  const {
    app, state, el, escapeHtml, showToast, showBanner, copyTextToClipboard,
    callTool, hasOnlineDevice, openConfirmModal,
  } = ctx;

  function deleteComment(uid, snapshotId) {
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

  function renderDrawer() {
    const count = state.comments.length;
    const direct = canDirectLaunch();
    el.drawerOpenBadge.textContent = String(count);
    el.compactFeedbackBadge.textContent = String(count);
    el.addressCommentsBtn.disabled = count === 0 || state.dispatching;
    el.addressCommentsBtn.textContent = state.dispatching
      ? 'Preparing batch…'
      : count > 0
        ? direct
          ? `Address comments (${count})`
          : `Address comments (${count}) · Copy prompt`
        : 'Address comments';
    el.addressCommentsBtn.title = direct
      ? 'Build self-contained feedback batch and launch a new Swarm Harder conversation'
      : "Sidecar offline and no host message bridge: enables 1-click Global launch once 'Git Good Lab Dispatcher' is enabled under Plugins → Git Good Lab. Meanwhile builds batch, saves to .design-review/batches/, and copies the Swarm prompt to clipboard.";
    if (el.copyPromptBtn) el.copyPromptBtn.disabled = count === 0 || state.dispatching;
    if (el.clearDraftsBtn) el.clearDraftsBtn.disabled = count === 0 || state.dispatching;

    if (count === 0) {
      el.commentsList.innerHTML =
        '<div class="empty-hint">Right-click any Compose element on the live screen to snapshot and queue feedback.</div>';
      return;
    }

    el.commentsList.innerHTML = '';
    state.comments.forEach((c, idx) => {
      const num = idx + 1;
      const card = document.createElement('div');
      card.className = 'comment-card';
      const boundsLine = c.bounds
        ? `[${c.bounds.left},${c.bounds.top}][${c.bounds.right},${c.bounds.bottom}]`
        : '';
      card.innerHTML = `
        <div class="comment-card-head">
          <button type="button" class="comment-jump">
            <div class="comment-jump-top">
              <span class="comment-num tabular">${num}</span>
              <span class="comment-id" title="${escapeHtml(c.designId)}">${escapeHtml(c.designId)}</span>
            </div>
            <div class="comment-sub">${escapeHtml(c.routeName)} · ${escapeHtml(c.label)}</div>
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
        await ctx.openSavedSnapshot?.(c.snapshotId, { selectedBounds: c.bounds || null });
      });

      card.querySelector('.edit-btn').addEventListener('click', async () => {
        await ctx.openSavedSnapshot?.(c.snapshotId, { selectedBounds: c.bounds || null });
        ctx.openPopover?.([{
          designId: c.designId,
          testTag: c.testTag,
          ancestorTags: c.ancestorTags || [],
          component: c.component,
          label: c.label,
          textSnippet: c.textSnippet || '',
          bounds: c.bounds,
          routeName: c.routeName,
        }], Math.max(12, window.innerWidth / 2 - 165), 110, c.uid, c.text);
      });

      card.querySelector('.del-btn').addEventListener('click', () => deleteComment(c.uid, c.snapshotId));
      el.commentsList.appendChild(card);
    });
  }

  async function buildPreparedBatch() {
    const commentsBatch = state.comments.map((c) => ({ ...c }));
    const referencedSnapIds = new Set(commentsBatch.map((c) => c.snapshotId).filter(Boolean));
    const compactSnapshots = state.snapshots
      .filter((s) => referencedSnapIds.has(s.id))
      .map(({ nodes: _omit, _nodesLoaded: _omitLoaded, ...meta }) => meta);

    const annotatedPngs = {};
    for (const snapId of referencedSnapIds) {
      const dataUrl = await ctx.renderAnnotatedPngDataUrl?.(snapId).catch(() => null);
      if (dataUrl) annotatedPngs[snapId] = dataUrl;
    }

    const prepared = await callTool(
      'prepare_feedback_batch',
      {
        snapshots: compactSnapshots,
        comments: commentsBatch,
        annotatedPngs,
        autoInstallAndSnap: state.dispatch.prefs?.autoInstallAndSnap !== false,
      },
      { silentErrorBanner: true },
    );

    const prompt = prepared?.prompt;
    const title = prepared?.title || `Git Good UI Fix (${commentsBatch.length} comments)`;
    if (!prompt) throw new Error('Failed to build Swarm feedback prompt');
    return { commentsBatch, prepared, prompt, title };
  }

  el.addressCommentsBtn.addEventListener('click', async () => {
    if (state.dispatching || state.comments.length === 0) return;

    const selectedModelId = state.dispatch.prefs?.selectedModelId || '';
    const selectedProjectId = state.dispatch.prefs?.selectedProjectId || '';
    if (!selectedModelId || !state.dispatch.selectedModelAvailable) {
      showBanner(
        `Selected model '${selectedModelId || '(none)'}' is unavailable. Click ↻ to refresh models or pick an available model.`,
        'error',
      );
      return;
    }
    if (state.dispatch.selectedProjectMissing) {
      showBanner(
        `Selected project '${selectedProjectId}' is missing from active projects. Pick a valid project, click ↻, or add a custom Project ID.`,
        'error',
      );
      return;
    }

    const dispatchedUids = state.comments.map((c) => c.uid).filter(Boolean);
    state.dispatching = true;
    renderDrawer();

    try {
      const { commentsBatch, prepared, prompt, title } = await buildPreparedBatch();
      const caps = app.getHostCapabilities?.() || {};
      let convId = null;
      let launched = false;
      let usedHostFallback = false;

      // Precedence: Sidecar / LS bridge FIRST (honors Project & Model dropdowns), ui/message SECOND (aux_pane without sidecar)
      if (state.dispatch.sidecar?.alive || state.spawnCapabilities?.cliAvailable) {
        const spawned = await callTool(
          'spawn_swarm_conversation',
          {
            title,
            prompt,
            model: selectedModelId,
            projectId: selectedProjectId,
            batchId: prepared.batchId,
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
      } else {
        const copied = await copyTextToClipboard(prompt);
        const count = commentsBatch.length;
        state.dispatching = false;
        renderDrawer();
        if (copied) {
          showBanner(
            `Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab (customization://gitgood-lab), then click ↻ for 1-click Global launch. Prompt copied to clipboard meanwhile (${prepared.promptPath}).`,
            'ok',
          );
          showToast(`Copied Swarm prompt for ${count} comment${count === 1 ? '' : 's'} — paste into a new chat`, 'ok');
          return;
        }
        throw new Error(
          `Global view cannot auto-start a conversation (Sidecar offline and clipboard write failed). Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab, then click ↻. Batch saved to ${prepared.promptPath}.`,
        );
      }

      if (!launched) {
        throw new Error('Could not start a new Swarm conversation');
      }

      const count = commentsBatch.length;
      state.dispatching = false;
      await callTool('remove_draft_comments', { uids: dispatchedUids }, { silentErrorBanner: true }).catch(() => {});
      ctx.removeDispatchedFeedback?.(dispatchedUids);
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
          },
        },
        { silentErrorBanner: true },
      ).catch(() => {});
      ctx.setLastDispatch?.({ conversationId: convId, commentCount: count, modelId: selectedModelId });
      const fallbackNote = usedHostFallback ? ' (sidecar off — host defaults used)' : '';
      showToast(
        `Started Swarm Harder for ${count} comment${count === 1 ? '' : 's'}${convId ? ` (${convId.slice(0, 8)})` : ''}${fallbackNote}`,
        'ok',
      );
    } catch (err) {
      state.dispatching = false;
      renderDrawer();
      showBanner(`Address comments failed: ${err.message}`, 'error');
    }
  });

  el.copyPromptBtn?.addEventListener('click', async () => {
    if (state.dispatching || state.comments.length === 0) return;
    state.dispatching = true;
    renderDrawer();
    try {
      const { commentsBatch, prepared, prompt } = await buildPreparedBatch();
      const copied = await copyTextToClipboard(prompt);
      if (copied) {
        showToast(
          `Copied Swarm prompt (${commentsBatch.length} comment${commentsBatch.length === 1 ? '' : 's'}) · saved to ${prepared.promptPath}`,
          'ok',
        );
      } else {
        showBanner(`Could not access clipboard. Full prompt saved to ${prepared.promptPath}`, 'error');
      }
    } catch (err) {
      showBanner(`Copy prompt failed: ${err.message}`, 'error');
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
        await ctx.clearInMemoryFeedback?.({ persist: true });
        showToast('Cleared queued draft comments', 'ok');
      },
    });
  });

  ctx.renderDrawer = renderDrawer;
  ctx.deleteComment = deleteComment;
}
