/**
 * Right-click element-anchored UI feedback popover & persistent Feedback Drawer.
 * Overlays live directly under #appShell outside re-rendered tab panels.
 */

import { copyText, escapeHtml } from './charts.js';
import { collectTargetChain, resolveTargetMeta } from './target-map.js';

export function initFeedbackUi(ctx) {
  const {
    appShell, callTool, getActiveTab, getSidecarAlive, getHasMessageCap,
    appSendMessage, onCommentsChanged, showToast, showBanner, showPromptPreview,
  } = ctx;

  const q = (id) => document.getElementById(id);
  const highlightBox = q('uiHighlightBox');
  const popover = q('uiCommentPopover');
  const drawer = q('uiFeedbackDrawer');
  const chipsHost = q('popoverTargetChips');
  const sourceLine = q('popoverSourceLine');
  const existingHost = q('popoverExistingList');
  const commentInput = q('popoverCommentInput');
  const badgeEl = q('feedbackCountBadge');
  const drawerCountEl = q('drawerCountPill');
  const drawerListEl = q('drawerCommentsList');
  const dispatchBtn = q('dispatchUiFeedbackBtn');

  let comments = [];
  let currentChain = [];
  let selectedIdx = 0;
  let editingUid = null;

  function updateCounts() {
    const n = comments.length;
    badgeEl.textContent = String(n);
    drawerCountEl.textContent = String(n);
    dispatchBtn.textContent = `Address UI Feedback (${n})`;
    dispatchBtn.disabled = n === 0;
    q('drawerCopyBtn').disabled = n === 0;
    q('drawerClearBtn').disabled = n === 0;
  }

  function positionHighlight(targetEl) {
    if (!targetEl || typeof targetEl.getBoundingClientRect !== 'function') {
      highlightBox.classList.add('hidden');
      return;
    }
    const r = targetEl.getBoundingClientRect();
    if (r.width === 0 && r.height === 0) {
      highlightBox.classList.add('hidden');
      return;
    }
    highlightBox.style.left = `${Math.max(2, r.left - 2)}px`;
    highlightBox.style.top = `${Math.max(2, r.top - 2)}px`;
    highlightBox.style.width = `${Math.min(window.innerWidth - 4, r.width + 4)}px`;
    highlightBox.style.height = `${Math.min(window.innerHeight - 4, r.height + 4)}px`;
    highlightBox.classList.remove('hidden');
  }

  function positionPopover(clientX, clientY) {
    popover.classList.remove('hidden');
    const pw = popover.offsetWidth || 320;
    const ph = popover.offsetHeight || 240;
    const left = Math.max(8, Math.min(window.innerWidth - pw - 8, clientX + 10));
    const top = Math.max(8, Math.min(window.innerHeight - ph - 8, clientY + 10));
    popover.style.left = `${left}px`;
    popover.style.top = `${top}px`;
  }

  function renderPopoverTarget() {
    const item = currentChain[selectedIdx] || currentChain[0];
    if (!item) return;
    chipsHost.innerHTML = currentChain.map((c, idx) => `
      <button type="button" class="target-chip ${idx === selectedIdx ? 'active' : ''}" data-chain-idx="${idx}">
        ${escapeHtml(c.label)}
      </button>`).join('');
    sourceLine.textContent = `${item.sourceFile} · ${item.targetId}`;
    positionHighlight(item.element);

    const existing = comments.filter((c) => c.targetId === item.targetId);
    existingHost.classList.toggle('hidden', existing.length === 0);
    existingHost.innerHTML = existing.map((c) => `
      <div class="popover-existing-item">${escapeHtml(c.commentText)}</div>`).join('');
  }

  function closePopover() {
    popover.classList.add('hidden');
    highlightBox.classList.add('hidden');
    editingUid = null;
    commentInput.value = '';
  }

  function renderDrawer() {
    updateCounts();
    if (!comments.length) {
      drawerListEl.innerHTML = '<div class="chart-empty">No open UI feedback comments yet.</div>';
      return;
    }
    drawerListEl.innerHTML = comments.map((c) => {
      const meta = resolveTargetMeta(c.targetId);
      return `
        <article class="drawer-item" data-uid="${escapeHtml(c.uid)}">
          <div class="drawer-item-head">
            <span class="badge badge-warn">${escapeHtml(meta.label)}</span>
            <div class="toolbar-group">
              <button type="button" class="btn btn-ghost btn-sm" data-action="edit-comment" data-uid="${escapeHtml(c.uid)}">Edit</button>
              <button type="button" class="btn btn-ghost btn-sm" data-action="delete-comment" data-uid="${escapeHtml(c.uid)}">✕</button>
            </div>
          </div>
          <div class="tiny muted mono">${escapeHtml(c.tab)} · ${escapeHtml(c.sourceFile || meta.sourceFile)}</div>
          ${c.textSnippet ? `<div class="tiny muted">“${escapeHtml(c.textSnippet)}”</div>` : ''}
          <div>${escapeHtml(c.commentText)}</div>
        </article>`;
    }).join('');
  }

  function setComments(next = []) {
    comments = Array.isArray(next) ? next : [];
    renderDrawer();
    onCommentsChanged?.(comments);
  }

  async function savePopoverComment() {
    const text = commentInput.value.trim();
    const target = currentChain[selectedIdx] || currentChain[0];
    if (!text || !target) return;
    try {
      const res = await callTool('app_save_ui_comment', {
        uid: editingUid || undefined,
        targetId: target.targetId,
        tab: getActiveTab(),
        selector: target.selector,
        sourceFile: target.sourceFile,
        textSnippet: target.textSnippet,
        viewport: `${window.innerWidth}x${window.innerHeight}`,
        commentText: text,
      });
      setComments(res.comments || []);
      closePopover();
      showToast(editingUid ? 'UI feedback updated' : 'UI feedback saved', 'ok');
    } catch (err) {
      showBanner(`Save UI comment failed: ${err.message}`, 'error');
    }
  }

  async function dispatchFeedback() {
    try {
      const prep = await callTool('app_prepare_ui_feedback_prompt', {});
      if (!prep?.commentCount) return showToast('No open UI comments to dispatch');

      if (getSidecarAlive()) {
        const launch = await callTool('app_launch_conversation', {
          title: prep.title || `Skill Retro UI Polish (${prep.commentCount})`,
          prompt: prep.prompt,
          model: 'gemini-4-hydrogen-high',
          tags: ['skill-retro', 'ui-feedback'],
          uiCommentUids: prep.uids,
        });
        if (launch?.ok) {
          setComments(launch.remainingUiComments || []);
          drawer.classList.add('hidden');
          const cid = launch.conversationId ? ` · ${launch.conversationId.slice(0, 8)}` : '';
          showToast(`Launched UI Feedback (${prep.commentCount}) via Sidecar${cid}`, 'ok');
          return;
        }
      }

      if (getHasMessageCap()) {
        await appSendMessage(prep.prompt);
        const delRes = await callTool('app_delete_ui_comment', { uids: prep.uids });
        setComments(delRes.comments || []);
        drawer.classList.add('hidden');
        showToast(`Dispatched UI Feedback (${prep.commentCount})`, 'ok');
        return;
      }

      const copied = await copyText(prep.prompt);
      showPromptPreview(`${prep.title || 'UI Feedback'} (${prep.commentCount} comments)`, prep.prompt);
      showToast(copied ? 'Copied UI feedback prompt — paste in a new chat (comments kept)' : 'Prompt ready below (comments kept)', copied ? 'ok' : '');
    } catch (err) {
      showBanner(`Feedback dispatch failed: ${err.message}`, 'error');
    }
  }

  appShell.addEventListener('contextmenu', (e) => {
    if (e.target.closest('input, textarea, select, [contenteditable], #uiCommentPopover, #uiFeedbackDrawer')) return;
    e.preventDefault();
    currentChain = collectTargetChain(e.target, appShell);
    selectedIdx = 0;
    editingUid = null;
    commentInput.value = '';
    renderPopoverTarget();
    positionPopover(e.clientX, e.clientY);
    commentInput.focus();
  });

  chipsHost.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-chain-idx]');
    if (!btn) return;
    selectedIdx = Number(btn.dataset.chainIdx) || 0;
    renderPopoverTarget();
  });

  commentInput.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') { e.preventDefault(); void savePopoverComment(); }
    else if (e.key === 'Escape') { e.preventDefault(); closePopover(); }
  });

  q('popoverSaveBtn').addEventListener('click', () => void savePopoverComment());
  q('popoverCancelBtn').addEventListener('click', closePopover);
  q('popoverCloseBtn').addEventListener('click', closePopover);
  q('toggleFeedbackDrawerBtn').addEventListener('click', () => drawer.classList.toggle('hidden'));
  q('drawerCloseBtn').addEventListener('click', () => drawer.classList.add('hidden'));

  drawerListEl.addEventListener('click', async (e) => {
    const btn = e.target.closest('[data-action]');
    if (!btn) return;
    const uid = btn.dataset.uid;
    if (btn.dataset.action === 'delete-comment') {
      try {
        const res = await callTool('app_delete_ui_comment', { uid });
        setComments(res.comments || []);
      } catch (err) { showBanner(`Delete failed: ${err.message}`, 'error'); }
    } else if (btn.dataset.action === 'edit-comment') {
      const c = comments.find((item) => item.uid === uid);
      if (!c) return;
      const meta = resolveTargetMeta(c.targetId);
      const targetEl = appShell.querySelector(`[data-ui-target="${CSS.escape(c.targetId)}"]`);
      currentChain = [{ targetId: c.targetId, label: meta.label, sourceFile: c.sourceFile || meta.sourceFile, element: targetEl, selector: c.selector, textSnippet: c.textSnippet || '' }];
      selectedIdx = 0;
      editingUid = c.uid;
      commentInput.value = c.commentText || '';
      renderPopoverTarget();
      const rect = targetEl?.getBoundingClientRect();
      positionPopover(rect ? rect.left + 12 : Math.max(20, window.innerWidth / 2 - 160), rect ? rect.top + 12 : 90);
      commentInput.focus();
    }
  });

  q('drawerClearBtn').addEventListener('click', async () => {
    try {
      const res = await callTool('app_clear_ui_comments', {});
      setComments(res.comments || []);
      showToast('Cleared UI feedback comments', 'ok');
    } catch (err) { showBanner(`Clear failed: ${err.message}`, 'error'); }
  });

  q('drawerCopyBtn').addEventListener('click', async () => {
    try {
      const prep = await callTool('app_prepare_ui_feedback_prompt', {});
      const copied = await copyText(prep.prompt);
      showPromptPreview(`${prep.title || 'UI Feedback'} (${prep.commentCount} comments)`, prep.prompt);
      showToast(copied ? 'Copied UI feedback prompt' : 'Prompt ready below', copied ? 'ok' : '');
    } catch (err) { showBanner(`Prepare prompt failed: ${err.message}`, 'error'); }
  });

  dispatchBtn.addEventListener('click', () => void dispatchFeedback());
  window.addEventListener('resize', () => { if (!popover.classList.contains('hidden')) closePopover(); });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && !popover.classList.contains('hidden')) closePopover(); });

  return { setComments, closePopover, openDrawer: () => drawer.classList.remove('hidden') };
}
