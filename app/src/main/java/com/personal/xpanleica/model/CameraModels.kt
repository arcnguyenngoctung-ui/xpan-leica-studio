package com.personal.xpanleica.model

import androidx.compose.ui.graphics.Color

enum class AspectRatioMode(val label: String, val shortLabel: String, val ratio: Float) {
    XPAN_65_24("65:24 XPAN", "65:24", 65f / 24f),
    LEICA_3_2("3:2 LEICA M", "3:2 M", 3f / 2f),
    X2D_4_3("4:3 X2D", "4:3", 4f / 3f),
    SQUARE_1_1("1:1 6×6", "1:1", 1f),
    CINE_16_9("16:9 CINE", "16:9", 16f / 9f)
}

enum class LookBrand(val label: String) {
    LEICA("LEICA"),
    HASSELBLAD("XPAN / HB")
}

enum class FrameStyle(val label: String) {
    LEICA_WHITE("Leica Minimal Trắng"),
    HASSELBLAD_DARK("Hasselblad Đen Mờ"),
    XPAN_FILM("Khung Phim XPan"),
    NONE("Tràn viền")
}

enum class BadgeStyle(val label: String) {
    LEICA_RED("Chấm đỏ Leica"),
    HASSELBLAD_ORANGE("Chấm cam Hasselblad"),
    MONO("Đơn sắc tối giản"),
    NONE("Ẩn huy hiệu")
}

enum class ShutterSfxStyle(val label: String) {
    LEICA_M_CLOTH("Leica M Cloth"),
    HASSELBLAD_LEAF("Hasselblad Leaf"),
    XPAN_ADVANCE("XPan + Tua phim"),
    SILENT("Im lặng")
}

enum class GridMode(val label: String) {
    THIRDS("Lưới 1/3"),
    GOLDEN("Tỷ lệ vàng"),
    CROSS("Tâm XPan"),
    OFF("Tắt lưới")
}

data class ColorLook(
    val id: String,
    val brand: LookBrand,
    val name: String,
    val tag: String,
    val swatchHex: Long,
    val description: String,
    val matrix3x3: FloatArray,
    val contrast: Float,
    val brightness: Float, // -255..255
    val saturation: Float,
    val vignetteBoost: Float, // 0..1
    val isBw: Boolean = false
)

data class PersonalConfig(
    val brandName: String = "PERSONAL EDITION",
    val lensTag: String = "LEICA SUMMILUX-M 35mm f/1.4 ASPH",
    val iso: String = "ISO 200",
    val aperture: String = "f/1.4",
    val shutter: String = "1/500s",
    val frameStyle: FrameStyle = FrameStyle.LEICA_WHITE,
    val badgeStyle: BadgeStyle = BadgeStyle.LEICA_RED,
    val shutterSfx: ShutterSfxStyle = ShutterSfxStyle.LEICA_M_CLOTH,
    val showDate: Boolean = true,
    val grainAmount: Float = 0.15f,
    val vignetteAmount: Float = 0.25f
)

object ColorLookLibrary {
    val ALL: List<ColorLook> = listOf(
        // === 6 BỘ MÀU LEICA ===
        ColorLook(
            id = "leica_authentic",
            brand = LookBrand.LEICA,
            name = "Leica Authentic",
            tag = "M11 / Q3",
            swatchHex = 0xFFE21B24,
            description = "Vùng tối sâu, tương phản vi mô tự nhiên, tông da ấm thực tế.",
            matrix3x3 = floatArrayOf(1.04f, 0.01f, -0.02f, 0.00f, 1.00f, -0.01f, -0.02f, 0.00f, 0.96f),
            contrast = 1.12f,
            brightness = -5f,
            saturation = 0.94f,
            vignetteBoost = 0.16f
        ),
        ColorLook(
            id = "leica_vibrant",
            brand = LookBrand.LEICA,
            name = "Leica Vibrant",
            tag = "SL3 / Q3",
            swatchHex = 0xFFDC2626,
            description = "Sắc độ rực rỡ, nhấn mạnh sắc đỏ Leica và ánh sáng trong trẻo.",
            matrix3x3 = floatArrayOf(1.08f, -0.02f, -0.02f, -0.01f, 1.04f, -0.01f, -0.02f, 0.01f, 1.06f),
            contrast = 1.15f,
            brightness = 7f,
            saturation = 1.24f,
            vignetteBoost = 0.08f
        ),
        ColorLook(
            id = "leica_mono_hc",
            brand = LookBrand.LEICA,
            name = "Leica Mono HC",
            tag = "M11 Monochrom",
            swatchHex = 0xFFE4E4E7,
            description = "Đen trắng tương phản cao kiểu cảm biến đơn sắc M11 Monochrom.",
            matrix3x3 = floatArrayOf(0.34f, 0.54f, 0.12f, 0.34f, 0.54f, 0.12f, 0.34f, 0.54f, 0.12f),
            contrast = 1.32f,
            brightness = -3f,
            saturation = 0f,
            vignetteBoost = 0.22f,
            isBw = true
        ),
        ColorLook(
            id = "leica_brass",
            brand = LookBrand.LEICA,
            name = "Leica Brass",
            tag = "Vintage M",
            swatchHex = 0xFFD97706,
            description = "Sắc đồng thau cổ điển, ánh vàng hổ phách hoài niệm cho phố cũ & gỗ.",
            matrix3x3 = floatArrayOf(1.10f, 0.04f, -0.04f, 0.02f, 1.01f, -0.03f, -0.05f, -0.02f, 0.84f),
            contrast = 1.05f,
            brightness = 5f,
            saturation = 0.88f,
            vignetteBoost = 0.20f
        ),
        ColorLook(
            id = "leica_eternal",
            brand = LookBrand.LEICA,
            name = "Leica Eternal",
            tag = "Cinema Look",
            swatchHex = 0xFF0E7490,
            description = "Điện ảnh cân bằng bóng râm xanh teal và vùng sáng ấm dịu.",
            matrix3x3 = floatArrayOf(1.02f, 0.02f, -0.03f, -0.01f, 1.01f, 0.02f, -0.02f, 0.03f, 1.02f),
            contrast = 1.08f,
            brightness = 0f,
            saturation = 0.86f,
            vignetteBoost = 0.18f
        ),
        ColorLook(
            id = "leica_blue",
            brand = LookBrand.LEICA,
            name = "Leica Blue",
            tag = "Nordic Slate",
            swatchHex = 0xFF3B82F6,
            description = "Tông xanh đá lạnh tối giản cho kiến trúc hiện đại & mưa đêm.",
            matrix3x3 = floatArrayOf(0.92f, 0.00f, 0.02f, -0.01f, 0.99f, 0.03f, 0.02f, 0.05f, 1.12f),
            contrast = 1.10f,
            brightness = -3f,
            saturation = 0.82f,
            vignetteBoost = 0.14f
        ),

        // === 4 BỘ MÀU HASSELBLAD / XPAN ===
        ColorLook(
            id = "hb_hncs",
            brand = LookBrand.HASSELBLAD,
            name = "HNCS Natural",
            tag = "Hasselblad",
            swatchHex = 0xFFFF6B00,
            description = "Hasselblad Natural Color Solution chuyển sắc mượt mà trung thực.",
            matrix3x3 = floatArrayOf(1.02f, 0.00f, 0.00f, 0.00f, 1.02f, 0.00f, 0.00f, 0.00f, 1.00f),
            contrast = 1.06f,
            brightness = 5f,
            saturation = 1.02f,
            vignetteBoost = 0.05f
        ),
        ColorLook(
            id = "xpan_400tx",
            brand = LookBrand.HASSELBLAD,
            name = "XPan 400TX",
            tag = "B&W Film",
            swatchHex = 0xFFA1A1AA,
            description = "Giả lập phim đen trắng Tri-X 400 trên thân máy toàn cảnh XPan.",
            matrix3x3 = floatArrayOf(0.28f, 0.59f, 0.13f, 0.28f, 0.59f, 0.13f, 0.28f, 0.59f, 0.13f),
            contrast = 1.18f,
            brightness = 8f,
            saturation = 0f,
            vignetteBoost = 0.24f,
            isBw = true
        ),
        ColorLook(
            id = "xpan_cine800t",
            brand = LookBrand.HASSELBLAD,
            name = "XPan Cine 800T",
            tag = "Night Cinema",
            swatchHex = 0xFFF97316,
            description = "Phim nhựa tungsten 800T cho ảnh đêm 65:24 ánh đèn cam & bóng xanh.",
            matrix3x3 = floatArrayOf(1.04f, -0.02f, -0.02f, -0.02f, 1.02f, 0.04f, 0.00f, 0.06f, 1.14f),
            contrast = 1.14f,
            brightness = -4f,
            saturation = 1.08f,
            vignetteBoost = 0.20f
        ),
        ColorLook(
            id = "x2d_earth",
            brand = LookBrand.HASSELBLAD,
            name = "X2D Warm Earth",
            tag = "Arch / Interior",
            swatchHex = 0xFFA16207,
            description = "Tối ưu cho kiến trúc & nội thất: tôn vân gỗ, bê tông trần và nắng chiều.",
            matrix3x3 = floatArrayOf(1.06f, 0.02f, -0.02f, 0.01f, 1.00f, -0.02f, -0.03f, -0.01f, 0.90f),
            contrast = 1.09f,
            brightness = 3f,
            saturation = 0.92f,
            vignetteBoost = 0.12f
        )
    )

    val LeicaRed = Color(0xFFE21B24)
    val HasselOrange = Color(0xFFFF6B00)
}
