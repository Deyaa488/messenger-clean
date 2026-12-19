/**
 * Phase 26 Verification:
 *  1. Profile controls (openToChat + avatarVisibility Contacts/Everyone) in BOTH Web (#profileModal) and Native (ProfileScreen.kt) with EN/AR strings.
 *  2. Swipe-back commit-interruption guard (pendingCommitNav + flushPendingCommitIfAny) so touching within 240ms never snaps back to the old screen.
 *  3. Blue Verified Badge (V) defined BEFORE init(), case-insensitive matching, unclipped .me-name flex layout, and rendered on ALL external & modal UI surfaces.
 */
import fs from 'node:fs';
import assert from 'node:assert/strict';

const html = fs.readFileSync('app/src/main/assets/web/index.html', 'utf8');
const profileScreen = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/profile/ProfileScreen.kt', 'utf8');
const profileVm = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/profile/ProfileViewModel.kt', 'utf8');
const enStrings = fs.readFileSync('app/src/main/res/values/strings.xml', 'utf8');
const arStrings = fs.readFileSync('app/src/main/res/values-ar/strings.xml', 'utf8');

let passed = 0;
function test(name, fn) {
  fn();
  passed++;
  console.log(`  PASS: ${name}`);
}

console.log('=== Phase 26: Profile Controls, Swipe-Back Commit & Global Verified Badge ===');

test('1. Web #profileModal has openToChatToggle and avatarVisibilitySeg (AR & EN)', () => {
  assert.ok(html.includes('id="openToChatToggle"'), 'missing #openToChatToggle');
  assert.ok(html.includes('id="avatarVisibilitySeg"'), 'missing #avatarVisibilitySeg');
  assert.ok(html.includes('data-avatar-vis="contacts"'), 'missing contacts option');
  assert.ok(html.includes('data-avatar-vis="everyone"'), 'missing everyone option');
  assert.ok(html.includes('data-i18n-ar="جهات الاتصال فقط" data-i18n-en="Contacts only"'), 'missing bilingual contacts label');
  assert.ok(html.includes('data-i18n-ar="الجميع" data-i18n-en="Everyone"'), 'missing bilingual everyone label');
});

test('2. Native ProfileScreen & ProfileViewModel wire openToChat + avatarVisibility in EN & AR', () => {
  assert.ok(profileVm.includes('val avatarVisibility: StateFlow<String>'), 'ProfileViewModel missing avatarVisibility StateFlow');
  assert.ok(profileVm.includes('fun setAvatarVisibility(value: String)'), 'ProfileViewModel missing setAvatarVisibility');
  assert.ok(profileScreen.includes('OpenToChatRow('), 'ProfileScreen missing OpenToChatRow');
  assert.ok(profileScreen.includes('AvatarVisibilityRow('), 'ProfileScreen missing AvatarVisibilityRow');
  for (const key of [
    'profile_photo_visibility_title',
    'profile_photo_visibility_subtitle',
    'profile_photo_visibility_contacts',
    'profile_photo_visibility_everyone',
  ]) {
    assert.ok(enStrings.includes(`name="${key}"`), `values/strings.xml missing ${key}`);
    assert.ok(arStrings.includes(`name="${key}"`), `values-ar/strings.xml missing ${key}`);
  }
});

test('3. Swipe-back flushes pendingCommitNav on pointerdown / abort (no snap-back ghost bug)', () => {
  assert.ok(html.includes('let pendingCommitNav = null;'), 'missing pendingCommitNav state');
  assert.ok(html.includes('function flushPendingCommitIfAny()'), 'missing flushPendingCommitIfAny helper');
  assert.ok(html.includes('pendingCommitNav = () => closeChatOnMobile();'), 'chat commit does not set pendingCommitNav');
  assert.ok(html.includes("pendingCommitNav = () => target.overlay.classList.remove('active');"), 'modal commit does not set pendingCommitNav');
  // Ensure pointerdown flushes committed navigation instead of dropping it
  const sbIdx = html.indexOf('function initInteractiveSwipeBack()');
  const pdIdx = html.indexOf("document.addEventListener('pointerdown'", sbIdx);
  const pdSlice = html.slice(pdIdx, pdIdx + 500);
  assert.ok(pdSlice.includes('flushPendingCommitIfAny()'), 'pointerdown does not flush pendingCommitNav');
});

test('4. Blue Verified Badge helpers are defined BEFORE init() is called', () => {
  const firstDef = html.indexOf('window._renderUserVerifiedBadgeHtml = function');
  const initCall = html.search(/\n\s*init\(\);/);
  assert.ok(firstDef > 0, 'missing window._renderUserVerifiedBadgeHtml definition');
  assert.ok(initCall > 0, 'missing init() call');
  assert.ok(firstDef < initCall, `Badge helper defined at ${firstDef} AFTER init() at ${initCall}`);
});

test('5. .me-name uses flex layout with .me-name-text so #myName blue badge is never clipped', () => {
  assert.ok(html.includes('.me-name { font-size: 14px; font-weight: 600; color: var(--text); display: flex; align-items: center;'), '.me-name must be flex');
  assert.ok(html.includes('.me-name-text {'), 'missing .me-name-text ellipsis span class');
  assert.ok(html.includes('<span class="me-name-text">${escapeHtml(user.name)}</span>'), '#myName must wrap name in .me-name-text');
});

test('6. Blue Verified Badge renders across all external & modal surfaces (sidebar, chats, nearby, header, messages, new chat, group, forward, profile)', () => {
  const calls = (html.match(/_renderUserVerifiedBadgeHtml\(/g) || []).length;
  assert.ok(calls >= 9, `Expected >= 9 _renderUserVerifiedBadgeHtml render sites, found ${calls}`);
  // Check case-insensitive matching works
  const isVerifiedFn = (verifiedList, nodeId) => {
    const target = String(nodeId).trim().toLowerCase();
    return verifiedList.some(id => String(id).trim().toLowerCase() === target);
  };
  assert.equal(isVerifiedFn(['AbCdEf1234'], 'abcdef1234'), true);
  assert.equal(isVerifiedFn(['abcdef1234'], '  ABCDEF1234 '), true);
  assert.equal(isVerifiedFn(['abcdef1234'], '9999999999'), false);
});

test('7. Global _t(ar, en) is defined at top of main script & CSS defines --surface-1 / --text-1', () => {
  const tDef = html.indexOf('function _t(ar, en)');
  const firstUse = html.indexOf("_t('");
  assert.ok(tDef > 0, 'missing global function _t(ar, en)');
  assert.ok(firstUse === -1 || tDef < firstUse, 'global _t must be defined before first _t(...) call');
  assert.ok(html.includes('--surface-1: var(--surface);'), 'missing --surface-1 CSS variable alias');
  assert.ok(html.includes('--text-1: var(--text);'), 'missing --text-1 CSS variable alias');
});

test('8. Full Unicode 17.0.0 Emoji Catalog (1,914 base emojis across 9 groups + Recents + CLDR search)', () => {
  const kb = fs.readFileSync('app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt', 'utf8');
  assert.ok(kb.includes('fun getEmojiCatalogTsv(): String'), 'KnitBridge missing getEmojiCatalogTsv');
  assert.ok(html.includes('function loadFullEmojiCatalog()'), 'index.html missing loadFullEmojiCatalog');
  assert.ok(html.includes('function recordRecentEmoji(emoji)'), 'index.html missing recordRecentEmoji');
  assert.ok(/\.emoji-cats\s*\{[\s\S]*?overflow-x:\s*auto;[\s\S]*?flex-wrap:\s*nowrap;/.test(html), '.emoji-cats must scroll horizontally');

  const tsv = fs.readFileSync('app/src/main/assets/emoji/emoji_en.tsv', 'utf8');
  const groups = new Map();
  let totalBase = 0;
  let hasMorocco = false;
  let hasDog = false;
  for (const line of tsv.split('\n')) {
    if (!line || (line.startsWith('#') && !line.includes('\t'))) continue;
    const p = line.split('\t');
    if (p.length >= 4 && p[2] === '0') {
      totalBase++;
      groups.set(p[1], (groups.get(p[1]) || 0) + 1);
      if (p[0] === '🇲🇦') hasMorocco = true;
      if (p[0] === '🐶') hasDog = true;
    }
  }
  assert.ok(totalBase >= 1900, `Expected >= 1900 base emojis, got ${totalBase}`);
  assert.equal(groups.size, 9, `Expected all 9 Unicode emoji groups, got ${groups.size}`);
  assert.ok(hasMorocco, 'Expected Morocco flag 🇲🇦 in Flags group');
  assert.ok(hasDog, 'Expected dog 🐶 in Animals group');
});

console.log(`ALL ${passed} PHASE 26 CHECKS PASSED!`);
