# Section 2 — Feature-by-Feature Deep Explanation

---

## 2.1 Messaging (Direct Messages, Groups, Community/Nearby, and Commons)

### User Perspective
Users exchange text, photos, videos, files, voice notes, locations, replies, forwards, and reactions in four conversation types:
1. **Direct Messages (1-on-1 DMs)**: Private E2E encrypted chats with a peer (`nodeId`).
2. **Groups**: Private E2E encrypted multi-member chats (`groupId`).
3. **Community (internally `Conversations.NEARBY`)**: Open local mesh broadcast room visible to nearby peers, with admin moderation (mute/ban/delete/verify).
4. **Commons**: Internet-plane scoped rooms shared via invite/secret (`FrameType.COMMONS`).

### Internal Step-by-Step Mechanics
1. **Outbound (`index.html` → `KnitBridge.kt` → `MeshManager.kt`)**:
   - `index.html` invokes `KnitNative.sendTextMessage(...)` or `sendStagedAttachment(...)`.
   - `KnitBridge.kt` attaches `DevCosmeticsCodec` tags (if applicable) and routes to:
     - **Community (`Conversations.NEARBY`)**: `MeshManager.sendChat(recipientId = null, group = null)` → enforces centralized `communityModeration.shouldBlockOutgoingCommunitySend()` and `MlTextModerator` (`isTextFlagged`) → saves plaintext `MessageEntity` → wraps in cleartext `ChatContent` → Ed25519-signs via `originateSigned()` → floods via `MeshRouter.sendOwn()`.
     - **DM (`recipientId != null`)**: `MeshManager.sendChat()` → encrypts attachment with a fresh per-send key (`sealAttachment()`), builds `MessageEntity` → piggybacks pending `inlineAcks` (v2/v3 DM ratchet) → encrypts payload via `sealEnvelopeFor()` (Double Ratchet `RatchetEngine`/`RatchetSessions`). If recipient's key is unknown, saves locally with `pendingKey = true` (auto-retransmitted when `handleProfile()` later receives their key). Calls `originateSigned()` + emits a compact LoRa copy via `offerChatLoraDirect()`.
     - **Group (`group != null`)**: `MeshManager.sendChat()` → seals attachment + seals payload to group members via `GroupRatchetEngine` (`sealEnvelopeFor()`). Unlike DMs, does **not** piggyback `inlineAcks` and does **not** mark `pendingKey = true` if member keys are missing.
     - **Commons**: `MeshManager.sendCommons()` → seals attachment (`requireKey = true`), builds `CommonsPost(ScopeCrypto.commonsScopeId(room.secret), ChatContent)`, signs, stores via `commons.post()`, and triggers `scopeSync.onCustodyChanged()` (`DeliveryPlane.Internet`).
2. **Inbound (`InboundPipeline.kt` → Room → `KnitBridge.kt` → `index.html`)**:
   - `InboundPipeline.handleChat()` verifies the Ed25519 signature, decrypts DM/Group envelopes (or reads cleartext for Community), checks blocks/mutes, parses/verifies `DevCosmeticsCodec` via `AdminAuthorityPolicy`, inserts into Room (`MessageDao`), triggers `BlobExchange` for attachment hashes, and invokes `MessageNotifier.post()`.
   - `KnitBridge.startObservingMeshEvents()` collects Room flows, maps `MessageEntity` → `UiMessage` (preserving real `sentAt`, nullable `arrivedAt`, `voicePeaks`, reactions), and pushes JSON into `index.html`.
3. **Keyset-Cursor Pagination (`MessageDao.kt` → `MessageRepository.kt` → `KnitBridge.kt` → `index.html`)**:
   - Initial load fetches the newest page; scrolling to top calls `KnitNative.loadOlderMessages(convId, beforeTs, beforeId)` using deterministic `(effectiveTs, id)` keyset cursors (`COALESCE(NULLIF(arrivedAt, 0), sentAt)`).
   - `index.html`'s `_mergeMessagesInternal()` merges live updates without discarding already-loaded older pages or losing scroll position.

### Dependencies & Known Fragile Assumptions
- **Depends on**: `MeshService`, `MeshRouter`, `RatchetEngine`, `BlobExchange`, `MessageDao`, `KnitBridge`, `CommunityModerationEngine`, `MessageNotifier`.
- **Fragile assumptions**: Chronological ordering relies on `effectiveTs` (preferring `arrivedAt` over sender's potentially skewed `sentAt`). Upstream native `ChatScreen.kt` still exists alongside `index.html` and can confuse contributors.

---

## 2.2 Mesh Networking, Transports & Background Resilience

### User Perspective
Knit discovers nearby users and delivers messages automatically without Internet, cellular data, or central servers, surviving screen-off, Doze, reboots, and Recents swipes (subject to OS/OEM limits).

### Internal Step-by-Step Mechanics
- **Lifecycle (`MeshService.kt`, `BootReceiver.kt`, `BackgroundBattery.kt`)**:
  - Foreground Service (`android:stopWithTask="false"`, `connectedDevice|location` on API 29–32, `connectedDevice` on API 33+).
  - Claims `startForeground()` immediately in `onCreate()` before resolving Koin asynchronously (avoiding 5s FGS and 20s ANR timeouts).
  - Maintains a 15-minute `AlarmManager.setWindow(..., OnAlarmListener)` heartbeat (`heartbeatHeal()`), a one-shot `TYPE_SIGNIFICANT_MOTION` sensor heal, and `BootReceiver` (`BOOT_COMPLETED` + `MY_PACKAGE_REPLACED`).
  - `onTaskRemoved()` re-asserts foreground state, repairs lapsed heartbeats, and—only when the user explicitly granted the Android battery-optimization exemption (`TaskRemovalPolicy`)—arms a one-shot `armRevive()` alarm preserved across OEM swipe-kill `onDestroy()` (while `ACTION_STOP` cancels all alarms).
- **Transports (`CompositeMeshTransport.kt`)**:
  1. **BLE GATT (`BluetoothMeshTransport.kt`)**: Continuous advertising/scanning, GATT transport, LE Coded PHY long-range mode, orphan ACL recovery.
  2. **Wi-Fi Aware / NAN (`WifiAwareTransport.kt`)**: High-bandwidth local discovery and NDP data paths, dormancy policies.
  3. **Direct UDP / LAN (`DirectLinks.kt`, `LinkArq.kt`)**: Hole-punched UDP with custom ARQ reliability.
  4. **Wi-Fi Direct / SoftAP (`AndroidDirectWifi.kt`, `DirectWifiLease.kt`)**: On-demand high-bandwidth P2P link arbitrated by `DirectWifiLease` (`CALL` > `TRANSFER` > `UPDATE`).
  5. **LoRa / Meshtastic (`LoraMeshTransport.kt`, `MeshtasticGatt.kt`)**: Long-range low-bandwidth text relay via paired Meshtastic hardware.
  6. **Internet Spool Relay (`ScopeSync.kt`, `SpoolConnection.kt`)**: Optional zero-knowledge encrypted relay over Internet using blind-signed tickets (`TicketRefresher.kt`) and proof-of-work (`SpoolPow.kt`).
- **Store-and-Forward (`ForwardRepository.kt`, `BlobExchange.kt`)**: Frames and encrypted attachment blobs are held in custody and opportunistically forwarded when peers come into range.
- **Cryptography (High-Level Note)**: Full Double Ratchet (`RatchetEngine.kt`, `RatchetSessions.kt`, ~2,200L), Group Ratchet (`GroupRatchetEngine.kt`), XEdDSA verification (`XeddsaVerify.kt`), and Scope Crypto (`ScopeCrypto.kt`) are too large to detail line-by-line here; conceptually, DMs use Signal-style Double Ratchet sessions with Ed25519 identity keys and per-attachment symmetric keys, Groups use sender-key/group ratchets, and Spools use scope-derived symmetric keys so relays never see plaintext or social graphs.

### Dependencies & Known Fragile Assumptions
- **Depends on**: Android Keystore (`IdentityKeyStore`), Room (`ForwardDao`, `BlobDao`), `PowerMonitor`, runtime radio permissions (`Permissions.kt`).
- **Fragile assumptions**: On Android 12+, background FGS restarts fail unless the user granted battery-optimization exemption or an OS-exempt broadcast (`BOOT_COMPLETED`) fires. Aggressive OEM task killers (Xiaomi/Oppo/Vivo) may still kill processes unless exempted.

---

## 2.3 Voice Calls & Walkie-Talkie (Online + Offline LAN/SoftAP)

### User Perspective
Users can place 1-on-1 voice calls (full-duplex WebRTC audio) or walkie-talkie push-to-talk clips over Internet, local Wi-Fi/LAN, hotspot/SoftAP, or Wi-Fi Direct, with optional live captions / on-device STT transcripts.

### Internal Step-by-Step Mechanics
- **Signaling & State (`CallManager.kt`, `CallController.kt`, `CallActivity.kt`, `CallWiring.kt`)**:
  - Call setup signals (`sendCallSignal`) traverse the mesh/direct path. Glare (simultaneous outgoing calls) resolves deterministically.
  - `AppForegroundTracker` tracks foreground visibility for incoming call presentation.
  - `DirectWifiLease` grants `CALL` the **highest priority**, preempting any active `TRANSFER` or `UPDATE` lease.
- **Offline Media Transport (`WebRtcCallMedia.kt`, `DirectNetworkDetector.kt`, `LanInterfaceDiscovery.kt`)**:
  - `LanInterfaceDiscovery` enumerates valid local RFC1918 LAN/SoftAP/hotspot interfaces (filtering loopback, VPN, cellular, P2P, link-local, public, and down interfaces).
  - `DirectNetworkDetector` monitors local network/hotspot changes using `UNBOUND_HANDLE = 0L` when unbound, triggering ICE/interface refresh in `WebRtcCallMedia` on open, `DISCONNECTED`, or restart.
  - If full-duplex WebRTC cannot establish audio, falls back to **Walkie-Talkie mode** (`Walkie.kt`, `WalkieTalk.kt`, `TalkRecorder.kt`), surfaced distinctly in `index.html` as `walkie_connected`.
- **Audio Resource Isolation (`KnitBridge.kt`)**: Starting a call cancels any active `VoiceRecorder` on the Main scope and stops `VoicePlayer` so microphone/audio focus never deadlock.

### Dependencies & Known Fragile Assumptions
- **Depends on**: `DirectWifiLease`, `MeshManager.sendCallSignal`, `WebRTC` native library, `MicGate`, `AndroidDirectWifi`, `CallPreferenceStore.preferMesh`.
- **Fragile assumptions**: `TalkRecorder.kt` and `CaptureTap.kt` use `Thread.sleep` for frame pacing on worker threads; Moonshine STT (`SttModel.kt`) downloads models from upstream `https://getknit.app/models/stt/...`.

---

## 2.4 Peer-to-Peer App Update Distribution & Share App

### User Perspective
1. **Share App**: Visible directly on the first Settings screen (both native `SettingsScreen.kt` and WebView Settings) next to App Language; opens Android's share sheet with the installed APK (`ShareApk.kt` / `ApkMerger.kt`).
2. **P2P App Updates**: When two Knit devices meet offline (LAN/Wi-Fi Direct/mesh) and one has a newer validly signed version, the older device discovers it, optionally auto-downloads (enabled by default in `SettingsStore`, toggleable in Settings), verifies the APK cryptographically, notifies the user, and opens Android's package installer. Live transfer state is visible in Settings → Update Distribution Status (`#p2pUpdateStatusModal`).

### Internal Step-by-Step Mechanics (`app/src/main/java/app/getknit/knit/update/`)
- **Discovery (`P2pUpdateEngine.kt`, `P2pUpdateModels.kt`, `MeshService.kt`)**: Advertises local `versionCode`, `sha256`, `totalBytes`, and `chunkCount` over `MeshManager.sendP2pUpdateSignal()` when neighbors connect.
- **Chunking & Storage (`P2pUpdateChunkManager.kt`, `P2pUpdateStorage.kt`)**: Splits APK into **256 KiB** chunks with per-chunk SHA-256 verification and persistent resume bitmap on disk — survives disconnects, app restarts, corrupted chunk replacement, and switching from Peer A to Peer B mid-download.
- **Transport (`P2pUpdateTransport.kt`, `DirectWifiLease.kt`)**: Streams chunks over local TCP (existing LAN or lowest-priority `DirectWifiLease.Owner.UPDATE` Wi-Fi Direct lease, immediately preempted by voice calls).
- **Security Gate (`ApkSignatureVerifier.kt`)**: **Fail-closed** verification requiring full-file SHA-256 match, `applicationId == app.getknit.knit`, `versionCode > current`, and APK Signature Scheme v2+ signing certificate SHA-256 matching Knit's permanent release certificate.
- **UX (`P2pUpdateNotifier.kt`, `KnitBridge.kt`, `index.html`)**: Dedicated notification channel + `getP2pUpdateDetailedStatus()` / `installReadyUpdate()` bridge methods. Zero update transfer logic lives in JS.

### Dependencies & Known Fragile Assumptions
- **Depends on**: `MeshService` neighbor events, `DirectWifiLease` (`UPDATE`), `SettingsStore.autoDownloadUpdates`, `FileProvider`, `REQUEST_INSTALL_PACKAGES` permission, permanent signing key (`APK_SIGNING_POLICY.md`).
- **Fragile assumptions**: Requires matching permanent release signing certificate on both devices (debug-signed APKs will always be rejected by `ApkSignatureVerifier`).

---

## 2.5 Global Blue Verification Badges & Community Moderation

### User Perspective
Authorized admins (Tier-1 developer authority) can grant/revoke a **Blue Verification Badge** that propagates globally across multi-hop mesh relays and appears everywhere (DMs, Groups, Community, Profile, Call screen, Native Compose screens, Notifications), and can mute/unmute/restrict users in Community.

### Internal Step-by-Step Mechanics
- **Authority & Codecs (`CommunityModeration.kt`, `DevCosmeticsCodec.kt`, `DevBubbleColorCodec.kt`)**:
  - Plaintext secrets were removed from WebView JS; developer unlock is verified natively via SHA-256 in `KnitBridge.kt` (`devLocalPrefs`).
  - `AdminAuthorityPolicy` enforces fail-closed cryptographic authority (rejecting spoofed `FX:b=1` cosmetic tags from non-admin senders and clamping `issuedAt` timestamps against clock-skew attacks).
  - Supports Last-Write-Wins (LWW) anti-replay timestamps (`verifiedAt` / `revokedAt`, `mutedAt` / `unmutedAt`) persisted in `knit_community_moderation_v1`.
- **3-Layer Global Multi-Hop Gossip (`VerificationGossipCoordinator.kt`, `MeshService.kt`, `InboundPipeline.kt`)**:
  - Layer 1: In-band headers (`DevCosmeticsCodec` + moderation control frames) on DMs, Groups, and Community.
  - Layer 2: Proactive/reactive multi-hop gossip (`VerificationGossipCoordinator`) relaying verified/revoked states whenever neighbors connect or state changes — **automatically deferred while a voice call is active** (`callManager.state`).
  - Layer 3: Cross-surface rendering via `LocalDevBadges` (`KnitApp.kt` + `DevBadges.kt` + `PeerNameText.kt`), `CallActivity.kt`, `KnitBridge.kt`, `MessageNotifier.kt`, and `index.html`.
- **Moderation Enforcement**: Centralized in `CommunityModerationEngine.shouldBlockOutgoingCommunitySend()` (enforced in `MeshManager.sendChat()`, `NotificationActionReceiver` inline replies, `ShareTargetScreen`, and `MessageNotifier` hiding Reply actions and dropping muted senders).

### Dependencies & Known Fragile Assumptions
- **Depends on**: `MeshService` (`neighbors`, `callManager.state`), `InboundPipeline`, `KnitBridge`, `KnitApp` (`LocalDevBadges`), `SettingsSnapshot` (for backup).
- **Fragile assumptions**: Coexists with upstream's unrelated `PeerBadges` (supporter badge); `CommunityModeration.kt:903-904` checks both `knit_dev_local` and legacy `knit_dev_prefs_v1`.

---

## 2.6 Developer Console & Diagnostics

### User Perspective
Once unlocked via the native Developer Options gate in Settings, the developer accesses a tabbed **Developer Console** (`#devMenuModal` in `index.html`) to search users, grant/revoke verification badges, manage Community mutes/restrictions with confirmation prompts, and toggle developer bubble styles (`#devBubbleStyleBtn`, `#devColorSheet`). Separately, upstream provides `DiagnosticsScreen.kt`, `CrashLogScreen.kt`, `FieldLogScreen.kt`, `YourMeshScreen.kt`, `MeshHud.kt`, and `EventConsoleScreen.kt`.

### Internal Step-by-Step Mechanics
- **WebView Dev Console**: Backed by `KnitBridge.kt` methods gated on native `devLocalPrefs` (`grantVerificationBadge`, `revokeVerificationBadge`, `muteCommunityMember`, `unmuteCommunityMember`, etc.).
- **Upstream Diagnostics**: `FieldLog` ring-buffer + `CrashStore` (with `CrashRedactor` PII scrubbing and `ProcessExitReasons` Android 11+ exit-reason logs) displayed in native Compose screens.

---

## 2.7 Backup & Encrypted Restore

### User Perspective
Users can export an encrypted backup archive protected by a passphrase and restore it onto a fresh install (either from Onboarding or Settings), recovering messages, identity keys, contacts, blobs, DataStore settings, and custom Knit preferences.

### Internal Step-by-Step Mechanics (`data/backup/`, `ui/backup/`)
- `BackupWriter.kt` + `BackupArchive.kt` + `DatabaseExport.kt`: Exports SQLCipher DB, identity, blobs, and `SettingsSnapshot` (DataStore minus transient keys + JSON envelope `knit_custom_prefs_backup_v1` containing all 7 `CUSTOM_PREF_STORES`).
- `RestoreStager.kt` stages the decrypted archive, then launches `RestartActivity.kt` for a clean process restart.
- On next boot, `RestoreApplier.applyPending()` swaps in the restored DB, DataStore, and custom `SharedPreferences` before Koin/Room open.
- `backup_rules.xml` & `data_extraction_rules.xml` exclude unencrypted `sharedpref` from Android cloud Auto Backup / D2D transfers.

---

## 2.8 In-App Camera, Media Editor & View-Once

### User Perspective
Tapping the Camera tile in the `+` attachment sheet launches an in-app 4:3 CameraX viewfinder with tap-to-focus, hardware pinch/preset zoom (`1x`, `2x`, etc.), and flash. Captured photos flow into the multi-image Media Editor (up to 5 images) supporting text overlays, Apple Color Emoji stickers, and per-image **View-Once** toggles.

### Internal Step-by-Step Mechanics
- **Camera (`PhotoCaptureContent.kt`, `CameraZoomPolicy.kt`)**: Pure CameraX preview + capture; pins viewfinder to `LayoutDirection.Ltr` with `absoluteOffset` so RTL Arabic UI never mirrors tap-to-focus coordinates; keeps captured JPEG/MIME bytes strictly **in memory** (zero plaintext `cacheDir` writes); claims no microphone/AudioRecord or `DirectWifiLease`.
- **Media Editor (`index.html` + `KnitBridge.kt`)**: Uses staged memory tokens (`loadStagedImageForEditor`, `sendStagedAttachment`, `releaseStagedTokens`).
- **View-Once (`ViewOnceProtectionManager.kt`, `knit_view_once_consumed`)**: Applies `FLAG_SECURE` while viewing, tracks consumed IDs, and closes automatically on background/resume (unlike normal `#imageViewer`, which survives screen-off/on).

---

## 2.9 Voice Messages (Recording & Animated Waveform Player)

### User Perspective
Users can hold-to-record, drag-up-to-lock, or single-tap-to-lock voice notes, preview/cancel/send them, and play received voice messages with a real amplitude-driven animated waveform, draggable scrub thumb, and live `MM:SS` duration.

### Internal Step-by-Step Mechanics
- **Recording & Playback (`VoiceRecorder.kt`, `VoicePlayer.kt`, `VoiceNote.kt`, `MicGate.kt`)**: Native Kotlin records audio, computes real amplitude peaks (`VoiceAudio.decodePeaks`), and ingests via `AttachmentStore`. On the receiver side, `InboundPipeline.onObtained()` derives the identical `voiceDurationMs` and `voicePeaks` locally from decrypted bytes (not sent on the wire).
- **WebView Player (`index.html` + `KnitBridge.kt`)**: `UiMessage` exposes `voicePeaks` and `durationMs`; `index.html` renders sampled peaks, scrub bar, and calls `KnitBridge` play/pause/seek methods. Navigating away or starting a call cancels active recording cleanly.

---

## 2.10 Reactions, Gestures, Liquid Glass UI & Scroll Restoration

- **Reactions (`ReactionRepository.kt`, `ReactionDao.kt`, `KnitBridge.kt`, `index.html`)**: One active reaction per user per message; toggled atomically under a per-message mutex in `KnitBridge.toggleReaction()` and reconciled from Room. `index.html` patches reactions in-place (`updateMessageReactionsInDom`) with zero scroll jump and preserves other users' reactions when retracting your own.
- **Gestures (`index.html`)**: Interactive edge swipe-back (`initInteractiveSwipeBack`, LTR left-edge & RTL right-edge with velocity/distance commit or spring-back; sidebar stays mounted underneath `.chat`) and unified RTL/LTR swipe-to-reply.
- **Liquid Glass (`SettingsStore.liquidGlass`, `index.html`)**: Floating translucent composer over scrolling messages, isolated to active conversation (`deactivateLiquidGlassComposer` on close), synced live between native Settings and WebView Settings.
- **Scroll & Unread Restoration (`index.html`)**: Pure `resolveConversationScrollPlan()` distinguishes bottom append (`preserve_stay`), older-page prepend (`preserve_prepend`), and unread anchor jump, persisting scroll state across process death.

---

## 2.11 Settings, Zero-Flash Localization & Notifications

- **Localization (`AppLocaleManager.kt`, `KnitApplication.kt`, `CustomMessengerScreen.kt`, `index.html`, `res/values-*`)**: 8 full locales (`en`, `ar`, `de`, `es`, `fr`, `pt-rBR`, `uk`, `zh-rCN`). `KnitApplication` warms locale at boot; `CustomMessengerScreen` passes `?lang=<code >` into `index.html`; `preInitAppLanguage()` sets `lang` and `dir="rtl"/"ltr"` **before first paint** (zero flash).
- **Notifications (`MessageNotifier.kt`, `NotificationActionReceiver.kt`, `NotificationTextFormatter.kt`, `ConversationShortcuts.kt`)**: Strips `DevBubbleColorCodec` / `DevCosmeticsCodec` tags so previews show clean text; suppresses notifications for the currently visible conversation (`setVisibleConversation` + `lastClearedAt`); blocks inline replies when muted in Community; integrates Android Conversation Shortcuts and a WebView System Notifications Center bell modal.

---

## 2.12 Secondary / Upstream Subsystems (Present in Codebase)

- **On-Device Translation (`knit/translate/`, `ui/translate/`)**: Offline Slimt/Bergamot translation models — wired into upstream native `ChatScreen`, **not** surfaced in WebView `index.html`.
- **Link Previews (`knit/linkpreview/`)**: OpenGraph fetcher with `PublicAddressPolicy` SSRF protection.
- **Location Sharing (`knit/location/`)**: `geo:` URI formatting and GPS fix wrapper.
- **Supporter Badges (`knit/badge/`)**: Upstream donor/supporter badge system (`ic_badge_supporter`), separate from our admin Blue Verification Badge.
- **Wear OS Prototype (`knit/wearstatus/`, `mesh/bluetooth/wear/`, `mesh/wear/`)**: Disabled unless `BuildConfig.WEAR_STATUS` is enabled.
- **Demo Mode (`knit/demo/`)**: Seeded demo data gated by `BuildConfig.SEED_DEMO`.
