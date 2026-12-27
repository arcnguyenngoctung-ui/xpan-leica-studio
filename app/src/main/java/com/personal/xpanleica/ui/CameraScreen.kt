package com.personal.xpanleica.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.personal.xpanleica.engine.ConfigStore
import com.personal.xpanleica.engine.ImageProcessor
import com.personal.xpanleica.engine.MechanicalSoundEngine
import com.personal.xpanleica.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(initialBodyMode: CameraBodyMode = CameraBodyMode.XPAN) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val configStore = remember { ConfigStore(context) }
    val soundEngine = remember { MechanicalSoundEngine(context) }

    var config by remember { mutableStateOf(configStore.load()) }
    var bodyMode by remember { mutableStateOf(initialBodyMode) }
    var aspectMode by remember { mutableStateOf(initialBodyMode.defaultRatio) }
    var selectedLook by remember {
        mutableStateOf(
            if (initialBodyMode == CameraBodyMode.LEICA) ColorLookLibrary.ALL.first()
            else ColorLookLibrary.ALL.first { it.id == "leica_authentic" }
        )
    }
    var brandFilter by remember { mutableStateOf<LookBrand?>(null) }
    var intensity by remember { mutableFloatStateOf(1f) }
    var gridMode by remember { mutableStateOf(GridMode.THIRDS) }
    var timerMode by remember { mutableStateOf(TimerMode.OFF) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var focalPreset by remember { mutableStateOf(FocalPreset.MM_24) }
    var evStep by remember { mutableFloatStateOf(0f) } // -2f..+2f visual stops
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var countdownSec by remember { mutableIntStateOf(0) }
    var rollAngleDeg by remember { mutableFloatStateOf(0f) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showReviewLightbox by remember { mutableStateOf(false) }
    var lastCapturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }

    var isProcessing by remember { mutableStateOf(false) }
    var shutterFlash by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val activeAccent = Color(bodyMode.accentHex)

    // Electronic Spirit Level Sensor
    DisposableEffect(context, config.showLevel) {
        if (!config.showLevel) {
            onDispose { }
        } else {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val angle = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    rollAngleDeg = rollAngleDeg * 0.8f + angle * 0.2f
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            if (sm != null && accel != null) {
                sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
            }
            onDispose {
                sm?.unregisterListener(listener)
            }
        }
    }

    // Apply real-time GPU RenderEffect color filter to live PreviewView on Android 12+
    LaunchedEffect(previewViewRef, selectedLook, intensity, config.liveFilterPreview) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (config.liveFilterPreview) {
                val cm = ImageProcessor.buildColorMatrix(selectedLook, intensity)
                pv.setRenderEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm)))
            } else {
                pv.setRenderEffect(null)
            }
        }
    }

    // Apply Focal Length Zoom Ratio to CameraX
    LaunchedEffect(boundCamera, focalPreset) {
        val cam = boundCamera ?: return@LaunchedEffect
        val maxZ = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 4f
        val minZ = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
        val target = focalPreset.zoomRatio.coerceIn(minZ, maxZ)
        runCatching { cam.cameraControl.setZoomRatio(target) }
    }

    // Apply Exposure Compensation EV to CameraX
    LaunchedEffect(boundCamera, evStep) {
        val cam = boundCamera ?: return@LaunchedEffect
        val expState = cam.cameraInfo.exposureState
        if (expState.isExposureCompensationSupported) {
            val range = expState.exposureCompensationRange
            val step = expState.exposureCompensationStep.toFloat().coerceAtLeast(0.1f)
            val idx = (evStep / step).roundToInt().coerceIn(range.lower, range.upper)
            runCatching { cam.cameraControl.setExposureCompensationIndex(idx) }
        }
    }

    // Auto-hide focus reticle
    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(1100)
            focusPoint = null
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2500)
            statusMessage = null
        }
    }

    val flashAlpha by animateFloatAsState(
        targetValue = if (shutterFlash) 0.9f else 0f,
        animationSpec = tween(150),
        label = "shutterFlash"
    )

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    LaunchedEffect(flashMode) {
        imageCapture.flashMode = flashMode
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                val pair = withContext(Dispatchers.Default) {
                    val bmp = ImageProcessor.decodeWithExifOrientation(context, uri) ?: return@withContext null
                    val framed = ImageProcessor.processAndFrame(bmp, aspectMode, selectedLook, intensity, config)
                    val saved = ImageProcessor.saveToGallery(context, framed, selectedLook.id)
                    Pair(framed, saved)
                }
                isProcessing = false
                if (pair != null && pair.second != null) {
                    lastCapturedBitmap = pair.first
                    lastCapturedUri = pair.second
                    statusMessage = "Đã tráng phim (${selectedLook.name}) & lưu Thư viện!"
                } else {
                    statusMessage = "Không thể xử lý ảnh đã chọn."
                }
            }
        }
    }

    fun executeCapture() {
        soundEngine.playShutter(config.shutterSfx)
        scope.launch {
            shutterFlash = true
            delay(135)
            shutterFlash = false
        }
        isProcessing = true
        imageCapture.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotation = image.imageInfo.rotationDegrees.toFloat()
                    val buffer = image.planes[0].buffer
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    image.close()

                    scope.launch {
                        val pair = withContext(Dispatchers.Default) {
                            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                            val rotated = ImageProcessor.rotateBitmap(raw, rotation)
                            val framed = ImageProcessor.processAndFrame(rotated, aspectMode, selectedLook, intensity, config)
                            val saved = ImageProcessor.saveToGallery(context, framed, selectedLook.id)
                            Pair(framed, saved)
                        }
                        isProcessing = false
                        if (pair != null && pair.second != null) {
                            lastCapturedBitmap = pair.first
                            lastCapturedUri = pair.second
                            statusMessage = "Đã lưu ${aspectMode.shortLabel} • ${selectedLook.name}"
                        } else {
                            statusMessage = "Lỗi khi lưu ảnh vào Thư viện."
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    isProcessing = false
                    statusMessage = "Lỗi chụp ảnh: ${exception.message}"
                }
            }
        )
    }

    fun handleShutterClick() {
        if (isProcessing || countdownSec > 0) return
        if (timerMode == TimerMode.OFF) {
            executeCapture()
        } else {
            scope.launch {
                for (sec in timerMode.seconds downTo 1) {
                    countdownSec = sec
                    soundEngine.playTimerBeep(finalTick = sec == 1)
                    delay(1000)
                }
                countdownSec = 0
                executeCapture()
            }
        }
    }

    val filteredLooks = remember(brandFilter) {
        if (brandFilter == null) ColorLookLibrary.ALL
        else ColorLookLibrary.ALL.filter { it.brand == brandFilter }
    }

    Scaffold(
        containerColor = Color(0xFF09090B),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Row 1: Body Switcher (XPAN | LEICA M | X2D) + Quick Tools
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Camera Body Switcher
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF151519))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CameraBodyMode.entries.forEach { mode ->
                            val selected = mode == bodyMode
                            val bg = if (selected) Color(mode.accentHex) else Color.Transparent
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(bg)
                                    .clickable {
                                        bodyMode = mode
                                        aspectMode = mode.defaultRatio
                                        config = config.copy(
                                            lensTag = mode.defaultLensTag,
                                            shutterSfx = mode.defaultSfx,
                                            badgeStyle = mode.defaultBadge
                                        )
                                        configStore.save(config)
                                        soundEngine.triggerHaptic(false)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    mode.label,
                                    color = if (selected) Color.White else Color(0xFFA1A1AA),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    // Top Right Controls: Flash, Timer, Grid, Import Photo, Flip
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TopIconBtn(
                            icon = when (flashMode) {
                                ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                                ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                                else -> Icons.Default.FlashOff
                            },
                            tint = if (flashMode == ImageCapture.FLASH_MODE_OFF) Color(0xFFA1A1AA) else activeAccent
                        ) {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                else -> ImageCapture.FLASH_MODE_OFF
                            }
                            soundEngine.triggerHaptic(false)
                        }

                        TopIconBtn(
                            icon = if (timerMode == TimerMode.OFF) Icons.Default.TimerOff else Icons.Default.Timer,
                            tint = if (timerMode == TimerMode.OFF) Color(0xFFA1A1AA) else activeAccent
                        ) {
                            val entries = TimerMode.entries
                            timerMode = entries[(entries.indexOf(timerMode) + 1) % entries.size]
                            statusMessage = "Hẹn giờ: ${timerMode.label}"
                            soundEngine.triggerHaptic(false)
                        }

                        TopIconBtn(
                            icon = Icons.Default.GridOn,
                            tint = if (gridMode == GridMode.OFF) Color(0xFF71717A) else Color.White
                        ) {
                            val entries = GridMode.entries
                            gridMode = entries[(entries.indexOf(gridMode) + 1) % entries.size]
                            statusMessage = "Lưới: ${gridMode.label}"
                            soundEngine.triggerHaptic(false)
                        }

                        TopIconBtn(icon = Icons.Default.AddPhotoAlternate, tint = Color.White) {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }

                        TopIconBtn(icon = Icons.Default.Cameraswitch, tint = Color.White) {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                CameraSelector.LENS_FACING_FRONT
                            } else {
                                CameraSelector.LENS_FACING_BACK
                            }
                            soundEngine.triggerHaptic(false)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // === OPTICAL VIEWFINDER (LIVE COLOR + TAP FOCUS + SPIRIT LEVEL + RATIO MASK) ===
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            focusPoint = offset
                            soundEngine.playFocusClick()
                            val pv = previewViewRef
                            val cam = boundCamera
                            if (pv != null && cam != null) {
                                val point = pv.meteringPointFactory.createPoint(offset.x, offset.y)
                                val action = FocusMeteringAction.Builder(point).build()
                                runCatching { cam.cameraControl.startFocusAndMetering(action) }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                CameraPreviewView(
                    lensFacing = lensFacing,
                    imageCapture = imageCapture,
                    lifecycleOwner = lifecycleOwner,
                    onCameraBound = { boundCamera = it },
                    onPreviewReady = { previewViewRef = it },
                    modifier = Modifier.fillMaxSize()
                )

                ViewfinderOverlay(
                    aspectRatio = aspectMode.ratio,
                    gridMode = gridMode,
                    focusPoint = focusPoint,
                    accentColor = activeAccent,
                    showLevel = config.showLevel,
                    rollAngleDeg = rollAngleDeg
                )

                // Top HUD badge inside viewfinder
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(selectedLook.swatchHex))
                    )
                    Text(
                        "${aspectMode.shortLabel} • ${selectedLook.name} • ${focalPreset.label}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Live Filter Indicator Toggle (top right inside viewfinder)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (config.liveFilterPreview) activeAccent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.55f))
                            .border(
                                1.dp,
                                if (config.liveFilterPreview) activeAccent else Color.White.copy(alpha = 0.15f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                config = config.copy(liveFilterPreview = !config.liveFilterPreview)
                                configStore.save(config)
                                soundEngine.triggerHaptic(false)
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            if (config.liveFilterPreview) "LIVE MÀU" else "GỐC",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Focal Length Quick Selector (bottom inside viewfinder)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(99.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FocalPreset.entries.forEach { preset ->
                        val active = preset == focalPreset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) activeAccent else Color.Transparent)
                                .clickable {
                                    focalPreset = preset
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                preset.label,
                                color = if (active) Color.White else Color(0xFFD4D4D8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                // Self-timer huge countdown
                if (countdownSec > 0) {
                    Text(
                        "$countdownSec",
                        color = Color.White,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (flashAlpha > 0.01f) {
                    Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
                }

                if (isProcessing) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text("Đang tráng phim ${selectedLook.name}...", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                statusMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 46.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xEE18181B))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(msg, color = Color.White, fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // === PRO CAMERA CONTROL DECK ===
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111114))
                    .padding(top = 8.dp, bottom = 12.dp)
            ) {
                // Row: EV Compensation Dial + Brand Filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        FilterChipPill("Tất cả", brandFilter == null) { brandFilter = null }
                        FilterChipPill("Leica", brandFilter == LookBrand.LEICA) { brandFilter = LookBrand.LEICA }
                        FilterChipPill("XPan", brandFilter == LookBrand.HASSELBLAD) { brandFilter = LookBrand.HASSELBLAD }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "EV ${if (evStep > 0) "+" else ""}${String.format("%.1f", evStep)}",
                            color = if (abs(evStep) > 0.05f) activeAccent else Color(0xFFA1A1AA),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.clickable { evStep = 0f }
                        )
                        Slider(
                            value = evStep,
                            onValueChange = { evStep = (it * 2f).roundToInt() / 2f },
                            valueRange = -2f..2f,
                            modifier = Modifier.width(92.dp).height(24.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = activeAccent,
                                inactiveTrackColor = Color(0xFF27272A)
                            )
                        )
                    }
                }

                // 10 Color Looks Film Strip
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(filteredLooks, key = { it.id }) { look ->
                        val active = look.id == selectedLook.id
                        val borderColor = when {
                            active && look.brand == LookBrand.LEICA -> ColorLookLibrary.LeicaRed
                            active -> ColorLookLibrary.HasselOrange
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                        Column(
                            modifier = Modifier
                                .width(108.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (active) Color(0xFF1F1B1D) else Color(0xFF18181C))
                                .border(1.2.dp, borderColor, RoundedCornerShape(11.dp))
                                .clickable {
                                    selectedLook = look
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 9.dp, vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(Color(look.swatchHex))
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    look.tag,
                                    color = Color(0xFFA1A1AA),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                look.name,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Aspect Ratio Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AspectRatioMode.entries.forEach { mode ->
                        val active = mode == aspectMode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) activeAccent.copy(alpha = 0.2f) else Color(0xFF18181C))
                                .border(
                                    1.dp,
                                    if (active) activeAccent else Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    aspectMode = mode
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 11.dp, vertical = 5.dp)
                        ) {
                            Text(
                                mode.shortLabel,
                                color = if (active) Color.White else Color(0xFFA1A1AA),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Bottom Shutter Bar: Last Photo Review | Tactile Shutter | Personal Studio
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Last Captured Photo Thumbnail (opens Lightbox)
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1E1E24))
                            .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                            .clickable {
                                if (lastCapturedBitmap != null) {
                                    showReviewLightbox = true
                                } else {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = lastCapturedBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Ảnh vừa chụp",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Thư viện", tint = Color(0xFFA1A1AA))
                        }
                    }

                    // Flagship Shutter Button (color adapts to Leica Red / Hasselblad Orange)
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A1A1E))
                            .border(2.5.dp, Color(0xFF71717A), CircleShape)
                            .clickable(enabled = !isProcessing && countdownSec == 0) {
                                handleShutterClick()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(activeAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                            )
                        }
                    }

                    // Personalize / Brand Studio Button
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1E1E24))
                            .border(1.2.dp, activeAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable { showSettingsSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = "Cá nhân hóa", tint = activeAccent)
                    }
                }
            }
        }
    }

    // === IN-APP LIGHTBOX REVIEW DIALOG ===
    if (showReviewLightbox && lastCapturedBitmap != null) {
        AlertDialog(
            onDismissRequest = { showReviewLightbox = false },
            containerColor = Color(0xFF0E0E11),
            title = {
                Text("Ảnh vừa tráng phim", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        bitmap = lastCapturedBitmap!!.asImageBitmap(),
                        contentDescription = "Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Text(
                        "Đã lưu tại Pictures/XPanLeicaStudio",
                        color = Color(0xFFA1A1AA),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        lastCapturedUri?.let { uri ->
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "image/jpeg"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Chia sẻ ảnh XPan × Leica"))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent)
                ) {
                    Text("Chia sẻ", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReviewLightbox = false }) {
                    Text("Đóng", color = Color(0xFFA1A1AA))
                }
            }
        )
    }

    // === PERSONALIZATION & PRO OPTICS SHEET ===
    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = Color(0xFF141418),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Cá nhân hóa & Quang học Pro", fontSize = 16.sp, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = config.brandName,
                    onValueChange = { config = config.copy(brandName = it); configStore.save(config) },
                    label = { Text("Tên thương hiệu / Chữ ký") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = config.lensTag,
                    onValueChange = { config = config.copy(lensTag = it); configStore.save(config) },
                    label = { Text("Ống kính hiển thị trên khung") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Kiểu khung ảnh (Watermark)", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(FrameStyle.entries) { style ->
                        FilterChip(
                            selected = config.frameStyle == style,
                            onClick = { config = config.copy(frameStyle = style); configStore.save(config) },
                            label = { Text(style.label, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Âm thanh màn trập cơ khí", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ShutterSfxStyle.entries) { sfx ->
                        FilterChip(
                            selected = config.shutterSfx == sfx,
                            onClick = {
                                config = config.copy(shutterSfx = sfx)
                                configStore.save(config)
                                soundEngine.playShutter(sfx)
                            },
                            label = { Text(sfx.label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Thước cân bằng điện tử (Level)", fontSize = 13.sp, color = Color.White)
                    Switch(
                        checked = config.showLevel,
                        onCheckedChange = { config = config.copy(showLevel = it); configStore.save(config) }
                    )
                }

                Text("Cường độ bộ màu: ${(intensity * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 0f..1f)

                Text("Hạt phim (Grain): ${(config.grainAmount * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Slider(
                    value = config.grainAmount,
                    onValueChange = { config = config.copy(grainAmount = it); configStore.save(config) },
                    valueRange = 0f..0.8f
                )

                Text("Tối góc quang học (Vignette): ${(config.vignetteAmount * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Slider(
                    value = config.vignetteAmount,
                    onValueChange = { config = config.copy(vignetteAmount = it); configStore.save(config) },
                    valueRange = 0f..0.8f
                )

                Button(
                    onClick = { showSettingsSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Hoàn tất", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TopIconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF18181C))
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Color.White else Color(0xFF1D1D22))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            label,
            color = if (selected) Color.Black else Color(0xFFA1A1AA),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun CameraPreviewView(
    lensFacing: Int,
    imageCapture: ImageCapture,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onCameraBound: (Camera) -> Unit,
    onPreviewReady: (PreviewView) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                // COMPATIBLE (TextureView) enables real-time GPU RenderEffect Leica/XPan filters!
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                onPreviewReady(this)
            }
        },
        update = { previewView ->
            onPreviewReady(previewView)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                runCatching {
                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                    onCameraBound(cam)
                }
            }, ContextCompat.getMainExecutor(context))
        }
    )
}

@Composable
private fun ViewfinderOverlay(
    aspectRatio: Float,
    gridMode: GridMode,
    focusPoint: Offset?,
    accentColor: Color,
    showLevel: Boolean,
    rollAngleDeg: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val containerRatio = w / h

        val frameW: Float
        val frameH: Float
        if (containerRatio > aspectRatio) {
            frameH = h
            frameW = h * aspectRatio
        } else {
            frameW = w
            frameH = w / aspectRatio
        }

        val left = (w - frameW) / 2f
        val top = (h - frameH) / 2f
        val maskColor = Color(0xCC050507)

        if (top > 1f) {
            drawRect(maskColor, Offset(0f, 0f), Size(w, top))
            drawRect(maskColor, Offset(0f, top + frameH), Size(w, h - (top + frameH)))
        }
        if (left > 1f) {
            drawRect(maskColor, Offset(0f, top), Size(left, frameH))
            drawRect(maskColor, Offset(left + frameW, top), Size(w - (left + frameW), frameH))
        }

        drawRect(
            color = Color.White.copy(alpha = 0.35f),
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            style = Stroke(width = 1.5f)
        )

        val gridColor = Color.White.copy(alpha = 0.24f)
        when (gridMode) {
            GridMode.THIRDS -> {
                for (i in 1..2) {
                    val x = left + frameW * i / 3f
                    val y = top + frameH * i / 3f
                    drawLine(gridColor, Offset(x, top), Offset(x, top + frameH), 1f)
                    drawLine(gridColor, Offset(left, y), Offset(left + frameW, y), 1f)
                }
            }
            GridMode.GOLDEN -> {
                listOf(0.382f, 0.618f).forEach { r ->
                    drawLine(gridColor, Offset(left + frameW * r, top), Offset(left + frameW * r, top + frameH), 1f)
                    drawLine(gridColor, Offset(left, top + frameH * r), Offset(left + frameW, top + frameH * r), 1f)
                }
            }
            GridMode.CROSS -> {
                val cx = left + frameW / 2f
                val cy = top + frameH / 2f
                val arm = min(frameW, frameH) * 0.08f
                drawLine(accentColor, Offset(cx - arm, cy), Offset(cx + arm, cy), 2f)
                drawLine(accentColor, Offset(cx, cy - arm), Offset(cx, cy + arm), 2f)
            }
            GridMode.OFF -> Unit
        }

        // Electronic Spirit Level in center of viewfinder
        if (showLevel) {
            val cx = left + frameW / 2f
            val cy = top + frameH / 2f
            val isLevel = abs(rollAngleDeg) < 1.8f
            val lvlColor = if (isLevel) Color(0xFF22C55E) else Color.White.copy(alpha = 0.55f)
            val halfSpan = 34f
            // Static side ticks
            drawLine(lvlColor, Offset(cx - halfSpan - 12f, cy), Offset(cx - halfSpan - 3f, cy), 2f)
            drawLine(lvlColor, Offset(cx + halfSpan + 3f, cy), Offset(cx + halfSpan + 12f, cy), 2f)
            // Rotating horizon bar
            rotate(degrees = -rollAngleDeg.coerceIn(-45f, 45f), pivot = Offset(cx, cy)) {
                drawLine(lvlColor, Offset(cx - halfSpan + 4f, cy), Offset(cx + halfSpan - 4f, cy), if (isLevel) 2.5f else 1.8f)
            }
        }

        // Tap-to-Focus Reticle
        focusPoint?.let { pt ->
            val r = 34f
            drawRect(
                color = accentColor,
                topLeft = Offset(pt.x - r, pt.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = 2.5f)
            )
        }
    }
}
