package com.personal.xpanleica.engine

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import kotlin.math.floor
import kotlin.math.roundToInt

data class CubeLut(
    val name: String,
    val fileName: String,
    val size: Int,
    val data: FloatArray
)

object Lut3DEngine {

    private fun lutDir(context: Context): File {
        val dir = File(context.filesDir, "luts")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listSavedLuts(context: Context): List<File> {
        return lutDir(context).listFiles { f -> f.isFile && f.name.endsWith(".cube", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    fun deleteLut(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    fun importCubeFromUri(context: Context, uri: Uri): CubeLut? {
        val displayName = resolveFileName(context, uri) ?: "Custom_${System.currentTimeMillis()}.cube"
        val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val finalName = if (safeName.endsWith(".cube", ignoreCase = true)) safeName else "$safeName.cube"
        val destFile = File(lutDir(context), finalName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: return null

        val parsed = parseCubeFile(destFile)
        if (parsed == null) {
            destFile.delete()
        }
        return parsed
    }

    fun parseCubeFile(file: File): CubeLut? {
        if (!file.exists()) return null
        var size = 0
        var title = file.nameWithoutExtension
        val values = ArrayList<Float>(33 * 33 * 33 * 3)

        runCatching {
            file.bufferedReader().useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    if (line.startsWith("TITLE", ignoreCase = true)) {
                        title = line.substringAfter("TITLE").trim().trim('"').ifBlank { title }
                        continue
                    }
                    if (line.startsWith("LUT_3D_SIZE", ignoreCase = true)) {
                        size = line.substringAfter("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                        continue
                    }
                    if (line.startsWith("DOMAIN_") || line.startsWith("LUT_1D_SIZE")) continue

                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toFloatOrNull()
                        val g = parts[1].toFloatOrNull()
                        val b = parts[2].toFloatOrNull()
                        if (r != null && g != null && b != null) {
                            values.add(r.coerceIn(0f, 1f))
                            values.add(g.coerceIn(0f, 1f))
                            values.add(b.coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }.onFailure { return null }

        val expected = size * size * size * 3
        if (size < 2 || values.size < expected) return null

        val arr = FloatArray(expected)
        for (i in 0 until expected) arr[i] = values[i]
        return CubeLut(name = title, fileName = file.name, size = size, data = arr)
    }

    fun applyCubeLut(bitmap: Bitmap, lut: CubeLut, strength: Float): Bitmap {
        val mix = strength.coerceIn(0f, 1f)
        if (mix <= 0.01f) return bitmap

        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val n = lut.size
        val nMinus1 = (n - 1).toFloat()
        val data = lut.data
        val inv255 = 1f / 255f

        for (i in pixels.indices) {
            val px = pixels[i]
            val r0 = ((px shr 16) and 0xFF) * inv255
            val g0 = ((px shr 8) and 0xFF) * inv255
            val b0 = (px and 0xFF) * inv255

            val rf = r0 * nMinus1
            val gf = g0 * nMinus1
            val bf = b0 * nMinus1

            val ri = floor(rf).toInt().coerceIn(0, n - 1)
            val gi = floor(gf).toInt().coerceIn(0, n - 1)
            val bi = floor(bf).toInt().coerceIn(0, n - 1)

            val ri1 = (ri + 1).coerceAtMost(n - 1)
            val gi1 = (gi + 1).coerceAtMost(n - 1)
            val bi1 = (bi + 1).coerceAtMost(n - 1)

            val dr = rf - ri
            val dg = gf - gi
            val db = bf - bi

            val idx000 = ((bi * n + gi) * n + ri) * 3
            val idx100 = ((bi * n + gi) * n + ri1) * 3
            val idx010 = ((bi * n + gi1) * n + ri) * 3
            val idx110 = ((bi * n + gi1) * n + ri1) * 3
            val idx001 = ((bi1 * n + gi) * n + ri) * 3
            val idx101 = ((bi1 * n + gi) * n + ri1) * 3
            val idx011 = ((bi1 * n + gi1) * n + ri) * 3
            val idx111 = ((bi1 * n + gi1) * n + ri1) * 3

            val outR = trilinear(data, idx000, idx100, idx010, idx110, idx001, idx101, idx011, idx111, 0, dr, dg, db)
            val outG = trilinear(data, idx000, idx100, idx010, idx110, idx001, idx101, idx011, idx111, 1, dr, dg, db)
            val outB = trilinear(data, idx000, idx100, idx010, idx110, idx001, idx101, idx011, idx111, 2, dr, dg, db)

            val fr = ((r0 + (outR - r0) * mix) * 255f).roundToInt().coerceIn(0, 255)
            val fg = ((g0 + (outG - g0) * mix) * 255f).roundToInt().coerceIn(0, 255)
            val fb = ((b0 + (outB - b0) * mix) * 255f).roundToInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (fr shl 16) or (fg shl 8) or fb
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun trilinear(
        d: FloatArray,
        i000: Int, i100: Int, i010: Int, i110: Int,
        i001: Int, i101: Int, i011: Int, i111: Int,
        ch: Int, dr: Float, dg: Float, db: Float
    ): Float {
        val c00 = d[i000 + ch] * (1f - dr) + d[i100 + ch] * dr
        val c10 = d[i010 + ch] * (1f - dr) + d[i110 + ch] * dr
        val c01 = d[i001 + ch] * (1f - dr) + d[i101 + ch] * dr
        val c11 = d[i011 + ch] * (1f - dr) + d[i111 + ch] * dr
        val c0 = c00 * (1f - dg) + c10 * dg
        val c1 = c01 * (1f - dg) + c11 * dg
        return c0 * (1f - db) + c1 * db
    }

    private fun resolveFileName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }
}
