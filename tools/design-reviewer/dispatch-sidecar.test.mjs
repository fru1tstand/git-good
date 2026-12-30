import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { InMemoryTransport } from '@modelcontextprotocol/sdk/inMemory.js';
import { createDraftStore } from './lib/draft-store.mjs';
import { createDispatchStore, DEFAULT_MODEL_ID } from './lib/dispatch-store.mjs';
import { createSidecarDispatcher } from './sidecar-dispatcher.mjs';
import { createGitGoodLabMcpServer } from './mcp-server.mjs';
import { computeSidecarSnapshot, computeUiSnapshot, createPluginStatusService } from './lib/plugin-status.mjs';

const TINY_PNG_DATA_URL =
  'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=';

function createTempDir(prefix = 'gg-dispatch-') {
  return fs.mkdtempSync(path.join(os.tmpdir(), prefix));
}

async function startMockConversationServer(handler) {
  const requests = [];
  const server = http.createServer((req, res) => {
    const chunks = [];
    req.on('data', (c) => chunks.push(c));
    req.on('end', () => {
      const raw = Buffer.concat(chunks).toString('utf8');
      let body = {};
      try { body = raw ? JSON.parse(raw) : {}; } catch { /* ignore */ }
      const method = req.url?.split('/').pop() || '';
      requests.push({ method, headers: req.headers, body });
      Promise.resolve(handler({ method, headers: req.headers, body, req, res }))
        .then((out) => {
          const status = out?.status ?? 200;
          res.writeHead(status, { 'Content-Type': 'application/json' });
          res.end(JSON.stringify(out?.body ?? {}));
        })
        .catch((err) => {
          res.writeHead(500, { 'Content-Type': 'application/json' });
          res.end(JSON.stringify({ error: err?.message || String(err) }));
        });
    });
  });

  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  return {
    address: `127.0.0.1:${port}`,
    requests,
    close: async () => {
      server.closeAllConnections?.();
      await new Promise((resolve) => server.close(resolve));
    },
  };
}

async function connectInMemoryClient(serverOptions) {
  const server = createGitGoodLabMcpServer(serverOptions);
  const client = new Client({ name: 'dispatch-test-client', version: '1.0.0' });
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

test('models-cache seeds, enforces monotonic updatedAt, rejects invalid maps, and dispatch-prefs persist', () => {
  const tmpRepo = createTempDir('gg-repo-');
  const tmpPlugin = createTempDir('gg-plugin-');
  try {
    const store1 = createDispatchStore({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPlugin,
      disableRepoPointer: true,
    });
    const seeded = store1.readModelsCache();
    assert.equal(seeded.source, 'seed');
    assert.equal(DEFAULT_MODEL_ID, 'gemini-4-hydrogen-high');
    assert.ok(seeded.models[DEFAULT_MODEL_ID]);

    assert.throws(() => store1.saveModelsCache({ models: {} }), /empty/i);
    assert.throws(() => store1.saveModelsCache({ models: { 'bad model!': 'Nope' } }), /Invalid model entry/);
    assert.throws(() => store1.saveModelsCache({ models: { 'ok-id': '   ' } }), /Invalid model entry/);

    const u1 = store1.saveModelsCache({ models: { 'gemini-4-neon-high': 'Neon High', 'custom-x': 'Custom X' } });
    const u2 = store1.saveModelsCache({ models: { 'gemini-4-neon-high': 'Neon High' } });
    assert.ok(Date.parse(u2.updatedAt) > Date.parse(u1.updatedAt), 'updatedAt must advance strictly');

    const prefs0 = store1.readPrefs();
    assert.equal(prefs0.autoInstallAndSnap, true);
    assert.equal(prefs0.selectedModelId, DEFAULT_MODEL_ID);

    store1.savePrefs({
      selectedProjectId: 'proj-123',
      selectedModelId: 'gemini-4-hydrogen-high',
      autoInstallAndSnap: false,
      customProject: { id: 'proj-123', label: 'git-good' },
      projectAlias: { id: 'proj-456', label: 'sandbox' },
      recordDispatch: { conversationId: 'conv-1', commentCount: 2 },
    });

    const store2 = createDispatchStore({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPlugin,
      disableRepoPointer: true,
    });
    const prefs2 = store2.readPrefs();
    assert.equal(prefs2.selectedProjectId, 'proj-123');
    assert.equal(prefs2.selectedModelId, 'gemini-4-hydrogen-high');
    assert.equal(prefs2.autoInstallAndSnap, false);
    assert.equal(prefs2.customProjects[0].label, 'git-good');
    assert.equal(prefs2.projectAliases['proj-456'], 'sandbox');
    assert.equal(prefs2.recentDispatches[0].conversationId, 'conv-1');
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
  }
});

test('removeDraftComments removes only dispatched UIDs and preserves concurrently added comments/snapshots', () => {
  const tmpRepo = createTempDir('gg-draft-');
  const tmpPlugin = createTempDir('gg-plugin-');
  try {
    const draftStore = createDraftStore({ repoRoot: tmpRepo, pluginDataDir: tmpPlugin });
    draftStore.saveDraftComment({
      comment: { uid: 'c_a1', snapshotId: 'snap_a', designId: 'btn_a', text: 'Fix A1' },
      snapshot: { id: 'snap_a', activeRoute: 'TodayHub' },
      imageDataUrl: TINY_PNG_DATA_URL,
    });
    draftStore.saveDraftComment({
      comment: { uid: 'c_a2', snapshotId: 'snap_a', designId: 'btn_a2', text: 'Fix A2' },
    });
    draftStore.saveDraftComment({
      comment: { uid: 'c_b1', snapshotId: 'snap_b', designId: 'btn_b', text: 'Concurrent B1' },
      snapshot: { id: 'snap_b', activeRoute: 'ActiveWorkout' },
      imageDataUrl: TINY_PNG_DATA_URL,
    });

    // Remove c_a1 and c_a2 (should prune snap_a files, keep c_b1 and snap_b intact)
    const res = draftStore.removeDraftComments({ uids: ['c_a1', 'c_a2'] });
    assert.equal(res.removedComments, 2);
    assert.deepEqual(res.removedSnapshotIds, ['snap_a']);
    assert.equal(res.commentCount, 1);
    assert.equal(res.snapshotCount, 1);

    assert.equal(fs.existsSync(path.join(draftStore.snapshotsDir, 'snap_a.png')), false);
    assert.equal(fs.existsSync(path.join(draftStore.snapshotsDir, 'snap_b.png')), true);
    const state = draftStore.getDraftState();
    assert.equal(state.comments.length, 1);
    assert.equal(state.comments[0].uid, 'c_b1');
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
  }
});

test('sidecar-dispatcher handles IPC, hides CSRF token, blocks downgraded/unknown models, and auto-archives refresh helper', async () => {
  const tmpRepo = createTempDir('gg-sidecar-repo-');
  const tmpPlugin = createTempDir('gg-sidecar-plugin-');
  const secretToken = 'super-secret-csrf-token-987654';

  let mode = 'normal';
  let projectsList = [
    {
      metadata: { projectId: 'proj-gitgood', createTime: '2026-12-24T11:00:00Z' },
      state: { updateTime: '2026-12-24T12:00:00Z' },
      annotations: { title: 'TodayHub Polish' },
    },
    {
      metadata: { projectId: 'proj-other', createTime: '2026-12-23T10:00:00Z' },
      state: {},
      annotations: { title: 'Other Project Chat' },
    },
  ];
  let convCounter = 0;

  const mockLs = await startMockConversationServer(({ method, headers, body }) => {
    assert.equal(headers['connect-protocol-version'], '1');
    assert.equal(headers['x-antigravity-csrf-token'], secretToken);

    if (method === 'ListConversations') {
      return { status: 200, body: { conversations: projectsList } };
    }
    if (method === 'CreateConversation') {
      convCounter += 1;
      const id = `conv-${convCounter}`;
      if (mode === 'http-fail') {
        return { status: 503, body: { error: 'Language server overloaded' } };
      }
      if (mode === 'downgrade') {
        return {
          status: 200,
          body: { conversation: { id, metadata: { model: 'gemini-3-legacy-fallback' } } },
        };
      }
      return {
        status: 200,
        body: { conversation: { id, metadata: { model: body.model, projectId: body.projectId || '' } } },
      };
    }
    if (method === 'UpdateConversation') {
      return { status: 200, body: { ok: true } };
    }
    return { status: 404, body: { error: `Unknown method ${method}` } };
  });

  const dispatcher = createSidecarDispatcher({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPlugin,
    projectsDir: null,
    disableRepoPointer: true,
    env: {
      ANTIGRAVITY_LS_ADDRESS: mockLs.address,
      ANTIGRAVITY_CSRF_TOKEN: secretToken,
      ANTIGRAVITY_PROJECT_ID: 'proj-gitgood',
    },
    heartbeatIntervalMs: 60_000,
    pollIntervalMs: 25,
    modelRefreshTimeoutMs: 5_000,
    modelRefreshPollMs: 40,
  });

  try {
    dispatcher.start();
    const clientStore = createDispatchStore({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPlugin,
      projectsDir: null,
      disableRepoPointer: true,
    });

    assert.equal(clientStore.isSidecarAlive(), true);
    const statusRaw = fs.readFileSync(clientStore.statusFile, 'utf8');
    assert.equal(statusRaw.includes(secretToken), false, 'status.json must NEVER contain CSRF token');

    // list_projects
    const lp = await clientStore.sendSidecarRequest('list_projects', {}, { timeoutMs: 3_000 });
    assert.equal(lp.ok, true);
    assert.equal(lp.projects.length, 2);
    assert.equal(lp.projects[0].id, 'proj-gitgood');
    assert.equal(lp.projects[0].lastUpdatedAt, '2026-12-24T12:00:00Z');
    assert.equal(lp.projects[0].recentTitle, 'TodayHub Polish');
    assert.equal(lp.projects[1].id, 'proj-other');
    assert.equal(lp.projects[1].lastUpdatedAt, '2026-12-23T10:00:00Z');

    // create_conversation happy path
    const cc = await clientStore.sendSidecarRequest('create_conversation', {
      title: 'Test Swarm',
      prompt: 'Fix padding',
      model: 'gemini-4-neon-high',
      projectId: 'proj-other',
    });
    assert.equal(cc.ok, true);
    assert.equal(cc.via, 'sidecar');
    const lastCreate = mockLs.requests.filter((r) => r.method === 'CreateConversation').pop();
    assert.equal(lastCreate.body.projectId, 'proj-other');
    assert.equal(lastCreate.body.model, 'gemini-4-neon-high');

    // unknown model rejected pre-flight without hitting LS
    const reqsBefore = mockLs.requests.length;
    await assert.rejects(
      () =>
        clientStore.sendSidecarRequest('create_conversation', {
          title: 'Bad',
          prompt: 'Fix',
          model: 'non-existent-model',
        }),
      (err) => err.code === 'MODEL_UNAVAILABLE',
    );
    assert.equal(mockLs.requests.length, reqsBefore);

    // non-2xx fails loudly
    mode = 'http-fail';
    await assert.rejects(
      () =>
        clientStore.sendSidecarRequest('create_conversation', {
          title: 'Fail',
          prompt: 'Fix',
          model: 'gemini-4-neon-high',
        }),
      (err) => err.code === 'SPAWN_FAILED' && /Language server overloaded/.test(err.message),
    );

    // model downgrade archives misfired chat and fails loudly
    mode = 'downgrade';
    await assert.rejects(
      () =>
        clientStore.sendSidecarRequest('create_conversation', {
          title: 'Downgrade',
          prompt: 'Fix',
          model: 'gemini-4-neon-high',
        }),
      (err) => err.code === 'MODEL_UNAVAILABLE' && /downgraded/i.test(err.message),
    );
    assert.ok(
      mockLs.requests.some(
        (r) => r.method === 'UpdateConversation' && r.body?.annotations?.archived === true,
      ),
      'Downgraded conversation should be auto-archived',
    );

    // refresh_models dedupes concurrent double-clicks and auto-archives when models-cache updates
    mode = 'normal';
    const rm1 = await clientStore.sendSidecarRequest('refresh_models', { projectId: 'proj-gitgood' });
    const rm2 = await clientStore.sendSidecarRequest('refresh_models', { projectId: 'proj-gitgood' });
    assert.equal(rm1.alreadyRunning, false);
    assert.equal(rm2.alreadyRunning, true);
    assert.equal(rm2.conversationId, rm1.conversationId);

    // Simulate helper agent calling saveModelsCache / update_model_catalog
    clientStore.saveModelsCache({
      models: { 'gemini-4-neon-high': 'Gemini Neon (High)', 'gemini-5-new': 'Gemini 5 (New)' },
    });

    // Wait briefly for watcher to detect updatedAt change and archive helper conversation
    const deadline = Date.now() + 2_000;
    while (Date.now() < deadline) {
      const archived = mockLs.requests.some(
        (r) =>
          r.method === 'UpdateConversation' &&
          r.body?.conversationId === rm1.conversationId &&
          r.body?.annotations?.archived === true,
      );
      if (archived) break;
      await new Promise((r) => setTimeout(r, 30));
    }
    assert.ok(
      mockLs.requests.some(
        (r) =>
          r.method === 'UpdateConversation' &&
          r.body?.conversationId === rm1.conversationId &&
          r.body?.annotations?.archived === true,
      ),
      'Refresh helper conversation should be auto-archived after catalog update',
    );

    // selectedProjectMissing when saved project disappears from ListConversations
    clientStore.savePrefs({ selectedProjectId: 'proj-deleted' });
    projectsList = projectsList.filter((p) => p.metadata.projectId !== 'proj-deleted');
    const cat = await clientStore.getDispatchCatalog({ refreshProjects: true });
    assert.equal(cat.selectedProjectMissing, true);
  } finally {
    dispatcher.stop();
    await mockLs.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
  }
});

test('path-parity pointer keeps MCP server and sidecar sharing the same IPC dir + full MCP round-trip', async () => {
  const tmpRepo = createTempDir('gg-parity-repo-');
  const tmpPlugin = createTempDir('gg-parity-plugin-');
  const secretToken = 'parity-secret-token';

  const mockLs = await startMockConversationServer(({ method, body }) => {
    if (method === 'ListConversations') {
      return {
        status: 200,
        body: {
          conversations: [
            {
              metadata: { projectId: 'proj-parity', createTime: '2026-12-24T11:30:00Z' },
              state: { updateTime: '2026-12-24T12:00:00Z' },
              annotations: { title: 'Parity Chat' },
            },
          ],
        },
      };
    }
    if (method === 'CreateConversation') {
      return { status: 200, body: { conversation: { id: 'conv-parity-1', metadata: { model: body.model } } } };
    }
    if (method === 'UpdateConversation') {
      return { status: 200, body: { ok: true } };
    }
    return { status: 404, body: {} };
  });

  // Start MCP server first with pluginDataDir -> writes <tmpRepo>/.design-review/.plugin-data-dir
  const conn = await connectInMemoryClient({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPlugin,
    projectsDir: null,
    execRunner: async () => ({ stdout: 'List of devices attached\n', stderr: '' }),
    sleepFn: async () => {},
  });

  // Start sidecar WITHOUT pluginDataDir (or with unexpanded "${PLUGIN_DATA}" template) -> must follow pointer!
  const dispatcher = createSidecarDispatcher({
    repoRoot: tmpRepo,
    pluginDataDir: '${PLUGIN_DATA}',
    projectsDir: null,
    env: {
      ANTIGRAVITY_LS_ADDRESS: mockLs.address,
      ANTIGRAVITY_CSRF_TOKEN: secretToken,
      ANTIGRAVITY_PROJECT_ID: 'proj-parity',
    },
    heartbeatIntervalMs: 60_000,
    pollIntervalMs: 25,
    modelRefreshTimeoutMs: 5_000,
    modelRefreshPollMs: 40,
  });

  try {
    dispatcher.start();
    assert.equal(path.resolve(dispatcher.getBaseDir()), path.resolve(tmpPlugin));

    // Seed two draft comments
    await conn.client.callTool({
      name: 'save_draft_comment',
      arguments: {
        comment: { uid: 'c_p1', snapshotId: 'snap_p1', designId: 'tag_1', text: 'First comment' },
        snapshot: { id: 'snap_p1', activeRoute: 'TodayHub' },
        imageDataUrl: TINY_PNG_DATA_URL,
      },
    });
    await conn.client.callTool({
      name: 'save_draft_comment',
      arguments: {
        comment: { uid: 'c_p2', snapshotId: 'snap_p2', designId: 'tag_2', text: 'Concurrent comment' },
        snapshot: { id: 'snap_p2', activeRoute: 'Debrief' },
        imageDataUrl: TINY_PNG_DATA_URL,
      },
    });

    const sess = await conn.client.callTool({ name: 'get_session_state', arguments: {} });
    assert.equal(sess.structuredContent.dispatchConfig.sidecar.alive, true);
    assert.equal(sess.structuredContent.dispatchConfig.projects[0].id, 'proj-parity');

    await conn.client.callTool({
      name: 'save_dispatch_prefs',
      arguments: { selectedProjectId: 'proj-parity', selectedModelId: 'gemini-4-neon-high', autoInstallAndSnap: false },
    });

    const refreshed = await conn.client.callTool({
      name: 'refresh_dispatch_catalog',
      arguments: { includeModels: true, projectId: 'proj-parity' },
    });
    assert.equal(refreshed.structuredContent.ok, true);
    assert.equal(refreshed.structuredContent.modelRefresh.started, true);

    const updatedModels = await conn.client.callTool({
      name: 'update_model_catalog',
      arguments: {
        models: { 'gemini-4-neon-high': 'Gemini Neon (High)', 'gemini-4-hydrogen-high': 'Gemini Hydrogen (High)' },
      },
    });
    assert.equal(updatedModels.structuredContent.count, 2);

    const spawned = await conn.client.callTool({
      name: 'spawn_swarm_conversation',
      arguments: { title: 'Parity Dispatch', prompt: 'Run swarm-harder', model: 'gemini-4-neon-high', projectId: 'proj-parity' },
    });
    assert.equal(spawned.structuredContent.ok, true);
    assert.equal(spawned.structuredContent.conversationId, 'conv-parity-1');

    const removed = await conn.client.callTool({
      name: 'remove_draft_comments',
      arguments: { uids: ['c_p1'] },
    });
    assert.equal(removed.structuredContent.removedComments, 1);
    assert.equal(removed.structuredContent.commentCount, 1);

    const sessAfter = await conn.client.callTool({ name: 'get_session_state', arguments: {} });
    assert.equal(sessAfter.structuredContent.draftComments.length, 1);
    assert.equal(sessAfter.structuredContent.draftComments[0].uid, 'c_p2');
  } finally {
    dispatcher.stop();
    await conn.close();
    await mockLs.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
  }
});

test('local Antigravity projects show Jetski sidebar names, exclude sidecar projects, and match repoRoot for Auto dispatch', async () => {
  const tmpRepo = createTempDir('gg-named-repo-');
  const tmpPlugin = createTempDir('gg-named-plugin-');
  const tmpProjects = createTempDir('gg-named-projects-');
  const secretToken = 'named-projects-csrf';
  const repoProjectId = '91940544-b159-4093-be3e-53d51b525107';
  const otherProjectId = '11111111-2222-3333-4444-555555555555';
  const sidecarProjectId = '575dd4c5-7814-4e32-94e0-c58c3ec25553';

  fs.writeFileSync(
    path.join(tmpProjects, `${repoProjectId}.json`),
    JSON.stringify({
      id: repoProjectId,
      name: 'git-good',
      projectResources: {
        resources: [{ gitFolder: { folderUri: pathToFileURL(tmpRepo).href, defaultBranch: 'main' } }],
      },
    }),
  );
  fs.writeFileSync(
    path.join(tmpProjects, `${otherProjectId}.json`),
    JSON.stringify({
      id: otherProjectId,
      name: 'other-workspace',
      projectResources: { resources: [] },
    }),
  );
  fs.writeFileSync(
    path.join(tmpProjects, `${sidecarProjectId}.json`),
    JSON.stringify({
      id: sidecarProjectId,
      name: 'gitgood-lab/dispatcher',
      sidecar: { sidecarId: 'gitgood-lab/dispatcher' },
    }),
  );

  const mockLs = await startMockConversationServer(({ method, body }) => {
    if (method === 'ListConversations') {
      return {
        status: 200,
        body: {
          conversations: [
            {
              metadata: { projectId: repoProjectId, createTime: '2026-12-24T10:00:00Z' },
              state: { updateTime: '2026-12-24T12:00:00Z' },
              annotations: { title: 'Random Chat Title Should Not Override Project Name' },
            },
            {
              metadata: { projectId: sidecarProjectId, createTime: '2026-12-24T12:05:00Z' },
              state: { updateTime: '2026-12-24T12:05:00Z' },
              annotations: { title: 'Sidecar Internal Run' },
            },
          ],
        },
      };
    }
    if (method === 'CreateConversation') {
      return { status: 200, body: { conversation: { id: 'conv-auto-1', metadata: { model: body.model, projectId: body.projectId } } } };
    }
    return { status: 404, body: {} };
  });

  const dispatcher = createSidecarDispatcher({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPlugin,
    projectsDir: tmpProjects,
    disableRepoPointer: true,
    env: {
      ANTIGRAVITY_LS_ADDRESS: mockLs.address,
      ANTIGRAVITY_CSRF_TOKEN: secretToken,
      // Simulate real Antigravity runtime where sidecar's env points to its own private sidecar project
      ANTIGRAVITY_PROJECT_ID: sidecarProjectId,
    },
    heartbeatIntervalMs: 60_000,
    pollIntervalMs: 25,
  });

  try {
    dispatcher.start();
    const store = createDispatchStore({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPlugin,
      projectsDir: tmpProjects,
      disableRepoPointer: true,
    });

    const cat = await store.getDispatchCatalog({ refreshProjects: true });
    assert.equal(cat.sidecar.defaultProjectId, repoProjectId, 'Auto default must match repo project, NOT sidecar project');
    assert.deepEqual(
      cat.projects.map((p) => ({ id: p.id, label: p.label })),
      [
        { id: repoProjectId, label: 'git-good' },
        { id: otherProjectId, label: 'other-workspace' },
      ],
    );

    // Auto dispatch (empty projectId) must route to git-good, NOT sidecarProjectId
    await store.sendSidecarRequest('create_conversation', {
      title: 'Auto Route Test',
      prompt: 'Fix header',
      model: 'gemini-4-neon-high',
      projectId: '',
    });
    const lastCreate = mockLs.requests.filter((r) => r.method === 'CreateConversation').pop();
    assert.equal(lastCreate.body.projectId, repoProjectId);
  } finally {
    dispatcher.stop();
    await mockLs.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
    fs.rmSync(tmpProjects, { recursive: true, force: true });
  }
});

test('sidecar-dispatcher CLI stays alive (keepAlive=true) instead of exiting immediately into backoff', async () => {
  const tmpRepo = createTempDir('gg-alive-repo-');
  const tmpPlugin = createTempDir('gg-alive-plugin-');
  const scriptPath = path.join(path.dirname(fileURLToPath(import.meta.url)), 'sidecar-dispatcher.mjs');

  const child = spawn(process.execPath, [scriptPath, `--data-dir=${tmpPlugin}`], {
    cwd: tmpRepo,
    stdio: ['ignore', 'pipe', 'pipe'],
    windowsHide: true,
    env: {
      ...process.env,
      GITGOOD_REPO_ROOT: tmpRepo,
      GITGOOD_DISABLE_REPO_POINTER: '1',
      GITGOOD_PROJECTS_DIR: '__none__',
      ANTIGRAVITY_LS_ADDRESS: '127.0.0.1:1',
      ANTIGRAVITY_CSRF_TOKEN: 'keepalive-test-token',
    },
  });

  let exitedEarly = false;
  let exitCode = null;
  child.on('exit', (code) => {
    exitedEarly = true;
    exitCode = code;
  });

  try {
    await new Promise((r) => setTimeout(r, 450));
    assert.equal(exitedEarly, false, `Sidecar exited prematurely with code ${exitCode}`);
    assert.equal(fs.existsSync(path.join(tmpPlugin, 'dispatch', 'status.json')), true);
  } finally {
    if (!exitedEarly) child.kill();
    await new Promise((r) => child.once('exit', r));
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
  }
});

test('sidecar restart_mcp, custom tags, sidecarFingerprint, and MCP restart_plugin round-trip work end-to-end', async () => {
  const tmpRepo = createTempDir('gg-restart-repo-');
  const tmpPlugin = createTempDir('gg-restart-plugin-');
  const secretToken = 'restart-secret-csrf';

  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  const distDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist');
  const scriptsDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'scripts');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.mkdirSync(distDir, { recursive: true });
  fs.mkdirSync(scriptsDir, { recursive: true });

  const templatePath = path.join(uiDir, 'template.html');
  const sidecarPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'sidecar-dispatcher.mjs');
  const buildScriptPath = path.join(scriptsDir, 'build-app.mjs');
  const distHtmlPath = path.join(distDir, 'app.html');

  fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v1</div>', 'utf8');
  fs.writeFileSync(sidecarPath, '// synthetic sidecar\n', 'utf8');
  fs.writeFileSync(buildScriptPath, '// synthetic build script\n', 'utf8');

  const initialUiHash = computeUiSnapshot(tmpRepo).hash;
  fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${initialUiHash}">built</div>`, 'utf8');
  const expectedSidecarHash = computeSidecarSnapshot(tmpRepo).hash;

  const mockLs = await startMockConversationServer(({ method, headers, body }) => {
    if (method === 'RefreshMcpServers' || method === 'GetMcpServerStates') {
      assert.equal(headers['x-codeium-csrf-token'], secretToken);
      if (method === 'RefreshMcpServers') {
        assert.equal(body.serverName, 'gitgood-lab_gitgood-lab');
        return { status: 200, body: { ok: true } };
      }
      return {
        status: 200,
        body: {
          states: [
            { spec: { serverName: 'gitgood-lab_gitgood-lab' }, status: 'CONNECTED', tools: [{ name: 'open_beta_lab' }] },
          ],
        },
      };
    }

    assert.equal(headers['connect-protocol-version'], '1');
    assert.equal(headers['x-antigravity-csrf-token'], secretToken);
    if (method === 'ListConversations') {
      return { status: 200, body: { conversations: [] } };
    }
    if (method === 'CreateConversation') {
      return {
        status: 200,
        body: { conversation: { id: 'conv-tags-1', metadata: { model: body.model } } },
      };
    }
    return { status: 404, body: {} };
  });

  const dispatcher = createSidecarDispatcher({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPlugin,
    projectsDir: null,
    disableRepoPointer: true,
    env: {
      ANTIGRAVITY_LS_ADDRESS: mockLs.address,
      ANTIGRAVITY_CSRF_TOKEN: secretToken,
    },
    heartbeatIntervalMs: 60_000,
    pollIntervalMs: 25,
  });

  let shouldFailBuild = false;
  const buildCalls = [];
  const execRunner = async (cmd, args = []) => {
    buildCalls.push({ cmd, args: [...args] });
    if (args.some((a) => String(a).endsWith('build-app.mjs'))) {
      if (shouldFailBuild) {
        const err = new Error('esbuild syntax error');
        err.stderr = 'Simulated build failure';
        throw err;
      }
      const nextHash = computeUiSnapshot(tmpRepo).hash;
      fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${nextHash}">rebuilt</div>`, 'utf8');
      return { stdout: 'Built dist/app.html', stderr: '' };
    }
    return { stdout: '', stderr: '' };
  };

  const conn = await connectInMemoryClient({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPlugin,
    projectsDir: null,
    appHtmlPath: distHtmlPath,
    execRunner,
    sleepFn: async () => {},
  });

  try {
    dispatcher.start();
    const store = dispatcher.getDispatchStore();

    // 1. status.json includes sidecarFingerprint
    const statusJson = store.readSidecarStatus();
    assert.equal(statusJson.sidecarFingerprint, expectedSidecarHash);

    // 2. create_conversation forwards custom tags (e.g. plugin-feedback)
    const spawned = await store.sendSidecarRequest('create_conversation', {
      title: 'Plugin Fix',
      prompt: 'Fix topbar spacing',
      model: 'gemini-4-neon-high',
      tags: ['gitgood-lab', 'plugin-feedback', 'swarm-harder'],
    });
    assert.equal(spawned.ok, true);
    const createReq = mockLs.requests.filter((r) => r.method === 'CreateConversation').pop();
    assert.deepEqual(createReq.body.tags, ['gitgood-lab', 'plugin-feedback', 'swarm-harder']);

    // 3. Direct IPC restart_mcp returns immediately, deduplicates, and fires RefreshMcpServers + GetMcpServerStates
    const ipc1 = await store.sendSidecarRequest('restart_mcp', {
      serverName: 'gitgood-lab_gitgood-lab',
      delayMs: 250,
    });
    assert.equal(ipc1.ok, true);
    assert.equal(ipc1.scheduled, true);
    assert.equal(ipc1.alreadyRunning, false);
    assert.equal(ipc1.serverName, 'gitgood-lab_gitgood-lab');

    const ipc2 = await store.sendSidecarRequest('restart_mcp', {
      serverName: 'gitgood-lab_gitgood-lab',
      delayMs: 250,
    });
    assert.equal(ipc2.alreadyRunning, true);

    const waitDeadline = Date.now() + 2_000;
    while (Date.now() < waitDeadline) {
      if (mockLs.requests.some((r) => r.method === 'GetMcpServerStates')) break;
      await new Promise((r) => setTimeout(r, 20));
    }
    assert.ok(mockLs.requests.some((r) => r.method === 'RefreshMcpServers'));
    assert.ok(mockLs.requests.some((r) => r.method === 'GetMcpServerStates'));

    // Wait briefly for finally { writeStatus() } after GetMcpServerStates
    const statusDeadline = Date.now() + 1_000;
    let restartedStatus = store.readSidecarStatus();
    while (Date.now() < statusDeadline && !restartedStatus?.lastMcpRestart) {
      await new Promise((r) => setTimeout(r, 20));
      restartedStatus = store.readSidecarStatus();
    }
    assert.equal(restartedStatus.lastMcpRestart.ok, true);
    assert.equal(restartedStatus.lastMcpRestart.serverName, 'gitgood-lab_gitgood-lab');
    assert.equal(restartedStatus.lastMcpRestart.serverState.status, 'CONNECTED');

    // 4. Edit UI so dist/app.html is stale, then verify BUILD_FAILED blocks restart_plugin
    fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v2</div>', 'utf8');
    const refreshCountBeforeFail = mockLs.requests.filter((r) => r.method === 'RefreshMcpServers').length;
    shouldFailBuild = true;
    const failedRestart = await conn.client.callTool({ name: 'restart_plugin', arguments: {} });
    assert.equal(failedRestart.isError, true);
    assert.equal(failedRestart.structuredContent.code, 'BUILD_FAILED');
    await new Promise((r) => setTimeout(r, 80));
    assert.equal(
      mockLs.requests.filter((r) => r.method === 'RefreshMcpServers').length,
      refreshCountBeforeFail,
      'Failed build must NOT trigger RefreshMcpServers',
    );

    // 5. Full MCP restart_plugin round-trip rebuilds dist/app.html and hits RefreshMcpServers
    shouldFailBuild = false;
    const mcpRestart = await conn.client.callTool({ name: 'restart_plugin', arguments: {} });
    assert.notEqual(mcpRestart.isError, true);
    assert.equal(mcpRestart.structuredContent.ok, true);
    assert.equal(mcpRestart.structuredContent.restarting, true);
    assert.match(mcpRestart.structuredContent.previousBootId, /^[a-f0-9]{8}$/);
    assert.equal(mcpRestart.structuredContent.rebuiltUi, true);
    assert.equal(mcpRestart.structuredContent.uiChanged, true);
    assert.equal(mcpRestart.structuredContent.serverName, 'gitgood-lab_gitgood-lab');
    assert.ok(buildCalls.some((c) => c.args.some((a) => String(a).endsWith('build-app.mjs'))));

    const refreshDeadline = Date.now() + 2_000;
    while (Date.now() < refreshDeadline) {
      if (mockLs.requests.filter((r) => r.method === 'RefreshMcpServers').length > refreshCountBeforeFail) break;
      await new Promise((r) => setTimeout(r, 25));
    }
    assert.ok(
      mockLs.requests.filter((r) => r.method === 'RefreshMcpServers').length > refreshCountBeforeFail,
      'MCP restart_plugin should trigger RefreshMcpServers via sidecar',
    );
  } finally {
    dispatcher.stop();
    await conn.close();
    await mockLs.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
  }
});

test('getPluginStatus flags legacy/stale sidecar without sidecarFingerprint and restartPlugin returns SIDECAR_STALE on UNSUPPORTED_ACTION', async () => {
  const tmpRepo = createTempDir('gg-stale-sidecar-');
  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  const distDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist');
  const scriptsDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'scripts');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.mkdirSync(distDir, { recursive: true });
  fs.mkdirSync(scriptsDir, { recursive: true });

  const templatePath = path.join(uiDir, 'template.html');
  const sidecarPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'sidecar-dispatcher.mjs');
  const buildScriptPath = path.join(scriptsDir, 'build-app.mjs');
  const distHtmlPath = path.join(distDir, 'app.html');

  fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v1</div>', 'utf8');
  fs.writeFileSync(sidecarPath, '// sidecar\n', 'utf8');
  fs.writeFileSync(buildScriptPath, '// build script\n', 'utf8');
  const initialUiHash = computeUiSnapshot(tmpRepo).hash;
  fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${initialUiHash}">built</div>`, 'utf8');

  const dispatchStoreStub = {
    isSidecarAlive: () => true,
    readSidecarStatus: () => ({ pid: process.pid, lsConfigured: true, hasCsrfToken: true }),
    sendSidecarRequest: async () => {
      const err = new Error('Unsupported sidecar action: restart_mcp');
      err.code = 'UNSUPPORTED_ACTION';
      throw err;
    },
  };

  const execRunner = async (_cmd, args = []) => {
    if (args.some((a) => String(a).endsWith('build-app.mjs'))) {
      const nextHash = computeUiSnapshot(tmpRepo).hash;
      fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${nextHash}">rebuilt</div>`, 'utf8');
      return { stdout: 'Built dist/app.html', stderr: '' };
    }
    return { stdout: '', stderr: '' };
  };

  try {
    const svc = createPluginStatusService({
      repoRoot: tmpRepo,
      dispatchStore: dispatchStoreStub,
      appHtmlPath: distHtmlPath,
      execRunner,
    });

    const status = svc.getPluginStatus({ loadedUiFingerprint: initialUiHash });
    assert.equal(status.sidecarChanged, true);
    assert.equal(status.pending, true);
    assert.ok(status.changedFiles.sidecar.includes('tools/design-reviewer/sidecar-dispatcher.mjs'));

    await assert.rejects(
      () => svc.restartPlugin(),
      (err) =>
        err.code === 'SIDECAR_STALE' &&
        /Plugins → Git Good Lab/.test(err.message) &&
        /restart-mcp\.mjs/.test(err.message) &&
        !/UI bundle was rebuilt/.test(err.message),
    );

    // When dist/app.html is stale, restartPlugin rebuilds it first and notes that in SIDECAR_STALE
    fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v2</div>', 'utf8');
    await assert.rejects(
      () => svc.restartPlugin(),
      (err) =>
        err.code === 'SIDECAR_STALE' &&
        /\(UI bundle was rebuilt\)/.test(err.message) &&
        /Plugins → Git Good Lab/.test(err.message) &&
        /restart-mcp\.mjs/.test(err.message),
    );
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});

test('restart_sidecar IPC deduplicates, invokes exitFn(0), and MCP restart_plugin auto-recycles stale sidecar end-to-end', async () => {
  const tmpRepo = createTempDir('gg-recycle-repo-');
  const tmpPlugin = createTempDir('gg-recycle-plugin-');
  const secretToken = 'recycle-secret-csrf';

  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  const distDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist');
  const scriptsDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'scripts');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.mkdirSync(distDir, { recursive: true });
  fs.mkdirSync(scriptsDir, { recursive: true });

  const templatePath = path.join(uiDir, 'template.html');
  const sidecarPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'sidecar-dispatcher.mjs');
  const buildScriptPath = path.join(scriptsDir, 'build-app.mjs');
  const distHtmlPath = path.join(distDir, 'app.html');

  fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v1</div>', 'utf8');
  fs.writeFileSync(sidecarPath, '// sidecar v1\n', 'utf8');
  fs.writeFileSync(buildScriptPath, '// build script\n', 'utf8');
  const initialUiHash = computeUiSnapshot(tmpRepo).hash;
  fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${initialUiHash}">built</div>`, 'utf8');

  const mockLs = await startMockConversationServer(({ method, headers, body }) => {
    if (method === 'RefreshMcpServers' || method === 'GetMcpServerStates') {
      assert.equal(headers['x-codeium-csrf-token'], secretToken);
      if (method === 'RefreshMcpServers') {
        assert.equal(body.serverName, 'gitgood-lab_gitgood-lab');
        return { status: 200, body: { ok: true } };
      }
      return { status: 200, body: { states: [] } };
    }
    return { status: 404, body: {} };
  });

  const exitCodes = [];
  let dispatcher2 = null;
  let spawnedDispatcher2 = false;

  const dispatcher1 = createSidecarDispatcher({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPlugin,
    projectsDir: null,
    disableRepoPointer: true,
    keepAlive: false,
    env: {
      ANTIGRAVITY_LS_ADDRESS: mockLs.address,
      ANTIGRAVITY_CSRF_TOKEN: secretToken,
    },
    exitFn: (code) => {
      exitCodes.push(code);
      if (!spawnedDispatcher2) {
        spawnedDispatcher2 = true;
        setTimeout(() => {
          dispatcher2 = createSidecarDispatcher({
            repoRoot: tmpRepo,
            pluginDataDir: tmpPlugin,
            projectsDir: null,
            disableRepoPointer: true,
            keepAlive: false,
            env: {
              ANTIGRAVITY_LS_ADDRESS: mockLs.address,
              ANTIGRAVITY_CSRF_TOKEN: secretToken,
            },
            heartbeatIntervalMs: 60_000,
            pollIntervalMs: 25,
          });
          dispatcher2.start();
        }, 30);
      }
    },
    heartbeatIntervalMs: 60_000,
    pollIntervalMs: 25,
  });

  // Also test standalone restart_sidecar deduplication & exitFn(0)
  const tmpRepoDedup = createTempDir('gg-dedup-repo-');
  const tmpPluginDedup = createTempDir('gg-dedup-plugin-');
  const dedupExits = [];
  const dedupDispatcher = createSidecarDispatcher({
    repoRoot: tmpRepoDedup,
    pluginDataDir: tmpPluginDedup,
    projectsDir: null,
    disableRepoPointer: true,
    keepAlive: false,
    exitFn: (code) => dedupExits.push(code),
    heartbeatIntervalMs: 60_000,
    pollIntervalMs: 25,
  });

  const conn = await connectInMemoryClient({
    repoRoot: tmpRepo,
    pluginDataDir: tmpPlugin,
    projectsDir: null,
    appHtmlPath: distHtmlPath,
    execRunner: async () => ({ stdout: '', stderr: '' }),
    sleepFn: async () => {},
  });

  try {
    dedupDispatcher.start();
    const dedupStore = dedupDispatcher.getDispatchStore();
    const r1 = await dedupStore.sendSidecarRequest('restart_sidecar', { delayMs: 80 });
    const r2 = await dedupStore.sendSidecarRequest('restart_sidecar', { delayMs: 80 });
    assert.equal(r1.ok, true);
    assert.equal(r1.exiting, true);
    assert.equal(r1.alreadyExiting, false);
    assert.equal(r1.pid, process.pid);
    assert.equal(r2.alreadyExiting, true);

    const exitDeadline = Date.now() + 2_000;
    while (Date.now() < exitDeadline && dedupExits.length === 0) {
      await new Promise((r) => setTimeout(r, 15));
    }
    assert.deepEqual(dedupExits, [0]);

    // Now test full MCP restart_plugin round-trip when sidecar-dispatcher.mjs is edited after boot
    dispatcher1.start();
    fs.writeFileSync(sidecarPath, '// sidecar v2 (edited after boot)\n', 'utf8');

    const res = await conn.client.callTool({ name: 'restart_plugin', arguments: {} });
    assert.notEqual(res.isError, true);
    assert.equal(res.structuredContent.ok, true);
    assert.equal(res.structuredContent.sidecarRecycled, true);
    assert.equal(res.structuredContent.sidecarChanged, false);
    assert.equal(res.structuredContent.restarting, true);
    assert.deepEqual(exitCodes, [0]);

    const refreshDeadline = Date.now() + 2_000;
    while (Date.now() < refreshDeadline) {
      if (mockLs.requests.some((r) => r.method === 'RefreshMcpServers')) break;
      await new Promise((r) => setTimeout(r, 20));
    }
    assert.ok(mockLs.requests.some((r) => r.method === 'RefreshMcpServers'));
  } finally {
    dedupDispatcher.stop();
    dispatcher1.stop();
    dispatcher2?.stop();
    await conn.close();
    await mockLs.close();
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
    fs.rmSync(tmpRepoDedup, { recursive: true, force: true });
    fs.rmSync(tmpPluginDedup, { recursive: true, force: true });
  }
});

test('sidecar-dispatcher real OS child process exits cleanly with code 0 on restart_sidecar IPC', async () => {
  const tmpRepo = createTempDir('gg-child-exit-repo-');
  const tmpPlugin = createTempDir('gg-child-exit-plugin-');
  const scriptPath = path.join(path.dirname(fileURLToPath(import.meta.url)), 'sidecar-dispatcher.mjs');

  const child = spawn(process.execPath, [scriptPath, `--data-dir=${tmpPlugin}`], {
    cwd: tmpRepo,
    stdio: ['ignore', 'pipe', 'pipe'],
    windowsHide: true,
    env: {
      ...process.env,
      GITGOOD_REPO_ROOT: tmpRepo,
      GITGOOD_DISABLE_REPO_POINTER: '1',
      GITGOOD_PROJECTS_DIR: '__none__',
      ANTIGRAVITY_LS_ADDRESS: '127.0.0.1:1',
      ANTIGRAVITY_CSRF_TOKEN: 'child-exit-token',
    },
  });

  const exitPromise = new Promise((resolve) => {
    child.once('exit', (code, signal) => resolve({ code, signal }));
  });

  try {
    const store = createDispatchStore({
      repoRoot: tmpRepo,
      pluginDataDir: tmpPlugin,
      projectsDir: null,
      disableRepoPointer: true,
    });

    const statusDeadline = Date.now() + 5_000;
    let status = store.readSidecarStatus();
    while (Date.now() < statusDeadline && !status?.pid) {
      await new Promise((r) => setTimeout(r, 30));
      status = store.readSidecarStatus();
    }
    assert.equal(status?.pid, child.pid);

    const res = await store.sendSidecarRequest('restart_sidecar', { delayMs: 50 }, { timeoutMs: 3_000 });
    assert.equal(res.ok, true);
    assert.equal(res.exiting, true);
    assert.equal(res.pid, child.pid);

    const exited = await Promise.race([
      exitPromise,
      new Promise((_, reject) => setTimeout(() => reject(new Error('Child process did not exit on restart_sidecar')), 5_000)),
    ]);
    assert.equal(exited.code, 0);
  } finally {
    if (child.exitCode === null && child.signalCode === null) {
      child.kill();
      await exitPromise;
    }
    fs.rmSync(tmpRepo, { recursive: true, force: true });
    fs.rmSync(tmpPlugin, { recursive: true, force: true });
  }
});

test('legacy sidecar without sidecarFingerprint is auto-recycled via killPid, respawns, and completes restart_mcp', async () => {
  const tmpRepo = createTempDir('gg-legacy-recycle-');
  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  const distDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist');
  const scriptsDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'scripts');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.mkdirSync(distDir, { recursive: true });
  fs.mkdirSync(scriptsDir, { recursive: true });

  const templatePath = path.join(uiDir, 'template.html');
  const sidecarPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'sidecar-dispatcher.mjs');
  const buildScriptPath = path.join(scriptsDir, 'build-app.mjs');
  const distHtmlPath = path.join(distDir, 'app.html');

  fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v1</div>', 'utf8');
  fs.writeFileSync(sidecarPath, '// sidecar\n', 'utf8');
  fs.writeFileSync(buildScriptPath, '// build script\n', 'utf8');
  const initialUiHash = computeUiSnapshot(tmpRepo).hash;
  fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${initialUiHash}">built</div>`, 'utf8');
  const currentSidecarHash = computeSidecarSnapshot(tmpRepo).hash;

  let currentSidecar = {
    pid: 999991,
    startedAt: '2026-12-27T23:32:53.786Z',
    legacy: true,
  };
  const killedPids = [];
  const actionsSent = [];

  const dispatchStoreStub = {
    isSidecarAlive: () => true,
    readSidecarStatus: () => ({ ...currentSidecar }),
    sendSidecarRequest: async (action) => {
      actionsSent.push(action);
      if (currentSidecar.legacy && (action === 'restart_sidecar' || action === 'restart_mcp')) {
        const err = new Error(`Unsupported sidecar action: ${action}`);
        err.code = 'UNSUPPORTED_ACTION';
        throw err;
      }
      if (action === 'restart_mcp') {
        return { ok: true, scheduled: true, alreadyRunning: false, serverName: 'gitgood-lab_gitgood-lab' };
      }
      return { ok: true };
    },
  };

  try {
    const svc = createPluginStatusService({
      repoRoot: tmpRepo,
      dispatchStore: dispatchStoreStub,
      appHtmlPath: distHtmlPath,
      killPid: (pid) => {
        killedPids.push(pid);
        currentSidecar = {
          pid: 999992,
          startedAt: '2026-12-30T08:00:00.000Z',
          sidecarFingerprint: currentSidecarHash,
          legacy: false,
        };
      },
      sleepFn: (ms) => new Promise((r) => setTimeout(r, ms)),
      sidecarRespawnTimeoutMs: 1_000,
      sidecarRespawnPollMs: 15,
    });

    const res = await svc.restartPlugin();
    assert.deepEqual(killedPids, [999991]);
    assert.equal(res.ok, true);
    assert.equal(res.sidecarRecycled, true);
    assert.equal(res.sidecarChanged, false);
    assert.deepEqual(actionsSent, ['restart_sidecar', 'restart_mcp']);
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});

test('restartPlugin throws SIDECAR_RESPAWN_TIMEOUT if recycled sidecar fails to respawn in time', async () => {
  const tmpRepo = createTempDir('gg-respawn-timeout-');
  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  const distDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist');
  const scriptsDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'scripts');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.mkdirSync(distDir, { recursive: true });
  fs.mkdirSync(scriptsDir, { recursive: true });

  const templatePath = path.join(uiDir, 'template.html');
  const sidecarPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'sidecar-dispatcher.mjs');
  const buildScriptPath = path.join(scriptsDir, 'build-app.mjs');
  const distHtmlPath = path.join(distDir, 'app.html');

  fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v1</div>', 'utf8');
  fs.writeFileSync(sidecarPath, '// sidecar\n', 'utf8');
  fs.writeFileSync(buildScriptPath, '// build script\n', 'utf8');
  fs.writeFileSync(distHtmlPath, '<div id="appShell" data-ui-build="0000000000000000">stale</div>', 'utf8');

  let alive = true;
  const killedPids = [];
  const dispatchStoreStub = {
    isSidecarAlive: () => alive,
    readSidecarStatus: () => (alive ? { pid: 999991, startedAt: '2026-12-27T23:32:53.786Z' } : null),
    sendSidecarRequest: async (action) => {
      const err = new Error(`Unsupported sidecar action: ${action}`);
      err.code = 'UNSUPPORTED_ACTION';
      throw err;
    },
  };

  const execRunner = async (_cmd, args = []) => {
    if (args.some((a) => String(a).endsWith('build-app.mjs'))) {
      const nextHash = computeUiSnapshot(tmpRepo).hash;
      fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${nextHash}">rebuilt</div>`, 'utf8');
    }
    return { stdout: '', stderr: '' };
  };

  try {
    const svc = createPluginStatusService({
      repoRoot: tmpRepo,
      dispatchStore: dispatchStoreStub,
      appHtmlPath: distHtmlPath,
      execRunner,
      killPid: (pid) => {
        killedPids.push(pid);
        alive = false;
      },
      sleepFn: (ms) => new Promise((r) => setTimeout(r, ms)),
      sidecarRespawnTimeoutMs: 120,
      sidecarRespawnPollMs: 25,
    });

    await assert.rejects(
      () => svc.restartPlugin(),
      (err) =>
        err.code === 'SIDECAR_RESPAWN_TIMEOUT' &&
        /\(UI bundle was rebuilt\)/.test(err.message) &&
        /Plugins → Git Good Lab/.test(err.message) &&
        /restart-mcp\.mjs/.test(err.message),
    );
    assert.deepEqual(killedPids, [999991]);
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});

test('legacy sidecar recycle safety guard never calls killPid on process.pid or invalid PID', async () => {
  const tmpRepo = createTempDir('gg-self-guard-');
  const uiDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'ui');
  const distDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'dist');
  const scriptsDir = path.join(tmpRepo, 'tools', 'design-reviewer', 'scripts');
  fs.mkdirSync(uiDir, { recursive: true });
  fs.mkdirSync(distDir, { recursive: true });
  fs.mkdirSync(scriptsDir, { recursive: true });

  const templatePath = path.join(uiDir, 'template.html');
  const sidecarPath = path.join(tmpRepo, 'tools', 'design-reviewer', 'sidecar-dispatcher.mjs');
  const buildScriptPath = path.join(scriptsDir, 'build-app.mjs');
  const distHtmlPath = path.join(distDir, 'app.html');

  fs.writeFileSync(templatePath, '<div id="appShell" data-ui-build="/*__UI_BUILD_FINGERPRINT__*/">v1</div>', 'utf8');
  fs.writeFileSync(sidecarPath, '// sidecar\n', 'utf8');
  fs.writeFileSync(buildScriptPath, '// build script\n', 'utf8');
  const initialUiHash = computeUiSnapshot(tmpRepo).hash;
  fs.writeFileSync(distHtmlPath, `<div id="appShell" data-ui-build="${initialUiHash}">built</div>`, 'utf8');

  let pidToReturn = process.pid;
  const killedPids = [];
  const dispatchStoreStub = {
    isSidecarAlive: () => true,
    readSidecarStatus: () => ({ pid: pidToReturn, startedAt: '2026-12-27T23:32:53.786Z' }),
    sendSidecarRequest: async (action) => {
      const err = new Error(`Unsupported sidecar action: ${action}`);
      err.code = 'UNSUPPORTED_ACTION';
      throw err;
    },
  };

  try {
    const svc = createPluginStatusService({
      repoRoot: tmpRepo,
      dispatchStore: dispatchStoreStub,
      appHtmlPath: distHtmlPath,
      killPid: (pid) => killedPids.push(pid),
    });

    await assert.rejects(() => svc.restartPlugin(), (err) => err.code === 'SIDECAR_STALE');
    assert.deepEqual(killedPids, []);

    pidToReturn = -1;
    await assert.rejects(() => svc.restartPlugin(), (err) => err.code === 'SIDECAR_STALE');
    assert.deepEqual(killedPids, []);
  } finally {
    fs.rmSync(tmpRepo, { recursive: true, force: true });
  }
});
