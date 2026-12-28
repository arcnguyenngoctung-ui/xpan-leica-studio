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

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun triggerHaptic(heavy: Boolean = false) {
        val vibrator = getVibrator() ?: return
        val effect = if (heavy) {
            VibrationEffect.createOneShot(28L, 210)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        } else {
            VibrationEffect.createOneShot(8L, 70)
        }
        runCatching { vibrator.vibrate(effect) }
    }

    fun playFocusClick() {
        triggerHaptic(false)
        playTone(freqHz = 1750.0, durationMs = 24, volume = 0.14)
    }

    fun playTimerBeep(finalTick: Boolean = false) {
        triggerHaptic(false)
        playTone(freqHz = if (finalTick) 1520.0 else 960.0, durationMs = if (finalTick) 95 else 50, volume = 0.22)
    }

    private fun playTone(freqHz: Double, durationMs: Int, volume: Double) {
        thread(start = true, isDaemon = true) {
            val sampleRate = 44100
            val totalSamples = (sampleRate * durationMs) / 1000
            val pcm = ShortArray(totalSamples)
            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                val env = exp(-t * (1000.0 / durationMs) * 4.5)
                val s = sin(2.0 * Math.PI * freqHz * t) * volume * env
                pcm[i] = (s.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
            emitPcm(pcm, sampleRate, durationMs)
        }
    }

    fun playShutter(style: ShutterSfxStyle) {
        triggerHaptic(heavy = true)
        if (style == ShutterSfxStyle.SILENT) return

        thread(start = true, isDaemon = true) {
            val sampleRate = 44100
            val durationMs = when (style) {
                ShutterSfxStyle.LEICA_M_CLOTH -> 98
                ShutterSfxStyle.HASSELBLAD_LEAF -> 155
                ShutterSfxStyle.XPAN_ADVANCE -> 310
                ShutterSfxStyle.SILENT -> 0
            }
            val totalSamples = (sampleRate * durationMs) / 1000
            val pcm = ShortArray(totalSamples)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0
                when (style) {
                    ShutterSfxStyle.LEICA_M_CLOTH -> {
                        val env1 = exp(-t * 105.0)
                        val env2 = if (t > 0.030) exp(-(t - 0.030) * 75.0) else 0.0
                        val noise = Random.nextDouble(-1.0, 1.0)
                        sample = (noise * 0.44 * env1) +
                            (sin(2 * Math.PI * 1180 * t) * 0.24 * env1) +
                            (sin(2 * Math.PI * 340 * t) * 0.22 * env2) +
                            (noise * 0.28 * env2)
                    }
                    ShutterSfxStyle.HASSELBLAD_LEAF -> {
                        val env1 = exp(-t * 115.0)
                        val env2 = if (t > 0.040) exp(-(t - 0.040) * 48.0) else 0.0
                        val noise = Random.nextDouble(-1.0, 1.0)
                        sample = (noise * 0.52 * env1) +
                            (sin(2 * Math.PI * 210 * t) * 0.58 * env2) +
                            (sin(2 * Math.PI * 840 * t) * 0.18 * env1) +
                            (noise * 0.24 * env2)
                    }
                    ShutterSfxStyle.XPAN_ADVANCE -> {
                        val envClick = exp(-t * 95.0)
                        val noise = Random.nextDouble(-1.0, 1.0)
                        sample += noise * 0.48 * envClick + sin(2 * Math.PI * 260 * t) * 0.28 * envClick
                        if (t in 0.095..0.285) {
                            val wt = t - 0.095
                            val windEnv = sin(Math.PI * (wt / 0.19))
                            val motor = sin(2 * Math.PI * (190.0 + wt * 260.0) * wt) * 0.22 +
                                sin(2 * Math.PI * 420.0 * wt) * 0.09
                            sample += motor * windEnv
                        }
                    }
                    ShutterSfxStyle.SILENT -> Unit
                }
                pcm[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
            }
            emitPcm(pcm, sampleRate, durationMs)
        }
    }

    private fun emitPcm(pcm: ShortArray, sampleRate: Int, durationMs: Int) {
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
            Thread.sleep((durationMs + 35).toLong())
            track.stop()
            track.release()
        }
    }
}
