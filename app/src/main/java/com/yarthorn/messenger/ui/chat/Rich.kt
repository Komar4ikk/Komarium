package com.yarthorn.messenger.ui.chat

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.data.LinkPreviews
import com.yarthorn.messenger.data.Message
import com.yarthorn.messenger.data.Stickers
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg
import java.io.File
import java.text.BreakIterator

// ============================================================ ссылки в тексте

/** Текст со ссылками: нажатие открывает браузер (почта/xmpp - соответствующее приложение). */
internal fun linkify(text: String, linkColor: Color): AnnotatedString {
    if (!text.contains("://") && !text.contains('@') && !text.contains("xmpp:")) return AnnotatedString(text)
    val style = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        var last = 0
        for (m in LINK_RE.findAll(text)) {
            var v = m.value
            // «пример.ру/путь).» - хвостовые знаки препинания не часть ссылки
            while (v.isNotEmpty() && v.last() in ".,!?;:)»\"'") v = v.dropLast(1)
            if (v.isEmpty()) continue
            val start = m.range.first
            append(text.substring(last, start))
            val target = when {
                m.groupValues[1].isNotEmpty() -> v
                m.groupValues[2].isNotEmpty() -> v
                else -> "mailto:$v"
            }
            withLink(LinkAnnotation.Url(target, style)) { append(v) }
            last = start + v.length
        }
        append(text.substring(last))
    }
}

// ============================================================ крупные эмодзи

@Composable
internal fun BigEmojiContent(m: Message) {
    val size = when (m.text.trim().length) {
        in 0..2 -> 64.sp
        in 3..5 -> 52.sp
        else -> 40.sp
    }
    Column(horizontalAlignment = if (m.outgoing) Alignment.End else Alignment.Start) {
        Text(m.text.trim(), fontSize = size, lineHeight = size * 1.15f)
        MetaPill(m)
    }
}

/** Время/галочки на полупрозрачной плашке - для стикеров и эмодзи без пузыря. */
@Composable
private fun MetaPill(m: Message) {
    Box(
        Modifier
            .padding(top = 2.dp)
            .background(Color(0x8A000000), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) { MessageMeta(m, onImage = true) }
}

// ============================================================ стикеры

@Composable
internal fun StickerContent(m: Message) {
    val att = m.file ?: return
    val context = LocalContext.current
    Column(horizontalAlignment = if (m.outgoing) Alignment.End else Alignment.Start) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(att.model()).build(),
            contentDescription = t("Стикер"),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(170.dp),
        )
        MetaPill(m)
    }
}

/** Панель под полем ввода: вкладки «Эмодзи» и «Стикеры». */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EmojiStickerPanel(onPickEmoji: (String) -> Unit, onPickSticker: (File) -> Unit, height: Dp) {
    val c = Tg.colors
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var removing by remember { mutableStateOf<File?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Stickers.addFromUri(context, uri)
    }
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        Segments(listOf(0 to t("Эмодзи"), 1 to t("Стикеры")), tab, Modifier.padding(horizontal = 10.dp), fill = c.field) { tab = it }
        if (tab == 0) {
            EmojiGrid(onPick = onPickEmoji, height = height - 54.dp)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().height(height - 54.dp),
            ) {
                item {
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.field)
                            .clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Glyph(Ico.PLUS, 22.dp, c.accent)
                            Text(t("Добавить"), color = c.accent, fontSize = 12.sp)
                        }
                    }
                }
                items(Stickers.list, key = { it.name }) { f ->
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(f).memoryCacheKey(f.name).build(),
                        contentDescription = t("Стикер"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(onClick = { onPickSticker(f) }, onLongClick = { removing = f }),
                    )
                }
            }
            if (Stickers.list.isEmpty()) {
                Text(
                    t("Добавьте картинку из галереи или нажмите на картинку в чате → «В мои стикеры»."),
                    color = c.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
    }
    removing?.let { f ->
        AppDialog(t("Удалить стикер?"), { removing = null }, buttons = {
            WideButton(t("Удалить"), kind = Kind.RED) { Stickers.remove(f); removing = null }
            WideButton(t("Отмена"), kind = Kind.PLAIN) { removing = null }
        }) { AsyncImage(model = f, contentDescription = null, modifier = Modifier.padding(top = 12.dp).size(120.dp)) }
    }
}

// ============================================================ превью ссылок

@Composable
internal fun LinkPreviewFor(text: String, out: Boolean) {
    if (!AppSettings.linkPreviews || !text.contains("http")) return
    val url = remember(text) { linksIn(text).firstOrNull() } ?: return
    LaunchedEffect(url) { LinkPreviews.request(url) }
    val p = LinkPreviews.cache[url] ?: return
    val c = Tg.colors
    val uri = LocalUriHandler.current
    val bar = if (out && c.isDark) c.timeOut else c.accent
    Row(
        Modifier
            .padding(top = 6.dp)
            .widthIn(max = 280.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { runCatching { uri.openUri(url) } }
            .background(bar.copy(alpha = 0.10f))
            // полоска слева во всю высоту
            .drawBehind { drawRect(bar, size = Size(3.dp.toPx(), size.height)) },
    ) {
        Column(Modifier.padding(start = 11.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
            p.site?.let { Text(it, color = bar, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            p.title?.let {
                Text(
                    it,
                    color = if (out) c.bubbleOutText else c.bubbleInText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            p.description?.let {
                Text(
                    it,
                    color = if (out) c.bubbleOutText else c.bubbleInText,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            p.image?.let { img ->
                Spacer(Modifier.height(6.dp))
                AsyncImage(
                    model = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 150.dp)
                        .aspectRatio(1.9f)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }
        }
    }
}
