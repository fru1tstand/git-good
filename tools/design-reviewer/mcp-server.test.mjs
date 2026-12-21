import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { handleRpcRequest } from './mcp-server.mjs';
import { evaluateHookPayload } from '../../.agents/scripts/guard-git-stage.mjs';

test('design-reviewer MCP server lists open comments, snapshot info, and resolves comments', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-mcp-'));
  try {
    fs.writeFileSync(
      path.join(tmpDir, 'session.json'),
      JSON.stringify({
        snapshots: [
          {
            id: 'snap_1',
            activeRoute: 'ActiveWorkout',
            deviceModel: 'SM F966Q',
            screenSize: { width: 1080, height: 2520 },
            imageRelPath: '.design-review/snapshots/snap_1.png',
            nodes: [],
          },
        ],
        comments: [
          {
            uid: 'c_1',
            snapshotId: 'snap_1',
            routeName: 'ActiveWorkout',
            designId: 'workout_complete_box_0',
            testTag: 'workout_complete_box_0',
            text: 'Widen completion box slightly.',
          },
        ],
      }),
      'utf8',
    );

    const init = handleRpcRequest({ jsonrpc: '2.0', id: 1, method: 'initialize' }, { reviewDir: tmpDir });
    assert.equal(init.result.serverInfo.name, 'gitgood-design-reviewer');

    const listed = handleRpcRequest(
      { jsonrpc: '2.0', id: 2, method: 'tools/call', params: { name: 'list_open_comments', arguments: {} } },
      { reviewDir: tmpDir },
    );
    const bundle = JSON.parse(listed.result.content[0].text);
    assert.equal(bundle.schema, 'gitgood-feedback/v1');
    assert.equal(bundle.items.length, 1);

    const snap = handleRpcRequest(
      {
        jsonrpc: '2.0',
        id: 3,
        method: 'tools/call',
        params: { name: 'get_snapshot_info', arguments: { snapshotId: 'snap_1' } },
      },
      { reviewDir: tmpDir },
    );
    assert.equal(JSON.parse(snap.result.content[0].text).snapshots[0].activeRoute, 'ActiveWorkout');

    const resolved = handleRpcRequest(
      {
        jsonrpc: '2.0',
        id: 4,
        method: 'tools/call',
        params: {
          name: 'mark_comment_resolved',
          arguments: { uid: 'c_1', resolutionNote: 'Increased box width to 52dp' },
        },
      },
      { reviewDir: tmpDir },
    );
    assert.equal(JSON.parse(resolved.result.content[0].text).resolved, true);

    const after = JSON.parse(fs.readFileSync(path.join(tmpDir, 'feedback.json'), 'utf8'));
    assert.equal(after.items.length, 0);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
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
