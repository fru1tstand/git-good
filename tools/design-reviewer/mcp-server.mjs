#!/usr/bin/env node
/**
 * Git Good Lab — Official `@modelcontextprotocol/sdk` Stdio MCP App Server
 *
 * Exposes `ui://gitgood-lab/app.html`, 5 model-visible tools (`open_beta_lab`,
 * `list_open_comments`, `get_snapshot_info`, `mark_comment_resolved`,
 * `update_model_catalog`), and 42 app-only tools (`visibility: ["app"]`)
 * backed by shared `./lib/*` services.
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Server } from '@modelcontextprotocol/sdk/server/index.js';
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import {
  CallToolRequestSchema,
  ErrorCode,
  ListResourcesRequestSchema,
  ListToolsRequestSchema,
  McpError,
  ReadResourceRequestSchema,
} from '@modelcontextprotocol/sdk/types.js';
import { createCodedError, getPaths, resolveRepoRoot } from './lib/paths.mjs';
import { ALL_ROUTES, ALLOWED_KEYCODES, SCENARIOS } from './lib/route-catalog.mjs';
import { createSessionStore } from './lib/session-store.mjs';
import { createDraftStore } from './lib/draft-store.mjs';
import { createDispatchStore } from './lib/dispatch-store.mjs';
import { createAdbService } from './lib/adb-service.mjs';
import { createFitnotesService } from './lib/fitnotes-service.mjs';
import { createLiveMirrorServer } from './lib/live-mirror-server.mjs';
import { createFeedbackBatchService, extractCommandError } from './lib/feedback-batch.mjs';
import { createPluginStatusService } from './lib/plugin-status.mjs';

export const APP_RESOURCE_URI = 'ui://gitgood-lab/app.html';
export const APP_MIME_TYPE = 'text/html;profile=mcp-app';
export const RESOURCE_META = {
  ui: {
    prefersBorder: false,
    permissions: { clipboardWrite: {} },
  },
};
export const APP_ONLY_META = { ui: { visibility: ['app'] } };
export const OPEN_BETA_LAB_META = {
  ui: { resourceUri: APP_RESOURCE_URI },
  'com.google.antigravity/ui': {
    entrypoints: [
      { type: 'aux_pane', title: 'Git Good Lab', hideFloatingComposer: true },
      { type: 'global', title: 'Git Good Lab' },
    ],
  },
};

const str = (description) => (description ? { type: 'string', description } : { type: 'string' });
const num = (description) => (description ? { type: 'number', description } : { type: 'number' });
const bool = (description) => (description ? { type: 'boolean', description } : { type: 'boolean' });

function buildFallbackAppHtml(targetPath) {
  const safePath = String(targetPath || '').replace(/</g, '&lt;');
  return [
    '<!DOCTYPE html><html lang="en"><head><meta charset="utf-8" /><title>Git Good Lab</title>',
    '<style>body{margin:0;padding:24px;background:#0B0E14;color:#F1F5F9;font-family:system-ui,sans-serif}',
    '.card{max-width:520px;margin:24px auto;padding:20px;background:#121721;border:1px solid #334158;border-radius:10px}',
    'code{color:#38BDF8;font-family:ui-monospace,monospace}</style></head>',
    '<body><div class="card"><h2>Git Good Lab UI bundle not built yet</h2>',
    `<p>Expected bundled MCP App HTML at <code>${safePath}</code>.</p>`,
    '<p>Run <code>npm run build:ui</code> inside <code>tools/design-reviewer</code>, then reopen this view.</p>',
    '</div></body></html>',
  ].join('');
}

const okResult = (structuredContent, text) => ({
  content: [{ type: 'text', text: text ?? JSON.stringify(structuredContent) }],
  structuredContent,
});

function errResult(err) {
  const message = extractCommandError(err);
  return {
    isError: true,
    content: [{ type: 'text', text: message }],
    structuredContent: {
      error: message,
      code: err?.code || 'ERROR',
      ...(err?.details ? { details: err.details } : {}),
    },
  };
}

const defineTool = (name, description, properties, handler, { required = [], meta } = {}) => ({
  definition: {
    name,
    description,
    inputSchema: { type: 'object', properties, ...(required.length ? { required } : {}) },
    ...(meta ? { _meta: meta } : {}),
  },
  handler,
});

const appTool = (name, description, properties, handler, required = []) =>
  defineTool(name, description, properties, handler, { required, meta: APP_ONLY_META });

function buildToolEntries({ paths, store, draftStore, dispatchStore, adb, fitnotes, mirrorServer, batchService, pluginStatus }) {
  const safeDevices = async () => {
    try {
      return (await adb.listDevices()).devices || [];
    } catch {
      return [];
    }
  };
  const safeBackups = () => {
    try {
      return fitnotes.listFitnotesBackups().backups || [];
    } catch {
      return [];
    }
  };
  const getLiveMirrorPayload = () => {
    const info = mirrorServer?.getInfo?.();
    return info ? { available: true, wsUrl: info.wsUrl, token: info.token, port: info.port } : { available: false };
  };
  const getSpawnCapabilities = () => ({
    sidecarAlive: Boolean(dispatchStore.isSidecarAlive()),
    cliAvailable: Boolean(String(process.env.ANTIGRAVITY_LS_ADDRESS || '').trim()),
    hasCsrfToken: Boolean(String(process.env.ANTIGRAVITY_CSRF_TOKEN || '').trim()),
    hasProjectId: Boolean(String(process.env.ANTIGRAVITY_PROJECT_ID || '').trim()),
  });

  return [
  // Model-visible tools (5)
  defineTool(
    'open_beta_lab',
    'Open the Git Good Lab interactive Android beta-testing cockpit (device viewport, FitNotes Time-Machine, and feedback drawer).',
    { initialTab: { type: 'string', enum: ['viewport', 'timemachine', 'feedback'] }, device: str('Optional ADB device serial.'), route: str('Optional NavRoute hint.') },
    async (args) => {
      const summary = store.getSessionSummary();
      const draftState = draftStore.getDraftState();
      const dispatchCatalog = await dispatchStore.getDispatchCatalog({ refreshProjects: false });
      const devices = await safeDevices();
      const backups = safeBackups();
      const openCommentCount = summary.comments.filter((c) => !c.resolved).length;
      const totalCommentCount = summary.comments.length;
      const draftCommentCount = draftState.comments.length;
      const snapshotCount = summary.snapshots.length;
      const onlineDevices = devices.filter((d) => d.state === 'device');
      const spawnCapabilities = getSpawnCapabilities();
      return okResult(
        {
          initialTab: args.initialTab || 'viewport',
          device: args.device || onlineDevices[0]?.serial || '',
          route: args.route || null,
          repoName: path.basename(paths.repoRoot) || 'git-good',
          openCommentCount,
          totalCommentCount,
          draftCommentCount,
          draftSnapshotCount: draftState.snapshots.length,
          draftStorageKind: draftState.storageKind,
          sidecarAlive: dispatchCatalog.sidecar.alive,
          selectedModelId: dispatchCatalog.prefs.selectedModelId,
          selectedProjectId: dispatchCatalog.prefs.selectedProjectId,
          modelCount: Object.keys(dispatchCatalog.models || {}).length,
          cliSpawnAvailable: spawnCapabilities.cliAvailable,
          snapshotCount,
          latestSnapshotId: summary.snapshots[0]?.id || null,
          devices,
          devicesSummary: `${onlineDevices.length} online (${devices.length} total)`,
          backupCount: backups.length,
          availableRoutes: ALL_ROUTES,
          availableScenarios: SCENARIOS,
        },
        `Git Good Lab ready: ${draftCommentCount} queued draft comment(s) (${draftState.storageKind}), ${openCommentCount} open legacy comments, ${onlineDevices.length} online device(s), ${backups.length} FitNotes backup(s).`,
      );
    },
    { meta: OPEN_BETA_LAB_META },
  ),
  defineTool(
    'list_open_comments',
    'Return open (or all) gitgood-feedback/v1 comments from .design-review/session.json.',
    { includeResolved: bool('Include resolved comments (default false).') },
    async (args) => {
      const { feedbackJson } = store.listComments({ includeResolved: Boolean(args.includeResolved) });
      return okResult(feedbackJson, JSON.stringify(feedbackJson, null, 2));
    },
  ),
  defineTool(
    'get_snapshot_info',
    'Return device, route, resolution, stateContext, and PNG paths for captured design-review snapshots.',
    { snapshotId: str('Optional snapshot ID. Omit to list all.') },
    async (args) => {
      const info = store.getSnapshotInfo({ snapshotId: args.snapshotId });
      return okResult(info, JSON.stringify(info, null, 2));
    },
  ),
  defineTool(
    'mark_comment_resolved',
    'Mark a design-review comment resolved (or reopen it) and re-sync feedback.md and feedback.json.',
    { uid: str('Comment uid to update.'), resolved: bool('Resolved state (default true).'), resolutionNote: str('Summary of fix.') },
    async (args) => okResult(store.markCommentResolved({ uid: args.uid, resolved: args.resolved !== undefined ? Boolean(args.resolved) : true, resolutionNote: args.resolutionNote })),
    { required: ['uid'] },
  ),
  defineTool(
    'update_model_catalog',
    'Persist the live Antigravity model catalog (modelId -> displayName) into Git Good Lab models-cache.json.',
    {
      models: {
        type: 'object',
        additionalProperties: { type: 'string' },
        description: 'Map of modelId -> displayName from swarm(action="models", all=true).',
      },
    },
    async (args) => okResult(dispatchStore.saveModelsCache({ models: args.models, source: 'agent-refresh' })),
    { required: ['models'] },
  ),
  // App-only session, snapshot & device inspection tools (8)
  appTool(
    'get_session_state',
    'Return full session state, persisted draft queue, dispatch catalog, plugin status, devices, FitNotes backups, routes, scenarios, and live mirror info.',
    { loadedUiFingerprint: str('Optional 16-char SHA-256 build fingerprint embedded in the loaded UI.') },
    async (args) => {
      const draftState = draftStore.getDraftState();
      const dispatchConfig = await dispatchStore.getDispatchCatalog({ refreshProjects: true });
      return okResult({
        ...store.getSessionSummary(),
        draftSnapshots: draftState.snapshots,
        draftComments: draftState.comments,
        draftStorage: { kind: draftState.storageKind, dir: draftState.storageDir, updatedAt: draftState.updatedAt },
        dispatchConfig,
        spawnCapabilities: getSpawnCapabilities(),
        pluginStatus: pluginStatus.getPluginStatus({ loadedUiFingerprint: args.loadedUiFingerprint }),
        feedbackJsonPath: '.design-review/feedback.json',
        feedbackMdPath: '.design-review/feedback.md',
        devices: await safeDevices(),
        backups: safeBackups(),
        routes: ALL_ROUTES,
        scenarios: SCENARIOS,
        liveMirror: getLiveMirrorPayload(),
      });
    },
  ),
  appTool('get_live_mirror_info', 'Return loopback WebSocket mirror connection info for live device streaming.', {}, async () =>
    okResult(getLiveMirrorPayload()),
  ),
  appTool('get_live_frame', 'Capture a single lightweight live device PNG frame in memory without saving a snapshot or layout.', { device: str() }, async (args) =>
    okResult(await adb.captureLiveFrame({ device: args.device })),
  ),
  appTool('get_snapshot_image', 'Return base64 PNG data URL for a snapshot (raw or annotated).', { snapshotId: str(), variant: { type: 'string', enum: ['raw', 'annotated'] } }, async (args) => okResult(store.getSnapshotImage({ snapshotId: args.snapshotId, variant: args.variant })), ['snapshotId']),
  appTool('discard_ephemeral_snapshot', 'Discard an unsaved in-memory right-click snapshot without touching disk.', { snapshotId: str() }, async (args) => okResult(store.discardPendingSnapshot({ snapshotId: args.snapshotId })), ['snapshotId']),
  appTool('delete_snapshot', 'Delete a snapshot, its files, and its comments.', { snapshotId: str() }, async (args) => okResult(store.deleteSnapshot({ snapshotId: args.snapshotId })), ['snapshotId']),
  appTool('list_devices', 'List connected ADB devices.', {}, async () => okResult(await adb.listDevices())),
  appTool('snap_screen', 'Capture active device screenshot (foldable-aware) and Compose layout tree.', { device: str(), includeNodes: bool(), ephemeral: bool('Stage in memory until a comment is saved.'), stateless: bool('Return snapshot purely in memory with zero backend state or disk writes.') }, async (args) =>
    okResult(await adb.snapScreen({ device: args.device, includeNodes: args.includeNodes ?? true, ephemeral: Boolean(args.ephemeral), stateless: Boolean(args.stateless), stateContext: store.readSession().lastTimeMachine ?? null })),
  ),
  // App-only interactive device controls (4)
  appTool('send_tap', 'Send a tap gesture to the active logical display.', { device: str(), x: num(), y: num() }, async (args) => okResult(await adb.sendTap(args)), ['x', 'y']),
  appTool('send_swipe', 'Send a swipe gesture to the active logical display.', { device: str(), x1: num(), y1: num(), x2: num(), y2: num(), durationMs: num() }, async (args) => okResult(await adb.sendSwipe(args)), ['x1', 'y1', 'x2', 'y2']),
  appTool('send_text', 'Send escaped ASCII text input to the device.', { device: str(), text: str() }, async (args) => okResult(await adb.sendText(args)), ['text']),
  appTool('send_key', 'Send an allowlisted Android keyevent.', { device: str(), keycode: { type: 'string', enum: [...ALLOWED_KEYCODES] } }, async (args) => okResult(await adb.sendKey(args)), ['keycode']),
  // App-only feedback CRUD & annotated PNG tools (5)
  appTool(
    'save_comment',
    'Save a new testTag-anchored comment and re-sync feedback files.',
    { snapshotId: str(), routeName: str(), designId: str(), testTag: { type: ['string', 'null'] }, ancestorTags: { type: 'array', items: { type: 'string' } }, component: str(), label: str(), textSnippet: str(), bounds: { type: ['object', 'null'] }, text: str() },
    async (args) => okResult(store.saveComment(args)),
    ['snapshotId', 'designId', 'text'],
  ),
  appTool('update_comment', 'Update comment text or resolution status.', { uid: str(), text: str(), resolved: bool(), resolutionNote: str() }, async (args) => okResult(store.updateComment(args)), ['uid']),
  appTool('delete_comment', 'Delete a single comment by uid.', { uid: str() }, async (args) => okResult(store.deleteComment(args)), ['uid']),
  appTool('clear_comments', 'Clear all comments or only resolved comments.', { resolvedOnly: bool() }, async (args) => okResult(store.clearComments({ resolvedOnly: Boolean(args.resolvedOnly) }))),
  appTool('save_annotated_png', 'Save composited annotated PNG for a snapshot and sync feedback files.', { snapshotId: str(), dataUrl: str() }, async (args) => okResult(store.saveAnnotatedPng(args)), ['snapshotId', 'dataUrl']),
  // App-only durable draft queue tools (6) — persisted in ${PLUGIN_DATA} / .design-review/drafts/
  appTool('get_draft_snapshot_assets', 'Return persisted PNG data URL and Compose layout nodes for a draft snapshot.', { snapshotId: str(), includeNodes: bool() }, async (args) =>
    okResult(draftStore.getDraftSnapshotAssets({ snapshotId: args.snapshotId, includeNodes: args.includeNodes ?? true })),
    ['snapshotId'],
  ),
  appTool('save_draft_comment', 'Persist a queued draft comment (and its snapshot assets) atomically so reloads and plugin updates never wipe it.', { comment: { type: 'object' }, snapshot: { type: ['object', 'null'] }, imageDataUrl: { type: ['string', 'null'] } }, async (args) =>
    okResult(draftStore.saveDraftComment(args)),
    ['comment'],
  ),
  appTool('update_draft_comment', 'Update a persisted draft comment text atomically.', { uid: str(), text: str() }, async (args) =>
    okResult(draftStore.updateDraftComment(args)),
    ['uid', 'text'],
  ),
  appTool('delete_draft_comment', 'Delete a persisted draft comment (and prune its snapshot if no comments remain).', { uid: str() }, async (args) =>
    okResult(draftStore.deleteDraftComment(args)),
    ['uid'],
  ),
  appTool(
    'remove_draft_comments',
    'Remove only the specified draft comment UIDs (and prune snapshots orphaned by that removal), leaving concurrently added comments untouched.',
    { uids: { type: 'array', items: { type: 'string' } } },
    async (args) => okResult(draftStore.removeDraftComments(args)),
    ['uids'],
  ),
  appTool('delete_draft_snapshot', 'Delete a persisted draft snapshot and its comments.', { snapshotId: str() }, async (args) =>
    okResult(draftStore.deleteDraftSnapshot(args)),
    ['snapshotId'],
  ),
  appTool('clear_draft_queue', 'Clear all persisted draft comments and snapshots after a batch has been dispatched.', {}, async () =>
    okResult(draftStore.clearDraftQueue()),
  ),
  appTool(
    'save_dispatch_prefs',
    'Persist selected Project ID, Model ID, autoInstallAndSnap (:app:installDebug) toggle, project aliases/custom projects, and recent dispatch metadata.',
    {
      selectedProjectId: str(),
      selectedModelId: str(),
      autoInstallAndSnap: bool(),
      projectAlias: { type: 'object', properties: { id: str(), label: str() } },
      customProject: { type: 'object', properties: { id: str(), label: str() } },
      removeCustomProjectId: str(),
      recordDispatch: { type: 'object' },
    },
    async (args) => okResult({ ok: true, prefs: dispatchStore.savePrefs(args) }),
  ),
  appTool(
    'refresh_dispatch_catalog',
    'Refresh active Antigravity projects via sidecar ListConversations and optionally trigger a background flash helper to refresh models-cache.json.',
    { includeModels: bool(), projectId: str() },
    async (args) => {
      if (!dispatchStore.isSidecarAlive()) {
        throw createCodedError(
          "Git Good Lab Dispatcher sidecar is not running. Enable 'Git Good Lab Dispatcher' under Plugins → Git Good Lab (customization://gitgood-lab), then click ↻.",
          'SIDECAR_OFFLINE',
        );
      }
      await dispatchStore.sendSidecarRequest('list_projects', {}, { timeoutMs: 10_000 });
      let modelRefresh = { started: false, alreadyRunning: false, conversationId: null, beforeUpdatedAt: null, error: null };
      if (args.includeModels) {
        try {
          const res = await dispatchStore.sendSidecarRequest(
            'refresh_models',
            { projectId: String(args.projectId || '').trim() },
            { timeoutMs: 15_000 },
          );
          modelRefresh = {
            started: true,
            alreadyRunning: Boolean(res.alreadyRunning),
            conversationId: res.conversationId || null,
            beforeUpdatedAt: res.beforeUpdatedAt || null,
            error: null,
          };
        } catch (err) {
          modelRefresh = {
            started: false,
            alreadyRunning: false,
            conversationId: null,
            beforeUpdatedAt: null,
            error: extractCommandError(err),
          };
        }
      }
      const catalog = await dispatchStore.getDispatchCatalog({ refreshProjects: false });
      return okResult({ ok: true, catalog, modelRefresh });
    },
  ),
  appTool(
    'get_dispatch_catalog',
    'Return current cached projects, models, prefs, and sidecar status without network refresh.',
    {},
    async () => okResult(await dispatchStore.getDispatchCatalog({ refreshProjects: false })),
  ),
  appTool(
    'prepare_feedback_batch',
    'Build a self-contained inline swarm-harder prompt (with pre-resolved source/doc/prototype context, on-device visual verification, and scoped auto-commit) from in-memory comments/snapshots without touching shared feedback.json or session.json.',
    {
      snapshots: { type: 'array', items: { type: 'object' } },
      comments: { type: 'array', items: { type: 'object' } },
      annotatedPngs: { type: 'object' },
      autoInstallAndSnap: bool('Include :app:installDebug on connected phone (default true); static UI verifies via Tier 1 preview-snap.mjs, reserving adb-snap.mjs strictly for interactive/device-only E2E.'),
      scope: { type: 'string', enum: ['app', 'plugin'], description: "Feedback scope ('app' for Android Compose UI, 'plugin' for Git Good Lab UI)." },
    },
    async (args) => okResult(batchService.prepareFeedbackBatch(args)),
    ['comments'],
  ),
  appTool(
    'spawn_swarm_conversation',
    'Spawn a new top-level Antigravity/Jetski Swarm conversation via the Git Good Lab Dispatcher sidecar or Language Server bridge.',
    {
      title: str(),
      prompt: str(),
      model: str('Required model ID from models-cache.json.'),
      projectId: str('Optional Antigravity project UUID.'),
      batchId: str('Optional feedback batch ID.'),
      tags: { type: 'array', items: { type: 'string' }, description: 'Optional Antigravity conversation tags.' },
    },
    async (args) => okResult(await batchService.spawnSwarmConversation(args)),
    ['prompt', 'model'],
  ),
  appTool(
    'get_plugin_status',
    'Check whether Git Good Lab UI, backend, or sidecar files have changed since this server booted or since the loaded UI bundle was built.',
    { loadedUiFingerprint: str('Optional 16-char SHA-256 build fingerprint embedded in the loaded UI.') },
    async (args) => okResult(pluginStatus.getPluginStatus({ loadedUiFingerprint: args.loadedUiFingerprint })),
  ),
  appTool(
    'restart_plugin',
    'Rebuild dist/app.html if stale (or forceRebuild is true) and ask the sidecar to hot-restart the gitgood-lab MCP server.',
    { forceRebuild: bool('Force rebuilding dist/app.html even if the UI fingerprint matches.') },
    async (args) => okResult(await pluginStatus.restartPlugin({ forceRebuild: Boolean(args.forceRebuild) })),
  ),
  // App-only debug deploy, FitNotes Time-Machine & scenario tools (11)
  appTool('deploy_debug', 'Build and install :app:installDebug on the target device and launch MainActivity.', { device: str(), autoSnap: bool() }, async (args) => okResult(await adb.deployDebug(args))),
  appTool('list_fitnotes_backups', 'List .fitnotes backup filenames in training_data/ (zero file contents).', {}, async () => okResult(fitnotes.listFitnotesBackups())),
  appTool('list_fitnotes_dates', 'List aggregate workout dates and set/exercise counts from a FitNotes backup (zero PII).', { backupName: str() }, async (args) => okResult(fitnotes.listFitnotesDates(args)), ['backupName']),
  appTool('load_fitnotes_day', 'Export Day T-1 snapshot + Day T queue via :tools:sim and launch Time-Machine on device.', { backupName: str(), date: str(), device: str(), route: str(), autoSnap: bool() }, async (args) => okResult(await fitnotes.loadFitnotesDay(args)), ['backupName', 'date']),
  appTool(
    'set_app_clock',
    'Pin or reset the debug app clock date without wiping Room.',
    { device: str(), clockDate: str('Target YYYY-MM-DD date.'), clear: bool('Clear persisted mock clock back to real time.'), route: str(), autoSnap: bool() },
    async (args) => okResult(await fitnotes.setAppClock(args)),
  ),
  appTool(
    'set_debug_overlay',
    'Show or hide the on-device debug Time-Machine overlay without wiping Room or navigating.',
    { device: str(), enabled: bool('Show or hide the on-device debug overlay.') },
    async (args) => okResult(await fitnotes.setDebugOverlay(args)),
    ['enabled'],
  ),
  appTool(
    'apply_fitnotes_workout',
    'Export a single FitNotes workout day via :tools:sim export-day and stage or finish+finalize it on today without wiping Room.',
    {
      backupName: str(),
      date: str('Source FitNotes workout date (YYYY-MM-DD).'),
      mode: { type: 'string', enum: ['stage', 'finish'], description: 'Stage into ActiveWorkout or finish and finalize.' },
      device: str(),
      route: str(),
      autoSnap: bool(),
    },
    async (args) => okResult(await fitnotes.applyFitnotesWorkout(args)),
    ['backupName', 'date'],
  ),
  appTool(
    'import_fitnotes_workouts',
    'Push a FitNotes .fitnotes backup temporarily to device and run production ImportFitNotesUseCase for the latest X workouts (overwriting matching dates; auto-removes device backup after receipt).',
    {
      backupName: str('FitNotes .fitnotes backup filename in training_data/.'),
      workoutCount: num('Number of most recent logged workout dates to import (1..365).'),
      overwriteDates: bool('Overwrite existing Git Good commits on matched imported dates (default true).'),
      device: str('Optional ADB device serial.'),
      route: str('Target NavRoute after import (default TodayHub).'),
      autoSnap: bool('Capture a post-import snapshot (default false).'),
    },
    async (args) => okResult(await fitnotes.importFitnotesWorkouts(args)),
    ['backupName', 'workoutCount'],
  ),
  appTool(
    'wipe_device_db',
    'Wipe the debug app Room database, reseed curated catalog + starter plans, and reset streak/layoff prefs while preserving settings and API keys.',
    {
      device: str('Optional ADB device serial.'),
      route: str('Target NavRoute after wipe (default TodayHub).'),
      autoSnap: bool('Capture a post-wipe snapshot (default false).'),
    },
    async (args) => okResult(await fitnotes.wipeDeviceDb(args)),
  ),
  appTool('jump_route_or_scenario', 'Launch a DebugLaunchExtras route, clockDate, or DB-wiping scenario (requires confirmWipe: true for scenarios).', { device: str(), route: str(), scenario: { type: 'string', enum: SCENARIOS.map((s) => s.id) }, clockDate: str(), confirmWipe: bool(), autoSnap: bool() }, async (args) => okResult(await fitnotes.jumpRouteOrScenario(args))),
  appTool('clear_device_sim_data', 'Remove /sdcard/Android/data/me.fru1t.gitgood/files/sim on device and optionally reset app.', { device: str(), resetApp: bool(), clearLocalExport: bool() }, async (args) => okResult(await fitnotes.clearDeviceSimData(args))),
  ];
}

export function createGitGoodLabMcpServer({
  repoRoot,
  reviewDir,
  pluginDataDir,
  draftDir,
  dispatchDir,
  projectsDir,
  sessionStore,
  draftStore: injectedDraftStore,
  dispatchStore: injectedDispatchStore,
  adbService,
  fitnotesService,
  mirrorServer,
  pluginStatusService,
  appHtmlPath,
  execRunner,
  sleepFn,
} = {}) {
  const paths = getPaths(resolveRepoRoot(repoRoot));
  const store = sessionStore || createSessionStore({ repoRoot: paths.repoRoot, reviewDir });
  const draftStore = injectedDraftStore || createDraftStore({ repoRoot: paths.repoRoot, pluginDataDir, draftDir });
  const dispatchStore =
    injectedDispatchStore ||
    createDispatchStore({
      repoRoot: paths.repoRoot,
      pluginDataDir,
      dispatchDir,
      draftDir: draftStore.draftDir,
      projectsDir,
      writeRepoPointer: true,
    });
  const adb = adbService || createAdbService({ repoRoot: paths.repoRoot, sessionStore: store, execRunner, sleepFn });
  const fitnotes = fitnotesService || createFitnotesService({ repoRoot: paths.repoRoot, sessionStore: store, adbService: adb, execRunner, sleepFn });
  const batchService = createFeedbackBatchService({ repoRoot: paths.repoRoot, execRunner, draftStore, dispatchStore });
  const resolvedAppHtmlPath = appHtmlPath || process.env.GITGOOD_LAB_APP_HTML || paths.distAppHtml;
  const pluginStatus =
    pluginStatusService ||
    createPluginStatusService({
      repoRoot: paths.repoRoot,
      dispatchStore,
      appHtmlPath: resolvedAppHtmlPath,
      execRunner,
      onBeforeRestart: () => mirrorServer?.stopSessions?.('plugin_restarting'),
    });

  const entries = buildToolEntries({ paths, store, draftStore, dispatchStore, adb, fitnotes, mirrorServer, batchService, pluginStatus });
  const toolDefinitions = entries.map((e) => e.definition);
  const toolsByName = new Map(entries.map((e) => [e.definition.name, e]));

  const getResourceMeta = () => {
    const info = mirrorServer?.getInfo?.();
    if (!info) return RESOURCE_META;
    return {
      ui: {
        prefersBorder: false,
        permissions: { clipboardWrite: {} },
        csp: { connectDomains: [info.wsOrigin, info.httpOrigin] },
      },
    };
  };

  const server = new Server({ name: 'gitgood-lab', version: '1.0.0' }, { capabilities: { tools: {}, resources: {} } });
  server.setRequestHandler(ListToolsRequestSchema, async () => ({ tools: toolDefinitions }));

  server.setRequestHandler(CallToolRequestSchema, async (request) => {
    const entry = toolsByName.get(request.params?.name);
    if (!entry) throw new McpError(ErrorCode.MethodNotFound, `Unknown tool: ${request.params?.name}`);
    const args = request.params?.arguments && typeof request.params.arguments === 'object' ? request.params.arguments : {};
    try {
      return await entry.handler(args);
    } catch (err) {
      return errResult(err);
    }
  });

  server.setRequestHandler(ListResourcesRequestSchema, async () => ({
    resources: [{ uri: APP_RESOURCE_URI, name: 'Git Good Lab', description: 'Interactive Obsidian Forge Android beta-testing cockpit for Git Good.', mimeType: APP_MIME_TYPE, _meta: getResourceMeta() }],
  }));

  server.setRequestHandler(ReadResourceRequestSchema, async (request) => {
    if (request.params?.uri !== APP_RESOURCE_URI) {
      throw new McpError(ErrorCode.InvalidParams, `Unknown resource URI: ${request.params?.uri}`);
    }
    const targetPath = resolvedAppHtmlPath;
    let html = targetPath && fs.existsSync(targetPath) && fs.statSync(targetPath).isFile() ? fs.readFileSync(targetPath, 'utf8') : '';
    if (!html.trim()) html = buildFallbackAppHtml(targetPath || paths.distAppHtml);
    return { contents: [{ uri: APP_RESOURCE_URI, mimeType: APP_MIME_TYPE, text: html, _meta: getResourceMeta() }] };
  });

  return server;
}

function isEntrypoint(importMetaUrl) {
  if (!process.argv[1]) return false;
  try {
    const entry = fs.realpathSync(path.resolve(process.argv[1]));
    const self = fs.realpathSync(fileURLToPath(importMetaUrl));
    return process.platform === 'win32' ? entry.toLowerCase() === self.toLowerCase() : entry === self;
  } catch {
    return false;
  }
}

if (isEntrypoint(import.meta.url)) {
  const paths = getPaths(resolveRepoRoot());
  const store = createSessionStore({ repoRoot: paths.repoRoot });
  const adb = createAdbService({ repoRoot: paths.repoRoot, sessionStore: store });
  const mirrorServer = createLiveMirrorServer({ adbService: adb, repoRoot: paths.repoRoot });
  try {
    await mirrorServer.start();
  } catch (err) {
    process.stderr.write(`[gitgood-lab mirror warning] ${err?.message || err}\n`);
  }
  const server = createGitGoodLabMcpServer({ repoRoot: paths.repoRoot, sessionStore: store, adbService: adb, mirrorServer });
  server.onerror = (err) => process.stderr.write(`[gitgood-lab mcp error] ${err?.message || err}\n`);
  const shutdown = () => {
    void mirrorServer.stop().catch(() => {});
    void server.close().catch(() => {});
  };
  process.stdin.once('end', shutdown);
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);
  await server.connect(new StdioServerTransport());
}
