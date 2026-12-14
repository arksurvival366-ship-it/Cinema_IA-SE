package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import com.example.model.AudiobookItem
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

data class PlaybackUiState(
    val activeBookId: String? = null,
    val activeBookTitle: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isPreviewSource: Boolean = false
)

class AudiobookPlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    fun togglePlayBook(item: AudiobookItem) {
        val current = _state.value
        if (current.activeBookId == item.id && mediaPlayer != null) {
            if (current.isPlaying) pause() else resume()
            return
        }
        playFile(
            id = item.id,
            title = item.title,
            filePath = item.localFilePath,
            fallbackDurationMs = item.durationMs,
            isSourcePreview = false
        )
    }

    fun playSourceUriPreview(uri: Uri, title: String, fallbackDurationMs: Long) {
        stop()
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, uri)
                prepare()
                start()
            }
            mediaPlayer = mp
            val dur = mp.duration.toLong().takeIf { it > 0 } ?: fallbackDurationMs
            _state.value = PlaybackUiState(
                activeBookId = "preview_${uri}",
                activeBookTitle = title,
                isPlaying = true,
                positionMs = 0L,
                durationMs = dur,
                playbackSpeed = 1.0f,
                isPreviewSource = true
            )
            mp.setOnCompletionListener {
                _state.value = _state.value.copy(isPlaying = false, positionMs = 0L)
                stopTicker()
            }
            startTicker()
        }
    }

    private fun playFile(
        id: String,
        title: String,
        filePath: String,
        fallbackDurationMs: Long,
        isSourcePreview: Boolean
    ) {
        val file = File(filePath)
        if (!file.exists()) return
        stop()
        runCatching {
            val speed = _state.value.playbackSpeed
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching {
                        playbackParams = playbackParams.setSpeed(speed)
                    }
                }
                start()
            }
            mediaPlayer = mp
            val dur = mp.duration.toLong().takeIf { it > 0 } ?: fallbackDurationMs
            _state.value = PlaybackUiState(
                activeBookId = id,
                activeBookTitle = title,
                isPlaying = true,
                positionMs = 0L,
                durationMs = dur,
                playbackSpeed = speed,
                isPreviewSource = isSourcePreview
            )
            mp.setOnCompletionListener {
                _state.value = _state.value.copy(isPlaying = false, positionMs = dur)
                stopTicker()
            }
            startTicker()
        }
    }

    fun pause() {
        runCatching { mediaPlayer?.pause() }
        _state.value = _state.value.copy(isPlaying = false)
        stopTicker()
    }

    fun resume() {
        runCatching {
            mediaPlayer?.start()
            _state.value = _state.value.copy(isPlaying = true)
            startTicker()
        }
    }

    fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        runCatching {
            mp.seekTo(clamped.toInt())
            _state.value = _state.value.copy(positionMs = clamped)
        }
    }

    fun skipBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun cycleSpeed() {
        val speeds = listOf(0.85f, 1.0f, 1.15f, 1.35f, 1.6f)
        val current = _state.value.playbackSpeed
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        val next = speeds[(idx + 1) % speeds.size]
        _state.value = _state.value.copy(playbackSpeed = next)
        val mp = mediaPlayer ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val wasPlaying = mp.isPlaying
                mp.playbackParams = mp.playbackParams.setSpeed(next)
                if (!wasPlaying) mp.pause()
            }
        }
    }

    fun stop() {
        stopTicker()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _state.value = PlaybackUiState(playbackSpeed = _state.value.playbackSpeed)
    }

    private fun startTicker() {
        stopTicker()
        tickerJob = scope.launch {
            while (true) {
                val mp = mediaPlayer ?: break
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                _state.value = _state.value.copy(positionMs = pos)
                delay(200L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }
}
