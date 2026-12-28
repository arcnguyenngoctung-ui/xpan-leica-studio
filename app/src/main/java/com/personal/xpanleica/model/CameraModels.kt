package com.personal.xpanleica.model

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.Color

enum class CameraBodyMode(
    val label: String,
    val defaultRatio: AspectRatioMode,
    val defaultLensTag: String,
    val defaultSfx: ShutterSfxStyle,
    val defaultBadge: BadgeStyle,
    val accentHex: Long
) {
    XPAN(
        label = "XPAN",
        defaultRatio = AspectRatioMode.XPAN_65_24,
        defaultLensTag = "HASSELBLAD XPAN 45mm f/4",
        defaultSfx = ShutterSfxStyle.XPAN_ADVANCE,
        defaultBadge = BadgeStyle.TART_ORANGE,
        accentHex = 0xFFFF6B00
    ),
    LEICA(
        label = "LEICA M",
        defaultRatio = AspectRatioMode.LEICA_3_2,
        defaultLensTag = "LEICA SUMMILUX-M 35mm f/1.4 ASPH",
        defaultSfx = ShutterSfxStyle.LEICA_M_CLOTH,
        defaultBadge = BadgeStyle.TART_RED,
        accentHex = 0xFFE21B24
    ),
    X2D(
        label = "X2D II",
        defaultRatio = AspectRatioMode.X2D_4_3,
        defaultLensTag = "HASSELBLAD XCD 38mm f/2.5V",
        defaultSfx = ShutterSfxStyle.HASSELBLAD_LEAF,
        defaultBadge = BadgeStyle.TART_ORANGE,
        accentHex = 0xFFFF6B00
    )
}

enum class AspectRatioMode(val label: String, val shortLabel: String, val ratio: Float) {
    XPAN_65_24("65:24 XPAN", "65:24", 65f / 24f),
    LEICA_3_2("3:2 LEICA", "3:2", 3f / 2f),
    X2D_4_3("4:3 X2D", "4:3", 4f / 3f),
    SQUARE_1_1("1:1 6×6", "1:1", 1f),
    CINE_16_9("16:9 CINE", "16:9", 16f / 9f)
}

enum class FocalPreset(val label: String, val mm: Int, val zoomRatio: Float) {
    MM_23("23mm", 23, 1.0f),
    MM_35("35mm", 35, 1.5f),
    MM_50("50mm", 50, 2.1f),
    MM_75("75mm", 75, 3.1f),
    MM_111("111mm", 111, 4.6f)
}

enum class CaptureQualityMode(val label: String, val maxEdgePx: Int) {
    HQ("HQ 4K", 4096),
    FAST("FAST", 2048)
}

enum class ShutterVisualMode(val label: String) {
    FILM_DEVELOP("Rửa phim"),
    INSTANT_FLASH("Màn chập")
}

enum class LookBrand(val label: String) {
    LEICA("LEICA"),
    HASSELBLAD("XPAN / HB"),
    FILM("FILM"),
    CUSTOM("CÁ NHÂN")
}

enum class FrameStyle(val label: String, val subtitle: String) {
    LUNA_MAGAZINE("Tạp chí Luna", "Viền giấy mỹ thuật · EXIF giữa"),
    LEICA_WHITE("Leica Trắng", "Thanh trắng tối giản · Chấm Tart"),
    HASSELBLAD_DARK("HB Đen Mờ", "Khung tối sang trọng · Chữ bạc"),
    XPAN_FILM("Phim XPan", "Viền phim 35mm · Mã cuộn cam"),
    POLAROID("Gallery", "Khung triển lãm · Chữ ký nổi"),
    NONE("Tràn viền", "Xuất ảnh gốc không khung")
}

enum class BadgeStyle(val label: String) {
    TART_RED("Tart Đỏ"),
    TART_ORANGE("Tart Cam"),
    MONO("Đơn sắc"),
    NONE("Ẩn")
}

enum class ShutterSfxStyle(val label: String) {
    LEICA_M_CLOTH("Leica M"),
    HASSELBLAD_LEAF("HB Leaf"),
    XPAN_ADVANCE("XPan Film"),
    SILENT("Im lặng")
}

enum class GridMode(val label: String) {
    THIRDS("1/3"),
    GOLDEN("Vàng"),
    CROSS("Tâm"),
    OFF("Tắt")
}

enum class TimerMode(val label: String, val seconds: Int) {
    OFF("Tắt", 0),
    SEC_3("3s", 3),
    SEC_10("10s", 10)
}

enum class ActiveToolTray(val label: String) {
    FILM("FILM"),
    LUT("3D LUT"),
    PALETTE("PALETTE"),
    LAB("PRO LAB")
}

data class RealExifData(
    val focalMm: String? = null,
    val aperture: String? = null,
    val shutter: String? = null,
    val iso: String? = null
)

data class CapturedShot(
    val id: Long,
    val originalBitmap: Bitmap,
    val finalBitmap: Bitmap,
    val uri: Uri?,
    val lookName: String,
    val exifSummary: String
)

data class ColorLook(
    val id: String,
    val brand: LookBrand,
    val name: String,
    val tag: String,
    val swatchHex: Long,
    val accentHex2: Long,
    val description: String,
    val matrix3x3: FloatArray,
    val contrast: Float,
    val brightness: Float,
    val saturation: Float,
    val vignetteBoost: Float,
    val shadowLift: Float = 0f,
    val highlightRoll: Float = 0.08f,
    val shadowTintR: Float = 0f,
    val shadowTintG: Float = 0f,
    val shadowTintB: Float = 0f,
    val highlightTintR: Float = 0f,
    val highlightTintG: Float = 0f,
    val highlightTintB: Float = 0f,
    val isBw: Boolean = false
)

data class PaletteOffset(
    val x: Float = 0f,
    val y: Float = 0f
)

data class ManualColorTune(
    val contrast: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 0f,
    val sharpness: Float = 0.35f,
    val fade: Float = 0f
)

data class PersonalConfig(
    val brandName: String = "Tungfart",
    val logoText: String = "Tart",
    val lensTag: String = "LEICA SUMMILUX-M 35mm f/1.4 ASPH",
    val iso: String = "ISO 200",
    val aperture: String = "f/1.4",
    val shutter: String = "1/500s",
    val useRealExif: Boolean = true,
    val frameStyle: FrameStyle = FrameStyle.LUNA_MAGAZINE,
    val badgeStyle: BadgeStyle = BadgeStyle.TART_RED,
    val shutterSfx: ShutterSfxStyle = ShutterSfxStyle.LEICA_M_CLOTH,
    val shutterVisual: ShutterVisualMode = ShutterVisualMode.FILM_DEVELOP,
    val qualityMode: CaptureQualityMode = CaptureQualityMode.HQ,
    val showDate: Boolean = true,
    val showLevel: Boolean = true,
    val liveFilterPreview: Boolean = true,
    val grainAmount: Float = 0.14f,
    val vignetteAmount: Float = 0.24f,
    val shotCounter: Int = 1
)

object ColorLookLibrary {
    val BUILT_IN: List<ColorLook> = listOf(
        ColorLook(
            id = "leica_m9_ccd",
            brand = LookBrand.LEICA,
            name = "Leica M9 CCD",
            tag = "Kodak CCD",
            swatchHex = 0xFFE21B24,
            accentHex2 = 0xFF1D4ED8,
            description = "Cảm biến CCD Leica M9: khối màu dày, xanh cobalt sâu và vàng ấm giàu chiều sâu.",
            matrix3x3 = floatArrayOf(1.10f, 0.02f, -0.04f, -0.01f, 1.02f, -0.01f, -0.03f, 0.02f, 1.08f),
            contrast = 1.20f,
            brightness = -4f,
            saturation = 1.12f,
            vignetteBoost = 0.20f,
            shadowLift = 0.01f,
            highlightRoll = 0.12f,
            shadowTintB = 0.06f,
            highlightTintR = 0.05f,
            highlightTintG = 0.02f
        ),
        ColorLook(
            id = "leica_authentic",
            brand = LookBrand.LEICA,
            name = "Leica Authentic",
            tag = "M11 / Q3",
            swatchHex = 0xFFB91C1C,
            accentHex2 = 0xFF27272A,
            description = "Vùng tối sâu đậm, chuyển sáng mượt mà, tông da trung thực kiểu Leica M11.",
            matrix3x3 = floatArrayOf(1.04f, 0.01f, -0.02f, 0.00f, 1.00f, -0.01f, -0.02f, 0.00f, 0.96f),
            contrast = 1.14f,
            brightness = -5f,
            saturation = 0.94f,
            vignetteBoost = 0.18f,
            shadowLift = 0.0f,
            highlightRoll = 0.14f,
            shadowTintB = 0.03f,
            highlightTintR = 0.03f
        ),
        ColorLook(
            id = "leica_vibrant",
            brand = LookBrand.LEICA,
            name = "Leica Vibrant",
            tag = "SL3 / Q3",
            swatchHex = 0xFFDC2626,
            accentHex2 = 0xFFF59E0B,
            description = "Sắc độ sống động, tôn sắc đỏ Leica và ánh sáng trong trẻo.",
            matrix3x3 = floatArrayOf(1.09f, -0.02f, -0.02f, -0.01f, 1.05f, -0.01f, -0.02f, 0.01f, 1.06f),
            contrast = 1.15f,
            brightness = 6f,
            saturation = 1.24f,
            vignetteBoost = 0.08f,
            shadowLift = 0.01f,
            highlightRoll = 0.08f
        ),
        ColorLook(
            id = "leica_mono_hc",
            brand = LookBrand.LEICA,
            name = "Leica Mono HC",
            tag = "M11 Mono",
            swatchHex = 0xFFF4F4F5,
            accentHex2 = 0xFF18181B,
            description = "Đen trắng tương phản cao kiểu cảm biến đơn sắc M11 Monochrom.",
            matrix3x3 = floatArrayOf(0.35f, 0.53f, 0.12f, 0.35f, 0.53f, 0.12f, 0.35f, 0.53f, 0.12f),
            contrast = 1.36f,
            brightness = -4f,
            saturation = 0f,
            vignetteBoost = 0.24f,
            shadowLift = 0.01f,
            highlightRoll = 0.15f,
            isBw = true
        ),
        ColorLook(
            id = "leica_brass",
            brand = LookBrand.LEICA,
            name = "Leica Brass",
            tag = "Vintage M",
            swatchHex = 0xFFD97706,
            accentHex2 = 0xFF78350F,
            description = "Sắc đồng thau cổ điển, ánh vàng hổ phách hoài niệm cho phố cũ & gỗ.",
            matrix3x3 = floatArrayOf(1.10f, 0.04f, -0.04f, 0.02f, 1.01f, -0.03f, -0.05f, -0.02f, 0.84f),
            contrast = 1.06f,
            brightness = 4f,
            saturation = 0.88f,
            vignetteBoost = 0.22f,
            shadowLift = 0.05f,
            highlightRoll = 0.16f,
            shadowTintR = 0.04f,
            shadowTintG = 0.02f,
            highlightTintR = 0.08f,
            highlightTintG = 0.05f
        ),
        ColorLook(
            id = "leica_eternal",
            brand = LookBrand.LEICA,
            name = "Leica Eternal",
            tag = "Cinema",
            swatchHex = 0xFF0E7490,
            accentHex2 = 0xFFD97706,
            description = "Điện ảnh cân bằng bóng râm xanh teal và vùng sáng ấm dịu.",
            matrix3x3 = floatArrayOf(1.02f, 0.02f, -0.03f, -0.01f, 1.01f, 0.02f, -0.02f, 0.03f, 1.03f),
            contrast = 1.10f,
            brightness = 0f,
            saturation = 0.88f,
            vignetteBoost = 0.18f,
            shadowLift = 0.04f,
            highlightRoll = 0.14f,
            shadowTintG = 0.04f,
            shadowTintB = 0.07f,
            highlightTintR = 0.06f,
            highlightTintG = 0.03f
        ),
        ColorLook(
            id = "leica_blue",
            brand = LookBrand.LEICA,
            name = "Leica Blue",
            tag = "Nordic",
            swatchHex = 0xFF3B82F6,
            accentHex2 = 0xFF0F172A,
            description = "Tông xanh đá lạnh tối giản cho kiến trúc hiện đại & mưa đêm.",
            matrix3x3 = floatArrayOf(0.92f, 0.00f, 0.02f, -0.01f, 0.99f, 0.03f, 0.02f, 0.05f, 1.14f),
            contrast = 1.12f,
            brightness = -3f,
            saturation = 0.84f,
            vignetteBoost = 0.16f,
            shadowLift = 0.03f,
            highlightRoll = 0.10f,
            shadowTintB = 0.09f,
            highlightTintB = 0.04f
        ),
        ColorLook(
            id = "hb_hncs",
            brand = LookBrand.HASSELBLAD,
            name = "HNCS Natural",
            tag = "Hasselblad",
            swatchHex = 0xFFFF6B00,
            accentHex2 = 0xFF1E293B,
            description = "Hasselblad Natural Color Solution chuyển sắc medium-format mượt mà trung thực.",
            matrix3x3 = floatArrayOf(1.02f, 0.00f, 0.00f, 0.00f, 1.02f, 0.00f, 0.00f, 0.00f, 1.00f),
            contrast = 1.07f,
            brightness = 4f,
            saturation = 1.04f,
            vignetteBoost = 0.06f,
            shadowLift = 0.01f,
            highlightRoll = 0.12f
        ),
        ColorLook(
            id = "xpan_400tx",
            brand = LookBrand.HASSELBLAD,
            name = "XPan 400TX",
            tag = "B&W Film",
            swatchHex = 0xFFA1A1AA,
            accentHex2 = 0xFF27272A,
            description = "Phim đen trắng Tri-X 400 trên thân máy toàn cảnh XPan với vùng đen lì.",
            matrix3x3 = floatArrayOf(0.28f, 0.59f, 0.13f, 0.28f, 0.59f, 0.13f, 0.28f, 0.59f, 0.13f),
            contrast = 1.22f,
            brightness = 6f,
            saturation = 0f,
            vignetteBoost = 0.25f,
            shadowLift = 0.05f,
            highlightRoll = 0.16f,
            isBw = true
        ),
        ColorLook(
            id = "xpan_cine800t",
            brand = LookBrand.HASSELBLAD,
            name = "Hassle Cinema",
            tag = "Night 800T",
            swatchHex = 0xFFF97316,
            accentHex2 = 0xFF0369A1,
            description = "Phim đêm CineStill 800T: bóng tối xanh lam sâu, ánh đèn neon cam ấm.",
            matrix3x3 = floatArrayOf(1.05f, -0.02f, -0.02f, -0.02f, 1.02f, 0.04f, 0.00f, 0.06f, 1.15f),
            contrast = 1.16f,
            brightness = -4f,
            saturation = 1.10f,
            vignetteBoost = 0.22f,
            shadowLift = 0.04f,
            highlightRoll = 0.14f,
            shadowTintG = 0.03f,
            shadowTintB = 0.09f,
            highlightTintR = 0.08f,
            highlightTintG = 0.02f
        ),
        ColorLook(
            id = "x2d_earth",
            brand = LookBrand.HASSELBLAD,
            name = "X2D Warm Earth",
            tag = "Arch / Wood",
            swatchHex = 0xFFA16207,
            accentHex2 = 0xFF44403C,
            description = "Tối ưu cho kiến trúc & nội thất: tôn vân gỗ, bê tông trần và nắng chiều.",
            matrix3x3 = floatArrayOf(1.06f, 0.02f, -0.02f, 0.01f, 1.00f, -0.02f, -0.03f, -0.01f, 0.90f),
            contrast = 1.10f,
            brightness = 3f,
            saturation = 0.94f,
            vignetteBoost = 0.14f,
            shadowLift = 0.03f,
            highlightRoll = 0.12f,
            highlightTintR = 0.05f,
            highlightTintG = 0.03f
        ),
        ColorLook(
            id = "kodak_portra400",
            brand = LookBrand.FILM,
            name = "Portra 400",
            tag = "Portrait",
            swatchHex = 0xFFFB923C,
            accentHex2 = 0xFFFDE68A,
            description = "Phim chân dung Kodak Portra 400: tông da hồng phấn mịn, bóng râm dịu nhẹ.",
            matrix3x3 = floatArrayOf(1.06f, 0.03f, -0.02f, 0.01f, 1.02f, -0.01f, -0.02f, 0.01f, 0.94f),
            contrast = 1.04f,
            brightness = 8f,
            saturation = 0.96f,
            vignetteBoost = 0.10f,
            shadowLift = 0.06f,
            highlightRoll = 0.18f,
            shadowTintR = 0.02f,
            shadowTintG = 0.02f,
            highlightTintR = 0.05f,
            highlightTintG = 0.04f
        )
    )

    val LeicaRed = Color(0xFFE21B24)
    val HasselOrange = Color(0xFFFF6B00)
}
