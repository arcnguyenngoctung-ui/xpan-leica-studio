package com.personal.xpanleica.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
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
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val configStore = remember { ConfigStore(context) }
    val soundEngine = remember { MechanicalSoundEngine(context) }

    var config by remember { mutableStateOf(configStore.load()) }
    var aspectMode by remember { mutableStateOf(AspectRatioMode.XPAN_65_24) }
    var selectedLook by remember { mutableStateOf(ColorLookLibrary.ALL.first()) }
    var brandFilter by remember { mutableStateOf<LookBrand?>(null) } // null = All
    var intensity by remember { mutableFloatStateOf(1f) }
    var gridMode by remember { mutableStateOf(GridMode.THIRDS) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var shutterFlash by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val flashAlpha by animateFloatAsState(
        targetValue = if (shutterFlash) 0.9f else 0f,
        animationSpec = tween(160),
        label = "shutterFlash"
    )

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    // Gallery photo picker so user can also apply Leica/XPan looks to existing photos
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                val savedUri = withContext(Dispatchers.Default) {
                    val bmp = ImageProcessor.decodeWithExifOrientation(context, uri) ?: return@withContext null
                    val framed = ImageProcessor.processAndFrame(bmp, aspectMode, selectedLook, intensity, config)
                    ImageProcessor.saveToGallery(context, framed, selectedLook.id)
                }
                isProcessing = false
                statusMessage = if (savedUri != null) {
                    "Đã lưu ảnh (${selectedLook.name}) vào Thư viện!"
                } else {
                    "Không thể xử lý ảnh đã chọn."
                }
            }
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2600)
            statusMessage = null
        }
    }

    val filteredLooks = remember(brandFilter) {
        if (brandFilter == null) ColorLookLibrary.ALL
        else ColorLookLibrary.ALL.filter { it.brand == brandFilter }
    }

    Scaffold(
        containerColor = Color(0xFF09090B),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ColorLookLibrary.LeicaRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("XL", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("XPAN × LEICA", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "${aspectMode.label} • ${selectedLook.name}",
                            color = Color(0xFFA1A1AA),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = {
                            val values = GridMode.entries
                            gridMode = values[(values.indexOf(gridMode) + 1) % values.size]
                            soundEngine.triggerHaptic(false)
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF18181B))
                    ) {
                        Icon(Icons.Default.GridOn, contentDescription = "Grid", tint = Color.White, modifier = Modifier.size(18.dp))
                    }

                    IconButton(
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                CameraSelector.LENS_FACING_FRONT
                            } else {
                                CameraSelector.LENS_FACING_BACK
                            }
                            soundEngine.triggerHaptic(false)
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF18181B))
                    ) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = "Flip Camera", tint = Color.White, modifier = Modifier.size(18.dp))
                    }

                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF18181B))
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = "Cá nhân hóa", tint = ColorLookLibrary.HasselOrange, modifier = Modifier.size(18.dp))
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
            // === VIEWFINDER WITH LIVE ASPECT RATIO MASK ===
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                CameraPreviewView(
                    lensFacing = lensFacing,
                    imageCapture = imageCapture,
                    lifecycleOwner = lifecycleOwner,
                    modifier = Modifier.fillMaxSize()
                )

                // Dark matte letterbox mask & composition grid matching chosen aspect ratio
                ViewfinderOverlay(aspectRatio = aspectMode.ratio, gridMode = gridMode)

                // Shutter flash
                if (flashAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = flashAlpha))
                    )
                }

                // Processing indicator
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

                // Toast status pill
                statusMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xEE18181B))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(msg, color = Color.White, fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // === BOTTOM CONTROL DECK ===
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF121215))
                    .padding(top = 10.dp, bottom = 14.dp)
            ) {
                // Brand filter + Intensity row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChipPill("Tất cả", brandFilter == null) { brandFilter = null }
                        FilterChipPill("Leica (6)", brandFilter == LookBrand.LEICA) { brandFilter = LookBrand.LEICA }
                        FilterChipPill("XPan (4)", brandFilter == LookBrand.HASSELBLAD) { brandFilter = LookBrand.HASSELBLAD }
                    }
                    Text(
                        "Màu ${(intensity * 100).toInt()}%",
                        color = Color(0xFFA1A1AA),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // 10 Color Looks Strip
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                .width(114.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) Color(0xFF1F1B1D) else Color(0xFF18181C))
                                .border(1.2.dp, borderColor, RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedLook = look
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(look.swatchHex))
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    look.tag,
                                    color = Color(0xFFA1A1AA),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(4.dp))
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

                // Aspect Ratio Selector Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AspectRatioMode.entries.forEach { mode ->
                        val active = mode == aspectMode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) ColorLookLibrary.HasselOrange.copy(alpha = 0.2f) else Color(0xFF18181C))
                                .border(
                                    1.dp,
                                    if (active) ColorLookLibrary.HasselOrange else Color.White.copy(alpha = 0.08f),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    aspectMode = mode
                                    soundEngine.triggerHaptic(false)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                mode.shortLabel,
                                color = if (active) Color(0xFFFF944D) else Color(0xFFA1A1AA),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Bottom Shutter Bar: Gallery Import | Red Shutter | Personalize Shortcut
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Import from Gallery
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E1E24))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Mở ảnh", tint = Color.White)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text("Mở ảnh", color = Color(0xFFA1A1AA), fontSize = 10.sp)
                    }

                    // Tactile Leica Red Shutter Button
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A1A1E))
                            .border(2.5.dp, Color(0xFF71717A), CircleShape)
                            .clickable(enabled = !isProcessing) {
                                soundEngine.playShutter(config.shutterSfx)
                                scope.launch {
                                    shutterFlash = true
                                    delay(140)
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
                                                val savedUri = withContext(Dispatchers.Default) {
                                                    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                                                    val rotated = ImageProcessor.rotateBitmap(raw, rotation)
                                                    val framed = ImageProcessor.processAndFrame(rotated, aspectMode, selectedLook, intensity, config)
                                                    ImageProcessor.saveToGallery(context, framed, selectedLook.id)
                                                }
                                                isProcessing = false
                                                statusMessage = if (savedUri != null) {
                                                    "Đã lưu ảnh ${aspectMode.shortLabel} • ${selectedLook.name}!"
                                                } else {
                                                    "Lỗi khi lưu ảnh vào Thư viện."
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            isProcessing = false
                                            statusMessage = "Lỗi chụp ảnh: ${exception.message}"
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(ColorLookLibrary.LeicaRed),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            )
                        }
                    }

                    // Personalize / Brand Studio
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E1E24))
                                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "Chữ ký", tint = ColorLookLibrary.HasselOrange)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text("Chữ ký", color = Color(0xFFA1A1AA), fontSize = 10.sp)
                    }
                }
            }
        }
    }

    // === PERSONALIZATION BOTTOM SHEET ===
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
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Cá nhân hóa khung & quang học", fontSize = 16.sp, fontWeight = FontWeight.Bold)

                OutlinedTextField(
                    value = config.brandName,
                    onValueChange = { config = config.copy(brandName = it); configStore.save(config) },
                    label = { Text("Tên thương hiệu / Chữ ký cá nhân") },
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

                Text("Kiểu khung Watermark", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FrameStyle.entries.forEach { style ->
                        val active = config.frameStyle == style
                        FilterChip(
                            selected = active,
                            onClick = { config = config.copy(frameStyle = style); configStore.save(config) },
                            label = { Text(style.label.substringBefore(" "), fontSize = 11.sp) }
                        )
                    }
                }

                Text("Âm thanh màn trập", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShutterSfxStyle.entries.forEach { sfx ->
                        val active = config.shutterSfx == sfx
                        FilterChip(
                            selected = active,
                            onClick = {
                                config = config.copy(shutterSfx = sfx)
                                configStore.save(config)
                                soundEngine.playShutter(sfx)
                            },
                            label = { Text(sfx.label.substringBefore(" "), fontSize = 11.sp) }
                        )
                    }
                }

                Text("Cường độ bộ màu: ${(intensity * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Slider(value = intensity, onValueChange = { intensity = it }, valueRange = 0f..1f)

                Text("Hạt phim (Grain): ${(config.grainAmount * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Slider(
                    value = config.grainAmount,
                    onValueChange = { config = config.copy(grainAmount = it); configStore.save(config) },
                    valueRange = 0f..0.8f
                )

                Text("Tối góc (Vignette): ${(config.vignetteAmount * 100).toInt()}%", fontSize = 12.sp, color = Color(0xFFA1A1AA))
                Slider(
                    value = config.vignetteAmount,
                    onValueChange = { config = config.copy(vignetteAmount = it); configStore.save(config) },
                    valueRange = 0f..0.8f
                )

                Button(
                    onClick = { showSettingsSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = ColorLookLibrary.LeicaRed),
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
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color.White else Color(0xFF1D1D22))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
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
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        },
        update = { previewView ->
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                }
            }, ContextCompat.getMainExecutor(context))
        }
    )
}

@Composable
private fun ViewfinderOverlay(aspectRatio: Float, gridMode: GridMode) {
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

        // Draw matte letterbox bars around the active XPan / Leica frame
        if (top > 1f) {
            drawRect(maskColor, Offset(0f, 0f), androidx.compose.ui.geometry.Size(w, top))
            drawRect(maskColor, Offset(0f, top + frameH), androidx.compose.ui.geometry.Size(w, h - (top + frameH)))
        }
        if (left > 1f) {
            drawRect(maskColor, Offset(0f, top), androidx.compose.ui.geometry.Size(left, frameH))
            drawRect(maskColor, Offset(left + frameW, top), androidx.compose.ui.geometry.Size(w - (left + frameW), frameH))
        }

        // Crisp hairline border around frame
        drawRect(
            color = Color.White.copy(alpha = 0.35f),
            topLeft = Offset(left, top),
            size = androidx.compose.ui.geometry.Size(frameW, frameH),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f)
        )

        // Composition grid lines
        val gridColor = Color.White.copy(alpha = 0.25f)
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
                drawLine(ColorLookLibrary.HasselOrange, Offset(cx - arm, cy), Offset(cx + arm, cy), 2f)
                drawLine(ColorLookLibrary.HasselOrange, Offset(cx, cy - arm), Offset(cx, cy + arm), 2f)
            }
            GridMode.OFF -> Unit
        }
    }
}
