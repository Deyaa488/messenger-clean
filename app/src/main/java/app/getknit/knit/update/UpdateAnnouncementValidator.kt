package app.getknit.knit.update

import kotlinx.serialization.Serializable

/**
 * Authenticity verifier hook for peer-relayed [UpdateAnnouncement] messages.
 *
 * Implementations verify the cryptographic signature over [UpdateAnnouncement.canonicalSigningPayload]
 * against a pinned release-announcement public key identified by [UpdateAnnouncement.keyId].
 */
fun interface UpdateSignatureVerifier {
    fun verify(announcement: UpdateAnnouncement): Boolean
}

/**
 * Default fail-closed verifier used until a release announcement signing public key is explicitly
 * configured. Rejects all unauthenticated or forged peer announcements safely.
 */
object FailClosedUpdateSignatureVerifier : UpdateSignatureVerifier {
    override fun verify(announcement: UpdateAnnouncement): Boolean = false
}

enum class UpdateRejectionReason {
    MALFORMED,
    UNAUTHENTICATED,
    EXPIRED,
    NOT_NEWER,
    INCOMPATIBLE,
    DUPLICATE,
    RATE_LIMITED,
}

sealed class UpdateValidationResult {
    data class Accepted(
        val announcement: UpdateAnnouncement,
        val notification: SystemNotificationPayload,
    ) : UpdateValidationResult()

    data class Rejected(
        val reason: UpdateRejectionReason,
    ) : UpdateValidationResult()
}

/**
 * Compact localized payload emitted into the System Notifications Center when an update
 * announcement passes all authenticity, freshness, compatibility, deduplication, and rate-limit
 * checks.
 */
@Serializable
data class SystemNotificationPayload(
    val id: String,
    val dedupKey: String,
    val category: String,
    val titleAr: String,
    val titleEn: String,
    val bodyAr: String,
    val bodyEn: String,
    val timestampMs: Long,
    val persistent: Boolean = false,
    val dismissible: Boolean = true,
)

/**
 * Stateful, thread-safe validator and rate-limiter for peer-to-peer update announcements received
 * over nearby/Bluetooth transport.
 *
 * Guarantees:
 * 1. Authenticity check via [signatureVerifier] (fail-closed by default).
 * 2. Strict version comparison (only announcements strictly newer than [currentVersionCode]).
 * 3. Expiration enforcement ([nowMs] >= [UpdateAnnouncement.expiresAtMs] is rejected).
 * 4. Compatibility guard ([currentVersionCode] < [UpdateAnnouncement.minSupportedVersionCode] is rejected).
 * 5. Duplicate suppression by announcementId and versionCode.
 * 6. Per-peer sliding-window rate limiting to prevent Bluetooth broadcast spam.
 * 7. Zero APK transfer, zero download, zero auto-install.
 */
class UpdateAnnouncementValidator(
    private val currentVersionCode: Int,
    private val signatureVerifier: UpdateSignatureVerifier = FailClosedUpdateSignatureVerifier,
    private val maxPerPeerPerWindow: Int = 3,
    private val rateWindowMs: Long = 10 * 60 * 1000L,
    private val maxTrackedSeen: Int = 128,
) {
    private val lock = Any()
    private val seenAnnouncementIds = LinkedHashSet<String>()
    private val seenVersionCodes = LinkedHashSet<Int>()
    private val peerTimestamps = HashMap<String, ArrayDeque<Long>>()

    fun validate(
        announcement: UpdateAnnouncement,
        peerNodeId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): UpdateValidationResult {
        if (announcement.announcementId.isBlank() ||
            announcement.versionName.isBlank() ||
            announcement.versionCode <= 0 ||
            announcement.expiresAtMs <= announcement.publishedAtMs ||
            (announcement.titleEn.isBlank() && announcement.titleAr.isBlank())
        ) {
            return UpdateValidationResult.Rejected(UpdateRejectionReason.MALFORMED)
        }

        val normalizedPeer = peerNodeId.ifBlank { announcement.senderNodeId }.ifBlank { "unknown" }

        synchronized(lock) {
            // 1. Per-peer rate limit before doing heavier verification work
            val history = peerTimestamps.getOrPut(normalizedPeer) { ArrayDeque() }
            val cutoff = nowMs - rateWindowMs
            while (history.isNotEmpty() && history.first() < cutoff) {
                history.removeFirst()
            }
            if (history.size >= maxPerPeerPerWindow) {
                return UpdateValidationResult.Rejected(UpdateRejectionReason.RATE_LIMITED)
            }
            history.addLast(nowMs)

            // 2. Expiration check
            if (nowMs >= announcement.expiresAtMs) {
                return UpdateValidationResult.Rejected(UpdateRejectionReason.EXPIRED)
            }

            // 3. Version comparison & compatibility check
            if (announcement.versionCode <= currentVersionCode) {
                return UpdateValidationResult.Rejected(UpdateRejectionReason.NOT_NEWER)
            }
            if (currentVersionCode < announcement.minSupportedVersionCode) {
                return UpdateValidationResult.Rejected(UpdateRejectionReason.INCOMPATIBLE)
            }

            // 4. Duplicate suppression
            if (announcement.announcementId in seenAnnouncementIds || announcement.versionCode in seenVersionCodes) {
                return UpdateValidationResult.Rejected(UpdateRejectionReason.DUPLICATE)
            }

            // 5. Cryptographic authenticity verification (fail-closed by default)
            if (announcement.signatureHex.isBlank() || !signatureVerifier.verify(announcement)) {
                return UpdateValidationResult.Rejected(UpdateRejectionReason.UNAUTHENTICATED)
            }

            // Record accepted announcement for deduplication
            seenAnnouncementIds.add(announcement.announcementId)
            seenVersionCodes.add(announcement.versionCode)
            while (seenAnnouncementIds.size > maxTrackedSeen) {
                val oldest = seenAnnouncementIds.firstOrNull() ?: break
                seenAnnouncementIds.remove(oldest)
            }
            while (seenVersionCodes.size > maxTrackedSeen) {
                val oldest = seenVersionCodes.firstOrNull() ?: break
                seenVersionCodes.remove(oldest)
            }

            val notification =
                SystemNotificationPayload(
                    id = "update_${announcement.versionCode}_${announcement.announcementId}",
                    dedupKey = "update_v_${announcement.versionCode}",
                    category = "update",
                    titleAr = announcement.titleAr.ifBlank { "تحديث جديد متاح (${announcement.versionName})" },
                    titleEn = announcement.titleEn.ifBlank { "New update available (${announcement.versionName})" },
                    bodyAr =
                        announcement.summaryAr.ifBlank {
                            "يتوفر إصدار أحدث (${announcement.versionName}) عبر إعلان تحديث موثّق."
                        },
                    bodyEn =
                        announcement.summaryEn.ifBlank {
                            "Version ${announcement.versionName} is available via verified update announcement."
                        },
                    timestampMs = nowMs,
                    persistent = false,
                    dismissible = true,
                )
            return UpdateValidationResult.Accepted(announcement, notification)
        }
    }
}
