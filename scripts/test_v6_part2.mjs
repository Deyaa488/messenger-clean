import fs from 'node:fs';

const html = fs.readFileSync('app/src/main/assets/web/index.html', 'utf8');
const bridge = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt', 'utf8');
const modKt = fs.readFileSync('app/src/main/java/app/getknit/knit/data/CommunityModeration.kt', 'utf8');
const notifAction = fs.readFileSync('app/src/main/java/app/getknit/knit/notifications/NotificationActionReceiver.kt', 'utf8');
const msgNotifier = fs.readFileSync('app/src/main/java/app/getknit/knit/notifications/MessageNotifier.kt', 'utf8');
const notifFmt = fs.readFileSync('app/src/main/java/app/getknit/knit/notifications/NotificationTextFormatter.kt', 'utf8');
const bubbleCodec = fs.readFileSync('app/src/main/java/app/getknit/knit/data/DevBubbleColorCodec.kt', 'utf8');
const knitApp = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/KnitApp.kt', 'utf8');
const peerNameText = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/components/PeerNameText.kt', 'utf8');
const settingsScreen = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/settings/SettingsScreen.kt', 'utf8');
const profileScreen = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/profile/ProfileScreen.kt', 'utf8');

let passed = 0, failed = 0;
function check(name, fn) {
  try { fn(); console.log(`  [PASS] ${name}`); passed++; }
  catch (e) { console.log(`  [FAIL] ${name}\n         -> ${e.message}`); failed++; }
}
function assert(cond, msg) { if (!cond) throw new Error(msg); }

console.log('=== V6 Part 2 TDD Verification Suite ===\n');

// 1. Reaction Ownership
console.log('[Item 1] Per-User Reaction Ownership & Sync');
check('KnitBridge serializes per-user UiReaction(emoji, userId, isMine) on UiMessage', () => {
  assert(bridge.includes('data class UiReaction('), 'Missing UiReaction data class in KnitBridge.kt');
  assert(bridge.includes('val reactionEntries: List<UiReaction>'), 'Missing reactionEntries on UiMessage');
});
check('index.html reaction ownership engine preserves friend reaction when self adds & removes same emoji', () => {
  const m1 = html.match(/function applyUserReactionUpdate\([\s\S]*?\n\}/);
  const m2 = html.match(/function aggregateReactions\([\s\S]*?\n\}/);
  assert(m1 && m2, 'Missing applyUserReactionUpdate / aggregateReactions helpers in index.html');
  const applyFn = new Function(`${m1[0]}; return applyUserReactionUpdate;`)();
  const aggFn = new Function(`${m2[0]}; return aggregateReactions;`)();
  // Start: friend has 👍
  let entries = [{ emoji: '👍', userId: 'friend1', isMine: false }];
  // I add 👍
  entries = applyFn(entries, '👍', 'me', true);
  let agg = aggFn(entries);
  assert(agg.length === 1 && agg[0].count === 2 && agg[0].reactedByMe === true, `Expected count=2 reactedByMe=true, got ${JSON.stringify(agg)}`);
  // I remove my 👍 -> friend's 👍 MUST remain!
  entries = applyFn(entries, '👍', 'me', false);
  agg = aggFn(entries);
  assert(agg.length === 1 && agg[0].count === 1 && agg[0].reactedByMe === false && entries[0].userId === 'friend1',
    `Friend reaction was wrongly removed! entries=${JSON.stringify(entries)} agg=${JSON.stringify(agg)}`);
  // Another remove by me -> still does NOT delete friend's 👍!
  entries = applyFn(entries, '👍', 'me', false);
  agg = aggFn(entries);
  assert(agg.length === 1 && agg[0].count === 1 && entries[0].userId === 'friend1',
    `Second remove mutated friend reaction! entries=${JSON.stringify(entries)}`);
});

// 2. Conversation Scroll Restoration & Unread Positioning
console.log('\n[Item 2] Conversation Scroll Restoration & Unread Positioning');
check('index.html has pure resolveConversationScrollPlan() covering Cases A, B, C & loadingOlder', () => {
  const m = html.match(/function resolveConversationScrollPlan\([\s\S]*?\n\}/);
  assert(m, 'Missing resolveConversationScrollPlan() in index.html');
  const fn = new Function(`${m[0]}; return resolveConversationScrollPlan;`)();
  // Case A: unread messages exist on open -> scroll to firstUnreadMsgId
  const caseA = fn({ isOpeningConv: true, unreadCount: 3, firstUnreadMsgId: 'm42', savedScroll: { atBottom: false, scrollTop: 120 }, wasNearBottom: false, loadingOlder: false });
  assert(caseA.action === 'unread' && caseA.targetMsgId === 'm42', `Case A failed: ${JSON.stringify(caseA)}`);
  // Case B: no unread, saved middle scroll -> restore saved scroll (NOT bottom!)
  const caseB = fn({ isOpeningConv: true, unreadCount: 0, firstUnreadMsgId: null, savedScroll: { atBottom: false, scrollTop: 340, anchorMsgId: 'm15' }, wasNearBottom: false, loadingOlder: false });
  assert(caseB.action === 'restore' && caseB.scrollTop === 340 && caseB.anchorMsgId === 'm15', `Case B failed: ${JSON.stringify(caseB)}`);
  // Case C: no unread, saved atBottom=true -> reopen at bottom
  const caseC = fn({ isOpeningConv: true, unreadCount: 0, firstUnreadMsgId: null, savedScroll: { atBottom: true, scrollTop: 900 }, wasNearBottom: false, loadingOlder: false });
  assert(caseC.action === 'bottom', `Case C failed: ${JSON.stringify(caseC)}`);
  // Loading older messages -> preserve position, do NOT scroll to bottom
  const older = fn({ isOpeningConv: false, unreadCount: 0, firstUnreadMsgId: null, savedScroll: null, wasNearBottom: false, loadingOlder: true });
  assert(older.action === 'preserve', `loadingOlder failed: ${JSON.stringify(older)}`);
});
check('index.html persists scroll & lastActiveConvId across process death', () => {
  assert(html.includes('knit_scroll_state_v1'), 'Missing persisted knit_scroll_state_v1 storage');
});

// 3. Delayed Message Sent-Time & Received-Time (15-min threshold)
console.log('\n[Item 3] Delayed Message Sent-Time & Received-Time');
check('KnitBridge UiMessage exposes real sentAt and nullable arrivedAt (never fabricated)', () => {
  assert(bridge.includes('val sentAt: Long'), 'Missing sentAt on UiMessage');
  assert(bridge.includes('val arrivedAt: Long?'), 'Missing arrivedAt on UiMessage');
});
check('index.html computeDelayedDeliveryMeta() enforces 15-min threshold and red indicator', () => {
  const m = html.match(/function computeDelayedDeliveryMeta\([\s\S]*?\n\}/);
  assert(m, 'Missing computeDelayedDeliveryMeta() in index.html');
  const fn = new Function(`${m[0]}; return computeDelayedDeliveryMeta;`)();
  const base = Date.UTC(2026, 11, 15, 10, 0, 0);
  // 2 min delay -> normal single timestamp
  const fast = fn({ sentAt: base, arrivedAt: base + 2 * 60_000, isSent: false });
  assert(fast.isDelayed === false, `2m delay should NOT be marked delayed: ${JSON.stringify(fast)}`);
  // 14m 59s -> normal
  const under = fn({ sentAt: base, arrivedAt: base + 14 * 60_000 + 59_000, isSent: false });
  assert(under.isDelayed === false, `14m59s delay should NOT be marked delayed: ${JSON.stringify(under)}`);
  // 15 min exact -> delayed!
  const exact = fn({ sentAt: base, arrivedAt: base + 15 * 60_000, isSent: false });
  assert(exact.isDelayed === true && exact.delayMinutes === 15, `15m delay MUST be marked delayed: ${JSON.stringify(exact)}`);
  // Missing arrivedAt -> never fabricate!
  const missing = fn({ sentAt: base, arrivedAt: null, isSent: false });
  assert(missing.isDelayed === false, `Null arrivedAt must not fabricate delay: ${JSON.stringify(missing)}`);
  // Outgoing own message -> normal
  const own = fn({ sentAt: base, arrivedAt: base + 30 * 60_000, isSent: true });
  assert(own.isDelayed === false, `Own sent message should keep normal layout: ${JSON.stringify(own)}`);
});

// 4. Admin Remove / Cancel Temporary Speaking Restrictions
console.log('\n[Item 4] Admin Remove / Cancel Speaking Restrictions');
check('CommunityModerationCodec & Engine support authorized UNMUTE with replay protection (unmutedAt)', () => {
  assert(modKt.includes('data class Unmute('), 'Missing Command.Unmute in CommunityModeration.kt');
  assert(modKt.includes('"UNMUTE"'), 'Missing UNMUTE wire codec');
  assert(modKt.includes('unmutedAt'), 'Missing unmutedAt timestamp protection against replayed old MUTE frames');
});
check('KnitBridge exposes unmuteCommunityMember() and index.html renders #peerUnmuteBtn', () => {
  assert(bridge.includes('fun unmuteCommunityMember('), 'Missing unmuteCommunityMember in KnitBridge.kt');
  assert(html.includes('id="peerUnmuteBtn"'), 'Missing #peerUnmuteBtn in index.html');
});

// 5. Notification-Reply Restriction Bypass
console.log('\n[Item 5] Notification-Reply Restriction Bypass Enforcement');
check('NotificationActionReceiver blocks muted Community inline replies before mesh.sendChat', () => {
  assert(notifAction.includes('CommunityModerationEngine') || notifAction.includes('activeMuteFor'),
    'NotificationActionReceiver does not check CommunityModerationEngine before sending NEARBY reply!');
});
check('MessageNotifier hides Reply action when muted AND drops muted senders in post()', () => {
  assert(msgNotifier.includes('shouldHideCommunityMessage'),
    'MessageNotifier.post() does not filter muted senders — muted messages leak to other peers notifications!');
  assert(msgNotifier.includes('isMutedInPrefs'),
    'MessageNotifier.buildAndPost() still attaches Reply action when user is muted in Community!');
});

// 6. Notification Previews for Colored & Customized Message Bubbles
console.log('\n[Item 6] Notification Previews for Colored & Customized Bubbles');
check('DevBubbleColorCodec provides global non-anchored strip() and NotificationTextFormatter outputs clean text without raw tags or icon prefixes', () => {
  assert(bubbleCodec.includes('fun strip('), 'Missing global DevBubbleColorCodec.strip()');
  assert(!notifFmt.includes('"🎨 $cleanText"'), 'NotificationTextFormatter still injects 🎨 prefix into colored message notifications');
  assert(!notifFmt.includes('"✨ $cleanText"'), 'NotificationTextFormatter still injects ✨ prefix into styled message notifications');
});

// 7. Native Compose Blue Verification Badge (Option A)
console.log('\n[Item 7] Blue Verification Badge in Native Compose (Option A)');
check('LocalDevBadges CompositionLocal defined and provided at KnitApp root', () => {
  assert(fs.existsSync('app/src/main/java/app/getknit/knit/ui/components/DevBadges.kt'), 'Missing DevBadges.kt with LocalDevBadges');
  assert(knitApp.includes('LocalDevBadges provides'), 'KnitApp.kt does not provide LocalDevBadges');
});
check('PeerNameText renders inline blue verified badge when nodeId is verified in LocalDevBadges', () => {
  assert(peerNameText.includes('nodeId: String? = null'), 'PeerNameText missing optional nodeId parameter');
  assert(peerNameText.includes('hasDevVerifiedBadge'), 'PeerNameText does not read LocalDevBadges');
});
check('SettingsScreen ProfileHeaderRow and ProfileScreen display blue badge for own account', () => {
  assert(settingsScreen.includes('PeerNameText(') && settingsScreen.includes('header.nodeId'),
    'SettingsScreen ProfileHeaderRow still uses plain Text instead of PeerNameText with header.nodeId');
  assert(profileScreen.includes('PeerNameText(') || profileScreen.includes('DevVerifiedBadge('),
    'ProfileScreen does not render own blue verification badge');
});

console.log(`\nSummary: ${passed} passed, ${failed} failed`);
process.exit(failed > 0 ? 1 : 0);
