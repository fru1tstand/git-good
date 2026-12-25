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
  SAFE_MODEL_RE,
  writeFileAtomic,
} from './paths.mjs';

const execFileAsync = promisify(execFile);
const IS_WIN = process.platform === 'win32';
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

export function createFeedbackBatchService({ repoRoot, execRunner, draftStore, dispatchStore, fetchImpl } = {}) {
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

  function prepareFeedbackBatch({ snapshots = [], comments = [], annotatedPngs = {}, autoInstallAndSnap = true } = {}) {
    if (!Array.isArray(comments) || comments.length === 0) {
      throw createCodedError('At least one comment is required to prepare a feedback batch', 'INVALID_ARGUMENT');
    }

    const autoSnap = autoInstallAndSnap !== undefined ? Boolean(autoInstallAndSnap) : true;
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

    // Group comments by unique routeName first, then by snapshotId within each route
    const routeGroups = new Map();
    const routeOrder = [];
    let nonEmptyCount = 0;
    for (const raw of comments) {
      const text = String(raw?.text ?? '').trim();
      if (!text) continue;
      nonEmptyCount += 1;
      const snapId = raw.snapshotId || 'unattached';
      const snap = snapsById.get(snapId) || {};
      const routeName = snap.activeRoute || raw.routeName || 'UnknownScreen';
      if (!routeGroups.has(routeName)) {
        routeGroups.set(routeName, { routeName, snapshotOrder: [], snapshots: new Map() });
        routeOrder.push(routeName);
      }
      const rg = routeGroups.get(routeName);
      if (!rg.snapshots.has(snapId)) {
        rg.snapshots.set(snapId, { snapId, snap, items: [] });
        rg.snapshotOrder.push(snapId);
      }
      rg.snapshots.get(snapId).items.push({ ...raw, text });
    }
    if (nonEmptyCount === 0) {
      throw createCodedError('Comments must contain non-empty text', 'INVALID_ARGUMENT');
    }

    let seq = 0;
    const routesSet = new Set(routeOrder);
    const bodyLines = [];
    for (const routeName of routeOrder) {
      const rg = routeGroups.get(routeName);
      const routeCtx = safeResolveRoute(routeName);
      const singleSnap = rg.snapshotOrder.length === 1;
      const singleSnapEntry = singleSnap ? rg.snapshots.get(rg.snapshotOrder[0]) : null;
      const singleDeviceDesc = singleSnapEntry ? formatViewportDesc(singleSnapEntry.snap) : '';

      bodyLines.push(`## Screen: \`${routeName}\`${routeCtx.title ? ` — ${routeCtx.title}` : ''}${singleDeviceDesc ? ` (${singleDeviceDesc})` : ''}`);
      if (routeCtx.module) {
        bodyLines.push(`- **Module:** \`${routeCtx.module}\``);
      }
      if (Array.isArray(routeCtx.screenFiles) && routeCtx.screenFiles.length > 0) {
        bodyLines.push(`- **Screen Files:** ${routeCtx.screenFiles.map((f) => `\`${f}\``).join(', ')}`);
      }
      if (Array.isArray(routeCtx.previewsFiles) && routeCtx.previewsFiles.length > 0) {
        bodyLines.push(`- **Previews:** ${routeCtx.previewsFiles.map((f) => `\`${f}\``).join(', ')}`);
      }
      if (routeCtx.prototypeRef) {
        bodyLines.push(`- **Prototype Ref:** \`${routeCtx.prototypeRef}\``);
      }
      if (Array.isArray(routeCtx.docRefs) && routeCtx.docRefs.length > 0) {
        bodyLines.push(`- **Relevant Docs:** ${routeCtx.docRefs.map((d) => `\`${d}\``).join(', ')}`);
      }
      if (!singleSnap) {
        bodyLines.push('');
      }

      let snapIdx = 0;
      for (const snapId of rg.snapshotOrder) {
        snapIdx += 1;
        const { snap, items } = rg.snapshots.get(snapId);
        if (!singleSnap) {
          const deviceDesc = formatViewportDesc(snap);
          bodyLines.push(`#### Snapshot ${snapIdx}${deviceDesc ? ` (${deviceDesc})` : ''}`);
        }
        if (annotatedPaths[snapId]) {
          bodyLines.push(`- **Annotated Screenshot:** \`${annotatedPaths[snapId]}\``);
        }
        const sc = snap.stateContext;
        const validRoute = VALID_ROUTE_IDS.has(routeName) ? routeName : null;
        if (autoSnap && (validRoute || sc?.pinnedClockDate)) {
          const safeRoute = String(routeName || 'screen').replace(/[^a-zA-Z0-9_-]/g, '_');
          const verifyName = `after_${batchId}_${safeRoute}_${snapIdx}`;
          const snapArgs = [
            validRoute ? `--route ${validRoute}` : '',
            sc?.pinnedClockDate ? `--clock-date ${sc.pinnedClockDate}` : '',
            `--out-dir "<worker brain dir>"`,
            `--name "${verifyName}"`,
          ].filter(Boolean).join(' ');
          bodyLines.push(`- **Verify Launch Command:** \`node tools/scripts/adb-snap.mjs ${snapArgs}\``);
        }
        if (sc?.pinnedClockDate || sc?.scenario || sc?.uiStateHint) {
          const parts = [];
          if (sc.pinnedClockDate) parts.push(`Day T: \`${sc.pinnedClockDate}\``);
          if (sc.scenario) parts.push(`Scenario: \`${sc.scenario}\``);
          if (sc.uiStateHint) parts.push(sc.uiStateHint);
          bodyLines.push(`- **State Context:** ${parts.join(' · ')}`);
        }
        if (snap.debugState && typeof snap.debugState === 'object') {
          bodyLines.push(`- **Debug State:** \`${JSON.stringify(snap.debugState)}\``);
        }
        bodyLines.push('');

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

          bodyLines.push(`### ${seq}. \`${c.designId || c.testTag || 'Element'}\` — ${c.label || c.component || 'View'}`);
          bodyLines.push(`- **Feedback:** ${c.text}`);
          bodyLines.push(`- **Route:** \`gg_route:${cRoute}\``);
          if (c.testTag) bodyLines.push(`- **TestTag:** \`${c.testTag}\``);
          if (ancestorTags.length > 0) bodyLines.push(`- **Ancestors:** \`${ancestorTags.join(' → ')}\``);
          if (c.textSnippet) bodyLines.push(`- **Visible Text:** "${c.textSnippet}"`);
          if (c.bounds && typeof c.bounds === 'object') {
            const { left, top, right, bottom, width, height } = c.bounds;
            bodyLines.push(`- **Bounds:** \`[${left},${top}][${right},${bottom}]\` (\`${width}×${height} px\`)`);
          }
          if (resolved.sourceLocation) {
            bodyLines.push(`- **Likely Source:** \`${resolved.sourceLocation}\`${resolved.module ? ` (\`${resolved.module}\`)` : ''}`);
          } else if (resolved.module && resolved.module !== routeCtx.module) {
            bodyLines.push(`- **Likely Module:** \`${resolved.module}\``);
          }
          if (resolved.prototypeRef && resolved.prototypeRef !== routeCtx.prototypeRef) {
            bodyLines.push(`- **Prototype Ref:** \`${resolved.prototypeRef}\``);
          }
          if (Array.isArray(resolved.docRefs) && resolved.docRefs.length > 0 && cRoute !== routeName) {
            bodyLines.push(`- **Relevant Docs:** ${resolved.docRefs.map((d) => `\`${d}\``).join(', ')}`);
          }
          bodyLines.push('');
        }
      }
    }

    const routesSummary = [...routesSet].slice(0, 2).join(', ');
    const ackLine = `Ack — starting Swarm Harder on batch ${batchId} (${seq} comment${seq === 1 ? '' : 's'}${routesSummary ? ` on ${routesSummary}` : ''}).`;
    const step3VerifyRule = autoSnap
      ? [
          '  - Never run Gradle concurrently across workers. Run `node tools/scripts/audit-hygiene.mjs` and check `adb devices` (retry with `BypassSandbox: true` if sandbox-blocked).',
          '  - Run **one** combined Gradle command via `node tools/scripts/gradle.mjs`: if an online device is attached, run `:checkModuleBoundaries <affected test tasks> :app:installDebug`; otherwise run `:checkModuleBoundaries <affected test tasks> :app:assembleDebug`.',
          '  - If an online device is attached, launch the target screen and capture a post-fix verification screenshot for reviewer using the `adb-snap.mjs` command listed under the screen below (saving to the worker\'s `<appData>/brain/<conversation id>/` folder) and post it on the board as `Screenshot: <absolute path> | <short summary>` so it appears in the Swarm UI timeline.',
        ]
      : [
          '  - Never run Gradle concurrently across workers. Run `node tools/scripts/audit-hygiene.mjs`.',
          '  - Run **one** combined Gradle command via `node tools/scripts/gradle.mjs`: `:checkModuleBoundaries <affected test tasks> :app:assembleDebug`.',
          '  - Explicitly **SKIP** device installation (`installDebug`) and `adb-snap.mjs` (auto-install & snap is disabled so active phone testing stays undisturbed).',
        ];
    const step4ReviewRule = autoSnap
      ? '- **Step 4 Visual + Code Review (`reviewer`):** Inspect **both** the `git diff` + test/hygiene evidence AND the post-fix on-device screenshot (when captured) against the before-screenshot(s), Step 1 intent, and the coordinator\'s `scratch/plan.md`.'
      : '- **Step 4 Code + Test Review (`reviewer`):** Inspect the `git diff`, unit/Robolectric test output, `audit-hygiene.mjs` output, Step 1 intent, and the coordinator\'s `scratch/plan.md` (do NOT require a post-fix on-device screenshot).';

    const lines = [
      'Run the `swarm-harder` skill (`.agents/skills/swarm-harder/SKILL.md`) to address the Git Good on-device UI feedback batch below.',
      '',
      `- **Immediate Ack (First Turn):** On your very first turn, emit a 1-line acknowledgement to the user (\`${ackLine}\`) **alongside** your \`read_file(.agents/skills/swarm-harder/SKILL.md)\` call (never end Turn 1 without calling a tool, or the conversation will park idle).`,
      '',
      'All feedback items, pre-resolved source/doc/prototype pointers, and annotated screenshot paths for this batch are inline below.',
      'Do NOT read `.design-review/feedback.json` and do NOT call `mark_comment_resolved` — this batch is self-contained so concurrent feedback sessions never clash.',
      '',
      '## Feedback Loop Rules (Overlay on `swarm-harder`)',
      '- **Coordinator hygiene & out-of-repo plan:** Follow `swarm-harder` strictly — stay a pure pipeline orchestrator (never read repo files, docs, screenshots, or run builds yourself; delegate all repo work to workers). Keep `architect`/`reviewer` on `Gemini Neon (High)` and `impl` workers on `Gemini Hydrogen (High)`. Use `swarm-harder` Step 0\'s out-of-repo `<appDataDir>/brain/<coordinator-id>/scratch/plan.md` path (outside git, automatically isolated per conversation).',
      '- **Step 1 Smart LGTM Gate:** Have `architect` inspect the inline comments, annotated screenshot(s), and code/docs (following `.agents/skills/iterate-feedback/SKILL.md`, `compose-mvvm-slice`, and `verify-module`) and classify the batch:',
      '  - **`CLEAR` (Auto-proceed):** Every comment is unambiguous from the comment + mock/spec/code (no creative direction guesswork, doc conflicts, or cross-layer tradeoffs). Post the concise Alignment Brief to the user for visibility and proceed straight to Step 2 without waiting for LGTM.',
      '  - **`NEEDS_ALIGNMENT` (Pause for LGTM):** Any comment is ambiguous, open-ended/creative, conflicts with docs/prototype, or requires domain/UX tradeoffs. Relay `architect`\'s Alignment Brief verbatim to the user and wait for explicit LGTM before Step 2.',
      '- **Step 3 Build & Verify (final `inherit` worker):**',
      '  - Enforce Obsidian Forge tokens from `:core:ui-common`, `< 300`-line Kotlin files, and `@Preview`s (`344dp`/`390dp`/`674dp`).',
      ...step3VerifyRule,
      step4ReviewRule,
      '- **Step 5 Cleanup & Scoped Auto-Commit (VCS):** Only after `reviewer` posts `PASS` / `PASS WITH NITS`, have the waiting `inherit` `impl` worker:',
      '  1. Stage **only** the exact files created/modified by this run (`git add -- <explicit paths>`, NEVER `git add -A`, `git add .`, or `.retros/`) so any pre-existing unrelated edits stay untouched (use `BypassSandbox: true` on Windows if `.git/index.lock` is blocked).',
      '  2. Confirm `git diff --cached --name-only` contains ZERO `.design-review/`, `training_data/`, `build/sim-reports/`, or `.retros/` paths.',
      '  3. Create a conventional git commit on the current branch summarizing the addressed feedback items (e.g. `fix(<scope>): <summary>` with bullet points per item) and report the commit SHA.',
      '',
      '---',
      '',
      `# Feedback Batch (\`${batchId}\`)`,
      '',
      ...bodyLines,
    ];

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
          autoInstallAndSnap: autoSnap,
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
      autoInstallAndSnap: autoSnap,
      title,
      prompt,
      commentCount: seq,
      annotatedPaths,
      promptPath: promptRelPath,
      batchJsonPath: batchJsonRelPath,
    };
  }

  async function spawnViaConversationService({ title, prompt, model, projectId = '' }) {
    const addr = String(process.env.ANTIGRAVITY_LS_ADDRESS || '').trim();
    const csrf = String(process.env.ANTIGRAVITY_CSRF_TOKEN || '').trim();
    if (!addr || !csrf || typeof doFetch !== 'function') return null;

    const payload = {
      title,
      model,
      tags: ['gitgood-lab', 'iterate-feedback', 'swarm-harder'],
      prompt: [{ text: prompt }],
    };
    const resolvedProjectId = String(projectId || '').trim() || String(process.env.ANTIGRAVITY_PROJECT_ID || '').trim();
    if (resolvedProjectId) payload.projectId = resolvedProjectId;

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
      const conv = data?.conversation || {};
      const convId = conv?.id || null;
      const resolvedModel = String(conv?.metadata?.model || conv?.state?.model || conv?.model || '').trim();
      if (resolvedModel && resolvedModel !== model) {
        if (convId) {
          await doFetch(`http://${addr}/product.v1.ConversationService/UpdateConversation`, {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              'Connect-Protocol-Version': '1',
              'x-antigravity-csrf-token': csrf,
            },
            body: JSON.stringify({ conversationId: convId, annotations: { archived: true } }),
          }).catch(() => {});
        }
        throw createCodedError(
          `Antigravity downgraded model '${model}' to '${resolvedModel}' — aborted loudly instead of falling back. Click ↻ to refresh models.`,
          'MODEL_UNAVAILABLE',
        );
      }
      return { ok: true, conversationId: convId, resolvedModel: resolvedModel || null, via: 'conversation-service', output: text.slice(0, 500) };
    } finally {
      clearTimeout(timer);
    }
  }

  async function spawnSwarmConversation({ title, prompt, model, projectId = '', batchId = '' } = {}) {
    const cleanPrompt = String(prompt ?? '').trim();
    if (!cleanPrompt) throw createCodedError('Non-empty prompt is required', 'INVALID_ARGUMENT');

    const rawModel = String(model ?? '').trim();
    if (!rawModel || !SAFE_MODEL_RE.test(rawModel)) {
      throw createCodedError(
        'A valid model ID is required (no silent fallback). Select a model in the Git Good Lab drawer.',
        'INVALID_MODEL',
      );
    }
    if (dispatchStore?.isKnownModel && !dispatchStore.isKnownModel(rawModel)) {
      throw createCodedError(
        `Model '${rawModel}' is not available in the cached model catalog. Click ↻ to refresh models or select an available model.`,
        'MODEL_UNAVAILABLE',
      );
    }

    const cleanTitle = String(title || 'Git Good Lab — UI Feedback Swarm Fix').replace(/[\r\n\0]+/g, ' ').trim().slice(0, 140);
    const cleanProjectId = String(projectId || '').trim();
    const cleanBatchId = String(batchId || '').trim();

    if (dispatchStore?.isSidecarAlive?.()) {
      return await dispatchStore.sendSidecarRequest(
        'create_conversation',
        {
          title: cleanTitle,
          prompt: cleanPrompt,
          model: rawModel,
          projectId: cleanProjectId,
          batchId: cleanBatchId,
        },
        { timeoutMs: 20_000 },
      );
    }

    const hasLsAddr = Boolean(String(process.env.ANTIGRAVITY_LS_ADDRESS || '').trim());
    const hasCsrf = Boolean(String(process.env.ANTIGRAVITY_CSRF_TOKEN || '').trim());
    if (!hasCustomExecRunner && hasLsAddr && hasCsrf) {
      return await spawnViaConversationService({
        title: cleanTitle,
        prompt: cleanPrompt,
        model: rawModel,
        projectId: cleanProjectId,
      });
    }

    if (!hasCustomExecRunner && !hasLsAddr) {
      throw createCodedError(
        "Git Good Lab Dispatcher sidecar is not running. Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab (customization://gitgood-lab), then click ↻ to enable 1-click launch from Global view.",
        'SIDECAR_OFFLINE',
      );
    }

    const { cmd, prefixArgs } = resolveAgentApiInvocation();
    const args = [
      ...prefixArgs,
      'new-conversation',
      `--model=${rawModel}`,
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
        const httpRes = await spawnViaConversationService({
          title: cleanTitle,
          prompt: cleanPrompt,
          model: rawModel,
          projectId: cleanProjectId,
        });
        if (httpRes) return httpRes;
      }
      const detail = extractCommandError(err);
      const code = /ANTIGRAVITY_LS_ADDRESS is not set/i.test(detail) ? 'SIDECAR_OFFLINE' : (err?.code || 'SPAWN_FAILED');
      throw createCodedError(`agentapi new-conversation failed: ${detail}`, code);
    }
  }

  return {
    prepareFeedbackBatch,
    spawnSwarmConversation,
    invalidateSourceCache: () => sourceResolver.invalidateCache(),
  };
}
