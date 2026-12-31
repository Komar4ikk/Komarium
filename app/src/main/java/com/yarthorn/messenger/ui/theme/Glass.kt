package com.yarthorn.messenger.ui.theme

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.layout
import com.yarthorn.messenger.data.AppSettings
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Сколько места снизу занимает парящая панель: списки делают такой отступ. */
val LocalDockInset = compositionLocalOf<Dp> { 0.dp }

/** То, что видно «сквозь стекло»: слой с содержимым и его место на экране. */
class Backdrop(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

fun Modifier.backdropSource(backdrop: Backdrop, base: Color): Modifier =
    onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
        }
        .screenBg(base)

/**
 * Жидкое стекло. Android 13+: размытие и преломление у краёв, 12: только размытие,
 * старее: плотная полупрозрачная панель. Форму задаёт clip до этого модификатора.
 */
fun Modifier.liquidGlass(backdrop: Backdrop, tint: Color, radius: Dp, tintAlpha: Float? = null, blurDp: Float? = null): Modifier = composed {
    if (Build.VERSION.SDK_INT < 31) return@composed background(tint.copy(alpha = 0.92f))
    val glass = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) Lens() else null }
    onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        val shift = origin - backdrop.origin
        glass.record { translate(-shift.x, -shift.y) { drawLayer(backdrop.layer) } }
        glass.renderEffect = if (Build.VERSION.SDK_INT >= 33 && lens != null) {
            lens.effect(size.width, size.height, radius.toPx(), 22.dp.toPx(), (blurDp ?: AppSettings.glassBlur).dp.toPx().coerceAtLeast(0.1f)).asComposeRenderEffect()
        } else {
            val blur = (AppSettings.glassBlur + 14f).dp.toPx()
            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP).asComposeRenderEffect()
        }
        drawLayer(glass)
        drawRect(tint.copy(alpha = tintAlpha ?: AppSettings.glassTint))
    }
}

@RequiresApi(33)
private class Lens {
    private val shader = RuntimeShader(
        """
        uniform shader content;
        uniform float2 size;
        uniform float radius;
        uniform float depth;
        float sd(float2 p) {
            float2 q = abs(p) - (size * 0.5 - radius);
            return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
        }
        half4 main(float2 p) {
            float2 c = p - size * 0.5;
            float t = clamp(1.0 + sd(c) / depth, 0.0, 1.0);
            float2 g = float2(sd(c + float2(1.0, 0.0)) - sd(c - float2(1.0, 0.0)),
                              sd(c + float2(0.0, 1.0)) - sd(c - float2(0.0, 1.0)));
            float2 o = -normalize(g + 0.0001) * t * t * depth;
            half4 col = content.eval(p + o);
            col.r = content.eval(p + o * 1.12).r;
            col.b = content.eval(p + o * 0.88).b;
            return col;
        }
        """,
    )

    fun effect(w: Float, h: Float, radius: Float, depth: Float, blur: Float): RenderEffect {
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("radius", minOf(radius, h / 2))
        shader.setFloatUniform("depth", depth)
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader, "content"),
            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP),
        )
    }
}

/** Стекло в чате: что под полем ввода и какой оно высоты. */
class ChatGlass(val backdrop: Backdrop) {
    var height by mutableStateOf(0)
}

val LocalChatGlass = compositionLocalOf<ChatGlass?> { null }

/** Продлевает элемент вниз, под поле ввода, не меняя его место в колонке. */
fun Modifier.extendDown(px: Int): Modifier = layout { m, c ->
    val h = c.maxHeight + px
    val p = m.measure(c.copy(minHeight = h, maxHeight = h))
    layout(p.width, c.maxHeight) { p.place(0, 0) }
}

/** Общие «обои» стиля Glass: цветные круги, которые видно сквозь любое стекло. */
val LocalWall = compositionLocalOf<Backdrop?> { null }

@Composable
fun GlassWall(base: Color, dark: Boolean, content: @Composable () -> Unit) {
    if (AppSettings.style != "glass") {
        content()
        return
    }
    val wall = rememberBackdrop()
    val alpha = if (dark) 0.55f else 0.45f
    Box(
        Modifier.fillMaxSize().drawBehind {
            wall.layer.record {
                drawRect(base)
                val w = size.width
                val h = size.height
                listOf(
                    Triple(Color(0xFF4D9BFF), Offset(w * 0.12f, h * 0.10f), w * 0.34f),
                    Triple(Color(0xFFB57BFF), Offset(w * 0.95f, h * 0.30f), w * 0.30f),
                    Triple(Color(0xFF3DD6A0), Offset(w * 0.20f, h * 0.55f), w * 0.26f),
                    Triple(Color(0xFFFF6B6B), Offset(w * 0.85f, h * 0.72f), w * 0.28f),
                    Triple(Color(0xFFFFC145), Offset(w * 0.18f, h * 0.94f), w * 0.30f),
                ).forEach { (color, at, r) -> drawCircle(color.copy(alpha = alpha), r, at) }
            }
            drawLayer(wall.layer)
        },
    ) { CompositionLocalProvider(LocalWall provides wall, content = content) }
}

/** Фон экрана: в стиле Glass это кусок общих обоев, иначе ровный цвет. */
fun Modifier.screenBg(color: Color): Modifier = composed {
    val wall = LocalWall.current ?: return@composed background(color)
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInRoot() }
        .drawBehind { clipRect { translate(-origin.x, -origin.y) { drawLayer(wall.layer) } } }
}

/** Стеклянная карточка или строка списка; в других стилях обычный цвет. */
fun Modifier.glassCard(color: Color, radius: Dp, tintAlpha: Float? = null): Modifier = composed {
    val wall = LocalWall.current ?: return@composed background(color)
    liquidGlass(wall, color, radius, tintAlpha)
}

/** Стеклянная капсула под шапкой; в других стилях ничего не меняет. */
fun Modifier.glassBar(color: Color, line: Color): Modifier = composed {
    if (LocalWall.current == null) return@composed this
    val shape = RoundedCornerShape(30.dp)
    padding(horizontal = 8.dp).clip(shape).glassCard(color, 30.dp).edge(shape, line)
}
