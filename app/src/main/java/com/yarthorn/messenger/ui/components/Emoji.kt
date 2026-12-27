package com.yarthorn.messenger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Сетка эмодзи с вкладками разделов. [popular] - первой вкладкой частые реакции. */
@Composable
fun EmojiGrid(onPick: (String) -> Unit, height: Dp = 320.dp, popular: Boolean = false) {
    val c = Tg.colors
    val sections = remember(popular) { if (popular) listOf("Частые" to POPULAR_REACTIONS) + EMOJI_CATEGORIES else EMOJI_CATEGORIES }
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            sections.forEachIndexed { i, (name, list) ->
                Box(
                    Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp)).background(if (tab == i) c.pill else Color.Transparent).clickable { tab = i }.semantics { contentDescription = t(name) },
                    contentAlignment = Alignment.Center,
                ) { Text(list.first(), fontSize = 19.sp) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(44.dp),
            modifier = Modifier.fillMaxWidth().height(height),
        ) {
            items(sections[tab].second) { emoji ->
                Box(
                    Modifier
                        .padding(2.dp)
                        .clip(CircleShape)
                        .clickable { onPick(emoji) }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(emoji, fontSize = 26.sp) }
            }
        }
    }
}

/** Выбор любой реакции - снизу всплывает панель со всеми эмодзи. */
@Composable
fun EmojiPickerSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) = BottomPanel(onDismiss) { EmojiGrid(onPick = onPick, height = 380.dp, popular = true) }
