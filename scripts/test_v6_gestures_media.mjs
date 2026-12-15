import fs from 'node:fs';

const html = fs.readFileSync('app/src/main/assets/web/index.html', 'utf8');

let passed = 0;
let failed = 0;
function check(name, fn) {
  try {
    fn();
    console.log(`  [PASS] ${name}`);
    passed++;
  } catch (err) {
    console.log(`  [FAIL] ${name}\n         -> ${err.message}`);
    failed++;
  }
}
function assert(cond, msg) {
  if (!cond) throw new Error(msg);
}

console.log('=== V6 TDD Verification Suite ===\n');

// ---------------------------------------------------------------------------
// ITEM 1: Interactive Swipe Back Gesture + Settings Toggle
// ---------------------------------------------------------------------------
console.log('[Item 1] Interactive Swipe Back Gesture');
check('Settings modal has #swipeBackToggle with AR/EN labels', () => {
  assert(html.includes('id="swipeBackToggle"'), 'Missing #swipeBackToggle in #settingsModal');
  assert(html.includes('swipeBack'), 'Missing swipeBack setting in state.settings');
});
check('initInteractiveSwipeBack() exists with RTL/LTR edge math & spring-back/commit', () => {
  assert(html.includes('function initInteractiveSwipeBack('), 'Missing initInteractiveSwipeBack()');
  assert(html.includes('function computeSwipeBackState('), 'Missing pure testable computeSwipeBackState()');
  // Execute the actual computeSwipeBackState function extracted from index.html
  const m = html.match(/function computeSwipeBackState\([\s\S]*?\n\}/);
  assert(m, 'Could not extract computeSwipeBackState');
  const fn = new Function(`${m[0]}; return computeSwipeBackState;`)();
  // LTR: edge at left (startX=18), swipe right dx=+140 on 360px screen -> progress 140/360 = 0.388 >= 0.32 -> commit
  const ltrCommit = fn({ startX: 18, dx: 140, width: 360, isRtl: false, velocity: 0.2 });
  assert(ltrCommit.validEdge && ltrCommit.progress > 0.32 && ltrCommit.shouldCommit === true, `LTR commit failed: ${JSON.stringify(ltrCommit)}`);
  assert(ltrCommit.chatTranslateX === 140, `LTR chatTranslateX expected 140, got ${ltrCommit.chatTranslateX}`);
  // LTR: small drag dx=+40 -> spring back (shouldCommit=false)
  const ltrSpring = fn({ startX: 18, dx: 40, width: 360, isRtl: false, velocity: 0.05 });
  assert(ltrSpring.validEdge && ltrSpring.shouldCommit === false, `LTR spring-back failed: ${JSON.stringify(ltrSpring)}`);
  // RTL: edge at right (startX=345 on 360px), swipe left dx=-140 -> commit
  const rtlCommit = fn({ startX: 345, dx: -140, width: 360, isRtl: true, velocity: 0.2 });
  assert(rtlCommit.validEdge && rtlCommit.progress > 0.32 && rtlCommit.shouldCommit === true, `RTL commit failed: ${JSON.stringify(rtlCommit)}`);
  assert(rtlCommit.chatTranslateX === -140, `RTL chatTranslateX expected -140, got ${rtlCommit.chatTranslateX}`);
  // Non-edge start (center of screen startX=180) -> invalidEdge
  const center = fn({ startX: 180, dx: 140, width: 360, isRtl: false, velocity: 0.5 });
  assert(center.validEdge === false, `Center swipe should not trigger swipe-back: ${JSON.stringify(center)}`);
});

// ---------------------------------------------------------------------------
// ITEM 2: Unified Swipe-to-Reply (RTL + LTR)
// ---------------------------------------------------------------------------
console.log('\n[Item 2] Unified Swipe-to-Reply (RTL & LTR)');
check('Swipe-to-Reply uses unified direction helper working for both RTL and LTR', () => {
  const m = html.match(/function computeSwipeReply\([\s\S]*?\n\}/);
  assert(m, 'Missing unified computeSwipeReply() helper (currently hardcoded g.isSent ? g.dx : -g.dx)');
  const fn = new Function(`${m[0]}; return computeSwipeReply;`)();
  // RTL Arabic: sent is on LEFT -> swipe RIGHT (+70) triggers reply
  const rtlSent = fn({ isSent: true, isRtl: true, dx: 70 });
  assert(rtlSent.directed === 70 && rtlSent.visualDx === 70 && rtlSent.willReply === true, `RTL sent failed: ${JSON.stringify(rtlSent)}`);
  // RTL Arabic: received is on RIGHT -> swipe LEFT (-70) triggers reply
  const rtlRecv = fn({ isSent: false, isRtl: true, dx: -70 });
  assert(rtlRecv.directed === 70 && rtlRecv.visualDx === -70 && rtlRecv.willReply === true, `RTL recv failed: ${JSON.stringify(rtlRecv)}`);
  // LTR English: sent is on RIGHT -> swipe LEFT (-70) triggers reply
  const ltrSent = fn({ isSent: true, isRtl: false, dx: -70 });
  assert(ltrSent.directed === 70 && ltrSent.visualDx === -70 && ltrSent.willReply === true, `LTR sent failed: ${JSON.stringify(ltrSent)}`);
  // LTR English: received is on LEFT -> swipe RIGHT (+70) triggers reply
  const ltrRecv = fn({ isSent: false, isRtl: false, dx: 70 });
  assert(ltrRecv.directed === 70 && ltrRecv.visualDx === 70 && ltrRecv.willReply === true, `LTR recv failed: ${JSON.stringify(ltrRecv)}`);
  // Outward swipe must not trigger (directed <= 0 -> limited 0)
  const ltrSentWrong = fn({ isSent: true, isRtl: false, dx: 70 });
  assert(ltrSentWrong.directed < 0 && ltrSentWrong.limited === 0 && ltrSentWrong.willReply === false, `LTR sent outward should not trigger: ${JSON.stringify(ltrSentWrong)}`);
});
check('.swipe-reply-hint CSS uses logical inset-inline-end/start (not hardcoded left/right)', () => {
  assert(!html.includes('.msg.sent .swipe-reply-hint { left: -42px; }'), 'Hardcoded physical left:-42px breaks LTR');
  assert(!html.includes('.msg.received .swipe-reply-hint { right: -42px; }'), 'Hardcoded physical right:-42px breaks LTR');
  assert(html.includes('.msg.sent .swipe-reply-hint { inset-inline-end: -42px; }'), 'Missing logical inset-inline-end for .msg.sent');
  assert(html.includes('.msg.received .swipe-reply-hint { inset-inline-start: -42px; }'), 'Missing logical inset-inline-start for .msg.received');
});

// ---------------------------------------------------------------------------
// ITEM 3: Long-press on Images opens Context Menu (Reactions/Delete/Reply)
// ---------------------------------------------------------------------------
console.log('\n[Item 3] Image Long-Press Context Menu');
check('contextmenu handler does NOT block .msg-image', () => {
  assert(!html.includes("if (e.target.closest('.msg-image')) return;"), 'Found early return blocking contextmenu on .msg-image!');
});
check('Long-press contextTimer sets suppressNextClick=true so finger-lift on image does not open #imageViewer', () => {
  const idx = html.indexOf('g.contextTimer = setTimeout(');
  assert(idx !== -1, 'contextTimer not found');
  const snippet = html.slice(idx, idx + 450);
  assert(snippet.includes('suppressNextClick = true'), 'contextTimer does not set suppressNextClick = true before showMsgContextMenu');
});
check('.msg-image img disables native callout/drag so Android WebView does not cancel pointer hold', () => {
  assert(html.includes('-webkit-user-drag: none'), 'Missing -webkit-user-drag: none on .msg-image img');
  assert(html.includes('draggable="false"'), 'Missing draggable="false" on rendered .msg-image <img>');
});

// ---------------------------------------------------------------------------
// ITEM 4: Screen Off/On Preserves #imageViewer & Zoom/Pan State
// ---------------------------------------------------------------------------
console.log('\n[Item 4] Image Viewer Lifecycle Across Screen Off/On');
check('cleanupTransientUI preserves active normal #imageViewer when called with preserveImageViewer', () => {
  const idx = html.indexOf('function cleanupTransientUI(');
  assert(idx !== -1, 'cleanupTransientUI not found');
  const snippet = html.slice(idx, idx + 650);
  assert(snippet.includes('preserveImageViewer'), 'cleanupTransientUI unconditionally closes #imageViewer on every openChatOnMobile/onInitialData!');
});
check('onInitialData preserves normal #imageViewer & zoom state on ON_RESUME (same conversation)', () => {
  const idx = html.lastIndexOf('if (data.forceOpenConversationId)');
  assert(idx !== -1, 'onInitialData forceOpenConversationId branch not found');
  const snippet = html.slice(idx, idx + 350);
  assert(snippet.includes('preserveImageViewer'), 'onInitialData calls openChatOnMobile() without preserving active normal #imageViewer!');
});


check('Runtime simulation: normal image viewer + zoom survives ON_RESUME, while View-Once still closes', () => {
  const m = html.match(/function cleanupTransientUI\(opts\) \{[\s\S]*?\n    \}/);
  assert(m, 'Could not extract cleanupTransientUI');
  let closedCount = 0;
  let zoomScale = 2.8, zoomTx = 45, zoomTy = -30;
  let viewerActive = true;
  const mockWin = {
    _activeViewOnceId: null,
    resetMessageGestures: () => {},
    closeImageViewer: () => { closedCount++; viewerActive = false; zoomScale = 1; zoomTx = 0; zoomTy = 0; },
  };
  const mockUiState = { longPressTimer: null };
  const mock$ = (sel) => sel === '#imageViewer' ? { classList: { contains: () => viewerActive, remove: () => { viewerActive = false; } } } : null;
  const mock$$ = () => [];
  const fn = new Function('window', 'uiState', '$', '$$', 'hideContextMenu', `${m[0]}; return cleanupTransientUI;`)(
    mockWin, mockUiState, mock$, mock$$, () => {}
  );
  // 1) Normal image open + zoomed -> ON_RESUME same conv calls cleanupTransientUI({ preserveImageViewer: true })
  fn({ preserveImageViewer: true });
  assert(viewerActive === true && closedCount === 0 && zoomScale === 2.8 && zoomTx === 45 && zoomTy === -30,
    `Normal viewer should stay open & zoomed! active=${viewerActive}, closed=${closedCount}, scale=${zoomScale}`);
  // 2) View-Once image active -> even if preserveImageViewer: true is passed, MUST still close (security!)
  mockWin._activeViewOnceId = 'vo-msg-1';
  fn({ preserveImageViewer: true });
  assert(viewerActive === false && closedCount === 1 && zoomScale === 1,
    `View-Once image MUST close on cleanup! active=${viewerActive}, closed=${closedCount}`);
});

console.log(`\nSummary: ${passed} passed, ${failed} failed`);
process.exit(failed > 0 ? 1 : 0);
