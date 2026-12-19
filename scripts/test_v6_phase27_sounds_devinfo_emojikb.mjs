import assert from 'node:assert/strict';
import fs from 'node:fs';

const html = fs.readFileSync('app/src/main/assets/web/index.html', 'utf8');
const knitApp = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/KnitApp.kt', 'utf8');
const settingsKt = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/settings/SettingsScreen.kt', 'utf8');
const devInfoKt = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/about/DeveloperInfoScreen.kt', 'utf8');
const customScreenKt = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt', 'utf8');
const enStrings = fs.readFileSync('app/src/main/res/values/strings.xml', 'utf8');
const arStrings = fs.readFileSync('app/src/main/res/values-ar/strings.xml', 'utf8');

function test(name, fn) {
  fn();
  console.log(`  PASS: ${name}`);
}

console.log('=== Phase 27: Custom Sounds, Native Developer Info & Docked Emoji Keyboard ===');

test('1. Replaced notification & call ringtone OGGs exist and match in-app notify.ogg', () => {
  const knitOgg = fs.readFileSync('app/src/main/res/raw/knit.ogg');
  const ringOgg = fs.readFileSync('app/src/main/res/raw/knit_ring.ogg');
  const webNotify = fs.readFileSync('app/src/main/assets/web/sounds/notify.ogg');
  assert.ok(knitOgg.subarray(0, 4).toString('ascii') === 'OggS', 'knit.ogg must be valid OGG');
  assert.ok(ringOgg.subarray(0, 4).toString('ascii') === 'OggS', 'knit_ring.ogg must be valid OGG');
  assert.ok(knitOgg.equals(webNotify), 'web notify.ogg must match res/raw/knit.ogg');
  assert.ok(html.includes("new Audio('sounds/notify.ogg')"), 'playNotificationSound must use sounds/notify.ogg');
});

test('2. Native DeveloperInfoScreen has independent AR/FR/EN switcher, OFPPT badge, and smart social links', () => {
  assert.ok(devInfoKt.includes('enum class DevInfoLang'), 'missing DevInfoLang enum');
  assert.ok(devInfoKt.includes('wavon_dev_info_prefs'), 'missing dedicated per-screen language prefs');
  assert.ok(devInfoKt.includes('LocalLayoutDirection provides layoutDirection'), 'missing independent RTL/LTR provider');
  assert.ok(devInfoKt.includes('By Stagiaire OFPPT'), 'missing OFPPT badge text');
  assert.ok(devInfoKt.includes('ISTA Maamora'), 'missing ISTA Maamora');
  assert.ok(devInfoKt.includes('https://www.tiktok.com/@deyaa__x?_r=1&_t=ZS-9CMhD47i7q2'), 'missing TikTok URL');
  assert.ok(devInfoKt.includes('https://wa.me/7DE?s=t'), 'missing WhatsApp URL');
  assert.ok(devInfoKt.includes('https://www.instagram.com/movi_roo'), 'missing Instagram URL');
  assert.ok(devInfoKt.includes('https://github.com/Deyaa488/messenger-clean'), 'missing GitHub project URL');
  assert.ok(fs.existsSync('app/src/main/res/drawable/ic_social_github.xml'), 'missing ic_social_github.xml');
  assert.ok(devInfoKt.includes('fun openSocialLink'), 'missing smart app-first/browser-fallback launcher');
  for (const res of [
    'app/src/main/res/drawable-nodpi/dev_deyaa_avatar.jpg',
    'app/src/main/res/drawable-nodpi/ic_ofppt_circle.png',
    'app/src/main/res/drawable/ic_social_tiktok.xml',
    'app/src/main/res/drawable/ic_social_whatsapp.xml',
    'app/src/main/res/drawable/ic_social_instagram.xml',
    'app/src/main/res/drawable/ic_verified_badge.xml',
  ]) {
    assert.ok(fs.existsSync(res), `missing drawable asset: ${res}`);
  }
});

test('3. Settings bottom button wired in both WebView #settingsModal and native SettingsScreen + legacy credits removed', () => {
  assert.ok(knitApp.includes('const val DEVELOPER_INFO = "developerInfo"'), 'KnitApp missing DEVELOPER_INFO route');
  assert.ok(knitApp.includes('"developerInfo" -> navController.navigate(Routes.DEVELOPER_INFO)'), 'KnitApp missing navigateFromCustomUi route');
  assert.ok(!knitApp.includes('DonateScreen'), 'KnitApp still references DonateScreen');
  assert.ok(!fs.existsSync('app/src/main/java/app/getknit/knit/ui/donate/DonateScreen.kt'), 'DonateScreen.kt must be deleted');
  assert.ok(settingsKt.includes('settings_app_and_dev_info_title'), 'SettingsScreen missing bottom Developer Info card');
  assert.ok(html.includes('id="openDeveloperInfoBtn"'), 'index.html missing #openDeveloperInfoBtn at bottom of settingsModal');
  assert.ok(html.includes("navigateToNativeScreen('developerInfo', null)"), 'index.html missing native developerInfo navigation');
  assert.ok(!enStrings.includes('Jeffrey Walter Mixon') && !arStrings.includes('Jeffrey Walter Mixon'), 'legacy author still in strings.xml');
  assert.ok(!enStrings.includes('donate_github_sponsors') && !arStrings.includes('donate_github_sponsors'), 'legacy donate strings still present');
});

test('4. Docked WhatsApp-style Emoji Keyboard has zero floating overrides, backspace, keyboard swap & BackHandler', () => {
  assert.ok(html.includes('id="i-keyboard"'), 'missing #i-keyboard icon symbol');
  assert.ok(html.includes('id="emojiBackspaceBtn"'), 'missing #emojiBackspaceBtn');
  assert.ok(html.includes('window.openEmojiPicker') && html.includes('window.closeEmojiPicker'), 'missing open/closeEmojiPicker');
  assert.ok(html.includes('overflow-x: hidden !important;'), '.emoji-grid must prevent horizontal overflow');
  assert.ok(html.includes('grid-template-columns: repeat(8, minmax(0, 1fr));'), '.emoji-grid must use 8 balanced columns');
  assert.ok(!/\.composer-tools-sheet,\s*\.emoji-picker,/.test(html), '.emoji-picker must not inherit floating sheet border-radius');
  assert.ok(html.includes('#chatActive.emoji-kb-open .scroll-bottom-btn'), 'missing scroll-bottom-btn lift when emoji keyboard open');
  assert.ok(customScreenKt.includes("document.getElementById('emojiPicker')"), 'BackHandler must close emojiPicker before leaving chat');
});

test('5. Deleting a message for me always prompts confirmation dialog first', () => {
  assert.ok(/function deleteMessageForMe\(msgId\)[\s\S]*?confirmDialog\(/.test(html), 'deleteMessageForMe must call confirmDialog before deleting');
});

console.log('ALL PHASE 27 CHECKS PASSED!');
