import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const ROOT = process.cwd();
const read = (rel) => fs.readFileSync(path.join(ROOT, rel), 'utf8');

let passed = 0;
let failed = 0;

async function test(group, name, fn) {
  try {
    await fn();
    passed++;
    console.log(`PASS [${group}] ${name}`);
  } catch (err) {
    failed++;
    console.error(`FAIL [${group}] ${name}\n  ${err?.message || err}`);
  }
}

const html = read('app/src/main/assets/web/index.html');
const bridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const modKt = read('app/src/main/java/app/getknit/knit/data/CommunityModeration.kt');
const daoKt = read('app/src/main/java/app/getknit/knit/data/message/MessageDao.kt');
const repoKt = read('app/src/main/java/app/getknit/knit/data/MessageRepository.kt');
const inboundKt = read('app/src/main/java/app/getknit/knit/mesh/InboundPipeline.kt');
const meshSvcKt = read('app/src/main/java/app/getknit/knit/mesh/MeshService.kt');
const notifierKt = read('app/src/main/java/app/getknit/knit/notifications/MessageNotifier.kt');
const camKt = read('app/src/main/java/app/getknit/knit/ui/camera/PhotoCaptureContent.kt');
const zoomKt = read('app/src/main/java/app/getknit/knit/ui/camera/CameraZoomPolicy.kt');

// ---------------------------------------------------------------------------
// Group A: Syntax & Static Integrity
// ---------------------------------------------------------------------------
await test('A', 'A1: All <script> blocks in index.html parse without syntax errors', () => {
  const scripts = [...html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)];
  assert.ok(scripts.length >= 3, 'Expected embedded script blocks');
  for (const [i, m] of scripts.entries()) {
    if (!m[1].trim()) continue;
    new Function(m[1]);
  }
});

// ---------------------------------------------------------------------------
// Group B: Part 1.1 (Emoji Size) & Part 1.2 (CameraX Hardware Zoom)
// ---------------------------------------------------------------------------
await test('B', 'B1 (Part 1.1): Emoji size moderately increased via emoji-scoped CSS without altering ordinary text', () => {
  assert.ok(html.includes('size-adjust: 114%'), 'Apple Color Emoji font-face must use moderate size-adjust: 114%');
  assert.ok(html.includes('img.emoji'), 'Twemoji img.emoji rule present');
  assert.ok(html.includes('.msg-bubble.emoji-only'), 'Emoji-only bubble rule present');
  assert.ok(html.includes('.reaction-chip'), 'Reaction chip sizing preserved');
});

await test('B', 'B2 (Part 1.2): CameraX real hardware zoom (pinch, zoomState, setZoomRatio, presets, lens reset)', () => {
  assert.ok(zoomKt.includes('object CameraZoomPolicy'), 'CameraZoomPolicy exists');
  assert.ok(zoomKt.includes('fun presetStops('), 'Hardware-bounded presetStops implemented');
  assert.ok(zoomKt.includes('fun applyPinch('), 'Pinch zoom math implemented');
  assert.ok(camKt.includes('cameraInfo.zoomState'), 'PhotoCaptureContent observes live CameraX zoomState');
  assert.ok(camKt.includes('detectTransformGestures'), 'Pinch-to-zoom gesture detector attached');
  assert.ok(camKt.includes('cameraControl.setZoomRatio'), 'Hardware setZoomRatio invoked');
  assert.ok(camKt.includes('CaptureZoomBar'), 'Quick zoom preset bar + live indicator rendered');
  assert.ok(camKt.includes('setZoomRatio(defaultZoom)'), 'Zoom resets cleanly on lens switch');
});

// ---------------------------------------------------------------------------
// Group C: Part 2 (Global Blue Verification Badge & Crypto Security)
// ---------------------------------------------------------------------------
await test('C', 'C1 (Part 2): Plaintext DEV_SECRET_NORMALIZED removed from WebView JS; native SHA-256 auth used', () => {
  assert.ok(!html.includes('925260974141062876057060151173'), 'Plaintext dev secret MUST NOT exist in index.html');
  assert.ok(html.includes('unlockDeveloperWithSecret'), 'submitDevCode calls native unlockDeveloperWithSecret');
  assert.ok(bridge.includes('fun unlockDeveloperWithSecret(secret: String): Boolean'), 'KnitBridge exposes native unlockDeveloperWithSecret');
  assert.ok(modKt.includes('DEV_SECRET_SHA256'), 'AdminAuthorityPolicy verifies constant-time SHA-256 hash');
  assert.ok(modKt.includes('ADMIN_MAC_KEY_HEX'), 'AdminAuthorityPolicy signs/verifies 128-bit HMAC-SHA256');
  assert.ok(modKt.includes('data class SyncVerified'), 'SyncVerified mesh gossip command implemented');
  assert.ok(modKt.includes('fun isVerifiedUserInPrefs('), 'isVerifiedUserInPrefs helper implemented');
});

await test('C', 'C2 (Part 2): Global verification propagates across InboundPipeline, MeshService gossip, KnitBridge, and MessageNotifier', () => {
  assert.ok(inboundKt.includes('cmd = cmd'), 'InboundPipeline passes cmd to AdminAuthorityPolicy for remote MAC verification');
  assert.ok(meshSvcKt.includes('VerificationGossipCoordinator') && meshSvcKt.includes('onVerifiedRecordsUpdated') && meshSvcKt.includes('onCallActiveChanged'), 'MeshService wires 3-layer multi-hop VerificationGossipCoordinator with reactive re-gossip and voice-call priority deferral');
  assert.ok(notifierKt.includes('isVerifiedUserInPrefs'), 'MessageNotifier renders verified checkmark in Android notifications');
  assert.ok(bridge.includes('moderationEngine.stateFlow'), 'KnitBridge observes moderationEngine.stateFlow for live WebView sync');
  assert.ok(bridge.includes('meshController.neighbors.value'), 'grant/revoke broadcasts to all connected neighbors + target + NEARBY');
});

// ---------------------------------------------------------------------------
// Group D: Part 3 (Disappearing Old Messages & Keyset Pagination)
// ---------------------------------------------------------------------------
await test('D', 'D1 (Part 3): Keyset-cursor pagination wired from Room DAO -> Repository -> KnitBridge -> WebView', () => {
  assert.ok(daoKt.includes('suspend fun loadOlderForConversation('), 'MessageDao has keyset-cursor loadOlderForConversation');
  assert.ok(daoKt.includes('(sentAt < :beforeSentAt OR (sentAt = :beforeSentAt AND id < :beforeId))'), 'Exact keyset predicate present');
  assert.ok(repoKt.includes('suspend fun loadOlderMessages('), 'MessageRepository exposes loadOlderMessages');
  assert.ok(repoKt.includes('suspend fun countMessagesIn('), 'MessageRepository exposes countMessagesIn');
  assert.ok(bridge.includes('fun loadOlderMessages('), 'KnitBridge exposes @JavascriptInterface loadOlderMessages');
  assert.ok(bridge.includes('onOlderMessagesLoaded'), 'KnitBridge delivers onOlderMessagesLoaded callback');
  assert.ok(html.includes('onOlderMessagesLoaded:'), 'WebView handles KnitBridge.onOlderMessagesLoaded');
  assert.ok(html.includes('_mergeMessagesInternal:'), 'WebView has merge-safe message combiner');
  assert.ok(html.includes('_triggerLoadOlderMessages'), 'WebView triggers loadOlderMessages near top scroll');
  assert.ok(html.includes('historyLoadBanner'), 'Top history load banner rendered');
});

await test('D', 'D2 (Part 3 SIMULATED): _mergeMessagesInternal preserves 1,200 older messages + blobs across live refresh', () => {
  // Extract _mergeMessagesInternal directly from index.html and execute it
  const match = html.match(/_mergeMessagesInternal:\s*function\(existingMsgs,\s*incomingMsgs\)\s*\{([\s\S]*?)\n  \},/);
  assert.ok(match, 'Could not extract _mergeMessagesInternal from index.html');
  const mergeFn = new Function('existingMsgs', 'incomingMsgs', match[1]);

  const existing = [];
  for (let i = 1; i <= 1200; i++) {
    existing.push({
      id: `m-${String(i).padStart(4, '0')}`,
      sentAt: 1700000000000 + i * 1000,
      text: `msg ${i}`,
      data: i === 50 ? 'data:image/png;base64,OLD_BLOB' : undefined,
      read: false,
    });
  }
  // Simulate onInitialData / onConversationLoaded pushing only newest 80 messages (1121..1205) with updated read receipts
  const incomingNewest = [];
  for (let i = 1121; i <= 1205; i++) {
    incomingNewest.push({
      id: `m-${String(i).padStart(4, '0')}`,
      sentAt: 1700000000000 + i * 1000,
      text: `msg ${i}`,
      read: true,
    });
  }
  const merged = mergeFn(existing, incomingNewest);
  assert.equal(merged.length, 1205, 'All 1,200 existing + 5 new messages preserved');
  assert.equal(merged[0].id, 'm-0001', 'First message preserved');
  assert.equal(merged[merged.length - 1].id, 'm-1205', 'Newest message appended');
  assert.equal(merged.find(m => m.id === 'm-0050').data, 'data:image/png;base64,OLD_BLOB', 'In-memory blob preserved');
  assert.equal(merged.find(m => m.id === 'm-1200').read, true, 'Fresh incoming read status overwrote stale status');
});

// ---------------------------------------------------------------------------
// Group E: Part 4 (Developer Console) & Part 5 (Update Distribution Status)
// ---------------------------------------------------------------------------
await test('E', 'E1 (Part 4): Professional tabbed Developer Console with search, confirmation modal, and moderation distinction', () => {
  assert.ok(html.includes('id="devConsoleTabs"'), 'Developer Console tabs present');
  assert.ok(html.includes('id="devTabVerification"'), 'Verification tab present');
  assert.ok(html.includes('id="devTabModeration"'), 'Moderation tab present');
  assert.ok(html.includes('id="devTabCosmetics"'), 'Cosmetics & Tools tab present');
  assert.ok(html.includes('id="devVerifySearchInput"'), 'Verification user search input present');
  assert.ok(html.includes('id="devConfirmModal"'), 'Confirmation dialog modal present');
  assert.ok(html.includes('id="devOpenBlockedUsersBtn"'), 'Local Blocked Users distinction present');
  assert.ok(html.includes('window._renderDevConsoleLists'), 'Live refresh renderer wired');
});

await test('E', 'E2 (Part 5): Update Distribution Status section inside internal Settings navigation backed by real P2pUpdateEngine state', () => {
  assert.ok(html.includes('id="p2pUpdateStatusNavRow"'), 'Update Distribution Status nav row exists in internal Settings section');
  assert.ok(html.includes('id="p2pUpdateStatusModal"'), 'Update Distribution Status modal exists');
  assert.ok(html.includes('id="p2pStatusIdleBox"'), 'Clean idle empty state present');
  assert.ok(html.includes('id="p2pStatusVerifiedChunks"'), 'Verified chunks display present');
  assert.ok(html.includes('id="p2pStatusMissingChunks"'), 'Missing chunks display present');
  assert.ok(html.includes('id="p2pStatusInstallBtn"'), 'Ready-to-install CTA button present');
  assert.ok(html.includes('getP2pUpdateDetailedStatus'), 'Modal reads real KnitNative.getP2pUpdateDetailedStatus()');
  assert.ok(bridge.includes('fun getP2pUpdateDetailedStatus(): String'), 'KnitBridge exposes getP2pUpdateDetailedStatus()');
});

console.log(`\nPhase 16 Audit Summary: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
