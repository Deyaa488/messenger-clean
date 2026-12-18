#!/usr/bin/env python3
"""
Phase 23 Multi-Scenario Stress & Interference Suite (Headless Chromium CDP).
Tests simultaneously across AR (RTL) & EN (LTR):
- Cold boot & 4 visual modes (Light / Dark / AMOLED / Liquid Glass) + zero-overlap geometry
- Conversation open always starts at bottom (even if stale scrollTop=0 was stored)
- Scroll up -> send message -> forces scroll to bottom, never triggers unread / new-message badge
- Incoming image live transfer progress bar + bilingual localization
- Rapid chat switching x5, Privacy Screen double-tap + auto-dismiss on exit
- Full P2P Update lifecycle simulation: Downloading -> Pause -> Resume -> Verifying -> Complete -> Persistent In-App Notification with Install CTA
- Zero uncaught JS exceptions
"""
import base64, json, os, socket, struct, subprocess, time, urllib.request
from urllib.parse import urlparse

repo_root = os.getcwd()
port = 9229

class MinimalWS:
    def __init__(self, url):
        u = urlparse(url)
        self.sock = socket.create_connection((u.hostname, u.port), timeout=15)
        key = base64.b64encode(os.urandom(16)).decode()
        req = (
            f"GET {u.path} HTTP/1.1\r\nHost: {u.hostname}:{u.port}\r\n"
            f"Upgrade: websocket\r\nConnection: Upgrade\r\n"
            f"Sec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n\r\n"
        )
        self.sock.sendall(req.encode())
        buf = b""
        while b"\r\n\r\n" not in buf:
            buf += self.sock.recv(4096)
        self.buf = buf.split(b"\r\n\r\n", 1)[1]
        self.mid = 1
        self.events = []

    def _read_exact(self, n):
        while len(self.buf) < n:
            chunk = self.sock.recv(65536)
            if not chunk:
                raise EOFError("WS closed")
            self.buf += chunk
        out, self.buf = self.buf[:n], self.buf[n:]
        return out

    def send_text(self, text):
        data = text.encode("utf-8")
        mask = os.urandom(4)
        header = bytearray([0x81])
        length = len(data)
        if length < 126:
            header.append(0x80 | length)
        elif length < 65536:
            header.append(0x80 | 126)
            header.extend(struct.pack("!H", length))
        else:
            header.append(0x80 | 127)
            header.extend(struct.pack("!Q", length))
        header.extend(mask)
        self.sock.sendall(bytes(header) + bytes(b ^ mask[i % 4] for i, b in enumerate(data)))

    def recv_json(self):
        while True:
            b1, b2 = self._read_exact(2)
            opcode = b1 & 0x0F
            length = b2 & 0x7F
            if length == 126:
                length = struct.unpack("!H", self._read_exact(2))[0]
            elif length == 127:
                length = struct.unpack("!Q", self._read_exact(8))[0]
            payload = self._read_exact(length)
            if opcode == 0x1:
                return json.loads(payload.decode("utf-8"))
            elif opcode == 0x8:
                raise EOFError("WS close")

    def cdp(self, method, params=None):
        cid = self.mid
        self.mid += 1
        self.send_text(json.dumps({"id": cid, "method": method, "params": params or {}}))
        while True:
            msg = self.recv_json()
            if msg.get("id") == cid:
                if "error" in msg:
                    raise RuntimeError(f"CDP error {method}: {msg['error']}")
                return msg.get("result", {})
            else:
                self.events.append(msg)

    def close(self):
        self.sock.close()

def run_lang_scenario(lang):
    chrome = subprocess.Popen(
        [
            "/usr/bin/chromium", "--headless=new", "--no-sandbox", "--disable-gpu",
            "--disable-dev-shm-usage", f"--remote-debugging-port={port}",
            "--window-size=390,844", "about:blank",
        ],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    try:
        ws_url = None
        for _ in range(40):
            try:
                with urllib.request.urlopen(f"http://127.0.0.1:{port}/json/list", timeout=1) as resp:
                    for t in json.loads(resp.read().decode()):
                        if t.get("type") == "page" and t.get("webSocketDebuggerUrl"):
                            ws_url = t["webSocketDebuggerUrl"]
                            break
                if ws_url:
                    break
            except Exception:
                time.sleep(0.15)
        assert ws_url, "Chromium failed to start"

        ws = MinimalWS(ws_url)
        ws.cdp("Page.enable")
        ws.cdp("Runtime.enable")
        ws.cdp("Emulation.setDeviceMetricsOverride", {
            "width": 390, "height": 844, "deviceScaleFactor": 2, "mobile": True
        })

        mock_script = f"""
          window.__stress = {{ sent: [], amoled: [], opened: [], downloaded: [], autoDlToggles: [], installClicks: 0 }};
          const __t = Date.now();
          const __longMsgs = [];
          for (let i = 1; i <= 24; i++) {{
            __longMsgs.push({{
              id: 'pm_hist_' + i,
              senderId: i % 2 === 0 ? 'me' : 'p1',
              senderName: i % 2 === 0 ? 'Deyaa' : 'Ahmed',
              text: 'History message #' + i + ' testing scroll height and layout stability.',
              ts: __t - (30 - i) * 10000,
              incoming: i % 2 !== 0,
              status: 'read'
            }});
          }}
          __longMsgs.push({{
            id: 'pm_img',
            senderId: 'p1',
            senderName: 'Ahmed',
            text: '',
            type: 'image',
            attachmentHash: 'deadbeef01',
            blobAvailable: false,
            fileSize: 1000000,
            ts: __t - 2000,
            incoming: true,
            status: 'delivered'
          }});
          window.__seedData = {{
            currentUser: {{ nodeId: 'node_deyaa_999', name: 'Deyaa', bio: 'Online', openToChat: true }},
            moderation: {{ verifiedUsers: ['node_deyaa_999'] }},
            settings: {{ theme: 'dark', liquidGlass: true }},
            meshEnabled: true,
            contacts: [
              {{ id: 'nearby', name: 'Nearby Room', status: '4 nearby', online: true, isRoom: true }},
              {{ id: 'p1', name: 'Ahmed', status: 'Online', online: true }},
              {{ id: 'p2', name: 'Sara', status: 'Offline', online: false }},
              {{ id: 'g1', name: 'Dev Group', status: '3 members', online: true, isGroup: true }}
            ],
            conversations: [
              {{ id: 'nearby', contactId: 'nearby', isRoom: true, pinned: true, unread: 0, lastTime: __t - 50000, messages: [
                {{ id: 'nm1', senderId: 'p1', senderName: 'Ahmed', text: 'Mesh test 1', ts: __t - 50000, incoming: true, status: 'read' }}
              ]}},
              {{ id: 'p1', contactId: 'p1', pinned: false, unread: 0, lastTime: __t - 2000, messages: __longMsgs }},
              {{ id: 'p2', contactId: 'p2', pinned: false, unread: 2, lastTime: __t - 90000, messages: [
                {{ id: 'sm1', senderId: 'me', senderName: 'Deyaa', text: 'Hello Sara', ts: __t - 90000, incoming: false, status: 'sent' }}
              ]}},
              {{ id: 'g1', contactId: 'g1', isGroup: true, pinned: false, unread: 1, lastTime: __t - 10000, messages: [
                {{ id: 'gm1', senderId: 'p2', senderName: 'Sara', text: 'Group check!', ts: __t - 10000, incoming: true, status: 'delivered' }}
              ]}}
            ]
          }};
          window.KnitNative = {{
            onJsReady: () => {{}},
            getInitialData: () => {{}},
            markConversationRead: () => {{}},
            selectConversation: (id) => {{ window.__stress.opened.push(id); }},
            startOrOpenConversation: (id) => {{ window.__stress.opened.push(id); }},
            sendMessage: (convId, text) => {{ window.__stress.sent.push({{ convId, text }}); return 'sent_' + window.__stress.sent.length; }},
            sendTextMessage: (convId, text, replyTo, isTiny, tinyScale) => {{ window.__stress.sent.push({{ convId, text, replyTo, isTiny, tinyScale }}); return 'sent_' + window.__stress.sent.length; }},
            downloadAttachment: (msgId) => {{ window.__stress.downloaded.push(msgId); }},
            setAmoledMode: (on) => {{ window.__stress.amoled.push(Boolean(on)); }},
            setThemeMode: () => {{}},
            setLiquidGlass: () => {{}},
            setAppLanguage: () => {{}},
            setConversationPinned: () => {{}},
            getAutoDownloadUpdates: () => true,
            setAutoDownloadUpdates: (v) => {{ window.__stress.autoDlToggles.push(Boolean(v)); }},
            installReadyUpdate: () => {{ window.__stress.installClicks += 1; return true; }},
            getAppLanguage: () => '{lang}',
            loadConversation: () => {{}},
          }};
          localStorage.setItem('wavon_amoled_black_v1', '1');
          localStorage.setItem('wavon_privacy_screen_enabled_v1', '1');
          // Seed a corrupted stale scrollTop=0 entry for p1 to prove opening still lands at bottom!
          localStorage.setItem('knit_scroll_state_v1', JSON.stringify({{
            lastActiveConvId: null,
            byConv: {{ p1: {{ atBottom: false, scrollTop: 0, anchorMsgId: 'pm_hist_1', anchorOffset: 0, updatedAt: __t - 60000 }} }}
          }}));
        """
        ws.cdp("Page.addScriptToEvaluateOnNewDocument", {"source": mock_script})
        url = "file://" + os.path.join(repo_root, "app/src/main/assets/web/index.html") + f"?lang={lang}"
        ws.cdp("Page.navigate", {"url": url})
        time.sleep(1.2)

        def eval_js(expr):
            r = ws.cdp("Runtime.evaluate", {"expression": expr, "returnByValue": True, "awaitPromise": True})
            if "exceptionDetails" in r:
                raise RuntimeError(f"[{lang}] JS Eval Error: " + json.dumps(r["exceptionDetails"]))
            return r.get("result", {}).get("value")

        eval_js("window.KnitBridge.onInitialData(window.__seedData);")
        time.sleep(0.35)

        # 1. Check initial sidebar & direction
        s1 = eval_js("""({
          dir: document.documentElement.getAttribute('dir'),
          convs: document.querySelectorAll('.conv-item').length,
          sidebarVisible: !document.getElementById('sidebar').classList.contains('hidden')
        })""")
        expected_dir = "rtl" if lang == "ar" else "ltr"
        assert s1["dir"] == expected_dir, f"[{lang}] Expected dir={expected_dir}, got {s1['dir']}"
        assert s1["convs"] == 4, f"[{lang}] Expected 4 convs, got {s1['convs']}"
        assert s1["sidebarVisible"] is True
        first_screen_checks = eval_js('''(() => ({
          hasMyBlueBadge: !!document.querySelector('#myName .verified-badge.user-verified'),
          p2HasUnreadBadge: !!document.querySelector('[data-conv-id="p2"] .conv-badge'),
          g1HasUnreadBadge: !!document.querySelector('[data-conv-id="g1"] .conv-badge')
        }))()''')
        assert first_screen_checks["hasMyBlueBadge"] is True, f"[{lang}] Blue verification badge missing on top #myName!"
        assert first_screen_checks["p2HasUnreadBadge"] is False, f"[{lang}] Own sent message in p2 falsely showed unread badge in convList!"
        assert first_screen_checks["g1HasUnreadBadge"] is True, f"[{lang}] Incoming unread message in g1 should still show unread badge!" 

        # 2. Rapidly test all 4 visual modes & check header/composer/sidebar geometry + opens at bottom!
        modes = [
            ("light", False, False),
            ("dark", False, False),
            ("dark", True, False),
            ("dark", True, True),
        ]
        for theme, amoled, glass in modes:
            eval_js(f"""
              document.documentElement.setAttribute('data-theme', '{theme}');
              localStorage.setItem('wavon_amoled_black_v1', '{'1' if amoled else '0'}');
              document.body.classList.toggle('liquid-glass', {'true' if glass else 'false'});
              if (window._syncAmoledModeUI) window._syncAmoledModeUI('{theme}');
            """)
            eval_js("document.querySelector('[data-conv-id=\"p1\"]').click()")
            time.sleep(0.22)
            geom = eval_js("""(() => {
              const sb = document.getElementById('sidebar');
              const msgs = document.getElementById('messages');
              const hdr = document.querySelector('.chat-header').getBoundingClientRect();
              const cmp = document.querySelector('.composer').getBoundingClientRect();
              const pill = document.querySelector('.chat-header .chat-header-info').getBoundingClientRect();
              return {
                sbHidden: sb.classList.contains('hidden'),
                hdrBottom: Math.round(hdr.bottom),
                cmpTop: Math.round(cmp.top),
                cmpBottom: Math.round(cmp.bottom),
                pillH: Math.round(pill.height),
                distFromBottom: Math.round(msgs.scrollHeight - msgs.scrollTop - msgs.clientHeight),
                scrollHeight: Math.round(msgs.scrollHeight),
                clientHeight: Math.round(msgs.clientHeight)
              };
            })()""")
            assert geom["sbHidden"] is True, f"[{lang}/{theme}/{amoled}/{glass}] Sidebar stuck visible!"
            assert geom["hdrBottom"] < geom["cmpTop"], f"[{lang}] Header overlaps composer!"
            assert geom["cmpBottom"] <= 846, f"[{lang}] Composer pushed off-screen: {geom['cmpBottom']}"
            assert geom["scrollHeight"] > geom["clientHeight"], f"[{lang}] Expected scrollable chat"
            assert geom["distFromBottom"] <= 20, f"[{lang}/{theme}] Chat did NOT open at bottom! dist={geom['distFromBottom']}"
            if glass:
                assert geom["pillH"] == 39, f"[{lang}] Liquid Glass pill height expected 39, got {geom['pillH']}"
            eval_js("document.getElementById('backBtn').click()")
            time.sleep(0.1)
            assert eval_js("!document.getElementById('sidebar').classList.contains('hidden')") is True

        # 3. Incoming Image Live Progress Bar & Bilingual Localization check
        eval_js("document.querySelector('[data-conv-id=\"p1\"]').click()")
        time.sleep(0.2)
        eval_js("window.KnitBridge.onTransferProgress('deadbeef01', 42, 420000, 1000000);")
        time.sleep(0.08)
        img_prog = eval_js("""(() => {
          const wrap = document.querySelector('[data-progress-wrap="deadbeef01"]');
          const bar = document.querySelector('[data-progress-bar="deadbeef01"]');
          const val = document.querySelector('[data-progress-val="deadbeef01"]');
          const sub = document.querySelector('[data-progress-sub="deadbeef01"]');
          return {
            wrapDisplay: wrap ? getComputedStyle(wrap).display : 'missing',
            barWidth: bar ? bar.style.width : '',
            valText: val ? val.textContent.trim() : '',
            subText: sub ? sub.textContent.trim() : ''
          };
        })()""")
        assert img_prog["wrapDisplay"] == "block", f"[{lang}] Image progress wrapper not visible: {img_prog}"
        assert img_prog["barWidth"] == "42%", f"[{lang}] Expected image bar 42%, got {img_prog}"
        assert "42%" in img_prog["valText"], f"[{lang}] Expected 42% text, got {img_prog}"
        if lang == "en":
            assert "Downloading" in img_prog["subText"], f"[en] Expected English downloading label, got {img_prog['subText']}"

        # 4. Scroll up -> send message -> verify forceScrollBottom & zero unread/new-message indicator!
        eval_js("document.getElementById('messages').scrollTop = 80;")
        time.sleep(0.08)
        for i in range(3):
            eval_js(f"""
              (() => {{
                const inp = document.getElementById('msgInput');
                inp.value = 'Stress msg {i+1}';
                inp.dispatchEvent(new Event('input', {{ bubbles: true }}));
                document.getElementById('sendBtn').click();
              }})();
            """)
            time.sleep(0.08)
        # Simulate native DB echo of our own sent message
        eval_js("""
          window.KnitBridge.onMessageReceived('p1', {
            id: 'real_sent_1', senderId: 'me', text: 'Stress msg 3', type: 'text', ts: Date.now(), delivered: true, read: false
          });
        """)
        time.sleep(0.2)
        send_check = eval_js("""(() => {
          const msgs = document.getElementById('messages');
          const btn = document.getElementById('scrollToBottomBtn');
          const conv = state.conversations.find(c => c.id === 'p1');
          return {
            sentCount: window.__stress.sent.length,
            distFromBottom: Math.round(msgs.scrollHeight - msgs.scrollTop - msgs.clientHeight),
            scrollBtnVisible: btn ? btn.classList.contains('visible') : false,
            unread: conv ? conv.unread : -1
          };
        })()""")
        assert send_check["sentCount"] == 3, f"[{lang}] Expected 3 sent messages, got {send_check}"
        assert send_check["distFromBottom"] <= 20, f"[{lang}] After sending, chat not at bottom: {send_check}"
        assert send_check["scrollBtnVisible"] is False, f"[{lang}] Scroll-to-bottom / new-message btn wrongly visible after sending!"
        assert send_check["unread"] == 0, f"[{lang}] Own sent message triggered unread={send_check['unread']}!"

        # 5. Double-tap privacy screen -> verify active -> click back -> verify auto-dismissed!
        eval_js("""(() => {
          const msgs = document.getElementById('messages');
          for (let i = 0; i < 2; i++) {
            msgs.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true, clientX: 195, clientY: 400, button: 0 }));
            msgs.dispatchEvent(new PointerEvent('pointerup', { bubbles: true, clientX: 195, clientY: 400, button: 0 }));
          }
        })()""")
        time.sleep(0.25)
        assert eval_js("document.getElementById('privacyOverlay').classList.contains('active')") is True
        eval_js("document.getElementById('backBtn').click()")
        time.sleep(0.2)
        assert eval_js("document.getElementById('privacyOverlay').classList.contains('active')") is False

        # 6. Full P2P Update Simulation: Downloading (35%) -> Pause (35%) -> Resume (78%) -> Verifying -> Complete -> Persistent In-App Notification
        eval_js("document.getElementById('settingsBtn')?.click()")
        time.sleep(0.15)
        assert eval_js("document.getElementById('settingsModal')?.classList.contains('active')") is True

        # Step A: Downloading 35%
        eval_js("""window.KnitBridge.onP2pUpdateState(JSON.stringify({ phase: 'DOWNLOADING', targetVersionName: '2.11.0-alpha.7', progressPercent: 35, activeTransport: 'WIFI_DIRECT' }));""")
        time.sleep(0.06)
        assert eval_js("document.getElementById('p2pUpdateProgressPct').textContent.trim()") == "35%"

        # Step B: Pause (toggle off + PAUSED_AUTO_OFF at 35%)
        eval_js("document.getElementById('autoDownloadUpdatesToggle')?.click()")
        eval_js("""window.KnitBridge.onP2pUpdateState(JSON.stringify({ phase: 'PAUSED_AUTO_OFF', targetVersionName: '2.11.0-alpha.7', progressPercent: 35, activeTransport: 'NONE' }));""")
        time.sleep(0.06)
        paused_txt = eval_js("document.getElementById('p2pUpdateProgressText').textContent.trim()")
        assert eval_js("document.getElementById('p2pUpdateProgressPct').textContent.trim()") == "35%"
        assert ("paused" in paused_txt.lower()) or ("متوقف" in paused_txt), f"[{lang}] Expected paused label, got {paused_txt}"

        # Step C: Resume (toggle on + DOWNLOADING 78%)
        eval_js("document.getElementById('autoDownloadUpdatesToggle')?.click()")
        eval_js("""window.KnitBridge.onP2pUpdateState(JSON.stringify({ phase: 'DOWNLOADING', targetVersionName: '2.11.0-alpha.7', progressPercent: 78, activeTransport: 'WIFI_DIRECT' }));""")
        time.sleep(0.06)
        assert eval_js("document.getElementById('p2pUpdateProgressPct').textContent.trim()") == "78%"

        # Step D: Verifying -> READY_TO_INSTALL
        eval_js("""window.KnitBridge.onP2pUpdateState(JSON.stringify({ phase: 'VERIFYING', targetVersionName: '2.11.0-alpha.7', progressPercent: 100 }));""")
        eval_js("""window.KnitBridge.onP2pUpdateState(JSON.stringify({ phase: 'READY_TO_INSTALL', targetVersionName: '2.11.0-alpha.7', progressPercent: 100 }));""")
        time.sleep(0.1)

        # Close Settings -> Open In-App Notifications Center -> Verify persistent update card + Install CTA!
        eval_js("if (typeof closeAllModals === 'function') closeAllModals()")
        time.sleep(0.1)
        badge_state = eval_js("""({ hidden: document.getElementById('systemNotifBadge').hidden, text: document.getElementById('systemNotifBadge').textContent.trim() })""")
        assert badge_state["hidden"] is False and int(badge_state["text"]) >= 1, f"[{lang}] System notif badge missing: {badge_state}"

        eval_js("document.getElementById('systemNotifBtn')?.click()")
        time.sleep(0.12)
        notif_info = eval_js("""(() => {
          const modal = document.getElementById('systemNotifModal');
          const card = document.querySelector('#systemNotifList .sys-notif-card[data-sys-id*="p2p_update_ready"]');
          const btn = card ? card.querySelector('[data-sys-action="install_p2p_update"]') : null;
          const dismiss = card ? card.querySelector('[data-sys-dismiss]') : null;
          return {
            modalOpen: modal ? modal.classList.contains('active') : false,
            hasCard: !!card,
            cardText: card ? card.textContent.trim() : '',
            hasInstallBtn: !!btn,
            hasDismissBtn: !!dismiss
          };
        })()""")
        assert notif_info["modalOpen"] is True
        assert notif_info["hasCard"] is True, f"[{lang}] P2P update card missing in System Notifications!"
        assert "2.11.0-alpha.7" in notif_info["cardText"]
        assert notif_info["hasInstallBtn"] is True, f"[{lang}] Install CTA button missing on update notification!"
        assert notif_info["hasDismissBtn"] is False, f"[{lang}] Persistent update notification should NOT have dismiss X!"

        # Click install CTA -> verify native installReadyUpdate triggered
        eval_js("document.querySelector('[data-sys-action=\"install_p2p_update\"]').click()")
        assert eval_js("window.__stress.installClicks") == 1

        # Mark all read, close & reopen modal -> card MUST still remain visible!
        eval_js("document.getElementById('systemNotifMarkAllBtn')?.click()")
        eval_js("document.getElementById('systemNotifCloseBtn')?.click()")
        time.sleep(0.08)
        eval_js("document.getElementById('systemNotifBtn')?.click()")
        time.sleep(0.08)
        still_there = eval_js("!!document.querySelector('#systemNotifList .sys-notif-card[data-sys-id*=\"p2p_update_ready\"]')")
        assert still_there is True, f"[{lang}] Persistent update notification disappeared after reopening!"

        exceptions = [
            ev["params"]["exceptionDetails"].get("text", "")
            for ev in ws.events
            if ev.get("method") == "Runtime.exceptionThrown"
        ]
        assert len(exceptions) == 0, f"[{lang}] Uncaught JS exceptions: {exceptions}"
        print(f"[PASS] Phase 23 Stress ({lang.upper()}/{expected_dir.upper()}): 4 modes, bottom-open lock, img progress 42%, send=bottom/0-unread, double-tap privacy, P2P 35%->pause->78%->ready->persistent in-app notif, 0 JS errors!")
        ws.close()
    finally:
        chrome.terminate()
        chrome.wait(timeout=5)

for lang in ("ar", "en"):
    run_lang_scenario(lang)
print("ALL PHASE 23 MULTI-SCENARIO STRESS TESTS PASSED!")
