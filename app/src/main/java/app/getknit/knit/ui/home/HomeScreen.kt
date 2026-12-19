package app.getknit.knit.ui.home

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pixel-accurate native Jetpack Compose implementation of the Wavon first-entry Home Screen
 * (conversations list / `#sidebar` in `index.html`).
 *
 * Mirrors header pills, bell badge, QR, New Chat, Settings, search input, filter tabs
 * (All / Unread / Archived), conditional Mesh-Off / Requests / Connected Peers banners,
 * conversation rows with online dot / ticks / pin / mute / unread badge, and long-press actions
 * across Light, Dark (Wavon Black & Blue), AMOLED, and Liquid Glass themes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    isDark: Boolean,
    isAmoled: Boolean,
    isLiquidGlass: Boolean,
    isEnglish: Boolean,
    onOpenConversation: (String) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSystemNotifications: () -> Unit,
    onOpenQrAddContact: () -> Unit,
    onOpenNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartMesh: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenConnectedPeer: (String) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onToggleMute: (String, Boolean) -> Unit,
    onToggleArchive: (String, Boolean) -> Unit,
    onMarkRead: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
) {
    val palette =
        rememberHomePalette(
            isDark = isDark,
            isAmoled = isAmoled,
            isLiquidGlass = isLiquidGlass,
        )
    var activeFilter by remember { mutableStateOf(state.activeFilter) }
    var searchQuery by remember { mutableStateOf(state.searchQuery) }
    var contextTarget by remember { mutableStateOf<HomeConversationRow?>(null) }

    val filteredConversations =
        remember(state.conversations, activeFilter, searchQuery) {
            HomeConversationLogic.filterAndSort(state.conversations, activeFilter, searchQuery)
        }

    fun t(
        ar: String,
        en: String,
    ): String = if (isEnglish) en else ar

    val layoutDir = if (isEnglish) LayoutDirection.Ltr else LayoutDirection.Rtl

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(palette.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            // 1. Header bar mirroring .sidebar-header (both Normal & Liquid Glass floating capsules)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(if (palette.isLiquidGlass) Color.Transparent else palette.headerBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                // Profile capsule button (#profileBtn)
                Surface(
                    color = if (palette.isLiquidGlass) palette.pillBackground else Color.Transparent,
                    shape = RoundedCornerShape(999.dp),
                    border = if (palette.isLiquidGlass) BorderStroke(1.dp, palette.pillBorder) else null,
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onOpenProfile),
                ) {
                    Row(
                        modifier =
                            Modifier.padding(
                                start = if (palette.isLiquidGlass) 5.dp else 2.dp,
                                end = if (palette.isLiquidGlass) 12.dp else 6.dp,
                                top = 4.dp,
                                bottom = 4.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        HomeAvatar(
                            name = state.currentUser.name,
                            avatarData = state.currentUser.avatar,
                            size = 36.dp,
                            isRoom = false,
                            isGroup = false,
                            palette = palette,
                        )
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = state.currentUser.name.ifBlank { "Wavon" },
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (state.currentUser.verified) {
                                    Icon(
                                        imageVector = Icons.Outlined.Verified,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            if (state.currentUser.status.isNotBlank()) {
                                Text(
                                    text = state.currentUser.status,
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Header action buttons: Bell, QR, New Chat (+), Settings
                HeaderIconAction(
                    icon = Icons.Outlined.Notifications,
                    contentDescription = t("إشعارات النظام", "System notifications"),
                    badgeCount = state.systemNotificationCount,
                    palette = palette,
                    onClick = onOpenSystemNotifications,
                )
                HeaderIconAction(
                    icon = Icons.Outlined.QrCode2,
                    contentDescription = t("إضافة صديق", "Add Friend"),
                    badgeCount = 0,
                    palette = palette,
                    onClick = onOpenQrAddContact,
                )
                HeaderIconAction(
                    icon = Icons.Outlined.Add,
                    contentDescription = t("محادثة أو مجموعة جديدة", "New Chat or Group"),
                    badgeCount = 0,
                    palette = palette,
                    onClick = onOpenNewChat,
                )
                HeaderIconAction(
                    icon = Icons.Outlined.Settings,
                    contentDescription = t("الإعدادات", "Settings"),
                    badgeCount = 0,
                    palette = palette,
                    onClick = onOpenSettings,
                )
            }

            if (!palette.isLiquidGlass) {
                HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
            }

            // 2. Search Bar mirroring .search-wrap
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Surface(
                    color = if (palette.isLiquidGlass) palette.pillBackground else palette.surface2,
                    shape = RoundedCornerShape(if (palette.isLiquidGlass) 999.dp else 10.dp),
                    border = if (palette.isLiquidGlass) BorderStroke(1.dp, palette.pillBorder) else null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = t("بحث في المحادثات والرسائل...", "Search chats and messages..."),
                                    color = palette.textSecondary,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                cursorBrush = SolidColor(palette.accent),
                                textStyle = TextStyle(color = palette.textPrimary, fontSize = 14.sp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = t("مسح", "Clear"),
                                tint = palette.textSecondary,
                                modifier =
                                    Modifier
                                        .size(18.dp)
                                        .clickable { searchQuery = "" },
                            )
                        }
                    }
                }
            }

            // 3. Filter Tabs mirroring #filterTabs
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                        .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChipPill(
                    label = t("الكل", "All"),
                    selected = activeFilter == HomeFilter.ALL,
                    palette = palette,
                    onClick = { activeFilter = HomeFilter.ALL },
                )
                FilterChipPill(
                    label = t("غير مقروء", "Unread"),
                    selected = activeFilter == HomeFilter.UNREAD,
                    palette = palette,
                    onClick = { activeFilter = HomeFilter.UNREAD },
                )
                FilterChipPill(
                    label = t("مؤرشف", "Archived"),
                    selected = activeFilter == HomeFilter.ARCHIVED,
                    palette = palette,
                    onClick = { activeFilter = HomeFilter.ARCHIVED },
                )
            }

            // 4. Conditional Start Mesh Banner (#startMeshBanner)
            if (!state.meshEnabled) {
                Surface(
                    color = palette.surface2,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.divider),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(palette.red),
                            )
                            Text(
                                text = t("خدمة الشبكة متوقفة", "Mesh service is off"),
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Surface(
                            color = palette.accent,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.clickable(onClick = onStartMesh),
                        ) {
                            Text(
                                text = t("تشغيل", "Start"),
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // 5. Conditional Message Requests Banner (#requestsBanner)
            if (state.requestCount > 0) {
                Surface(
                    color = palette.accentContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.25f)),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenRequests),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = t("طلبات مراسلة جديدة", "New message requests"),
                                color = palette.accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        UnreadPill(count = state.requestCount, accent = palette.accent)
                    }
                }
            }

            // 6. Conditional Connected Devices Bar (#nearbyPeersBar)
            if (state.connectedPeers.isNotEmpty()) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = t("الأجهزة المتصلة", "Connected Devices"),
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = state.connectedPeers.size.toString(),
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.connectedPeers, key = { it.id }) { peer ->
                            Surface(
                                color = palette.surface2,
                                shape = RoundedCornerShape(999.dp),
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { onOpenConnectedPeer(peer.id) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(palette.green),
                                    )
                                    Text(
                                        text = peer.name,
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
            }

            // 7. Conversation List (#convList)
            if (filteredConversations.isEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = palette.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text =
                                when {
                                    searchQuery.isNotBlank() -> t("لا توجد نتائج مطابقة للبحث", "No matching conversations")
                                    activeFilter == HomeFilter.UNREAD -> t("لا توجد محادثات غير مقروءة", "No unread conversations")
                                    activeFilter == HomeFilter.ARCHIVED -> t("لا توجد محادثات مؤرشفة", "No archived conversations")
                                    else -> t("لا توجد محادثات بعد — ابدأ محادثة جديدة", "No conversations yet — start a new chat")
                                },
                            color = palette.textSecondary,
                            fontSize = 14.sp,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(filteredConversations, key = { it.id }) { conv ->
                        ConversationRowItem(
                            conv = conv,
                            palette = palette,
                            isEnglish = isEnglish,
                            onClick = { onOpenConversation(conv.id) },
                            onLongClick = { contextTarget = conv },
                        )
                    }
                }
            }
        }

        // Long-press action sheet dialog mirroring context menu
        contextTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { contextTarget = null },
                containerColor = palette.surface,
                title = {
                    Text(
                        text = target.title,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ContextMenuOption(
                            icon = Icons.Outlined.PushPin,
                            label = if (target.pinned) t("إلغاء التثبيت", "Unpin") else t("تثبيت المحادثة", "Pin chat"),
                            color = palette.textPrimary,
                            onClick = {
                                onTogglePin(target.id, !target.pinned)
                                contextTarget = null
                            },
                        )
                        ContextMenuOption(
                            icon = Icons.Outlined.NotificationsOff,
                            label = if (target.muted) t("إلغاء الكتم", "Unmute") else t("كتم الإشعارات", "Mute"),
                            color = palette.textPrimary,
                            onClick = {
                                onToggleMute(target.id, !target.muted)
                                contextTarget = null
                            },
                        )
                        if (!target.isRoom) {
                            ContextMenuOption(
                                icon = if (target.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                label = if (target.archived) t("إخراج من الأرشيف", "Unarchive") else t("أرشفة", "Archive"),
                                color = palette.textPrimary,
                                onClick = {
                                    onToggleArchive(target.id, !target.archived)
                                    contextTarget = null
                                },
                            )
                        }
                        if (target.unread > 0) {
                            ContextMenuOption(
                                icon = Icons.Outlined.DoneAll,
                                label = t("تحديد كمقروء", "Mark as read"),
                                color = palette.accent,
                                onClick = {
                                    onMarkRead(target.id)
                                    contextTarget = null
                                },
                            )
                        }
                        if (!target.isRoom) {
                            ContextMenuOption(
                                icon = Icons.Outlined.DeleteOutline,
                                label = t("حذف المحادثة", "Delete chat"),
                                color = palette.red,
                                onClick = {
                                    onDeleteConversation(target.id)
                                    contextTarget = null
                                },
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { contextTarget = null }) {
                        Text(t("إغلاق", "Close"), color = palette.accent)
                    }
                },
            )
        }
    }
}

@Composable
private fun HeaderIconAction(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int,
    palette: HomePalette,
    onClick: () -> Unit,
) {
    Box {
        Surface(
            color = if (palette.isLiquidGlass) palette.pillBackground else Color.Transparent,
            shape = CircleShape,
            border = if (palette.isLiquidGlass) BorderStroke(1.dp, palette.pillBorder) else null,
            modifier =
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClick),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (badgeCount > 0) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(palette.red),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    palette: HomePalette,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) palette.activeTabBg else palette.surface2,
        shape = RoundedCornerShape(999.dp),
        modifier =
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = if (selected) palette.activeTabText else palette.textSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRowItem(
    conv: HomeConversationRow,
    palette: HomePalette,
    isEnglish: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Avatar + Online dot
        Box(modifier = Modifier.size(44.dp)) {
            HomeAvatar(
                name = conv.title,
                avatarData = conv.avatar,
                size = 44.dp,
                isRoom = conv.isRoom,
                isGroup = conv.isGroup,
                palette = palette,
            )
            if (conv.online && !conv.isGroup && !conv.isRoom) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(palette.green)
                            .border(2.dp, palette.background, CircleShape),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = conv.title,
                        color = palette.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (conv.verified) {
                        Icon(
                            imageVector = Icons.Outlined.Verified,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (conv.pinned) {
                        Icon(
                            imageVector = Icons.Outlined.PushPin,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (conv.muted) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = HomeConversationLogic.formatTimestamp(conv.lastMessageTs, isEnglish = isEnglish),
                    color = if (conv.unread > 0) palette.accent else palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = if (conv.unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    if (conv.lastMessageFromMe && conv.lastMessageTick != HomeMessageTick.NONE) {
                        val (tickIcon, tickTint) =
                            when (conv.lastMessageTick) {
                                HomeMessageTick.PENDING -> Icons.Outlined.Schedule to palette.textTertiary
                                HomeMessageTick.SENT -> Icons.Outlined.Check to palette.textSecondary
                                HomeMessageTick.DELIVERED -> Icons.Outlined.DoneAll to palette.textSecondary
                                HomeMessageTick.READ -> Icons.Outlined.DoneAll to palette.accent
                                HomeMessageTick.FAILED -> Icons.Outlined.Close to palette.red
                                HomeMessageTick.NONE -> Icons.Outlined.Check to palette.textSecondary
                            }
                        Icon(
                            imageVector = tickIcon,
                            contentDescription = null,
                            tint = tickTint,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = conv.lastMessagePreview.ifBlank { if (isEnglish) "No messages yet" else "لا توجد رسائل بعد" },
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (conv.unread > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    UnreadPill(count = conv.unread, accent = palette.accent)
                }
            }
        }
    }
}

@Composable
private fun UnreadPill(
    count: Int,
    accent: Color,
) {
    Box(
        modifier =
            Modifier
                .widthIn(min = 20.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(accent)
                .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 99) "99+" else count.toString(),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun HomeAvatar(
    name: String,
    avatarData: String?,
    size: Dp,
    isRoom: Boolean,
    isGroup: Boolean,
    palette: HomePalette,
) {
    val decoded: ImageBitmap? =
        remember(avatarData) {
            decodeAvatarDataUrl(avatarData)
        }
    val gradient =
        Brush.linearGradient(
            colors =
                when {
                    isRoom -> listOf(Color(0xFF0A84FF), Color(0xFF38BDF8))
                    isGroup -> listOf(Color(0xFF2563EB), Color(0xFF0EA5E9))
                    else -> listOf(Color(0xFF0A84FF), Color(0xFF0066CC))
                },
        )
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(gradient),
        contentAlignment = Alignment.Center,
    ) {
        when {
            decoded != null -> {
                Image(
                    bitmap = decoded,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            isRoom -> {
                Icon(
                    imageVector = Icons.Outlined.WifiTethering,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f),
                )
            }
            isGroup -> {
                Icon(
                    imageVector = Icons.Outlined.Groups,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f),
                )
            }
            else -> {
                Text(
                    text = HomeConversationLogic.initialsOf(name),
                    color = Color.White,
                    fontSize = (size.value * 0.37f).sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ContextMenuOption(
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(text = label, color = color, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
    }
}

private fun decodeAvatarDataUrl(raw: String?): ImageBitmap? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val b64 = if (raw.contains("base64,")) raw.substringAfter("base64,") else return null
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}
