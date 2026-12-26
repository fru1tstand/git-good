/**
 * SQLite CRUD for element-anchored UI feedback comments (ui_feedback_comments)
 * and swarm-harder dispatch prompt builder targeting tools/skill-retro/.
 */

import crypto from 'node:crypto';
import { createCodedError, SAFE_ID_RE } from './paths.mjs';

const SELECT_ALL_SQL = `
  SELECT uid, target_id AS targetId, tab, selector, source_file AS sourceFile,
         text_snippet AS textSnippet, viewport, comment_text AS commentText,
         created_at AS createdAt, updated_at AS updatedAt
  FROM ui_feedback_comments
  ORDER BY created_at ASC
`;

export function createUiFeedbackStore(db) {
  function listComments() {
    return db.prepare(SELECT_ALL_SQL).all();
  }

  function saveComment({ uid, targetId, tab, selector, sourceFile, textSnippet, viewport, commentText } = {}) {
    const cleanTarget = String(targetId || '').trim();
    const cleanTab = String(tab || '').trim();
    const cleanSelector = String(selector || '').trim();
    const cleanComment = String(commentText || '').trim();
    if (!cleanTarget || !cleanTab || !cleanSelector || !cleanComment) {
      throw createCodedError('targetId, tab, selector, and non-empty commentText are required', 'INVALID_ARGUMENT');
    }

    const nowIso = new Date().toISOString();
    const reqUid = typeof uid === 'string' && SAFE_ID_RE.test(uid.trim()) ? uid.trim() : '';
    const existing = reqUid ? db.prepare('SELECT uid, created_at FROM ui_feedback_comments WHERE uid = ?').get(reqUid) : null;
    const finalUid = existing ? existing.uid : reqUid || `uifb_${Date.now()}_${crypto.randomBytes(3).toString('hex')}`;
    const createdAt = existing?.created_at || nowIso;

    db.prepare(`
      INSERT OR REPLACE INTO ui_feedback_comments (
        uid, target_id, tab, selector, source_file, text_snippet, viewport, comment_text, created_at, updated_at
      ) VALUES (?,?,?,?,?,?,?,?,?,?)
    `).run(
      finalUid,
      cleanTarget,
      cleanTab,
      cleanSelector,
      sourceFile ? String(sourceFile).trim() : null,
      textSnippet ? String(textSnippet).trim().slice(0, 200) : null,
      viewport ? String(viewport).trim().slice(0, 80) : null,
      cleanComment,
      createdAt,
      nowIso,
    );

    const comments = listComments();
    const comment = comments.find((c) => c.uid === finalUid) || null;
    return { comment, comments };
  }

  function deleteComments({ uid, uids } = {}) {
    const list = [];
    if (typeof uid === 'string' && uid.trim()) list.push(uid.trim());
    if (Array.isArray(uids)) {
      for (const item of uids) {
        if (typeof item === 'string' && item.trim() && !list.includes(item.trim())) {
          list.push(item.trim());
        }
      }
    }
    if (!list.length) return { deleted: 0, comments: listComments() };
    const ph = list.map(() => '?').join(',');
    const info = db.prepare(`DELETE FROM ui_feedback_comments WHERE uid IN (${ph})`).run(...list);
    return { deleted: info.changes || 0, comments: listComments() };
  }

  function clearComments() {
    db.prepare('DELETE FROM ui_feedback_comments').run();
    return { cleared: true, comments: [] };
  }

  function prepareUiFeedbackPrompt({ uids } = {}) {
    const all = listComments();
    const filterSet = Array.isArray(uids) && uids.length ? new Set(uids.map(String)) : null;
    const selected = filterSet ? all.filter((c) => filterSet.has(c.uid)) : all;
    if (!selected.length) {
      throw createCodedError('No UI feedback comments selected', 'INVALID_ARGUMENT');
    }

    const title = `Skill Retro UI Feedback (${selected.length} comment${selected.length === 1 ? '' : 's'})`;
    const items = selected.map((c, idx) => {
      const parts = [
        `${idx + 1}. [${c.tab}] target=${c.targetId} (${c.selector})`,
        c.sourceFile ? `source=${c.sourceFile}` : null,
        c.viewport ? `viewport=${c.viewport}` : null,
        c.textSnippet ? `snippet="${c.textSnippet}"` : null,
        `   Comment: ${c.commentText}`,
      ].filter(Boolean);
      return parts.join('\n   ');
    });

    const prompt = [
      `Run the \`swarm-harder\` skill to address ${selected.length} Skill Retro UI feedback item(s) under \`tools/skill-retro/\`.`,
      '',
      'Feedback Items:',
      items.join('\n'),
      '',
      'Instructions:',
      '1. Inspect the mapped `tools/skill-retro/ui/` (and any related `tools/skill-retro/lib/`) files.',
      '2. Keep files modular (<= ~300 lines) and zero imports from `tools/design-reviewer/`.',
      '3. Run `npm run build:ui` and `npm test` inside `tools/skill-retro/`, plus `node tools/scripts/audit-hygiene.mjs`.',
    ].join('\n');

    return {
      commentCount: selected.length,
      uids: selected.map((c) => c.uid),
      title,
      prompt,
    };
  }

  return { listComments, saveComment, deleteComments, clearComments, prepareUiFeedbackPrompt };
}
