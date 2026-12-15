#!/usr/bin/env node
/**
 * Phase 3 behavioral tests for feature/v6-gestures-media-lifecycle:
 *  - A2: Scroll preservation (append vs prepend) & async unread boundary restoration
 *  - A3: Reaction single-emoji-per-user replacement, ownership & reconciliation
 *  - B1-B4: Multi-image selection (cap 5), independent per-image edits & View Once
 *  - C1-C3: Voice recording state machine (hold-to-send vs drag-up lock, Stop/Send/Cancel)
 *  - D1-D2: Floating scroll-to-bottom button & deduplicated unread counter
 */
import fs from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';

const html = fs.readFileSync('app/src/main/assets/web/index.html', 'utf8');
const scripts = [...html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)].map(m => m[1]);
const mainJs = scripts.reduce((a, b) => (b.length > a.length ? b : a), '');

function extractFunction(src, name) {
  const start = src.indexOf(`function ${name}(`);
  if (start === -1) return null;
  let pDepth = 0, i = src.indexOf('(', start);
  for (; i < src.length; i++) {
    if (src[i] === '(') pDepth++;
    else if (src[i] === ')') { pDepth--; if (pDepth === 0) break; }
  }
  i = src.indexOf('{', i);
  let depth = 0;
  for (; i < src.length; i++) {
    if (src[i] === '{') depth++;
    else if (src[i] === '}') {
      depth--;
      if (depth === 0) return src.slice(start, i + 1);
    }
  }
  return null;
}

const neededFns = [
  'resolveConversationScrollPlan',
  'applyUserReactionUpdate',
  'aggregateReactions',
  'normalizeReactionEntries',
  'createMediaEditorSession',
  'createVoiceRecordMachine',
  'createScrollBottomTracker',
];

const ctx = { console, Math, Date, Number, String, Array, Set, Map, Object, JSON };
vm.createContext(ctx);
for (const fn of neededFns) {
  const code = extractFunction(mainJs, fn);
  if (code) vm.runInContext(code, ctx);
}

let passed = 0;
let failed = 0;
function test(name, fn) {
  try {
    fn();
    console.log(`  [PASS] ${name}`);
    passed++;
  } catch (e) {
    console.error(`  [FAIL] ${name}\n         ${e.message}`);
    failed++;
  }
}

console.log('Running Phase 3 behavioral tests...');

// A2: Scroll preservation — append vs prepend
test('A2: Scroll plan distinguishes bottom append (preserve_stay) from older prepend (preserve_prepend)', () => {
  assert.equal(typeof ctx.resolveConversationScrollPlan, 'function');
  const appendPlan = ctx.resolveConversationScrollPlan({
    isOpeningConv: false,
    wasNearBottom: false,
    loadingOlder: false,
    isPrepend: false,
  });
  assert.equal(appendPlan.action, 'preserve');
  assert.equal(appendPlan.mode, 'stay', `Expected mode=stay for bottom append while scrolled up, got ${appendPlan.mode}`);

  const prependPlan = ctx.resolveConversationScrollPlan({
    isOpeningConv: false,
    wasNearBottom: false,
    loadingOlder: true,
    isPrepend: true,
  });
  assert.equal(prependPlan.action, 'preserve');
  assert.equal(prependPlan.mode, 'prepend', `Expected mode=prepend for older pagination, got ${prependPlan.mode}`);

  const atBottomPlan = ctx.resolveConversationScrollPlan({
    isOpeningConv: false,
    wasNearBottom: true,
    loadingOlder: false,
    isPrepend: false,
  });
  assert.equal(atBottomPlan.action, 'bottom');
});

test('A2: renderMessages does not add scrollHeight delta on bottom append and defers clearing pendingOpenTarget until target exists', () => {
  const renderFn = extractFunction(mainJs, 'renderMessages');
  assert.ok(renderFn, 'renderMessages not found');
  assert.ok(renderFn.includes("plan.mode === 'prepend'"), 'renderMessages must distinguish prepend mode');
  assert.ok(renderFn.includes('container.scrollTop = Math.max(0, prevScrollTop);'), 'renderMessages must hold prevScrollTop on bottom append');
  assert.ok(
    renderFn.includes('hasUnreadTarget') || renderFn.includes('pendingOpen.firstUnreadMsgId'),
    'renderMessages must verify unread target exists before clearing pendingOpenTarget'
  );
  assert.ok(!renderFn.includes('loadingOlder: false,'), 'hardcoded loadingOlder: false must be replaced');
});

// A3: Reaction ownership & single-emoji-per-user replacement
test('A3: Replacing own reaction removes previous own emoji while preserving other users reactions', () => {
  let entries = [
    { emoji: '👍', userId: 'peer_1', isMine: false },
    { emoji: '👍', userId: 'me', isMine: true },
  ];
  // User switches from 👍 to ❤️
  entries = ctx.applyUserReactionUpdate(entries, '❤️', 'me', true);
  const agg = ctx.aggregateReactions(entries);
  const thumbs = agg.find(r => r.emoji === '👍');
  const heart = agg.find(r => r.emoji === '❤️');
  assert.ok(thumbs, 'peer_1 👍 must remain');
  assert.equal(thumbs.count, 1, '👍 count must drop to 1 (peer_1 only)');
  assert.equal(thumbs.reactedByMe, false, 'me must no longer have 👍');
  assert.ok(heart, '❤️ must be added');
  assert.equal(heart.count, 1);
  assert.equal(heart.reactedByMe, true);

  // Removing ❤️ leaves peer_1 👍 untouched
  entries = ctx.applyUserReactionUpdate(entries, '❤️', 'me', false);
  const agg2 = ctx.aggregateReactions(entries);
  assert.equal(agg2.length, 1);
  assert.equal(agg2[0].emoji, '👍');
  assert.equal(agg2[0].count, 1);
  assert.equal(agg2[0].reactedByMe, false);
});

test('A3: Rapid consecutive toggles and authoritative DB reconciliation', () => {
  let entries = [{ emoji: '🔥', userId: 'peer_2', isMine: false }];
  entries = ctx.applyUserReactionUpdate(entries, '🔥', 'me', true);
  entries = ctx.applyUserReactionUpdate(entries, '🔥', 'me', false);
  entries = ctx.applyUserReactionUpdate(entries, '😂', 'me', true);
  const agg = ctx.aggregateReactions(entries);
  assert.equal(agg.find(r => r.emoji === '🔥').count, 1);
  assert.equal(agg.find(r => r.emoji === '😂').count, 1);
  assert.equal(agg.find(r => r.emoji === '😂').reactedByMe, true);

  // Legacy cached fallback safely preserves unknown owners
  const legacy = ctx.normalizeReactionEntries({ reactions: ['👍', '❤️'] });
  assert.equal(legacy.length, 2);
  assert.equal(legacy[0].isMine, false);
});

// B1-B4: Multi-image selection & independent media editor
test('B1-B3: Media editor silently caps at 5 images and keeps edits + View Once independent per image', () => {
  assert.equal(typeof ctx.createMediaEditorSession, 'function', 'createMediaEditorSession missing');
  const raw = Array.from({ length: 7 }, (_, i) => ({
    token: `tok_${i}`,
    name: `img_${i}.jpg`,
    size: 1000 + i,
    mime: 'image/jpeg',
    thumb: `data:image/jpeg;base64,thumb${i}`,
  }));
  const session = ctx.createMediaEditorSession(raw);
  assert.equal(session.items.length, 5, 'Must silently cap at 5 images');
  assert.equal(session.activeIndex, 0);

  // Edit image 0: rotate 90, crop, stroke, emoji
  session.rotateActive();
  session.setActiveCrop({ x: 0.1, y: 0.1, w: 0.8, h: 0.8 });
  session.addStroke({ color: '#ff0000', width: 4, points: [{ x: 0.2, y: 0.2 }, { x: 0.5, y: 0.5 }] });
  session.addOverlay('🔥', 0.5, 0.5);

  // Switch to image 1: toggle View Once ONLY on image 1
  session.select(1);
  assert.equal(session.active().viewOnce, false);
  session.toggleActiveViewOnce();
  assert.equal(session.active().viewOnce, true);

  // Switch to image 2: normal, untouched
  session.select(2);
  assert.equal(session.active().viewOnce, false);
  assert.equal(session.active().rotation, 0);

  // Navigate back to image 0 & 1 and verify independent state preserved
  session.select(0);
  assert.equal(session.active().rotation, 90);
  assert.equal(session.active().viewOnce, false);
  assert.equal(session.active().strokes.length, 1);
  assert.equal(session.active().overlays.length, 1);
  assert.equal(session.isItemEdited(session.items[0]), true);
  assert.equal(session.isItemEdited(session.items[1]), false);
  assert.equal(session.items[1].viewOnce, true);
  assert.equal(session.items[2].viewOnce, false);
});

// C1-C3: Voice recording state machine
test('C1-C3: Voice state machine supports hold-to-send, drag-up-to-lock, Stop->preview, Send->immediate, Cancel, and guards double actions', () => {
  assert.equal(typeof ctx.createVoiceRecordMachine, 'function', 'createVoiceRecordMachine missing');

  // Flow 1: Hold -> release -> immediate send (no preview)
  const m1 = ctx.createVoiceRecordMachine();
  assert.equal(m1.state, 'idle');
  assert.equal(m1.beginHold(), true);
  assert.equal(m1.state, 'starting');
  assert.equal(m1.beginHold(), false, 'Cannot start twice');
  m1.onRecorderStarted();
  assert.equal(m1.state, 'holding');
  const rel = m1.releaseHold();
  assert.equal(rel, 'stop_and_send');
  assert.equal(m1.state, 'stopping_to_send');
  assert.equal(m1.releaseHold(), 'noop', 'Cannot release twice');
  const fin1 = m1.onRecorded({ data: 'data:audio/aac;base64,AAA', duration: 3, size: 120 });
  assert.equal(fin1.action, 'send_immediately');
  assert.equal(m1.state, 'idle');

  // Flow 2: Hold -> drag up to lock -> release finger keeps recording -> Stop opens preview
  const m2 = ctx.createVoiceRecordMachine();
  m2.beginHold();
  m2.onRecorderStarted();
  assert.equal(m2.lock(), true);
  assert.equal(m2.state, 'locked');
  assert.equal(m2.releaseHold(), 'noop', 'Releasing finger while locked must not stop recording');
  assert.equal(m2.stopToPreview(), true);
  assert.equal(m2.state, 'stopping_to_preview');
  const fin2 = m2.onRecorded({ data: 'data:audio/aac;base64,BBB', duration: 5, size: 240 });
  assert.equal(fin2.action, 'open_preview');
  assert.equal(m2.state, 'preview');

  // Flow 3: Locked -> Send stops & sends immediately without preview
  const m3 = ctx.createVoiceRecordMachine();
  m3.beginHold();
  m3.onRecorderStarted();
  m3.lock();
  assert.equal(m3.sendNow(), 'stop_and_send');
  assert.equal(m3.state, 'stopping_to_send');
  assert.equal(m3.sendNow(), 'noop', 'Double send prevented');
  const fin3 = m3.onRecorded({ data: 'data:audio/aac;base64,CCC', duration: 4, size: 180 });
  assert.equal(fin3.action, 'send_immediately');

  // Flow 4: Locked -> Cancel discards
  const m4 = ctx.createVoiceRecordMachine();
  m4.beginHold();
  m4.onRecorderStarted();
  m4.lock();
  assert.equal(m4.cancel(), true);
  assert.equal(m4.state, 'idle');
  assert.equal(m4.onRecorded({ data: 'x', duration: 1, size: 1 }).action, 'ignore');
});

// D1-D2: Scroll-to-bottom button & unread counter
test('D1-D2: Scroll-to-bottom tracker counts unique incoming messages below viewport and clears only at bottom', () => {
  assert.equal(typeof ctx.createScrollBottomTracker, 'function', 'createScrollBottomTracker missing');
  const tr = ctx.createScrollBottomTracker();

  // At bottom: button hidden, incoming messages do not increment unread-below badge
  tr.updateScrollPosition({ distanceFromBottom: 10 });
  assert.equal(tr.isVisible(), false);
  tr.onIncomingMessage({ id: 'm1', senderId: 'peer' });
  assert.equal(tr.unreadCount(), 0);

  // Scrolled up: button visible, incoming peer messages increment uniquely
  tr.updateScrollPosition({ distanceFromBottom: 320 });
  assert.equal(tr.isVisible(), true);
  tr.onIncomingMessage({ id: 'm2', senderId: 'peer' });
  tr.onIncomingMessage({ id: 'm2', senderId: 'peer' }); // duplicate render/update ignored
  tr.onIncomingMessage({ id: 'm3', senderId: 'me' }); // own message ignored
  tr.onIncomingMessage({ id: 'm4', senderId: 'peer' });
  assert.equal(tr.unreadCount(), 2);
  assert.equal(tr.badgeText(), '+2');

  // Still scrolled up: counter stays intact (not cleared merely by button appearing)
  tr.updateScrollPosition({ distanceFromBottom: 180 });
  assert.equal(tr.unreadCount(), 2);

  // Reaching bottom clears counter and hides button
  tr.updateScrollPosition({ distanceFromBottom: 20 });
  assert.equal(tr.isVisible(), false);
  assert.equal(tr.unreadCount(), 0);
  assert.equal(tr.badgeText(), '');
});

console.log(`\nSummary: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
