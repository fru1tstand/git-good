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

test('hitTestLayout returns tightest leaf first followed by enclosing testTag containers', () => {
  const parsed = parseLayoutDump(SAMPLE_LAYOUT_WITH_PREAMBLE);
  const hits = hitTestLayout(parsed, 500, 670);
  assert.equal(hits.length, 3);
  assert.equal(hits[0].className, 'TextView');
  assert.equal(hits[0].designId, 'today_start_cta.textview:start-workout');
  assert.equal(hits[1].designId, 'today_start_cta');
  assert.equal(hits[1].testTag, 'today_start_cta');
  assert.equal(hits[2].designId, 'today_hero_card');
});

test('buildFeedbackMarkdown formats anchored comments with testTag, route, bounds, and screenshot path', () => {
  const md = buildFeedbackMarkdown({
    snapshots: [
      {
        id: 'snap_1',
        activeRoute: 'TodayHub',
        deviceModel: 'SM F966Q',
        screenSize: { width: 1080, height: 2520 },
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
  });

  assert.match(md, /\[ID: `today_start_cta`\]/);
  assert.match(md, /Compose testTag:\*\* `today_start_cta`/);
  assert.match(md, /Ancestor testTags:\*\* `today_hero_card`/);
  assert.match(md, /\.design-review\/snapshots\/snap_1\.annotated\.png/);
  assert.match(md, /Make this CTA button taller/);
});

test('buildFeedbackJson emits gitgood-feedback/v1 bundle and omits resolved items by default', () => {
  const bundle = buildFeedbackJson({
    snapshots: [
      {
        id: 'snap_1',
        activeRoute: 'TodayHub',
        deviceModel: 'SM F966Q',
        screenSize: { width: 1080, height: 2520 },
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
  });

  assert.equal(bundle.schema, 'gitgood-feedback/v1');
  assert.equal(bundle.items.length, 1);
  assert.equal(bundle.items[0].uid, 'c_open');
  assert.equal(bundle.items[0].route, 'gg_route:TodayHub');
  assert.equal(bundle.items[0].viewport.foldPosture, 'folded');
});
