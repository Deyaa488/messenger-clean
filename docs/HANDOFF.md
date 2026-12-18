# Wavon (`messenger-clean`) — Agent Handoff & Build/Update Guide

> **Last Updated:** 2026-12-18  
> **Repository:** `https://github.com/Deyaa488/messenger-clean`  
> **Active Branch:** `wavon-privacy-screen`  
> **Latest Built APK Commit:** `cd7c081` (`knit.versionName=2.11.0-alpha.6`, `knit.versionCode=21100006`)  
> **Latest Verified Staging APK CI Run:** `https://github.com/Deyaa488/messenger-clean/actions/runs/50321491433` (`knit-messenger-staging-apk`, `51.61 MB`, `arm64-v8a` + R8, permanently signed)

---

## 1. Quick Orientation & Documentation Map (`docs/`)

Before editing code, read the relevant reference documents already maintained in this `docs/` folder:

| Document | Purpose |
|---|---|
| [`docs/README.md`](./README.md) | Executive architecture summary & master index of all project docs |
| [`docs/APK_SIGNING_POLICY.md`](./APK_SIGNING_POLICY.md) | **Mandatory** permanent APK signing identity, canonical SHA-256 fingerprint, monotonic `versionCode` formula, and CI/local verification rules |
| [`docs/01_FILE_AND_MODULE_INVENTORY.md`](./01_FILE_AND_MODULE_INVENTORY.md) | Package/file inventory and upstream vs. fork provenance |
| [`docs/02_FEATURE_DEEP_DIVE.md`](./02_FEATURE_DEEP_DIVE.md) | Internal mechanics of every major feature and bridge flow |
| [`docs/03_KNOWN_ISSUES_RISKS_BACKLOG.md`](./03_KNOWN_ISSUES_RISKS_BACKLOG.md) | Prioritized backlog of known issues, risks, and technical debt |
| [`docs/04_CROSS_FEATURE_DEPENDENCY_MAP.md`](./04_CROSS_FEATURE_DEPENDENCY_MAP.md) | Cross-subsystem blast-radius impact matrix |
| [`docs/05_GLOSSARY.md`](./05_GLOSSARY.md) | A–Z reference of internal classes, codecs, and protocols |

---

## 2. App Description

**Wavon** (rebranded from Knit) is an offline-first, end-to-end encrypted (E2EE) peer-to-peer Android mesh messaging application. It works over Bluetooth LE, Wi-Fi Direct / SoftAP, Wi-Fi Aware, LAN/mDNS, optional LoRa/Meshtastic bridges, and optional Internet relay spools without requiring centralized accounts or phone numbers.

Key capabilities:
- Direct messages, group chats, and a public **Nearby / Community** room.
- Encrypted image, file, video, voice message, view-once photo, and tiny-text messaging with causal message ordering and keyset-cursor history pagination.
- **P2P Offline App Updates (`P2pUpdateEngine`):** cryptographically signature-verified APK sharing and in-place installation between nearby devices over Hotspot/LAN, Wi-Fi Direct, or Bluetooth Mesh.
- **UI Personalization:** Full Arabic (RTL) & English (LTR) support, Light / Dark / AMOLED True Black themes, Liquid Glass mode, Privacy Screen overlay, and Global Blue Verification Badge.

---

## 3. Technical Architecture

| Layer | Technology & Key Files |
|---|---|
| **Android Shell & Native Screens** | Kotlin, Jetpack Compose, Koin DI (`KnitApplication.kt`, `MainActivity.kt`, `ui/KnitApp.kt`, `ui/settings/SettingsScreen.kt`, `ui/profile/`, `ui/about/`, `ui/donate/`) |
| **Primary Messaging UI** | Single-file WebView SPA at `app/src/main/assets/web/index.html` (~13.9k lines), hosted in `ui/custom/CustomMessengerScreen.kt` |
| **JS ↔ Kotlin Bridge** | `ui/custom/KnitBridge.kt` (`window.KnitNative` for JS→Kotlin, `window.KnitBridge` for Kotlin→JS) |
| **Local Persistence** | Room + SQLCipher (`knit.db`), DataStore (`SettingsStore.kt`), `ConversationPinStore.kt`, `LocalDelete`, `BlobStore` / `PartialBlobs` |
| **Mesh & Transport Plane** | `mesh/MeshService.kt`, `mesh/MeshManager.kt`, BLE (`mesh/bluetooth/`), Wi-Fi Aware (`mesh/wifiaware/`), Direct Wi-Fi (`transfer/`), Blobs (`BlobExchange.kt`), Spools (`mesh/spool/`) |
| **P2P Update Engine** | `update/P2pUpdateEngine.kt`, `P2pUpdateModels.kt`, `ApkSignatureVerifier.kt`, `P2pUpdateNotifier.kt` |
| **CI/CD & Signing** | `.github/workflows/build-apk.yml` — runs `:app:testDebugUnitTest`, optimizes `AppleColorEmoji.ttf`, builds permanently signed `:app:assembleStaging` (`arm64-v8a` + R8), and asserts the v2 signing certificate SHA-256 |

---

## 4. Building, Signing & P2P Update Compatibility (Critical)

To build an APK that installs cleanly **in-place** over existing Wavon installations (both manually and via **P2P Offline App Updates** between phones without data loss), every distributable build **must** satisfy all rules in [`docs/APK_SIGNING_POLICY.md`](./APK_SIGNING_POLICY.md):

1. **Permanent Signing Certificate (Fail-Closed):**
   - **Canonical SHA-256:** `30:F9:DC:56:36:99:D7:D3:3C:BD:E7:38:DB:1C:72:4A:46:1E:74:F9:F8:B5:8B:4E:F8:CB:22:BD:AB:42:BC:D7`
   - **Alias:** `knit-release` (PKCS12, RSA 4096-bit, APK Signature Scheme v2/v3).
   - **GitHub Actions Repository Secrets** (configured on `Deyaa488/messenger-clean`; never commit keystores or passwords):
     - `KNIT_KEYSTORE_BASE64`
     - `KNIT_SIGNING_STORE_PASSWORD`
     - `KNIT_SIGNING_KEY_ALIAS`
     - `KNIT_SIGNING_KEY_PASSWORD`
   - `.github/workflows/build-apk.yml` decodes the keystore to `$RUNNER_TEMP/knit-release.jks`, builds `:app:assembleStaging -Pknit.stagingAbis=arm64-v8a`, deletes the temp keystore in `if: always()`, and runs an embedded Python verifier asserting the APK's v2 certificate matches `EXPECTED_SIGNING_SHA256`.
2. **Monotonic Version Bump (`gradle.properties`) for P2P Updates:**
   - `P2pUpdateEngine` compares `versionCode` and verifies the APK v2/v3 signing certificate (`ApkSignatureVerifier.kt`) + package name (`P2pUpdateModels.EXPECTED_PACKAGE_NAME`) before offering or installing an update.
   - `app/build.gradle.kts` enforces the formula:
     ```text
     versionCode = major * 10_000_000 + minor * 100_000 + patch * 1_000 + stage * 100 + n
     (stage: alpha = 0, beta = 1, rc = 2, stable = 9)
     ```
   - Current values in `gradle.properties`: `knit.versionName=2.11.0-alpha.6`, `knit.versionCode=21100006`.
   - For the next distributable update that phones should receive over P2P, bump to e.g. `2.11.0-alpha.7` / `21100007`.
3. **Staging-Only CI Policy:**
   - Always ship `:app:assembleStaging` (`arm64-v8a` + R8). Never ship ephemeral debug-signed APKs.

---

## 5. Git Branches, Commits & Permanent Stable Tags

### Permanent Stable Tags (NEVER modify, delete, or force-push)
- `stable-v1-calls-working-2026-12-12`
- `stable-v2-polish-working-2026-12-12`
- `stable-v3-wavon-rebrand-2026-12-17` (commit `fa03cb3` — confirmed stable baseline with full Wavon rebrand)

### Recent Commit History on `wavon-privacy-screen`
- `cd7c081` — **Latest verified APK build:** 120Hz IME perf, double-tap Privacy Screen UX, security hardening, image progress bar, bottom scroll lock, outgoing unread guard, top-bar blue verification badge, P2P update persistent in-app notification, Phase 22 & 23 Chromium E2E/stress tests.
- `83e7012` — Removed Liquid Glass `.sidebar` `position: relative` override blocking mobile chat entry + narrow-screen profile pill polish.
- `9c1d789` — Guarded null `state` in `applyWebLanguage` (fixed black screen in EN) & moved Phase 21 CSS to end of main style.
- `aa03e83` — Privacy Screen, AMOLED mode, app-wide Liquid Glass, voice scrubber & i18n.
- `fa03cb3` — `stable-v3-wavon-rebrand-2026-12-17`.

---

## 6. What Was Accomplished in Latest Build (`cd7c081`)

### Modified & Added Files
1. `app/src/main/assets/web/index.html`
2. `app/src/main/java/app/getknit/knit/MainActivity.kt`
3. `app/src/main/java/app/getknit/knit/ui/custom/CustomMessengerScreen.kt`
4. `app/src/main/java/app/getknit/knit/ui/custom/KnitBridge.kt`
5. `app/src/main/java/app/getknit/knit/ui/KnitApp.kt`
6. `app/src/main/java/app/getknit/knit/ui/theme/AppLocaleManager.kt`
7. `app/src/main/java/app/getknit/knit/data/ConversationPinStore.kt`
8. `scripts/test_v6_phase22_e2e_chromium.py` (new)
9. `scripts/test_v6_phase23_stress_suite.py` (new)

### Feature & Fix Summary
- **120Hz Refresh Rate & IME Performance:** Added `requestHighRefreshRate()` in `MainActivity.kt`; added `body.ime-transitioning` lightweight transition mode, `contain: layout style`, and reduced Liquid Glass blur (`26px` → `16px`) in `index.html` so the keyboard opens smoothly on 120Hz displays.
- **Privacy Screen UX:** Changed trigger from 3 taps to **2 consecutive taps (double-tap)**; enlarged privacy character (`min(64vw, 295px)`, `max-height: 54%`) and bubble text (`clamp(23px, 6.4vw, 31px)`); auto-dismisses when exiting a chat.
- **Liquid Glass Chat Header Pill:** Compacted `.chat-header-info` to `39px` height (matching the `39px` circular action buttons), `max-width: min(56vw, 220px)`, avatar `37px`.
- **AMOLED True Black System Bars:** Synced `#000000` status/navigation bar colors from `index.html` via `KnitNative.setAmoledMode` → `CustomMessengerScreen.kt`.
- **Security & Stability Hardening:** Hardened WebView / Intent / locale / pin-store handling across `CustomMessengerScreen.kt`, `MainActivity.kt`, `KnitApp.kt`, `KnitBridge.kt`, `AppLocaleManager.kt`, and `ConversationPinStore.kt`.
- **Incoming Image Progress Bar & i18n:** Mounted inline `[data-progress-wrap]` / `[data-progress-bar]` / `[data-progress-val]` inside un-downloaded incoming image cards; expanded `onTransferProgress` to search all conversations and match `attachmentHash` / `blobHash` / `id` with in-place DOM updates; localized Arabic/English attachment labels.
- **Bottom-Open Scroll Lock & Outgoing Unread Guard:** Guarded `recordConvScroll` against hidden/IME-transitioning states; ignored stale or `scrollTop <= 2` saved positions on open; pinned bottom across post-layout `rAF` and async `<img>` decodes; forced `renderMessages(true)` on send/own echo; synced `lastReadAt` in `KnitBridge.sendTextMessage` and suppressed unread badges in `#convList` when the latest message is sent by `'me'`.
- **Top-Bar Blue Verification Badge:** Fixed `updateUserUI()` to read `user.nodeId || user.id` so verified users see their blue badge on `#myName` immediately on the first screen.
- **P2P Update Persistent In-App Notification:** When `P2pUpdatePhase` reaches `READY_TO_INSTALL`, `renderNativeUpdateState` pushes a persistent (`persistent: true`, `dismissible: false`, `category: 'update'`) notification with an inline **Install Update Now** CTA into `#systemNotifList` (`window.SystemNotifications`).

---

## 7. Bugs Encountered & How They Were Solved

| Symptom | Root Cause | Solution Applied |
|---|---|---|
| Black screen on boot in English | `applyWebLanguage` accessed `state` before initialization | Null-guarded `state` in `applyWebLanguage` (`9c1d789`) |
| Unable to enter any chat in Liquid Glass mode | `.sidebar` had `position: relative` override in Liquid Glass CSS, breaking mobile overlay hide | Removed conflicting `position: relative` override (`83e7012`) |
| Incoming images looked frozen at distance until 100% | Un-downloaded image card lacked `data-progress-bar`/`data-progress-val`, and `onTransferProgress` only checked active chat | Added inline progress DOM elements + global `attachmentHash`/`blobHash` lookup (`cd7c081`) |
| Conversations opened at top/middle instead of bottom | `recordConvScroll` saved `scrollTop: 0` while `#messages` was hidden behind `#sidebar`; async image loads shifted `scrollHeight` after single `rAF` | Guarded `recordConvScroll` on visibility/IME, ignored stale/`scrollTop <= 2` entries, added post-layout + `img.onload` bottom lock (`cd7c081`) |
| Own sent message appeared as unread/new in `#convList` | Clock skew / delayed `lastReadAt` caused `countUnreadIn` > 0 even when latest message was from `'me'`; `sendMessage` didn't pass `forceScrollBottom = true` | Synced `lastReadAt` in `sendTextMessage`, forced `unread = 0` when latest message is own, forced scroll to bottom on send (`cd7c081`) |
| Blue verification badge missing on verified user's top profile bar | `UiUserProfile` exposes `nodeId` (no `id`), while `updateUserUI()` checked `user.id` | Changed `updateUserUI()` to `user.nodeId || user.id` (`cd7c081`) |
| Completed P2P update only showed in OS notif & Settings | `renderNativeUpdateState` never pushed `READY_TO_INSTALL` to `window.SystemNotifications` | Auto-pushes persistent `cat-update` notification with Install button into `#systemNotifList` (`cd7c081`) |

---

## 8. Standing Decisions & Constraints

1. **Staging-Only CI:** Always build `:app:assembleStaging` (`arm64-v8a` + R8) with the permanent signing keystore. Do not add Debug APK CI jobs.
2. **Explicit Authorization:** Never `git commit`, `git push`, or trigger CI builds without explicit user approval.
3. **Experimental Emoji Font:** `AppleColorEmoji.ttf` is for personal testing only and must be replaced with Twemoji or OpenMoji before any public release.
4. **`resolveConversationScrollPlan` Contract:** Existing unit tests (`scripts/test_v6_part2.mjs`, `phase3`, `phase17`) assert Case A (unread), Case B (restore saved middle scroll), Case C (bottom), and `loadingOlder` (prepend). Keep this pure function contract intact.

---

## 9. Next Recommended Task: Full Knit Remnants Cleanup

A deep forensic audit already identified all remaining original **Knit** references in the codebase (not yet modified):
- **Why Google Play suggests updating to original Knit:** `applicationId = "app.getknit.knit"` (`app/build.gradle.kts:114`) + `P2pUpdateModels.EXPECTED_PACKAGE_NAME = "app.getknit.knit"`. Changing `applicationId` (e.g., to `app.wavon.messenger`) permanently separates Wavon from Knit on Google Play, **but** installs as a fresh app (one-time backup/restore + updating `EXPECTED_PACKAGE_NAME` & `docs/APK_SIGNING_POLICY.md`).
- **Play Store & Donation Links:** `Links.kt:12` (`PLAY_LISTING_URL`), `DonateScreen.kt:136–145` (`ko-fi.com/knit`, `liberapay.com/zaventh/`, `github.com/sponsors/getknit`).
- **Knit Servers & Models:** `AndroidPublicSpoolDirectory.kt:63` (`hosted.getknit.app`), `res/values/spools.xml` (`public-1.spool.getknit.app`, `anywhere.getknit.app`), `SttModel.kt:57` & `TranslateDirections.kt:14–194` (`getknit.app/models/...`).
- **Auto-Reply & Invite Links:** `DmAutoReplyPolicy.kt:137` (`"It's part of a Knit mesh... https://getknit.app"`), `ContactCard.kt:40`, `RelayInvite.kt:45`, `AndroidManifest.xml:154–190`.
- **UI Strings (`strings.xml` across all locales including `values-ar`):** `about_website_subtitle` (`getknit.app`), `about_source_code_subtitle` (`github.com/getknit/knit`), `share_app_dialog_body`, `add_contact_input_hint`, `whats_new_full_changelog` (`whatsnew.fyi`).

---

## 10. Run, Build & Test Commands

### Run All 22 Node.js Regression Tests
```bash
PASS=0; FAIL=0
for f in scripts/test_v6_*.mjs; do
  node "$f" >/dev/null 2>&1 && PASS=$((PASS+1)) || { echo "FAIL: $f"; FAIL=$((FAIL+1)); }
done
echo "PASS=$PASS FAIL=$FAIL"
```

### Run Headless Chromium E2E & Multi-Scenario Stress Suites (AR/RTL + EN/LTR)
```bash
python3 scripts/test_v6_phase22_e2e_chromium.py
python3 scripts/test_v6_phase23_stress_suite.py
```

### Run Android JVM Unit Tests (requires JDK 21 + Android SDK)
```bash
./gradlew :app:testDebugUnitTest --no-daemon --stacktrace --console=plain
```

### Build Permanently Signed Staging APK (CI & Local)
- **CI (Recommended):** Pushing to `wavon-privacy-screen` automatically runs `.github/workflows/build-apk.yml` (`:app:assembleStaging -Pknit.stagingAbis=arm64-v8a`) and uploads `knit-messenger-staging-apk`. (Add `[skip ci]` to commit messages for docs-only commits.)
- **Local:** Ensure gitignored `keystore.properties` is present at repo root, then run:
  ```bash
  ./gradlew :app:assembleStaging -Pknit.stagingAbis=arm64-v8a --no-daemon --stacktrace --console=plain
  ```
