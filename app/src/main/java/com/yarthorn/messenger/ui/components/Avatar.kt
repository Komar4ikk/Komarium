package com.yarthorn.messenger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.yarthorn.messenger.ui.theme.Tg
import java.io.File

fun initials(name: String): String =
    name.split(" ").filter { it.isNotBlank() }.take(2)
        .joinToString("") { String(Character.toChars(it.codePointAt(0))).uppercase() }

/** Аватарка: фото, если есть, иначе буквы на тихом цветном круге. [key] оставлен для мест, где он важен вызывающему. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier, key: String = name, image: String? = null) {
    if (image != null) {
        AsyncImage(
            model = File(image),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(CircleShape),
        )
        return
    }
    val c = Tg.colors
    Box(modifier.size(size).background(c.avatar, CircleShape), contentAlignment = Alignment.Center) {
        Text(initials(name), color = c.accent, fontWeight = FontWeight.Medium, fontSize = (size.value * 0.36f).sp)
    }
}

/** «Избранное»: закладка вместо букв. */
@Composable
fun SavedAvatar(size: Dp, modifier: Modifier = Modifier) {
    val c = Tg.colors
    Box(modifier.size(size).background(c.avatar, CircleShape), contentAlignment = Alignment.Center) { Glyph(Ico.BOOKMARK, size * 0.44f, c.accent) }
}

/** Аватарка с точкой «в сети». [ring] - цвет фона, на котором она лежит. */
@Composable
fun AvatarOnline(online: Boolean, ring: Color = Tg.colors.surface, avatar: @Composable () -> Unit) = Box {
    avatar()
    if (online) Box(Modifier.align(Alignment.BottomEnd).offset(1.dp, 1.dp).size(15.dp).background(ring, CircleShape).padding(2.5.dp).background(Tg.colors.button, CircleShape))
}
