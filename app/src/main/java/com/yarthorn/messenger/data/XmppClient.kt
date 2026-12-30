package com.yarthorn.messenger.data

import android.content.Context
import android.content.SharedPreferences
import com.yarthorn.messenger.calls.CallManager
import com.yarthorn.messenger.calls.JINGLE_NS
import com.yarthorn.messenger.calls.JMI_NS
import com.yarthorn.messenger.calls.RawJingleIq
import com.yarthorn.messenger.calls.RawJingleProvider
import org.jivesoftware.smack.iqrequest.AbstractIqRequestHandler
import org.jivesoftware.smack.iqrequest.IQRequestHandler
import org.jivesoftware.smack.provider.ProviderManager
import android.util.Base64
import org.jivesoftware.smack.packet.IQ
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.runtime.mutableStateMapOf
import org.jivesoftware.smackx.httpfileupload.HttpFileUploadManager
import java.io.File
import java.net.URLDecoder
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.yarthorn.messenger.AppLock
import com.yarthorn.messenger.Notifier
import com.yarthorn.messenger.data.db.AppDatabase
import com.yarthorn.messenger.data.db.ChatEntity
import com.yarthorn.messenger.data.db.MessageEntity
import com.yarthorn.messenger.ui.chat.isMeCommand
import com.yarthorn.messenger.ui.chat.meText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jivesoftware.smack.XMPPException
import org.jivesoftware.smack.packet.StanzaError
import org.jivesoftware.smackx.muc.MultiUserChat
import org.jivesoftware.smackx.muc.MultiUserChatManager
import org.jxmpp.jid.parts.Resourcepart
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import org.jivesoftware.smack.ConnectionListener
import org.jivesoftware.smack.SmackException
import org.jivesoftware.smack.XMPPConnection
import org.jivesoftware.smack.android.AndroidSmackInitializer
import org.jivesoftware.smack.chat2.ChatManager
import org.jivesoftware.smack.filter.StanzaExtensionFilter
import org.jivesoftware.smack.packet.ExtensionElement
import org.jivesoftware.smack.packet.Presence
import org.jivesoftware.smack.packet.StandardExtensionElement
import org.jivesoftware.smack.packet.Stanza
import org.jivesoftware.smack.packet.StanzaBuilder
import org.jivesoftware.smack.roster.Roster
import org.jivesoftware.smack.roster.RosterListener
import org.jivesoftware.smack.roster.SubscribeListener
import org.jivesoftware.smack.sasl.SASLErrorException
import org.jivesoftware.smack.tcp.XMPPTCPConnection
import org.jivesoftware.smack.tcp.XMPPTCPConnectionConfiguration
import org.jivesoftware.smackx.chat_markers.element.ChatMarkersElements
import org.jivesoftware.smackx.delay.packet.DelayInformation
import org.jivesoftware.smackx.disco.ServiceDiscoveryManager
import org.jivesoftware.smackx.mam.MamManager
import org.jivesoftware.smackx.receipts.DeliveryReceiptManager
import org.jxmpp.jid.Jid
import org.jxmpp.jid.impl.JidCreate
import org.jxmpp.stringprep.XmppStringprepException
import java.io.IOException
import java.util.Date
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import org.jivesoftware.smack.packet.Message as StanzaMessage

enum class ConnState {
    /** Нет сохранённого аккаунта - показываем экран входа. */
    LOGGED_OUT,
    CONNECTING,
    ONLINE,
    /** Аккаунт есть, но связи нет - переподключаемся в фоне. */
    OFFLINE,
}

/**
 * Вся работа с XMPP и историей.
 *
 * Источник правды - база (Room). В памяти держим то, что сейчас на экране:
 * список чатов и сообщения открытых чатов. Smack вызывает колбэки в своих потоках,
 * состояние для Compose меняем только в главном ([onMain]), базу - в фоне ([io]).
 */
object XmppClient {

    private const val TAG = "XmppClient"
    private const val DAY_MS = 24L * 60 * 60 * 1000
    /** XEP-0333 Chat Markers - отметки «прочитано». */
    private const val MARKERS_NS = "urn:xmpp:chat-markers:0"
    private const val REPLY_NS = "urn:xmpp:reply:0"            // XEP-0461 ответы
    private const val CORRECT_NS = "urn:xmpp:message-correct:0" // XEP-0308 правка
    private const val RETRACT_NS = "urn:xmpp:message-retract:1" // XEP-0424 удаление
    private const val RETRACT_OLD_NS = "urn:xmpp:message-retract:0"
    private const val FASTEN_NS = "urn:xmpp:fasten:0"
    private const val FALLBACK_NS = "urn:xmpp:fallback:0"
    private const val HINTS_NS = "urn:xmpp:hints"
    private const val OOB_NS = "jabber:x:oob"                  // XEP-0066 ссылка на файл
    private const val MAX_IMAGE_SIDE = 2048
    private const val AVATAR_DATA_NS = "urn:xmpp:avatar:data"         // XEP-0084 аватарки
    private const val AVATAR_META_NS = "urn:xmpp:avatar:metadata"
    private const val NICK_NS = "http://jabber.org/protocol/nick"      // XEP-0172 имя
    private const val PUBSUB_EVENT_NS = "http://jabber.org/protocol/pubsub#event"
    private const val AVATAR_SIZE = 256
    private const val UNDECRYPTED = "🔒 Не удалось расшифровать сообщение"
    const val SAVED_NAME = "Избранное"
    private const val CHATSTATES_NS = "http://jabber.org/protocol/chatstates" // XEP-0085 «печатает…»
    private const val REACTIONS_NS = "urn:xmpp:reactions:0"                  // XEP-0444 реакции
    private const val BOOKMARKS_NS = "urn:xmpp:bookmarks:1"                  // XEP-0402 закладки групп
    private const val CONFERENCE_NS = "jabber:x:conference"                  // XEP-0249 приглашения

    // ошибка в фоновой задаче не должна ронять всё приложение - пишем в журнал
    private val io = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, e -> Log.e(TAG, "background task failed", e) },
    )
    private val main = Handler(Looper.getMainLooper())
    private val storeLock = Mutex()
    private val idGen = AtomicLong(System.currentTimeMillis() * 1000)

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var db: AppDatabase

    @Volatile private var connection: XMPPTCPConnection? = null
    private var connectJob: Job? = null

    var state by mutableStateOf(ConnState.LOGGED_OUT)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    var myJid by mutableStateOf("")
        private set

    /** Моё имя (видят контакты) и путь к моей аватарке. */
    var myName by mutableStateOf("")
        private set
    var myAvatar by mutableStateOf<String?>(null)
        private set

    /** Есть ли рабочий аккаунт (сохранён или только что вошли). Нет - экран входа. */
    var hasAccount by mutableStateOf(false)
        private set

    /** Какой чат открыт на экране: туда не начисляем непрочитанные и не шлём уведомления. */
    var openChatId: String? = null
        set(value) {
            field = value
            if (value != null && ::appContext.isInitialized) Notifier.cancel(appContext, value)
        }

    /** Приложение на экране (MainActivity между onStart и onStop). */
    var appVisible = false
        set(value) {
            field = value
            if (value && !AppLock.locked) onScreenShown()
            if (value) wakeConnection("app opened")
            if (value && hasAccount) Updates.checkDaily()
            updateClientState()
        }

    /** Что сервер знает о нас (XEP-0352): приложение на экране или идёт звонок. */
    private val clientActive: Boolean get() = appVisible || CallManager.call != null

    fun updateClientState() {
        val conn = connection ?: return
        io.launch { tellClientState(conn, clientActive) }
    }

    /** Приложение реально видно (на экране и не заблокировано). */
    private val screenVisible: Boolean get() = appVisible && !AppLock.locked

    /** Пользователь видит приложение: сбросить скрытые уведомления, открытый чат - прочитан. */
    fun onScreenShown() {
        if (!::appContext.isInitialized) return
        Notifier.resetHidden(appContext)
        openChatId?.let { markRead(it) }
    }

    /** На какое сообщение в каждом чате мы уже отправили «прочитано». */
    private val displayedSent = HashMap<String, String>()

    val chats: SnapshotStateList<Chat> = mutableStateListOf()

    /** Прогресс загрузки вложений на сервер: id сообщения → 0..1. */
    val uploadProgress = mutableStateMapOf<Long, Float>()
    private val messages = HashMap<String, SnapshotStateList<Message>>()

    /** Сверху закреплённые, дальше - по времени последнего сообщения. */
    private val chatOrder = compareByDescending<Chat> { it.pinned }
        .thenByDescending { it.sortKey }
        .thenBy { it.contact.name.lowercase() }

    /** Кто сейчас печатает (jid → true). */
    val typing = mutableStateMapOf<String, Boolean>()
    private val typingExpiry = HashMap<String, Job>()
    private val lastComposingSent = HashMap<String, Long>()

    // ================================================================ запуск

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        appContext = context.applicationContext
        AndroidSmackInitializer.initialize(appContext)
        Omemo.setupService(appContext)
        // Звонки: Jingle-запросы разбираем сами (см. calls/Jingle.kt)
        ProviderManager.addIQProvider("jingle", JINGLE_NS, RawJingleProvider())
        CallManager.init(appContext) { connection }
        prefs = appContext.getSharedPreferences("account", Context.MODE_PRIVATE)
        db = AppDatabase.create(appContext)
        KeyWatch.init({ prefs.getString(it, null) }, { k, v -> prefs.edit().putString(k, v).apply() })
        Blocked.init({ prefs.getString(it, null) }, { k, v -> prefs.edit().putString(k, v).apply() })

        val jid = prefs.getString("jid", null)
        val pass = prefs.getString("password", null)
        if (jid != null && pass != null) {
            myJid = jid
            hasAccount = true
        }
        myName = prefs.getString("myName", null) ?: jid?.substringBefore('@').orEmpty()
        myAvatar = prefs.getString("myAvatar", null)?.takeIf { File(it).exists() }
        val options = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        Updates.init(
            version = runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }.getOrNull().orEmpty(),
            repo = "Komar4ikk/Komarium",
            read = { options.getString(it, null) },
            write = { key, value -> options.edit().putString(key, value).apply() },
            onMain = { onMain(it) },
        )
        loadScheduled()
        startScheduler()
        // Сначала показываем то, что уже есть в базе, потом подключаемся.
        io.launch {
            val restored = loadChatsFromDb()
            onMain {
                chats.clear()
                chats.addAll(restored)
                if (jid != null && pass != null) start(jid, pass, firstLogin = false)
            }
        }
    }

    /** Вход с экрана логина. */
    fun login(jid: String, password: String) {
        lastError = null
        start(jid.trim(), password, firstLogin = true)
    }

    fun logout() {
        CallManager.hangup()
        connectJob?.cancel()
        val conn = connection
        connection = null
        io.launch {
            runCatching { conn?.disconnect() }
            db.messages().clear()
            db.chats().clear()
        }
        prefs.edit().clear().apply()
        Notifier.cancelAll(appContext)
        chats.clear()
        messages.clear()
        scheduled.clear()
        runCatching { scheduledFile.delete() }
        groupMembers.clear()
        groupNicks.clear()
        groupIds.clear()
        groupAffiliates.clear()
        myJid = ""
        myName = ""
        myAvatar = null
        Omemo.reset()
        omemoTried = false
        waitingKeys.clear()
        unreachable.clear()
        askedForKeys.clear()
        AppSettings.clearPlainOk()
        Blocked.reset()
        rosterJids = emptySet()
        lastError = null
        hasAccount = false
        state = ConnState.LOGGED_OUT
    }

    private fun start(jid: String, password: String, firstLogin: Boolean) {
        connectJob?.cancel()
        state = ConnState.CONNECTING
        connectJob = io.launch {
            var backoff = 3_000L
            while (true) {
                try {
                    connect(jid, password) { isActive }
                    if (firstLogin) {
                        prefs.edit().putString("jid", jid).putString("password", password).apply()
                    }
                    return@launch
                } catch (e: Exception) {
                    if (!isActive) return@launch // начали новый вход
                    Log.w(TAG, "connect failed", e)
                    val fatal = e is SASLErrorException || e is XmppStringprepException
                    if (firstLogin || fatal) {
                        onMain {
                            lastError = humanize(e)
                            if (fatal && !firstLogin) {
                                prefs.edit().clear().apply()
                                hasAccount = false
                            }
                            state = ConnState.LOGGED_OUT
                        }
                        return@launch
                    }
                    // Нет сети / сервер недоступен - тихо пробуем ещё.
                    onMain { state = ConnState.OFFLINE }
                    pauseBeforeRetry(backoff)
                    backoff = (backoff * 2).coerceAtMost(60_000L)
                    onMain { state = ConnState.CONNECTING }
                }
            }
        }
    }

    /**
     * Имя устройства для сервера - постоянное. Раньше было случайным при каждом запуске, и после перезапуска
     * старая сессия ещё долго «висела» на сервере, а потом отваливалась с «Hibernating too long».
     * С тем же именем сервер сразу заменяет старую сессию новой.
     */
    @android.annotation.SuppressLint("HardwareIds")
    private fun deviceResource(): String {
        val id = android.provider.Settings.Secure.getString(appContext.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
            ?: UUID.randomUUID().toString()
        return "Yarthorn-" + UUID.nameUUIDFromBytes(id.toByteArray()).toString().take(6)
    }

    private fun connect(jid: String, password: String, wanted: () -> Boolean) {
        DirectTls.install()
        val sockets = DirectTls.Sockets(JidCreate.bareFrom(jid).domain.toString())
        val config = XMPPTCPConnectionConfiguration.builder()
            .setXmppAddressAndPassword(jid, password)
            .setResource(deviceResource())
            .setSendPresence(true)
            .setSocketFactory(sockets)
            .build()
        val conn = DirectTls.Connection(config, sockets)
        // XEP-0198: сервер подтверждает доставку и после короткого обрыва досылает недошедшее
        conn.setUseStreamManagement(true)
        conn.setUseStreamManagementResumption(true)
        // по умолчанию 5 с - на слабой мобильной сети TLS и вход не успевают
        conn.replyTimeout = 15_000
        setupCarbons(conn)
        watchNetwork()

        // Ростер (контакты) - настраиваем до входа, чтобы он загрузился при логине.
        val roster = Roster.getInstanceFor(conn)
        roster.subscriptionMode = Roster.SubscriptionMode.manual
        roster.addSubscribeListener { from, _ -> onSubscribe(from.asBareJid().toString()) }
        Blocked.listen(conn) { jid -> onMain { if (chat(jid)?.request == true) declineRequest(jid) } }
        roster.addRosterListener(object : RosterListener {
            override fun entriesAdded(addresses: Collection<Jid>) = publishRoster(roster)
            override fun entriesUpdated(addresses: Collection<Jid>) {
                publishRoster(roster)
                addresses.forEach { recheckKeys(it.asBareJid().toString()) }
            }
            override fun entriesDeleted(addresses: Collection<Jid>) = publishRoster(roster)
            override fun presenceChanged(presence: Presence) {
                val bare = presence.from.asBareJid()
                val online = roster.getPresence(bare).isAvailable
                if (online) recheckKeys(bare.toString())
                onMain {
                    // вышел из сети - запоминаем время для «был(а) в 22:23»
                    if (!online && chat(bare.toString())?.contact?.online == true) lastSeen[bare.toString()] = System.currentTimeMillis()
                    setOnline(bare.toString(), online)
                }
            }
        })

        // Входящие сообщения (в т.ч. офлайн-сообщения, которые сервер отдаёт при входе)
        ChatManager.getInstanceFor(conn).addIncomingListener { from, message, _ ->
            val ts = arrivals.of(message)
            if (from.toString() in Blocked) return@addIncomingListener
            if (Omemo.hasOmemo(message)) {
                // зашифрованные расшифровывает и отдаёт Omemo; если он не готов - честно пишем, что не смогли
                if (!Omemo.ready) io.launch {
                    store(
                        from.toString(), UNDECRYPTED, ts, outgoing = false,
                        stanzaId = message.stanzaId, status = MessageStatus.READ, encrypted = true,
                    )
                }
                return@addIncomingListener
            }
            // личные сообщения участников группы (room@…/ник) пока не поддерживаем
            if (isGroup(from.toString())) return@addIncomingListener
            // сообщение от себя (из «Избранного» с другого устройства) - наше исходящее
            val fromMe = from.toString() == myJid
            io.launch { handleChatMessage(from.toString(), message, outgoing = fromMe, ts = ts, fallbackId = null) }
        }

        // «Печатает…» (XEP-0085) - служебные сообщения без текста
        conn.addAsyncStanzaListener({}, { stanza -> arrivals.note(stanza); false })
        conn.addAsyncStanzaListener({ stanza -> handleChatState(stanza) }, StanzaExtensionFilter(CHATSTATES_NS))
        // Реакции (XEP-0444)
        conn.addAsyncStanzaListener(
            { stanza -> handleReactions(stanza, conn) },
            StanzaExtensionFilter("reactions", REACTIONS_NS),
        )

        // «Прочитано» от собеседника (XEP-0333). Это сообщения без текста, поэтому отдельный слушатель.
        ServiceDiscoveryManager.getInstanceFor(conn).addFeature(MARKERS_NS)
        // Звонки: объявляем, что умеем (иначе Conversations не покажет кнопку звонка),
        // слушаем JMI-сообщения (propose/proceed/…) и Jingle-запросы
        CallManager.FEATURES.forEach { ServiceDiscoveryManager.getInstanceFor(conn).addFeature(it) }
        conn.addAsyncStanzaListener(
            { stanza -> CallManager.onJmi(stanza) },
            { stanza -> stanza is StanzaMessage && stanza.toXML().toString().contains(JMI_NS) },
        )
        conn.registerIQRequestHandler(object : AbstractIqRequestHandler(
            "jingle", JINGLE_NS, IQ.Type.set, IQRequestHandler.Mode.async,
        ) {
            override fun handleIQRequest(iqRequest: IQ): IQ {
                (iqRequest as? RawJingleIq)?.let { CallManager.onJingle(it.xml, iqRequest.from.toString()) }
                return IQ.createResultIQ(iqRequest)
            }
        })

        // Аватарки (XEP-0084): «+notify» - сервер сам пришлёт аватарки контактов и их обновления
        ServiceDiscoveryManager.getInstanceFor(conn).addFeature("$AVATAR_META_NS+notify")
        ServiceDiscoveryManager.getInstanceFor(conn).addFeature("$BOOKMARKS_NS+notify") // группы с других своих устройств
        conn.addAsyncStanzaListener(
            { stanza -> handlePepEvent(stanza, conn) },
            StanzaExtensionFilter("event", PUBSUB_EVENT_NS),
        )
        conn.addAsyncStanzaListener(
            { stanza -> handleDisplayed(stanza, conn) },
            StanzaExtensionFilter("displayed", MARKERS_NS),
        )

        // Отчёты о доставке (XEP-0184): отвечаем сами и просим собеседника
        DeliveryReceiptManager.getInstanceFor(conn).apply {
            autoReceiptMode = DeliveryReceiptManager.AutoReceiptMode.ifIsSubscribed // незнакомым не выдаём, что мы здесь
            autoAddDeliveryReceiptRequests()
            addReceiptReceivedListener { from, _, receiptId, _ ->
                io.launch { markDelivered(from.asBareJid().toString(), receiptId) }
            }
        }

        setupGroups(conn)

        conn.addConnectionListener(object : ConnectionListener {
            override fun authenticated(connection: XMPPConnection, resumed: Boolean) {
                onMain { state = ConnState.ONLINE }
                io.launch { tellClientState(connection, clientActive) }
                // первый вход обрабатываем в connect() (после запуска OMEMO), здесь - переподключения
                if (connection !== conn) return
                io.launch {
                    if (!resumed) {
                        synced = false
                        staleRooms.addAll(groupIds)
                        enableCarbons(conn)
                        Blocked.sync(conn)
                    }
                    syncArchive(conn) // если уже догружено - ничего не делает
                    flushPending(conn)
                    startGroups(conn)
                }
            }

            override fun connectionClosedOnError(e: Exception) {
                Log.w(TAG, "connection closed on error: ${e.message}")
                onMain { if (state != ConnState.LOGGED_OUT) state = ConnState.OFFLINE }
                if (connection === conn) checkConnection("closed on error")
            }

            // сервер сам закрыл поток (например, перезапускается); при выходе из аккаунта connection уже null
            override fun connectionClosed() {
                if (connection === conn) checkConnection("closed by server")
            }
        })

        synced = false
        try {
            conn.connect().login()
        } catch (e: Exception) {
            runCatching { conn.disconnect() }
            throw e
        }
        // пока входили, начали новый вход: две связи с одними ключами OMEMO крадут друг у друга сообщения
        if (!wanted()) {
            runCatching { conn.disconnect() }
            throw kotlinx.coroutines.CancellationException("replaced")
        }

        org.jivesoftware.smackx.ping.PingManager.getInstanceFor(conn).apply {
            pingInterval = 60
            registerPingFailedListener { checkConnection("ping failed") }
        }
        connection = conn
        io.launch { enableCarbons(conn) }
        // сбой здесь не должен приводить к созданию второго соединения
        if (!roster.isLoaded) runCatching { roster.reloadAndWait() }.onFailure { Log.w(TAG, "roster load failed", it) }
        publishRoster(roster)
        onMain {
            myJid = jid
            if (myName.isEmpty()) myName = jid.substringBefore('@')
            hasAccount = true
            state = ConnState.ONLINE
        }
        // OMEMO: публикуем ключи, затем догружаем историю (её зашифрованную часть уже можно расшифровать)
        omemoTried = false
        io.launch {
            Omemo.initialize(
                conn,
                onMucMessage = { room, stanza, body ->
                    val msg = stanza as? StanzaMessage
                    if (msg != null && isGroup(room)) onGroupMessage(room, mucOf(conn, room), msg, decrypted = body)
                },
                onCarbon = { sent, copy, body -> onCarbon(conn, sent, copy, body) },
            ) { stanza, body ->
                val msg = stanza as? StanzaMessage ?: return@initialize
                val from = msg.from?.asBareJid()?.toString() ?: return@initialize
                val ts = arrivals.of(msg)
                // от самого себя - это «Избранное» с другого своего устройства
                io.launch { handleChatMessage(from, msg, outgoing = from == myJid, ts = ts, fallbackId = null, decrypted = body) }
            }
            omemoTried = true
            Blocked.sync(conn)
            // в группы входим после запуска OMEMO, иначе их зашифрованная история пришла бы раньше ключей
            io.launch { startGroups(conn) }
            syncArchive(conn)
            flushPending(conn)
        }
    }

    private fun publishRoster(roster: Roster) {
        val contacts = roster.entries.map { e ->
            val bare = e.jid
            Contact(
                jid = bare.toString(),
                name = e.name?.takeIf { it.isNotBlank() }
                    ?: bare.localpartOrNull?.toString()
                    ?: bare.toString(),
                online = roster.getPresence(bare).isAvailable,
            )
        }
        rosterJids = contacts.map { it.jid }.toSet()
        val whole = roster.isLoaded
        onMain { mergeRoster(contacts, whole) }
    }

    // ============================================================ для экранов

    fun chat(id: String): Chat? = chats.firstOrNull { it.id == id }

    /** Сообщения чата. Первый вызов подгружает историю из базы. */
    fun messages(chatId: String): SnapshotStateList<Message> =
        messages.getOrPut(chatId) {
            val list = mutableStateListOf<Message>()
            io.launch {
                val fromDb = db.messages().forChat(chatId).map { it.toModel() }
                onMain {
                    val merged = (fromDb + list).distinctBy { it.id }.sortedBy { it.timestamp }
                    list.clear()
                    list.addAll(merged)
                }
            }
            list
        }

    /** Чат на экране: сбросить счётчик и сообщить собеседнику, что мы прочитали. */
    fun markRead(chatId: String, force: Boolean = false) {
        // Под экраном блокировки ничего не «читаем» - отметим после разблокировки
        // (кроме кнопки «Прочитано» в уведомлении - там человек сам так решил).
        if (AppLock.locked && !force) return
        mentions.remove(chatId)
        val i = chats.indexOfFirst { it.id == chatId }
        if (i >= 0 && chats[i].unread > 0) {
            chats[i] = chats[i].copy(unread = 0)
            saveChat(chats[i])
        }
        Notifier.cancel(appContext, chatId)
        io.launch { sendDisplayed(chatId) }
    }

    /** Отправить сообщение; [replyTo] - ответ на сообщение (цитата). */
    fun send(chatId: String, text: String, replyTo: Message? = null, silent: Boolean = false) {
        // набрали «!pin» в ответ на сообщение
        if (replyTo != null && isPinCommand(text)) return pinMessage(chatId, replyTo, text.trim().lowercase() == PIN)
        post(chatId, text, replyTo, silent)
    }

    private fun post(chatId: String, text: String, replyTo: Message?, silent: Boolean) {
        val m = Message(
            id = idGen.incrementAndGet(),
            text = text,
            timestamp = System.currentTimeMillis(),
            outgoing = true,
            status = MessageStatus.SENDING,
            stanzaId = UUID.randomUUID().toString(),
            replyText = replyTo?.preview,
            replyOutgoing = replyTo?.outgoing,
            replyId = replyTo?.stanzaId,
            silent = silent,
        )
        showMessage(chatId, m, notify = false)
        // место в очереди занимаем сразу, до переключения потоков, - порядок как набрано
        io.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            queueOf(chatId).withLock {
                storeLock.withLock { db.messages().upsert(m.toEntity(chatId)) }
                connection?.let { transmitNow(it, chatId, m.id, m.stanzaId!!, m.text, m.replyText, replyTo, null) }
            }
        }
    }

    /**
     * Отправить картинку или файл. Фото (кроме GIF) сжимаем: до 2048 px, JPEG 85%.
     * [compress] = false - отправить как есть (выбор «Файл»).
     */
    fun sendFile(chatId: String, source: Uri, compress: Boolean) {
        val id = idGen.incrementAndGet()
        io.launch {
            val att = try {
                prepareAttachment(source, compress, id)
            } catch (e: Exception) {
                Log.w(TAG, "prepare attachment failed", e)
                toast("Не удалось открыть файл")
                return@launch
            }
            postAttachment(chatId, id, att)
        }
    }

    /** Файл для записи голосового/кружочка: своя папка + id будущего сообщения. */
    fun newAttachmentFile(name: String): Pair<Long, File> {
        val id = idGen.incrementAndGet()
        val dir = File(File(appContext.filesDir, "attachments"), id.toString()).apply { mkdirs() }
        return id to File(dir, name)
    }

    /** Отправить стикер из «Моих стикеров» (картинка без сжатия, имя «sticker_…»). */
    fun sendSticker(chatId: String, sticker: File) {
        val ext = sticker.extension.ifEmpty { "webp" }
        val (id, f) = newAttachmentFile("sticker_" + UUID.randomUUID().toString().take(8) + "." + ext)
        io.launch {
            runCatching { sticker.copyTo(f, overwrite = true) }.onFailure { return@launch }
            sendRecorded(chatId, id, f, if (ext == "png") "image/png" else "image/webp", 0)
        }
    }

    /** Отправить записанное голосовое или кружочек. */
    fun sendRecorded(chatId: String, id: Long, file: File, mime: String, durationMs: Long) {
        val att = Attachment(null, file.name, file.length(), mime, file.absolutePath, durationMs)
        io.launch { postAttachment(chatId, id, att) }
    }

    private suspend fun postAttachment(chatId: String, id: Long, att: Attachment) {
        val m = Message(
            id = id,
            text = "",
            timestamp = System.currentTimeMillis(),
            outgoing = true,
            status = MessageStatus.SENDING,
            stanzaId = UUID.randomUUID().toString(),
            file = att,
        )
        storeLock.withLock { db.messages().upsert(m.toEntity(chatId)) }
        onMain { showMessage(chatId, m, notify = false) }
        connection?.let { uploadAndSend(it, chatId, m.id, m.stanzaId!!, att) }
    }

    private fun prepareAttachment(source: Uri, compress: Boolean, id: Long): Attachment {
        val cr = appContext.contentResolver
        val mime = cr.getType(source) ?: "application/octet-stream"
        // у каждого вложения своя папка - чтобы на сервер ушло настоящее имя файла
        val dir = File(File(appContext.filesDir, "attachments"), id.toString()).apply { mkdirs() }

        if (compress && mime.startsWith("image/") && mime != "image/gif") {
            val bitmap = decodeScaled(source)
            val f = File(dir, "IMG_" + id.toString().takeLast(8) + ".jpg")
            f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            bitmap.recycle()
            return Attachment(null, f.name, f.length(), "image/jpeg", f.absolutePath)
        }

        val name = cr.query(source, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }?.replace('/', '_') ?: ("file_$id")
        val f = File(dir, name)
        cr.openInputStream(source)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
        return Attachment(null, f.name, f.length(), mime, f.absolutePath)
    }

    /** Картинка с уменьшением до MAX_IMAGE_SIDE; на Android 9+ поворот по EXIF учитывается сам. */
    private fun decodeScaled(source: Uri): Bitmap {
        val cr = appContext.contentResolver
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(cr, source)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = maxOf(w, h) / MAX_IMAGE_SIDE.toFloat()
                if (scale > 1f) decoder.setTargetSize((w / scale).toInt(), (h / scale).toInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(source)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_IMAGE_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return cr.openInputStream(source)!!.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("cannot decode image")
    }

    /** Загрузить на сервер (XEP-0363) и отправить ссылку. При ошибке останется «отправляется» до переподключения. */
    private suspend fun uploadAndSend(conn: XMPPTCPConnection, chatId: String, localId: Long, stanzaId: String, att: Attachment, quiet: Boolean = false) {
        if (!uploading.add(localId)) return // уже загружается (например, из очереди после переподключения)
        try {
            uploadNow(conn, chatId, localId, stanzaId, att, quiet)
        } finally {
            uploading.remove(localId)
        }
    }

    private val uploading: MutableSet<Long> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private suspend fun uploadNow(conn: XMPPTCPConnection, chatId: String, localId: Long, stanzaId: String, att: Attachment, quiet: Boolean) {
        if (!conn.isAuthenticated) return
        val path = att.localPath ?: return
        val encrypt = encryptNow(conn, chatId, quiet) ?: return
        var fragment: String? = null
        val url = try {
            val mgr = HttpFileUploadManager.getInstanceFor(conn)
            if (!mgr.isUploadServiceDiscovered && !mgr.discoverUploadService()) {
                toast("Ваш сервер не поддерживает отправку файлов")
                return
            }
            onMain { uploadProgress[localId] = 0f }
            // для зашифрованного чата загружаем зашифрованную копию (aesgcm://, как Conversations)
            val toUpload = if (encrypt) {
                val tmp = File(File(appContext.cacheDir, "upload"), File(path).name)
                fragment = Omemo.encryptFile(File(path), tmp)
                tmp
            } else File(path)
            val uploaded = mgr.uploadFile(toUpload) { done, total ->
                if (total > 0) onMain { uploadProgress[localId] = done.toFloat() / total }
            }.toString()
            if (encrypt) toUpload.delete()
            fragment?.let { Omemo.toAesgcm(uploaded, it) } ?: uploaded
        } catch (e: Exception) {
            Log.w(TAG, "upload failed", e)
            onMain { uploadProgress.remove(localId) }
            toast("Не удалось загрузить файл: " + (e.message ?: e.javaClass.simpleName))
            return
        }
        db.messages().setFileUrl(localId, url)
        onMain {
            uploadProgress.remove(localId)
            updateInList(chatId, localId) { it.copy(file = it.file?.copy(url = url)) }
        }
        transmit(conn, chatId, localId, stanzaId, url, oobUrl = url.takeIf { fragment == null }, quiet = quiet)
    }

    private enum class Crypto { ENCRYPT, PLAIN, WAIT, REFUSE }

    /** Запуск OMEMO уже пробовали (удачно или нет): до этого сообщения ждут, а не уходят открытым текстом. */
    @Volatile private var omemoTried = false

    /** Чаты, где сообщения стоят: ключей нет, а писать открыто человек не разрешал. Экран чата показывает там плашку. */
    val waitingKeys = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    /** Устройства в списке есть, а ключей сервер не отдал ни к одному: чат → до какого времени так считаем. */
    private val unreachable = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * Как отправлять. Открытым текстом - только если шифрование в чате выключено, человек сам разрешил писать без ключей
     * или это группа, где шифрования никогда не было (открытая). Иначе сообщение ждёт ключей или решения.
     */
    private suspend fun cryptoFor(conn: XMPPTCPConnection, chatId: String): Crypto {
        // «Избранное» шифруем всегда - для других своих устройств
        if (chatId == myJid) return if (Omemo.ready) Crypto.ENCRYPT else Crypto.WAIT
        if (chat(chatId)?.omemo == false) return Crypto.PLAIN
        if (!omemoTried) return Crypto.WAIT
        val plainOk = AppSettings.plainOk(chatId)
        val dead = (unreachable[chatId] ?: 0L) > System.currentTimeMillis()
        val ok = Omemo.ready && !(dead && plainOk) &&
            if (isGroup(chatId)) mucSupports(conn, chatId) else Omemo.contactSupports(chatId) || (!plainOk && awaitKeys(conn, chatId))
        return when {
            ok -> Crypto.ENCRYPT
            plainOk -> Crypto.PLAIN
            isGroup(chatId) && db.messages().countEncrypted(chatId) == 0 -> Crypto.PLAIN
            else -> Crypto.REFUSE
        }
    }

    private fun mucSupports(conn: XMPPTCPConnection, chatId: String): Boolean =
        runCatching { Omemo.mucSupports(mucOf(conn, chatId)) }.getOrDefault(false).also { Omemo.supported[chatId] = it }

    /**
     * Можно ли отправлять сейчас: true - зашифровать, false - открытым текстом, null - сообщение остаётся в очереди.
     * [quiet] - досылаем очередь: не беспокоим человека и не запускаем её ещё раз.
     */
    private suspend fun encryptNow(conn: XMPPTCPConnection, chatId: String, quiet: Boolean): Boolean? {
        val crypto = cryptoFor(conn, chatId)
        if (crypto == Crypto.WAIT) return null
        if (crypto == Crypto.REFUSE) {
            holdForKeys(chatId, quiet)
            return null
        }
        if (waitingKeys.remove(chatId) != null && !quiet) {
            // раньше здесь ждали другие сообщения: отправим всё по порядку вместе с этим
            io.launch { flushPending(conn, groups = isGroup(chatId), only = chatId) }
            return null
        }
        return crypto == Crypto.ENCRYPT
    }

    private val retrying: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Ключи могут появиться и сами по себе: собеседник только что вошёл, сервер не ответил. Пробуем ещё несколько раз. */
    private fun retryLater(chatId: String) {
        if (!retrying.add(chatId)) return
        io.launch {
            try {
                for (pause in listOf(10_000L, 30_000L, 120_000L, 600_000L)) {
                    delay(pause)
                    if (waitingKeys[chatId] != true) break
                    connection?.let { flushPending(it, groups = isGroup(chatId), only = chatId) }
                }
            } finally {
                retrying.remove(chatId)
            }
        }
    }

    private fun holdForKeys(chatId: String, quiet: Boolean) {
        waitingKeys[chatId] = true
        retryLater(chatId)
        // в открытом чате об этом говорит плашка, а здесь - ответ из уведомления, пересылка и отложенные
        if (!quiet && openChatId != chatId) toast("Не отправлено: нет ключей шифрования. Откройте чат, чтобы решить, что делать")
    }

    /** Человек разрешил писать в этот чат без шифрования, пока ключей нет. Появятся - шифрование включится само. */
    fun allowPlain(chatId: String) {
        AppSettings.setPlainOk(chatId, true)
        connection?.let { conn -> io.launch { flushPending(conn, groups = isGroup(chatId), only = chatId) } }
    }

    /** Ключи OMEMO сервер показывает только взаимным контактам. Запрос отправляем один раз на чат. */
    private val askedForKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Собеседника ещё нет в контактах - просим подписку и недолго ждём: программы обычно подтверждают её сразу. */
    private suspend fun awaitKeys(conn: XMPPTCPConnection, chatId: String): Boolean {
        if (!askedForKeys.add(chatId) || !ensureSubscribed(conn, chatId)) return false
        repeat(8) {
            delay(500)
            val seen = runCatching { Roster.getInstanceFor(conn).getEntry(JidCreate.bareFrom(chatId))?.canSeeHisPresence() }.getOrNull() == true
            if (seen && Omemo.contactSupports(chatId)) return true
        }
        return false
    }

    /** true - подписки не было, запрос отправлен или уже ждёт ответа. */
    private fun ensureSubscribed(conn: XMPPTCPConnection, jid: String): Boolean = runCatching {
        val roster = Roster.getInstanceFor(conn)
        val bare = JidCreate.bareFrom(jid)
        val entry = roster.getEntry(bare)
        when {
            entry?.canSeeHisPresence() == true -> return false
            entry == null -> roster.createItemAndRequestSubscription(bare, null, null)
            !entry.isSubscriptionPending -> roster.sendSubscriptionRequest(bare)
        }
        true
    }.onFailure { Log.w(TAG, "subscription request failed", it) }.getOrDefault(false)

    /** Собеседник подтвердил контакт или появился в сети - вдруг ключи уже видны. */
    private fun recheckKeys(chatId: String) {
        if (waitingKeys[chatId] != true) return
        connection?.let { conn -> io.launch { flushPending(conn, groups = isGroup(chatId), only = chatId) } }
    }

    /** Зашифровать для собеседника или для всех участников группы. */
    private fun encryptFor(conn: XMPPTCPConnection, chatId: String, body: String, builder: org.jivesoftware.smack.packet.MessageBuilder): Pair<StanzaMessage, String?> =
        if (isGroup(chatId)) {
            val muc = mucOf(conn, chatId)
            val members = groupPeople(chatId, muc)
            val (stanza, missed) = Omemo.encryptMuc(muc, members.keys, body, builder)
            stanza to missed.map { members[it] ?: it }.sorted().joinToString("\n").ifEmpty { null }
        } else {
            Omemo.encrypt(chatId, body, builder) to null
        }

    /** Участники группы, кроме нас: адрес → ник. И те, кого сейчас нет в сети. */
    private fun groupPeople(chatId: String, muc: MultiUserChat): Map<String, String> {
        val people = HashMap<String, String>()
        groupAffiliates[chatId]?.forEach { a -> a.jid?.let { people[it] = chat(it)?.contact?.name ?: a.nick } }
        runCatching { muc.occupants.forEach { o -> muc.getOccupant(o)?.jid?.asBareJid()?.toString()?.let { people[it] = o.resourcepart.toString() } } }
        people.remove(myJid)
        return people
    }

    /** Записать, кто не прочитает сообщение (или что прочитают все). */
    private suspend fun noteMissed(chatId: String, localId: Long, missed: String?) {
        db.messages().setMissed(localId, missed)
        onMain { updateInList(chatId, localId) { it.copy(missed = missed) } }
    }

    /** Проверить в фоне, есть ли у собеседника OMEMO (для подписи поля ввода). */
    fun checkOmemo(chatId: String) {
        io.launch {
            if (!Omemo.ready || chat(chatId)?.request == true) return@launch
            if (!isGroup(chatId)) {
                if (Omemo.contactSupports(chatId)) recheckKeys(chatId)
                return@launch
            }
            // заранее узнаём ключи участников, чтобы первое сообщение не ждало
            val conn = connection ?: return@launch
            if (chat(chatId)?.omemo != false && mucSupports(conn, chatId)) conn.let { Omemo.fetchDevices(groupPeople(chatId, mucOf(it, chatId)).keys, stale = true) }
        }
    }

    /** Включить/выключить шифрование в чате. */
    fun setChatOmemo(chatId: String, enabled: Boolean) {
        val i = chats.indexOfFirst { it.id == chatId }
        if (i < 0) return
        chats[i] = chats[i].copy(omemo = enabled)
        saveChat(chats[i])
        AppSettings.setPlainOk(chatId, false)
        // выключили, потому что сообщение ждало ключей, - теперь оно может уйти
        if (!enabled) connection?.let { conn -> io.launch { flushPending(conn, groups = isGroup(chatId), only = chatId) } }
    }

    /** Скачать и расшифровать файл aesgcm:// - после этого его можно показать. */
    private suspend fun fetchEncryptedFile(chatId: String, localId: Long, att: Attachment) {
        val aes = att.url ?: return
        try {
            val conn = java.net.URL(Omemo.httpsOf(aes)).openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            val data = conn.inputStream.use { it.readBytes() }
            val plain = Omemo.decryptFile(data, aes)
            val dir = File(File(appContext.filesDir, "attachments"), localId.toString()).apply { mkdirs() }
            val f = File(dir, att.name.replace('/', '_'))
            f.writeBytes(plain)
            db.messages().setLocalPath(localId, f.absolutePath)
            onMain { updateInList(chatId, localId) { it.copy(file = it.file?.copy(localPath = f.absolutePath)) } }
        } catch (e: Exception) {
            Log.w(TAG, "encrypted file fetch failed", e)
        }
    }

    private fun toast(text: String) = onMain { Toast.makeText(appContext, com.yarthorn.messenger.ui.i18n.tDyn(text), Toast.LENGTH_LONG).show() }

    /** Поиск по тексту всех сообщений (без учёта регистра, до 100 результатов, новые сверху). */
    suspend fun searchMessages(query: String): List<SearchHit> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        return db.messages().recent(50_000).asSequence()
            .filter { it.body.contains(q, ignoreCase = true) }
            .take(100)
            .map { e ->
                val name = chats.firstOrNull { it.id == e.chatJid }?.contact?.name ?: e.chatJid.substringBefore('@')
                SearchHit(e.chatJid, name, e.toModel())
            }
            .toList()
    }

    // ===================================================== «печатает…», реакции, чаты

    /** Мы печатаем: «composing» не чаще раза в 4 секунды. */
    fun notifyTyping(chatId: String) {
        val now = System.currentTimeMillis()
        if (now - (lastComposingSent[chatId] ?: 0) < 4_000) return
        lastComposingSent[chatId] = now
        sendChatState(chatId, "composing")
    }

    /** Перестали печатать (пауза или стёрли текст). */
    fun notifyPaused(chatId: String) {
        if (lastComposingSent.remove(chatId) != null) sendChatState(chatId, "paused")
    }

    private fun sendChatState(chatId: String, state: String) {
        val conn = connection ?: return
        io.launch {
            runCatching {
                if (!conn.isAuthenticated) return@launch
                val msg = StanzaBuilder.buildMessage()
                    .to(JidCreate.entityBareFrom(chatId))
                    .ofType(typeFor(chatId))
                    .addExtension(StandardExtensionElement.builder(state, CHATSTATES_NS).build())
                    .addExtension(StandardExtensionElement.builder("no-store", HINTS_NS).build())
                    .build()
                conn.sendStanza(msg)
            }
        }
    }

    private fun handleChatState(stanza: Stanza) {
        val from = stanza.from?.asBareJid()?.toString() ?: return
        // в группе своё «печатает» сервер присылает обратно - его не показываем
        if (isGroup(from) && stanza.from?.resourceOrNull?.toString() == myNick(from)) return
        val composing = stanza.hasExtension("composing", CHATSTATES_NS)
        onMain {
            typingExpiry.remove(from)?.cancel()
            if (composing) {
                typing[from] = true
                // если «перестал печатать» так и не придёт - гасим сами
                typingExpiry[from] = io.launch {
                    delay(30_000)
                    onMain { typing.remove(from) }
                }
            } else {
                typing.remove(from)
            }
        }
    }

    /** Поставить/снять реакцию. Можно любые эмодзи, до трёх на сообщение. */
    fun toggleReaction(chatId: String, m: Message, emoji: String) {
        if (chat(chatId)?.request == true) return
        val targetId = m.stanzaId ?: return
        val mine = m.reactions.filterValues { "me" in it }.keys
        val newMine = if (emoji in mine) mine - emoji else (mine + emoji).toList().takeLast(3).toSet()
        applyReactions(chatId, m.id, "me", newMine)
        val conn = connection ?: return
        io.launch {
            runCatching {
                val ext = StandardExtensionElement.builder("reactions", REACTIONS_NS).addAttribute("id", targetId)
                newMine.forEach { ext.addElement("reaction", it) }
                val msg = StanzaBuilder.buildMessage()
                    .to(JidCreate.entityBareFrom(chatId))
                    .ofType(typeFor(chatId))
                    .addExtension(ext.build())
                    .addExtension(StandardExtensionElement.builder("store", HINTS_NS).build())
                    .build()
                conn.sendStanza(msg)
            }.onFailure { Log.w(TAG, "reaction failed", it) }
        }
    }

    /** Пришли реакции (вживую или из истории): заменяем набор реакций этого человека. */
    private fun handleReactions(stanza: Stanza, conn: XMPPTCPConnection) {
        io.launch { applyReactions(stanza, conn) }
    }

    private suspend fun applyReactions(stanza: Stanza, conn: XMPPTCPConnection) {
        val xml = extXml(stanza, "reactions", REACTIONS_NS)
        if (xml.isEmpty()) return
        val targetId = Regex("""\bid=['"]([^'"]+)['"]""").find(xml)?.groupValues?.get(1) ?: return
        val emojis = Regex("""<reaction[^>]*>([^<]+)</reaction>""").findAll(xml).map { it.groupValues[1].trim() }.toSet()
        val fromBare = stanza.from?.asBareJid()?.toString() ?: return
        val me = conn.user.asBareJid().toString()
        val peer: String
        val who: String
        if (isGroup(fromBare)) {
            val nick = stanza.from?.resourceOrNull?.toString() ?: return
            peer = fromBare
            who = if (nick == myNick(fromBare)) "me" else nick
        } else if (fromBare == me) {
            peer = stanza.to?.asBareJid()?.toString() ?: me
            who = "me"
        } else {
            peer = fromBare
            who = "peer"
        }
        val target = db.messages().byStanza(peer, targetId) ?: return
        val updated = mergeReactions(decodeReactions(target.reactions), who, emojis)
        db.messages().setReactions(target.id, encodeReactions(updated))
        onMain { updateInList(peer, target.id) { it.copy(reactions = updated) } }
    }

    private fun applyReactions(chatId: String, localId: Long, who: String, emojis: Set<String>) {
        val list = messages[chatId] ?: return
        val idx = list.indexOfFirst { it.id == localId }
        if (idx < 0) return
        val result = mergeReactions(list[idx].reactions, who, emojis)
        list[idx] = list[idx].copy(reactions = result)
        io.launch { db.messages().setReactions(localId, encodeReactions(result)) }
    }

    private fun mergeReactions(current: Map<String, Set<String>>, who: String, emojis: Set<String>): Map<String, Set<String>> {
        val out = LinkedHashMap<String, Set<String>>()
        current.forEach { (e, w) -> out[e] = w - who }
        emojis.forEach { e -> out[e] = (out[e] ?: emptySet()) + who }
        return out.filterValues { it.isNotEmpty() }
    }

    fun setChatPinned(chatId: String, pinned: Boolean) = updateChat(chatId) { it.copy(pinned = pinned) }
    fun setChatMuted(chatId: String, muted: Boolean) = updateChat(chatId) { it.copy(muted = muted) }
    fun setChatArchived(chatId: String, archived: Boolean) = updateChat(chatId) { it.copy(archived = archived, pinned = false) }

    fun saveDraft(chatId: String, text: String) {
        val i = chats.indexOfFirst { it.id == chatId }
        if (i < 0 || chats[i].draft == text) return
        chats[i] = chats[i].copy(draft = text)
        saveChat(chats[i])
    }

    private fun updateChat(chatId: String, f: (Chat) -> Chat) {
        val i = chats.indexOfFirst { it.id == chatId }
        if (i < 0) return
        val updated = f(chats[i])
        chats.removeAt(i)
        val pos = chats.indexOfFirst { chatOrder.compare(updated, it) <= 0 }
        if (pos < 0) chats.add(updated) else chats.add(pos, updated)
        saveChat(updated)
    }

    /** Удалить чат: история у нас + контакт из списка (иначе чат вернётся из ростера). */
    fun deleteChat(chatId: String) {
        if (chat(chatId)?.request == true) return declineRequest(chatId)
        if (isGroup(chatId)) {
            leaveGroup(chatId)
            return
        }
        chats.removeAll { it.id == chatId }
        messages.remove(chatId)
        waitingKeys.remove(chatId)
        AppSettings.setPlainOk(chatId, false)
        io.launch {
            db.messages().clearChat(chatId)
            db.chats().delete(chatId)
            connection?.let { conn ->
                runCatching {
                    val roster = Roster.getInstanceFor(conn)
                    roster.getEntry(JidCreate.bareFrom(chatId))?.let { roster.removeEntry(it) }
                }.onFailure { Log.w(TAG, "remove contact failed", it) }
            }
        }
    }

    /** Переслать сообщение в другой чат. */
    fun forward(targetChatId: String, m: Message) {
        val file = m.file
        val local = file?.localPath?.let { File(it) }?.takeIf { it.exists() }
        when {
            m.isCall -> Unit
            file == null -> send(targetChatId, m.text)
            local != null -> {
                // своя копия есть - загружаем заново (в зашифрованный чат уйдёт зашифрованной)
                val (id, copy) = newAttachmentFile(file.name)
                io.launch {
                    local.copyTo(copy, overwrite = true)
                    postAttachment(targetChatId, id, file.copy(url = null, localPath = copy.absolutePath))
                }
            }
            file.url != null && !file.isEncryptedUrl -> {
                // есть только ссылка - пересылаем ссылку
                val url = file.url
                val msg = Message(
                    id = idGen.incrementAndGet(),
                    text = "",
                    timestamp = System.currentTimeMillis(),
                    outgoing = true,
                    status = MessageStatus.SENDING,
                    stanzaId = UUID.randomUUID().toString(),
                    file = file.copy(localPath = null),
                )
                showMessage(targetChatId, msg, notify = false)
                io.launch {
                    storeLock.withLock { db.messages().upsert(msg.toEntity(targetChatId)) }
                    connection?.let { transmit(it, targetChatId, msg.id, msg.stanzaId!!, url, oobUrl = url) }
                }
            }
            else -> toast("Файл ещё не загружен, попробуйте позже")
        }
    }

    /** Скачать вложение к себе (с прогрессом в кружке), чтобы открыть его. */
    fun downloadToLocal(chatId: String, m: Message, onDone: (File) -> Unit) {
        val att = m.file ?: return
        val url = att.url?.takeIf { !att.isEncryptedUrl } ?: return
        if (uploadProgress.containsKey(m.id)) return // уже качается
        onMain { uploadProgress[m.id] = 0f }
        io.launch {
            try {
                val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                val total = conn.contentLengthLong
                val dir = File(File(appContext.filesDir, "attachments"), m.id.toString()).apply { mkdirs() }
                val f = File(dir, att.name.replace('/', '_'))
                conn.inputStream.use { input ->
                    f.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastShown = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0 && done - lastShown > total / 50) {
                                lastShown = done
                                val p = done.toFloat() / total
                                onMain { uploadProgress[m.id] = p }
                            }
                        }
                    }
                }
                db.messages().setLocalPath(m.id, f.absolutePath)
                onMain {
                    uploadProgress.remove(m.id)
                    updateInList(chatId, m.id) { it.copy(file = it.file?.copy(localPath = f.absolutePath)) }
                    onDone(f)
                }
            } catch (e: Exception) {
                Log.w(TAG, "download failed", e)
                onMain { uploadProgress.remove(m.id) }
                toast("Не удалось скачать файл")
            }
        }
    }

    /** «Избранное» - чат с самим собой (сообщения уходят на свой же адрес и видны на всех устройствах). */
    fun openSaved(): String {
        val id = myJid
        if (chat(id) == null) {
            val c = Chat(id, Contact(id, SAVED_NAME), "", sortKey = System.currentTimeMillis(), omemo = false)
            chats.add(0, c)
            saveChat(c)
        }
        return id
    }

    /** Журнал звонков: (jid собеседника, запись о звонке). */
    suspend fun callLog(): List<Pair<String, Message>> =
        db.messages().callLog().map { it.chatJid to it.toModel() }

    /** Запись о звонке в переписке (только у нас, не отправляется). */
    fun addCallNote(peer: String, text: String, outgoing: Boolean, missed: Boolean = false) {
        io.launch {
            store(
                peer, text, System.currentTimeMillis(), outgoing,
                stanzaId = null, status = MessageStatus.READ, isCall = true, notify = missed,
            )
        }
    }

    // ======================================================== профиль

    /** Поставить фото профиля: квадрат 256×256, JPEG, публикуем в PEP (XEP-0084). */
    fun publishAvatar(source: Uri) {
        io.launch {
            val conn = connection?.takeIf { it.isAuthenticated }
            if (conn == null) {
                toast("Нет подключения к серверу")
                return@launch
            }
            try {
                val full = decodeScaled(source)
                val side = minOf(full.width, full.height)
                val cropped = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
                val square = Bitmap.createScaledBitmap(cropped, AVATAR_SIZE, AVATAR_SIZE, true)
                val bytes = ByteArrayOutputStream().also { square.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
                val sha = sha1Hex(bytes)
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                // сначала сами данные, потом «метаданные» - по ним контакты узнают о новом фото
                pubsubSet(
                    conn,
                    "<publish node='$AVATAR_DATA_NS'><item id='$sha'>" +
                        "<data xmlns='$AVATAR_DATA_NS'>$b64</data></item></publish>",
                )
                pubsubSet(
                    conn,
                    "<publish node='$AVATAR_META_NS'><item id='$sha'><metadata xmlns='$AVATAR_META_NS'>" +
                        "<info bytes='${bytes.size}' id='$sha' height='$AVATAR_SIZE' width='$AVATAR_SIZE' type='image/jpeg'/>" +
                        "</metadata></item></publish>",
                )
                val f = avatarFile(sha)
                f.parentFile?.mkdirs()
                f.writeBytes(bytes)
                onMain { setAvatar(myJid, f.absolutePath) }
                toast("Фото профиля обновлено")
            } catch (e: Exception) {
                Log.w(TAG, "avatar publish failed", e)
                toast("Не удалось обновить фото: " + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    /** Убрать фото профиля (пустые метаданные = «аватарки нет»). */
    fun removeAvatar() {
        onMain { setAvatar(myJid, null) }
        io.launch {
            val conn = connection?.takeIf { it.isAuthenticated } ?: return@launch
            runCatching {
                pubsubSet(conn, "<publish node='$AVATAR_META_NS'><item><metadata xmlns='$AVATAR_META_NS'/></item></publish>")
            }.onFailure { Log.w(TAG, "avatar remove failed", it) }
        }
    }

    /** Моё имя - публикуем как XEP-0172 nick, его показывают Conversations, Gajim и др. */
    fun updateMyName(name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        myName = n
        prefs.edit().putString("myName", n).apply()
        io.launch {
            val conn = connection?.takeIf { it.isAuthenticated }
            if (conn == null) {
                toast("Имя сохранено, отправится при подключении")
                return@launch
            }
            runCatching {
                pubsubSet(conn, "<publish node='$NICK_NS'><item><nick xmlns='$NICK_NS'>${xmlEscape(n)}</nick></item></publish>")
                toast("Имя обновлено")
            }.onFailure {
                Log.w(TAG, "nick publish failed", it)
                toast("Не удалось сохранить имя на сервере")
            }
        }
    }

    /** Переименовать контакт (имя хранится в ростере на сервере - видно на всех устройствах). */
    fun renameContact(jid: String, name: String) {
        val n = name.trim()
        if (n.isEmpty()) return
        val i = chats.indexOfFirst { it.id == jid }
        if (i >= 0) {
            chats[i] = chats[i].copy(contact = chats[i].contact.copy(name = n))
            saveChat(chats[i])
        }
        val conn = connection ?: return
        io.launch {
            runCatching {
                Roster.getInstanceFor(conn).getEntry(JidCreate.bareFrom(jid))?.setName(n)
            }.onFailure { Log.w(TAG, "rename failed", it) }
        }
    }

    /** Очистить историю чата у себя. */
    fun clearHistory(jid: String) {
        messages[jid]?.clear()
        io.launch {
            db.messages().clearChat(jid)
            refreshChatPreview(jid)
        }
    }

    private fun pubsubSet(conn: XMPPTCPConnection, inner: String) {
        conn.createStanzaCollectorAndSend(PubSubIq(inner, null, IQ.Type.set)).nextResultOrThrow<IQ>()
    }

    /** Пришло PEP-уведомление: смотрим, не аватарка ли это (своя с другого устройства или контакта). */
    /** Вступили в группу на другом своём устройстве - появляется и здесь. */
    private suspend fun joinFromBookmarks(conn: XMPPTCPConnection) {
        delay(2_000)
        if (connection !== conn || !conn.isAuthenticated) return
        for (b in runCatching { fetchBookmarks(conn) }.getOrDefault(emptyList())) {
            if (!b.autojoin || isGroup(b.jid)) continue
            b.nick?.takeIf { it.isNotBlank() }?.let { groupNicks.putIfAbsent(b.jid, it) }
            ensureGroupChat(b.jid, b.name)
            joinRoom(conn, b.jid)
        }
    }

    private fun handlePepEvent(stanza: Stanza, conn: XMPPTCPConnection) {
        val xml = stanza.toXML().toString()
        val from = stanza.from?.asBareJid()?.toString() ?: conn.user.asBareJid().toString()
        if (from == myJid && Regex("""<items[^>]*node=['"]urn:xmpp:bookmarks:1['"]""").containsMatchIn(xml) && xml.contains("autojoin")) {
            io.launch { joinFromBookmarks(conn) }
            return
        }
        if (!xml.contains(AVATAR_META_NS)) return
        val items = Regex("""<items[^>]*node=['"]urn:xmpp:avatar:metadata['"][^>]*>(.*?)</items>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)?.groupValues?.get(1) ?: return
        val info = Regex("""<info\b[^>]*>""").find(items)?.value
        if (info == null) {
            onMain { setAvatar(from, null) } // контакт убрал фото
            return
        }
        val id = Regex("""\bid=['"]([^'"]+)['"]""").find(info)?.groupValues?.get(1) ?: return
        io.launch { fetchAvatar(conn, from, id) }
    }

    /** Скачать аватарку (если ещё нет в кэше) и показать. */
    private suspend fun fetchAvatar(conn: XMPPTCPConnection, jid: String, sha: String) {
        val file = avatarFile(sha)
        if (!file.exists()) {
            try {
                val iq = PubSubIq(
                    "<items node='$AVATAR_DATA_NS'><item id='${xmlEscape(sha)}'/></items>",
                    JidCreate.bareFrom(jid),
                    IQ.Type.get,
                )
                val response = conn.createStanzaCollectorAndSend(iq).nextResultOrThrow<IQ>()
                val b64 = Regex("""<data[^>]*>([^<]+)</data>""").find(response.toXML().toString())
                    ?.groupValues?.get(1) ?: return
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            } catch (e: Exception) {
                Log.w(TAG, "avatar fetch failed for $jid", e)
                return
            }
        }
        onMain { setAvatar(jid, file.absolutePath) }
    }

    /** Аватарки участников групп, которых нет в контактах: jid → файл. */
    val memberAvatars = mutableStateMapOf<String, String>()
    private val memberAvatarAsked: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Фото участника группы: из контактов или загруженное отдельно. */
    fun memberAvatar(jid: String?): String? {
        if (jid == null) return null
        if (jid == myJid) return myAvatar
        return chat(jid)?.contact?.avatar ?: memberAvatars[jid]
    }

    /** Загрузить фото участника (один раз за запуск): метаданные XEP-0084 → сама картинка. */
    fun requestMemberAvatar(jid: String?) {
        if (jid == null || jid == myJid || chat(jid)?.contact?.avatar != null) return
        if (!memberAvatarAsked.add(jid)) return
        val conn = connection?.takeIf { it.isAuthenticated } ?: run { memberAvatarAsked.remove(jid); return }
        io.launch {
            try {
                val iq = PubSubIq("<items node='$AVATAR_META_NS' max_items='1'/>", JidCreate.bareFrom(jid), IQ.Type.get)
                val xml = conn.createStanzaCollectorAndSend(iq).nextResultOrThrow<IQ>().toXML().toString()
                val info = Regex("""<info\b[^>]*>""").find(xml)?.value ?: return@launch
                val id = Regex("""\bid=['"]([^'"]+)['"]""").find(info)?.groupValues?.get(1) ?: return@launch
                fetchAvatar(conn, jid, id)
            } catch (e: Exception) {
                // фото закрыто настройками приватности или его нет - покажем букву
                Log.d(TAG, "member avatar unavailable for $jid: ${e.message}")
            }
        }
    }

    private fun setAvatar(jid: String, path: String?) {
        if (path != null) memberAvatars[jid] = path else memberAvatars.remove(jid)
        if (jid == myJid) {
            myAvatar = path
            prefs.edit().putString("myAvatar", path).apply()
            return
        }
        val i = chats.indexOfFirst { it.id == jid }
        if (i >= 0 && chats[i].contact.avatar != path) {
            chats[i] = chats[i].copy(contact = chats[i].contact.copy(avatar = path))
            saveChat(chats[i])
        }
    }

    private fun avatarFile(sha: String) = File(File(appContext.filesDir, "avatars"), "$sha.jpg")

    private fun sha1Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Изменить своё сообщение (XEP-0308). */
    fun editMessage(chatId: String, m: Message, newText: String) {
        if (!m.outgoing || newText == m.text || isPinCommand(newText)) return
        updateInList(chatId, m.id) { it.copy(text = newText, edited = true) }
        io.launch {
            db.messages().updateBody(m.id, newText)
            refreshChatPreview(chatId)
            val conn = connection ?: return@launch
            val original = m.stanzaId ?: return@launch
            if (db.messages().statusOf(m.id) == MessageStatus.SENDING.ordinal) return@launch // ещё не ушло: уйдёт сразу исправленным
            runCatching {
                val body = withQuote(newText, m.replyText)
                val builder = StanzaBuilder.buildMessage(UUID.randomUUID().toString())
                    .to(JidCreate.entityBareFrom(chatId))
                    .ofType(typeFor(chatId))
                    .addExtension(StandardExtensionElement.builder("replace", CORRECT_NS).addAttribute("id", original).build())
                // зашифрованное сообщение правим только зашифрованным - открытым текстом не отправляем
                // старое открытое сообщение в чате, где шифрование уже есть, правим тоже зашифрованным
                val crypto = if (m.encrypted) Crypto.ENCRYPT else cryptoFor(conn, chatId)
                if (crypto == Crypto.WAIT || crypto == Crypto.REFUSE || crypto == Crypto.ENCRYPT && !Omemo.ready) {
                    toast("Правка не отправлена: нет ключей шифрования")
                    return@launch
                }
                val (stanza, missed) = if (crypto == Crypto.ENCRYPT) encryptFor(conn, chatId, body, builder)
                else builder.setBody(body).build() to null
                conn.sendStanza(stanza)
                noteMissed(chatId, m.id, missed)
            }.onFailure {
                Log.w(TAG, "edit failed", it)
                if (it is Omemo.NoReachableDevicesException) toast("Правка не отправлена: нет ключей шифрования")
            }
        }
    }

    /** Удалить сообщение у себя; [forEveryone] - и у собеседника (XEP-0424, только свои). */
    fun deleteMessage(chatId: String, m: Message, forEveryone: Boolean) {
        removeFromList(chatId, m.id)
        io.launch {
            db.messages().markDeleted(m.id)
            refreshChatPreview(chatId)
            if (!forEveryone || !m.outgoing || db.messages().statusOf(m.id) == MessageStatus.SENDING.ordinal) return@launch
            val conn = connection ?: return@launch
            val sid = m.stanzaId ?: return@launch
            runCatching {
                val stanza = StanzaBuilder.buildMessage(UUID.randomUUID().toString())
                    .to(JidCreate.entityBareFrom(chatId))
                    .ofType(typeFor(chatId))
                    .setBody("Сообщение удалено")
                    // новая версия протокола
                    .addExtension(StandardExtensionElement.builder("retract", RETRACT_NS).addAttribute("id", sid).build())
                    // старая версия - для клиентов, которые ещё не обновились
                    .addExtension(
                        StandardExtensionElement.builder("apply-to", FASTEN_NS).addAttribute("id", sid)
                            .addElement(StandardExtensionElement.builder("retract", RETRACT_OLD_NS).build())
                            .build()
                    )
                    .addExtension(StandardExtensionElement.builder("fallback", FALLBACK_NS).addAttribute("for", RETRACT_NS).build())
                    .addExtension(StandardExtensionElement.builder("store", HINTS_NS).build())
                    .build()
                conn.sendStanza(stanza)
            }.onFailure { Log.w(TAG, "retract failed", it) }
        }
    }

    /** Закрепить или открепить. В личном чате - у обоих и на всех устройствах, в группе для всех - только владелец и админы. */
    fun pinMessage(chatId: String, m: Message, pin: Boolean) {
        val c = chat(chatId)
        // нет ссылки на сообщение или писать сюда нельзя - только у себя
        val shared = m.stanzaId != null && c?.request != true && chatId !in Blocked
        if (shared && (!isGroup(chatId) || canPin(myAffiliation(chatId)))) return post(chatId, if (pin) PIN else UNPIN, m, silent = true).also { setPinned(chatId, m.id, pin) }
        setPinned(chatId, m.id, pin)
        if (pin && isGroup(chatId)) toast("Закреплено только у вас: для всех закрепляют владелец и админы")
    }

    private fun setPinned(chatId: String, id: Long, pin: Boolean) {
        updateInList(chatId, id) { it.copy(pinned = pin) }
        io.launch { db.messages().setPinned(id, pin) }
    }

    private fun myAffiliation(room: String): String? =
        groupMembers[room]?.let { l -> (l.firstOrNull { it.jid == myJid } ?: l.firstOrNull { it.jid == null && it.nick == myNick(room) })?.affiliation }

    /** Можно ли верить «!pin» из группы: смотрим права того, кто прислал. Список прав после входа приходит не сразу. */
    private suspend fun pinAllowed(room: String, nick: String?, msg: StanzaMessage): Boolean {
        repeat(20) { if (groupAffiliates[room] == null) delay(500) }
        val jid = Regex("""<item\b[^>]*\bjid=['"]([^'"/]+)""").find(msg.toXML().toString())?.groupValues?.get(1)
        val aff = if (jid != null) groupAffiliates[room]?.firstOrNull { it.jid == jid }?.affiliation
        else withContext(Dispatchers.Main) { groupMembers[room]?.firstOrNull { it.nick == nick }?.affiliation }
        return canPin(aff)
    }

    /** Пришло «!pin» или «!unpin»: решает последняя команда, а не порядок, в котором они дошли. */
    private suspend fun applyPin(chatId: String, stanzaId: String) {
        val target = db.messages().byStanza(chatId, stanzaId) ?: return
        val pin = db.messages().lastPin(chatId, stanzaId) == PIN
        db.messages().setPinned(target.id, pin)
        onMain { updateInList(chatId, target.id) { it.copy(pinned = pin) } }
    }

    /**
     * Начать чат по JID: добавляет контакт в ростер и запрашивает подписку на статус.
     * Возвращает нормализованный JID или ошибку.
     */
    fun openChatWith(input: String): Result<String> {
        val bare = try {
            JidCreate.entityBareFrom(input.trim())
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Некорректный JID. Пример: friend@jabber.de"))
        }
        val id = bare.toString()
        if (id == myJid) return Result.failure(IllegalArgumentException("Это ваш собственный JID"))
        if (id in Blocked) setBlocked(id, false)
        if (chat(id)?.request == true) { acceptRequest(id); return Result.success(id) }
        if (chat(id) == null) {
            val c = Chat(id, Contact(id, bare.localpart.toString()), "", sortKey = System.currentTimeMillis(), isContact = false)
            chats.add(0, c)
            saveChat(c)
        }
        val conn = connection
        if (conn != null) {
            io.launch {
                runCatching {
                    val roster = Roster.getInstanceFor(conn)
                    if (roster.getEntry(bare) == null) roster.createItemAndRequestSubscription(bare, null, null)
                }.onFailure { Log.w(TAG, "add contact failed", it) }
            }
        }
        return Result.success(id)
    }

    // =========================================================== отправка

    /** Отправка в один чат - строго по очереди: иначе быстро набранные сообщения обгоняют друг друга, пока первое шифруется. */
    private val sendQueue = java.util.concurrent.ConcurrentHashMap<String, Mutex>()
    private fun queueOf(chatId: String) = sendQueue.getOrPut(chatId) { Mutex() }

    private val arrivals = com.yarthorn.messenger.data.Arrivals()

    private suspend fun transmit(
        conn: XMPPTCPConnection,
        chatId: String,
        localId: Long,
        stanzaId: String,
        text: String,
        replyText: String? = null,
        replyTo: Message? = null,
        oobUrl: String? = null,
        quiet: Boolean = false,
    ) = queueOf(chatId).withLock { transmitNow(conn, chatId, localId, stanzaId, text, replyText, replyTo, oobUrl, quiet) }

    private suspend fun transmitNow(
        conn: XMPPTCPConnection,
        chatId: String,
        localId: Long,
        stanzaId: String,
        text: String,
        replyText: String?,
        replyTo: Message?,
        oobUrl: String?,
        quiet: Boolean = false,
    ) {
        if (!conn.isAuthenticated) return
        // в группу можно писать только после входа - иначе сообщение отправится позже (flushPending)
        if (isGroup(chatId) && !groupJoined(conn, chatId)) return
        // пока ждали очереди, его уже могли отправить или удалить
        if (db.messages().statusOf(localId) != MessageStatus.SENDING.ordinal) return
        try {
            val encrypt = encryptNow(conn, chatId, quiet) ?: return
            if (!encrypt && Omemo.isAesgcm(text)) {
                // файл загрузили зашифрованным, а теперь чат без шифрования: в ссылке ключ, открыто её не шлём. Загрузим заново
                db.messages().setFileUrl(localId, null)
                io.launch { flushPending(conn, groups = isGroup(chatId), only = chatId) }
                return
            }
            val body = withQuote(text, replyText)
            val builder = StanzaBuilder.buildMessage(stanzaId)
                .to(JidCreate.entityBareFrom(chatId))
                .ofType(typeFor(chatId))
                .addExtension(StandardExtensionElement.builder("markable", MARKERS_NS).build())
                .addExtension(StandardExtensionElement.builder("active", CHATSTATES_NS).build())
            if (!encrypt) builder.setBody(body)
            if (db.messages().silentOf(localId) == true) builder.addExtension(StandardExtensionElement.builder("silent", SILENT_NS).build())
            if (oobUrl != null) {
                // ссылка на файл (XEP-0066) - по ней Conversations и другие клиенты показывают картинку
                builder.addExtension(StandardExtensionElement.builder("x", OOB_NS).addElement("url", oobUrl).build())
            }
            val replyId = replyTo?.stanzaId
            if (replyText != null && replyTo != null && replyId != null) {
                // Ответ (XEP-0461) + пометка, что «> цитата» в начале текста - лишь запасной вариант
                val author = when {
                    isGroup(chatId) -> "$chatId/" + (if (replyTo.outgoing) myNick(chatId) else replyTo.sender.orEmpty())
                    replyTo.outgoing -> conn.user.asBareJid().toString()
                    else -> chatId
                }
                val quoteLen = body.codePointCount(0, body.length) - text.codePointCount(0, text.length)
                builder.addExtension(
                    StandardExtensionElement.builder("reply", REPLY_NS)
                        .addAttribute("to", author).addAttribute("id", replyId).build()
                )
                builder.addExtension(
                    StandardExtensionElement.builder("fallback", FALLBACK_NS).addAttribute("for", REPLY_NS)
                        .addElement(
                            StandardExtensionElement.builder("body", FALLBACK_NS)
                                .addAttribute("start", "0").addAttribute("end", quoteLen.toString()).build()
                        )
                        .build()
                )
            }
            val (stanza, missed) = if (encrypt) encryptFor(conn, chatId, body, builder) else builder.build() to null
            conn.sendStanza(stanza)
            if (encrypt) {
                unreachable.remove(chatId)
                AppSettings.setPlainOk(chatId, false) // ключи появились: дальше снова только зашифрованным
                noteMissed(chatId, localId, missed)
                db.messages().setEncrypted(localId)
                onMain { updateInList(chatId, localId) { it.copy(encrypted = true) } }
            }
            raiseStatus(chatId, localId, MessageStatus.SENT)
        } catch (e: Omemo.NoReachableDevicesException) {
            Log.w(TAG, "not sent: ${e.message}")
            unreachable[chatId] = System.currentTimeMillis() + 10 * 60_000L
            if (AppSettings.plainOk(chatId)) io.launch { flushPending(conn, groups = isGroup(chatId), only = chatId) }
            else holdForKeys(chatId, quiet)
        } catch (e: Exception) {
            Log.w(TAG, "send failed, will retry after reconnect", e)
        }
    }

    /** Отправить всё, что застряло в «отправляется», пока не было связи. */
    private suspend fun flushPending(conn: XMPPTCPConnection, groups: Boolean = false, only: String? = null) {
        val stopped = HashSet<String>()
        for (p in db.messages().pending()) {
            if (only != null && p.chatJid != only || p.chatJid in stopped) continue
            // личные чаты и группы досылаем раздельно: группы - только после входа в них
            if (isGroup(p.chatJid) != groups) continue
            val sid = p.stanzaId ?: continue
            when {
                p.fileUrl != null -> transmit(
                    conn, p.chatJid, p.id, sid, p.fileUrl,
                    oobUrl = p.fileUrl.takeIf { !it.startsWith("aesgcm") }, quiet = true,
                )
                p.fileName != null -> p.toModel().file?.let { uploadAndSend(conn, p.chatJid, p.id, sid, it, quiet = true) }
                else -> transmit(
                    conn, p.chatJid, p.id, sid, p.body, p.replyText,
                    replyTo = p.replyId?.let { db.messages().byStanza(p.chatJid, it)?.toModel() }, quiet = true,
                )
            }
            // ключей нет - остальные в этом чате тоже ждут, незачем спрашивать сервер о каждом
            if (waitingKeys[p.chatJid] == true) stopped.add(p.chatJid)
        }
    }

    private suspend fun markDelivered(chatId: String, receiptId: String) {
        val m = db.messages().byStanza(chatId, receiptId) ?: return
        raiseStatus(chatId, m.id, MessageStatus.DELIVERED)
    }

    // ========================================================= «прочитано»

    /** Пришла отметка «прочитано» (вживую или из архива). */
    private fun handleDisplayed(stanza: Stanza, conn: XMPPTCPConnection) {
        val from = stanza.from?.asBareJid() ?: return
        if (from == conn.user.asBareJid()) return // это наша собственная отметка с другого устройства
        val id = displayedId(stanza) ?: return
        io.launch { markReadByPeer(from.toString(), id, stanzaTime(stanza)) }
    }

    /** То же для истории: сразу, по порядку, со временем из архива. */
    private suspend fun applyDisplayed(stanza: Stanza, conn: XMPPTCPConnection, at: Long) {
        val from = stanza.from?.asBareJid() ?: return
        if (from != conn.user.asBareJid()) displayedId(stanza)?.let { markReadByPeer(from.toString(), it, at) }
    }

    /** Когда отправили: отложенные сервер помечает временем, остальные пришли сейчас. */
    private fun stanzaTime(stanza: Stanza): Long =
        (stanza as? StanzaMessage)?.let { DelayInformation.from(it)?.stamp?.time } ?: System.currentTimeMillis()

    private fun displayedId(stanza: Stanza): String? {
        val ext: ExtensionElement? = stanza.getExtension("displayed", MARKERS_NS)
        return when (ext) {
            is ChatMarkersElements.DisplayedExtension -> ext.id
            is StandardExtensionElement -> ext.getAttributeValue("id")
            else -> null
        }
    }

    private suspend fun markReadByPeer(chatId: String, stanzaId: String, at: Long) {
        val m = db.messages().byStanza(chatId, stanzaId) ?: return
        db.messages().markReadUpTo(chatId, m.timestamp, at)
        onMain {
            messages[chatId]?.let { list ->
                for (k in list.indices) {
                    val x = list[k]
                    if (x.outgoing && x.timestamp <= m.timestamp &&
                        x.status != MessageStatus.SENDING && x.status < MessageStatus.READ
                    ) list[k] = x.copy(status = MessageStatus.READ, readAt = x.readAt ?: at)
                }
            }
            val i = chats.indexOfFirst { it.id == chatId }
            if (i >= 0 && chats[i].lastOutgoing && chats[i].sortKey <= m.timestamp) {
                chats[i] = chats[i].copy(lastRead = true)
            }
        }
    }

    /** Отправить собеседнику «прочитано» на последнее его сообщение. */
    private suspend fun sendDisplayed(chatId: String) {
        if (chat(chatId)?.request == true || isGroup(chatId)) return
        val conn = connection ?: return
        if (!conn.isAuthenticated) return
        val last = db.messages().lastIncoming(chatId) ?: return
        val id = last.stanzaId ?: return
        synchronized(displayedSent) {
            if (displayedSent[chatId] == id) return
            displayedSent[chatId] = id
        }
        try {
            val marker = StanzaBuilder.buildMessage()
                .to(JidCreate.entityBareFrom(chatId))
                .ofType(typeFor(chatId))
                .addExtension(StandardExtensionElement.builder("displayed", MARKERS_NS).addAttribute("id", id).build())
                .build()
            conn.sendStanza(marker)
        } catch (e: Exception) {
            synchronized(displayedSent) { displayedSent.remove(chatId) }
            Log.w(TAG, "displayed marker failed", e)
        }
    }

    private suspend fun raiseStatus(chatId: String, localId: Long, status: MessageStatus) {
        db.messages().raiseStatus(localId, status.ordinal)
        onMain {
            val list = messages[chatId] ?: return@onMain
            val idx = list.indexOfFirst { it.id == localId }
            if (idx >= 0 && list[idx].status < status) list[idx] = list[idx].copy(status = status)
        }
    }

    // ===================================================== приём и история

    /**
     * Сохранить сообщение (живое или из архива) и показать его.
     * Дубли отсекаем по id станзы: одно и то же сообщение может прийти и вживую, и из MAM.
     */
    private suspend fun store(
        peer: String,
        body: String,
        ts: Long,
        outgoing: Boolean,
        stanzaId: String?,
        status: MessageStatus,
        replyText: String? = null,
        replyOutgoing: Boolean? = null,
        file: Attachment? = null,
        encrypted: Boolean = false,
        isCall: Boolean = false,
        notify: Boolean = true,
        sender: String? = null,
        replyId: String? = null,
        silent: Boolean = false,
    ): Message? {
        val m = storeLock.withLock {
            if (stanzaId != null && db.messages().countStanza(peer, stanzaId) > 0) {
                // живое сообщение и его копия из архива приходят вместе, а расшифровать можно один раз: оставляем удачную
                val failed = db.messages().byStanza(peer, stanzaId)?.takeIf { body != UNDECRYPTED && it.body == UNDECRYPTED } ?: return null
                db.messages().markDeleted(failed.id)
                onMain { messages[peer]?.removeAll { it.id == failed.id } }
            }
            Message(
                idGen.incrementAndGet(), body, ts, outgoing, status, stanzaId, replyText, replyOutgoing,
                file = file, encrypted = encrypted, isCall = isCall, sender = sender, replyId = replyId, silent = silent,
            ).also { db.messages().upsert(it.toEntity(peer)) }
        }
        onMain { showMessage(peer, m, notify) }
        return m
    }

    /** История с прошлого раза прочитана до конца. Пока нет - метку [syncMark] вперёд не двигаем, иначе пропуск останется навсегда. */
    @Volatile private var synced = false
    private val syncLock = Mutex()

    /** Сообщения старше этого - найденные пропуски: без уведомлений и счётчиков. */
    @Volatile private var quietBefore = 0L

    /** Догрузить с сервера (XEP-0313 MAM) всё, что было без нас. Не вышло - повторим сейчас и при следующих проверках связи. */
    private suspend fun syncArchive(conn: XMPPTCPConnection) {
        if (synced || !omemoTried || !syncLock.tryLock()) return
        try {
            for (n in 0 until 3) {
                if (n > 0) delay(5_000L * n)
                if (connection !== conn || !conn.isAuthenticated) return
                try {
                    pullArchive(conn)
                    synced = true
                    return
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "MAM sync failed", e)
                }
            }
        } finally {
            syncLock.unlock()
        }
    }

    /** Первый вход - история за 90 дней; дальше - с момента, когда связь точно была живой (минус запас 15 минут). */
    private suspend fun pullArchive(conn: XMPPTCPConnection) {
        val mam = MamManager.getInstanceFor(conn)
        if (!mam.isSupported) return
        val me = conn.user.asBareJid()
        val started = System.currentTimeMillis()
        val mark = (syncMark() ?: db.messages().lastTimestamp())?.minus(15 * 60 * 1000)
        val fresh = mark == null
        // до 1.2 при сбое оставались пропуски: один раз перечитываем последние 30 дней, повторы отсеются по id
        val repair = !fresh && prefs.getString("archiveFix", null) == null
        if (mark != null && repair) quietBefore = mark
        val since = if (mark == null) started - 90 * DAY_MS else if (repair) minOf(mark, started - 30 * DAY_MS) else mark
        var count = 0
        Archive.read(mam, since) { page ->
            for (e in page) {
                val msg = e.msg
                if (msg.type == StanzaMessage.Type.groupchat || msg.type == StanzaMessage.Type.error) continue
                if (msg.body == null && !Omemo.hasOmemo(msg)) {
                    // в архиве лежат и отметки «прочитано», и реакции - применяем по порядку
                    applyDisplayed(msg, conn, e.ts)
                    applyReactions(msg, conn)
                    continue
                }
                val from = msg.from?.asBareJid()
                val outgoing = from == me
                val peer = (if (outgoing) msg.to?.asBareJid() ?: me else from) ?: continue
                handleChatMessage(peer.toString(), msg, outgoing, e.ts, fallbackId = e.id, notify = e.ts > quietBefore)
            }
            count += page.size
            // оборвётся - в следующий раз продолжим отсюда
            if (!repair) page.lastOrNull()?.let { setSyncMark(it.ts) }
        }
        Log.i(TAG, "archive: $count entries" + if (repair) ", repaired" else "")
        setSyncMark(started)
        prefs.edit().putString("archiveFix", "1").apply()
    }

    /** Архив группы, если сервер его ведёт. Обычная история при входе короткая: на многих серверах всего 20 сообщений. */
    private fun roomArchive(muc: MultiUserChat): MamManager? =
        runCatching { MamManager.getInstanceFor(muc).takeIf { it.isSupported } }.getOrNull()

    /**
     * Догрузить группу из её архива. Начало пропуска помним, пока не дочитаем до конца: иначе свежее сообщение,
     * пришедшее раньше, чем закончилась догрузка, скрыло бы пропуск.
     */
    private suspend fun syncRoom(conn: XMPPTCPConnection, room: String, muc: MultiUserChat, mam: MamManager, since: Long, first: Boolean) {
        // без списка участников не узнать настоящие адреса авторов, а без них не расшифровать
        for (n in 0 until 20) if (groupAffiliates[room] == null) delay(250)
        try {
            Archive.read(mam, since) { page -> for (e in page) storeArchived(conn, room, muc, e, first) }
            prefs.edit().remove("gap_$room").putString("roomFix_$room", "1").apply()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "archive of $room failed", e)
        }
    }

    private suspend fun storeArchived(conn: XMPPTCPConnection, room: String, muc: MultiUserChat, e: Archive.Entry, first: Boolean) {
        val msg = e.msg
        if (msg.type == StanzaMessage.Type.error) return
        val omemo = Omemo.hasOmemo(msg)
        if (msg.body == null && !omemo) {
            applyReactions(msg, conn)
            return
        }
        val nick = msg.from?.resourceOrNull?.toString() ?: return
        val id = msg.stanzaId ?: e.id
        val real = Regex("""<item\b[^>]*\bjid=['"]([^'"/]+)""").find(msg.toXML().toString())?.groupValues?.get(1)
            ?: groupAffiliates[room]?.firstOrNull { it.nick == nick }?.jid
            ?: groupMembers[room]?.firstOrNull { it.nick == nick }?.jid
            ?: if (nick == muc.nickname?.toString()) myJid else null
        val mine = if (real != null) real == myJid else nick == muc.nickname?.toString()
        if (id != null && db.messages().countStanza(room, id) > 0) {
            if (mine) db.messages().byStanza(room, id)?.let { raiseStatus(room, it.id, MessageStatus.DELIVERED) }
            return
        }
        val text = if (!omemo) null else real?.let { Omemo.decrypt(it, msg) } ?: if (msg.body == null || first) return else UNDECRYPTED
        handleChatMessage(room, msg, outgoing = mine, ts = e.ts, fallbackId = e.id, decrypted = text, sender = nick, notify = false)
    }

    /**
     * Разобрать сообщение с текстом: удаление, правка, ответ или обычное.
     * Вызывается и для живых сообщений, и для истории с сервера.
     */
    private suspend fun handleChatMessage(
        peer: String,
        msg: StanzaMessage,
        outgoing: Boolean,
        ts: Long,
        fallbackId: String?,
        decrypted: String? = null,
        sender: String? = null,
        notify: Boolean = true,
    ) {
        // приглашение в группу - не сообщение. Живое разбирают слушатели, а пришедшее, пока нас не было, приходит из архива
        val invite = Regex("<invite[^>]*\\bfrom=['\"]([^'\"/]+)").find(extXml(msg, "x", "http://jabber.org/protocol/muc#user"))?.groupValues?.get(1)
        val direct = extAttr(msg, "x", CONFERENCE_NS, "jid")?.lowercase()
        if (invite != null || direct != null) {
            val conn = connection
            if (fallbackId != null && notify && !outgoing && !isGroup(peer) && conn != null) io.launch { joinInvited(conn, direct ?: peer, invite ?: peer) }
            return
        }
        // заблокирован: новое не берём; из архива - только переписку до блокировки с теми, кого знали
        if (!outgoing && !isGroup(peer) && peer in Blocked && (fallbackId == null || peer !in rosterJids && chat(peer) == null)) return
        val stanzaId = msg.stanzaId ?: fallbackId
        var encrypted = decrypted != null
        var body = decrypted ?: msg.body ?: return

        // Зашифрованное из истории (MAM): сначала проверяем дубль - повторная расшифровка невозможна
        if (decrypted == null && Omemo.hasOmemo(msg)) {
            if (stanzaId != null && db.messages().countStanza(peer, stanzaId) > 0) return
            body = Omemo.decrypt(if (outgoing) myJid else peer, msg) ?: UNDECRYPTED
            encrypted = true
        }

        // Удаление (XEP-0424), новая и старая версии
        val retractId = extAttr(msg, "retract", RETRACT_NS)
            ?: extAttr(msg, "apply-to", FASTEN_NS)?.takeIf { extXml(msg, "apply-to", FASTEN_NS).contains("retract") }
        if (retractId != null) {
            applyRetract(peer, retractId, outgoing, sender)
            return
        }

        // Правка (XEP-0308)
        extAttr(msg, "replace", CORRECT_NS)?.let { originalId ->
            // правка пришла из архива повторно, второй раз её не расшифровать - готовый текст не затираем
            if (body == UNDECRYPTED && db.messages().countStanza(peer, originalId) > 0) return
            if (applyEdit(peer, originalId, outgoing, body, sender)) return
        }

        // Зашифрованный файл: внутри OMEMO только ссылка aesgcm://…#ключ
        if (encrypted && Omemo.isAesgcm(body)) {
            val att = attachmentFromUrl(body.trim())
            val m = store(
                peer, "", ts, outgoing,
                stanzaId = stanzaId,
                status = if (outgoing) MessageStatus.SENT else MessageStatus.READ,
                file = att,
                encrypted = true,
                notify = notify,
                sender = sender,
            )
            if (m != null) fetchEncryptedFile(peer, m.id, att)
            return
        }

        // Файл/картинка: текст = ссылка и та же ссылка в <x xmlns='jabber:x:oob'>
        // (у <url> может быть свой xmlns, а в ссылке - экранированные &amp;)
        val oobUrl = Regex("""<url\b[^>]*>([^<]+)</url>""").find(extXml(msg, "x", OOB_NS))
            ?.groupValues?.get(1)?.trim()?.let(::xmlUnescape)
        val text = body.trim()
        val isAttachment = text.startsWith("http") && !text.contains(' ') && !text.contains('\n') &&
            (text == oobUrl || looksLikeMedia(text))
        if (isAttachment) {
            store(
                peer, "", ts, outgoing,
                stanzaId = stanzaId,
                status = if (outgoing) MessageStatus.SENT else MessageStatus.READ,
                file = attachmentFromUrl(text),
                notify = notify,
                sender = sender,
            )
            return
        }

        // Ответ: цитата «> …» в начале текста (так делает и Conversations) + ссылка XEP-0461
        val (quote, rest) = splitQuote(body)
        var replyText = quote
        var replyOutgoing: Boolean? = null
        val replyId = extAttr(msg, "reply", REPLY_NS)
        replyId?.let { rid ->
            db.messages().byStanza(peer, rid)?.let { q ->
                replyText = q.toModel().preview // у фото и файлов текста нет
                replyOutgoing = q.outgoing
            }
        }
        val rt = replyText
        val silent = msg.hasExtension("silent", SILENT_NS)
        var said = if (quote != null) rest else body
        if (replyId != null && isPinCommand(said)) {
            if (isGroup(peer) && !outgoing && !pinAllowed(peer, sender, msg)) said = notAllowedPin(said)
            else said = said.trim().lowercase()
        }
        if (rt != null && replyOutgoing == null) {
            replyOutgoing = db.messages().findByBody(peer, rt)?.outgoing ?: false
        }
        store(
            peer, said, ts, outgoing,
            stanzaId = stanzaId,
            status = if (outgoing) MessageStatus.SENT else MessageStatus.READ,
            replyText = rt,
            replyOutgoing = replyOutgoing,
            encrypted = encrypted,
            notify = notify,
            sender = sender,
            replyId = replyId,
            silent = silent,
        )
        if (replyId != null && (said == PIN || said == UNPIN)) applyPin(peer, replyId)
    }

    private suspend fun applyEdit(peer: String, originalId: String, outgoing: Boolean, newBody: String, sender: String? = null): Boolean {
        val m = db.messages().byStanza(peer, originalId) ?: return false
        if (m.outgoing != outgoing) return false // чужое сообщение править нельзя
        if (!outgoing && sender != null && m.sender != sender) return false // в группе - только автор
        val text = if (m.replyText != null) splitQuote(newBody).second.ifEmpty { newBody } else newBody
        if (isPinCommand(text)) return true // правкой не закрепляют
        db.messages().updateBody(m.id, text)
        onMain { updateInList(peer, m.id) { it.copy(text = text, edited = true) } }
        refreshChatPreview(peer)
        return true
    }

    private suspend fun applyRetract(peer: String, stanzaId: String, outgoing: Boolean, sender: String? = null) {
        val m = db.messages().byStanza(peer, stanzaId) ?: return
        if (m.outgoing != outgoing) return // удалить можно только своё
        if (!outgoing && sender != null && m.sender != sender) return
        db.messages().markDeleted(m.id)
        onMain {
            removeFromList(peer, m.id)
        }
        refreshChatPreview(peer)
    }

    private fun xmlUnescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

    /** Ссылка на картинку/видео/аудио - показываем как вложение, даже если клиент не прислал OOB. */
    private fun looksLikeMedia(url: String): Boolean {
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()
        return ext in setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "mp4", "webm", "mov", "3gp", "m4a", "ogg", "oga", "opus", "mp3", "aac")
    }

    /** Имя и тип файла по ссылке (размер у входящих неизвестен). */
    private fun attachmentFromUrl(url: String): Attachment {
        val raw = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        val name = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw).ifEmpty { "файл" }
        val ext = name.substringAfterLast('.', "").lowercase()
        // голосовые разных клиентов: m4a, ogg/opus - Android не всегда знает их тип
        val mime = when (ext) {
            "m4a" -> "audio/mp4"
            "oga", "ogg", "opus" -> "audio/ogg"
            "aac" -> "audio/aac"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        return Attachment(url, name, 0, mime)
    }

    /** «> цитата\nтекст» → (цитата, текст). Если цитаты нет - (null, исходный текст). */
    private fun splitQuote(body: String): Pair<String?, String> {
        val lines = body.split('\n')
        var n = 0
        while (n < lines.size && lines[n].startsWith(">")) n++
        if (n == 0 || n == lines.size) return null to body
        val quote = lines.take(n).joinToString("\n") { it.removePrefix(">").removePrefix(" ") }
        val rest = lines.drop(n).joinToString("\n").trimStart('\n')
        return quote to rest
    }

    /** Добавить цитату в начало текста - так ответ поймут любые XMPP-клиенты. */
    private fun withQuote(text: String, replyText: String?): String {
        if (replyText == null) return text
        val quote = replyText.lines().take(3).joinToString("\n") { "> $it" }
        return "$quote\n$text"
    }

    private fun extXml(stanza: Stanza, element: String, ns: String): String {
        val ext: ExtensionElement = stanza.getExtension(element, ns) ?: return ""
        return ext.toXML().toString()
    }

    /** Атрибут расширения станзы (например id у <replace/>), каким бы классом Smack его ни разобрал. */
    private fun extAttr(stanza: Stanza, element: String, ns: String, attr: String = "id"): String? {
        val ext: ExtensionElement = stanza.getExtension(element, ns) ?: return null
        if (ext is StandardExtensionElement) return ext.getAttributeValue(attr)
        return Regex("""\b$attr=['"]([^'"]+)['"]""").find(ext.toXML().toString())?.groupValues?.get(1)
    }

    private fun updateInList(chatId: String, localId: Long, f: (Message) -> Message) {
        val list = messages[chatId] ?: return
        val idx = list.indexOfFirst { it.id == localId }
        if (idx >= 0) list[idx] = f(list[idx])
    }

    private fun removeFromList(chatId: String, localId: Long) {
        messages[chatId]?.removeAll { it.id == localId }
    }

    /** Пересчитать «последнее сообщение» в списке чатов после правки/удаления. */
    private suspend fun refreshChatPreview(chatId: String) {
        val last = db.messages().lastForChat(chatId)
        onMain {
            val i = chats.indexOfFirst { it.id == chatId }
            if (i < 0) return@onMain
            chats[i] = chats[i].copy(
                lastMessage = last?.toModel()?.let { chatPreview(it, chats[i].isGroup, chats[i].contact.name) } ?: "",
                lastOutgoing = last?.outgoing ?: false,
                lastRead = last?.status == MessageStatus.READ.ordinal,
            )
        }
    }

    /** Показать сообщение на экране и обновить строку чата. Только главный поток. */
    private fun showMessage(peer: String, m: Message, notify: Boolean) {
        messages[peer]?.let { list ->
            if (list.none { it.id == m.id }) {
                val idx = list.indexOfFirst { it.timestamp > m.timestamp }
                if (idx < 0) list.add(m) else list.add(idx, m)
            }
        }

        if (!m.outgoing) typing.remove(peer)
        val i = chats.indexOfFirst { it.id == peer }
        var base = if (i >= 0) chats[i] else Chat(peer, Contact(peer, peer.substringBefore('@')), "").let {
            val own = peer == myJid || peer in rosterJids
            it.copy(isContact = own, request = !own && !m.outgoing && '@' in peer && !isGroup(peer))
        }
        // ответили с другого устройства - значит, приняли
        if (base.request && m.outgoing) base = base.copy(request = false)
        //: новое сообщение возвращает чат из архива, если у него не выключен звук
        if (!m.outgoing && base.archived && !base.muted && m.timestamp > quietBefore) base = base.copy(archived = false)
        val chatOnScreen = screenVisible && openChatId == peer
        val countAsUnread = !m.outgoing && !chatOnScreen && m.timestamp > quietBefore && !m.isPinNote

        var updated = base.copy(
            unread = when {
                m.outgoing && m.timestamp >= base.sortKey -> 0
                countAsUnread -> base.unread + 1
                else -> base.unread
            },
        )
        val newest = m.timestamp >= base.sortKey
        if (newest) {
            updated = updated.copy(
                lastMessage = chatPreview(m, base.isGroup, base.contact.name),
                lastOutgoing = m.outgoing,
                lastRead = m.status == MessageStatus.READ,
                sortKey = m.timestamp,
            )
        }
        if (i >= 0) chats.removeAt(i)
        val pos = chats.indexOfFirst { chatOrder.compare(updated, it) <= 0 }
        if (pos < 0) chats.add(updated) else chats.add(pos, updated)
        saveChat(updated)

        if (!m.outgoing && chatOnScreen) io.launch { sendDisplayed(peer) }

        // упоминание в группе: значок «@» в списке и уведомление даже при выключенном звуке
        val mentioned = updated.isGroup && !m.outgoing && m.file == null && mentionsMe(peer, m.text)
        if (mentioned && countAsUnread) mentions[peer] = true

        if (updated.request) {
            if (i < 0 && countAsUnread) notifyRequest(updated)
            return
        }
        if (notify && countAsUnread && !screenVisible && (!updated.muted || mentioned)) {
            Notifier.showMessage(appContext, peer, updated.contact.name, chatPreview(m, updated.isGroup, updated.contact.name), silent = m.silent)
        }
    }

    /** Сообщения в группы, которые уже пробовали дослать после ошибки (чтобы не зациклиться). */
    private val retriedGroupMessages: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Когда контакт был в сети: jid → время (мс). */
    val lastSeen = mutableStateMapOf<String, Long>()

    /** Спросить у сервера, когда контакт был в сети (XEP-0012). Только для тех, кто сейчас не в сети. */
    fun requestLastSeen(jid: String) {
        if (isGroup(jid) || jid == myJid || chat(jid)?.let { it.contact.online || it.request } == true) return
        val conn = connection?.takeIf { it.isAuthenticated } ?: return
        io.launch {
            runCatching {
                val idle = org.jivesoftware.smackx.iqlast.LastActivityManager.getInstanceFor(conn)
                    .getLastActivity(JidCreate.bareFrom(jid)).idleTime
                if (idle >= 0) onMain { lastSeen[jid] = System.currentTimeMillis() - idle * 1000 }
            }.onFailure { Log.d(TAG, "last activity unavailable for $jid: ${it.message}") }
        }
    }

    /** Группы, где нас упомянули, а мы ещё не прочитали. */
    val mentions = mutableStateMapOf<String, Boolean>()

    /** Упомянули ли нас: «@ник» в тексте или «ник: …» / «ник, …» в начале (так отвечает Conversations). */
    fun mentionsMe(room: String, text: String): Boolean {
        val names = listOf(myNick(room), myName).filter { it.isNotBlank() }.distinct()
        val t = text.trimStart()
        return names.any { n ->
            Regex("@" + Regex.escape(n) + "(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE).containsMatchIn(text) ||
                (t.startsWith(n, ignoreCase = true) && t.length > n.length && t[n.length] in ":,")
        }
    }

    /** Как назвать себя в «/me». */
    val selfName: String get() = myName.ifBlank { myJid.substringBefore('@') }

    /** Текст для списка чатов: в группе - «Имя: текст». */
    private fun chatPreview(m: Message, group: Boolean, peerName: String): String {
        if (m.isPinNote) return pinNoteText(m, m.sender ?: peerName)
        // *жирный* и т. п. - в списке чатов без значков
        val p = if (m.file == null && !m.isCall) runCatching { com.yarthorn.messenger.ui.chat.stripStyling(m.preview) }.getOrDefault(m.preview) else m.preview
        // «/me ушёл» (XEP-0245): имя уже внутри текста
        if (m.file == null && !m.isCall && isMeCommand(p)) return meText(p, if (m.outgoing) selfName else m.sender ?: peerName)
        return if (group && !m.outgoing && !m.sender.isNullOrEmpty() && !m.isCall) "${m.sender}: $p" else p
    }

    // ============================================================ группы (XEP-0045)

    /** Участники групп: id группы → список (онлайн сверху). */
    val groupMembers = mutableStateMapOf<String, List<GroupMember>>()

    /** Какие чаты - группы. Отдельное множество, чтобы проверять с любого потока. */
    private val groupIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Наш ник в каждой группе. */
    private val groupNicks = ConcurrentHashMap<String, String>()

    /** Участники без сети (владельцы/админы/члены) - запрашиваем отдельно. */
    private val groupAffiliates = ConcurrentHashMap<String, List<GroupMember>>()

    private val mucWithListeners: MutableSet<MultiUserChat> = Collections.newSetFromMap(WeakHashMap())

    private class Bookmark(val jid: String, val name: String?, val nick: String?, val autojoin: Boolean)

    fun isGroup(chatId: String): Boolean = chatId in groupIds

    fun myNick(room: String): String = groupNicks[room] ?: defaultNick()

    private fun defaultNick(): String =
        myName.ifBlank { myJid.substringBefore('@') }.ifBlank { "user" }

    private fun typeFor(chatId: String) =
        if (isGroup(chatId)) StanzaMessage.Type.groupchat else StanzaMessage.Type.chat

    // ================================================ незнакомые, контакты, блокировка

    /** Кто в списке контактов на сервере. Обновляется сразу, до перерисовки экранов. */
    @Volatile private var rosterJids: Set<String> = emptySet()

    /** Просится в контакты. null - решит человек, ответим серверу позже. */
    private fun onSubscribe(from: String): SubscribeListener.SubscribeAnswer? {
        if (from in Blocked) return SubscribeListener.SubscribeAnswer.Deny
        // мы сами его добавили или уже переписываемся
        if (from in rosterJids || chat(from)?.let { !it.request && it.isContact } == true) return SubscribeListener.SubscribeAnswer.ApproveAndAlsoRequestIfRequired
        onMain { if (chat(from) == null) addRequest(Chat(from, Contact(from, from.substringBefore('@')), "", sortKey = System.currentTimeMillis(), request = true, isContact = false)) }
        return null
    }

    /** О запросе говорим один раз и без текста: его пишет незнакомый. */
    private fun notifyRequest(c: Chat) {
        if (!screenVisible) Notifier.showMessage(appContext, c.id, com.yarthorn.messenger.ui.i18n.t(if (c.isGroup) "Приглашение в группу" else "Запрос на переписку"), c.id, request = true)
    }

    private fun addRequest(c: Chat) {
        val pos = chats.indexOfFirst { chatOrder.compare(c, it) <= 0 }
        if (pos < 0) chats.add(c) else chats.add(pos, c)
        saveChat(c)
        notifyRequest(c)
    }

    /** Принять запрос: дальше обычный чат. */
    fun acceptRequest(jid: String) {
        val i = chats.indexOfFirst { it.id == jid }
        if (i < 0 || !chats[i].request) return
        val group = chats[i].isGroup
        chats[i] = chats[i].copy(request = false, isContact = !group)
        saveChat(chats[i])
        val conn = connection ?: return
        io.launch {
            if (group) return@launch joinInvited(conn, jid, null, accepted = true)
            addToRoster(conn, jid)
            sendDisplayed(jid)
        }
    }

    /** Разрешить видеть нас и попросить то же в ответ. */
    private fun addToRoster(conn: XMPPTCPConnection, jid: String) {
        runCatching {
            val bare = JidCreate.bareFrom(jid)
            conn.sendStanza(StanzaBuilder.buildPresence().ofType(Presence.Type.subscribed).to(bare).build())
            val roster = Roster.getInstanceFor(conn)
            if (roster.getEntry(bare)?.canSeeHisPresence() != true) roster.createItemAndRequestSubscription(bare, chat(jid)?.contact?.name, null)
        }.onFailure { Log.w(TAG, "add contact failed", it) }
    }

    /** Отклонить запрос. Человек об этом не узнает: просто не увидит нас в сети. */
    fun declineRequest(jid: String) {
        val group = chat(jid)?.isGroup == true
        chats.removeAll { it.id == jid }
        messages.remove(jid)
        io.launch {
            db.messages().clearChat(jid)
            db.chats().delete(jid)
        }
        Notifier.cancel(appContext, jid)
        val conn = connection ?: return
        if (!group) io.launch {
            runCatching { conn.sendStanza(StanzaBuilder.buildPresence().ofType(Presence.Type.unsubscribed).to(JidCreate.bareFrom(jid)).build()) }
        }
    }

    fun setBlocked(jid: String, on: Boolean) {
        val conn = connection
        if (on && chat(jid)?.request == true) declineRequest(jid)
        io.launch { Blocked.set(conn, jid, on) }
    }

    /** Добавить в контакты того, с кем уже переписываемся. */
    fun addContact(jid: String) {
        val conn = connection ?: return toast("Нет подключения к серверу")
        io.launch { addToRoster(conn, jid) }
    }

    /** Убрать из контактов, а переписку оставить. Вместе с перепиской - [deleteChat]. */
    fun removeContact(jid: String) {
        val i = chats.indexOfFirst { it.id == jid }
        if (i >= 0) {
            chats[i] = chats[i].copy(isContact = false, contact = chats[i].contact.copy(online = false))
            saveChat(chats[i])
        }
        val conn = connection ?: return
        io.launch {
            runCatching {
                val roster = Roster.getInstanceFor(conn)
                roster.getEntry(JidCreate.bareFrom(jid))?.let { roster.removeEntry(it) }
            }.onFailure { Log.w(TAG, "remove contact failed", it) }
        }
    }

    /** Слушатели приглашений - до входа. */
    private fun setupGroups(conn: XMPPTCPConnection) {
        val mgr = MultiUserChatManager.getInstanceFor(conn)
        // обычные приглашения (через саму группу)
        mgr.addInvitationListener { _, muc, inviter, _, _, _, _ ->
            Log.i(TAG, "invited to ${muc.room} by $inviter")
            io.launch { joinInvited(conn, muc.room.toString(), inviter?.asBareJid()?.toString()) }
        }
        // прямые приглашения (XEP-0249) - так приглашает Conversations
        conn.addAsyncStanzaListener(
            { stanza ->
                val room = extAttr(stanza, "x", CONFERENCE_NS, "jid")
                val from = stanza.from?.asBareJid()?.toString()
                // «от самой группы» - копия обычного приглашения, его разобрали выше
                if (room != null && from != room.lowercase()) io.launch { joinInvited(conn, room.lowercase(), from) }
            },
            StanzaExtensionFilter("x", CONFERENCE_NS),
        )
        // группа не приняла сообщение - показываем причину (иначе оно молча «висит»)
        conn.addAsyncStanzaListener(
            { stanza ->
                val msg = stanza as? StanzaMessage ?: return@addAsyncStanzaListener
                val room = msg.from?.asBareJid()?.toString() ?: return@addAsyncStanzaListener
                if (!isGroup(room)) return@addAsyncStanzaListener
                val cond = msg.error?.condition
                Log.w(TAG, "group $room rejected message ${msg.stanzaId}: ${msg.error}")
                val why = when (cond) {
                    StanzaError.Condition.forbidden -> "у вас нет права писать в эту группу"
                    StanzaError.Condition.not_acceptable -> "вы не в группе, переподключаюсь"
                    StanzaError.Condition.not_allowed -> "группа не разрешает такие сообщения"
                    StanzaError.Condition.item_not_found -> "группа не найдена"
                    else -> cond?.toString() ?: "неизвестная ошибка"
                }
                // нас выкинуло из группы (например, после переподключения) - заходим заново и досылаем (один раз)
                val sid = msg.stanzaId
                if (cond == StanzaError.Condition.not_acceptable && sid != null && retriedGroupMessages.add(sid)) {
                    io.launch {
                        runCatching { mucOf(conn, room).leave() }
                        if (joinRoom(conn, room)) {
                            db.messages().byStanza(room, sid)?.takeIf { it.outgoing }?.let { own ->
                                db.messages().markPending(own.id)
                                onMain { updateInList(room, own.id) { it.copy(status = MessageStatus.SENDING) } }
                            }
                            flushPending(conn, groups = true)
                        } else {
                            toast("Группа не приняла сообщение: $why")
                        }
                    }
                } else {
                    toast("Группа не приняла сообщение: $why")
                }
            },
            { stanza -> stanza is StanzaMessage && stanza.type == StanzaMessage.Type.error },
        )
    }

    /** После входа: закладки (группы с других устройств) и вход во все группы. */
    private suspend fun startGroups(conn: XMPPTCPConnection) {
        val marks = try {
            fetchBookmarks(conn)
        } catch (e: Exception) {
            Log.w(TAG, "bookmarks fetch failed", e)
            emptyList()
        }
        for (b in marks) {
            if (!b.autojoin) continue
            b.nick?.takeIf { it.isNotBlank() }?.let { groupNicks.putIfAbsent(b.jid, it) }
            ensureGroupChat(b.jid, b.name)
        }
        for (room in groupIds.toList()) joinRoom(conn, room)
        flushPending(conn, groups = true)
    }

    /** Добавить группу в список чатов (или пометить существующий чат как группу). */
    private fun ensureGroupChat(room: String, name: String?) {
        groupIds.add(room)
        onMain {
            val i = chats.indexOfFirst { it.id == room }
            if (i >= 0) {
                val cur = chats[i]
                val newName = name?.takeIf { it.isNotBlank() } ?: cur.contact.name
                if (!cur.isGroup || cur.request || cur.contact.name != newName) {
                    chats[i] = cur.copy(isGroup = true, request = false, contact = cur.contact.copy(name = newName))
                    saveChat(chats[i])
                }
            } else {
                val c = Chat(
                    room, Contact(room, name?.takeIf { it.isNotBlank() } ?: room.substringBefore('@')), "",
                    sortKey = System.currentTimeMillis(), isGroup = true,
                )
                chats.add(0, c)
                saveChat(c)
            }
        }
    }

    private fun mucOf(conn: XMPPTCPConnection, room: String): MultiUserChat =
        MultiUserChatManager.getInstanceFor(conn).getMultiUserChat(JidCreate.entityBareFrom(room))

    private fun groupJoined(conn: XMPPTCPConnection, room: String): Boolean =
        room !in staleRooms && runCatching { mucOf(conn, room).isJoined }.getOrDefault(false)

    /**
     * После переподключения с новой сессией сервер нас в группах уже не числит, а Smack считает, что мы внутри.
     * Его автовход сначала ждёт ответа на «выход», не дожидается и сдаётся - группа молчит до перезапуска.
     * Поэтому сбрасываем его состояние сами и входим заново в [joinRoom].
     */
    private val staleRooms: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private fun forgetJoined(muc: MultiUserChat) {
        runCatching {
            MultiUserChat::class.java.getDeclaredMethod("userHasLeft").apply { isAccessible = true }.invoke(muc)
        }.onFailure {
            Log.w(TAG, "cannot reset group state, leaving instead", it)
            runCatching { muc.leave() }
        }
    }

    /** Войти в группу; история - с последнего нашего сообщения (дубли отсекаются). */
    private suspend fun joinRoom(conn: XMPPTCPConnection, room: String): Boolean {
        val muc = try {
            mucOf(conn, room)
        } catch (e: Exception) {
            return false
        }
        attachGroupListeners(room, muc)
        if (staleRooms.remove(room) && muc.isJoined) forgetJoined(muc)
        if (muc.isJoined) return true
        // с последнего входящего (минус запас) или с начала пропуска, который в прошлый раз не дочитали
        val last = db.messages().lastIncoming(room)?.timestamp ?: db.messages().lastForChat(room)?.timestamp
        var since = prefs.getString("gap_$room", null)?.toLongOrNull() ?: listOfNotNull(last, syncMark().takeIf { last != null }).minOrNull()?.minus(15 * 60 * 1000)
        val mam = roomArchive(muc)
        // группу могли создать на другом нашем устройстве: при первом входе тоже читаем архив, но без нерасшифрованного
        val first = since == null
        if (mam != null) {
            if (since == null) since = System.currentTimeMillis() - 30 * DAY_MS
            if (prefs.getString("roomFix_$room", null) == null) since = minOf(since, System.currentTimeMillis() - 30 * DAY_MS)
            prefs.edit().putString("gap_$room", since.toString()).apply()
        }
        var nick = myNick(room)
        repeat(3) {
            try {
                val b = muc.getEnterConfigurationBuilder(Resourcepart.from(nick))
                if (mam != null) b.requestNoHistory() else if (since != null) b.requestHistorySince(Date(since)) else b.requestMaxStanzasHistory(50)
                muc.join(b.build())
                groupNicks[room] = nick
                publishMembers(room, muc)
                loadAffiliates(room, muc)
                io.launch { loadGroupAvatar(conn, room) }
                if (mam != null && since != null) io.launch { syncRoom(conn, room, muc, mam, since, first) }
                return true
            } catch (e: XMPPException.XMPPErrorException) {
                if (e.stanzaError?.condition == StanzaError.Condition.conflict) {
                    nick += "_" // ник занят - пробуем другой
                } else {
                    Log.w(TAG, "join $room failed", e)
                    return false
                }
            } catch (e: Exception) {
                Log.w(TAG, "join $room failed", e)
                return false
            }
        }
        return false
    }

    private fun attachGroupListeners(room: String, muc: MultiUserChat) {
        synchronized(mucWithListeners) { if (!mucWithListeners.add(muc)) return }
        muc.addMessageListener { msg -> onGroupMessage(room, muc, msg) }
        muc.addParticipantListener { publishMembers(room, muc) }
    }

    private fun onGroupMessage(room: String, muc: MultiUserChat, msg: StanzaMessage, decrypted: String? = null) {
        if (msg.type == StanzaMessage.Type.error) return
        val omemo = Omemo.hasOmemo(msg)
        // реакции, «прочитано», «печатает» и тема - другими слушателями
        if (msg.body == null && decrypted == null && !omemo) return
        val nick = msg.from?.resourceOrNull?.toString()
        val mine = nick != null && nick == muc.nickname?.toString()
        val delay = DelayInformation.from(msg)
        val ts = arrivals.of(msg)
        io.launch {
            val sid = msg.stanzaId
            if (mine && sid != null) {
                // сервер вернул наше же сообщение - значит, группа его получила
                val own = db.messages().byStanza(room, sid)
                if (own != null) {
                    raiseStatus(room, own.id, MessageStatus.DELIVERED)
                    return@launch
                }
            }
            val xml = msg.toXML().toString()
            val serverId = Regex("""<stanza-id\b[^>]*\bid=['"]([^'"]+)['"]""").find(xml)?.groupValues?.get(1)
            var text = decrypted
            if (text == null && omemo) {
                if ((msg.stanzaId ?: serverId)?.let { db.messages().countStanza(room, it) > 0 } == true) return@launch
                // участник сейчас в группе - сообщение расшифрует Smack и вернёт сюда же (decrypted)
                val occupant = runCatching { muc.getOccupant(msg.from.asEntityFullJidIfPossible()) }.getOrNull()
                if (Omemo.ready && occupant?.jid != null) return@launch
                // его нет (история) - ищем настоящий адрес: в самом сообщении или в списке участников
                val real = Regex("""<item\b[^>]*\bjid=['"]([^'"/]+)""").find(xml)?.groupValues?.get(1)
                    ?: groupAffiliates[room]?.firstOrNull { it.nick == nick }?.jid
                    ?: if (mine) myJid else null
                text = real?.let { Omemo.decrypt(it, msg) } ?: UNDECRYPTED
            }
            handleChatMessage(
                room, msg, outgoing = mine, ts = ts, fallbackId = serverId,
                decrypted = text, sender = nick, notify = delay == null,
            )
        }
    }

    /** Кто сейчас в группе + известные участники без сети. */
    private fun publishMembers(room: String, muc: MultiUserChat) {
        val online = runCatching {
            muc.occupants.mapNotNull { occ ->
                val o = muc.getOccupant(occ) ?: return@mapNotNull null
                GroupMember(
                    nick = occ.resourcepart.toString(),
                    jid = o.jid?.asBareJid()?.toString(),
                    online = true,
                    affiliation = o.affiliation?.name ?: "none",
                )
            }
        }.getOrDefault(emptyList())
        val onlineJids = online.mapNotNull { it.jid }.toSet()
        val onlineNicks = online.map { it.nick }.toSet()
        val offline = groupAffiliates[room].orEmpty().filter { a ->
            (a.jid == null || a.jid !in onlineJids) && a.nick !in onlineNicks
        }
        val rank = mapOf("owner" to 0, "admin" to 1, "member" to 2)
        val all = (online + offline).sortedWith(
            compareByDescending<GroupMember> { it.online }
                .thenBy { rank[it.affiliation] ?: 3 }
                .thenBy { it.nick.lowercase() },
        )
        onMain { groupMembers[room] = all }
    }

    /** Списки владельцев/админов/членов (доступны не всем - ошибки молча пропускаем). */
    private fun loadAffiliates(room: String, muc: MultiUserChat) {
        io.launch {
            val out = ArrayList<GroupMember>()
            fun add(list: List<org.jivesoftware.smackx.muc.Affiliate>, aff: String) {
                for (a in list) {
                    val jid = a.jid?.asBareJid()?.toString()
                    out.add(GroupMember(a.nick?.toString() ?: jid?.substringBefore('@') ?: continue, jid, false, aff))
                }
            }
            runCatching { add(muc.owners, "owner") }
            runCatching { add(muc.admins, "admin") }
            runCatching { add(muc.members, "member") }
            if (out.isNotEmpty()) {
                groupAffiliates[room] = out.distinctBy { it.jid ?: it.nick }
                publishMembers(room, muc)
            }
        }
    }

    /** Экран группы открыт - освежить участников и фото группы. */
    fun refreshGroup(room: String) {
        val conn = connection ?: return
        io.launch {
            runCatching {
                val muc = mucOf(conn, room)
                if (muc.isJoined) {
                    publishMembers(room, muc)
                    loadAffiliates(room, muc)
                }
            }
            loadGroupAvatar(conn, room)
        }
    }

    /** Фото группы: vCard самой группы (vcard-temp), как у Conversations и Gajim. */
    private fun loadGroupAvatar(conn: XMPPTCPConnection, room: String) {
        try {
            val resp = conn.createStanzaCollectorAndSend(VCardIq("", JidCreate.entityBareFrom(room), IQ.Type.get))
                .nextResultOrThrow<IQ>()
            val b64 = Regex("""<BINVAL>([^<]+)</BINVAL>""").find(resp.toXML().toString())?.groupValues?.get(1)
                ?.replace(Regex("""\s"""), "")
            if (b64.isNullOrEmpty()) return
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val f = avatarFile(sha1Hex(bytes))
            if (!f.exists()) {
                f.parentFile?.mkdirs()
                f.writeBytes(bytes)
            }
            onMain { setAvatar(room, f.absolutePath) }
        } catch (e: Exception) {
            Log.d(TAG, "group avatar unavailable for $room: ${e.message}")
        }
    }

    /** Поставить фото группы (может владелец или админ). */
    fun setGroupAvatar(room: String, source: Uri) {
        io.launch {
            val conn = connection?.takeIf { it.isAuthenticated }
            if (conn == null) {
                toast("Нет подключения к серверу")
                return@launch
            }
            try {
                val full = decodeScaled(source)
                val side = minOf(full.width, full.height)
                val cropped = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
                val square = Bitmap.createScaledBitmap(cropped, AVATAR_SIZE, AVATAR_SIZE, true)
                val bytes = ByteArrayOutputStream().also { square.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                conn.createStanzaCollectorAndSend(
                    VCardIq(
                        "<PHOTO><TYPE>image/jpeg</TYPE><BINVAL>$b64</BINVAL></PHOTO>",
                        JidCreate.entityBareFrom(room),
                        IQ.Type.set,
                    ),
                ).nextResultOrThrow<IQ>()
                val f = avatarFile(sha1Hex(bytes))
                f.parentFile?.mkdirs()
                f.writeBytes(bytes)
                onMain { setAvatar(room, f.absolutePath) }
                toast("Фото группы обновлено")
            } catch (e: XMPPException.XMPPErrorException) {
                Log.w(TAG, "group avatar set failed", e)
                toast(
                    if (e.stanzaError?.condition == StanzaError.Condition.forbidden ||
                        e.stanzaError?.condition == StanzaError.Condition.not_allowed
                    ) "Сменить фото группы может только владелец или админ" else "Не удалось обновить фото группы",
                )
            } catch (e: Exception) {
                Log.w(TAG, "group avatar set failed", e)
                toast("Не удалось обновить фото группы")
            }
        }
    }

    /** Создать группу: закрытая (только участники), постоянная; участники видят адреса друг друга. */
    suspend fun createGroup(name: String, members: List<String>): Result<String> = withContext(Dispatchers.IO) {
        val conn = connection?.takeIf { it.isAuthenticated }
            ?: return@withContext Result.failure(Exception("Нет подключения к серверу"))
        val mgr = MultiUserChatManager.getInstanceFor(conn)
        val service = try {
            mgr.mucServiceDomains.firstOrNull()
        } catch (e: Exception) {
            null
        } ?: return@withContext Result.failure(Exception("Ваш сервер не поддерживает групповые чаты"))
        val roomJid = JidCreate.entityBareFrom(groupLocalpart(name) + "@" + service)
        val room = roomJid.toString()
        val nick = defaultNick()
        try {
            groupNicks[room] = nick
            ensureGroupChat(room, name)
            val muc = mgr.getMultiUserChat(roomJid)
            attachGroupListeners(room, muc)
            muc.create(Resourcepart.from(nick))
            val form = muc.configurationForm.fillableForm
            fun answer(field: String, value: Any) {
                runCatching {
                    when (value) {
                        is Boolean -> form.setAnswer(field, value)
                        else -> form.setAnswer(field, value.toString())
                    }
                }
            }
            answer("muc#roomconfig_roomname", name)
            answer("muc#roomconfig_persistentroom", true)
            answer("muc#roomconfig_membersonly", true)
            answer("muc#roomconfig_publicroom", false)
            answer("muc#roomconfig_whois", "anyone")
            muc.sendConfigurationForm(form)
            inviteMembers(conn, muc, members, name)
            runCatching { publishBookmark(conn, room, name, nick) }.onFailure { Log.w(TAG, "bookmark failed", it) }
            publishMembers(room, muc)
            loadAffiliates(room, muc)
            Result.success(room)
        } catch (e: Exception) {
            Log.w(TAG, "create group failed", e)
            groupIds.remove(room)
            onMain { chats.removeAll { it.id == room } }
            db.chats().delete(room)
            Result.failure(Exception("Не удалось создать группу: " + (e.message ?: e.javaClass.simpleName)))
        }
    }

    /** Вступить в существующую группу по адресу (room@conference.server). */
    suspend fun joinGroupByAddress(address: String): Result<String> = withContext(Dispatchers.IO) {
        val conn = connection?.takeIf { it.isAuthenticated }
            ?: return@withContext Result.failure(Exception("Нет подключения к серверу"))
        val roomJid = try {
            JidCreate.entityBareFrom(address.trim().removePrefix("xmpp:").substringBefore('?').lowercase())
        } catch (e: Exception) {
            return@withContext Result.failure(Exception("Некорректный адрес. Пример: chat@conference.jabber.de"))
        }
        val room = roomJid.toString()
        val name = try {
            MultiUserChatManager.getInstanceFor(conn).getRoomInfo(roomJid).name?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            return@withContext Result.failure(Exception("Группа не найдена"))
        }
        val existed = isGroup(room)
        ensureGroupChat(room, name)
        if (!joinRoom(conn, room)) {
            if (!existed) {
                groupIds.remove(room)
                onMain { chats.removeAll { it.id == room } }
                db.chats().delete(room)
            }
            return@withContext Result.failure(Exception("Не удалось войти: группа закрытая, нужно приглашение"))
        }
        runCatching { publishBookmark(conn, room, name ?: roomJid.localpart.toString(), myNick(room)) }
        Result.success(room)
    }

    private suspend fun joinInvited(conn: XMPPTCPConnection, room: String, inviter: String?, accepted: Boolean = false) {
        if (isGroup(room) && groupJoined(conn, room)) return
        if (inviter != null && inviter in Blocked) return
        // к своим заходим сразу, а приглашение от незнакомого ждёт решения
        if (!accepted && inviter != myJid && inviter?.let { chat(it) }?.request != false) {
            // приглашение могло прийти раньше чёрного списка
            repeat(40) { if (!Blocked.synced) delay(250) }
            if (chat(room) != null || inviter != null && inviter in Blocked) return
            val who = inviter?.takeIf { it != room }
            val text = if (who != null) com.yarthorn.messenger.ui.i18n.t("Вас приглашает %s", who) else com.yarthorn.messenger.ui.i18n.t("Приглашение в группу")
            // одно приглашение приходит в двух видах сразу
            storeLock.withLock {
                if (db.messages().forChat(room).isNotEmpty()) return
                db.messages().upsert(Message(idGen.incrementAndGet(), text, System.currentTimeMillis(), outgoing = false).toEntity(room))
            }
            onMain { if (chat(room) == null) addRequest(Chat(room, Contact(room, room.substringBefore('@')), text, sortKey = System.currentTimeMillis(), isGroup = true, request = true, isContact = false)) }
            return
        }
        val name = runCatching {
            MultiUserChatManager.getInstanceFor(conn).getRoomInfo(JidCreate.entityBareFrom(room)).name
        }.getOrNull()?.takeIf { it.isNotBlank() }
        ensureGroupChat(room, name)
        if (joinRoom(conn, room)) {
            runCatching { publishBookmark(conn, room, name ?: room.substringBefore('@'), myNick(room)) }
            val who = inviter?.let { j -> chat(j)?.contact?.name ?: j.substringBefore('@') }
            toast("Вас добавили в группу «${name ?: room.substringBefore('@')}»" + (who?.let { " ($it)" } ?: ""))
        }
    }

    /** Пригласить людей в группу. */
    fun inviteToGroup(room: String, jids: List<String>) {
        val conn = connection ?: return
        io.launch {
            try {
                val muc = mucOf(conn, room)
                inviteMembers(conn, muc, jids, chat(room)?.contact?.name ?: "")
                loadAffiliates(room, muc)
                toast(if (jids.size == 1) "Приглашение отправлено" else "Приглашения отправлены")
            } catch (e: Exception) {
                toast("Не удалось пригласить: " + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    private fun inviteMembers(conn: XMPPTCPConnection, muc: MultiUserChat, jids: List<String>, reason: String) {
        val bare = jids.mapNotNull { runCatching { JidCreate.entityBareFrom(it) }.getOrNull() }
        if (bare.isEmpty()) return
        // в закрытую группу пускают только участников - сначала даём членство
        runCatching { muc.grantMembership(bare) }.onFailure { Log.w(TAG, "grant membership failed", it) }
        for (j in bare) {
            runCatching { muc.invite(j, reason) }.onFailure { Log.w(TAG, "invite failed", it) }
            // прямое приглашение (XEP-0249) - его надёжно понимает Conversations
            runCatching {
                conn.sendStanza(
                    StanzaBuilder.buildMessage()
                        .to(j)
                        .addExtension(
                            StandardExtensionElement.builder("x", CONFERENCE_NS)
                                .addAttribute("jid", muc.room.toString())
                                .addAttribute("reason", reason)
                                .build(),
                        )
                        .build(),
                )
            }
        }
    }

    /** Покинуть группу: выйти, убрать закладку и историю у нас. */
    fun leaveGroup(room: String) {
        chats.removeAll { it.id == room }
        messages.remove(room)
        groupMembers.remove(room)
        groupIds.remove(room)
        val conn = connection
        io.launch {
            db.messages().clearChat(room)
            db.chats().delete(room)
            if (conn != null) {
                runCatching { mucOf(conn, room).leave() }
                runCatching { retractBookmark(conn, room) }
            }
        }
    }

    private fun groupLocalpart(name: String): String {
        val slug = name.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(20).ifEmpty { "group" }
        val alphabet = "abcdefghijklmnopqrstuvwxyz0123456789"
        val rnd = java.security.SecureRandom()
        return slug + "-" + (1..6).map { alphabet[rnd.nextInt(alphabet.length)] }.joinToString("")
    }

    // ----- закладки XEP-0402: список групп виден и в Conversations, и на других устройствах

    private fun fetchBookmarks(conn: XMPPTCPConnection): List<Bookmark> {
        val iq = PubSubIq("<items node='$BOOKMARKS_NS'/>", null, IQ.Type.get)
        val xml = conn.createStanzaCollectorAndSend(iq).nextResultOrThrow<IQ>().toXML().toString()
        return Regex("""<item\b[^>]*\bid=['"]([^'"]+)['"][^>]*>(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .mapNotNull { m ->
                val body = m.groupValues[2]
                if (!body.contains("conference")) return@mapNotNull null
                val conf = Regex("""<conference\b[^>]*>""").find(body)?.value ?: body
                Bookmark(
                    jid = xmlUnescape(m.groupValues[1]).lowercase(),
                    name = Regex("""\bname=['"]([^'"]*)['"]""").find(conf)?.groupValues?.get(1)?.let(::xmlUnescape),
                    nick = Regex("""<nick>([^<]*)</nick>""").find(body)?.groupValues?.get(1)?.let(::xmlUnescape),
                    autojoin = Regex("""\bautojoin=['"](true|1)['"]""").containsMatchIn(conf),
                )
            }
            .toList()
    }

    private fun publishBookmark(conn: XMPPTCPConnection, room: String, name: String, nick: String) {
        val inner = "<publish node='$BOOKMARKS_NS'><item id='${xmlEscape(room)}'>" +
            "<conference xmlns='$BOOKMARKS_NS' name='${xmlEscape(name)}' autojoin='true'>" +
            "<nick>${xmlEscape(nick)}</nick></conference></item></publish>" +
            "<publish-options><x xmlns='jabber:x:data' type='submit'>" +
            "<field var='FORM_TYPE' type='hidden'><value>http://jabber.org/protocol/pubsub#publish-options</value></field>" +
            "<field var='pubsub#persist_items'><value>true</value></field>" +
            "<field var='pubsub#max_items'><value>max</value></field>" +
            "<field var='pubsub#send_last_published_item'><value>never</value></field>" +
            "<field var='pubsub#access_model'><value>whitelist</value></field>" +
            "</x></publish-options>"
        pubsubSet(conn, inner)
    }

    private fun retractBookmark(conn: XMPPTCPConnection, room: String) {
        pubsubSet(conn, "<retract node='$BOOKMARKS_NS' notify='true'><item id='${xmlEscape(room)}'/></retract>")
    }

    // ============================================== своя резервная копия (.xgb)

    private const val XGB_MAGIC = "XGB1"

    /** Идёт создание копии: текст прогресса. */
    var backupProgress by mutableStateOf<String?>(null)
        private set

    private fun xgbKey(password: String, salt: ByteArray): javax.crypto.spec.SecretKeySpec {
        val spec = javax.crypto.spec.PBEKeySpec(password.toCharArray(), salt, 120_000, 256)
        val key = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return javax.crypto.spec.SecretKeySpec(key, "AES")
    }

    /** Это наша копия? (первые байты «XGB1») */
    private fun isXgb(uri: Uri): Boolean = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { i ->
            val b = ByteArray(4)
            i.read(b) == 4 && String(b, Charsets.US_ASCII) == XGB_MAGIC
        } ?: false
    }.getOrDefault(false)

    /**
     * Сохранить всё в файл [uri]: переписку, чаты, настройки, ключи OMEMO, стикеры, обои, аватарки
     * и (если [withFiles]) скачанные файлы. Шифруется паролем [password] (AES-256-GCM).
     */
    fun exportBackup(uri: Uri, password: String, withFiles: Boolean) {
        if (backupProgress != null) return
        backupProgress = "Готовлю копию…"
        val jid = myJid
        val pass = prefs.getString("password", null).orEmpty()
        val name = myName
        val avatar = myAvatar
        io.launch {
            try {
                val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
                val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, xgbKey(password, salt), javax.crypto.spec.GCMParameterSpec(128, iv))
                val out = appContext.contentResolver.openOutputStream(uri, "w") ?: throw IOException("не удалось открыть файл")
                out.use { raw ->
                    val d = java.io.DataOutputStream(raw)
                    d.write(XGB_MAGIC.toByteArray(Charsets.US_ASCII))
                    d.writeUTF(jid)
                    d.writeLong(System.currentTimeMillis())
                    d.write(salt)
                    d.write(iv)
                    d.flush()
                    val zip = java.util.zip.ZipOutputStream(javax.crypto.CipherOutputStream(raw, cipher).buffered(64 * 1024))
                    zip.use { z ->
                        fun entry(path: String, write: (java.io.OutputStream) -> Unit) {
                            z.putNextEntry(java.util.zip.ZipEntry(path))
                            write(z)
                            z.closeEntry()
                        }
                        entry("account.json") { os ->
                            os.write(
                                org.json.JSONObject()
                                    .put("jid", jid).put("password", pass).put("name", name)
                                    .put("avatar", avatar?.let { File(it).relativeToOrNull(appContext.filesDir)?.path })
                                    .toString().toByteArray(),
                            )
                        }
                        entry("settings.json") { os ->
                            val sp = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
                            val o = org.json.JSONObject()
                            sp.all.forEach { (k, v) ->
                                val typed = org.json.JSONObject().put(
                                    "t",
                                    when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; else -> "s" },
                                ).put("v", v)
                                o.put(k, typed)
                            }
                            os.write(o.toString().toByteArray())
                        }
                        // файлы приложения (ключи OMEMO, стикеры, обои, аватарки, отложенные…)
                        val base = appContext.filesDir
                        base.walkTopDown().filter { it.isFile }.forEach { f ->
                            val rel = f.relativeTo(base).invariantSeparatorsPath
                            if (!withFiles && rel.startsWith("attachments/")) return@forEach
                            if (rel == "restore.bin" || rel.startsWith("restore")) return@forEach
                            entry("files/$rel") { os -> f.inputStream().use { it.copyTo(os) } }
                        }
                        onMain { backupProgress = "Сохраняю переписку…" }
                        entry("data.json") { os ->
                            val w = android.util.JsonWriter(java.io.OutputStreamWriter(os, Charsets.UTF_8))
                            w.beginObject()
                            w.name("chats").beginArray()
                            kotlinx.coroutines.runBlocking { db.chats().all() }.forEach { c ->
                                w.beginObject()
                                w.name("jid").value(c.jid).name("name").value(c.name).name("unread").value(c.unread.toLong())
                                w.name("avatarHash").value(c.avatarHash).name("omemo").value(c.omemo).name("pinned").value(c.pinned)
                                w.name("muted").value(c.muted).name("archived").value(c.archived).name("draft").value(c.draft)
                                w.name("isGroup").value(c.isGroup).name("nick").value(c.nick)
                                w.endObject()
                            }
                            w.endArray()
                            w.name("messages").beginArray()
                            db.messages().allNow().forEach { m ->
                                w.beginObject()
                                w.name("id").value(m.id).name("chat").value(m.chatJid).name("body").value(m.body)
                                w.name("ts").value(m.timestamp).name("out").value(m.outgoing).name("status").value(m.status.toLong())
                                w.name("sid").value(m.stanzaId).name("replyText").value(m.replyText)
                                m.replyOutgoing?.let { w.name("replyOut").value(it) }
                                w.name("edited").value(m.edited).name("deleted").value(m.deleted).name("pinned").value(m.pinned)
                                w.name("fileUrl").value(m.fileUrl).name("fileName").value(m.fileName)
                                m.fileSize?.let { w.name("fileSize").value(it) }
                                w.name("fileMime").value(m.fileMime).name("localPath").value(m.localPath)
                                m.duration?.let { w.name("duration").value(it) }
                                w.name("enc").value(m.encrypted).name("call").value(m.isCall)
                                w.name("reactions").value(m.reactions).name("sender").value(m.sender).name("replyId").value(m.replyId)
                                w.endObject()
                            }
                            w.endArray()
                            w.endObject()
                            w.flush()
                        }
                    }
                }
                onMain { backupProgress = null }
                toast("Резервная копия сохранена")
            } catch (e: Exception) {
                Log.w(TAG, "backup failed", e)
                onMain { backupProgress = null }
                toast("Не удалось сохранить копию: " + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    /**
     * Копия в формате Conversations (.ceb): переписка, группы и ключи OMEMO - чтобы вернуться на Conversations.
     * Зашифрована паролем от аккаунта: другого Conversations не примет.
     */
    fun exportToConversations(uri: Uri) {
        if (backupProgress != null) return
        backupProgress = "Готовлю копию…"
        val jid = myJid
        val pass = prefs.getString("password", null).orEmpty()
        io.launch {
            try {
                if (jid.isEmpty() || pass.isEmpty()) throw IOException("нет данных аккаунта")
                val chatRows = db.chats().all()
                val messageRows = db.messages().allNow()
                val contacts = chatRows.filter { !it.isGroup }.map { it.jid }.toSet()
                val keys = runCatching { Omemo.exportConversationsKeys(appContext, jid, contacts) }
                    .onFailure { Log.w(TAG, "OMEMO export failed", it) }
                    .getOrNull()
                onMain { backupProgress = "Сохраняю переписку…" }
                val out = appContext.contentResolver.openOutputStream(uri, "w") ?: throw IOException("не удалось открыть файл")
                val n = out.use { ConversationsExport.write(it, jid, pass, chatRows, messageRows, keys) }
                Log.i(TAG, "conversations export: $n messages, ${keys?.sessions?.size ?: -1} sessions")
                onMain { backupProgress = null }
                val note = if (keys != null) "Ключи OMEMO в копии. После переноса выйдите из аккаунта в Yarthorn"
                else "Ключи OMEMO сохранить не удалось, в Conversations будет новое устройство"
                toast("Копия для Conversations сохранена. Сообщений: $n" + "\n" + note)
            } catch (e: Exception) {
                Log.w(TAG, "conversations export failed", e)
                onMain { backupProgress = null }
                toast("Не удалось сохранить копию: " + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    /** Восстановить из нашей копии (на экране входа). */
    private suspend fun restoreXgb(uri: Uri, password: String) {
        val tmp = File(appContext.cacheDir, "restore.zip")
        try {
            appContext.contentResolver.openInputStream(uri)!!.buffered(64 * 1024).use { input ->
                val d = java.io.DataInputStream(input)
                val magic = ByteArray(4).also { d.readFully(it) }
                if (String(magic, Charsets.US_ASCII) != XGB_MAGIC) throw ConversationsBackup.NotBackupException()
                d.readUTF()
                d.readLong()
                val salt = ByteArray(16).also { d.readFully(it) }
                val iv = ByteArray(12).also { d.readFully(it) }
                val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(javax.crypto.Cipher.DECRYPT_MODE, xgbKey(password, salt), javax.crypto.spec.GCMParameterSpec(128, iv))
                tmp.outputStream().buffered().use { os ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = d.read(buf)
                        if (n < 0) break
                        cipher.update(buf, 0, n)?.let { os.write(it) }
                    }
                    try {
                        os.write(cipher.doFinal())
                    } catch (e: javax.crypto.AEADBadTagException) {
                        throw ConversationsBackup.WrongPasswordException()
                    }
                }
            }
            onMain { restoreProgress = "Восстанавливаю…" }
            db.messages().clear()
            db.chats().clear()
            messages.clear()
            var account: org.json.JSONObject? = null
            var total = 0
            val base = appContext.filesDir.canonicalFile
            java.util.zip.ZipInputStream(tmp.inputStream().buffered(64 * 1024)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    when {
                        e.name == "account.json" -> account = org.json.JSONObject(String(z.readBytes()))
                        e.name == "settings.json" -> {
                            val o = org.json.JSONObject(String(z.readBytes()))
                            val ed = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear()
                            o.keys().forEach { k ->
                                val t = o.getJSONObject(k)
                                when (t.getString("t")) {
                                    "b" -> ed.putBoolean(k, t.getBoolean("v"))
                                    "i" -> ed.putInt(k, t.getInt("v"))
                                    "l" -> ed.putLong(k, t.getLong("v"))
                                    "f" -> ed.putFloat(k, t.getDouble("v").toFloat())
                                    else -> ed.putString(k, t.getString("v"))
                                }
                            }
                            ed.commit()
                        }
                        e.name.startsWith("files/") && !e.isDirectory -> {
                            val f = File(base, e.name.removePrefix("files/")).canonicalFile
                            // защита: файл должен лежать внутри папки приложения
                            if (f.path.startsWith(base.path + File.separator)) {
                                f.parentFile?.mkdirs()
                                f.outputStream().use { z.copyTo(it) }
                            }
                        }
                        e.name == "data.json" -> {
                            val r = android.util.JsonReader(java.io.InputStreamReader(z, Charsets.UTF_8))
                            r.beginObject()
                            while (r.hasNext()) {
                                when (r.nextName()) {
                                    "chats" -> {
                                        r.beginArray()
                                        while (r.hasNext()) {
                                            val o = readJsonObject(r)
                                            db.chats().upsert(
                                                ChatEntity(
                                                    o.optString("jid"), o.optString("name"), o.optInt("unread"),
                                                    avatarHash = o.optStr("avatarHash"),
                                                    omemo = o.optBoolean("omemo", true),
                                                    pinned = o.optBoolean("pinned"),
                                                    muted = o.optBoolean("muted"),
                                                    archived = o.optBoolean("archived"),
                                                    draft = o.optStr("draft"),
                                                    isGroup = o.optBoolean("isGroup"),
                                                    nick = o.optStr("nick"),
                                                ),
                                            )
                                        }
                                        r.endArray()
                                    }
                                    "messages" -> {
                                        r.beginArray()
                                        val batch = ArrayList<MessageEntity>(500)
                                        while (r.hasNext()) {
                                            val o = readJsonObject(r)
                                            batch.add(
                                                MessageEntity(
                                                    o.getLong("id"), o.getString("chat"), o.optString("body"), o.getLong("ts"),
                                                    o.optBoolean("out"), o.optInt("status"), o.optStr("sid"),
                                                    replyText = o.optStr("replyText"),
                                                    replyOutgoing = if (o.has("replyOut")) o.getBoolean("replyOut") else null,
                                                    edited = o.optBoolean("edited"),
                                                    deleted = o.optBoolean("deleted"),
                                                    pinned = o.optBoolean("pinned"),
                                                    fileUrl = o.optStr("fileUrl"),
                                                    fileName = o.optStr("fileName"),
                                                    fileSize = if (o.has("fileSize")) o.getLong("fileSize") else null,
                                                    fileMime = o.optStr("fileMime"),
                                                    localPath = o.optStr("localPath")?.let(::ownPath),
                                                    duration = if (o.has("duration")) o.getLong("duration") else null,
                                                    encrypted = o.optBoolean("enc"),
                                                    isCall = o.optBoolean("call"),
                                                    reactions = o.optStr("reactions"),
                                                    sender = o.optStr("sender"),
                                                    replyId = o.optStr("replyId"),
                                                ),
                                            )
                                            total++
                                            if (batch.size >= 500) {
                                                db.messages().insertAllNow(batch.toList())
                                                batch.clear()
                                                val t = total
                                                onMain { restoreProgress = "Восстановлено сообщений: $t" }
                                            }
                                        }
                                        if (batch.isNotEmpty()) db.messages().insertAllNow(batch.toList())
                                        r.endArray()
                                    }
                                    else -> r.skipValue()
                                }
                            }
                            r.endObject()
                        }
                    }
                    z.closeEntry()
                }
            }
            val acc = account ?: throw ConversationsBackup.NotBackupException()
            val jid = acc.getString("jid")
            val pass = acc.optString("password").ifEmpty { password }
            val name = acc.optString("name").ifEmpty { jid.substringBefore('@') }
            val avatar = acc.optStr("avatar")?.let { File(appContext.filesDir, it) }?.takeIf { it.exists() }?.absolutePath
            val restored = loadChatsFromDb()
            val count = total
            onMain {
                AppSettings.reload(appContext)
                Stickers.init(appContext)
                loadScheduled()
                chats.clear()
                chats.addAll(restored)
                restoreProgress = null
                myJid = jid
                myName = name
                myAvatar = avatar
                prefs.edit().putString("myName", name).apply()
                if (avatar != null) prefs.edit().putString("myAvatar", avatar).apply()
                toast("Восстановлено сообщений: $count")
                start(jid, pass, firstLogin = true)
            }
        } finally {
            tmp.delete()
        }
    }

    /** Копия могла быть сделана в приложении с другим именем пакета: путь к файлу внутри него ведём в нашу папку. */
    private fun ownPath(p: String): String =
        if (p.startsWith("/data/") && p.contains("/files/")) File(appContext.filesDir, p.substringAfter("/files/")).absolutePath else p

    private fun org.json.JSONObject.optStr(k: String): String? = if (isNull(k)) null else optString(k).takeIf { has(k) }

    /** Прочитать объект из потока JSON в JSONObject (только простые значения). */
    private fun readJsonObject(r: android.util.JsonReader): org.json.JSONObject {
        val o = org.json.JSONObject()
        r.beginObject()
        while (r.hasNext()) {
            val k = r.nextName()
            when (r.peek()) {
                android.util.JsonToken.NULL -> { r.nextNull(); o.put(k, org.json.JSONObject.NULL) }
                android.util.JsonToken.BOOLEAN -> o.put(k, r.nextBoolean())
                android.util.JsonToken.NUMBER -> {
                    val s = r.nextString()
                    o.put(k, s.toLongOrNull() ?: s.toDoubleOrNull() ?: s)
                }
                android.util.JsonToken.STRING -> o.put(k, r.nextString())
                else -> r.skipValue()
            }
        }
        r.endObject()
        return o
    }

    // ============================================== резервная копия Conversations

    /** Идёт восстановление: текст прогресса (null - не идёт). */
    var restoreProgress by mutableStateOf<String?>(null)
        private set

    /** Прочитать заголовок файла .ceb: чей аккаунт и когда сделана копия. */
    suspend fun readBackupHeader(uri: Uri): ConversationsBackup.Header = withContext(Dispatchers.IO) {
        if (isXgb(uri)) {
            // наша копия: «XGB1», JID и время - открытым текстом, остальное зашифровано
            return@withContext appContext.contentResolver.openInputStream(uri)!!.use { i ->
                val d = java.io.DataInputStream(i)
                d.readFully(ByteArray(4))
                ConversationsBackup.Header(-1, "Yarthorn", d.readUTF(), d.readLong(), ByteArray(0), ByteArray(0))
            }
        }
        appContext.contentResolver.openInputStream(uri)?.use { ConversationsBackup.readHeader(it) }
            ?: throw ConversationsBackup.NotBackupException()
    }

    /**
     * Восстановить переписку из резервной копии Conversations и войти в аккаунт.
     * Пароль копии - пароль от аккаунта на момент её создания.
     */
    fun restoreFromBackup(uri: Uri, password: String) {
        if (restoreProgress != null) return
        lastError = null
        restoreProgress = "Расшифровываю копию…"
        io.launch {
            if (isXgb(uri)) {
                try {
                    restoreXgb(uri, password)
                } catch (e: ConversationsBackup.WrongPasswordException) {
                    onMain { restoreProgress = null; lastError = "Неверный пароль от резервной копии" }
                } catch (e: Exception) {
                    Log.w(TAG, "restore failed", e)
                    onMain { restoreProgress = null; lastError = "Не удалось восстановить: ${e.message ?: e.javaClass.simpleName}" }
                }
                return@launch
            }
            val tmp = File(appContext.cacheDir, "restore.bin")
            try {
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: throw ConversationsBackup.NotBackupException()
                val header = input.buffered(64 * 1024).use { bis ->
                    ConversationsBackup.readHeader(bis).also { ConversationsBackup.decrypt(bis, it, password, tmp) }
                }
                val jid = header.jid.lowercase()
                onMain { restoreProgress = "Восстанавливаю переписку…" }

                db.messages().clear()
                db.chats().clear()
                messages.clear()

                class Conv(val jid: String, val name: String?, val archived: Boolean, val group: Boolean) {
                    var unread = 0
                    var count = 0
                }
                val convs = HashMap<String, Conv>()
                var accountPassword: String? = null
                // ключи OMEMO из Conversations
                var omemoDeviceId: Int? = null
                var ownIdentity: String? = null
                val preKeys = ArrayList<Pair<Int, String>>()
                val signedPreKeys = ArrayList<Pair<Int, String>>()
                val omemoSessions = ArrayList<Triple<String, Int, String>>()
                val batch = ArrayList<MessageEntity>(500)
                var total = 0
                var lastShown = 0L

                fun flush() {
                    if (batch.isEmpty()) return
                    db.messages().insertAllNow(batch.toList())
                    batch.clear()
                }

                ConversationsBackup.readRows(tmp) { table, v ->
                    when (table.lowercase()) {
                        "accounts" -> {
                            val user = v.str("username")
                            val server = v.str("server")
                            if (user != null && server != null && "$user@$server".equals(jid, true)) {
                                accountPassword = v.str("password")?.takeIf { it.isNotEmpty() }
                                // номер устройства OMEMO лежит в JSON-колонке keys
                                omemoDeviceId = runCatching {
                                    val keys = org.json.JSONObject(v.str("keys").orEmpty())
                                    keys.optString("axolotl_reg_id").ifEmpty { keys.optString("axolotl_device_id") }.toIntOrNull()
                                }.getOrNull()
                            }
                        }
                        "prekeys" -> {
                            val id = v.long("id")?.toInt() ?: return@readRows
                            preKeys.add(id to (v.str("key") ?: return@readRows))
                        }
                        "signed_prekeys" -> {
                            val id = v.long("id")?.toInt() ?: return@readRows
                            signedPreKeys.add(id to (v.str("key") ?: return@readRows))
                        }
                        "sessions" -> {
                            val name = v.str("name")?.lowercase() ?: return@readRows
                            val device = v.long("device_id")?.toInt() ?: return@readRows
                            omemoSessions.add(Triple(name, device, v.str("key") ?: return@readRows))
                        }
                        "identities" -> {
                            val own = (v.long("ownkey") ?: 0L) == 1L
                            if (own) ownIdentity = v.str("key")?.takeIf { it.isNotEmpty() }
                        }
                        "conversations" -> {
                            val uuid = v.str("uuid") ?: return@readRows
                            val contact = v.str("contactJid")?.substringBefore('/')?.lowercase() ?: return@readRows
                            if (!contact.contains('@')) return@readRows
                            val group = (v.long("mode") ?: 0L) == 1L
                            convs[uuid] = Conv(contact, v.str("name"), (v.long("status") ?: 0L) == 1L, group)
                        }
                        "messages" -> {
                            val conv = convs[v.str("conversationUuid") ?: return@readRows] ?: return@readRows
                            var m = backupMessage(v) ?: return@readRows
                            if (conv.group && !m.outgoing) {
                                m = m.copy(sender = v.str("counterpart")?.substringAfter('/', "")?.takeIf { it.isNotEmpty() })
                            }
                            batch.add(m.toEntity(conv.jid))
                            conv.count++
                            if (!m.outgoing && !m.isCall && (v.long("read") ?: 1L) == 0L) conv.unread++
                            total++
                            if (batch.size >= 500) flush()
                            val now = System.currentTimeMillis()
                            if (now - lastShown > 300) {
                                lastShown = now
                                val t = total
                                onMain { restoreProgress = "Восстановлено сообщений: $t" }
                            }
                        }
                    }
                }
                flush()

                // Чаты: если у одного контакта несколько бесед - объединяем
                convs.values.groupBy { it.jid }.forEach { (cj, list) ->
                    val withMsgs = list.filter { it.count > 0 }
                    if (withMsgs.isEmpty() && list.all { it.archived }) return@forEach
                    val name = list.firstNotNullOfOrNull { c -> c.name?.takeIf { it.isNotBlank() && it != cj } }
                        ?: if (cj == jid) SAVED_NAME else cj.substringBefore('@')
                    db.chats().upsert(
                        ChatEntity(
                            cj, name, list.sumOf { it.unread },
                            archived = list.all { it.archived },
                            isGroup = list.any { it.group },
                        ),
                    )
                }

                // переносим ключи OMEMO - станем тем же устройством, что и Conversations
                var omemoNote = ""
                val devId = omemoDeviceId
                val ident = ownIdentity
                if (devId != null && ident != null) {
                    onMain { restoreProgress = "Переношу ключи шифрования…" }
                    val n = Omemo.importConversationsKeys(
                        jid,
                        Omemo.ImportedKeys(devId, ident, preKeys, signedPreKeys, omemoSessions),
                    )
                    omemoNote = if (n >= 0) "\nКлючи OMEMO перенесены. Не запускайте Conversations с этим аккаунтом"
                    else "\nКлючи OMEMO перенести не удалось, будет новое устройство"
                }

                val pass = accountPassword ?: password
                val restored = loadChatsFromDb()
                val count = total
                onMain {
                    chats.clear()
                    chats.addAll(restored)
                    restoreProgress = null
                    myJid = jid
                    myName = jid.substringBefore('@')
                    prefs.edit().putString("myName", myName).apply()
                    toast("Восстановлено сообщений: $count$omemoNote")
                    start(jid, pass, firstLogin = true)
                }
            } catch (e: ConversationsBackup.WrongPasswordException) {
                onMain { restoreProgress = null; lastError = "Неверный пароль от резервной копии" }
            } catch (e: ConversationsBackup.NotBackupException) {
                onMain { restoreProgress = null; lastError = "Это не резервная копия Conversations (.ceb)" }
            } catch (e: Exception) {
                Log.w(TAG, "restore failed", e)
                onMain { restoreProgress = null; lastError = "Не удалось восстановить: ${e.message ?: e.javaClass.simpleName}" }
            } finally {
                tmp.delete()
            }
        }
    }

    /** Сообщение из таблицы messages Conversations → наше. null - пропустить. */
    private fun backupMessage(v: Map<String, Any?>): Message? {
        if ((v.long("deleted") ?: 0L) != 0L) return null
        val type = v.long("type") ?: 0L
        // 3 - служебное, 4/5 - личные в группе
        if (type == 3L || type == 4L || type == 5L) return null
        // 1 - PGP (зашифровано), 2 - OTR, 4/6/7 - не удалось расшифровать
        val enc = v.long("encryption") ?: 0L
        if (enc == 1L || enc == 2L || enc == 4L || enc == 6L || enc == 7L) return null
        val st = v.long("status") ?: 0L
        val outgoing = st != 0L
        val status = when (st) {
            0L, 8L -> MessageStatus.READ
            7L -> MessageStatus.DELIVERED
            else -> MessageStatus.SENT
        }
        val ts = v.long("timeSent") ?: return null
        val stanzaId = v.str("remoteMsgId")?.takeIf { it.isNotEmpty() }
            ?: v.str("serverMsgId")?.takeIf { it.isNotEmpty() }
            ?: v.str("uuid")
        val body = v.str("body").orEmpty()
        val edited = !v.str("edited").isNullOrBlank()
        val encrypted = enc == 5L

        // Звонок: тело «true:12345» (состоялся, длительность мс) или «false»
        if (type == 6L) {
            val parts = body.split(':', limit = 2)
            val made = parts[0].trim().equals("true", true)
            val dur = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: 0L
            val text = when {
                made && outgoing -> "📞 Исходящий звонок" + if (dur > 0) " · " + formatDuration(dur) else ""
                made -> "📞 Входящий звонок" + if (dur > 0) " · " + formatDuration(dur) else ""
                outgoing -> "📞 Исходящий звонок · нет ответа"
                else -> "📞 Пропущенный звонок"
            }
            return Message(idGen.incrementAndGet(), text, ts, outgoing, MessageStatus.READ, stanzaId, isCall = true)
        }

        // Файл: «ссылка|размер|ширина|высота|длительность»
        var file: Attachment? = null
        var text = body
        val parts = body.split('|')
        val first = parts[0].trim()
        val isUrl = first.startsWith("http://") || first.startsWith("https://") || first.startsWith("aesgcm://")
        if (type == 1L || type == 2L || (isUrl && !first.contains(' ') && !first.contains('\n') &&
                (parts.size > 1 || looksLikeMedia(first) || (v.long("oob") ?: 0L) == 1L))
        ) {
            if (isUrl) {
                val size = parts.getOrNull(1)?.trim()?.toLongOrNull() ?: 0L
                file = attachmentFromUrl(first).copy(size = size)
                text = ""
            } else if (type == 1L || type == 2L) {
                val name = v.str("relativeFilePath")?.substringAfterLast('/')?.takeIf { it.isNotEmpty() } ?: "файл"
                text = "📎 $name"
            }
        }
        if (text.isEmpty() && file == null) return null

        val (quote, rest) = if (file == null) splitQuote(text) else (null to text)
        return Message(
            idGen.incrementAndGet(), rest, ts, outgoing, status, stanzaId,
            replyText = quote,
            edited = edited, file = file, encrypted = encrypted,
        )
    }

    // ============================================================ отложенные сообщения

    data class Scheduled(val id: Long, val chatId: String, val text: String, val at: Long)

    /** Отложенные (хранятся на телефоне, отправляются в нужное время - телефон должен быть включён). */
    val scheduled: SnapshotStateList<Scheduled> = mutableStateListOf()

    private val scheduledFile get() = File(appContext.filesDir, "scheduled.json")

    fun scheduledCount(chatId: String): Int = scheduled.count { it.chatId == chatId }

    fun schedule(chatId: String, text: String, at: Long) {
        scheduled.add(Scheduled(idGen.incrementAndGet(), chatId, text, at))
        saveScheduled()
    }

    fun cancelScheduled(id: Long) {
        scheduled.removeAll { it.id == id }
        saveScheduled()
    }

    fun sendScheduledNow(id: Long) {
        val s = scheduled.firstOrNull { it.id == id } ?: return
        scheduled.remove(s)
        saveScheduled()
        send(s.chatId, s.text)
    }

    private fun saveScheduled() {
        val arr = org.json.JSONArray()
        scheduled.forEach { s ->
            arr.put(org.json.JSONObject().put("id", s.id).put("chat", s.chatId).put("text", s.text).put("at", s.at))
        }
        val data = arr.toString()
        io.launch { runCatching { scheduledFile.writeText(data) } }
    }

    private fun loadScheduled() {
        val list = runCatching {
            val arr = org.json.JSONArray(scheduledFile.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Scheduled(o.getLong("id"), o.getString("chat"), o.getString("text"), o.getLong("at"))
            }
        }.getOrDefault(emptyList())
        scheduled.clear()
        scheduled.addAll(list)
    }

    /** Раз в 15 секунд проверяем, не пора ли отправить. Без связи сообщение уйдёт после подключения. */
    private fun startScheduler() {
        io.launch {
            while (true) {
                delay(15_000)
                val now = System.currentTimeMillis()
                onMain {
                    val due = scheduled.filter { it.at <= now }
                    if (due.isNotEmpty()) {
                        scheduled.removeAll(due)
                        saveScheduled()
                        due.forEach { send(it.chatId, it.text) }
                    }
                }
            }
        }
    }

    // ============================================================ надёжность соединения

    /**
     * Метка «всё до этого момента точно получено»: время последней успешной проверки связи или догрузки истории.
     * С неё (минус запас) догружаем историю после обрыва - а не с последнего сообщения в базе:
     * если пока связь «висела», вы сами что-то отправили, то по базе пропустились бы входящие до него.
     */
    private fun syncMark(): Long? = prefs.getLong("syncMark", 0L).takeIf { it > 0 }

    private fun setSyncMark(t: Long) {
        if (t > (syncMark() ?: 0L)) prefs.edit().putLong("syncMark", t).apply()
    }

    private val checking = java.util.concurrent.atomic.AtomicBoolean(false)

    /** «Пробуй прямо сейчас»: прерывает паузу между попытками (в спящем телефоне delay() может тянуться часами). */
    private val retryNow = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    private suspend fun pauseBeforeRetry(ms: Long) {
        kotlinx.coroutines.withTimeoutOrNull(ms) { retryNow.receive() }
    }

    /** Не даёт процессору уснуть посреди проверки или переподключения. Всегда берём с ограничением по времени. */
    private val wakeLock by lazy {
        appContext.getSystemService(android.os.PowerManager::class.java)
            .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "yarthorn:connection")
            .apply { setReferenceCounted(false) }
    }

    private fun stayAwake(ms: Long) {
        runCatching { wakeLock.acquire(ms) }
    }

    private fun allowSleep() {
        runCatching { if (wakeLock.isHeld) wakeLock.release() }
    }

    /**
     * Внешний повод проверить связь: будильник, смена сети, открытие приложения.
     * В отличие от [checkConnection], ещё и прерывает паузу, если переподключение уже идёт.
     */
    fun wakeConnection(reason: String) {
        if (!::prefs.isInitialized || !hasAccount) return
        stayAwake(60_000)
        retryNow.trySend(Unit)
        checkConnection(reason)
    }

    /**
     * Проверить, живо ли соединение (пинг серверу). Если нет - разорвать и подключиться заново
     * (с возобновлением сессии XEP-0198, если сервер помнит; иначе - с догрузкой истории).
     * Это единственное место, где переподключаемся: ReconnectionManager из Smack не используем.
     */
    fun checkConnection(reason: String) {
        if (!::prefs.isInitialized || state == ConnState.LOGGED_OUT) return
        val conn = connection ?: return
        if (!checking.compareAndSet(false, true)) return
        io.launch {
            try {
                stayAwake(60_000)
                val started = System.currentTimeMillis()
                val alive = conn.isAuthenticated && runCatching {
                    org.jivesoftware.smackx.ping.PingManager.getInstanceFor(conn).pingMyServer(false, 15_000)
                }.getOrDefault(false)
                if (alive) {
                    // пока история не догружена, метка стоит, а догрузку пробуем снова
                    if (synced) setSyncMark(started) else io.launch { syncArchive(conn) }
                    // при потере сети статус стал «Подключение…», а соединение уцелело
                    onMain { if (connection === conn && state != ConnState.LOGGED_OUT) state = ConnState.ONLINE }
                    allowSleep()
                    return@launch
                }
                Log.w(TAG, "connection is dead ($reason), reconnecting")
                onMain { if (state != ConnState.LOGGED_OUT) state = ConnState.CONNECTING }
                var backoff = 2_000L
                while (connection === conn && state != ConnState.LOGGED_OUT) {
                    stayAwake(90_000)
                    val ok = runCatching {
                        // isConnected здесь проверять нельзя: если прошлая попытка сорвалась на полпути (TLS, вход),
                        // Smack 4.4 оставляет isConnected = true у мёртвого соединения. Поэтому каждый раз - с нуля;
                        // instantShutdown() сохраняет сессию XEP-0198, connect() после него разрешён.
                        conn.instantShutdown()
                        conn.connect()
                        conn.login()
                        conn.isAuthenticated
                    }.onFailure { Log.w(TAG, "reconnect failed: $it") }.getOrDefault(false)
                    if (ok) {
                        Log.i(TAG, "reconnected ($reason)")
                        stayAwake(30_000) // время на догрузку истории
                        break
                    }
                    onMain { if (state != ConnState.LOGGED_OUT) state = ConnState.OFFLINE }
                    allowSleep()
                    pauseBeforeRetry(backoff)
                    backoff = (backoff * 2).coerceAtMost(60_000L)
                }
            } finally {
                checking.set(false)
            }
            // оборвалось ровно в момент завершения проверки
            if (connection === conn && !conn.isAuthenticated) checkConnection("lost again")
        }
    }

    private var networkWatched = false

    /** Сеть сменилась (Wi-Fi ↔ мобильная, вышли из «спячки») - сразу проверяем соединение. */
    private fun watchNetwork() {
        if (networkWatched) return
        networkWatched = true
        val cm = appContext.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    main.postDelayed({ wakeConnection("network available") }, 1_500)
                }

                override fun onLost(network: android.net.Network) {
                    onMain { if (state == ConnState.ONLINE) state = ConnState.CONNECTING }
                }
            })
        }
    }

    /** Копии сообщений с других ваших устройств (XEP-0280) и входящие, которые сервер отдал другому устройству. */
    private fun setupCarbons(conn: XMPPTCPConnection) {
        val carbons = org.jivesoftware.smackx.carbons.CarbonManager.getInstanceFor(conn)
        carbons.addCarbonCopyReceivedListener { direction, copy, _ ->
            // зашифрованные расшифровывает OMEMO и отдаёт в onOmemoCarbon; группы - отдельно
            if (Omemo.hasOmemo(copy) || copy.type == StanzaMessage.Type.groupchat || copy.type == StanzaMessage.Type.error) {
                return@addCarbonCopyReceivedListener
            }
            onCarbon(conn, direction == org.jivesoftware.smackx.carbons.packet.CarbonExtension.Direction.sent, copy, null)
        }
    }

    /** Разобрать копию: [sent] - отправлено с другого нашего устройства, иначе - входящее. */
    private fun onCarbon(conn: XMPPTCPConnection, sent: Boolean, copy: StanzaMessage, decrypted: String?) {
        // копию сообщения самому себе («Избранное») сервер присылает без «to»
        val peer = (if (sent) copy.to ?: copy.from else copy.from)?.asBareJid()?.toString() ?: return
        if (isGroup(peer)) return
        val ts = arrivals.of(copy)
        if (copy.body == null && decrypted == null) {
            // «прочитано» и реакции с другого устройства
            handleDisplayed(copy, conn)
            handleReactions(copy, conn)
            return
        }
        io.launch { handleChatMessage(peer, copy, outgoing = sent, ts = ts, fallbackId = null, decrypted = decrypted) }
    }

    private fun enableCarbons(conn: XMPPTCPConnection) {
        runCatching { org.jivesoftware.smackx.carbons.CarbonManager.getInstanceFor(conn).enableCarbons() }
            .onFailure { Log.w(TAG, "carbons not enabled: ${it.message}") }
    }

    // ============================================================ разное

    private suspend fun loadChatsFromDb(): List<Chat> {
        val saved = db.chats().all().associateBy { it.jid }
        val last = db.messages().lastPerChat().associateBy { it.chatJid }
        saved.values.forEach { e ->
            if (e.isGroup && !e.request) {
                groupIds.add(e.jid)
                e.nick?.let { groupNicks[e.jid] = it }
            }
        }
        return (saved.keys + last.keys).map { jid ->
            val s = saved[jid]
            val m = last[jid]
            Chat(
                id = jid,
                contact = Contact(
                    jid,
                    s?.name ?: jid.substringBefore('@'),
                    avatar = s?.avatarHash?.let { avatarFile(it) }?.takeIf { it.exists() }?.absolutePath,
                ),
                lastMessage = m?.toModel()?.let { chatPreview(it, s?.isGroup == true, s?.name ?: jid.substringBefore('@')) } ?: "",
                unread = s?.unread ?: 0,
                lastOutgoing = m?.outgoing ?: false,
                lastRead = m?.status == MessageStatus.READ.ordinal,
                sortKey = m?.timestamp ?: 0,
                request = s?.request ?: false,
                isContact = s?.isContact ?: false,
                omemo = s?.omemo ?: true,
                pinned = s?.pinned ?: false,
                muted = s?.muted ?: false,
                archived = s?.archived ?: false,
                draft = s?.draft.orEmpty(),
                isGroup = s?.isGroup ?: false,
            )
        }.sortedWith(chatOrder)
    }

    private fun saveChat(c: Chat) {
        val e = ChatEntity(
            c.id, c.contact.name, c.unread,
            avatarHash = c.contact.avatar?.let { File(it).nameWithoutExtension },
            omemo = c.omemo,
            pinned = c.pinned,
            muted = c.muted,
            archived = c.archived,
            draft = c.draft.ifEmpty { null },
            isGroup = c.isGroup,
            nick = if (c.isGroup) groupNicks[c.id] else null,
            request = c.request,
            isContact = c.isContact,
        )
        io.launch { db.chats().upsert(e) }
    }

    /** [whole] - список полный: кого в нём нет, тот больше не контакт (удалили на другом устройстве). */
    private fun mergeRoster(contacts: List<Contact>, whole: Boolean) {
        if (whole) {
            val here = contacts.map { it.jid }.toSet()
            for (c in chats.filter { it.isContact && !it.isGroup && it.id != myJid && it.id !in here }) {
                if (c.lastMessage.isEmpty() && c.draft.isEmpty()) {
                    chats.removeAll { it.id == c.id }
                    io.launch { db.chats().delete(c.id) }
                } else {
                    val k = chats.indexOfFirst { it.id == c.id }
                    chats[k] = c.copy(isContact = false, contact = c.contact.copy(online = false))
                    saveChat(chats[k])
                }
            }
        }
        for (c in contacts) {
            val i = chats.indexOfFirst { it.id == c.jid }
            // аватарка приходит отдельно (PEP) - сохраняем уже известную
            val updated = if (i >= 0) chats[i].copy(request = false, isContact = true, contact = c.copy(avatar = chats[i].contact.avatar)) else Chat(c.jid, c, "")
            if (i >= 0) chats[i] = updated else chats.add(updated)
            saveChat(updated)
        }
        val sorted = chats.sortedWith(chatOrder)
        chats.clear()
        chats.addAll(sorted)
    }

    private fun setOnline(jid: String, online: Boolean) {
        val i = chats.indexOfFirst { it.id == jid }
        if (i >= 0 && chats[i].contact.online != online) {
            chats[i] = chats[i].copy(contact = chats[i].contact.copy(online = online))
        }
    }

    private fun Message.toEntity(chatJid: String) =
        MessageEntity(
            id, chatJid, text, timestamp, outgoing, status.ordinal, stanzaId, replyText, replyOutgoing, edited,
            pinned = pinned,
            fileUrl = file?.url,
            fileName = file?.name,
            fileSize = file?.size,
            fileMime = file?.mime,
            localPath = file?.localPath,
            duration = file?.duration,
            encrypted = encrypted,
            isCall = isCall,
            reactions = encodeReactions(reactions),
            sender = sender,
            replyId = replyId,
            missed = missed,
            readAt = readAt,
            silent = silent,
        )

    private fun MessageEntity.toModel() =
        Message(
            id, body, timestamp, outgoing, MessageStatus.entries[status], stanzaId, replyText, replyOutgoing, edited, pinned,
            file = fileName?.let {
                Attachment(fileUrl, it, fileSize ?: 0, fileMime ?: "application/octet-stream", localPath, duration ?: 0)
            },
            encrypted = encrypted,
            isCall = isCall,
            reactions = decodeReactions(reactions),
            sender = sender,
            replyId = replyId,
            missed = missed,
            readAt = readAt,
            silent = silent,
        )

    private fun humanize(e: Exception): String = when (e) {
        is SASLErrorException -> "Неверный JID или пароль"
        is XmppStringprepException -> "Некорректный JID. Пример: user@jabber.de"
        is SmackException, is IOException -> "Не удалось подключиться к серверу. Проверьте адрес и интернет."
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun onMain(block: () -> Unit) {
        main.post(block)
    }
}
