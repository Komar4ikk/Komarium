package com.yarthorn.messenger.media

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Один плеер на всё приложение: голосовые и кружочки.
 * Одновременно играет только одно сообщение.
 */
object Playback {
    private var player: ExoPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    /** id сообщения, которое сейчас загружено в плеер. */
    var currentId by mutableStateOf<Long?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set

    /** Скорость голосовых: 1× → 1.5× → 2×. */
    var speed by mutableFloatStateOf(1f)
        private set

    fun cycleSpeed() {
        speed = when (speed) {
            1f -> 1.5f
            1.5f -> 2f
            else -> 1f
        }
        player?.setPlaybackSpeed(speed)
    }

    /** Перемотка на долю [fraction] (0..1) - нажатием по «волне». */
    fun seekTo(fraction: Float) {
        val p = player ?: return
        if (p.duration > 0) {
            p.seekTo((p.duration * fraction.coerceIn(0f, 1f)).toLong())
            positionMs = p.currentPosition
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            val p = player ?: return
            positionMs = p.currentPosition
            if (p.duration != C.TIME_UNSET) durationMs = p.duration
            if (p.isPlaying) handler.postDelayed(this, 50)
        }
    }

    private fun player(context: Context): ExoPlayer =
        player ?: ExoPlayer.Builder(context.applicationContext).build().also { p ->
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    if (playing) {
                        handler.removeCallbacks(ticker)
                        handler.post(ticker)
                    }
                }

                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) {
                        // доиграло - возвращаемся в начало
                        currentId = null
                        positionMs = 0
                    }
                }
            })
            player = p
        }

    /** Нажали «играть» у сообщения: то же - пауза/продолжить, другое - начать его. */
    fun toggle(context: Context, messageId: Long, source: String) {
        val p = player(context)
        if (currentId == messageId) {
            if (p.isPlaying) p.pause() else p.play()
            return
        }
        p.stop()
        currentId = messageId
        positionMs = 0
        durationMs = 0
        p.setMediaItem(MediaItem.fromUri(source))
        p.prepare()
        p.setPlaybackSpeed(speed)
        p.play()
    }

    fun stop() {
        player?.stop()
        currentId = null
        isPlaying = false
        positionMs = 0
    }

    /** Кружочек на экране - показываем видео в его TextureView. */
    fun attachVideo(view: TextureView) {
        player?.setVideoTextureView(view)
    }

    fun detachVideo(view: TextureView) {
        player?.clearVideoTextureView(view)
    }
}
