import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';

const REPO = process.cwd();
const htmlPath = path.join(REPO, 'app/src/main/assets/web/index.html');
const html = fs.readFileSync(htmlPath, 'utf8');

const read = (rel) => fs.readFileSync(path.join(REPO, rel), 'utf8');
const messageNotifierKt = read('app/src/main/java/app/getknit/knit/notifications/MessageNotifier.kt');
const knitBridgeKt = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const customScreenKt = read('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt');
const communityModKt = read('app/src/main/java/app/getknit/knit/data/CommunityModeration.kt');
const encryptionKt = read('app/src/main/java/app/getknit/knit/ui/verify/EncryptionSection.kt');
const profileDetailsKt = read('app/src/main/java/app/getknit/knit/ui/profile/ProfileDetailsScreen.kt');
const knitAppKt = read('app/src/main/java/app/getknit/knit/KnitApplication.kt');
const notifFormatterKt = read('app/src/main/java/app/getknit/knit/notifications/NotificationTextFormatter.kt');
const updateModelKt = read('app/src/main/java/app/getknit/knit/update/UpdateAnnouncement.kt');
const updateValKt = read('app/src/main/java/app/getknit/knit/update/UpdateAnnouncementValidator.kt');

let passed = 0;
let failed = 0;

function test(name, fn) {
  try {
    fn();
    console.log(`PASS: ${name}`);
    passed += 1;
  } catch (err) {
    console.error(`FAIL: ${name}\n  ${err && err.stack ? err.stack : err}`);
    failed += 1;
  }
}

// =========================================================================
// PRIORITY 1: Notification Lifecycle & Read-State Synchronization
// =========================================================================
test('P1.1: MessageNotifier records per-conversation lastClearedAt and guards post() under lock', () => {
  assert.match(messageNotifierKt, /private val lastClearedAt = HashMap<String, Long>\(\)/);
  assert.match(messageNotifierKt, /val clearedWatermark = lastClearedAt\[conversation\.conversationId\] \?: 0L/);
  assert.match(messageNotifierKt, /if \(clearedWatermark > 0L && incoming\.sentAt in 1L\.\.clearedWatermark\)/);
  assert.match(messageNotifierKt, /lastClearedAt\[conversationId\] = maxOf\(prev, nowMs\)/);
  // clearConversation only cancels the specific conversation's tags, preserving other unread threads
  assert.match(messageNotifierKt, /val tags = listOf\(tagFor\(conversationId, false\), tagFor\(conversationId, true\)\)/);
});

test('P1.2: CustomMessengerScreen injects Notifier and KnitBridge syncs visible & cleared conversations', () => {
  assert.match(customScreenKt, /val notifier = koinInject<Notifier>\(\)/);
  assert.match(customScreenKt, /notifier = notifier,/);
  assert.match(knitBridgeKt, /private val notifier: Notifier\? = null/);
  assert.match(knitBridgeKt, /fun setActiveConversationVisible\(conversationId: String\)/);
  assert.match(knitBridgeKt, /notifier\?\.setVisibleConversation\(conversationId\)/);
  assert.match(knitBridgeKt, /notifier\?\.clearConversation\(conversationId\)/);
  assert.match(knitBridgeKt, /notifier\?\.setVisibleConversation\(null\)/);
  assert.match(html, /window\.KnitNative\.setActiveConversationVisible/);
  assert.match(html, /document\.addEventListener\('visibilitychange'/);
});

// =========================================================================
// PRIORITY 2: Developer Verification Badge Across Every Profile Surface
// =========================================================================
test('P2: Security & Details (EncryptionSection) renders PeerNameText with peer.nodeId without privilege leakage', () => {
  assert.match(encryptionKt, /val nodeId: String\? = null/);
  assert.match(encryptionKt, /PeerNameText\(\s*text = peer\.displayName,\s*nodeId = peer\.nodeId,/);
  assert.match(profileDetailsKt, /nodeId = state\.nodeId,/);
  // Viewing badge never unlocks admin/moderation controls
  assert.doesNotMatch(encryptionKt, /promoteModerator|demoteModerator|devUnlocked/);
});

// =========================================================================
// PRIORITY 3: Reactions Reliability (Idempotent, Read-Only Load, Zero Scroll Jump)
// =========================================================================
test('P3.1: KnitBridge.toggleReaction delegates atomic toggle to MeshManager under per-message mutex & reconciles from Room', () => {
  assert.match(knitBridgeKt, /reactionMutexes\.computeIfAbsent\(msgId\)/);
  assert.match(knitBridgeKt, /reactionRepository[\s\S]*?\.observeReactionsFor\(msg\.id\)/);
});

test('P3.2: index.html patches reactions in-place (updateMessageReactionsInDom) with in-flight lock and zero scroll jump', () => {
  assert.match(html, /function buildReactionsHtml\(m/);
  assert.match(html, /function updateMessageReactionsInDom\(msgId, msg/);
  assert.match(html, /const _reactionInFlight = new Map\(\);/);
  assert.match(html, /const isReactionOnlyUpdate = \(/);
  // onReactionConfirmed must NOT call renderMessages()
  const confirmedBlock = html.slice(html.indexOf('onReactionConfirmed:'), html.indexOf('onReactionFailed:'));
  assert.match(confirmedBlock, /updateMessageReactionsInDom\(msg\.id, msg\)/);
  assert.doesNotMatch(confirmedBlock, /renderMessages\(/);
});

test('P3.3: Behavioral check — applyUserReactionUpdate enforces one active reaction per user per message & idempotent toggle', () => {
  const start = html.indexOf('function applyUserReactionUpdate(');
  const end = html.indexOf('function buildReactionsHtml(');
  assert.ok(start > 0 && end > start, 'applyUserReactionUpdate block must exist');
  const fnCode = html.slice(start, end);
  const sandbox = {};
  vm.runInNewContext(fnCode, sandbox);
  let entries = [];
  // Add 👍
  entries = sandbox.applyUserReactionUpdate(entries, '👍', 'me', true);
  assert.equal(entries.length, 1);
  assert.equal(entries[0].emoji, '👍');
  // Idempotent re-add 👍
  entries = sandbox.applyUserReactionUpdate(entries, '👍', 'me', true);
  assert.equal(entries.length, 1);
  // Replace with ❤️ (must keep only 1 active reaction per user)
  entries = sandbox.applyUserReactionUpdate(entries, '❤️', 'me', true);
  assert.equal(entries.length, 1);
  assert.equal(entries[0].emoji, '❤️');
  // Peer adds 🔥 (must not clobber 'me')
  entries = sandbox.applyUserReactionUpdate(entries, '🔥', 'peerA', true);
  assert.equal(entries.length, 2);
  // Remove 'me' ❤️
  entries = sandbox.applyUserReactionUpdate(entries, '❤️', 'me', false);
  assert.equal(entries.length, 1);
  assert.equal(entries[0].userId, 'peerA');
});

// =========================================================================
// PRIORITY 4: Eliminate Startup Language Flash
// =========================================================================
test('P4: KnitApplication warms AppLocaleManager, CustomMessengerScreen passes ?lang=, index.html blocks flash pre-paint', () => {
  assert.match(knitAppKt, /AppLocaleManager\.getLanguage\(this\)/);
  assert.match(customScreenKt, /val initialLang = AppLocaleManager\.getLanguage\(context\)/);
  assert.match(customScreenKt, /file:\/\/\/android_asset\/web\/index\.html\?lang=\$initialLang/);
  assert.match(html, /function preInitAppLanguage\(\)/);
  assert.match(html, /html\[data-i18n-pending="1"\] body \{ opacity: 0 !important; \}/);
  assert.match(html, /document\.documentElement\.removeAttribute\('data-i18n-pending'\);/);
});

test('P4.2: Behavioral check — preInitAppLanguage sets lang=en dir=ltr immediately from ?lang=en before body paint', () => {
  const m = html.match(/<script>\s*(\(function preInitAppLanguage\(\)[\s\S]*?\)\(\);)\s*<\/script>/);
  assert.ok(m, 'preInitAppLanguage script must exist in <head>');
  const attrs = {};
  const root = {
    lang: 'ar',
    dir: 'rtl',
    setAttribute(k, v) { attrs[k] = v; },
    removeAttribute(k) { delete attrs[k]; },
  };
  const store = new Map();
  vm.runInNewContext(m[1], {
    window: { location: { search: '?lang=en' }, KnitNative: null },
    document: { documentElement: root },
    localStorage: { getItem: (k) => store.get(k) || null, setItem: (k, v) => store.set(k, v) },
  });
  assert.equal(root.lang, 'en');
  assert.equal(root.dir, 'ltr');
  assert.equal(attrs['data-i18n-pending'], '1');
});

// =========================================================================
// PRIORITY 5: Immediate Community Ban Enforcement
// =========================================================================
test('P5: CommunityModerationEngine emits live stateFlow, KnitBridge collects it & pushes live JS updates', () => {
  assert.match(communityModKt, /val stateFlow: StateFlow<ModerationSnapshot> = _stateFlow\.asStateFlow\(\)/);
  assert.match(communityModKt, /_stateFlow\.value = current/);
  assert.match(knitBridgeKt, /moderationEngine\.stateFlow\.collect/);
  assert.match(knitBridgeKt, /pushModerationUpdateToJs\(\)/);
  assert.match(html, /if \(sendBtnEl\) sendBtnEl\.disabled = true;/);
  assert.match(html, /if \(voiceBtnEl\) voiceBtnEl\.disabled = true;/);
});

// =========================================================================
// PRIORITY 6: Admin-Only Message Appearance Controls + 3-Second Pin
// =========================================================================
test('P6.1: Admin-only composer (+) tile #devBubbleStyleBtn exists, hidden by default, synced to unlock+enabled', () => {
  assert.match(html, /id="devBubbleStyleBtn" data-tool="bubbleStyle"[^>]*hidden/);
  assert.match(html, /function syncAdminBubbleTileVisibility\(\)/);
  assert.match(html, /tile\.hidden = !\(isUnlocked\(\) && isBubbleCmdOn\(\)\);/);
  // ./ trigger preserved
  assert.ok(html.includes("if (val === './' || /(?:^|\\s)\\.\\/$/.test(val)) openDevColorSheet();"));
});

test('P6.2: Redesigned #devColorSheet uses opaque var(--modal-bg), removes hex codes, and pins at exactly 2000ms', () => {
  assert.match(html, /\.dev-color-sheet-panel \{[^}]*background: var\(--modal-bg\);/);
  assert.match(html, /transition: stroke-dashoffset 2s linear;/);
  assert.doesNotMatch(html, /transition: width 5s linear;/);
  const rsIdx = html.indexOf('function renderDevColorSheet()');
  const sheetFn = html.slice(rsIdx, html.indexOf('syncDevChipBar();', rsIdx));
  assert.doesNotMatch(sheetFn, /dev-color-hex/);
  assert.doesNotMatch(sheetFn, />RESET</);
  assert.doesNotMatch(sheetFn, />FX</);
  assert.match(html, /Press & hold 2s/);
  assert.match(html, /ثانيتين/);
  const pinFn = html.slice(html.indexOf('function wireDevColorSheet2sPin()'), html.indexOf("document.getElementById('devColorSheetClose')"));
  assert.match(pinFn, /\}, 2000\);/);
  assert.doesNotMatch(pinFn, /\}, 5000\);/);
});

// =========================================================================
// PRIORITY 7: Fix Developer Badge Clipping in Conversation Headers
// =========================================================================
test('P7: Conversation header uses flex container + ellipsized text span + flex-shrink:0 badge', () => {
  assert.match(html, /\.chat-header-name \{[^}]*display: flex;[^}]*min-width: 0;/);
  assert.match(html, /\.chat-header-name-text \{[^}]*text-overflow: ellipsis;[^}]*white-space: nowrap;/);
  assert.match(html, /\.chat-header-name \.dev-verified-badge,[\s\S]*?flex-shrink: 0;/);
  assert.match(html, /<span class="chat-header-name-text">\$\{escapeHtml\(displayTitle\)\}<\/span>\$\{goldBadge\}/);
});

// =========================================================================
// PRIORITY 8: Important System Notifications Center
// =========================================================================
test('P8: System Notifications Center bell button, modal, deduplication, persistence & AR/EN localization', () => {
  assert.match(html, /id="systemNotifBtn"/);
  assert.match(html, /id="systemNotifBadge"/);
  assert.match(html, /id="systemNotifModal"/);
  assert.match(html, /id="systemNotifList"/);
  assert.match(html, /knit_system_notifications_v1/);
  assert.match(html, /window\.KnitBridge\.onSystemNotification = function/);
  assert.match(html, /window\.SystemNotifications = \{ add, markAllRead, dismiss, open, close, render, unreadCount/);
});

// =========================================================================
// PRIORITY 9: Future Bluetooth-Based Update Announcement Discovery (Foundation Only)
// =========================================================================
test('P9: Safe UpdateAnnouncement foundation (model, codec, fail-closed verifier, version/expiry/dedup/rate-limit, NO APK transfer)', () => {
  assert.match(updateModelKt, /data class UpdateAnnouncement\(/);
  assert.match(updateModelKt, /object UpdateAnnouncementCodec/);
  assert.match(updateModelKt, /\\u2063UPD:/);
  assert.match(updateValKt, /object FailClosedUpdateSignatureVerifier : UpdateSignatureVerifier/);
  assert.match(updateValKt, /override fun verify\(announcement: UpdateAnnouncement\): Boolean = false/);
  assert.match(updateValKt, /UpdateRejectionReason\.EXPIRED/);
  assert.match(updateValKt, /UpdateRejectionReason\.NOT_NEWER/);
  assert.match(updateValKt, /UpdateRejectionReason\.INCOMPATIBLE/);
  assert.match(updateValKt, /UpdateRejectionReason\.DUPLICATE/);
  assert.match(updateValKt, /UpdateRejectionReason\.RATE_LIMITED/);
  assert.match(updateValKt, /UpdateRejectionReason\.UNAUTHENTICATED/);
  assert.match(notifFormatterKt, /UpdateAnnouncementCodec\.isUpdateControl\(t\)/);
  assert.match(knitBridgeKt, /fun handleDiscoveredUpdateAnnouncement\(/);
  // Explicitly NO APK download/install logic
  assert.doesNotMatch(updateModelKt + updateValKt, /ACTION_INSTALL_PACKAGE|PackageInstaller|DownloadManager|\.apk/i);
});

// =========================================================================
// GLOBAL INTEGRITY: All <script> blocks in index.html must parse cleanly
// =========================================================================
test('Global: All inline <script> blocks in index.html have valid JavaScript syntax', () => {
  const scripts = [...html.matchAll(/<script\b[^>]*>([\s\S]*?)<\/script>/gi)];
  assert.ok(scripts.length >= 2, 'Expected at least 2 inline script blocks');
  scripts.forEach((m, idx) => {
    const code = m[1].trim();
    if (!code) return;
    new vm.Script(code, { filename: `index.html#script-${idx}` });
  });
});

console.log(`\nPhase 8 test summary: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
