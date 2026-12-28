package com.personal.xpanleica.engine

import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.View
import com.personal.xpanleica.model.ColorLook
import com.personal.xpanleica.model.ManualColorTune
import com.personal.xpanleica.model.PaletteOffset

object FilmShaderEngine {

    private const val AGSL_FILM_SHADER = """
        uniform shader inputShader;
        uniform float2 resolution;
        uniform float3 mRow0;
        uniform float3 mRow1;
        uniform float3 mRow2;
        uniform float mixAmt;
        uniform float contrast;
        uniform float brightness;
        uniform float saturation;
        uniform float warmth;
        uniform float tint;
        uniform float shadowLift;
        uniform float highlightRoll;
        uniform float3 shadowTint;
        uniform float3 highlightTint;
        uniform float vignette;

        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            float3 rgb = float3(src.rgb);

            // 1. Film 3x3 Color Matrix
            float3 matCol = float3(
                dot(rgb, mRow0),
                dot(rgb, mRow1),
                dot(rgb, mRow2)
            );
            rgb = mix(rgb, clamp(matCol, 0.0, 1.0), mixAmt);

            // 2. White Balance (Warmth & Tint)
            rgb.r *= (1.0 + warmth * 0.28);
            rgb.b *= (1.0 - warmth * 0.28);
            rgb.g *= (1.0 - tint * 0.22);
            rgb = clamp(rgb, 0.0, 1.0);

            // 3. Saturation
            float luma = dot(rgb, float3(0.299, 0.587, 0.114));
            rgb = clamp(mix(float3(luma), rgb, saturation), 0.0, 1.0);

            // 4. Filmic Contrast + Brightness + Toe Lift + Highlight Roll-off
            rgb = (rgb - 0.5) * contrast + 0.5 + brightness;
            rgb = clamp(rgb, 0.0, 1.0);
            rgb = rgb * (1.0 - shadowLift) + shadowLift;
            rgb = rgb - highlightRoll * rgb * rgb * (1.0 - rgb) * 0.85;

            // 5. Split-toning (Shadows vs Highlights)
            float lum2 = dot(rgb, float3(0.299, 0.587, 0.114));
            float shWeight = (1.0 - smoothstep(0.0, 0.55, lum2)) * mixAmt;
            float hiWeight = smoothstep(0.45, 1.0, lum2) * mixAmt;
            rgb += shadowTint * shWeight + highlightTint * hiWeight;
            rgb = clamp(rgb, 0.0, 1.0);

            // 6. Optical Vignette
            if (vignette > 0.01 && resolution.x > 1.0 && resolution.y > 1.0) {
                float2 uv = coord / resolution - 0.5;
                float dist = length(uv * float2(1.0, resolution.y / resolution.x));
                float vig = smoothstep(0.32, 0.88, dist) * vignette * 0.68;
                rgb *= (1.0 - vig);
            }

            return half4(half3(clamp(rgb, 0.0, 1.0)), src.a);
        }
    """

    fun applyLiveEffect(
        view: View,
        enabled: Boolean,
        look: ColorLook,
        intensity: Float,
        palette: PaletteOffset,
        manual: ManualColorTune,
        vignetteAmount: Float
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (!enabled) {
            view.setRenderEffect(null)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val applied = runCatching {
                val shader = RuntimeShader(AGSL_FILM_SHADER)
                val mix = intensity.coerceIn(0f, 1f)
                val m = look.matrix3x3
                val w = view.width.coerceAtLeast(1).toFloat()
                val h = view.height.coerceAtLeast(1).toFloat()

                shader.setFloatUniform("resolution", w, h)
                shader.setFloatUniform("mRow0", m[0], m[1], m[2])
                shader.setFloatUniform("mRow1", m[3], m[4], m[5])
                shader.setFloatUniform("mRow2", m[6], m[7], m[8])
                shader.setFloatUniform("mixAmt", mix)

                val c = (1f + (look.contrast - 1f) * mix + manual.contrast).coerceIn(0.55f, 1.9f)
                val b = (look.brightness * mix + palette.y * 36f) / 255f
                val baseSat = if (look.isBw) 1f - mix else 1f + (look.saturation - 1f) * mix
                val targetSat = (baseSat + palette.x * 0.45f + manual.saturation).coerceIn(0f, 2.2f)
                val lift = (look.shadowLift * mix + manual.fade * 0.14f).coerceIn(0f, 0.22f)
                val vig = (vignetteAmount + look.vignetteBoost * mix).coerceIn(0f, 1f)

                shader.setFloatUniform("contrast", c)
                shader.setFloatUniform("brightness", b)
                shader.setFloatUniform("saturation", targetSat)
                shader.setFloatUniform("warmth", manual.warmth)
                shader.setFloatUniform("tint", manual.tint)
                shader.setFloatUniform("shadowLift", lift)
                shader.setFloatUniform("highlightRoll", look.highlightRoll * mix)
                shader.setFloatUniform("shadowTint", look.shadowTintR, look.shadowTintG, look.shadowTintB)
                shader.setFloatUniform("highlightTint", look.highlightTintR, look.highlightTintG, look.highlightTintB)
                shader.setFloatUniform("vignette", vig)

                view.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "inputShader"))
                true
            }.getOrDefault(false)

            if (applied) return
        }

        val cm = ImageProcessor.buildColorMatrix(look, intensity, palette, manual)
        view.setRenderEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm)))
    }
}
