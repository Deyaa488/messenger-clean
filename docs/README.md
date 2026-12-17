# Knit Android — Full Reverse-Engineering Documentation

> **Status**: Documentation-only architectural reference (Phase 14).  
> **Repository**: `Deyaa488/messenger-clean` (`app.getknit.knit`)  
> **Branch**: `feature/v6-unreviewed-surface-remediation` (base commit `740ab8e`, `2.11.0-alpha.6` / `versionCode 21100006`, plus local Phase 12 & Phase 13 working-tree changes)  
> **Scale**: ~935 files across 38+ packages, ~216,000+ lines of Kotlin, 12,326 lines of hybrid WebView UI (`index.html`), 21 JVM unit test files, and 19 Node.js verification suites.

---

## Document Index

| File | Contents | Best Used When... |
|---|---|---|
| [`01_FILE_AND_MODULE_INVENTORY.md`](./01_FILE_AND_MODULE_INVENTORY.md) | Complete directory/package tree, file counts, line/size totals, layer type, responsibility, and provenance (`upstream`, `modified`, `new`) | Locating where a feature lives or checking whether a file came from upstream vs. our fork |
| [`02_FEATURE_DEEP_DIVE.md`](./02_FEATURE_DEEP_DIVE.md) | Step-by-step internal mechanics of every major & secondary feature in the app, exact classes/functions, interactions, and known edge cases | Understanding how a feature works end-to-end before modifying or debugging it |
| [`03_KNOWN_ISSUES_RISKS_BACKLOG.md`](./03_KNOWN_ISSUES_RISKS_BACKLOG.md) | Prioritized catalog (`High` / `Medium` / `Low`) of dead code, latent bugs, duplicated logic, naming collisions, upstream leftovers, and technical debt | Planning cleanup phases, audits, or avoiding known traps |
| [`04_CROSS_FEATURE_DEPENDENCY_MAP.md`](./04_CROSS_FEATURE_DEPENDENCY_MAP.md) | Exhaustive "If I change X, what else might break?" impact matrix covering radios, storage, bridge, UI, notifications, and lifecycle | Scoping blast radius before editing any subsystem |
| [`05_GLOSSARY.md`](./05_GLOSSARY.md) | Alphabetical A–Z reference of internal classes, codecs, protocols, acronyms, and custom Knit terms | Decoding unfamiliar class/protocol names in code or error logs |
| [`APK_SIGNING_POLICY.md`](./APK_SIGNING_POLICY.md) | Existing permanent APK release-signing policy, canonical SHA-256 fingerprint, and CI verification rules | Building, signing, or verifying update compatibility |

---

## Executive Architecture Summary

Knit is an **offline-first, decentralized mesh messenger** for Android that combines:

1. **Multi-Transport Mesh Engine (`app.getknit.knit.mesh`)**: Originated upstream. Routes end-to-end encrypted DMs and Groups, plaintext Community/Nearby broadcasts, and Internet-scoped Commons across **BLE GATT**, **Wi-Fi Aware (NAN)**, **LAN/mDNS & Direct UDP**, **Wi-Fi Direct / SoftAP**, **Meshtastic LoRa**, and optional **Internet Spool Relays** with store-and-forward custody (`ForwardRepository`).
2. **Hybrid UI Architecture (`ui/custom/` + `assets/web/index.html` + Native Compose)**:
   - **Primary Chat & Chat List**: Hosted inside a single cached Android `WebView` (`CustomMessengerScreen.kt` + `CustomWebViewCache`) running `app/src/main/assets/web/index.html` (12,326 lines), bridged to native Kotlin via `KnitBridge.kt` (65 `@JavascriptInterface` methods).
   - **Secondary Screens & System Flows**: Native Jetpack Compose screens inside `KnitApp.kt`'s `NavHost` (Onboarding, Settings, Profile, Profile Details, Group/Commons Details, Contacts, Add Contact, Search, Share Target, Backup/Restore, Relays, LoRa, Diagnostics, Blocked Users, Message Requests, CameraX Capture, and `CallActivity`).
   - **Important Fork Artifact**: The original upstream Compose `ChatScreen.kt` (6,604 lines) and `ChatListScreen.kt` (1,301 lines) still exist in the repository and compile, but are **no longer routed** from `KnitApp.kt`.
3. **Encrypted Local Persistence (`app.getknit.knit.data`)**: SQLCipher-encrypted Room database (`KnitDatabase`) keyed by Android Keystore, Jetpack DataStore (`SettingsStore`), encrypted binary blob storage (`BlobRepository` / `AttachmentStore`), plus 7 custom `SharedPreferences` stores (all included in encrypted backups via `SettingsSnapshot.CUSTOM_PREF_STORES`).
4. **Fork-Added Native Systems**:
   - **Native P2P App Update Distribution** (`knit/update/`): Offline APK discovery, chunked TCP transfer over LAN/Wi-Fi Direct, SHA-256 + v2/v3 APK signature pinning.
   - **Global Blue Verification Badges & Community Moderation** (`CommunityModeration.kt`, `VerificationGossipCoordinator.kt`, `DevCosmeticsCodec.kt`, `DevBadges.kt`): HMAC-SHA256 admin authority, multi-hop gossip, and live moderation enforcement.
   - **Offline SoftAP/LAN WebRTC Voice Calling** (`LanInterfaceDiscovery.kt`, `DirectNetworkDetector.kt`, `WebRtcCallMedia.kt`) alongside upstream walkie-talkie & WebRTC calls.
   - **In-App CameraX Capture with Hardware Zoom** (`PhotoCaptureContent.kt`, `CameraZoomPolicy.kt`), **Apple Color Emoji** bundled font, **Liquid Glass** floating composer, **Keyset-Cursor Pagination**, and **Zero-Flash Localization** (`AppLocaleManager.kt`).
