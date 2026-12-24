/**
 * Stateless in-memory feedback batch formatter and Antigravity/Jetski Swarm conversation spawner.
 *
 * Keeps comments out of shared `.design-review/session.json` / `feedback.json` / `feedback.md`
 * so concurrent Swarm fix conversations never clash with ongoing feedback capture.
 * Annotated screenshots (when supplied) are written strictly into an immutable per-batch
 * directory `.design-review/batches/<batchId>/`.
 */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { createSourceResolver } from '../source-resolver.mjs';
import { VALID_ROUTE_IDS } from './route-catalog.mjs';
import {
  assertSafeId,
  createCodedError,
  decodePngDataUrl,
  getPaths,
  resolveJailedSnapshotPath,
  writeFileAtomic,
} from './paths.mjs';

const execFileAsync = promisify(execFile);
const IS_WIN = process.platform === 'win32';
const SAFE_MODEL_RE = /^[a-zA-Z0-9._-]{1,64}$/;
const MAX_WIN_CLI_PROMPT_CHARS = 20_000;

function tryExtractJsonError(raw) {
  const trimmed = String(raw ?? '').trim();
  if (!trimmed) return '';
  try {
    const parsed = JSON.parse(trimmed);
    if (typeof parsed?.error === 'string' && parsed.error.trim()) return parsed.error.trim();
    if (typeof parsed?.message === 'string' && parsed.message.trim()) return parsed.message.trim();
  } catch { /* not JSON */ }
  return '';
}

export function extractCommandError(err) {
  if (!err) return 'Unknown error';
  const stderr = err?.stderr?.toString?.().trim() || '';
  const stdout = err?.stdout?.toString?.().trim() || '';
  const jsonErr = tryExtractJsonError(stderr) || tryExtractJsonError(stdout);
  if (jsonErr) return jsonErr;
  if (stderr) return stderr;
  if (stdout) return stdout;
  const msg = String(err?.message || err).trim();
  // Avoid dumping a multi-KB prompt embedded in Node's "Command failed: <cmd> <args>" line
  if (msg.startsWith('Command failed:') && msg.length > 320) {
    const codePart = err?.code !== undefined ? ` (exit ${err.code})` : '';
    return `${msg.slice(0, 280)}…${codePart}`;
  }
  return msg;
}

export function resolveAgentApiInvocation() {
  if (!IS_WIN) return { cmd: 'agentapi', prefixArgs: [] };
  const batCandidates = [
    path.join(os.homedir(), '.gemini', 'antigravity', 'bin', 'agentapi.bat'),
    ...(process.env.PATH || '').split(path.delimiter).filter(Boolean).map((d) => path.join(d, 'agentapi.bat')),
  ];
  for (const batPath of batCandidates) {
    if (!fs.existsSync(batPath)) continue;
    try {
      const content = fs.readFileSync(batPath, 'utf8');
      const m = /"([^"]+language_server\.exe)"\s+agentapi/i.exec(content);
      if (m && fs.existsSync(m[1])) {
        return { cmd: m[1], prefixArgs: ['agentapi'] };
      }
    } catch { /* fall through */ }
  }
  return { cmd: 'agentapi', prefixArgs: [] };
}

function formatViewportDesc(snap) {
  const parts = [];
  if (snap?.deviceModel || snap?.deviceSerial) parts.push(snap.deviceModel || snap.deviceSerial);
  const w = Number(snap?.screenSize?.width || 0);
  const h = Number(snap?.screenSize?.height || 0);
  const density = Number(snap?.density || 0);
  if (w > 0 && h > 0) {
    if (density > 0) {
      const wDp = Math.round(w / density);
      const hDp = Math.round(h / density);
      const posture = wDp >= 580 ? 'unfolded' : wDp <= 360 ? 'folded-compact' : 'phone/folded';
      parts.push(`${w}×${h}px (${wDp}×${hDp}dp · ${density}x · ${posture})`);
    } else {
      parts.push(`${w}×${h}px`);
    }
  }
  return parts.join(' · ');
}

export function createFeedbackBatchService({ repoRoot, execRunner, draftStore, fetchImpl } = {}) {
  const paths = getPaths(repoRoot);
  const batchesRootDir = path.join(paths.reviewDir, 'batches');
  const sourceResolver = createSourceResolver({ repoRoot: paths.repoRoot });
  const hasCustomExecRunner = typeof execRunner === 'function';
  const runExec = execRunner || (async (cmd, args, opts = {}) => execFileAsync(cmd, args, { windowsHide: true, ...opts }));
  const doFetch = fetchImpl || globalThis.fetch;

  function safeResolve(target) {
    try { return sourceResolver.resolveTarget(target) || {}; }
    catch { return {}; }
  }

  function safeResolveRoute(routeName) {
    try { return sourceResolver.resolveRoute(routeName) || {}; }
    catch { return {}; }
  }

  function prepareFeedbackBatch({ snapshots = [], comments = [], annotatedPngs = {} } = {}) {
    if (!Array.isArray(comments) || comments.length === 0) {
      throw createCodedError('At least one comment is required to prepare a feedback batch', 'INVALID_ARGUMENT');
    }

    const batchId = `batch_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
    const batchDir = path.join(batchesRootDir, batchId);
    const snapList = Array.isArray(snapshots) ? snapshots : [];
    const snapsById = new Map(snapList.filter((s) => s?.id).map((s) => [s.id, s]));

    // Write immutable per-batch annotated PNGs only for snapshots referenced by comments
    const referencedSnapIds = new Set(comments.map((c) => c?.snapshotId).filter(Boolean));
    const annotatedPaths = {};
    fs.mkdirSync(batchDir, { recursive: true });
    for (const snapId of referencedSnapIds) {
      assertSafeId(snapId, 'snapshotId');
      const dataUrl = annotatedPngs && typeof annotatedPngs === 'object' ? annotatedPngs[snapId] : null;
      let buf = null;
      if (typeof dataUrl === 'string' && dataUrl) {
        buf = decodePngDataUrl(dataUrl);
      } else if (draftStore?.readDraftSnapshotBuffer) {
        buf = draftStore.readDraftSnapshotBuffer(snapId);
      }
      if (!buf) continue;
      const fileName = `${snapId}.annotated.png`;
      fs.writeFileSync(resolveJailedSnapshotPath(batchDir, fileName), buf);
      annotatedPaths[snapId] = `.design-review/batches/${batchId}/${fileName}`;
    }

    // Group comments by snapshotId preserving order
    const groups = new Map();
    const groupOrder = [];
    for (const raw of comments) {
      const text = String(raw?.text ?? '').trim();
      if (!text) continue;
      const snapId = raw.snapshotId || 'unattached';
      if (!groups.has(snapId)) {
        groups.set(snapId, []);
        groupOrder.push(snapId);
      }
      groups.get(snapId).push({ ...raw, text });
    }
    if (groupOrder.length === 0) {
      throw createCodedError('Comments must contain non-empty text', 'INVALID_ARGUMENT');
    }

    const lines = [
      'Run the `swarm-harder` skill (`.agents/skills/swarm-harder/SKILL.md`) to address the Git Good on-device UI feedback batch below.',
      '',
      'All feedback items, pre-resolved source/doc/prototype pointers, and annotated screenshot paths for this batch are inline below.',
      'Do NOT read `.design-review/feedback.json` and do NOT call `mark_comment_resolved` — this batch is self-contained so concurrent feedback sessions never clash.',
      '',
      '## Feedback Loop Rules (Overlay on `swarm-harder`)',
      '- **Coordinator hygiene:** Follow `swarm-harder` strictly — stay a pure pipeline orchestrator (never read repo files, docs, screenshots, or run builds yourself; delegate all repo work to workers). Keep `architect`/`reviewer` on `Gemini Neon (High)` and `impl` workers on `Gemini Hydrogen (High)`.',
      '- **Step 1 Smart LGTM Gate:** Have `@architect` inspect the inline comments, annotated screenshot(s), and code/docs (following `.agents/skills/iterate-feedback/SKILL.md`, `compose-mvvm-slice`, and `verify-module`) and classify the batch:',
      '  - **`CLEAR` (Auto-proceed):** Every comment is unambiguous from the comment + mock/spec/code (no creative direction guesswork, doc conflicts, or cross-layer tradeoffs). Post the concise Alignment Brief to the user for visibility and proceed straight to Step 2 without waiting for LGTM.',
      '  - **`NEEDS_ALIGNMENT` (Pause for LGTM):** Any comment is ambiguous, open-ended/creative, conflicts with docs/prototype, or requires domain/UX tradeoffs. Relay `@architect`\'s Alignment Brief verbatim to the user and wait for explicit LGTM before Step 2.',
      '- **Step 3 Build, Verify & On-Device Visual Proof (final `inherit` worker):**',
      '  - Enforce Obsidian Forge tokens from `:core:ui-common`, `< 300`-line Kotlin files, and `@Preview`s (`344dp`/`390dp`/`674dp`).',
      '  - Never run Gradle concurrently across workers. Run `node tools/scripts/audit-hygiene.mjs` and check `adb devices` (retry with `BypassSandbox: true` if sandbox-blocked).',
      '  - Run **one** combined Gradle command via `node tools/scripts/gradle.mjs`: if an online device is attached, run `:checkModuleBoundaries <affected test tasks> :app:installDebug`; otherwise run `:checkModuleBoundaries <affected test tasks> :app:assembleDebug`.',
      '  - If an online device is attached, launch the target screen and capture a post-fix verification screenshot for `@reviewer` using the `adb-snap.mjs` command listed under the screen below (saving to the worker\'s `<appData>/brain/<conversation id>/` folder) and post it on the board as `Screenshot: <absolute path> | <short summary>` so it appears in the Swarm UI timeline.',
      '- **Step 4 Visual + Code Review (`@reviewer`):** Inspect **both** the `git diff` + test/hygiene evidence AND the post-fix on-device screenshot (when captured) against the before-screenshot(s), Step 1 intent, and `.swarm-harder-plan.md`.',
      '- **Step 5 Cleanup & Scoped Auto-Commit (VCS):** Only after `@reviewer` posts `PASS` / `PASS WITH NITS` and `.swarm-harder-plan.md` is deleted, have the waiting `inherit` `impl` worker:',
      '  1. Stage **only** the exact files created/modified by this run (`git add -- <explicit paths>`, NEVER `git add -A` or `git add .`) so any pre-existing unrelated edits stay untouched.',
      '  2. Confirm `git diff --cached --name-only` contains ZERO `.design-review/`, `training_data/`, `build/sim-reports/`, or `.swarm-harder-plan.md` paths.',
      '  3. Create a conventional git commit on the current branch summarizing the addressed feedback items (e.g. `fix(<scope>): <summary>` with bullet points per item) and report the commit SHA.',
      '',
      '---',
      '',
      `# Feedback Batch (\`${batchId}\`)`,
      '',
    ];

    let seq = 0;
    const routesSet = new Set();
    for (const snapId of groupOrder) {
      const snap = snapsById.get(snapId) || {};
      const items = groups.get(snapId);
      const routeName = snap.activeRoute || items[0]?.routeName || 'UnknownScreen';
      routesSet.add(routeName);
      const routeCtx = safeResolveRoute(routeName);
      const deviceDesc = formatViewportDesc(snap);

      lines.push(`## Screen: \`${routeName}\`${routeCtx.title ? ` — ${routeCtx.title}` : ''}${deviceDesc ? ` (${deviceDesc})` : ''}`);
      if (annotatedPaths[snapId]) {
        lines.push(`- **Annotated Screenshot:** \`${annotatedPaths[snapId]}\``);
      }
      const sc = snap.stateContext;
      const validRoute = VALID_ROUTE_IDS.has(routeName) ? routeName : null;
      if (validRoute || sc?.pinnedClockDate) {
        const snapArgs = [
          validRoute ? `--route ${validRoute}` : '',
          sc?.pinnedClockDate ? `--clock-date ${sc.pinnedClockDate}` : '',
          `--out-dir "<worker brain dir>"`,
          `--name "after_${batchId}"`,
        ].filter(Boolean).join(' ');
        lines.push(`- **Verify Launch Command:** \`node tools/scripts/adb-snap.mjs ${snapArgs}\``);
      }
      if (routeCtx.module) {
        lines.push(`- **Module:** \`${routeCtx.module}\``);
      }
      if (Array.isArray(routeCtx.screenFiles) && routeCtx.screenFiles.length > 0) {
        lines.push(`- **Screen Files:** ${routeCtx.screenFiles.map((f) => `\`${f}\``).join(', ')}`);
      }
      if (Array.isArray(routeCtx.previewsFiles) && routeCtx.previewsFiles.length > 0) {
        lines.push(`- **Previews:** ${routeCtx.previewsFiles.map((f) => `\`${f}\``).join(', ')}`);
      }
      if (routeCtx.prototypeRef) {
        lines.push(`- **Prototype Ref:** \`${routeCtx.prototypeRef}\``);
      }
      if (Array.isArray(routeCtx.docRefs) && routeCtx.docRefs.length > 0) {
        lines.push(`- **Relevant Docs:** ${routeCtx.docRefs.map((d) => `\`${d}\``).join(', ')}`);
      }
      if (sc?.pinnedClockDate || sc?.scenario || sc?.uiStateHint) {
        const parts = [];
        if (sc.pinnedClockDate) parts.push(`Day T: \`${sc.pinnedClockDate}\``);
        if (sc.scenario) parts.push(`Scenario: \`${sc.scenario}\``);
        if (sc.uiStateHint) parts.push(sc.uiStateHint);
        lines.push(`- **State Context:** ${parts.join(' · ')}`);
      }
      if (snap.debugState && typeof snap.debugState === 'object') {
        lines.push(`- **Debug State:** \`${JSON.stringify(snap.debugState)}\``);
      }
      lines.push('');

      for (const c of items) {
        seq += 1;
        const cRoute = c.routeName || routeName;
        const ancestorTags = Array.isArray(c.ancestorTags) ? c.ancestorTags.map(String) : [];
        const resolved = safeResolve({
          routeName: cRoute,
          testTag: c.testTag || null,
          ancestorTags,
          designId: c.designId || '',
        });

        lines.push(`### ${seq}. \`${c.designId || c.testTag || 'Element'}\` — ${c.label || c.component || 'View'}`);
        lines.push(`- **Feedback:** ${c.text}`);
        lines.push(`- **Route:** \`gg_route:${cRoute}\``);
        if (c.testTag) lines.push(`- **TestTag:** \`${c.testTag}\``);
        if (ancestorTags.length > 0) lines.push(`- **Ancestors:** \`${ancestorTags.join(' → ')}\``);
        if (c.textSnippet) lines.push(`- **Visible Text:** "${c.textSnippet}"`);
        if (c.bounds && typeof c.bounds === 'object') {
          const { left, top, right, bottom, width, height } = c.bounds;
          lines.push(`- **Bounds:** \`[${left},${top}][${right},${bottom}]\` (\`${width}×${height} px\`)`);
        }
        if (resolved.sourceLocation) {
          lines.push(`- **Likely Source:** \`${resolved.sourceLocation}\`${resolved.module ? ` (\`${resolved.module}\`)` : ''}`);
        } else if (resolved.module && resolved.module !== routeCtx.module) {
          lines.push(`- **Likely Module:** \`${resolved.module}\``);
        }
        if (resolved.prototypeRef && resolved.prototypeRef !== routeCtx.prototypeRef) {
          lines.push(`- **Prototype Ref:** \`${resolved.prototypeRef}\``);
        }
        if (Array.isArray(resolved.docRefs) && resolved.docRefs.length > 0 && cRoute !== routeName) {
          lines.push(`- **Relevant Docs:** ${resolved.docRefs.map((d) => `\`${d}\``).join(', ')}`);
        }
        lines.push('');
      }
    }

    const routesSummary = [...routesSet].slice(0, 2).join(', ');
    const title = `Git Good UI Fix (${seq} comment${seq === 1 ? '' : 's'}${routesSummary ? ` · ${routesSummary}` : ''})`;
    const prompt = lines.join('\n').trim();
    const promptRelPath = `.design-review/batches/${batchId}/prompt.md`;
    const batchJsonRelPath = `.design-review/batches/${batchId}/batch.json`;
    writeFileAtomic(path.join(batchDir, 'prompt.md'), `${prompt}\n`);
    writeFileAtomic(
      path.join(batchDir, 'batch.json'),
      JSON.stringify(
        {
          schema: 'gitgood-feedback-batch/v1',
          batchId,
          createdAt: new Date().toISOString(),
          title,
          commentCount: seq,
          annotatedPaths,
          snapshots: snapList,
          comments,
        },
        null,
        2,
      ),
    );
    return {
      batchId,
      title,
      prompt,
      commentCount: seq,
      annotatedPaths,
      promptPath: promptRelPath,
      batchJsonPath: batchJsonRelPath,
    };
  }

  async function spawnViaConversationService({ title, prompt, model }) {
    const addr = String(process.env.ANTIGRAVITY_LS_ADDRESS || '').trim();
    const csrf = String(process.env.ANTIGRAVITY_CSRF_TOKEN || '').trim();
    if (!addr || !csrf || typeof doFetch !== 'function') return null;

    const payload = {
      title,
      model,
      tags: ['gitgood-lab', 'iterate-feedback', 'swarm-harder'],
      prompt: [{ text: prompt }],
    };
    const projectId = String(process.env.ANTIGRAVITY_PROJECT_ID || '').trim();
    if (projectId) payload.projectId = projectId;

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 15_000);
    try {
      const resp = await doFetch(`http://${addr}/product.v1.ConversationService/CreateConversation`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Connect-Protocol-Version': '1',
          'x-antigravity-csrf-token': csrf,
        },
        body: JSON.stringify(payload),
        signal: controller.signal,
      });
      const text = await resp.text();
      if (!resp.ok) {
        const parsed = tryExtractJsonError(text) || text.trim() || `HTTP ${resp.status}`;
        throw createCodedError(`ConversationService failed: ${parsed}`, 'SPAWN_FAILED');
      }
      const data = JSON.parse(text || '{}');
      const convId = data?.conversation?.id || null;
      return { ok: true, conversationId: convId, via: 'conversation-service', output: text.slice(0, 500) };
    } finally {
      clearTimeout(timer);
    }
  }

  async function spawnSwarmConversation({ title, prompt, model = 'pro' } = {}) {
    const cleanPrompt = String(prompt ?? '').trim();
    if (!cleanPrompt) throw createCodedError('Non-empty prompt is required', 'INVALID_ARGUMENT');
    const cleanModel = SAFE_MODEL_RE.test(String(model || '')) ? String(model) : 'pro';
    const cleanTitle = String(title || 'Git Good Lab — UI Feedback Swarm Fix').replace(/[\r\n\0]+/g, ' ').trim().slice(0, 140);

    const hasLsEnv = Boolean(String(process.env.ANTIGRAVITY_LS_ADDRESS || '').trim());
    if (!hasCustomExecRunner && !hasLsEnv) {
      throw createCodedError(
        'Cannot auto-start a new conversation from Global sidebar view: Antigravity does not expose ANTIGRAVITY_LS_ADDRESS or ui/message to Global MCP views. Open Git Good Lab in a conversation side pane (+ menu → Git Good Lab) for 1-click launch, or click "Copy Prompt" to paste into a new chat.',
        'NO_HOST_BRIDGE',
      );
    }

    // Avoid Windows CreateProcess 32KB command-line limit for very large batches when LS HTTP is available
    if (!hasCustomExecRunner && IS_WIN && cleanPrompt.length > MAX_WIN_CLI_PROMPT_CHARS) {
      const httpRes = await spawnViaConversationService({ title: cleanTitle, prompt: cleanPrompt, model: cleanModel });
      if (httpRes) return httpRes;
    }

    const { cmd, prefixArgs } = resolveAgentApiInvocation();
    const args = [
      ...prefixArgs,
      'new-conversation',
      `--model=${cleanModel}`,
      `--title=${cleanTitle}`,
      '--',
      cleanPrompt,
    ];
    try {
      const { stdout, stderr } = await runExec(cmd, args, {
        cwd: paths.repoRoot,
        timeout: 30_000,
        maxBuffer: 2 * 1024 * 1024,
      });
      const combined = `${stdout || ''}\n${stderr || ''}`.trim();
      const uuidMatch = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i.exec(combined);
      return {
        ok: true,
        conversationId: uuidMatch ? uuidMatch[0] : null,
        via: 'agentapi',
        output: combined.slice(0, 500),
      };
    } catch (err) {
      if (!hasCustomExecRunner && ['ENAMETOOLONG', 'EINVAL', 'E2BIG'].includes(err?.code)) {
        const httpRes = await spawnViaConversationService({ title: cleanTitle, prompt: cleanPrompt, model: cleanModel });
        if (httpRes) return httpRes;
      }
      const detail = extractCommandError(err);
      const code = /ANTIGRAVITY_LS_ADDRESS is not set/i.test(detail) ? 'NO_HOST_BRIDGE' : (err?.code || 'SPAWN_FAILED');
      throw createCodedError(`agentapi new-conversation failed: ${detail}`, code);
    }
  }

  return {
    prepareFeedbackBatch,
    spawnSwarmConversation,
    invalidateSourceCache: () => sourceResolver.invalidateCache(),
  };
}
