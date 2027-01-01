import test from 'node:test';
import assert from 'node:assert/strict';

import {
  formatBannerErrorComment,
  initStatusBanner,
  sanitizeToolArgs,
  summarizeErrorDetails,
} from './ui/status-banner.js';

function createMockElement(id, tag = 'div') {
  const attrs = new Map();
  const listeners = new Map();
  const classes = new Set();
  return {
    id,
    tagName: tag.toUpperCase(),
    nodeType: 1,
    isConnected: true,
    textContent: '',
    _className: '',
    set className(val) {
      this._className = String(val || '');
      classes.clear();
      for (const c of this._className.split(/\s+/).filter(Boolean)) classes.add(c);
    },
    get className() {
      return [...classes].join(' ');
    },
    classList: {
      add: (...cls) => cls.forEach((c) => classes.add(c)),
      remove: (...cls) => cls.forEach((c) => classes.delete(c)),
      contains: (c) => classes.has(c),
    },
    setAttribute: (k, v) => attrs.set(k, String(v)),
    getAttribute: (k) => attrs.get(k) ?? null,
    removeAttribute: (k) => attrs.delete(k),
    addEventListener: (type, fn) => {
      if (!listeners.has(type)) listeners.set(type, []);
      listeners.get(type).push(fn);
    },
    dispatch: (type, evt = {}) => {
      for (const fn of listeners.get(type) || []) fn(evt);
    },
  };
}

function createHarness() {
  const banner = createMockElement('statusBanner', 'div');
  const bannerText = createMockElement('statusBannerText', 'span');
  const bannerHint = createMockElement('statusBannerCommentHint', 'span');
  const bannerClose = createMockElement('statusBannerClose', 'button');
  const triggerBtn = createMockElement('tmImportWorkoutsBtn', 'button');
  const saveProjectBtn = createMockElement('projectSaveBtn', 'button');

  const addedComments = [];
  const toasts = [];
  const metaCalls = [];
  const ctx = {
    state: {
      viewMode: 'live',
      selectedDevice: 'FOLD7',
      selectedRoute: 'TodayHub',
      devices: [{ serial: 'FOLD7', model: 'SM_F966Q', state: 'device' }],
      liveMeta: { backend: 'device-hub', mode: 'h264', state: 'streaming' },
      lastTimeMachine: { pinnedClockDate: '2026-10-14' },
      dispatch: { sidecar: { alive: true }, prefs: { selectedModelId: 'gemini-4-hydrogen-high' } },
      pluginStatus: { serverBootId: 'abcd1234' },
    },
    el: {
      statusBanner: banner,
      statusBannerText: bannerText,
      statusBannerCommentHint: bannerHint,
      statusBannerClose: bannerClose,
    },
    showToast: (msg, kind) => toasts.push({ msg, kind }),
    buildPluginTargetMeta: (node) => {
      metaCalls.push(node?.id || null);
      const id = node?.id || 'statusBanner';
      return {
        designId: `plugin:#${id}`,
        testTag: `#${id}`,
        ancestorTags: ['#appShell'],
        component: (node?.tagName || 'DIV').toLowerCase(),
        label: id,
        bounds: { left: 10, top: 20, right: 110, bottom: 50, width: 100, height: 30 },
        routeName: id === 'tmImportWorkoutsBtn' ? 'Plugin · Time-Machine' : 'Plugin · Status Banner',
        pluginMeta: { selector: `#${id}`, domId: id, domTag: 'button', panel: 'Plugin · Time-Machine' },
      };
    },
    addPluginComment: async (comment) => {
      addedComments.push(comment);
      return comment;
    },
  };

  initStatusBanner(ctx);
  return { ctx, banner, bannerText, bannerHint, bannerClose, triggerBtn, saveProjectBtn, addedComments, toasts, metaCalls };
}

test('sanitizeToolArgs redacts sensitive fields, truncates long strings, and caps payload size', () => {
  assert.equal(sanitizeToolArgs(null), null);
  assert.equal(sanitizeToolArgs({}), null);

  const sanitized = sanitizeToolArgs({
    backupName: 'workout.fitnotes',
    imageDataUrl: 'data:image/png;base64,SECRET_BASE64',
    annotatedPngs: { snap1: 'data:image/png;base64,ABC' },
    prompt: 'VERY_LONG_PROMPT',
    token: 'tok-123',
    csrf: 'csrf-456',
    secret: 'top-secret',
    longText: 'x'.repeat(200),
  });
  assert.ok(sanitized);
  assert.equal(sanitized.includes('SECRET_BASE64'), false);
  assert.equal(sanitized.includes('VERY_LONG_PROMPT'), false);
  assert.equal(sanitized.includes('tok-123'), false);
  assert.equal(sanitized.includes('csrf-456'), false);
  assert.equal(sanitized.includes('top-secret'), false);
  assert.match(sanitized, /\[redacted len=\d+\]|\[redacted\]/);
  assert.ok(sanitized.length <= 300);

  const longOnly = sanitizeToolArgs({ longText: 'x'.repeat(200) });
  assert.match(longOnly, /\[len=200\]/);
  assert.equal(longOnly.includes('x'.repeat(150)), false);

  assert.equal(summarizeErrorDetails('   '), null);
  assert.equal(summarizeErrorDetails('short detail'), 'short detail');
});

test('status-banner shows Click to add comment on error and 1-click queues PLUGIN comment with rich context & trigger attribution', async () => {
  const { ctx, banner, bannerText, bannerHint, triggerBtn, addedComments, toasts, metaCalls } = createHarness();

  ctx.recordToolError({
    tool: 'import_fitnotes_workouts',
    args: { backupName: 'demo.fitnotes', workoutCount: 30, token: 'secret-tok' },
    code: 'IMPORT_FAILED',
    details: { missingPath: '/sdcard/Android/data/me.fru1t.gitgood/files/sim/gg_fitnotes_import.fitnotes' },
    message: 'FitNotes backup not found',
  });

  ctx.showBanner('Import FitNotes failed: FitNotes backup not found', 'error', {
    action: 'Import FitNotes',
    triggerEl: triggerBtn,
  });

  assert.equal(bannerText.textContent, 'Import FitNotes failed: FitNotes backup not found');
  assert.equal(banner.classList.contains('commentable'), true);
  assert.equal(banner.getAttribute('tabindex'), '0');
  assert.equal(bannerHint.textContent, 'Click to add comment');
  assert.equal(bannerHint.classList.contains('hidden'), false);

  banner.dispatch('click');
  await new Promise((r) => setTimeout(r, 10));

  assert.equal(addedComments.length, 1);
  assert.equal(metaCalls[0], 'tmImportWorkoutsBtn');
  const comment = addedComments[0];
  assert.equal(comment.targetScope, 'plugin');
  assert.equal(comment.designId, 'plugin:#tmImportWorkoutsBtn');
  assert.equal(comment.routeName, 'Plugin · Time-Machine');
  assert.match(comment.text, /^\[Plugin Error\] Import FitNotes failed: FitNotes backup not found/);
  assert.match(comment.text, /Action \/ Tool: Import FitNotes \/ import_fitnotes_workouts \(code=IMPORT_FAILED\)/);
  assert.match(comment.text, /"workoutCount":30/);
  assert.equal(comment.text.includes('secret-tok'), false);
  assert.match(comment.text, /Device: SM_F966Q \(FOLD7, online\)/);
  assert.match(comment.text, /view=live · mirror=device-hub\/h264\/streaming · route=TodayHub · clock=pinned:2026-10-14 · sidecar=on · model=gemini-4-hydrogen-high · layout=\w+ · boot=abcd1234/);
  assert.equal(bannerHint.textContent, 'Added to feedback ✓');
  assert.equal(bannerHint.classList.contains('added'), true);
  assert.equal(banner.classList.contains('commentable'), false);
  assert.equal(toasts[0].kind, 'ok');

  // Repeat click on same banner is ignored; Enter/Space on a fresh error re-enables and submits
  banner.dispatch('click');
  await new Promise((r) => setTimeout(r, 10));
  assert.equal(addedComments.length, 1);

  ctx.showBanner('Fresh error without trigger', 'error');
  assert.equal(bannerHint.textContent, 'Click to add comment');
  let prevented = false;
  banner.dispatch('keydown', { key: 'Enter', preventDefault: () => { prevented = true; } });
  await new Promise((r) => setTimeout(r, 10));
  assert.equal(prevented, true);
  assert.equal(addedComments.length, 2);
  assert.equal(addedComments[1].designId, 'plugin:#statusBanner');
});

test('status-banner prevents unrelated lastToolError false attribution and hides hint on ok banners', async () => {
  const { ctx, banner, bannerHint, saveProjectBtn, addedComments } = createHarness();

  ctx.recordToolError({
    tool: 'deploy_debug',
    args: { device: 'FOLD7' },
    code: 'BUILD_FAILED',
    message: 'Gradle daemon exited',
  });

  // Pure client validation error 100ms later must NOT inherit deploy_debug tool/args
  ctx.showBanner('Enter a Project UUID to save or rename.', 'error', {
    action: 'Save Project',
    triggerEl: saveProjectBtn,
  });

  banner.dispatch('click');
  await new Promise((r) => setTimeout(r, 10));
  assert.equal(addedComments.length, 1);
  assert.match(addedComments[0].text, /Action \/ Tool: Save Project\n/);
  assert.equal(addedComments[0].text.includes('deploy_debug'), false);
  assert.equal(addedComments[0].text.includes('BUILD_FAILED'), false);

  // Non-error banner clears commentable state and hides hint
  ctx.showBanner('Completed successfully', 'ok');
  assert.equal(banner.classList.contains('commentable'), false);
  assert.equal(banner.getAttribute('tabindex'), null);
  assert.equal(bannerHint.classList.contains('hidden'), true);
  banner.dispatch('click');
  await new Promise((r) => setTimeout(r, 10));
  assert.equal(addedComments.length, 1);

  // Direct formatter sanity check
  const formatted = formatBannerErrorComment({ message: 'Test', action: 'Act' });
  assert.match(formatted, /\[Plugin Error\] Test/);
});
