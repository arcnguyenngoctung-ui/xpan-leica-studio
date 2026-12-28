package com.personal.xpanleica.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.draw.scale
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
import com.personal.xpanleica.engine.FilmShaderEngine
import com.personal.xpanleica.engine.ImageProcessor
import com.personal.xpanleica.engine.Lut3DEngine
import com.personal.xpanleica.engine.MechanicalSoundEngine
import com.personal.xpanleica.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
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
    var activeTray by remember { mutableStateOf(ActiveToolTray.FILM) }

    var gridMode by remember { mutableStateOf(GridMode.THIRDS) }
    var timerMode by remember { mutableStateOf(TimerMode.OFF) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var currentZoom by remember { mutableFloatStateOf(1.0f) }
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

    var showStudioSheet by remember { mutableStateOf(false) }
    var showSaveRecipeDialog by remember { mutableStateOf(false) }
    var newRecipeName by remember { mutableStateOf("") }

    var sessionShots by remember { mutableStateOf<List<CapturedShot>>(emptyList()) }
    var reviewIndex by remember { mutableIntStateOf(-1) }

    var isProcessing by remember { mutableStateOf(false) }
    var shutterFlash by remember { mutableStateOf(false) }
    var shutterPressed by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val activeAccent = Color(bodyMode.accentHex)
    val shutterScale by animateFloatAsState(
        targetValue = if (shutterPressed) 0.88f else 1f,
        animationSpec = tween(90),
        label = "shutterScale"
    )

    val batteryPct = remember {
        runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(1, 100) ?: 100
        }.getOrDefault(100)
    }

    LaunchedEffect(Unit) {
        delay(950)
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
                    rollAngleDeg = rollAngleDeg * 0.82f + roll * 0.18f
                    pitchAngleDeg = pitchAngleDeg * 0.82f + pitch * 0.18f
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

    LaunchedEffect(
        previewViewRef, selectedLook, intensity, palette, manualTune,
        config.liveFilterPreview, config.vignetteAmount
    ) {
        val pv = previewViewRef ?: return@LaunchedEffect
        FilmShaderEngine.applyLiveEffect(
            view = pv,
            enabled = config.liveFilterPreview,
            look = selectedLook,
            intensity = intensity,
            palette = palette,
            manual = manualTune,
            vignetteAmount = config.vignetteAmount
        )
    }

    LaunchedEffect(boundCamera, currentZoom) {
        val cam = boundCamera ?: return@LaunchedEffect
        val maxZ = cam.cameraInfo.zoomState.value?.maxZoomRatio ?: 8f
        val minZ = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
        val target = currentZoom.coerceIn(minZ, maxZ)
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
            delay(1150)
            focusPoint = null
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2400)
            statusMessage = null
        }
    }

    val flashAlpha by animateFloatAsState(
        targetValue = if (shutterFlash) 0.88f else 0f,
        animationSpec = tween(130),
        label = "shutterFlash"
    )

    val imageCapture = remember {
        val resSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setResolutionSelector(resSelector)
            .setJpegQuality(98)
            .build()
    }

    LaunchedEffect(flashMode) {
        imageCapture.flashMode = flashMode
    }

    val currentFocalMm = (23f * currentZoom).roundToInt()
    val currentFocalLabel = "${currentFocalMm}mm"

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
                val shot = withContext(Dispatchers.Default) {
                    val bmp = ImageProcessor.decodeWithExifOrientation(context, uri) ?: return@withContext null
                    val realExif = ImageProcessor.extractRealExifFromUri(context, uri)
                    val (framed, exifText) = ImageProcessor.processAndFrame(
                        bmp, aspectMode, selectedLook, intensity, palette, manualTune, activeLut, currentFocalLabel, realExif, config
                    )
                    val savedUri = ImageProcessor.saveToGallery(context, framed, activeLut?.name ?: selectedLook.id)
                    CapturedShot(
                        id = System.currentTimeMillis(),
                        originalBitmap = bmp,
                        finalBitmap = framed,
                        uri = savedUri,
                        lookName = activeLut?.name ?: selectedLook.name,
                        exifSummary = exifText
                    )
                }
                isProcessing = false
                if (shot != null && shot.uri != null) {
                    sessionShots = listOf(shot) + sessionShots.take(11)
                    statusMessage = "Đã tráng phim & lưu vào Pictures/TartCam"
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
            delay(200)
            developStage = 2
            delay(200)
            developStage = 3
            delay(200)
            developStage = 0
            developingBitmap = null
        }
    }

    fun executeCapture() {
        soundEngine.playShutter(config.shutterSfx)
        scope.launch {
            shutterPressed = true
            shutterFlash = true
            delay(110)
            shutterPressed = false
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
                        val realExif = withContext(Dispatchers.Default) {
                            ImageProcessor.extractRealExif(bytes)
                        }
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

                        val shot = withContext(Dispatchers.Default) {
                            val (framed, exifText) = ImageProcessor.processAndFrame(
                                finalInput, aspectMode, selectedLook, intensity, palette, manualTune,
                                activeLut, currentFocalLabel, realExif, config
                            )
                            val savedUri = ImageProcessor.saveToGallery(context, framed, activeLut?.name ?: selectedLook.id)
                            CapturedShot(
                                id = System.currentTimeMillis(),
                                originalBitmap = finalInput,
                                finalBitmap = framed,
                                uri = savedUri,
                                lookName = activeLut?.name ?: selectedLook.name,
                                exifSummary = exifText
                            )
                        }
                        isProcessing = false
                        if (shot.uri != null) {
                            sessionShots = listOf(shot) + sessionShots.take(11)
                            config = config.copy(shotCounter = config.shotCounter + 1)
                            configStore.save(config)
                            statusMessage = "Đã lưu #${config.shotCounter - 1} • ${shot.lookName} • ${shot.exifSummary}"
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

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF060608))) {
        Scaffold(
            containerColor = Color(0xFF060608),
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Hasselblad / Leica Body Mode Selector
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF121216))
                            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(10.dp))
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
                                    color = if (selected) Color.White else Color(0xFF9CA3AF),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    // Pro Hardware Quick Switches
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        HardwarePill(
                            text = "2X",
                            active = doubleExpEnabled,
                            activeColor = activeAccent
                        ) {
                            doubleExpEnabled = !doubleExpEnabled
                            doubleExpFirstFrame = null
                            statusMessage = if (doubleExpEnabled) "Bật Phơi sáng kép (chụp 2 tấm chồng)" else "Tắt Phơi sáng kép"
                            soundEngine.triggerHaptic(false)
                        }

                        HardwarePill(
                            text = if (config.qualityMode == CaptureQualityMode.HQ) "HQ" else "FAST",
                            active = true,
                            activeColor = if (config.qualityMode == CaptureQualityMode.HQ) Color(0xFF22C55E) else Color(0xFFFACC15)
                        ) {
                            val next = if (config.qualityMode == CaptureQualityMode.HQ) CaptureQualityMode.FAST else CaptureQualityMode.HQ
                            config = config.copy(qualityMode = next)
                            configStore.save(config)
                            statusMessage = "Chất lượng: ${next.label}"
                            soundEngine.triggerHaptic(false)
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
                // PRO VIEWFINDER WITH PINCH-TO-ZOOM + TAP-TO-FOCUS + LIVE AGSL SHADER
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .pointerInput(Unit) {
                            detectTransformGestures { _, _, zoom, _ ->
                                if (abs(zoom - 1f) > 0.005f) {
                                    currentZoom = (currentZoom * zoom).coerceIn(1.0f, 6.0f)
                                }
                            }
                        }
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
                                    .padding(bottom = 26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.78f))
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

                    // Top Pro Telemetry Bar inside Viewfinder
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
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.Black.copy(alpha = 0.62f))
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(7.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(activeAccent))
                            Text(
                                "${config.logoText.uppercase()} · AF-C · #${String.format(Locale.US, "%04d", config.shotCounter)} · ${batteryPct}%",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (config.showLevel) {
                                val levelOk = abs(rollAngleDeg) < 1.5f
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        String.format(Locale.US, "%.1f°", abs(rollAngleDeg)),
                                        color = if (levelOk) Color(0xFF22C55E) else Color(0xFFD4D4D8),
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .clickable {
                                        val entries = GridMode.entries
                                        gridMode = entries[(entries.indexOf(gridMode) + 1) % entries.size]
                                        soundEngine.triggerHaptic(false)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Text("⊞${gridMode.label}", color = Color(0xFFD4D4D8), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (config.liveFilterPreview) activeAccent.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.62f))
                                        .border(1.dp, if (config.liveFilterPreview) activeAccent else Color.White.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
                                        .clickable {
                                            config = config.copy(liveFilterPreview = !config.liveFilterPreview)
                                            configStore.save(config)
                                            soundEngine.triggerHaptic(false)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        if (config.liveFilterPreview) "LIVE" else "RAW",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }

                    // Bottom Viewfinder Overlay: Focal Length Pills + Active Look Readout
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.Black.copy(alpha = 0.66f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                activeLut?.let { "3D LUT · ${it.name}" } ?: selectedLook.name,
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
                                .background(Color.Black.copy(alpha = 0.66f))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(99.dp))
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            FocalPreset.entries.forEach { preset ->
                                val active = abs(currentZoom - preset.zoomRatio) < 0.22f
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) activeAccent else Color.Transparent)
                                        .clickable {
                                            currentZoom = preset.zoomRatio
                                            soundEngine.triggerHaptic(false)
                                        }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        "${preset.mm}",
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
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.Black.copy(alpha = 0.66f))
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                currentFocalLabel,
                                color = activeAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.80f))
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Đang tráng phim HQ...", color = Color.White, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    statusMessage?.let { msg ->
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 42.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color(0xEE121216))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(99.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(msg, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // TACTILE EV MECHANICAL RULER DIAL (Hasselblad X2D II style)
                TactileEvDial(
                    ev = evStep,
                    accentColor = activeAccent,
                    onEvChange = { newEv ->
                        if (newEv != evStep) {
                            evStep = newEv
                            soundEngine.triggerHaptic(false)
                        }
                    },
                    onReset = {
                        evStep = 0f
                        soundEngine.triggerHaptic(false)
                    }
                )

                // PRO BOTTOM GRIP DECK (4 Inline Trays: FILM | 3D LUT | PALETTE | PRO LAB)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E0E12))
                        .border(0.5.dp, Color.White.copy(alpha = 0.06f))
                        .padding(top = 6.dp, bottom = 10.dp)
                ) {
                    // Tool Tray Tabs + Aspect Ratio Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ActiveToolTray.entries.forEach { tray ->
                                val sel = tray == activeTray
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (sel) activeAccent.copy(alpha = 0.22f) else Color(0xFF17171D))
                                        .border(1.dp, if (sel) activeAccent else Color.Transparent, RoundedCornerShape(7.dp))
                                        .clickable {
                                            activeTray = tray
                                            soundEngine.triggerHaptic(false)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        tray.label,
                                        color = if (sel) Color.White else Color(0xFF9CA3AF),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }

                        // Compact Aspect Ratio Cycle Pill
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF17171D))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(7.dp))
                                .clickable {
                                    val list = AspectRatioMode.entries
                                    aspectMode = list[(list.indexOf(aspectMode) + 1) % list.size]
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                aspectMode.shortLabel,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // INLINE TOOL TRAY CONTENT (Live adjustment while watching Viewfinder!)
                    Box(modifier = Modifier.fillMaxWidth().height(92.dp).padding(top = 6.dp)) {
                        when (activeTray) {
                            ActiveToolTray.FILM -> {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilterChipPill("All", brandFilter == null) { brandFilter = null }
                                        FilterChipPill("Leica", brandFilter == LookBrand.LEICA) { brandFilter = LookBrand.LEICA }
                                        FilterChipPill("XPan", brandFilter == LookBrand.HASSELBLAD) { brandFilter = LookBrand.HASSELBLAD }
                                        FilterChipPill("Film", brandFilter == LookBrand.FILM) { brandFilter = LookBrand.FILM }
                                        if (customLooks.isNotEmpty()) {
                                            FilterChipPill("Của tôi", brandFilter == LookBrand.CUSTOM) { brandFilter = LookBrand.CUSTOM }
                                        }
                                    }

                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(filteredLooks, key = { it.id }) { look ->
                                            val active = activeLut == null && look.id == selectedLook.id
                                            val borderColor = if (active) activeAccent else Color.White.copy(alpha = 0.10f)
                                            Box(
                                                modifier = Modifier
                                                    .width(106.dp)
                                                    .height(58.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(
                                                                Color(look.swatchHex).copy(alpha = if (active) 0.42f else 0.18f),
                                                                Color(look.accentHex2).copy(alpha = if (active) 0.45f else 0.22f),
                                                                Color(0xFF141418)
                                                            )
                                                        )
                                                    )
                                                    .border(if (active) 1.6.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
                                                    .clickable {
                                                        activeLut = null
                                                        selectedLook = look
                                                        soundEngine.triggerHaptic(false)
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxSize(),
                                                    verticalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            look.tag.uppercase(),
                                                            color = Color.White.copy(alpha = 0.72f),
                                                            fontSize = 8.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            maxLines = 1
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .size(7.dp)
                                                                .clip(CircleShape)
                                                                .background(Color(look.swatchHex))
                                                        )
                                                    }
                                                    Text(
                                                        look.name,
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            ActiveToolTray.LUT -> {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .height(68.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(activeAccent.copy(alpha = 0.16f))
                                            .border(1.dp, activeAccent, RoundedCornerShape(10.dp))
                                            .clickable { lutPicker.launch(arrayOf("*/*")) },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Nạp LUT", tint = activeAccent, modifier = Modifier.size(20.dp))
                                        Text("Nạp .CUBE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    }

                                    if (savedLutFiles.isEmpty()) {
                                        Text(
                                            "Chưa có 3D LUT nào.\nBấm Nạp .CUBE để thêm màu phim chuyên nghiệp từ máy.",
                                            color = Color(0xFF9CA3AF),
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        )
                                    } else {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (activeLut != null) {
                                                item {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(74.dp)
                                                            .height(68.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(Color(0xFF1A1A20))
                                                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                                                            .clickable {
                                                                activeLut = null
                                                                statusMessage = "Đã tắt 3D LUT"
                                                            },
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text("Tắt LUT", color = Color(0xFFD4D4D8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                            items(savedLutFiles, key = { it.name }) { file: File ->
                                                val isActive = activeLut?.fileName == file.name
                                                Column(
                                                    modifier = Modifier
                                                        .width(108.dp)
                                                        .height(68.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(if (isActive) Color(0xFF2B2412) else Color(0xFF18181E))
                                                        .border(1.3.dp, if (isActive) Color(0xFFFACC15) else Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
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
                                                        .padding(8.dp),
                                                    verticalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text("3D LUT", color = Color(0xFFFACC15), fontSize = 8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                                        Text(
                                                            "×",
                                                            color = Color(0xFF9CA3AF),
                                                            fontSize = 12.sp,
                                                            modifier = Modifier.clickable {
                                                                if (activeLut?.fileName == file.name) activeLut = null
                                                                Lut3DEngine.deleteLut(file)
                                                                savedLutFiles = Lut3DEngine.listSavedLuts(context)
                                                            }
                                                        )
                                                    }
                                                    Text(file.nameWithoutExtension, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            ActiveToolTray.PALETTE -> {
                                Row(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Palette2DPadCompact(
                                        offset = palette,
                                        accentColor = activeAccent,
                                        onChange = { palette = it }
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Cường độ màu", color = Color(0xFFD4D4D8), fontSize = 10.sp)
                                            Text("${(intensity * 100).toInt()}%", color = activeAccent, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                        }
                                        Slider(
                                            value = intensity,
                                            onValueChange = { intensity = it },
                                            valueRange = 0f..1f,
                                            modifier = Modifier.height(24.dp),
                                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = activeAccent)
                                        )
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                "Đặt lại Palette",
                                                color = Color(0xFF9CA3AF),
                                                fontSize = 10.sp,
                                                modifier = Modifier.clickable { palette = PaletteOffset(); intensity = 1f }
                                            )
                                            Text(
                                                "+ Lưu bộ lọc",
                                                color = Color(0xFF22C55E),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.clickable { showSaveRecipeDialog = true }
                                            )
                                        }
                                    }
                                }
                            }

                            ActiveToolTray.LAB -> {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    item {
                                        InlineLabCard("Tương phản", manualTune.contrast, -0.4f..0.5f, activeAccent) {
                                            manualTune = manualTune.copy(contrast = it)
                                        }
                                    }
                                    item {
                                        InlineLabCard("Ấm / Lạnh", manualTune.warmth, -0.4f..0.4f, activeAccent) {
                                            manualTune = manualTune.copy(warmth = it)
                                        }
                                    }
                                    item {
                                        InlineLabCard("Bão hòa", manualTune.saturation, -0.6f..0.6f, activeAccent) {
                                            manualTune = manualTune.copy(saturation = it)
                                        }
                                    }
                                    item {
                                        InlineLabCard("Mờ đen (Fade)", manualTune.fade, 0f..1f, activeAccent) {
                                            manualTune = manualTune.copy(fade = it)
                                        }
                                    }
                                    item {
                                        InlineLabCard("Sắc nét HQ", manualTune.sharpness, 0f..1f, activeAccent) {
                                            manualTune = manualTune.copy(sharpness = it)
                                        }
                                    }
                                    item {
                                        InlineLabCard("Hạt phim", config.grainAmount, 0f..0.8f, activeAccent) {
                                            config = config.copy(grainAmount = it)
                                            configStore.save(config)
                                        }
                                    }
                                    item {
                                        Column(
                                            modifier = Modifier
                                                .width(84.dp)
                                                .height(68.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF17261C))
                                                .border(1.dp, Color(0xFF22C55E), RoundedCornerShape(10.dp))
                                                .clickable { showSaveRecipeDialog = true },
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text("+ LƯU", color = Color(0xFF22C55E), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                            Text("Bộ lọc riêng", color = Color.White, fontSize = 9.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // SHUTTER DECK (Film Roll | Machined Shutter | Frame & Studio)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Film Roll Thumbnail
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A1A20))
                                .border(1.2.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                                .clickable {
                                    if (sessionShots.isNotEmpty()) reviewIndex = 0
                                    else photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val latest = sessionShots.firstOrNull()
                            if (latest != null) {
                                Image(
                                    bitmap = latest.finalBitmap.asImageBitmap(),
                                    contentDescription = "Cuộn phim",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(3.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.72f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text("${sessionShots.size}", color = Color.White, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                                }
                            } else {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = "Thư viện", tint = Color(0xFF9CA3AF))
                            }
                        }

                        // Machined Hardware Shutter Button
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .scale(shutterScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(Color(0xFF2B2B32), Color(0xFF141418))
                                    )
                                )
                                .border(2.5.dp, Color(0xFF71717A), CircleShape)
                                .clickable(enabled = !isProcessing && countdownSec == 0) { handleShutterClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(activeAccent)
                                    .border(1.5.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (doubleExpEnabled && doubleExpFirstFrame != null) "2/2" else config.logoText,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.SansSerif
                                )
                            }
                        }

                        // Frame & Studio Settings Button
                        Column(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1A1A20))
                                .border(1.2.dp, activeAccent.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .clickable { showStudioSheet = true },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = "Khung & Studio", tint = activeAccent, modifier = Modifier.size(20.dp))
                            Text("KHUNG", color = Color(0xFFD4D4D8), fontSize = 8.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }

        // SPLASH SCREEN
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(380))
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF060608)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(ColorLookLibrary.LeicaRed)
                            .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(config.logoText, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("Xin chào, ${config.brandName}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(".", color = ColorLookLibrary.LeicaRed, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(
                        "TART CAM v4.0 PRO MAX  ·  AGSL FILM ENGINE",
                        color = Color(0xFF71717A),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 2.sp
                    )
                }
            }
        }
    }

    // FILM ROLL LIGHTBOX WITH BEFORE / AFTER COMPARE
    if (reviewIndex in sessionShots.indices) {
        val shot = sessionShots[reviewIndex]
        var showOriginal by remember(shot.id) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { reviewIndex = -1 },
            containerColor = Color(0xFF0D0D11),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (showOriginal) "Ảnh gốc (Chưa tráng)" else "${shot.lookName} (${reviewIndex + 1}/${sessionShots.size})",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (showOriginal) "Xem Đã tráng" else "So sánh Gốc",
                        color = activeAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { showOriginal = !showOriginal }
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        bitmap = (if (showOriginal) shot.originalBitmap else shot.finalBitmap).asImageBitmap(),
                        contentDescription = "Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Text(shot.exifSummary, color = Color(0xFFA1A1AA), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    if (sessionShots.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(
                                onClick = { if (reviewIndex < sessionShots.lastIndex) reviewIndex++ },
                                enabled = reviewIndex < sessionShots.lastIndex
                            ) { Text("← Ảnh trước", color = Color.White) }
                            TextButton(
                                onClick = { if (reviewIndex > 0) reviewIndex-- },
                                enabled = reviewIndex > 0
                            ) { Text("Ảnh mới hơn →", color = Color.White) }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        shot.uri?.let { uri ->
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
                TextButton(onClick = { reviewIndex = -1 }) { Text("Đóng", color = Color(0xFFA1A1AA)) }
            }
        )
    }

    // SAVE CUSTOM FILTER RECIPE DIALOG
    if (showSaveRecipeDialog) {
        AlertDialog(
            onDismissRequest = { showSaveRecipeDialog = false },
            containerColor = Color(0xFF141418),
            title = { Text("Lưu thành bộ lọc cá nhân", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newRecipeName,
                    onValueChange = { newRecipeName = it },
                    label = { Text("Tên bộ lọc (vd: Vinh Phố Chiều)") },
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
                            accentHex2 = 0xFF065F46,
                            description = "Công thức màu cá nhân do bạn tự lưu.",
                            matrix3x3 = m,
                            contrast = (base.contrast + manualTune.contrast).coerceIn(0.6f, 1.8f),
                            brightness = base.brightness + palette.y * 36f,
                            saturation = (base.saturation + manualTune.saturation + palette.x * 0.45f).coerceIn(0f, 2f),
                            vignetteBoost = base.vignetteBoost,
                            shadowLift = (base.shadowLift + manualTune.fade * 0.14f).coerceIn(0f, 0.22f),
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

    // FRAME & STUDIO SETTINGS SHEET
    if (showStudioSheet) {
        ModalBottomSheet(
            onDismissRequest = { showStudioSheet = false },
            containerColor = Color(0xFF111116),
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
                Text("Tart Cam v4.0 — Khung ảnh & Cài đặt Studio", fontSize = 16.sp, fontWeight = FontWeight.Bold)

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

                Text("Chọn kiểu khung Watermark", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FrameStyle.entries) { style ->
                        val sel = config.frameStyle == style
                        Column(
                            modifier = Modifier
                                .width(132.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) activeAccent.copy(alpha = 0.18f) else Color(0xFF1A1A22))
                                .border(1.2.dp, if (sel) activeAccent else Color.White.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                                .clickable { config = config.copy(frameStyle = style); configStore.save(config) }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(style.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(style.subtitle, color = Color(0xFF9CA3AF), fontSize = 9.sp, lineHeight = 12.sp)
                        }
                    }
                }

                Text("Màu huy hiệu Logo", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BadgeStyle.entries.forEach { badge ->
                        FilterChip(
                            selected = config.badgeStyle == badge,
                            onClick = { config = config.copy(badgeStyle = badge); configStore.save(config) },
                            label = { Text(badge.label, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Hiệu ứng chụp & Tiếng màn trập cơ khí", fontSize = 12.sp, color = Color(0xFFA1A1AA))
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tự động đọc EXIF thật từ cảm biến", fontSize = 13.sp, color = Color.White)
                        Text("In đúng ISO, tốc độ màn trập, khẩu độ thực tế", fontSize = 10.sp, color = Color(0xFF9CA3AF))
                    }
                    Switch(checked = config.useRealExif, onCheckedChange = { config = config.copy(useRealExif = it); configStore.save(config) })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Thước cân bằng 2 trục X2D", fontSize = 13.sp, color = Color.White)
                    Switch(checked = config.showLevel, onCheckedChange = { config = config.copy(showLevel = it); configStore.save(config) })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hiển thị ngày chụp trên khung", fontSize = 13.sp, color = Color.White)
                    Switch(checked = config.showDate, onCheckedChange = { config = config.copy(showDate = it); configStore.save(config) })
                }

                Button(
                    onClick = { showStudioSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = activeAccent),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Hoàn tất", color = Color.White, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun TactileEvDial(
    ev: Float,
    accentColor: Color,
    onEvChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    var accumPx by remember { mutableFloatStateOf(0f) }
    val latestEv by rememberUpdatedState(ev)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0C0C10))
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { accumPx = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        accumPx += dragAmount
                        val stepPx = 18f
                        if (abs(accumPx) >= stepPx) {
                            val deltaSteps = (accumPx / stepPx).toInt()
                            accumPx -= deltaSteps * stepPx
                            val next = ((latestEv + deltaSteps * 0.25f) * 4f).roundToInt() / 4f
                            onEvChange(next.coerceIn(-2.0f, 2.0f))
                        }
                    }
                )
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            "EV ${if (ev > 0f) "+" else ""}${String.format(Locale.US, "%.2f", ev)}",
            color = if (abs(ev) > 0.05f) accentColor else Color(0xFF9CA3AF),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.clickable { onReset() }
        )

        Canvas(modifier = Modifier.weight(1f).height(16.dp).padding(horizontal = 12.dp)) {
            val w = size.width
            val h = size.height
            val ticks = 17 // -2.0 to +2.0 step 0.25
            for (i in 0 until ticks) {
                val x = w * i / (ticks - 1).toFloat()
                val isMajor = i % 4 == 0
                val tickH = if (isMajor) h * 0.85f else h * 0.45f
                drawLine(
                    color = if (i == 8) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.24f),
                    start = Offset(x, h - tickH),
                    end = Offset(x, h),
                    strokeWidth = if (isMajor) 2f else 1.2f
                )
            }
            val norm = (ev + 2f) / 4f
            val indicatorX = norm.coerceIn(0f, 1f) * w
            drawLine(accentColor, Offset(indicatorX, 0f), Offset(indicatorX, h), strokeWidth = 3f)
        }

        Text("KÉO EV", color = Color(0xFF71717A), fontSize = 8.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun InlineLabCard(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .width(126.dp)
            .height(68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF17171D))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFD4D4D8), fontSize = 10.sp, maxLines = 1)
            Text("${(value * 100).toInt()}", color = accentColor, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(22.dp),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accentColor)
        )
    }
}

@Composable
private fun Palette2DPadCompact(offset: PaletteOffset, accentColor: Color, onChange: (PaletteOffset) -> Unit) {
    Box(
        modifier = Modifier
            .size(80.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1A2332), Color(0xFF2B241E), Color(0xFF8A4519))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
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
            drawLine(Color.White.copy(alpha = 0.22f), Offset(w / 2f, 0f), Offset(w / 2f, h), 1f)
            drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, h / 2f), Offset(w, h / 2f), 1f)
            val px = ((offset.x + 1f) / 2f) * w
            val py = ((1f - offset.y) / 2f) * h
            drawCircle(accentColor, radius = 7f, center = Offset(px, py))
            drawCircle(Color.White, radius = 7f, center = Offset(px, py), style = Stroke(width = 1.8f))
        }
    }
}

@Composable
private fun HardwarePill(text: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.20f) else Color(0xFF15151A))
            .border(1.dp, if (active) activeColor.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            color = if (active) activeColor else Color(0xFF9CA3AF),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun TopIconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(31.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF15151A))
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color.White else Color(0xFF1A1A21))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, color = if (selected) Color.Black else Color(0xFF9CA3AF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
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
        val maskColor = Color(0xCC040406)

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
            style = Stroke(width = 1.4f)
        )

        val gridColor = Color.White.copy(alpha = 0.22f)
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
            val isRollLevel = abs(rollAngleDeg) < 1.5f
            val isPitchLevel = abs(pitchAngleDeg) < 3.0f
            val lvlColor = if (isRollLevel && isPitchLevel) Color(0xFF22C55E) else Color.White.copy(alpha = 0.56f)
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
            drawRect(color = accentColor, topLeft = Offset(pt.x - r, pt.y - r), size = Size(r * 2, r * 2), style = Stroke(width = 2.2f))
        }
    }
}
