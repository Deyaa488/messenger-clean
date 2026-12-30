package app.getknit.knit.ui.mediaeditor

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.data.ImageQualityPreset
import app.getknit.knit.ui.theme.AppEmojiFont
import app.getknit.knit.ui.theme.EmojiVisualTransformation
import app.getknit.knit.ui.theme.rememberAppEmojiFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val EditorBg = Color(0xFF000000)
private val EditorSurface = Color(0xFF121826)
private val EditorBarScrim = Color(0xCC060910)
private val WavonBlue = Color(0xFF389BFF)
private val WavonBlueContainer = Color(0xFF0A3366)
private val ViewOnceAmber = Color(0xFFFACC15)

/**
 * Full-screen native Jetpack Compose Photo & Media Editor.
 *
 * Key capabilities:
 * - Full-image edge-to-edge fit (`ContentScale.Fit`) so tall mobile screenshots never clip.
 * - Two-finger pinch-to-zoom (up to 5x) and pan on the image canvas + double-tap reset.
 * - Two-finger pinch-to-scale, rotate, and drag on BOTH Emoji/Sticker and Text overlays.
 * - Free crop with 4 draggable corner handles + reset.
 * - 90-degree rotation, freehand drawing (6 colors + undo), text overlays (5 colors), emoji stickers.
 * - Smart HD toggle: first tap enables HD for the whole batch; tapping on an individual photo overrides it;
 *   long-press toggles HD for all photos at once.
 * - Per-photo View Once toggle and multi-photo thumbnail strip.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaEditorScreen(
    inputs: List<MediaEditorInput>,
    lowQualitySettingEnabled: Boolean,
    isEnglish: Boolean,
    onDismiss: (remainingTokens: List<String>) -> Unit,
    onRemoveToken: (token: String) -> Unit,
    onSendBatch: (List<MediaEditorSendItem>) -> Unit,
) {
    val context = LocalContext.current
    val emojiFont = rememberAppEmojiFontFamily(context)
    val emojiVisualTransform = remember(emojiFont) { EmojiVisualTransformation(emojiFont) }
    val scope = rememberCoroutineScope()
    val stateHolder = remember(inputs) {
        MediaEditorStateHolder(lowQualitySettingEnabled = lowQualitySettingEnabled).apply {
            loadItems(inputs)
        }
    }
    LaunchedEffect(lowQualitySettingEnabled) {
        stateHolder.setLowQualitySettingEnabled(lowQualitySettingEnabled)
    }

    val uiState by stateHolder.uiState.collectAsState()
    val activeItem = uiState.activeItem

    // Cache decoded preview & thumbnail ImageBitmaps keyed by staged token
    val previewBitmaps = remember(inputs) { mutableStateMapOf<String, Bitmap>() }
    val thumbBitmaps = remember(inputs) { mutableStateMapOf<String, ImageBitmap>() }

    // Load thumbnails once in background; mutate Compose SnapshotStateMap on Main
    LaunchedEffect(inputs) {
        for (input in inputs) {
            if (!thumbBitmaps.containsKey(input.token)) {
                val bmp =
                    withContext(Dispatchers.IO) {
                        MediaImageProcessor.loadThumbnailBitmap(context, input.uri, input.inMemoryBytes)
                    }
                if (bmp != null) {
                    thumbBitmaps[input.token] = bmp.asImageBitmap()
                }
            }
        }
    }

    // Load active full preview bitmap lazily
    LaunchedEffect(activeItem?.token) {
        val item = activeItem ?: return@LaunchedEffect
        if (!previewBitmaps.containsKey(item.token)) {
            val loaded =
                withContext(Dispatchers.IO) {
                    MediaImageProcessor.loadPreviewBitmap(context, item.uri, item.inMemoryBytes)
                }
            if (loaded != null) {
                previewBitmaps[item.token] = loaded
            }
        }
    }

    // Canvas zoom & pan state (reset when switching photos or rotating)
    var canvasScale by remember(activeItem?.token, activeItem?.rotationSteps) { mutableFloatStateOf(1f) }
    var canvasOffset by remember(activeItem?.token, activeItem?.rotationSteps) { mutableStateOf(Offset.Zero) }
    var textDraft by remember { mutableStateOf("") }

    fun t(
        ar: String,
        en: String,
    ): String = if (isEnglish) en else ar

    fun closeEditor() {
        if (uiState.isSending) return
        onDismiss(uiState.items.map { it.token })
    }

    BackHandler(enabled = true) {
        if (uiState.isSending) return@BackHandler
        if (uiState.activeTool != EditorTool.NONE) {
            stateHolder.selectTool(EditorTool.NONE)
        } else {
            closeEditor()
        }
    }

    val layoutDir = if (isEnglish) LayoutDirection.Ltr else LayoutDirection.Rtl

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(EditorBg)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
        ) {
            // 1. Top Toolbar
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(EditorBarScrim)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { closeEditor() },
                    enabled = !uiState.isSending,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = t("إغلاق", "Close"),
                        tint = Color.White,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // Smart HD Pill Button (tap = batch-first then per-photo override; long-press = toggle all)
                    val isActiveHd = activeItem?.isHd == true
                    Surface(
                        color = if (isActiveHd) WavonBlue else Color(0x33FFFFFF),
                        shape = RoundedCornerShape(999.dp),
                        border =
                            BorderStroke(
                                1.dp,
                                if (isActiveHd) WavonBlue else Color(0x66FFFFFF),
                            ),
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .combinedClickable(
                                    enabled = !uiState.isSending && activeItem != null,
                                    onClick = { stateHolder.onHdButtonClicked() },
                                    onLongClick = { stateHolder.onHdButtonLongPressed() },
                                ),
                    ) {
                        Text(
                            text = "HD",
                            color = if (isActiveHd) Color.Black else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }

                    ToolIconBtn(
                        icon = Icons.Outlined.Crop,
                        label = t("قص", "Crop"),
                        active = uiState.activeTool == EditorTool.CROP,
                        enabled = !uiState.isSending,
                        onClick = {
                            canvasScale = 1f
                            canvasOffset = Offset.Zero
                            stateHolder.selectTool(EditorTool.CROP)
                        },
                    )
                    ToolIconBtn(
                        icon = Icons.Outlined.RotateRight,
                        label = t("تدوير", "Rotate"),
                        active = false,
                        enabled = !uiState.isSending,
                        onClick = { stateHolder.rotateActive90() },
                    )
                    ToolIconBtn(
                        icon = Icons.Outlined.Edit,
                        label = t("رسم", "Draw"),
                        active = uiState.activeTool == EditorTool.DRAW,
                        enabled = !uiState.isSending,
                        onClick = { stateHolder.selectTool(EditorTool.DRAW) },
                    )
                    ToolIconBtn(
                        icon = Icons.Outlined.TextFields,
                        label = t("نص", "Text"),
                        active = uiState.activeTool == EditorTool.TEXT,
                        enabled = !uiState.isSending,
                        onClick = { stateHolder.selectTool(EditorTool.TEXT) },
                    )
                    ToolIconBtn(
                        icon = Icons.Outlined.EmojiEmotions,
                        label = t("إيموجي", "Emoji"),
                        active = uiState.activeTool == EditorTool.EMOJI,
                        enabled = !uiState.isSending,
                        onClick = { stateHolder.selectTool(EditorTool.EMOJI) },
                    )
                }
            }

            // 2. Contextual Tool Subbar
            when (uiState.activeTool) {
                EditorTool.DRAW -> {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(EditorSurface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MediaEditorPalette.DRAW_COLORS.forEach { argb ->
                                ColorDot(
                                    color = Color(argb),
                                    selected = uiState.drawColorArgb == argb,
                                    onClick = { stateHolder.setDrawColor(argb) },
                                )
                            }
                        }
                        Surface(
                            color = Color(0x26FFFFFF),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.clickable { stateHolder.undoLastStroke() },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = t("تراجع", "Undo"),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                EditorTool.CROP -> {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(EditorSurface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = t("اسحب الزوايا لتحديد منطقة القص", "Drag corners to crop"),
                            color = Color(0xFFB0BEC5),
                            fontSize = 12.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = Color(0x26FFFFFF),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable { stateHolder.resetCrop() },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text(t("إعادة", "Reset"), color = Color.White, fontSize = 12.sp)
                                }
                            }
                            Surface(
                                color = WavonBlue,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable { stateHolder.selectTool(EditorTool.NONE) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                    Text(t("تم", "Done"), color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                EditorTool.TEXT -> {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(EditorSurface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x24FFFFFF))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                if (textDraft.isEmpty()) {
                                    Text(
                                        text = t("اكتب نصاً ثم كبّره بإصبعين...", "Type text, then pinch to resize..."),
                                        color = Color(0x99FFFFFF),
                                        fontSize = 13.sp,
                                    )
                                }
                                BasicTextField(
                                    value = textDraft,
                                    onValueChange = { if (it.length <= MediaEditorPalette.MAX_TEXT_LENGTH) textDraft = it },
                                    singleLine = true,
                                    visualTransformation = emojiVisualTransform,
                                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions =
                                        KeyboardActions(
                                            onDone = {
                                                if (textDraft.isNotBlank()) {
                                                    stateHolder.addTextOverlay(textDraft)
                                                    textDraft = ""
                                                }
                                            },
                                        ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Surface(
                                color = WavonBlue,
                                shape = RoundedCornerShape(10.dp),
                                modifier =
                                    Modifier.clickable {
                                        if (textDraft.isNotBlank()) {
                                            stateHolder.addTextOverlay(textDraft)
                                            textDraft = ""
                                        }
                                    },
                            ) {
                                Text(
                                    text = t("إضافة", "Add"),
                                    color = Color.Black,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                            IconButton(
                                onClick = { stateHolder.deleteSelectedOrLastOverlay() },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = t("حذف", "Delete"),
                                    tint = Color(0xFFFF6B6B),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MediaEditorPalette.TEXT_COLORS.forEach { argb ->
                                ColorDot(
                                    color = Color(argb),
                                    selected = uiState.textColorArgb == argb,
                                    onClick = { stateHolder.setTextColor(argb) },
                                )
                            }
                        }
                    }
                }

                EditorTool.EMOJI -> {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(EditorSurface)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MediaEditorPalette.QUICK_EMOJIS.forEach { emoji ->
                                Surface(
                                    color = Color(0x1FFFFFFF),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.clickable { stateHolder.addEmojiOverlay(emoji) },
                                ) {
                                    Text(
                                        text = AppEmojiFont.styleEmojis(emoji, emojiFont),
                                        fontSize = 22.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { stateHolder.deleteSelectedOrLastOverlay() },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = t("حذف المحدد", "Delete selected"),
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                EditorTool.NONE -> Unit
            }

            // 3. Main Interactive Stage (Always LTR coordinate space so image/crop/overlays never mirror in Arabic RTL)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            BoxWithConstraints(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .background(EditorBg),
                contentAlignment = Alignment.Center,
            ) {
                val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val rawBmp = activeItem?.let { previewBitmaps[it.token] }

                if (activeItem == null || rawBmp == null) {
                    CircularProgressIndicator(color = WavonBlue)
                } else {
                    val rotatedBmp =
                        remember(rawBmp, activeItem.normalizedRotationDeg) {
                            rotateForPreview(rawBmp, activeItem.normalizedRotationDeg)
                        }
                    val rotatedImg = remember(rotatedBmp) { rotatedBmp.asImageBitmap() }

                    // Exact aspect-fit rectangle inside the stage (guarantees tall screenshots NEVER clip!)
                    val fitRect =
                        remember(stageW, stageH, rotatedBmp.width, rotatedBmp.height) {
                            computeFitRect(stageW, stageH, rotatedBmp.width.toFloat(), rotatedBmp.height.toFloat())
                        }

                    val density = LocalDensity.current
                    val stageGestureModifier =
                        when (uiState.activeTool) {
                            EditorTool.DRAW ->
                                Modifier.pointerInput(activeItem.token, fitRect, canvasScale, canvasOffset) {
                                    detectDragGestures(
                                        onDragStart = { pos ->
                                            val norm = stagePointToNormalized(pos, fitRect, stageW, stageH, canvasScale, canvasOffset)
                                            stateHolder.startStroke(norm)
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val norm = stagePointToNormalized(change.position, fitRect, stageW, stageH, canvasScale, canvasOffset)
                                            stateHolder.appendStrokePoint(norm)
                                        },
                                    )
                                }

                            EditorTool.CROP ->
                                Modifier

                            else ->
                                Modifier
                                    .pointerInput(activeItem.token) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                canvasScale = 1f
                                                canvasOffset = Offset.Zero
                                            },
                                            onTap = {
                                                stateHolder.selectOverlay(null)
                                            },
                                        )
                                    }
                                    .pointerInput(activeItem.token, stageW, stageH) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            val nextScale = (canvasScale * zoom).coerceIn(1f, 5f)
                                            val maxX = ((nextScale - 1f) * stageW) / 2f
                                            val maxY = ((nextScale - 1f) * stageH) / 2f
                                            val nextOff =
                                                if (nextScale <= 1.01f) {
                                                    Offset.Zero
                                                } else {
                                                    Offset(
                                                        x = (canvasOffset.x + pan.x).coerceIn(-maxX, maxX),
                                                        y = (canvasOffset.y + pan.y).coerceIn(-maxY, maxY),
                                                    )
                                                }
                                            canvasScale = nextScale
                                            canvasOffset = nextOff
                                        }
                                    }
                        }

                    // Zoomable & pannable viewport container
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(stageGestureModifier)
                                .graphicsLayer {
                                    scaleX = canvasScale
                                    scaleY = canvasScale
                                    translationX = canvasOffset.x
                                    translationY = canvasOffset.y
                                },
                    ) {
                        // Image + Strokes + Crop box precisely positioned at fitRect
                        Box(
                            modifier =
                                Modifier
                                    .absoluteOffset { IntOffset(fitRect.left.roundToInt(), fitRect.top.roundToInt()) }
                                    .size(
                                        width = with(density) { fitRect.width.toDp() },
                                        height = with(density) { fitRect.height.toDp() },
                                    ),
                        ) {
                            Image(
                                bitmap = rotatedImg,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )

                            // Strokes + Crop Preview Overlay Canvas
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val minSide = min(size.width, size.height)
                                for (stroke in activeItem.strokes) {
                                    if (stroke.points.isEmpty()) continue
                                    val sw = max(3f, minSide * stroke.widthFraction)
                                    if (stroke.points.size == 1) {
                                        val pt = stroke.points.first()
                                        drawCircle(
                                            color = Color(stroke.colorArgb),
                                            radius = sw / 2f,
                                            center = Offset(pt.x * size.width, pt.y * size.height),
                                        )
                                    } else {
                                        val path = Path()
                                        val first = stroke.points.first()
                                        path.moveTo(first.x * size.width, first.y * size.height)
                                        for (i in 1 until stroke.points.size) {
                                            val pt = stroke.points[i]
                                            path.lineTo(pt.x * size.width, pt.y * size.height)
                                        }
                                        drawPath(
                                            path = path,
                                            color = Color(stroke.colorArgb),
                                            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                        )
                                    }
                                }

                                // Dim outside crop area when cropped or while cropping
                                if (uiState.activeTool == EditorTool.CROP || !activeItem.crop.isFull) {
                                    val c = activeItem.crop.clamped()
                                    val cl = c.left * size.width
                                    val ct = c.top * size.height
                                    val cr = c.right * size.width
                                    val cb = c.bottom * size.height
                                    val scrim = Color(0x99000000)
                                    drawRect(scrim, topLeft = Offset(0f, 0f), size = Size(size.width, ct))
                                    drawRect(scrim, topLeft = Offset(0f, cb), size = Size(size.width, size.height - cb))
                                    drawRect(scrim, topLeft = Offset(0f, ct), size = Size(cl, cb - ct))
                                    drawRect(scrim, topLeft = Offset(cr, ct), size = Size(size.width - cr, cb - ct))

                                    if (uiState.activeTool == EditorTool.CROP) {
                                        drawRect(
                                            color = Color.White,
                                            topLeft = Offset(cl, ct),
                                            size = Size(cr - cl, cb - ct),
                                            style = Stroke(width = 2.dp.toPx()),
                                        )
                                        // 3x3 rule-of-thirds guides
                                        val thirdW = (cr - cl) / 3f
                                        val thirdH = (cb - ct) / 3f
                                        val guideColor = Color(0x80FFFFFF)
                                        for (k in 1..2) {
                                            drawLine(guideColor, Offset(cl + thirdW * k, ct), Offset(cl + thirdW * k, cb), 1.dp.toPx())
                                            drawLine(guideColor, Offset(cl, ct + thirdH * k), Offset(cr, ct + thirdH * k), 1.dp.toPx())
                                        }
                                        // Corner handles
                                        val r = 9.dp.toPx()
                                        listOf(Offset(cl, ct), Offset(cr, ct), Offset(cl, cb), Offset(cr, cb)).forEach { corner ->
                                            drawCircle(WavonBlue, radius = r, center = corner)
                                            drawCircle(Color.White, radius = r * 0.55f, center = corner)
                                        }
                                    }
                                }
                            }

                            // Interactive Emoji & Text Overlays (Two-finger Pinch-to-Scale + Rotate + Single-finger Drag!)
                            val minFitSide = min(fitRect.width, fitRect.height)
                            activeItem.overlays.forEach { overlay ->
                                val latestOverlay by rememberUpdatedState(overlay)
                                val isSelected = uiState.selectedOverlayId == overlay.id
                                val centerX = overlay.x * fitRect.width
                                val centerY = overlay.y * fitRect.height
                                val baseTextSp = with(density) { (max(22f, minFitSide * 0.065f)).toSp() }
                                val baseEmojiSp = with(density) { (max(28f, minFitSide * 0.13f)).toSp() }

                                Box(
                                    modifier =
                                        Modifier
                                            .absoluteOffset {
                                                // Center box around (centerX, centerY) using graphicsLayer alignment
                                                IntOffset(centerX.roundToInt(), centerY.roundToInt())
                                            }
                                            .graphicsLayer {
                                                translationX = -size.width / 2f
                                                translationY = -size.height / 2f
                                                scaleX = overlay.scale
                                                scaleY = overlay.scale
                                                rotationZ = overlay.rotationDeg
                                            }
                                            .then(
                                                if (uiState.activeTool != EditorTool.DRAW && uiState.activeTool != EditorTool.CROP) {
                                                    Modifier
                                                        .pointerInput(overlay.id, fitRect.width, fitRect.height) {
                                                            detectTapGestures(
                                                                onTap = { stateHolder.selectOverlay(overlay.id) },
                                                            )
                                                        }
                                                        .pointerInput(overlay.id, fitRect.width, fitRect.height) {
                                                            detectTransformGestures { _, pan, zoom, rotation ->
                                                                val cur = latestOverlay
                                                                val rad = Math.toRadians(cur.rotationDeg.toDouble())
                                                                val c = cos(rad).toFloat()
                                                                val sn = sin(rad).toFloat()
                                                                val worldDx = (pan.x * c - pan.y * sn) * cur.scale
                                                                val worldDy = (pan.x * sn + pan.y * c) * cur.scale
                                                                stateHolder.transformOverlay(
                                                                    overlayId = overlay.id,
                                                                    dx = worldDx / fitRect.width.coerceAtLeast(1f),
                                                                    dy = worldDy / fitRect.height.coerceAtLeast(1f),
                                                                    scaleFactor = zoom,
                                                                    rotationDeltaDeg = rotation,
                                                                )
                                                            }
                                                        }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .then(
                                                if (isSelected) {
                                                    Modifier
                                                        .border(1.5.dp, WavonBlue, RoundedCornerShape(8.dp))
                                                        .background(Color(0x22389BFF), RoundedCornerShape(8.dp))
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when (overlay) {
                                        is EditorOverlay.EmojiOverlay -> {
                                            Text(
                                                text = AppEmojiFont.styleEmojis(overlay.emoji, emojiFont),
                                                fontSize = baseEmojiSp,
                                                textAlign = TextAlign.Center,
                                            )
                                        }

                                        is EditorOverlay.TextOverlay -> {
                                            Text(
                                                text = AppEmojiFont.styleEmojis(overlay.text, emojiFont),
                                                color = Color(overlay.colorArgb),
                                                fontSize = baseTextSp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                style =
                                                    TextStyle(
                                                        shadow =
                                                            Shadow(
                                                                color = Color(0xCC000000),
                                                                offset = Offset(2f, 2f),
                                                                blurRadius = 6f,
                                                            ),
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }

                            // Crop Corner Drag Layer
                            if (uiState.activeTool == EditorTool.CROP) {
                                CropTouchLayer(
                                    crop = activeItem.crop,
                                    widthPx = fitRect.width,
                                    heightPx = fitRect.height,
                                    onCropChange = { stateHolder.updateCrop(it) },
                                )
                            }
                        }
                    }

                    // Zoom indicator pill when zoomed in
                    if (canvasScale > 1.05f) {
                        Surface(
                            color = Color(0xAA000000),
                            shape = RoundedCornerShape(999.dp),
                            modifier =
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                                    .clickable {
                                        canvasScale = 1f
                                        canvasOffset = Offset.Zero
                                    },
                        ) {
                            Text(
                                text = "${(canvasScale * 100).roundToInt()}% • ${t("إعادة", "Reset")}",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            }

            // 4. Bottom Bar: Multi-Photo Thumbnails + Quality Status + View Once + Send
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(EditorBarScrim)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Compact quality hint chip
                if (activeItem != null) {
                    val activePreset = activeItem.effectiveQualityPreset(uiState.lowQualitySettingEnabled)
                    val qualityHint =
                        when (activePreset) {
                            ImageQualityPreset.HD -> t("وضع HD مفعّل لهذه الصورة", "HD enabled for this photo")
                            ImageQualityPreset.LOW_QUALITY -> t("ضغط سريع (65%) مفعّل من الإعدادات", "Fast 65% compression active from Settings")
                            ImageQualityPreset.STANDARD -> t("ضغط قياسي متوازن (72%)", "Balanced standard compression (72%)")
                        }
                    Text(
                        text = qualityHint,
                        color = if (activePreset == ImageQualityPreset.HD) WavonBlue else Color(0x99FFFFFF),
                        fontSize = 11.5.sp,
                        fontWeight = if (activePreset == ImageQualityPreset.HD) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Multi-photo thumbnails strip
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 4.dp),
                    ) {
                        itemsIndexed(uiState.items, key = { _, it -> it.token }) { idx, item ->
                            val isCurrent = idx == uiState.activeIndex
                            Box(
                                modifier =
                                    Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (isCurrent) 2.dp else 1.dp,
                                            color = if (isCurrent) WavonBlue else Color(0x44FFFFFF),
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .background(EditorSurface)
                                        .clickable(enabled = !uiState.isSending) {
                                            stateHolder.selectItem(idx)
                                        },
                            ) {
                                thumbBitmaps[item.token]?.let { img ->
                                    Image(
                                        bitmap = img,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                if (item.isHd) {
                                    Text(
                                        text = "HD",
                                        color = Color.Black,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier =
                                            Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(2.dp)
                                                .background(WavonBlue, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 3.dp, vertical = 1.dp),
                                    )
                                }
                                if (uiState.items.size > 1) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(2.dp)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xCC000000))
                                                .clickable(enabled = !uiState.isSending) {
                                                    stateHolder.removeItem(idx)?.let { onRemoveToken(it) }
                                                },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = t("إزالة", "Remove"),
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Per-photo View Once toggle ("1")
                    val isViewOnce = activeItem?.viewOnce == true
                    Surface(
                        color = if (isViewOnce) ViewOnceAmber else Color(0x26FFFFFF),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, if (isViewOnce) ViewOnceAmber else Color(0x66FFFFFF)),
                        modifier =
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !uiState.isSending && activeItem != null) {
                                    stateHolder.toggleViewOnceForActive()
                                },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "1",
                                color = if (isViewOnce) Color.Black else Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }

                    // Send Batch Button
                    Surface(
                        color = WavonBlue,
                        shape = CircleShape,
                        modifier =
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = !uiState.isSending && uiState.items.isNotEmpty()) {
                                    stateHolder.setSending(true)
                                    val snapshot = uiState.items
                                    val lowQ = uiState.lowQualitySettingEnabled
                                    scope.launch {
                                        val prepared =
                                            withContext(Dispatchers.Default) {
                                                snapshot.map { item ->
                                                    val preset = item.effectiveQualityPreset(lowQ)
                                                    if (item.hasVisualEdits) {
                                                        val rendered = MediaImageProcessor.renderAndEncode(context, item, preset)
                                                        MediaEditorSendItem(
                                                            token = item.token,
                                                            displayName = item.displayName,
                                                            mime = rendered?.first ?: item.mime,
                                                            viewOnce = item.viewOnce,
                                                            qualityPreset = preset,
                                                            editedBytes = rendered?.second,
                                                        )
                                                    } else {
                                                        MediaEditorSendItem(
                                                            token = item.token,
                                                            displayName = item.displayName,
                                                            mime = item.mime,
                                                            viewOnce = item.viewOnce,
                                                            qualityPreset = preset,
                                                            editedBytes = null,
                                                        )
                                                    }
                                                }
                                            }
                                        onSendBatch(prepared)
                                    }
                                },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (uiState.isSending) {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = t("إرسال", "Send"),
                                    tint = Color.Black,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier =
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (active) WavonBlueContainer else Color.Transparent),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) WavonBlue else Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ColorDot(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) WavonBlue else Color(0x88FFFFFF),
                    shape = CircleShape,
                )
                .clickable(onClick = onClick),
    )
}

@Composable
private fun CropTouchLayer(
    crop: CropRect,
    widthPx: Float,
    heightPx: Float,
    onCropChange: (CropRect) -> Unit,
) {
    var activeHandle by remember { mutableStateOf<String?>(null) }
    var currentCrop by remember { mutableStateOf(crop) }
    LaunchedEffect(crop) { currentCrop = crop }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val c = currentCrop.clamped()
                            val nx = start.x / widthPx.coerceAtLeast(1f)
                            val ny = start.y / heightPx.coerceAtLeast(1f)
                            val corners =
                                listOf(
                                    "LT" to Offset(c.left, c.top),
                                    "RT" to Offset(c.right, c.top),
                                    "LB" to Offset(c.left, c.bottom),
                                    "RB" to Offset(c.right, c.bottom),
                                )
                            val nearest = corners.minByOrNull { hypot(it.second.x - nx, it.second.y - ny) }
                            activeHandle =
                                if (nearest != null && hypot(nearest.second.x - nx, nearest.second.y - ny) < 0.22f) {
                                    nearest.first
                                } else if (nx in c.left..c.right && ny in c.top..c.bottom) {
                                    "MOVE"
                                } else {
                                    null
                                }
                        },
                        onDragEnd = { activeHandle = null },
                        onDragCancel = { activeHandle = null },
                        onDrag = { change, drag ->
                            change.consume()
                            val dx = drag.x / widthPx.coerceAtLeast(1f)
                            val dy = drag.y / heightPx.coerceAtLeast(1f)
                            val c = currentCrop
                            val updated =
                                when (activeHandle) {
                                    "LT" -> c.copy(left = c.left + dx, top = c.top + dy).clamped()
                                    "RT" -> c.copy(right = c.right + dx, top = c.top + dy).clamped()
                                    "LB" -> c.copy(left = c.left + dx, bottom = c.bottom + dy).clamped()
                                    "RB" -> c.copy(right = c.right + dx, bottom = c.bottom + dy).clamped()
                                    "MOVE" -> {
                                        val w = c.width
                                        val h = c.height
                                        val nl = (c.left + dx).coerceIn(0f, 1f - w)
                                        val nt = (c.top + dy).coerceIn(0f, 1f - h)
                                        CropRect(nl, nt, nl + w, nt + h)
                                    }
                                    else -> c
                                }
                            currentCrop = updated
                            onCropChange(updated)
                        },
                    )
                },
    )
}

private fun rotateForPreview(
    source: Bitmap,
    degrees: Int,
): Bitmap {
    val norm = ((degrees % 360) + 360) % 360
    if (norm == 0) return source
    val matrix = Matrix().apply { postRotate(norm.toFloat()) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

private fun computeFitRect(
    stageW: Float,
    stageH: Float,
    imgW: Float,
    imgH: Float,
): Rect {
    if (imgW <= 0f || imgH <= 0f) return Rect(0f, 0f, stageW, stageH)
    val scale = min(stageW / imgW, stageH / imgH)
    val drawW = imgW * scale
    val drawH = imgH * scale
    val left = (stageW - drawW) / 2f
    val top = (stageH - drawH) / 2f
    return Rect(left, top, left + drawW, top + drawH)
}

private fun stagePointToNormalized(
    stagePoint: Offset,
    fitRect: Rect,
    stageW: Float,
    stageH: Float,
    canvasScale: Float,
    canvasOffset: Offset,
): NormalizedPoint {
    val cx = stageW / 2f
    val cy = stageH / 2f
    val unscaledX = ((stagePoint.x - canvasOffset.x - cx) / canvasScale) + cx
    val unscaledY = ((stagePoint.y - canvasOffset.y - cy) / canvasScale) + cy
    val nx = ((unscaledX - fitRect.left) / fitRect.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val ny = ((unscaledY - fitRect.top) / fitRect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return NormalizedPoint(nx, ny)
}
