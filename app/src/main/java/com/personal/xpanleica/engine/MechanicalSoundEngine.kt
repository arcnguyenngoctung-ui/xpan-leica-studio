package com.personal.xpanleica.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.personal.xpanleica.model.ShutterSfxStyle
import kotlin.concurrent.thread
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class MechanicalSoundEngine(private val context: Context) {

    fun triggerHaptic(heavy: Boolean = false) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        val effect = if (heavy) {
            VibrationEffect.createOneShot(28L, 190)
        } else {
            VibrationEffect.createOneShot(12L, 90)
        }
        runCatching { vibrator.vibrate(effect) }
    }

    fun playShutter(style: ShutterSfxStyle) {
        triggerHaptic(heavy = true)
        if (style == ShutterSfxStyle.SILENT) return

        thread(start = true, isDaemon = true) {
            val sampleRate = 44100
            val durationMs = when (style) {
                ShutterSfxStyle.LEICA_M_CLOTH -> 95
                ShutterSfxStyle.HASSELBLAD_LEAF -> 150
                ShutterSfxStyle.XPAN_ADVANCE -> 290
                ShutterSfxStyle.SILENT -> 0
            }
            val totalSamples = (sampleRate * durationMs) / 1000
            val pcm = ShortArray(totalSamples)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0

                when (style) {
                    ShutterSfxStyle.LEICA_M_CLOTH -> {
                        // Soft metallic cloth curtain click
                        val env1 = exp(-t * 95.0)
                        val env2 = if (t > 0.032) exp(-(t - 0.032) * 70.0) else 0.0
                        val noise = Random.nextDouble(-1.0, 1.0)
                        sample = (noise * 0.45 * env1) + (sin(2 * Math.PI * 1150 * t) * 0.25 * env1) +
                            (noise * 0.30 * env2)
                    }
                    ShutterSfxStyle.HASSELBLAD_LEAF -> {
                        // Crisp leaf shutter + low mirror thump
                        val env1 = exp(-t * 110.0)
                        val env2 = if (t > 0.042) exp(-(t - 0.042) * 45.0) else 0.0
                        val noise = Random.nextDouble(-1.0, 1.0)
                        sample = (noise * 0.55 * env1) +
                            (sin(2 * Math.PI * 220 * t) * 0.55 * env2) +
                            (noise * 0.25 * env2)
                    }
                    ShutterSfxStyle.XPAN_ADVANCE -> {
                        // Shutter click + subtle electric motor film advance
                        val envClick = exp(-t * 90.0)
                        val noise = Random.nextDouble(-1.0, 1.0)
                        sample += noise * 0.50 * envClick
                        if (t in 0.10..0.27) {
                            val wt = t - 0.10
                            val windEnv = sin(Math.PI * (wt / 0.17))
                            val motor = sin(2 * Math.PI * (195.0 + wt * 240.0) * wt) * 0.20 +
                                sin(2 * Math.PI * 410.0 * wt) * 0.08
                            sample += motor * windEnv
                        }
                    }
                    ShutterSfxStyle.SILENT -> Unit
                }

                pcm[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }

            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((durationMs + 40).toLong())
                track.stop()
                track.release()
            }
        }
    }
}
