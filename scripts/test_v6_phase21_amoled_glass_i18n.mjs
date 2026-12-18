import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const html = fs.readFileSync(path.resolve('app/src/main/assets/web/index.html'), 'utf8');

// 1) AMOLED True Black Mode CSS + Settings Toggle + Boot Script + JS Controller
assert.ok(html.includes('[data-theme="dark"][data-amoled="true"]'), 'AMOLED dark theme CSS selector missing');
assert.ok(html.includes('id="amoledModeRow" hidden'), 'AMOLED settings row should be hidden by default in Light Mode');
assert.ok(html.includes('id="amoledModeToggle"'), 'AMOLED toggle switch missing');
assert.ok(html.includes("wavon_amoled_black_v1"), 'AMOLED localStorage persistence key missing');
assert.ok(html.includes("window._syncAmoledModeUI"), 'AMOLED sync hook missing in applyTheme');
assert.ok(html.includes('#141416'), 'AMOLED charcoal bubble/card contrast color missing');
console.log('[PASS] Phase 21.1: AMOLED True Black mode (CSS, Settings toggle, boot script, contrast)');

// 2) App-Wide Liquid Glass (Sidebar, Modals, Toasts, Emoji Picker, Search Bar, Android WebView override)
assert.ok(html.includes('body.liquid-glass .sidebar-header::before'), 'Sidebar floating progressive blur missing');
assert.ok(html.includes('body.liquid-glass .sidebar-header > .icon-btn'), 'Sidebar circular glass capsules missing');
assert.ok(html.includes('body.liquid-glass .sidebar > .search-wrap .search-input'), 'Sidebar glass search pill missing');
assert.ok(html.includes('body.liquid-glass .nearby-peers-bar'), 'Nearby peers bar glass style missing');
assert.ok(html.includes('body.liquid-glass .chat-header .chat-search-wrap .icon-btn'), 'In-chat search circular glass button missing');
assert.ok(html.includes('--lg-modal-blur: blur(34px)'), 'Rich dense frosted modal blur missing');
assert.ok(html.includes('body.native-app.liquid-glass .modal'), 'Android WebView native-app modal blur override missing');
assert.ok(html.includes('body.native-app.liquid-glass .context-menu'), 'Android WebView native-app context-menu blur override missing');
console.log('[PASS] Phase 21.2: App-wide Liquid Glass & Android WebView blur preservation');

// 3) Privacy Screen 3-tap Haptic Feedback + Pinned Banner z-index Protection
assert.ok(html.includes('navigator.vibrate(12)'), 'Privacy screen 3-tap haptic feedback missing');
assert.ok(html.includes('body.privacy-mode .pinned-msg-banner'), 'Privacy mode pinned banner z-index guard missing');
console.log('[PASS] Phase 21.3: Privacy screen 3-tap haptic & pinned banner isolation');

// 4) Full English Localization of + Modal, Create Group, Add Contact, Profile Modal & SVG Icon Protection
assert.ok(html.includes('data-i18n-en="Add Friend (QR / Link)"'), 'Add Friend button English i18n missing');
assert.ok(html.includes('data-i18n-en="Create Encrypted Group"'), 'Create Encrypted Group button English i18n missing');
assert.ok(html.includes('data-i18n-en="Create Group & Start Chat"'), 'Confirm Create Group button English i18n missing');
assert.ok(html.includes('data-i18n-en="Open QR Code & Invite Links"'), 'Open Native Add Contact English i18n missing');
assert.ok(html.includes('data-i18n-en="Show My QR Code & Link"'), 'Profile QR button English i18n missing');
assert.ok(html.includes('No discovered devices or matching contacts yet'), 'New chat empty state English i18n missing');
assert.ok(html.includes("if (el.querySelector('svg, [data-i18n-ar]')) return;"), 'applyWebLanguage SVG icon protection missing');
console.log('[PASS] Phase 21.4: Full English localization for modals & SVG icon protection');

// 5) Regression guard: NEVER override .sidebar position under body.liquid-glass (breaks mobile chat navigation!)
assert.ok(!/body\.liquid-glass\s+\.sidebar\s*\{[^}]*position\s*:\s*relative/i.test(html), 'body.liquid-glass .sidebar must NOT override position:absolute on mobile');
assert.ok(html.includes('body.privacy-mode .scroll-bottom-btn'), 'Privacy mode scroll-bottom-btn hide rule missing');
console.log('[PASS] Phase 21.5: Mobile sidebar navigation preserved under Liquid Glass + privacy scroll-btn hidden');
