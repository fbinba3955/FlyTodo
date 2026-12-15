package com.flytodo.android.core.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordingState(
    val isRecording: Boolean = false,
    val durationMs: Long = 0L,
    val amplitude: Float = 0f,
    val amplitudes: List<Float> = emptyList(),
    val error: String? = null,
)

/**
 * 标准 M4A (MPEG-4 + AAC-LC 44.1kHz / 64kbps 单声道) 现场录音器，
 * 与后端 ALLOWED_AUDIO_EXT_MIME (.m4a -> audio/mp4) 完全契合。
 */
class M4aAudioRecorder(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    fun start(targetDir: File): Result<File> {
        stopInternal(deleteFile = true)
        return runCatching {
            targetDir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(targetDir, "voice_$stamp.m4a")
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44_100)
                setAudioChannels(1)
                setAudioEncodingBitRate(64_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = file
            startTimeMs = System.currentTimeMillis()
            _state.value = RecordingState(isRecording = true, durationMs = 0L, amplitudes = emptyList())
            startTicker()
            file
        }.onFailure { err ->
            _state.value = RecordingState(isRecording = false, error = err.message ?: "启动录音失败")
            stopInternal(deleteFile = true)
        }
    }

    fun stop(): Pair<File, Long>? {
        val file = outputFile
        val duration = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
        val ok = stopInternal(deleteFile = false)
        return if (ok && file != null && file.exists() && file.length() > 0L) {
            file to duration
        } else {
            file?.delete()
            null
        }
    }

    fun cancel() {
        stopInternal(deleteFile = true)
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (recorder != null) {
                val rawAmp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                val normalized = (rawAmp / 32767f).coerceIn(0.05f, 1f)
                val elapsed = System.currentTimeMillis() - startTimeMs
                val history = (_state.value.amplitudes + normalized).takeLast(28)
                _state.value = _state.value.copy(
                    isRecording = true,
                    durationMs = elapsed,
                    amplitude = normalized,
                    amplitudes = history,
                )
                delay(100L)
            }
        }
    }

    private fun stopInternal(deleteFile: Boolean): Boolean {
        tickerJob?.cancel()
        tickerJob = null
        val mr = recorder
        recorder = null
        val file = outputFile
        outputFile = null
        var stoppedCleanly = false
        if (mr != null) {
            stoppedCleanly = runCatching {
                mr.stop()
                true
            }.getOrDefault(false)
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        if (deleteFile) {
            file?.delete()
        }
        _state.value = RecordingState(isRecording = false)
        return stoppedCleanly
    }
}
