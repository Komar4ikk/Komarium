package com.yarthorn.messenger.ui.profile

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.yarthorn.messenger.calls.CallManager
import com.yarthorn.messenger.data.Attachment
import com.yarthorn.messenger.data.Omemo
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.chat.ImageViewer
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.contacts.presence
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.settings.ChatSoundRow
import com.yarthorn.messenger.ui.settings.KeyRow
import com.yarthorn.messenger.ui.theme.Tg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Мой профиль: фото и имя, которые увидят контакты. */
@Composable
fun MyProfileScreen(onBack: () -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var name by rememberSaveable { mutableStateOf(XmppClient.myName) }
    var viewer by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) XmppClient.publishAvatar(uri) }
    fun choose() = pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    val changed = name.isNotBlank() && name.trim() != XmppClient.myName
    CardsScreen(t("Мой профиль"), onBack) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(
                XmppClient.myName.ifEmpty { t("Я") }, 110.dp, image = XmppClient.myAvatar,
                modifier = Modifier.clip(CircleShape).clickable { if (XmppClient.myAvatar != null) viewer = true else choose() },
            )
            Row(Modifier.padding(top = 6.dp)) {
                LinkText(t("Выбрать фото")) { choose() }
                if (XmppClient.myAvatar != null) LinkText(t("Удалить фото"), color = c.danger) { XmppClient.removeAvatar() }
            }
        }
        Card {
            Field(name, { name = it.take(64) }, t("Ваше имя"), Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Ico.USER)
            MenuRow(Ico.LINK, XmppClient.myJid, t("Нажмите, чтобы скопировать"), onClick = {
                clipboard.setText(AnnotatedString(XmppClient.myJid))
                Toast.makeText(context, t("Адрес скопирован"), Toast.LENGTH_SHORT).show()
            })
        }
        if (changed) WideButton(t("Сохранить имя")) { XmppClient.updateMyName(name) }
        Hint(t("Имя и фото видят ваши контакты в любом XMPP-приложении."))
    }
    if (viewer) XmppClient.myAvatar?.let { ImageViewer(Attachment(null, "avatar.jpg", 0, "image/jpeg", it)) { viewer = false } }
}

/** Лицо профиля: фото, имя и строка под ним. */
@Composable
fun Face(name: String, image: String?, sub: String, live: Boolean = false, onPhoto: (() -> Unit)? = null) {
    val c = Tg.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(name, 106.dp, image = image, modifier = if (onPhoto != null) Modifier.clip(CircleShape).clickable(onClick = onPhoto) else Modifier)
        Text(name, color = c.textPrimary, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 14.dp, start = 20.dp, end = 20.dp))
        Text(sub, color = if (live) c.accent else c.sub, fontSize = 15.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

/** Плитка действия под именем: позвонить, видео, без звука. */
@Composable
fun RowScope.ActionTile(ico: Ico, title: String, slash: Boolean = false, onClick: () -> Unit) {
    val c = Tg.colors
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(c.surface).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(ico, 23.dp, c.accent, slash = slash)
        Text(title, color = c.accent, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 5.dp))
    }
}

/** Строка шифрования в профиле человека или группы. */
@Composable
fun OmemoRow(chatId: String, on: Boolean, unsupported: String) {
    val support = Omemo.supported[chatId]
    SwitchRow(
        Ico.LOCK, t("Шифрование OMEMO"), on,
        when {
            !on -> t("Выключено: сообщения идут открытым текстом")
            support == true -> t("Сообщения и файлы шифруются")
            support == false -> unsupported
            else -> t("Проверяем…")
        },
    ) { XmppClient.setChatOmemo(chatId, it) }
}

/** Профиль собеседника. */
@Composable
fun ContactProfileScreen(chatId: String, onBack: () -> Unit, onOpenMedia: () -> Unit = {}, onGone: () -> Unit = onBack) {
    val c = Tg.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val chat = XmppClient.chat(chatId)
    var renaming by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf(false) }
    var ownKey by remember { mutableStateOf<String?>(null) }
    var peerKeys by remember { mutableStateOf<List<String>>(emptyList()) }

    // отпечатки ключей и поддержка OMEMO - сетевые запросы, в фоне
    LaunchedEffect(chatId) {
        withContext(Dispatchers.IO) {
            if (Omemo.ready) Omemo.contactSupports(chatId)
            val own = Omemo.ownFingerprint()
            val peer = Omemo.fingerprints(chatId)
            withContext(Dispatchers.Main) { ownKey = own; peerKeys = peer }
        }
    }

    var video by remember { mutableStateOf(false) }
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (granted(Manifest.permission.RECORD_AUDIO) && (!video || granted(Manifest.permission.CAMERA))) CallManager.startCall(context, chatId, video)
    }
    fun call(withVideo: Boolean) {
        video = withVideo
        val needed = (listOf(Manifest.permission.RECORD_AUDIO) + if (withVideo) listOf(Manifest.permission.CAMERA) else emptyList()).filter { !granted(it) }
        if (needed.isEmpty()) CallManager.startCall(context, chatId, withVideo) else askPermissions.launch(needed.toTypedArray())
    }

    CardsScreen("", onBack) {
        val contact = chat?.contact ?: return@CardsScreen
        val me = chatId == XmppClient.myJid
        Face(if (me) t(contact.name) else contact.name, contact.avatar, contact.presence(), contact.online && chatId !in com.yarthorn.messenger.data.Blocked, onPhoto = contact.avatar?.let { { viewer = true } })
        if (!me) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionTile(Ico.PHONE, t("Позвонить")) { call(false) }
            ActionTile(Ico.VIDEO, t("Видео")) { call(true) }
            ActionTile(Ico.BELL, if (chat.muted) t("Со звуком") else t("Без звука"), slash = !chat.muted) { XmppClient.setChatMuted(chatId, !chat.muted) }
        }
        Card {
            MenuRow(Ico.USER, contact.jid, t("Нажмите, чтобы скопировать"), onClick = {
                clipboard.setText(AnnotatedString(contact.jid))
                Toast.makeText(context, t("Адрес скопирован"), Toast.LENGTH_SHORT).show()
            })
            if (!me) MenuRow(Ico.EDIT, t("Переименовать"), t("Имя видно только вам"), onClick = { renaming = true })
            ChatSoundRow(chatId)
        }
        Card { MenuRow(Ico.PHOTO, t("Медиа, файлы и ссылки"), arrow = true, onClick = onOpenMedia) }
        Card {
            OmemoRow(
                chatId, chat.omemo,
                if (com.yarthorn.messenger.data.AppSettings.plainOk(chatId)) t("У собеседника нет ключей, сообщения идут открытым текстом")
                else t("У собеседника нет ключей, сообщения ждут"),
            )
            peerKeys.forEachIndexed { i, key -> KeyRow(if (com.yarthorn.messenger.data.KeyWatch.isFresh(chatId, key)) t("Новый ключ собеседника") else if (peerKeys.size > 1) t("Ключ собеседника (устройство %s)", i + 1) else t("Ключ собеседника"), key) }
            ownKey?.let { KeyRow(t("Ваш ключ"), it) }
        }
        if (peerKeys.isNotEmpty()) Hint(t("Сверьте ключи с собеседником при встрече или по звонку, чтобы убедиться, что переписку никто не перехватывает."))
        Card {
            MenuRow(Ico.TRASH, t("Очистить историю"), t("Только у вас"), color = c.danger, onClick = { clearing = true })
            if (!me && !chat.request) {
                val blocked = chatId in com.yarthorn.messenger.data.Blocked
                if (chat.isContact) MenuRow(Ico.USER, t("Удалить контакт"), color = c.danger, onClick = { deleting = true })
                else MenuRow(Ico.PLUS, t("Добавить в контакты"), onClick = { XmppClient.addContact(chatId) })
                MenuRow(Ico.BAN, if (blocked) t("Разблокировать") else t("Заблокировать"), color = if (blocked) c.textPrimary else c.danger, onClick = { if (blocked) XmppClient.setBlocked(chatId, false) else blocking = true })
            }
        }
    }

    val contact = chat?.contact ?: return
    if (deleting) com.yarthorn.messenger.ui.contacts.DeleteContactDialog(chat, { deleting = false }, onGone)
    if (blocking) com.yarthorn.messenger.ui.contacts.BlockDialog(chat, { blocking = false })
    if (renaming) RenameDialog(t("Имя контакта"), contact.name, { renaming = false }) { XmppClient.renameContact(contact.jid, it) }
    if (clearing) Confirm(t("Очистить историю?"), t("Все сообщения с %s удалятся у вас. У собеседника они останутся.", contact.name), t("Очистить"), { clearing = false }) { XmppClient.clearHistory(contact.jid) }
    if (viewer) contact.avatar?.let { ImageViewer(Attachment(null, "avatar.jpg", 0, "image/jpeg", it)) { viewer = false } }
}

@Composable
fun RenameDialog(title: String, current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(current) }
    AppDialog(title, onDismiss, buttons = {
        WideButton(t("Сохранить"), enabled = name.isNotBlank()) { onSave(name); onDismiss() }
        WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
    }) {
        Spacer(Modifier.height(14.dp))
        Field(name, { name = it.take(64) }, title)
    }
}
