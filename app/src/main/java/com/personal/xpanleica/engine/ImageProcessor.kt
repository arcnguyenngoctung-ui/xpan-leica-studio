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
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

object ImageProcessor {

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

    fun buildColorMatrix(look: ColorLook, intensity: Float): ColorMatrix {
        val mix = intensity.coerceIn(0f, 1f)
        val m = look.matrix3x3

        val blended = floatArrayOf(
            1f + (m[0] - 1f) * mix, m[1] * mix, m[2] * mix, 0f, 0f,
            m[3] * mix, 1f + (m[4] - 1f) * mix, m[5] * mix, 0f, 0f,
            m[6] * mix, m[7] * mix, 1f + (m[8] - 1f) * mix, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )

        val result = ColorMatrix(blended)

        val targetSat = if (look.isBw) 1f - mix else 1f + (look.saturation - 1f) * mix
        val satMatrix = ColorMatrix().apply { setSaturation(targetSat.coerceIn(0f, 2f)) }
        result.postConcat(satMatrix)

        val c = 1f + (look.contrast - 1f) * mix
        val t = (1f - c) * 128f + look.brightness * mix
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
        config: PersonalConfig
    ): Bitmap {
        val cropped = cropToRatio(source, aspectMode.ratio)
        val photoW = cropped.width
        val photoH = cropped.height

        val graded = Bitmap.createBitmap(photoW, photoH, Bitmap.Config.ARGB_8888)
        val gCanvas = Canvas(graded)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.colorFilter = ColorMatrixColorFilter(buildColorMatrix(look, intensity))
        gCanvas.drawBitmap(cropped, 0f, 0f, paint)

        if (config.grainAmount > 0.02f) {
            applyGrain(graded, config.grainAmount)
        }

        val totalVignette = (config.vignetteAmount + look.vignetteBoost * intensity).coerceIn(0f, 1f)
        if (totalVignette > 0.02f) {
            val cx = photoW / 2f
            val cy = photoH / 2f
            val outerR = hypot(cx.toDouble(), cy.toDouble()).toFloat() * 1.06f
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, outerR,
                    intArrayOf(Color.TRANSPARENT, Color.argb((totalVignette * 185).roundToInt(), 0, 0, 0)),
                    floatArrayOf(0.36f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            gCanvas.drawRect(0f, 0f, photoW.toFloat(), photoH.toFloat(), vigPaint)
        }

        if (config.frameStyle == FrameStyle.NONE) {
            return graded
        }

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
            FrameStyle.HASSELBLAD_DARK -> Color.parseColor("#0E0E11")
            FrameStyle.XPAN_FILM -> Color.parseColor("#070708")
            FrameStyle.NONE -> Color.BLACK
        }
        canvas.drawColor(bgColor)
        canvas.drawBitmap(graded, padSide.toFloat(), padTop.toFloat(), null)

        if (config.frameStyle == FrameStyle.XPAN_FILM) {
            val filmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E08B36")
                typeface = Typeface.MONOSPACE
                textSize = max(18f, padTop * 0.36f)
            }
            val topY = padTop * 0.62f
            canvas.drawText("▲ 35A   XPAN 65×24", padSide.toFloat(), topY, filmPaint)
            filmPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${look.name.uppercase()}   36A ▲", (outW - padSide).toFloat(), topY, filmPaint)
        }

        val primaryColor = if (isLight) Color.parseColor("#111113") else Color.parseColor("#F4F4F5")
        val mutedColor = if (isLight) Color.parseColor("#6B7280") else Color.parseColor("#A1A1AA")
        val centerY = padTop + photoH + footerH * 0.52f
        val titleSize = max(22f, footerH * (if (config.frameStyle == FrameStyle.POLAROID) 0.18f else 0.23f))
        val subSize = max(16f, footerH * (if (config.frameStyle == FrameStyle.POLAROID) 0.125f else 0.16f))

        var leftX = padSide.toFloat()
        if (config.badgeStyle != BadgeStyle.NONE) {
            val radius = max(14f, footerH * (if (config.frameStyle == FrameStyle.POLAROID) 0.13f else 0.17f))
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (config.badgeStyle) {
                    BadgeStyle.LEICA_RED -> Color.parseColor("#E21B24")
                    BadgeStyle.HASSELBLAD_ORANGE -> Color.parseColor("#FF6B00")
                    BadgeStyle.MONO -> if (isLight) Color.parseColor("#18181B") else Color.parseColor("#E4E4E7")
                    BadgeStyle.NONE -> Color.TRANSPARENT
                }
            }
            canvas.drawCircle(leftX + radius, centerY, radius, badgePaint)

            val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (config.badgeStyle == BadgeStyle.MONO && !isLight) Color.BLACK else Color.WHITE
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = radius * 0.95f
                textAlign = Paint.Align.CENTER
            }
            val letter = when (config.badgeStyle) {
                BadgeStyle.LEICA_RED -> "L"
                BadgeStyle.HASSELBLAD_ORANGE -> "H"
                else -> "X"
            }
            canvas.drawText(letter, leftX + radius, centerY + radius * 0.34f, monoPaint)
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

        canvas.drawText(config.brandName.ifBlank { "PERSONAL EDITION" }.uppercase(), leftX, centerY - subSize * 0.15f, titlePaint)
        canvas.drawText(config.lensTag, leftX, centerY + subSize * 1.15f, subPaint)

        val rightX = (outW - padSide).toFloat()
        val exifPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = titleSize * 0.86f
            textAlign = Paint.Align.RIGHT
        }
        val exifLine = listOf(config.aperture, config.shutter, config.iso).filter { it.isNotBlank() }.joinToString("  ")
        canvas.drawText(exifLine, rightX, centerY - subSize * 0.15f, exifPaint)

        if (config.showDate) {
            val dateStr = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
            subPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${look.name} • $dateStr", rightX, centerY + subSize * 1.15f, subPaint)
        }

        return result
    }

    private fun cropToRatio(source: Bitmap, targetRatio: Float): Bitmap {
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

        val maxEdge = 2400
        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        return if (max(cropW, cropH) > maxEdge) {
            val scale = maxEdge.toFloat() / max(cropW, cropH).toFloat()
            Bitmap.createScaledBitmap(cropped, (cropW * scale).roundToInt(), (cropH * scale).roundToInt(), true)
        } else {
            cropped
        }
    }

    private fun applyGrain(bitmap: Bitmap, amount: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val strength = (amount * 34f).roundToInt()
        if (strength <= 0) return

        for (i in pixels.indices step 2) {
            val px = pixels[i]
            val n = Random.nextInt(-strength, strength + 1)
            val r = (((px shr 16) and 0xFF) + n).coerceIn(0, 255)
            val g = (((px shr 8) and 0xFF) + n).coerceIn(0, 255)
            val b = ((px and 0xFF) + n).coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    fun saveToGallery(context: Context, bitmap: Bitmap, lookId: String): Uri? {
        val filename = "XPanLeica_${lookId}_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/XPanLeicaStudio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
