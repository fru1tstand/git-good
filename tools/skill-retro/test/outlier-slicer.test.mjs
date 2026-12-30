import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {
  MAX_BATCH_REQUESTS,
  fetchTranscriptSlice,
  handleFetchTranscriptSlice,
  validateSliceOutputPath,
} from '../lib/outlier-slicer.mjs';
import { createTempWorkspace, seedSyntheticSwarmTree } from './fixtures.mjs';

test('handleFetchTranscriptSlice preserves backward-compatible single-slice response without outputPath', () => {
  const ws = createTempWorkspace();
  try {
    const { worker1Id } = seedSyntheticSwarmTree(ws);
    const direct = fetchTranscriptSlice({
      brainDir: ws.brainDir,
      repoRoot: ws.repoRoot,
      appDataDir: ws.appDataDir,
      conversationId: worker1Id,
      stepIndex: 3,
      window: 1,
    });
    const handled = handleFetchTranscriptSlice({
      brainDir: ws.brainDir,
      repoRoot: ws.repoRoot,
      appDataDir: ws.appDataDir,
      conversationId: worker1Id,
      stepIndex: 3,
      window: 1,
    });
    assert.deepEqual(handled, direct);
    assert.equal(handled.conversationId, worker1Id);
    assert.equal(handled.centerStep, 3);
    assert.equal(handled.window, 1);
    assert.ok(Array.isArray(handled.steps));
    assert.equal('mode' in handled, false);
  } finally {
    ws.cleanup();
  }
});

test('handleFetchTranscriptSlice single-slice with outputPath creates scratch subdir, writes pretty JSON, and returns compact manifest', () => {
  const ws = createTempWorkspace();
  try {
    const { coordId, worker1Id } = seedSyntheticSwarmTree(ws);
    const outPath = path.join(ws.brainDir, coordId, 'scratch', 'single.json');
    const manifest = handleFetchTranscriptSlice({
      brainDir: ws.brainDir,
      repoRoot: ws.repoRoot,
      appDataDir: ws.appDataDir,
      conversationId: worker1Id,
      stepIndex: 3,
      window: 1,
      outputPath: outPath,
    });

    assert.equal(manifest.ok, true);
    assert.equal(manifest.mode, 'single');
    assert.equal(manifest.outputPath, path.resolve(outPath));
    assert.equal(manifest.totalRequested, 1);
    assert.equal(manifest.succeeded, 1);
    assert.equal(manifest.failed, 0);
    assert.equal(manifest.items.length, 1);
    assert.equal(manifest.items[0].ok, true);
    assert.equal(manifest.items[0].conversationId, worker1Id);
    assert.equal('steps' in manifest, false);
    assert.equal('steps' in manifest.items[0], false);

    const raw = fs.readFileSync(outPath, 'utf8');
    assert.match(raw, /\n  "steps": \[/);
    const parsed = JSON.parse(raw);
    assert.equal(parsed.conversationId, worker1Id);
    assert.equal(parsed.centerStep, 3);
    assert.ok(parsed.steps.length >= 2);
    assert.equal(manifest.totalBytes, Buffer.byteLength(raw, 'utf8'));
  } finally {
    ws.cleanup();
  }
});

test('handleFetchTranscriptSlice batch mode writes slices across conversations and returns compact manifest smaller than file', () => {
  const ws = createTempWorkspace();
  try {
    const { coordId, worker1Id } = seedSyntheticSwarmTree(ws);
    const outPath = path.join(ws.brainDir, coordId, 'scratch', 'slices.json');
    const manifest = handleFetchTranscriptSlice({
      brainDir: ws.brainDir,
      repoRoot: ws.repoRoot,
      appDataDir: ws.appDataDir,
      maxCharsPerStep: 500,
      requests: [
        { conversationId: coordId, stepIndex: 1, window: 1 },
        { conversationId: worker1Id, stepIndex: 3, window: 2 },
      ],
      outputPath: outPath,
    });

    assert.equal(manifest.ok, true);
    assert.equal(manifest.mode, 'batch');
    assert.equal(manifest.outputPath, path.resolve(outPath));
    assert.equal(manifest.totalRequested, 2);
    assert.equal(manifest.succeeded, 2);
    assert.equal(manifest.failed, 0);
    assert.equal(manifest.items.length, 2);
    assert.equal(manifest.items[0].window, 1);
    assert.equal(manifest.items[1].window, 2);

    const manifestJson = JSON.stringify(manifest);
    assert.equal('steps' in manifest, false);
    assert.equal(manifestJson.includes('"toolCalls"'), false);
    assert.equal(manifestJson.includes('"content"'), false);

    const writtenRaw = fs.readFileSync(outPath, 'utf8');
    const writtenBytes = Buffer.byteLength(writtenRaw, 'utf8');
    assert.equal(manifest.totalBytes, writtenBytes);
    assert.ok(Buffer.byteLength(manifestJson, 'utf8') < writtenBytes);

    const payload = JSON.parse(writtenRaw);
    assert.equal(payload.schema, 'retro-slice-batch/v1');
    assert.equal(payload.totalRequested, 2);
    assert.equal(payload.succeeded, 2);
    assert.equal(payload.failed, 0);
    assert.equal(payload.slices.length, 2);
    assert.equal(payload.slices[0].conversationId, coordId);
    assert.equal(payload.slices[1].conversationId, worker1Id);
    assert.ok(payload.slices[0].steps.length >= 2);
  } finally {
    ws.cleanup();
  }
});

test('handleFetchTranscriptSlice batch partial failure writes both valid and error entries', () => {
  const ws = createTempWorkspace();
  try {
    const { coordId, worker1Id } = seedSyntheticSwarmTree(ws);
    const missingId = '99999999-9999-4999-8999-999999999999';
    const outPath = path.join(ws.brainDir, coordId, 'scratch', 'partial.json');
    const manifest = handleFetchTranscriptSlice({
      brainDir: ws.brainDir,
      repoRoot: ws.repoRoot,
      appDataDir: ws.appDataDir,
      requests: [
        { conversationId: worker1Id, stepIndex: 3, window: 1 },
        { conversationId: missingId, stepIndex: 0 },
      ],
      outputPath: outPath,
    });

    assert.equal(manifest.ok, false);
    assert.equal(manifest.mode, 'batch');
    assert.equal(manifest.totalRequested, 2);
    assert.equal(manifest.succeeded, 1);
    assert.equal(manifest.failed, 1);
    assert.equal(manifest.items[0].ok, true);
    assert.equal(manifest.items[1].ok, false);
    assert.equal(manifest.items[1].code, 'ENOENT');

    const payload = JSON.parse(fs.readFileSync(outPath, 'utf8'));
    assert.equal(payload.slices.length, 2);
    assert.equal(payload.slices[0].ok, true);
    assert.equal(payload.slices[1].ok, false);
    assert.equal(payload.slices[1].code, 'ENOENT');
  } finally {
    ws.cleanup();
  }
});

test('validateSliceOutputPath and handleFetchTranscriptSlice fail fast on Conversation ID typo without creating phantom dirs', () => {
  const ws = createTempWorkspace();
  try {
    const { coordId } = seedSyntheticSwarmTree(ws);
    const typoId = '11111111-1111-4111-8111-111111111112';
    const typoOut = path.join(ws.brainDir, typoId, 'scratch', 'slices.json');

    assert.throws(
      () => handleFetchTranscriptSlice({
        brainDir: ws.brainDir,
        requests: [{ conversationId: coordId, stepIndex: 0 }],
        outputPath: typoOut,
      }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH'
        && /Conversation ID typo/i.test(err.message)
        && err.message.includes(typoId),
    );
    assert.equal(fs.existsSync(path.join(ws.brainDir, typoId)), false);

    // Forward-slash / mixed-case Windows brainDir comparison still triggers typo guard
    const slashOut = typoOut.replace(/\\/g, '/');
    const mixedCaseBrainDir = process.platform === 'win32'
      ? ws.brainDir.toUpperCase()
      : ws.brainDir;
    assert.throws(
      () => validateSliceOutputPath(slashOut, { brainDir: mixedCaseBrainDir }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH' && /Conversation ID typo/i.test(err.message),
    );
    assert.equal(fs.existsSync(path.join(ws.brainDir, typoId)), false);
  } finally {
    ws.cleanup();
  }
});

test('validateSliceOutputPath enforces brainDir, non-.system_generated, and path shape confinement', () => {
  const ws = createTempWorkspace();
  try {
    const { coordId } = seedSyntheticSwarmTree(ws);
    const convDir = path.join(ws.brainDir, coordId);
    const transcriptFile = path.join(convDir, '.system_generated', 'logs', 'transcript.jsonl');
    const beforeTranscript = fs.readFileSync(transcriptFile, 'utf8');

    // Outside brainDir & traversal
    const outsidePath = path.join(ws.repoRoot, 'slices.json');
    const traversalPath = path.join(ws.brainDir, '..', 'escape.json');
    for (const p of [outsidePath, traversalPath]) {
      assert.throws(
        () => validateSliceOutputPath(p, { brainDir: ws.brainDir }),
        (err) => err?.code === 'INVALID_OUTPUT_PATH',
      );
      assert.equal(fs.existsSync(p), false);
    }

    // Relative, trailing slash, and directory-only (no filename)
    assert.throws(
      () => validateSliceOutputPath('scratch/slices.json', { brainDir: ws.brainDir }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH',
    );
    assert.throws(
      () => validateSliceOutputPath(`${path.join(convDir, 'scratch')}${path.sep}`, { brainDir: ws.brainDir }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH',
    );
    assert.throws(
      () => validateSliceOutputPath(convDir, { brainDir: ws.brainDir }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH',
    );

    // Protected .system_generated
    assert.throws(
      () => validateSliceOutputPath(transcriptFile, { brainDir: ws.brainDir }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH',
    );
    assert.equal(fs.readFileSync(transcriptFile, 'utf8'), beforeTranscript);
  } finally {
    ws.cleanup();
  }
});

test('validateSliceOutputPath blocks intermediate symlink/junction escapes', (t) => {
  const ws = createTempWorkspace();
  try {
    const { coordId } = seedSyntheticSwarmTree(ws);
    const convDir = path.join(ws.brainDir, coordId);
    const linkType = process.platform === 'win32' ? 'junction' : 'dir';
    const escapeLink = path.join(convDir, 'escape-link');
    const sysLink = path.join(convDir, 'sys-link');

    try {
      fs.symlinkSync(ws.repoRoot, escapeLink, linkType);
      fs.symlinkSync(path.join(convDir, '.system_generated'), sysLink, linkType);
    } catch (err) {
      if (err?.code === 'EPERM' || err?.code === 'EACCES') {
        t.skip('symlink/junction creation blocked by OS sandbox');
        return;
      }
      throw err;
    }

    assert.throws(
      () => handleFetchTranscriptSlice({
        brainDir: ws.brainDir,
        requests: [{ conversationId: coordId, stepIndex: 0 }],
        outputPath: path.join(escapeLink, 'out.json'),
      }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH',
    );
    assert.equal(fs.existsSync(path.join(ws.repoRoot, 'out.json')), false);

    assert.throws(
      () => handleFetchTranscriptSlice({
        brainDir: ws.brainDir,
        requests: [{ conversationId: coordId, stepIndex: 0 }],
        outputPath: path.join(sysLink, 'logs', 'evil.json'),
      }),
      (err) => err?.code === 'INVALID_OUTPUT_PATH',
    );
    assert.equal(fs.existsSync(path.join(convDir, '.system_generated', 'logs', 'evil.json')), false);
  } finally {
    ws.cleanup();
  }
});

test('handleFetchTranscriptSlice rejects invalid argument combinations', () => {
  const ws = createTempWorkspace();
  try {
    const { coordId } = seedSyntheticSwarmTree(ws);
    const outPath = path.join(ws.brainDir, coordId, 'scratch', 'slices.json');

    // Batch requests without outputPath
    assert.throws(
      () => handleFetchTranscriptSlice({
        brainDir: ws.brainDir,
        requests: [{ conversationId: coordId, stepIndex: 0 }],
      }),
      (err) => err?.code === 'INVALID_ARGUMENT',
    );

    // Empty requests
    assert.throws(
      () => handleFetchTranscriptSlice({
        brainDir: ws.brainDir,
        requests: [],
        outputPath: outPath,
      }),
      (err) => err?.code === 'INVALID_ARGUMENT',
    );

    // > MAX_BATCH_REQUESTS
    const oversized = Array.from({ length: MAX_BATCH_REQUESTS + 1 }, () => ({
      conversationId: coordId,
      stepIndex: 0,
    }));
    assert.throws(
      () => handleFetchTranscriptSlice({
        brainDir: ws.brainDir,
        requests: oversized,
        outputPath: outPath,
      }),
      (err) => err?.code === 'INVALID_ARGUMENT',
    );

    // Mixing single + requests
    assert.throws(
      () => handleFetchTranscriptSlice({
        brainDir: ws.brainDir,
        conversationId: coordId,
        stepIndex: 0,
        requests: [{ conversationId: coordId, stepIndex: 0 }],
        outputPath: outPath,
      }),
      (err) => err?.code === 'INVALID_ARGUMENT',
    );

    // Missing both
    assert.throws(
      () => handleFetchTranscriptSlice({ brainDir: ws.brainDir }),
      (err) => err?.code === 'INVALID_ARGUMENT',
    );
  } finally {
    ws.cleanup();
  }
});
