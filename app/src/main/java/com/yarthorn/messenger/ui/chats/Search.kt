package com.yarthorn.messenger.ui.chats

import com.yarthorn.messenger.ui.i18n.t
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.Chat
import com.yarthorn.messenger.data.SearchHit
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatChatTime
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg
import kotlinx.coroutines.delay

/** Шапка в режиме поиска: назад и поле ввода. */
@Composable
fun SearchTopBar(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Ico.LEFT, t("Назад"), onClick = onClose)
        SearchField(query, onQueryChange, Modifier.weight(1f).focusRequester(focus))
    }
}

/** Результаты: сначала подходящие чаты (по имени и JID), потом сообщения с подсветкой совпадения. */
@Composable
fun SearchResults(
    query: String,
    modifier: Modifier,
    onOpenChat: (String) -> Unit,
    onOpenMessage: (String, Long) -> Unit,
) {
    val c = Tg.colors
    val q = query.trim()
    val chatHits = if (q.isEmpty()) XmppClient.chats.filter { !it.request }
    else XmppClient.chats.filter {
        !it.request && (it.contact.name.contains(q, ignoreCase = true) || it.contact.jid.contains(q, ignoreCase = true))
    }

    var messageHits by remember { mutableStateOf<List<SearchHit>>(emptyList()) }
    LaunchedEffect(q) {
        if (q.length < 2) {
            messageHits = emptyList()
            return@LaunchedEffect
        }
        delay(250) // ждём, пока человек допечатает
        messageHits = XmppClient.searchMessages(q)
    }

    LazyColumn(
        modifier
            .fillMaxSize()
            .background(c.surface),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 6.dp, bottom = 24.dp),
    ) {
        if (chatHits.isNotEmpty()) {
            if (q.isNotEmpty()) item(key = "h_chats") { SectionHeader(t("Чаты")) }
            items(chatHits, key = { "c_" + it.id }) { chat ->
                ChatHitRow(chat, q) { onOpenChat(chat.id) }
            }
        }
        if (messageHits.isNotEmpty()) {
            item(key = "h_msgs") { SectionHeader(t("Сообщения")) }
            items(messageHits, key = { "m_" + it.message.id }) { hit ->
                MessageHitRow(hit, q) { onOpenMessage(hit.chatId, hit.message.id) }
            }
        }
        if (q.length >= 2 && chatHits.isEmpty() && messageHits.isEmpty()) {
            item(key = "empty") {
                Text(
                    t("Ничего не найдено"),
                    color = c.textSecondary,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) = SectionTitle(title, Modifier.padding(top = 4.dp, bottom = 4.dp))

@Composable
private fun ChatHitRow(chat: Chat, query: String, onClick: () -> Unit) {
    val c = Tg.colors
    HitRow(chat.contact.name, chat.contact.avatar, chat.id, highlight(chat.contact.name, query, c.accent), null, AnnotatedString(if (chat.contact.online) t("в сети") else chat.contact.jid), if (chat.contact.online) c.accent else c.sub, onClick)
}

@Composable
private fun MessageHitRow(hit: SearchHit, query: String, onClick: () -> Unit) {
    val c = Tg.colors
    val prefix = if (hit.message.outgoing) t("Вы: ") else ""
    HitRow(
        hit.chatName, XmppClient.chat(hit.chatId)?.contact?.avatar, hit.chatId, AnnotatedString(hit.chatName), formatChatTime(hit.message.timestamp),
        highlight(prefix + snippet(hit.message.text, query), query, c.accent), c.sub, onClick,
    )
}

@Composable
private fun HitRow(name: String, image: String?, id: String, title: AnnotatedString, time: String?, sub: AnnotatedString, subColor: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val c = Tg.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (id == XmppClient.myJid) SavedAvatar(46.dp) else Avatar(name, 46.dp, key = id, image = image)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (time != null) Text(time, color = c.sub, fontSize = 13.sp)
            }
            Text(sub, color = subColor, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Если совпадение далеко в длинном тексте - обрезаем начало, чтобы оно было видно. */
private fun snippet(text: String, query: String): String {
    val flat = text.replace('\n', ' ')
    val i = flat.indexOf(query, ignoreCase = true)
    return if (i > 25) "…" + flat.substring(i - 15) else flat
}

/** Подсветить все вхождения запроса цветом. */
private fun highlight(text: String, query: String, color: androidx.compose.ui.graphics.Color): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        var start = 0
        while (true) {
            val i = text.indexOf(query, start, ignoreCase = true)
            if (i < 0) {
                append(text.substring(start))
                break
            }
            append(text.substring(start, i))
            withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) {
                append(text.substring(i, i + query.length))
            }
            start = i + query.length
        }
    }
}
