package com.personal.xpanleica.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.personal.xpanleica.model.*
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

object ImageProcessor {

    fun extractRealExif(bytes: ByteArray): RealExifData {
        return runCatching {
            ByteArrayInputStream(bytes).use { stream ->
                readExifFromInterface(ExifInterface(stream))
            }
        }.getOrDefault(RealExifData())
    }

    fun extractRealExifFromUri(context: Context, uri: Uri): RealExifData {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                readExifFromInterface(ExifInterface(stream))
            } ?: RealExifData()
        }.getOrDefault(RealExifData())
    }

    private fun readExifFromInterface(exif: ExifInterface): RealExifData {
        val isoRaw = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
            ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
        val iso = isoRaw?.toIntOrNull()?.let { "ISO $it" }

        val fNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
        val aperture = if (fNum > 0.0) String.format(Locale.US, "f/%.1f", fNum) else null

        val exp = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, -1.0)
        val shutter = when {
            exp <= 0.0 -> null
            exp >= 1.0 -> String.format(Locale.US, "%.1fs", exp)
            else -> "1/${(1.0 / exp).roundToInt().coerceAtLeast(1)}s"
        }

        val fl35 = exif.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, -1)
        val focalMm = if (fl35 > 0) "${fl35}mm" else null

        return RealExifData(focalMm = focalMm, aperture = aperture, shutter = shutter, iso = iso)
    }

    fun decodeWithExifOrientation(context: Context, uri: Uri): Bitmap? {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: return null

        val orientation = context.contentResolver.openInputStream(uri)?.use { stream: InputStream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        return if (degrees != 0f) rotateBitmap(raw, degrees) else raw
    }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun blendDoubleExposure(frame1: Bitmap, frame2: Bitmap): Bitmap {
        val w = frame2.width
        val h = frame2.height
        val scaled1 = if (frame1.width == w && frame1.height == h) frame1
        else Bitmap.createScaledBitmap(frame1, w, h, true)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val p1 = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(scaled1, 0f, 0f, p1)

        val p2 = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            alpha = 185
        }
        canvas.drawBitmap(frame2, 0f, 0f, p2)
        return out
    }

    fun buildColorMatrix(
        look: ColorLook,
        intensity: Float,
        palette: PaletteOffset = PaletteOffset(),
        manual: ManualColorTune = ManualColorTune()
    ): ColorMatrix {
        val mix = intensity.coerceIn(0f, 1f)
        val m = look.matrix3x3

        val blended = floatArrayOf(
            1f + (m[0] - 1f) * mix, m[1] * mix, m[2] * mix, 0f, 0f,
            m[3] * mix, 1f + (m[4] - 1f) * mix, m[5] * mix, 0f, 0f,
            m[6] * mix, m[7] * mix, 1f + (m[8] - 1f) * mix, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )

        val result = ColorMatrix(blended)

        val warmR = 1f + manual.warmth * 0.28f
        val warmB = 1f - manual.warmth * 0.28f
        val tintG = 1f - manual.tint * 0.22f
        val wbMatrix = ColorMatrix(
            floatArrayOf(
                warmR, 0f, 0f, 0f, 0f,
                0f, tintG, 0f, 0f, 0f,
                0f, 0f, warmB, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(wbMatrix)

        val baseSat = if (look.isBw) 1f - mix else 1f + (look.saturation - 1f) * mix
        val targetSat = (baseSat + palette.x * 0.45f + manual.saturation).coerceIn(0f, 2.2f)
        val satMatrix = ColorMatrix().apply { setSaturation(targetSat) }
        result.postConcat(satMatrix)

        val c = (1f + (look.contrast - 1f) * mix + manual.contrast).coerceIn(0.55f, 1.85f)
        val bShift = look.brightness * mix + palette.y * 36f
        val t = (1f - c) * 128f + bShift
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(contrastMatrix)
        return result
    }

    fun processAndFrame(
        source: Bitmap,
        aspectMode: AspectRatioMode,
        look: ColorLook,
        intensity: Float,
        palette: PaletteOffset,
        manual: ManualColorTune,
        activeLut: CubeLut?,
        focalLabel: String,
        realExif: RealExifData,
        config: PersonalConfig
    ): Pair<Bitmap, String> {
        val cropped = cropToRatio(source, aspectMode.ratio, config.qualityMode.maxEdgePx)
        val photoW = cropped.width
        val photoH = cropped.height

        var graded = Bitmap.createBitmap(photoW, photoH, Bitmap.Config.ARGB_8888)
        val gCanvas = Canvas(graded)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(buildColorMatrix(look, intensity, palette, manual))
        gCanvas.drawBitmap(cropped, 0f, 0f, paint)

        applyFilmCurveAndSplitTone(graded, look, intensity, manual.fade)

        if (activeLut != null) {
            graded = Lut3DEngine.applyCubeLut(graded, activeLut, intensity)
        }

        if (manual.sharpness > 0.05f && config.qualityMode == CaptureQualityMode.HQ) {
            graded = applyFastSharpen(graded, manual.sharpness * 0.55f)
        }

        if (config.grainAmount > 0.02f) {
            applyFilmicGrain(graded, config.grainAmount)
        }

        val totalVignette = (config.vignetteAmount + look.vignetteBoost * intensity).coerceIn(0f, 1f)
        if (totalVignette > 0.02f) {
            val vCanvas = Canvas(graded)
            val cx = photoW / 2f
            val cy = photoH / 2f
            val outerR = hypot(cx.toDouble(), cy.toDouble()).toFloat() * 1.06f
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, outerR,
                    intArrayOf(Color.TRANSPARENT, Color.argb((totalVignette * 190).roundToInt(), 0, 0, 0)),
                    floatArrayOf(0.35f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            vCanvas.drawRect(0f, 0f, photoW.toFloat(), photoH.toFloat(), vigPaint)
        }

        val flOut = if (config.useRealExif && realExif.focalMm != null) realExif.focalMm else focalLabel
        val apOut = if (config.useRealExif && realExif.aperture != null) realExif.aperture else config.aperture
        val shOut = if (config.useRealExif && realExif.shutter != null) realExif.shutter else config.shutter
        val isoOut = if (config.useRealExif && realExif.iso != null) realExif.iso else config.iso
        val exifSummary = "FL $flOut   $apOut   $shOut   $isoOut"

        if (config.frameStyle == FrameStyle.NONE) {
            return Pair(graded, exifSummary)
        }

        val lookDisplay = activeLut?.name ?: look.name
        val framed = if (config.frameStyle == FrameStyle.LUNA_MAGAZINE) {
            drawLunaMagazineFrame(graded, lookDisplay, exifSummary, config)
        } else {
            drawClassicFrame(graded, lookDisplay, "$apOut  $shOut  $isoOut", config)
        }
        return Pair(framed, exifSummary)
    }

    private fun applyFilmCurveAndSplitTone(
        bitmap: Bitmap,
        look: ColorLook,
        intensity: Float,
        fadeExtra: Float
    ) {
        val mix = intensity.coerceIn(0f, 1f)
        val lift = (look.shadowLift * mix + fadeExtra * 0.14f).coerceIn(0f, 0.22f)
        val roll = (look.highlightRoll * mix).coerceIn(0f, 0.30f)

        val lutR = IntArray(256)
        val lutG = IntArray(256)
        val lutB = IntArray(256)

        for (i in 0..255) {
            val x = i / 255f
            val base = x * (1f - lift) + lift - roll * x * x * (1f - x) * 0.85f
            val shW = (1f - (x / 0.55f).coerceIn(0f, 1f)) * mix
            val hiW = ((x - 0.45f) / 0.55f).coerceIn(0f, 1f) * mix

            val r = (base + look.shadowTintR * shW + look.highlightTintR * hiW).coerceIn(0f, 1f)
            val g = (base + look.shadowTintG * shW + look.highlightTintG * hiW).coerceIn(0f, 1f)
            val b = (base + look.shadowTintB * shW + look.highlightTintB * hiW).coerceIn(0f, 1f)

            lutR[i] = (r * 255f).roundToInt()
            lutG[i] = (g * 255f).roundToInt()
            lutB[i] = (b * 255f).roundToInt()
        }

        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = lutR[(px shr 16) and 0xFF]
            val g = lutG[(px shr 8) and 0xFF]
            val b = lutB[px and 0xFF]
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun drawLunaMagazineFrame(
        photo: Bitmap,
        lookDisplay: String,
        exifSummary: String,
        config: PersonalConfig
    ): Bitmap {
        val photoW = photo.width
        val photoH = photo.height
        val padSide = (photoW * 0.048f).roundToInt()
        val padTop = max(116, (photoW * 0.118f).roundToInt())
        val padBottom = max(136, (photoW * 0.138f).roundToInt())

        val outW = photoW + padSide * 2
        val outH = photoH + padTop + padBottom

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.parseColor("#FAF9F6"))

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18000000")
            style = Paint.Style.STROKE
            strokeWidth = max(2f, photoW * 0.0012f)
        }
        canvas.drawBitmap(photo, padSide.toFloat(), padTop.toFloat(), null)
        canvas.drawRect(
            padSide.toFloat(),
            padTop.toFloat(),
            (padSide + photoW).toFloat(),
            (padTop + photoH).toFloat(),
            borderPaint
        )

        val centerX = outW / 2f
        val topPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#141416")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = max(26f, padTop * 0.25f)
            letterSpacing = 0.30f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            config.brandName.ifBlank { "TUNGFART" }.uppercase(),
            centerX,
            padTop * 0.58f,
            topPaint
        )

        val deviceLabel = "${Build.MANUFACTURER.uppercase()} ${Build.MODEL.uppercase()}"
        val modelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18181B")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = max(22f, padBottom * 0.175f)
            letterSpacing = 0.06f
            textAlign = Paint.Align.CENTER
        }
        val exifPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#71717A")
            typeface = Typeface.MONOSPACE
            textSize = max(16f, padBottom * 0.125f)
            textAlign = Paint.Align.CENTER
        }

        val baseY = padTop + photoH + padBottom * 0.44f
        canvas.drawText("${config.logoText.uppercase()}  ·  $deviceLabel", centerX, baseY, modelPaint)

        val dateStr = if (config.showDate) "  ·  ${SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())}" else ""
        canvas.drawText("$exifSummary   ·   $lookDisplay$dateStr", centerX, baseY + padBottom * 0.24f, exifPaint)

        return result
    }

    private fun drawClassicFrame(
        photo: Bitmap,
        lookDisplay: String,
        exifShort: String,
        config: PersonalConfig
    ): Bitmap {
        val photoW = photo.width
        val photoH = photo.height
        val padSide = when (config.frameStyle) {
            FrameStyle.POLAROID -> (photoW * 0.055f).roundToInt()
            else -> (photoW * 0.032f).roundToInt()
        }
        val padTop = when (config.frameStyle) {
            FrameStyle.XPAN_FILM -> (photoW * 0.044f).roundToInt()
            FrameStyle.POLAROID -> (photoW * 0.055f).roundToInt()
            else -> padSide
        }
        val footerH = when (config.frameStyle) {
            FrameStyle.POLAROID -> max(140, (photoW * 0.145f).roundToInt())
            else -> max(96, (photoW * 0.096f).roundToInt())
        }

        val outW = photoW + padSide * 2
        val outH = photoH + padTop + footerH

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        val isLight = config.frameStyle == FrameStyle.LEICA_WHITE || config.frameStyle == FrameStyle.POLAROID
        val bgColor = when (config.frameStyle) {
            FrameStyle.LEICA_WHITE -> Color.parseColor("#F8F8F6")
            FrameStyle.POLAROID -> Color.parseColor("#FDFDFB")
            FrameStyle.HASSELBLAD_DARK -> Color.parseColor("#0D0D10")
            FrameStyle.XPAN_FILM -> Color.parseColor("#070708")
            else -> Color.BLACK
        }
        canvas.drawColor(bgColor)
        canvas.drawBitmap(photo, padSide.toFloat(), padTop.toFloat(), null)

        if (config.frameStyle == FrameStyle.XPAN_FILM) {
            val filmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E08B36")
                typeface = Typeface.MONOSPACE
                textSize = max(18f, padTop * 0.36f)
            }
            val topY = padTop * 0.62f
            canvas.drawText("▲ 35A   TART XPAN 65×24", padSide.toFloat(), topY, filmPaint)
            filmPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${lookDisplay.uppercase()}   36A ▲", (outW - padSide).toFloat(), topY, filmPaint)
        }

        val primaryColor = if (isLight) Color.parseColor("#111113") else Color.parseColor("#F4F4F5")
        val mutedColor = if (isLight) Color.parseColor("#6B7280") else Color.parseColor("#A1A1AA")
        val centerY = padTop + photoH + footerH * 0.52f
        val titleSize = max(22f, footerH * (if (config.frameStyle == FrameStyle.POLAROID) 0.18f else 0.23f))
        val subSize = max(16f, footerH * (if (config.frameStyle == FrameStyle.POLAROID) 0.125f else 0.16f))

        var leftX = padSide.toFloat()
        if (config.badgeStyle != BadgeStyle.NONE) {
            val radius = max(18f, footerH * (if (config.frameStyle == FrameStyle.POLAROID) 0.14f else 0.19f))
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (config.badgeStyle) {
                    BadgeStyle.TART_RED -> Color.parseColor("#E21B24")
                    BadgeStyle.TART_ORANGE -> Color.parseColor("#FF6B00")
                    BadgeStyle.MONO -> if (isLight) Color.parseColor("#18181B") else Color.parseColor("#E4E4E7")
                    BadgeStyle.NONE -> Color.TRANSPARENT
                }
            }
            canvas.drawCircle(leftX + radius, centerY, radius, badgePaint)

            val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (config.badgeStyle == BadgeStyle.MONO && !isLight) Color.BLACK else Color.WHITE
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textSize = radius * 0.56f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(config.logoText.ifBlank { "Tart" }, leftX + radius, centerY + radius * 0.20f, logoPaint)
            leftX += radius * 2 + footerH * 0.15f
        }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = titleSize
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            typeface = Typeface.MONOSPACE
            textSize = subSize
        }

        canvas.drawText(config.brandName.ifBlank { "TUNGFART" }.uppercase(), leftX, centerY - subSize * 0.15f, titlePaint)
        canvas.drawText(config.lensTag, leftX, centerY + subSize * 1.15f, subPaint)

        val rightX = (outW - padSide).toFloat()
        val exifPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = titleSize * 0.86f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(exifShort, rightX, centerY - subSize * 0.15f, exifPaint)

        if (config.showDate) {
            val dateStr = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
            subPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("$lookDisplay • $dateStr", rightX, centerY + subSize * 1.15f, subPaint)
        }

        return result
    }

    private fun cropToRatio(source: Bitmap, targetRatio: Float, maxEdge: Int): Bitmap {
        val srcRatio = source.width.toFloat() / source.height.toFloat()
        val cropW: Int
        val cropH: Int
        val cropX: Int
        val cropY: Int

        if (srcRatio > targetRatio) {
            cropH = source.height
            cropW = (source.height * targetRatio).roundToInt().coerceAtMost(source.width)
            cropX = (source.width - cropW) / 2
            cropY = 0
        } else {
            cropW = source.width
            cropH = (source.width / targetRatio).roundToInt().coerceAtMost(source.height)
            cropX = 0
            cropY = (source.height - cropH) / 2
        }

        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        return if (max(cropW, cropH) > maxEdge) {
            val scale = maxEdge.toFloat() / max(cropW, cropH).toFloat()
            Bitmap.createScaledBitmap(cropped, (cropW * scale).roundToInt(), (cropH * scale).roundToInt(), true)
        } else {
            cropped
        }
    }

    private fun applyFastSharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        val input = IntArray(w * h)
        val output = IntArray(w * h)
        src.getPixels(input, 0, w, 0, 0, w, h)
        input.copyInto(output)

        val a = amount.coerceIn(0f, 0.85f)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val i = row + x
                val c = input[i]
                val t = input[i - w]
                val b = input[i + w]
                val l = input[i - 1]
                val r = input[i + 1]

                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val avgR = (((t shr 16) and 0xFF) + ((b shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF)) shr 2
                val avgG = (((t shr 8) and 0xFF) + ((b shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF)) shr 2
                val avgB = ((t and 0xFF) + (b and 0xFF) + (l and 0xFF) + (r and 0xFF)) shr 2

                val nr = (cr + (cr - avgR) * a).roundToInt().coerceIn(0, 255)
                val ng = (cg + (cg - avgG) * a).roundToInt().coerceIn(0, 255)
                val nb = (cb + (cb - avgB) * a).roundToInt().coerceIn(0, 255)
                output[i] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        val res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        res.setPixels(output, 0, w, 0, 0, w, h)
        return res
    }

    private fun applyFilmicGrain(bitmap: Bitmap, amount: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val strength = (amount * 34f).roundToInt()
        if (strength <= 0) return

        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = (r * 77 + g * 150 + b * 29) shr 8
            val midWeight = 1f - kotlin.math.abs(lum - 128) / 145f
            val s = (strength * midWeight.coerceIn(0.25f, 1f)).roundToInt().coerceAtLeast(1)
            val n = Random.nextInt(-s, s + 1)
            pixels[i] = (0xFF shl 24) or
                ((r + n).coerceIn(0, 255) shl 16) or
                ((g + n).coerceIn(0, 255) shl 8) or
                (b + n).coerceIn(0, 255)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    fun saveToGallery(context: Context, bitmap: Bitmap, lookId: String): Uri? {
        val filename = "TartCam_${lookId}_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TartCam")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 97, out)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
