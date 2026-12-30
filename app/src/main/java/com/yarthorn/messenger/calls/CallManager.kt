package com.yarthorn.messenger.calls

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioDeviceCallback
import android.media.projection.MediaProjection
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.VideoCapturer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.yarthorn.messenger.Notifier
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jivesoftware.smack.packet.IQ
import org.jivesoftware.smack.packet.Message
import org.jivesoftware.smack.packet.StandardExtensionElement
import org.jivesoftware.smack.packet.Stanza
import org.jivesoftware.smack.packet.StanzaBuilder
import org.jivesoftware.smack.tcp.XMPPTCPConnection
import org.jivesoftware.smackx.delay.packet.DelayInformation
import org.jxmpp.jid.Jid
import org.jxmpp.jid.impl.JidCreate
import org.webrtc.AudioSource
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.RtpReceiver
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Аудиозвонки, совместимые с Conversations:
 *  • договариваемся о звонке через JMI (XEP-0353: propose / ringing / proceed / reject / retract),
 *  • соединение - Jingle RTP (XEP-0166/0167) + ICE (XEP-0176) + DTLS-SRTP (XEP-0320),
 *  • сам звук - WebRTC. SDP ↔ Jingle переводим в Jingle.kt.
 * Вся работа - в одном фоновом потоке ([scope]); состояние для экрана - [call].
 */
object CallManager {
    private const val TAG = "Calls"

    enum class Status { PROPOSING, RINGING_OUT, RINGING_IN, CONNECTING, ACTIVE, ENDED }

    data class Call(
        val sid: String,
        val peer: String,
        val peerFull: String? = null,
        val outgoing: Boolean,
        val status: Status,
        val startedAt: Long = 0L,
        val muted: Boolean = false,
        val speaker: Boolean = false,
        val endText: String? = null,
        val accepted: Boolean = false,
        /** Видеозвонок. */
        val video: Boolean = false,
        val cameraOn: Boolean = true,
        val frontCamera: Boolean = true,
        /** Куда идёт звук и что доступно. */
        val route: Route = Route.EARPIECE,
        val routes: List<Route> = listOf(Route.EARPIECE, Route.SPEAKER),
        /** Показываем экран вместо камеры. */
        val screenSharing: Boolean = false,
        /** Пришло видео собеседника. */
        val remoteVideo: Boolean = false,
    )

    /** Текущий звонок для экрана (null - звонка нет). */
    var call by mutableStateOf<Call?>(null)
        private set

    /** Что мы умеем - по этим «возможностям» Conversations показывает кнопку звонка. */
    val FEATURES = listOf(
        JINGLE_NS, RTP_NS, "urn:xmpp:jingle:apps:rtp:audio", "urn:xmpp:jingle:apps:rtp:video", ICE_NS, DTLS_NS, JMI_NS,
        GROUP_NS, FB_NS, HDR_NS, SSMA_NS,
    )

    private lateinit var appContext: Context
    private var connection: () -> XMPPTCPConnection? = { null }
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Executors.newSingleThreadExecutor().asCoroutineDispatcher())

    // --- всё ниже трогаем только из scope
    private var cur: Call? = null
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var remoteSet = false
    private val pendingRemote = mutableListOf<IceCandidate>()
    private var canTrickle = false
    private val pendingLocal = mutableListOf<IceCandidate>()
    private var localSession: RtpSession? = null
    private var remoteNames: List<String> = emptyList()
    private var sessionStarted = false
    private var timeoutJob: Job? = null
    private var disconnectJob: Job? = null
    private var proximity: PowerManager.WakeLock? = null

    // --- видео
    /** Общий OpenGL-контекст для камеры, кодеков и экранов видео. */
    val egl: EglBase by lazy { EglBase.create() }
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var capturer: CameraVideoCapturer? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var localSink: VideoSink? = null
    private var remoteSink: VideoSink? = null

    fun init(context: Context, connectionProvider: () -> XMPPTCPConnection?) {
        appContext = context.applicationContext
        connection = connectionProvider
    }

    private fun publish(c: Call?) {
        cur = c
        main.post { call = c; XmppClient.updateClientState() }
    }

    private fun toast(text: String) = main.post { Toast.makeText(appContext, com.yarthorn.messenger.ui.i18n.tDyn(text), Toast.LENGTH_SHORT).show() }

    private fun nameOf(jid: String) = XmppClient.chat(jid)?.contact?.name ?: jid.substringBefore('@')

    // =================================================================== действия с экрана

    /** Позвонить ([video] - видеозвонок). Экран звонка открывается сразу. */
    fun startCall(context: Context, peer: String, video: Boolean = false) {
        scope.launch {
            if (cur != null) return@launch
            if (peer in com.yarthorn.messenger.data.Blocked) {
                toast("Вы заблокировали этого человека")
                return@launch
            }
            XmppClient.acceptRequest(peer) // звоним сами - значит, знакомы
            val conn = connection()?.takeIf { it.isAuthenticated }
            if (conn == null) {
                toast("Нет подключения к серверу")
                return@launch
            }
            val sid = UUID.randomUUID().toString()
            publish(Call(sid, peer, outgoing = true, status = Status.PROPOSING, video = video))
            sendJmi(conn, JidCreate.bareFrom(peer), "propose", sid, media = if (video) listOf("audio", "video") else listOf("audio"))
            timeoutJob = scope.launch {
                delay(60_000)
                val c = cur
                if (c?.sid == sid && (c.status == Status.PROPOSING || c.status == Status.RINGING_OUT)) {
                    sendJmi(conn, JidCreate.bareFrom(peer), "retract", sid)
                    end("Нет ответа", (if (video) "📹" else "📞") + " Исходящий звонок · нет ответа")
                }
            }
        }
        context.startActivity(Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Принять входящий (разрешение на микрофон уже есть). */
    fun accept() {
        scope.launch {
            val c = cur ?: return@launch
            if (c.status != Status.RINGING_IN || c.accepted) return@launch
            val conn = connection() ?: return@launch
            Ringer.stop()
            Notifier.cancelIncomingCall(appContext)
            publish(c.copy(status = Status.CONNECTING, accepted = true))
            startCallAudio(c.video)
            // своим другим устройствам - «принято здесь», звонящему - «продолжай»
            sendJmi(conn, conn.user.asBareJid(), "accept", c.sid)
            sendJmi(conn, JidCreate.from(c.peerFull ?: c.peer), "proceed", c.sid)
            // если «session-initiate» не придёт - не висим вечно
            timeoutJob = scope.launch {
                delay(30_000)
                if (cur?.sid == c.sid && !sessionStarted) end("Не удалось соединиться", "📞 Входящий звонок · не соединилось")
            }
        }
    }

    fun decline() {
        scope.launch {
            val c = cur ?: return@launch
            if (c.status != Status.RINGING_IN) return@launch
            connection()?.let { sendJmi(it, JidCreate.from(c.peerFull ?: c.peer), "reject", c.sid) }
            end("Звонок отклонён", "📞 Отклонённый звонок")
        }
    }

    fun hangup() {
        scope.launch {
            val c = cur ?: return@launch
            val conn = connection()
            when {
                c.status == Status.ENDED -> publish(null)
                c.status == Status.RINGING_IN -> {
                    conn?.let { sendJmi(it, JidCreate.from(c.peerFull ?: c.peer), "reject", c.sid) }
                    end("Звонок отклонён", "📞 Отклонённый звонок")
                }
                c.outgoing && !sessionStarted -> {
                    conn?.let { sendJmi(it, JidCreate.bareFrom(c.peer), "retract", c.sid) }
                    end("Звонок отменён", "📞 Исходящий звонок · отменён")
                }
                else -> {
                    conn?.let { sendTerminate(it, c, "success") }
                    end("Звонок завершён")
                }
            }
        }
    }

    fun toggleMute() {
        scope.launch {
            val c = cur ?: return@launch
            val muted = !c.muted
            audioTrack?.setEnabled(!muted)
            publish(c.copy(muted = muted))
        }
    }

    fun toggleSpeaker() {
        val c = cur ?: return
        setRoute(if (c.route == Route.SPEAKER) defaultRoute(c.routes, video = false) else Route.SPEAKER)
    }

    // =================================================================== JMI

    /** Сообщение с JMI-элементом (вызывается из Smack). */
    fun onJmi(stanza: Stanza) {
        val msg = stanza as? Message ?: return
        val xml = msg.toXML().toString()
        val from = msg.from?.toString() ?: return
        val delayed = DelayInformation.from(msg)?.stamp?.time
        scope.launch { handleJmi(xml, from, delayed) }
    }

    private fun handleJmi(xml: String, fromFull: String, delayedTs: Long?) {
        val conn = connection() ?: return
        val me = conn.user.asBareJid().toString()
        val fromBare = fromFull.substringBefore('/')
        val tag = Regex("""<(propose|retract|accept|proceed|reject|ringing)\b([^>]*)>""").findAll(xml)
            .firstOrNull { it.groupValues[2].contains(JMI_NS) } ?: return
        val action = tag.groupValues[1]
        val id = Regex("""\bid=['"]([^'"]+)['"]""").find(tag.groupValues[2])?.groupValues?.get(1) ?: return
        val c = cur

        when (action) {
            "propose" -> {
                if (fromBare == me) return // это мы звоним с другого устройства
                if (fromBare in com.yarthorn.messenger.data.Blocked) return
                // незнакомым звонить нельзя: остаётся пропущенный в запросах, а звонящий об этом не узнает
                if (XmppClient.chat(fromBare)?.request != false) {
                    XmppClient.addCallNote(fromBare, "📞 Пропущенный звонок", outgoing = false, missed = true)
                    return
                }
                if (delayedTs != null && System.currentTimeMillis() - delayedTs > 45_000) {
                    XmppClient.addCallNote(fromBare, "📞 Пропущенный звонок", outgoing = false, missed = true)
                    return
                }
                if (c != null) { // заняты
                    sendJmi(conn, JidCreate.from(fromFull), "reject", id)
                    return
                }
                val video = xml.contains("media='video'") || xml.contains("media=\"video\"")
                publish(Call(id, fromBare, fromFull, outgoing = false, status = Status.RINGING_IN, video = video))
                sendJmi(conn, JidCreate.from(fromFull), "ringing", id)
                Ringer.start(appContext)
                val contact = XmppClient.chat(fromBare)?.contact
                Notifier.showIncomingCall(appContext, contact?.name ?: nameOf(fromBare), contact?.avatar, video)
                if (XmppClient.appVisible) {
                    appContext.startActivity(Intent(appContext, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            "retract" -> if (c?.sid == id && c.status == Status.RINGING_IN) {
                end("Звонок отменён", "📞 Пропущенный звонок", missed = true)
            }
            "accept" -> if (fromBare == me && c?.sid == id && c.status == Status.RINGING_IN && !c.accepted) {
                // ответили на другом нашем устройстве
                Ringer.stop()
                Notifier.cancelIncomingCall(appContext)
                publish(null)
            }
            "reject" -> if (c != null && c.sid == id) {
                if (c.outgoing && fromBare != me) {
                    end("Звонок отклонён", "📞 Исходящий звонок · отклонён")
                } else if (!c.outgoing && fromBare == me && !c.accepted) { // отклонили на другом нашем устройстве
                    Ringer.stop()
                    Notifier.cancelIncomingCall(appContext)
                    publish(null)
                }
            }
            "ringing" -> if (c?.sid == id && c.outgoing && c.status == Status.PROPOSING) {
                publish(c.copy(status = Status.RINGING_OUT))
            }
            "proceed" -> if (c?.sid == id && c.outgoing && (c.status == Status.PROPOSING || c.status == Status.RINGING_OUT)) {
                timeoutJob?.cancel()
                publish(c.copy(peerFull = fromFull, status = Status.CONNECTING))
                startCallAudio(c.video)
                scope.launch { initiateSession(conn, fromFull) }
            }
        }
    }

    private fun sendJmi(conn: XMPPTCPConnection, to: Jid, element: String, sid: String, media: List<String> = emptyList()) {
        runCatching {
            val ext = StandardExtensionElement.builder(element, JMI_NS).addAttribute("id", sid)
            media.forEach { m ->
                ext.addElement(StandardExtensionElement.builder("description", RTP_NS).addAttribute("media", m).build())
            }
            val msg = StanzaBuilder.buildMessage()
                .to(to)
                .ofType(Message.Type.chat)
                .addExtension(ext.build())
                .addExtension(StandardExtensionElement.builder("store", "urn:xmpp:hints").build())
                .build()
            conn.sendStanza(msg)
        }.onFailure { Log.w(TAG, "JMI $element failed", it) }
    }

    // =================================================================== Jingle

    /** Входящий Jingle-запрос (ответ «result» Smack уже отправил). */
    fun onJingle(xml: String, from: String) {
        scope.launch {
            runCatching { handleJingle(xml, from) }.onFailure {
                Log.w(TAG, "jingle handling failed", it)
                if (cur != null && cur?.status != Status.ENDED) end("Ошибка соединения")
            }
        }
    }

    private suspend fun handleJingle(xml: String, from: String) {
        val j = parseJingle(xml)
        val c = cur ?: return
        if (j.sid != c.sid) return
        val conn = connection() ?: return
        when (j.action) {
            "session-initiate" -> if (!c.outgoing && c.accepted && !sessionStarted) {
                publish(c.copy(peerFull = from))
                acceptSession(conn, from, j.session)
            }
            "session-accept" -> if (c.outgoing) {
                remoteNames = j.session.contents.map { it.name }
                pc?.setRemoteAwait(SessionDescription(SessionDescription.Type.ANSWER, j.session.toSdp()))
                remoteSet = true
                drainRemoteCandidates()
            }
            "transport-info" -> addRemoteCandidates(j.session)
            "session-terminate" -> end(
                when (j.reason) {
                    "busy" -> "Абонент занят"
                    "decline" -> "Звонок отклонён"
                    "failed-application", "failed-transport", "connectivity-error" -> "Не удалось соединиться"
                    else -> "Звонок завершён"
                },
            )
        }
    }

    /** Мы звоним: собеседник сказал «proceed» - шлём предложение (session-initiate). */
    private suspend fun initiateSession(conn: XMPPTCPConnection, peerFull: String) {
        try {
            createPeer(fetchIceServers(conn), video = cur?.video == true)
            val p = pc ?: return
            val offer = p.createOfferAwait()
            p.setLocalAwait(offer)
            delay(500) // даём собрать первые кандидаты - они уйдут сразу в предложении
            val local = parseSdp(p.localDescription.description)
            localSession = local
            sendJingle(conn, peerFull, "session-initiate", "initiator" to conn.user.toString(), local.toJingleXml())
            sessionStarted = true
            startTrickle(conn, peerFull)
            timeoutJob = scope.launch {
                delay(30_000)
                if (cur?.status == Status.CONNECTING) {
                    sendTerminate(conn, cur ?: return@launch, "failed-transport")
                    end("Не удалось соединиться")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "initiate failed", e)
            end("Не удалось начать звонок")
        }
    }

    /** Нам звонят: пришло предложение - отвечаем session-accept. */
    private suspend fun acceptSession(conn: XMPPTCPConnection, peerFull: String, remote: RtpSession) {
        timeoutJob?.cancel()
        remoteNames = remote.contents.map { it.name }
        val video = cur?.video == true || remote.contents.any { it.media == "video" }
        if (video && cur?.video != true) cur?.let { publish(it.copy(video = true)) }
        createPeer(fetchIceServers(conn), video)
        val p = pc ?: return
        p.setRemoteAwait(SessionDescription(SessionDescription.Type.OFFER, remote.toSdp()))
        remoteSet = true
        drainRemoteCandidates()
        val answer = p.createAnswerAwait()
        p.setLocalAwait(answer)
        delay(300)
        val local = parseSdp(p.localDescription.description)
        localSession = local
        sendJingle(conn, peerFull, "session-accept", "responder" to conn.user.toString(), local.toJingleXml())
        sessionStarted = true
        startTrickle(conn, peerFull)
    }

    private fun startTrickle(conn: XMPPTCPConnection, peerFull: String) {
        canTrickle = true
        val pending = pendingLocal.toList()
        pendingLocal.clear()
        pending.forEach { sendCandidate(conn, peerFull, it) }
    }

    private fun sendCandidate(conn: XMPPTCPConnection, peerFull: String, ice: IceCandidate) {
        val cand = parseCandidate(ice.sdp) ?: return
        if (cand.protocol != "udp") return
        val content = localSession?.contents?.firstOrNull { it.name == ice.sdpMid }
            ?: localSession?.contents?.firstOrNull() ?: return
        val inner = "<content creator='initiator' name='${ice.sdpMid ?: content.name}'>" +
            content.transportXml(listOf(cand)).replace(Regex("<fingerprint[^>]*>[^<]*</fingerprint>"), "") +
            "</content>"
        runCatching {
            conn.sendStanza(
                RawIq(
                    "jingle", JINGLE_NS,
                    mapOf("action" to "transport-info", "sid" to (cur?.sid ?: return)),
                    inner, JidCreate.from(peerFull), IQ.Type.set,
                ),
            )
        }.onFailure { Log.w(TAG, "transport-info failed", it) }
    }

    private fun addRemoteCandidates(session: RtpSession) {
        for (content in session.contents) {
            val index = remoteNames.indexOf(content.name).coerceAtLeast(0)
            for (cand in content.candidates) {
                val ice = IceCandidate(content.name, index, cand.toSdp())
                if (remoteSet) pc?.addIceCandidate(ice) else pendingRemote += ice
            }
        }
    }

    private fun drainRemoteCandidates() {
        pendingRemote.forEach { pc?.addIceCandidate(it) }
        pendingRemote.clear()
    }

    private fun sendJingle(conn: XMPPTCPConnection, to: String, action: String, role: Pair<String, String>, inner: String) {
        val sid = cur?.sid ?: return
        val iq = RawIq("jingle", JINGLE_NS, linkedMapOf("action" to action, "sid" to sid, role.first to role.second), inner, JidCreate.from(to), IQ.Type.set)
        conn.createStanzaCollectorAndSend(iq).nextResultOrThrow<IQ>()
    }

    private fun sendTerminate(conn: XMPPTCPConnection, c: Call, reason: String) {
        val to = c.peerFull ?: return
        runCatching {
            conn.sendStanza(
                RawIq(
                    "jingle", JINGLE_NS,
                    mapOf("action" to "session-terminate", "sid" to c.sid),
                    "<reason><$reason/></reason>", JidCreate.from(to), IQ.Type.set,
                ),
            )
        }
    }

    /** STUN/TURN-серверы от нашего XMPP-сервера (XEP-0215), иначе - публичный STUN. */
    private fun fetchIceServers(conn: XMPPTCPConnection): List<PeerConnection.IceServer> {
        val list = mutableListOf<PeerConnection.IceServer>()
        for (ns in listOf("urn:xmpp:extdisco:2", "urn:xmpp:extdisco:1")) {
            try {
                val iq = RawIq("services", ns, emptyMap(), "", conn.xmppServiceDomain, IQ.Type.get)
                val xml = conn.createStanzaCollectorAndSend(iq).nextResultOrThrow<IQ>().toXML().toString()
                for (m in Regex("""<service\b[^>]*>""").findAll(xml)) {
                    val a = Regex("""([\w-]+)=['"]([^'"]*)['"]""").findAll(m.value).associate { it.groupValues[1] to it.groupValues[2] }
                    val type = a["type"] ?: continue
                    if (type != "stun" && type != "turn" && type != "turns") continue
                    val host = a["host"] ?: continue
                    val h = if (':' in host && !host.startsWith("[")) "[$host]" else host
                    var url = "$type:$h:${a["port"] ?: if (type == "turns") "5349" else "3478"}"
                    if (type != "stun" && a["transport"] != null) url += "?transport=${a["transport"]}"
                    val b = PeerConnection.IceServer.builder(url)
                    a["username"]?.let { b.setUsername(it).setPassword(a["password"] ?: "") }
                    list += b.createIceServer()
                }
                if (list.isNotEmpty()) break
            } catch (e: Exception) {
                Log.i(TAG, "extdisco $ns: ${e.message}")
            }
        }
        if (list.isEmpty()) list += PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        return list
    }

    // =================================================================== WebRTC

    private fun ensureFactory() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext).createInitializationOptions(),
        )
        val adm = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
    }

    private fun createPeer(iceServers: List<PeerConnection.IceServer>, video: Boolean) {
        ensureFactory()
        val f = factory ?: return
        val cfg = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val p = f.createPeerConnection(cfg, observer) ?: throw IllegalStateException("PeerConnection")
        audioSource = f.createAudioSource(MediaConstraints())
        audioTrack = f.createAudioTrack("audio0", audioSource).also {
            it.setEnabled(cur?.muted != true)
            p.addTrack(it, listOf("stream0"))
        }
        if (video) startCamera(f, p)
        pc = p
    }

    /** Фронтальная камера → видеодорожка звонка. */
    private fun startCamera(f: PeerConnectionFactory, p: PeerConnection) {
        val enumerator = Camera2Enumerator(appContext)
        val names = enumerator.deviceNames
        val name = names.firstOrNull { enumerator.isFrontFacing(it) } ?: names.firstOrNull() ?: return
        val cap = enumerator.createCapturer(name, null) ?: return
        val helper = SurfaceTextureHelper.create("camera", egl.eglBaseContext)
        val source = f.createVideoSource(false)
        cap.initialize(helper, appContext, source.capturerObserver)
        cap.startCapture(1280, 720, 30)
        val track = f.createVideoTrack("video0", source)
        localSink?.let { track.addSink(it) }
        p.addTrack(track, listOf("stream0"))
        capturer = cap
        surfaceHelper = helper
        videoSource = source
        videoTrack = track
    }

    // =================================================================== видео: экран и кнопки

    fun attachLocal(sink: VideoSink) = scope.launch {
        localSink = sink
        videoTrack?.addSink(sink)
    }

    fun detachLocal(sink: VideoSink) = scope.launch {
        videoTrack?.removeSink(sink)
        if (localSink === sink) localSink = null
    }

    fun attachRemote(sink: VideoSink) = scope.launch {
        remoteSink = sink
        remoteVideoTrack?.addSink(sink)
    }

    fun detachRemote(sink: VideoSink) = scope.launch {
        remoteVideoTrack?.removeSink(sink)
        if (remoteSink === sink) remoteSink = null
    }

    /** Выключить/включить камеру (собеседник увидит чёрный экран, а мы экономим батарею). */
    fun toggleCamera() {
        scope.launch {
            val c = cur ?: return@launch
            val on = !c.cameraOn
            videoTrack?.setEnabled(on)
            runCatching { if (on) capturer?.startCapture(1280, 720, 30) else capturer?.stopCapture() }
            publish(c.copy(cameraOn = on))
        }
    }

    fun switchCamera() {
        scope.launch {
            val c = cur ?: return@launch
            capturer?.switchCamera(null)
            publish(c.copy(frontCamera = !c.frontCamera))
        }
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) = Unit
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(channel: DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track() as? VideoTrack ?: return
            scope.launch {
                remoteVideoTrack = track
                remoteSink?.let { track.addSink(it) }
                cur?.let { publish(it.copy(remoteVideo = true)) }
            }
        }

        override fun onIceCandidate(candidate: IceCandidate) {
            scope.launch {
                val c = cur ?: return@launch
                val conn = connection() ?: return@launch
                if (canTrickle && c.peerFull != null) sendCandidate(conn, c.peerFull, candidate) else pendingLocal += candidate
            }
        }

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            scope.launch {
                val c = cur ?: return@launch
                Log.i(TAG, "ICE: $state")
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED -> {
                        disconnectJob?.cancel()
                        timeoutJob?.cancel()
                        if (c.status != Status.ACTIVE) {
                            publish(c.copy(status = Status.ACTIVE, startedAt = SystemClock.elapsedRealtime()))
                            updateProximity(!c.speaker && !c.video)
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        // сеть моргнула - ждём, вдруг восстановится
                        disconnectJob = scope.launch {
                            delay(12_000)
                            connection()?.let { sendTerminate(it, cur ?: return@launch, "connectivity-error") }
                            end("Связь потеряна")
                        }
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        connection()?.let { sendTerminate(it, c, "failed-transport") }
                        end("Не удалось соединиться")
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun PeerConnection.createOfferAwait(): SessionDescription = suspendCancellableCoroutine { cont ->
        createOffer(sdpObserver(onCreate = { cont.resume(it) }, onError = { cont.resumeWithException(IllegalStateException(it)) }), MediaConstraints())
    }

    private suspend fun PeerConnection.createAnswerAwait(): SessionDescription = suspendCancellableCoroutine { cont ->
        createAnswer(sdpObserver(onCreate = { cont.resume(it) }, onError = { cont.resumeWithException(IllegalStateException(it)) }), MediaConstraints())
    }

    private suspend fun PeerConnection.setLocalAwait(d: SessionDescription): Unit = suspendCancellableCoroutine { cont ->
        setLocalDescription(sdpObserver(onSet = { cont.resume(Unit) }, onError = { cont.resumeWithException(IllegalStateException(it)) }), d)
    }

    private suspend fun PeerConnection.setRemoteAwait(d: SessionDescription): Unit = suspendCancellableCoroutine { cont ->
        setRemoteDescription(sdpObserver(onSet = { cont.resume(Unit) }, onError = { cont.resumeWithException(IllegalStateException(it)) }), d)
    }

    private fun sdpObserver(
        onCreate: (SessionDescription) -> Unit = {},
        onSet: () -> Unit = {},
        onError: (String) -> Unit,
    ) = object : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) = onCreate(d)
        override fun onSetSuccess() = onSet()
        override fun onCreateFailure(error: String?) = onError(error ?: "create failed")
        override fun onSetFailure(error: String?) = onError(error ?: "set failed")
    }

    // =================================================================== куда идёт звук

    enum class Route { EARPIECE, SPEAKER, WIRED, BLUETOOTH }

    private var deviceCallback: AudioDeviceCallback? = null

    private fun audio() = appContext.getSystemService(AudioManager::class.java)

    /** Что сейчас доступно: телефон (или проводные наушники), динамик, Bluetooth. */
    private fun detectRoutes(): List<Route> {
        val am = audio()
        val types: Set<Int> = if (Build.VERSION.SDK_INT >= 31) {
            am.availableCommunicationDevices.map { it.type }.toSet()
        } else {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }.toSet()
        }
        val out = ArrayList<Route>()
        val wired = types.any {
            it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        out.add(if (wired) Route.WIRED else Route.EARPIECE)
        out.add(Route.SPEAKER)
        val bt = types.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || (Build.VERSION.SDK_INT >= 31 && it == AudioDeviceInfo.TYPE_BLE_HEADSET) }
        if (bt) out.add(Route.BLUETOOTH)
        return out
    }

    private fun applyRoute(r: Route) {
        val am = audio()
        if (Build.VERSION.SDK_INT >= 31) {
            val want = when (r) {
                Route.SPEAKER -> listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                Route.EARPIECE -> listOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
                Route.WIRED -> listOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET)
                Route.BLUETOOTH -> listOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
            val dev = am.availableCommunicationDevices.firstOrNull { it.type in want }
            if (dev != null) am.setCommunicationDevice(dev) else am.clearCommunicationDevice()
        } else {
            if (r == Route.BLUETOOTH) {
                am.isSpeakerphoneOn = false
                am.startBluetoothSco()
                am.isBluetoothScoOn = true
            } else {
                if (am.isBluetoothScoOn) {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                }
                am.isSpeakerphoneOn = r == Route.SPEAKER
            }
        }
    }

    /** Выбрать, куда идёт звук (кнопка «Звук» на экране звонка). */
    fun setRoute(r: Route) {
        scope.launch {
            val c = cur ?: return@launch
            applyRoute(r)
            updateProximity(c.status == Status.ACTIVE && r == Route.EARPIECE && !c.video)
            publish(c.copy(route = r, speaker = r == Route.SPEAKER))
        }
    }

    /** Звук по умолчанию: Bluetooth → наушники → (видео - динамик) → телефон. */
    private fun defaultRoute(routes: List<Route>, video: Boolean): Route = when {
        Route.BLUETOOTH in routes -> Route.BLUETOOTH
        Route.WIRED in routes -> Route.WIRED
        video -> Route.SPEAKER
        else -> Route.EARPIECE
    }

    /** Подключили/отключили наушники или Bluetooth во время звонка - переключаемся сами. */
    private fun watchDevices() {
        if (deviceCallback != null) return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refreshRoutes()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refreshRoutes()
        }
        deviceCallback = cb
        audio().registerAudioDeviceCallback(cb, main)
    }

    private fun refreshRoutes() {
        scope.launch {
            val c = cur ?: return@launch
            if (c.status == Status.ENDED) return@launch
            val routes = detectRoutes()
            var r = c.route
            if (Route.BLUETOOTH in routes && Route.BLUETOOTH !in c.routes) r = Route.BLUETOOTH
            else if (Route.WIRED in routes && Route.WIRED !in c.routes) r = Route.WIRED
            if (r !in routes) r = defaultRoute(routes, c.video)
            if (r != c.route) applyRoute(r)
            publish(c.copy(routes = routes, route = r, speaker = r == Route.SPEAKER))
        }
    }

    private fun stopWatchingDevices() {
        deviceCallback?.let { runCatching { audio().unregisterAudioDeviceCallback(it) } }
        deviceCallback = null
        if (Build.VERSION.SDK_INT < 31) runCatching {
            audio().apply { if (isBluetoothScoOn) { isBluetoothScoOn = false; stopBluetoothSco() } }
        }
    }

    // =================================================================== демонстрация экрана

    private var screenCapturer: VideoCapturer? = null
    private var screenHelper: SurfaceTextureHelper? = null

    /**
     * Показать собеседнику экран вместо камеры (только в видеозвонке - дорожка видео уже есть,
     * поэтому переговоры заново не нужны). [data] - согласие пользователя от MediaProjection.
     */
    fun startScreenShare(data: Intent) {
        scope.launch {
            val c = cur ?: return@launch
            val source = videoSource
            if (source == null || !c.video) {
                toast("Демонстрация экрана работает только в видеозвонке")
                return@launch
            }
            if (screenCapturer != null) return@launch
            runCatching { capturer?.stopCapture() }
            val sc = ScreenCapturerAndroid(data, object : MediaProjection.Callback() {
                override fun onStop() = stopScreenShare()
            })
            val helper = SurfaceTextureHelper.create("screen", egl.eglBaseContext)
            try {
                sc.initialize(helper, appContext, source.capturerObserver)
                val dm = appContext.resources.displayMetrics
                val scale = (1280f / maxOf(dm.widthPixels, dm.heightPixels)).coerceAtMost(1f)
                sc.startCapture((dm.widthPixels * scale).toInt(), (dm.heightPixels * scale).toInt(), 15)
            } catch (e: Exception) {
                Log.w(TAG, "screen share failed", e)
                runCatching { sc.dispose() }
                helper.dispose()
                if (c.cameraOn) runCatching { capturer?.startCapture(1280, 720, 30) }
                toast("Не удалось начать демонстрацию экрана")
                return@launch
            }
            screenCapturer = sc
            screenHelper = helper
            videoTrack?.setEnabled(true)
            publish(c.copy(screenSharing = true))
        }
    }

    fun stopScreenShare() {
        scope.launch {
            val sc = screenCapturer ?: return@launch
            screenCapturer = null
            runCatching { sc.stopCapture() }
            runCatching { sc.dispose() }
            runCatching { screenHelper?.dispose() }
            screenHelper = null
            val c = cur ?: return@launch
            if (c.status != Status.ENDED) {
                if (c.cameraOn) runCatching { capturer?.startCapture(1280, 720, 30) } else videoTrack?.setEnabled(false)
                publish(c.copy(screenSharing = false))
            }
        }
    }

    // =================================================================== звук

    private fun startCallAudio(video: Boolean) {
        val am = appContext.getSystemService(AudioManager::class.java)
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        // Bluetooth/наушники - сразу в них; иначе видеозвонок - на громкую
        val routes = detectRoutes()
        val r = defaultRoute(routes, video)
        applyRoute(r)
        cur?.let { publish(it.copy(route = r, routes = routes, speaker = r == Route.SPEAKER)) }
        watchDevices()
        runCatching {
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, CallService::class.java).putExtra(CallService.EXTRA_VIDEO, video),
            )
        }.onFailure { Log.w(TAG, "call service start failed", it) }
    }

    private fun setSpeaker(on: Boolean) {
        val am = appContext.getSystemService(AudioManager::class.java)
        if (Build.VERSION.SDK_INT >= 31) {
            if (on) {
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    ?.let { am.setCommunicationDevice(it) }
            } else {
                am.clearCommunicationDevice()
            }
        } else {
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = on
        }
    }

    /** Экран гаснет, когда телефон у уха (как в обычном звонке). */
    private fun updateProximity(on: Boolean) {
        val pm = appContext.getSystemService(PowerManager::class.java)
        if (on) {
            if (proximity == null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "yarthorn:call").apply {
                    acquire(4 * 60 * 60 * 1000L)
                }
            }
        } else {
            proximity?.let { if (it.isHeld) it.release() }
            proximity = null
        }
    }

    // =================================================================== конец звонка

    private fun end(text: String?, note: String? = null, missed: Boolean = false) {
        val c = cur ?: return
        if (c.status == Status.ENDED) return
        timeoutJob?.cancel()
        disconnectJob?.cancel()
        runCatching { screenCapturer?.stopCapture() }
        runCatching { screenCapturer?.dispose() }
        runCatching { screenHelper?.dispose() }
        screenCapturer = null
        screenHelper = null
        stopWatchingDevices()
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        runCatching { pc?.dispose() }
        runCatching { videoTrack?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { surfaceHelper?.dispose() }
        capturer = null
        videoTrack = null
        videoSource = null
        surfaceHelper = null
        remoteVideoTrack = null
        runCatching { audioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        pc = null
        audioTrack = null
        audioSource = null
        remoteSet = false
        canTrickle = false
        sessionStarted = false
        pendingRemote.clear()
        pendingLocal.clear()
        localSession = null
        remoteNames = emptyList()
        Ringer.stop()
        Notifier.cancelIncomingCall(appContext)
        updateProximity(false)
        runCatching {
            val am = appContext.getSystemService(AudioManager::class.java)
            setSpeaker(false)
            am.mode = AudioManager.MODE_NORMAL
        }
        appContext.stopService(Intent(appContext, CallService::class.java))

        // запись о звонке в переписке
        val icon = if (c.video) "📹" else "📞"
        val kind = if (c.video) "видеозвонок" else "звонок"
        val log = (note ?: if (c.startedAt > 0) {
            val d = formatDuration(SystemClock.elapsedRealtime() - c.startedAt)
            (if (c.outgoing) "📞 Исходящий звонок · " else "📞 Входящий звонок · ") + d
        } else if (c.outgoing) "📞 Исходящий звонок" else "📞 Входящий звонок")
            .replace("📞", icon).replace("звонок", kind)
        XmppClient.addCallNote(c.peer, log, outgoing = c.outgoing, missed = missed)

        publish(c.copy(status = Status.ENDED, endText = text ?: "Звонок завершён"))
        scope.launch {
            delay(1500)
            if (cur?.sid == c.sid) publish(null)
        }
    }
}
