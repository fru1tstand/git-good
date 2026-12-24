export function initFeedbackDrawer(ctx) {
  const { app, state, el, escapeHtml, showToast, showBanner, callTool, hasOnlineDevice } = ctx;

  function deleteComment(uid, snapshotId) {
    state.comments = state.comments.filter((c) => c.uid !== uid);
    // Drop snapshot from in-memory batch if it no longer has any comments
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

  function renderDrawer() {
    const count = state.comments.length;
    el.drawerOpenBadge.textContent = String(count);
    el.compactFeedbackBadge.textContent = String(count);
    el.addressCommentsBtn.disabled = count === 0 || state.dispatching;
    el.addressCommentsBtn.textContent = state.dispatching
      ? 'Addressing comments…'
      : count > 0
        ? `Address comments (${count})`
        : 'Address comments';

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

  el.addressCommentsBtn.addEventListener('click', async () => {
    if (state.dispatching || state.comments.length === 0) return;
    state.dispatching = true;
    renderDrawer();

    try {
      const commentsBatch = state.comments.map((c) => ({ ...c }));
      const referencedSnapIds = new Set(commentsBatch.map((c) => c.snapshotId).filter(Boolean));
      const compactSnapshots = state.snapshots
        .filter((s) => referencedSnapIds.has(s.id))
        .map(({ nodes: _omit, ...meta }) => meta);

      const annotatedPngs = {};
      for (const snapId of referencedSnapIds) {
        const dataUrl = await ctx.renderAnnotatedPngDataUrl?.(snapId).catch(() => null);
        if (dataUrl) annotatedPngs[snapId] = dataUrl;
      }

      const prepared = await callTool('prepare_feedback_batch', {
        snapshots: compactSnapshots,
        comments: commentsBatch,
        annotatedPngs,
      });

      const prompt = prepared?.prompt;
      const title = prepared?.title || `Git Good UI Fix (${commentsBatch.length} comments)`;
      if (!prompt) throw new Error('Failed to build Swarm feedback prompt');

      // Kick off a new Jetski conversation via host messaging (aux_pane) or agentapi CLI fallback (global)
      const caps = app.getHostCapabilities?.() || {};
      let convId = null;
      let launched = false;

      if (caps.message) {
        try {
          const res = await app.sendMessage({
            role: 'user',
            content: [{ type: 'text', text: prompt }],
            _meta: { 'com.google.antigravity/message': { target: 'new' } },
          });
          if (!res?.isError) {
            convId = res?._meta?.['com.google.antigravity/message']?.conversationId || null;
            launched = true;
          }
        } catch {
          launched = false;
        }
      }

      if (!launched) {
        const spawned = await callTool('spawn_swarm_conversation', { title, prompt, model: 'pro' });
        convId = spawned?.conversationId || null;
        launched = Boolean(spawned?.ok);
      }

      if (!launched) {
        throw new Error('Could not start a new Swarm conversation');
      }

      const count = commentsBatch.length;
      state.dispatching = false;
      ctx.clearInMemoryFeedback?.();
      showToast(
        `Started Swarm Harder for ${count} comment${count === 1 ? '' : 's'}${convId ? ` (${convId.slice(0, 8)})` : ''} — ready for new feedback`,
        'ok',
      );
    } catch (err) {
      state.dispatching = false;
      renderDrawer();
      showBanner(`Address comments failed: ${err.message}`, 'error');
    }
  });

  ctx.renderDrawer = renderDrawer;
  ctx.deleteComment = deleteComment;
}
