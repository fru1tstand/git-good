import test from 'node:test';
import assert from 'node:assert/strict';
import {
  parseBounds,
  parseLayoutDump,
  hitTestLayout,
  buildFeedbackMarkdown,
  buildFeedbackJson,
} from './layout-parser.mjs';

const SAMPLE_LAYOUT_WITH_PREAMBLE = `Installing layout instrumentation server...
[
  {
    "window-title": "",
    "package": "com.android.systemui",
    "type": "SYSTEM",
    "active": false,
    "focused": false,
    "layer": 0,
    "bounds": "[0,0][1080,2520]",
    "content": [
      {
        "class": "android.widget.FrameLayout",
        "resource-id": "com.android.systemui:id/status_bar",
        "bounds": "[0,0][1080,100]"
      }
    ]
  },
  {
    "window-title": "Git Good",
    "package": "me.fru1t.gitgood",
    "type": "APPLICATION",
    "active": true,
    "focused": true,
    "layer": 1,
    "bounds": "[0,0][1080,2520]",
    "content": [
      {
        "class": "android.view.View",
        "resource-id": "gg_route:TodayHub",
        "bounds": "[0,0][1080,2520]",
        "children": [
          {
            "class": "android.view.View",
            "resource-id": "today_hero_card",
            "bounds": "[48,300][1032,760]",
            "children": [
              {
                "class": "android.widget.Button",
                "resource-id": "today_start_cta",
                "text": "START WORKOUT",
                "interactions": ["clickable"],
                "bounds": "[80,620][1000,720]",
                "children": [
                  {
                    "class": "android.widget.TextView",
                    "text": "START WORKOUT",
                    "bounds": "[380,645][700,695]"
                  }
                ]
              }
            ]
          }
        ]
      }
    ]
  }
]`;

test('parseBounds parses standard Android bounds strings', () => {
  assert.deepEqual(parseBounds('[48,300][1032,760]'), {
    left: 48,
    top: 300,
    right: 1032,
    bottom: 760,
    width: 984,
    height: 460,
    area: 984 * 460,
  });
  assert.equal(parseBounds('invalid'), null);
});

test('parseLayoutDump strips preamble, picks Git Good window, extracts route & ancestor testTags', () => {
  const parsed = parseLayoutDump(SAMPLE_LAYOUT_WITH_PREAMBLE);
  assert.equal(parsed.activeRoute, 'TodayHub');
  assert.equal(parsed.activePackage, 'me.fru1t.gitgood');
  assert.deepEqual(parsed.screenSize, { width: 1080, height: 2520 });

  // Route root is extracted and excluded from clickable leaf nodes
  assert.equal(parsed.nodes.some((n) => n.resourceId === 'gg_route:TodayHub'), false);
  // System UI window is ignored when Git Good window is present
  assert.equal(parsed.nodes.some((n) => n.windowPackage === 'com.android.systemui'), false);

  const labelNode = parsed.nodes.find((n) => n.className === 'TextView');
  assert.ok(labelNode);
  assert.deepEqual(labelNode.ancestorTags, ['today_start_cta', 'today_hero_card']);
});

test('hitTestLayout promotes enclosing tagged control over untagged inner TextView while keeping leaf in chips', () => {
  const parsed = parseLayoutDump(SAMPLE_LAYOUT_WITH_PREAMBLE);
  const hits = hitTestLayout(parsed, 500, 670);
  assert.equal(hits.length, 3);
  assert.equal(hits[0].designId, 'today_start_cta');
  assert.equal(hits[0].testTag, 'today_start_cta');
  assert.equal(hits[1].className, 'TextView');
  assert.equal(hits[1].designId, 'today_start_cta.textview:start-workout');
  assert.equal(hits[2].designId, 'today_hero_card');
});

test('parseLayoutDump extracts Time-Machine debugState and hitTestLayout demotes debug_overlay_* nodes', () => {
  const dumpWithDebugOverlay = [
    {
      package: 'me.fru1t.gitgood',
      type: 'APPLICATION',
      layer: 1,
      bounds: '[0,0][1080,2520]',
      content: [
        {
          class: 'android.view.View',
          'resource-id': 'gg_route:ActiveWorkout',
          bounds: '[0,0][1080,2520]',
          children: [
            {
              class: 'android.widget.Button',
              'resource-id': 'workout_finish_btn',
              text: 'FINISH',
              bounds: '[700,100][1040,220]',
            },
            {
              class: 'android.view.View',
              'resource-id': 'debug_overlay_pill',
              bounds: '[720,120][1020,200]',
              children: [
                {
                  class: 'android.widget.TextView',
                  text: 'TM 2026-10-14 · 12 left',
                  bounds: '[730,130][1010,190]',
                },
              ],
            },
          ],
        },
      ],
    },
  ];

  const parsed = parseLayoutDump(dumpWithDebugOverlay);
  assert.deepEqual(parsed.debugState, {
    pinnedClockDate: '2026-10-14',
    queueRemaining: 12,
    overlayText: 'TM 2026-10-14 · 12 left',
  });

  // Clicking where debug overlay overlaps an app button still targets the app button first
  const hits = hitTestLayout(parsed, 850, 160);
  assert.equal(hits[0].designId, 'workout_finish_btn');
});

test('buildFeedbackMarkdown groups by snapshot and includes resolved source/prototype/doc pointers', () => {
  const resolveTarget = () => ({
    title: 'Today Hub',
    module: ':feature:today',
    screenFiles: ['feature/today/.../TodayHubScreen.kt', 'feature/today/.../TodayHubViewModel.kt'],
    previewsFiles: ['feature/today/.../TodayHubPreviews.kt'],
    prototypeRef: 'design-prototype/index.html#L6351-L7230 (TodayHubView)',
    docRefs: ['docs/UI_CONTRACTS.md#L28-L35 (Group A — :feature:today (Views 1–4))'],
    sourceLocation: 'feature/today/.../TodayHubComponents.kt:112',
    sourceMatchKind: 'exact',
    matchedTag: 'today_start_cta',
  });

  const md = buildFeedbackMarkdown(
    {
      snapshots: [
        {
          id: 'snap_1',
          activeRoute: 'TodayHub',
          deviceModel: 'SM F966Q',
          screenSize: { width: 1080, height: 2520 },
          density: 2.75,
          debugState: { pinnedClockDate: '2026-10-14', queueRemaining: 8 },
          imageRelPath: '.design-review/snapshots/snap_1.png',
          annotatedImageRelPath: '.design-review/snapshots/snap_1.annotated.png',
        },
      ],
      comments: [
        {
          uid: 'c_1',
          snapshotId: 'snap_1',
          routeName: 'TodayHub',
          designId: 'today_start_cta',
          testTag: 'today_start_cta',
          ancestorTags: ['today_hero_card'],
          component: 'Button [today_start_cta]',
          label: 'Button: "START WORKOUT"',
          textSnippet: 'START WORKOUT',
          bounds: { left: 80, top: 620, right: 1000, bottom: 720, width: 920, height: 100 },
          text: 'Make this CTA button taller and add a subtle emerald glow.',
        },
      ],
    },
    { resolveTarget },
  );

  assert.match(md, /#### Screen: `TodayHub — Today Hub`/);
  assert.match(md, /Time-Machine State:\*\* `2026-10-14` · 8 sets remaining/);
  assert.match(md, /Screen Files:\*\* `:feature:today`/);
  assert.match(md, /Previews:\*\* `feature\/today\/\.\.\.\/TodayHubPreviews\.kt`/);
  assert.match(md, /Prototype:\*\* `design-prototype\/index\.html#L6351-L7230/);
  assert.match(md, /Correlated Specs:\*\* `docs\/UI_CONTRACTS\.md#L28-L35/);
  assert.match(md, /\[ID: `today_start_cta`\]/);
  assert.match(md, /Source:\*\* `feature\/today\/\.\.\.\/TodayHubComponents\.kt:112`/);
  assert.match(md, /Compose testTag:\*\* `today_start_cta`/);
  assert.match(md, /Ancestor testTags:\*\* `today_hero_card`/);
  assert.match(md, /\.design-review\/snapshots\/snap_1\.annotated\.png/);
  assert.match(md, /Make this CTA button taller/);
});

test('buildFeedbackJson emits gitgood-feedback/v1 bundle with resolved sourceLocation, debugState, and omits resolved items', () => {
  const bundle = buildFeedbackJson(
    {
      snapshots: [
        {
          id: 'snap_1',
          activeRoute: 'TodayHub',
          deviceModel: 'SM F966Q',
          screenSize: { width: 1080, height: 2520 },
          density: 3.0,
          debugState: { pinnedClockDate: '2026-10-14', queueRemaining: 5 },
          annotatedImageRelPath: '.design-review/snapshots/snap_1.annotated.png',
        },
      ],
      comments: [
        {
          uid: 'c_open',
          snapshotId: 'snap_1',
          routeName: 'TodayHub',
          designId: 'today_start_cta',
          testTag: 'today_start_cta',
          text: 'Increase padding.',
        },
        {
          uid: 'c_done',
          snapshotId: 'snap_1',
          routeName: 'TodayHub',
          designId: 'today_header',
          testTag: 'today_header',
          text: 'Already fixed.',
          resolved: true,
        },
      ],
    },
    {
      resolveTarget: () => ({
        module: ':feature:today',
        screenFiles: ['feature/today/.../TodayHubScreen.kt'],
        previewsFiles: [],
        prototypeRef: 'design-prototype/index.html#L6351-L7230 (TodayHubView)',
        docRefs: ['docs/UI_CONTRACTS.md#L28-L35'],
        sourceLocation: 'feature/today/.../TodayHubScreen.kt:99',
        sourceMatchKind: 'exact',
      }),
    },
  );

  assert.equal(bundle.schema, 'gitgood-feedback/v1');
  assert.equal(bundle.items.length, 1);
  assert.equal(bundle.items[0].uid, 'c_open');
  assert.equal(bundle.items[0].route, 'gg_route:TodayHub');
  assert.equal(bundle.items[0].viewport.foldPosture, 'folded');
  assert.equal(bundle.items[0].viewport.density, 3);
  assert.equal(bundle.items[0].viewport.widthDp, 360);
  assert.equal(bundle.items[0].stateSnapshot.pinnedClockDate, '2026-10-14');
  assert.equal(bundle.items[0].stateSnapshot.queueRemaining, 5);
  assert.equal(bundle.items[0].sourceLocation, 'feature/today/.../TodayHubScreen.kt:99');
  assert.equal(bundle.items[0].module, ':feature:today');
});

test('buildFeedbackJson enriches stateSnapshot by merging stateContext and debugState', () => {
  const bundle = buildFeedbackJson({
    snapshots: [
      {
        id: 'snap_tm',
        activeRoute: 'ActiveWorkout',
        deviceModel: 'SM F966Q',
        screenSize: { width: 1080, height: 2424 },
        stateContext: {
          backupName: 'synthetic.fitnotes',
          pinnedClockDate: '2026-10-14',
          scenario: 'mid_workout_pr',
          route: 'ActiveWorkout',
          uiStateHint: 'Time-Machine Day-T replay',
        },
        debugState: {
          pinnedClockDate: '2026-10-14',
          queueRemaining: 7,
          overlayText: 'TM 2026-10-14 · 7 left',
        },
      },
    ],
    comments: [
      {
        uid: 'c_tm',
        snapshotId: 'snap_tm',
        routeName: 'ActiveWorkout',
        designId: 'workout_complete_box_0',
        testTag: 'workout_complete_box_0',
        text: 'Align checkmark inside box.',
      },
    ],
  });

  assert.equal(bundle.items.length, 1);
  assert.deepEqual(bundle.items[0].stateSnapshot, {
    scenario: 'mid_workout_pr',
    pinnedClockDate: '2026-10-14',
    backupName: 'synthetic.fitnotes',
    route: 'ActiveWorkout',
    uiStateHint: 'Time-Machine Day-T replay',
    queueRemaining: 7,
    debugOverlay: 'TM 2026-10-14 · 7 left',
  });
});

test('parseLayoutDump preserves Activity activeRoute over Dialog window and never falls back to package name', () => {
  const activityPlusDialog = [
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
              text: 'START',
              bounds: '[80,620][1000,720]',
            },
          ],
        },
      ],
    },
    {
      package: 'me.fru1t.gitgood',
      type: 'APPLICATION',
      layer: 2,
      bounds: '[100,800][980,1500]',
      content: [
        {
          class: 'android.widget.FrameLayout',
          bounds: '[100,800][980,1500]',
          children: [
            {
              class: 'android.widget.Button',
              'resource-id': 'dialog_confirm_btn',
              text: 'CONFIRM',
              bounds: '[540,1300][920,1420]',
            },
          ],
        },
      ],
    },
  ];
  const parsedMulti = parseLayoutDump(activityPlusDialog);
  assert.equal(parsedMulti.activeRoute, 'TodayHub');
  assert.equal(parsedMulti.activePackage, 'me.fru1t.gitgood');
  const activityBtn = parsedMulti.nodes.find((n) => n.testTag === 'today_start_cta');
  const dialogBtn = parsedMulti.nodes.find((n) => n.testTag === 'dialog_confirm_btn');
  assert.equal(activityBtn?.inDialogWindow, false);
  assert.equal(dialogBtn?.inDialogWindow, true);

  const standaloneDialogOnly = [
    {
      package: 'me.fru1t.gitgood',
      type: 'APPLICATION',
      layer: 2,
      bounds: '[100,800][980,1500]',
      content: [
        {
          class: 'android.widget.Button',
          'resource-id': 'dialog_confirm_btn',
          text: 'CONFIRM',
          bounds: '[540,1300][920,1420]',
        },
      ],
    },
  ];
  const parsedDialog = parseLayoutDump(standaloneDialogOnly);
  assert.equal(parsedDialog.activeRoute, 'UnknownScreen');
  assert.equal(parsedDialog.activePackage, 'me.fru1t.gitgood');
  assert.equal(parsedDialog.systemUiOnly, false);
  assert.equal(parsedMulti.systemUiOnly, false);

  const systemUiOnlyDump = [
    {
      package: 'com.android.systemui',
      type: 'SYSTEM',
      layer: 10,
      bounds: '[0,0][1080,100]',
      content: [{ class: 'android.widget.FrameLayout', bounds: '[0,0][1080,100]', children: [] }],
    },
  ];
  const parsedSysUi = parseLayoutDump(systemUiOnlyDump);
  assert.equal(parsedSysUi.systemUiOnly, true);
  assert.equal(parsedSysUi.activePackage, 'com.android.systemui');

  const emptyWindowsDump = [
    { package: 'com.android.systemui', type: 'SYSTEM', layer: 10, bounds: '[0,0][1080,100]', content: [] },
  ];
  const parsedEmpty = parseLayoutDump(emptyWindowsDump);
  assert.equal(parsedEmpty.systemUiOnly, false);
  assert.equal(parsedEmpty.activeRoute, 'UnknownScreen');
});
