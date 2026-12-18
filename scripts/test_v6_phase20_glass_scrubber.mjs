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

test('1. Ugly sun/moon emojis removed from Light/Dark Mode tabs & replaced with clean inline SVGs', () => {
  const settingsStart = html.indexOf('id="settingsModal"');
  const settingsEnd = html.indexOf('id="tinyCustomModal"', settingsStart);
  const settingsBlock = html.slice(settingsStart, settingsEnd);
  assert.ok(!settingsBlock.includes('☀️') && !settingsBlock.includes('🌙'), 'No sun/moon emojis should remain in Settings theme tabs');
  assert.ok(settingsBlock.includes('class="theme-tab-icon"'), 'Clean inline SVG icons must be present on theme tabs');
  assert.ok(!html.includes("'☀️ الوضع العادي'"), 'EN_MAP must not restore sun emoji');
  assert.ok(!html.includes("'🌙 الوضع الليلي'"), 'EN_MAP must not restore moon emoji');
});

test('2. Liquid Glass floating top header: Apple progressive blur mask + separate rounded glass capsules + messages top padding', () => {
  assert.ok(html.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .chat-header::before'), 'Progressive blur pseudo-element must exist');
  assert.ok(html.includes('mask-image: linear-gradient(to bottom, #000 0%, #000 44%, rgba(0, 0, 0, 0.48) 74%, transparent 100%)'), 'Progressive top-to-bottom fade mask required');
  assert.ok(html.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .chat-header > .icon-btn'), 'Separate circular glass capsules for header buttons required');
  assert.ok(html.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .chat-header .chat-header-info'), 'Separate rounded glass capsule for contact name/status required');
  assert.ok(html.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .messages {\n  padding-top: 74px !important;\n}'), 'Messages must scroll behind floating header with safe top padding');
});

test('3. Context Menu Press-Drag-Release CSS: sliding highlight pill, item scale-up, emoji magnification & neighbor lift', () => {
  assert.ok(html.includes('.ctx-scrub-pill'), 'Sliding highlight pill CSS required');
  assert.ok(html.includes('.context-menu .context-item.scrub-hover') && html.includes('scale(1.045)'), 'Focused menu item must magnify smoothly');
  assert.ok(html.includes('.context-menu .reaction-btn.scrub-hover') && html.includes('scale(1.48) translateY(-7px)'), 'Focused emoji must magnify & lift smoothly');
  assert.ok(html.includes('.context-menu .reaction-btn.scrub-neighbor'), 'Adjacent emojis must subtly respond');
});

test('4. Behavioral execution: Press -> Drag over items -> Drag into emojis -> Haptic ticks -> Release activates exact item & Drag outside cancels', () => {
  const m = html.match(/\/\* ={10,}\n   PHASE 20:[\s\S]*?\}\)\(\);/);
  assert.ok(m, 'Phase 20 scrubber script block must exist');

  let vibrated = 0;
  let clicked = [];
  let hiddenCalls = 0;

  function makeClassList(initial = []) {
    const s = new Set(initial);
    return {
      add: (...c) => c.forEach(x => s.add(x)),
      remove: (...c) => c.forEach(x => s.delete(x)),
      toggle: (c, f) => (f ? s.add(c) : s.delete(c)),
      contains: (c) => s.has(c),
    };
  }

  const emojiBtns = ['❤️', '😂', '👍'].map((e, i) => ({
    emoji: e,
    classList: makeClassList(['reaction-btn']),
    getBoundingClientRect: () => ({ left: 100 + i * 44, top: 105, width: 40, height: 40, bottom: 145, right: 140 + i * 44 }),
    click: () => clicked.push('emoji:' + e),
  }));

  const menuItems = ['reply', 'copy', 'deleteMe'].map((act, i) => ({
    action: act,
    offsetTop: 54 + i * 42,
    offsetHeight: 40,
    classList: makeClassList(act === 'deleteMe' ? ['context-item', 'danger'] : ['context-item']),
    getBoundingClientRect: () => ({ left: 95, top: 154 + i * 42, width: 200, height: 40, bottom: 194 + i * 42, right: 295 }),
    click: () => clicked.push('item:' + act),
  }));

  const pill = {
    className: 'ctx-scrub-pill',
    classList: makeClassList(['ctx-scrub-pill']),
    style: {},
    setAttribute: () => {},
  };

  const reactRow = {
    getBoundingClientRect: () => ({ left: 95, top: 100, right: 295, bottom: 148 }),
    querySelectorAll: () => emojiBtns,
  };

  const menu = {
    classList: makeClassList(['context-menu', 'active']),
    getBoundingClientRect: () => ({ left: 90, top: 100, right: 300, bottom: 290 }),
    querySelector: (sel) => {
      if (sel === '.ctx-scrub-pill') return pill;
      if (sel === '.reaction-row') return reactRow;
      return null;
    },
    querySelectorAll: (sel) => {
      if (sel.includes('.context-item')) return menuItems;
      if (sel.includes('.reaction-btn')) return emojiBtns;
      return [];
    },
    insertBefore: () => {},
    contains: () => false,
  };

  const sandbox = {
    window: {},
    navigator: { vibrate: () => { vibrated++; } },
    Date,
    Math,
    Array,
    hideContextMenu: () => { hiddenCalls++; menu.classList.remove('active'); },
    document: {
      getElementById: (id) => (id === 'contextMenu' ? menu : null),
      createElement: () => pill,
      addEventListener: () => {},
    },
  };
  vm.runInNewContext(m[0], sandbox);
  const api = sandbox.window._ctxScrubTestApi;
  assert.ok(api, 'Scrubber test API must be exposed');

  // Scenario A: Long-press -> drag onto 'copy' -> release -> activates 'copy' with haptic
  api.arm(180, 170);
  api.move(180, 210); // over 'copy' (196..236)
  assert.ok(menuItems[1].classList.contains('scrub-hover'), 'copy item must be magnified/hovered');
  assert.ok(pill.classList.contains('visible'), 'sliding pill must be visible');
  assert.ok(vibrated >= 1, 'haptic tick must fire on item focus');
  api.release();
  assert.deepEqual(clicked, ['item:copy'], 'Releasing over copy must trigger copy');

  // Scenario B: Long-press -> drag up into emojis -> move right to 😂 -> release -> activates 😂
  clicked = [];
  api.arm(180, 210);
  api.move(164, 120); // over 😂 (144..184)
  assert.ok(emojiBtns[1].classList.contains('scrub-hover'), '😂 must be magnified');
  assert.ok(emojiBtns[0].classList.contains('scrub-neighbor') && emojiBtns[2].classList.contains('scrub-neighbor'), 'adjacent emojis must lift');
  api.release();
  assert.deepEqual(clicked, ['emoji:😂'], 'Releasing over 😂 must trigger 😂 reaction');

  // Scenario C: Long-press -> drag into menu -> drag outside menu -> release -> Apple-style cancel (closes menu, 0 actions)
  clicked = [];
  hiddenCalls = 0;
  menu.classList.add('active');
  api.arm(180, 170);
  api.move(180, 210); // enter menu
  api.move(20, 400);  // drag outside
  api.release();
  assert.deepEqual(clicked, [], 'Dragging outside and releasing must NOT trigger any action');
  assert.equal(hiddenCalls, 1, 'Dragging outside and releasing must close menu cleanly (Apple-style cancel)');

  // Scenario D: Long-press -> lift immediately without dragging -> menu stays open for classic tap
  hiddenCalls = 0;
  menu.classList.add('active');
  api.arm(180, 170);
  api.release();
  assert.equal(hiddenCalls, 0, 'Lifting finger without dragging must keep menu open');
});

console.log(`\nPhase 20 Liquid Glass Header & Press-Drag Scrubber test suite complete: ${passed}/4 passed.`);
