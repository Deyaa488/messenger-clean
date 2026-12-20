package app.getknit.knit.ui.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.ui.theme.AppEmojiFont
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ChatImageViewerState(
    val messageId: String,
    val imageSource: String,
    val isViewOnce: Boolean = false,
    val devUnlocked: Boolean = false,
)

data class ChatForwardTarget(
    val conversationId: String,
    val title: String,
    val subtitle: String = "",
    val avatarData: String? = null,
    val isVerified: Boolean = false,
    val isGroup: Boolean = false,
    val isCommunity: Boolean = false,
)

data class DevBubblePreset(
    val token: String?,
    val labelAr: String,
    val labelEn: String,
    val darkText: Boolean = false,
)

val DEV_BUBBLE_PRESETS: List<DevBubblePreset> =
    listOf(
        DevBubblePreset(null, "الافتراضي", "Default"),
        DevBubblePreset("FX:grad_sunset", "غروب", "Sunset"),
        DevBubblePreset("FX:grad_ocean", "محيط", "Ocean"),
        DevBubblePreset("FX:grad_aurora", "شفق", "Aurora"),
        DevBubblePreset("FX:grad_gold", "ذهبي", "Gold", darkText = true),
        DevBubblePreset("FX:grad_cyber", "سايبر", "Cyber"),
        DevBubblePreset("FX:wave_mint", "نعناع", "Mint Wave"),
        DevBubblePreset("FX:wave_rose", "وردي", "Rose Wave"),
        DevBubblePreset("FX:wave_indigo", "نيلي", "Indigo Wave"),
        DevBubblePreset("FX:glass_prism", "منشور زجاجي", "Glass Prism"),
        DevBubblePreset("FX:pulse_ember", "جمرة", "Ember Pulse"),
        DevBubblePreset("#10B981", "زمردي", "Emerald"),
        DevBubblePreset("#8B5CF6", "بنفسجي", "Violet"),
        DevBubblePreset("#EC4899", "فوشيا", "Pink"),
        DevBubblePreset("#F59E0B", "كهرماني", "Amber"),
        DevBubblePreset("#1E293B", "ليلي", "Midnight"),
    )

@Composable
private fun rememberOverlayBitmap(source: String?): Bitmap? {
    val clean = source?.trim().orEmpty()
    val state by produceState<Bitmap?>(initialValue = null, key1 = clean) {
        if (clean.isEmpty()) {
            value = null
            return@produceState
        }
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                    when {
                        clean.startsWith("data:image", ignoreCase = true) -> {
                            val idx = clean.indexOf("base64,")
                            if (idx >= 0) {
                                val bytes = Base64.decode(clean.substring(idx + 7), Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            } else {
                                null
                            }
                        }
                        clean.startsWith("file://") -> BitmapFactory.decodeFile(clean.removePrefix("file://"))
                        File(clean).exists() -> BitmapFactory.decodeFile(clean)
                        else -> null
                    }
                }.getOrNull()
            }
    }
    return state
}

/**
 * Fullscreen Image & View-Once Viewer mirroring `#imageViewer` in `index.html`:
 * - Pinch-to-zoom (1x..5x), pan when zoomed, double-tap zoom toggle (1x <-> 2.5x).
 * - Top bar with Close (`X`) and live zoom reset pill (`1:1` / `2.4×`).
 * - Bottom floating bar with Save and Reply actions (hidden in View-Once mode,
 *   showing privacy notice and optional Dev Download button).
 */
@Composable
fun ChatImageViewerOverlay(
    viewer: ChatImageViewerState?,
    palette: ChatPalette,
    isEnglish: Boolean,
    onClose: () -> Unit,
    onSave: (messageId: String) -> Unit,
    onReply: (messageId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = viewer != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier.fillMaxSize(),
    ) {
        val active = viewer ?: return@AnimatedVisibility
        val bitmap = rememberOverlayBitmap(active.imageSource)
        var scale by remember(active.messageId) { mutableFloatStateOf(1f) }
        var offsetX by remember(active.messageId) { mutableFloatStateOf(0f) }
        var offsetY by remember(active.messageId) { mutableFloatStateOf(0f) }

        LaunchedEffect(active.messageId) {
            scale = 1f
            offsetX = 0f
            offsetY = 0f
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(0xF5000000))
                    .pointerInput(active.messageId) {
                        detectTapGestures(
                            onTap = {
                                if (scale <= 1.05f) onClose()
                            },
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    scale = 2.5f
                                }
                            },
                        )
                    },
        ) {
            // Zoomable image stage
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .pointerInput(active.messageId) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = nextScale
                                if (nextScale > 1.02f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        },
                contentAlignment = Alignment.Center,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offsetX
                                    translationY = offsetY
                                },
                    )
                } else {
                    Text(
                        text = if (isEnglish) "Loading image..." else "جاري تحميل الصورة...",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 14.sp,
                    )
                }
            }

            // Top bar: Close + Zoom reset pill (+ View Once indicator)
            Row(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x88141820))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = if (isEnglish) "Close" else "إغلاق",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (active.isViewOnce) {
                    Row(
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .background(Color(0xAA0A84FF))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VisibilityOff,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isEnglish) "View once" else "عرض لمرة واحدة",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(Color(0x88141820))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (scale > 1.05f) String.format(Locale.US, "%.1f×", scale) else "1:1",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Bottom action bar: Save + Reply (or Dev Download on View Once)
            Row(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!active.isViewOnce) {
                    ViewerActionPill(
                        label = if (isEnglish) "Save" else "حفظ",
                        icon = Icons.Outlined.Download,
                        palette = palette,
                        onClick = { onSave(active.messageId) },
                    )
                    ViewerActionPill(
                        label = if (isEnglish) "Reply" else "رد",
                        icon = Icons.AutoMirrored.Outlined.Reply,
                        palette = palette,
                        onClick = {
                            onClose()
                            onReply(active.messageId)
                        },
                    )
                } else if (active.devUnlocked) {
                    ViewerActionPill(
                        label = if (isEnglish) "Download (Dev)" else "تحميل (مطور)",
                        icon = Icons.Outlined.Download,
                        palette = palette,
                        onClick = { onSave(active.messageId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: ChatPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .clip(CircleShape)
                .then(
                    if (palette.isLiquidGlass) {
                        Modifier
                            .background(Color(0x99162032))
                            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)), CircleShape)
                    } else {
                        Modifier
                            .background(Color(0xB3181C24))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    },
                )
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Forward Message Modal mirroring `#forwardModal` in `index.html`:
 * - Searchable contact/chat list with Apple Color Emoji names and glowing verified badges.
 */
@Composable
fun ChatForwardModal(
    message: ChatMessageItem?,
    targets: List<ChatForwardTarget>,
    palette: ChatPalette,
    emojiFont: FontFamily?,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onSelectTarget: (messageId: String, targetConversationId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.94f),
        exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.95f),
        modifier = modifier.fillMaxSize(),
    ) {
        val activeMsg = message ?: return@AnimatedVisibility
        var query by remember(activeMsg.id) { mutableStateOf("") }
        val filtered =
            remember(targets, query) {
                val q = query.trim().lowercase()
                if (q.isEmpty()) targets
                else targets.filter { it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q) }
            }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(0x88000000))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 18.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            val shape = RoundedCornerShape(22.dp)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .heightIn(max = 520.dp)
                        .clip(shape)
                        .background(if (palette.isLiquidGlass) palette.headerBackground else palette.surface)
                        .border(1.dp, palette.divider, shape)
                        .clickable(enabled = false) {},
            ) {
                // Header
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isEnglish) "Forward message" else "توجيه الرسالة",
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(
                        modifier =
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Search input
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 10.dp)
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(palette.surface2)
                            .border(1.dp, palette.divider, CircleShape)
                            .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (query.isEmpty()) {
                                Text(
                                    text = if (isEnglish) "Search chats..." else "ابحث عن محادثة...",
                                    color = palette.textSecondary,
                                    fontSize = 13.5.sp,
                                )
                            }
                            inner()
                        },
                    )
                }

                HorizontalDivider(color = palette.divider)

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isEnglish) "No matching chats" else "لا توجد محادثات مطابقة",
                            color = palette.textSecondary,
                            fontSize = 13.5.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        contentPadding = PaddingValues(vertical = 6.dp),
                    ) {
                        items(filtered, key = { it.conversationId }) { target ->
                            val styledTitle = remember(target.title, emojiFont) { AppEmojiFont.styleEmojis(target.title, emojiFont) }
                            val initials = remember(target.title) { target.title.trim().take(2).uppercase() }
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onSelectTarget(activeMsg.id, target.conversationId)
                                            onDismiss()
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = initials,
                                        color = palette.accent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = styledTitle,
                                            color = palette.textPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (target.isVerified) {
                                            ChatVerifiedBadgeIcon(size = 16.dp)
                                        }
                                    }
                                    if (target.subtitle.isNotBlank()) {
                                        Text(
                                            text = target.subtitle,
                                            color = palette.textSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Developer Bubble Color/Gradient Picker Sheet mirroring `#devBubbleColorSheet` in `index.html`.
 */
@Composable
fun ChatDevBubbleColorSheet(
    visible: Boolean,
    selectedToken: String?,
    palette: ChatPalette,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onSelectToken: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + scaleIn(tween(180), initialScale = 0.94f),
        exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.95f),
        modifier = modifier.fillMaxSize(),
    ) {
        val activePreset = remember(selectedToken) { DEV_BUBBLE_PRESETS.firstOrNull { it.token == selectedToken } ?: DEV_BUBBLE_PRESETS.first() }
        val previewBrush = remember(selectedToken) { resolveDevBubbleBrush(selectedToken) }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color(0x88000000))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val shape = RoundedCornerShape(22.dp)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 440.dp)
                        .navigationBarsPadding()
                        .clip(shape)
                        .background(if (palette.isLiquidGlass) palette.headerBackground else palette.surface)
                        .border(1.dp, palette.divider, shape)
                        .clickable(enabled = false) {}
                        .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isEnglish) "Bubble style" else "مظهر الفقاعة",
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(
                        modifier =
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Live Bubble Preview
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.chatBackground)
                            .padding(14.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp))
                                .background(previewBrush ?: palette.sentBubbleBrush())
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = if (isEnglish) "Hi! This is how your message looks" else "مرحباً! هكذا ستظهر رسالتك",
                            color = if (activePreset.darkText) Color(0xFF111827) else Color.White,
                            fontSize = 14.sp,
                            fontWeight = if (activePreset.darkText) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }

                // 4-column swatch grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(DEV_BUBBLE_PRESETS, key = { it.token ?: "default" }) { preset ->
                        val isPicked = preset.token == selectedToken
                        val brush = remember(preset.token) { resolveDevBubbleBrush(preset.token) }
                        Column(
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isPicked) palette.accent.copy(alpha = 0.14f) else palette.surface2)
                                    .border(
                                        1.5.dp,
                                        if (isPicked) palette.accent else palette.divider,
                                        RoundedCornerShape(12.dp),
                                    )
                                    .clickable {
                                        onSelectToken(preset.token)
                                        onDismiss()
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(brush ?: palette.sentBubbleBrush())
                                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isPicked) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = if (preset.darkText) Color(0xFF111827) else Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (isEnglish) preset.labelEn else preset.labelAr,
                                color = palette.textPrimary,
                                fontSize = 10.5.sp,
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
}

/**
 * Privacy Shield Overlay mirroring `#privacyOverlay` in `index.html`.
 */
@Composable
fun ChatPrivacyShieldOverlay(
    visible: Boolean,
    palette: ChatPalette,
    isEnglish: Boolean,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(palette.chatBackground.copy(alpha = 0.96f))
                    .clickable(onClick = onReveal),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    text = if (isEnglish) "Chat hidden for privacy" else "تم إخفاء الدردشة للخصوصية",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (isEnglish) "Tap anywhere to reveal" else "اضغط في أي مكان للإظهار",
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                )
            }
        }
    }
}
