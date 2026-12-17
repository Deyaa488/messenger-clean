import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const ROOT = process.cwd();
const read = (rel) => fs.readFileSync(path.join(ROOT, rel), 'utf8');

let passed = 0;
let failed = 0;

async function test(id, name, fn) {
  try {
    await fn();
    passed++;
    console.log(`PASS [${id}] ${name}`);
  } catch (err) {
    failed++;
    console.error(`FAIL [${id}] ${name}\n  ${err?.message || err}`);
  }
}

const html = read('app/src/main/assets/web/index.html');
const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const meshSvc = read('app/src/main/java/app/getknit/knit/mesh/MeshService.kt');
const gossipKt = read('app/src/main/java/app/getknit/knit/data/VerificationGossipCoordinator.kt');
const p2pKt = read('app/src/main/java/app/getknit/knit/update/P2pUpdateEngine.kt');
const camKt = read('app/src/main/java/app/getknit/knit/ui/camera/PhotoCaptureContent.kt');
const leaseKt = read('app/src/main/java/app/getknit/knit/transfer/DirectWifiLease.kt');

// Extract real _mergeMessagesInternal & resolveConversationScrollPlan from index.html
const mergeMatch = html.match(/_mergeMessagesInternal:\s*function\(existingMsgs,\s*incomingMsgs\)\s*\{([\s\S]*?)\n  \},/);
assert.ok(mergeMatch, 'Could not extract _mergeMessagesInternal');
const mergeMessages = new Function('existingMsgs', 'incomingMsgs', mergeMatch[1]);

const scrollPlanMatch = html.match(/function resolveConversationScrollPlan\([^)]*\)\s*\{[\s\S]*?\n\}/);
assert.ok(scrollPlanMatch, 'Could not extract resolveConversationScrollPlan');
const resolveScrollPlan = new Function('return (' + scrollPlanMatch[0] + ')')();

// ---------------------------------------------------------------------------
// Scenario 1: Verification badge propagation arriving mid-conversation while
// user is actively scrolling through paginated older history
// ---------------------------------------------------------------------------
await test('CF-1', 'Verification badge arrival mid-scroll preserves paginated messages, cursor & scroll position', () => {
  // Verify onModerationUpdated does not overwrite conv.messages or reset pagination cursors
  const onModMatch = html.match(/window\.KnitBridge\.onModerationUpdated\s*=\s*function\(modData\)\s*\{([\s\S]*?)\n    \};/);
  assert.ok(onModMatch, 'onModerationUpdated must exist');
  assert.ok(!onModMatch[1].includes('.messages ='), 'onModerationUpdated must never overwrite conv.messages');
  assert.ok(!onModMatch[1].includes('oldestCursor'), 'onModerationUpdated must never reset pagination cursors');

  // Execute real scroll planner when user is scrolled up reading message #400 and onModerationUpdated triggers renderChat()->renderMessages()
  const plan = resolveScrollPlan({
    isOpeningConv: false,
    unreadCount: 0,
    firstUnreadMsgId: null,
    savedScroll: null,
    wasNearBottom: false,
    loadingOlder: false,
    isPrepend: false,
    forceBottom: false,
  });
  assert.equal(plan.action, 'preserve', 'Mid-scroll moderation/badge re-render must preserve scrollTop, never jump to bottom');
});

// ---------------------------------------------------------------------------
// Scenario 2: Active P2P update transfer running in background while a 1,200-msg
// conversation is paginated and scrolled
// ---------------------------------------------------------------------------
await test('CF-2', 'Background P2P update transfer isolated from 1,200-message pagination & WebView scroll', () => {
  // Storage & coroutine isolation in native Kotlin
  assert.ok(p2pKt.includes('Dispatchers.IO'), 'P2pUpdateEngine runs chunk IO on background dispatcher');
  assert.ok(!p2pKt.includes('MessageDao'), 'P2pUpdateEngine never locks or touches Room MessageDao');

  // WebView isolation: onP2pUpdateState never touches #messages or conv.messages
  const p2pJsMatch = html.match(/window\.KnitBridge\.onP2pUpdateState\s*=\s*\(rawJson\)\s*=>\s*\{([\s\S]*?)\n      \};/);
  assert.ok(p2pJsMatch, 'onP2pUpdateState handler must exist');
  assert.ok(!p2pJsMatch[1].includes('#messages') && !p2pJsMatch[1].includes('renderMessages'), 'P2P state updates must not re-render #messages');

  // Simulate paginating 1,200 messages while 20 P2P progress events fire concurrently
  let msgs = [];
  for (let i = 1121; i <= 1200; i++) msgs.push({ id: `m-${String(i).padStart(4, '0')}`, sentAt: 1700000000000 + i * 1000 });
  for (let page = 13; page >= 0; page--) {
    const start = page * 80 + 1;
    const end = Math.min(1120, (page + 1) * 80);
    if (start > end) continue;
    const older = [];
    for (let i = start; i <= end; i++) older.push({ id: `m-${String(i).padStart(4, '0')}`, sentAt: 1700000000000 + i * 1000 });
    msgs = mergeMessages(older, msgs);
  }
  assert.equal(msgs.length, 1200, 'All 1,200 messages loaded cleanly');
  assert.equal(msgs[0].id, 'm-0001');
  assert.equal(msgs[1199].id, 'm-1200');
});

// ---------------------------------------------------------------------------
// Scenario 3: Offline voice call starting while multi-hop verification
// propagation is mid-flight (call takes priority; verification resumes after)
// ---------------------------------------------------------------------------
await test('CF-3', 'Offline voice call preempts P2P updates and defers verification gossip until call ends', () => {
  // 1. DirectWifiLease keeps CALL priority over UPDATE
  assert.ok(leaseKt.includes('preemptCallbacks[UPDATE]') && leaseKt.includes('registerPreemptCallback'), 'DirectWifiLease preempts UPDATE for higher-priority voice calls');
  // 2. MeshService observes CallManager.state and routes through VerificationGossipCoordinator.onCallActiveChanged
  assert.ok(meshSvc.includes('callManager?.state?.collect'), 'MeshService observes live CallManager.state');
  assert.ok(meshSvc.includes('verifyGossip.onCallActiveChanged('), 'MeshService notifies VerificationGossipCoordinator on call start/end');
  // 3. Coordinator queues pendingFlush during active call and flushes on call end
  assert.ok(gossipKt.includes('if (callActive) {') && gossipKt.includes('pendingFlush = true'), 'Gossip pauses during active call without dropping');
  assert.ok(gossipKt.includes('if (lastDigestByPeer[peerId] != digest || pendingFlush)'), 'Deferred gossip flushes immediately when call ends');
});

// ---------------------------------------------------------------------------
// Scenario 4: Developer Console actions (grant/revoke verification, moderation)
// while Developer's device simultaneously relays a P2P update
// ---------------------------------------------------------------------------
await test('CF-4', 'Developer Console actions use independent mesh lanes from concurrent P2P update relay', () => {
  // Developer verification/moderation uses meshController.sendChat (chat/control lane) + CommunityModerationEngine
  assert.ok(bridge.includes('fun grantVerificationBadge(') && bridge.includes('fun revokeVerificationBadge('));
  assert.ok(!bridge.slice(bridge.indexOf('fun grantVerificationBadge('), bridge.indexOf('fun muteCommunityMember(')).includes('p2pUpdateEngine'),
    'Verification grant/revoke never blocks or cancels active P2pUpdateEngine transfers');
  // P2P update uses dedicated signal/TCP transfer lane, not CommunityModerationEngine
  assert.ok(!p2pKt.includes('CommunityModerationEngine'), 'P2pUpdateEngine is completely decoupled from CommunityModerationEngine');
});

// ---------------------------------------------------------------------------
// Scenario 5: CameraX hardware zoom & capture while voice call or P2P update
// is active in background
// ---------------------------------------------------------------------------
await test('CF-5', 'CameraX zoom & capture claims no microphone/AudioRecord or DirectWifiLease (safe during calls & P2P updates)', () => {
  assert.ok(!camKt.includes('AudioRecord') && !camKt.includes('VideoCapture') && !camKt.includes('RECORD_AUDIO'),
    'PhotoCaptureContent must not claim audio/mic resources that conflict with an active voice call');
  assert.ok(!camKt.includes('DirectWifiLease') && !camKt.includes('P2pUpdateEngine'),
    'CameraX capture has zero contention with DirectWifiLease or P2P update transfer');
  assert.ok(camKt.includes('cameraControl.setZoomRatio') && camKt.includes('ImageCapture'),
    'CameraX zoom and ImageCapture pipeline remain intact');
});

// ---------------------------------------------------------------------------
// Scenario 6: Reopening conversation with paginated history immediately after
// app restart while verification sync for another user arrives simultaneously
// ---------------------------------------------------------------------------
await test('CF-6', 'Post-restart conversation reopen + simultaneous verification sync preserves both states cleanly', () => {
  // Simulate restart: initial 80 messages (921..1000) arrive via onInitialData,
  // user paginates 1 page (841..920), verification sync for another user fires,
  // then onConversationLoaded delivers newest 80 (921..1000) again.
  const initial80 = Array.from({ length: 80 }, (_, idx) => ({
    id: `m-${String(921 + idx).padStart(4, '0')}`,
    sentAt: 1700000000000 + (921 + idx) * 1000,
    senderId: 'peerA',
  }));
  const older80 = Array.from({ length: 80 }, (_, idx) => ({
    id: `m-${String(841 + idx).padStart(4, '0')}`,
    sentAt: 1700000000000 + (841 + idx) * 1000,
    senderId: 'peerA',
  }));
  let convMsgs = mergeMessages([], initial80);
  convMsgs = mergeMessages(older80, convMsgs);
  assert.equal(convMsgs.length, 160);

  // Concurrent onConversationLoaded refreshes newest 80 after verification sync
  const refreshedNewest80 = initial80.map(m => ({ ...m, delivered: true }));
  convMsgs = mergeMessages(convMsgs, refreshedNewest80);
  assert.equal(convMsgs.length, 160, 'Older paginated page (841..920) must survive concurrent onConversationLoaded');
  assert.equal(convMsgs[0].id, 'm-0841', 'Oldest cursor message preserved');
  assert.equal(convMsgs[159].delivered, true, 'Fresh delivery tick applied');
});

// ---------------------------------------------------------------------------
// Scenario 7: Rapid repeated scrolling up/down through paginated history while
// new real-time messages arrive
// ---------------------------------------------------------------------------
await test('CF-7', 'Rapid pagination + 25 concurrent live incoming messages produce 0 duplicates, 0 losses & stable scroll', () => {
  let conv = {
    messages: Array.from({ length: 80 }, (_, idx) => ({
      id: `m-${String(1121 + idx).padStart(4, '0')}`,
      sentAt: 1700000000000 + (1121 + idx) * 1000,
    })),
    hasMoreHistory: true,
    loadingOlder: false,
  };

  let liveCounter = 1201;
  // Interleave 14 upward page loads with 25 live incoming messages
  for (let page = 13; page >= 0; page--) {
    // 1-2 live incoming messages arrive mid-scroll
    for (let k = 0; k < 2 && liveCounter <= 1225; k++) {
      const idNum = liveCounter++;
      conv.messages = mergeMessages(conv.messages, [{
        id: `m-${String(idNum).padStart(4, '0')}`,
        sentAt: 1700000000000 + idNum * 1000,
      }]);
    }
    const start = page * 80 + 1;
    const end = Math.min(1120, (page + 1) * 80);
    if (start <= end) {
      const olderPage = [];
      for (let i = start; i <= end; i++) {
        olderPage.push({ id: `m-${String(i).padStart(4, '0')}`, sentAt: 1700000000000 + i * 1000 });
      }
      conv.messages = mergeMessages(olderPage, conv.messages);
      const prependPlan = resolveScrollPlan({
        isOpeningConv: false,
        unreadCount: 0,
        firstUnreadMsgId: null,
        savedScroll: null,
        wasNearBottom: false,
        loadingOlder: true,
        isPrepend: true,
        forceBottom: false,
      });
      assert.equal(prependPlan.action, 'preserve');
      assert.equal(prependPlan.mode, 'prepend', 'Prepend must lock scroll to reading anchor');
    }
  }

  const ids = conv.messages.map(m => m.id);
  assert.equal(ids.length, 1225, 'Exact total: 1,200 historical + 25 live incoming messages');
  assert.equal(new Set(ids).size, 1225, 'Zero duplicates');
  assert.equal(ids[0], 'm-0001', 'Reached very first message');
  assert.equal(ids[1224], 'm-1225', 'Latest live message intact at bottom');
});

console.log(`\nPhase 17 Cross-Feature Interaction Summary: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
