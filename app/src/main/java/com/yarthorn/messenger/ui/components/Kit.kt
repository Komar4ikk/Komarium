package com.yarthorn.messenger.ui.components

import com.yarthorn.messenger.ui.theme.glassBar
import com.yarthorn.messenger.ui.theme.screenBg
import com.yarthorn.messenger.ui.theme.glassCard
import com.yarthorn.messenger.ui.theme.edge
import com.yarthorn.messenger.ui.theme.Look
import com.yarthorn.messenger.data.AppSettings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.AppFont
import com.yarthorn.messenger.ui.theme.Tg

// Общие детали вида: значки, кнопки, карточки, поля, окошки. Всё новое собирать из них.

/** Значки из макета: контуры в сетке 20×20. */
enum class Ico(internal val d: String, internal val fill: Boolean = false, internal val grid: Float = 20f) {
    MENU("M3 5.5H17M3 10H17M3 14.5H17"),
    BAN("M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M5.1 5.1L14.9 14.9"),
    SEARCH("M14.2 9A5.2 5.2 0 1 1 3.8 9A5.2 5.2 0 1 1 14.2 9M13 13L17 17"),
    PANEL("M5 4H15A2 2 0 0 1 17 6V14A2 2 0 0 1 15 16H5A2 2 0 0 1 3 14V6A2 2 0 0 1 5 4M12.5 4V16"),
    CLOSE("M5 5L15 15M15 5L5 15"),
    BACK("M12 4L6 10L12 16"),
    SMILE("M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M7 12C8.5 14 11.5 14 13 12M7.5 8V8.01M12.5 8V8.01"),
    SEND("M3.5 3.5L17 10L3.5 16.5L5.5 10ZM5.5 10H11"),
    CHECK("M4 10.5L8 14.5L16 5.5"),
    REPLY("M8 5L4 9L8 13M4 9H11C14 9 16 11 16 14"),
    EDIT("M4 16L4.8 12.5L13 4.300L15.7 7L7.5 15.200Z"),
    COPY("M7 7H16V16H7ZM13 7V4H4V13H7"),
    TRASH("M4.500 6H15.500M8 6V4H12V6M6 6L6.700 16H13.300L14 6"),
    FILE("M5 3H11.500L15 6.500V17H5ZM11.500 3V6.500H15"),
    DOWN("M4 7L10 13L16 7"),
    PLUS("M10 4V16M4 10H16"),
    LOCK("M5 9H15V16H5ZM7 9V6.500A3 3 0 0 1 13 6.500V9"),
    MUTE("M4 8H7L11 5V15L7 12H4ZM13.500 8L17 12M17 8L13.500 12"),
    PIN("M7 3H13L12 9L14 11H6L8 9ZM10 11V17"),
    BOOKMARK("M6 3.500H14V16.500L10 13L6 16.500Z"),
    PEOPLE("M10.500 7A3 3 0 1 1 4.500 7A3 3 0 1 1 10.500 7M2 16C2 11.500 13 11.500 13 16M13 4.500A3 3 0 0 1 13 9.500M15 12C17 12.500 18 14 18 16"),
    GEAR("M12.500 10A2.500 2.500 0 1 1 7.500 10A2.500 2.500 0 1 1 12.500 10M10 3V5M10 15V17M3 10H5M15 10H17M5 5L6.500 6.500M13.500 13.500L15 15M15 5L13.500 6.500M6.500 13.500L5 15"),
    EXIT("M12 4H5V16H12M9 10H17M14 7L17 10L14 13"),
    CLIP("M14.500 9L9 14.500A3.200 3.200 0 0 1 4.500 10L11 3.500A2.200 2.200 0 0 1 14.200 6.600L8 12.800A1 1 0 0 1 6.500 11.300L11.500 6.300"),
    MIC("M10 3A2.500 2.500 0 0 1 12.500 5.500V9.500A2.500 2.500 0 0 1 7.500 9.500V5.500A2.500 2.500 0 0 1 10 3M4.500 9.500A5.500 5.500 0 0 0 15.500 9.500M10 15V17.500"),
    PLAY("M6.500 4L16 10L6.500 16Z", fill = true),
    PAUSE("M6 4.500H8.700V15.500H6ZM11.300 4.500H14V15.500H11.300Z", fill = true),
    PHONE("M5.500 3.500L8 4L9 7.500L7.300 9A9 9 0 0 0 11 12.700L12.500 11L16 12L16.500 14.500A2 2 0 0 1 14.500 16.500A11.500 11.500 0 0 1 3.500 5.500A2 2 0 0 1 5.500 3.500"),
    HANGUP("M2.500 12.500C2.500 7 17.500 7 17.500 12.500L16.800 14L13 13L12.700 10.700A9 9 0 0 0 7.300 10.700L7 13L3.200 14Z", fill = true),
    VIDEO("M3.500 5.500H12V14.500H3.500ZM12 9L16.500 6.500V13.500L12 11"),
    ARCHIVE("M3 4.500H17V7.500H3ZM4.200 7.500V15.500H15.800V7.500M8 10.500H12"),
    FORWARD("M12 5L16 9L12 13M16 9H9C6 9 4 11 4 14"),
    LEFT("M12.500 4L6.500 10L12.500 16"),
    RIGHT("M7.500 4L13.500 10L7.500 16"),
    SCREEN("M3 4.500H17V13.500H3ZM7.500 16.500H12.500M10 11V7M8 8.800L10 6.800L12 8.800"),
    STICKER("M4 4H16V11L11 16H4ZM16 11H11V16M7.500 8V8.010M12.500 8V8.010M7.500 11C8.300 12 9 12.300 10 12.300"),
    PHOTO("M3 5H17V15H3ZM3 13L7.500 9L11 12.300L13 10.500L17 13.500M13.500 7.700V7.710"),
    FULL("M3.500 7.500V3.500H7.500M12.500 3.500H16.500V7.500M16.500 12.500V16.500H12.500M7.500 16.500H3.500V12.500"),
    SAVE("M10 3.500V12M6.500 8.700L10 12.200L13.500 8.700M4 15.500H16"),
    SELECT("M17 10A7 7 0 1 1 3 10A7 7 0 1 1 17 10M6.800 10.200L9 12.400L13.300 7.800"),
    // эти нарисованы в сетке 24×24
    CHATS("M5.5 5H18.5A2 2 0 0 1 20.5 7V15A2 2 0 0 1 18.5 17H11L6.5 20.5V17H5.5A2 2 0 0 1 3.500 15V7A2 2 0 0 1 5.500 5Z", grid = 24f),
    USER("M8 8.5A4 4 0 1 0 16 8.5A4 4 0 1 0 8 8.5M4.5 20C5.500 16 8.500 14.500 12 14.500S18.500 16 19.500 20", grid = 24f),
    BELL("M6 16.500V11A6 6 0 0 1 18 11V16.500L19.500 18H4.500ZM10 20.500H14", grid = 24f),
    BRUSH("M19.500 4.500C15.500 5.500 11.500 9.500 10 12.500L12 14.500C15 13 19 9 19.500 4.500ZM9 14C7 14 6 15.500 6 17S5 19 4 19C6 20.500 11 20.500 11 16.500", grid = 24f),
    GLOBE("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12M3.500 12H20.500M12 3.500C17 8.500 17 15.500 12 20.500C7 15.500 7 8.500 12 3.500", grid = 24f),
    INFO("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12M12 11V16M12 8V8.100", grid = 24f),
    KEY("M4 15.5A4 4 0 1 0 12 15.5A4 4 0 1 0 4 15.5M11 12.500L19.500 4M16 7.500L19 10.500", grid = 24f),
    CLOCK("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12M12 7V12.300L15.500 14.300", grid = 24f),
    SWAP("M5 9H18L14.500 5.500M19 15H6L9.500 18.500", grid = 24f),
    SOUND("M4.500 9.500V14.500H8L12.500 18.500V5.500L8 9.500ZM16 9A4 4 0 0 1 16 15M18.500 6.500A8 8 0 0 1 18.500 17.500", grid = 24f),
    FACE("M4.500 8.500V4.500H8.500M15.500 4.500H19.500V8.500M19.500 15.500V19.500H15.500M8.500 19.500H4.500V15.500M9 10V11M15 10V11M12 9.500V13H11M9 15.500C10.700 16.800 13.300 16.800 15 15.500", grid = 24f),
    TRAY("M4.500 5.500H19.500V18.500H4.500ZM4.500 9H19.500M9.500 13.500L12 16L14.500 13.500", grid = 24f),
    UP("M4 13L10 7L16 13"),
    CAMERA("M5 8H8L9.5 5.500H14.500L16 8H19A1.500 1.500 0 0 1 20.500 9.500V17.500A1.500 1.500 0 0 1 19 19H5A1.500 1.500 0 0 1 3.500 17.500V9.500A1.500 1.500 0 0 1 5 8M8.800 13.300A3.200 3.200 0 1 0 15.200 13.300A3.200 3.200 0 1 0 8.800 13.300", grid = 24f),
    LINK("M10.5 13.5A3.5 3.5 0 0 0 15.500 13.500L18.500 10.500A3.500 3.500 0 0 0 13.500 5.500L12.500 6.500M13.500 10.500A3.500 3.500 0 0 0 8.500 10.500L5.500 13.500A3.500 3.500 0 0 0 10.500 18.500L11.500 17.500", grid = 24f),
    BATTERY("M4.500 8H17.500V16H4.500ZM20 11V13M7.500 10.500V13.500M10.500 10.500V13.500", grid = 24f),
    TEXT("M5 7V5H19V7M12 5V19M9.500 19H14.500", grid = 24f),
    DOTS("M12 5.500V5.510M12 12V12.010M12 18.500V18.510", grid = 24f),
    FLIP("M5 9H18L14.500 5.500M19 15H6L9.500 18.500", grid = 24f),
    BLUETOOTH("M7 7.500L17 16.500L12 21V3L17 7.500L7 16.500", grid = 24f),
    HEADSET("M4.500 14V12A7.500 7.500 0 0 1 19.500 12V14M4.500 13.500H7.500V19H4.500ZM16.500 13.500H19.500V19H16.500Z", grid = 24f),
    EYE("M2.500 12C5.500 5.500 18.500 5.500 21.500 12C18.500 18.500 5.500 18.500 2.500 12M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12", grid = 24f),
    VIBRATE("M8 4.500H16V19.500H8ZM4.500 9V15M19.500 9V15", grid = 24f),
    WINLOCK("M3.500 5H20.500V16.500H3.500ZM9 20H15M10 10.500H14V13.500H10ZM10.700 10.500V9.500A1.300 1.300 0 0 1 13.300 9.500V10.500", grid = 24f),
}

@Composable
fun Glyph(ico: Ico, size: Dp = 22.dp, tint: Color = Tg.colors.sub, modifier: Modifier = Modifier, slash: Boolean = false) {
    val path = remember(ico) { PathParser().parsePathString(ico.d).toPath() }
    // три точки рисуем жирнее, иначе их не видно
    val line = ico.grid * if (ico == Ico.DOTS) 0.115f else 0.078f
    Canvas(modifier.size(size)) {
        scale(this.size.minDimension / ico.grid, pivot = Offset.Zero) {
            if (ico.fill) drawPath(path, tint)
            else drawPath(path, tint, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (slash) drawLine(tint, Offset(3f, 3f), Offset(ico.grid - 3f, ico.grid - 3f), line, StrokeCap.Round)
        }
    }
}

@Composable
fun IconBtn(ico: Ico, label: String, modifier: Modifier = Modifier, tint: Color = Tg.colors.textPrimary, size: Dp = 46.dp, icon: Dp = 23.dp, slash: Boolean = false, onClick: () -> Unit) =
    Box(
        modifier.size(size).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Glyph(ico, icon, tint, slash = slash) }

/** Круглая кнопка с заливкой: микрофон, отправить, действия со звонком. */
@Composable
fun RoundBtn(ico: Ico, label: String, size: Dp = 48.dp, fill: Color = Tg.colors.pill, tint: Color = Tg.colors.accent, slash: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.size(size).clip(CircleShape).glassCard(fill, size / 2, 0.55f).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Glyph(ico, size * 0.44f, tint, slash = slash)
    }

/** Плавающая кнопка внизу справа. */
@Composable
fun Fab(ico: Ico, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    androidx.compose.material3.Surface(onClick = onClick, shape = RoundedCornerShape(19.dp), color = if (AppSettings.style == "glass") Color.Transparent else Tg.colors.button, shadowElevation = if (AppSettings.style == "glass") 0.dp else 4.dp, modifier = modifier.size(58.dp).semantics { contentDescription = label }) {
        Box((if (AppSettings.style == "glass") Modifier.glassCard(Tg.colors.button, 19.dp, 0.6f) else Modifier), contentAlignment = Alignment.Center) { Glyph(ico, 24.dp, Color.White) }
    }

/** Шапка экрана: назад, название, действия справа. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, sub: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val c = Tg.colors
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().glassBar(c.field, c.divider).height(62.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconBtn(Ico.LEFT, t("Назад"), onClick = onBack) else Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(title, color = c.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = c.sub, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

/** Крупный заголовок вкладки. */
@Composable
fun BigTitle(title: String, actions: @Composable RowScope.() -> Unit = {}) =
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(68.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Tg.colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }

/** Скруглённая сверху панель, в которой лежит содержимое экрана. */
@Composable
fun Modifier.panel(): Modifier = if (AppSettings.style == "glass") {
    clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
} else clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Tg.colors.surface)

/** Экран из карточек: шапка и прокручиваемое содержимое. */
@Composable
fun CardsScreen(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().screenBg(Tg.colors.base)) {
        TopBar(title, onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }

/** Чем заливать поля ввода: на белой панели они серые. */
val LocalField = staticCompositionLocalOf { Color.Unspecified }
val fieldColor: Color @Composable get() = LocalField.current.takeOrElse { Tg.colors.field }

/** Карточка: несколько строк одним блоком. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Look.card)).glassCard(if (Look.rows) Tg.colors.field else Tg.colors.card, Look.card).edge(RoundedCornerShape(Look.card), Tg.colors.divider).padding(vertical = 6.dp), content = content)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, inset: Dp = 18.dp) =
    Text(text, color = Tg.colors.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = modifier.padding(start = inset, top = 6.dp))

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, color: Color = Tg.colors.sub) =
    Text(text, color = color, fontSize = 13.5.sp, lineHeight = 18.5.sp, modifier = modifier.padding(horizontal = 18.dp))

/** То, что важно не пропустить. */
@Composable
fun Warning(text: String, modifier: Modifier = Modifier) =
    Text(text, color = Tg.colors.warnText, fontSize = 14.sp, lineHeight = 19.sp, modifier = modifier.fillMaxWidth().background(Tg.colors.warnBg, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp))

/** Строка меню или настроек. */
@Composable
fun MenuRow(ico: Ico?, title: String, sub: String? = null, color: Color = Tg.colors.textPrimary, value: String? = null, arrow: Boolean = false, slash: Boolean = false, onClick: (() -> Unit)?, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = Tg.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).defaultMinSize(minHeight = 50.dp).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ico != null) {
            Glyph(ico, 22.dp, if (color == c.textPrimary) c.sub else color, slash = slash)
            Spacer(Modifier.width(18.dp))
        }
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = color, fontSize = 16.sp, lineHeight = 20.sp)
            if (sub != null) Text(sub, color = c.sub, fontSize = 13.5.sp, lineHeight = 17.5.sp, modifier = Modifier.padding(top = 1.dp))
        }
        if (value != null) Text(value, color = c.sub, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
        trailing()
        if (arrow) Glyph(Ico.RIGHT, 19.dp, c.sub, Modifier.padding(start = 6.dp))
    }
}

@Composable
fun SwitchRow(ico: Ico?, title: String, on: Boolean, sub: String? = null, slash: Boolean = false, onChange: (Boolean) -> Unit) =
    MenuRow(ico, title, sub, slash = slash, onClick = { onChange(!on) }) { Toggle(on) }

@Composable
fun Toggle(on: Boolean) {
    val c = Tg.colors
    if (AppSettings.md3) {
        Box(
            Modifier.size(52.dp, 32.dp).background(if (on) c.accent else c.base, CircleShape)
                .border(2.dp, if (on) c.accent else c.quiet, CircleShape).padding(horizontal = 4.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(if (on) 24.dp else 16.dp).background(if (on) c.base else c.quiet, CircleShape), contentAlignment = Alignment.Center) {
                if (on) Text("✓", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }
    Box(
        Modifier.size(46.dp, 28.dp).background(if (on) c.button else c.quiet, RoundedCornerShape(14.dp)).padding(4.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(20.dp).background(Color.White, CircleShape)) }
}

/** Отметка в списке: пустой кружок или залитый с галочкой. */
@Composable
fun CheckDot(on: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val c = Tg.colors
    Box(
        modifier.size(size).then(if (on) Modifier.background(c.button, CircleShape) else Modifier.border(1.5.dp, c.quiet, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Glyph(Ico.CHECK, size * 0.62f, Color.White) }
}

enum class Kind { MAIN, TONAL, RED, PLAIN }

/** Широкая кнопка. */
@Composable
fun WideButton(text: String, modifier: Modifier = Modifier, kind: Kind = Kind.MAIN, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    val c = Tg.colors
    val fill = when (kind) { Kind.MAIN -> c.button; Kind.TONAL -> c.pill; Kind.RED -> Color(0xFFC8453F); Kind.PLAIN -> Color.Transparent }
    val ink = when (kind) { Kind.TONAL -> c.accent; Kind.PLAIN -> c.sub; else -> Color.White }
    val live = enabled && !busy
    Box(
        modifier.fillMaxWidth().height(if (kind == Kind.PLAIN) 44.dp else 50.dp).clip(RoundedCornerShape(25.dp))
            .background(if (enabled || kind == Kind.PLAIN) fill else fill.copy(alpha = 0.45f)).clickable(enabled = live, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) CircularProgressIndicator(color = ink, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
        else Text(text, color = if (enabled) ink else ink.copy(alpha = 0.7f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
fun LinkText(text: String, modifier: Modifier = Modifier, color: Color = Tg.colors.accent, enabled: Boolean = true, onClick: () -> Unit) =
    Text(
        text, color = if (enabled) color else color.copy(alpha = 0.4f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(18.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
    )

/** Поле ввода. */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, ico: Ico? = null, password: Boolean = false, enabled: Boolean = true,
    round: Dp = 16.dp, fill: Color = fieldColor, keyboard: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, trailing: @Composable () -> Unit = {},
) {
    val c = Tg.colors
    var shown by remember { mutableStateOf(false) }
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(), enabled = enabled, singleLine = true,
        textStyle = TextStyle(color = c.textPrimary, fontSize = 16.sp, fontFamily = AppFont), cursorBrush = SolidColor(c.accent),
        keyboardOptions = keyboard, keyboardActions = actions,
        visualTransformation = if (password && !shown) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(50.dp).background(fill, RoundedCornerShape(round)).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (ico != null) { Glyph(ico, 20.dp, c.sub); Spacer(Modifier.width(14.dp)) }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(hint, color = c.sub, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
                trailing()
                if (password) IconBtn(Ico.EYE, t("Показать пароль"), tint = if (shown) c.accent else c.sub, size = 42.dp, icon = 21.dp, slash = !shown) { shown = !shown } else Spacer(Modifier.width(8.dp))
            }
        },
    )
}

/** Переключатель из нескольких слов. */
@Composable
fun <T> Segments(items: List<Pair<T, String>>, current: T, modifier: Modifier = Modifier, fill: Color = Tg.colors.card, onPick: (T) -> Unit) {
    val c = Tg.colors
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp)).background(fill).padding(4.dp)) {
        items.forEach { (v, name) ->
            val on = v == current
            Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp)).background(if (on) c.pill else Color.Transparent).clickable { onPick(v) }, contentAlignment = Alignment.Center) {
                Text(name, color = if (on) c.accent else c.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun Logo(size: Dp, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.yarthorn.messenger.R.drawable.app_logo), null, modifier.size(size))

/** Название приложения. */
@Composable
fun Wordmark(height: Dp, modifier: Modifier = Modifier) =
    Text("komarium", modifier, color = Tg.colors.textPrimary, fontSize = (height.value * 0.9f).sp, fontWeight = FontWeight.Bold)

/** Пустой экран: одна спокойная строка по центру. */
@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) =
    Box(modifier.fillMaxSize().padding(36.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Tg.colors.sub, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
    }

// ------------------------------------------------------------------ окошки

/** Окошко с кнопками во всю ширину. [content] - между текстом и кнопками. */
@Composable
fun AppDialog(title: String, onDismiss: () -> Unit, text: String? = null, buttons: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit = {}) =
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val c = Tg.colors
        // ширину задаём сами (системная на разных телефонах своя), поэтому и поля по бокам закрывают окошко тоже сами
        Box(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss).padding(horizontal = 22.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(if (c.isDark) c.up else c.surface).blockTouches().padding(20.dp)) {
            Text(title, color = c.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)
            if (text != null) Text(text, color = c.sub, fontSize = 15.sp, lineHeight = 20.5.sp, modifier = Modifier.padding(top = 8.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                CompositionLocalProvider(LocalField provides if (c.isDark) c.surface else c.field) { content() }
            }
            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
        }
        }
    }

/** Вопрос с одним действием и отменой. */
@Composable
fun Confirm(title: String, text: String?, action: String, onDismiss: () -> Unit, danger: Boolean = true, cancel: String = t("Отмена"), onConfirm: () -> Unit) =
    AppDialog(title, onDismiss, text, buttons = {
        WideButton(action, kind = if (danger) Kind.RED else Kind.MAIN) { onDismiss(); onConfirm() }
        WideButton(cancel, kind = Kind.PLAIN, onClick = onDismiss)
    })

/** Выбор одного из вариантов. */
@Composable
fun <T> ChoiceDialog(title: String, items: List<Pair<T, String>>, current: T, onDismiss: () -> Unit, onPick: (T) -> Unit) =
    AppDialog(title, onDismiss, buttons = { WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss) }) {
        Spacer(Modifier.height(8.dp))
        items.forEach { (v, name) -> ChoiceRow(name, v == current) { onPick(v); onDismiss() } }
    }

@Composable
fun ChoiceRow(name: String, on: Boolean, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 11.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = Tg.colors.textPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
        CheckDot(on)
    }

/** Панель, выезжающая снизу. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomPanel(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = Tg.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surface, contentColor = c.textPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), tonalElevation = 0.dp,
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 4.dp).background(c.quiet, CircleShape)) },
    ) { content(); Spacer(Modifier.height(8.dp)) }
}

/** Всплывающее меню. */
@Composable
fun Menu(open: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    DropdownMenu(open, onDismiss, modifier.defaultMinSize(minWidth = 210.dp), containerColor = Tg.colors.up, shape = RoundedCornerShape(20.dp), tonalElevation = 0.dp, shadowElevation = 8.dp, content = content)

@Composable
fun MenuItem(ico: Ico?, title: String, color: Color = Tg.colors.textPrimary, slash: Boolean = false, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).defaultMinSize(minHeight = 46.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ico != null) { Glyph(ico, 21.dp, if (color == Tg.colors.textPrimary) Tg.colors.sub else color, slash = slash); Spacer(Modifier.width(16.dp)) }
        Text(title, color = color, fontSize = 16.sp, maxLines = 1)
    }

/** Поиск в строке: круглое поле на сером фоне. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, hint: String = t("Поиск")) =
    Field(
        value, onChange, hint,
        if (AppSettings.style == "glass") modifier.clip(RoundedCornerShape(25.dp)).glassCard(Tg.colors.field, 25.dp) else modifier,
        Ico.SEARCH, round = 25.dp, fill = if (AppSettings.style == "glass") Color.Transparent else Tg.colors.card,
    ) {
        if (value.isNotEmpty()) IconBtn(Ico.CLOSE, t("Очистить"), tint = Tg.colors.sub, size = 40.dp, icon = 18.dp) { onChange("") }
    }

/** Не пропускать касания к тому, что под экраном. */
@Composable
fun Modifier.blockTouches(): Modifier = clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }

/** Галочки: одна - отправлено, две - прочитано. */
@Composable
fun Ticks(read: Boolean, tint: Color, size: Dp = 15.dp) = Box(Modifier.size(if (read) size * 1.32f else size, size)) {
    Glyph(Ico.CHECK, size, tint)
    // вторая галочка без хвостика, чтобы не сливалась с первой
    if (read) Canvas(Modifier.size(size * 1.32f, size)) {
        val u = size.toPx() / 20f
        val stroke = u * 1.56f
        drawLine(tint, Offset(13.4f * u, 14.4f * u), Offset(21.8f * u, 5.500f * u), stroke, StrokeCap.Round)
        drawLine(tint, Offset(13.4f * u, 14.4f * u), Offset(12.200f * u, 13.200f * u), stroke, StrokeCap.Round)
    }
}
