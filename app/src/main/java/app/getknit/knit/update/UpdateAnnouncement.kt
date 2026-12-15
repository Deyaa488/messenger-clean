package app.getknit.knit.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Foundation data model and wire codec for future peer-to-peer Bluetooth/nearby update
 * announcements.
 *
 * Scope boundary: this module ONLY carries signed/authenticated release announcements so nearby
 * peers can notify users that a newer version exists. It NEVER transfers APK binaries, performs
 * automatic downloads, or triggers automatic installation.
 */
@Serializable
data class UpdateAnnouncement(
    val announcementId: String,
    val versionName: String,
    val versionCode: Int,
    val minSupportedVersionCode: Int = 1,
    val publishedAtMs: Long,
    val expiresAtMs: Long,
    val titleAr: String,
    val titleEn: String,
    val summaryAr: String,
    val summaryEn: String,
    val releaseChannel: String = "stable",
    val senderNodeId: String = "",
    val keyId: String = "",
    val signatureHex: String = "",
) {
    /** Canonical payload string signed by the release announcement authority key. */
    fun canonicalSigningPayload(): String =
        listOf(
            announcementId.trim(),
            versionName.trim(),
            versionCode.toString(),
            minSupportedVersionCode.toString(),
            publishedAtMs.toString(),
            expiresAtMs.toString(),
            releaseChannel.trim(),
            titleEn.trim(),
            summaryEn.trim(),
            titleAr.trim(),
            summaryAr.trim(),
        ).joinToString("|")
}

object UpdateAnnouncementCodec {
    private const val PREFIX = "\u2063UPD:"
    private const val SUFFIX = "\u2063"
    private const val MAX_WIRE_LENGTH = 2048

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }

    fun isUpdateControl(raw: String): Boolean {
        val t = raw.trim()
        return t.startsWith(PREFIX) && t.endsWith(SUFFIX) && t.length <= MAX_WIRE_LENGTH
    }

    fun encode(announcement: UpdateAnnouncement): String =
        "$PREFIX${json.encodeToString(announcement)}$SUFFIX"

    fun decode(raw: String): UpdateAnnouncement? {
        val t = raw.trim()
        if (!isUpdateControl(t)) return null
        val payload = t.removePrefix(PREFIX).removeSuffix(SUFFIX)
        if (payload.isBlank()) return null
        return runCatching { json.decodeFromString<UpdateAnnouncement>(payload) }.getOrNull()
    }
}
