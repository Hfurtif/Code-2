package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

object FeedbackHelper {

    fun triggerHaptic(context: Context, enabled: Boolean) {
        if (!enabled) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(18L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    /** Joue un bref carillon synthétique via AudioTrack pour tester réellement le haut-parleur. */
    suspend fun playChime(context: Context, useVoiceUsage: Boolean, respectSilentMode: Boolean = true) {
        withContext(Dispatchers.Default) {
            runCatching {
                if (respectSilentMode) {
                    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) return@withContext
                }
                val sampleRate = 24000
                val durationMs = 260
                val numSamples = sampleRate * durationMs / 1000
                val pcm = ShortArray(numSamples)
                val freq1 = if (useVoiceUsage) 523.25 else 587.33 // Do5 ou Ré5
                val freq2 = if (useVoiceUsage) 659.25 else 783.99 // Mi5 ou Sol5

                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    val env = when {
                        i < sampleRate * 0.015 -> i / (sampleRate * 0.015)
                        else -> (1.0 - (i.toDouble() / numSamples)).let { it * it }
                    }
                    val f = if (i < numSamples / 2) freq1 else freq2
                    val wave = sin(2.0 * PI * f * t) * 0.28 * env
                    pcm[i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }

                val usage = AudioAttributes.USAGE_MEDIA
                val contentType = if (useVoiceUsage) {
                    AudioAttributes.CONTENT_TYPE_SPEECH
                } else {
                    AudioAttributes.CONTENT_TYPE_SONIFICATION
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(contentType)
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
                Thread.sleep((durationMs + 80).toLong())
                track.stop()
                track.release()
            }
        }
    }
}
