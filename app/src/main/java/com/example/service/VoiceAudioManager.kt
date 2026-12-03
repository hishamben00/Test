package com.example.service

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import android.util.Log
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
import java.io.File

data class RecordedVoiceNote(
    val file: File,
    val bytes: ByteArray,
    val base64: String,
    val durationMs: Long
)

class VoiceAudioManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var recordStartMs: Long = 0L
    private var currentFile: File? = null
    private var timerJob: Job? = null
    private var playbackJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingDurationMs = MutableStateFlow(0L)
    val recordingDurationMs: StateFlow<Long> = _recordingDurationMs.asStateFlow()

    private val _amplitudeLevel = MutableStateFlow(0f)
    val amplitudeLevel: StateFlow<Float> = _amplitudeLevel.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playingKey = MutableStateFlow<String?>(null)
    val playingKey: StateFlow<String?> = _playingKey.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    fun startRecording(): Result<Unit> {
        return try {
            stopPlayback()
            stopRecordingInternal()

            val outFile = File(context.cacheDir, "voice_dispatch_${System.currentTimeMillis()}.m4a")
            currentFile = outFile

            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(24_000)
            mr.setAudioSamplingRate(16_000)
            mr.setAudioChannels(1)
            mr.setMaxDuration(120_000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            recordStartMs = System.currentTimeMillis()
            _isRecording.value = true
            _recordingDurationMs.value = 0L

            timerJob?.cancel()
            timerJob = scope.launch {
                while (isActive && _isRecording.value) {
                    _recordingDurationMs.value = System.currentTimeMillis() - recordStartMs
                    val amp = try {
                        (recorder?.maxAmplitude ?: 0) / 32767f
                    } catch (_: Exception) {
                        0f
                    }
                    _amplitudeLevel.value = amp.coerceIn(0f, 1f)
                    delay(80L)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start audio recording", e)
            stopRecordingInternal()
            Result.failure(e)
        }
    }

    fun stopRecording(): RecordedVoiceNote? {
        val elapsed = (System.currentTimeMillis() - recordStartMs).coerceAtLeast(500L)
        stopRecordingInternal()
        val file = currentFile ?: return null
        if (!file.exists() || file.length() == 0L) return null
        return try {
            val bytes = file.readBytes()
            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            RecordedVoiceNote(
                file = file,
                bytes = bytes,
                base64 = base64,
                durationMs = elapsed
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read recorded audio", e)
            null
        }
    }

    fun discardRecording() {
        stopRecordingInternal()
        currentFile?.delete()
        currentFile = null
        _recordingDurationMs.value = 0L
        _amplitudeLevel.value = 0f
    }

    private fun stopRecordingInternal() {
        timerJob?.cancel()
        timerJob = null
        _isRecording.value = false
        _amplitudeLevel.value = 0f
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
    }

    fun togglePlayFile(key: String, file: File) {
        if (_isPlaying.value && _playingKey.value == key) {
            stopPlayback()
            return
        }
        playInternal(key, file)
    }

    fun togglePlayBase64(key: String, base64: String) {
        if (_isPlaying.value && _playingKey.value == key) {
            stopPlayback()
            return
        }
        try {
            val decoded = Base64.decode(base64, Base64.DEFAULT)
            val tempFile = File(context.cacheDir, "playback_${key.hashCode()}.m4a")
            tempFile.writeBytes(decoded)
            playInternal(key, tempFile)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode voice attachment", e)
        }
    }

    private fun playInternal(key: String, file: File) {
        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
            }
            player = mp
            _isPlaying.value = true
            _playingKey.value = key
            _playbackProgress.value = 0f

            mp.setOnCompletionListener {
                stopPlayback()
            }

            playbackJob = scope.launch {
                while (isActive && _isPlaying.value) {
                    val p = player ?: break
                    val dur = p.duration.coerceAtLeast(1)
                    _playbackProgress.value = (p.currentPosition.toFloat() / dur).coerceIn(0f, 1f)
                    delay(100L)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play voice note", e)
            stopPlayback()
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        _isPlaying.value = false
        _playingKey.value = null
        _playbackProgress.value = 0f
    }

    fun release() {
        stopRecordingInternal()
        stopPlayback()
    }

    companion object {
        private const val TAG = "VoiceAudioManager"
    }
}
