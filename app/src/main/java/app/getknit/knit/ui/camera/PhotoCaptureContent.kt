package app.getknit.knit.ui.camera

import android.view.Surface as AndroidSurface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview as CameraXPreview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.getknit.knit.R
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Full-screen photo capture, rendered *in place of* the calling chat's content (see
 * [app.getknit.knit.ui.chat.ChatScreen]) — the same in-place-composable shape as
 * [app.getknit.knit.ui.scan.QrScanner], and for the reasons recorded in ADR 015. Hardware probe,
 * `CAMERA` permission and the non-camera states come from [CameraGate].
 *
 * Uses a centered 4:3 viewfinder framing matched to [ImageCapture], tap-to-focus with visual
 * feedback, hardware-gated flash toggle, and refined messaging camera controls.
 *
 * [onCaptured] fires at most once per shot, on the main thread, with the **JPEG bytes**. They are
 * deliberately never written to disk: `AttachmentStore` keeps attachment bytes in the encrypted blob
 * store only, and staging a plaintext photo in `cacheDir` would break that for the window between
 * shutter and ingest (and leave one behind if the process died mid-flight).
 */
@Composable
fun PhotoCapture(
    onCaptured: (ByteArray) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CameraGate(
        noCameraMessage = stringResource(R.string.camera_no_camera),
        deniedMessage = stringResource(R.string.camera_permission_denied),
        onCancel = onCancel,
        modifier = modifier.testTag("screen_camera"),
    ) {
        CaptureFeed(onCaptured = onCaptured, onCancel = onCancel)
    }
}

/** Live 4:3 preview with an [ImageCapture] bound alongside it for as long as this composable is in the tree. */
@Composable
private fun CaptureFeed(
    onCaptured: (ByteArray) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    // rememberUpdatedState so the capture callback — captured once, when the shutter fires — always
    // calls the current lambda rather than a stale one from an earlier recomposition.
    val currentCaptured by rememberUpdatedState(onCaptured)
    val previewView =
        remember {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        }
    val ratio43Selector =
        remember {
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build()
        }
    val imageCapture =
        remember(ratio43Selector) {
            ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setResolutionSelector(ratio43Selector)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .build()
        }
    // Survives rotation so a half-composed selfie doesn't flip back to the rear camera.
    var lensFacing by rememberSaveable { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by rememberSaveable { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var canSwitchLens by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var focusTapToken by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<Int?>(null) }
    var shooting by remember { mutableStateOf(false) }

    LaunchedEffect(flashMode, hasFlashUnit) {
        imageCapture.flashMode = if (hasFlashUnit) flashMode else ImageCapture.FLASH_MODE_OFF
    }

    LaunchedEffect(focusTapToken) {
        if (focusTapToken > 0) {
            delay(1150L)
            focusTapOffset = null
        }
    }

    DisposableEffect(lifecycleOwner, lensFacing) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false

        future.addListener({
            if (disposed) return@addListener
            runCatching {
                val resolved = future.get()
                provider = resolved
                val preview =
                    CameraXPreview.Builder()
                        .setResolutionSelector(ratio43Selector)
                        .build()
                        .apply { surfaceProvider = previewView.surfaceProvider }
                val wanted = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                val selector = if (resolved.hasCamera(wanted)) wanted else otherLens(lensFacing)
                canSwitchLens =
                    resolved.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) &&
                    resolved.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                resolved.unbindAll()
                val camera = resolved.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                boundCamera = camera
                hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                imageCapture.flashMode = if (hasFlashUnit) flashMode else ImageCapture.FLASH_MODE_OFF
            }.onFailure { error = R.string.camera_unavailable }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            boundCamera = null
            runCatching { provider?.unbindAll() }
        }
    }

    error?.let {
        CameraMessage(stringResource(it), onCancel)
        return
    }

    val density = LocalDensity.current

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        // Centered standard 4:3 (portrait 3:4) viewfinder matching ImageCapture framing cleanly.
        // Force physical LTR coordinates so tap-to-focus metering and the focus reticle never mirror in RTL locales (e.g. Arabic).
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        .pointerInput(boundCamera) {
                            detectTapGestures { offset ->
                                val camera = boundCamera ?: return@detectTapGestures
                                focusTapOffset = offset
                                focusTapToken += 1
                                runCatching {
                                    val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                                    val action =
                                        FocusMeteringAction.Builder(
                                            point,
                                            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                                        )
                                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                            .build()
                                    camera.cameraControl.startFocusAndMetering(action)
                                }
                            }
                        },
            ) {
                AndroidView(
                    factory = {
                        previewView.apply {
                            layoutDirection = android.view.View.LAYOUT_DIRECTION_LTR
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                focusTapOffset?.let { tap ->
                    FocusIndicatorRing(
                        offset = tap,
                        ringSizePx = with(density) { 64.dp.toPx() },
                    )
                }
            }
        }

        // Top controls: Close + hardware-gated Flash toggle
        CaptureTopBar(
            hasFlashUnit = hasFlashUnit,
            flashMode = flashMode,
            onCancel = onCancel,
            onCycleFlash = {
                flashMode =
                    when (flashMode) {
                        ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                        ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                        else -> ImageCapture.FLASH_MODE_OFF
                    }
            },
        )

        // Bottom controls: sleek shutter ring + lens switch
        CaptureControls(
            shooting = shooting,
            canSwitchLens = canSwitchLens,
            onSwitchLens = {
                focusTapOffset = null
                lensFacing =
                    if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else {
                        CameraSelector.LENS_FACING_BACK
                    }
            },
            onShutter = {
                if (!shooting) {
                    shooting = true
                    imageCapture.targetRotation = previewView.display?.rotation ?: AndroidSurface.ROTATION_0
                    imageCapture.takePicture(
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val jpeg = jpegBytes(image)
                                shooting = false
                                if (jpeg != null) currentCaptured(jpeg) else error = R.string.camera_capture_failed
                            }

                            override fun onError(exception: ImageCaptureException) {
                                shooting = false
                                error = R.string.camera_capture_failed
                            }
                        },
                    )
                }
            },
        )
    }
}

@Composable
private fun FocusIndicatorRing(
    offset: Offset,
    ringSizePx: Float,
) {
    var expanded by remember(offset) { mutableStateOf(true) }
    LaunchedEffect(offset) { expanded = false }
    val scale by animateFloatAsState(
        targetValue = if (expanded) 1.24f else 1.0f,
        animationSpec = tween(durationMillis = 180),
        label = "camera_focus_ring_scale",
    )
    Canvas(
        modifier =
            Modifier
                .absoluteOffset {
                    IntOffset(
                        x = (offset.x - ringSizePx / 2f).roundToInt(),
                        y = (offset.y - ringSizePx / 2f).roundToInt(),
                    )
                }
                .size(64.dp)
                .scale(scale),
    ) {
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = size.minDimension / 2f - 2.dp.toPx(),
            style = Stroke(width = 1.75.dp.toPx()),
        )
    }
}

@Composable
private fun BoxScope.CaptureTopBar(
    hasFlashUnit: Boolean,
    flashMode: Int,
    onCancel: () -> Unit,
    onCycleFlash: () -> Unit,
) {
    val controlBg = Color.Black.copy(alpha = 0.46f)
    Row(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onCancel,
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = controlBg,
                    contentColor = Color.White,
                ),
            modifier = Modifier.size(48.dp).testTag("camera_cancel"),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_cancel),
                modifier = Modifier.size(22.dp),
            )
        }

        if (hasFlashUnit) {
            val (flashIcon, flashDescRes) =
                when (flashMode) {
                    ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn to R.string.camera_flash_on
                    ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto to R.string.camera_flash_auto
                    else -> Icons.Filled.FlashOff to R.string.camera_flash_off
                }
            IconButton(
                onClick = onCycleFlash,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor =
                            if (flashMode == ImageCapture.FLASH_MODE_ON) {
                                Color(0xFFFFD60A).copy(alpha = 0.24f)
                            } else {
                                controlBg
                            },
                        contentColor =
                            if (flashMode == ImageCapture.FLASH_MODE_ON) {
                                Color(0xFFFFD60A)
                            } else {
                                Color.White
                            },
                    ),
                modifier = Modifier.size(48.dp).testTag("camera_flash"),
            ) {
                Icon(
                    imageVector = flashIcon,
                    contentDescription = stringResource(flashDescRes),
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

/** Modern messaging camera shutter ring + lens switch, meeting 48dp touch targets. */
@Composable
private fun BoxScope.CaptureControls(
    shooting: Boolean,
    canSwitchLens: Boolean,
    onSwitchLens: () -> Unit,
    onShutter: () -> Unit,
) {
    val controlBg = Color.Black.copy(alpha = 0.46f)
    val shutterScale by animateFloatAsState(
        targetValue = if (shooting) 0.88f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "camera_shutter_scale",
    )
    val takePhotoLabel = stringResource(R.string.action_take_photo)
    val capturingLabel = stringResource(R.string.camera_capturing)

    Row(
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.size(48.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(width = 4.dp, color = Color.White, shape = CircleShape)
                    .clickable(
                        enabled = !shooting,
                        role = Role.Button,
                        onClick = onShutter,
                    )
                    .semantics {
                        contentDescription = if (shooting) capturingLabel else takePhotoLabel
                    }
                    .testTag("camera_shutter"),
        ) {
            if (shooting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp),
                    strokeWidth = 3.dp,
                    color = Color.White,
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(60.dp)
                            .scale(shutterScale)
                            .clip(CircleShape)
                            .background(Color.White),
                )
            }
        }

        if (canSwitchLens) {
            IconButton(
                onClick = onSwitchLens,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = controlBg,
                        contentColor = Color.White,
                    ),
                modifier = Modifier.size(48.dp).testTag("camera_switch_lens"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Cameraswitch,
                    contentDescription = stringResource(R.string.camera_switch_lens),
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }
    }
}

/** The selector for the lens [lensFacing] is not — used when the requested facing doesn't exist. */
private fun otherLens(lensFacing: Int): CameraSelector =
    if (lensFacing == CameraSelector.LENS_FACING_BACK) {
        CameraSelector.DEFAULT_FRONT_CAMERA
    } else {
        CameraSelector.DEFAULT_BACK_CAMERA
    }

/**
 * Copies the JPEG out of a captured frame. Always closes the [ImageProxy] — a leaked frame stalls the
 * capture pipeline — and never throws: this runs on the main thread from a CameraX callback.
 */
private fun jpegBytes(image: ImageProxy): ByteArray? =
    image.use {
        runCatching {
            val buffer = it.planes.firstOrNull()?.buffer ?: return@runCatching null
            ByteArray(buffer.remaining()).also { bytes -> buffer.get(bytes) }
        }.getOrNull()
    }
