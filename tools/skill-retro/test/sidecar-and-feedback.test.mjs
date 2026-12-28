import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createSidecarSync } from '../sidecar-sync.mjs';
import { createSidecarIpc } from '../lib/sidecar-ipc.mjs';
import { createIndexStore } from '../lib/index-store.mjs';
import { createUiFeedbackStore } from '../lib/ui-feedback-store.mjs';
import { getPaths } from '../lib/paths.mjs';
import { createTempWorkspace } from './fixtures.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '../../..');

test('sidecar-sync handles paginated ListConversations (no projectId filter, seenTokens guard) & CreateConversation over IPC', async () => {
  const ws = createTempWorkspace();
  fs.writeFileSync(
    path.join(ws.projectsDir, 'gitgood.json'),
    JSON.stringify({ id: 'proj-gg', name: 'Git Good', projectResources: { resources: [{ gitFolder: { folderUri: `file://${ws.repoRoot.replace(/\\/g, '/')}` } }] } }),
    'utf8',
  );
  fs.writeFileSync(
    path.join(ws.projectsDir, 'sidecar.json'),
    JSON.stringify({ id: 'proj-sidecar', sidecar: true, projectResources: { resources: [] } }),
    'utf8',
  );

  const calls = [];
  const fakeFetch = async (url, init) => {
    const body = JSON.parse(init.body);
    calls.push({ url, headers: init.headers, body });
    if (url.endsWith('/ListConversations')) {
      if (!body.pageToken) {
        return {
          ok: true,
          status: 200,
          text: async () => JSON.stringify({
            conversations: [{
              id: 'conv-1',
              annotations: { title: 'Real Chat Title', archived: true, tags: ['t1'] },
              metadata: { projectId: 'proj-gg', parentConversationId: '', rootConversationId: '' },
              state: { summary: 'Summary 1' },
            }],
            nextPageToken: 'tok-2',
          }),
        };
      }
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({
          conversations: [{
            id: 'conv-2',
            annotations: { title: 'Other Project Chat', archived: false },
            metadata: { projectId: 'proj-other', parentConversationId: 'conv-1', rootConversationId: 'conv-1' },
          }],
          nextPageToken: 'tok-2', // repeat token to exercise seenTokens loop guard
        }),
      };
    }
    if (url.endsWith('/CreateConversation')) {
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({ conversation: { id: 'created-conv-99' } }),
      };
    }
    if (url.endsWith('/UpdateConversation')) {
      if (body.conversationId === 'conv-fail') {
        return { ok: false, status: 500, text: async () => JSON.stringify({ error: 'Update failed' }) };
      }
      return { ok: true, status: 200, text: async () => '{}' };
    }
    throw new Error(`Unexpected URL: ${url}`);
  };

  const sidecar = createSidecarSync({
    repoRoot: ws.repoRoot,
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: ws.projectsDir,
    env: {
      ANTIGRAVITY_LS_ADDRESS: '127.0.0.1:19999',
      ANTIGRAVITY_CSRF_TOKEN: 'secret-token-memory-only',
      ANTIGRAVITY_PROJECT_ID: 'proj-sidecar',
    },
    fetchImpl: fakeFetch,
    heartbeatIntervalMs: 60_000,
    pollIntervalMs: 25,
  });

  const paths = getPaths({ pluginDataDir: ws.pluginDataDir, brainDir: ws.brainDir, projectsDir: ws.projectsDir, repoRoot: ws.repoRoot });
  const ipc = createSidecarIpc(paths);

  try {
    sidecar.start();
    assert.equal(ipc.isAlive(), true);
    const statusDisk = fs.readFileSync(paths.sidecarStatusFile, 'utf8');
    assert.doesNotMatch(statusDisk, /secret-token-memory-only/);
    assert.doesNotMatch(statusDisk, /19999/);
    assert.equal(JSON.parse(statusDisk).defaultProjectId, 'proj-gg');

    const syncResp = await ipc.sendRequest('sync_conversations', { includeArchived: true }, { timeoutMs: 5000, pollMs: 20 });
    assert.equal(syncResp.count, 2);
    assert.equal(syncResp.conversations[0].parentConversationId, null); // "" normalized -> null
    assert.equal(syncResp.conversations[0].archived, true);
    assert.equal(calls.filter((c) => c.url.endsWith('/ListConversations')).length, 2);
    assert.equal(calls[0].body.projectId, undefined); // no projectId filter!

    const launchResp = await ipc.sendRequest('create_conversation', { title: 'Retro Launch', prompt: 'Run skill-retro' }, { timeoutMs: 5000, pollMs: 20 });
    assert.equal(launchResp.ok, true);
    assert.equal(launchResp.conversationId, 'created-conv-99');
    const createCall = calls.find((c) => c.url.endsWith('/CreateConversation'));
    assert.equal(createCall.body.projectId, 'proj-gg'); // skips sidecar:true envProjectId
    assert.equal(createCall.body.model, 'gemini-4-hydrogen-high');

    await ipc.sendRequest('create_conversation', { title: 'Neon Override', prompt: 'Run skill-retro', model: 'gemini-4-neon-high' }, { timeoutMs: 5000, pollMs: 20 });
    const createCalls = calls.filter((c) => c.url.endsWith('/CreateConversation'));
    assert.equal(createCalls[1].body.model, 'gemini-4-neon-high');

    const archOk = await ipc.sendRequest('archive_conversations', { conversationIds: ['conv-1', 'conv-2'], archived: true }, { timeoutMs: 5000, pollMs: 20 });
    assert.equal(archOk.ok, true);
    assert.equal(archOk.allArchived, true);
    assert.deepEqual(archOk.succeeded, ['conv-1', 'conv-2']);
    assert.deepEqual(archOk.failed, []);

    const archPartial = await ipc.sendRequest('archive_conversations', { conversationIds: ['conv-1', 'conv-fail'], archived: true }, { timeoutMs: 5000, pollMs: 20 });
    assert.equal(archPartial.ok, true);
    assert.equal(archPartial.allArchived, false);
    assert.deepEqual(archPartial.succeeded, ['conv-1']);
    assert.equal(archPartial.failed.length, 1);
    assert.equal(archPartial.failed[0].id, 'conv-fail');
    const updateCalls = calls.filter((c) => c.url.endsWith('/UpdateConversation'));
    assert.deepEqual(updateCalls[0].body.annotations, { archived: true });
  } finally {
    sidecar.stop();
    ws.cleanup();
  }
});

test('ui-feedback-store persists comments and generates swarm-harder dispatch prompt; sidecar launcher resolves repoRoot', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
  });

  try {
    const fb = createUiFeedbackStore(store.db);
    const s1 = fb.saveComment({
      targetId: 'run-retro-btn',
      tab: 'overview',
      selector: '#runQuickRetroBtn[data-ui-target="run-retro-btn"]',
      sourceFile: 'tools/skill-retro/ui/main.js',
      textSnippet: 'Run Retro',
      viewport: '420x800',
      commentText: 'Show archived count in tooltip',
    });
    assert.equal(s1.comments.length, 1);

    // Editing same uid updates in-place
    const s2 = fb.saveComment({
      uid: s1.comment.uid,
      targetId: 'run-retro-btn',
      tab: 'overview',
      selector: '#runQuickRetroBtn[data-ui-target="run-retro-btn"]',
      commentText: 'Updated tooltip note',
    });
    assert.equal(s2.comments.length, 1);
    assert.equal(s2.comment.commentText, 'Updated tooltip note');

    const promptObj = fb.prepareUiFeedbackPrompt({});
    assert.equal(promptObj.commentCount, 1);
    assert.match(promptObj.prompt, /Updated tooltip note/);
    assert.match(promptObj.prompt, /tools\/skill-retro\//);

    fb.clearComments();
    assert.equal(fb.listComments().length, 0);

    // Verify plugin sidecar launcher resolves 5 dirs up to repo root
    const sidecarRunPath = path.join(repoRoot, '.agents', 'plugins', 'skill-retro', 'sidecars', 'metadata-sync', 'run.mjs');
    const resolvedRoot = path.resolve(path.dirname(sidecarRunPath), '../../../../..');
    assert.equal(fs.existsSync(path.join(resolvedRoot, 'tools', 'skill-retro', 'sidecar-sync.mjs')), true);
  } finally {
    store.close();
    ws.cleanup();
  }
});
