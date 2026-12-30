package app.getknit.knit.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * Pure data models, wire envelopes, and strict bounds validation for native Peer-to-Peer App Update
 * Distribution. No Android framework dependencies so all logic is JVM unit-testable.
 */
object P2pUpdateConstants {
    /** 256 KiB fixed chunk size — matches TransferStream.CHUNK_BYTES (~206 chunks for a ~51 MB APK). */
    const val DEFAULT_CHUNK_SIZE = 256 * 1024
    const val MIN_CHUNK_SIZE = 16 * 1024
    const val MAX_CHUNK_SIZE = 1024 * 1024

    /** Upper bound for an APK transfer (512 MiB) to prevent memory/disk exhaustion from forged manifests. */
    const val MAX_APK_SIZE_BYTES = 512L * 1024L * 1024L

    /** Maximum chunks allowed in a single manifest (512 MiB / 16 KiB = 32768). */
    const val MAX_CHUNK_COUNT = 32_768

    /** Maximum raw bytes allowed in a single Mesh/Bluetooth fallback chunk segment (16 KiB raw ≈ 21.8 KiB Base64). */
    const val MESH_FALLBACK_SEGMENT_BYTES = 16 * 1024

    /**
     * Permanent Knit release signing certificate SHA-256 fingerprint (canonical uppercase hex, no colons).
     * Matches: 30:F9:DC:56:36:99:D7:D3:3C:BD:E7:38:DB:1C:72:4A:46:1E:74:F9:F8:B5:8B:4E:F8:CB:22:BD:AB:42:BC:D7
     */
    const val PERMANENT_RELEASE_CERT_SHA256 =
        "30F9DC563699D7D33CBDE738DB1C724A461E74F9F8B58B4EF8CB22BDAB42BCD7"

    /** Expected Android applicationId for Knit. */
    const val EXPECTED_PACKAGE_NAME = "app.getknit.knit"

    private val HEX_64 = Regex("^[0-9a-fA-F]{64}$")

    fun isValidSha256Hex(value: String): Boolean = HEX_64.matches(value)

    fun normalizeHex(value: String): String = value.replace(":", "").trim().lowercase()

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val out = StringBuilder(digest.size * 2)
        for (b in digest) {
            out.append(String.format("%02x", b.toInt() and 0xFF))
        }
        return out.toString()
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = normalizeHex(hex)
        require(clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun bytesToHex(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) out.append(String.format("%02x", b.toInt() and 0xFF))
        return out.toString()
    }
}

@Serializable
enum class P2pUpdateTransportKind {
    NONE,
    SOFTAP_LAN,
    WIFI_DIRECT,
    MESH_BLUETOOTH,
}

@Serializable
enum class P2pUpdatePhase {
    IDLE,
    DISCOVERED,
    DOWNLOADING,
    PAUSED_AUTO_OFF,
    WAITING_FOR_PEER,
    VERIFYING,
    READY_TO_INSTALL,
    FAILED,
}

/**
 * Authoritative UI and engine state projected via a single StateFlow<P2pUpdateState>.
 */
@Serializable
data class P2pUpdateState(
    val phase: P2pUpdatePhase = P2pUpdatePhase.IDLE,
    val targetVersionCode: Long = 0L,
    val targetVersionName: String = "",
    val apkSha256: String = "",
    val verifiedChunks: Int = 0,
    val totalChunks: Int = 0,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val progressPercent: Int = 0,
    val activeTransport: P2pUpdateTransportKind = P2pUpdateTransportKind.NONE,
    val sourcePeerCount: Int = 0,
    val stagedApkPath: String? = null,
    val errorCode: String? = null,
)

/**
 * Content-addressed manifest for a chunked APK update.
 */
@Serializable
data class P2pUpdateManifest(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val apkSize: Long,
    val chunkSize: Int,
    val chunkCount: Int,
    val apkSha256: String,
    val chunkHashes: List<String>,
    val manifestSha256: String = "",
    val signatureSchemePolicy: String = "v2+",
) {
    /** Canonical SHA-256 over all immutable manifest fields so any alteration changes the identity. */
    fun computeCanonicalHash(): String {
        val canonical =
            buildString {
                append(packageName.trim()).append('|')
                append(versionCode).append('|')
                append(versionName.trim()).append('|')
                append(apkSize).append('|')
                append(chunkSize).append('|')
                append(chunkCount).append('|')
                append(P2pUpdateConstants.normalizeHex(apkSha256)).append('|')
                append(signatureSchemePolicy.trim()).append('|')
                for (h in chunkHashes) {
                    append(P2pUpdateConstants.normalizeHex(h)).append(',')
                }
            }
        return P2pUpdateConstants.sha256Hex(canonical.toByteArray(Charsets.UTF_8))
    }

    /** Returns a copy with [manifestSha256] populated and hashes normalized to lowercase hex. */
    fun withCanonicalHash(): P2pUpdateManifest {
        val normalized =
            copy(
                apkSha256 = P2pUpdateConstants.normalizeHex(apkSha256),
                chunkHashes = chunkHashes.map { P2pUpdateConstants.normalizeHex(it) },
            )
        return normalized.copy(manifestSha256 = normalized.computeCanonicalHash())
    }

    /** Exact expected byte length for chunk [index], or -1 if [index] is out of bounds. */
    fun expectedChunkLength(index: Int): Int {
        if (index < 0 || index >= chunkCount || chunkSize <= 0 || apkSize <= 0L) return -1
        val offset = index.toLong() * chunkSize.toLong()
        if (offset >= apkSize) return -1
        val remaining = apkSize - offset
        return minOf(chunkSize.toLong(), remaining).toInt()
    }

    /**
     * Validates all bounds, integer arithmetic, hashes, and canonical manifest identity.
     * Returns null when valid, or a sanitized rejection reason string when invalid.
     */
    fun validate(expectedPackageName: String = P2pUpdateConstants.EXPECTED_PACKAGE_NAME): String? {
        if (packageName != expectedPackageName) return "package_mismatch"
        if (versionCode <= 0L) return "invalid_version_code"
        if (versionName.isBlank() || versionName.length > 64) return "invalid_version_name"
        if (apkSize <= 0L || apkSize > P2pUpdateConstants.MAX_APK_SIZE_BYTES) return "invalid_apk_size"
        if (chunkSize < P2pUpdateConstants.MIN_CHUNK_SIZE || chunkSize > P2pUpdateConstants.MAX_CHUNK_SIZE) {
            return "invalid_chunk_size"
        }
        val expectedCountLong = (apkSize + chunkSize.toLong() - 1L) / chunkSize.toLong()
        if (expectedCountLong <= 0L || expectedCountLong > P2pUpdateConstants.MAX_CHUNK_COUNT) {
            return "invalid_chunk_count"
        }
        if (chunkCount.toLong() != expectedCountLong) return "chunk_count_mismatch"
        if (chunkHashes.size != chunkCount) return "chunk_hash_list_mismatch"
        if (!P2pUpdateConstants.isValidSha256Hex(apkSha256)) return "invalid_apk_sha256"
        for (h in chunkHashes) {
            if (!P2pUpdateConstants.isValidSha256Hex(h)) return "invalid_chunk_sha256"
        }
        val expectedManifestHash = computeCanonicalHash()
        if (manifestSha256.isBlank() ||
            !P2pUpdateConstants.normalizeHex(manifestSha256).equals(expectedManifestHash, ignoreCase = true)
        ) {
            return "manifest_hash_mismatch"
        }
        return null
    }
}

/**
 * Lightweight version-discovery handshake (~250 bytes) exchanged over authenticated Mesh sessions
 * BEFORE any manifest or APK chunk bytes are transferred.
 */
@Serializable
data class P2pUpdateHello(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val apkSha256: String,
    val apkSize: Long,
    val chunkSize: Int,
    val chunkCount: Int,
    val manifestSha256: String,
    val sourceEligible: Boolean = true,
    val lanEndpoints: List<String> = emptyList(),
    val canHostWifiDirect: Boolean = false,
    val nonceHex: String = "",
) {
    fun isStructurallyValid(expectedPackageName: String = P2pUpdateConstants.EXPECTED_PACKAGE_NAME): Boolean {
        if (packageName != expectedPackageName) return false
        if (versionCode <= 0L || versionName.isBlank() || versionName.length > 64) return false
        if (!sourceEligible) return false
        if (apkSize <= 0L || apkSize > P2pUpdateConstants.MAX_APK_SIZE_BYTES) return false
        if (chunkSize < P2pUpdateConstants.MIN_CHUNK_SIZE || chunkSize > P2pUpdateConstants.MAX_CHUNK_SIZE) return false
        val expectedCount = (apkSize + chunkSize.toLong() - 1L) / chunkSize.toLong()
        if (chunkCount <= 0 || chunkCount.toLong() != expectedCount || chunkCount > P2pUpdateConstants.MAX_CHUNK_COUNT) {
            return false
        }
        if (!P2pUpdateConstants.isValidSha256Hex(apkSha256)) return false
        if (!P2pUpdateConstants.isValidSha256Hex(manifestSha256)) return false
        return true
    }
}

/**
 * Wire envelope carried inside authenticated `MessageContent.CTL_P2P_UPDATE` control frames.
 */
@Serializable
data class P2pUpdateWireMessage(
    val type: String,
    val hello: P2pUpdateHello? = null,
    val apkSha256: String? = null,
    val manifest: P2pUpdateManifest? = null,
    val sessionId: String? = null,
    val transport: P2pUpdateTransportKind? = null,
    val sessionKeyHex: String? = null,
    val lanEndpoints: List<String> = emptyList(),
    val tcpPort: Int = 0,
    val wifiDirectSsid: String? = null,
    val wifiDirectPassphrase: String? = null,
    val chunkIndices: List<Int> = emptyList(),
    val chunkIndex: Int = -1,
    val segmentIndex: Int = 0,
    val segmentCount: Int = 0,
    val dataBase64: String? = null,
    val error: String? = null,
) {
    companion object {
        const val TYPE_HELLO = "hello"
        const val TYPE_MANIFEST_REQ = "manifest_req"
        const val TYPE_MANIFEST_RESP = "manifest_resp"
        const val TYPE_SESSION_REQ = "session_req"
        const val TYPE_SESSION_RESP = "session_resp"
        const val TYPE_CHUNK_REQ = "chunk_req"
        const val TYPE_CHUNK_SEG = "chunk_seg"
        const val TYPE_ERROR = "error"

        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = false
            }

        fun encode(msg: P2pUpdateWireMessage): String = json.encodeToString(msg)

        fun decode(raw: String): P2pUpdateWireMessage? =
            runCatching { json.decodeFromString<P2pUpdateWireMessage>(raw) }.getOrNull()
    }
}

/** Result of exact on-disk chunk verification and reconciliation. */
data class ReconciliationResult(
    val verifiedIndices: Set<Int>,
    val missingIndices: List<Int>,
    val corruptedIndices: List<Int>,
    val verifiedBytes: Long,
) {
    fun isComplete(totalChunks: Int): Boolean =
        totalChunks > 0 && verifiedIndices.size == totalChunks && missingIndices.isEmpty()
}

/** Persisted per-update metadata (notification dedup & source tracking). */
@Serializable
data class P2pUpdateMeta(
    val discoveryNotified: Boolean = false,
    val readyNotified: Boolean = false,
    val lastUpdatedMs: Long = 0L,
    val stagedApkPath: String? = null,
)

/** Seam for sending authenticated point-to-point `CTL_P2P_UPDATE` signals over the existing Mesh. */
fun interface P2pUpdateSignals {
    suspend fun sendP2pUpdateSignal(
        peerId: String,
        payloadJson: String,
    ): Boolean
}
