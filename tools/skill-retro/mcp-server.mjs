#!/usr/bin/env node
/**
 * Skill Retro — Official `@modelcontextprotocol/sdk` Stdio MCP App Server (v2).
 * Exposes `ui://skill-retro/app.html`, 11 model-visible tools, and 12 app-only tools.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Server } from '@modelcontextprotocol/sdk/server/index.js';
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import {
  CallToolRequestSchema, ErrorCode, ListResourcesRequestSchema,
  ListToolsRequestSchema, McpError, ReadResourceRequestSchema,
} from '@modelcontextprotocol/sdk/types.js';
import { createCodedError, getPaths } from './lib/paths.mjs';
import { createIndexStore } from './lib/index-store.mjs';
import { createAnalytics } from './lib/analytics.mjs';
import { importMetricsFile } from './lib/metrics-importer.mjs';
import { handleFetchTranscriptSlice } from './lib/outlier-slicer.mjs';
import { prepareRetroPrompt } from './lib/prompt-builder.mjs';
import { createSidecarIpc } from './lib/sidecar-ipc.mjs';
import { createUiFeedbackStore } from './lib/ui-feedback-store.mjs';
import { buildDashboardPayload, maybeAutoHydrateFromSidecar, projectRun } from './lib/mcp-payloads.mjs';

export const APP_RESOURCE_URI = 'ui://skill-retro/app.html';
export const APP_MIME_TYPE = 'text/html;profile=mcp-app';
export const RESOURCE_META = { ui: { prefersBorder: false, permissions: { clipboardWrite: {} } } };
export const APP_ONLY_META = { ui: { visibility: ['app'] } };
export const OPEN_APP_META = {
  ui: { resourceUri: APP_RESOURCE_URI },
  'com.google.antigravity/ui': {
    entrypoints: [
      { type: 'aux_pane', title: 'Skill Retro', hideFloatingComposer: true },
      { type: 'global', title: 'Skill Retro' },
    ],
  },
};

const str = (d) => (d ? { type: 'string', description: d } : { type: 'string' });
const num = (d) => (d ? { type: 'number', description: d } : { type: 'number' });
const bool = (d) => (d ? { type: 'boolean', description: d } : { type: 'boolean' });
const arrStr = (d) => ({ type: 'array', items: { type: 'string' }, ...(d ? { description: d } : {}) });

function buildFallbackAppHtml(targetPath) {
  const safe = String(targetPath || '').replace(/</g, '&lt;');
  return [
    '<!DOCTYPE html><html lang="en"><head><meta charset="utf-8" /><title>Skill Retro</title>',
    '<style>body{margin:0;padding:24px;background:#0B0E14;color:#F1F5F9;font-family:system-ui,sans-serif}',
    '.card{max-width:520px;margin:24px auto;padding:20px;background:#121721;border:1px solid #334158;border-radius:10px}',
    'code{color:#38BDF8;font-family:ui-monospace,monospace}</style></head>',
    '<body><div class="card"><h2>Skill Retro UI bundle not built yet</h2>',
    `<p>Expected bundled MCP App HTML at <code>${safe}</code>.</p>`,
    '<p>Run <code>npm run build:ui</code> inside <code>tools/skill-retro</code>, then reopen this view.</p></div></body></html>',
  ].join('');
}

const READ_ONLY_ANNOTATIONS = { readOnlyHint: true, idempotentHint: true, openWorldHint: false };
const LOCAL_MUTATOR_ANNOTATIONS = { readOnlyHint: false, destructiveHint: false, idempotentHint: true, openWorldHint: false };

const okResult = (sc, text) => ({ content: [{ type: 'text', text: text ?? JSON.stringify(sc) }], structuredContent: sc });
const errResult = (err) => {
  const msg = err?.message || String(err);
  return { isError: true, content: [{ type: 'text', text: msg }], structuredContent: { error: msg, code: err?.code || 'ERROR' } };
};
const defineTool = (name, description, properties, handler, { required = [], meta, annotations } = {}) => ({
  definition: {
    name,
    description,
    inputSchema: { type: 'object', properties, ...(required.length ? { required } : {}) },
    ...(annotations ? { annotations } : {}),
    ...(meta ? { _meta: meta } : {}),
  },
  handler,
});
const appTool = (name, description, properties, handler, required = []) =>
  defineTool(name, description, properties, handler, { required, meta: APP_ONLY_META });

function buildToolEntries({ store, analytics, sidecarIpc, uiFeedback, autoSyncCooldownMs = 15_000 }) {
  const commonFilterProps = { allProjects: bool(), since: str(), until: str(), workflow: str(), runKind: str(), batchOnly: bool(), onlySinceLastDeep: bool(), quickLimit: num() };
  const payloadCtx = { store, analytics, sidecarIpc, uiFeedback };
  const ensureFreshSync = (forceSync = false) => {
    const lastSyncAt = store.getSyncStatus().lastSyncAt;
    const lastMs = lastSyncAt ? Date.parse(lastSyncAt) : NaN;
    if (!forceSync && Number.isFinite(lastMs) && (Date.now() - lastMs) < autoSyncCooldownMs) return null;
    return store.sync();
  };

  return [
    defineTool('open_skill_retro', 'Open the Skill Retro interactive longitudinal analytics and Retro launcher.', { allProjects: bool(), since: str(), workflow: str(), batchOnly: bool(), onlySinceLastDeep: bool(), quickLimit: num() }, async (args) => {
      const syncRes = ensureFreshSync(false);
      await maybeAutoHydrateFromSidecar({ store, sidecarIpc, force: Boolean(syncRes?.updated > 0) });
      return okResult(buildDashboardPayload(payloadCtx, args, 200));
    }, { meta: OPEN_APP_META, annotations: READ_ONLY_ANNOTATIONS }),
    defineTool('retro_sync', 'Incrementally index brain transcripts, self-evals, and batch metadata, auto-hydrating sidecar metadata by default.', {
      force: bool(),
      hydrateMetadata: bool('Auto-hydrate metadata from live sidecar if available (default true)'),
    }, async (args) => {
      const syncRes = store.sync({ force: Boolean(args.force) });
      let meta = { hydrated: false, updated: 0 };
      if (args.hydrateMetadata !== false) {
        meta = await maybeAutoHydrateFromSidecar({ store, sidecarIpc, force: Boolean(args.force) || syncRes.updated > 0 });
      }
      return okResult({ ...syncRes, metadataHydrated: meta.hydrated, metadataUpdated: meta.updated ?? 0 });
    }, { annotations: LOCAL_MUTATOR_ANNOTATIONS }),
    defineTool('retro_list_runs', 'List rolled-up root runs plus imported baselines.', {
      allProjects: bool(), workflow: str(), runKind: { type: 'string', enum: ['swarm-feedback', 'swarm-retro', 'swarm', 'other'] },
      batchOnly: bool(), normalEligibleOnly: bool(), deepEligibleOnly: bool(), onlySinceLastDeep: bool(), includeExcluded: bool(),
      verdict: str(), skill: str(), skillVersion: str('Filter by skill_version git hash'), tag: str(), since: str(), until: str(), unreviewedOnly: bool(), limit: num(),
      sortBy: { type: 'string', enum: ['startedAt', 'uncachedTokens', 'cacheHitPct', 'activeSec', 'failures', 'spikes'] },
    }, async (args) => {
      const res = store.listRuns(args);
      return okResult({ runs: res.runs.map(projectRun), totalRuns: res.totalRuns, totalConversations: res.totalConversations });
    }, { annotations: READ_ONLY_ANNOTATIONS }),
    defineTool('retro_inspect_run', 'Inspect a root run tree: agents, self-eval, batch, spikes, failures, annotations.', { runId: str(), onlySinceLastDeep: bool() }, async (args) => okResult(store.inspectRun(args.runId, { onlySinceLastDeep: Boolean(args.onlySinceLastDeep) })), { required: ['runId'], annotations: READ_ONLY_ANNOTATIONS }),
    defineTool('retro_trends', 'Compute longitudinal trends, failure Pareto, skill scorecard, and feedback-batch ROI.', {
      allProjects: bool(), since: str(), until: str(), bucket: { type: 'string', enum: ['day', 'week', 'run'] }, workflow: str(), batchOnly: bool(), onlySinceLastDeep: bool(),
    }, async (args) => okResult(analytics.computeTrends(args)), { annotations: READ_ONLY_ANNOTATIONS }),
    defineTool('retro_compare', 'Compare before vs after cohorts by skillVersion, tag, or cutoffDate.', { beforeTag: str(), afterTag: str(), beforeSkillVersion: str(), afterSkillVersion: str(), cutoffDate: str(), allProjects: bool(), workflow: str() }, async (args) => okResult(analytics.compareCohorts(args)), { annotations: READ_ONLY_ANNOTATIONS }),
    defineTool('retro_fetch_slice', 'Read a bounded (~24 KB) window around an outlier step from raw transcript.jsonl, or batch-fetch multiple slices directly to an outputPath inside an existing brain/<id>/ dir (returning only a compact manifest).', {
      conversationId: str('Single-slice mode: target conversation UUID'),
      stepIndex: num('Single-slice mode: center step index (non-negative integer)'),
      window: num('Steps before/after centerStep (0-10, default 3); also batch default'),
      maxCharsPerStep: num('Max chars per step content/error (200-4000, default 1500); also batch default'),
      requests: {
        type: 'array',
        description: 'Batch mode (requires outputPath): up to 100 slice requests.',
        items: {
          type: 'object',
          properties: {
            conversationId: str(),
            stepIndex: num(),
            window: num(),
            maxCharsPerStep: num(),
          },
          required: ['conversationId', 'stepIndex'],
        },
      },
      outputPath: str('Absolute path inside an existing brain/<id>/ dir (e.g. <scratchDir>/slices.json) to write JSON atomically and return a compact manifest only. Required for requests batch mode.'),
    }, async (args) => okResult(handleFetchTranscriptSlice({
      brainDir: store.paths.brainDir,
      repoRoot: store.paths.repoRoot,
      appDataDir: store.paths.appDataDir,
      conversationId: args.conversationId,
      stepIndex: args.stepIndex,
      window: args.window,
      maxCharsPerStep: args.maxCharsPerStep,
      requests: args.requests,
      outputPath: args.outputPath,
    })), { annotations: LOCAL_MUTATOR_ANNOTATIONS }),
    defineTool('retro_annotate', 'Persist tags, baselineLabel, outcome, notes, retroKind timestamps, and exclusion flags across re-syncs.', {
      runId: str(), tags: arrStr(), addTags: arrStr(), removeTags: arrStr(), baselineLabel: str(), outcome: str(), notes: str(),
      markReviewed: bool(), retroKind: { type: 'string', enum: ['normal', 'deep'] }, markNormalRetro: bool(), markDeepRetro: bool(), excluded: bool(), forceInclude: bool(),
      normalOverride: { type: 'string', enum: ['include', 'exclude', 'auto'] }, deepOverride: { type: 'string', enum: ['include', 'exclude', 'auto'] },
    }, async (args) => okResult(store.annotateRun(args)), { required: ['runId'], annotations: LOCAL_MUTATOR_ANNOTATIONS }),
    defineTool('retro_import_metrics', 'Import retro-metrics/v1 JSONL records into SQLite.', { filePath: str() }, async (args) => okResult(importMetricsFile(store, args.filePath)), { required: ['filePath'], annotations: LOCAL_MUTATOR_ANNOTATIONS }),
    defineTool('retro_sync_metadata', 'Hydrate optional ConversationService metadata.', {
      conversations: { type: 'array', items: { type: 'object', properties: { id: str(), title: str(), summary: str(), projectId: str(), archived: bool(), tags: arrStr(), parentConversationId: str(), rootConversationId: str() }, required: ['id'] } },
    }, async (args) => okResult(store.syncMetadata(args)), { required: ['conversations'], annotations: LOCAL_MUTATOR_ANNOTATIONS }),
    defineTool('retro_archive_runs', 'Archive or unarchive root runs in Antigravity via sidecar and sync SQLite archived flags.', {
      runIds: arrStr('Root conversation UUIDs to archive/unarchive'),
      archived: bool('Default true'),
    }, async (args) => {
      const runIds = Array.isArray(args.runIds)
        ? [...new Set(args.runIds.map((id) => (typeof id === 'string' ? id.trim() : '')).filter(Boolean))]
        : [];
      if (!runIds.length) throw createCodedError('runIds must be a non-empty array of conversation UUIDs', 'INVALID_ARGUMENT');
      const archived = args.archived !== false;
      if (!sidecarIpc.isAlive()) {
        return okResult({ ok: false, code: 'SIDECAR_OFFLINE', error: 'Skill Retro Sync & Launcher sidecar is offline. Enable it in Plugins -> Skill Retro or fall back to ConversationService/UpdateConversation.' });
      }
      let resp;
      try {
        resp = await sidecarIpc.sendRequest('archive_conversations', { conversationIds: runIds, archived }, { timeoutMs: 25_000 });
      } catch (err) {
        if (err?.code === 'UNSUPPORTED_ACTION') {
          return okResult({ ok: false, code: 'UNSUPPORTED_ACTION', error: 'Running Skill Retro sidecar is an older version without archive_conversations. Toggle Plugins -> Skill Retro sidecar off/on once to reload sidecar-sync.mjs.' });
        }
        return okResult({ ok: false, code: err?.code || 'SIDECAR_ERROR', error: err?.message || String(err) });
      }
      const succeeded = Array.isArray(resp?.succeeded) ? resp.succeeded : [];
      const failed = Array.isArray(resp?.failed) ? resp.failed : [];
      const sqliteUpdated = succeeded.length > 0 ? store.setArchivedFlags(succeeded, archived).updated ?? 0 : 0;
      return okResult({ ok: Boolean(resp?.allArchived), archived, archivedCount: resp?.archivedCount ?? succeeded.length, succeeded, failed, sqliteUpdated });
    }, { required: ['runIds'], annotations: LOCAL_MUTATOR_ANNOTATIONS }),

    appTool('app_get_dashboard', 'Fetch dashboard KPIs, action counts, runs, trends, syncStatus, sidecarStatus, pricingInfo, uiComments.', { ...commonFilterProps, autoHydrateMetadata: bool(), unreviewedOnly: bool(), includeExcluded: bool(), sortBy: str(), limit: num() }, async (args) => {
      const syncRes = ensureFreshSync(false);
      if (args.autoHydrateMetadata !== false) {
        await maybeAutoHydrateFromSidecar({ store, sidecarIpc, force: Boolean(syncRes?.updated > 0) });
      }
      return okResult(buildDashboardPayload(payloadCtx, args, 200));
    }),
    appTool('app_sync_now', 'Trigger disk sync + sidecar metadata hydration and return updated dashboard payload.', { force: bool(), ...commonFilterProps }, async (args) => {
      store.sync({ force: Boolean(args.force) });
      await maybeAutoHydrateFromSidecar({ store, sidecarIpc, force: true });
      return okResult(buildDashboardPayload(payloadCtx, args, 200));
    }),
    appTool('app_inspect_run', 'Inspect run tree details for UI drilldown.', { runId: str(), onlySinceLastDeep: bool() }, async (args) => okResult(store.inspectRun(args.runId, { onlySinceLastDeep: Boolean(args.onlySinceLastDeep) })), ['runId']),
    appTool('app_prepare_retro_prompt', 'Prepare Deep or Compare Retro prompt with exact eligible counts (legacy mode "quick" aliases to "deep").', {
      mode: { type: 'string', enum: ['deep', 'compare', 'quick'] }, quickLimit: num(), includeReviewed: bool(), onlySinceLastDeep: bool(),
      allProjects: bool(), since: str(), workflow: str(), batchOnly: bool(), beforeTag: str(), afterTag: str(), beforeSkillVersion: str(), afterSkillVersion: str(), cutoffDate: str(),
    }, async (args) => {
      ensureFreshSync(true);
      return okResult(prepareRetroPrompt(store, analytics, args));
    }, ['mode']),
    appTool('app_compare_cohorts', 'Compare cohorts for Before/After tab.', { beforeTag: str(), afterTag: str(), beforeSkillVersion: str(), afterSkillVersion: str(), cutoffDate: str(), allProjects: bool(), workflow: str() }, async (args) => okResult(analytics.compareCohorts(args))),
    appTool('app_update_annotation', 'Update run annotations, retroKind timestamps, or exclusion flags from the UI.', {
      runId: str(), retroKind: { type: 'string', enum: ['normal', 'deep'] }, markNormalRetro: bool(), markDeepRetro: bool(),
      markReviewed: bool(), excluded: bool(), forceInclude: bool(),
      normalOverride: { type: 'string', enum: ['include', 'exclude', 'auto'] }, deepOverride: { type: 'string', enum: ['include', 'exclude', 'auto'] },
      addTags: arrStr(), removeTags: arrStr(), baselineLabel: str(), notes: str(), onlySinceLastDeep: bool(),
    }, async (args) => okResult(store.annotateRun(args)), ['runId']),
    appTool('app_launch_conversation', 'Dispatch a new Antigravity conversation via the Skill Retro sidecar.', {
      title: str(), prompt: str(), model: str(), tags: arrStr(), uiCommentUids: arrStr(),
    }, async (args) => {
      if (!sidecarIpc.isAlive()) {
        return okResult({ ok: false, code: 'SIDECAR_OFFLINE', error: 'Skill Retro Sync & Launcher sidecar is offline.' });
      }
      try {
        const resp = await sidecarIpc.sendRequest('create_conversation', {
          title: args.title,
          prompt: args.prompt,
          model: typeof args.model === 'string' && args.model.trim() ? args.model.trim() : 'gemini-4-hydrogen-high',
          tags: args.tags,
        }, { timeoutMs: 20_000 });
        if (Array.isArray(args.uiCommentUids) && args.uiCommentUids.length) {
          uiFeedback.deleteComments({ uids: args.uiCommentUids });
        }
        return okResult({ ok: true, conversationId: resp?.conversationId || null, via: 'sidecar', remainingUiComments: uiFeedback.listComments() });
      } catch (err) {
        return okResult({ ok: false, code: err?.code || 'SIDECAR_ERROR', error: err?.message || String(err) });
      }
    }, ['prompt']),
    appTool('app_list_ui_comments', 'List persisted UI feedback comments.', {}, async () => okResult({ comments: uiFeedback.listComments() })),
    appTool('app_save_ui_comment', 'Save or edit an element-anchored UI feedback comment.', {
      uid: str(), targetId: str(), tab: str(), selector: str(), sourceFile: str(), textSnippet: str(), viewport: str(), commentText: str(),
    }, async (args) => okResult(uiFeedback.saveComment(args)), ['targetId', 'tab', 'selector', 'commentText']),
    appTool('app_delete_ui_comment', 'Delete one or multiple UI feedback comments by uid or uids.', { uid: str(), uids: arrStr() }, async (args) => okResult(uiFeedback.deleteComments(args))),
    appTool('app_clear_ui_comments', 'Delete all open UI feedback comments.', {}, async () => okResult(uiFeedback.clearComments())),
    appTool('app_prepare_ui_feedback_prompt', 'Build a swarm-harder dispatch prompt for open UI feedback comments.', { uids: arrStr() }, async (args) => okResult(uiFeedback.prepareUiFeedbackPrompt(args))),
  ];
}

export function createSkillRetroMcpServer(options = {}) {
  const paths = getPaths(options);
  const store = options.store || createIndexStore(options);
  const analytics = createAnalytics(store);
  const sidecarIpc = createSidecarIpc(store.paths || paths);
  const uiFeedback = createUiFeedbackStore(store.db);
  const entries = buildToolEntries({ store, analytics, sidecarIpc, uiFeedback, autoSyncCooldownMs: options.autoSyncCooldownMs });
  const toolDefinitions = entries.map((e) => e.definition);
  const toolsByName = new Map(entries.map((e) => [e.definition.name, e]));

  const server = new Server({ name: 'skill-retro', version: '2.0.0' }, { capabilities: { tools: {}, resources: {} } });
  server.setRequestHandler(ListToolsRequestSchema, async () => ({ tools: toolDefinitions }));
  server.setRequestHandler(CallToolRequestSchema, async (req) => {
    const entry = toolsByName.get(req.params?.name);
    if (!entry) throw new McpError(ErrorCode.MethodNotFound, `Unknown tool: ${req.params?.name}`);
    const args = req.params?.arguments && typeof req.params.arguments === 'object' ? req.params.arguments : {};
    try { return await entry.handler(args); } catch (err) { return errResult(err); }
  });
  server.setRequestHandler(ListResourcesRequestSchema, async () => ({
    resources: [{ uri: APP_RESOURCE_URI, name: 'Skill Retro', description: 'Longitudinal Antigravity transcript telemetry and Retro launcher.', mimeType: APP_MIME_TYPE, _meta: RESOURCE_META }],
  }));
  server.setRequestHandler(ReadResourceRequestSchema, async (req) => {
    if (req.params?.uri !== APP_RESOURCE_URI) throw new McpError(ErrorCode.InvalidParams, `Unknown resource URI: ${req.params?.uri}`);
    const targetPath = options.appHtmlPath || process.env.SKILL_RETRO_APP_HTML || paths.distAppHtml;
    let html = targetPath && fs.existsSync(targetPath) && fs.statSync(targetPath).isFile() ? fs.readFileSync(targetPath, 'utf8') : '';
    if (!html.trim()) html = buildFallbackAppHtml(targetPath || paths.distAppHtml);
    return { contents: [{ uri: APP_RESOURCE_URI, mimeType: APP_MIME_TYPE, text: html, _meta: RESOURCE_META }] };
  });

  return { server, store, analytics, sidecarIpc, uiFeedback };
}

function isEntrypoint(importMetaUrl) {
  if (!process.argv[1]) return false;
  try {
    const entry = fs.realpathSync(path.resolve(process.argv[1]));
    const self = fs.realpathSync(fileURLToPath(importMetaUrl));
    return process.platform === 'win32' ? entry.toLowerCase() === self.toLowerCase() : entry === self;
  } catch { return false; }
}

if (isEntrypoint(import.meta.url)) {
  const { server, store } = createSkillRetroMcpServer();
  server.onerror = (err) => process.stderr.write(`[skill-retro mcp error] ${err?.message || err}\n`);
  const shutdown = () => { store.close(); void server.close().catch(() => {}); };
  process.stdin.once('end', shutdown);
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);
  await server.connect(new StdioServerTransport());
}
