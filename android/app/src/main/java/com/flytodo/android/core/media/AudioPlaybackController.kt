package com.flytodo.android.core.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.flytodo.android.core.model.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * 全局单一音频播放控制器（对齐设计文档 7.3 节）：
 * - 全 App 同一时刻仅允许播放一条音频；
 * - 共享带 MediaAuthFallbackInterceptor 的 OkHttpClient，支持短期签名过期自动 Bearer 兜底；
 * - 集成系统 AudioFocus 与 ACTION_AUDIO_BECOMING_NOISY 耳机拔出自动暂停。
 */
class AudioPlaybackController(
    private val context: Context,
    private val mediaOkHttpClient: OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var progressJob: Job? = null
    private var noisyReceiverRegistered = false
    private var resumeOnFocusGain = false

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pause()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                stop()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeOnFocusGain = _state.value.isPlaying
                pause()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    player?.play()
                }
            }
        }
    }

    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        .setOnAudioFocusChangeListener(focusChangeListener)
        .build()

    @OptIn(UnstableApi::class)
    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val okHttpFactory = OkHttpDataSource.Factory(mediaOkHttpClient)
        val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)
        val exo = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _state.value = _state.value.copy(isBuffering = true, error = null)
                    }
                    Player.STATE_READY -> {
                        _state.value = _state.value.copy(
                            isBuffering = false,
                            durationMs = exo.duration.coerceAtLeast(0L),
                            error = null,
                        )
                    }
                    Player.STATE_ENDED -> {
                        exo.seekTo(0L)
                        exo.pause()
                        unregisterNoisyReceiver()
                        audioManager.abandonAudioFocusRequest(focusRequest)
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isBuffering = false,
                            positionMs = 0L,
                        )
                        stopProgressTicker()
                    }
                    Player.STATE_IDLE -> {
                        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
                if (isPlaying) {
                    startProgressTicker()
                } else {
                    stopProgressTicker()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                unregisterNoisyReceiver()
                audioManager.abandonAudioFocusRequest(focusRequest)
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    error = error.message ?: "音频播放失败",
                )
                stopProgressTicker()
            }
        })

        player = exo
        return exo
    }

    fun togglePlay(audioId: String, uriOrUrl: String) {
        scope.launch {
            val current = _state.value
            if (current.activeAudioId == audioId) {
                val exo = player
                if (exo != null && current.isPlaying) {
                    pause()
                    return@launch
                } else if (exo != null && exo.playbackState != Player.STATE_IDLE) {
                    if (requestAudioFocus()) {
                        registerNoisyReceiver()
                        exo.play()
                    }
                    return@launch
                }
            }

            // 切换到另一条音频：先停旧的，保持互斥
            stopProgressTicker()
            val exo = ensurePlayer()
            exo.stop()
            if (!requestAudioFocus()) return@launch
            registerNoisyReceiver()

            _state.value = PlaybackState(
                activeAudioId = audioId,
                isPlaying = false,
                isBuffering = true,
                positionMs = 0L,
                durationMs = 0L,
                error = null,
            )
            exo.setMediaItem(MediaItem.fromUri(uriOrUrl))
            exo.prepare()
            exo.play()
        }
    }

    fun pause() {
        scope.launch {
            player?.pause()
            unregisterNoisyReceiver()
            stopProgressTicker()
        }
    }

    fun stop() {
        scope.launch {
            player?.stop()
            unregisterNoisyReceiver()
            audioManager.abandonAudioFocusRequest(focusRequest)
            stopProgressTicker()
            _state.value = PlaybackState()
        }
    }

    private fun requestAudioFocus(): Boolean {
        val res = audioManager.requestAudioFocus(focusRequest)
        return res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun registerNoisyReceiver() {
        if (!noisyReceiverRegistered) {
            ContextCompat.registerReceiver(
                context,
                noisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (noisyReceiverRegistered) {
            runCatching { context.unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (player?.isPlaying == true) {
                val exo = player ?: break
                _state.value = _state.value.copy(
                    positionMs = exo.currentPosition.coerceAtLeast(0L),
                    durationMs = exo.duration.coerceAtLeast(0L),
                )
                delay(250L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressJob?.cancel()
        progressJob = null
    }
}
