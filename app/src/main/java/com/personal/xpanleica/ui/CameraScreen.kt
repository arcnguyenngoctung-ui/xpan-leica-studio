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
import android.os.BatteryManager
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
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
import com.personal.xpanleica.engine.CubeLut
import com.personal.xpanleica.engine.ImageProcessor
import com.personal.xpanleica.engine.Lut3DEngine
import com.personal.xpanleica.engine.MechanicalSoundEngine
import com.personal.xpanleica.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
    var customLooks by remember { mutableStateOf(configStore.loadCustomLooks()) }
    var savedLutFiles by remember { mutableStateOf(Lut3DEngine.listSavedLuts(context)) }
    var activeLut by remember { mutableStateOf<CubeLut?>(null) }

    var showSplash by remember { mutableStateOf(true) }
    var bodyMode by remember { mutableStateOf(initialBodyMode) }
    var aspectMode by remember { mutableStateOf(initialBodyMode.defaultRatio) }
    var selectedLook by remember { mutableStateOf(ColorLookLibrary.BUILT_IN.first()) }
    var brandFilter by remember { mutableStateOf<LookBrand?>(null) }
    var intensity by remember { mutableFloatStateOf(1f) }
    var palette by remember { mutableStateOf(PaletteOffset()) }
    var manualTune by remember { mutableStateOf(ManualColorTune()) }

    var gridMode by remember { mutableStateOf(GridMode.THIRDS) }
    var timerMode by remember { mutableStateOf(TimerMode.OFF) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var focalPreset by remember { mutableStateOf(FocalPreset.MM_23) }
    var evStep by remember { mutableFloatStateOf(0f) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }

    var doubleExpEnabled by remember { mutableStateOf(false) }
    var doubleExpFirstFrame by remember { mutableStateOf<Bitmap?>(null) }

    var developStage by remember { mutableIntStateOf(0) }
    var developingBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var countdownSec by remember { mutableIntStateOf(0) }
    var rollAngleDeg by remember { mutableFloatStateOf(0f) }
    var pitchAngleDeg by remember { mutableFloatStateOf(0f) }

    var showPaletteDrawer by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSaveRecipeDialog by remember { mutableStateOf(false) }
    var newRecipeName by remember { mutableStateOf("") }
    var showReviewLightbox by remember { mutableStateOf(false) }
    var lastCapturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastCapturedUri by remember { mutableStateOf<Uri?>(null) }

    var isProcessing by remember { mutableStateOf(false) }
    var shutterFlash by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val activeAccent = Color(bodyMode.accentHex)

    val batteryPct = remember {
        runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(1, 100) ?: 100
        }.getOrDefault(100)
    }

    LaunchedEffect(Unit) {
        delay(1050)
        showSplash = false
    }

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
                    val az = event.values[2]
                    val roll = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                    val pitch = Math.toDegrees(atan2(az.toDouble(), ay.toDouble())).toFloat()
                    rollAngleDeg = rollAngleDeg * 0.8f + roll * 0.2f
                    pitchAngleDeg = pitchAngleDeg * 0.8f + pitch * 0.2f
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

    LaunchedEffect(previewViewRef, selectedLook, intensity, palette, manualTune, config.liveFilterPreview) {
        val pv = previewViewRef ?: return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (config.liveFilterPreview) {
                val cm = ImageProcessor.buildColorMatrix(selectedLook, intensity, palette, manualTune)
                pv.setRenderEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm)))
            } else {
                pv.setRenderEffect(null)
            }
        }
    }

    LaunchedEffect(boundCamera, focalPreset) {
        val cam = boundCamera ?: return@LaunchedEffect
        val maxZ = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 5f
        val minZ = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
        val target = focalPreset.zoomRatio.coerceIn(minZ, maxZ)
        runCatching { cam.cameraControl.setZoomRatio(target) }
    }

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
        animationSpec = tween(140),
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

    val lutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    Lut3DEngine.importCubeFromUri(context, uri)
                }
                if (parsed != null) {
                    savedLutFiles = Lut3DEngine.listSavedLuts(context)
                    activeLut = parsed
                    statusMessage = "Đã nạp 3D LUT: ${parsed.name} (${parsed.size}³)"
                } else {
                    statusMessage = "File .cube không hợp lệ hoặc bị lỗi."
                }
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                val pair = withContext(Dispatchers.Default) {
                    val bmp = ImageProcessor.decodeWithExifOrientation(context, uri) ?: return@withContext null
                    val framed = ImageProcessor.processAndFrame(
                        bmp, aspectMode, selectedLook, intensity, palette, manualTune, activeLut, focalPreset.label, config
                    )
                    val saved = ImageProcessor.saveToGallery(context, framed, activeLut?.name ?: selectedLook.id)
                    Pair(framed, saved)
                }
                isProcessing = false
                if (pair != null && pair.second != null) {
                    lastCapturedBitmap = pair.first
                    lastCapturedUri = pair.second
                    statusMessage = "Đã tráng phim & lưu vào Pictures/TartCam!"
                } else {
                    statusMessage = "Không thể xử lý ảnh đã chọn."
                }
            }
        }
    }

    fun runFilmDevelopAnimation(rawPreview: Bitmap) {
        scope.launch {
            developingBitmap = rawPreview
            developStage = 1
            delay(210)
            developStage = 2
            delay(210)
            developStage = 3
            delay(220)
            developStage = 0
            developingBitmap = null
        }
    }

    fun executeCapture() {
        soundEngine.playShutter(config.shutterSfx)
        scope.launch {
            shutterFlash = true
            delay(130)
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
                        val rotated = withContext(Dispatchers.Default) {
                            val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                            ImageProcessor.rotateBitmap(raw, rotation)
                        }
                        if (rotated == null) {
                            isProcessing = false
                            statusMessage = "Lỗi đọc dữ liệu ảnh."
                            return@launch
                        }

                        if (doubleExpEnabled && doubleExpFirstFrame == null) {
                            doubleExpFirstFrame = rotated
                            isProcessing = false
                            statusMessage = "Đã chụp tấm 1/2 — Căn bố cục chụp chồng tấm 2!"
                            return@launch
                        }

                        val finalInput = if (doubleExpEnabled && doubleExpFirstFrame != null) {
                            val first = doubleExpFirstFrame!!
                            doubleExpFirstFrame = null
                            withContext(Dispatchers.Default) {
                                ImageProcessor.blendDoubleExposure(first, rotated)
                            }
                        } else {
                            rotated
                        }

                        if (config.shutterVisual == ShutterVisualMode.FILM_DEVELOP) {
                            runFilmDevelopAnimation(finalInput)
                        }

                        val pair = withContext(Dispatchers.Default) {
                            val framed = ImageProcessor.processAndFrame(
                                finalInput, aspectMode, selectedLook, intensity, palette, manualTune, activeLut, focalPreset.label, config
                            )
                            val saved = ImageProcessor.saveToGallery(context, framed, activeLut?.name ?: selectedLook.id)
                            Pair(framed, saved)
                        }
                        isProcessing = false
                        if (pair != null && pair.second != null) {
                            lastCapturedBitmap = pair.first
                            lastCapturedUri = pair.second
                            config = config.copy(shotCounter = config.shotCounter + 1)
                            configStore.save(config)
                            val tag = activeLut?.name ?: selectedLook.name
                            statusMessage = "Đã lưu #${config.shotCounter - 1} • $tag (${config.qualityMode.label})"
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

    val allLooks = remember(customLooks) { ColorLookLibrary.BUILT_IN + customLooks }
    val filteredLooks = remember(brandFilter, allLooks) {
        if (brandFilter == null) allLooks
        else allLooks.filter { it.brand == brandFilter }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF09090B))) {
        Scaffold(
            containerColor = Color(0xFF09090B),
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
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
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) Color(mode.accentHex) else Color.Transparent)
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
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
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

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (doubleExpEnabled) activeAccent.copy(alpha = 0.25f) else Color(0xFF18181C))
                                .border(1.dp, if (doubleExpEnabled) activeAccent else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable {
                                    doubleExpEnabled = !doubleExpEnabled
                                    doubleExpFirstFrame = null
                                    statusMessage = if (doubleExpEnabled) "Bật Phơi sáng kép (chụp 2 tấm chồng)" else "Tắt Phơi sáng kép"
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                        ) {
                            Text("2X", color = if (doubleExpEnabled) activeAccent else Color(0xFFA1A1AA), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF18181C))
                                .clickable {
                                    val next = if (config.qualityMode == CaptureQualityMode.HQ) CaptureQualityMode.FAST else CaptureQualityMode.HQ
                                    config = config.copy(qualityMode = next)
                                    configStore.save(config)
                                    statusMessage = "Chế độ: ${next.label}"
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 7.dp, vertical = 6.dp)
                        ) {
                            Text(
                                if (config.qualityMode == CaptureQualityMode.HQ) "HQ" else "FAST",
                                color = if (config.qualityMode == CaptureQualityMode.HQ) Color(0xFF22C55E) else Color(0xFFFACC15),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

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
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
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

                    doubleExpFirstFrame?.let { ghost ->
                        Image(
                            bitmap = ghost.asImageBitmap(),
                            contentDescription = "Double Exposure Ghost",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().alpha(0.45f)
                        )
                    }

                    if (developStage > 0 && developingBitmap != null) {
                        val devFilter = when (developStage) {
                            1 -> ColorFilter.colorMatrix(
                                androidx.compose.ui.graphics.ColorMatrix(
                                    floatArrayOf(
                                        -1f, 0f, 0f, 0f, 255f,
                                        0f, -1f, 0f, 0f, 255f,
                                        0f, 0f, -1f, 0f, 255f,
                                        0f, 0f, 0f, 1f, 0f
                                    )
                                )
                            )
                            2 -> ColorFilter.colorMatrix(
                                androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }
                            )
                            else -> null
                        }
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = developingBitmap!!.asImageBitmap(),
                                contentDescription = "Developing Film",
                                contentScale = ContentScale.Crop,
                                colorFilter = devFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 24.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    when (developStage) {
                                        1 -> "RỬA PHIM · ÂM BẢN"
                                        2 -> "RỬA PHIM · TRÁNG BẠC"
                                        else -> "RỬA PHIM · HOÀN TẤT"
                                    },
                                    color = activeAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    ViewfinderOverlay(
                        aspectRatio = aspectMode.ratio,
                        gridMode = gridMode,
                        focusPoint = focusPoint,
                        accentColor = activeAccent,
                        showLevel = config.showLevel,
                        rollAngleDeg = rollAngleDeg,
                        pitchAngleDeg = pitchAngleDeg
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.58f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(activeAccent)
                            )
                            Text(
                                "${config.logoText.uppercase()} • AF-C • [${String.format("%04d", config.shotCounter)}] • ${batteryPct}%",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color.Black.copy(alpha = 0.58f))
                                    .clickable {
                                        val entries = GridMode.entries
                                        gridMode = entries[(entries.indexOf(gridMode) + 1) % entries.size]
                                        soundEngine.triggerHaptic(false)
                                    }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text("Lưới:${gridMode.label}", color = Color(0xFFD4D4D8), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (config.liveFilterPreview) activeAccent.copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.58f))
                                        .border(1.dp, if (config.liveFilterPreview) activeAccent else Color.White.copy(alpha = 0.15f), RoundedCornerShape(7.dp))
                                        .clickable {
                                            config = config.copy(liveFilterPreview = !config.liveFilterPreview)
                                            configStore.save(config)
                                            soundEngine.triggerHaptic(false)
                                        }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        if (config.liveFilterPreview) "LIVE" else "GỐC",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                activeLut?.let { "LUT: ${it.name}" } ?: selectedLook.name,
                                color = if (activeLut != null) Color(0xFFFACC15) else Color.White,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(99.dp))
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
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
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        preset.label.removeSuffix("mm"),
                                        color = if (active) Color.White else Color(0xFFD4D4D8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (showPaletteDrawer) activeAccent else Color.Black.copy(alpha = 0.65f))
                                .border(1.dp, if (showPaletteDrawer) activeAccent else Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                .clickable {
                                    showPaletteDrawer = !showPaletteDrawer
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Palette", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }

                    if (showPaletteDrawer) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 10.dp, bottom = 46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xE8121216))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                                .padding(10.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.width(136.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("2D PALETTE", color = Color(0xFFA1A1AA), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    Text(
                                        "Reset",
                                        color = activeAccent,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            palette = PaletteOffset()
                                            soundEngine.triggerHaptic(false)
                                        }
                                    )
                                }
                                Palette2DPad(
                                    offset = palette,
                                    accentColor = activeAccent,
                                    onChange = { palette = it }
                                )
                            }
                        }
                    }

                    if (countdownSec > 0) {
                        Text("$countdownSec", color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }

                    if (flashAlpha > 0.01f) {
                        Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
                    }

                    if (isProcessing && developStage == 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.78f))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Đang xử lý ảnh...", color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    statusMessage?.let { msg ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 44.dp)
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF111114))
                        .padding(top = 7.dp, bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            FilterChipPill("All", brandFilter == null) { brandFilter = null }
                            FilterChipPill("Leica", brandFilter == LookBrand.LEICA) { brandFilter = LookBrand.LEICA }
                            FilterChipPill("XPan", brandFilter == LookBrand.HASSELBLAD) { brandFilter = LookBrand.HASSELBLAD }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (activeLut != null) Color(0x33FACC15) else Color(0xFF1E1E24))
                                    .border(1.dp, if (activeLut != null) Color(0xFFFACC15) else Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp))
                                    .clickable {
                                        if (activeLut != null) {
                                            activeLut = null
                                            statusMessage = "Đã tắt 3D LUT"
                                        } else {
                                            lutPicker.launch(arrayOf("*/*"))
                                        }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    if (activeLut != null) "Tắt LUT" else "+ .CUBE",
                                    color = if (activeLut != null) Color(0xFFFACC15) else Color(0xFFE4E4E7),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "EV${if (evStep > 0) "+" else ""}${String.format("%.1f", evStep)}",
                                color = if (abs(evStep) > 0.05f) activeAccent else Color(0xFFA1A1AA),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { evStep = 0f }
                            )
                            Slider(
                                value = evStep,
                                onValueChange = { evStep = (it * 2f).roundToInt() / 2f },
                                valueRange = -2f..2f,
                                modifier = Modifier.width(78.dp).height(22.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = activeAccent,
                                    inactiveTrackColor = Color(0xFF27272A)
                                )
                            )
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(savedLutFiles, key = { it.name }) { file: File ->
                            val isActive = activeLut?.fileName == file.name
                            Column(
                                modifier = Modifier
                                    .width(104.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isActive) Color(0xFF292312) else Color(0xFF18181C))
                                    .border(1.2.dp, if (isActive) Color(0xFFFACC15) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        scope.launch {
                                            val parsed = withContext(Dispatchers.IO) { Lut3DEngine.parseCubeFile(file) }
                                            if (parsed != null) {
                                                activeLut = parsed
                                                soundEngine.triggerHaptic(false)
                                                statusMessage = "Đang dùng 3D LUT: ${parsed.name}"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("3D LUT", color = Color(0xFFFACC15), fontSize = 8.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(2.dp))
                                Text(file.nameWithoutExtension, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        items(filteredLooks, key = { it.id }) { look ->
                            val active = activeLut == null && look.id == selectedLook.id
                            val borderColor = when {
                                active && look.brand == LookBrand.LEICA -> ColorLookLibrary.LeicaRed
                                active && look.brand == LookBrand.CUSTOM -> Color(0xFF22C55E)
                                active -> ColorLookLibrary.HasselOrange
                                else -> Color.White.copy(alpha = 0.08f)
                            }
                            Column(
                                modifier = Modifier
                                    .width(108.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color(0xFF1F1B1D) else Color(0xFF18181C))
                                    .border(1.2.dp, borderColor, RoundedCornerShape(10.dp))
                                    .clickable {
                                        activeLut = null
                                        selectedLook = look
                                        soundEngine.triggerHaptic(false)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color(look.swatchHex)))
                                    Spacer(Modifier.width(5.dp))
                                    Text(look.tag, color = Color(0xFFA1A1AA), fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(look.name, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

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
                                    .border(1.dp, if (active) activeAccent else Color.White.copy(alpha = 0.08f), RoundedCornerShape(7.dp))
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

                    Spacer(Modifier.height(9.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 26.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E1E24))
                                .border(1.2.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                .clickable {
                                    if (lastCapturedBitmap != null) showReviewLightbox = true
                                    else photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = lastCapturedBitmap
                            if (bmp != null) {
                                Image(bitmap = bmp.asImageBitmap(), contentDescription = "Ảnh vừa chụp", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = "Thư viện", tint = Color(0xFFA1A1AA))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(74.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1A1A1E))
                                .border(2.5.dp, Color(0xFF71717A), CircleShape)
                                .clickable(enabled = !isProcessing && countdownSec == 0) { handleShutterClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(activeAccent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (doubleExpEnabled && doubleExpFirstFrame != null) "2/2" else config.logoText,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.SansSerif
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E1E24))
                                .border(1.2.dp, activeAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .clickable { showSettingsSheet = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = "Cài đặt", tint = activeAccent)
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(420))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF09090B)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(ColorLookLibrary.LeicaRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(config.logoText, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("Xin chào, ${config.brandName}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(".", color = ColorLookLibrary.LeicaRed, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(
                        "TART CAM v3.0 ULTRA  ·  XPAN × LEICA",
                        color = Color(0xFF71717A),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp
                    )
                }
            }
        }
    }

    if (showReviewLightbox && lastCapturedBitmap != null) {
        AlertDialog(
            onDismissRequest = { showReviewLightbox = false },
            containerColor = Color(0xFF0E0E11),
            title = { Text("Ảnh vừa tráng phim", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        bitmap = lastCapturedBitmap!!.asImageBitmap(),
                        contentDescription = "Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Text("Đã lưu tại Pictures/TartCam", color = Color(0xFFA1A1AA), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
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
                            context.startActivity(Intent.createChooser(share, "Chia sẻ ảnh Tart Cam"))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent)
                ) { Text("Chia sẻ", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showReviewLightbox = false }) { Text("Đóng", color = Color(0xFFA1A1AA)) }
            }
        )
    }

    if (showSaveRecipeDialog) {
        AlertDialog(
            onDismissRequest = { showSaveRecipeDialog = false },
            containerColor = Color(0xFF141418),
            title = { Text("Lưu thành bộ lọc cá nhân", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newRecipeName,
                    onValueChange = { newRecipeName = it },
                    label = { Text("Tên bộ lọc (vd: Phố Chiều)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newRecipeName.trim().ifBlank { "Tart Custom ${customLooks.size + 1}" }
                        val base = selectedLook
                        val warmR = 1f + manualTune.warmth * 0.28f
                        val warmB = 1f - manualTune.warmth * 0.28f
                        val tintG = 1f - manualTune.tint * 0.22f
                        val m = base.matrix3x3.copyOf()
                        m[0] *= warmR; m[4] *= tintG; m[8] *= warmB
                        val saved = ColorLook(
                            id = "custom_${System.currentTimeMillis()}",
                            brand = LookBrand.CUSTOM,
                            name = name,
                            tag = "Tart Recipe",
                            swatchHex = 0xFF22C55E,
                            description = "Công thức màu cá nhân do bạn tự lưu.",
                            matrix3x3 = m,
                            contrast = (base.contrast + manualTune.contrast).coerceIn(0.6f, 1.8f),
                            brightness = base.brightness + palette.y * 36f,
                            saturation = (base.saturation + manualTune.saturation + palette.x * 0.45f).coerceIn(0f, 2f),
                            vignetteBoost = base.vignetteBoost,
                            isBw = base.isBw
                        )
                        configStore.saveCustomLook(saved)
                        customLooks = configStore.loadCustomLooks()
                        selectedLook = saved
                        manualTune = ManualColorTune()
                        palette = PaletteOffset()
                        newRecipeName = ""
                        showSaveRecipeDialog = false
                        statusMessage = "Đã lưu bộ lọc cá nhân: $name"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent)
                ) { Text("Lưu", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveRecipeDialog = false }) { Text("Hủy", color = Color(0xFFA1A1AA)) }
            }
        )
    }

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
                Text("Tart Cam v3.0 — Studio & Chỉnh màu", fontSize = 16.sp, fontWeight = FontWeight.Bold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = config.brandName,
                        onValueChange = { config = config.copy(brandName = it); configStore.save(config) },
                        label = { Text("Chữ ký") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = config.logoText,
                        onValueChange = { config = config.copy(logoText = it.take(6)); configStore.save(config) },
                        label = { Text("Logo") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                OutlinedTextField(
                    value = config.lensTag,
                    onValueChange = { config = config.copy(lensTag = it); configStore.save(config) },
                    label = { Text("Ống kính hiển thị trên khung") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Kiểu khung Watermark", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(FrameStyle.entries) { style ->
                        FilterChip(
                            selected = config.frameStyle == style,
                            onClick = { config = config.copy(frameStyle = style); configStore.save(config) },
                            label = { Text(style.label, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Hiệu ứng chụp & Âm thanh màn trập", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShutterVisualMode.entries.forEach { vm ->
                        FilterChip(
                            selected = config.shutterVisual == vm,
                            onClick = { config = config.copy(shutterVisual = vm); configStore.save(config) },
                            label = { Text(vm.label, fontSize = 11.sp) }
                        )
                    }
                }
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

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("PHÒNG TỐI MÀU (COLOR LAB)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = activeAccent, fontFamily = FontFamily.Monospace)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Đặt lại",
                            color = Color(0xFFA1A1AA),
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { manualTune = ManualColorTune(); palette = PaletteOffset() }
                        )
                        Text(
                            "+ Lưu bộ lọc",
                            color = Color(0xFF22C55E),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { showSaveRecipeDialog = true }
                        )
                    }
                }

                TuneSlider("Cường độ màu", intensity, 0f..1f, "${(intensity * 100).toInt()}%") { intensity = it }
                TuneSlider("Tương phản", manualTune.contrast, -0.4f..0.5f, "${(manualTune.contrast * 100).toInt()}") { manualTune = manualTune.copy(contrast = it) }
                TuneSlider("Lạnh ↔ Ấm", manualTune.warmth, -0.4f..0.4f, "${(manualTune.warmth * 100).toInt()}") { manualTune = manualTune.copy(warmth = it) }
                TuneSlider("Lục lam ↔ Đỏ sậm", manualTune.tint, -0.4f..0.4f, "${(manualTune.tint * 100).toInt()}") { manualTune = manualTune.copy(tint = it) }
                TuneSlider("Độ bão hòa", manualTune.saturation, -0.6f..0.6f, "${(manualTune.saturation * 100).toInt()}") { manualTune = manualTune.copy(saturation = it) }
                TuneSlider("Độ sắc nét (HQ)", manualTune.sharpness, 0f..1f, "${(manualTune.sharpness * 100).toInt()}%") { manualTune = manualTune.copy(sharpness = it) }
                TuneSlider("Hạt phim (Grain)", config.grainAmount, 0f..0.8f, "${(config.grainAmount * 100).toInt()}%") { config = config.copy(grainAmount = it); configStore.save(config) }
                TuneSlider("Tối góc (Vignette)", config.vignetteAmount, 0f..0.8f, "${(config.vignetteAmount * 100).toInt()}%") { config = config.copy(vignetteAmount = it); configStore.save(config) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Thước cân bằng 2 trục X2D", fontSize = 13.sp, color = Color.White)
                    Switch(checked = config.showLevel, onCheckedChange = { config = config.copy(showLevel = it); configStore.save(config) })
                }

                Button(
                    onClick = { showSettingsSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Hoàn tất", color = Color.White, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun TuneSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, readout: String, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.sp, color = Color(0xFFD4D4D8))
            Text(readout, fontSize = 11.sp, color = Color(0xFFA1A1AA), fontFamily = FontFamily.Monospace)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun Palette2DPad(offset: PaletteOffset, accentColor: Color, onChange: (PaletteOffset) -> Unit) {
    val padSize = 136.dp
    Box(
        modifier = Modifier
            .size(padSize)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1C2430), Color(0xFF2B241E), Color(0xFF7C3F19))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val nx = ((change.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                    val ny = (1f - (change.position.y / size.height) * 2f).coerceIn(-1f, 1f)
                    onChange(PaletteOffset(nx, ny))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val nx = ((pos.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                    val ny = (1f - (pos.y / size.height) * 2f).coerceIn(-1f, 1f)
                    onChange(PaletteOffset(nx, ny))
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            for (r in 1..4) {
                for (c in 1..4) {
                    drawCircle(Color.White.copy(alpha = 0.22f), radius = 1.6f, center = Offset(w * c / 5f, h * r / 5f))
                }
            }
            drawLine(Color.White.copy(alpha = 0.2f), Offset(w / 2f, 0f), Offset(w / 2f, h), 1f)
            drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, h / 2f), Offset(w, h / 2f), 1f)

            val px = ((offset.x + 1f) / 2f) * w
            val py = ((1f - offset.y) / 2f) * h
            drawCircle(accentColor, radius = 9f, center = Offset(px, py))
            drawCircle(Color.White, radius = 9f, center = Offset(px, py), style = Stroke(width = 2f))
        }
        Text("Sáng", color = Color.White.copy(alpha = 0.65f), fontSize = 8.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp))
        Text("Tối", color = Color.White.copy(alpha = 0.65f), fontSize = 8.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
        Text("Nhạt", color = Color.White.copy(alpha = 0.65f), fontSize = 8.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 3.dp))
        Text("Đậm", color = Color.White.copy(alpha = 0.65f), fontSize = 8.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 3.dp))
    }
}

@Composable
private fun TopIconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF18181C))
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Color.White else Color(0xFF1D1D22))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(label, color = if (selected) Color.Black else Color(0xFFA1A1AA), fontSize = 10.sp, fontWeight = FontWeight.Medium)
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
    rollAngleDeg: Float,
    pitchAngleDeg: Float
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

        if (showLevel) {
            val cx = left + frameW / 2f
            val cy = top + frameH / 2f
            val isRollLevel = abs(rollAngleDeg) < 1.8f
            val isPitchLevel = abs(pitchAngleDeg) < 3.0f
            val lvlColor = if (isRollLevel && isPitchLevel) Color(0xFF22C55E) else Color.White.copy(alpha = 0.58f)
            val halfSpan = 34f
            drawLine(lvlColor, Offset(cx - halfSpan - 12f, cy), Offset(cx - halfSpan - 3f, cy), 2f)
            drawLine(lvlColor, Offset(cx + halfSpan + 3f, cy), Offset(cx + halfSpan + 12f, cy), 2f)
            val pitchOffset = (pitchAngleDeg.coerceIn(-25f, 25f) / 25f) * 18f
            drawCircle(lvlColor, radius = 3.2f, center = Offset(cx, cy + pitchOffset))
            rotate(degrees = -rollAngleDeg.coerceIn(-45f, 45f), pivot = Offset(cx, cy)) {
                drawLine(lvlColor, Offset(cx - halfSpan + 4f, cy), Offset(cx + halfSpan - 4f, cy), if (isRollLevel) 2.5f else 1.8f)
            }
        }

        focusPoint?.let { pt ->
            val r = 34f
            drawRect(color = accentColor, topLeft = Offset(pt.x - r, pt.y - r), size = Size(r * 2, r * 2), style = Stroke(width = 2.5f))
        }
    }
}
