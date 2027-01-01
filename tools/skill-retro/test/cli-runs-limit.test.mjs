import test from 'node:test';
import assert from 'node:assert/strict';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createIndexStore } from '../lib/index-store.mjs';
import { createTempWorkspace, writeSelfEval, writeTranscript } from './fixtures.mjs';

const __filename = fileURLToPath(import.meta.url);
const CLI_PATH = path.resolve(path.dirname(__filename), '../bin/skill-retro.mjs');

test('CLI runs raises default limit to 200 for --deep-eligible / --only-since-last-deep while keeping 20 for plain runs', () => {
  const ws = createTempWorkspace('skill-retro-cli-limit-');
  try {
    const store = createIndexStore({
      pluginDataDir: ws.pluginDataDir,
      brainDir: ws.brainDir,
      projectsDir: '__none__',
      repoRoot: ws.repoRoot,
      batchesDir: ws.batchesDir,
      appDataDir: ws.appDataDir,
    });

    try {
      for (let i = 1; i <= 23; i += 1) {
        const id = `77777777-0000-4000-8000-${String(i).padStart(12, '0')}`;
        const day = String(1 + Math.floor((i - 1) / 2)).padStart(2, '0');
        const hour = String((i % 2) * 10 + 1).padStart(2, '0');
        const tsStart = `2026-12-${day}T${hour}:00:00Z`;
        const tsEnd = `2026-12-${day}T${hour}:01:00Z`;
        const ktPath = path.join(ws.repoRoot, 'feature', `File${i}.kt`);
        writeTranscript(ws.brainDir, id, [
          { step_index: 0, type: 'USER_INPUT', created_at: tsStart, content: `/swarm-harder Task ${i}` },
          {
            step_index: 1,
            type: 'PLANNER_RESPONSE',
            created_at: tsEnd,
            model: 'gemini-4-hydrogen-high',
            input_tokens: 4000,
            cache_read_tokens: 0,
            output_tokens: 80,
            tool_calls: [
              { name: 'read_file', args: { Path: ktPath } },
              { name: 'swarm', args: { action: 'add', name: 'impl' } },
            ],
          },
        ]);
        writeSelfEval(ws.brainDir, id, { capturedAt: tsEnd, title: `Run ${i}` });
      }
      store.sync();
    } finally {
      store.close();
    }

    const commonArgs = [
      CLI_PATH,
      'runs',
      '--json',
      '--data-dir', ws.pluginDataDir,
      '--brain-dir', ws.brainDir,
      '--projects-dir', '__none__',
      '--repo-root', ws.repoRoot,
    ];

    const deepOut = execFileSync(
      process.execPath,
      [...commonArgs, '--deep-eligible', '--only-since-last-deep'],
      { encoding: 'utf8', windowsHide: true },
    );
    const deepParsed = JSON.parse(deepOut);
    assert.equal(deepParsed.totalRuns, 23);
    assert.equal(deepParsed.runs.length, 23);

    const plainOut = execFileSync(
      process.execPath,
      commonArgs,
      { encoding: 'utf8', windowsHide: true },
    );
    const plainParsed = JSON.parse(plainOut);
    assert.equal(plainParsed.totalRuns, 23);
    assert.equal(plainParsed.runs.length, 20);
  } finally {
    ws.cleanup();
  }
});
