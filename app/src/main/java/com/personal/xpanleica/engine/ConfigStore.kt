package com.personal.xpanleica.engine

import android.content.Context
import com.personal.xpanleica.model.*

class ConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("tart_cam_v4_promax", Context.MODE_PRIVATE)

    fun load(): PersonalConfig {
        return PersonalConfig(
            brandName = prefs.getString("brandName", "Tungfart") ?: "Tungfart",
            logoText = prefs.getString("logoText", "Tart") ?: "Tart",
            lensTag = prefs.getString("lensTag", "LEICA SUMMILUX-M 35mm f/1.4 ASPH") ?: "LEICA SUMMILUX-M 35mm f/1.4 ASPH",
            iso = prefs.getString("iso", "ISO 200") ?: "ISO 200",
            aperture = prefs.getString("aperture", "f/1.4") ?: "f/1.4",
            shutter = prefs.getString("shutter", "1/500s") ?: "1/500s",
            useRealExif = prefs.getBoolean("useRealExif", true),
            frameStyle = runCatching { FrameStyle.valueOf(prefs.getString("frameStyle", FrameStyle.LUNA_MAGAZINE.name)!!) }.getOrDefault(FrameStyle.LUNA_MAGAZINE),
            badgeStyle = runCatching { BadgeStyle.valueOf(prefs.getString("badgeStyle", BadgeStyle.TART_RED.name)!!) }.getOrDefault(BadgeStyle.TART_RED),
            shutterSfx = runCatching { ShutterSfxStyle.valueOf(prefs.getString("shutterSfx", ShutterSfxStyle.LEICA_M_CLOTH.name)!!) }.getOrDefault(ShutterSfxStyle.LEICA_M_CLOTH),
            shutterVisual = runCatching { ShutterVisualMode.valueOf(prefs.getString("shutterVisual", ShutterVisualMode.FILM_DEVELOP.name)!!) }.getOrDefault(ShutterVisualMode.FILM_DEVELOP),
            qualityMode = runCatching { CaptureQualityMode.valueOf(prefs.getString("qualityMode", CaptureQualityMode.HQ.name)!!) }.getOrDefault(CaptureQualityMode.HQ),
            showDate = prefs.getBoolean("showDate", true),
            showLevel = prefs.getBoolean("showLevel", true),
            liveFilterPreview = prefs.getBoolean("liveFilterPreview", true),
            grainAmount = prefs.getFloat("grainAmount", 0.14f),
            vignetteAmount = prefs.getFloat("vignetteAmount", 0.24f),
            shotCounter = prefs.getInt("shotCounter", 1)
        )
    }

    fun save(config: PersonalConfig) {
        prefs.edit()
            .putString("brandName", config.brandName)
            .putString("logoText", config.logoText)
            .putString("lensTag", config.lensTag)
            .putString("iso", config.iso)
            .putString("aperture", config.aperture)
            .putString("shutter", config.shutter)
            .putBoolean("useRealExif", config.useRealExif)
            .putString("frameStyle", config.frameStyle.name)
            .putString("badgeStyle", config.badgeStyle.name)
            .putString("shutterSfx", config.shutterSfx.name)
            .putString("shutterVisual", config.shutterVisual.name)
            .putString("qualityMode", config.qualityMode.name)
            .putBoolean("showDate", config.showDate)
            .putBoolean("showLevel", config.showLevel)
            .putBoolean("liveFilterPreview", config.liveFilterPreview)
            .putFloat("grainAmount", config.grainAmount)
            .putFloat("vignetteAmount", config.vignetteAmount)
            .putInt("shotCounter", config.shotCounter)
            .apply()
    }

    fun loadCustomLooks(): List<ColorLook> {
        val raw = prefs.getString("custom_looks_v4", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val p = line.split("|")
            if (p.size < 6) return@mapNotNull null
            val id = p[0]
            val name = p[1]
            val contrast = p[2].toFloatOrNull() ?: 1.0f
            val brightness = p[3].toFloatOrNull() ?: 0f
            val sat = p[4].toFloatOrNull() ?: 1.0f
            val mVals = p[5].split(",").mapNotNull { it.toFloatOrNull() }
            if (mVals.size != 9) return@mapNotNull null
            ColorLook(
                id = id,
                brand = LookBrand.CUSTOM,
                name = name,
                tag = "Tart Recipe",
                swatchHex = 0xFF22C55E,
                accentHex2 = 0xFF065F46,
                description = "Công thức màu cá nhân do bạn tự lưu.",
                matrix3x3 = mVals.toFloatArray(),
                contrast = contrast,
                brightness = brightness,
                saturation = sat,
                vignetteBoost = 0.14f
            )
        }
    }

    fun saveCustomLook(look: ColorLook) {
        val current = loadCustomLooks().filter { it.id != look.id } + look
        val serialized = current.joinToString("\n") { l ->
            "${l.id}|${l.name.replace("|", " ")}|${l.contrast}|${l.brightness}|${l.saturation}|${l.matrix3x3.joinToString(",")}"
        }
        prefs.edit().putString("custom_looks_v4", serialized).apply()
    }
}
