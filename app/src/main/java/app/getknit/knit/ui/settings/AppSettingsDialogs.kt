package app.getknit.knit.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.getknit.knit.BuildConfig
import app.getknit.knit.data.settings.AppUiPrefs
import app.getknit.knit.ui.theme.AppLocaleManager
import app.getknit.knit.update.P2pUpdateState
import app.getknit.knit.update.P2pUpdateTransportKind
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
internal fun AppLanguageDialog(
    currentLang: String,
    isEn: Boolean,
    palette: AppSettingsPalette,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBackground,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (isEn) "App Language" else "لغة التطبيق",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LanguageOptionRow(
                    title = "العربية",
                    subtitle = "Arabic (RTL)",
                    selected = currentLang == AppLocaleManager.LANG_AR,
                    palette = palette,
                    onClick = {
                        onSelect(AppLocaleManager.LANG_AR)
                        onDismiss()
                    },
                )
                LanguageOptionRow(
                    title = "English",
                    subtitle = "الإنجليزية (LTR)",
                    selected = currentLang == AppLocaleManager.LANG_EN,
                    palette = palette,
                    onClick = {
                        onSelect(AppLocaleManager.LANG_EN)
                        onDismiss()
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isEn) "Close" else "إغلاق",
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

@Composable
private fun LanguageOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    palette: AppSettingsPalette,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) palette.accentContainer else palette.surface2,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) palette.accent else palette.cardBorder),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = title,
                    color = if (selected) palette.accent else palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                )
            }
            if (selected) {
                Box(
                    modifier =
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(palette.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun TinyTextCustomDialog(
    tinyScale: Int,
    tinyOpacity: Int,
    isEn: Boolean,
    palette: AppSettingsPalette,
    onScaleChange: (Int) -> Unit,
    onOpacityChange: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Matches index.html quadratic scale (14 * (s/100)^2) with readable floor for Compose text rendering
    val previewSp = (14f * (tinyScale / 100f).pow(2)).coerceAtLeast(1.5f)
    val previewAlpha = (0.06f + 0.94f * (tinyOpacity / 100f)).coerceIn(0.06f, 1f)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBackground,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (isEn) "Customize Tiny Text" else "تخصيص الرسائل المصغرة",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isEn) "Tiny Text Size" else "حجم الرسالة المصغرة",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "$tinyScale",
                        color = palette.accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Slider(
                    value = tinyScale.toFloat(),
                    onValueChange = { onScaleChange(it.roundToInt()) },
                    valueRange = AppUiPrefs.MIN_TINY_SCALE.toFloat()..AppUiPrefs.MAX_TINY_SCALE.toFloat(),
                    colors =
                        SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.surface3,
                        ),
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isEn) "Tiny Message Opacity" else "شفافية الرسالة المصغرة",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "$tinyOpacity%",
                        color = palette.accent,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Slider(
                    value = tinyOpacity.toFloat(),
                    onValueChange = { onOpacityChange(it.roundToInt()) },
                    valueRange = AppUiPrefs.MIN_TINY_OPACITY.toFloat()..AppUiPrefs.MAX_TINY_OPACITY.toFloat(),
                    colors =
                        SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.surface3,
                        ),
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Live preview box
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surface2)
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isEn) "Sample tiny message preview" else "معاينة نص الرسالة المصغّرة",
                        color = palette.textPrimary,
                        fontSize = previewSp.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.alpha(previewAlpha),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onReset) {
                Text(
                    text = if (isEn) "Reset" else "إعادة ضبط",
                    color = palette.textSecondary,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(text = if (isEn) "Done" else "تم", fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
internal fun P2pUpdateStatusDialog(
    state: P2pUpdateState,
    autoDownloadEnabled: Boolean,
    isEn: Boolean,
    palette: AppSettingsPalette,
    onDismiss: () -> Unit,
) {
    val missingChunks = (state.totalChunks - state.verifiedChunks).coerceAtLeast(0)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBackground,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (isEn) "P2P Update Status" else "حالة توزيع التحديثات P2P",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusMetricRow(
                    label = if (isEn) "Installed Version" else "الإصدار المثبّت",
                    value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    palette = palette,
                )
                StatusMetricRow(
                    label = if (isEn) "Auto-download" else "التنزيل التلقائي",
                    value = if (autoDownloadEnabled) (if (isEn) "Enabled" else "مفعّل") else (if (isEn) "Disabled" else "معطّل"),
                    palette = palette,
                )
                StatusMetricRow(
                    label = if (isEn) "Phase" else "الحالة الحالية",
                    value = state.phase.name,
                    palette = palette,
                )
                val transportLabel =
                    when (state.activeTransport) {
                        P2pUpdateTransportKind.SOFTAP_LAN ->
                            if (isEn) "Local Wi-Fi / Hotspot (Fast)" else "واي فاي محلي / نقطة اتصال (سريع)"
                        P2pUpdateTransportKind.WIFI_DIRECT ->
                            if (isEn) "Wi-Fi Direct (Fast)" else "Wi-Fi Direct (سريع)"
                        P2pUpdateTransportKind.MESH_BLUETOOTH ->
                            if (isEn) "Bluetooth (Checking Wi-Fi)" else "بلوتوث (يبحث عن شبكة أسرع)"
                        P2pUpdateTransportKind.NONE -> "—"
                    }
                StatusMetricRow(
                    label = if (isEn) "Transport" else "وسيلة النقل",
                    value = transportLabel,
                    palette = palette,
                )
                if (state.targetVersionName.isNotBlank()) {
                    StatusMetricRow(
                        label = if (isEn) "Target Version" else "الإصدار المستهدف",
                        value = "${state.targetVersionName} (${state.targetVersionCode})",
                        palette = palette,
                    )
                }
                StatusMetricRow(
                    label = if (isEn) "Verified Chunks" else "الحزم المتحقّق منها",
                    value = "${state.verifiedChunks} / ${state.totalChunks}",
                    palette = palette,
                )
                if (missingChunks > 0) {
                    StatusMetricRow(
                        label = if (isEn) "Remaining Chunks" else "الحزم المتبقية",
                        value = "$missingChunks",
                        palette = palette,
                    )
                }
                StatusMetricRow(
                    label = if (isEn) "Source Peers" else "الأقران المزوّدون",
                    value = "${state.sourcePeerCount}",
                    palette = palette,
                )
                if (!state.errorCode.isNullOrBlank()) {
                    Text(
                        text = (if (isEn) "Last error: " else "آخر خطأ: ") + state.errorCode,
                        color = palette.red,
                        fontSize = 12.5.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isEn) "Close" else "إغلاق",
                    color = palette.accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

@Composable
private fun StatusMetricRow(
    label: String,
    value: String,
    palette: AppSettingsPalette,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = palette.textSecondary, fontSize = 13.sp)
        Text(text = value, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun DeveloperSecretCodeDialog(
    isEn: Boolean,
    palette: AppSettingsPalette,
    onSubmit: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBackground,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (isEn) "Developer Code" else "رمز المطورين",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text =
                        if (isEn) {
                            "Enter the secret code to unlock local developer settings."
                        } else {
                            "أدخل الرمز السري لفتح إعدادات المطورين المحلية."
                        },
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        errorMsg = null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle =
                        androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            color = palette.textPrimary,
                        ),
                    shape = RoundedCornerShape(12.dp),
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.surface2,
                            unfocusedContainerColor = palette.surface2,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.cardBorder,
                            cursorColor = palette.accent,
                        ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = palette.red,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, palette.cardBorder),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(text = if (isEn) "Cancel" else "إلغاء", color = palette.textPrimary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ok = onSubmit(code.trim())
                    if (ok) {
                        onDismiss()
                    } else {
                        errorMsg = if (isEn) "Invalid developer code" else "الرمز غير صحيح"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(text = if (isEn) "Confirm" else "تأكيد", fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
internal fun SignOutConfirmDialog(
    isEn: Boolean,
    palette: AppSettingsPalette,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBackground,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (isEn) "Sign Out & Erase All Data?" else "تسجيل الخروج ومسح جميع البيانات؟",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text =
                    if (isEn) {
                        "This will permanently erase your local identity, messages, and settings on this device. Make sure you have a backup first."
                    } else {
                        "سيتم مسح هويتك المحلية وجميع الرسائل والإعدادات على هذا الجهاز نهائياً. تأكد من أخذ نسخة احتياطية أولاً."
                    },
                color = palette.textSecondary,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = if (isEn) "Cancel" else "إلغاء",
                    color = palette.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.red, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    text = if (isEn) "Erase & Sign Out" else "مسح وتسجيل الخروج",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}

/**
 * Safely decodes and downscales a picked wallpaper URI (max 1920px longest side, JPEG 88%)
 * so large camera images never OOM or exceed [AppUiPrefsStore]'s 10 MB cap.
 */
internal fun decodeDownscaledWallpaperJpeg(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = 1920,
): ByteArray? =
    runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return@runCatching null

        var sampleSize = 1
        while (max(origW / sampleSize, origH / sampleSize) > maxDimensionPx * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded =
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

        val longest = max(decoded.width, decoded.height)
        val finalBitmap =
            if (longest > maxDimensionPx) {
                val ratio = maxDimensionPx.toFloat() / longest.toFloat()
                val targetW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                val targetH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

        try {
            ByteArrayOutputStream().use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)) return@runCatching null
                out.toByteArray()
            }
        } finally {
            finalBitmap.recycle()
        }
    }.getOrNull()
