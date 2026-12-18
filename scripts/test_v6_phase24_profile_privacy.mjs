import assert from 'node:assert/strict';
import fs from 'node:fs';

function read(path) {
  return fs.readFileSync(path, 'utf8');
}

const settingsStore = read('app/src/main/java/app/getknit/knit/data/settings/SettingsStore.kt');
const inboundSettings = read('app/src/main/java/app/getknit/knit/data/settings/InboundSettings.kt');
const conversations = read('app/src/main/java/app/getknit/knit/data/message/Conversations.kt');
const requestHold = read('app/src/main/java/app/getknit/knit/mesh/RequestHold.kt');
const meshManager = read('app/src/main/java/app/getknit/knit/mesh/MeshManager.kt');
const knitBridge = read('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt');
const indexHtml = read('app/src/main/assets/web/index.html');
const stringsEn = read('app/src/main/res/values/strings.xml');
const stringsAr = read('app/src/main/res/values-ar/strings.xml');

let passed = 0;
function test(name, fn) {
  fn();
  passed++;
  console.log(`PASS: ${name}`);
}

test('1. New users default to protected settings (openToChat=false, avatarVisibility=contacts)', () => {
  assert.ok(settingsStore.includes('override val openToChat: Flow<Boolean> = dataStore.data.map { it[KEY_OPEN_TO_CHAT] ?: false }'));
  assert.ok(settingsStore.includes('const val AVATAR_VISIBILITY_CONTACTS = "contacts"'));
  assert.ok(settingsStore.includes('const val AVATAR_VISIBILITY_EVERYONE = "everyone"'));
  assert.ok(settingsStore.includes('val avatarVisibility: Flow<String> = dataStore.data.map { normalizeAvatarVisibility(it[KEY_AVATAR_VISIBILITY]) }'));
});

test('2. MeshManager hides avatarHash in public cleartext broadcast when contacts-only, keeps E2EE CTL_PROFILE for contacts', () => {
  assert.ok(meshManager.includes('private suspend fun publicAvatarHash(): String?'));
  assert.ok(meshManager.includes('held.avatarHash != publicAvatarHash() ||'));
  assert.ok(meshManager.includes('avatarHash = publicAvatarHash(),'));
  // Sealed E2EE profile for confirmed contacts still uses real ownAvatarHash
  assert.ok(meshManager.includes('val avatarHash = settings.ownAvatarHash.first()'));
  assert.ok(meshManager.includes('val payload = currentProfilePayload(version, avatarHash)'));
});

test('3. Conversations & AcceptanceSnapshot enforce openToChat for stranger DMs', () => {
  assert.ok(inboundSettings.includes('val openToChat: Flow<Boolean>'));
  assert.ok(conversations.includes('allowDirectFromAnyone: Boolean = false'));
  assert.ok(conversations.includes('(allowDirectFromAnyone && kindFor(conversationId) == ConversationKind.DM)'));
  assert.ok(requestHold.includes('allowDirectFromAnyone = { settings.openToChat.first() }'));
});

test('4. KnitBridge removes onlineNeighbors DM bypass and routes unaccepted DMs to Message Requests', () => {
  assert.ok(!knitBridge.includes('|| (kind == ConversationKind.DM && cid in onlineNeighbors)'), 'Buggy onlineNeighbors bypass must be removed');
  assert.ok(knitBridge.includes('allowDirectFromAnyone = openToChat,'));
  assert.ok(knitBridge.includes('"avatarVisibility" -> {'));
  assert.ok(knitBridge.includes('settingsStore.setAvatarVisibility(value)'));
  assert.ok(knitBridge.includes('val avatarVisibility: String = SettingsStore.AVATAR_VISIBILITY_CONTACTS,'));
});

test('5. index.html Profile Modal has polished AR/EN copy, 2-option photo visibility, and zero hardcoded placeholder initial', () => {
  assert.ok(!indexHtml.includes('<div class="avatar xl" id="profileAvatar">أ</div>'));
  assert.ok(indexHtml.includes('id="avatarVisibilitySeg"'));
  assert.ok(indexHtml.includes('data-avatar-vis="contacts"'));
  assert.ok(indexHtml.includes('data-avatar-vis="everyone"'));
  assert.ok(indexHtml.includes('data-i18n-ar="جهات الاتصال فقط" data-i18n-en="Contacts only"'));
  assert.ok(indexHtml.includes('data-i18n-ar="الجميع" data-i18n-en="Everyone"'));
  assert.ok(indexHtml.includes('data-i18n-ar="الرسائل المباشرة من الجميع" data-i18n-en="Direct messages from anyone"'));
  assert.ok(indexHtml.includes("window.KnitNative.setNativeSetting('avatarVisibility', nextVis)"));
});

test('6. Native EN and AR strings.xml match the updated direct-messages copy', () => {
  assert.ok(stringsEn.includes('<string name="profile_open_to_chat_title">Direct messages from anyone</string>'));
  assert.ok(stringsAr.includes('<string name="profile_open_to_chat_title">الرسائل المباشرة من الجميع</string>'));
});

console.log(`\nPhase 24 Profile Privacy & Message Requests suite complete: ${passed}/6 passed.`);
