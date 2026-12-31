import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { InMemoryTransport } from '@modelcontextprotocol/sdk/inMemory.js';
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js';
import { APP_MIME_TYPE, APP_RESOURCE_URI, createSkillRetroMcpServer } from '../mcp-server.mjs';
import { writeFileAtomic } from '../lib/paths.mjs';
import { createSidecarSync } from '../sidecar-sync.mjs';
import { createTempWorkspace, seedSyntheticSwarmTree, writeTranscript } from './fixtures.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const pkgRoot = path.resolve(__dirname, '..');

const EXPECTED_MODEL_TOOLS = [
  'open_skill_retro',
  'retro_sync',
  'retro_list_runs',
  'retro_inspect_run',
  'retro_trends',
  'retro_compare',
  'retro_fetch_slice',
  'retro_annotate',
  'retro_import_metrics',
  'retro_sync_metadata',
  'retro_archive_runs',
];

const EXPECTED_APP_TOOLS = [
  'app_get_dashboard',
  'app_sync_now',
  'app_inspect_run',
  'app_prepare_retro_prompt',
  'app_compare_cohorts',
  'app_update_annotation',
  'app_launch_conversation',
  'app_list_ui_comments',
  'app_save_ui_comment',
  'app_delete_ui_comment',
  'app_clear_ui_comments',
  'app_prepare_ui_feedback_prompt',
];

test('MCP server exposes 11 model tools + 12 app-only tools, annotations, valid UI resource CSP, and end-to-end tool calls', async () => {
  const ws = createTempWorkspace();
  const { coordId, worker1Id } = seedSyntheticSwarmTree(ws);
  const { server, store } = createSkillRetroMcpServer({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair();
  const client = new Client({ name: 'test-client', version: '1.0.0' }, { capabilities: {} });

  try {
    await Promise.all([server.connect(serverTransport), client.connect(clientTransport)]);

    const { tools } = await client.listTools();
    const names = tools.map((t) => t.name);
    for (const n of [...EXPECTED_MODEL_TOOLS, ...EXPECTED_APP_TOOLS]) {
      assert.ok(names.includes(n), `Missing MCP tool: ${n}`);
    }
    const openTool = tools.find((t) => t.name === 'open_skill_retro');
    assert.equal(openTool._meta?.ui?.resourceUri, APP_RESOURCE_URI);
    assert.equal(openTool._meta?.['com.google.antigravity/ui']?.entrypoints?.[0]?.hideFloatingComposer, true);
    for (const roName of ['open_skill_retro', 'retro_list_runs', 'retro_inspect_run', 'retro_trends', 'retro_compare']) {
      assert.equal(tools.find((t) => t.name === roName)?.annotations?.readOnlyHint, true, `${roName} should have readOnlyHint=true`);
    }
    for (const mutName of ['retro_sync', 'retro_fetch_slice', 'retro_annotate', 'retro_import_metrics', 'retro_sync_metadata', 'retro_archive_runs']) {
      assert.equal(tools.find((t) => t.name === mutName)?.annotations?.readOnlyHint, false, `${mutName} should have readOnlyHint=false`);
    }
    const fetchTool = tools.find((t) => t.name === 'retro_fetch_slice');
    assert.ok(!fetchTool?.inputSchema?.required || fetchTool.inputSchema.required.length === 0);
    assert.ok(fetchTool?.inputSchema?.properties?.requests);
    assert.ok(fetchTool?.inputSchema?.properties?.outputPath);
    for (const appName of EXPECTED_APP_TOOLS) {
      assert.deepEqual(tools.find((t) => t.name === appName)?._meta?.ui?.visibility, ['app']);
    }

    // Verify bundled dist/app.html resource & CSP compliance
    const resList = await client.listResources();
    assert.equal(resList.resources[0].uri, APP_RESOURCE_URI);
    assert.equal(resList.resources[0].mimeType, APP_MIME_TYPE);
    const resRead = await client.readResource({ uri: APP_RESOURCE_URI });
    const html = resRead.contents[0].text;
    assert.match(html, /Run Deep Retro/);
    assert.match(html, /deepReadinessPill/);
    assert.match(html, /Swarm · Retro/);
    assert.match(html, /toggle-deep/);
    assert.doesNotMatch(html, /id="runQuickRetroBtn"/);
    assert.doesNotMatch(html, /toggle-normal/);
    assert.doesNotMatch(html, /pillNormalCount/);
    assert.doesNotMatch(html, /\+Force/);
    assert.doesNotMatch(html, /force-chip/);
    assert.doesNotMatch(html, /<script\s+[^>]*src\s*=/i);
    assert.doesNotMatch(html, /<link\s+[^>]*rel\s*=\s*["']?stylesheet/i);

    // Call open_skill_retro (auto-syncs on first call, defaults onlySinceLastDeep=true)
    const opened = await client.callTool({ name: 'open_skill_retro', arguments: {} });
    assert.notEqual(opened.isError, true);
    assert.equal(opened.structuredContent.actionCounts.onlySinceLastDeep, true);
    assert.equal(opened.structuredContent.actionCounts.deepReadyProductRuns, 1);
    assert.equal(opened.structuredContent.actionCounts.deepRecommendedRuns, 20);
    assert.equal(opened.structuredContent.actionCounts.deepRuns, 1);
    assert.equal(typeof opened.structuredContent.kpis.retroCostSharePct, 'number');
    assert.equal(opened.structuredContent.runs.length, 1);
    assert.equal(opened.structuredContent.runs[0].normalOverride, null);
    assert.equal(opened.structuredContent.runs[0].deepOverride, null);
    assert.equal(opened.structuredContent.runs[0].normalDefault, true);
    assert.equal(opened.structuredContent.runs[0].deepDefault, true);
    assert.ok(Array.isArray(opened.structuredContent.availableSkillVersions));
    assert.ok('skillVersion' in opened.structuredContent.runs[0]);
    assert.equal(opened.structuredContent.trends.conversationPoints.length, 1);
    assert.equal(opened.structuredContent.trends.conversationPoints[0].runId, coordId);

    // Filter runs & compare cohorts by skillVersion
    store.db.prepare('UPDATE conversations SET skill_version = ? WHERE root_id = ? OR id = ?').run('abc1234', coordId, coordId);
    const bySv = await client.callTool({ name: 'retro_list_runs', arguments: { skillVersion: 'abc1234' } });
    assert.equal(bySv.structuredContent.totalRuns, 1);
    assert.equal(bySv.structuredContent.runs[0].skillVersion, 'abc1234');
    const bySvMiss = await client.callTool({ name: 'retro_list_runs', arguments: { skillVersion: 'dead999' } });
    assert.equal(bySvMiss.structuredContent.totalRuns, 0);

    const cmpSv = await client.callTool({
      name: 'retro_compare',
      arguments: { beforeSkillVersion: 'dead999', afterSkillVersion: 'abc1234' },
    });
    assert.equal(cmpSv.structuredContent.beforeLabel, 'sv:dead999');
    assert.equal(cmpSv.structuredContent.afterLabel, 'sv:abc1234');
    assert.equal(cmpSv.structuredContent.before.runs, 0);
    assert.equal(cmpSv.structuredContent.after.runs, 1);

    // Fetch bounded raw transcript slice on worker1 failure step
    const slice = await client.callTool({
      name: 'retro_fetch_slice',
      arguments: { conversationId: worker1Id, stepIndex: 3, window: 1 },
    });
    assert.notEqual(slice.isError, true);
    assert.equal(slice.structuredContent.centerStep, 3);
    assert.ok(slice.structuredContent.steps.length >= 2);
    assert.ok(Buffer.byteLength(JSON.stringify(slice.structuredContent), 'utf8') < 25 * 1024);

    // Batched retro_fetch_slice writes slices.json inside brain/<coordId>/scratch and returns compact manifest
    const batchOutPath = path.join(ws.brainDir, coordId, 'scratch', 'slices.json');
    const batchSlice = await client.callTool({
      name: 'retro_fetch_slice',
      arguments: {
        requests: [
          { conversationId: coordId, stepIndex: 1, window: 1 },
          { conversationId: worker1Id, stepIndex: 3, window: 1 },
        ],
        outputPath: batchOutPath,
      },
    });
    assert.notEqual(batchSlice.isError, true);
    assert.equal(batchSlice.structuredContent.ok, true);
    assert.equal(batchSlice.structuredContent.mode, 'batch');
    assert.equal(batchSlice.structuredContent.totalRequested, 2);
    assert.equal(batchSlice.structuredContent.succeeded, 2);
    assert.equal('steps' in batchSlice.structuredContent, false);
    assert.equal(fs.existsSync(batchOutPath), true);

    // Typo outputPath returns structured INVALID_OUTPUT_PATH error without creating phantom dir
    const typoId = '11111111-1111-4111-8111-111111111119';
    const typoRes = await client.callTool({
      name: 'retro_fetch_slice',
      arguments: {
        requests: [{ conversationId: worker1Id, stepIndex: 3 }],
        outputPath: path.join(ws.brainDir, typoId, 'scratch', 'slices.json'),
      },
    });
    assert.equal(typoRes.isError, true);
    assert.equal(typoRes.structuredContent.code, 'INVALID_OUTPUT_PATH');
    assert.match(typoRes.structuredContent.error, /Conversation ID typo/);
    assert.equal(fs.existsSync(path.join(ws.brainDir, typoId)), false);

    // App prompt preparation for deep / compare + legacy quick -> deep alias (all wrapped in swarm-harder + Step 5 auto-commit)
    const quickAliasPrompt = await client.callTool({
      name: 'app_prepare_retro_prompt',
      arguments: { mode: 'quick', quickLimit: 5 },
    });
    assert.equal(quickAliasPrompt.structuredContent.mode, 'deep');
    assert.equal(quickAliasPrompt.structuredContent.runCount, 1);
    assert.equal(quickAliasPrompt.structuredContent.conversationCount, 3);
    assert.match(quickAliasPrompt.structuredContent.prompt, /Deep Longitudinal Skill Retro/);
    assert.match(quickAliasPrompt.structuredContent.prompt, /swarm-harder/);

    const deepPrompt = await client.callTool({
      name: 'app_prepare_retro_prompt',
      arguments: { mode: 'deep' },
    });
    assert.match(deepPrompt.structuredContent.prompt, /Deep Longitudinal Skill Retro/);
    assert.match(deepPrompt.structuredContent.prompt, /\*\*always\*\* spawn both `retro-judgement` and `retro-test-roi`/);
    assert.match(deepPrompt.structuredContent.prompt, /Zero-Edit Exit Default/);
    assert.match(deepPrompt.structuredContent.prompt, /Mandatory Subtractive Pruning & Graduation Pass/);
    assert.match(deepPrompt.structuredContent.prompt, /retro_archive_runs/);
    assert.match(deepPrompt.structuredContent.prompt, /without capping\/bundling open questions/);
    assert.match(deepPrompt.structuredContent.prompt, /updates it monotonically after any post-Step-5 follow-up/);
    assert.match(deepPrompt.structuredContent.prompt, /swarm-harder/);

    const cmpPrompt = await client.callTool({
      name: 'app_prepare_retro_prompt',
      arguments: { mode: 'compare', cutoffDate: '2026-12-24' },
    });
    assert.match(cmpPrompt.structuredContent.prompt, /cohort comparison retro/i);
    assert.match(cmpPrompt.structuredContent.prompt, /swarm-harder/);

    // retro_archive_runs offline fallback when sidecar is not running
    const offlineArch = await client.callTool({ name: 'retro_archive_runs', arguments: { runIds: [coordId] } });
    assert.equal(offlineArch.structuredContent.ok, false);
    assert.equal(offlineArch.structuredContent.code, 'SIDECAR_OFFLINE');

    // App annotation update records normalRetroAt and removes run from quickRuns without silent re-check fallback
    const annRes = await client.callTool({
      name: 'app_update_annotation',
      arguments: { runId: coordId, retroKind: 'normal', markNormalRetro: true, addTags: ['verified'] },
    });
    assert.equal(annRes.structuredContent.actionCounts.quickRuns, 0);
    assert.equal(annRes.structuredContent.actionCounts.isReCheckFallback, false);
    assert.ok(annRes.structuredContent.annotations.normalRetroAt);

    // Per-kind normalOverride / deepOverride via app_update_annotation + app_inspect_run onlySinceLastDeep
    const ovInc = await client.callTool({
      name: 'app_update_annotation',
      arguments: { runId: coordId, normalOverride: 'include', markDeepRetro: true },
    });
    assert.equal(ovInc.structuredContent.annotations.normalOverride, 'include');
    assert.equal(ovInc.structuredContent.actionCounts.quickRuns, 1);

    const inspSince = await client.callTool({
      name: 'app_inspect_run',
      arguments: { runId: coordId, onlySinceLastDeep: true },
    });
    assert.equal(inspSince.structuredContent.run.deepDefault, false);
    assert.equal(inspSince.structuredContent.run.deepIncluded, false);
    assert.equal(inspSince.structuredContent.run.normalIncluded, true);

    const ovReset = await client.callTool({
      name: 'app_update_annotation',
      arguments: { runId: coordId, normalOverride: 'auto', deepOverride: 'exclude' },
    });
    assert.equal(ovReset.structuredContent.annotations.normalOverride, null);
    assert.equal(ovReset.structuredContent.annotations.deepOverride, 'exclude');
    assert.equal(ovReset.structuredContent.actionCounts.quickRuns, 0);
    assert.equal(ovReset.structuredContent.actionCounts.deepRuns, 0);

    await client.callTool({
      name: 'app_update_annotation',
      arguments: { runId: coordId, deepOverride: 'auto' },
    });

    // UI Feedback CRUD + app_launch_conversation offline fallback
    const saved = await client.callTool({
      name: 'app_save_ui_comment',
      arguments: {
        targetId: 'runs-table',
        tab: 'runs',
        selector: 'div[data-ui-target="runs-table"]',
        sourceFile: 'tools/skill-retro/ui/views.js',
        commentText: 'Make title column wider',
      },
    });
    assert.equal(saved.structuredContent.comments.length, 1);
    const uid1 = saved.structuredContent.comment.uid;
    const saved2 = await client.callTool({
      name: 'app_save_ui_comment',
      arguments: { targetId: 'topbar', tab: 'overview', selector: 'header[data-ui-target="topbar"]', commentText: 'Tighten padding' },
    });
    const uid2 = saved2.structuredContent.comment.uid;
    const prepFb = await client.callTool({ name: 'app_prepare_ui_feedback_prompt', arguments: {} });
    assert.equal(prepFb.structuredContent.commentCount, 2);
    assert.match(prepFb.structuredContent.prompt, /swarm-harder/);

    const offlineLaunch = await client.callTool({
      name: 'app_launch_conversation',
      arguments: { title: 'Test', prompt: 'Hello', uiCommentUids: [uid1] },
    });
    assert.equal(offlineLaunch.structuredContent.ok, false);
    assert.equal(offlineLaunch.structuredContent.code, 'SIDECAR_OFFLINE');

    // Comments still present after failed offline launch; delete uids array works cleanly
    const delBatch = await client.callTool({ name: 'app_delete_ui_comment', arguments: { uids: [uid1, uid2] } });
    assert.equal(delBatch.structuredContent.deleted, 2);
    assert.equal(delBatch.structuredContent.comments.length, 0);

    const inspected = await client.callTool({ name: 'app_inspect_run', arguments: { runId: coordId } });
    assert.equal(inspected.structuredContent.agents.length, 3);

    // Missing run error returns structured isError
    const missing = await client.callTool({ name: 'retro_inspect_run', arguments: { runId: 'does-not-exist' } });
    assert.equal(missing.isError, true);
    assert.equal(missing.structuredContent.code, 'ENOENT');

    // Live sidecar retro_archive_runs updates Antigravity + SQLite archived flags
    const sidecar = createSidecarSync({
      repoRoot: ws.repoRoot,
      pluginDataDir: ws.pluginDataDir,
      brainDir: ws.brainDir,
      projectsDir: '__none__',
      env: { ANTIGRAVITY_LS_ADDRESS: '127.0.0.1:19999', ANTIGRAVITY_CSRF_TOKEN: 'tok' },
      fetchImpl: async () => ({ ok: true, status: 200, text: async () => '{}' }),
      heartbeatIntervalMs: 60_000,
      pollIntervalMs: 20,
    });
    sidecar.start();
    try {
      const archRes = await client.callTool({ name: 'retro_archive_runs', arguments: { runIds: [coordId], archived: true } });
      assert.equal(archRes.structuredContent.ok, true);
      assert.equal(archRes.structuredContent.archivedCount, 1);
      assert.equal(archRes.structuredContent.sqliteUpdated, 3);
      assert.equal(store.inspectRun(coordId).run.archived, true);
    } finally {
      sidecar.stop();
    }
  } finally {
    await client.close().catch(() => {});
    await server.close().catch(() => {});
    store.close();
    ws.cleanup();
  }
});

test('MCP server starts over real StdioClientTransport with --data-dir and fallback HTML when dist missing', async () => {
  const ws = createTempWorkspace();
  const transport = new StdioClientTransport({
    command: process.execPath,
    args: [path.join(pkgRoot, 'mcp-server.mjs'), `--data-dir=${ws.pluginDataDir}`],
    cwd: pkgRoot,
    env: {
      ...process.env,
      SKILL_RETRO_BRAIN_DIR: ws.brainDir,
      SKILL_RETRO_PROJECTS_DIR: '__none__',
      SKILL_RETRO_REPO_ROOT: ws.repoRoot,
      SKILL_RETRO_APP_HTML: path.join(ws.root, 'missing.html'),
    },
  });
  const client = new Client({ name: 'stdio-client', version: '1.0.0' }, { capabilities: {} });

  try {
    await client.connect(transport);
    const res = await client.readResource({ uri: APP_RESOURCE_URI });
    assert.match(res.contents[0].text, /UI bundle not built yet/);
    const syncRes = await client.callTool({ name: 'retro_sync', arguments: {} });
    assert.notEqual(syncRes.isError, true);
    assert.equal(syncRes.structuredContent.scanned, 0);
  } finally {
    await client.close().catch(() => {});
    await transport.close().catch(() => {});
    ws.cleanup();
  }
});

test('MCP server auto-syncs stale dashboard, bypasses cooldown on app_prepare_retro_prompt, accepts onlySinceLastDeep in retro_trends, passes default Hydrogen model, and flags stale sidecar', async () => {
  const ws = createTempWorkspace();
  const { coordId } = seedSyntheticSwarmTree(ws);
  const { server, store, sidecarIpc } = createSkillRetroMcpServer({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
    autoSyncCooldownMs: 60_000,
  });

  const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair();
  const client = new Client({ name: 'fresh-sync-client', version: '1.0.0' }, { capabilities: {} });

  try {
    await Promise.all([server.connect(serverTransport), client.connect(clientTransport)]);

    const open1 = await client.callTool({ name: 'open_skill_retro', arguments: {} });
    assert.equal(open1.structuredContent.runs.length, 1);

    // Backdate last_sync_at so open_skill_retro auto-syncs a newly added transcript
    const newId1 = 'abababab-1111-4000-8000-000000000001';
    writeTranscript(ws.brainDir, newId1, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T12:00:00Z', content: '/swarm-harder New run 1' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T12:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: path.join(ws.repoRoot, 'A.kt') } }] },
    ]);
    store.db.prepare("INSERT OR REPLACE INTO sync_meta (key, value) VALUES ('last_sync_at', ?)").run('2026-12-28T00:00:00Z');

    const open2 = await client.callTool({ name: 'open_skill_retro', arguments: {} });
    assert.equal(open2.structuredContent.runs.length, 2);

    // Add a second run within cooldown; app_prepare_retro_prompt must bypass cooldown
    const newId2 = 'abababab-1111-4000-8000-000000000002';
    writeTranscript(ws.brainDir, newId2, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-28T13:00:00Z', content: '/swarm-harder New run 2' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-28T13:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1000, cache_read_tokens: 0, output_tokens: 50, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: path.join(ws.repoRoot, 'B.kt') } }] },
    ]);
    const prep = await client.callTool({ name: 'app_prepare_retro_prompt', arguments: { mode: 'deep' } });
    assert.equal(prep.structuredContent.mode, 'deep');
    assert.equal(prep.structuredContent.runCount, 3);

    // retro_trends accepts onlySinceLastDeep
    await client.callTool({ name: 'retro_annotate', arguments: { runId: coordId, retroKind: 'deep', markDeepRetro: true } });
    const trendsSince = await client.callTool({ name: 'retro_trends', arguments: { onlySinceLastDeep: true } });
    assert.equal(trendsSince.structuredContent.totalEligibleRuns, 2);

    // Stale sidecar detection + explicit default model in app_launch_conversation
    const handlerMtime = fs.statSync(path.join(pkgRoot, 'lib', 'sidecar-handlers.mjs')).mtimeMs;
    fs.mkdirSync(store.paths.sidecarRequestsDir, { recursive: true });
    fs.mkdirSync(store.paths.sidecarResponsesDir, { recursive: true });
    writeFileAtomic(
      store.paths.sidecarStatusFile,
      JSON.stringify({
        pid: process.pid,
        startedAt: new Date(handlerMtime - 60_000).toISOString(),
        heartbeatAt: new Date().toISOString(),
        lsConfigured: true,
        hasCsrfToken: true,
      }),
    );
    const status = sidecarIpc.getStatusSummary();
    assert.equal(status.alive, true);
    assert.equal(status.stale, true);

    let capturedReq = null;
    const poller = setInterval(() => {
      for (const file of fs.readdirSync(store.paths.sidecarRequestsDir)) {
        if (!file.endsWith('.json')) continue;
        const reqPath = path.join(store.paths.sidecarRequestsDir, file);
        capturedReq = JSON.parse(fs.readFileSync(reqPath, 'utf8'));
        fs.unlinkSync(reqPath);
        writeFileAtomic(
          path.join(store.paths.sidecarResponsesDir, file),
          JSON.stringify({ ok: true, conversationId: 'new-conv-1' }),
        );
      }
    }, 15);
    try {
      const launched = await client.callTool({
        name: 'app_launch_conversation',
        arguments: { title: 'Quick Retro', prompt: 'Go' },
      });
      assert.equal(launched.structuredContent.ok, true);
      assert.equal(capturedReq?.action, 'create_conversation');
      assert.equal(capturedReq?.payload?.model, 'gemini-4-hydrogen-high');
    } finally {
      clearInterval(poller);
    }
  } finally {
    await client.close().catch(() => {});
    await server.close().catch(() => {});
    store.close();
    ws.cleanup();
  }
});
