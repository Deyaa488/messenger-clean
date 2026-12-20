package app.getknit.knit.ui.devconsole

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.data.DevCosmetics
import app.getknit.knit.ui.home.HomePalette
import app.getknit.knit.ui.home.UserVerifiedBadgeIcon
import app.getknit.knit.ui.home.rememberHomePalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DevConsoleScreen(
    state: DevConsoleUiState,
    isDark: Boolean,
    isAmoled: Boolean,
    isLiquidGlass: Boolean,
    isEnglish: Boolean,
    onBack: () -> Unit,
    onToggleVerified: (nodeId: String, grant: Boolean) -> Unit,
    onDemoteModerator: (nodeId: String) -> Unit,
    onUnmuteMember: (nodeId: String) -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onHealMesh: () -> Unit,
    onSaveAndSync: (
        cosmetics: DevCosmetics,
        bubbleCmd: Boolean,
        voReopen: Boolean,
        voDownload: Boolean,
        ghostRead: Boolean,
    ) -> Unit,
    onLockDeveloperMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val palette = rememberHomePalette(isDark = isDark, isAmoled = isAmoled, isLiquidGlass = isLiquidGlass)
    val t: (String, String) -> String = remember(isEnglish) { { ar, en -> if (isEnglish) en else ar } }

    var activeTab by remember { mutableStateOf(DevConsoleTab.VERIFICATION) }
    var verifySearch by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    // Draft studio & local tool settings (committed on Save & Sync)
    var draftCosmetics by remember(state.cosmetics) { mutableStateOf(state.cosmetics) }
    var draftBubbleCmd by remember(state.bubbleCmdEnabled) { mutableStateOf(state.bubbleCmdEnabled) }
    var draftVoReopen by remember(state.voReopenEnabled) { mutableStateOf(state.voReopenEnabled) }
    var draftVoDownload by remember(state.voDownloadEnabled) { mutableStateOf(state.voDownloadEnabled) }
    var draftGhostRead by remember(state.ghostReadEnabled) { mutableStateOf(state.ghostReadEnabled) }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            kotlinx.coroutines.delay(2400L)
            statusBanner = null
        }
    }

    val filteredUsers = remember(state.users, verifySearch) { DevConsoleLogic.filterUsers(state.users, verifySearch) }
    val verifiedCount = remember(state.users) { DevConsoleLogic.countVerified(state.users) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = palette.background,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding(),
        ) {
            // 1. Clean Top Header
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.headerBackground)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = t("رجوع", "Back"),
                        tint = palette.textPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Terminal,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = t("وحدة تحكم المطور", "Developer Console"),
                        color = palette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = t("صلاحيات التوثيق والإشراف والمظهر", "Verification, moderation & studio"),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider(color = palette.divider, thickness = 0.75.dp)

            // 2. Clean 3-Tab Segmented Bar
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface2)
                        .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DevTabChip(
                    label = t("التوثيق", "Verify"),
                    icon = Icons.Outlined.Verified,
                    selected = activeTab == DevConsoleTab.VERIFICATION,
                    palette = palette,
                    onClick = { activeTab = DevConsoleTab.VERIFICATION },
                    modifier = Modifier.weight(1f),
                )
                DevTabChip(
                    label = t("الإشراف", "Moderation"),
                    icon = Icons.Outlined.Shield,
                    selected = activeTab == DevConsoleTab.MODERATION,
                    palette = palette,
                    onClick = { activeTab = DevConsoleTab.MODERATION },
                    modifier = Modifier.weight(1f),
                )
                DevTabChip(
                    label = t("المظهر", "Studio"),
                    icon = Icons.Outlined.Palette,
                    selected = activeTab == DevConsoleTab.STUDIO,
                    palette = palette,
                    onClick = { activeTab = DevConsoleTab.STUDIO },
                    modifier = Modifier.weight(1f),
                )
            }

            // Optional transient confirmation banner
            statusBanner?.let { msg ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accentContainer)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = msg,
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // 3. Main Scrollable Tab Content
            LazyColumn(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (activeTab) {
                    DevConsoleTab.VERIFICATION -> {
                        item(key = "verify_header") {
                            DevSectionCard(palette = palette) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    StatPill(
                                        text = "✓ $verifiedCount ${t("موثّق", "Verified")}",
                                        bg = palette.accentContainer,
                                        fg = palette.accent,
                                    )
                                    StatPill(
                                        text = "${state.users.size} ${t("مستخدم معروف", "Known Users")}",
                                        bg = palette.surface2,
                                        fg = palette.textSecondary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                DevSearchField(
                                    value = verifySearch,
                                    onValueChange = { verifySearch = it },
                                    placeholder = t("ابحث بالاسم أو معرف العقدة...", "Search by name or node ID..."),
                                    palette = palette,
                                )
                            }
                        }

                        if (filteredUsers.isEmpty()) {
                            item(key = "verify_empty") {
                                DevEmptyPlaceholder(
                                    text =
                                        if (verifySearch.isNotBlank()) {
                                            t("لا توجد نتائج مطابقة للبحث", "No matching users found")
                                        } else {
                                            t("لا يوجد مستخدمون معروفون بعد", "No known users yet")
                                        },
                                    palette = palette,
                                )
                            }
                        } else {
                            items(items = filteredUsers, key = { "ver_${it.nodeId}" }) { user ->
                                VerifyUserCard(
                                    user = user,
                                    palette = palette,
                                    t = t,
                                    onToggle = {
                                        val nextGrant = !user.verified
                                        onToggleVerified(user.nodeId, nextGrant)
                                        statusBanner =
                                            if (nextGrant) {
                                                t("تم منح العلامة الزرقاء عالمياً لـ ${user.name}", "Verified ${user.name} globally")
                                            } else {
                                                t("تمت إزالة العلامة الزرقاء من ${user.name}", "Revoked verification from ${user.name}")
                                            }
                                    },
                                )
                            }
                        }
                    }

                    DevConsoleTab.MODERATION -> {
                        item(key = "mod_moderators") {
                            DevSectionCard(
                                title = t("المشرفون النشطون", "Active Moderators"),
                                icon = Icons.Outlined.Shield,
                                palette = palette,
                            ) {
                                if (state.moderators.isEmpty()) {
                                    Text(
                                        text = t("لا يوجد مشرفون مضافون حالياً", "No active moderators"),
                                        color = palette.textSecondary,
                                        fontSize = 13.5.sp,
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        state.moderators.forEach { mod ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                DevMiniAvatar(name = mod.name, avatarDataUrl = mod.avatar, size = 38.dp, palette = palette)
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = mod.name,
                                                        color = palette.textPrimary,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = DevConsoleLogic.shortNodeId(mod.nodeId),
                                                        color = palette.textSecondary,
                                                        fontSize = 12.sp,
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onDemoteModerator(mod.nodeId)
                                                        statusBanner = t("تمت إزالة الإشراف عن ${mod.name}", "Removed moderator ${mod.name}")
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    border = BorderStroke(1.dp, palette.red.copy(alpha = 0.45f)),
                                                ) {
                                                    Text(
                                                        text = t("إزالة", "Remove"),
                                                        color = palette.red,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "mod_mutes") {
                            DevSectionCard(
                                title = t("الكتم النشط في المجتمع", "Active Community Mutes"),
                                icon = Icons.Outlined.VolumeOff,
                                palette = palette,
                            ) {
                                val nowMs = remember(state.activeMutes) { System.currentTimeMillis() }
                                if (state.activeMutes.isEmpty()) {
                                    Text(
                                        text = t("لا يوجد أعضاء مكتومون حالياً", "No active community mutes"),
                                        color = palette.textSecondary,
                                        fontSize = 13.5.sp,
                                    )
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        state.activeMutes.forEach { mute ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = mute.targetName,
                                                        color = palette.textPrimary,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = DevConsoleLogic.formatRemainingMute(mute.expiresAtMs, nowMs, isEnglish),
                                                        color = palette.gold,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        onUnmuteMember(mute.targetNodeId)
                                                        statusBanner = t("تم إلغاء التقييد عن ${mute.targetName}", "Unmuted ${mute.targetName}")
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                                                ) {
                                                    Text(
                                                        text = t("إلغاء الكتم", "Unmute"),
                                                        color = palette.accent,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "mod_blocked") {
                            DevSectionCard(palette = palette) {
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(onClick = onOpenBlockedUsers)
                                            .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Block,
                                        contentDescription = null,
                                        tint = palette.textSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = t("قائمة المحظورين محلياً", "Local Blocked Users"),
                                        color = palette.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = palette.textTertiary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        item(key = "mod_audit") {
                            DevSectionCard(
                                title = t("سجل الإشراف", "Moderation Log"),
                                icon = Icons.Outlined.History,
                                palette = palette,
                            ) {
                                if (state.auditLog.isEmpty()) {
                                    Text(
                                        text = t("لا توجد أحداث مسجلة بعد", "No moderation events yet"),
                                        color = palette.textSecondary,
                                        fontSize = 13.5.sp,
                                    )
                                } else {
                                    val fmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        state.auditLog.take(30).forEachIndexed { idx, entry ->
                                            if (idx > 0) {
                                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${DevConsoleLogic.formatAuditAction(entry.action, isEnglish)} · ${entry.targetName}",
                                                        color = palette.textPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val sub =
                                                        buildString {
                                                            append(entry.actorName)
                                                            if (entry.detail.isNotBlank()) {
                                                                append(" — ")
                                                                append(entry.detail)
                                                            }
                                                        }
                                                    Text(
                                                        text = sub,
                                                        color = palette.textSecondary,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = fmt.format(Date(entry.ts)),
                                                    color = palette.textTertiary,
                                                    fontSize = 11.5.sp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DevConsoleTab.STUDIO -> {
                        // Live Profile Preview Card
                        item(key = "studio_preview") {
                            LiveProfilePreviewCard(
                                userName = state.currentUserName,
                                avatarDataUrl = state.currentUserAvatar,
                                cosmetics = draftCosmetics,
                                palette = palette,
                            )
                        }

                        // Card 1: Identity & Badge
                        item(key = "studio_identity") {
                            DevSectionCard(
                                title = t("الهوية والشارة", "Identity & Badge"),
                                icon = Icons.Outlined.AutoAwesome,
                                palette = palette,
                            ) {
                                DevSwitchRow(
                                    label = t("العلامة المتوهجة", "Glowing Verified Badge"),
                                    checked = draftCosmetics.badge,
                                    palette = palette,
                                    onCheckedChange = { draftCosmetics = draftCosmetics.copy(badge = it) },
                                )
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 8.dp))

                                ColorPresetSelector(
                                    label = t("اللون الأساسي", "Primary Color"),
                                    presets = DevConsoleCatalog.primaryColorPresets,
                                    selectedHex = draftCosmetics.glowPrimary,
                                    palette = palette,
                                    onSelect = { draftCosmetics = draftCosmetics.copy(glowPrimary = it) },
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                ColorPresetSelector(
                                    label = t("اللون الثانوي", "Secondary Color"),
                                    presets = DevConsoleCatalog.secondaryColorPresets,
                                    selectedHex = draftCosmetics.glowSecondary,
                                    palette = palette,
                                    onSelect = { draftCosmetics = draftCosmetics.copy(glowSecondary = it) },
                                )

                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 12.dp))

                                Text(
                                    text = t("سرعة التوهج", "Glow Speed"),
                                    color = palette.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        1 to t("بطيء", "Slow"),
                                        2 to t("متوسط", "Medium"),
                                        3 to t("سريع", "Fast"),
                                    ).forEach { (speedVal, label) ->
                                        val selected = draftCosmetics.glowSpeed == speedVal
                                        SelectableChip(
                                            label = label,
                                            selected = selected,
                                            palette = palette,
                                            onClick = { draftCosmetics = draftCosmetics.copy(glowSpeed = speedVal) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 12.dp))

                                Text(
                                    text = t("لقب الملف الشخصي", "Profile Title"),
                                    color = palette.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                DevTextField(
                                    value = draftCosmetics.title,
                                    onValueChange = { draftCosmetics = draftCosmetics.copy(title = it.take(28)) },
                                    placeholder = t("مطور", "Developer"),
                                    palette = palette,
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                DevSwitchRow(
                                    label = t("جسيمات حول اللقب", "Orbiting Particles"),
                                    checked = draftCosmetics.particles,
                                    palette = palette,
                                    onCheckedChange = { draftCosmetics = draftCosmetics.copy(particles = it) },
                                )
                            }
                        }

                        // Card 2: Frames & Effects
                        item(key = "studio_effects") {
                            DevSectionCard(
                                title = t("الإطارات والتأثيرات", "Frames & Effects"),
                                icon = Icons.Outlined.Palette,
                                palette = palette,
                            ) {
                                Text(
                                    text = t("إطار الصورة", "Avatar Frame"),
                                    color = palette.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OptionTwoColumnGrid(
                                    options = DevConsoleCatalog.frameOptions,
                                    selectedId = draftCosmetics.frame,
                                    isEnglish = isEnglish,
                                    palette = palette,
                                    onSelect = { draftCosmetics = draftCosmetics.copy(frame = it) },
                                )

                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 14.dp))

                                Text(
                                    text = t("تأثير فتح البروفايل", "Profile Open Effect"),
                                    color = palette.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OptionTwoColumnGrid(
                                    options = DevConsoleCatalog.profileFxOptions,
                                    selectedId = draftCosmetics.profileEffect,
                                    isEnglish = isEnglish,
                                    palette = palette,
                                    onSelect = { draftCosmetics = draftCosmetics.copy(profileEffect = it) },
                                )

                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 14.dp))

                                Text(
                                    text = t("تدرج الضغط المطوّل", "Long-Press Gradient"),
                                    color = palette.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OptionTwoColumnGrid(
                                    options = DevConsoleCatalog.holdGradOptions,
                                    selectedId = draftCosmetics.holdGradient,
                                    isEnglish = isEnglish,
                                    palette = palette,
                                    onSelect = { draftCosmetics = draftCosmetics.copy(holdGradient = it) },
                                )
                            }
                        }

                        // Card 3: Local Developer Tools
                        item(key = "studio_tools") {
                            DevSectionCard(
                                title = t("أدوات المطور المحلية", "Local Developer Tools"),
                                icon = Icons.Outlined.Build,
                                palette = palette,
                            ) {
                                DevSwitchRow(
                                    label = t("مظهر وألوان الفقاعات (./)", "Bubble Styles & Colors (./)"),
                                    checked = draftBubbleCmd,
                                    palette = palette,
                                    onCheckedChange = { draftBubbleCmd = it },
                                )
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 6.dp))
                                DevSwitchRow(
                                    label = t("إعادة فتح صور «لمرة واحدة»", "Reopen View-Once Photos"),
                                    checked = draftVoReopen,
                                    palette = palette,
                                    onCheckedChange = { draftVoReopen = it },
                                )
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 6.dp))
                                DevSwitchRow(
                                    label = t("زر تحميل صور «لمرة واحدة»", "Download View-Once Photos"),
                                    checked = draftVoDownload,
                                    palette = palette,
                                    onCheckedChange = { draftVoDownload = it },
                                )
                                HorizontalDivider(color = palette.divider, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 6.dp))
                                DevSwitchRow(
                                    label = t("وضع القراءة الخفي (Ghost Read)", "Ghost Read Mode"),
                                    checked = draftGhostRead,
                                    palette = palette,
                                    onCheckedChange = { draftGhostRead = it },
                                )
                            }
                        }

                        // Card 4: Mesh Diagnostics
                        item(key = "studio_mesh") {
                            DevSectionCard(
                                title = t("حالة الشبكة", "Mesh Diagnostics"),
                                icon = Icons.Outlined.Wifi,
                                palette = palette,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Box(
                                            modifier =
                                                Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(if (state.meshEnabled) palette.green else palette.gold),
                                        )
                                        Column {
                                            Text(
                                                text =
                                                    if (state.meshEnabled) {
                                                        t("الشبكة نشطة", "Mesh active")
                                                    } else {
                                                        t("الشبكة متوقفة", "Mesh paused")
                                                    },
                                                color = palette.textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text =
                                                    if (isEnglish) {
                                                        "${state.connectedPeerCount} connected nearby"
                                                    } else {
                                                        "${state.connectedPeerCount} جهاز متصل قريب"
                                                    },
                                                color = palette.textSecondary,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onHealMesh()
                                            statusBanner = t("جاري إنعاش الشبكة...", "Healing mesh connections...")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = t("إنعاش الشبكة", "Heal Mesh"),
                                            color = palette.accent,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            // 4. Clean Fixed Bottom Bar (Save & Sync + Lock)
            HorizontalDivider(color = palette.divider, thickness = 0.75.dp)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.headerBackground)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        val cleaned =
                            draftCosmetics.copy(
                                glowPrimary = DevConsoleLogic.normalizeHexColor(draftCosmetics.glowPrimary, "#1D9BF0"),
                                glowSecondary = DevConsoleLogic.normalizeHexColor(draftCosmetics.glowSecondary, "#F59E0B"),
                                glowSpeed = DevConsoleLogic.clampGlowSpeed(draftCosmetics.glowSpeed),
                                title = DevConsoleLogic.sanitizeProfileTitle(draftCosmetics.title),
                            )
                        draftCosmetics = cleaned
                        onSaveAndSync(cleaned, draftBubbleCmd, draftVoReopen, draftVoDownload, draftGhostRead)
                        statusBanner = t("تم الحفظ والمزامنة بنجاح", "Saved and synced")
                    },
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = t("حفظ ومزامنة", "Save & Sync"),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                OutlinedButton(
                    onClick = onLockDeveloperMode,
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, palette.red.copy(alpha = 0.45f)),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = palette.red,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = t("قفل", "Lock"),
                        color = palette.red,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DevTabChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    palette: HomePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .height(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (selected) palette.accent else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else palette.textSecondary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = if (selected) Color.White else palette.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DevSectionCard(
    palette: HomePalette,
    title: String? = null,
    icon: ImageVector? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                .padding(16.dp),
    ) {
        if (!title.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        content()
    }
}

@Composable
private fun StatPill(
    text: String,
    bg: Color,
    fg: Color,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(bg)
                .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun DevSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: HomePalette,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface2)
                .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = palette.textTertiary,
            modifier = Modifier.size(18.dp),
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.textTertiary,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier =
                    Modifier
                        .size(18.dp)
                        .clickable { onValueChange("") },
            )
        }
    }
}

@Composable
private fun DevTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: HomePalette,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface2)
                .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, color = palette.textTertiary, fontSize = 14.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun VerifyUserCard(
    user: DevConsoleUserRow,
    palette: HomePalette,
    t: (String, String) -> String,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(15.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DevMiniAvatar(name = user.name, avatarDataUrl = user.avatar, size = 44.dp, palette = palette)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = user.name,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (user.verified) {
                    UserVerifiedBadgeIcon(size = 16.dp)
                }
            }
            Text(
                text =
                    buildString {
                        append(DevConsoleLogic.shortNodeId(user.nodeId))
                        if (user.isSelf) append(" · ${t("أنت", "You")}")
                    },
                color = palette.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }

        if (user.verified) {
            OutlinedButton(
                onClick = onToggle,
                shape = RoundedCornerShape(11.dp),
                border = BorderStroke(1.dp, palette.red.copy(alpha = 0.45f)),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = t("إلغاء التوثيق", "Revoke"),
                    color = palette.red,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        } else {
            Button(
                onClick = onToggle,
                shape = RoundedCornerShape(11.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = t("توثيق", "Verify"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun LiveProfilePreviewCard(
    userName: String,
    avatarDataUrl: String?,
    cosmetics: DevCosmetics,
    palette: HomePalette,
) {
    val primaryColor = Color(DevConsoleLogic.parseHexColorArgb(cosmetics.glowPrimary, 0xFF1D9BF0L))
    val secondaryColor = Color(DevConsoleLogic.parseHexColorArgb(cosmetics.glowSecondary, 0xFFF59E0BL))
    val frameOption = DevConsoleCatalog.frameOptions.firstOrNull { it.id == cosmetics.frame }
    val frameColors = frameOption?.swatchColors.orEmpty()

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier =
                if (frameColors.size >= 2) {
                    Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(frameColors.map { Color(it) }))
                        .padding(3.dp)
                } else {
                    Modifier.size(56.dp)
                },
            contentAlignment = Alignment.Center,
        ) {
            DevMiniAvatar(name = userName, avatarDataUrl = avatarDataUrl, size = 52.dp, palette = palette)
        }

        Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = userName.ifBlank { "Wavon" },
                    color = palette.textPrimary,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (cosmetics.badge) {
                    Box(
                        modifier =
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(primaryColor, secondaryColor))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(primaryColor.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text(
                    text = DevConsoleLogic.sanitizeProfileTitle(cosmetics.title),
                    color = primaryColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ColorPresetSelector(
    label: String,
    presets: List<String>,
    selectedHex: String,
    palette: HomePalette,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            presets.forEach { hex ->
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                val color = Color(DevConsoleLogic.parseHexColorArgb(hex))
                Box(
                    modifier =
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(color)
                            .then(
                                if (isSelected) {
                                    Modifier.border(2.5.dp, palette.textPrimary, CircleShape)
                                } else {
                                    Modifier.border(1.dp, palette.divider, CircleShape)
                                },
                            )
                            .clickable { onSelect(hex) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DevSwitchRow(
    label: String,
    checked: Boolean,
    palette: HomePalette,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = palette.accent,
                    uncheckedThumbColor = palette.textSecondary,
                    uncheckedTrackColor = palette.surface2,
                    uncheckedBorderColor = palette.divider,
                ),
        )
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    palette: HomePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    swatchColors: List<Long> = emptyList(),
) {
    Row(
        modifier =
            modifier
                .height(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (selected) palette.accentContainer else palette.surface2)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) palette.accent else palette.divider,
                    shape = RoundedCornerShape(11.dp),
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (swatchColors.size >= 2) {
            Box(
                modifier =
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(swatchColors.map { Color(it) })),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (selected) palette.accent else palette.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OptionTwoColumnGrid(
    options: List<DevConsoleOption>,
    selectedId: String,
    isEnglish: Boolean,
    palette: HomePalette,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { opt ->
                    SelectableChip(
                        label = if (isEnglish) opt.labelEn else opt.labelAr,
                        selected = opt.id == selectedId,
                        palette = palette,
                        swatchColors = opt.swatchColors,
                        onClick = { onSelect(opt.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DevEmptyPlaceholder(
    text: String,
    palette: HomePalette,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                .padding(vertical = 28.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = palette.textSecondary,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun DevMiniAvatar(
    name: String,
    avatarDataUrl: String?,
    size: Dp,
    palette: HomePalette,
) {
    val bmp =
        remember(avatarDataUrl) {
            if (avatarDataUrl.isNullOrBlank()) {
                null
            } else {
                runCatching {
                    val b64 = avatarDataUrl.substringAfter("base64,", avatarDataUrl)
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    } else {
        Box(
            modifier =
                Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(palette.accentContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "W",
                color = palette.accent,
                fontSize = (size.value * 0.40f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
