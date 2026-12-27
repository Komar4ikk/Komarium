package com.yarthorn.messenger.ui.chat

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yarthorn.messenger.data.Attachment
import com.yarthorn.messenger.data.Message
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatDay
import com.yarthorn.messenger.data.formatDuration
import com.yarthorn.messenger.data.formatSize
import com.yarthorn.messenger.media.Playback
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg

private val URL_RE = Regex("""https?://[^\s<>"']+""")

/** Ссылки в тексте сообщения. */
internal fun linksIn(text: String): List<String> =
    URL_RE.findAll(text).map { it.value.trimEnd('.', ',', ')', '!', '?', ';', ':') }.toList()

/** «Медиа, файлы и ссылки» чата. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatMediaScreen(chatId: String, onBack: () -> Unit, onShowInChat: (Long) -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    val all = remember(chatId) { XmppClient.messages(chatId) }
    val name = XmppClient.chat(chatId)?.contact?.name.orEmpty()
    var tab by rememberSaveable { mutableStateOf(0) }
    var viewer by remember { mutableStateOf<Attachment?>(null) }

    val newest = all.asReversed()
    val media = newest.filter { m -> m.file?.let { (it.isImage || it.isVideo) && !it.isCircle } == true }
    val files = newest.filter { m -> m.file?.let { !it.isImage && !it.isVideo && !it.isAudio } == true }
    val voice = newest.filter { m -> m.file?.let { it.isAudio || it.isCircle } == true }
    val links = newest.filter { m -> m.file == null && !m.isCall && linksIn(m.text).isNotEmpty() }
    val tabs = listOf(
        t("Медиа") to media.size,
        t("Файлы") to files.size,
        t("Голосовые") to voice.size,
        t("Ссылки") to links.size,
    )

    Column(Modifier.fillMaxSize().background(c.base)) {
        TopBar(t("Медиа и файлы"), onBack, name)
        Segments(tabs.mapIndexed { i, (title, _) -> i to title }, tab, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { tab = it }
        val list = when (tab) { 0 -> media; 1 -> files; 2 -> voice; else -> links }
        Box(Modifier.weight(1f).fillMaxWidth().panel()) {
        if (list.isEmpty()) EmptyNote(t("Здесь пока пусто"))
        else when (tab) {
            0 -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            ) {
                media.groupBy { month(it.timestamp) }.forEach { (name, group) ->
                item(key = name, span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { SectionTitle(name, Modifier.padding(bottom = 6.dp), inset = 6.dp) }
                items(group, key = { it.id }) { m ->
                    val att = m.file!!
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.field)
                            .combinedClickable(
                                onClick = {
                                    if (att.isImage) viewer = att else openAttachment(context, chatId, m)
                                },
                                onLongClick = { onShowInChat(m.id) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        val model = att.model()
                        if (model != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(model).crossfade(true).build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Glyph(if (att.isVideo) Ico.VIDEO else Ico.PHOTO, 24.dp, c.sub)
                        }
                        if (att.isVideo) {
                            Box(
                                Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Glyph(Ico.PLAY, 17.dp, Color.White) }
                        }
                    }
                }
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
                items(list, key = { it.id }) { m ->
                    when (tab) {
                        1 -> FileRow(m, onClick = { openAttachment(context, chatId, m) }, onLong = { onShowInChat(m.id) })
                        2 -> VoiceRow(m, onLong = { onShowInChat(m.id) })
                        else -> LinkRow(m, onOpen = { url ->
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        }, onLong = { onShowInChat(m.id) })
                    }
                }
            }
        }
        }
    }
    viewer?.let { ImageViewer(it) { viewer = null } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowShell(icon: @Composable () -> Unit, title: String, subtitle: String, onClick: () -> Unit, onLong: () -> Unit) {
    val c = Tg.colors
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = c.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** «Декабрь», а для прошлых лет «Декабрь 2025». */
private fun month(ts: Long): String {
    val d = java.time.Instant.ofEpochMilli(ts).atZone(java.time.ZoneId.systemDefault())
    val pattern = if (d.year == java.time.LocalDate.now().year) "LLLL" else "LLLL yyyy"
    return d.format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale(com.yarthorn.messenger.ui.i18n.I18n.current))).replaceFirstChar { it.uppercase() }
}

/** Квадрат с буквами вместо картинки: тип файла или сайт. */
@Composable
private fun Letters(text: String, size: Int) =
    Box(Modifier.size(46.dp).background(Tg.colors.pill, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Text(text, color = Tg.colors.accent, fontSize = size.sp, fontWeight = FontWeight.SemiBold)
    }

@Composable
private fun FileRow(m: Message, onClick: () -> Unit, onLong: () -> Unit) {
    val att = m.file ?: return
    val ext = att.name.substringAfterLast('.', "").uppercase().take(4)
    RowShell(
        icon = {
            Letters(ext.ifEmpty { "FILE" }, 13)
        },
        title = att.name,
        subtitle = listOfNotNull(att.size.takeIf { it > 0 }?.let { formatSize(it) }, formatDay(m.timestamp)).joinToString(", "),
        onClick = onClick,
        onLong = onLong,
    )
}

@Composable
private fun VoiceRow(m: Message, onLong: () -> Unit) {
    val context = LocalContext.current
    val att = m.file ?: return
    val playing = Playback.currentId == m.id && Playback.isPlaying
    val toggle = { att.playSource?.let { Playback.toggle(context, m.id, it) }; Unit }
    RowShell(
        icon = {
            RoundBtn(if (playing) Ico.PAUSE else if (att.isCircle) Ico.VIDEO else Ico.PLAY, if (playing) t("Пауза") else t("Слушать"), 46.dp, onClick = toggle)
        },
        title = (if (att.isCircle) t("Видеосообщение") else t("Голосовое сообщение")) +
            (att.duration.takeIf { it > 0 }?.let { ", " + formatDuration(it) } ?: ""),
        subtitle = formatDay(m.timestamp) + ", " + m.time,
        onClick = toggle,
        onLong = onLong,
    )
}

@Composable
private fun LinkRow(m: Message, onOpen: (String) -> Unit, onLong: () -> Unit) {
    val links = linksIn(m.text)
    val first = links.firstOrNull() ?: return
    val host = runCatching { Uri.parse(first).host?.removePrefix("www.") }.getOrNull() ?: first
    val preview = com.yarthorn.messenger.data.LinkPreviews.cache[first]
    androidx.compose.runtime.LaunchedEffect(first) { com.yarthorn.messenger.data.LinkPreviews.request(first) }
    RowShell(
        icon = {
            val img = preview?.image
            if (img != null) {
                AsyncImage(
                    model = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)),
                )
            } else {
                Letters(host.take(1).uppercase(), 19)
            }
        },
        title = preview?.title ?: host,
        subtitle = first,
        onClick = { onOpen(first) },
        onLong = onLong,
    )
}
