package com.yarthorn.messenger.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.yarthorn.messenger.data.AppSettings

/** Формы и отделка выбранного стиля. */
object Look {
    private fun <T> pick(classic: T, md3: T, fluent: T, glass: T): T = when (AppSettings.style) {
        "md3" -> md3
        "fluent" -> fluent
        "glass" -> glass
        else -> classic
    }
    val card get() = pick(22.dp, 28.dp, 8.dp, 30.dp)
    val bubble get() = pick(18.dp, 24.dp, 8.dp, 22.dp)
    val tight get() = pick(5.dp, 8.dp, 3.dp, 8.dp)
    val rows get() = AppSettings.style != "classic"
}

/** Тонкая кромка: у Fluent ровная, у Glass - блик сверху и стеклянный перелив. */
fun Modifier.edge(shape: Shape, line: Color): Modifier = when (AppSettings.style) {
    "fluent" -> border(1.dp, line, shape)
    // в светлой теме линии тёмные: белый блик на белом не виден
    "glass" -> if (line.red < 0.5f) border(1.5.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.28f))), shape)
    else background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.02f))), shape)
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.20f))), shape)
    else -> this
}
