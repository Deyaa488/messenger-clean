#!/usr/bin/env node
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';

const root = process.cwd();
const read = (rel) => fs.readFileSync(path.join(root, rel), 'utf8');

const indexHtml = read('app/src/main/assets/web/index.html');
const photoCaptureKt = read('app/src/main/java/app/getknit/knit/ui/camera/PhotoCaptureContent.kt');
const settingsStoreKt = read('app/src/main/java/app/getknit/knit/data/settings/SettingsStore.kt');
const knitBridgeKt = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const customMessengerKt = read('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt');
const profileScreenKt = read('app/src/main/java/app/getknit/knit/ui/profile/ProfileScreen.kt');
const profileDetailsKt = read('app/src/main/java/app/getknit/knit/ui/profile/ProfileDetailsScreen.kt');
const profileVmKt = read('app/src/main/java/app/getknit/knit/ui/profile/ProfileViewModel.kt');
const avatarKt = read('app/src/main/java/app/getknit/knit/ui/components/Avatar.kt');
const stringsEn = read('app/src/main/res/values/strings.xml');
const stringsAr = read('app/src/main/res/values-ar/strings.xml');

function extractFunction(src, fnName) {
  const start = src.indexOf(`function ${fnName}(`);
  assert.ok(start !== -1, `Function ${fnName} not found`);
  let pDepth = 0;
  let bodyStart = -1;
  for (let i = src.indexOf('(', start); i < src.length; i++) {
    if (src[i] === '(') pDepth++;
    else if (src[i] === ')') {
      pDepth--;
      if (pDepth === 0) { bodyStart = src.indexOf('{', i); break; }
    }
  }
  assert.ok(bodyStart !== -1, `Body not found for ${fnName}`);
  let depth = 0;
  for (let i = bodyStart; i < src.length; i++) {
    const ch = src[i];
    if (ch === '{') depth++;
    else if (ch === '}') {
      depth--;
      if (depth === 0) return src.slice(start, i + 1);
    }
  }
  throw new Error(`Unbalanced braces for ${fnName}`);
}

const sandbox = { Math, Number, String, Array, Date, Object };
vm.createContext(sandbox);
vm.runInContext(
  `const SWIPE_BACK_EDGE_ZONE = 44;\n` +
  extractFunction(indexHtml, 'computeSwipeBackState') + '\n' +
  extractFunction(indexHtml, 'createSwipeBackController') + '\n' +
  extractFunction(indexHtml, 'createMediaEditorSession') + '\n' +
  extractFunction(indexHtml, 'createVoiceRecordMachine') + '\n',
  sandbox
);

let passed = 0;
function test(name, fn) {
  fn();
  passed++;
  console.log(`  PASS: ${name}`);
}

console.log('=== Phase 7 Verification Suite ===');

// --- PRIORITY 1: Swipe-Back 4-State Machine ---
test('P1.1: Successful LTR swipe-back commit navigates once and resets cleanly', () => {
  const ctrl = sandbox.createSwipeBackController();
  assert.equal(ctrl.state, 'IDLE');
  const down = ctrl.pointerDown({ pointerId: 1, x: 12, y: 200, width: 400, isRtl: false, time: 0 });
  assert.equal(down.accepted, true);
  assert.equal(ctrl.state, 'IDLE');
  const m1 = ctrl.pointerMove({ pointerId: 1, x: 40, y: 202, time: 20 });
  assert.equal(m1.state, 'TRACKING');
  assert.equal(m1.active, true);
  const m2 = ctrl.pointerMove({ pointerId: 1, x: 180, y: 205, time: 60 });
  assert.ok(m2.progress > 0.4);
  const fin = ctrl.finish({ pointerId: 1, commitAllowed: true });
  assert.equal(fin.state, 'COMMITTED');
  assert.equal(fin.outcome, 'commit');
  assert.equal(fin.shouldNavigate, true);
  // Duplicate finish must NOT double-navigate
  const dup = ctrl.finish({ pointerId: 1, commitAllowed: true });
  assert.equal(dup.shouldNavigate, false);
  assert.equal(ctrl.completeTransition(), 'IDLE');
});

test('P1.2: Successful RTL swipe-back commit from right edge', () => {
  const ctrl = sandbox.createSwipeBackController();
  const down = ctrl.pointerDown({ pointerId: 2, x: 388, y: 250, width: 400, isRtl: true, time: 0 });
  assert.equal(down.accepted, true);
  ctrl.pointerMove({ pointerId: 2, x: 350, y: 252, time: 20 });
  assert.equal(ctrl.state, 'TRACKING');
  const m2 = ctrl.pointerMove({ pointerId: 2, x: 220, y: 255, time: 70 });
  assert.ok(m2.chatTranslateX < 0);
  const fin = ctrl.finish({ pointerId: 2, commitAllowed: true });
  assert.equal(fin.outcome, 'commit');
  assert.equal(fin.shouldNavigate, true);
  assert.equal(fin.exitX, -400);
});

test('P1.3: Cancelled swipe-back (insufficient distance & low velocity) never commits', () => {
  const ctrl = sandbox.createSwipeBackController();
  ctrl.pointerDown({ pointerId: 3, x: 10, y: 200, width: 400, isRtl: false, time: 0 });
  ctrl.pointerMove({ pointerId: 3, x: 60, y: 201, time: 300 });
  assert.equal(ctrl.state, 'TRACKING');
  const fin = ctrl.finish({ pointerId: 3, commitAllowed: true });
  assert.equal(fin.state, 'CANCELLED');
  assert.equal(fin.outcome, 'cancel');
  assert.equal(fin.shouldNavigate, false);
  // Verify zero-flash continuously-mounted underlay pattern in index.html (Phase 14 upgrade)
  assert.ok(indexHtml.includes('hideSidebarWithoutFlash'), 'Zero-flash cancel cleanup missing');
  assert.ok(indexHtml.includes('.sidebar.hidden {') && indexHtml.includes('z-index: 5;'), 'Sidebar underlay stacking guard missing');
});

test('P1.4: Fast flick with sufficient velocity & progress commits; tiny flick below minVelocityProgress cancels', () => {
  const ctrl = sandbox.createSwipeBackController();
  // Fast flick with >= 12% progress
  ctrl.pointerDown({ pointerId: 4, x: 8, y: 200, width: 400, isRtl: false, time: 0 });
  ctrl.pointerMove({ pointerId: 4, x: 76, y: 202, time: 40 });
  const finOk = ctrl.finish({ pointerId: 4, commitAllowed: true });
  assert.equal(finOk.outcome, 'commit');
  ctrl.completeTransition();

  // Tiny jitter (< 12% progress) even if fast must cancel
  ctrl.pointerDown({ pointerId: 5, x: 8, y: 200, width: 400, isRtl: false, time: 100 });
  ctrl.pointerMove({ pointerId: 5, x: 30, y: 201, time: 112 });
  const finCancel = ctrl.finish({ pointerId: 5, commitAllowed: true });
  assert.equal(finCancel.outcome, 'cancel');
  assert.equal(finCancel.shouldNavigate, false);
});

test('P1.5: Vertical scroll & wrong-direction swipe from edge are rejected cleanly', () => {
  const ctrl = sandbox.createSwipeBackController();
  ctrl.pointerDown({ pointerId: 6, x: 15, y: 200, width: 400, isRtl: false, time: 0 });
  const vert = ctrl.pointerMove({ pointerId: 6, x: 20, y: 240, time: 25 });
  assert.equal(vert.state, 'CANCELLED');
  assert.equal(vert.active, false);
  assert.equal(vert.reason, 'axis_or_direction');
  ctrl.completeTransition();

  // Wrong horizontal direction in RTL (swiping right instead of left)
  ctrl.pointerDown({ pointerId: 7, x: 380, y: 200, width: 400, isRtl: true, time: 50 });
  const wrongDir = ctrl.pointerMove({ pointerId: 7, x: 396, y: 201, time: 70 });
  assert.equal(wrongDir.state, 'CANCELLED');
  assert.equal(wrongDir.active, false);
});

test('P1.6: Non-edge start and swipe-to-reply conflict are rejected cleanly', () => {
  const ctrl = sandbox.createSwipeBackController();
  const mid = ctrl.pointerDown({ pointerId: 8, x: 180, y: 200, width: 400, isRtl: false, time: 0 });
  assert.equal(mid.accepted, false);
  const blocked = ctrl.pointerDown({ pointerId: 9, x: 10, y: 200, width: 400, isRtl: false, time: 0, blocked: true });
  assert.equal(blocked.accepted, false);
  assert.ok(indexHtml.includes('window._isMessageSwipeActive'), 'Swipe-to-reply conflict guard missing');
  assert.ok(indexHtml.includes('SWIPE_BACK_EDGE_ZONE'), 'Shared edge zone constant missing');
});

test('P1.7: Repeated sequential gestures & lifecycle cancellation leave zero stuck state', () => {
  const ctrl = sandbox.createSwipeBackController();
  // 1) Start + lifecycle abort (e.g. backgrounding app)
  ctrl.pointerDown({ pointerId: 10, x: 10, y: 200, width: 400, isRtl: false, time: 0 });
  ctrl.pointerMove({ pointerId: 10, x: 90, y: 202, time: 30 });
  assert.equal(ctrl.state, 'TRACKING');
  const lc = ctrl.cancelLifecycle();
  assert.equal(lc.wasTracking, true);
  assert.equal(lc.state, 'CANCELLED');
  ctrl.completeTransition();
  assert.equal(ctrl.state, 'IDLE');
  // 2) Next gesture works cleanly
  ctrl.pointerDown({ pointerId: 11, x: 10, y: 200, width: 400, isRtl: false, time: 100 });
  ctrl.pointerMove({ pointerId: 11, x: 180, y: 202, time: 160 });
  const fin = ctrl.finish({ pointerId: 11, commitAllowed: true });
  assert.equal(fin.outcome, 'commit');
  assert.equal(fin.shouldNavigate, true);
  assert.ok(indexHtml.includes('abortActiveGestureImmediately'), 'Lifecycle abort handler missing');
});

// --- PRIORITY 2: Camera 4:3, Tap-to-Focus, Flash, Refined Controls ---
test('P2: Camera uses 4:3 framing, tap-to-focus, hardware-gated flash, and modern shutter ring', () => {
  assert.ok(photoCaptureKt.includes('AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY'), 'Missing 4:3 AspectRatioStrategy');
  assert.ok(photoCaptureKt.includes('.aspectRatio(3f / 4f)'), 'Missing centered 4:3 portrait viewfinder');
  assert.ok(photoCaptureKt.includes('detectTapGestures'), 'Missing tap-to-focus gesture');
  assert.ok(photoCaptureKt.includes('FocusMeteringAction.Builder'), 'Missing FocusMeteringAction');
  assert.ok(photoCaptureKt.includes('startFocusAndMetering'), 'Missing startFocusAndMetering call');
  assert.ok(photoCaptureKt.includes('FocusIndicatorRing'), 'Missing focus ring feedback');
  assert.ok(photoCaptureKt.includes('camera.cameraInfo.hasFlashUnit()'), 'Flash must check hardware capability');
  assert.ok(photoCaptureKt.includes('ImageCapture.FLASH_MODE_AUTO'), 'Missing flash mode cycling');
  assert.ok(stringsEn.includes('camera_flash_off') && stringsAr.includes('camera_flash_off'), 'Missing localized flash strings');
});

// --- PRIORITY 3: Persistent Developer Options Entry ---
test('P3: Developer Options row appears in Settings once unlocked and hides when locked', () => {
  assert.ok(indexHtml.includes('id="devSettingsEntryRow"'), 'Missing #devSettingsEntryRow in #settingsModal');
  assert.ok(indexHtml.includes('window.syncDevSettingsEntryVisibility'), 'Missing syncDevSettingsEntryVisibility');
  assert.ok(indexHtml.includes('if (row) row.hidden = !isUnlocked();'), 'Row must be hidden when not unlocked');
  assert.ok(indexHtml.includes("document.getElementById('devSettingsEntryRow')?.addEventListener('click'"), 'Missing click handler');
});

// --- PRIORITY 4: Profile Interfaces Redesign & Honest Join Date ---
test('P4: Profile surfaces are opaque, square-avatar-left header, direct My Profile entry, honest join date', () => {
  assert.ok(indexHtml.includes('--modal-bg: #ffffff;'), 'Missing opaque light modal surface');
  assert.ok(indexHtml.includes('--modal-bg: #1c1c1e;'), 'Missing opaque dark modal surface');
  assert.ok(indexHtml.includes('.profile-header-card') && indexHtml.includes('.profile-square-avatar'), 'Missing redesigned profile header');
  assert.ok(indexHtml.includes("window.KnitNative.navigateToNativeScreen('profile', '')"), 'My Profile must open full native Profile directly');
  assert.ok(settingsStoreKt.includes('KEY_ACCOUNT_CREATED_AT'), 'Missing persisted KEY_ACCOUNT_CREATED_AT');
  assert.ok(settingsStoreKt.includes('val wasUnseen = prefs[KEY_ONBOARDING_SEEN] != true'), 'Must not fabricate join date for legacy accounts');
  assert.ok(knitBridgeKt.includes('val accountCreatedAt: Long? = null'), 'Missing accountCreatedAt in UiUserProfile');
  assert.ok(profileVmKt.includes('val accountCreatedAt: StateFlow<Long?>'), 'Missing accountCreatedAt in ProfileViewModel');
  assert.ok(profileScreenKt.includes('RoundedCornerShape(18.dp)') && profileScreenKt.includes('profile_joined_label'), 'Missing redesigned ProfileScreen header & joined row');
  assert.ok(profileDetailsKt.includes('RoundedCornerShape(18.dp)'), 'Missing redesigned ProfileDetailsScreen square avatar');
  assert.ok(avatarKt.includes('shape: Shape = CircleShape'), 'Avatar composable must support square shape');
  assert.ok(stringsEn.includes('profile_joined_label') && stringsAr.includes('profile_joined_label'), 'Missing localized Joined label');
});

// --- PRIORITY 5: Image Editor Text Tool & Apple Color Emoji ---
test('P5: Image editor uses Apple Color Emoji consistently and supports Text Overlays', () => {
  assert.ok(!indexHtml.includes('"AppleColorEmoji"'), 'Broken spaceless AppleColorEmoji canvas font must be removed');
  assert.ok(indexHtml.includes('`${fontPx}px "Apple Color Emoji"'), 'Canvas emoji font must match @font-face Apple Color Emoji');
  assert.ok(indexHtml.includes("document.fonts.load('48px \"Apple Color Emoji\"')"), 'Must preload Apple Color Emoji font');
  assert.ok(indexHtml.includes('id="meTextBtn"') && indexHtml.includes('id="meTextSubbar"'), 'Missing Text Overlay tool UI');

  const sess = sandbox.createMediaEditorSession([{ id: 'img1', name: 'a.jpg', thumb: 'data:x' }]);
  assert.equal(sess.isItemEdited(sess.active()), false);
  const tx = sess.addTextOverlay('Hello Knit', '#facc15', 0.4, 0.3, 1);
  assert.equal(tx.text, 'Hello Knit');
  assert.equal(sess.isItemEdited(sess.active()), true);
  sess.removeLastTextOverlay();
  assert.equal(sess.isItemEdited(sess.active()), false);
});

// --- PRIORITY 6: Voice Recording Single-Tap Interaction ---
test('P6: Single-tap locks recording immediately while preserving hold, drag-up-to-lock, preview, send, cancel', () => {
  assert.ok(indexHtml.includes('VOICE_TAP_MAX_MS'), 'Missing single-tap detection constant');
  const vmach = sandbox.createVoiceRecordMachine();
  // Single-tap: pointerdown -> beginHold() -> quick pointerup -> lock()
  assert.equal(vmach.beginHold(), true);
  assert.equal(vmach.state, 'starting');
  assert.equal(vmach.lock(), true);
  assert.equal(vmach.state, 'locked');
  // Stop to preview from locked state
  assert.equal(vmach.stopToPreview(), true);
  assert.equal(vmach.state, 'stopping_to_preview');
  const out = vmach.onRecorded({ duration: 4 });
  assert.equal(out.action, 'open_preview');
  assert.equal(vmach.state, 'preview');
  vmach.finishPreview();
  assert.equal(vmach.state, 'idle');

  // Hold-to-record still works
  assert.equal(vmach.beginHold(), true);
  assert.equal(vmach.onRecorderStarted(), 'recording');
  assert.equal(vmach.state, 'holding');
  assert.equal(vmach.releaseHold(), 'stop_and_send');
  assert.equal(vmach.onRecorded({ duration: 2 }).action, 'send_immediately');
  assert.equal(vmach.state, 'idle');
});

// --- PRIORITY 7: Liquid Glass Composer Completion ---
test('P7: Liquid Glass toggle in WebView Settings synced with native KnitBridge & zero divider line', () => {
  assert.ok(indexHtml.includes('id="liquidGlassToggle"'), 'Missing #liquidGlassToggle in #settingsModal');
  assert.ok(indexHtml.includes('window.KnitNative.setLiquidGlassEnabled(next)'), 'Missing native persistence call');
  assert.ok(knitBridgeKt.includes('fun setLiquidGlassEnabled(enabled: Boolean)'), 'Missing setLiquidGlassEnabled in KnitBridge.kt');
  assert.ok(indexHtml.includes('border-top: 0 solid transparent !important;'), 'Composer top divider must be removed in Liquid Glass');
});

// --- PRIORITY 8: Scrollbar Shadow Artifact Fix ---
test('P8: Native WebView overscroll/scrollbars and CSS side-shadow scrollbars eliminated', () => {
  assert.ok(customMessengerKt.includes('overScrollMode = View.OVER_SCROLL_NEVER'), 'WebView overscroll glow must be disabled');
  assert.ok(customMessengerKt.includes('isVerticalScrollBarEnabled = false'), 'WebView native vertical scrollbar must be disabled');
  assert.ok(indexHtml.includes('.messages::-webkit-scrollbar { width: 0; height: 0; display: none; }'), 'Messages scrollbar stripe must be hidden');
  assert.ok(indexHtml.includes('.conv-list::-webkit-scrollbar { width: 0; height: 0; display: none; }'), 'Conv-list scrollbar stripe must be hidden');
});

console.log(`\nPhase 7 tests passed: ${passed}/${passed}`);
