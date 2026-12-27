package com.yarthorn.messenger.calls

import com.yarthorn.messenger.ui.i18n.tDyn
import com.yarthorn.messenger.ui.i18n.t
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatDuration
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.core.view.WindowCompat
import com.yarthorn.messenger.ui.theme.YarthornTheme
import kotlinx.coroutines.delay

/** Экран звонка. Показывается и поверх экрана блокировки телефона. */
class CallActivity : ComponentActivity() {

    private var acceptRequest by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (intent?.action == ACTION_ACCEPT) acceptRequest++

        setContent {
            val dark = AppSettings.darkTheme ?: isSystemInDarkTheme()
            YarthornTheme(dark = dark) {
                CallScreen(acceptRequest = acceptRequest, onClose = { finish() }) { onVideo ->
                    // значки в строке состояния: тёмные только на светлом фоне без видео
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark && !onVideo
                        isAppearanceLightNavigationBars = !dark && !onVideo
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == ACTION_ACCEPT) acceptRequest++
    }

    companion object {
        const val ACTION_ACCEPT = "com.yarthorn.messenger.call.ACCEPT"
    }
}

@Composable
private fun CallScreen(acceptRequest: Int, onClose: () -> Unit, onLook: (onVideo: Boolean) -> Unit) {
    val look = Tg.colors
    val context = LocalContext.current
    val call = CallManager.call
    var seen by remember { mutableStateOf(false) }

    // Принять - только с разрешением на микрофон (и камеру, если видеозвонок)
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        ) CallManager.accept() else CallManager.decline()
    }
    fun accept() {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (CallManager.call?.video == true) add(Manifest.permission.CAMERA)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) CallManager.accept() else askPermissions.launch(needed.toTypedArray())
    }
    LaunchedEffect(acceptRequest) { if (acceptRequest > 0) accept() }

    // Закрываемся, когда звонок кончился (или так и не начался)
    LaunchedEffect(call == null) {
        if (call != null) {
            seen = true
        } else {
            if (!seen) delay(3000)
            if (CallManager.call == null) onClose()
        }
    }
    BackHandler { /* во время звонка «назад» не закрывает экран - для этого есть «Завершить» */ }

    val c = call
    val contact = c?.peer?.let { XmppClient.chat(it)?.contact }
    val name = contact?.name ?: c?.peer?.substringBefore('@') ?: ""

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(c?.status) {
        while (c?.status == CallManager.Status.ACTIVE) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
    }

    val video = c?.video == true
    val statusText = when (c?.status) {
        CallManager.Status.PROPOSING -> t("Вызов…")
        CallManager.Status.RINGING_OUT -> t("Звонок…")
        CallManager.Status.RINGING_IN -> if (video) t("Входящий видеозвонок") else t("Входящий аудиозвонок")
        CallManager.Status.CONNECTING -> t("Соединение…")
        CallManager.Status.ACTIVE -> formatDuration(now - (c?.startedAt ?: now))
        CallManager.Status.ENDED -> c?.endText?.let { tDyn(it) } ?: t("Звонок завершён")
        null -> ""
    }
    val liveVideo = video && c?.status != CallManager.Status.RINGING_IN && c?.status != CallManager.Status.ENDED
    val remoteVideo = liveVideo && c?.remoteVideo == true
    val cameraOn = c?.cameraOn != false
    val mirror = c?.frontCamera != false && c?.screenSharing != true

    // Видео собеседника открыто - кнопки через 4 секунды прячутся, чтобы не закрывать картинку; касание возвращает
    val canHide = remoteVideo && c?.status == CallManager.Status.ACTIVE
    var controls by remember { mutableStateOf(true) }
    var touched by remember { mutableLongStateOf(0L) }
    LaunchedEffect(canHide, controls, touched) {
        if (!canHide) controls = true
        else if (controls) {
            delay(4_000)
            controls = false
        }
    }
    val showControls = controls || !canHide
    val onVideo = remoteVideo || (liveVideo && cameraOn)
    SideEffect { onLook(onVideo) }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // любое касание продлевает показ кнопок; само касание не перехватываем
                awaitPointerEventScope {
                    while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) touched++
                }
            }
            .background(look.base),
    ) {
        // Видео: собеседник на весь экран, мы - в окошке; пока его видео нет - мы на весь экран
        if (remoteVideo) {
            // чужой экран или камера «лёжа» помещаются целиком, без обрезки; обычное видео - во весь экран
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                VideoView(remote = true, mirror = false, overlay = false, modifier = Modifier)
            }
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = t("Показать или скрыть кнопки"),
                ) { controls = !controls },
            )
            if (cameraOn) {
                VideoView(
                    remote = false,
                    mirror = mirror,
                    overlay = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .systemBarsPadding()
                        .padding(12.dp)
                        .size(width = 104.dp, height = 144.dp)
                        .clip(RoundedCornerShape(18.dp)),
                )
            }
        } else if (liveVideo && cameraOn) {
            VideoView(remote = false, mirror = mirror, overlay = false, modifier = Modifier.fillMaxSize())
        }

        if (remoteVideo) {
            // поверх видео - только имя и время, и то вместе с кнопками
            if (showControls) Column(Modifier.align(Alignment.TopStart).systemBarsPadding().padding(14.dp).background(Color(0x73000000), RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(name, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(statusText, color = Color.White, fontSize = 14.sp)
            }
        } else {
            val ink = if (onVideo) Color.White else look.textPrimary
            val sub = if (onVideo) Color(0xE6FFFFFF) else look.sub
            Column(
                Modifier.fillMaxSize().then(if (onVideo) Modifier.background(Color(0x59000000)) else Modifier).systemBarsPadding().padding(bottom = 130.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(name.ifEmpty { "?" }, 138.dp, key = c?.peer ?: "", image = contact?.avatar)
                Text(name, color = ink, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 22.dp, start = 24.dp, end = 24.dp))
                Text(statusText, color = sub, fontSize = 16.sp, modifier = Modifier.padding(top = 5.dp))
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Ico.LOCK, 14.dp, sub)
                    Text(t("Звонок шифруется (DTLS-SRTP)"), color = sub, fontSize = 13.sp, modifier = Modifier.padding(start = 5.dp))
                }
            }
        }
        AnimatedVisibility(showControls, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            when (c?.status) {
                CallManager.Status.RINGING_IN -> Row(Modifier.fillMaxWidth().systemBarsPadding().padding(bottom = 44.dp), Arrangement.spacedBy(80.dp, Alignment.CenterHorizontally)) {
                    CallButton(Ico.HANGUP, t("Отклонить"), Look.RED, onVideo, size = 72.dp) { CallManager.decline() }
                    CallButton(if (video) Ico.VIDEO else Ico.PHONE, t("Принять"), Look.GREEN, onVideo, size = 72.dp) { accept() }
                }
                CallManager.Status.ENDED, null -> Unit
                else -> Controls(c, video, cameraOn, onVideo)
            }
        }
    }
}

/** Панель кнопок во время звонка. */
@Composable
private fun Controls(c: CallManager.Call, video: Boolean, cameraOn: Boolean, onVideo: Boolean) {
    val context = LocalContext.current
    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val data = res.data
        if (res.resultCode == android.app.Activity.RESULT_OK && data != null) CallService.startProjection(context, data)
    }
    Row(
        Modifier.systemBarsPadding().padding(horizontal = 12.dp, vertical = 20.dp).fillMaxWidth()
            .background(if (onVideo) Color(0xB3141517) else Tg.colors.surface, RoundedCornerShape(26.dp)).padding(horizontal = 4.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top,
    ) {
        val each = Modifier.weight(1f)
        RouteButton(c, onVideo, video, each)
        if (video) {
            val sharing = c.screenSharing
            CallButton(Ico.FLIP, t("Повернуть"), Look.QUIET, onVideo, each, small = true) { CallManager.switchCamera() }
            CallButton(Ico.VIDEO, t("Камера"), if (cameraOn) Look.QUIET else Look.ON, onVideo, each, small = true, slash = !cameraOn) { CallManager.toggleCamera() }
            CallButton(Ico.SCREEN, if (sharing) t("Стоп") else t("Экран"), if (sharing) Look.ON else Look.QUIET, onVideo, each, small = true) {
                if (sharing) CallManager.stopScreenShare()
                else {
                    val mpm = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
                    runCatching { shareLauncher.launch(mpm.createScreenCaptureIntent()) }
                }
            }
        }
        CallButton(Ico.MIC, t("Микрофон"), if (c.muted) Look.ON else Look.QUIET, onVideo, each, small = video, slash = c.muted) { CallManager.toggleMute() }
        CallButton(Ico.HANGUP, t("Завершить"), Look.RED, onVideo, each, small = video) { CallManager.hangup() }
    }
}

/** Экран видео WebRTC. [overlay] - поверх другого видео (наше окошко). */
@Composable
private fun VideoView(remote: Boolean, mirror: Boolean, overlay: Boolean, modifier: Modifier) {
    AndroidView(
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(CallManager.egl.eglBaseContext, null)
                // второе - для кадра другой ориентации (чужой экран на телефоне): показываем целиком
                if (remote) setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL, RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                else setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setMirror(mirror)
                if (overlay) setZOrderMediaOverlay(true)
                if (remote) CallManager.attachRemote(this) else CallManager.attachLocal(this)
            }
        },
        update = { it.setMirror(mirror) },
        onRelease = {
            if (remote) CallManager.detachRemote(it) else CallManager.detachLocal(it)
            it.release()
        },
        modifier = modifier,
    )
}

private enum class Look { QUIET, ON, RED, GREEN }

@Composable
private fun CallButton(ico: Ico, label: String, look: Look, onVideo: Boolean, modifier: Modifier = Modifier, small: Boolean = false, slash: Boolean = false, size: Dp = if (small) 48.dp else 60.dp, onClick: () -> Unit) {
    val c = Tg.colors
    val fill = when (look) {
        Look.RED -> Color(0xFFC8453F)
        Look.GREEN -> Color(0xFF2E8B57)
        Look.ON -> if (onVideo) Color.White else c.textPrimary
        Look.QUIET -> if (onVideo) Color(0x33FFFFFF) else c.pill
    }
    val tint = when (look) {
        Look.RED, Look.GREEN -> Color.White
        Look.ON -> if (onVideo) Color(0xFF15171A) else c.surface
        Look.QUIET -> if (onVideo) Color.White else c.accent
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        RoundBtn(ico, label, size, fill, tint, slash, onClick = onClick)
        Text(label, color = if (onVideo) Color.White else c.textPrimary, fontSize = if (small) 11.sp else 13.sp, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = 7.dp))
    }
}

/** Кнопка «Звук»: если есть только телефон и динамик - переключает; иначе - меню (Bluetooth, наушники…). */
@Composable
private fun RouteButton(c: CallManager.Call, onVideo: Boolean, small: Boolean, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        CallButton(routeIcon(c.route), routeLabel(c.route), if (c.route != CallManager.Route.EARPIECE) Look.ON else Look.QUIET, onVideo, small = small) {
            if (c.routes.size <= 2) CallManager.toggleSpeaker() else menu = true
        }
        Menu(menu, { menu = false }) {
            c.routes.forEach { r -> MenuItem(routeIcon(r), routeLabel(r), if (r == c.route) Tg.colors.accent else Tg.colors.textPrimary) { menu = false; CallManager.setRoute(r) } }
        }
    }
}

private fun routeIcon(r: CallManager.Route): Ico = when (r) {
    CallManager.Route.SPEAKER -> Ico.SOUND
    CallManager.Route.EARPIECE -> Ico.PHONE
    CallManager.Route.WIRED -> Ico.HEADSET
    CallManager.Route.BLUETOOTH -> Ico.BLUETOOTH
}

private fun routeLabel(r: CallManager.Route): String = when (r) {
    CallManager.Route.SPEAKER -> t("Динамик")
    CallManager.Route.EARPIECE -> t("Телефон")
    CallManager.Route.WIRED -> t("Наушники")
    CallManager.Route.BLUETOOTH -> "Bluetooth"
}
