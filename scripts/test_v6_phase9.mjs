import fs from 'fs';
import path from 'path';
import vm from 'vm';
import assert from 'assert';
import { fileURLToPath } from 'url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(__dirname, '..');

const indexHtml = fs.readFileSync(path.join(root, 'app/src/main/assets/web/index.html'), 'utf8');
const knitBridgeKt = fs.readFileSync(path.join(root, 'app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt'), 'utf8');
const meshManagerKt = fs.readFileSync(path.join(root, 'app/src/main/java/app/getknit/knit/mesh/MeshManager.kt'), 'utf8');
const reactionRepoKt = fs.readFileSync(path.join(root, 'app/src/main/java/app/getknit/knit/data/ReactionRepository.kt'), 'utf8');
const inboundPipelineKt = fs.readFileSync(path.join(root, 'app/src/main/java/app/getknit/knit/mesh/InboundPipeline.kt'), 'utf8');
const settingsStoreKt = fs.readFileSync(path.join(root, 'app/src/main/java/app/getknit/knit/data/settings/SettingsStore.kt'), 'utf8');

let passed = 0;
let failed = 0;

function test(name, fn) {
  try {
    fn();
    console.log(`  PASS: ${name}`);
    passed++;
  } catch (err) {
    console.error(`  FAIL: ${name}\n    ${err.message}`);
    failed++;
  }
}

function extractFunction(src, fnName) {
  const start = src.indexOf(`function ${fnName}(`);
  if (start < 0) throw new Error(`Function ${fnName} not found`);
  let depth = 0;
  let inBrace = false;
  for (let i = start; i < src.length; i++) {
    const ch = src[i];
    if (ch === '{') { depth++; inBrace = true; }
    else if (ch === '}') {
      depth--;
      if (inBrace && depth === 0) return src.slice(start, i + 1);
    }
  }
  throw new Error(`Unbalanced braces for ${fnName}`);
}

console.log('=== Phase 9: Liquid Glass Composer Lifecycle & Deep Reaction Matrix ===\n');

// ============================================================
// PART 1: LIQUID GLASS COMPOSER LIFECYCLE
// ============================================================
console.log('--- Part 1: Liquid Glass Composer Lifecycle ---');

test('LG-1: Reuses existing single Liquid Glass setting (no duplicate preference, default false)', () => {
  const keyMatches = settingsStoreKt.match(/KEY_LIQUID_GLASS/g) || [];
  assert(keyMatches.length >= 2, 'Expected KEY_LIQUID_GLASS in SettingsStore.kt');
  assert(settingsStoreKt.includes('dataStore.data.map { it[KEY_LIQUID_GLASS] ?: false }'), 'Expected Liquid Glass disabled by default');
  assert(knitBridgeKt.includes('fun getLiquidGlassEnabled(): Boolean'), 'Expected getLiquidGlassEnabled bridge');
  assert(knitBridgeKt.includes('fun setLiquidGlassEnabled(enabled: Boolean)'), 'Expected setLiquidGlassEnabled bridge');
  assert(knitBridgeKt.includes('fun pushLiquidGlassState(enabled: Boolean)'), 'Expected pushLiquidGlassState bridge');
  const toggleMatches = indexHtml.match(/id="liquidGlassToggle"/g) || [];
  assert.strictEqual(toggleMatches.length, 1, 'Expected exactly one #liquidGlassToggle in index.html');
});

test('LG-2: CSS enforces stacking context isolation and active-conversation scoping', () => {
  assert(indexHtml.includes('.chat { flex: 1 1 0; min-width: 0; display: flex; flex-direction: column; background: var(--chat-bg); overflow: hidden; position: relative; isolation: isolate; }'), '.chat must isolate stacking context');
  assert(indexHtml.includes('.chat-active { display: flex; flex-direction: column; height: 100%; min-height: 0; overflow: hidden; isolation: isolate; }'), '.chat-active must isolate stacking context');
  assert(indexHtml.includes('.chat-active[hidden] { display: none !important; }'), '.chat-active[hidden] must force display:none');
  assert(indexHtml.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .composer {'), 'Liquid Glass .composer must be scoped to active visible conversation');
  assert(indexHtml.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .messages {'), 'Liquid Glass .messages padding must be scoped to active visible conversation');
  assert(indexHtml.includes('body.liquid-glass.chat-view-active #chatActive:not([hidden]) .scroll-bottom-btn {'), 'Liquid Glass .scroll-bottom-btn must be scoped to active visible conversation');
  assert(!indexHtml.includes('\n    body.liquid-glass .composer {'), 'Unscoped body.liquid-glass .composer rule must be removed');
});

test('LG-3: Behavioral lifecycle simulation (list -> chat A -> leave -> chat B -> disable)', () => {
  const fnNames = [
    'isConversationComposerActive',
    'syncLiquidGlassComposerMetrics',
    'deactivateLiquidGlassComposer',
    'activateLiquidGlassComposer',
    'syncLiquidGlassComposerLifecycle',
  ];
  const fnCode = fnNames.map(n => extractFunction(indexHtml, n)).join('\n');
  const applyStart = indexHtml.indexOf('window.applyLiquidGlassAppearance = function(enabled)');
  const applyEnd = indexHtml.indexOf('try {\n    if (window.KnitNative && typeof window.KnitNative.getLiquidGlassEnabled', applyStart);
  assert(applyStart > 0 && applyEnd > applyStart, 'Could not locate applyLiquidGlassAppearance block');
  const applyCode = indexHtml.slice(applyStart, applyEnd);

  function makeClassList(initial = []) {
    const s = new Set(initial);
    return {
      add: (c) => s.add(c),
      remove: (c) => s.delete(c),
      contains: (c) => s.has(c),
      toggle: (c, force) => (force === undefined ? (s.has(c) ? (s.delete(c), false) : (s.add(c), true)) : (force ? (s.add(c), true) : (s.delete(c), false))),
    };
  }

  let activeObservers = 0;
  let totalCreatedObservers = 0;
  class MockResizeObserver {
    constructor(cb) { this.cb = cb; this.connected = false; totalCreatedObservers++; }
    observe() { if (!this.connected) { this.connected = true; activeObservers++; } }
    disconnect() { if (this.connected) { this.connected = false; activeObservers--; } }
  }

  const cssVars = new Map();
  const chatActiveEl = { hidden: true };
  const chatEmptyEl = { hidden: false };
  const sidebarEl = { classList: makeClassList([]) }; // visible on mobile list
  const composerEl = { getBoundingClientRect: () => ({ height: 84 }) };
  const messagesEl = { scrollHeight: 1000, scrollTop: 920, clientHeight: 80 };
  const lgToggleEl = { classList: makeClassList([]), attrs: {}, setAttribute(k, v) { this.attrs[k] = v; } };

  const sandbox = {
    window: { innerWidth: 400 },
    state: { activeConversationId: null },
    uiState: { hasUserOpenedChat: false },
    localStorage: { _m: {}, setItem(k, v) { this._m[k] = v; }, getItem(k) { return this._m[k] || null; } },
    requestAnimationFrame: (cb) => cb(),
    ResizeObserver: MockResizeObserver,
    document: {
      body: { classList: makeClassList(['native-app']) },
      documentElement: {
        style: {
          setProperty: (k, v) => cssVars.set(k, v),
          removeProperty: (k) => cssVars.delete(k),
        },
      },
      getElementById: (id) => ({
        chatActive: chatActiveEl,
        chatEmpty: chatEmptyEl,
        sidebar: sidebarEl,
        composer: composerEl,
        messages: messagesEl,
        liquidGlassToggle: lgToggleEl,
      }[id] || null),
    },
  };
  vm.createContext(sandbox);
  vm.runInContext(`let _lgComposerResizeObserver = null;\n${fnCode}\n${applyCode}`, sandbox);

  // Step 1: Enable Liquid Glass while on conversation list -> composer must stay INACTIVE
  sandbox.window.applyLiquidGlassAppearance(true);
  assert.strictEqual(sandbox.document.body.classList.contains('liquid-glass'), true);
  assert.strictEqual(sandbox.document.body.classList.contains('chat-view-active'), false, 'Must not activate chat-view-active on conversation list');
  assert.strictEqual(activeObservers, 0, 'Must not attach ResizeObserver on conversation list');
  assert.strictEqual(cssVars.has('--lg-composer-h'), false, 'Must not set --lg-composer-h on conversation list');

  // Step 2: Enter Conversation A -> composer activates cleanly with 1 observer
  sandbox.state.activeConversationId = 'conv-A';
  sandbox.uiState.hasUserOpenedChat = true;
  sidebarEl.classList.add('hidden');
  chatActiveEl.hidden = false;
  chatEmptyEl.hidden = true;
  sandbox.syncLiquidGlassComposerLifecycle();
  assert.strictEqual(sandbox.document.body.classList.contains('chat-view-active'), true);
  assert.strictEqual(activeObservers, 1, 'Expected exactly 1 active ResizeObserver in Chat A');
  assert.strictEqual(cssVars.get('--lg-composer-h'), '84px');

  // Calling sync again must NOT create a duplicate ResizeObserver
  sandbox.syncLiquidGlassComposerLifecycle();
  assert.strictEqual(activeObservers, 1, 'Repeated sync must not create duplicate ResizeObserver');

  // Step 3: Leave Conversation A -> complete teardown
  sandbox.state.activeConversationId = null;
  sandbox.uiState.hasUserOpenedChat = false;
  chatActiveEl.hidden = true;
  chatEmptyEl.hidden = false;
  sidebarEl.classList.remove('hidden');
  sandbox.deactivateLiquidGlassComposer();
  assert.strictEqual(chatActiveEl.hidden, true, '#chatActive must be hidden on leaving chat');
  assert.strictEqual(sandbox.document.body.classList.contains('chat-view-active'), false, 'chat-view-active must be removed on leaving chat');
  assert.strictEqual(activeObservers, 0, 'ResizeObserver must be disconnected on leaving chat');
  assert.strictEqual(cssVars.has('--lg-composer-h'), false, '--lg-composer-h must be removed on leaving chat');

  // Step 4: Enter Conversation B -> cleanly restored with exactly 1 observer
  sandbox.state.activeConversationId = 'conv-B';
  sandbox.uiState.hasUserOpenedChat = true;
  sidebarEl.classList.add('hidden');
  chatActiveEl.hidden = false;
  chatEmptyEl.hidden = true;
  sandbox.syncLiquidGlassComposerLifecycle();
  assert.strictEqual(sandbox.document.body.classList.contains('chat-view-active'), true);
  assert.strictEqual(activeObservers, 1, 'Expected exactly 1 active ResizeObserver in Chat B');
  assert.strictEqual(cssVars.get('--lg-composer-h'), '84px');

  // Step 5: Disable Liquid Glass while inside Chat B -> normal composer restored, zero observers/vars left
  sandbox.window.applyLiquidGlassAppearance(false);
  assert.strictEqual(sandbox.document.body.classList.contains('liquid-glass'), false);
  assert.strictEqual(sandbox.document.body.classList.contains('chat-view-active'), true, 'Chat B remains active with normal composer');
  assert.strictEqual(activeObservers, 0, 'Disabling Liquid Glass must disconnect ResizeObserver');
  assert.strictEqual(cssVars.has('--lg-composer-h'), false, 'Disabling Liquid Glass must clear --lg-composer-h');
});

test('LG-4: closeChatOnMobile hides #chatActive, resets renderedConvId, and calls deactivateLiquidGlassComposer', () => {
  const closeLine = indexHtml.split('\n').find(l => l.includes('function closeChatOnMobile()'));
  assert(closeLine, 'closeChatOnMobile not found');
  assert(closeLine.includes('activeEl.hidden = true'), 'closeChatOnMobile must hide #chatActive');
  assert(closeLine.includes('emptyEl.hidden = false'), 'closeChatOnMobile must show #chatEmpty');
  assert(closeLine.includes('deactivateLiquidGlassComposer()'), 'closeChatOnMobile must call deactivateLiquidGlassComposer()');
});

// ============================================================
// PART 2: DEEP REACTION SYSTEM — 14-SCENARIO REGRESSION MATRIX
// ============================================================
console.log('\n--- Part 2: Deep Reaction System (14-Scenario Regression Matrix) ---');

// Static Kotlin architecture invariants verifying our runtime model matches real Kotlin code
test('RX-STATIC: Kotlin layers enforce atomic toggleLocal, valid emoji retraction, READ preservation, and dedicated reaction callback', () => {
  assert(reactionRepoKt.includes('suspend fun toggleLocal('), 'ReactionRepository.toggleLocal missing');
  assert(reactionRepoKt.includes('maxOf(now, (current?.updatedAt ?: 0L) + 1L)'), 'ReactionRepository.toggleLocal must advance updatedAt monotonically');
  assert(meshManagerKt.includes('val applied = reactions.toggleLocal(messageId, me, emoji, clock())'), 'MeshManager.sendReaction must use toggleLocal');
  assert(inboundPipelineKt.includes('if (emoji == "\\u2063READ\\u2063") return'), 'InboundPipeline.noticeReaction must ignore READ marker');
  assert(!knitBridgeKt.includes('val targetEmoji = if (alreadyHas) "" else emoji'), 'Broken empty-string retraction bug must be removed from KnitBridge.toggleReaction');
  assert(knitBridgeKt.includes('emoji = emoji,'), 'KnitBridge.toggleReaction must pass actual emoji to MeshManager.sendReaction');
  assert(knitBridgeKt.includes('val hasAnyOwnReaction = existingReactions.any'), 'KnitBridge.markMessageRead must preserve existing own reactions');
  assert(knitBridgeKt.includes('window.KnitBridge.onMessageReactionsUpdated'), 'KnitBridge.attachConversationCollector must emit onMessageReactionsUpdated on reaction-only diffs');
});

// Build an end-to-end deterministic runtime harness that executes the ACTUAL JS functions
// from index.html wired to an exact behavioral implementation of Kotlin KnitBridge + MeshManager + ReactionRepository + InboundPipeline.
function createEndToEndReactionHarness({ myNodeId = 'node_me', peerNodeId = 'node_peer' } = {}) {
  const jsCode = [
    extractFunction(indexHtml, 'normalizeReactionEntries'),
    extractFunction(indexHtml, 'applyUserReactionUpdate'),
    extractFunction(indexHtml, 'aggregateReactions'),
    extractFunction(indexHtml, 'buildReactionsHtml'),
    extractFunction(indexHtml, 'updateMessageReactionsInDom'),
    extractFunction(indexHtml, 'toggleReaction'),
  ].join('\n');

  // Extract reaction lock + cooldown declarations right before toggleReaction
  const lockStart = indexHtml.indexOf('const _reactionInFlight = new Map();');
  const lockEnd = indexHtml.indexOf('function toggleReaction(msgId, emoji)', lockStart);
  const lockCode = indexHtml.slice(lockStart, lockEnd);

  // Extract onReactionConfirmed, onMessageReactionsUpdated, onReactionFailed
  const cbStart = indexHtml.indexOf('onReactionConfirmed: function(');
  const cbEnd = indexHtml.indexOf('onProfileUpdated: function(', cbStart);
  const cbCode = `var BridgeCallbacks = {\n${indexHtml.slice(cbStart, cbEnd)}\n};`;

  // Room DB table: Map<"msgId::reactorNodeId", { messageId, reactorNodeId, emoji, updatedAt }>
  const roomTable = new Map();
  let clockMs = 1000000;
  const sentWireFrames = [];
  const notifications = [];
  const knownMessageStates = new Map();
  const ackedReadMessageIds = new Set();
  let simulateNextSendFailure = false;
  let renderAllCalls = 0;
  let renderMessagesCalls = 0;

  function isValidReactionEmoji(e) {
    return typeof e === 'string' && e.trim().length > 0 && e.length <= 32;
  }

  // Exact ReactionRepository.apply
  function repoApply(entity) {
    const k = `${entity.messageId}::${entity.reactorNodeId}`;
    const cur = roomTable.get(k) || null;
    if (cur && entity.updatedAt <= cur.updatedAt) return false;
    roomTable.set(k, { ...entity });
    return (cur ? cur.emoji : null) !== entity.emoji;
  }

  // Exact ReactionRepository.toggleLocal
  function repoToggleLocal(messageId, reactorNodeId, emoji, now) {
    const k = `${messageId}::${reactorNodeId}`;
    const cur = roomTable.get(k) || null;
    const nextEmoji = (cur && cur.emoji === emoji) ? null : emoji;
    const nextUpdatedAt = Math.max(now, (cur ? cur.updatedAt : 0) + 1);
    const entity = { messageId, reactorNodeId, emoji: nextEmoji, updatedAt: nextUpdatedAt };
    roomTable.set(k, entity);
    return entity;
  }

  function repoObserveForMessage(messageId) {
    const rows = [];
    for (const r of roomTable.values()) {
      if (r.messageId === messageId && r.emoji !== null) rows.push(r);
    }
    rows.sort((a, b) => a.updatedAt - b.updatedAt);
    return rows;
  }

  function canonicalKey(entries) {
    return [...entries]
      .sort((a, b) => a.userId.localeCompare(b.userId) || a.emoji.localeCompare(b.emoji))
      .map(e => `${e.userId}:${e.emoji}`)
      .join(',');
  }

  function toUiEntries(messageId) {
    return repoObserveForMessage(messageId)
      .filter(r => r.emoji && r.emoji.trim() && r.emoji !== '\u2063READ\u2063')
      .map(r => {
        const isMine = r.reactorNodeId === myNodeId;
        return { emoji: r.emoji, userId: isMine ? 'me' : r.reactorNodeId, isMine };
      });
  }

  // Exact MeshManager.sendReaction
  function meshSendReaction(messageId, emoji, recipientId) {
    if (!isValidReactionEmoji(emoji)) return false;
    if (simulateNextSendFailure) {
      simulateNextSendFailure = false;
      throw new Error('temporary transport/db error');
    }
    const applied = repoToggleLocal(messageId, myNodeId, emoji, clockMs);
    sentWireFrames.push({ messageId, senderId: myNodeId, emoji: applied.emoji, sentAt: applied.updatedAt, recipientId });
    return true;
  }

  // Exact InboundPipeline.handleReaction + noticeReaction
  function inboundReceiveReaction(frame) {
    if (frame.emoji !== null && !isValidReactionEmoji(frame.emoji)) return false;
    const changed = repoApply({
      messageId: frame.messageId,
      reactorNodeId: frame.senderId,
      emoji: frame.emoji,
      updatedAt: frame.sentAt,
    });
    if (changed) {
      if (frame.senderId !== myNodeId && frame.emoji !== '\u2063READ\u2063' && frame.emoji !== null) {
        notifications.push({ msgId: frame.messageId, from: frame.senderId, emoji: frame.emoji });
      }
      // Trigger attachConversationCollector reaction-only diff
      emitCollectorIfChanged('conv-1', frame.messageId);
    }
    return changed;
  }

  function emitCollectorIfChanged(convId, msgId) {
    const entries = toUiEntries(msgId);
    const key = canonicalKey(entries);
    const prev = knownMessageStates.get(msgId);
    if (prev !== undefined && prev === key) return false;
    knownMessageStates.set(msgId, key);
    sandbox.BridgeCallbacks.onMessageReactionsUpdated(convId, msgId, JSON.stringify(entries));
    return true;
  }

  // Exact KnitBridge.markMessageRead
  function bridgeMarkMessageRead(convId, incomingMsgId) {
    if (!ackedReadMessageIds.add(`${convId}:${incomingMsgId}`)) return false;
    const existing = repoObserveForMessage(incomingMsgId);
    const hasAnyOwn = existing.some(r => r.reactorNodeId === myNodeId && r.emoji && r.emoji.trim().length > 0);
    if (!hasAnyOwn) {
      meshSendReaction(incomingMsgId, '\u2063READ\u2063', convId);
      return true;
    }
    return false;
  }

  // Mock DOM container with scrollTop tracking
  const msgRows = new Map();
  function makeRow(msgId) {
    const row = {
      dataset: { msgId },
      reactionsEl: null,
      querySelector(sel) {
        if (sel === '.msg-reactions') return this.reactionsEl;
        if (sel === '.msg-meta') return null;
        return null;
      },
      appendChild(el) { this.reactionsEl = el; },
      insertBefore(el) { this.reactionsEl = el; },
    };
    msgRows.set(msgId, row);
    return row;
  }
  const container = {
    scrollTop: 420,
    querySelector(sel) {
      const m = sel.match(/data-msg-id="([^"]+)"/);
      return m ? (msgRows.get(m[1]) || null) : null;
    },
  };
  makeRow('m1');
  makeRow('m2');

  let nativeToggleCalls = 0;
  let lastToast = null;

  const conv = {
    id: 'conv-1',
    messages: [
      { id: 'm1', senderId: peerNodeId, text: 'hello', reactions: [], reactionEntries: [] },
      { id: 'm2', senderId: 'me', text: 'hi back', reactions: [], reactionEntries: [] },
    ],
  };

  let fakeNow = 50000;
  const sandbox = {
    Date: { now: () => fakeNow },
    setTimeout: (fn) => ({ fn }),
    clearTimeout: () => {},
    CSS: { escape: (s) => s },
    navigator: {},
    console,
    escapeHtml: (s) => String(s),
    document: {
      createElement: () => ({
        _html: '',
        set innerHTML(v) {
          this._html = v;
          this.firstElementChild = v ? {
            html: v,
            replaceWith(next) { /* handled by row */ this.html = next.html; },
            remove() { this.removed = true; },
          } : null;
        },
      }),
    },
    $: (sel) => (sel === '#messages' ? container : null),
    state: { activeConversationId: 'conv-1', conversations: [conv] },
    uiState: { pendingOpenTarget: null },
    getActiveConv: () => conv,
    getConversation: (id) => (id === 'conv-1' ? conv : null),
    save: () => {},
    renderAll: () => { renderAllCalls++; },
    renderMessages: () => { renderMessagesCalls++; },
    showToast: (msg, kind) => { lastToast = { msg, kind }; },
    window: {
      KnitNative: {
        toggleReaction(msgId, emoji) {
          nativeToggleCalls++;
          try {
            meshSendReaction(msgId, emoji, 'conv-1');
            const entries = toUiEntries(msgId);
            const addedNow = entries.some(e => e.isMine && e.emoji === emoji);
            knownMessageStates.set(msgId, canonicalKey(entries));
            sandbox.BridgeCallbacks.onReactionConfirmed('conv-1', msgId, emoji, addedNow, 'me', JSON.stringify(entries));
          } catch (err) {
            sandbox.BridgeCallbacks.onReactionFailed(msgId, err.message);
          }
        },
      },
    },
  };
  // Override replaceWith / remove to update row.reactionsEl accurately
  sandbox.document.createElement = () => ({
    set innerHTML(v) {
      this._html = v;
      this.firstElementChild = v ? {
        html: v,
        replaceWith(next) {
          for (const row of msgRows.values()) {
            if (row.reactionsEl === this) row.reactionsEl = next;
          }
        },
        remove() {
          for (const row of msgRows.values()) {
            if (row.reactionsEl === this) row.reactionsEl = null;
          }
        },
      } : null;
    },
  });

  vm.createContext(sandbox);
  vm.runInContext(`${lockCode}\n${jsCode}\n${cbCode}`, sandbox);

  return {
    sandbox,
    conv,
    container,
    roomTable,
    sentWireFrames,
    notifications,
    knownMessageStates,
    ackedReadMessageIds,
    advanceJsTime: (ms) => { fakeNow += ms; },
    advanceClock: (ms) => { clockMs += ms; },
    setFailNextSend: () => { simulateNextSendFailure = true; },
    inboundReceiveReaction,
    bridgeMarkMessageRead,
    toUiEntries,
    getStats: () => ({ nativeToggleCalls, renderAllCalls, renderMessagesCalls, lastToast }),
    simulateProcessRecreation: () => {
      // Clear all in-memory state (simulating Android process death & cold restart)
      knownMessageStates.clear();
      ackedReadMessageIds.clear();
      // Cold load reads Room read-only and seeds knownMessageStates
      for (const m of conv.messages) {
        const entries = toUiEntries(m.id);
        m.reactionEntries = entries;
        m.reactions = entries.map(e => e.emoji);
        knownMessageStates.set(m.id, canonicalKey(entries));
      }
    },
  };
}

// Scenario 1
test('Matrix 01: One tap -> exactly one reaction operation', () => {
  const h = createEndToEndReactionHarness();
  h.sandbox.toggleReaction('m1', '❤️');
  assert.strictEqual(h.getStats().nativeToggleCalls, 1);
  assert.strictEqual(h.sentWireFrames.length, 1);
  assert.strictEqual(h.sentWireFrames[0].emoji, '❤️');
  assert.deepStrictEqual(JSON.parse(JSON.stringify(h.conv.messages[0].reactionEntries)), [{ emoji: '❤️', userId: 'me', isMine: true }]);
});

// Scenario 2
test('Matrix 02: Rapid repeated taps -> no duplicate operations', () => {
  const h = createEndToEndReactionHarness();
  h.sandbox.toggleReaction('m1', '❤️');
  h.sandbox.toggleReaction('m1', '❤️'); // within 180ms cooldown
  h.sandbox.toggleReaction('m1', '❤️'); // within 180ms cooldown
  assert.strictEqual(h.getStats().nativeToggleCalls, 1);
  assert.strictEqual(h.sentWireFrames.length, 1);
  assert.strictEqual(h.conv.messages[0].reactionEntries.length, 1);
});

// Scenario 3
test('Matrix 03: Add then remove -> retraction persists tombstone and clears UI', () => {
  const h = createEndToEndReactionHarness();
  h.sandbox.toggleReaction('m1', '❤️');
  h.advanceJsTime(250);
  // Same millisecond clockMs! Verifies monotonic updatedAt fixes same-ms LWW drop
  h.sandbox.toggleReaction('m1', '❤️');
  assert.strictEqual(h.sentWireFrames.length, 2);
  assert.strictEqual(h.sentWireFrames[1].emoji, null, 'Retraction wire frame must carry null emoji');
  assert(h.sentWireFrames[1].sentAt > h.sentWireFrames[0].sentAt, 'Monotonic updatedAt must strictly advance');
  assert.deepStrictEqual(JSON.parse(JSON.stringify(h.conv.messages[0].reactionEntries)), []);
  assert.deepStrictEqual(h.toUiEntries('m1'), []);
});

// Scenario 4
test('Matrix 04: Change emoji -> only intended reaction remains', () => {
  const h = createEndToEndReactionHarness();
  h.sandbox.toggleReaction('m1', '❤️');
  h.advanceJsTime(250);
  h.sandbox.toggleReaction('m1', '😂');
  assert.deepStrictEqual(JSON.parse(JSON.stringify(h.conv.messages[0].reactionEntries)), [{ emoji: '😂', userId: 'me', isMine: true }]);
  assert.deepStrictEqual(h.toUiEntries('m1'), [{ emoji: '😂', userId: 'me', isMine: true }]);
});

// Scenario 5
test('Matrix 05: Duplicate incoming event -> no duplicate DB entry or notification', () => {
  const h = createEndToEndReactionHarness();
  const frame = { messageId: 'm2', senderId: 'node_peer', emoji: '🔥', sentAt: 2000000 };
  assert.strictEqual(h.inboundReceiveReaction(frame), true);
  assert.strictEqual(h.inboundReceiveReaction(frame), false, 'Duplicate frame must be dropped by LWW');
  assert.strictEqual(h.notifications.length, 1, 'Duplicate frame must not double-notify');
  assert.strictEqual(h.toUiEntries('m2').length, 1);
});

// Scenario 6
test('Matrix 06: Reopen conversation -> no reaction resent and own reaction preserved', () => {
  const h = createEndToEndReactionHarness();
  h.sandbox.toggleReaction('m1', '👍');
  const framesBefore = h.sentWireFrames.length;
  // Simulate leaving and reopening conversation (markMessageRead called on open)
  h.ackedReadMessageIds.clear();
  const sentRead = h.bridgeMarkMessageRead('conv-1', 'm1');
  assert.strictEqual(sentRead, false, 'markMessageRead must NOT overwrite own reaction with READ marker');
  assert.strictEqual(h.sentWireFrames.length, framesBefore, 'Reopen must NOT send any new reaction frame');
  assert.deepStrictEqual(h.toUiEntries('m1'), [{ emoji: '👍', userId: 'me', isMine: true }]);
});

// Scenario 7
test('Matrix 07: Reconnect to peer -> stale/replayed frames dropped, no old reaction replayed', () => {
  const h = createEndToEndReactionHarness();
  h.inboundReceiveReaction({ messageId: 'm2', senderId: 'node_peer', emoji: '❤️', sentAt: 2000000 });
  h.inboundReceiveReaction({ messageId: 'm2', senderId: 'node_peer', emoji: '😂', sentAt: 2005000 });
  // Peer reconnects and old custody frame arrives out-of-order
  const appliedStale = h.inboundReceiveReaction({ messageId: 'm2', senderId: 'node_peer', emoji: '❤️', sentAt: 2000000 });
  assert.strictEqual(appliedStale, false, 'Older frame after newer frame must be dropped');
  assert.deepStrictEqual(JSON.parse(JSON.stringify(h.conv.messages[1].reactionEntries)), [{ emoji: '😂', userId: 'node_peer', isMine: false }]);
});

// Scenario 8
test('Matrix 08: Two users react to one message -> both represented accurately (count & ownership)', () => {
  const h = createEndToEndReactionHarness();
  h.sandbox.toggleReaction('m1', '❤️');
  h.inboundReceiveReaction({ messageId: 'm1', senderId: 'node_peer', emoji: '❤️', sentAt: 2000000 });
  const agg = h.sandbox.aggregateReactions(h.conv.messages[0].reactionEntries);
  assert.strictEqual(agg.length, 1);
  assert.strictEqual(agg[0].emoji, '❤️');
  assert.strictEqual(agg[0].count, 2);
  assert.strictEqual(agg[0].reactedByMe, true);
  assert.strictEqual(h.conv.messages[0].reactionEntries.length, 2);
});

// Scenario 9
test('Matrix 09: Temporary failure and retry -> lock released, retry succeeds with single final state', () => {
  const h = createEndToEndReactionHarness();
  h.setFailNextSend();
  h.sandbox.toggleReaction('m1', '🎉');
  assert.strictEqual(h.sentWireFrames.length, 0);
  assert(h.getStats().lastToast && h.getStats().lastToast.kind === 'error', 'Failure must surface error toast');
  // Retry after cooldown
  h.advanceJsTime(250);
  h.sandbox.toggleReaction('m1', '🎉');
  assert.strictEqual(h.sentWireFrames.length, 1);
  assert.deepStrictEqual(JSON.parse(JSON.stringify(h.conv.messages[0].reactionEntries)), [{ emoji: '🎉', userId: 'me', isMine: true }]);
});

// Scenario 10
test('Matrix 10: Reaction update during scrolling -> scroll position unchanged, zero renderAll', () => {
  const h = createEndToEndReactionHarness();
  h.container.scrollTop = 735;
  h.inboundReceiveReaction({ messageId: 'm1', senderId: 'node_peer', emoji: '😮', sentAt: 2000000 });
  assert.strictEqual(h.container.scrollTop, 735, 'Incoming reaction must never alter scrollTop');
  assert.strictEqual(h.getStats().renderAllCalls, 0, 'Reaction update must not call renderAll()');
  assert.strictEqual(h.getStats().renderMessagesCalls, 0, 'Reaction update must not call renderMessages()');
});

// Scenario 11
test('Matrix 11: Reaction update during conversation restoration -> pendingOpenTarget untouched, no scroll jump', () => {
  const h = createEndToEndReactionHarness();
  const target = { convId: 'conv-1', unreadCount: 3, firstUnreadMsgId: 'm2' };
  h.sandbox.uiState.pendingOpenTarget = target;
  h.container.scrollTop = 310;
  h.inboundReceiveReaction({ messageId: 'm1', senderId: 'node_peer', emoji: '👏', sentAt: 2000000 });
  assert.deepStrictEqual(h.sandbox.uiState.pendingOpenTarget, target, 'Reaction update must not consume or alter pendingOpenTarget');
  assert.strictEqual(h.container.scrollTop, 310, 'Reaction update during restoration must not jump scroll');
});

// Scenario 12
test('Matrix 12: Repeated message rendering -> delegated listeners only, no duplicate reaction ops', () => {
  // Verify index.html uses single delegated listeners on container (#messages) and #contextMenu
  const chipListeners = indexHtml.match(/closest\('\[data-remove-reaction\]'\)/g) || [];
  const menuListeners = indexHtml.match(/closest\('\[data-reaction\]'\)/g) || [];
  assert.strictEqual(chipListeners.length, 1, 'Expected exactly one delegated chip click listener');
  assert.strictEqual(menuListeners.length, 1, 'Expected exactly one delegated context menu reaction listener');
  // Verify repeated DOM updates produce single reaction op on tap
  const h = createEndToEndReactionHarness();
  for (let i = 0; i < 5; i++) h.sandbox.updateMessageReactionsInDom('m1', h.conv.messages[0]);
  h.sandbox.toggleReaction('m1', '👍');
  assert.strictEqual(h.getStats().nativeToggleCalls, 1);
});

// Scenario 13
test('Matrix 13: Process recreation -> stored reactions load read-only without sending new ops', () => {
  const h = createEndToEndReactionHarness();
  h.sandbox.toggleReaction('m1', '❤️');
  h.inboundReceiveReaction({ messageId: 'm1', senderId: 'node_peer', emoji: '🔥', sentAt: 2000000 });
  const wireCountBeforeRestart = h.sentWireFrames.length;
  h.simulateProcessRecreation();
  h.bridgeMarkMessageRead('conv-1', 'm1');
  assert.strictEqual(h.sentWireFrames.length, wireCountBeforeRestart, 'Process recreation must not send any reaction frames');
  assert.strictEqual(h.conv.messages[0].reactionEntries.length, 2, 'Both stored reactions must load cleanly after recreation');
});

// Scenario 14
test('Matrix 14: Attempt to remove another user\'s reaction -> preserves peer reaction, only toggles own', () => {
  const h = createEndToEndReactionHarness();
  h.inboundReceiveReaction({ messageId: 'm1', senderId: 'node_peer', emoji: '🔥', sentAt: 2000000 });
  // User taps peer's 🔥 chip -> adds user's own 🔥 (does not remove peer's)
  h.sandbox.toggleReaction('m1', '🔥');
  assert.strictEqual(h.conv.messages[0].reactionEntries.length, 2);
  assert(h.conv.messages[0].reactionEntries.some(e => e.userId === 'node_peer' && e.emoji === '🔥'), 'Peer reaction must be preserved');
  // User taps 🔥 again -> removes ONLY user's own 🔥, peer's 🔥 remains intact!
  h.advanceJsTime(250);
  h.sandbox.toggleReaction('m1', '🔥');
  assert.deepStrictEqual(JSON.parse(JSON.stringify(h.conv.messages[0].reactionEntries)), [{ emoji: '🔥', userId: 'node_peer', isMine: false }]);
});

console.log(`\nPhase 9 Results: ${passed} passed, ${failed} failed`);
if (failed > 0) process.exit(1);
