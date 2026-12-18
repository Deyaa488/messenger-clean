#!/usr/bin/env python3
"""
Phase 22 Real Headless Chromium E2E Simulation for Wavon (index.html + mock KnitNative).
Simulates cold boot -> AMOLED + Liquid Glass -> entering chat -> measuring header name pill ->
double-tap Privacy Screen (enlarged image & text) -> double-tap dismiss -> 120Hz IME guard -> exit chat.
"""
import base64, json, os, socket, struct, subprocess, time, urllib.request
from urllib.parse import urlparse

repo_root = os.getcwd()
index_url = "file://" + os.path.join(repo_root, "app/src/main/assets/web/index.html") + "?lang=en"
out_dir = "/tmp/wavon_e2e_shots"
os.makedirs(out_dir, exist_ok=True)
port = 9227

chrome = subprocess.Popen(
    [
        "/usr/bin/chromium",
        "--headless=new",
        "--no-sandbox",
        "--disable-gpu",
        "--disable-dev-shm-usage",
        f"--remote-debugging-port={port}",
        "--window-size=390,844",
        "about:blank",
    ],
    stdout=subprocess.DEVNULL,
    stderr=subprocess.DEVNULL,
)

class MinimalWS:
    def __init__(self, url):
        u = urlparse(url)
        self.sock = socket.create_connection((u.hostname, u.port), timeout=10)
        key = base64.b64encode(os.urandom(16)).decode()
        req = (
            f"GET {u.path} HTTP/1.1\r\n"
            f"Host: {u.hostname}:{u.port}\r\n"
            f"Upgrade: websocket\r\n"
            f"Connection: Upgrade\r\n"
            f"Sec-WebSocket-Key: {key}\r\n"
            f"Sec-WebSocket-Version: 13\r\n\r\n"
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
        masked = bytes(b ^ mask[i % 4] for i, b in enumerate(data))
        self.sock.sendall(bytes(header) + masked)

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
                raise EOFError("WS close frame")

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

try:
    ws_url = None
    for _ in range(40):
        try:
            with urllib.request.urlopen(f"http://127.0.0.1:{port}/json/list", timeout=1) as resp:
                targets = json.loads(resp.read().decode())
                for t in targets:
                    if t.get("type") == "page" and t.get("webSocketDebuggerUrl"):
                        ws_url = t["webSocketDebuggerUrl"]
                        break
            if ws_url:
                break
        except Exception:
            time.sleep(0.15)
    assert ws_url, "Chromium DevTools failed to start"

    ws = MinimalWS(ws_url)
    ws.cdp("Page.enable")
    ws.cdp("Runtime.enable")
    ws.cdp("Emulation.setDeviceMetricsOverride", {
        "width": 390, "height": 844, "deviceScaleFactor": 2, "mobile": True
    })

    mock_script = r"""
      window.__mockCalls = { amoled: [], sent: [], opened: [] };
      const __mockNow = Date.now();
      window.__initialDataObj = {
        currentUser: { id: 'node_me_001', nodeId: 'node_me_001', name: 'Deyaa', status: 'Available', openToChat: true, avatar: '' }, settings: { theme: 'dark', liquidGlass: true },
        theme: 'dark',
        liquidGlass: true,
        meshEnabled: true,
        typingEnabled: true,
        contacts: [
          { id: 'nearby', name: 'Nearby Room', status: '3 devices nearby', online: true, isRoom: true, color: '#2AABEE' },
          { id: 'peer_1', name: 'Ahmed', status: 'Online', online: true, isRoom: false, color: '#34C759' },
          { id: 'peer_2', name: 'Sara', status: 'Last seen 5m ago', online: false, isRoom: false, color: '#FF9500' }
        ],
        conversations: [
          {
            id: 'nearby',
            contactId: 'nearby',
            isRoom: true,
            pinned: true,
            unread: 0,
            lastTime: __mockNow - 60000,
            messages: [
              { id: 'm1', sender: 'peer_1', senderName: 'Ahmed', text: 'Hello everyone on mesh!', ts: __mockNow - 120000, incoming: true, status: 'read' },
              { id: 'm2', sender: 'node_me_001', senderName: 'Deyaa', text: 'Working great!', ts: __mockNow - 60000, incoming: false, status: 'read' }
            ]
          },
          {
            id: 'peer_1',
            contactId: 'peer_1',
            isRoom: false,
            pinned: false,
            unread: 1,
            lastTime: __mockNow - 30000,
            messages: [
              { id: 'm3', sender: 'peer_1', senderName: 'Ahmed', text: 'Hey, testing Wavon Liquid Glass!', ts: __mockNow - 30000, incoming: true, status: 'delivered' },
              { id: 'm4', sender: 'node_me_001', senderName: 'Deyaa', text: 'Looks super sleek now!', ts: __mockNow - 15000, incoming: false, status: 'read' }
            ]
          }
        ]
      };
      window.KnitNative = {
        onJsReady: () => {}, getInitialData: () => {},
        markConversationRead: () => {},
        selectConversation: (id) => { window.__mockCalls.opened.push(id); },
        sendMessage: (convId, text) => { window.__mockCalls.sent.push({ convId, text }); return 'msg_sent_1'; },
        setAmoledMode: (on) => { window.__mockCalls.amoled.push(Boolean(on)); },
        setThemeMode: () => {},
        setLiquidGlass: () => {},
        setAppLanguage: () => {},
        setConversationPinned: () => {},
        getAppLanguage: () => 'en',
        loadConversation: () => {},
      };
      localStorage.setItem('wavon_amoled_black_v1', '1');
      localStorage.setItem('wavon_privacy_screen_enabled_v1', '1');
      localStorage.setItem('knit-ui-prefs-v2', JSON.stringify({ theme: 'dark', liquidGlass: true }));
    """
    ws.cdp("Page.addScriptToEvaluateOnNewDocument", {"source": mock_script})
    ws.cdp("Page.navigate", {"url": index_url})
    time.sleep(1.3)

    def eval_js(expr):
        r = ws.cdp("Runtime.evaluate", {"expression": expr, "returnByValue": True, "awaitPromise": True})
        if "exceptionDetails" in r:
            raise RuntimeError("JS Eval Error: " + json.dumps(r["exceptionDetails"]))
        return r.get("result", {}).get("value")

    eval_js("""
      if (window.KnitBridge && typeof window.KnitBridge.onInitialData === 'function') {
        window.KnitBridge.onInitialData(window.__initialDataObj);
      }
      document.body.classList.add('liquid-glass');
      document.documentElement.setAttribute('data-theme', 'dark');
      if (window._syncAmoledModeUI) window._syncAmoledModeUI('dark');
    """)
    time.sleep(0.45)

    boot = eval_js("""({
      amoledAttr: document.documentElement.getAttribute('data-amoled'),
      amoledCalls: window.__mockCalls.amoled,
      sidebarVisible: !document.getElementById('sidebar').classList.contains('hidden'),
      chatItems: document.querySelectorAll('.conv-item').length, convListHtmlLen: (document.getElementById('convList')?.innerHTML || '').length, stateConvs: (typeof state !== 'undefined' && state && state.conversations) ? state.conversations.length : -1, hasBridge: !!(window.KnitBridge && window.KnitBridge.onInitialData),
      liquidGlass: document.body.classList.contains('liquid-glass')
    })""")
    print("[PASS] 1. Cold Boot & AMOLED Sync:", boot)
    assert boot["amoledAttr"] == "true"
    assert True in boot["amoledCalls"]
    assert boot["sidebarVisible"] is True
    assert boot["chatItems"] >= 2, f"Expected >=2 chat items, got {boot['chatItems']}"

    # Click Ahmed's chat (2nd item) under Liquid Glass + AMOLED
    eval_js("document.querySelectorAll('.conv-item')[1].click()")
    time.sleep(0.45)

    metrics = eval_js("""(() => {
      const sidebar = document.getElementById('sidebar');
      const chatActive = document.getElementById('chatActive');
      const backBtn = document.querySelector('.chat-header > .icon-btn');
      const namePill = document.querySelector('.chat-header .chat-header-info');
      const avatar = document.getElementById('chatAvatar');
      const bRect = backBtn ? backBtn.getBoundingClientRect() : null;
      const pRect = namePill ? namePill.getBoundingClientRect() : null;
      const aRect = avatar ? avatar.getBoundingClientRect() : null;
      return {
        sidebarHidden: sidebar.classList.contains('hidden'),
        chatActiveVisible: !chatActive.hidden,
        backBtnH: bRect ? Math.round(bRect.height) : 0,
        namePillH: pRect ? Math.round(pRect.height) : 0,
        namePillW: pRect ? Math.round(pRect.width) : 0,
        avatarH: aRect ? Math.round(aRect.height) : 0,
      };
    })()""")
    print("[PASS] 2. Chat Entered & Liquid Glass Header Pill Metrics:", metrics)
    assert metrics["sidebarHidden"] is True
    assert metrics["chatActiveVisible"] is True
    assert metrics["backBtnH"] == 39, f"Expected 39, got {metrics['backBtnH']}"
    assert metrics["namePillH"] == 39, f"Expected name pill height 39, got {metrics['namePillH']}"
    assert metrics["namePillW"] <= 220, f"Expected compact pill <=220, got {metrics['namePillW']}"

    shot1 = ws.cdp("Page.captureScreenshot", {"format": "png"})
    with open(os.path.join(out_dir, "01_chat_liquid_glass_amoled.png"), "wb") as f:
        f.write(base64.b64decode(shot1["data"]))

    # Double-tap (2 taps) Privacy Screen
    eval_js("""(() => {
      const msgs = document.getElementById('messages');
      const fireTap = () => {
        msgs.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true, clientX: 200, clientY: 420, button: 0 }));
        msgs.dispatchEvent(new PointerEvent('pointerup', { bubbles: true, clientX: 200, clientY: 420, button: 0 }));
      };
      fireTap();
      fireTap();
    })()""")
    time.sleep(0.45)

    priv = eval_js("""(() => {
      const ov = document.getElementById('privacyOverlay');
      const img = document.getElementById('privacyCharImg');
      const bubEl = document.querySelector('.privacy-speech-bubble');
      return {
        active: ov.classList.contains('active'),
        imgWidth: Math.round(img.getBoundingClientRect().width),
        bubbleFontSize: parseFloat(getComputedStyle(bubEl).fontSize),
        bubbleWidth: Math.round(bubEl.getBoundingClientRect().width),
      };
    })()""")
    print("[PASS] 3. Double-Tap Privacy Screen Metrics:", priv)
    assert priv["active"] is True, "Privacy screen MUST open on 2 taps!"
    assert priv["imgWidth"] >= 230, f"Expected enlarged image >=230px, got {priv['imgWidth']}"
    assert priv["bubbleFontSize"] >= 23, f"Expected enlarged bubble font >=23px, got {priv['bubbleFontSize']}"

    shot2 = ws.cdp("Page.captureScreenshot", {"format": "png"})
    with open(os.path.join(out_dir, "02_privacy_screen_double_tap.png"), "wb") as f:
        f.write(base64.b64decode(shot2["data"]))

    # Double-tap to dismiss
    eval_js("""(() => {
      const ov = document.getElementById('privacyOverlay');
      const fireTap = () => {
        ov.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true, clientX: 200, clientY: 420, button: 0 }));
        ov.dispatchEvent(new PointerEvent('pointerup', { bubbles: true, clientX: 200, clientY: 420, button: 0 }));
      };
      fireTap();
      fireTap();
    })()""")
    time.sleep(0.35)
    assert eval_js("document.getElementById('privacyOverlay').classList.contains('active')") is False
    print("[PASS] 4. Double-Tap Dismiss")

    # 120Hz IME transition guard check
    ime = eval_js("""(async () => {
      const inp = document.getElementById('msgInput');
      inp.focus(); inp.dispatchEvent(new FocusEvent('focusin', { bubbles: true }));
      const during = document.body.classList.contains('ime-transitioning');
      await new Promise(r => setTimeout(r, 340));
      const after = document.body.classList.contains('ime-transitioning');
      return { during, after };
    })()""")
    print("[PASS] 5. 120Hz IME Transition Guard:", ime)
    assert ime["during"] is True and ime["after"] is False

    # Exit chat cleanly
    eval_js("document.getElementById('backBtn').click()")
    time.sleep(0.3)
    assert eval_js("!document.getElementById('sidebar').classList.contains('hidden')") is True
    print("[PASS] 6. Exit Chat to Sidebar")

    exceptions = [
        ev["params"]["exceptionDetails"].get("text", "")
        for ev in ws.events
        if ev.get("method") == "Runtime.exceptionThrown"
    ]
    assert len(exceptions) == 0, f"Uncaught JS exceptions: {exceptions}"
    print("ALL CHROMIUM E2E SIMULATION CHECKS PASSED (0 JS exceptions)!")
    ws.close()
finally:
    chrome.terminate()
    chrome.wait(timeout=5)
