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
import {
  assertSafeId,
  createCodedError,
  decodePngDataUrl,
  getPaths,
  resolveJailedSnapshotPath,
} from './paths.mjs';

const execFileAsync = promisify(execFile);
const IS_WIN = process.platform === 'win32';
const SAFE_MODEL_RE = /^[a-zA-Z0-9._-]{1,64}$/;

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

export function createFeedbackBatchService({ repoRoot, execRunner } = {}) {
  const paths = getPaths(repoRoot);
  const batchesRootDir = path.join(paths.reviewDir, 'batches');
  const sourceResolver = createSourceResolver({ repoRoot: paths.repoRoot });
  const runExec = execRunner || (async (cmd, args, opts = {}) => execFileAsync(cmd, args, { windowsHide: true, ...opts }));

  function safeResolve(target) {
    try { return sourceResolver.resolveTarget(target) || {}; }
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
    if (annotatedPngs && typeof annotatedPngs === 'object') {
      for (const snapId of referencedSnapIds) {
        const dataUrl = annotatedPngs[snapId];
        if (typeof dataUrl !== 'string' || !dataUrl) continue;
        assertSafeId(snapId, 'snapshotId');
        const buf = decodePngDataUrl(dataUrl);
        fs.mkdirSync(batchDir, { recursive: true });
        const fileName = `${snapId}.annotated.png`;
        fs.writeFileSync(resolveJailedSnapshotPath(batchDir, fileName), buf);
        annotatedPaths[snapId] = `.design-review/batches/${batchId}/${fileName}`;
      }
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
      '/swarm Address the following Git Good on-device UI feedback comments.',
      '',
      'All feedback items and screen context for this batch are pasted inline below.',
      'Do NOT read `.design-review/feedback.json` and do NOT call `mark_comment_resolved` — this batch is self-contained so concurrent feedback sessions never clash.',
      '',
      'Workflow & Guardrails:',
      '1. Read `docs/CODEBASE_MAP.md` and inspect any annotated screenshots referenced below (`read_file`) to see numbered callouts (`#1`, `#2`, ...).',
      '2. Follow `.agents/skills/iterate-feedback/SKILL.md`, `.agents/skills/compose-mvvm-slice/SKILL.md`, and `.agents/skills/verify-module/SKILL.md`.',
      '3. Shard fixes cleanly by `:feature:*` module with non-overlapping file ownership, apply Obsidian Forge tokens strictly from `:core:ui-common`, update `@Preview`s (`344dp`/`390dp`/`674dp`), and verify with `tools/scripts/gradle-safe.ps1` + `tools/scripts/audit-hygiene.ps1`.',
      '4. If an online ADB device is connected, deploy via `tools/scripts/gradle-safe.ps1 :app:installDebug` and launch `me.fru1t.gitgood/.MainActivity`.',
      '5. Never commit `.design-review/`, `training_data/`, or `build/sim-reports/`.',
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
      const deviceDesc = [
        snap.deviceModel || snap.deviceSerial || '',
        snap.screenSize?.width && snap.screenSize?.height ? `${snap.screenSize.width}×${snap.screenSize.height}` : '',
        snap.density ? `${snap.density}x` : '',
      ].filter(Boolean).join(' · ');

      lines.push(`## Screen: \`${routeName}\`${deviceDesc ? ` (${deviceDesc})` : ''}`);
      if (annotatedPaths[snapId]) {
        lines.push(`- **Annotated Screenshot:** \`${annotatedPaths[snapId]}\``);
      }
      const sc = snap.stateContext;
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
        } else if (resolved.module) {
          lines.push(`- **Likely Module:** \`${resolved.module}\``);
        }
        if (resolved.prototypeRef) lines.push(`- **Prototype Ref:** \`${resolved.prototypeRef}\``);
        if (Array.isArray(resolved.docs) && resolved.docs.length > 0) {
          lines.push(`- **Relevant Docs:** ${resolved.docs.map((d) => `\`${d}\``).join(', ')}`);
        }
        lines.push('');
      }
    }

    const routesSummary = [...routesSet].slice(0, 2).join(', ');
    const title = `Git Good UI Fix (${seq} comment${seq === 1 ? '' : 's'}${routesSummary ? ` · ${routesSummary}` : ''})`;
    return {
      batchId,
      title,
      prompt: lines.join('\n').trim(),
      commentCount: seq,
      annotatedPaths,
    };
  }

  async function spawnSwarmConversation({ title, prompt, model = 'pro' } = {}) {
    const cleanPrompt = String(prompt ?? '').trim();
    if (!cleanPrompt) throw createCodedError('Non-empty prompt is required', 'INVALID_ARGUMENT');
    const cleanModel = SAFE_MODEL_RE.test(String(model || '')) ? String(model) : 'pro';
    const cleanTitle = String(title || 'Git Good Lab — UI Feedback Swarm Fix').replace(/[\r\n\0]+/g, ' ').trim().slice(0, 140);

    const { cmd, prefixArgs } = resolveAgentApiInvocation();
    const args = [
      ...prefixArgs,
      'new-conversation',
      `--model=${cleanModel}`,
      `--title=${cleanTitle}`,
      cleanPrompt,
    ];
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
      output: combined.slice(0, 500),
    };
  }

  return {
    prepareFeedbackBatch,
    spawnSwarmConversation,
    invalidateSourceCache: () => sourceResolver.invalidateCache(),
  };
}
