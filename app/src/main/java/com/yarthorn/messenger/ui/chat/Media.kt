package com.yarthorn.messenger.ui.chat

import com.yarthorn.messenger.ui.i18n.t
import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.yarthorn.messenger.data.Message
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatDuration
import com.yarthorn.messenger.media.Playback
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.foundation.layout.RowScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.random.Random

const val CIRCLE_MAX_MS = 60_000L
private val CIRCLE_SIZE = 220.dp

// ================================================================ голосовые

/** Голосовое в пузыре: кнопка ▶, «волна» с прогрессом, длительность. */
@Composable
fun VoiceContent(m: Message, showMeta: Boolean = true) {
    val att = m.file ?: return
    val c = Tg.colors
    val context = LocalContext.current
    val out = m.outgoing
    val isCurrent = Playback.currentId == m.id
    val playing = isCurrent && Playback.isPlaying
    val total = if (isCurrent && Playback.durationMs > 0) Playback.durationMs else att.duration
    val progress = if (isCurrent && total > 0) Playback.positionMs.toFloat() / total else 0f
    val upload = XmppClient.uploadProgress[m.id]
    Row(Modifier.widthIn(min = 220.dp, max = 270.dp).padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        if (upload != null) Box(Modifier.size(46.dp).background(c.button, CircleShape), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(progress = { upload.coerceIn(0.02f, 1f) }, color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
        } else RoundBtn(if (playing) Ico.PAUSE else Ico.PLAY, if (playing) t("Пауза") else t("Слушать"), 46.dp, c.button, Color.White) {
            att.playSource?.let { Playback.toggle(context, m.id, it) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Waveform(
                seed = m.id, progress = progress, played = if (out && c.isDark) c.timeOut else c.button, rest = c.quiet,
                // нажатие по «волне» - перемотка (у играющего сообщения)
                modifier = Modifier.fillMaxWidth().height(25.dp).pointerInput(isCurrent) { detectTapGestures { offset -> if (isCurrent) Playback.seekTo(offset.x / size.width) } },
            )
            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        isCurrent && Playback.positionMs > 0 -> formatDuration(Playback.positionMs)
                        total > 0 -> formatDuration(total)
                        else -> t("Голосовое")
                    },
                    color = if (out) c.timeOut else c.sub, fontSize = 13.sp,
                )
                if (isCurrent) { Spacer(Modifier.width(8.dp)); SpeedChip() }
                Spacer(Modifier.weight(1f))
                if (showMeta) MessageMeta(m)
            }
        }
    }
}

/** Скорость голосового: 1×, 1.5×, 2×. */
@Composable
internal fun SpeedChip() = Text(
    when (Playback.speed) { 1.5f -> "1.5×"; 2f -> "2×"; else -> "1×" },
    color = Tg.colors.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Tg.colors.pill).clickable { Playback.cycleSpeed() }.padding(horizontal = 9.dp, vertical = 2.dp),
)

/** Столбики «волны». У XMPP-голосовых нет данных о громкости, поэтому рисунок стабильный псевдослучайный. */
@Composable
private fun Waveform(seed: Long, progress: Float, played: Color, rest: Color, modifier: Modifier) {
    val bars = remember(seed) {
        val r = Random(seed)
        List(30) { 0.18f + r.nextFloat() * 0.82f }
    }
    Canvas(modifier) {
        val barW = 3.dp.toPx()
        val gap = (size.width - barW * bars.size) / (bars.size - 1)
        bars.forEachIndexed { i, h ->
            val x = i * (barW + gap)
            val barH = size.height * h
            drawRoundRect(
                color = if (i.toFloat() / bars.size < progress) played else rest,
                topLeft = Offset(x, (size.height - barH) / 2),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2),
            )
        }
    }
}

// ================================================================ кружочки

/** Кружочек: превью кадра, по нажатию - играет прямо в круге, по краю - прогресс. */
@Composable
fun CircleContent(m: Message) {
    val att = m.file ?: return
    val c = Tg.colors
    val context = LocalContext.current
    val isCurrent = Playback.currentId == m.id
    val total = if (isCurrent && Playback.durationMs > 0) Playback.durationMs else att.duration
    val progress = if (isCurrent && total > 0) Playback.positionMs.toFloat() / total else 0f
    val upload = XmppClient.uploadProgress[m.id]
    val source: Any? = att.localPath?.let { File(it) }?.takeIf { it.exists() } ?: att.url?.takeIf { !att.isEncryptedUrl }

    Box(Modifier.size(CIRCLE_SIZE)) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.2f)),
        ) {
            if (isCurrent) {
                // видео рисуем в TextureView - его, в отличие от SurfaceView, можно обрезать кругом
                val view = remember { mutableStateOf<TextureView?>(null) }
                AndroidView(
                    factory = { ctx -> TextureView(ctx).also { view.value = it; Playback.attachVideo(it) } },
                    modifier = Modifier.fillMaxSize(),
                )
                DisposableEffect(Unit) {
                    onDispose { view.value?.let { Playback.detachVideo(it) } }
                }
            } else {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(source)
                        .decoderFactory(VideoFrameDecoder.Factory())
                        .build(),
                    contentDescription = t("Видеосообщение"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // прогресс воспроизведения по краю
        if (isCurrent) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 4.dp.toPx()
                drawArc(
                    color = Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke),
                )
            }
        }
        if (upload != null) {
            CircularProgressIndicator(
                progress = { upload.coerceIn(0.02f, 1f) },
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(48.dp),
            )
        } else if (!isCurrent) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Ico.PLAY, 22.dp, Color.White)
            }
        }
        // длительность и время
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp),
        ) {
            if (total > 0) {
                Text(
                    formatDuration(if (isCurrent) Playback.positionMs else total),
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Box(
                Modifier
                    .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) { MessageMeta(m, onImage = true) }
        }
    }
}

// ================================================================ запись

/** Полоса записи голосового вместо поля ввода: мигающая точка, таймер, «‹ Влево для отмены». */
@Composable
fun RowScope.RecordingBar(startedAt: Long, dragX: Float) {
    val c = Tg.colors
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(startedAt) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(100)
        }
    }
    val blink by rememberInfiniteTransition(label = "rec").animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "dot",
    )
    // чем дальше палец увели влево, тем бледнее подсказка
    val hintAlpha = (1f + dragX / 300f).coerceIn(0.2f, 1f)
    Row(Modifier.weight(1f).height(50.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).alpha(blink).background(c.danger, CircleShape))
        Text(formatDuration(now - startedAt), color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
        Text(t("Влево для отмены"), color = c.sub, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f).alpha(hintAlpha))
    }
}

/**
 * Запись кружочка: круглое превью фронтальной камеры поверх чата.
 * [stop] = true - закончить; [cancel] - выбросить запись. [onDone] вызывается после завершения.
 */
@SuppressLint("MissingPermission")
@Composable
fun CircleRecorderOverlay(
    chatId: String,
    stop: Boolean,
    cancel: Boolean,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // COMPATIBLE = TextureView: только его можно обрезать кругом
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var cancelled by remember { mutableStateOf(false) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    // Запуск камеры и записи
    LaunchedEffect(Unit) {
        val p = context.cameraProvider()
        provider = p
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.SD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
            .setTargetVideoEncodingBitRate(1_200_000)
            .build()
        val capture = VideoCapture.withOutput(recorder)
        try {
            p.unbindAll()
            p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, capture)
        } catch (e: Exception) {
            Log.w("Circle", "camera bind failed", e)
            onDone()
            return@LaunchedEffect
        }
        val name = "circle_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
        val (id, file) = XmppClient.newAttachmentFile(name)
        startedAt = SystemClock.elapsedRealtime()
        // разрешение на микрофон проверено перед показом этого экрана
        recording = capture.output
            .prepareRecording(context, FileOutputOptions.Builder(file).build())
            .withAudioEnabled()
            .start(ContextCompat.getMainExecutor(context)) { event ->
                if (event is VideoRecordEvent.Finalize) {
                    val ms = event.recordingStats.recordedDurationNanos / 1_000_000
                    if (!cancelled && !event.hasError() && ms >= 1000 && file.length() > 0) {
                        XmppClient.sendRecorded(chatId, id, file, "video/mp4", ms)
                    } else {
                        file.delete()
                    }
                    p.unbindAll()
                    onDone()
                }
            }
    }
    // Таймер и автостоп через минуту
    LaunchedEffect(startedAt) {
        while (startedAt > 0) {
            now = SystemClock.elapsedRealtime()
            if (now - startedAt >= CIRCLE_MAX_MS) {
                recording?.stop()
                break
            }
            delay(50)
        }
    }
    // Палец отпущен
    LaunchedEffect(stop) {
        if (stop) {
            cancelled = cancel
            val r = recording
            if (r != null) r.stop() else {
                provider?.unbindAll()
                onDone()
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (recording != null && !stop) {
                cancelled = true
                recording?.stop()
            }
        }
    }

    val elapsed = if (startedAt > 0) now - startedAt else 0L
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(290.dp), contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier
                        .size(274.dp)
                        .clip(CircleShape),
                )
                // красное кольцо - сколько осталось из минуты
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 5.dp.toPx()
                    drawArc(
                        color = Color(0xFFC8453F),
                        startAngle = -90f,
                        sweepAngle = 360f * (elapsed.toFloat() / CIRCLE_MAX_MS).coerceIn(0f, 1f),
                        useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(stroke),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(formatDuration(elapsed), color = Color.White, fontSize = 18.sp)
        }
    }
}

private suspend fun Context.cameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({ cont.resume(future.get()) }, ContextCompat.getMainExecutor(this))
    }
