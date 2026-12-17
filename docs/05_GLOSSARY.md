# Section 5 — Glossary of Internal Terms, Classes & Protocols

Alphabetical reference of internal Knit class names, protocol terms, acronyms, and fork-specific concepts.

---

### A
- **`AdminAuthorityPolicy`** (`data/CommunityModeration.kt`): Fail-closed cryptographic verification gate ensuring only Tier-1 authorized developer/admin identities can grant/revoke Blue Verification Badges or issue Community moderation commands; rejects spoofed cosmetic tags and clamps out-of-range `issuedAt` timestamps.
- **`AndroidDirectWifi`** (`transfer/AndroidDirectWifi.kt`): Native Android `WifiP2pManager` / local-only hotspot controller used to establish high-bandwidth offline peer-to-peer Wi-Fi links.
- **`ApkMerger`** (`ui/invite/ApkMerger.kt`): Utility used by `ShareApk` to package/export the installed APK (handling split APKs where applicable) for Android's Share Sheet.
- **`ApkSignatureVerifier`** (`update/ApkSignatureVerifier.kt`): Fail-closed native verifier for P2P updates checking full-file SHA-256, `applicationId`, higher `versionCode`, and APK Signature Scheme v2+ certificate fingerprint match against Knit's permanent release key.
- **`AppLocaleManager`** (`ui/theme/AppLocaleManager.kt`): Persists and applies the user's chosen app language (`knit_app_locale`) before first paint across both native Compose and WebView (`?lang=`).

### B
- **`BlobExchange`** (`mesh/BlobExchange.kt`): Multi-hop binary attachment transfer engine that fetches encrypted attachment blobs by their ciphertext SHA-256 hash across mesh transports.
- **`BlobRepository`** (`data/BlobRepository.kt`): Local encrypted binary storage for photos, videos, files, and voice notes, indexed by content hash.

### C
- **`CameraZoomPolicy`** (`ui/camera/CameraZoomPolicy.kt`): Pure zoom calculation and clamping logic for CameraX pinch-to-zoom, zoom presets (`1x`, `2x`, etc.), and lens-switch reset.
- **`CodedPhyPolicy`** (`mesh/bluetooth/CodedPhyPolicy.kt`): BLE 5.0 LE Coded PHY policy used to extend Bluetooth discovery/transfer range on supported chipsets.
- **`Commons` / `FrameType.COMMONS`** (`data/commons/`, `MeshManager.sendCommons`): Internet-plane scoped group rooms identified by a shared secret (`ScopeCrypto.commonsScopeId`), synced over Internet Spool Relays (`DeliveryPlane.Internet`) — distinct from local mesh `Nearby`/`Community`.
- **`CommunityModerationEngine`** (`data/CommunityModeration.kt`): Fork-added singleton managing Tier-1 admin-signed Community mutes, unmutes, and Blue Verification Badges with Last-Write-Wins (LWW) anti-replay and live `stateFlow` emissions.
- **`CompositeMeshTransport`** (`mesh/CompositeMeshTransport.kt`): Multiplexer that unifies BLE, Wi-Fi Aware, Direct UDP/LAN, LoRa, and Spool transports behind a single transport interface for `MeshManager`.
- **`CustodyStore` / `ForwardStore` / `ForwardRepository`** (`data/forward/ForwardRepository.kt`): Store-and-forward database holding encrypted mesh frames on behalf of offline peers until a carrier comes into range of the recipient or another relay hop.
- **`CustomWebViewCache` / `RetainedWebSession`** (`ui/custom/CustomMessengerScreen.kt`): Activity-scoped cache holding the single `WebView` + `KnitBridge` instance so returning from native Compose screens back to `Routes.CHAT_LIST` is instantaneous without reloading `index.html`.

### D
- **`DeleteForEveryoneCodec`** (`data/DeleteForEveryoneCodec.kt`): Wire codec and local tombstone store (`knit_deleted_for_everyone_v1`) for synchronized message deletion across peers.
- **`DevBubbleColorCodec`** (`data/DevBubbleColorCodec.kt`): Encodes/strips optional admin-only custom chat bubble color tags so raw formatting markers never leak into notifications or search snippets.
- **`DevCosmeticsCodec`** (`data/DevCosmeticsCodec.kt`): Wire header codec (`FX:...`) carrying verified developer/cosmetic metadata across DMs, Groups, and Community messages, validated fail-closed via `AdminAuthorityPolicy`.
- **`DirectNetworkDetector`** (`ui/call/DirectNetworkDetector.kt`): Monitors local Wi-Fi/SoftAP/hotspot network handles (`UNBOUND_HANDLE = 0L` when unbound) to trigger offline WebRTC ICE refreshes during calls.
- **`DirectWifiLease`** (`transfer/DirectWifiLease.kt`): Priority arbiter for the device's single Wi-Fi Direct / SoftAP radio with strict precedence: `CALL` > `TRANSFER` > `UPDATE`.

### E
- **`effectiveTs`** (`MessageDao.kt`, `KnitBridge.kt`, `index.html`): Authoritative message ordering timestamp defined as `COALESCE(NULLIF(arrivedAt, 0), sentAt)` — protects chronological conversation order and keyset-cursor pagination against peers with skewed device clocks.

### F
- **`FieldLog` / `FieldEvent`** (`fieldlog/`): Structured, redacted diagnostic ring-buffer recording mesh, transport, and lifecycle events for `FieldLogScreen` and export.
- **`FramedLink` / `FastFrameCodec`** (`mesh/link/`): Binary framing and backpressure window layer used over byte-stream transports (BLE GATT, Wi-Fi Aware NDP, TCP).

### G
- **`GroupRatchetEngine`** (`mesh/crypto/ratchet/GroupRatchetEngine.kt`): Cryptographic ratchet managing group message encryption keys across group members.

### I
- **`InboundPipeline`** (`mesh/InboundPipeline.kt`): Central inbound processor that validates signatures, decrypts DM/Group frames, parses Community/Commons frames, enforces moderation/blocks, writes to Room, triggers blob fetches, and posts notifications.
- **`InlineAcks`** (`MeshManager.kt`, ADR 054): Optimization that piggybacks pending DM delivery receipts inside outgoing v2/v3 DM ratchet envelopes to avoid separate airtime-heavy receipt frames (especially on LoRa).

### K
- **`Keyset-Cursor Pagination`** (`MessageDao.kt`, `MessageRepository.kt`, `KnitBridge.kt`, `index.html`): Deterministic pagination using `(effectiveTs, id)` cursors instead of `OFFSET`, ensuring older messages never vanish or duplicate when new live messages arrive.
- **`KnitBridge`** (`ui/custom/KnitBridge.kt`): The 65-method `@JavascriptInterface` bridge connecting `index.html` (WebView) to native Kotlin repositories, `MeshController`, `CallManager`, `VoiceRecorder`, `P2pUpdateEngine`, and `CommunityModerationEngine`.
- **`Koin`** (`di/`): Lightweight Kotlin dependency-injection framework wiring Knit's singletons, repositories, mesh transports, and Compose ViewModels.

### L
- **`LanInterfaceDiscovery`** (`ui/call/LanInterfaceDiscovery.kt`): Filters local Android network interfaces to isolate valid RFC1918 LAN/SoftAP/hotspot IPv4 addresses for offline WebRTC calls (excluding VPN, cellular, loopback, link-local, and public IPs).
- **`Liquid Glass`** (`SettingsStore.liquidGlass`, `index.html`): Optional translucent floating composer UI style where chat messages scroll behind the composer bar.
- **`LocalDevBadges` vs. `LocalPeerBadges`** (`ui/KnitApp.kt`, `ui/components/DevBadges.kt`, `badge/PeerBadges.kt`): Two distinct Compose `CompositionLocal` sets — `LocalDevBadges` holds admin-verified Blue Verification Badges; `LocalPeerBadges` holds upstream donor/supporter badges.

### M
- **`MeshRouter`** (`mesh/MeshRouter.kt`): Decides which transports and peers receive originated or relayed frames, enforcing TTL/deduplication and custody rules.
- **`MeshService`** (`mesh/MeshService.kt`): Always-on foreground service (`connectedDevice` / `location` on API 29–32, `stopWithTask="false"`) hosting the mesh engine, heartbeat alarms, P2P update engine, and verification gossip.
- **`MoonshineSpeech`** (`ui/call/stt/MoonshineSpeech.kt`): Upstream on-device speech-to-text engine used for walkie-talkie transcripts and live call captions.

### N
- **`NAN` (Neighbor Awareness Networking / Wi-Fi Aware)** (`mesh/wifiaware/WifiAwareTransport.kt`): Infrastructure-less Wi-Fi peer discovery and high-speed data path protocol.
- **`Nearby` (`Conversations.NEARBY`)**: Internal conversation ID for the open local mesh broadcast room, labeled **"Community"** in the user interface.

### O
- **`OrphanAclPolicy`** (`mesh/bluetooth/OrphanAclPolicy.kt`): Handles stale/orphaned Android BLE ACL connections that linger at the OS Bluetooth stack level after a peer disconnects unexpectedly.

### P
- **`P2pUpdateEngine`** (`update/P2pUpdateEngine.kt`): Native Kotlin orchestrator for offline peer-to-peer APK update discovery, 256 KiB resumable chunked TCP transfers, cryptographic verification, and install prompts.
- **`pendingKey`** (`MessageEntity.pendingKey`, `MeshManager.kt`): Flag set on an outgoing DM when the recipient's encryption key is not yet known; `InboundPipeline.handleProfile()` automatically seals and transmits it once the peer's profile arrives.
- **`PresenceKey`** (`mesh/crypto/PresenceKeyPolicy.kt`, `data/presencekey/`): Rotating cryptographic key advertised to nearby peers for privacy-preserving discovery without leaking static identity metadata.

### R
- **`RatchetEngine` / `RatchetSessions`** (`mesh/crypto/ratchet/`): Signal-style Double Ratchet implementation providing forward secrecy and post-compromise security for 1-on-1 DMs.
- **`RelayEnvelope`** (`mesh/protocol/Wire.kt`): Top-level signed wire packet carrying `FrameType`, `id`, `senderId`, `sentAt`, and CBOR-encoded payload across mesh transports.

### S
- **`ScopeSync` / `Spool` / `SpoolPow`** (`mesh/spool/`, `mesh/crypto/scope/`): Optional Internet relay subsystem (`ScopeSync.kt`) syncing encrypted frames through blind-ticketed HTTP/WebSocket spool servers with proof-of-work (`SpoolPow`) spam resistance.
- **`SettingsSnapshot`** (`data/backup/SettingsSnapshot.kt`): Backup serializer that strips transient keys from DataStore and bundles all 7 allowlisted `CUSTOM_PREF_STORES` (`SharedPreferences`) into `knit_custom_prefs_backup_v1`.
- **`SignOut`** (`ui/signout/SignOut.kt`): Calls `ActivityManager.clearApplicationUserData()` to completely wipe local keys, messages, and runtime permissions for a fresh-account reset.
- **`StorageGate`** (`StorageGate.kt`): Startup composable in `MainActivity` that verifies Android Keystore and SQLCipher DB accessibility before mounting `KnitApp`.

### T
- **`TaskRemovalPolicy`** (`mesh/MeshService.kt`): Pure policy governing `MeshService.onTaskRemoved()` and `onDestroy()`, arming and preserving a one-shot revive alarm across OEM Recents-swipe kills **only** when the user explicitly granted Android's battery-optimization exemption and did not tap `ACTION_STOP`.
- **`TicketRefresher`** (`mesh/spool/TicketRefresher.kt`): Manages blind-signed upload tickets for Internet Spool Relays so relays can rate-limit without tracking user identity.

### V
- **`VerificationGossipCoordinator`** (`data/VerificationGossipCoordinator.kt`): Multi-hop mesh gossip engine propagating Blue Verification Badge grants/revocations to indirect peers across intermediate nodes while deferring broadcasts during active voice calls.
- **`ViewOnceProtectionManager`** (`data/ViewOnceProtectionManager.kt`): Manages `FLAG_SECURE` screenshot protection and one-time consumption tracking for View-Once media.

### W
- **`Walkie` / `WalkieTalk`** (`call/Walkie.kt`, `ui/call/WalkieTalk.kt`): Push-to-talk half-duplex voice fallback when full-duplex WebRTC audio cannot be established over constrained mesh links.
- **`XEdDSA`** (`mesh/crypto/XeddsaVerify.kt`): Signature scheme allowing Ed25519/Curve25519 keys to be used for both key agreement and digital signatures.
