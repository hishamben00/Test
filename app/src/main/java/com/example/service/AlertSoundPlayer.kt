package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.model.SoundToneType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Generates unmistakable emergency acoustic alert patterns per SoundToneType
 * using AudioTrack + device vibration, with explicit local stopSound() control.
 */
object AlertSoundPlayer {
    private const val TAG = "AlertSoundPlayer"
    private const val SAMPLE_RATE = 16000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null
    private var activeTrack: AudioTrack? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playingAlertId = MutableStateFlow<String?>(null)
    val playingAlertId: StateFlow<String?> = _playingAlertId.asStateFlow()

    fun playAlertSound(
        context: Context,
        alertId: String,
        toneType: SoundToneType,
        repeatCount: Int = 3
    ) {
        stopSound()
        _isPlaying.value = true
        _playingAlertId.value = alertId

        triggerVibration(context, toneType)

        playJob = scope.launch {
            try {
                val pattern = tonesFor(toneType)
                repeat(repeatCount.coerceIn(1, 10)) {
                    if (!isActive) return@launch
                    for ((freqHz, durationMs) in pattern) {
                        if (!isActive) return@launch
                        if (freqHz > 0) {
                            playTonePcm(freqHz, durationMs)
                        } else {
                            delay(durationMs.toLong())
                        }
                    }
                    delay(450L)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Sound playback interrupted: ${e.message}")
            } finally {
                releaseTrack()
                _isPlaying.value = false
                if (_playingAlertId.value == alertId) {
                    _playingAlertId.value = null
                }
            }
        }
    }

    fun stopSound() {
        playJob?.cancel()
        playJob = null
        releaseTrack()
        _isPlaying.value = false
        _playingAlertId.value = null
    }

    private fun releaseTrack() {
        try {
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Exception) {
        }
        activeTrack = null
    }

    private fun tonesFor(toneType: SoundToneType): List<Pair<Int, Int>> = when (toneType) {
        SoundToneType.SIREN_FIRE -> listOf(
            780 to 260, 1040 to 260, 780 to 260, 1040 to 260, 0 to 150
        )
        SoundToneType.PULSE_AMBULANCE -> listOf(
            880 to 200, 660 to 200, 880 to 200, 660 to 200, 0 to 180
        )
        SoundToneType.CHIME_COMMAND -> listOf(
            587 to 180, 784 to 180, 988 to 260, 0 to 180
        )
        SoundToneType.URGENT_BELL -> listOf(
            1200 to 110, 0 to 60, 1200 to 110, 0 to 60, 1200 to 160
        )
        SoundToneType.TEST_TONE -> listOf(
            523 to 150, 0 to 100, 659 to 150, 0 to 150
        )
        SoundToneType.CUSTOM_PATTERN -> listOf(
            840 to 220, 0 to 80, 1120 to 240
        )
    }

    private fun playTonePcm(freqHz: Int, durationMs: Int) {
        val numSamples = (SAMPLE_RATE * durationMs) / 1000
        val buffer = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val angle = 2.0 * PI * i * freqHz / SAMPLE_RATE
            val fade = when {
                i < 120 -> i / 120.0
                i > numSamples - 120 -> (numSamples - i) / 120.0
                else -> 1.0
            }
            buffer[i] = (sin(angle) * Short.MAX_VALUE * 0.55 * fade).toInt().toShort()
        }

        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(buffer.size * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        activeTrack = track
        track.write(buffer, 0, buffer.size)
        track.play()
        Thread.sleep(durationMs.toLong())
        track.stop()
        track.release()
        activeTrack = null
    }

    @Suppress("DEPRECATION")
    private fun triggerVibration(context: Context, toneType: SoundToneType) {
        try {
            val timings = when (toneType) {
                SoundToneType.TEST_TONE -> longArrayOf(0, 180, 120, 180)
                else -> longArrayOf(0, 350, 150, 350, 150, 450)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(timings, -1))
            } else {
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createWaveform(timings, -1))
                } else {
                    v?.vibrate(timings, -1)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration skipped: ${e.message}")
        }
    }
}
