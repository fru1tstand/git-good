import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { fileURLToPath } from 'node:url';
import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { StdioClientTransport } from '@modelcontextprotocol/sdk/client/stdio.js';
import { InMemoryTransport } from '@modelcontextprotocol/sdk/inMemory.js';
import {
  APP_MIME_TYPE,
  APP_RESOURCE_URI,
  createGitGoodLabMcpServer,
} from './mcp-server.mjs';
import { ALL_ROUTES, SCENARIOS } from './lib/route-catalog.mjs';
import { evaluateHookPayload } from '../../.agents/scripts/guard-git-stage.mjs';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

// Valid 1x1 transparent PNG (67 bytes)
const TINY_PNG_BASE64 =
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=';
const TINY_PNG_DATA_URL = `data:image/png;base64,${TINY_PNG_BASE64}`;
const TINY_PNG_BUFFER = Buffer.from(TINY_PNG_BASE64, 'base64');

const EXPECTED_MODEL_TOOLS = [
  'open_beta_lab',
  'list_open_comments',
  'get_snapshot_info',
  'mark_comment_resolved',
  'update_model_catalog',
];

const EXPECTED_APP_ONLY_TOOLS = [
  'get_session_state',
  'get_live_mirror_info',
  'get_live_frame',
  'get_snapshot_image',
  'discard_ephemeral_snapshot',
  'delete_snapshot',
  'list_devices',
  'snap_screen',
  'send_tap',
  'send_swipe',
  'send_text',
  'send_key',
  'save_comment',
  'update_comment',
  'delete_comment',
  'clear_comments',
  'save_annotated_png',
  'get_draft_snapshot_assets',
  'save_draft_comment',
  'update_draft_comment',
  'delete_draft_comment',
  'remove_draft_comments',
  'delete_draft_snapshot',
  'clear_draft_queue',
  'save_dispatch_prefs',
  'refresh_dispatch_catalog',
  'get_dispatch_catalog',
  'prepare_feedback_batch',
  'spawn_swarm_conversation',
  'get_plugin_status',
  'restart_plugin',
  'deploy_debug',
  'list_fitnotes_backups',
  'list_fitnotes_dates',
  'load_fitnotes_day',
  'set_app_clock',
  'set_debug_overlay',
  'apply_fitnotes_workout',
  'import_fitnotes_workouts',
  'wipe_device_db',
  'jump_route_or_scenario',
  'clear_device_sim_data',
];

function createTempRepo() {
  return fs.mkdtempSync(path.join(os.tmpdir(), 'gg-mcp-lab-'));
}

function seedSyntheticFitnotesDb(dbPath) {
  fs.mkdirSync(path.dirname(dbPath), { recursive: true });
  const db = new DatabaseSync(dbPath);
  try {
    db.exec(`
      CREATE TABLE exercise (
        _id INTEGER PRIMARY KEY AUTOINCREMENT,
        name TEXT NOT NULL
      );
      CREATE TABLE training_log (
        _id INTEGER PRIMARY KEY AUTOINCREMENT,
        exercise_id INTEGER NOT NULL,
        date TEXT NOT NULL,
        metric_weight REAL,
        reps INTEGER,
        Comment TEXT
      );
      INSERT INTO exercise (_id, name) VALUES (1, 'TOP_SECRET_EXERCISE_BARBELL');
      INSERT INTO exercise (_id, name) VALUES (2, 'PRIVATE_DUMBBELL_ROW');
      INSERT INTO training_log (exercise_id, date, metric_weight, reps, Comment)
        VALUES (1, '2026-04-10', 100.0, 5, 'PII_SECRET_NOTE_SHOULD_NEVER_LEAK');
      INSERT INTO training_log (exercise_id, date, metric_weight, reps, Comment)
        VALUES (2, '2026-04-10 08:15:00', 40.0, 8, 'ANOTHER_PRIVATE_COMMENT');
      INSERT INTO training_log (exercise_id, date, metric_weight, reps, Comment)
        VALUES (1, '2026-04-08', 95.0, 5, NULL);
    `);
  } finally {
    db.close();
  }
}

function createMockExecRunner(repoRoot) {
  const calls = [];
  let lastStatusReceipt = null;
  const runner = async (cmd, args = []) => {
    calls.push({ cmd, args: [...args] });
    const joined = args.join(' ');
    if (cmd.endsWith('adb') || cmd === 'adb') {
      if (args[0] === 'devices') {
        return {
          stdout: 'List of devices attached\nR5CX123456\tdevice product:q6q model:SM_F966Q device:q6q\n',
          stderr: '',
        };
      }
      if (joined.includes('dumpsys display')) {
        return {
          stdout: 'Display Device Info\n  state ON\n  uniqueId "local:4630946446083123200"\nLogicalDisplay{mDisplayId=0, mState=ON}',
          stderr: '',
        };
      }
      if (joined.includes('wm density')) return { stdout: 'Physical density: 440\n', stderr: '' };
      if (joined.includes('screencap')) return { stdout: TINY_PNG_BUFFER, stderr: '' };
      if (joined.includes('rm -f') && joined.includes('gg_last_action_status.json')) {
        lastStatusReceipt = null;
        return { stdout: '', stderr: '' };
      }
      if (joined.includes('am') && joined.includes('start')) {
        const reqIdx = args.indexOf('debug_status_request_id');
        if (reqIdx !== -1) {
          const actIdx = args.indexOf('debug_workout_action');
          lastStatusReceipt = {
            requestId: args[reqIdx + 1],
            action: actIdx !== -1 ? args[actIdx + 1] : 'stage',
            status: 'ok',
            stagedExerciseCount: 1,
            stagedSetCount: 2,
            droppedExercises: [],
            droppedSetCount: 0,
            message: 'Staged 2 sets',
          };
        }
        return { stdout: 'Starting: Intent { cmp=me.fru1t.gitgood/.MainActivity }\nStatus: ok', stderr: '' };
      }
      if (joined.includes('cat') && joined.includes('gg_last_action_status.json')) {
        if (!lastStatusReceipt) throw new Error('cat: No such file or directory');
        return { stdout: JSON.stringify(lastStatusReceipt), stderr: '' };
      }
      return { stdout: 'Starting: Intent { cmp=me.fru1t.gitgood/.MainActivity }\nStatus: ok', stderr: '' };
    }
    if (cmd.endsWith('android') || cmd === 'android') {
      const outIdx = args.indexOf('--output');
      if (args[0] === 'screen' && outIdx !== -1) {
        fs.writeFileSync(args[outIdx + 1], TINY_PNG_BUFFER);
        return { stdout: '', stderr: '' };
      }
      if (args[0] === 'layout' && outIdx !== -1) {
        fs.writeFileSync(
          args[outIdx + 1],
          JSON.stringify([
            {
              package: 'me.fru1t.gitgood',
              type: 'APPLICATION',
              layer: 1,
              bounds: '[0,0][1080,2520]',
              content: [
                {
                  class: 'android.view.View',
                  'resource-id': 'gg_route:TodayHub',
                  bounds: '[0,0][1080,2520]',
                  children: [
                    {
                      class: 'android.widget.Button',
                      'resource-id': 'today_start_cta',
                      text: 'START WORKOUT',
                      bounds: '[80,620][1000,720]',
                    },
                  ],
                },
              ],
            },
          ]),
          'utf8',
        );
        return { stdout: '', stderr: '' };
      }
    }
    if (joined.includes('export-snapshot') || joined.includes('export-day')) {
      const outDir = path.join(repoRoot, 'build', 'sim-reports', 'day-t');
      fs.mkdirSync(outDir, { recursive: true });
      if (joined.includes('export-snapshot')) {
        fs.writeFileSync(path.join(outDir, 'snapshot.json'), JSON.stringify({ commits: [{ id: 'c1' }] }));
      }
      fs.writeFileSync(
        path.join(outDir, 'day_workout.json'),
        JSON.stringify({ exercises: [{ name: 'HIDDEN_EX' }], sets: [{ reps: 5 }, { reps: 5 }] }),
      );
      return { stdout: 'Export complete', stderr: '' };
    }
    return { stdout: 'BUILD SUCCESSFUL', stderr: '' };
  };
  return { runner, calls };
}

async function connectInMemoryClient(serverOptions) {
  const server = createGitGoodLabMcpServer(serverOptions);
  const client = new Client({ name: 'test-client', version: '1.0.0' });
  const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair();
  await Promise.all([server.connect(serverTransport), client.connect(clientTransport)]);
  return {
    client,
    server,
    close: async () => {
      await client.close();
      await server.close();
    },
  };
}

test('MCP tools/list & resources/read expose exact _meta entrypoints, 42 app-only tools, and valid HTML bundle', async () => {
  const tmpDir = createTempRepo();
  const customHtmlPath = path.join(tmpDir, 'custom-app.html');
  fs.writeFileSync(customHtmlPath, '<!DOCTYPE html><html><body><div id="ok">Custom v1</div></body></html>', 'utf8');

  try {
    // Verify using real dist/app.html bundle + GITGOOD_LAB_APP_HTML + fallback tests
    const distAppHtml = path.join(__dirname, 'dist', 'app.html');
    assert.ok(fs.existsSync(distAppHtml), 'Expected dist/app.html to be built before running integrated MCP tests');
    const conn = await connectInMemoryClient({
      repoRoot: tmpDir,
      appHtmlPath: distAppHtml,
      sleepFn: async () => {},
    });
    try {
      const info = conn.client.getServerVersion();
      assert.equal(info.name, 'gitgood-lab');

      const listedTools = await conn.client.listTools();
      assert.equal(listedTools.tools.length, 47);

      const byName = new Map(listedTools.tools.map((t) => [t.name, t]));
      for (const name of EXPECTED_MODEL_TOOLS) {
        const tool = byName.get(name);
        assert.ok(tool, `Missing model-visible tool ${name}`);
        assert.notDeepEqual(tool._meta?.ui?.visibility, ['app'], `${name} must remain model-visible`);
      }

      const openLab = byName.get('open_beta_lab');
      assert.deepEqual(openLab._meta, {
        ui: { resourceUri: APP_RESOURCE_URI },
        'com.google.antigravity/ui': {
          entrypoints: [
            { type: 'aux_pane', title: 'Git Good Lab', hideFloatingComposer: true },
            { type: 'global', title: 'Git Good Lab' },
          ],
        },
      });
      assert.deepEqual(openLab.inputSchema.required || [], []);

      for (const name of EXPECTED_APP_ONLY_TOOLS) {
        const tool = byName.get(name);
        assert.ok(tool, `Missing app-only tool ${name}`);
        assert.deepEqual(tool._meta, { ui: { visibility: ['app'] } }, `${name} must have app-only visibility`);
      }

      const listedRes = await conn.client.listResources();
      assert.equal(listedRes.resources.length, 1);
      assert.equal(listedRes.resources[0].uri, APP_RESOURCE_URI);
      assert.equal(listedRes.resources[0].mimeType, APP_MIME_TYPE);
      assert.deepEqual(listedRes.resources[0]._meta, {
        ui: { prefersBorder: false, permissions: { clipboardWrite: {} } },
      });

      const readRes = await conn.client.readResource({ uri: APP_RESOURCE_URI });
      assert.equal(readRes.contents.length, 1);
      assert.equal(readRes.contents[0].mimeType, APP_MIME_TYPE);
      assert.deepEqual(readRes.contents[0]._meta, {
        ui: { prefersBorder: false, permissions: { clipboardWrite: {} } },
      });
      const htmlText = readRes.contents[0].text;
      assert.ok(htmlText.length > 1000 && Buffer.byteLength(htmlText, 'utf8') < 10 * 1024 * 1024);
      assert.doesNotMatch(htmlText, /<script[^>]+src=/i);
      assert.doesNotMatch(htmlText, /<link[^>]+rel=["']stylesheet["']/i);
      assert.match(htmlText, /statusBannerCommentHint/);
      assert.match(htmlText, /Click to add comment/);
      assert.doesNotMatch(htmlText, /Click to copy/);
      assert.match(htmlText, /save_draft_comment/);
      assert.match(htmlText, /projectSelect/);
      assert.match(htmlText, /modelSelect/);
      assert.match(htmlText, /autoInstallSnapToggle/);
      assert.match(htmlText, /Auto-install on phone/);
      assert.match(htmlText, /refreshCatalogBtn/);
      assert.match(htmlText, /remove_draft_comments/);
      assert.match(htmlText, /restartPluginBtn/);
      assert.match(htmlText, /pluginSelectedBox/);
      assert.match(htmlText, /data-ui-build="[a-f0-9]{16}"/);
      assert.match(htmlText, /popoverScopeBadge/);
      assert.match(htmlText, /restart_plugin/);
      assert.match(htmlText, /get_plugin_status/);
      assert.match(htmlText, /leftShelf/);
      assert.match(htmlText, /rightDock/);
      assert.match(htmlText, /liveDeviceSlot/);
      assert.match(htmlText, /snapCountBadge/);
      assert.doesNotMatch(htmlText, /id="filmstripPanel"/);
      assert.doesNotMatch(htmlText, /id="filmstripList"/);
      assert.match(htmlText, /tmClockMinusMonthBtn/);
      assert.match(htmlText, /tmClockPlusMonthBtn/);
      assert.match(htmlText, /toggleDebugOverlayBtn/);
      assert.match(htmlText, /tmImportCountInput/);
      assert.match(htmlText, /tmImportWorkoutsBtn/);
      assert.match(htmlText, /wipeDbBtn/);
      assert.match(htmlText, /Simulate Workout/);
      assert.doesNotMatch(htmlText, /<header class="topbar">/);
      assert.doesNotMatch(htmlText, /toggleTmStripBtn/);
      assert.doesNotMatch(htmlText, /id="liveViewBtn"/);
      assert.match(htmlText, /request_resync/);
    } finally {
      await conn.close();
    }

    // Verify fresh read from disk when appHtmlPath is mutated between reads
    const customConn = await connectInMemoryClient({
      repoRoot: tmpDir,
      appHtmlPath: customHtmlPath,
      sleepFn: async () => {},
    });
    try {
      const first = await customConn.client.readResource({ uri: APP_RESOURCE_URI });
      assert.match(first.contents[0].text, /Custom v1/);
      fs.writeFileSync(customHtmlPath, '<!DOCTYPE html><html><body><div id="ok">Custom v2</div></body></html>', 'utf8');
      const second = await customConn.client.readResource({ uri: APP_RESOURCE_URI });
      assert.match(second.contents[0].text, /Custom v2/);
    } finally {
      await customConn.close();
    }

    // Verify graceful fallback HTML when appHtmlPath does not exist
    const missingConn = await connectInMemoryClient({
      repoRoot: tmpDir,
      appHtmlPath: path.join(tmpDir, 'does-not-exist.html'),
      sleepFn: async () => {},
    });
    try {
      const fallback = await missingConn.client.readResource({ uri: APP_RESOURCE_URI });
      assert.equal(fallback.contents[0].mimeType, APP_MIME_TYPE);
      assert.match(fallback.contents[0].text, /npm run build:ui/);
    } finally {
      await missingConn.close();
    }
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('open_beta_lab with {} succeeds without adb, stays compact (< 30 KB), and omits raw PNG base64', async () => {
  const tmpDir = createTempRepo();
  const failingAdbRunner = async () => {
    const err = new Error('spawn adb ENOENT');
    err.code = 'ENOENT';
    throw err;
  };
  const conn = await connectInMemoryClient({
    repoRoot: tmpDir,
    execRunner: failingAdbRunner,
    sleepFn: async () => {},
  });
  try {
    const res = await conn.client.callTool({ name: 'open_beta_lab', arguments: {} });
    assert.notEqual(res.isError, true);
    const jsonSize = Buffer.byteLength(JSON.stringify(res), 'utf8');
    assert.ok(jsonSize < 30 * 1024, `open_beta_lab payload too large: ${jsonSize}`);
    assert.doesNotMatch(JSON.stringify(res), /data:image\/png;base64,/);

    assert.equal(res.structuredContent.initialTab, 'viewport');
    assert.equal(res.structuredContent.openCommentCount, 0);
    assert.equal(res.structuredContent.snapshotCount, 0);
    assert.equal(typeof res.structuredContent.sidecarAlive, 'boolean');
    assert.equal(res.structuredContent.selectedModelId, 'gemini-4-hydrogen-high');
    assert.equal(res.structuredContent.selectedProjectId, '');
    assert.ok(res.structuredContent.modelCount >= 20);
    assert.deepEqual(res.structuredContent.devices, []);
    assert.equal(res.structuredContent.availableRoutes.length, ALL_ROUTES.length);
    assert.equal(res.structuredContent.availableScenarios.length, SCENARIOS.length);
  } finally {
    await conn.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('full comment, snapshot & annotated PNG lifecycle syncs .design-review/feedback.json and feedback.md', async () => {
  const tmpDir = createTempRepo();
  const { runner } = createMockExecRunner(tmpDir);
  const conn = await connectInMemoryClient({
    repoRoot: tmpDir,
    execRunner: runner,
    sleepFn: async () => {},
  });
  try {
    const snapped = await conn.client.callTool({ name: 'snap_screen', arguments: {} });
    assert.notEqual(snapped.isError, true);
    const snapId = snapped.structuredContent.snapshot.id;
    assert.equal(snapped.structuredContent.snapshot.activeRoute, 'TodayHub');
    assert.ok(snapped.structuredContent.imageDataUrl.startsWith('data:image/png;base64,'));

    const snapInfo = await conn.client.callTool({
      name: 'get_snapshot_info',
      arguments: { snapshotId: snapId },
    });
    assert.equal(snapInfo.structuredContent.snapshots.length, 1);
    assert.equal(snapInfo.structuredContent.snapshots[0].activeRoute, 'TodayHub');
    assert.equal(snapInfo.structuredContent.snapshots[0].nodeCount, 1);

    const saved = await conn.client.callTool({
      name: 'save_comment',
      arguments: {
        snapshotId: snapId,
        routeName: 'TodayHub',
        designId: 'today_start_cta',
        testTag: 'today_start_cta',
        ancestorTags: ['today_hero_card'],
        component: 'Button [today_start_cta]',
        label: 'Button: "START WORKOUT"',
        bounds: { left: 80, top: 620, right: 1000, bottom: 720, width: 920, height: 100 },
        text: 'Increase vertical padding slightly.',
      },
    });
    const uid = saved.structuredContent.comment.uid;
    assert.ok(uid);

    const listed = await conn.client.callTool({ name: 'list_open_comments', arguments: {} });
    const bundle = JSON.parse(listed.content[0].text);
    assert.equal(bundle.schema, 'gitgood-feedback/v1');
    assert.equal(bundle.items.length, 1);
    assert.equal(bundle.items[0].testTag, 'today_start_cta');

    const updated = await conn.client.callTool({
      name: 'update_comment',
      arguments: { uid, text: 'Increase vertical padding to 16dp.' },
    });
    assert.equal(updated.structuredContent.comment.text, 'Increase vertical padding to 16dp.');

    const annotated = await conn.client.callTool({
      name: 'save_annotated_png',
      arguments: { snapshotId: snapId, dataUrl: TINY_PNG_DATA_URL },
    });
    assert.equal(annotated.structuredContent.ok, true);
    assert.ok(fs.existsSync(path.join(tmpDir, '.design-review', 'snapshots', `${snapId}.annotated.png`)));

    const img = await conn.client.callTool({
      name: 'get_snapshot_image',
      arguments: { snapshotId: snapId, variant: 'annotated' },
    });
    assert.equal(img.structuredContent.mimeType, 'image/png');
    assert.ok(img.structuredContent.dataUrl.startsWith('data:image/png;base64,'));

    const resolved = await conn.client.callTool({
      name: 'mark_comment_resolved',
      arguments: { uid, resolutionNote: 'Updated padding to 16dp' },
    });
    assert.equal(resolved.structuredContent.resolved, true);

    const openAfter = await conn.client.callTool({ name: 'list_open_comments', arguments: {} });
    assert.equal(openAfter.structuredContent.items.length, 0);
    const allAfter = await conn.client.callTool({
      name: 'list_open_comments',
      arguments: { includeResolved: true },
    });
    assert.equal(allAfter.structuredContent.items.length, 1);

    // Verify reopening with resolved: false, plus resolvedOnly clear_comments and missing-uid error
    const reopened = await conn.client.callTool({
      name: 'mark_comment_resolved',
      arguments: { uid, resolved: false },
    });
    assert.equal(reopened.structuredContent.resolved, false);

    const second = await conn.client.callTool({
      name: 'save_comment',
      arguments: { snapshotId: snapId, designId: 'today_header', text: 'Header spacing' },
    });
    const secondUid = second.structuredContent.comment.uid;
    await conn.client.callTool({ name: 'mark_comment_resolved', arguments: { uid: secondUid } });
    const clearedResolved = await conn.client.callTool({
      name: 'clear_comments',
      arguments: { resolvedOnly: true },
    });
    assert.equal(clearedResolved.structuredContent.removedCount, 1);

    const missingErr = await conn.client.callTool({
      name: 'mark_comment_resolved',
      arguments: { uid: 'c_does_not_exist' },
    });
    assert.equal(missingErr.isError, true);
    assert.equal(missingErr.structuredContent.code, 'NOT_FOUND');

    // Resolve remaining comment and verify disk feedback.json/feedback.md sync
    await conn.client.callTool({ name: 'mark_comment_resolved', arguments: { uid } });

    const feedbackJsonDisk = JSON.parse(
      fs.readFileSync(path.join(tmpDir, '.design-review', 'feedback.json'), 'utf8'),
    );
    assert.equal(feedbackJsonDisk.items.length, 0);
    const feedbackMdDisk = fs.readFileSync(path.join(tmpDir, '.design-review', 'feedback.md'), 'utf8');
    assert.match(feedbackMdDisk, /No Android design comments yet/);

    const del = await conn.client.callTool({ name: 'delete_comment', arguments: { uid } });
    assert.equal(del.structuredContent.ok, true);

    const cleared = await conn.client.callTool({ name: 'clear_comments', arguments: {} });
    assert.equal(cleared.structuredContent.ok, true);

    // Verify includeNodes: false strips nodes in snap_screen response while keeping disk nodeCount
    const noNodesSnap = await conn.client.callTool({
      name: 'snap_screen',
      arguments: { includeNodes: false },
    });
    assert.equal(noNodesSnap.structuredContent.snapshot.nodes, undefined);
    const noNodesInfo = await conn.client.callTool({
      name: 'get_snapshot_info',
      arguments: { snapshotId: noNodesSnap.structuredContent.snapshot.id },
    });
    assert.equal(noNodesInfo.structuredContent.snapshots[0].nodeCount, 1);
    await conn.client.callTool({
      name: 'delete_snapshot',
      arguments: { snapshotId: noNodesSnap.structuredContent.snapshot.id },
    });

    const delSnap = await conn.client.callTool({ name: 'delete_snapshot', arguments: { snapshotId: snapId } });
    assert.equal(delSnap.structuredContent.ok, true);
    assert.equal(
      fs.existsSync(path.join(tmpDir, '.design-review', 'snapshots', `${snapId}.png`)),
      false,
    );

    // Verify ephemeral right-click snapshot lifecycle via MCP tools: discard vs commit-on-comment
    const eph1 = await conn.client.callTool({ name: 'snap_screen', arguments: { ephemeral: true } });
    assert.equal(eph1.structuredContent.ephemeral, true);
    const eph1Id = eph1.structuredContent.snapshot.id;
    assert.equal(fs.existsSync(path.join(tmpDir, '.design-review', 'snapshots', `${eph1Id}.png`)), false);
    const disc = await conn.client.callTool({ name: 'discard_ephemeral_snapshot', arguments: { snapshotId: eph1Id } });
    assert.equal(disc.structuredContent.discarded, true);

    const eph2 = await conn.client.callTool({ name: 'snap_screen', arguments: { ephemeral: true } });
    const eph2Id = eph2.structuredContent.snapshot.id;
    const committed = await conn.client.callTool({
      name: 'save_comment',
      arguments: { snapshotId: eph2Id, designId: 'today_start_cta', text: 'Persist on comment' },
    });
    assert.equal(committed.structuredContent.committedSnapshot.id, eph2Id);
    assert.equal(fs.existsSync(path.join(tmpDir, '.design-review', 'snapshots', `${eph2Id}.png`)), true);

    const liveFrame = await conn.client.callTool({ name: 'get_live_frame', arguments: {} });
    assert.ok(liveFrame.structuredContent.dataUrl.startsWith('data:image/png;base64,'));

    // Verify stateless snapshot + prepare_feedback_batch writes zero shared session/feedback files
    const statelessSnap = await conn.client.callTool({ name: 'snap_screen', arguments: { stateless: true } });
    assert.equal(statelessSnap.structuredContent.stateless, true);
    const statelessId = statelessSnap.structuredContent.snapshot.id;
    assert.equal(fs.existsSync(path.join(tmpDir, '.design-review', 'snapshots', `${statelessId}.png`)), false);

    const batchDirRepo = createTempRepo();
    fs.mkdirSync(path.join(batchDirRepo, 'docs'), { recursive: true });
    fs.writeFileSync(
      path.join(batchDirRepo, 'docs', 'CODEBASE_MAP.md'),
      '| 1 | Today Hub | `TodayHub` | `:feature:today` | `hub/TodayHubScreen.kt` |\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(batchDirRepo, 'docs', 'UI_CONTRACTS.md'),
      '# Living UI Contracts\n\n### Group A — `:feature:today` (Views 1–4)\n\nToday Hub spec.\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(batchDirRepo, 'docs', 'DECISIONS.md'),
      '# Decisions\n\n### ADR-016: View 5\nGestures.\n',
      'utf8',
    );
    const todayHubDir = path.join(batchDirRepo, 'feature', 'today', 'src', 'main', 'kotlin', 'me', 'fru1t', 'gitgood', 'feature', 'today', 'hub');
    fs.mkdirSync(todayHubDir, { recursive: true });
    fs.writeFileSync(
      path.join(todayHubDir, 'TodayHubScreen.kt'),
      'package me.fru1t.gitgood.feature.today.hub\nval tag = Modifier.testTag("today_start_cta")\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(todayHubDir, 'TodayHubPreviews.kt'),
      'package me.fru1t.gitgood.feature.today.hub\n',
      'utf8',
    );
    const { runner: batchRunner, calls: batchCalls } = createMockExecRunner(batchDirRepo);
    const batchConn = await connectInMemoryClient({
      repoRoot: batchDirRepo,
      execRunner: batchRunner,
      sleepFn: async () => {},
    });
    try {
      const prepared = await batchConn.client.callTool({
        name: 'prepare_feedback_batch',
        arguments: {
          snapshots: [
            {
              id: statelessId,
              activeRoute: 'TodayHub',
              deviceModel: 'SM F966Q',
              screenSize: { width: 1080, height: 2520 },
              density: 2.625,
              stateContext: { pinnedClockDate: '2026-10-14' },
            },
          ],
          comments: [
            {
              uid: 'c_mem_1',
              snapshotId: statelessId,
              routeName: 'TodayHub',
              designId: 'today_start_cta',
              testTag: 'today_start_cta',
              ancestorTags: ['today_hero_card'],
              component: 'Button',
              label: 'START WORKOUT',
              bounds: { left: 80, top: 620, right: 1000, bottom: 720, width: 920, height: 100 },
              text: 'Add breathing room below CTA.',
            },
          ],
          annotatedPngs: { [statelessId]: TINY_PNG_DATA_URL },
        },
      });
      assert.notEqual(prepared.isError, true);
      assert.equal(prepared.structuredContent.commentCount, 1);
      assert.equal(prepared.structuredContent.autoInstallAndSnap, true);
      const batchId = prepared.structuredContent.batchId;
      const batchPrompt = prepared.structuredContent.prompt;
      assert.match(batchPrompt, /^Run the `swarm-harder` skill/);
      assert.match(batchPrompt, new RegExp(`Ack — starting Swarm Harder on batch ${batchId}`));
      assert.match(batchPrompt, /alongside.*read_file.*swarm-harder\/SKILL\.md/);
      assert.match(batchPrompt, /scratch\/plan\.md/);
      assert.doesNotMatch(batchPrompt, /\.swarm-harder-plan/);
      assert.doesNotMatch(batchPrompt, /@(architect|reviewer|impl)\b/);
      assert.match(batchPrompt, /AUTO_PROCEED/);
      assert.match(batchPrompt, /NEEDS_LGTM/);
      assert.match(batchPrompt, /LIGHTWEIGHT/);
      assert.match(batchPrompt, /STANDARD/);
      assert.match(batchPrompt, /No Question Compression/);
      assert.match(batchPrompt, /never cap open questions/i);
      assert.match(batchPrompt, /default `STANDARD` when unsure/);
      assert.match(batchPrompt, /iterate-feedback\/SKILL\.md/);
      assert.match(batchPrompt, /App-Wide Visual Consistency Default/);
      assert.match(batchPrompt, /:app:installDebug/);
      assert.match(batchPrompt, /--continue/);
      assert.match(batchPrompt, /preview-snap\.mjs/);
      assert.match(batchPrompt, /Screenshot: <absolute path>/);
      assert.match(batchPrompt, /\*\*SKIP `adb-snap\.mjs`\*\* unless/);
      assert.doesNotMatch(batchPrompt, /Verify Launch Command:/);
      assert.match(batchPrompt, /Scoped Auto-Commit/);
      assert.match(batchPrompt, /git add --/);
      assert.match(batchPrompt, /411×960dp · 2\.625x · phone\/folded/);
      assert.match(batchPrompt, /Screen Files.*TodayHubScreen\.kt/);
      assert.match(batchPrompt, /Previews.*TodayHubPreviews\.kt/);
      assert.match(batchPrompt, /Relevant Docs.*UI_CONTRACTS\.md/);
      assert.match(batchPrompt, /Likely Source.*TodayHubScreen\.kt:2/);
      assert.match(batchPrompt, /Add breathing room below CTA\./);
      assert.match(batchPrompt, /today_start_cta/);
      assert.match(batchPrompt, /Do NOT read `\.design-review\/feedback\.json`/);
      assert.equal(fs.existsSync(path.join(batchDirRepo, '.design-review', 'session.json')), false);
      assert.equal(fs.existsSync(path.join(batchDirRepo, '.design-review', 'feedback.json')), false);
      const batchPngRel = prepared.structuredContent.annotatedPaths[statelessId];
      assert.ok(batchPngRel && fs.existsSync(path.join(batchDirRepo, batchPngRel)));
      assert.ok(prepared.structuredContent.promptPath && fs.existsSync(path.join(batchDirRepo, prepared.structuredContent.promptPath)));
      assert.ok(prepared.structuredContent.batchJsonPath && fs.existsSync(path.join(batchDirRepo, prepared.structuredContent.batchJsonPath)));
      const appBatchJson = JSON.parse(fs.readFileSync(path.join(batchDirRepo, prepared.structuredContent.batchJsonPath), 'utf8'));
      assert.equal(appBatchJson.skillVersion, null);

      // Verify autoInstallAndSnap: false skips :app:installDebug & adb-snap.mjs
      const preparedNoSnap = await batchConn.client.callTool({
        name: 'prepare_feedback_batch',
        arguments: {
          snapshots: [{ id: statelessId, activeRoute: 'TodayHub', stateContext: { pinnedClockDate: '2026-10-14' } }],
          comments: [{ uid: 'c_mem_2', snapshotId: statelessId, routeName: 'TodayHub', designId: 'today_start_cta', text: 'Check padding' }],
          autoInstallAndSnap: false,
        },
      });
      assert.equal(preparedNoSnap.structuredContent.autoInstallAndSnap, false);
      assert.doesNotMatch(preparedNoSnap.structuredContent.prompt, /:app:installDebug/);
      assert.match(preparedNoSnap.structuredContent.prompt, /:app:assembleDebug/);
      assert.match(preparedNoSnap.structuredContent.prompt, /--continue/);
      assert.match(preparedNoSnap.structuredContent.prompt, /Explicitly \*\*SKIP\*\*.*installDebug.*adb-snap\.mjs/);
      assert.doesNotMatch(preparedNoSnap.structuredContent.prompt, /Verify Launch Command:/);

      const spawned = await batchConn.client.callTool({
        name: 'spawn_swarm_conversation',
        arguments: {
          title: prepared.structuredContent.title,
          prompt: prepared.structuredContent.prompt,
          model: 'gemini-4-neon-high',
        },
      });
      assert.equal(spawned.structuredContent.ok, true);
      assert.ok(
        batchCalls.some(
          (c) =>
            c.args.includes('new-conversation') &&
            c.args.includes('--model=gemini-4-neon-high') &&
            c.args.includes('--') &&
            c.args.includes(prepared.structuredContent.prompt),
        ),
      );

      // Verify loud model errors (missing / unknown)
      const invalidModelRes = await batchConn.client.callTool({
        name: 'spawn_swarm_conversation',
        arguments: { title: 'Bad', prompt: 'Hello', model: 'bad model!' },
      });
      assert.equal(invalidModelRes.isError, true);
      assert.equal(invalidModelRes.structuredContent.code, 'INVALID_MODEL');

      const unknownModelRes = await batchConn.client.callTool({
        name: 'spawn_swarm_conversation',
        arguments: { title: 'Unknown', prompt: 'Hello', model: 'retired-model-99' },
      });
      assert.equal(unknownModelRes.isError, true);
      assert.equal(unknownModelRes.structuredContent.code, 'MODEL_UNAVAILABLE');

      // Verify multi-screenshot / multi-route grouping: route metadata once per route + unique verify names + unattached route separation
      const multi = await batchConn.client.callTool({
        name: 'prepare_feedback_batch',
        arguments: {
          snapshots: [
            { id: 'snap_hub_1', activeRoute: 'TodayHub', deviceModel: 'SM F966Q', stateContext: { pinnedClockDate: '2026-10-14' } },
            { id: 'snap_hub_2', activeRoute: 'TodayHub', deviceModel: 'SM F966Q', stateContext: { pinnedClockDate: '2026-10-14', uiStateHint: 'Scrolled' } },
            { id: 'snap_pick_1', activeRoute: 'TemplatePicker', deviceModel: 'SM F966Q' },
            { id: 'snap_pick_2', activeRoute: 'TemplatePicker', deviceModel: 'SM F966Q' },
          ],
          comments: [
            { uid: 'c_m1', snapshotId: 'snap_hub_1', routeName: 'TodayHub', designId: 'today_start_cta', text: 'Hub comment 1' },
            { uid: 'c_m2', snapshotId: 'snap_hub_2', routeName: 'TodayHub', designId: 'today_hero_card', text: 'Hub comment 2' },
            { uid: 'c_m3', snapshotId: 'snap_pick_1', routeName: 'TemplatePicker', designId: 'picker_rotations_tab', text: 'Picker comment 1' },
            { uid: 'c_m4', snapshotId: 'snap_pick_2', routeName: 'TemplatePicker', designId: 'picker_list', text: 'Picker comment 2' },
            { uid: 'c_u1', routeName: 'ExerciseLibrary', designId: 'ex_search', text: 'Unattached exercise comment' },
            { uid: 'c_u2', routeName: 'WorkoutHistory', designId: 'hist_row', text: 'Unattached history comment' },
          ],
          annotatedPngs: {
            snap_hub_1: TINY_PNG_DATA_URL,
            snap_hub_2: TINY_PNG_DATA_URL,
            snap_pick_1: TINY_PNG_DATA_URL,
            snap_pick_2: TINY_PNG_DATA_URL,
          },
        },
      });
      assert.notEqual(multi.isError, true);
      assert.equal(multi.structuredContent.commentCount, 6);
      const multiId = multi.structuredContent.batchId;
      const multiPrompt = multi.structuredContent.prompt;
      assert.equal((multiPrompt.match(/## Screen: `TodayHub`/g) || []).length, 1);
      assert.equal((multiPrompt.match(/## Screen: `TemplatePicker`/g) || []).length, 1);
      assert.equal((multiPrompt.match(/## Screen: `ExerciseLibrary`/g) || []).length, 1);
      assert.equal((multiPrompt.match(/## Screen: `WorkoutHistory`/g) || []).length, 1);
      assert.doesNotMatch(multiPrompt, /Verify Launch Command:/);

      // State Context preserves distinct dates; package-name fallback never emits gg_route:me.fru1t.gitgood
      const distinctDateAndDialog = await batchConn.client.callTool({
        name: 'prepare_feedback_batch',
        arguments: {
          snapshots: [
            { id: 'snap_d1', activeRoute: 'TodayHub', stateContext: { pinnedClockDate: '2026-10-14' } },
            { id: 'snap_d2', activeRoute: 'TodayHub', stateContext: { pinnedClockDate: '2026-10-15' } },
            { id: 'snap_dlg', activeRoute: 'me.fru1t.gitgood' },
          ],
          comments: [
            { uid: 'c_d1', snapshotId: 'snap_d1', routeName: 'TodayHub', designId: 'today_start_cta', text: 'Day 14 CTA' },
            { uid: 'c_d2', snapshotId: 'snap_d2', routeName: 'TodayHub', designId: 'today_start_cta', text: 'Day 15 CTA' },
            { uid: 'c_dlg', snapshotId: 'snap_dlg', routeName: 'me.fru1t.gitgood', designId: 'dlg_btn', text: 'Dialog button overlap' },
          ],
        },
      });
      assert.notEqual(distinctDateAndDialog.isError, true);
      const ddPrompt = distinctDateAndDialog.structuredContent.prompt;
      assert.match(ddPrompt, /Day T: `2026-10-14`/);
      assert.match(ddPrompt, /Day T: `2026-10-15`/);
      assert.doesNotMatch(ddPrompt, /Verify Launch Command:/);
      assert.doesNotMatch(ddPrompt, /gg_route:me\.fru1t\.gitgood/);
      assert.match(ddPrompt, /Unknown \(Dialog\/Overlay window — resolve via TestTag \/ Visible Text\)/);
      for (const n of [1, 2, 3, 4, 5, 6]) {
        assert.match(multiPrompt, new RegExp(`### ${n}\\.`));
      }
      for (const snapKey of ['snap_hub_1', 'snap_hub_2', 'snap_pick_1', 'snap_pick_2']) {
        assert.ok(multiPrompt.includes(`.design-review/batches/${multiId}/${snapKey}.annotated.png`));
      }
    } finally {
      await batchConn.close();
      fs.rmSync(batchDirRepo, { recursive: true, force: true });
    }
  } finally {
    await conn.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('FitNotes backups, PII-safe SQLite dates, scenario confirmWipe guard, Time-Machine, and error handling work cleanly', async () => {
  const tmpDir = createTempRepo();
  const dbPath = path.join(tmpDir, 'training_data', 'synthetic_test.fitnotes');
  seedSyntheticFitnotesDb(dbPath);
  const { runner, calls } = createMockExecRunner(tmpDir);
  const conn = await connectInMemoryClient({
    repoRoot: tmpDir,
    execRunner: runner,
    sleepFn: async () => {},
  });
  try {
    const backups = await conn.client.callTool({ name: 'list_fitnotes_backups', arguments: {} });
    assert.equal(backups.structuredContent.backups.length, 1);
    assert.equal(backups.structuredContent.backups[0].fileName, 'synthetic_test.fitnotes');

    const dates = await conn.client.callTool({
      name: 'list_fitnotes_dates',
      arguments: { backupName: 'synthetic_test.fitnotes' },
    });
    assert.equal(dates.structuredContent.totalDays, 2);
    assert.deepEqual(dates.structuredContent.dates, [
      { date: '2026-04-10', setCount: 2, exerciseCount: 2 },
      { date: '2026-04-08', setCount: 1, exerciseCount: 1 },
    ]);
    const serialized = JSON.stringify(dates);
    assert.doesNotMatch(serialized, /TOP_SECRET_EXERCISE_BARBELL|PRIVATE_DUMBBELL_ROW|PII_SECRET_NOTE/);

    // Traversal rejected cleanly with isError: true
    const badPath = await conn.client.callTool({
      name: 'list_fitnotes_dates',
      arguments: { backupName: '../secret.fitnotes' },
    });
    assert.equal(badPath.isError, true);
    assert.equal(badPath.structuredContent.code, 'INVALID_PATH');

    // Scenario confirmWipe guard
    const unconfirmed = await conn.client.callTool({
      name: 'jump_route_or_scenario',
      arguments: { scenario: 'mid_workout_pr' },
    });
    assert.equal(unconfirmed.isError, true);
    assert.equal(unconfirmed.structuredContent.code, 'SCENARIO_WIPE_CONFIRMATION_REQUIRED');

    const confirmed = await conn.client.callTool({
      name: 'jump_route_or_scenario',
      arguments: { scenario: 'mid_workout_pr', route: 'ActiveWorkout', confirmWipe: true, autoSnap: false },
    });
    assert.equal(confirmed.structuredContent.ok, true);
    assert.ok(calls.some((c) => c.args.includes('debug_scenario') && c.args.includes('mid_workout_pr')));

    // load_fitnotes_day + clear_device_sim_data
    const loaded = await conn.client.callTool({
      name: 'load_fitnotes_day',
      arguments: { backupName: 'synthetic_test.fitnotes', date: '2026-04-10', route: 'TodayHub', autoSnap: true },
    });
    assert.equal(loaded.structuredContent.ok, true);
    assert.deepEqual(loaded.structuredContent.exportSummary, {
      commitCount: 1,
      daySetCount: 2,
      dayExerciseCount: 1,
    });
    assert.doesNotMatch(JSON.stringify(loaded), /HIDDEN_EX/);

    // Comment saved on Time-Machine snapshot propagates pinnedClockDate to feedback.json
    await conn.client.callTool({
      name: 'save_comment',
      arguments: {
        snapshotId: loaded.structuredContent.snapshot.id,
        designId: 'today_start_cta',
        text: 'Check Time-Machine date badge.',
      },
    });
    const tmFeedback = await conn.client.callTool({ name: 'list_open_comments', arguments: {} });
    assert.equal(tmFeedback.structuredContent.items[0].stateSnapshot.pinnedClockDate, '2026-04-10');

    const sessionState = await conn.client.callTool({ name: 'get_session_state', arguments: {} });
    assert.equal(sessionState.structuredContent.lastTimeMachine.pinnedClockDate, '2026-04-10');

    const clearedSim = await conn.client.callTool({
      name: 'clear_device_sim_data',
      arguments: { resetApp: true, clearLocalExport: true },
    });
    assert.equal(clearedSim.structuredContent.ok, true);
    assert.equal(fs.existsSync(path.join(tmpDir, 'build', 'sim-reports', 'day-t')), false);

    // set_app_clock + apply_fitnotes_workout (PII-free, non-destructive)
    const pinnedClock = await conn.client.callTool({
      name: 'set_app_clock',
      arguments: { clockDate: '2026-04-12', autoSnap: false },
    });
    assert.equal(pinnedClock.structuredContent.ok, true);
    assert.equal(pinnedClock.structuredContent.clockDate, '2026-04-12');
    assert.ok(calls.some((c) => c.args.includes('debug_clock_date') && c.args.includes('2026-04-12')));

    const staged = await conn.client.callTool({
      name: 'apply_fitnotes_workout',
      arguments: { backupName: 'synthetic_test.fitnotes', date: '2026-04-10', mode: 'stage', autoSnap: false },
    });
    assert.equal(staged.structuredContent.ok, true);
    assert.equal(staged.structuredContent.mode, 'stage');
    assert.equal(staged.structuredContent.appliedClockDate, '2026-04-12');
    assert.equal(staged.structuredContent.setCount, 2);
    assert.equal(staged.structuredContent.exerciseCount, 1);
    assert.doesNotMatch(JSON.stringify(staged), /HIDDEN_EX/);

    const clearedClock = await conn.client.callTool({
      name: 'set_app_clock',
      arguments: { clear: true, autoSnap: false },
    });
    assert.equal(clearedClock.structuredContent.cleared, true);
    assert.ok(calls.some((c) => c.args.includes('debug_clock_clear') && c.args.includes('true')));

    // set_debug_overlay round-trip + get_session_state persistence
    const overlayOff = await conn.client.callTool({
      name: 'set_debug_overlay',
      arguments: { enabled: false },
    });
    assert.equal(overlayOff.structuredContent.ok, true);
    assert.equal(overlayOff.structuredContent.enabled, false);
    assert.ok(calls.some((c) => c.args.includes('debug_overlay_visible') && c.args.includes('false')));

    const sessionAfterOverlay = await conn.client.callTool({ name: 'get_session_state', arguments: {} });
    assert.equal(sessionAfterOverlay.structuredContent.debugOverlayEnabled, false);

    const overlayOn = await conn.client.callTool({
      name: 'set_debug_overlay',
      arguments: { enabled: true },
    });
    assert.equal(overlayOn.structuredContent.enabled, true);

    // Interactive controls & deploy
    assert.equal((await conn.client.callTool({ name: 'send_tap', arguments: { x: 120, y: 240 } })).structuredContent.ok, true);
    assert.equal((await conn.client.callTool({ name: 'send_swipe', arguments: { x1: 100, y1: 500, x2: 100, y2: 100 } })).structuredContent.ok, true);
    assert.equal((await conn.client.callTool({ name: 'send_text', arguments: { text: 'Bench Press' } })).structuredContent.ok, true);
    assert.equal((await conn.client.callTool({ name: 'send_key', arguments: { keycode: 'KEYCODE_BACK' } })).structuredContent.ok, true);
    assert.equal((await conn.client.callTool({ name: 'deploy_debug', arguments: { autoSnap: false } })).structuredContent.ok, true);
  } finally {
    await conn.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('stdio subprocess round-trip completes initialize, tools/list, resources/read, and open_beta_lab', async () => {
  const tmpDir = createTempRepo();
  const customHtml = path.join(tmpDir, 'app.html');
  fs.writeFileSync(customHtml, '<!DOCTYPE html><html><body>Stdio OK</body></html>', 'utf8');

  const transport = new StdioClientTransport({
    command: process.execPath,
    args: [path.join(__dirname, 'mcp-server.mjs')],
    env: {
      PATH: '',
      LOCALAPPDATA: '',
      ANDROID_HOME: '',
      ANDROID_SDK_ROOT: '',
      USERPROFILE: tmpDir,
      GITGOOD_REPO_ROOT: tmpDir,
      GITGOOD_LAB_APP_HTML: customHtml,
    },
    stderr: 'pipe',
  });
  const client = new Client({ name: 'stdio-test-client', version: '1.0.0' });

  try {
    await client.connect(transport);
    assert.equal(client.getServerVersion().name, 'gitgood-lab');

    const tools = await client.listTools();
    assert.equal(tools.tools.length, 47);
    assert.ok(tools.tools.find((t) => t.name === 'open_beta_lab'));

    const res = await client.readResource({ uri: APP_RESOURCE_URI });
    assert.equal(res.contents[0].mimeType, APP_MIME_TYPE);
    assert.match(res.contents[0].text, /Stdio OK/);
    assert.ok(Array.isArray(res.contents[0]._meta?.ui?.csp?.connectDomains));
    assert.match(res.contents[0]._meta.ui.csp.connectDomains[0], /^ws:\/\/127\.0\.0\.1:\d+$/);

    const mirrorInfo = await client.callTool({ name: 'get_live_mirror_info', arguments: {} });
    assert.equal(mirrorInfo.structuredContent.available, true);
    assert.match(mirrorInfo.structuredContent.wsUrl, /^ws:\/\/127\.0\.0\.1:\d+\/mirror$/);

    const lab = await client.callTool({ name: 'open_beta_lab', arguments: {} });
    assert.notEqual(lab.isError, true);
    assert.equal(lab.structuredContent.openCommentCount, 0);
  } finally {
    await client.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('workspace plugin bundle in .agents/plugins/gitgood-lab uses portable ${PLUGIN_ROOT} and launches over stdio', async () => {
  const repoRoot = path.resolve(__dirname, '../..');
  const pluginDir = path.join(repoRoot, '.agents', 'plugins', 'gitgood-lab');
  const pluginJson = JSON.parse(fs.readFileSync(path.join(pluginDir, 'plugin.json'), 'utf8'));
  assert.equal(pluginJson.name, 'gitgood-lab');
  assert.equal(fs.existsSync(path.join(pluginDir, 'skills', 'gitgood-beta-loop', 'SKILL.md')), true);
  assert.equal(fs.existsSync(path.join(pluginDir, 'skills', 'refresh-models', 'SKILL.md')), true);
  assert.equal(fs.existsSync(path.join(pluginDir, 'assets', 'logo.svg')), true);

  const sidecarJson = JSON.parse(fs.readFileSync(path.join(pluginDir, 'sidecars', 'dispatcher', 'sidecar.json'), 'utf8'));
  assert.equal(sidecarJson.command, 'node');
  assert.deepEqual(sidecarJson.args, ['${PLUGIN_ROOT}/sidecars/dispatcher/run.mjs', '--data-dir=${PLUGIN_DATA}']);
  assert.equal(sidecarJson.restart_policy, 'always');
  assert.equal(fs.existsSync(path.join(pluginDir, 'sidecars', 'dispatcher', 'run.mjs')), true);

  const mcpConfig = JSON.parse(fs.readFileSync(path.join(pluginDir, 'mcp_config.json'), 'utf8'));
  const srv = mcpConfig.mcpServers['gitgood-lab'];
  assert.equal(srv.command, 'node');
  assert.deepEqual(srv.args, ['${PLUGIN_ROOT}/launch.mjs', '--data-dir=${PLUGIN_DATA}']);
  assert.equal(srv.env, undefined);

  const tmpPluginData = createTempRepo();
  const transport = new StdioClientTransport({
    command: process.execPath,
    args: [path.join(pluginDir, 'launch.mjs'), `--data-dir=${tmpPluginData}`],
    env: {
      PATH: '',
      LOCALAPPDATA: '',
      ANDROID_HOME: '',
      ANDROID_SDK_ROOT: '',
      GITGOOD_REPO_ROOT: repoRoot,
      GITGOOD_DISABLE_REPO_POINTER: '1',
    },
    stderr: 'pipe',
  });
  const client = new Client({ name: 'launcher-test-client', version: '1.0.0' });
  try {
    await client.connect(transport);
    assert.equal(client.getServerVersion().name, 'gitgood-lab');
    const tools = await client.listTools();
    assert.equal(tools.tools.length, 47);
    const lab = await client.callTool({ name: 'open_beta_lab', arguments: {} });
    assert.equal(lab.structuredContent.draftStorageKind, 'plugin-data');
  } finally {
    await client.close();
    fs.rmSync(tmpPluginData, { recursive: true, force: true });
  }
});

test('guard-git-stage blocks protected paths including git -C flags and allows normal commands', () => {
  const wrap = (cmd) => JSON.stringify({ toolCall: { name: 'run_command', args: { CommandLine: cmd } } });

  assert.equal(evaluateHookPayload(wrap('git add training_data/backup.fitnotes')).decision, 'deny');
  assert.equal(evaluateHookPayload(wrap('git -C . add secrets.properties')).decision, 'deny');
  assert.equal(evaluateHookPayload(wrap('git add -f build/sim-reports/out.html')).decision, 'deny');
  assert.equal(evaluateHookPayload(wrap('git add .design-review/feedback.md')).decision, 'deny');
  assert.equal(evaluateHookPayload(wrap('git add local.properties')).decision, 'deny');
  assert.equal(evaluateHookPayload(wrap('git stage foo.fitnotes')).decision, 'deny');

  assert.equal(evaluateHookPayload(wrap('git add AGENTS.md')).decision, 'allow');
  assert.equal(evaluateHookPayload(wrap('git status --short')).decision, 'allow');
  assert.equal(evaluateHookPayload(wrap('Get-ChildItem training_data')).decision, 'allow');
});

test('durable draft store survives server restart in pluginDataDir without touching shared feedback.json, and agentapi stdout JSON errors are extracted cleanly', async () => {
  const tmpRepo = createTempRepo();
  const tmpPluginData = createTempRepo();
  const failingRunner = async () => {
    const err = new Error('Command failed: language_server.exe agentapi new-conversation HUGE_PROMPT_REDACTED');
    err.code = 1;
    err.stdout = JSON.stringify({ error: 'ANTIGRAVITY_LS_ADDRESS is not set' });
    err.stderr = '';
    throw err;
  };

  try {
    // Session 1: persist draft comment + snapshot + PNG + nodes
    const conn1 = await connectInMemoryClient({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPluginData,
      execRunner: failingRunner,
      sleepFn: async () => {},
    });
    try {
      const saved = await conn1.client.callTool({
        name: 'save_draft_comment',
        arguments: {
          comment: {
            uid: 'c_persist_1',
            snapshotId: 'snap_persist_1',
            routeName: 'TodayHub',
            designId: 'today_muscle_BACK',
            testTag: 'today_muscle_BACK',
            label: 'Back',
            text: 'Restore freshness bar from mock.',
          },
          snapshot: {
            id: 'snap_persist_1',
            activeRoute: 'TodayHub',
            deviceModel: 'SM F966Q',
            screenSize: { width: 1080, height: 2520 },
            nodes: [{ id: 'n1', testTag: 'today_muscle_BACK', bounds: { left: 10, top: 20, right: 110, bottom: 120, width: 100, height: 100 } }],
          },
          imageDataUrl: TINY_PNG_DATA_URL,
        },
      });
      assert.equal(saved.structuredContent.ok, true);
      assert.equal(saved.structuredContent.storageKind, 'plugin-data');
      assert.equal(fs.existsSync(path.join(tmpRepo, '.design-review', 'feedback.json')), false);

      const updated = await conn1.client.callTool({
        name: 'update_draft_comment',
        arguments: { uid: 'c_persist_1', text: 'Updated freshness bar note.' },
      });
      assert.equal(updated.structuredContent.comment.text, 'Updated freshness bar note.');

      // Verify stdout JSON error extraction (never leaks huge Command failed dump)
      const spawnErr = await conn1.client.callTool({
        name: 'spawn_swarm_conversation',
        arguments: { title: 'Test', prompt: 'Hello', model: 'gemini-4-neon-high' },
      });
      assert.equal(spawnErr.isError, true);
      assert.equal(spawnErr.structuredContent.code, 'SIDECAR_OFFLINE');
      assert.match(spawnErr.structuredContent.error, /ANTIGRAVITY_LS_ADDRESS is not set/);
      assert.doesNotMatch(spawnErr.structuredContent.error, /HUGE_PROMPT_REDACTED/);
    } finally {
      await conn1.close();
    }

    // Session 2 (fresh server instance): comments, snapshot metadata, PNG, and nodes all survive!
    const conn2 = await connectInMemoryClient({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPluginData,
      execRunner: failingRunner,
      sleepFn: async () => {},
    });
    try {
      const state = await conn2.client.callTool({ name: 'get_session_state', arguments: {} });
      assert.equal(state.structuredContent.draftStorage.kind, 'plugin-data');
      assert.equal(state.structuredContent.draftComments.length, 1);
      assert.equal(state.structuredContent.draftComments[0].text, 'Updated freshness bar note.');
      assert.equal(state.structuredContent.draftSnapshots.length, 1);
      assert.equal(state.structuredContent.draftSnapshots[0].id, 'snap_persist_1');

      const assets = await conn2.client.callTool({
        name: 'get_draft_snapshot_assets',
        arguments: { snapshotId: 'snap_persist_1', includeNodes: true },
      });
      assert.equal(assets.structuredContent.hasImage, true);
      assert.ok(assets.structuredContent.dataUrl.startsWith('data:image/png;base64,'));
      assert.equal(assets.structuredContent.nodes.length, 1);

      const del = await conn2.client.callTool({
        name: 'delete_draft_comment',
        arguments: { uid: 'c_persist_1' },
      });
      assert.equal(del.structuredContent.removedSnapshotId, 'snap_persist_1');
      assert.equal(del.structuredContent.commentCount, 0);
      assert.equal(del.structuredContent.snapshotCount, 0);
    } finally {
      await conn2.close();
    }
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPluginData, { recursive: true, force: true });
  }
});

test('plugin draft comments (snapshotId: null) coexist with app draft comments across restarts and selective removal', async () => {
  const tmpRepo = createTempRepo();
  const tmpPluginData = createTempRepo();

  try {
    const conn1 = await connectInMemoryClient({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPluginData,
      execRunner: async () => ({ stdout: '', stderr: '' }),
      sleepFn: async () => {},
    });
    try {
      const savedPlugin = await conn1.client.callTool({
        name: 'save_draft_comment',
        arguments: {
          comment: {
            uid: 'c_plugin_1',
            targetScope: 'plugin',
            snapshotId: null,
            routeName: 'Plugin · Topbar',
            designId: 'plugin:#deployBtn',
            testTag: '#deployBtn',
            ancestorTags: ['.toolbar-actions', '.topbar'],
            component: 'button',
            label: 'Rebuild & Install',
            textSnippet: 'Rebuild & Install',
            bounds: { left: 820, top: 10, right: 960, bottom: 38, width: 140, height: 28 },
            pluginMeta: {
              selector: '#deployBtn',
              domId: 'deployBtn',
              domTag: 'button',
              classes: ['btn', 'btn-xp'],
              panel: 'Plugin · Topbar',
              htmlSnippet: '<button id="deployBtn" class="btn btn-xp">Rebuild & Install</button>',
              computedStyles: { display: 'inline-flex', padding: '4px 10px' },
              viewport: { width: 1280, height: 800, layoutMode: 'wide', compactTab: 'phone', viewMode: 'live', tmStripOpen: true },
            },
            text: 'Add slightly more left margin before Rebuild & Install.',
          },
          snapshot: null,
          imageDataUrl: null,
        },
      });
      assert.equal(savedPlugin.structuredContent.ok, true);
      assert.equal(savedPlugin.structuredContent.comment.targetScope, 'plugin');
      assert.equal(savedPlugin.structuredContent.comment.snapshotId, null);
      assert.equal(savedPlugin.structuredContent.comment.pluginMeta.domId, 'deployBtn');

      const savedApp = await conn1.client.callTool({
        name: 'save_draft_comment',
        arguments: {
          comment: {
            uid: 'c_app_1',
            targetScope: 'app',
            snapshotId: 'snap_app_1',
            routeName: 'TodayHub',
            designId: 'today_start_cta',
            testTag: 'today_start_cta',
            label: 'Start Workout',
            text: 'Increase CTA vertical padding.',
          },
          snapshot: {
            id: 'snap_app_1',
            activeRoute: 'TodayHub',
            deviceModel: 'SM F966Q',
            screenSize: { width: 1080, height: 2520 },
          },
          imageDataUrl: TINY_PNG_DATA_URL,
        },
      });
      assert.equal(savedApp.structuredContent.ok, true);
      assert.equal(savedApp.structuredContent.commentCount, 2);
      assert.equal(savedApp.structuredContent.snapshotCount, 1);
    } finally {
      await conn1.close();
    }

    const conn2 = await connectInMemoryClient({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPluginData,
      execRunner: async () => ({ stdout: '', stderr: '' }),
      sleepFn: async () => {},
    });
    try {
      const state = await conn2.client.callTool({ name: 'get_session_state', arguments: {} });
      assert.equal(state.structuredContent.draftComments.length, 2);
      const pluginItem = state.structuredContent.draftComments.find((c) => c.uid === 'c_plugin_1');
      const appItem = state.structuredContent.draftComments.find((c) => c.uid === 'c_app_1');
      assert.equal(pluginItem.targetScope, 'plugin');
      assert.equal(pluginItem.snapshotId, null);
      assert.equal(pluginItem.pluginMeta.panel, 'Plugin · Topbar');
      assert.equal(appItem.targetScope, 'app');
      assert.equal(appItem.snapshotId, 'snap_app_1');

      // Remove plugin comment -> app comment & snapshot remain untouched
      const rmPlugin = await conn2.client.callTool({
        name: 'remove_draft_comments',
        arguments: { uids: ['c_plugin_1'] },
      });
      assert.equal(rmPlugin.structuredContent.removedComments, 1);
      assert.equal(rmPlugin.structuredContent.commentCount, 1);
      assert.equal(rmPlugin.structuredContent.snapshotCount, 1);

      // Re-add a plugin comment, then remove app comment -> plugin comment stays, app snapshot pruned
      await conn2.client.callTool({
        name: 'save_draft_comment',
        arguments: {
          comment: {
            uid: 'c_plugin_2',
            targetScope: 'plugin',
            snapshotId: null,
            routeName: 'Plugin · Topbar',
            designId: 'plugin:#restartPluginBtn',
            text: 'Pulse dot when backend changes.',
          },
        },
      });
      const rmApp = await conn2.client.callTool({
        name: 'remove_draft_comments',
        arguments: { uids: ['c_app_1'] },
      });
      assert.equal(rmApp.structuredContent.removedComments, 1);
      assert.deepEqual(rmApp.structuredContent.removedSnapshotIds, ['snap_app_1']);
      assert.equal(rmApp.structuredContent.commentCount, 1);
      assert.equal(rmApp.structuredContent.snapshotCount, 0);

      const stateAfter = await conn2.client.callTool({ name: 'get_session_state', arguments: {} });
      assert.equal(stateAfter.structuredContent.draftComments[0].uid, 'c_plugin_2');
      assert.equal(stateAfter.structuredContent.draftComments[0].targetScope, 'plugin');
    } finally {
      await conn2.close();
    }
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPluginData, { recursive: true, force: true });
  }
});

test('prepare_feedback_batch with scope: plugin resolves ui/* source lines and excludes Gradle/ADB/restart-mcp', async () => {
  const tmpRepo = createTempRepo();
  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.writeFileSync(
    path.join(uiDir, 'template.html'),
    '<div>\n  <button id="deployBtn" class="btn btn-xp">Rebuild & Install</button>\n</div>\n',
    'utf8',
  );
  fs.writeFileSync(
    path.join(uiDir, 'styles.css'),
    '.topbar { display: flex; }\n#deployBtn { margin-left: 4px; }\n',
    'utf8',
  );
  fs.writeFileSync(
    path.join(uiDir, 'main.js'),
    'el.deployBtn.addEventListener("click", () => {});\n',
    'utf8',
  );

  const conn = await connectInMemoryClient({
    repoRoot: tmpRepo,
    execRunner: async () => ({ stdout: '', stderr: '' }),
    sleepFn: async () => {},
  });
  try {
    const res = await conn.client.callTool({
      name: 'prepare_feedback_batch',
      arguments: {
        scope: 'plugin',
        comments: [
          {
            uid: 'c_plg_batch_1',
            targetScope: 'plugin',
            snapshotId: null,
            routeName: 'Plugin · Topbar',
            designId: 'plugin:#deployBtn',
            testTag: '#deployBtn',
            ancestorTags: ['.toolbar-actions', '.topbar'],
            component: 'button',
            label: 'Rebuild & Install',
            textSnippet: 'Rebuild & Install',
            bounds: { left: 820, top: 10, right: 960, bottom: 38, width: 140, height: 28 },
            pluginMeta: {
              selector: '#deployBtn',
              domId: 'deployBtn',
              domTag: 'button',
              classes: ['btn', 'btn-xp'],
              panel: 'Plugin · Topbar',
              htmlSnippet: '<button id="deployBtn" class="btn btn-xp">Rebuild & Install</button>',
              computedStyles: { display: 'inline-flex', padding: '4px 10px' },
              viewport: { width: 1280, height: 800, layoutMode: 'wide', compactTab: 'phone', viewMode: 'live', tmStripOpen: true },
            },
            text: 'Give the Rebuild & Install button a crisp hover border.',
          },
        ],
      },
    });
    assert.notEqual(res.isError, true);
    assert.equal(res.structuredContent.scope, 'plugin');
    assert.equal(res.structuredContent.autoInstallAndSnap, false);
    assert.match(res.structuredContent.title, /^Git Good Lab Plugin Fix \(1 comment/);

    const prompt = res.structuredContent.prompt;
    assert.match(prompt, /# Git Good Lab Plugin Fix/);
    assert.match(prompt, /\*\*DOM Selector:\*\* `#deployBtn`/);
    assert.match(prompt, /tools\/design-reviewer\/ui\/template\.html:2/);
    assert.match(prompt, /tools\/design-reviewer\/ui\/styles\.css:2/);
    assert.match(prompt, /tools\/design-reviewer\/ui\/main\.js:1/);
    assert.match(prompt, /npm --prefix tools\/design-reviewer run build:ui/);
    assert.match(prompt, /npm --prefix tools\/design-reviewer test/);
    assert.match(prompt, /Do \*\*NOT\*\* run Gradle, `:app:installDebug`, or `adb-snap\.mjs`/);
    assert.match(prompt, /Do \*\*NOT\*\* auto-run `node tools\/scripts\/restart-mcp\.mjs`/);
    assert.match(prompt, /No Question Compression/);
    assert.match(prompt, /default `STANDARD` when unsure/);
    assert.match(prompt, /tools\/design-reviewer\/dist\//);

    const batchJson = JSON.parse(
      fs.readFileSync(path.join(tmpRepo, res.structuredContent.batchJsonPath), 'utf8'),
    );
    assert.equal(batchJson.scope, 'plugin');
    assert.equal(batchJson.skillVersion, null);
  } finally {
    await conn.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});

test('resolveLiveSkillVersion and createFeedbackBatchService stamp clean and dirty skillVersion into app and plugin batch.json', async () => {
  const { createFeedbackBatchService, resolveLiveSkillVersion } = await import('./lib/feedback-batch.mjs');
  const tmpRepo = createTempRepo();
  try {
    assert.equal(resolveLiveSkillVersion(tmpRepo), null);
    assert.equal(
      resolveLiveSkillVersion(tmpRepo, { execGit: (args) => (args[0] === 'log' ? 'AbC1234\n' : '') }),
      'abc1234',
    );
    assert.equal(
      resolveLiveSkillVersion(tmpRepo, { execGit: (args) => (args[0] === 'log' ? 'AbC1234\n' : ' M AGENTS.md\n') }),
      'abc1234-dirty',
    );

    const cleanSvc = createFeedbackBatchService({
      repoRoot: tmpRepo,
      execGit: (args) => (args[0] === 'log' ? '1a2b3c4\n' : ''),
    });
    const appRes = cleanSvc.prepareFeedbackBatch({
      comments: [{ uid: 'c1', routeName: 'TodayHub', designId: 'today_start_cta', text: 'Check spacing' }],
    });
    assert.equal(appRes.skillVersion, '1a2b3c4');
    const appBatch = JSON.parse(fs.readFileSync(path.join(tmpRepo, appRes.batchJsonPath), 'utf8'));
    assert.equal(appBatch.skillVersion, '1a2b3c4');

    const dirtySvc = createFeedbackBatchService({
      repoRoot: tmpRepo,
      execGit: (args) => (args[0] === 'log' ? '5e6f7a8\n' : ' M .agents/skills/swarm-harder/SKILL.md\n'),
    });
    const pluginRes = dirtySvc.prepareFeedbackBatch({
      scope: 'plugin',
      comments: [{ uid: 'c2', designId: 'plugin:#btn', text: 'Check hover', pluginMeta: { selector: '#btn', panel: 'Topbar' } }],
    });
    assert.equal(pluginRes.skillVersion, '5e6f7a8-dirty');
    const pluginBatch = JSON.parse(fs.readFileSync(path.join(tmpRepo, pluginRes.batchJsonPath), 'utf8'));
    assert.equal(pluginBatch.skillVersion, '5e6f7a8-dirty');
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});

test('get_plugin_status detects UI/backend changes + dist staleness and restart_plugin returns SIDECAR_OFFLINE when sidecar is down', async () => {
  const { computeUiSnapshot } = await import('./lib/plugin-status.mjs');
  const tmpRepo = createTempRepo();
  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  const distDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.mkdirSync(distDir, { recursive: true });

  const templatePath = path.join(uiDir, 'template.html');
  const backendPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'mcp-server.mjs');
  const sidecarPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'sidecar-dispatcher.mjs');
  const distHtmlPath = path.join(distDir, 'app.html');

  fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v1</div>', 'utf8');
  fs.writeFileSync(backendPath, '// backend v1\n', 'utf8');
  fs.writeFileSync(sidecarPath, '// sidecar v1\n', 'utf8');

  const initialUiSnap = computeUiSnapshot(tmpRepo);
  fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${initialUiSnap.hash}">built v1</div>`, 'utf8');

  const conn = await connectInMemoryClient({
    repoRoot: tmpRepo,
    appHtmlPath: distHtmlPath,
    execRunner: async () => ({ stdout: '', stderr: '' }),
    sleepFn: async () => {},
  });
  try {
    const initial = await conn.client.callTool({
      name: 'get_plugin_status',
      arguments: { loadedUiFingerprint: initialUiSnap.hash },
    });
    assert.notEqual(initial.isError, true);
    assert.match(initial.structuredContent.serverBootId, /^[a-f0-9]{8}$/);
    assert.equal(initial.structuredContent.pending, false);
    assert.equal(initial.structuredContent.uiChanged, false);
    assert.equal(initial.structuredContent.uiBuildStale, false);
    assert.equal(initial.structuredContent.backendChanged, false);
    assert.equal(initial.structuredContent.sidecarChanged, false);

    // Mutate UI file -> uiChanged & uiBuildStale flip true
    fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v2</div>', 'utf8');
    const afterUiEdit = await conn.client.callTool({
      name: 'get_plugin_status',
      arguments: { loadedUiFingerprint: initialUiSnap.hash },
    });
    assert.equal(afterUiEdit.structuredContent.pending, true);
    assert.equal(afterUiEdit.structuredContent.uiChanged, true);
    assert.equal(afterUiEdit.structuredContent.uiBuildStale, true);
    assert.equal(afterUiEdit.structuredContent.backendChanged, false);
    assert.ok(afterUiEdit.structuredContent.changedFiles.ui.includes('tools/design-reviewer/ui/template.html'));

    // If dist/app.html is rebuilt but loaded iframe still holds old hash, needsViewReload becomes true
    const rebuiltUiSnap = computeUiSnapshot(tmpRepo);
    fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${rebuiltUiSnap.hash}">built v2</div>`, 'utf8');
    const afterRebuild = await conn.client.callTool({
      name: 'get_plugin_status',
      arguments: { loadedUiFingerprint: initialUiSnap.hash },
    });
    assert.equal(afterRebuild.structuredContent.uiBuildStale, false);
    assert.equal(afterRebuild.structuredContent.uiChanged, true);
    assert.equal(afterRebuild.structuredContent.needsViewReload, true);

    // Mutate backend file -> backendChanged flips true
    fs.writeFileSync(backendPath, '// backend v2\n', 'utf8');
    const afterBackendEdit = await conn.client.callTool({
      name: 'get_plugin_status',
      arguments: { loadedUiFingerprint: rebuiltUiSnap.hash },
    });
    assert.equal(afterBackendEdit.structuredContent.pending, true);
    assert.equal(afterBackendEdit.structuredContent.backendChanged, true);
    assert.ok(afterBackendEdit.structuredContent.changedFiles.backend.includes('tools/design-reviewer/mcp-server.mjs'));

    // restart_plugin fails cleanly with SIDECAR_OFFLINE when sidecar is not alive
    const offlineRestart = await conn.client.callTool({
      name: 'restart_plugin',
      arguments: {},
    });
    assert.equal(offlineRestart.isError, true);
    assert.equal(offlineRestart.structuredContent.code, 'SIDECAR_OFFLINE');
  } finally {
    await conn.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});

test('import_fitnotes_workouts, wipe_device_db, and snapshot-less FitNotes App Notes work end-to-end via MCP', async () => {
  const tmpRepo = createTempRepo();
  const tmpPluginData = createTempRepo();
  const dbPath = path.join(tmpRepo, 'training_data', 'batch_mcp.fitnotes');
  seedSyntheticFitnotesDb(dbPath);

  let receiptMode = 'ok';
  let lastReqId = '';
  const mockRunner = async (cmd, args = []) => {
    const joined = args.join(' ');
    if (cmd.endsWith('adb') || cmd === 'adb') {
      if (args[0] === 'devices') {
        return {
          stdout: 'List of devices attached\nR5CX123456\tdevice product:q6q model:SM_F966Q device:q6q\n',
          stderr: '',
        };
      }
      if (joined.includes('am') && joined.includes('start')) {
        const reqIdx = args.indexOf('debug_status_request_id');
        lastReqId = reqIdx !== -1 ? args[reqIdx + 1] : '';
        return { stdout: 'Status: ok', stderr: '' };
      }
      if (joined.includes('cat') && joined.includes('gg_last_action_status.json')) {
        if (receiptMode === 'wipe') {
          return {
            stdout: JSON.stringify({
              requestId: lastReqId,
              action: 'wipe_db',
              status: 'ok',
              message: 'Wiped Git Good DB and reseeded catalog + starter plans.',
            }),
            stderr: '',
          };
        }
        if (receiptMode === 'all_unmatched') {
          return {
            stdout: JSON.stringify({
              requestId: lastReqId,
              action: 'import_fitnotes',
              status: 'error',
              windowStartDate: '2026-04-08',
              windowEndDate: '2026-04-10',
              droppedExercises: ['Obscure Lift'],
              droppedSetCount: 3,
              droppedItems: [{ name: 'Obscure Lift', category: 'Back', setCount: 3, workoutCount: 2, dates: ['2026-04-08', '2026-04-10'], reason: 'unmatched' }],
              message: 'No catalog exercises matched.',
            }),
            stderr: '',
          };
        }
        return {
          stdout: JSON.stringify({
            requestId: lastReqId,
            action: 'import_fitnotes',
            status: 'ok',
            importedWorkoutCount: 2,
            importedSetCount: 3,
            overwrittenDates: ['2026-04-10'],
            windowStartDate: '2026-04-08',
            windowEndDate: '2026-04-10',
            droppedExercises: ['Cable Fly'],
            droppedSetCount: 1,
            droppedItems: [{ name: 'Cable Fly', category: 'Chest', setCount: 1, workoutCount: 1, dates: ['2026-04-08'], reason: 'unmatched' }],
            message: 'Imported 2 workouts (3 sets).',
          }),
          stderr: '',
        };
      }
      return { stdout: '', stderr: '' };
    }
    return { stdout: '', stderr: '' };
  };

  const conn = await connectInMemoryClient({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPluginData,
    execRunner: mockRunner,
    sleepFn: async () => {},
  });
  try {
    const imported = await conn.client.callTool({
      name: 'import_fitnotes_workouts',
      arguments: { backupName: 'batch_mcp.fitnotes', workoutCount: 14, autoSnap: false },
    });
    assert.notEqual(imported.isError, true);
    assert.equal(imported.structuredContent.importedWorkoutCount, 2);
    assert.deepEqual(imported.structuredContent.overwrittenDates, ['2026-04-10']);
    assert.equal(imported.structuredContent.droppedItems[0].name, 'Cable Fly');

    receiptMode = 'all_unmatched';
    const importErr = await conn.client.callTool({
      name: 'import_fitnotes_workouts',
      arguments: { backupName: 'batch_mcp.fitnotes', workoutCount: 2, autoSnap: false },
    });
    assert.equal(importErr.isError, true);
    assert.equal(importErr.structuredContent.code, 'IMPORT_FAILED');
    assert.equal(importErr.structuredContent.details.droppedItems[0].name, 'Obscure Lift');

    receiptMode = 'wipe';
    const wiped = await conn.client.callTool({
      name: 'wipe_device_db',
      arguments: { route: 'TodayHub', autoSnap: false },
    });
    assert.notEqual(wiped.isError, true);
    assert.equal(wiped.structuredContent.ok, true);

    // Save snapshot-less APP note, edit it, and verify prepare_feedback_batch resolves FitNotesImportWizard cleanly
    const note = {
      uid: 'c_fitnotes_1',
      targetScope: 'app',
      snapshotId: null,
      routeName: 'FitNotesImportWizard',
      designId: 'fitnotes_exercise_mapping',
      label: 'FitNotes Import (14 workouts · 2026-04-08..2026-04-10)',
      noteGroupId: 'fitnotes_1798763631504_a1b2',
      noteGroupTitle: 'FitNotes Import (14 workouts · 2026-04-08..2026-04-10)',
      noteKind: 'fitnotes_import',
      text: 'Fix FitNotes exercise mapping:\n- Cable Fly [Chest] — 1 set across 1 workout (unmatched)',
    };
    const savedNote = await conn.client.callTool({
      name: 'save_draft_comment',
      arguments: { comment: note, snapshot: null, imageDataUrl: null },
    });
    assert.equal(savedNote.structuredContent.ok, true);
    assert.equal(savedNote.structuredContent.comment.snapshotId, null);
    assert.equal(savedNote.structuredContent.comment.noteGroupId, 'fitnotes_1798763631504_a1b2');

    const updatedNote = await conn.client.callTool({
      name: 'update_draft_comment',
      arguments: {
        uid: 'c_fitnotes_1',
        text: 'Fix FitNotes exercise mapping:\n- Cable Fly [Chest] — map to Pectoral Fly (unmatched)',
      },
    });
    assert.equal(updatedNote.structuredContent.ok, true);

    const prepared = await conn.client.callTool({
      name: 'prepare_feedback_batch',
      arguments: {
        scope: 'app',
        snapshots: [],
        comments: [updatedNote.structuredContent.comment],
      },
    });
    assert.notEqual(prepared.isError, true);
    assert.equal(prepared.structuredContent.commentCount, 1);
    assert.deepEqual(prepared.structuredContent.annotatedPaths, {});
    assert.match(prepared.structuredContent.prompt, /## Screen: `FitNotesImportWizard`/);
    assert.match(prepared.structuredContent.prompt, /\*\*Note Group:\*\* FitNotes Import \(14 workouts · 2026-04-08\.\.2026-04-10\)/);
    assert.match(prepared.structuredContent.prompt, /Cable Fly \[Chest\] — map to Pectoral Fly/);
  } finally {
    await conn.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPluginData, { recursive: true, force: true });
  }
});
