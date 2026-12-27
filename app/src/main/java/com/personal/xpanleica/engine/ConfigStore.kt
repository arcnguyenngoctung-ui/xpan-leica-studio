package com.personal.xpanleica.engine

import android.content.Context
import com.personal.xpanleica.model.*

class ConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("xpan_leica_pro_v2", Context.MODE_PRIVATE)

    fun load(): PersonalConfig {
        return PersonalConfig(
            brandName = prefs.getString("brandName", "PERSONAL EDITION") ?: "PERSONAL EDITION",
            lensTag = prefs.getString("lensTag", "LEICA SUMMILUX-M 35mm f/1.4 ASPH") ?: "LEICA SUMMILUX-M 35mm f/1.4 ASPH",
            iso = prefs.getString("iso", "ISO 200") ?: "ISO 200",
            aperture = prefs.getString("aperture", "f/1.4") ?: "f/1.4",
            shutter = prefs.getString("shutter", "1/500s") ?: "1/500s",
            frameStyle = runCatching { FrameStyle.valueOf(prefs.getString("frameStyle", FrameStyle.LEICA_WHITE.name)!!) }.getOrDefault(FrameStyle.LEICA_WHITE),
            badgeStyle = runCatching { BadgeStyle.valueOf(prefs.getString("badgeStyle", BadgeStyle.LEICA_RED.name)!!) }.getOrDefault(BadgeStyle.LEICA_RED),
            shutterSfx = runCatching { ShutterSfxStyle.valueOf(prefs.getString("shutterSfx", ShutterSfxStyle.LEICA_M_CLOTH.name)!!) }.getOrDefault(ShutterSfxStyle.LEICA_M_CLOTH),
            showDate = prefs.getBoolean("showDate", true),
            showLevel = prefs.getBoolean("showLevel", true),
            liveFilterPreview = prefs.getBoolean("liveFilterPreview", true),
            grainAmount = prefs.getFloat("grainAmount", 0.14f),
            vignetteAmount = prefs.getFloat("vignetteAmount", 0.24f)
        )
    }

    fun save(config: PersonalConfig) {
        prefs.edit()
            .putString("brandName", config.brandName)
            .putString("lensTag", config.lensTag)
            .putString("iso", config.iso)
            .putString("aperture", config.aperture)
            .putString("shutter", config.shutter)
            .putString("frameStyle", config.frameStyle.name)
            .putString("badgeStyle", config.badgeStyle.name)
            .putString("shutterSfx", config.shutterSfx.name)
            .putBoolean("showDate", config.showDate)
            .putBoolean("showLevel", config.showLevel)
            .putBoolean("liveFilterPreview", config.liveFilterPreview)
            .putFloat("grainAmount", config.grainAmount)
            .putFloat("vignetteAmount", config.vignetteAmount)
            .apply()
    }
}
