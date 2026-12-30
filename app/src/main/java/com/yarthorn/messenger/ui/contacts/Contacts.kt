package com.yarthorn.messenger.ui.contacts

import com.yarthorn.messenger.ui.theme.LocalDockInset
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yarthorn.messenger.calls.CallManager
import com.yarthorn.messenger.data.Blocked
import com.yarthorn.messenger.data.Contact
import com.yarthorn.messenger.data.Message
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatDay
import com.yarthorn.messenger.data.formatLastSeen
import com.yarthorn.messenger.ui.chats.NewChatDialog
import com.yarthorn.messenger.ui.chats.SearchTopBar
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.i18n.tDyn
import com.yarthorn.messenger.ui.theme.Tg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** «в сети», «был(а) в 21:06» или адрес, если про человека ничего не известно. */
fun Contact.presence(): String = if (jid in Blocked) t("Заблокирован") else if (online) t("в сети") else XmppClient.lastSeen[jid]?.let { formatLastSeen(it) } ?: jid

/** Строка человека: фото, имя и строка под ним. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PersonRow(
    name: String, image: String?, sub: String, live: Boolean = false, color: Color = Tg.colors.textPrimary, padH: Int = 16, avatarName: String = name,
    onLongClick: (() -> Unit)? = null, onClick: (() -> Unit)?, trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = Tg.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick) else Modifier).padding(horizontal = padH.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(avatarName, 46.dp, image = image)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = color, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = if (live) c.accent else c.sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        trailing()
    }
}

/** Вкладка «Контакты»: сначала те, кто в сети. */
@Composable
fun ContactsTab(searching: Boolean, onSearching: (Boolean) -> Unit, onOpenChat: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    fun close() { onSearching(false); q = "" }
    BackHandler(enabled = searching) { close() }
    if (adding) NewChatDialog({ adding = false }) { adding = false; onOpenChat(it) }
    val contacts = XmppClient.chats
        .filter { it.id != XmppClient.myJid && !it.isGroup && it.isContact && !it.request }
        .filter { q.isBlank() || it.contact.name.contains(q, true) || it.id.contains(q, true) }
        .sortedWith(compareByDescending<com.yarthorn.messenger.data.Chat> { it.contact.online }.thenBy { it.contact.name.lowercase() })
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (searching) SearchTopBar(q, { q = it }) { close() }
            else BigTitle(t("Контакты")) { IconBtn(Ico.SEARCH, t("Поиск")) { onSearching(true) } }
            Box(Modifier.weight(1f).fillMaxWidth().panel()) {
                if (contacts.isEmpty()) EmptyNote(if (q.isBlank()) t("Контактов пока нет.\nНажмите на плюс внизу") else t("Ничего не найдено"))
                else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 84.dp + LocalDockInset.current)) {
                    items(contacts, key = { it.id }) { chat ->
                        var menu by remember { mutableStateOf(false) }
                        var deleting by remember { mutableStateOf(false) }
                        var blocking by remember { mutableStateOf(false) }
                        val blocked = chat.id in Blocked
                        Box {
                            PersonRow(
                                chat.contact.name, chat.contact.avatar, chat.contact.presence(), chat.contact.online && !blocked,
                                onLongClick = { menu = true }, onClick = { onOpenChat(chat.id) },
                            )
                            Menu(menu, { menu = false }) {
                                MenuItem(Ico.BAN, if (blocked) t("Разблокировать") else t("Заблокировать")) { menu = false; if (blocked) XmppClient.setBlocked(chat.id, false) else blocking = true }
                                MenuItem(Ico.TRASH, t("Удалить контакт"), Tg.colors.danger) { menu = false; deleting = true }
                            }
                        }
                        if (deleting) DeleteContactDialog(chat, { deleting = false })
                        if (blocking) BlockDialog(chat, { blocking = false })
                    }
                }
            }
        }
        if (!searching) Fab(Ico.PLUS, t("Добавить контакт"), Modifier.align(Alignment.BottomEnd).padding(16.dp).padding(bottom = LocalDockInset.current)) { adding = true }
    }
}

private class CallLine(val title: String, val text: String, val video: Boolean, val missed: Boolean)

/** «📞 Исходящий звонок · 1:23» из базы (там всегда по-русски) → «Исходящий, 1:23, в 19:40». */
private fun describe(m: Message): CallLine {
    val video = m.text.startsWith("📹")
    val body = m.text.removePrefix("📹").removePrefix("📞").trim()
    val head = body.substringBefore(" · ")
    val detail = body.substringAfter(" · ", "").takeIf { it.isNotEmpty() }
    val missed = head.startsWith("Пропущ")
    val kind = when {
        missed -> t("Пропущенный")
        head.startsWith("Отклон") -> t("Отклонённый")
        m.outgoing -> t("Исходящий")
        else -> t("Входящий")
    }
    return CallLine(kind, listOfNotNull(kind, detail?.let { tDyn(it) }, m.time).joinToString(", "), video, missed)
}

/** Вкладка «Звонки»: журнал по дням, трубка справа - перезвонить. */
@Composable
fun CallsTab() {
    val c = Tg.colors
    val context = LocalContext.current
    var log by remember { mutableStateOf<List<Pair<String, Message>>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    LaunchedEffect(refresh) { log = withContext(Dispatchers.IO) { XmppClient.callLog() } }

    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val (jid, video) = pending ?: return@rememberLauncherForActivityResult
        if (granted(Manifest.permission.RECORD_AUDIO) && (!video || granted(Manifest.permission.CAMERA))) CallManager.startCall(context, jid, video)
    }
    fun call(jid: String, video: Boolean) {
        val needed = (listOf(Manifest.permission.RECORD_AUDIO) + if (video) listOf(Manifest.permission.CAMERA) else emptyList()).filter { !granted(it) }
        if (needed.isEmpty()) CallManager.startCall(context, jid, video) else {
            pending = jid to video
            askPermissions.launch(needed.toTypedArray())
        }
    }

    Column(Modifier.fillMaxSize()) {
        BigTitle(t("Звонки"))
        Box(Modifier.weight(1f).fillMaxWidth().panel()) {
            val list = log ?: return@Box
            if (list.isEmpty()) EmptyNote(t("Звонков пока не было.\nПозвонить можно из любого чата: трубка вверху."))
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp + LocalDockInset.current)) {
                list.groupBy { formatDay(it.second.timestamp) }.forEach { (day, calls) ->
                    item(key = day) { SectionTitle(day, Modifier.padding(top = 6.dp, bottom = 4.dp)) }
                    items(calls, key = { it.second.id }) { (jid, m) ->
                        val contact = XmppClient.chat(jid)?.contact
                        val line = describe(m)
                        PersonRow(contact?.name ?: jid.substringBefore('@'), contact?.avatar, line.text, color = if (line.missed) c.danger else c.textPrimary, onClick = { call(jid, line.video) }) {
                            IconBtn(if (line.video) Ico.VIDEO else Ico.PHONE, t("Перезвонить"), tint = c.accent) { call(jid, line.video) }
                        }
                    }
                }
            }
        }
    }
}
