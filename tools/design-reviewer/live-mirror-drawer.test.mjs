import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

import { initFeedbackDrawer } from './ui/feedback-drawer.js';
import { makeFeedbackDrawerHarness } from './live-mirror-test-helpers.mjs';

test('initFeedbackDrawer #drawerLiveCard resyncs when live, returns to live in snapshot mode, and updates status in place', () => {
  const {
    ctx,
    state,
    events,
    getCardBtn,
    getStatusSpan,
  } = makeFeedbackDrawerHarness({
    viewMode: 'snapshot',
    devices: [{ serial: 'FOLD7', model: 'SM_F966Q', state: 'device' }],
    hasOnlineDevice: true,
  });

  initFeedbackDrawer(ctx);
  ctx.renderDrawer();
  assert.ok(getCardBtn());
  assert.equal(getStatusSpan().innerHTML, 'Back to Live ↩');
  getCardBtn().click();
  assert.deepEqual(events, ['enterLiveMode']);

  // Switch to live mode and verify click triggers resync and syncLiveSlotStatus updates in place
  state.viewMode = 'live';
  ctx.renderDrawer();
  const renderedBtnRef = getCardBtn();
  assert.equal(getCardBtn().classList.contains('active'), true);
  assert.match(getStatusSpan().innerHTML, /LIVE/);

  getCardBtn().click();
  assert.deepEqual(events, ['enterLiveMode', ['resync', { reason: 'manual', forceDeviceHub: true }]]);

  state.liveMeta.state = 'resyncing';
  ctx.syncLiveSlotStatus();
  assert.equal(getCardBtn(), renderedBtnRef);
  assert.equal(getCardBtn().classList.contains('resyncing'), true);
  assert.match(getStatusSpan().innerHTML, /RESYNCING…/);

  state.liveMeta.state = 'streaming';
  ctx.syncLiveSlotStatus();
  assert.equal(getCardBtn(), renderedBtnRef);
  assert.equal(getCardBtn().classList.contains('resyncing'), false);
  assert.match(getStatusSpan().innerHTML, /LIVE/);
});

test('initFeedbackDrawer reportMirrorIssue upserts single deduplicated plugin comment and respects delete/clear dismissal', async () => {
  const drawer = makeFeedbackDrawerHarness({ viewMode: 'live', hasOnlineDevice: false });
  drawer.withMockDocument(() => {
    const { ctx, state, toolCalls } = drawer;
    initFeedbackDrawer(ctx);

    // Guarded while dispatching
    state.dispatching = true;
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 0);
    state.dispatching = false;

    // Two reports upsert ONE comment (count ×1 -> ×2) and throttle save_draft_comment
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 1);
    assert.equal(state.comments[0].uid, 'plugin_auto_live_mirror_error');
    assert.equal(state.comments[0].targetScope, 'plugin');
    assert.match(state.comments[0].text, /×2/);
    assert.equal(toolCalls.filter((c) => c.name === 'save_draft_comment').length, 1);

    // Deleting suppresses re-upsert for same signature until resetMirrorIssueDismissal
    ctx.deleteComment('plugin_auto_live_mirror_error');
    assert.equal(state.comments.length, 0);
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 0);

    ctx.resetMirrorIssueDismissal();
    ctx.reportMirrorIssue({ reason: 'device_hub_degraded', backend: 'screenrecord', mode: 'h264', detail: 'Hub timeout' });
    assert.equal(state.comments.length, 1);
  });
});

test('UI DOM contract & legacy HTTP fallback removal check', () => {
  const drDir = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
  const html = fs.readFileSync(path.join(drDir, 'ui', 'template.html'), 'utf8');
  const css = fs.readFileSync(path.join(drDir, 'ui', 'styles.css'), 'utf8');

  assert.equal(html.includes('id="inspectorBar"'), false);
  assert.match(html, /<button[^>]+id="metaLivePill"/);
  assert.match(html, /<div id="hoverBox"[^>]*><span id="hoverBoxLabel"[^>]*><\/span><\/div>/);

  assert.equal(css.includes('.inspector-bar'), false);
  assert.equal(css.includes('.inspector-ancestors'), false);
  assert.equal(css.includes('.live-pill.degraded'), true);
  assert.equal(css.includes('.hover-box-label'), true);

  assert.equal(fs.existsSync(path.join(drDir, 'server.mjs')), false);
  assert.equal(fs.existsSync(path.join(drDir, 'public')), false);
});
