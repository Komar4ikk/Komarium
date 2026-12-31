package com.yarthorn.messenger.ui.chat

import com.yarthorn.messenger.ui.theme.glassCard
import com.yarthorn.messenger.ui.theme.glassBar
import com.yarthorn.messenger.ui.theme.screenBg
import androidx.compose.ui.layout.onSizeChanged
import com.yarthorn.messenger.ui.theme.extendDown
import com.yarthorn.messenger.ui.theme.liquidGlass
import com.yarthorn.messenger.ui.theme.backdropSource
import com.yarthorn.messenger.ui.theme.rememberBackdrop
import com.yarthorn.messenger.ui.theme.LocalChatGlass
import com.yarthorn.messenger.ui.theme.ChatGlass
import com.yarthorn.messenger.ui.theme.edge
import com.yarthorn.messenger.ui.theme.Look
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.foundation.border
import com.yarthorn.messenger.data.formatLastSeen
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import com.yarthorn.messenger.ui.i18n.tDyn
import android.net.Uri
import com.yarthorn.messenger.data.Stickers
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layoutId
import com.yarthorn.messenger.data.isPinNote
import com.yarthorn.messenger.data.pinNoteText
import com.yarthorn.messenger.ui.contacts.BlockedBar
import com.yarthorn.messenger.ui.contacts.RequestBar
import com.yarthorn.messenger.ui.i18n.t
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Schedule
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.foundation.layout.widthIn
import com.yarthorn.messenger.data.Omemo
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.Add
import com.yarthorn.messenger.ui.components.EmojiPickerSheet
import com.yarthorn.messenger.ui.components.EmojiGrid
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableStateListOf
import com.yarthorn.messenger.ui.components.SavedAvatar
import androidx.compose.material.icons.automirrored.outlined.Forward
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.outlined.Videocam
import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.ContextCompat
import com.yarthorn.messenger.media.Playback
import com.yarthorn.messenger.calls.CallManager
import com.yarthorn.messenger.media.VoiceRecorder
import kotlin.math.roundToInt
import androidx.compose.material.icons.outlined.Download
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.yarthorn.messenger.data.Attachment
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.Contact
import com.yarthorn.messenger.data.Message
import com.yarthorn.messenger.data.findReplied
import com.yarthorn.messenger.data.MessageStatus
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatDay
import com.yarthorn.messenger.data.sameDay
import com.yarthorn.messenger.ui.settings.ChatWallpaper
import com.yarthorn.messenger.data.GroupMember
import com.yarthorn.messenger.data.senderColorIndex
import androidx.compose.runtime.derivedStateOf
import com.yarthorn.messenger.ui.components.Avatar
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.chats.UnreadBadge
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.data.KeyWatch
import com.yarthorn.messenger.ui.theme.AppFont
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.foundation.layout.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/** Что можно сделать с сообщением из меню. */
private enum class MsgAction { REPLY, COPY, EDIT, PIN, UNPIN, DELETE, OPEN, OPEN_FILE, DOWNLOAD, ADD_STICKER, PLAY, CALLBACK, FORWARD, SELECT, TOGGLE_SELECT, GO_TO_REPLIED, SELECT_TEXT }

/** Быстрые реакции: строку можно листать вбок, остальные за «+». */
private val QUICK_REACTIONS = com.yarthorn.messenger.ui.components.POPULAR_REACTIONS.take(30)

/** Идёт запись: голосового или кружочка. */
private data class RecState(val startedAt: Long, val dragX: Float, val circle: Boolean)

/** Элемент списка: сообщение или разделитель с датой. */
private sealed interface Entry {
    val key: String

    data class Bubble(val m: Message, val tail: Boolean, val attachedTop: Boolean = false) : Entry {
        override val key get() = "m${m.id}"
    }

    data class Day(val ts: Long, val id: Long) : Entry {
        override val key get() = "d$id"
    }
    /** «Марина: закреплено «…»»: строка посередине, нажатие - к сообщению. */
    data class Note(val m: Message) : Entry { override val key get() = "p${m.id}" }
}

@Composable
fun ChatScreen(
    chatId: String,
    onBack: () -> Unit,
    focusMessageId: Long? = null,
    onOpenContact: () -> Unit = {},
    onOpenMedia: () -> Unit = {},
) {
    val chat = XmppClient.chat(chatId) ?: return
    val c = Tg.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val messages = remember(chatId) { XmppClient.messages(chatId) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }

    // черновик: недописанный текст остаётся в чате
    var input by remember { mutableStateOf(TextFieldValue(chat.draft, TextRange(chat.draft.length))) }
    var forwarding by remember { mutableStateOf<Message?>(null) }
    // выделение нескольких сообщений
    val selected = remember { mutableStateListOf<Long>() }
    var emojiPanel by remember { mutableStateOf(false) }
    var forwardMany by remember { mutableStateOf<List<Message>?>(null) }
    var deleteMany by remember { mutableStateOf<List<Message>?>(null) }
    val isSaved = chatId == XmppClient.myJid
    val isGroup = chat.isGroup
    LaunchedEffect(chatId) { if (isGroup) XmppClient.refreshGroup(chatId) else XmppClient.requestLastSeen(chatId) }
    // ник → настоящий адрес участника (для фото); фото тех, кого нет в контактах, загружаем
    val members = if (isGroup) XmppClient.groupMembers[chatId].orEmpty() else emptyList()
    val memberJids: Map<String, String> = remember(members) {
        members.mapNotNull { m -> m.jid?.let { m.nick to it } }.toMap()
    }
    LaunchedEffect(memberJids) { memberJids.values.forEach { XmppClient.requestMemberAvatar(it) } }
    val mentionNicks: List<String> = remember(members) {
        if (!isGroup) emptyList() else (members.map { it.nick } + XmppClient.myNick(chatId)).distinct()
    }
    // в группе имя автора - над первым сообщением серии
    val showSender: Set<Long> by remember(chatId) {
        derivedStateOf {
            val out = HashSet<Long>()
            var prev: Message? = null
            for (m in messages) {
                if (!m.outgoing && !m.isCall && m.sender != null &&
                    (prev == null || prev.outgoing || prev.isCall || prev.sender != m.sender || !sameDay(prev.timestamp, m.timestamp))
                ) out.add(m.id)
                prev = m
            }
            out
        }
    }
    BackHandler(enabled = selected.isNotEmpty()) { selected.clear() }
    var replyTo by remember { mutableStateOf<Message?>(null) }
    var editing by remember { mutableStateOf<Message?>(null) }
    var deleting by remember { mutableStateOf<Message?>(null) }
    var highlighted by rememberSaveable { mutableStateOf<Long?>(null) }
    // поиск по чату: найденные - от новых к старым, стрелками ходим по ним
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var hitIndex by remember { mutableStateOf(0) }
    val hits: List<Long> by remember(chatId) {
        derivedStateOf {
            val q = query.trim()
            if (!searching || q.isEmpty()) emptyList()
            else messages.asReversed().filter { m ->
                !m.isCall && (m.text.contains(q, ignoreCase = true) || m.file?.name?.contains(q, ignoreCase = true) == true)
            }.map { it.id }
        }
    }
    var scheduling by remember { mutableStateOf(false) }
    var showScheduled by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<Attachment?>(null) }
    var showAttach by remember { mutableStateOf(false) }

    // ---- запись голосовых и кружочков
    val haptic = LocalHapticFeedback.current
    var circleMode by rememberSaveable { mutableStateOf(false) }
    var rec by remember { mutableStateOf<RecState?>(null) }
    var circleStop by remember { mutableStateOf(false) }
    var circleCancel by remember { mutableStateOf(false) }
    val voiceRecorder = remember { VoiceRecorder(context) }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    fun hasRecordPermissions(circle: Boolean): Boolean {
        val needed = if (circle) listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        else listOf(Manifest.permission.RECORD_AUDIO)
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) return true
        askPermissions.launch(missing.toTypedArray())
        return false
    }

    fun startRecording() {
        if (!hasRecordPermissions(circleMode)) return
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        Playback.stop()
        val now = SystemClock.elapsedRealtime()
        if (circleMode) {
            circleStop = false
            circleCancel = false
            rec = RecState(now, 0f, circle = true)
        } else if (voiceRecorder.start()) {
            rec = RecState(now, 0f, circle = false)
        } else {
            Toast.makeText(context, t("Не удалось включить микрофон"), Toast.LENGTH_SHORT).show()
        }
    }

    fun finishRecording(cancelled: Boolean) {
        val r = rec ?: return
        if (r.circle) {
            // остановит CircleRecorderOverlay; он же уберёт rec после сохранения
            circleCancel = cancelled
            circleStop = true
        } else {
            rec = null
            voiceRecorder.stop(cancelled)?.let {
                XmppClient.sendRecorded(chatId, it.id, it.file, "audio/mp4", it.durationMs)
            }
        }
    }

    // Звонок: нужен микрофон, для видео - ещё камера
    var pendingVideoCall by remember { mutableStateOf(false) }
    val askCallPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (mic && (!pendingVideoCall || cam)) CallManager.startCall(context, chatId, pendingVideoCall)
    }

    fun startCall(video: Boolean = false) {
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (video) add(Manifest.permission.CAMERA)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) {
            CallManager.startCall(context, chatId, video)
        } else {
            pendingVideoCall = video
            askCallPermissions.launch(needed.toTypedArray())
        }
    }

    // Ушли из чата - останавливаем запись и плеер
    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stop(cancel = true)
            Playback.stop()
        }
    }

    // Галерея (системный выбор фото, без разрешений) и файлы - до 10 штук за раз
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        uris.forEach { XmppClient.sendFile(chatId, it, compress = true) }
    }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { XmppClient.sendFile(chatId, it, compress = false) }
    }
    // Камера: снять фото или видео и сразу отправить
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraVideo by rememberSaveable { mutableStateOf(false) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) XmppClient.sendFile(chatId, Uri.parse(u), compress = true)
    }
    val takeVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        val u = cameraUri
        if (ok && u != null) XmppClient.sendFile(chatId, Uri.parse(u), compress = false)
    }
    fun launchCamera(video: Boolean) {
        val dir = java.io.File(context.cacheDir, "camera").apply { mkdirs() }
        val f = java.io.File(dir, (if (video) "VID_" else "IMG_") + System.currentTimeMillis() + if (video) ".mp4" else ".jpg")
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", f)
        cameraUri = uri.toString()
        runCatching { if (video) takeVideo.launch(uri) else takePhoto.launch(uri) }
            .onFailure { Toast.makeText(context, t("Не найдено приложение камеры"), Toast.LENGTH_SHORT).show() }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera(cameraVideo)
        else Toast.makeText(context, t("Нужен доступ к камере"), Toast.LENGTH_SHORT).show()
    }

    // «Печатает…» собеседнику: composing при вводе, paused через 5 секунд тишины
    LaunchedEffect(input.text) {
        if (input.text.isNotBlank() && editing == null) {
            XmppClient.notifyTyping(chatId)
            delay(5000)
        }
        XmppClient.notifyPaused(chatId)
    }
    // Уходим из чата - сохраняем черновик
    DisposableEffect(chatId) {
        onDispose {
            XmppClient.saveDraft(chatId, if (editing == null) input.text else "")
            XmppClient.notifyPaused(chatId)
        }
    }

    // Есть ли у собеседника OMEMO - для подписи «Зашифрованное сообщение»
    LaunchedEffect(chatId) { XmppClient.checkOmemo(chatId) }
    val encryptedChat = chat.omemo && Omemo.supported[chatId] == true
    val plainOk = AppSettings.plainOk(chatId)
    // ключей нет, а писать открыто человек не разрешал: сообщения ждут
    val noKeys = chat.omemo && !plainOk && chatId != XmppClient.myJid &&
        (XmppClient.waitingKeys[chatId] == true || !isGroup && Omemo.supported[chatId] == false)
    val plainChat = chatId != XmppClient.myJid && !noKeys && (!chat.omemo || !encryptedChat && (plainOk || isGroup && Omemo.supported[chatId] == false))
    var askPlain by remember(chatId) { mutableStateOf(false) }
    if (askPlain) Confirm(
        t("Писать без шифрования?"),
        t("Сообщения в этом чате сможет прочитать сервер. Когда ключи появятся, шифрование включится само."),
        t("Писать открыто"), { askPlain = false }, danger = false,
    ) { XmppClient.allowPlain(chatId) }

    // Пока чат открыт - входящие сразу считаются прочитанными.
    DisposableEffect(chatId) {
        XmppClient.openChatId = chatId
        XmppClient.markRead(chatId)
        onDispose { if (XmppClient.openChatId == chatId) XmppClient.openChatId = null }
    }
    // Переход к сообщению из поиска - один раз, когда история подгрузится
    var focusDone by rememberSaveable { mutableStateOf(focusMessageId == null) }
    // Новое сообщение -> прокрутка вниз (список перевёрнут, низ = индекс 0)
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (!focusDone) return@LaunchedEffect
        val last = messages.lastOrNull()
        if (last?.outgoing == true || listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    }
    // Ответ/правка - сразу ставим курсор в поле ввода и открываем клавиатуру
    LaunchedEffect(replyTo, editing) {
        if (replyTo != null || editing != null) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
    // Подсветка сообщения после перехода к закреплённому
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            delay(1500)
            highlighted = null
        }
    }

    // Список перевёрнут: индекс 0 - самое новое сообщение (внизу экрана).
    val reversed = messages.asReversed()
    val entries = buildList {
        for (i in reversed.indices) {
            val m = reversed[i]
            val newer = reversed.getOrNull(i - 1)
            val older = reversed.getOrNull(i + 1)
            if (m.isPinNote) {
                add(Entry.Note(m))
                if (older == null || !sameDay(older.timestamp, m.timestamp)) add(Entry.Day(m.timestamp, m.id))
                continue
            }
            // хвостик у последнего сообщения в серии от одного отправителя за один день
            val tail = newer == null || newer.isPinNote || newer.outgoing != m.outgoing || newer.sender != m.sender ||
                !sameDay(newer.timestamp, m.timestamp)
            // над ним - сообщение того же автора в тот же день: верхний угол маленький
            val attachedTop = older != null && !older.isPinNote && older.outgoing == m.outgoing && older.sender == m.sender &&
                !older.isCall && !m.isCall && sameDay(older.timestamp, m.timestamp)
            add(Entry.Bubble(m, tail, attachedTop))
            // разделитель с датой над первым сообщением каждого дня
            if (older == null || !sameDay(older.timestamp, m.timestamp)) add(Entry.Day(m.timestamp, m.id))
        }
    }
    // Закреплённые: от нового к старому. Плашка показывает одно, нажатие - переход и следующее.
    if (!focusDone && focusMessageId != null) {
        val target = entries.indexOfFirst { it is Entry.Bubble && it.m.id == focusMessageId }
        LaunchedEffect(target) {
            if (target >= 0) {
                listState.scrollToItem(target)
                highlighted = focusMessageId
                focusDone = true
            }
        }
    }
    val pinnedList = messages.filter { it.pinned }.sortedByDescending { it.timestamp }
    var pinIndex by remember { mutableIntStateOf(0) }
    if (pinIndex >= pinnedList.size) pinIndex = 0

    // нажали на цитату: переходим к исходному сообщению и подсвечиваем его
    var jumpTo by remember { mutableStateOf<Long?>(null) }
    // «Выделить текст»: сообщение в отдельном окошке, где работает обычное выделение
    var selectTextOf by remember { mutableStateOf<Message?>(null) }
    selectTextOf?.let { m -> SelectTextDialog(m.text) { selectTextOf = null } }
    LaunchedEffect(jumpTo) {
        val id = jumpTo ?: return@LaunchedEffect
        val index = entries.indexOfFirst { it is Entry.Bubble && it.m.id == id }
        if (index >= 0) {
            if (kotlin.math.abs(index - listState.firstVisibleItemIndex) > 40) listState.scrollToItem(index) else listState.animateScrollToItem(index)
            highlighted = id
        }
        jumpTo = null
    }

    fun submit(silent: Boolean) {
        val text = input.text.trim()
        if (text.isNotEmpty()) {
            val e = editing
            if (e != null) XmppClient.editMessage(chatId, e, text)
            else XmppClient.send(chatId, text, replyTo, silent)
            XmppClient.saveDraft(chatId, "")
            input = TextFieldValue("")
            editing = null
            replyTo = null
        }
    }

    fun onAction(m: Message, action: MsgAction) {
        when (action) {
            MsgAction.REPLY -> {
                if (editing != null) input = TextFieldValue("")
                editing = null
                replyTo = m
            }
            MsgAction.COPY -> {
                clipboard.setText(AnnotatedString(m.file?.url ?: m.text))
                // Android 13+ сам показывает плашку «Скопировано»
                if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, t("Скопировано"), Toast.LENGTH_SHORT).show()
            }
            MsgAction.EDIT -> {
                replyTo = null
                editing = m
                input = TextFieldValue(m.text, TextRange(m.text.length))
            }
            MsgAction.PIN -> {
                XmppClient.pinMessage(chatId, m, pin = true)
                pinIndex = 0
            }
            MsgAction.UNPIN -> XmppClient.pinMessage(chatId, m, pin = false)
            MsgAction.DELETE -> deleting = m
            MsgAction.OPEN -> viewer = m.file
            MsgAction.DOWNLOAD -> m.file?.let { downloadAttachment(context, it) }
            MsgAction.ADD_STICKER -> Stickers.addFromMessage(context, chatId, m)
            MsgAction.OPEN_FILE -> openAttachment(context, chatId, m)
            MsgAction.PLAY -> m.file?.playSource?.let { Playback.toggle(context, m.id, it) }
            MsgAction.CALLBACK -> startCall(video = m.text.startsWith("📹"))
            MsgAction.FORWARD -> forwarding = m
            MsgAction.SELECT_TEXT -> selectTextOf = m
            MsgAction.GO_TO_REPLIED -> {
                val target = findReplied(messages, m)
                if (target == null) Toast.makeText(context, t("Исходное сообщение не найдено"), Toast.LENGTH_SHORT).show()
                else jumpTo = target.id
            }
            MsgAction.SELECT -> if (m.id !in selected) selected.add(m.id)
            MsgAction.TOGGLE_SELECT -> if (m.id in selected) selected.remove(m.id) else selected.add(m.id)
        }
    }

    // поиск: переходим к текущему найденному и подсвечиваем
    LaunchedEffect(hits, hitIndex) {
        val id = hits.getOrNull(hitIndex) ?: return@LaunchedEffect
        val index = entries.indexOfFirst { it is Entry.Bubble && it.m.id == id }
        if (index >= 0) {
            listState.animateScrollToItem(index)
            highlighted = id
        }
    }
    BackHandler(enabled = searching) { searching = false; query = "" }
    if (scheduling) {
        val text = input.text.trim()
        DateTimePicker(onDismiss = { scheduling = false }) { at ->
            scheduling = false
            if (text.isNotEmpty()) {
                XmppClient.schedule(chatId, text, at)
                XmppClient.saveDraft(chatId, "")
                input = TextFieldValue("")
                replyTo = null
                Toast.makeText(context, t("Отправится %s", formatScheduled(at)), Toast.LENGTH_SHORT).show()
            }
        }
    }
    if (showScheduled) ScheduledDialog(chatId) { showScheduled = false }

    val chatBackdrop = rememberBackdrop()
    val chatGlass = remember(chatBackdrop) { ChatGlass(chatBackdrop) }
    // в поиске и без поля ввода стекла нет
    val glass = chatGlass.takeIf { AppSettings.style == "glass" && !searching && !chat.request }
    Box(Modifier.fillMaxSize().screenBg(c.base)) {
    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            val chosen = messages.filter { it.id in selected }
            SelectionTopBar(
                count = selected.size,
                onClose = { selected.clear() },
                onCopy = {
                    clipboard.setText(AnnotatedString(chosen.filter { it.file == null }.joinToString("\n") { it.text }))
                    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, t("Скопировано"), Toast.LENGTH_SHORT).show()
                    selected.clear()
                },
                onForward = { forwardMany = chosen },
                onDelete = { deleteMany = chosen },
            )
        } else if (searching) {
            ChatSearchBar(
                query = query,
                onQuery = { query = it; hitIndex = 0 },
                onClose = { searching = false; query = "" },
            )
        } else {
            ChatTopBar(
                chat.contact, onBack, { if (!chat.request) onOpenContact() },
                typing = XmppClient.typing[chatId] == true,
                isSaved = isSaved,
                groupSubtitle = if (chat.request) t("запрос") else if (isGroup) groupSubtitle(XmppClient.groupMembers[chatId]) else null,
                onCall = { startCall() },
                onVideoCall = { startCall(video = true) },
                onSearch = { searching = true; query = ""; hitIndex = 0 },
                onMedia = onOpenMedia,
                scheduledCount = XmppClient.scheduledCount(chatId),
                onScheduled = { showScheduled = true },
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth().panel()) {
        if (AppSettings.style != "glass" || AppSettings.wallpaper == "image") ChatWallpaper(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize()) {
        // играет голосовое - плеер под шапкой
        val playingMsg = Playback.currentId?.let { id -> messages.firstOrNull { it.id == id && it.file?.isAudio == true } }
        if (playingMsg != null && !searching && selected.isEmpty()) {
            AudioPlayerBar(
                m = playingMsg,
                author = when {
                    playingMsg.outgoing -> t("Вы")
                    playingMsg.sender != null -> playingMsg.sender
                    else -> chat.contact.name
                },
                onOpen = {
                    val index = entries.indexOfFirst { it is Entry.Bubble && it.m.id == playingMsg.id }
                    if (index >= 0) scope.launch {
                        listState.animateScrollToItem(index)
                        highlighted = playingMsg.id
                    }
                },
            )
        }

        if (pinnedList.isNotEmpty()) {
            val pinned = pinnedList[pinIndex]
            PinnedBar(
                m = pinned,
                position = pinIndex,
                total = pinnedList.size,
                onClick = {
                    val index = entries.indexOfFirst { it is Entry.Bubble && it.m.id == pinned.id }
                    if (index >= 0) scope.launch {
                        listState.animateScrollToItem(index)
                        highlighted = pinned.id
                    }
                    // следующее (более старое) закреплённое - по кругу
                    pinIndex = (pinIndex + 1) % pinnedList.size
                },
                onClose = { XmppClient.pinMessage(chatId, pinned, pin = false) },
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
        Box(if (glass != null) Modifier.fillMaxSize().extendDown(glass.height).backdropSource(glass.backdrop, c.surface) else Modifier.fillMaxSize()) {
        if (glass != null && (AppSettings.style != "glass" || AppSettings.wallpaper == "image")) ChatWallpaper(Modifier.matchParentSize())
        LazyColumn(
            state = listState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 8.dp + with(LocalDensity.current) { (glass?.height ?: 0).toDp() }),
        ) {
            items(entries, key = { it.key }) { e ->
                when (e) {
                    is Entry.Bubble -> MessageBubble(
                        m = e.m,
                        stranger = chat.request && !e.m.outgoing,
                        tail = e.tail,
                        attachedTop = e.attachedTop,
                        peerName = if (isGroup) t("Ответ") else chat.contact.name,
                        senderName = if (e.m.id in showSender) e.m.sender else null,
                        groupMode = isGroup,
                        mentionNicks = mentionNicks,
                        avatarName = e.m.sender,
                        avatarKey = e.m.sender?.let { nick -> memberJids[nick] ?: nick },
                        avatarImage = e.m.sender?.let { nick -> XmppClient.memberAvatar(memberJids[nick]) },
                        isPinned = e.m.pinned,
                        highlighted = highlighted == e.m.id,
                        onAction = { action -> onAction(e.m, action) },
                        selectionMode = selected.isNotEmpty(),
                        isSelected = e.m.id in selected,
                        onReact = { emoji -> XmppClient.toggleReaction(chatId, e.m, emoji) },
                    )
                    is Entry.Day -> DatePill(formatDay(e.ts))
                    is Entry.Note -> DatePill(pinNoteText(e.m, e.m.sender ?: chat.contact.name)) { onAction(e.m, MsgAction.GO_TO_REPLIED) }
                }
            }
        }
        }

        // кнопка «вниз»: видна, если пролистали вверх; счётчик - новые сообщения ниже
        val awayFromBottom by remember { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
        // Время последнего сообщения, которое пользователь «видел» внизу чата.
        // Счётчик на кнопке - только входящие, пришедшие ПОСЛЕ этого, и ещё не долистанные.
        var seenTs by remember(chatId) { androidx.compose.runtime.mutableLongStateOf(-1L) }
        LaunchedEffect(awayFromBottom, messages.lastOrNull()?.id) {
            val lastTs = messages.lastOrNull()?.timestamp ?: return@LaunchedEffect
            if (!awayFromBottom || seenTs < 0) seenTs = lastTs
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = awayFromBottom && !searching,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.6f),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 12.dp),
        ) {
            val below = entries.take(listState.firstVisibleItemIndex).count { it is Entry.Bubble && !it.m.outgoing && seenTs >= 0 && it.m.timestamp > seenTs }
            Box {
                Box(
                    Modifier.size(46.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(c.up).clickable {
                        scope.launch {
                            // издалека - сначала прыжок поближе, потом плавно до конца
                            if (listState.firstVisibleItemIndex > 30) listState.scrollToItem(10)
                            listState.animateScrollToItem(0)
                        }
                    }.semantics { contentDescription = t("К последнему сообщению") },
                    contentAlignment = Alignment.Center,
                ) { Glyph(Ico.DOWN, 22.dp, c.sub) }
                if (below > 0) UnreadBadge(below, muted = false, Modifier.align(Alignment.TopCenter).offset(y = (-10).dp))
            }
        }
        }

        if (searching) {
            SearchNavBar(
                position = if (hits.isEmpty()) null else hitIndex + 1,
                total = hits.size,
                hasQuery = query.isNotBlank(),
                onOlder = { if (hitIndex < hits.size - 1) hitIndex++ },
                onNewer = { if (hitIndex > 0) hitIndex-- },
            )
        } else if (chat.request) RequestBar(chat) { onBack() }
        else if (!isGroup && chatId in com.yarthorn.messenger.data.Blocked) BlockedBar(chatId)
        else {
        val newKeys = if (isGroup) members.mapNotNull { m -> m.jid?.takeIf { it != XmppClient.myJid && KeyWatch.fresh(it).isNotEmpty() } }
        else listOf(chatId).filter { KeyWatch.fresh(it).isNotEmpty() }
        if (newKeys.isNotEmpty()) NewKeyBar(
            newKeys.joinToString(", ") { j -> XmppClient.chat(j)?.contact?.name ?: members.firstOrNull { it.jid == j }?.nick ?: j },
            onLook = onOpenContact.takeIf { !isGroup },
        ) { newKeys.forEach(KeyWatch::accept) }
        if (noKeys) NoKeysBar { askPlain = true }
        CompositionLocalProvider(LocalChatGlass provides glass) {
        InputBar(
            value = input,
            onValueChange = { input = it },
            replyTo = replyTo,
            editing = editing,
            peerName = chat.contact.name,
            focusRequester = focusRequester,
            hint = if (encryptedChat) t("Зашифрованное сообщение") else if (plainChat) t("Сообщение без шифрования") else t("Сообщение"),
            onAttach = { showAttach = true },
            emojiPanel = emojiPanel,
            onToggleEmoji = {
                emojiPanel = !emojiPanel
                if (emojiPanel) keyboard?.hide() else runCatching { focusRequester.requestFocus() }
            },
            onPickEmoji = { emoji ->
                // вставляем эмодзи туда, где стоит курсор
                val t = input.text
                val start = input.selection.min.coerceIn(0, t.length)
                val end = input.selection.max.coerceIn(0, t.length)
                val newText = t.substring(0, start) + emoji + t.substring(end)
                input = TextFieldValue(newText, TextRange(start + emoji.length))
            },
            circleMode = circleMode,
            recording = rec,
            onRecordTap = {
                circleMode = !circleMode
                Toast.makeText(
                    context,
                    if (circleMode) t("Удерживайте, чтобы записать видеосообщение") else t("Удерживайте, чтобы записать голосовое"),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onRecordStart = { startRecording() },
            onRecordDrag = { dx -> rec = rec?.copy(dragX = dx) },
            onRecordEnd = { cancelled -> finishRecording(cancelled) },
            onCancel = {
                if (editing != null) input = TextFieldValue("")
                editing = null
                replyTo = null
            },
            onSendLater = { scheduling = true },
            onPickSticker = { f -> XmppClient.sendSticker(chatId, f) },
            mentionCandidates = if (isGroup) members.filter { it.jid != XmppClient.myJid && it.nick != XmppClient.myNick(chatId) } else emptyList(),
            onSend = { submit(false) },
            onSendSilent = { submit(true) },
        )
        }
        }
        }
        }
    }

    // Запись кружочка - круглое превью камеры поверх чата
    if (rec?.circle == true) {
        CircleRecorderOverlay(
            chatId = chatId,
            stop = circleStop,
            cancel = circleCancel,
            onDone = { rec = null },
        )
    }
    }

    if (showAttach) {
        AttachSheet(
            onDismiss = { showAttach = false },
            onGallery = {
                showAttach = false
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onFile = {
                showAttach = false
                pickFiles.launch(arrayOf("*/*"))
            },
            onCamera = { video ->
                showAttach = false
                cameraVideo = video
                val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                if (granted) launchCamera(video) else cameraPermission.launch(android.Manifest.permission.CAMERA)
            },
        )
    }
    viewer?.let { ImageViewer(it) { viewer = null } }

    forwardMany?.let { list ->
        ForwardDialog(
            exclude = chatId,
            onDismiss = { forwardMany = null },
            onPick = { target ->
                list.sortedBy { it.timestamp }.forEach { XmppClient.forward(target, it) }
                forwardMany = null
                selected.clear()
                Toast.makeText(context, t("Переслано: %s", list.size), Toast.LENGTH_SHORT).show()
            },
        )
    }
    deleteMany?.let { list ->
        var forBoth by remember(list) { mutableStateOf(true) }
        val canBoth = list.all { it.outgoing && it.stanzaId != null && !it.isCall }
        DeleteDialog(t("Удалить %s сообщ.?", list.size), t("Сообщения удалятся только у вас."), if (canBoth) chat.contact.name else null, forBoth, { forBoth = it }, { deleteMany = null }) {
            list.forEach { XmppClient.deleteMessage(chatId, it, forEveryone = canBoth && forBoth) }
            selected.clear()
        }
    }

    forwarding?.let { m ->
        ForwardDialog(
            exclude = chatId,
            onDismiss = { forwarding = null },
            onPick = { target ->
                XmppClient.forward(target, m)
                forwarding = null
                Toast.makeText(context, t("Переслано"), Toast.LENGTH_SHORT).show()
            },
        )
    }

    deleting?.let { m ->
        var forBoth by remember(m.id) { mutableStateOf(true) }
        val canDeleteForBoth = m.outgoing && m.stanzaId != null
        DeleteDialog(t("Удалить сообщение?"), t("Сообщение удалится только у вас."), if (canDeleteForBoth) chat.contact.name else null, forBoth, { forBoth = it }, { deleting = null }) {
            XmppClient.deleteMessage(chatId, m, forEveryone = canDeleteForBoth && forBoth)
            if (replyTo?.id == m.id) replyTo = null
            if (editing?.id == m.id) { editing = null; input = TextFieldValue("") }
        }
    }
}

/** «5 участников, 2 в сети». */
internal fun groupSubtitle(members: List<GroupMember>?): String {
    if (members.isNullOrEmpty()) return t("группа")
    val n = members.size
    val online = members.count { it.online }
    val word = when {
        n % 10 == 1 && n % 100 != 11 -> t("участник")
        n % 10 in 2..4 && n % 100 !in 12..14 -> t("участника")
        else -> t("участников")
    }
    return "$n $word" + if (online > 0) t(", %s в сети", online) else ""
}

private val senderColors = listOf(0xFFD15A5A, 0xFFD98A3B, 0xFF8E6FD8, 0xFF4FA83E, 0xFF34A3A6, 0xFF3D8BD1, 0xFFD5508F).map { Color(it) }

/** Цвет имени автора в группе: приглушён под тему, чтобы читался. */
internal fun senderColor(name: String, dark: Boolean): Color = lerp(senderColors[senderColorIndex(name)], if (dark) Color.White else Color.Black, 0.28f)

/** «Удалить?» с выбором «и у собеседника». [peer] null - удалить можно только у себя. */
@Composable
private fun DeleteDialog(title: String, onlyHere: String, peer: String?, forBoth: Boolean, onForBoth: (Boolean) -> Unit, onDismiss: () -> Unit, onDelete: () -> Unit) =
    AppDialog(title, onDismiss, if (peer == null) onlyHere else null, buttons = {
        WideButton(t("Удалить"), kind = Kind.RED) { onDelete(); onDismiss() }
        WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
    }) {
        if (peer != null) {
            Spacer(Modifier.height(10.dp))
            ChoiceRow(t("Также удалить для %s", peer), forBoth) { onForBoth(!forBoth) }
        }
    }

@Composable
private fun ChatTopBar(
    contact: Contact,
    onBack: () -> Unit,
    onOpenContact: () -> Unit,
    typing: Boolean,
    isSaved: Boolean,
    groupSubtitle: String? = null,
    onCall: () -> Unit,
    onVideoCall: () -> Unit,
    onSearch: () -> Unit = {},
    onMedia: () -> Unit = {},
    scheduledCount: Int = 0,
    onScheduled: () -> Unit = {},
) {
    val isGroup = groupSubtitle != null
    val c = Tg.colors
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().statusBarsPadding().glassBar(Tg.colors.field, Tg.colors.divider).height(66.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ico.LEFT, t("Назад"), onClick = onBack)
        // нажатие на имя или фото - профиль
        Row(Modifier.weight(1f).clip(RoundedCornerShape(23.dp)).clickable(onClick = onOpenContact).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isSaved) SavedAvatar(42.dp) else Avatar(contact.name, 42.dp, key = contact.jid, image = contact.avatar)
            Column(Modifier.padding(start = 12.dp, end = 10.dp)) {
                Text(if (isSaved) t(contact.name) else contact.name, color = c.textPrimary, fontSize = 17.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        isSaved -> t("заметки, файлы и пересланное, видно на всех устройствах")
                        typing -> t("печатает…")
                        groupSubtitle != null -> groupSubtitle
                        contact.jid in com.yarthorn.messenger.data.Blocked -> t("Заблокирован")
                        contact.online -> t("в сети")
                        else -> XmppClient.lastSeen[contact.jid]?.let { formatLastSeen(it) } ?: contact.lastSeen
                    },
                    fontSize = 14.sp, color = if (typing || (contact.online && !isGroup && !isSaved && contact.jid !in com.yarthorn.messenger.data.Blocked)) c.accent else c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!isSaved && !isGroup) IconBtn(Ico.PHONE, t("Позвонить"), onClick = onCall)
        Box {
            IconBtn(Ico.DOTS, t("Ещё")) { menu = true }
            Menu(menu, { menu = false }) {
                if (!isSaved && !isGroup) MenuItem(Ico.VIDEO, t("Видеозвонок")) { menu = false; onVideoCall() }
                MenuItem(Ico.SEARCH, t("Поиск")) { menu = false; onSearch() }
                MenuItem(Ico.PHOTO, t("Медиа, файлы и ссылки")) { menu = false; onMedia() }
                if (scheduledCount > 0) MenuItem(Ico.CLOCK, t("Отложенные") + " ($scheduledCount)") { menu = false; onScheduled() }
            }
        }
    }
}

/** Плашка под шапкой: закреплённое сообщение или плеер голосового. */
@Composable
private fun TopPlate(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) =
    Row(
        Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp).clip(RoundedCornerShape(18.dp)).background(Tg.colors.field).clickable(onClick = onClick)
            .defaultMinSize(minHeight = 54.dp).padding(start = 14.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )

/** Закреплённое сообщение. Нажатие - перейти к нему и показать следующее, булавка - открепить. */
@Composable
private fun PinnedBar(m: Message, position: Int, total: Int, onClick: () -> Unit, onClose: () -> Unit) {
    val c = Tg.colors
    TopPlate(onClick) {
        Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
            Text(if (total > 1) t("Закреплено, %s из %s", position + 1, total) else t("Закреплено"), color = c.accent, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(m.preview, color = c.textPrimary, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
        }
        IconBtn(Ico.PIN, t("Открепить"), tint = c.sub, size = 44.dp, icon = 20.dp, onClick = onClose)
    }
}

/** Дата между сообщениями. На своём фоне чата - с подложкой, иначе не прочесть. */
@Composable
private fun DatePill(text: String, onClick: (() -> Unit)? = null) {
    val c = Tg.colors
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(
            text, color = c.sub, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp).then(if (onClick != null) Modifier.clip(RoundedCornerShape(13.dp)).clickable(onClick = onClick) else Modifier).then(if (AppSettings.wallpaper == "default") Modifier else Modifier.background(c.surface, RoundedCornerShape(13.dp)).padding(horizontal = 12.dp, vertical = 4.dp)),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    m: Message,
    tail: Boolean,
    peerName: String,
    isPinned: Boolean,
    highlighted: Boolean,
    onAction: (MsgAction) -> Unit,
    onReact: (String) -> Unit,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    senderName: String? = null,
    groupMode: Boolean = false,
    attachedTop: Boolean = false,
    mentionNicks: List<String> = emptyList(),
    avatarName: String? = null,
    avatarKey: String? = null,
    avatarImage: String? = null,
    /** Запрос от незнакомого: ничего не загружаем сами, файлы показываем просто именем. */
    stranger: Boolean = false,
) {
    val c = Tg.colors
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeScope = rememberCoroutineScope()
    // свайп влево - ответить
    var dragX by remember { mutableFloatStateOf(0f) }
    val maxDrag = with(density) { 90.dp.toPx() }
    val trigger = with(density) { 60.dp.toPx() }
    val out = m.outgoing
    // углы со стороны автора у сообщений подряд острее: серия читается одним блоком
    val near = Look.tight
    val far = Look.bubble
    val shape = if (out) RoundedCornerShape(far, if (attachedTop) near else far, if (tail) far else near, far)
    else RoundedCornerShape(if (attachedTop) near else far, far, far, if (tail) far else near)
    var menu by remember { mutableStateOf(false) }
    var emojiPicker by remember { mutableStateOf(false) }
    val file = m.file
    val isImage = !stranger && file?.isImage == true
    val isCircle = !stranger && file?.isCircle == true
    val isAudio = !stranger && file?.isAudio == true
    // стикер (картинка «sticker_…») и сообщение из 1–3 эмодзи - крупно и без пузыря
    val isSticker = !stranger && file?.isSticker == true
    val bigEmoji = file == null && !m.isCall && m.replyText == null && isBigEmoji(m.text)
    val bare = isCircle || isSticker || bigEmoji
    // картинка занимает весь пузырь, поля остаются только у текста вокруг неё
    val media = isImage && !isSticker
    val inset = if (media) Modifier.padding(horizontal = 13.dp) else Modifier
    val bubbleBg = if (bare) Modifier else Modifier.clip(shape).glassCard(if (out) c.bubbleOut else c.bubbleIn, Look.bubble, 0.6f).edge(shape, c.divider)

    Box(Modifier.fillMaxWidth()) {
    // кружок выбора слева в режиме выделения
    if (selectionMode) {
        CheckDot(isSelected, Modifier.align(Alignment.CenterStart).padding(start = 10.dp))
    }
    // значок «ответить», проявляется при свайпе
    if (dragX < 0f) {
        Box(
            Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).size(34.dp).alpha((-dragX / trigger).coerceIn(0f, 1f)).background(c.pill, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Glyph(Ico.REPLY, 18.dp, c.accent) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(dragX.roundToInt(), 0) }
            .pointerInput(m.id, selectionMode) {
                if (m.isCall || selectionMode) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragX < -trigger) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAction(MsgAction.REPLY)
                        }
                        swipeScope.launch { animate(dragX, 0f) { v, _ -> dragX = v } }
                    },
                    onDragCancel = { swipeScope.launch { animate(dragX, 0f) { v, _ -> dragX = v } } },
                ) { change, delta ->
                    change.consume()
                    dragX = (dragX + delta).coerceIn(-maxDrag, 0f)
                }
            }
            .background(if (highlighted || isSelected) c.accent.copy(alpha = 0.18f) else Color.Transparent)
            .padding(
                start = if (out) 56.dp else if (selectionMode) 44.dp else 12.dp,
                end = if (out) 12.dp else 44.dp,
                top = if (attachedTop) 1.5.dp else 5.dp,
                bottom = if (tail) 5.dp else 1.5.dp,
            ),
        horizontalArrangement = if (out) Arrangement.End else Arrangement.Start,
    ) {
        // группа: фото автора слева от последнего сообщения серии
        if (groupMode && !out) {
            Box(Modifier.size(34.dp).align(Alignment.Bottom)) {
                if (tail && avatarName != null) {
                    Avatar(avatarName, 34.dp, key = avatarKey ?: avatarName, image = avatarImage)
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        Box {
            Box(
                bubbleBg
                    .combinedClickable(
                        onClick = {
                            when {
                                selectionMode -> onAction(MsgAction.TOGGLE_SELECT)
                                m.isCall -> onAction(MsgAction.CALLBACK)
                                isCircle -> onAction(MsgAction.PLAY)
                                isAudio -> menu = true // играет кнопка ▶ внутри
                                isImage -> onAction(MsgAction.OPEN)
                                file != null -> onAction(MsgAction.OPEN_FILE)
                                else -> menu = true
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (selectionMode) onAction(MsgAction.TOGGLE_SELECT) else menu = true
                        },
                    )
                    .then(if (bare || media) Modifier else Modifier.padding(horizontal = 13.dp, vertical = 8.dp)),
            ) {
                BubbleColumn {
                    if (senderName != null && !out) {
                        Text(
                            senderName,
                            color = senderColor(senderName, c.isDark),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = inset.padding(top = if (media) 7.dp else 0.dp, bottom = if (media) 6.dp else 2.dp),
                        )
                    }
                    if (m.replyText != null) Box(inset.padding(top = if (media) 8.dp else 0.dp, bottom = if (media) 4.dp else 0.dp)) {
                        ReplyQuote(
                            name = if (m.replyOutgoing == true) t("Вы") else peerName,
                            text = m.replyText,
                            out = out,
                            onClick = { onAction(MsgAction.GO_TO_REPLIED) },
                        )
                    }
                    when {
                        m.isCall -> CallContent(m) { onAction(MsgAction.CALLBACK) }
                        isCircle -> CircleContent(m)
                        isAudio -> VoiceContent(m, showMeta = m.reactions.isEmpty())
                        isSticker -> StickerContent(m)
                        bigEmoji -> BigEmojiContent(m)
                        isImage -> ImageContent(m)
                        file != null -> FileContent(m)
                        else -> TextWithMeta(
                            text = m.text,
                            who = if (out) XmppClient.selfName else m.sender ?: peerName,
                            textColor = if (out) c.bubbleOutText else c.bubbleInText,
                            linkColor = if (out && c.isDark) c.timeOut else c.accent,
                            nicks = mentionNicks,
                        ) {
                            if (m.reactions.isEmpty()) MessageMeta(m) else Spacer(Modifier.size(0.dp))
                        }
                    }
                    if (file == null && !m.isCall && !bigEmoji && !stranger) LinkPreviewFor(m.text, out)
                    if (m.reactions.isNotEmpty()) {
                        // реакции слева, время справа - в одной строке
                        val metaHere = isAudio || (file == null && !m.isCall && !bigEmoji)
                        Row(Modifier.layoutId(WIDE).then(inset).padding(top = 7.dp, bottom = if (media) 9.dp else 0.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
                            ReactionChips(m, onReact, Modifier.weight(1f, fill = false))
                            if (metaHere) Box(Modifier.padding(start = 10.dp)) { MessageMeta(m) }
                        }
                    }
                    // в группе не у всех нашлись ключи шифрования
                    m.missedNote?.let {
                        Text(it, color = if (bare) c.sub else c.timeOut, fontSize = 13.sp, lineHeight = 17.sp, modifier = inset.padding(top = 4.dp, bottom = if (media) 7.dp else 0.dp))
                    }
                    ReactionPicker(emojiPicker, onDismiss = { emojiPicker = false }, onPick = onReact)
                }
            }

            // реакции отдельной плашкой, под ними действия
            DropdownMenu(menu, { menu = false }, containerColor = Color.Transparent, shadowElevation = 0.dp, tonalElevation = 0.dp, shape = RoundedCornerShape(0.dp)) {
                fun pick(a: MsgAction) {
                    menu = false
                    onAction(a)
                }
                Column(Modifier.width(300.dp).padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!m.isCall && m.stanzaId != null) MenuPlate(26) {
                        Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                                QUICK_REACTIONS.forEach { emoji ->
                                    Text(emoji, fontSize = 25.sp, modifier = Modifier.clip(CircleShape).clickable { menu = false; onReact(emoji) }.padding(horizontal = 5.dp, vertical = 8.dp))
                                }
                            }
                            // любая реакция из всех эмодзи
                            IconBtn(Ico.DOWN, t("Все реакции"), tint = c.sub, icon = 19.dp) { menu = false; emojiPicker = true }
                        }
                    }
                    MenuPlate(22) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            if (!groupMode) m.statusNote?.let { note ->
                                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (m.status == MessageStatus.SENDING) Glyph(Ico.CLOCK, 16.dp, c.sub) else Ticks(m.status == MessageStatus.READ, if (m.status == MessageStatus.READ) c.accent else c.sub, 16.dp)
                                    Text(note, color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp))
                                }
                            }
                            if (m.isCall) MenuItem(Ico.PHONE, t("Перезвонить")) { pick(MsgAction.CALLBACK) }
                            else {
                                MenuItem(Ico.REPLY, t("Ответить")) { pick(MsgAction.REPLY) }
                                if (file?.url != null) MenuItem(Ico.SAVE, t("Скачать")) { pick(MsgAction.DOWNLOAD) }
                                if (isImage && !Stickers.has(m)) MenuItem(Ico.STICKER, t("В мои стикеры")) { pick(MsgAction.ADD_STICKER) }
                                MenuItem(Ico.COPY, if (file != null) t("Копировать ссылку") else t("Копировать")) { pick(MsgAction.COPY) }
                                if (file == null) MenuItem(Ico.TEXT, t("Выделить текст")) { pick(MsgAction.SELECT_TEXT) }
                                if (out && file == null) MenuItem(Ico.EDIT, t("Изменить")) { pick(MsgAction.EDIT) }
                                MenuItem(Ico.FORWARD, t("Переслать")) { pick(MsgAction.FORWARD) }
                                MenuItem(Ico.PIN, if (isPinned) t("Открепить") else t("Закрепить")) { pick(if (isPinned) MsgAction.UNPIN else MsgAction.PIN) }
                                MenuItem(Ico.SELECT, t("Выбрать")) { pick(MsgAction.SELECT) }
                            }
                            MenuItem(Ico.TRASH, t("Удалить"), c.danger) { pick(MsgAction.DELETE) }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun MenuPlate(round: Int, content: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(round.dp)).background(Tg.colors.up, RoundedCornerShape(round.dp)).clip(RoundedCornerShape(round.dp))) { content() }

/** Текст сообщения с обычным выделением: долгое нажатие, маркеры, «Копировать». */
@Composable
private fun SelectTextDialog(text: String, onDismiss: () -> Unit) {
    val c = Tg.colors
    val clipboard = LocalClipboardManager.current
    AppDialog(t("Выделить текст"), onDismiss, buttons = {
        WideButton(t("Копировать всё")) { clipboard.setText(AnnotatedString(text)); onDismiss() }
        WideButton(t("Закрыть"), kind = Kind.PLAIN, onClick = onDismiss)
    }) {
        androidx.compose.foundation.text.selection.SelectionContainer(Modifier.padding(top = 10.dp)) {
            Text(remember(text) { richText(text, c.textPrimary, c.accent) }, color = c.textPrimary, fontSize = 16.sp, lineHeight = 21.sp)
        }
    }
}

/** Шапка в режиме выделения: сколько выбрано, копировать, переслать, удалить. */
@Composable
private fun SelectionTopBar(count: Int, onClose: () -> Unit, onCopy: () -> Unit, onForward: () -> Unit, onDelete: () -> Unit) =
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(66.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ico.CLOSE, t("Отменить"), onClick = onClose)
        Text(count.toString(), color = Tg.colors.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 8.dp))
        IconBtn(Ico.COPY, t("Копировать"), onClick = onCopy)
        IconBtn(Ico.FORWARD, t("Переслать"), onClick = onForward)
        IconBtn(Ico.TRASH, t("Удалить"), tint = Tg.colors.danger, onClick = onDelete)
    }

/** Реакции под сообщением: «👍 2». Нажатие - поставить/снять свою. */
@Composable
private fun ReactionPicker(show: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    if (show) EmojiPickerSheet(onDismiss = onDismiss, onPick = { onDismiss(); onPick(it) })
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ReactionChips(
    m: Message,
    onReact: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Tg.colors
    val ink = if (m.outgoing) c.bubbleOutText else c.textPrimary
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        m.reactions.forEach { (emoji, who) ->
            val mine = "me" in who
            Row(
                Modifier.height(28.dp).clip(RoundedCornerShape(14.dp)).background(if (!mine) ink.copy(alpha = 0.09f) else if (m.outgoing) c.button else c.pill).clickable { onReact(emoji) }.padding(horizontal = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(emoji, fontSize = 15.sp)
                Text(who.size.toString(), fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = if (!mine) ink else if (m.outgoing) Color.White else c.accent, modifier = Modifier.padding(start = 5.dp))
            }
        }
    }
}

private const val WIDE = "wide"

/** Столбик, где строка [WIDE] тянется по самому широкому соседу: время встаёт к правому краю пузыря, а сам пузырь не растёт. */
@Composable
private fun BubbleColumn(content: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(content) { items, c ->
    val loose = c.copy(minWidth = 0, minHeight = 0)
    val rest = items.map { if (it.layoutId == WIDE) null else it.measure(loose) }
    val width = maxOf(c.minWidth, rest.maxOfOrNull { it?.width ?: 0 } ?: 0)
    val all = items.mapIndexed { i, it -> rest[i] ?: it.measure(loose.copy(minWidth = width)) }
    layout(maxOf(width, all.maxOfOrNull { it.width } ?: 0), all.sumOf { it.height }) {
        var y = 0
        all.forEach { it.placeRelative(0, y); y += it.height }
    }
}

/** Выбор чата, куда переслать. */
@Composable
private fun ForwardDialog(exclude: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val c = Tg.colors
    var q by remember { mutableStateOf("") }
    val list = XmppClient.chats.filter { it.id != exclude && !it.request && (q.isBlank() || it.contact.name.contains(q, true) || it.id.contains(q, true)) }
    BottomPanel(onDismiss) {
        SectionTitle(t("Переслать"), Modifier.padding(bottom = 10.dp))
        Field(q, { q = it }, t("Поиск"), Modifier.padding(horizontal = 16.dp), Ico.SEARCH, round = 25.dp)
        LazyColumn(Modifier.height(380.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list, key = { it.id }) { chat ->
                Row(Modifier.fillMaxWidth().clickable { onPick(chat.id) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (chat.id == XmppClient.myJid) SavedAvatar(44.dp) else Avatar(chat.contact.name, 44.dp, key = chat.contact.jid, image = chat.contact.avatar)
                    Text(if (chat.id == XmppClient.myJid) t(chat.contact.name) else chat.contact.name, color = c.textPrimary, fontSize = 16.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
                }
            }
        }
    }
}

/** Цитата внутри пузыря: полоска + имя + первая строка текста. */
@Composable
private fun ReplyQuote(name: String, text: String, out: Boolean, onClick: () -> Unit) {
    val c = Tg.colors
    val accent = if (out && c.isDark) c.timeOut else c.accent
    Row(
        Modifier
            .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(top = 1.dp, bottom = 5.dp)
            .height(IntrinsicSize.Min),
    ) {
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent, RoundedCornerShape(1.5.dp)),
        )
        Column(Modifier.padding(start = 9.dp, end = 4.dp)) {
            Text(name, color = accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                text,
                color = if (out) c.bubbleOutText else c.bubbleInText,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Запись о звонке: «Исходящий звонок», под ним стрелка + время и длительность,
 * справа - кнопка перезвонить. Стоит на стороне того, кто звонил.
 */
@Composable
private fun CallContent(m: Message, onCallBack: () -> Unit) {
    val c = Tg.colors
    val out = m.outgoing
    val video = m.text.startsWith("📹")
    val body = m.text.removePrefix("📹").removePrefix("📞").trim()
    // в базе запись о звонке хранится по-русски: распознаём по ней, а показываем перевод
    val rawTitle = body.substringBefore(" · ")
    val rawDetail = body.substringAfter(" · ", "").takeIf { it.isNotEmpty() }
    val title = tDyn(rawTitle)
    val detail = rawDetail?.let { tDyn(it) }
    val missed = rawTitle.startsWith("Пропущ")
    Row(Modifier.widthIn(min = 190.dp).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundBtn(if (video) Ico.VIDEO else Ico.PHONE, t("Перезвонить"), 44.dp, if (missed) c.danger.copy(alpha = 0.16f) else if (out) c.button else c.pill, if (missed) c.danger else if (out) Color.White else c.accent, onClick = onCallBack)
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = if (missed) c.danger else if (out) c.bubbleOutText else c.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Text(m.time + (detail?.let { ", $it" } ?: ""), color = if (out) c.timeOut else c.sub, fontSize = 13.5.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

@Composable
internal fun MessageMeta(m: Message, onImage: Boolean = false) {
    val c = Tg.colors
    val color = when {
        onImage -> Color.White
        m.outgoing -> c.timeOut
        else -> c.timeIn
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        // замочек - сообщение зашифровано OMEMO
        if (m.encrypted) Glyph(Ico.LOCK, 12.dp, color, Modifier.padding(end = 3.dp).semantics { contentDescription = t("Зашифровано") })
        if (m.silent) Glyph(Ico.BELL, 12.dp, color, Modifier.padding(end = 3.dp).semantics { contentDescription = t("Без звука") }, slash = true)
        if (m.edited) Text(t("изменено") + " ", fontSize = 12.5.sp, color = color)
        Text(m.time, fontSize = 12.5.sp, color = color)
        if (m.outgoing) {
            Spacer(Modifier.width(3.dp))
            if (m.status == MessageStatus.SENDING) Glyph(Ico.CLOCK, 13.dp, color) else Ticks(m.status == MessageStatus.READ, color, 13.dp)
        }
    }
}

/**
 * Текст + время в правом нижнем углу:
 * если время помещается в конце последней строки - ставим его туда, иначе переносим ниже.
 */
@Composable
private fun TextWithMeta(
    text: String,
    /** Кто написал - для «/me». */
    who: String,
    textColor: Color,
    linkColor: Color = textColor,
    nicks: List<String> = emptyList(),
    meta: @Composable () -> Unit,
) {
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // открытые спойлеры (по номеру в сообщении)
    val revealed = remember(text) { mutableStateListOf<Int>() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val linked = remember(text, who, linkColor, nicks, revealed.toList()) {
        val copyCode = { code: String ->
            clipboard.setText(AnnotatedString(code))
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, t("Код скопирован"), Toast.LENGTH_SHORT).show()
        }
        messageText(text, who, textColor, linkColor, nicks, revealed.toSet(), copyCode) { id -> if (id !in revealed) revealed.add(id) }
    }
    Layout(
        content = {
            Text(linked, color = textColor, fontSize = 16.sp, lineHeight = 21.sp, onTextLayout = { textLayout = it })
            meta()
        },
    ) { measurables, constraints ->
        val textP = measurables[0].measure(constraints.copy(minWidth = 0, minHeight = 0))
        val metaP = measurables[1].measure(Constraints())
        val tl = textLayout
        val gap = 10.dp.roundToPx()
        val lastLineWidth = if (tl != null && tl.lineCount > 0) {
            val last = tl.lineCount - 1
            (tl.getLineRight(last) - tl.getLineLeft(last)).toInt()
        } else textP.width

        val inline = lastLineWidth + gap + metaP.width <= constraints.maxWidth
        val width: Int
        val height: Int
        if (inline) {
            width = max(textP.width, lastLineWidth + gap + metaP.width)
            height = max(textP.height, metaP.height)
        } else {
            width = max(textP.width, metaP.width)
            height = textP.height + metaP.height
        }
        layout(width, height) {
            textP.place(0, 0)
            metaP.place(width - metaP.width, height - metaP.height)
        }
    }
}

/** Плашка над полем ввода: у собеседника появился незнакомый ключ. */
@Composable
private fun NewKeyBar(who: String, onLook: (() -> Unit)?, onAccept: () -> Unit) {
    val c = Tg.colors
    Column(Modifier.fillMaxWidth().background(c.surface).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Ico.KEY, 18.dp, c.accent)
            Text(t("Новый ключ шифрования: %s", who), color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
        }
        Text(
            t("Новое устройство, или приложение переустановлено. Если сомневаетесь, сверьте ключ при встрече или по звонку."),
            color = c.sub, fontSize = 13.5.sp, modifier = Modifier.padding(top = 3.dp),
        )
        Row(Modifier.offset(x = (-14).dp)) {
            LinkText(t("Понятно"), onClick = onAccept)
            if (onLook != null) LinkText(t("Посмотреть ключ"), onClick = onLook)
        }
    }
}

/** Плашка над полем ввода: ключей собеседника нет, сообщения ждут. */
@Composable
private fun NoKeysBar(onPlain: () -> Unit) {
    val c = Tg.colors
    Column(Modifier.fillMaxWidth().background(c.surface).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(Ico.LOCK, 18.dp, c.danger)
            Text(t("Нет ключей шифрования, сообщения ждут"), color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
        }
        Text(
            t("Собеседник ещё не подтвердил контакт, или его приложение не умеет шифровать."),
            color = c.sub, fontSize = 13.5.sp, modifier = Modifier.padding(top = 3.dp),
        )
        LinkText(t("Писать без шифрования"), Modifier.offset(x = (-14).dp), onClick = onPlain)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InputBar(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    replyTo: Message?,
    editing: Message?,
    peerName: String,
    focusRequester: FocusRequester,
    hint: String,
    onAttach: () -> Unit,
    emojiPanel: Boolean,
    onToggleEmoji: () -> Unit,
    onPickEmoji: (String) -> Unit,
    circleMode: Boolean,
    recording: RecState?,
    onRecordTap: () -> Unit,
    onRecordStart: () -> Unit,
    onRecordDrag: (Float) -> Unit,
    onRecordEnd: (cancelled: Boolean) -> Unit,
    onCancel: () -> Unit,
    onSend: () -> Unit,
    onSendLater: () -> Unit = {},
    onSendSilent: () -> Unit = {},
    onPickSticker: (java.io.File) -> Unit = {},
    mentionCandidates: List<GroupMember> = emptyList(),
) {
    val c = Tg.colors
    // меню выделения с форматированием (жирный, курсив, код, зачёркнутый, спойлер)
    val view = LocalView.current
    val toolbar = remember(view) { FormattingTextToolbar(view) }
    toolbar.onFormat = { mk -> TextFieldValueWrap(value, mk)?.let(onValueChange) }
    // «@» в группе - подсказка участников
    val mention: Pair<Int, String>? = remember(value, mentionCandidates) {
        runCatching {
            val txt = value.text
            val cur = value.selection.start
            if (mentionCandidates.isEmpty() || !value.selection.collapsed || cur <= 0 || cur > txt.length) return@runCatching null
            var k = cur - 1
            while (k >= 0 && (txt[k].isLetterOrDigit() || txt[k] in "_.-")) k--
            if (k >= 0 && txt[k] == '@' && (k == 0 || txt[k - 1].isWhitespace())) k to txt.substring(k + 1, cur) else null
        }.getOrNull()
    }
    val suggestions = mention?.let { (_, q) ->
        mentionCandidates
            .filter { it.nick.startsWith(q, ignoreCase = true) || (q.length > 1 && it.nick.contains(q, ignoreCase = true)) }
            .sortedBy { !it.nick.startsWith(q, ignoreCase = true) }
            .take(5)
    }.orEmpty()
    val glassBar = LocalChatGlass.current
    val barShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (glassBar != null) Modifier.onSizeChanged { glassBar.height = it.height }.clip(barShape)
                    .liquidGlass(glassBar.backdrop, c.surface, 28.dp).edge(barShape, c.divider)
                else Modifier.background(c.surface),
            )
            .navigationBarsPadding()
            .imePadding(),
    ) {
        if (suggestions.isNotEmpty() && mention != null) {
            Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp).clip(RoundedCornerShape(18.dp)).background(c.field).padding(vertical = 4.dp)) {
                suggestions.forEach { m ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    val (start, q) = mention
                                    val txt = value.text
                                    val st = start.coerceIn(0, txt.length)
                                    val end = (st + 1 + q.length).coerceIn(st, txt.length)
                                    val insert = "@" + m.nick + " "
                                    val newText = txt.substring(0, st) + insert + txt.substring(end)
                                    onValueChange(TextFieldValue(newText, TextRange(st + insert.length)))
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LaunchedEffect(m.jid) { XmppClient.requestMemberAvatar(m.jid) }
                        Avatar(m.nick, 34.dp, key = m.jid ?: m.nick, image = XmppClient.memberAvatar(m.jid))
                        Spacer(Modifier.width(12.dp))
                        Text(m.nick, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        if (m.online) Text(t("в сети"), color = c.accent, fontSize = 13.sp)
                    }
                }
            }
        }
        // выделили текст - панель форматирования
        if (!value.selection.collapsed && value.text.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                @Composable
                fun FormatButton(label: String, style: SpanStyle, mk: String, hint: String) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { TextFieldValueWrap(value, mk)?.let(onValueChange) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString { withStyle(style) { append(label) } },
                            color = c.accent,
                            fontSize = 17.sp,
                            modifier = Modifier.semantics { contentDescription = hint },
                        )
                    }
                }
                FormatButton("B", SpanStyle(fontWeight = FontWeight.Bold), "*", t("Жирный"))
                FormatButton("I", SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), "_", t("Курсив"))
                FormatButton("</>", SpanStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), "`", t("Моноширинный"))
                FormatButton("S", SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough), "~", t("Зачёркнутый"))
                FormatButton("▒▒", SpanStyle(), "||", t("Спойлер"))
            }
        }
        // Плашка «Ответ …» / «Редактирование» над полем ввода
        val target = editing ?: replyTo
        if (target != null) Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp).clip(RoundedCornerShape(18.dp)).background(c.field).padding(start = 15.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(if (editing != null) Ico.EDIT else Ico.REPLY, 20.dp, c.accent)
            Column(Modifier.weight(1f).padding(start = 14.dp, top = 7.dp, bottom = 7.dp)) {
                Text(
                    when {
                        editing != null -> t("Редактирование")
                        target.outgoing -> t("Ответ себе")
                        else -> t("Ответ %s", target.sender ?: peerName)
                    },
                    color = c.accent, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(target.preview, color = c.textPrimary, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            }
            IconBtn(Ico.CLOSE, t("Отмена"), tint = c.sub, size = 42.dp, icon = 18.dp, onClick = onCancel)
        }

        // Кнопка записи всегда остаётся на месте (иначе оборвётся удержание пальцем),
        // а поле ввода на время записи заменяется полосой с таймером.
        Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(end = 56.dp).clip(RoundedCornerShape(25.dp)).background(c.field).defaultMinSize(minHeight = 50.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (recording != null) RecordingBar(recording.startedAt, recording.dragX)
                else {
                    Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                        IconBtn(Ico.SMILE, if (emojiPanel) t("Клавиатура") else t("Эмодзи"), tint = if (emojiPanel) c.accent else c.sub, onClick = onToggleEmoji)
                    }
                    CompositionLocalProvider(LocalTextToolbar provides toolbar) {
                        BasicTextField(
                            value = value,
                            onValueChange = onValueChange,
                            modifier = Modifier.weight(1f).padding(vertical = 14.dp).focusRequester(focusRequester),
                            textStyle = TextStyle(fontSize = 16.5.sp, color = c.textPrimary, fontFamily = AppFont),
                            cursorBrush = SolidColor(c.accent),
                            maxLines = 6,
                            decorationBox = { inner ->
                                Box {
                                    if (value.text.isEmpty()) Text(hint, color = c.sub, fontSize = 16.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    inner()
                                }
                            },
                        )
                    }
                    if (editing == null) Box(Modifier.size(50.dp), contentAlignment = Alignment.Center) { IconBtn(Ico.CLIP, t("Прикрепить"), tint = c.sub, onClick = onAttach) } else Spacer(Modifier.width(14.dp))
                }
            }
            Box(Modifier.align(Alignment.BottomEnd)) {
                when {
                    editing != null -> RoundBtn(Ico.CHECK, t("Сохранить"), 50.dp, c.button, Color.White, onClick = onSend)
                    recording == null && value.text.isNotBlank() -> Box {
                        var sendMenu by remember { mutableStateOf(false) }
                        // долгое нажатие на «Отправить» - без звука или позже
                        Box(
                            Modifier.size(50.dp).clip(CircleShape).background(c.button).combinedClickable(onClick = onSend, onLongClick = { sendMenu = true }).semantics { contentDescription = t("Отправить") },
                            contentAlignment = Alignment.Center,
                        ) { Glyph(Ico.SEND, 22.dp, Color.White) }
                        Menu(sendMenu, { sendMenu = false }) {
                            MenuItem(Ico.BELL, t("Отправить без звука"), slash = true) { sendMenu = false; onSendSilent() }
                            MenuItem(Ico.CLOCK, t("Отправить позже")) { sendMenu = false; onSendLater() }
                        }
                    }
                    else -> RecordButton(circleMode = circleMode, recording = recording, onTap = onRecordTap, onStart = onRecordStart, onDrag = onRecordDrag, onEnd = onRecordEnd)
                }
            }
        }
        // панель эмодзи вместо клавиатуры
        if (emojiPanel && recording == null) EmojiStickerPanel(onPickEmoji = onPickEmoji, onPickSticker = onPickSticker, height = 300.dp)
    }
}

/**
 * Кнопка микрофона или камеры: короткое нажатие - переключить голос/видео,
 * удержание - запись, отпустить - отправить, увести влево - отменить.
 */
@Composable
private fun RecordButton(
    circleMode: Boolean,
    recording: RecState?,
    onTap: () -> Unit,
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: (cancelled: Boolean) -> Unit,
) {
    val c = Tg.colors
    val tap by rememberUpdatedState(onTap)
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val icon = if (circleMode) Ico.VIDEO else Ico.MIC
    val label = if (circleMode) t("Видеосообщение") else t("Голосовое сообщение")
    Box(
        Modifier
            .size(50.dp)
            .semantics { contentDescription = label }
            .pointerInput(Unit) {
                val cancelPx = 120.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // отпустили быстро - это просто нажатие
                    val up = withTimeoutOrNull(250) { waitForUpOrCancellation() }
                    if (up != null) {
                        tap()
                        return@awaitEachGesture
                    }
                    start()
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val dx = (change.position.x - down.position.x).coerceAtMost(0f)
                        drag(dx)
                        if (dx < -cancelPx) cancelled = true
                        if (!change.pressed) break
                        change.consume()
                    }
                    end(cancelled)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // при записи - большой круг под пальцем, едет влево вместе с ним
        if (recording != null) Box(
            Modifier.requiredSize(76.dp).offset { IntOffset(recording.dragX.roundToInt(), 0) }.background(c.button, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Glyph(icon, 30.dp, Color.White) }
        else Box(Modifier.fillMaxSize().background(c.pill, CircleShape), contentAlignment = Alignment.Center) { Glyph(icon, 22.dp, c.accent) }
    }
}

/** Плеер голосового под шапкой: пауза, автор, время, скорость, закрыть. */
@Composable
private fun AudioPlayerBar(m: Message, author: String, onOpen: () -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    val playing = Playback.isPlaying && Playback.currentId == m.id
    TopPlate(onOpen) {
        RoundBtn(if (playing) Ico.PAUSE else Ico.PLAY, if (playing) t("Пауза") else t("Слушать"), 38.dp, c.button, Color.White) { m.file?.playSource?.let { Playback.toggle(context, m.id, it) } }
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 7.dp, bottom = 7.dp)) {
            Text(author, color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t("в %s", m.time), color = c.sub, fontSize = 13.5.sp, maxLines = 1)
        }
        SpeedChip()
        IconBtn(Ico.CLOSE, t("Закрыть"), tint = c.sub, size = 42.dp, icon = 18.dp) { Playback.stop() }
    }
}
