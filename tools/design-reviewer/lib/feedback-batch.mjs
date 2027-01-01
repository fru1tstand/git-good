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
import { execFile, execFileSync } from 'node:child_process';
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
const DEFAULT_SWARM_TAGS = ['gitgood-lab', 'iterate-feedback', 'swarm-harder'];
const STEP1_GATE_RIGOR_RULE =
  '- **Step 1 Gate & Rigor:** Classify `gate` (`AUTO_PROCEED` only if unambiguous from comment + UI/spec/code vs `NEEDS_LGTM` if any ambiguity, doc conflict, UX/layout tradeoff, or cross-layer question — default `NEEDS_LGTM` when unsure) and `rigor` (`LIGHTWEIGHT` **strictly** for `<= 3` files AND single-module copy/padding/style tweaks only, never multi-file rework/logic/bugfixes; default `STANDARD` when unsure).';
const APP_WIDE_CONSISTENCY_RULE =
  '- **App-Wide Visual Consistency Default:** Default to applying visual, token, padding, badge, formatter, shared-primitive, and systemic interaction/focus/touch-target bug fixes across all sibling views and parallel copies (`git grep` all call sites in Step 1 and list the full sibling roster in plan.md item 6); open a Q# only for genuine view-specific ambiguity, semantic divergence, or ADR exceptions. When touching a shared widget, attach annotated cross-view screenshots (max 5 screens) in plan.md.';
const NO_QUESTION_COMPRESSION_RULE =
  '- **No Question Compression:** Surface **every** distinct unresolved comment, UX/behavior tradeoff, or sibling-screen ambiguity as its own numbered `Q#` inside `plan.md` (with embedded annotated screenshots) and relay a compact pointer summary to chat — never cap open questions (no 3–4 ceiling), bundle unrelated comments into one `Q#`, or hide choices in `"Minor defaults"` footnotes or silent design calls.';

function sanitizeConversationTags(tags) {
  if (!Array.isArray(tags)) return [...DEFAULT_SWARM_TAGS];
  const cleaned = [];
  const seen = new Set();
  for (const raw of tags) {
    const t = String(raw ?? '').trim().replace(/[\r\n\0]+/g, '').slice(0, 64);
    if (!t || !/^[a-zA-Z0-9._:-]+$/.test(t) || seen.has(t)) continue;
    seen.add(t);
    cleaned.push(t);
    if (cleaned.length >= 8) break;
  }
  return cleaned.length > 0 ? cleaned : [...DEFAULT_SWARM_TAGS];
}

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

const GIT_HASH_RE = /^[0-9a-f]{7,40}$/i;

export function resolveLiveSkillVersion(repoRoot, { execGit } = {}) {
  if (!execGit) {
    if (!repoRoot || !fs.existsSync(path.join(repoRoot, '.git'))) return null;
  }
  const runGit = execGit || ((args) => execFileSync('git', args, {
    cwd: repoRoot,
    encoding: 'utf8',
    windowsHide: true,
    timeout: 3000,
  }));
  try {
    const rawHash = String(runGit(['log', '-1', '--format=%h', '--', '.agents/', 'AGENTS.md']) || '').trim();
    if (!GIT_HASH_RE.test(rawHash)) return null;
    const hash = rawHash.toLowerCase();
    const statusOut = String(runGit(['status', '--porcelain', '--', '.agents/', 'AGENTS.md']) || '').trim();
    return statusOut.length > 0 ? `${hash}-dirty` : hash;
  } catch {
    return null;
  }
}

export function createFeedbackBatchService({ repoRoot, execRunner, draftStore, dispatchStore, fetchImpl, execGit } = {}) {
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

  function safeResolvePlugin(target) {
    try { return sourceResolver.resolvePluginTarget(target) || {}; }
    catch { return {}; }
  }

  function preparePluginFeedbackBatch({ comments, batchId, batchDir }) {
    const panelGroups = new Map();
    const panelOrder = [];
    let seq = 0;
    for (const raw of comments) {
      const text = String(raw?.text ?? '').trim();
      if (!text) continue;
      seq += 1;
      const panel = String(raw?.pluginMeta?.panel || raw?.routeName || 'Git Good Lab UI').trim() || 'Git Good Lab UI';
      if (!panelGroups.has(panel)) {
        panelGroups.set(panel, []);
        panelOrder.push(panel);
      }
      panelGroups.get(panel).push({ ...raw, text });
    }
    if (seq === 0) {
      throw createCodedError('Comments must contain non-empty text', 'INVALID_ARGUMENT');
    }

    fs.mkdirSync(batchDir, { recursive: true });
    let idx = 0;
    const bodyLines = [];
    for (const panel of panelOrder) {
      bodyLines.push(`## Panel: \`${panel}\``);
      bodyLines.push('');
      for (const c of panelGroups.get(panel)) {
        idx += 1;
        const pm = c.pluginMeta && typeof c.pluginMeta === 'object' ? c.pluginMeta : {};
        const ancestorTags = Array.isArray(c.ancestorTags) ? c.ancestorTags.map(String) : [];
        const classes = Array.isArray(pm.classes) ? pm.classes.map(String) : [];
        const resolved = safeResolvePlugin({
          domId: pm.domId || null,
          selector: pm.selector || '',
          classes,
          ancestorTags,
          panel,
        });

        bodyLines.push(`### ${idx}. \`${c.designId || pm.selector || 'Element'}\` — ${c.label || c.component || pm.domTag || 'HTMLElement'}`);
        bodyLines.push(`- **Feedback:** ${c.text}`);
        if (pm.selector) bodyLines.push(`- **DOM Selector:** \`${pm.selector}\``);
        if (pm.domId) bodyLines.push(`- **DOM ID:** \`#${pm.domId}\``);
        if (pm.domTag) bodyLines.push(`- **Tag:** \`<${pm.domTag}>\``);
        if (classes.length > 0) bodyLines.push(`- **Classes:** ${classes.map((cls) => `\`${cls}\``).join(', ')}`);
        if (ancestorTags.length > 0) bodyLines.push(`- **Ancestors:** \`${ancestorTags.join(' → ')}\``);
        if (c.textSnippet) bodyLines.push(`- **Visible Text:** "${c.textSnippet}"`);
        if (c.bounds && typeof c.bounds === 'object') {
          const { left, top, right, bottom, width, height } = c.bounds;
          bodyLines.push(`- **Bounds:** \`[${left},${top}][${right},${bottom}]\` (\`${width}×${height} px\`)`);
        }
        if (pm.viewport && typeof pm.viewport === 'object') {
          const vp = pm.viewport;
          const vpParts = [];
          if (vp.width && vp.height) vpParts.push(`${vp.width}×${vp.height}px`);
          if (vp.layoutMode) vpParts.push(`layout=${vp.layoutMode}`);
          if (vp.compactTab) vpParts.push(`tab=${vp.compactTab}`);
          if (vp.viewMode) vpParts.push(`mode=${vp.viewMode}`);
          if (vp.tmStripOpen !== undefined) vpParts.push(`tmStrip=${vp.tmStripOpen ? 'open' : 'closed'}`);
          bodyLines.push(`- **Viewport & UI State:** ${vpParts.join(' · ')}`);
        }
        if (pm.computedStyles && typeof pm.computedStyles === 'object') {
          const styleEntries = Object.entries(pm.computedStyles)
            .filter(([, v]) => String(v || '').trim() !== '')
            .map(([k, v]) => `${k}: ${v}`);
          if (styleEntries.length > 0) {
            bodyLines.push(`- **Computed Styles:** \`${styleEntries.join('; ')}\``);
          }
        }
        if (pm.htmlSnippet) {
          const safeSnippet = String(pm.htmlSnippet).replace(/`/g, "'");
          bodyLines.push(`- **HTML Snippet:** \`${safeSnippet}\``);
        }
        if (resolved.templateLocation) {
          bodyLines.push(`- **Template Source:** \`${resolved.templateLocation}\``);
        }
        if (Array.isArray(resolved.jsLocations) && resolved.jsLocations.length > 0) {
          bodyLines.push(`- **JS Source:** ${resolved.jsLocations.map((l) => `\`${l}\``).join(', ')}`);
        }
        if (Array.isArray(resolved.cssLocations) && resolved.cssLocations.length > 0) {
          bodyLines.push(`- **CSS Source:** ${resolved.cssLocations.map((l) => `\`${l}\``).join(', ')}`);
        }
        if (Array.isArray(resolved.relatedFiles) && resolved.relatedFiles.length > 0) {
          bodyLines.push(`- **Related Files:** ${resolved.relatedFiles.map((f) => `\`${f}\``).join(', ')}`);
        }
        bodyLines.push('');
      }
    }

    const panelsSummary = panelOrder.slice(0, 2).join(', ');
    const ackLine = `Ack — starting Swarm Harder on plugin batch ${batchId} (${seq} comment${seq === 1 ? '' : 's'}${panelsSummary ? ` on ${panelsSummary}` : ''}).`;
    const lines = [
      'Run the `swarm-harder` skill (`.agents/skills/swarm-harder/SKILL.md`) to address the Git Good Lab plugin UI feedback batch below.',
      '',
      `- **Immediate Ack (First Turn):** On your very first turn, emit a 1-line acknowledgement to the user (\`${ackLine}\`) **alongside** your \`read_file(.agents/skills/swarm-harder/SKILL.md)\` call (never end Turn 1 without calling a tool, or the conversation will park idle).`,
      '',
      'All plugin UI feedback items, DOM/CSS/layout metadata, and pre-resolved `tools/design-reviewer/ui/*` source pointers are inline below.',
      'Do NOT read `.design-review/feedback.json` and do NOT call `mark_comment_resolved` — this batch is self-contained so concurrent feedback sessions never clash.',
      '',
      '## Plugin Batch Delta (on top of `swarm-harder`)',
      '- **Plan & Refs:** Follow `swarm-harder` strictly (out-of-repo `<appDataDir>/brain/<coordinator-id>/scratch/plan.md`). Have `architect` inspect `tools/design-reviewer/README.md` and the resolved `tools/design-reviewer/ui/*` sources.',
      STEP1_GATE_RIGOR_RULE,
      APP_WIDE_CONSISTENCY_RULE,
      NO_QUESTION_COMPRESSION_RULE,
      '- **Step 3 Build & Verify (final `inherit` worker):** Do **NOT** run Gradle, `:app:installDebug`, or `adb-snap.mjs`. Run `npm --prefix tools/design-reviewer run build:ui`, `npm --prefix tools/design-reviewer test`, and `node tools/scripts/audit-hygiene.mjs`. Do **NOT** auto-run `node tools/scripts/restart-mcp.mjs` (leave restarting to the UI button).',
      '- **Step 4 Review (`reviewer`):** Inspect `git diff`, build/test/hygiene outputs, Step 1 intent, and `scratch/plan.md`.',
      '- **Step 5 Scoped Auto-Commit:** After `reviewer` passes, stage only files touched by this run (`git add -- <explicit paths>`, zero `.design-review/`, `training_data/`, `build/sim-reports/`, `tools/design-reviewer/dist/`, or `tools/design-reviewer/node_modules/`), verify `git diff --cached --name-only`, commit (`fix(gitgood-lab): <summary>`), and report the SHA.',
      '',
      '---',
      '',
      `# Git Good Lab Plugin Fix (\`${batchId}\`)`,
      '',
      ...bodyLines,
    ];

    const title = `Git Good Lab Plugin Fix (${seq} comment${seq === 1 ? '' : 's'}${panelsSummary ? ` · ${panelsSummary}` : ''})`;
    const prompt = lines.join('\n').trim();
    const skillVersion = resolveLiveSkillVersion(paths.repoRoot, { execGit });
    const promptRelPath = `.design-review/batches/${batchId}/prompt.md`;
    const batchJsonRelPath = `.design-review/batches/${batchId}/batch.json`;
    writeFileAtomic(path.join(batchDir, 'prompt.md'), `${prompt}\n`);
    writeFileAtomic(
      path.join(batchDir, 'batch.json'),
      JSON.stringify(
        {
          schema: 'gitgood-feedback-batch/v1',
          scope: 'plugin',
          batchId,
          skillVersion,
          autoInstallAndSnap: false,
          createdAt: new Date().toISOString(),
          title,
          commentCount: seq,
          annotatedPaths: {},
          snapshots: [],
          comments,
        },
        null,
        2,
      ),
    );
    return {
      batchId,
      scope: 'plugin',
      skillVersion,
      autoInstallAndSnap: false,
      title,
      prompt,
      commentCount: seq,
      annotatedPaths: {},
      promptPath: promptRelPath,
      batchJsonPath: batchJsonRelPath,
    };
  }

  function prepareFeedbackBatch({ snapshots = [], comments = [], annotatedPngs = {}, autoInstallAndSnap = true, scope = 'app' } = {}) {
    if (!Array.isArray(comments) || comments.length === 0) {
      throw createCodedError('At least one comment is required to prepare a feedback batch', 'INVALID_ARGUMENT');
    }

    const resolvedScope = scope === 'plugin' ? 'plugin' : 'app';
    const batchId = `batch_${Date.now()}_${crypto.randomBytes(2).toString('hex')}`;
    const batchDir = path.join(batchesRootDir, batchId);

    if (resolvedScope === 'plugin') {
      return preparePluginFeedbackBatch({ comments, batchId, batchDir });
    }

    const autoSnap = autoInstallAndSnap !== undefined ? Boolean(autoInstallAndSnap) : true;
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

    const isPackageOrInvalidRoute = (name) => !name || name === 'UnknownScreen' || !VALID_ROUTE_IDS.has(name);
    const resolveCommentRoute = (snap, raw) => {
      if (VALID_ROUTE_IDS.has(snap?.activeRoute)) return snap.activeRoute;
      if (VALID_ROUTE_IDS.has(snap?.stateContext?.route)) return snap.stateContext.route;
      if (VALID_ROUTE_IDS.has(raw?.routeName)) return raw.routeName;
      return 'UnknownScreen';
    };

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
      const routeName = resolveCommentRoute(snap, raw);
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
          if (snapId === 'unattached') {
            bodyLines.push('#### App Notes (No Screenshot)');
          } else {
            const deviceDesc = formatViewportDesc(snap);
            bodyLines.push(`#### Snapshot ${snapIdx}${deviceDesc ? ` (${deviceDesc})` : ''}`);
          }
        }
        if (annotatedPaths[snapId]) {
          bodyLines.push(`- **Annotated Screenshot:** \`${annotatedPaths[snapId]}\``);
        }
        const sc = snap.stateContext;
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
          const cRoute = !isPackageOrInvalidRoute(c.routeName) ? c.routeName : routeName;
          const ancestorTags = Array.isArray(c.ancestorTags) ? c.ancestorTags.map(String) : [];
          const resolved = safeResolve({
            routeName: cRoute,
            testTag: c.testTag || null,
            ancestorTags,
            designId: c.designId || '',
          });

          bodyLines.push(`### ${seq}. \`${c.designId || c.testTag || 'Element'}\` — ${c.label || c.component || 'View'}`);
          bodyLines.push(`- **Feedback:** ${c.text}`);
          if (c.noteGroupTitle) {
            bodyLines.push(`- **Note Group:** ${c.noteGroupTitle}`);
          }
          if (VALID_ROUTE_IDS.has(cRoute)) {
            bodyLines.push(`- **Route:** \`gg_route:${cRoute}\``);
          } else {
            bodyLines.push('- **Route:** Unknown (Dialog/Overlay window — resolve via TestTag / Visible Text)');
          }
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
          '  - Never run Gradle concurrently across workers or in the same turn as `edit_file`. Run `node tools/scripts/audit-hygiene.mjs` and check `adb devices` (retry with `BypassSandbox: true` if sandbox-blocked).',
          '  - Run **one** combined Gradle command via `node tools/scripts/gradle.mjs`: if an online device is attached, run `:checkModuleBoundaries <affected test tasks> --continue :app:installDebug` and launch `me.fru1t.gitgood/.MainActivity` so the phone stays ready for dogfooding; otherwise run `:checkModuleBoundaries <affected test tasks> --continue :app:assembleDebug`.',
          '  - For visual verification of static layout/token/component changes, run **Tier 1 `preview-snap.mjs`** (saving to `<worker-id>/scratch/` and posting **exact full absolute PNG paths** on the board as `Screenshot: <absolute path> | <short summary>` for `reviewer`). **SKIP `adb-snap.mjs`** unless Step 2a explicitly declares device-only E2E scope (cross-screen nav, Room persistence, permissions, timer service, live scroll/IME/gesture choreography, Time-Machine replays).',
        ]
      : [
          '  - Never run Gradle concurrently across workers or in the same turn as `edit_file`. Run `node tools/scripts/audit-hygiene.mjs`.',
          '  - Run **one** combined Gradle command via `node tools/scripts/gradle.mjs`: `:checkModuleBoundaries <affected test tasks> --continue :app:assembleDebug`.',
          '  - Verify static visuals via **Tier 1 `preview-snap.mjs`** (posting **exact full absolute PNG paths** on the board as `Screenshot: <absolute path> | <short summary>`). Explicitly **SKIP** device installation (`installDebug`) and `adb-snap.mjs` (Auto-install on phone is disabled so active phone testing stays undisturbed).',
        ];
    const step4ReviewRule = autoSnap
      ? '- **Step 4 Visual + Code Review (`reviewer`):** Inspect **both** the `git diff` + test/hygiene output AND Tier 1 `preview-snap.mjs` PNGs (plus Tier 3 `adb-snap.mjs` PNGs ONLY when Step 2a declared device-only E2E scope) against the before-screenshot(s), Step 1 intent, and the coordinator\'s `scratch/plan.md`.'
      : '- **Step 4 Visual + Code Review (`reviewer`):** Inspect the `git diff`, unit/Robolectric test output, `audit-hygiene.mjs` output, Tier 1 `preview-snap.mjs` PNGs, Step 1 intent, and the coordinator\'s `scratch/plan.md` (do NOT require device installation or `adb-snap.mjs` screenshots).';

    const lines = [
      'Run the `swarm-harder` skill (`.agents/skills/swarm-harder/SKILL.md`) to address the Git Good on-device UI feedback batch below.',
      '',
      `- **Immediate Ack (First Turn):** On your very first turn, emit a 1-line acknowledgement to the user (\`${ackLine}\`) **alongside** your \`read_file(.agents/skills/swarm-harder/SKILL.md)\` call (never end Turn 1 without calling a tool, or the conversation will park idle).`,
      '',
      'All feedback items, pre-resolved source/doc/prototype pointers, and annotated screenshot paths for this batch are inline below.',
      'Do NOT read `.design-review/feedback.json` and do NOT call `mark_comment_resolved` — this batch is self-contained so concurrent feedback sessions never clash.',
      '',
      '## Batch Delta (on top of `swarm-harder`, `iterate-feedback`, `compose-mvvm-slice`, `verify-module`)',
      '- **Plan & Refs:** Follow `.agents/skills/iterate-feedback/SKILL.md`, `compose-mvvm-slice`, and `verify-module`; store the living plan out-of-repo at `swarm-harder` Step 0\'s `<appDataDir>/brain/<coordinator-id>/scratch/plan.md`.',
      STEP1_GATE_RIGOR_RULE,
      APP_WIDE_CONSISTENCY_RULE,
      NO_QUESTION_COMPRESSION_RULE,
      '- **Step 3 Build & Verify (final `inherit` worker):**',
      ...step3VerifyRule,
      step4ReviewRule,
      '- **Step 5 Scoped Auto-Commit:** After `reviewer` passes, stage only files touched by this run (`git add -- <explicit paths>`, never `.design-review/`, `training_data/`, or `build/sim-reports/`), verify `git diff --cached --name-only`, commit (`fix(<scope>): <summary>`), and report the SHA.',
      '',
      '---',
      '',
      `# Feedback Batch (\`${batchId}\`)`,
      '',
      ...bodyLines,
    ];

    const title = `Git Good UI Fix (${seq} comment${seq === 1 ? '' : 's'}${routesSummary ? ` · ${routesSummary}` : ''})`;
    const prompt = lines.join('\n').trim();
    const skillVersion = resolveLiveSkillVersion(paths.repoRoot, { execGit });
    const promptRelPath = `.design-review/batches/${batchId}/prompt.md`;
    const batchJsonRelPath = `.design-review/batches/${batchId}/batch.json`;
    writeFileAtomic(path.join(batchDir, 'prompt.md'), `${prompt}\n`);
    writeFileAtomic(
      path.join(batchDir, 'batch.json'),
      JSON.stringify(
        {
          schema: 'gitgood-feedback-batch/v1',
          scope: 'app',
          batchId,
          skillVersion,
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
      scope: 'app',
      skillVersion,
      autoInstallAndSnap: autoSnap,
      title,
      prompt,
      commentCount: seq,
      annotatedPaths,
      promptPath: promptRelPath,
      batchJsonPath: batchJsonRelPath,
    };
  }

  async function spawnViaConversationService({ title, prompt, model, projectId = '', tags } = {}) {
    const addr = String(process.env.ANTIGRAVITY_LS_ADDRESS || '').trim();
    const csrf = String(process.env.ANTIGRAVITY_CSRF_TOKEN || '').trim();
    if (!addr || !csrf || typeof doFetch !== 'function') return null;

    const payload = {
      title,
      model,
      tags: sanitizeConversationTags(tags),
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

  async function spawnSwarmConversation({ title, prompt, model, projectId = '', batchId = '', tags } = {}) {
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
    const cleanTags = sanitizeConversationTags(tags);

    if (dispatchStore?.isSidecarAlive?.()) {
      return await dispatchStore.sendSidecarRequest(
        'create_conversation',
        {
          title: cleanTitle,
          prompt: cleanPrompt,
          model: rawModel,
          projectId: cleanProjectId,
          batchId: cleanBatchId,
          tags: cleanTags,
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
        tags: cleanTags,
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
          tags: cleanTags,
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
