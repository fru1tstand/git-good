import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {
  auditJsTestSizes,
  auditKotlinFileSizes,
  auditRobolectricPureJvmTests,
  auditSkillsDir,
  auditUiKotlinStaticLints,
  extractKotlinTestMethods,
} from './audit-hygiene.mjs';
import {
  acquireGradleLock,
  buildAndroidPreviewArgs,
  formatAndroidCliError,
  formatOutDirErrorHint,
  formatRenderedSummary,
  parseArgs as parsePreviewArgs,
  parseRenderedOutputs,
  releaseGradleLock,
  scanRenderedDir,
} from './preview-snap.mjs';
import {
  buildAnimationRestoreArgs,
  computeTapCenter,
  findNodeByTestTag,
  parseActiveDisplayIds,
  parseArgs as parseAdbArgs,
  parseUiAutomatorXmlNodes,
} from './adb-snap.mjs';

function makeTempSkillRoot() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-scripts-test-'));
  fs.mkdirSync(path.join(dir, '.agents', 'skills', 'sample'), { recursive: true });
  fs.mkdirSync(path.join(dir, '.agents', 'skills', 'swarm-harder'), { recursive: true });
  fs.mkdirSync(path.join(dir, 'tools', 'scripts'), { recursive: true });
  fs.writeFileSync(path.join(dir, 'tools', 'scripts', 'ok.mjs'), '// ok\n', 'utf8');
  return dir;
}

test('auditSkillsDir passes clean skills and ignores placeholder/gitignored paths', () => {
  const root = makeTempSkillRoot();
  try {
    fs.writeFileSync(
      path.join(root, '.agents', 'skills', 'sample', 'SKILL.md'),
      [
        '# Sample Skill',
        'Uses `tools/scripts/ok.mjs`, `.design-review/feedback.json`,',
        '`feature/<module>/Screen.kt`, `docs/*.md`, and `tools/skill-retro/dist/app.html`.',
      ].join('\n'),
      'utf8',
    );
    fs.writeFileSync(
      path.join(root, '.agents', 'skills', 'swarm-harder', 'SKILL.md'),
      Array.from({ length: 180 }, (_, i) => `Line ${i + 1}`).join('\n'),
      'utf8',
    );

    const result = auditSkillsDir(root);
    assert.equal(result.scanned, 2);
    assert.deepEqual(result.warnings, []);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('auditSkillsDir warns on line-budget overruns and broken concrete repo paths', () => {
  const root = makeTempSkillRoot();
  try {
    const oversizedStandard = Array.from({ length: 121 }, (_, i) => `Line ${i + 1}`);
    oversizedStandard.push('Missing `tools/scripts/nonexistent.mjs` reference.');
    fs.writeFileSync(
      path.join(root, '.agents', 'skills', 'sample', 'SKILL.md'),
      oversizedStandard.join('\n'),
      'utf8',
    );
    fs.writeFileSync(
      path.join(root, '.agents', 'skills', 'swarm-harder', 'SKILL.md'),
      Array.from({ length: 251 }, (_, i) => `Line ${i + 1}`).join('\n'),
      'utf8',
    );

    const result = auditSkillsDir(root);
    assert.equal(result.scanned, 2);
    assert.ok(result.warnings.some((w) => w.includes('.agents/skills/sample/SKILL.md is 122 lines (> 120 cap)')));
    assert.ok(result.warnings.some((w) => w.includes(".agents/skills/sample/SKILL.md broken repo reference: 'tools/scripts/nonexistent.mjs'")));
    assert.ok(result.warnings.some((w) => w.includes('.agents/skills/swarm-harder/SKILL.md is 251 lines (> 250 cap)')));

    // Deprecated command(...) allowlist check for Windows-unsandboxed tools
    fs.writeFileSync(
      path.join(root, '.agents', 'skills', 'sample', 'SKILL.md'),
      'Add `command(node tools/scripts/restart-mcp.mjs)` to permissions.\n',
      'utf8',
    );
    fs.writeFileSync(path.join(root, '.agents', 'skills', 'swarm-harder', 'SKILL.md'), 'Clean\n', 'utf8');
    const depWarn = auditSkillsDir(root);
    assert.ok(depWarn.warnings.some((w) => w.includes('use unsandboxed(...) instead')));

    fs.writeFileSync(
      path.join(root, '.agents', 'skills', 'sample', 'SKILL.md'),
      'Add `unsandboxed(node tools/scripts/restart-mcp.mjs)` to permissions.\n',
      'utf8',
    );
    assert.deepEqual(auditSkillsDir(root).warnings, []);
  } finally {
    fs.rmSync(root, { recursive: true, force: true });
  }
});

test('preview-snap parseArgs, buildAndroidPreviewArgs, and parseRenderedOutputs', () => {
  const helpOpts = parsePreviewArgs(['--help']);
  assert.equal(helpOpts.help, true);

  const defaults = parsePreviewArgs([]);
  assert.equal(defaults.outDir, path.join('build', 'preview-snaps'));
  assert.equal(defaults.daemon, true);
  assert.equal(defaults.componentTree, true);

  const renderOpts = parsePreviewArgs([
    '--module', ':feature:today',
    '--fqn', 'me.fru1t.gitgood.feature.today.hub.TodayHubPreviewsKt.TodayHubFoldedPreview',
    '--fqn', 'me.fru1t.gitgood.feature.today.hub.TodayHubPreviewsKt.TodayHubPhonePreview',
    '--no-daemon',
  ]);
  assert.equal(renderOpts.daemon, false);
  assert.equal(renderOpts.fqns.length, 2);
  assert.deepEqual(buildAndroidPreviewArgs(renderOpts, '/tmp/out'), [
    'preview',
    'render',
    ':feature:today',
    '--component-tree',
    '--fqn=me.fru1t.gitgood.feature.today.hub.TodayHubPreviewsKt.TodayHubFoldedPreview',
    '--fqn=me.fru1t.gitgood.feature.today.hub.TodayHubPreviewsKt.TodayHubPhonePreview',
    '-o',
    '/tmp/out',
  ]);

  assert.deepEqual(buildAndroidPreviewArgs(parsePreviewArgs(['--list'])), ['preview', 'list']);
  assert.deepEqual(buildAndroidPreviewArgs(parsePreviewArgs(['--release'])), ['preview', 'release']);

  const parsed = parseRenderedOutputs([
    'Rendering previews...',
    '/tmp/out/TodayHubFoldedPreview.png',
    'Component tree: /tmp/out/TodayHubFoldedPreview.json',
    '/tmp/out/TodayHubFoldedPreview.png',
    'C:\\tmp\\out\\TodayHubFoldedPreview_Today Hub Folded (344dp)_39e0f15a_0.png',
  ].join('\n'));
  assert.deepEqual(parsed.pngs, [
    path.resolve('/tmp/out/TodayHubFoldedPreview.png'),
    path.resolve('C:\\tmp\\out\\TodayHubFoldedPreview_Today Hub Folded (344dp)_39e0f15a_0.png'),
  ]);
  assert.deepEqual(parsed.jsons, [path.resolve('/tmp/out/TodayHubFoldedPreview.json')]);
});

test('preview-snap acquireGradleLock/releaseGradleLock handles lock lifecycle and stale-PID recovery', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-lock-test-'));
  const lockFile = path.join(tmpDir, '.gradle.lock');
  try {
    const acquired = await acquireGradleLock(lockFile, { timeoutMs: 1000, pollMs: 10 });
    assert.equal(acquired, true);
    assert.equal(fs.existsSync(lockFile), true);
    releaseGradleLock(lockFile);
    assert.equal(fs.existsSync(lockFile), false);

    // Dead PID stale lock should be recovered automatically
    fs.writeFileSync(lockFile, JSON.stringify({ pid: 99999999, startedAt: new Date().toISOString() }), 'utf8');
    const recovered = await acquireGradleLock(lockFile, { timeoutMs: 1000, pollMs: 10 });
    assert.equal(recovered, true);
    const lockData = JSON.parse(fs.readFileSync(lockFile, 'utf8'));
    assert.equal(lockData.pid, process.pid);
    releaseGradleLock(lockFile);
    assert.equal(fs.existsSync(lockFile), false);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('adb-snap parseArgs supports --help, repeatable --tap-tag, --disable-animations, and --dump-layout', () => {
  const helpOpts = parseAdbArgs(['--help']);
  assert.equal(helpOpts.help, true);

  const opts = parseAdbArgs([
    '--route', 'TodayHub',
    '--disable-animations',
    '--tap-tag', 'today_start_btn',
    '--tap-tag', 'picker_confirm_btn',
    '--dump-layout',
    '--no-capture',
  ]);
  assert.equal(opts.route, 'TodayHub');
  assert.equal(opts.disableAnimations, true);
  assert.deepEqual(opts.tapTags, ['today_start_btn', 'picker_confirm_btn']);
  assert.equal(opts.dumpLayout, true);
  assert.equal(opts.noCapture, true);
});

test('adb-snap parseActiveDisplayIds handles Galaxy Z Fold DisplayViewport and LogicalDisplay fallback', () => {
  const foldDump = [
    "DisplayViewport{type=INTERNAL, valid=true, isActive=false, displayId=0, uniqueId='local:4619827677550801152'}",
    "DisplayViewport{type=INTERNAL, valid=true, isActive=true, displayId=2, uniqueId='local:4619827677550801153'}",
  ].join('\n');
  assert.deepEqual(parseActiveDisplayIds(foldDump), {
    physicalDisplayId: '4619827677550801153',
    logicalDisplayId: 2,
  });

  const fallbackDump = [
    'Display Device Info',
    '  state=ON uniqueId="local:112233"',
    'Logical Displays:',
    'Display 0:',
    '  mDisplayId=0 mIsEnabled=false state=OFF',
    'Display 4:',
    '  mDisplayId=4 mIsEnabled=true state=ON',
  ].join('\n');
  assert.deepEqual(parseActiveDisplayIds(fallbackDump), {
    physicalDisplayId: '112233',
    logicalDisplayId: 4,
  });
});

test('adb-snap XML node parsing, tag matching, tap center, and animation restore args', () => {
  const xml = [
    '<hierarchy rotation="0">',
    '  <node index="0" text="Hidden" resource-id="me.fru1t.gitgood:id/start_btn" bounds="[0,0][0,0]" />',
    '  <node index="1" text="Start" resource-id="me.fru1t.gitgood:id/start_btn" clickable="true" bounds="[100,200][300,280]" />',
    '  <node index="2" text="Plain" resource-id="plain_tag" bounds="[-20,10][80,90]" />',
    '</hierarchy>',
  ].join('\n');

  const nodes = parseUiAutomatorXmlNodes(xml);
  assert.equal(nodes.length, 2);

  const startNode = findNodeByTestTag(nodes, 'start_btn');
  assert.ok(startNode);
  assert.equal(startNode.text, 'Start');
  assert.deepEqual(computeTapCenter(startNode.bounds), { x: 200, y: 240 });

  const plainNode = findNodeByTestTag(nodes, 'plain_tag');
  assert.ok(plainNode);
  assert.deepEqual(computeTapCenter(plainNode.bounds), { x: 30, y: 50 });

  assert.equal(findNodeByTestTag(nodes, 'missing_tag'), null);

  assert.deepEqual(buildAnimationRestoreArgs('window_animation_scale', '1.0\n'), [
    'shell', 'settings', 'put', 'global', 'window_animation_scale', '1.0',
  ]);
  assert.deepEqual(buildAnimationRestoreArgs('transition_animation_scale', 'null\n'), [
    'shell', 'settings', 'delete', 'global', 'transition_animation_scale',
  ]);
  assert.deepEqual(buildAnimationRestoreArgs('animator_duration_scale', ''), [
    'shell', 'settings', 'delete', 'global', 'animator_duration_scale',
  ]);
});

test('preview-snap scanRenderedDir finds nested package outputs, respects sinceMs, and formatRenderedSummary emits full absolute paths', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-preview-scan-'));
  try {
    const nestedDir = path.join(tmpDir, 'me', 'fru1t', 'gitgood', 'feature', 'today');
    fs.mkdirSync(nestedDir, { recursive: true });
    const pngPath = path.join(nestedDir, 'TodayHubFoldedPreview.png');
    const jsonPath = path.join(nestedDir, 'TodayHubFoldedPreview.json');
    const stalePng = path.join(nestedDir, 'StalePreview.png');
    fs.writeFileSync(pngPath, 'png', 'utf8');
    fs.writeFileSync(jsonPath, '{}', 'utf8');
    fs.writeFileSync(stalePng, 'old', 'utf8');
    const oldTime = new Date(Date.now() - 60_000);
    fs.utimesSync(stalePng, oldTime, oldTime);

    const scanned = scanRenderedDir(tmpDir, Date.now());
    assert.deepEqual(scanned.pngs, [path.resolve(pngPath)]);
    assert.deepEqual(scanned.jsons, [path.resolve(jsonPath)]);

    const repoLocalPng = path.join(process.cwd(), 'build', 'preview-snaps', 'TodayHub.png');
    const repoLocalJson = path.join(process.cwd(), 'build', 'preview-snaps', 'TodayHub.json');
    const summary = formatRenderedSummary([repoLocalPng], [repoLocalJson]);
    assert.ok(summary.includes(path.resolve(repoLocalPng)));
    assert.ok(summary.includes(path.resolve(repoLocalJson)));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('auditUiKotlinStaticLints passes clean files/comments/brand glyphs and flags production violations while ignoring src/test', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-ui-lint-'));
  try {
    const mainDir = path.join(tmpRoot, 'feature', 'today', 'src', 'main', 'kotlin');
    const testDir = path.join(tmpRoot, 'feature', 'today', 'src', 'test', 'kotlin');
    fs.mkdirSync(mainDir, { recursive: true });
    fs.mkdirSync(testDir, { recursive: true });

    fs.writeFileSync(
      path.join(mainDir, 'CleanScreen.kt'),
      [
        '/* KDoc mentioning #000000, 0xFF000000, "✕", and 🔥 safely */',
        '// line comment with 0xFF000000 and "✕"',
        'val brand = "✦ Verified ✓"',
      ].join('\n'),
      'utf8',
    );
    assert.deepEqual(auditUiKotlinStaticLints(tmpRoot).violations, []);

    fs.writeFileSync(
      path.join(testDir, 'FakeScreenTest.kt'),
      'val badInTest = "🔥 ✕" + Color(0xFF000000)\n',
      'utf8',
    );
    assert.deepEqual(auditUiKotlinStaticLints(tmpRoot).violations, []);

    fs.writeFileSync(
      path.join(mainDir, 'BadScreen.kt'),
      [
        'val c = Color(0xFF000000)',
        'val close = "✕"',
        'val streak = "🔥 Streak"',
      ].join('\n'),
      'utf8',
    );
    const res = auditUiKotlinStaticLints(tmpRoot);
    assert.equal(res.violations.length, 3);
    assert.ok(res.violations.some((v) => v.includes('BadScreen.kt:1:') && v.includes('Pure black literal')));
    assert.ok(res.violations.some((v) => v.includes('BadScreen.kt:2:') && v.includes('Raw "✕" literal')));
    assert.ok(res.violations.some((v) => v.includes('BadScreen.kt:3:') && v.includes('Pictorial emoji')));
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('preview-snap formatAndroidCliError appends BypassSandbox hint only on Windows sandbox failures', () => {
  const sbxErr = formatAndroidCliError(
    'preview render',
    1,
    '',
    'Error: Failed to spawn android binary\nCaused by:\n    Access is denied. (os error 5)',
  );
  assert.match(sbxErr, /^android preview render failed \(1\):/);
  assert.match(sbxErr, /Hint: android CLI requires BypassSandbox: true on Windows\./);

  const spawnErr = formatAndroidCliError('preview render', null, '', 'spawn android EACCES', 'EACCES');
  assert.match(spawnErr, /^android preview render failed: spawn android EACCES/);
  assert.match(spawnErr, /Hint: android CLI requires BypassSandbox: true on Windows\./);

  const compileErr = formatAndroidCliError('preview render', 1, '', 'e: file:///Screen.kt:12:5 Unresolved reference: Foo');
  assert.match(compileErr, /^android preview render failed \(1\): e: file:/);
  assert.doesNotMatch(compileErr, /BypassSandbox/);
});

test('auditKotlinFileSizes separates src/main (>300) and src/test (>350) caps', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-kt-sizes-'));
  try {
    const mainDir = path.join(tmpRoot, 'feature', 'today', 'src', 'main', 'kotlin');
    const testDir = path.join(tmpRoot, 'feature', 'today', 'src', 'test', 'kotlin');
    fs.mkdirSync(mainDir, { recursive: true });
    fs.mkdirSync(testDir, { recursive: true });

    const lines = (n) => Array.from({ length: n }, (_, i) => `// line ${i + 1}`).join('\n');
    fs.writeFileSync(path.join(mainDir, 'MainOver.kt'), lines(310), 'utf8');
    fs.writeFileSync(path.join(testDir, 'TestOk.kt'), lines(320), 'utf8');
    fs.writeFileSync(path.join(testDir, 'TestOver.kt'), lines(360), 'utf8');

    const res = auditKotlinFileSizes(tmpRoot);
    assert.equal(res.scanned, 3);
    assert.deepEqual(res.mainOversized.map((x) => x.rel), ['feature/today/src/main/kotlin/MainOver.kt']);
    assert.deepEqual(res.testOversized.map((x) => x.rel), ['feature/today/src/test/kotlin/TestOver.kt']);
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('auditJsTestSizes flags tools/**/*.test.mjs exceeding 800 lines while passing <=800', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-js-sizes-'));
  try {
    const toolsDir = path.join(tmpRoot, 'tools', 'sample');
    fs.mkdirSync(toolsDir, { recursive: true });
    const lines = (n) => Array.from({ length: n }, (_, i) => `// line ${i + 1}`).join('\n');
    fs.writeFileSync(path.join(toolsDir, 'ok.test.mjs'), lines(500), 'utf8');
    fs.writeFileSync(path.join(toolsDir, 'big.test.mjs'), lines(850), 'utf8');

    const res = auditJsTestSizes(tmpRoot);
    assert.equal(res.scanned, 2);
    assert.deepEqual(res.oversized.map((x) => x.rel), ['tools/sample/big.test.mjs']);
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('auditRobolectricPureJvmTests flags ViewModel/pure-math Robolectric tests under feature/ and ignores Compose or database tests', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-robo-lint-'));
  try {
    const featureTestDir = path.join(tmpRoot, 'feature', 'today', 'src', 'test', 'kotlin');
    const dbTestDir = path.join(tmpRoot, 'core', 'database', 'src', 'test', 'kotlin');
    fs.mkdirSync(featureTestDir, { recursive: true });
    fs.mkdirSync(dbTestDir, { recursive: true });

    fs.writeFileSync(
      path.join(featureTestDir, 'FooViewModelTest.kt'),
      '@RunWith(RobolectricTestRunner::class)\nclass FooViewModelTest { val ctx = ApplicationProvider.getApplicationContext<Any>() }\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(featureTestDir, 'MathTest.kt'),
      '@RunWith(RobolectricTestRunner::class)\nclass MathTest { fun adds() { assert(1 + 1 == 2) } }\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(featureTestDir, 'ScreenTest.kt'),
      '@RunWith(RobolectricTestRunner::class)\nclass ScreenTest { @get:Rule val rule = createComposeRule() }\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(dbTestDir, 'DaoTest.kt'),
      '@RunWith(RobolectricTestRunner::class)\nclass DaoTest { fun pure() {} }\n',
      'utf8',
    );

    const res = auditRobolectricPureJvmTests(tmpRoot);
    assert.equal(res.scanned, 3);
    assert.equal(res.warnings.length, 2);
    assert.ok(res.warnings.some((w) => w.includes('FooViewModelTest.kt')));
    assert.ok(res.warnings.some((w) => w.includes('MathTest.kt')));
    assert.ok(!res.warnings.some((w) => w.includes('ScreenTest.kt')));
    assert.ok(!res.warnings.some((w) => w.includes('DaoTest.kt')));
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('preview-snap formatOutDirErrorHint emits BypassSandbox hint only for EPERM and EACCES', () => {
  assert.match(formatOutDirErrorHint({ code: 'EPERM' }), /BypassSandbox: true/);
  assert.match(formatOutDirErrorHint({ code: 'EACCES' }), /BypassSandbox: true/);
  assert.equal(formatOutDirErrorHint({ code: 'ENOENT' }), '');
  assert.equal(formatOutDirErrorHint(null), '');
});

test('auditRobolectricPureJvmTests detects per-@Test pure-JVM methods while ignoring Compose helpers and string braces', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-robo-pertest-'));
  try {
    const featureTestDir = path.join(tmpRoot, 'feature', 'today', 'src', 'test', 'kotlin');
    fs.mkdirSync(featureTestDir, { recursive: true });

    // (a) Mixed file: 1 Compose @Test + 1 pure-JVM @Test -> warns strictly on pure-JVM @Test
    // (b) @Test with @Config(...) intermediate annotation + expression-body = runTest { ... } -> warns cleanly
    // (c) @Test calling local helper private fun renderFoo() { composeRule.setContent { ... } } -> 0 warnings
    // (d) braces inside string literals val s = "{}" inside @Test
    const mixedSource = [
      '@RunWith(RobolectricTestRunner::class)',
      'class MixedScreenTest {',
      '  @get:Rule val composeRule = createComposeRule()',
      '',
      '  private fun renderFoo() {',
      '    composeRule.setContent { Text("hi") }',
      '  }',
      '',
      '  @Test',
      '  fun composeDirectTest() {',
      '    composeRule.setContent { Text("ok") }',
      '  }',
      '',
      '  @Test',
      '  fun helperBackedTest() {',
      '    val braces = "{}"',
      '    renderFoo()',
      '    assert(braces == "{}")',
      '  }',
      '',
      '  @Test',
      '  fun pureMathTest() {',
      '    val s = "{}"',
      '    assert(s.length == 2)',
      '  }',
      '',
      '  @Test',
      '  @Config(qualifiers = "w411dp-h891dp")',
      '  fun pureExprRunTest() = runTest {',
      '    val x = "{}"',
      '    assert(x.isNotEmpty())',
      '  }',
      '}',
    ].join('\n');

    fs.writeFileSync(path.join(featureTestDir, 'MixedScreenTest.kt'), mixedSource, 'utf8');

    // (e) Non-Robolectric pure-JVM file -> 0 warnings
    fs.writeFileSync(
      path.join(featureTestDir, 'PureLogicTest.kt'),
      'class PureLogicTest {\n  @Test fun pureOk() { assert(true) }\n}\n',
      'utf8',
    );

    const methods = extractKotlinTestMethods(mixedSource);
    assert.deepEqual(
      methods.map((m) => m.name),
      ['composeDirectTest', 'helperBackedTest', 'pureMathTest', 'pureExprRunTest'],
    );

    const res = auditRobolectricPureJvmTests(tmpRoot);
    assert.equal(res.scanned, 2);
    assert.equal(res.warnings.length, 2);
    assert.ok(res.warnings.some((w) => w.includes("MixedScreenTest.kt:22: @Test 'pureMathTest'")));
    assert.ok(res.warnings.some((w) => w.includes("MixedScreenTest.kt:29: @Test 'pureExprRunTest'")));
    assert.ok(!res.warnings.some((w) => w.includes('composeDirectTest')));
    assert.ok(!res.warnings.some((w) => w.includes('helperBackedTest')));
    assert.ok(!res.warnings.some((w) => w.includes('PureLogicTest.kt')));
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});
