import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {
  createSourceResolver,
  indexPluginUiFiles,
  indexTestTagsInDir,
  parseCodebaseMap,
  parsePrototypeIndex,
} from './source-resolver.mjs';
import { ALL_ROUTES } from './lib/route-catalog.mjs';

test('parseCodebaseMap parses live docs/CODEBASE_MAP.md including dual routes and sibling Previews', () => {
  const routes = parseCodebaseMap();
  assert.ok(routes.has('TodayHub'));
  assert.ok(routes.has('ActiveWorkout'));
  assert.ok(routes.has('Debrief'));
  assert.ok(routes.has('CharacterSheet'));
  assert.ok(routes.has('SubRegionOverlay'));

  const today = routes.get('TodayHub');
  assert.equal(today.module, ':feature:today');
  assert.ok(today.screenFiles.some((f) => f.endsWith('TodayHubScreen.kt')));
  assert.ok(today.screenFiles.some((f) => f.endsWith('TodayHubViewModel.kt')));
  assert.ok(today.previewsFiles.some((f) => f.endsWith('TodayHubPreviews.kt')));

  const subRegion = routes.get('SubRegionOverlay');
  assert.equal(subRegion.module, ':feature:character');
  assert.ok(subRegion.screenFiles.some((f) => f.endsWith('SubRegionOverlayScreen.kt')));
  assert.equal(
    subRegion.screenFiles.some((f) => f.endsWith('CharacterSheetScreen.kt')),
    false,
  );
});

test('parsePrototypeIndex resolves live design-prototype/INDEX.md components', () => {
  const proto = parsePrototypeIndex();
  assert.ok(proto.has('TodayHubView'));
  assert.ok(proto.has('ActiveWorkoutView'));
  assert.ok(proto.has('PostWorkoutDebriefView'));
  assert.match(proto.get('TodayHubView').ref, /^design-prototype\/index\.html#L\d+-L\d+ \(TodayHubView\)$/);
});

test('createSourceResolver resolves exact, dynamic-prefix, and ancestor testTags plus scoped living docs', () => {
  const resolver = createSourceResolver();

  const todayRoute = resolver.resolveRoute('gg_route:TodayHub');
  assert.equal(todayRoute.route, 'TodayHub');
  assert.match(todayRoute.prototypeRef, /TodayHubView/);
  assert.ok(todayRoute.docRefs.some((r) => r.includes('docs/UI_CONTRACTS.md#L')));
  assert.ok(todayRoute.docRefs.some((r) => r.includes('design-prototype/DESIGN_TOKENS.md')));
  assert.equal(
    todayRoute.docRefs.some((r) => r.includes('API_CONTRACTS') || r.includes('v1 ')),
    false,
  );

  // Dynamic prefix testTag in :feature:branches
  const dyn = resolver.resolveTarget({
    routeName: 'ManualTemplateBuilder',
    testTag: 'template_builder_item_42',
  });
  assert.equal(dyn.sourceMatchKind, 'prefix');
  assert.match(dyn.sourceLocation, /TemplateBuilderCanvasComponents\.kt:\d+$/);

  // Ancestor fallback when clicked leaf has no explicit testTag
  const anc = resolver.resolveTarget({
    routeName: 'ManualTemplateBuilder',
    testTag: null,
    ancestorTags: ['template_builder_item_99'],
  });
  assert.equal(anc.sourceMatchKind, 'ancestor');
  assert.equal(anc.matchedTag, 'template_builder_item_99');
  assert.match(anc.sourceLocation, /TemplateBuilderCanvasComponents\.kt:\d+$/);
});

test('indexTestTagsInDir & createSourceResolver work on synthetic fixture repo with overlay subpackages', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-resolver-'));
  try {
    fs.mkdirSync(path.join(tmpDir, 'docs'), { recursive: true });
    fs.mkdirSync(path.join(tmpDir, 'design-prototype'), { recursive: true });
    const workoutDir = path.join(
      tmpDir,
      'feature',
      'workout',
      'src',
      'main',
      'kotlin',
      'me',
      'fru1t',
      'gitgood',
      'feature',
      'workout',
    );
    fs.mkdirSync(path.join(workoutDir, 'canvas'), { recursive: true });
    fs.mkdirSync(path.join(workoutDir, 'scrim'), { recursive: true });

    fs.writeFileSync(
      path.join(tmpDir, 'docs', 'CODEBASE_MAP.md'),
      [
        '| View | Title | `NavRoute` | Module | Key `*Screen.kt` |',
        '| ---: | :--- | :--- | :--- | :--- |',
        '| 5 | Active Workout Canvas | `ActiveWorkout` | `:feature:workout` | `canvas/ActiveWorkoutScreen.kt` |',
      ].join('\n'),
      'utf8',
    );
    fs.writeFileSync(
      path.join(tmpDir, 'design-prototype', 'INDEX.md'),
      [
        '| Component | Lines |',
        '| :--- | :---: |',
        '| `ActiveWorkoutView` | L7231–L8121 |',
        '| `ExerciseBottomScrim` | L5726–L6350 |',
      ].join('\n'),
      'utf8',
    );
    fs.writeFileSync(
      path.join(workoutDir, 'canvas', 'ActiveWorkoutScreen.kt'),
      'fun ActiveWorkoutScreen() {\n  Box(Modifier.testTag("workout_canvas_root"))\n}\n',
      'utf8',
    );
    fs.writeFileSync(
      path.join(workoutDir, 'scrim', 'ExerciseScrimScreen.kt'),
      'fun ExerciseScrimScreen() {\n  Box(Modifier.testTag("scrim_tab_${tab.name}"))\n}\n',
      'utf8',
    );

    const idx = indexTestTagsInDir(tmpDir, 'feature/workout/src/main');
    assert.equal(idx.exact.get('workout_canvas_root')?.endsWith('ActiveWorkoutScreen.kt:2'), true);
    assert.equal(idx.prefixes.length, 1);

    const resolver = createSourceResolver({ repoRoot: tmpDir });
    const exactRes = resolver.resolveTarget({ routeName: 'ActiveWorkout', testTag: 'workout_canvas_root' });
    assert.equal(exactRes.sourceMatchKind, 'exact');
    assert.match(exactRes.sourceLocation, /ActiveWorkoutScreen\.kt:2$/);
    assert.match(exactRes.prototypeRef, /ActiveWorkoutView/);

    // Scrim overlay tag under ActiveWorkout resolves straight to ExerciseBottomScrim prototype lines!
    const scrimRes = resolver.resolveTarget({ routeName: 'ActiveWorkout', testTag: 'scrim_tab_HISTORY' });
    assert.equal(scrimRes.sourceMatchKind, 'prefix');
    assert.match(scrimRes.sourceLocation, /ExerciseScrimScreen\.kt:2$/);
    assert.match(scrimRes.prototypeRef, /ExerciseBottomScrim/);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('resolvePluginTarget resolves live tools/design-reviewer/ui/* IDs and classes', () => {
  const resolver = createSourceResolver();

  const byId = resolver.resolvePluginTarget({
    domId: 'deployBtn',
    selector: '#deployBtn',
    classes: ['btn', 'btn-xp'],
  });
  assert.equal(byId.matchedSelector, '#deployBtn');
  assert.match(byId.templateLocation, /^tools\/design-reviewer\/ui\/template\.html:\d+$/);
  assert.ok(byId.jsLocations.some((l) => /^tools\/design-reviewer\/ui\/.*\.js:\d+$/.test(l)));
  assert.ok(byId.relatedFiles.includes('tools/design-reviewer/ui/template.html'));

  const byClass = resolver.resolvePluginTarget({
    domId: null,
    selector: 'div.comment-card',
    classes: ['btn', 'comment-card'],
  });
  assert.equal(byClass.matchedSelector, '.comment-card');
  assert.ok(byClass.cssLocations.some((l) => /^tools\/design-reviewer\/ui\/styles\.css:\d+$/.test(l)));

  const byJumpClass = resolver.resolvePluginTarget({
    domId: null,
    selector: 'button.comment-jump',
    classes: ['comment-jump'],
  });
  assert.equal(byJumpClass.matchedSelector, '.comment-jump');
  assert.ok(byJumpClass.cssLocations.some((l) => /^tools\/design-reviewer\/ui\/styles\.css:\d+$/.test(l)));
  assert.ok(byJumpClass.jsLocations.some((l) => /^tools\/design-reviewer\/ui\/feedback-drawer\.js:\d+$/.test(l)));
});

test('indexPluginUiFiles & resolvePluginTarget handle exact #id, ancestor #id fallback, utility-skipping class fallback, and cache invalidation', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'gg-plugin-resolver-'));
  try {
    const uiDir = path.join(tmpDir, 'tools', 'design-reviewer', 'ui');
    fs.mkdirSync(uiDir, { recursive: true });

    const templatePath = path.join(uiDir, 'template.html');
    fs.writeFileSync(
      templatePath,
      [
        '<header class="topbar">',
        '  <button id="restartPluginBtn" class="btn btn-plugin-restart">',
        '    <span class="restart-dot"></span>',
        '  </button>',
        '  <div class="btn custom-pill">Status</div>',
        '</header>',
      ].join('\n'),
      'utf8',
    );
    fs.writeFileSync(
      path.join(uiDir, 'styles.css'),
      [
        '/* .ignored-in-comment { color: red; } */',
        '#restartPluginBtn.pending { color: gold; }',
        '.custom-pill { padding: 4px; }',
      ].join('\n'),
      'utf8',
    );
    fs.writeFileSync(
      path.join(uiDir, 'plugin-restart.js'),
      [
        'const btn = el.restartPluginBtn;',
        'document.querySelector(".custom-pill")?.classList.toggle("active");',
      ].join('\n'),
      'utf8',
    );

    const idx = indexPluginUiFiles(tmpDir);
    assert.equal(idx.byId.get('restartPluginBtn')?.template, 'tools/design-reviewer/ui/template.html:2');
    assert.equal(idx.byClass.has('ignored-in-comment'), false);

    const resolver = createSourceResolver({ repoRoot: tmpDir });

    // Exact domId
    const exact = resolver.resolvePluginTarget({ domId: 'restartPluginBtn' });
    assert.equal(exact.matchedSelector, '#restartPluginBtn');
    assert.equal(exact.templateLocation, 'tools/design-reviewer/ui/template.html:2');
    assert.deepEqual(exact.cssLocations, ['tools/design-reviewer/ui/styles.css:2']);
    assert.deepEqual(exact.jsLocations, ['tools/design-reviewer/ui/plugin-restart.js:1']);

    // Ancestor #id fallback when inner <span> has no domId
    const ancestor = resolver.resolvePluginTarget({
      domId: null,
      selector: '#restartPluginBtn > span.restart-dot',
      classes: [],
      ancestorTags: ['#restartPluginBtn'],
    });
    assert.equal(ancestor.matchedSelector, '#restartPluginBtn');
    assert.equal(ancestor.templateLocation, 'tools/design-reviewer/ui/template.html:2');

    // Utility-class skipping ('btn' skipped in favor of 'custom-pill')
    const classMatch = resolver.resolvePluginTarget({
      domId: null,
      selector: 'div.btn.custom-pill',
      classes: ['btn', 'custom-pill'],
    });
    assert.equal(classMatch.matchedSelector, '.custom-pill');
    assert.equal(classMatch.templateLocation, 'tools/design-reviewer/ui/template.html:5');
    assert.deepEqual(classMatch.cssLocations, ['tools/design-reviewer/ui/styles.css:3']);
    assert.deepEqual(classMatch.jsLocations, ['tools/design-reviewer/ui/plugin-restart.js:2']);

    // Cache invalidation picks up new DOM IDs
    fs.appendFileSync(templatePath, '\n<button id="lateBtn">Late</button>\n', 'utf8');
    resolver.invalidateCache();
    const late = resolver.resolvePluginTarget({ domId: 'lateBtn' });
    assert.equal(late.matchedSelector, '#lateBtn');
    assert.equal(late.templateLocation, 'tools/design-reviewer/ui/template.html:7');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('resolvePluginTarget excludes plugin-inspector.js for non-inspector UI elements and keeps it for inspector targets', () => {
  const resolver = createSourceResolver();

  const tm = resolver.resolvePluginTarget({
    domId: 'timeMachineStrip',
    selector: '#timeMachineStrip',
    panel: 'Plugin · Time-Machine',
  });
  assert.match(tm.templateLocation, /^tools\/design-reviewer\/ui\/template\.html:\d+$/);
  assert.equal(tm.jsLocations.some((l) => l.includes('plugin-inspector.js')), false);
  assert.equal(tm.relatedFiles.includes('tools/design-reviewer/ui/plugin-inspector.js'), false);

  const stage = resolver.resolvePluginTarget({
    domId: 'screenFrame',
    selector: '#screenFrame',
    panel: 'Plugin · Stage',
  });
  assert.ok(stage.jsLocations.some((l) => l.startsWith('tools/design-reviewer/ui/viewport.js:')));
  assert.equal(stage.jsLocations.some((l) => l.includes('plugin-inspector.js')), false);

  const inspectorBox = resolver.resolvePluginTarget({
    domId: 'pluginSelectedBox',
    selector: '#pluginSelectedBox',
    panel: 'Plugin Inspector',
  });
  assert.ok(inspectorBox.jsLocations.some((l) => l.startsWith('tools/design-reviewer/ui/plugin-inspector.js:')));
});

test('ALL_ROUTES sweep resolves all 33 routes cleanly with living docs, Settings* aliases, and active ADRs', () => {
  const resolver = createSourceResolver();
  assert.equal(ALL_ROUTES.length, 33);

  for (const entry of ALL_ROUTES) {
    const resolved = resolver.resolveRoute(entry.id);
    assert.ok(resolved.module, `expected module for ${entry.id}`);
    assert.ok(resolved.screenFiles.length > 0, `expected screenFiles for ${entry.id}`);
    assert.ok(resolved.docRefs.length > 0, `expected docRefs for ${entry.id}`);
    assert.equal(
      resolved.docRefs.some((ref) => /^docs\/(?:v1\b|archive\/)/i.test(ref)),
      false,
      `unexpected v1/archived doc ref on ${entry.id}: ${resolved.docRefs.join('; ')}`,
    );
  }

  const settingsUnits = resolver.resolveRoute('SettingsUnits');
  assert.equal(settingsUnits.route, 'SettingsUnits');
  assert.equal(settingsUnits.module, ':feature:settings');
  assert.ok(settingsUnits.screenFiles.some((f) => f.endsWith('SettingsScreen.kt')));
  assert.ok(settingsUnits.docRefs.some((r) => r.includes('docs/UI_CONTRACTS.md#L')));

  const activeWorkout = resolver.resolveRoute('ActiveWorkout');
  assert.ok(activeWorkout.docRefs.some((r) => r.includes('docs/UI_CONTRACTS.md#L')));
  assert.ok(activeWorkout.docRefs.some((r) => r.includes('docs/DECISIONS.md#L') && r.includes('ADR-016')));
  assert.ok(activeWorkout.docRefs.some((r) => r.includes('docs/DECISIONS.md#L') && r.includes('ADR-017')));
  assert.ok(activeWorkout.docRefs.some((r) => r.includes('design-prototype/DESIGN_TOKENS.md')));
  assert.equal(
    activeWorkout.docRefs.some((r) => /\(ADR-014\b/.test(r)),
    false,
  );

  const branchesHub = resolver.resolveRoute('BranchesHub');
  assert.equal(
    branchesHub.docRefs.some((r) => r.includes('Today Landing Hub')),
    false,
  );
});
