package com.yarthorn.messenger.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.yarthorn.messenger.data.XmppClient
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Запись голосового: AAC в .m4a - его понимают Conversations, Gajim, Monocles и др. */
class VoiceRecorder(private val context: Context) {

    class Result(val id: Long, val file: File, val durationMs: Long)

    private var recorder: MediaRecorder? = null
    private var id = 0L
    private var file: File? = null
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    fun start(): Boolean {
        if (recorder != null) return true
        val name = "voice_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".m4a"
        val (newId, f) = XmppClient.newAttachmentFile(name)
        return try {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setAudioChannels(1)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            id = newId
            file = f
            startedAt = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) {
            Log.w("VoiceRecorder", "start failed", e)
            f.delete()
            false
        }
    }

    /** Громкость сейчас (0..1) - для анимации кнопки. */
    fun level(): Float = ((recorder?.maxAmplitude ?: 0) / 20_000f).coerceIn(0f, 1f)

    /** Остановить. null - запись не получилась (слишком короткая или ошибка) либо отменена. */
    fun stop(cancel: Boolean): Result? {
        val r = recorder ?: return null
        recorder = null
        val duration = SystemClock.elapsedRealtime() - startedAt
        val ok = runCatching { r.stop() }.isSuccess // stop() падает, если записалось меньше ~0.5 с
        r.release()
        val f = file ?: return null
        if (cancel || !ok || duration < 700) {
            f.delete()
            return null
        }
        return Result(id, f, duration)
    }
}
