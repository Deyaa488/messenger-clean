package app.getknit.knit.ui.devconsole

import androidx.compose.runtime.Immutable
import app.getknit.knit.data.DevCosmetics

enum class DevConsoleTab {
    VERIFICATION,
    MODERATION,
    STUDIO,
}

@Immutable
data class DevConsoleUserRow(
    val nodeId: String,
    val name: String,
    val avatar: String? = null,
    val verified: Boolean = false,
    val isModerator: Boolean = false,
    val isSelf: Boolean = false,
    val online: Boolean = false,
)

@Immutable
data class DevConsoleMuteRow(
    val targetNodeId: String,
    val targetName: String,
    val durationHours: Int,
    val expiresAtMs: Long,
)

@Immutable
data class DevConsoleAuditRow(
    val ts: Long,
    val actorName: String,
    val action: String,
    val targetId: String,
    val targetName: String,
    val detail: String = "",
)

@Immutable
data class DevConsoleOption(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val swatchColors: List<Long> = emptyList(),
)

@Immutable
data class DevConsoleUiState(
    val isUnlocked: Boolean = false,
    val currentUserId: String = "",
    val currentUserName: String = "Wavon",
    val currentUserAvatar: String? = null,
    val users: List<DevConsoleUserRow> = emptyList(),
    val moderators: List<DevConsoleUserRow> = emptyList(),
    val activeMutes: List<DevConsoleMuteRow> = emptyList(),
    val auditLog: List<DevConsoleAuditRow> = emptyList(),
    val cosmetics: DevCosmetics = DevCosmetics(),
    val bubbleCmdEnabled: Boolean = false,
    val voReopenEnabled: Boolean = false,
    val voDownloadEnabled: Boolean = false,
    val ghostReadEnabled: Boolean = false,
    val meshEnabled: Boolean = true,
    val connectedPeerCount: Int = 0,
)

object DevConsoleCatalog {
    val primaryColorPresets: List<String> =
        listOf("#1D9BF0", "#6366F1", "#10B981", "#EC4899", "#F59E0B", "#06B6D4")

    val secondaryColorPresets: List<String> =
        listOf("#F59E0B", "#06B6D4", "#A855F7", "#F43F5E", "#10B981", "#1D9BF0")

    val frameOptions: List<DevConsoleOption> =
        listOf(
            DevConsoleOption("none", "بدون إطار", "No Frame"),
            DevConsoleOption("neon_blue", "نيون أزرق", "Neon Blue", listOf(0xFF00E5FF, 0xFF2563EB)),
            DevConsoleOption("royal_gold", "ذهبي ملكي", "Royal Gold", listOf(0xFFFDE047, 0xFFD97706)),
            DevConsoleOption("aurora", "شفق قطبي", "Aurora", listOf(0xFF34D399, 0xFF8B5CF6, 0xFFEC4899)),
            DevConsoleOption("crimson_pulse", "نبض قرمزي", "Crimson Pulse", listOf(0xFFF43F5E, 0xFFBE123C)),
            DevConsoleOption("cyber_rgb", "طيف RGB", "Cyber RGB", listOf(0xFFEF4444, 0xFF10B981, 0xFF3B82F6, 0xFFA855F7)),
            DevConsoleOption("emerald_ring", "زمردي متوهج", "Emerald Ring", listOf(0xFF6EE7B7, 0xFF059669)),
            DevConsoleOption("plasma_violet", "بلازما بنفسجية", "Plasma Violet", listOf(0xFFC084FC, 0xFF4F46E5)),
        )

    val profileFxOptions: List<DevConsoleOption> =
        listOf(
            DevConsoleOption("none", "بدون تأثير", "None"),
            DevConsoleOption("gold_burst", "انفجار ذهبي", "Gold Burst"),
            DevConsoleOption("aurora_wave", "موجة شفق قطبي", "Aurora Wave"),
            DevConsoleOption("star_orbit", "نجوم متلألئة", "Star Sparkle"),
            DevConsoleOption("neon_rings", "حلقات نيون", "Neon Rings"),
            DevConsoleOption("prism_shimmer", "وميض منشوري", "Prism Shimmer"),
        )

    val holdGradOptions: List<DevConsoleOption> =
        listOf(
            DevConsoleOption("gold_blue", "أزرق ← ذهبي", "Blue → Gold", listOf(0xFF1D9BF0, 0xFFF59E0B)),
            DevConsoleOption("aurora_mix", "شفق قطبي", "Aurora Mix", listOf(0xFF10B981, 0xFF8B5CF6, 0xFFEC4899)),
            DevConsoleOption("fire_sunset", "غروب ناري", "Fire Sunset", listOf(0xFFEA580C, 0xFFE11D48, 0xFFF59E0B)),
            DevConsoleOption("cyber_rgb", "طيف RGB", "Cyber RGB", listOf(0xFFEF4444, 0xFF10B981, 0xFF3B82F6, 0xFFA855F7)),
            DevConsoleOption("emerald_cyan", "زمردي ← سماوي", "Emerald → Cyan", listOf(0xFF059669, 0xFF0284C7)),
        )
}

object DevConsoleLogic {
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

    fun filterUsers(
        users: List<DevConsoleUserRow>,
        query: String,
    ): List<DevConsoleUserRow> {
        val q = query.trim().lowercase()
        val filtered =
            if (q.isEmpty()) {
                users
            } else {
                users.filter { u ->
                    u.name.lowercase().contains(q) || u.nodeId.lowercase().contains(q)
                }
            }
        return filtered.sortedWith(
            compareByDescending<DevConsoleUserRow> { it.verified }
                .thenByDescending { it.isSelf }
                .thenByDescending { it.online }
                .thenBy { it.name.lowercase() },
        )
    }

    fun countVerified(users: List<DevConsoleUserRow>): Int = users.count { it.verified }

    fun normalizeHexColor(
        raw: String,
        fallback: String,
    ): String {
        val trimmed = raw.trim().uppercase()
        return if (HEX_COLOR_REGEX.matches(trimmed)) trimmed else fallback
    }

    fun parseHexColorArgb(
        hex: String,
        fallbackArgb: Long = 0xFF1D9BF0L,
    ): Long {
        val normalized = normalizeHexColor(hex, "")
        if (normalized.isEmpty()) return fallbackArgb
        return runCatching {
            0xFF000000L or normalized.removePrefix("#").toLong(16)
        }.getOrDefault(fallbackArgb)
    }

    fun sanitizeProfileTitle(raw: String): String =
        raw.trim().take(28).ifEmpty { "Developer" }

    fun clampGlowSpeed(speed: Int): Int = speed.coerceIn(1, 3)

    fun formatRemainingMute(
        expiresAtMs: Long,
        nowMs: Long,
        isEnglish: Boolean,
    ): String {
        val remMs = (expiresAtMs - nowMs).coerceAtLeast(0L)
        val totalMinutes = ((remMs + 59_999L) / 60_000L).toInt()
        if (totalMinutes <= 0) return if (isEnglish) "Expired" else "منتهي"
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours >= 24 -> {
                val days = hours / 24
                val remHours = hours % 24
                if (isEnglish) {
                    if (remHours > 0) "${days}d ${remHours}h left" else "${days}d left"
                } else {
                    if (remHours > 0) "متبقي ${days}ي ${remHours}س" else "متبقي ${days} يوم"
                }
            }
            hours > 0 -> {
                if (isEnglish) {
                    if (mins > 0) "${hours}h ${mins}m left" else "${hours}h left"
                } else {
                    if (mins > 0) "متبقي ${hours}س ${mins}د" else "متبقي ${hours} ساعة"
                }
            }
            else -> if (isEnglish) "${mins}m left" else "متبقي ${mins} دقيقة"
        }
    }

    fun formatAuditAction(
        action: String,
        isEnglish: Boolean,
    ): String =
        when (action.uppercase()) {
            "VERIFY" -> if (isEnglish) "Verified" else "منح التوثيق"
            "UNVERIFY", "REVOKE_VERIFY" -> if (isEnglish) "Revoked Verify" else "إلغاء التوثيق"
            "PROMOTE" -> if (isEnglish) "Promoted Mod" else "ترقية مشرف"
            "DEMOTE" -> if (isEnglish) "Removed Mod" else "إزالة مشرف"
            "MUTE" -> if (isEnglish) "Muted" else "كتم عضو"
            "UNMUTE" -> if (isEnglish) "Unmuted" else "إلغاء الكتم"
            "PIN" -> if (isEnglish) "Pinned Msg" else "تثبيت رسالة"
            "UNPIN" -> if (isEnglish) "Unpinned Msg" else "إلغاء تثبيت"
            else -> action
        }

    fun shortNodeId(nodeId: String): String {
        val clean = nodeId.trim()
        return if (clean.length <= 14) clean else "${clean.take(6)}…${clean.takeLast(4)}"
    }
}
