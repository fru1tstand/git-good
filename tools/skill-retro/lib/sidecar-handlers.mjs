/**
 * Action handlers for the Skill Retro Antigravity plugin sidecar daemon.
 * Keeps ConversationService HTTP calls and partial-failure-safe batch archiving
 * modular and out of sidecar-sync.mjs.
 */

import { createCodedError } from './paths.mjs';

const MAX_ARCHIVE_IDS = 100;
const nn = (v) => (typeof v === 'string' && v.trim() ? v.trim() : null);

function tryParseJsonError(raw) {
  const trimmed = String(raw ?? '').trim();
  if (!trimmed) return '';
  try {
    const parsed = JSON.parse(trimmed);
    if (typeof parsed?.error === 'string' && parsed.error.trim()) return parsed.error.trim();
    if (typeof parsed?.message === 'string' && parsed.message.trim()) return parsed.message.trim();
  } catch { /* not JSON */ }
  return trimmed;
}

export function createSidecarHandlers({ lsAddress, csrfToken, resolveDefaultProjectId, fetchImpl = globalThis.fetch } = {}) {
  const lsConfigured = Boolean(lsAddress);
  const hasCsrfToken = Boolean(csrfToken);

  async function callConversationService(method, body, { timeoutMs = 15_000 } = {}) {
    if (!lsConfigured || !hasCsrfToken || typeof fetchImpl !== 'function') {
      throw createCodedError('ANTIGRAVITY_LS_ADDRESS / ANTIGRAVITY_CSRF_TOKEN not configured in sidecar environment', 'LS_NOT_CONFIGURED');
    }
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const resp = await fetchImpl(`http://${lsAddress}/product.v1.ConversationService/${method}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Connect-Protocol-Version': '1',
          'x-antigravity-csrf-token': csrfToken,
        },
        body: JSON.stringify(body || {}),
        signal: controller.signal,
      });
      const text = await resp.text();
      if (!resp.ok) {
        throw createCodedError(`ConversationService/${method} failed: ${tryParseJsonError(text) || `HTTP ${resp.status}`}`, 'SERVICE_ERROR');
      }
      return text ? JSON.parse(text) : {};
    } finally {
      clearTimeout(timer);
    }
  }

  async function handleSyncConversations(payload = {}) {
    const includeArchived = payload.includeArchived !== undefined ? Boolean(payload.includeArchived) : true;
    const maxPages = Math.max(1, Math.min(50, Number(payload.maxPages) || 15));
    const seenTokens = new Set();
    const conversations = [];
    let pageToken = null;

    for (let page = 0; page < maxPages; page += 1) {
      const data = await callConversationService('ListConversations', {
        pageSize: 100,
        includeArchived,
        ...(pageToken ? { pageToken } : {}),
      });
      for (const c of Array.isArray(data?.conversations) ? data.conversations : []) {
        const id = nn(c?.id);
        if (!id) continue;
        const metaTags = Array.isArray(c?.metadata?.tags) ? c.metadata.tags : [];
        const annTags = Array.isArray(c?.annotations?.tags) ? c.annotations.tags : [];
        conversations.push({
          id,
          title: nn(c?.annotations?.title) || nn(c?.state?.summary) || nn(c?.title) || null,
          summary: nn(c?.state?.summary) || null,
          projectId: nn(c?.metadata?.projectId) || nn(c?.projectId) || null,
          archived: Boolean(c?.annotations?.archived),
          tags: [...metaTags, ...annTags].filter((t) => typeof t === 'string' && t.trim()),
          parentConversationId: nn(c?.metadata?.parentConversationId) || null,
          rootConversationId: nn(c?.metadata?.rootConversationId) || null,
          createTime: nn(c?.metadata?.createTime) || null,
          updateTime: nn(c?.state?.updateTime) || null,
        });
      }
      const next = nn(data?.nextPageToken);
      if (!next || seenTokens.has(next)) break;
      seenTokens.add(next);
      pageToken = next;
    }

    return { ok: true, conversations, count: conversations.length };
  }

  async function handleCreateConversation(payload = {}) {
    const prompt = String(payload.prompt ?? '').trim();
    if (!prompt) throw createCodedError('Non-empty prompt is required', 'INVALID_ARGUMENT');
    const title = String(payload.title || 'Skill Retro').replace(/[\r\n\0]+/g, ' ').trim().slice(0, 140);
    const model = String(payload.model || 'gemini-4-hydrogen-high').trim() || 'gemini-4-hydrogen-high';
    const tags = Array.isArray(payload.tags) ? payload.tags.map(String).filter(Boolean) : [];
    const resolvedProjectId = String(payload.projectId || '').trim() || resolveDefaultProjectId();

    const data = await callConversationService('CreateConversation', {
      title, model, tags, prompt: [{ text: prompt }],
      ...(resolvedProjectId ? { projectId: resolvedProjectId } : {}),
    }, { timeoutMs: 20_000 });
    return { ok: true, conversationId: nn(data?.conversation?.id) || nn(data?.id) || null, via: 'sidecar' };
  }

  async function handleArchiveConversations(payload = {}) {
    if (!Array.isArray(payload.conversationIds)) {
      throw createCodedError('conversationIds must be a non-empty array of strings', 'INVALID_ARGUMENT');
    }
    const conversationIds = [...new Set(payload.conversationIds.map((id) => nn(id)).filter(Boolean))];
    if (!conversationIds.length) throw createCodedError('conversationIds must contain at least one non-empty ID', 'INVALID_ARGUMENT');
    if (conversationIds.length > MAX_ARCHIVE_IDS) {
      throw createCodedError(`conversationIds exceeds maximum batch size of ${MAX_ARCHIVE_IDS}`, 'INVALID_ARGUMENT');
    }

    const archived = payload.archived !== false;
    const succeeded = [];
    const failed = [];
    for (const conversationId of conversationIds) {
      try {
        await callConversationService('UpdateConversation', { conversationId, annotations: { archived } }, { timeoutMs: 15_000 });
        succeeded.push(conversationId);
      } catch (err) {
        failed.push({ id: conversationId, error: err?.message || String(err) });
      }
    }

    // Always return ok:true so sidecar-ipc delivers partial succeeded/failed lists intact.
    return { ok: true, allArchived: failed.length === 0, archived, archivedCount: succeeded.length, succeeded, failed };
  }

  return { handleSyncConversations, handleCreateConversation, handleArchiveConversations };
}
