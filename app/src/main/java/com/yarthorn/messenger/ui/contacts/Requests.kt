package com.yarthorn.messenger.ui.contacts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.Blocked
import com.yarthorn.messenger.data.Chat
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.chats.UnreadBadge
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg

/** Строка «Запросы» над списком чатов: незнакомые, которые написали или зовут в группу. */
@Composable
fun RequestsRow(count: Int, onClick: () -> Unit) {
    val c = Tg.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).height(46.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(54.dp), contentAlignment = Alignment.Center) { Glyph(Ico.USER, 21.dp, c.accent) }
        Spacer(Modifier.width(14.dp))
        Text(t("Запросы"), color = c.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f))
        UnreadBadge(count, muted = false)
    }
}

/** Что показать под именем в запросе. */
fun requestLine(chat: Chat): String = chat.lastMessage.ifEmpty { t("Хочет добавить вас в контакты") }

@Composable
fun RequestsScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    val list = XmppClient.chats.filter { it.request }
    LaunchedEffect(list.isEmpty()) { if (list.isEmpty()) onBack() }
    Column(Modifier.fillMaxSize().background(Tg.colors.base)) {
        TopBar(t("Запросы"), onBack)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().panel(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
            items(list, key = { it.id }) { chat -> PersonRow(chat.id, null, requestLine(chat), avatarName = chat.contact.name, onClick = { onOpenChat(chat.id) }) }
            item(key = "hint") { Hint(t("Эти люди не видят, в сети ли вы и прочитали ли вы сообщение."), Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) }
        }
    }
}

/** Вместо поля ввода, пока запрос не принят. */
@Composable
fun RequestBar(chat: Chat, onGone: () -> Unit) {
    val c = Tg.colors
    var blocking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(c.surface).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)) {
        Text(if (chat.isGroup) t("Приглашение в группу от незнакомого") else t("Этого человека нет в ваших контактах"), color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (chat.isGroup) t("Пока вы не вступите, участники вас не увидят.") else t("Прочитали вы или нет, не видно, пока вы не примете запрос."),
            color = c.sub, fontSize = 13.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 3.dp, bottom = 12.dp),
        )
        WideButton(if (chat.isGroup) t("Вступить") else t("Принять")) { XmppClient.acceptRequest(chat.id) }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceEvenly) {
            LinkText(t("Удалить")) { onGone(); XmppClient.declineRequest(chat.id) }
            LinkText(t("Заблокировать"), color = c.danger) { blocking = true }
        }
    }
    if (blocking) BlockDialog(chat, { blocking = false }) { onGone() }
}

/** Вместо поля ввода, если человек заблокирован. */
@Composable
fun BlockedBar(jid: String) {
    val c = Tg.colors
    Column(Modifier.fillMaxWidth().background(c.surface).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(t("Вы заблокировали этого человека"), color = c.sub, fontSize = 14.5.sp)
        LinkText(t("Разблокировать")) { XmppClient.setBlocked(jid, false) }
    }
}

@Composable
fun BlockDialog(chat: Chat, onDismiss: () -> Unit, onDone: () -> Unit = {}) = Confirm(
    t("Заблокировать «%s»?", chat.contact.name),
    if (chat.isGroup) t("Приглашения в эту группу больше не придут.") else t("Этот человек не сможет писать и звонить вам и не увидит, что вы в сети. Действует на всех ваших устройствах."),
    t("Заблокировать"), onDismiss,
) { onDone(); XmppClient.setBlocked(chat.id, true) }

/** Удалить контакт: вместе с перепиской или без неё. */
@Composable
fun DeleteContactDialog(chat: Chat, onDismiss: () -> Unit, onDeleted: () -> Unit = {}) = AppDialog(
    t("Удалить контакт?"), onDismiss, t("%s исчезнет из контактов на всех ваших устройствах и больше не увидит, когда вы в сети.", chat.contact.name),
    buttons = {
        WideButton(t("Удалить вместе с перепиской"), kind = Kind.RED) { onDismiss(); onDeleted(); XmppClient.deleteChat(chat.id) }
        WideButton(t("Оставить переписку"), kind = Kind.TONAL) { onDismiss(); XmppClient.removeContact(chat.id) }
        WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
    },
)

/** Настройки → Код-пароль и защита → Заблокированные. */
@Composable
fun BlockedScreen(onBack: () -> Unit) = CardsScreen(t("Заблокированные"), onBack) {
    if (Blocked.list.isEmpty()) Hint(t("Здесь пусто. Заблокировать можно в профиле человека."))
    else Card {
        Blocked.list.toList().forEach { jid ->
            val contact = XmppClient.chat(jid)?.contact
            PersonRow(contact?.name ?: jid.substringBefore('@'), contact?.avatar, jid, onClick = null) {
                LinkText(t("Разблокировать")) { XmppClient.setBlocked(jid, false) }
            }
        }
    }
}
