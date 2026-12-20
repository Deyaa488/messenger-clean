package app.getknit.knit.ui.home

import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import android.util.LruCache
import android.widget.Toast
import app.getknit.knit.ui.theme.AppEmojiFont
import app.getknit.knit.ui.theme.EmojiVisualTransformation
import app.getknit.knit.ui.theme.rememberAppEmojiFontFamily
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class HomeMenuAction {
    PIN,
    MUTE,
    ARCHIVE,
    DETAILS,
    MARK_READ,
    CLEAR_HISTORY,
    DELETE_CHAT,
}

private data class HomeMenuItemSpec(
    val action: HomeMenuAction,
    val label: String,
    val icon: ImageVector,
    val danger: Boolean = false,
    val accent: Boolean = false,
    val dividerBefore: Boolean = false,
)

private enum class HomeConfirmKind {
    CLEAR_HISTORY,
    DELETE_CHAT,
}

private class LayoutCoordsHolder {
    var coords: LayoutCoordinates? = null
}

private object HomeAvatarCache {
    private val cache = LruCache<Int, ImageBitmap>(64)

    fun get(raw: String): ImageBitmap? = cache.get(raw.hashCode())

    fun put(raw: String, bmp: ImageBitmap) {
        cache.put(raw.hashCode(), bmp)
    }
}

private data class HomeConfirmRequest(
    val conv: HomeConversationRow,
    val kind: HomeConfirmKind,
)

/**
 * Full-parity native Jetpack Compose Home Screen mirroring `index.html` `#sidebar`
 * across Light, Dark (Wavon Black & Blue), AMOLED, and Liquid Glass themes:
 * - True press-hold-drag-to-select context menu (`scrub-hover`) with sliding pill, haptics,
 *   scale(1.045), and auto-dismiss when releasing outside the menu box.
 * - Full action parity: Pin, Mute, Archive, Contact/Group Details, Mark Read, Clear History, Delete Chat.
 * - Confirmation dialogs before Clear/Delete and Toast feedback.
 * - Specular Liquid Glass surfaces with Android 12+ RenderEffect backdrop blur & spring press feedback.
 * - Community badge/icon, "أنت:/You:" prefix, tiny-text indicator, cosmetic frames, gold dev & blue verified badges.
 */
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
    onClearMessages: (String) -> Unit,
    onOpenConversationDetails: (String, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette =
        rememberHomePalette(
            isDark = isDark,
            isAmoled = isAmoled,
            isLiquidGlass = isLiquidGlass,
        )
    val context = LocalContext.current
    val emojiFont = rememberAppEmojiFontFamily(context)
    val emojiVisualTransform = remember(emojiFont) { EmojiVisualTransformation(emojiFont) }
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current

    var searchQuery by remember { mutableStateOf(state.searchQuery) }
    var activeFilter by remember { mutableStateOf(state.activeFilter) }

    // Floating scrub-hover context menu state
    var contextTarget by remember { mutableStateOf<HomeConversationRow?>(null) }
    var contextAnchorRoot by remember { mutableStateOf(Offset.Zero) }
    var scrubPointerRoot by remember { mutableStateOf<Offset?>(null) }
    var scrubMoved by remember { mutableStateOf(false) }
    var scrubEnteredMenu by remember { mutableStateOf(false) }
    var hoveredAction by remember { mutableStateOf<HomeMenuAction?>(null) }
    var menuBoxBounds by remember { mutableStateOf(Rect.Zero) }
    val itemBounds = remember { mutableStateMapOf<HomeMenuAction, Rect>() }

    // Confirmation dialog state for Clear / Delete
    var confirmRequest by remember { mutableStateOf<HomeConfirmRequest?>(null) }

    fun t(
        ar: String,
        en: String,
    ): String = if (isEnglish) en else ar

    fun toast(msg: String) {
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun buildMenuItems(conv: HomeConversationRow): List<HomeMenuItemSpec> {
        val isComm = conv.isCommunity || conv.isRoom || conv.id == "nearby"
        return buildList {
            add(
                HomeMenuItemSpec(
                    action = HomeMenuAction.PIN,
                    label =
                        if (conv.pinned) {
                            t("إزالة التثبيت", "Unpin chat")
                        } else {
                            t("تثبيت المحادثة", "Pin chat")
                        },
                    icon = Icons.Outlined.PushPin,
                ),
            )
            add(
                HomeMenuItemSpec(
                    action = HomeMenuAction.MUTE,
                    label =
                        if (conv.muted) {
                            t("إلغاء الكتم", "Unmute notifications")
                        } else {
                            t("كتم الإشعارات", "Mute notifications")
                        },
                    icon = Icons.Outlined.NotificationsOff,
                ),
            )
            if (!isComm) {
                add(
                    HomeMenuItemSpec(
                        action = HomeMenuAction.ARCHIVE,
                        label =
                            if (conv.archived) {
                                t("إلغاء الأرشفة", "Unarchive chat")
                            } else {
                                t("أرشفة المحادثة", "Archive chat")
                            },
                        icon = if (conv.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                    ),
                )
                add(
                    HomeMenuItemSpec(
                        action = HomeMenuAction.DETAILS,
                        label =
                            if (conv.isGroup) {
                                t("تفاصيل وأعضاء المجموعة", "Group details & members")
                            } else {
                                t("معلومات الصديق والتحقق", "Contact info & encryption")
                            },
                        icon = Icons.Outlined.Info,
                        dividerBefore = true,
                    ),
                )
            }
            if (conv.unread > 0) {
                add(
                    HomeMenuItemSpec(
                        action = HomeMenuAction.MARK_READ,
                        label = t("تحديد كمقروء", "Mark as read"),
                        icon = Icons.Outlined.DoneAll,
                        accent = true,
                    ),
                )
            }
            add(
                HomeMenuItemSpec(
                    action = HomeMenuAction.CLEAR_HISTORY,
                    label = t("مسح سجل الرسائل", "Clear message history"),
                    icon = Icons.Outlined.CleaningServices,
                    danger = true,
                    dividerBefore = true,
                ),
            )
            if (!isComm) {
                add(
                    HomeMenuItemSpec(
                        action = HomeMenuAction.DELETE_CHAT,
                        label = t("حذف المحادثة", "Delete chat"),
                        icon = Icons.Outlined.DeleteOutline,
                        danger = true,
                    ),
                )
            }
        }
    }

    fun executeMenuAction(
        conv: HomeConversationRow,
        action: HomeMenuAction,
    ) {
        when (action) {
            HomeMenuAction.PIN -> {
                val next = !conv.pinned
                onTogglePin(conv.id, next)
                toast(
                    if (next) {
                        t("تم تثبيت المحادثة", "Chat pinned")
                    } else {
                        t("تم إلغاء التثبيت", "Chat unpinned")
                    },
                )
            }
            HomeMenuAction.MUTE -> {
                val next = !conv.muted
                onToggleMute(conv.id, next)
                toast(
                    if (next) {
                        t("تم كتم الإشعارات", "Notifications muted")
                    } else {
                        t("تم إلغاء الكتم", "Notifications unmuted")
                    },
                )
            }
            HomeMenuAction.ARCHIVE -> {
                val next = !conv.archived
                onToggleArchive(conv.id, next)
                toast(
                    if (next) {
                        t("تمت أرشفة المحادثة", "Chat archived")
                    } else {
                        t("تم إلغاء الأرشفة", "Chat unarchived")
                    },
                )
            }
            HomeMenuAction.DETAILS -> {
                onOpenConversationDetails(conv.id, conv.isGroup)
            }
            HomeMenuAction.MARK_READ -> {
                onMarkRead(conv.id)
                toast(t("تم التحديد كمقروء", "Marked as read"))
            }
            HomeMenuAction.CLEAR_HISTORY -> {
                confirmRequest = HomeConfirmRequest(conv, HomeConfirmKind.CLEAR_HISTORY)
            }
            HomeMenuAction.DELETE_CHAT -> {
                confirmRequest = HomeConfirmRequest(conv, HomeConfirmKind.DELETE_CHAT)
            }
        }
    }

    fun closeContextMenu() {
        contextTarget = null
        scrubPointerRoot = null
        scrubMoved = false
        scrubEnteredMenu = false
        hoveredAction = null
        itemBounds.clear()
        menuBoxBounds = Rect.Zero
    }

    BackHandler(enabled = confirmRequest != null || contextTarget != null) {
        if (confirmRequest != null) {
            confirmRequest = null
        } else {
            closeContextMenu()
        }
    }

    // Real-time hit-testing while dragging finger over the floating menu
    LaunchedEffect(scrubPointerRoot, contextTarget) {
        if (contextTarget == null) return@LaunchedEffect
        val ptr = scrubPointerRoot ?: return@LaunchedEffect
        val inBox = menuBoxBounds != Rect.Zero && menuBoxBounds.contains(ptr)
        if (inBox) {
            scrubEnteredMenu = true
        }
        val matched =
            if (inBox && itemBounds.isNotEmpty()) {
                val direct = itemBounds.entries.firstOrNull { (_, rect) -> rect.contains(ptr) }?.key
                if (direct != null) {
                    direct
                } else {
                    // Only bridge divider gaps strictly between the first and last menu items (never on the header title)
                    val minTop = itemBounds.values.minOf { it.top }
                    val maxBottom = itemBounds.values.maxOf { it.bottom }
                    if (ptr.y in minTop..maxBottom) {
                        itemBounds.entries.minByOrNull { (_, rect) ->
                            abs(ptr.y - (rect.top + rect.bottom) * 0.5f)
                        }?.key
                    } else {
                        null
                    }
                }
            } else {
                null
            }
        if (matched != hoveredAction) {
            hoveredAction = matched
            if (matched != null) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    val filteredConversations =
        remember(state.conversations, activeFilter, searchQuery) {
            HomeConversationLogic.filterAndSort(state.conversations, activeFilter, searchQuery)
        }

    val backgroundBlurModifier =
        if (contextTarget != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(16.dp)
        } else {
            Modifier
        }

    val profileInteraction = remember { MutableInteractionSource() }
    val profilePressed by profileInteraction.collectIsPressedAsState()
    val profileScale by animateFloatAsState(
        targetValue = if (profilePressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "profileScale",
    )

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(palette.background),
    ) {
        // Subtle ambient mesh glow behind Liquid Glass capsules
        if (palette.isLiquidGlass) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        palette.accent.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                                        Color.Transparent,
                                    ),
                                radius = 620f,
                            ),
                        ),
            )
        }

        // Main Home content (blurred gently behind floating menu on Android 12+)
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(backgroundBlurModifier)
                    .systemBarsPadding(),
        ) {
            // 1. Header bar mirroring .sidebar-header (Normal & specular Liquid Glass capsules)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(if (palette.isLiquidGlass) Color.Transparent else palette.headerBackground)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val rawProfileName = state.currentUser.name.ifBlank { "Wavon" }
                val profileNameFontSize =
                    when {
                        rawProfileName.length <= 13 -> 15.sp
                        rawProfileName.length <= 21 -> 13.5.sp
                        else -> 12.5.sp
                    }
                GlassCapsuleContainer(
                    palette = palette,
                    shape = RoundedCornerShape(999.dp),
                    modifier =
                        Modifier
                            .weight(1f)
                            .height(42.dp)
                            .graphicsLayer {
                                scaleX = profileScale
                                scaleY = profileScale
                            }
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(
                                interactionSource = profileInteraction,
                                indication = null,
                                onClick = onOpenProfile,
                            ),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(
                                    start = if (palette.isLiquidGlass) 4.dp else 2.dp,
                                    end = if (palette.isLiquidGlass) 12.dp else 6.dp,
                                ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HomeAvatar(
                            name = rawProfileName,
                            avatarDataUrl = state.currentUser.avatar,
                            size = 34.dp,
                            palette = palette,
                            cosmeticFrame = state.currentUser.cosmeticFrame,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = AppEmojiFont.styleEmojis(rawProfileName, emojiFont),
                                    color = palette.textPrimary,
                                    fontSize = profileNameFontSize,
                                    lineHeight = (profileNameFontSize.value + 2f).sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (state.currentUser.devBadge) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = palette.gold,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                                if (state.currentUser.verified) {
                                    UserVerifiedBadgeIcon(size = 16.dp)
                                }
                            }
                            if (state.currentUser.status.isNotBlank()) {
                                Text(
                                    text = AppEmojiFont.styleEmojis(state.currentUser.status, emojiFont),
                                    color = palette.textSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                HeaderIconAction(
                    icon = Icons.Outlined.Notifications,
                    contentDescription = t("إشعارات النظام", "System notifications"),
                    badgeCount = state.systemNotificationCount,
                    palette = palette,
                    onClick = onOpenSystemNotifications,
                )
                HeaderIconAction(
                    icon = Icons.Outlined.QrCode2,
                    contentDescription = t("إضافة صديق (QR أو رابط)", "Add Friend (QR / Link)"),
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
                HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
            }

            // 2. Search Wrap mirroring .search-wrap
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                GlassCapsuleContainer(
                    palette = palette,
                    shape = RoundedCornerShape(if (palette.isLiquidGlass) 999.dp else 10.dp),
                    useSurface2WhenFlat = true,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = t("بحث في المحادثات والرسائل...", "Search chats and messages..."),
                                    color = palette.textSecondary,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                visualTransformation = emojiVisualTransform,
                                textStyle =
                                    TextStyle(
                                        color = palette.textPrimary,
                                        fontSize = 13.5.sp,
                                    ),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = t("مسح البحث", "Clear search"),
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

            // 3. Filter tabs mirroring #filterTabs
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipPill(
                    label = t("الكل", "All"),
                    active = activeFilter == HomeFilter.ALL,
                    palette = palette,
                    onClick = { activeFilter = HomeFilter.ALL },
                )
                FilterChipPill(
                    label = t("غير مقروء", "Unread"),
                    active = activeFilter == HomeFilter.UNREAD,
                    palette = palette,
                    onClick = { activeFilter = HomeFilter.UNREAD },
                )
                FilterChipPill(
                    label = t("مؤرشف", "Archived"),
                    active = activeFilter == HomeFilter.ARCHIVED,
                    palette = palette,
                    onClick = { activeFilter = HomeFilter.ARCHIVED },
                )
            }

            // 4. Start Mesh Banner mirroring #startMeshBanner
            AnimatedVisibility(visible = !state.meshEnabled) {
                Surface(
                    color = if (palette.isLiquidGlass) palette.pillBackground else palette.surface2,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (palette.isLiquidGlass) palette.pillBorder else palette.divider),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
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
                        Button(
                            onClick = onStartMesh,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text(
                                text = t("تشغيل", "Start"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            // 5. Requests Banner mirroring #requestsBanner
            AnimatedVisibility(visible = state.requestCount > 0) {
                Surface(
                    color = palette.accentContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.28f)),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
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
                        UnreadPill(count = state.requestCount, palette = palette)
                    }
                }
            }

            // 6. Connected Devices horizontal chips mirroring #nearbyPeersBar
            AnimatedVisibility(visible = state.connectedPeers.isNotEmpty()) {
                GlassCapsuleContainer(
                    palette = palette,
                    shape = RoundedCornerShape(16.dp),
                    transparentWhenFlat = true,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = if (palette.isLiquidGlass) 12.dp else 0.dp,
                                vertical = if (palette.isLiquidGlass) 4.dp else 0.dp,
                            ),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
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
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.connectedPeers.forEach { peer ->
                                Surface(
                                    color = if (palette.isLiquidGlass) palette.activeRowBg else palette.surface2,
                                    shape = RoundedCornerShape(999.dp),
                                    border =
                                        BorderStroke(
                                            1.dp,
                                            if (palette.isLiquidGlass) palette.pillBorder else palette.divider,
                                        ),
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
                                        Box {
                                            HomeAvatar(
                                                name = peer.name,
                                                avatarDataUrl = peer.avatar,
                                                size = 24.dp,
                                                palette = palette,
                                            )
                                            if (peer.online) {
                                                Box(
                                                    modifier =
                                                        Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(palette.green)
                                                            .border(1.5.dp, palette.surface, CircleShape),
                                                )
                                            }
                                        }
                                        Text(
                                            text = AppEmojiFont.styleEmojis(peer.name, emojiFont),
                                            color = palette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (!palette.isLiquidGlass) {
                    HorizontalDivider(color = palette.divider, thickness = 0.5.dp)
                }
            }

            // 7. Conversation List mirroring #convList
            if (filteredConversations.isEmpty()) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = palette.textTertiary,
                            modifier = Modifier.size(44.dp),
                        )
                        Text(
                            text =
                                if (searchQuery.isNotBlank()) {
                                    t("لا توجد نتائج مطابقة", "No matching results")
                                } else {
                                    t("لا توجد محادثات بعد", "No chats yet")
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
                    items(
                        items = filteredConversations,
                        key = { it.id },
                        contentType = { if (it.isCommunity || it.isRoom || it.id == "nearby") "community" else "chat" },
                    ) { conv ->
                        ConversationRowItem(
                            conv = conv,
                            isActive = conv.id == state.activeConversationId,
                            palette = palette,
                            emojiFont = emojiFont,
                            isEnglish = isEnglish,
                            onClick = { onOpenConversation(conv.id) },
                            onLongPressStart = { rootPos ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                contextAnchorRoot = rootPos
                                scrubPointerRoot = rootPos
                                scrubMoved = false
                                scrubEnteredMenu = false
                                hoveredAction = null
                                itemBounds.clear()
                                contextTarget = conv
                            },
                            onLongPressMove = { rootPos ->
                                if (hypot(rootPos.x - contextAnchorRoot.x, rootPos.y - contextAnchorRoot.y) > 10f) {
                                    scrubMoved = true
                                }
                                scrubPointerRoot = rootPos
                            },
                            onLongPressEnd = {
                                val target = contextTarget
                                val selected = hoveredAction
                                val endPtr = scrubPointerRoot ?: contextAnchorRoot
                                val dragDistPx = hypot(endPtr.x - contextAnchorRoot.x, endPtr.y - contextAnchorRoot.y)
                                val cancelDistPx = with(density) { 26.dp.toPx() }
                                when {
                                    target != null && selected != null -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        executeMenuAction(target, selected)
                                        closeContextMenu()
                                    }
                                    scrubMoved && (scrubEnteredMenu || dragDistPx > cancelDistPx) -> {
                                        // Dragged away outside menu box -> cancel & dismiss cleanly
                                        closeContextMenu()
                                    }
                                    else -> {
                                        // Lifted finger immediately after long-press -> keep menu open for tap
                                        scrubPointerRoot = null
                                        hoveredAction = null
                                    }
                                }
                            },
                            onLongPressCancel = {
                                closeContextMenu()
                            },
                        )
                    }
                }
            }
        }

        // 8. True Floating Scrub-Hover Context Menu (press-hold-slide up/down, release outside to cancel)
        AnimatedVisibility(
            visible = contextTarget != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(110)),
        ) {
            val target = contextTarget
            if (target != null) {
                val menuItems = remember(target, isEnglish) { buildMenuItems(target) }
                val menuWidthDp = 248.dp
                val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
                val screenHeightPx = with(density) { config.screenHeightDp.dp.toPx() }
                val menuWidthPx = with(density) { menuWidthDp.toPx() }
                val approxMenuHeightPx = with(density) { (menuItems.size * 48 + 44).dp.toPx() }
                val padPx = with(density) { 12.dp.toPx() }

                val menuX =
                    (contextAnchorRoot.x - menuWidthPx * 0.5f)
                        .coerceIn(padPx, (screenWidthPx - menuWidthPx - padPx).coerceAtLeast(padPx))
                        .roundToInt()
                val rawY = contextAnchorRoot.y - approxMenuHeightPx - with(density) { 16.dp.toPx() }
                val menuY =
                    if (rawY >= padPx) {
                        rawY
                    } else {
                        (contextAnchorRoot.y + with(density) { 16.dp.toPx() })
                            .coerceAtMost((screenHeightPx - approxMenuHeightPx - padPx).coerceAtLeast(padPx))
                    }.roundToInt()

                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(palette.menuScrim)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { closeContextMenu() },
                            ),
                ) {
                    val pillYAnim = remember(target.id) { Animatable(0f) }
                    val pillHAnim = remember(target.id) { Animatable(44f) }
                    var pillPositioned by remember(target.id) { mutableStateOf(false) }

                    val hoveredRect = hoveredAction?.let { itemBounds[it] }
                    LaunchedEffect(hoveredAction, hoveredRect, menuBoxBounds) {
                        if (hoveredAction == null || hoveredRect == null || menuBoxBounds == Rect.Zero) {
                            if (hoveredAction == null) pillPositioned = false
                            return@LaunchedEffect
                        }
                        val targetY = hoveredRect.top - menuBoxBounds.top
                        val targetH = hoveredRect.height
                        if (!pillPositioned) {
                            pillYAnim.snapTo(targetY)
                            pillHAnim.snapTo(targetH)
                            pillPositioned = true
                        } else {
                            launch {
                                pillYAnim.animateTo(
                                    targetValue = targetY,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.80f),
                                )
                            }
                            launch {
                                pillHAnim.animateTo(
                                    targetValue = targetH,
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.80f),
                                )
                            }
                        }
                    }

                    val hoveredIsDanger =
                        menuItems.firstOrNull { it.action == hoveredAction }?.danger == true

                    Surface(
                        color = palette.menuBg,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.pillBorder),
                        shadowElevation = 20.dp,
                        modifier =
                            Modifier
                                .offset { IntOffset(menuX, menuY) }
                                .width(menuWidthDp)
                                .animateEnterExit(
                                    enter = scaleIn(initialScale = 0.90f, animationSpec = spring(dampingRatio = 0.7f)),
                                    exit = scaleOut(targetScale = 0.92f, animationSpec = tween(100)),
                                )
                                .onGloballyPositioned { coords ->
                                    menuBoxBounds = coords.boundsInRoot()
                                },
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            // Sliding highlight pill (.ctx-scrub-pill)
                            if (hoveredAction != null && pillPositioned) {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp)
                                            .offset { IntOffset(0, pillYAnim.value.roundToInt()) }
                                            .height(with(density) { pillHAnim.value.toDp() })
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (hoveredIsDanger) {
                                                    palette.scrubPillDangerBg
                                                } else {
                                                    palette.scrubPillBg
                                                },
                                            ),
                                )
                            }

                            Column(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                            ) {
                                // Subtle header showing chat title
                                Text(
                                    text = AppEmojiFont.styleEmojis(HomeConversationLogic.displayTitleFor(target, isEnglish), emojiFont),
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                                HorizontalDivider(
                                    color = palette.divider,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )

                                menuItems.forEach { item ->
                                    if (item.dividerBefore) {
                                        HorizontalDivider(
                                            color = palette.divider,
                                            thickness = 0.5.dp,
                                            modifier = Modifier.padding(vertical = 3.dp, horizontal = 10.dp),
                                        )
                                    }
                                    val isHovered = hoveredAction == item.action
                                    val itemScale by animateFloatAsState(
                                        targetValue = if (isHovered) 1.045f else 1f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
                                        label = "ctxScale",
                                    )
                                    val contentColor =
                                        when {
                                            item.danger -> palette.red
                                            item.accent -> palette.accent
                                            else -> palette.textPrimary
                                        }
                                    Row(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .onGloballyPositioned { coords ->
                                                    itemBounds[item.action] = coords.boundsInRoot()
                                                }
                                                .graphicsLayer {
                                                    scaleX = itemScale
                                                    scaleY = itemScale
                                                }
                                                .clickable {
                                                    executeMenuAction(target, item.action)
                                                    closeContextMenu()
                                                }
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = item.icon,
                                            contentDescription = null,
                                            tint = contentColor,
                                            modifier = Modifier.size(19.dp),
                                        )
                                        Text(
                                            text = item.label,
                                            color = contentColor,
                                            fontSize = 14.sp,
                                            fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 9. Confirmation Dialog for Clear History & Delete Chat
        confirmRequest?.let { req ->
            val isDelete = req.kind == HomeConfirmKind.DELETE_CHAT
            AlertDialog(
                onDismissRequest = { confirmRequest = null },
                containerColor = palette.surface,
                title = {
                    Text(
                        text =
                            if (isDelete) {
                                t("حذف المحادثة", "Delete chat")
                            } else {
                                t("مسح سجل الرسائل", "Clear message history")
                            },
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text =
                            if (isDelete) {
                                t(
                                    "سيتم حذف المحادثة نهائياً من جهازك.",
                                    "This chat will be permanently deleted from your device.",
                                )
                            } else {
                                t(
                                    "سيتم حذف جميع الرسائل في هذه المحادثة من قاعدة البيانات المحلية.",
                                    "All messages in this chat will be deleted from your local database.",
                                )
                            },
                        color = palette.textSecondary,
                        fontSize = 13.5.sp,
                    )
                },
                dismissButton = {
                    TextButton(onClick = { confirmRequest = null }) {
                        Text(t("إلغاء", "Cancel"), color = palette.textSecondary)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (isDelete) {
                                onDeleteConversation(req.conv.id)
                                toast(t("تم حذف المحادثة", "Chat deleted"))
                            } else {
                                onClearMessages(req.conv.id)
                                toast(t("تم مسح سجل الرسائل", "Message history cleared"))
                            }
                            confirmRequest = null
                        },
                    ) {
                        Text(
                            text = if (isDelete) t("حذف", "Delete") else t("مسح", "Clear"),
                            color = palette.red,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun GlassCapsuleContainer(
    palette: HomePalette,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    useSurface2WhenFlat: Boolean = false,
    transparentWhenFlat: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (palette.isLiquidGlass) {
        Box(
            modifier =
                modifier
                    .clip(shape)
                    .background(palette.glassCapsuleBrush())
                    .border(BorderStroke(1.dp, palette.glassBorderBrush()), shape),
        ) {
            content()
        }
    } else {
        val bg =
            when {
                transparentWhenFlat -> Color.Transparent
                useSurface2WhenFlat -> palette.surface2
                else -> Color.Transparent
            }
        Box(
            modifier =
                modifier
                    .clip(shape)
                    .background(bg),
        ) {
            content()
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.68f),
        label = "headerIconScale",
    )

    Box(
        modifier =
            Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        GlassCapsuleContainer(
            palette = palette,
            shape = CircleShape,
            modifier =
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    ),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = palette.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (badgeCount > 0) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.red)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    active: Boolean,
    palette: HomePalette,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "filterScale",
    )

    val bg =
        when {
            active -> palette.activeTabBg
            palette.isLiquidGlass -> palette.pillBackground
            else -> palette.surface2
        }
    val border =
        when {
            active && palette.isLiquidGlass -> BorderStroke(1.dp, Color.White.copy(alpha = 0.34f))
            palette.isLiquidGlass -> BorderStroke(1.dp, palette.pillBorder)
            else -> null
        }

    Surface(
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = border,
        modifier =
            Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(999.dp))
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ),
    ) {
        Text(
            text = label,
            color = if (active) palette.activeTabText else palette.textSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ConversationRowItem(
    conv: HomeConversationRow,
    isActive: Boolean,
    palette: HomePalette,
    emojiFont: FontFamily?,
    isEnglish: Boolean,
    onClick: () -> Unit,
    onLongPressStart: (Offset) -> Unit,
    onLongPressMove: (Offset) -> Unit,
    onLongPressEnd: () -> Unit,
    onLongPressCancel: () -> Unit,
) {
    val coordsHolder = remember { LayoutCoordsHolder() }
    val isComm = conv.isCommunity || conv.isRoom || conv.id == "nearby"
    val displayName = HomeConversationLogic.displayTitleFor(conv, isEnglish)
    val showBadge =
        HomeConversationLogic.shouldShowUnreadBadge(
            unread = conv.unread,
            muted = conv.muted,
            lastMessageFromMe = conv.lastMessageFromMe,
        )

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .onPlaced { coords ->
                    coordsHolder.coords = coords
                }
                .clip(RoundedCornerShape(14.dp))
                .pointerInput(conv.id) {
                    val touchSlop = viewConfiguration.touchSlop
                    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        var longPressed = false
                        var movedBeyondSlop = false
                        var liftedEarly = false
                        var currentPos = down.position

                        val timedOut =
                            withTimeoutOrNull(longPressTimeout) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    currentPos = change.position
                                    if (!change.pressed) {
                                        liftedEarly = true
                                        break
                                    }
                                    if (abs(change.position.x - down.position.x) > touchSlop ||
                                        abs(change.position.y - down.position.y) > touchSlop
                                    ) {
                                        movedBeyondSlop = true
                                        break
                                    }
                                }
                                false
                            } ?: true

                        if (liftedEarly && !movedBeyondSlop) {
                            onClick()
                        } else if (timedOut && !movedBeyondSlop) {
                            longPressed = true
                            val origin = coordsHolder.coords?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
                            onLongPressStart(origin + currentPos)
                            var finished = false
                            while (!finished) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null) {
                                    onLongPressCancel()
                                    finished = true
                                } else if (!change.pressed) {
                                    change.consume()
                                    onLongPressEnd()
                                    finished = true
                                } else {
                                    change.consume()
                                    val moveOrigin = coordsHolder.coords?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
                                    onLongPressMove(moveOrigin + change.position)
                                }
                            }
                        }
                        if (!longPressed && movedBeyondSlop) {
                            // Let LazyColumn handle normal vertical scrolling
                        }
                    }
                },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box {
                HomeAvatar(
                    name = displayName,
                    avatarDataUrl = conv.avatar,
                    size = 48.dp,
                    palette = palette,
                    isCommunity = isComm,
                    cosmeticFrame = if (isComm || conv.isGroup) "none" else conv.cosmeticFrame,
                )
                if (conv.online) {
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
                        if (conv.pinned) {
                            Icon(
                                imageVector = Icons.Outlined.PushPin,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        val styledTitle = remember(displayName, emojiFont) { AppEmojiFont.styleEmojis(displayName, emojiFont) }
                        Text(
                            text = styledTitle,
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (conv.devBadge && !isComm && !conv.isGroup) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = palette.gold,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        if (conv.verified && !isComm && !conv.isGroup) {
                            UserVerifiedBadgeIcon(size = 17.dp)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    val formattedTime =
                        remember(conv.lastMessageTs, isEnglish) {
                            HomeConversationLogic.formatTimestamp(conv.lastMessageTs, isEnglish = isEnglish)
                        }
                    Text(
                        text = formattedTime,
                        color = if (showBadge) palette.accent else palette.textTertiary,
                        fontSize = 11.5.sp,
                        fontWeight = if (showBadge) FontWeight.SemiBold else FontWeight.Normal,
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
                        if (conv.muted) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = palette.textTertiary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        if (conv.lastMessageFromMe) {
                            when (conv.lastMessageTick) {
                                HomeMessageTick.READ ->
                                    Icon(
                                        imageVector = Icons.Outlined.DoneAll,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                HomeMessageTick.DELIVERED ->
                                    Icon(
                                        imageVector = Icons.Outlined.DoneAll,
                                        contentDescription = null,
                                        tint = palette.textTertiary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                HomeMessageTick.SENT ->
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = palette.textTertiary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                HomeMessageTick.PENDING ->
                                    Icon(
                                        imageVector = Icons.Outlined.Schedule,
                                        contentDescription = null,
                                        tint = palette.textTertiary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                HomeMessageTick.FAILED ->
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = palette.red,
                                        modifier = Modifier.size(14.dp),
                                    )
                                HomeMessageTick.NONE -> Unit
                            }
                        }

                        val previewText =
                            if (conv.lastMessagePreview.isBlank()) {
                                if (isEnglish) "No messages yet" else "لا توجد رسائل بعد"
                            } else {
                                buildString {
                                    if (conv.lastMessageFromMe) {
                                        append(if (isEnglish) "You: " else "أنت: ")
                                    }
                                    if (conv.lastMessageIsTiny) {
                                        append("⤓ ")
                                    }
                                    append(conv.lastMessagePreview)
                                }
                            }

                        val styledPreview = remember(previewText, emojiFont) { AppEmojiFont.styleEmojis(previewText, emojiFont) }
                        Text(
                            text = styledPreview,
                            color = palette.textSecondary,
                            fontSize = if (conv.lastMessageIsTiny) 11.5.sp else 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (showBadge) {
                        Spacer(Modifier.width(8.dp))
                        UnreadPill(count = conv.unread, palette = palette)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnreadPill(
    count: Int,
    palette: HomePalette,
) {
    Box(
        modifier =
            Modifier
                .widthIn(min = 20.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.accent)
                .padding(horizontal = 6.dp, vertical = 2.dp),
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

private fun cosmeticFrameBrush(frame: String): Brush? =
    when (frame) {
        "neon_blue" -> Brush.linearGradient(listOf(Color(0xFF00D4FF), Color(0xFF0A84FF), Color(0xFF38BDF8)))
        "royal_gold" -> Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B), Color(0xFFB45309)))
        "aurora" -> Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF38BDF8), Color(0xFFA78BFA)))
        "crimson_pulse" -> Brush.linearGradient(listOf(Color(0xFFFB7185), Color(0xFFEF4444), Color(0xFFBE123C)))
        "cyber_rgb" -> Brush.linearGradient(listOf(Color(0xFF22D3EE), Color(0xFFA855F7), Color(0xFFF43F5E)))
        "emerald_ring" -> Brush.linearGradient(listOf(Color(0xFF6EE7B7), Color(0xFF10B981), Color(0xFF047857)))
        "plasma_violet" -> Brush.linearGradient(listOf(Color(0xFFC084FC), Color(0xFF8B5CF6), Color(0xFFEC4899)))
        else -> null
    }

@Composable
private fun HomeAvatar(
    name: String,
    avatarDataUrl: String?,
    size: Dp,
    palette: HomePalette,
    isCommunity: Boolean = false,
    cosmeticFrame: String = "none",
) {
    val frameBrush = if (!isCommunity) cosmeticFrameBrush(cosmeticFrame) else null
    val outerModifier =
        if (frameBrush != null) {
            Modifier
                .size(size + 4.dp)
                .clip(CircleShape)
                .background(frameBrush)
                .padding(2.dp)
        } else {
            Modifier.size(size)
        }

    Box(
        modifier = outerModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (isCommunity) {
            Box(
                modifier =
                    Modifier
                        .size(size)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF0EA5E9), Color(0xFF6366F1)),
                            ),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Groups,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f),
                )
            }
        } else {
            val cachedBitmap = remember(avatarDataUrl) { avatarDataUrl?.let { HomeAvatarCache.get(it) } }
            val bitmap by produceState<ImageBitmap?>(initialValue = cachedBitmap, key1 = avatarDataUrl) {
                val raw = avatarDataUrl
                if (raw.isNullOrBlank()) {
                    value = null
                } else {
                    val hit = HomeAvatarCache.get(raw)
                    if (hit != null) {
                        value = hit
                    } else {
                        val decoded = withContext(Dispatchers.Default) { decodeAvatarDataUrl(raw) }
                        if (decoded != null) HomeAvatarCache.put(raw, decoded)
                        value = decoded
                    }
                }
            }
            val resolvedBitmap = bitmap
            if (resolvedBitmap != null) {
                Image(
                    bitmap = resolvedBitmap,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .size(size)
                            .clip(CircleShape),
                )
            } else {
                val hue = ((name.hashCode() and 0x7FFFFFFF) % 6)
                val gradientColors =
                    when (hue) {
                        0 -> listOf(Color(0xFF0A84FF), Color(0xFF0051B5))
                        1 -> listOf(Color(0xFF0EA5E9), Color(0xFF6366F1))
                        2 -> listOf(Color(0xFF10B981), Color(0xFF047857))
                        3 -> listOf(Color(0xFF8B5CF6), Color(0xFF4F46E5))
                        4 -> listOf(Color(0xFFEC4899), Color(0xFFBE185D))
                        else -> listOf(Color(0xFF389BFF), Color(0xFF1D4ED8))
                    }
                Box(
                    modifier =
                        Modifier
                            .size(size)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(gradientColors)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = HomeConversationLogic.initialsOf(name),
                        color = Color.White,
                        fontSize = (size.value * 0.36f).sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private fun decodeAvatarDataUrl(raw: String?): ImageBitmap? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val payload = if (raw.contains(",")) raw.substringAfter(",") else raw
        val bytes = Base64.decode(payload, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

private val USER_VERIFIED_BLUE = Color(0xFF1D9BF0)
private val USER_VERIFIED_GLOW_INNER = Color(0xFF38BDF8)

/**
 * Slightly enlarged blue verification badge with a subtle, soft luminous halo.
 * Uses drawBehind radialGradient (zero animation/blur jank in LazyColumn).
 */
@Composable
private fun UserVerifiedBadgeIcon(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(size)
                .drawBehind {
                    val glowRadius = this.size.maxDimension * 0.80f
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colorStops =
                                    arrayOf(
                                        0.0f to USER_VERIFIED_GLOW_INNER.copy(alpha = 0.36f),
                                        0.52f to USER_VERIFIED_BLUE.copy(alpha = 0.16f),
                                        1.0f to Color.Transparent,
                                    ),
                                center = center,
                                radius = glowRadius,
                            ),
                        radius = glowRadius,
                        center = center,
                    )
                    // Pure white backing behind the checkmark cutout so it stays crisp on dark/AMOLED/glass
                    drawCircle(
                        color = Color.White,
                        radius = this.size.minDimension * 0.28f,
                        center = center,
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Verified,
            contentDescription = null,
            tint = USER_VERIFIED_BLUE,
            modifier = Modifier.size(size),
        )
    }
}
