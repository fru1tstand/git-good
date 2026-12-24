import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {
  createSourceResolver,
  indexTestTagsInDir,
  parseCodebaseMap,
  parsePrototypeIndex,
} from './source-resolver.mjs';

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

test('createSourceResolver resolves exact, dynamic-prefix, and ancestor testTags plus scoped UI docs', () => {
  const resolver = createSourceResolver();

  const todayRoute = resolver.resolveRoute('gg_route:TodayHub');
  assert.equal(todayRoute.route, 'TodayHub');
  assert.match(todayRoute.prototypeRef, /TodayHubView/);
  assert.ok(todayRoute.docRefs.some((r) => r.includes('docs/v1 UI_DESIGN_HANDOFF.md#L')));
  assert.equal(
    todayRoute.docRefs.some((r) => r.includes('API_CONTRACTS')),
    false,
  );

  // Dynamic prefix testTag in :feature:branches
  const dyn = resolver.resolveTarget({
    routeName: 'ManualTemplateBuilder',
    testTag: 'template_builder_item_42',
  });
  assert.equal(dyn.sourceMatchKind, 'prefix');
  assert.match(dyn.sourceLocation, /TemplateBuilderItemCard\.kt:\d+$/);

  // Ancestor fallback when clicked leaf has no explicit testTag
  const anc = resolver.resolveTarget({
    routeName: 'ManualTemplateBuilder',
    testTag: null,
    ancestorTags: ['template_builder_item_99'],
  });
  assert.equal(anc.sourceMatchKind, 'ancestor');
  assert.equal(anc.matchedTag, 'template_builder_item_99');
  assert.match(anc.sourceLocation, /TemplateBuilderItemCard\.kt:\d+$/);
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
