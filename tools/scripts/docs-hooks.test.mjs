import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseMarkdownSections, queryDocs } from './docs-index.mjs';
import {
  buildPrototypeIndexContent,
  isPrototypeIndexStale,
  refreshPrototypeIndexIfStale,
} from './generate-prototype-index.mjs';
import { checkCodebaseMapDrift } from './codebase-map-check.mjs';
import { handlePreGitDocsHook, resolveRepoRoot } from '../../.agents/scripts/auto-refresh-docs.mjs';
import { evaluateHookPayload } from '../../.agents/scripts/guard-git-stage.mjs';

const __filename = fileURLToPath(import.meta.url);
const DOCS_INDEX_CLI = path.join(path.dirname(__filename), 'docs-index.mjs');

function makeStream() {
  let buf = '';
  return {
    write(chunk) {
      buf += String(chunk);
    },
    get text() {
      return buf;
    },
  };
}

function createSyntheticRepo() {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-hooks-'));
  const mkdir = (rel) => fs.mkdirSync(path.join(root, rel), { recursive: true });
  const write = (rel, content) => {
    const full = path.join(root, rel);
    fs.mkdirSync(path.dirname(full), { recursive: true });
    fs.writeFileSync(full, content, 'utf8');
  };

  mkdir('.git');
  write('tools/scripts/codebase-map-check.mjs', '// stub\n');
  write(
    'core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/nav/NavRoute.kt',
    'sealed interface NavRoute {\n  data object TodayHub : NavRoute\n}\n',
  );
  write(
    'core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/workout/ObserveTodayHubUseCase.kt',
    'fun interface ObserveTodayHubUseCase {\n  operator fun invoke(): Int\n}\n',
  );
  write(
    'feature/today/src/main/kotlin/me/fru1t/gitgood/feature/today/hub/TodayHubScreen.kt',
    'fun TodayHubScreen() {}\n',
  );
  write(
    'feature/today/src/main/kotlin/me/fru1t/gitgood/feature/today/hub/TodayHubViewModel.kt',
    'class TodayHubViewModel\n',
  );
  write('docs/DECISIONS.md', '# Decisions\n\n### ADR-001: Test\nLiving decision\n');
  write('docs/archive/v1 OLD.md', '# Old Spec\n\n## Legacy\nArchivedXpToken details\n');
  write(
    'docs/CODEBASE_MAP.md',
    [
      '# Map',
      '',
      'See [ADR](DECISIONS.md#adr-001-test).',
      'Hook: `.agents/hooks.json`',
      '',
      '| View | Title | `NavRoute` | Module | Files |',
      '| ---: | :--- | :--- | :--- | :--- |',
      '| 1 | Today | `TodayHub` | `:feature:today` | `hub/TodayHubScreen.kt`, `hub/TodayHubViewModel.kt` |',
      '',
      'UseCase: `ObserveTodayHubUseCase`',
    ].join('\n') + '\n',
  );
  write('.agents/hooks.json', '{}\n');
  write(
    'design-prototype/index.html',
    [
      '/* ===',
      ' * TODAY HUB SECTION',
      ' * === */',
      '<style>@keyframes pulseGlow { from { opacity: 0; } to { opacity: 1; } }</style>',
      '<script>',
      '    function TodayHubView() {',
      '      requestAnimationFrame(() => {});',
      '    }',
      '</script>',
    ].join('\n') + '\n',
  );

  return { root, write, cleanup: () => fs.rmSync(root, { recursive: true, force: true }) };
}

test('docs-index parses exact lineCount, LF-normalizes byteSize, scopes queryDocs, and enforces CLI exit codes', () => {
  const repo = createSyntheticRepo();
  try {
    const samplePath = path.join(repo.root, 'docs', 'SAMPLE.md');
    fs.writeFileSync(samplePath, '# Title\r\n\r\n## Sub\r\nLine 4\r\n', 'utf8');

    const parsed = parseMarkdownSections(samplePath, 'SAMPLE.md');
    assert.equal(parsed.lineCount, 4);
    assert.equal(parsed.byteSize, Buffer.byteLength('# Title\n\n## Sub\nLine 4\n', 'utf8'));
    assert.equal(parsed.sections[0].startLine, 1);
    assert.equal(parsed.sections[0].endLine, 4);
    assert.equal(parsed.sections[1].startLine, 3);
    assert.equal(parsed.sections[1].endLine, 4);

    const docsDir = path.join(repo.root, 'docs');
    assert.equal(queryDocs('ArchivedXpToken', { docsDir }).length, 0);
    const archivedHits = queryDocs('ArchivedXpToken', { docsDir, includeArchive: true });
    assert.equal(archivedHits.length, 1);
    assert.equal(archivedHits[0].relPath, 'archive/v1 OLD.md');

    const noArgs = spawnSync(process.execPath, [DOCS_INDEX_CLI], { encoding: 'utf8', windowsHide: true });
    assert.equal(noArgs.status, 0);
    assert.match(noArgs.stdout, /Usage:/);

    const helpRes = spawnSync(process.execPath, [DOCS_INDEX_CLI, '--help'], { encoding: 'utf8', windowsHide: true });
    assert.equal(helpRes.status, 0);
    assert.match(helpRes.stdout, /Usage:/);

    const retiredCheck = spawnSync(process.execPath, [DOCS_INDEX_CLI, '--check'], { encoding: 'utf8', windowsHide: true });
    assert.equal(retiredCheck.status, 2);
    assert.match(retiredCheck.stderr, /Unknown command or flag: --check/);
  } finally {
    repo.cleanup();
  }
});

test('generate-prototype-index uses content diff, accurate line count, and skips missing html', () => {
  const repo = createSyntheticRepo();
  try {
    const noHtmlTmp = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-noproto-'));
    try {
      assert.deepEqual(refreshPrototypeIndexIfStale(noHtmlTmp), { changed: false, skipped: true });
      assert.equal(isPrototypeIndexStale(noHtmlTmp), false);
    } finally {
      fs.rmSync(noHtmlTmp, { recursive: true, force: true });
    }

    assert.equal(isPrototypeIndexStale(repo.root), true);
    const content = buildPrototypeIndexContent(path.join(repo.root, 'design-prototype', 'index.html'));
    assert.match(content, /`design-prototype\/index\.html` \(9 lines\)/);
    assert.match(content, /\| `TodayHubView` \| L6–L9 \|/);
    assert.match(content, /- `pulseGlow` \(L4\)/);

    const r1 = refreshPrototypeIndexIfStale(repo.root);
    assert.equal(r1.changed, true);
    assert.equal(isPrototypeIndexStale(repo.root), false);

    // Touch index.html with identical content -> newer mtime must NOT cause false stale/rewrite
    const htmlPath = path.join(repo.root, 'design-prototype', 'index.html');
    const future = new Date(Date.now() + 60_000);
    fs.utimesSync(htmlPath, future, future);
    assert.equal(isPrototypeIndexStale(repo.root), false);
    assert.equal(refreshPrototypeIndexIfStale(repo.root).changed, false);
  } finally {
    repo.cleanup();
  }
});

test('checkCodebaseMapDrift detects missing symbols, broken paths/links, and passes when synced', () => {
  const repo = createSyntheticRepo();
  try {
    assert.deepEqual(checkCodebaseMapDrift(repo.root), []);

    repo.write(
      'core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/nav/NavRoute.kt',
      'sealed interface NavRoute {\n  data object TodayHub : NavRoute\n  data object MissingRoute : NavRoute\n}\n',
    );
    repo.write(
      'feature/today/src/main/kotlin/me/fru1t/gitgood/feature/today/hub/ExtraScreen.kt',
      'fun ExtraScreen() {}\n',
    );
    repo.write(
      'feature/today/src/main/kotlin/me/fru1t/gitgood/feature/today/hub/ExtraViewModel.kt',
      'class ExtraViewModel\n',
    );
    repo.write(
      'core/contracts/src/main/kotlin/me/fru1t/gitgood/core/contracts/workout/MissingUseCase.kt',
      'interface MissingUseCase\n',
    );
    repo.write(
      'docs/CODEBASE_MAP.md',
      [
        '# Map',
        'See [Broken](missing%20doc.md#sec) and `.agents/missing.json`.',
        '| 1 | Today | `TodayHub` | `:feature:today` | `hub/TodayHubScreen.kt`, `hub/GhostScreen.kt` |',
      ].join('\n'),
    );

    const warnings = checkCodebaseMapDrift(repo.root);
    assert.ok(warnings.some((w) => w.includes("missing NavRoute 'MissingRoute'")));
    assert.ok(warnings.some((w) => w.includes("missing Screen 'ExtraScreen.kt'")));
    assert.ok(warnings.some((w) => w.includes("missing ViewModel 'ExtraViewModel.kt'")));
    assert.ok(warnings.some((w) => w.includes("missing UseCase 'MissingUseCase'")));
    assert.ok(warnings.some((w) => w.includes("broken file reference: '.agents/missing.json'")));
    assert.ok(warnings.some((w) => w.includes("broken Views table path for :feature:today: 'hub/GhostScreen.kt'")));
    assert.ok(warnings.some((w) => w.includes("broken markdown link: 'missing%20doc.md#sec'")));
  } finally {
    repo.cleanup();
  }
});

test('resolveRepoRoot walks up from subdirs, respects -C, and rejects foreign git repos', () => {
  const repo = createSyntheticRepo();
  const foreign = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-foreign-'));
  try {
    fs.mkdirSync(path.join(foreign, '.git'), { recursive: true });
    const subDir = path.join(repo.root, 'feature', 'today');

    assert.equal(resolveRepoRoot({ cwd: subDir }), repo.root);
    assert.equal(resolveRepoRoot({ cwd: foreign, workspacePaths: [subDir] }), null);
    assert.equal(resolveRepoRoot({ cwd: foreign }, `git -C "${subDir}" status`), repo.root);
    assert.equal(resolveRepoRoot({ workspacePaths: [subDir] }), repo.root);
  } finally {
    repo.cleanup();
    fs.rmSync(foreign, { recursive: true, force: true });
  }
});

test('handlePreGitDocsHook refreshes prototype INDEX.md, blocks unstaged index on commit, and force_asks on drift', () => {
  const repo = createSyntheticRepo();
  try {
    // 1. Non-git add/commit returns null
    assert.equal(handlePreGitDocsHook({ cwd: repo.root }, 'git status --short'), null);

    // 2. git add refreshes design-prototype/INDEX.md (and does NOT create docs/INDEX.md)
    const addRes = handlePreGitDocsHook({ cwd: repo.root }, 'git add docs/CODEBASE_MAP.md');
    assert.deepEqual(addRes, { decision: 'allow' });
    assert.equal(fs.existsSync(path.join(repo.root, 'docs', 'INDEX.md')), false);
    assert.equal(fs.existsSync(path.join(repo.root, 'design-prototype', 'INDEX.md')), true);

    // 3. Staged prototype html with dirty prototype INDEX.md -> deny with prototype changes wording
    const denyProto = handlePreGitDocsHook({ cwd: repo.root }, 'git commit -m "proto"', {
      execGit: () => 'M  design-prototype/index.html\n M design-prototype/INDEX.md\n',
    });
    assert.equal(denyProto.decision, 'deny');
    assert.match(denyProto.reason, /design-prototype\/INDEX\.md to match your prototype changes/);

    // 4. Chained git add missing prototype INDEX.md -> deny; chained git add -A -> allow
    const chainedMissing = handlePreGitDocsHook(
      { cwd: repo.root },
      'git add design-prototype/index.html && git commit -m "proto"',
      { execGit: () => ' M design-prototype/INDEX.md\n' },
    );
    assert.equal(chainedMissing.decision, 'deny');

    const chainedAll = handlePreGitDocsHook(
      { cwd: repo.root },
      'git add -A && git commit -m "proto"',
      { execGit: () => ' M design-prototype/INDEX.md\n' },
    );
    assert.deepEqual(chainedAll, { decision: 'allow' });

    // 5. git commit -am allows tracked M design-prototype/INDEX.md, but denies untracked ?? design-prototype/INDEX.md
    assert.deepEqual(
      handlePreGitDocsHook({ cwd: repo.root }, 'git commit -am "proto"', {
        execGit: () => 'M  design-prototype/index.html\n M design-prototype/INDEX.md\n',
      }),
      { decision: 'allow' },
    );
    assert.equal(
      handlePreGitDocsHook({ cwd: repo.root }, 'git commit -am "proto"', {
        execGit: () => 'M  design-prototype/index.html\n?? design-prototype/INDEX.md\n',
      }).decision,
      'deny',
    );

    // 6. Code-only commit when prototype INDEX.md is fresh does NOT falsely block
    assert.deepEqual(
      handlePreGitDocsHook({ cwd: repo.root }, 'git commit -m "feat: code"', {
        execGit: () => '',
      }),
      { decision: 'allow' },
    );

    // 7. CODEBASE_MAP.md drift returns force_ask
    repo.write(
      'feature/today/src/main/kotlin/me/fru1t/gitgood/feature/today/hub/UnmappedScreen.kt',
      'fun UnmappedScreen() {}\n',
    );
    const driftRes = handlePreGitDocsHook({ cwd: repo.root }, 'git commit -m "wip"', {
      execGit: () => '',
    });
    assert.equal(driftRes.decision, 'force_ask');
    assert.match(driftRes.reason, /UnmappedScreen\.kt/);

    // 8. Fail-open on git status error logs to stderr
    const stderr = makeStream();
    const failOpen = handlePreGitDocsHook({ cwd: repo.root }, 'git commit -m "wip"', {
      execGit: () => {
        throw new Error('git broken');
      },
      stderr,
    });
    assert.equal(failOpen.decision, 'force_ask');
    assert.match(stderr.text, /git status failed: git broken/);
  } finally {
    repo.cleanup();
  }
});

test('guard-git-stage enforces PII/secrets guard first and delegates git add/commit', () => {
  const repo = createSyntheticRepo();
  try {
    assert.deepEqual(evaluateHookPayload(''), { decision: 'allow' });
    assert.deepEqual(evaluateHookPayload('not-json'), { decision: 'allow' });
    assert.deepEqual(
      evaluateHookPayload(JSON.stringify({ toolCall: { name: 'read_file', args: {} } })),
      { decision: 'allow' },
    );

    for (const badCmd of [
      'git add training_data/backup.fitnotes',
      'git add secrets.properties',
      'git add .design-review/feedback.md',
      'git stage local.properties',
    ]) {
      const res = evaluateHookPayload(
        JSON.stringify({ cwd: repo.root, toolCall: { name: 'run_command', args: { CommandLine: badCmd } } }),
      );
      assert.equal(res.decision, 'deny', `expected deny for ${badCmd}`);
      assert.match(res.reason, /Blocked staging protected path/);
    }

    // Legitimate git add delegates to handlePreGitDocsHook (refreshes prototype index only)
    const okAdd = evaluateHookPayload(
      JSON.stringify({
        cwd: repo.root,
        toolCall: { name: 'run_command', args: { CommandLine: 'git add docs/CODEBASE_MAP.md' } },
      }),
    );
    assert.deepEqual(okAdd, { decision: 'allow' });
    assert.equal(fs.existsSync(path.join(repo.root, 'design-prototype', 'INDEX.md')), true);
    assert.equal(fs.existsSync(path.join(repo.root, 'docs', 'INDEX.md')), false);
  } finally {
    repo.cleanup();
  }
});
