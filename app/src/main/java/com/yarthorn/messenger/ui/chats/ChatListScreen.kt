package com.yarthorn.messenger.ui.chats

import com.yarthorn.messenger.ui.theme.screenBg
import com.yarthorn.messenger.ui.theme.glassCard
import com.yarthorn.messenger.ui.theme.LocalDockInset
import com.yarthorn.messenger.ui.theme.edge
import com.yarthorn.messenger.ui.theme.Look
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.data.Chat
import com.yarthorn.messenger.data.ConnState
import com.yarthorn.messenger.data.Updates
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.contacts.RequestsRow
import com.yarthorn.messenger.ui.groups.JoinGroupDialog
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg

private enum class Filter(val title: String) { ALL("Все"), UNREAD("Непрочитанные"), GROUPS("Группы") }

/** С какого числа чатов показывать «Все, Непрочитанные, Группы»: в коротком списке они только мешают. */
private const val FILTERS_FROM = 8

/** Вкладка «Чаты»: поиск, фильтры, архив строкой сверху, кнопка с карандашом. */
@Composable
fun ChatsTab(searching: Boolean, onSearching: (Boolean) -> Unit, open: (String) -> Unit, onOpenChat: (String) -> Unit, onOpenMessage: (String, Long) -> Unit) {
    val c = Tg.colors
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var newChat by rememberSaveable { mutableStateOf(false) }
    var joining by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    fun closeSearch() { onSearching(false); query = "" }
    BackHandler(enabled = searching) { closeSearch() }

    if (searching) {
        Column(Modifier.fillMaxSize().screenBg(c.base)) {
            SearchTopBar(query, { query = it }) { closeSearch() }
            SearchResults(query, Modifier.weight(1f).panel(), onOpenChat, onOpenMessage)
        }
        return
    }

    val requests = XmppClient.chats.count { it.request }
    val chats = XmppClient.chats.filter { !it.archived && !it.request }
    val archived = XmppClient.chats.filter { it.archived && !it.request }
    val withFilters = chats.size >= FILTERS_FROM
    if (!withFilters && filter != Filter.ALL) filter = Filter.ALL
    val shown = when (filter) {
        Filter.ALL -> chats
        Filter.UNREAD -> chats.filter { it.unread > 0 }
        Filter.GROUPS -> chats.filter { it.isGroup }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SearchPlate(Modifier.statusBarsPadding().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)) { onSearching(true) }
            if (withFilters) Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter.entries.forEach { f -> Chip(t(f.title), f == filter) { filter = f } }
            }
            Updates.banner?.let { UpdateBanner(it) }
            Box(Modifier.weight(1f).fillMaxWidth().panel()) {
                when {
                    chats.isEmpty() && archived.isEmpty() && requests == 0 -> EmptyNote(
                        if (XmppClient.state == ConnState.ONLINE) t("Чатов пока нет.\nНажмите на карандаш внизу") else t("Загрузка контактов…"),
                    )
                    shown.isEmpty() && filter != Filter.ALL -> EmptyNote(if (filter == Filter.UNREAD) t("Всё прочитано") else t("Групп пока нет"))
                    else -> ChatList(shown, if (filter == Filter.ALL) archived else emptyList(), if (filter == Filter.ALL) requests else 0, { open("requests") }, { open("archive") }, onOpenChat)
                }
            }
        }
        Fab(Ico.EDIT, t("Новый чат или группа"), Modifier.align(Alignment.BottomEnd).padding(16.dp).padding(bottom = LocalDockInset.current)) { adding = true }
    }

    if (adding) BottomPanel({ adding = false }) {
        MenuRow(Ico.CHATS, t("Новый чат"), t("По адресу или из контактов"), onClick = { adding = false; newChat = true })
        MenuRow(Ico.PEOPLE, t("Новая группа"), t("Участников выберете из контактов"), onClick = { adding = false; open("newgroup") })
        MenuRow(Ico.LINK, t("Вступить в группу"), t("По адресу группы"), onClick = { adding = false; joining = true })
        MenuRow(Ico.BOOKMARK, t("Избранное"), t("Заметки для себя, видны на всех ваших устройствах"), onClick = { adding = false; onOpenChat(XmppClient.openSaved()) })
    }
    if (newChat) NewChatDialog({ newChat = false }) { newChat = false; onOpenChat(it) }
    if (joining) JoinGroupDialog({ joining = false }) { joining = false; onOpenChat(it) }
}

/** «Вышла версия 1.1.0»: нажатие открывает страницу выпуска, крестик убирает полоску до следующей версии. */
@Composable
private fun UpdateBanner(version: String) {
    val c = Tg.colors
    val uri = LocalUriHandler.current
    Row(
        Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.pill)
            .clickable { runCatching { uri.openUri(Updates.url) } }.padding(start = 17.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(Ico.SAVE, 20.dp, c.accent)
        Text(t("Вышла версия %s. Скачать", version), color = c.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 14.dp))
        IconBtn(Ico.CLOSE, t("Скрыть"), tint = c.accent, icon = 18.dp) { Updates.hide() }
    }
}

/** Строка поиска в списке чатов. Пока нет связи, говорит об этом. */
@Composable
private fun SearchPlate(modifier: Modifier, onClick: () -> Unit) {
    val c = Tg.colors
    val online = XmppClient.state == ConnState.ONLINE
    Row(
        modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp)).background(c.card).clickable(onClick = onClick).padding(horizontal = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (online) Glyph(Ico.SEARCH, 20.dp, c.sub) else CircularProgressIndicator(color = c.accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(14.dp))
        Text(if (online) t("Поиск") else t("Соединение…"), color = c.sub, fontSize = 16.sp)
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    val c = Tg.colors
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) c.pill else c.card).clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) c.accent else c.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ChatList(chats: List<Chat>, archived: List<Chat>, requests: Int, onRequests: () -> Unit, onArchive: () -> Unit, onOpenChat: (String) -> Unit) {
    val listState = rememberLazyListState()
    // скрытый архив: тянем список вниз - появляется; прокрутили дальше - снова прячется
    var reveal by remember { mutableStateOf(false) }
    var seen by remember { mutableStateOf(false) }
    val pull = remember {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                    if (pulled > 140f && AppSettings.archiveHidden) reveal = true
                } else if (consumed.y < 0f || available.y < 0f) pulled = 0f
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity { pulled = 0f; return Velocity.Zero }
        }
    }
    LaunchedEffect(reveal) { if (reveal) { listState.animateScrollToItem(0); seen = true } }
    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (reveal && seen && listState.firstVisibleItemIndex > 0) { reveal = false; seen = false }
    }
    LazyColumn(Modifier.fillMaxSize().nestedScroll(pull), listState, contentPadding = PaddingValues(top = 6.dp, bottom = 84.dp + LocalDockInset.current)) {
        if (requests > 0) item(key = "requests") { RequestsRow(requests, onRequests) }
        if (archived.isNotEmpty() && (!AppSettings.archiveHidden || reveal)) item(key = "archive") {
            ArchiveRow(archived, onArchive) { hide -> AppSettings.updateArchiveHidden(hide); reveal = false }
        }
        items(chats, key = { it.id }) { chat -> ChatRow(chat) { onOpenChat(chat.id) } }
    }
}

/** Строка «Архив» в начале списка. Долгое нажатие - скрыть или закрепить. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArchiveRow(archived: List<Chat>, onClick: () -> Unit, onSetHidden: (Boolean) -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val unread = archived.sumOf { it.unread }
    Box {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { menu = true }).height(46.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(54.dp), contentAlignment = Alignment.Center) { Glyph(Ico.ARCHIVE, 21.dp, c.sub) }
            Spacer(Modifier.width(14.dp))
            Text(t("Архив"), color = c.sub, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
            if (unread > 0) UnreadBadge(unread, muted = true) else Text(archived.size.toString(), color = c.sub, fontSize = 13.sp)
        }
        Menu(menu, { menu = false }) {
            if (AppSettings.archiveHidden) MenuItem(Ico.PIN, t("Закрепить в списке чатов")) { menu = false; onSetHidden(false) }
            else MenuItem(Ico.EYE, t("Скрыть архив"), slash = true) {
                menu = false
                onSetHidden(true)
                Toast.makeText(context, t("Архив скрыт. Потяните список чатов вниз, чтобы его открыть"), Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** Архив: те же строки чатов, но только архивные. */
@Composable
fun ArchiveScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    val list = XmppClient.chats.filter { it.archived && !it.request }
    LaunchedEffect(list.isEmpty()) { if (list.isEmpty()) onBack() }
    Column(Modifier.fillMaxSize().screenBg(Tg.colors.base)) {
        TopBar(t("Архив"), onBack)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().panel(), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)) {
            items(list, key = { it.id }) { chat -> ChatRow(chat) { onOpenChat(chat.id) } }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(chat: Chat, onClick: () -> Unit) {
    val c = Tg.colors
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val typing = XmppClient.typing[chat.id] == true
    val loud = chat.unread > 0 && !chat.muted
    Box {
        val shape = RoundedCornerShape(Look.card)
        val frame = if (Look.rows) Modifier.padding(horizontal = 10.dp, vertical = 3.dp).clip(shape).glassCard(c.field, Look.card).edge(shape, c.divider) else Modifier
        Row(
            frame.fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); menu = true })
                .padding(horizontal = if (Look.rows) 12.dp else 16.dp, vertical = if (Look.rows) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarOnline(chat.contact.online && !chat.isGroup && chat.id != XmppClient.myJid) {
                if (chat.id == XmppClient.myJid) SavedAvatar(54.dp) else Avatar(chat.contact.name, 54.dp, key = chat.contact.jid, image = chat.contact.avatar)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (chat.id == XmppClient.myJid) t(chat.contact.name) else chat.contact.name, color = c.textPrimary, fontWeight = FontWeight.SemiBold,
                            fontSize = 16.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        if (chat.muted) Glyph(Ico.BELL, 16.dp, c.sub, Modifier.padding(start = 6.dp), slash = true)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (chat.lastOutgoing) { Ticks(chat.lastRead, c.accent); Spacer(Modifier.width(4.dp)) }
                    Text(chat.time, color = if (loud) c.accent else c.sub, fontSize = 13.sp)
                }
                Spacer(Modifier.height(3.dp))
                Row(Modifier.defaultMinSize(minHeight = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            typing -> AnnotatedString(t("печатает…"))
                            chat.draft.isNotBlank() -> buildAnnotatedString {
                                withStyle(SpanStyle(color = c.danger)) { append(t("Черновик: ")) }
                                append(chat.draft.replace('\n', ' '))
                            }
                            else -> AnnotatedString(chat.lastMessage.ifEmpty { chat.contact.jid })
                        },
                        color = if (typing) c.accent else if (chat.unread > 0) c.textPrimary else c.sub, fontSize = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (chat.unread > 0) {
                        // «@» - в группе вас упомянули
                        if (XmppClient.mentions[chat.id] == true) { Spacer(Modifier.width(6.dp)); UnreadBadge("@", muted = false) }
                        Spacer(Modifier.width(6.dp))
                        UnreadBadge(chat.unread, chat.muted)
                    } else if (chat.pinned) Glyph(Ico.PIN, 16.dp, c.quiet, Modifier.padding(start = 6.dp))
                }
            }
        }
        Menu(menu, { menu = false }) {
            MenuItem(Ico.PIN, if (chat.pinned) t("Открепить") else t("Закрепить")) { menu = false; XmppClient.setChatPinned(chat.id, !chat.pinned) }
            MenuItem(Ico.BELL, if (chat.muted) t("Включить звук") else t("Без звука"), slash = !chat.muted) { menu = false; XmppClient.setChatMuted(chat.id, !chat.muted) }
            MenuItem(Ico.ARCHIVE, if (chat.archived) t("Вернуть из архива") else t("В архив")) { menu = false; XmppClient.setChatArchived(chat.id, !chat.archived) }
            MenuItem(if (chat.isGroup) Ico.EXIT else Ico.TRASH, if (chat.isGroup) t("Покинуть группу") else t("Удалить чат"), c.danger) { menu = false; deleting = true }
        }
    }
    if (deleting) Confirm(
        if (chat.isGroup) t("Покинуть группу?") else t("Удалить чат?"),
        if (chat.isGroup) t("Вы выйдете из группы «%s», история удалится у вас.", chat.contact.name)
        else t("История с %s удалится у вас, а контакт исчезнет из вашего списка.", chat.contact.name),
        if (chat.isGroup) t("Покинуть") else t("Удалить"), { deleting = false },
    ) { XmppClient.deleteChat(chat.id) }
}

@Composable
fun UnreadBadge(count: Int, muted: Boolean, modifier: Modifier = Modifier, small: Boolean = false) = UnreadBadge(if (count > 999) "999+" else count.toString(), muted, modifier, small)

@Composable
fun UnreadBadge(text: String, muted: Boolean, modifier: Modifier = Modifier, small: Boolean = false) {
    val c = Tg.colors
    val size = if (small) 18.dp else 22.dp
    Box(
        modifier.defaultMinSize(size, size).background(if (muted) c.bubbleIn else c.button, RoundedCornerShape(size / 2)).padding(horizontal = if (small) 5.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (muted) c.textPrimary else Color.White, fontSize = if (small) 11.sp else 12.5.sp, fontWeight = FontWeight.SemiBold) }
}

/** Новый чат: адрес или кто-то из контактов. */
@Composable
internal fun NewChatDialog(onDismiss: () -> Unit, onStarted: (String) -> Unit) {
    val c = Tg.colors
    var jid by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    fun start() { XmppClient.openChatWith(jid).onSuccess(onStarted).onFailure { error = it.message } }
    val known = XmppClient.chats.filter { !it.isGroup && !it.request && it.id != XmppClient.myJid && (jid.isBlank() || it.contact.name.contains(jid, true) || it.id.contains(jid, true)) }
        .sortedBy { it.contact.name.lowercase() }.take(5)
    AppDialog(t("Новый чат"), onDismiss, buttons = {
        WideButton(t("Начать"), enabled = jid.contains('@')) { start() }
        WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
    }) {
        Spacer(Modifier.height(14.dp))
        Field(
            jid, { jid = it.trim(); error = null }, t("Имя или адрес: friend@jabber.de"), ico = Ico.USER,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Go), actions = KeyboardActions(onGo = { if (jid.contains('@')) start() }),
        )
        error?.let { Text(it, color = c.danger, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
        if (known.isNotEmpty()) Spacer(Modifier.height(8.dp))
        known.forEach { chat ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onStarted(chat.id) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(chat.contact.name, 40.dp, image = chat.contact.avatar)
                Spacer(Modifier.width(12.dp))
                Text(chat.contact.name, color = c.textPrimary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
