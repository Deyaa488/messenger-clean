import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const html = fs.readFileSync('app/src/main/assets/web/index.html', 'utf8');
let passed = 0;

function test(name, fn) {
  fn();
  passed++;
  console.log(`PASS: ${name}`);
}

test('1. Lightweight transparent WebP character asset exists and is < 40KB', () => {
  const st = fs.statSync('app/src/main/assets/web/privacy-char.webp');
  assert.ok(st.size > 1000 && st.size < 40 * 1024, `Unexpected asset size: ${st.size}`);
  assert.ok(html.includes('src="privacy-char.webp"'), 'privacyOverlay must reference privacy-char.webp');
});

test('2. Old #privacyBtn removed from + attachment sheet & #privacyOverlay scoped inside #chatActive', () => {
  const sheetStart = html.indexOf('id="composerToolsSheet"');
  const sheetEnd = html.indexOf('id="composerRow"', sheetStart);
  const sheet = html.slice(sheetStart, sheetEnd);
  assert.ok(!sheet.includes('id="privacyBtn"'), 'Old privacyBtn must be removed from + sheet');
  assert.ok(sheet.includes('data-i18n-en="Photo"') && sheet.includes('data-i18n-en="File"') && sheet.includes('data-i18n-en="Tiny Text"'), '+ tiles must have English i18n');

  const chatStart = html.indexOf('id="chatActive"');
  const mainEnd = html.indexOf('</main>', chatStart);
  const chatBlock = html.slice(chatStart, mainEnd);
  assert.ok(chatBlock.includes('id="privacyOverlay"'), 'privacyOverlay must be inside #chatActive so header & composer stay above it');
  assert.ok(chatBlock.includes('id="privacyExitBtn"'), 'Dedicated dismiss button must be inside #privacyOverlay');
});

test('3. Privacy Screen CSS: Liquid Glass compatible composer z-index, locked height, bottom-left char, top-right white bubble, GPU scale animation', () => {
  assert.ok(html.includes('height: var(--privacy-full-h, 100vh) !important;'), 'Overlay must lock full height against keyboard resize');
  assert.ok(html.includes('body.privacy-mode .composer {\n  z-index: 35 !important;\n}'), 'Composer must stay above overlay without overriding Liquid Glass position');
  assert.ok(html.includes('.privacy-stage') && html.includes('transform: scale(0.32);'), 'Stage must animate smoothly from small center scale');
  assert.ok(html.includes('.privacy-char-img') && html.includes('left: -8px;'), 'Character anchored bottom-left');
  assert.ok(html.includes('.privacy-speech-bubble') && html.includes('right: 16px;') && html.includes('background: #ffffff;'), 'Large white speech bubble at top-right');
});

test('4. Redesigned Apple-style Settings cards + iOS green toggle (#34C759) + hidden-until-enabled Privacy phrase input', () => {
  assert.ok(html.includes('background: #34C759 !important;'), 'iOS green active toggle color required');
  assert.ok(html.includes('cubic-bezier(0.34, 1.42, 0.64, 1)'), 'Spring toggle thumb animation required');
  assert.ok(html.includes('class="settings-card"') && html.includes('class="settings-group-title"'), 'Grouped Apple-style settings cards required');
  assert.ok(html.includes('id="privacyScreenToggle"') && html.includes('id="privacyPhraseWrap" hidden'), 'Privacy Screen toggle & hidden-by-default phrase wrapper required');
  assert.ok(html.includes('ممكن تشوف شوية لهيه عفاك') && html.includes('Could you look away for a sec, please?'), 'Default AR and EN privacy phrases required');
});

test('5. Full English localization audit: placeholders, View Once, Voice message, Nearby status, live refresh', () => {
  assert.ok(html.includes('data-i18n-placeholder-en="Search in messages..."'), 'Chat search placeholder must be localized');
  assert.ok(html.includes('data-i18n-placeholder-en="Search connected devices and contacts..."'), 'New chat search placeholder must be localized');
  assert.ok(html.includes('data-i18n-placeholder-en="Search emojis..."'), 'Emoji search placeholder must be localized');
  assert.ok(html.includes('data-i18n-en="View Once"'), 'View Once chip must be localized');
  assert.ok(html.includes("Searching for nearby devices..."), 'Nearby devices status must be localized');
  assert.ok(html.includes("Voice message"), 'Voice message label must be localized');
  assert.ok(html.includes("querySelectorAll('[data-i18n-placeholder-ar]')"), 'applyWebLanguage must update localized placeholders');
});

test('6. Peer Profile hero card click shortcut opens Security & Details', () => {
  assert.ok(html.includes('function openActivePeerSecurityDetails()'), 'Shared handler must exist');
  assert.ok(html.includes("_peerHero.classList.add('clickable-security')"), 'Profile hero must be clickable');
  assert.ok(html.includes("openActivePeerSecurityDetails();"), 'Clicking profile hero must invoke Security & Details');
});

test('7. Auto-dismiss Privacy Mode on chat exit and conversation switch', () => {
  assert.ok(html.includes("function closeChatOnMobile() { if (typeof setPrivacyMode === 'function') setPrivacyMode(false);"), 'closeChatOnMobile must turn off Privacy Mode');
  assert.ok(html.includes("window.selectConversation = function(...args)"), 'selectConversation wrapper must turn off Privacy Mode');
});

test('8. Behavioral execution: Bilingual Date Dividers (Today / Yesterday / Full weekday+date, dynamic over time)', () => {
  const m = html.match(/window\.formatMessageDateKey = function[\s\S]*?window\.formatChatDateDivider = function[\s\S]*?\n  \};/);
  assert.ok(m, 'Date divider functions must exist');
  const sandbox = {
    window: {},
    isEnLang: () => false,
    Date,
    String,
    Number,
    Math,
    isNaN,
  };
  vm.runInNewContext(m[0], sandbox);
  const now = new Date(2026, 11, 17, 15, 0, 0).getTime(); // Thu Dec 17 2026
  const todayTs = new Date(2026, 11, 17, 9, 30, 0).getTime();
  const yestTs = new Date(2026, 11, 16, 22, 15, 0).getTime();
  const olderSameYr = new Date(2026, 11, 14, 10, 0, 0).getTime(); // Mon Dec 14 2026
  const olderPrevYr = new Date(2025, 11, 14, 10, 0, 0).getTime(); // Sun Dec 14 2025

  // Arabic mode
  assert.equal(sandbox.window.formatChatDateDivider(todayTs, now), 'اليوم');
  assert.equal(sandbox.window.formatChatDateDivider(yestTs, now), 'الأمس');
  assert.equal(sandbox.window.formatChatDateDivider(olderSameYr, now), 'الإثنين، 14 ديسمبر');
  assert.equal(sandbox.window.formatChatDateDivider(olderPrevYr, now), 'الأحد، 14 ديسمبر 2025');

  // Dynamic rollover: 1 day later, todayTs becomes الأمس; 3 days later it becomes full date!
  const tomorrowNow = new Date(2026, 11, 18, 12, 0, 0).getTime();
  assert.equal(sandbox.window.formatChatDateDivider(todayTs, tomorrowNow), 'الأمس');
  const nextWeekNow = new Date(2026, 11, 24, 12, 0, 0).getTime();
  assert.equal(sandbox.window.formatChatDateDivider(todayTs, nextWeekNow), 'الخميس، 17 ديسمبر');

  // English mode
  sandbox.isEnLang = () => true;
  assert.equal(sandbox.window.formatChatDateDivider(todayTs, now), 'Today');
  assert.equal(sandbox.window.formatChatDateDivider(yestTs, now), 'Yesterday');
  assert.equal(sandbox.window.formatChatDateDivider(olderSameYr, now), 'Monday, Dec 14');
  assert.equal(sandbox.window.formatChatDateDivider(olderPrevYr, now), 'Sunday, Dec 14, 2025');
});

test('9. Behavioral execution: Context Menu clamping stays strictly inside viewport & closes on scroll', () => {
  const m = html.match(/window\.positionContextMenuSafely = function[\s\S]*?\n  \};/);
  assert.ok(m, 'positionContextMenuSafely must exist');
  const menu = { offsetWidth: 220, offsetHeight: 260, style: {}, getBoundingClientRect: () => ({ width: 220, height: 260 }) };
  const tallPhotoBubble = { getBoundingClientRect: () => ({ left: 20, top: 80, width: 320, bottom: 720, height: 640 }) };
  const sandbox = {
    window: { innerWidth: 390, innerHeight: 800, visualViewport: { width: 390, height: 800 } },
    document: {
      querySelector: (sel) => {
        if (sel === '.chat-header') return { offsetHeight: 60, getBoundingClientRect: () => ({ bottom: 60 }) };
        if (sel === '.composer') return { offsetHeight: 64, getBoundingClientRect: () => ({ top: 736 }) };
        if (sel.includes('data-msg-id')) return { querySelector: () => tallPhotoBubble };
        return null;
      },
      elementsFromPoint: () => [],
    },
    CSS: { escape: (s) => s },
    Math,
    String,
  };
  vm.runInNewContext(m[0], sandbox);
  sandbox.window.positionContextMenuSafely(menu, 380, 790, 'm1');
  const left = parseInt(menu.style.left, 10);
  const top = parseInt(menu.style.top, 10);
  assert.ok(left >= 12 && left + 220 <= 390 - 12, `Menu X out of bounds: ${left}`);
  assert.ok(top >= 68 && top + 260 <= 800 - 12, `Menu Y out of bounds: ${top}`);
  assert.ok(html.includes("msgsEl.addEventListener('scroll'") && html.includes('hideContextMenu()'), 'Scroll on #messages must close context menu');
});

console.log(`\nPhase 19 Privacy & UX test suite complete: ${passed}/9 passed.`);
