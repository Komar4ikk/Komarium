package com.yarthorn.messenger.ui.groups

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.Chat
import com.yarthorn.messenger.data.GroupMember
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.chat.groupSubtitle
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.contacts.PersonRow
import com.yarthorn.messenger.ui.contacts.presence
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.profile.ActionTile
import com.yarthorn.messenger.ui.profile.Face
import com.yarthorn.messenger.ui.profile.OmemoRow
import com.yarthorn.messenger.ui.settings.ChatSoundRow
import com.yarthorn.messenger.ui.theme.Tg
import kotlinx.coroutines.launch

/** Контакты, которых можно позвать в группу. */
private fun inviteCandidates(exclude: Set<String> = emptySet()): List<Chat> =
    XmppClient.chats
        .filter { !it.isGroup && !it.request && it.id != XmppClient.myJid && it.id.contains('@') && it.id !in exclude }
        .sortedBy { it.contact.name.lowercase() }

/** Строка контакта с отметкой. */
@Composable
private fun PickRow(chat: Chat, on: Boolean, padH: Int = 16, onToggle: () -> Unit) =
    PersonRow(chat.contact.name, chat.contact.avatar, chat.contact.presence(), chat.contact.online, padH = padH, onClick = onToggle) { CheckDot(on) }

/** Новая группа: название и участники. */
@Composable
fun NewGroupScreen(onBack: () -> Unit, onOpened: (String) -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    var busy by remember { mutableStateOf(false) }
    val candidates = inviteCandidates()

    fun create() {
        busy = true
        scope.launch {
            XmppClient.createGroup(name.trim(), picked.toList())
                .onSuccess { onOpened(it) }
                .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().background(c.base).imePadding()) {
        TopBar(t("Новая группа"), onBack)
        Card(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(name.ifBlank { t("Г") }, 54.dp)
                Spacer(Modifier.width(14.dp))
                Field(name, { name = it.take(60) }, t("Название группы"), Modifier.weight(1f), enabled = !busy)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().panel()) {
            SectionTitle(if (picked.isEmpty()) t("Участники (можно добавить и потом)") else t("Участники: %s", picked.size), Modifier.padding(top = 8.dp, bottom = 4.dp))
            if (candidates.isEmpty()) EmptyNote(t("Контактов пока нет. Группу можно создать сейчас, а людей пригласить позже."), Modifier.weight(1f))
            else LazyColumn(Modifier.weight(1f)) {
                items(candidates, key = { it.id }) { chat ->
                    PickRow(chat, chat.id in picked) { if (chat.id in picked) picked.remove(chat.id) else picked.add(chat.id) }
                }
            }
            WideButton(t("Создать группу"), Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), enabled = name.isNotBlank(), busy = busy) { create() }
        }
    }
}

/** Вступить в существующую группу по адресу. */
@Composable
fun JoinGroupDialog(onDismiss: () -> Unit, onJoined: (String) -> Unit) {
    val c = Tg.colors
    val scope = rememberCoroutineScope()
    var address by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AppDialog(t("Вступить в группу"), onDismiss, buttons = {
        WideButton(t("Вступить"), enabled = address.contains('@'), busy = busy) {
            busy = true
            scope.launch {
                XmppClient.joinGroupByAddress(address).onSuccess(onJoined).onFailure { error = it.message }
                busy = false
            }
        }
        WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
    }) {
        Spacer(Modifier.height(14.dp))
        Field(address, { address = it.trim(); error = null }, "chat@conference.jabber.de", ico = Ico.PEOPLE, enabled = !busy)
        error?.let { Text(it, color = c.danger, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** Выбрать контакты и пригласить. */
@Composable
private fun InviteDialog(room: String, existing: Set<String>, onDismiss: () -> Unit) {
    val picked = remember { mutableStateListOf<String>() }
    val candidates = inviteCandidates(existing)
    AppDialog(
        t("Добавить участников"), onDismiss, if (candidates.isEmpty()) t("Все ваши контакты уже в группе.") else null,
        buttons = {
            if (candidates.isNotEmpty()) WideButton(t("Пригласить"), enabled = picked.isNotEmpty()) { XmppClient.inviteToGroup(room, picked.toList()); onDismiss() }
            WideButton(if (candidates.isEmpty()) t("Закрыть") else t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
        },
    ) {
        Spacer(Modifier.height(6.dp))
        candidates.forEach { chat -> PickRow(chat, chat.id in picked, padH = 0) { if (chat.id in picked) picked.remove(chat.id) else picked.add(chat.id) } }
    }
}

/** Профиль группы. */
@Composable
fun GroupProfileScreen(chatId: String, onBack: () -> Unit, onLeft: () -> Unit, onOpenChat: (String) -> Unit, onOpenMedia: () -> Unit = {}) {
    val c = Tg.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val chat = XmppClient.chat(chatId)
    val members = XmppClient.groupMembers[chatId].orEmpty()
    var inviting by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(chatId) { XmppClient.refreshGroup(chatId); XmppClient.checkOmemo(chatId) }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) XmppClient.setGroupAvatar(chatId, uri) }
    fun choose() = pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    // менять фото может владелец или админ; пока список не загрузился - даём попробовать (сервер проверит)
    val myRole = members.firstOrNull { it.jid == XmppClient.myJid }?.affiliation
    val canEditPhoto = myRole == null || myRole == "owner" || myRole == "admin"

    if (inviting) InviteDialog(chatId, members.mapNotNull { it.jid }.toSet()) { inviting = false }
    if (leaving) Confirm(t("Покинуть группу?"), t("История группы удалится у вас."), t("Покинуть"), { leaving = false }) { XmppClient.leaveGroup(chatId); onLeft() }

    Column(Modifier.fillMaxSize().background(c.base)) {
        TopBar("", onBack)
        if (chat == null) return@Column
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Face(chat.contact.name, chat.contact.avatar, groupSubtitle(members), onPhoto = if (canEditPhoto) ({ choose() }) else null)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionTile(Ico.PEOPLE, t("Добавить")) { inviting = true }
                        if (canEditPhoto) ActionTile(Ico.PHOTO, t("Фото")) { choose() }
                        ActionTile(Ico.BELL, if (chat.muted) t("Со звуком") else t("Без звука"), slash = !chat.muted) { XmppClient.setChatMuted(chatId, !chat.muted) }
                    }
                    Card {
                        MenuRow(Ico.LINK, chatId, t("Адрес группы, нажмите, чтобы скопировать"), onClick = {
                            clipboard.setText(AnnotatedString(chatId))
                            Toast.makeText(context, t("Адрес скопирован"), Toast.LENGTH_SHORT).show()
                        })
                        ChatSoundRow(chatId)
                        MenuRow(Ico.PHOTO, t("Медиа, файлы и ссылки"), arrow = true, onClick = onOpenMedia)
                    }
                    Card { OmemoRow(chatId, chat.omemo, t("Группа не подходит для шифрования: нужна закрытая группа, где участники видят адреса друг друга")) }
                    // участники - одна карточка, но строками списка: в больших группах их сотни
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(c.surface).padding(top = 6.dp)) {
                        MenuRow(Ico.PLUS, t("Добавить участников"), color = c.accent, onClick = { inviting = true })
                        if (members.isEmpty()) Hint(t("Участники появятся, когда группа подключится."), Modifier.padding(vertical = 8.dp))
                    }
                }
            }
            items(members, key = { (it.jid ?: "") + "/" + it.nick }) { m ->
                Box(Modifier.background(c.surface)) { MemberRow(m) { m.jid?.let { XmppClient.openChatWith(it).onSuccess(onOpenChat) } } }
            }
            item {
                Spacer(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)).background(c.surface))
                Spacer(Modifier.height(12.dp))
                Card { MenuRow(Ico.EXIT, t("Покинуть группу"), color = c.danger, onClick = { leaving = true }) }
            }
        }
    }
}

@Composable
private fun MemberRow(m: GroupMember, onClick: () -> Unit) {
    val me = m.jid == XmppClient.myJid
    LaunchedEffect(m.jid) { XmppClient.requestMemberAvatar(m.jid) }
    PersonRow(
        m.nick + if (me) t(" (вы)") else "", XmppClient.memberAvatar(m.jid), if (m.online) t("в сети") else m.jid ?: t("не в сети"), m.online,
        avatarName = m.nick, onClick = if (m.jid != null && !me) onClick else null,
    ) {
        val role = when (m.affiliation) { "owner" -> t("владелец"); "admin" -> t("админ"); else -> null }
        if (role != null) Text(role, color = Tg.colors.sub, fontSize = 13.5.sp)
    }
}
