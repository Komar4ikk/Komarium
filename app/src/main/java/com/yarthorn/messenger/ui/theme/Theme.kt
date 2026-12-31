package com.yarthorn.messenger.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.R
import com.yarthorn.messenger.data.AppSettings

/**
 * Палитра. Скруглённые панели [surface] лежат на более тёмном (или сером) [base], карточки и поля
 * внутри них - [field], всплывающее - [up]. Синее только важное: кнопки, непрочитанное, свои сообщения.
 * Те же значения, что в десктопе (`desktop/.../ui/theme/Theme.kt`): менять в обоих местах.
 */
@Immutable
data class TgColors(
    val isDark: Boolean,
    val base: Color,
    val surface: Color,
    val field: Color,
    val up: Color,
    val textPrimary: Color,
    val sub: Color,
    val divider: Color,
    /** Цветной текст и значки. */
    val accent: Color,
    /** Заливка кнопок и счётчиков: на ней читается белый. */
    val button: Color,
    /** Тихая заливка цвета: выбранная вкладка, аватарка без фото. */
    val pill: Color,
    /** Аватарка без фото: чуть ярче, чтобы не терялась на выбранной строке. */
    val avatar: Color,
    /** Выбранная строка списка. */
    val selected: Color,
    val bubbleIn: Color,
    val bubbleOut: Color,
    val bubbleOutText: Color,
    val timeOut: Color,
    /** Выключенный переключатель, непроигранная часть голосового. */
    val quiet: Color,
    val danger: Color,
    val warnBg: Color,
    val warnText: Color,
) {
    /** Карточки и поля на фоне экрана. На чёрном фоне чёрная карточка пропала бы. */
    val card: Color get() = if (surface == Color.Black) this.field else surface

    // прежние имена: ими пользуются экраны, написанные до нового вида
    val background: Color get() = base
    val textSecondary: Color get() = sub
    val header: Color get() = base
    val onHeader: Color get() = textPrimary
    val headerSub: Color get() = sub
    val bubbleInText: Color get() = textPrimary
    val timeIn: Color get() = sub
}

private val Dark = TgColors(
    isDark = true,
    base = Color(0xFF0F1011),
    surface = Color(0xFF1A1B1D),
    field = Color(0xFF25272A),
    up = Color(0xFF26282B),
    textPrimary = Color(0xFFF2F3F4),
    sub = Color(0xFFA0A5AB),
    divider = Color(0xFF292B2E),
    accent = Color(0xFF7AB8F5),
    button = Color(0xFF3779BC),
    pill = Color(0xFF26425C),
    avatar = Color(0xFF2E5478),
    selected = Color(0xFF233443),
    bubbleIn = Color(0xFF2A2C2F),
    bubbleOut = Color(0xFF214B73),
    bubbleOutText = Color(0xFFFFFFFF),
    timeOut = Color(0xFFB4CFE8),
    quiet = Color(0xFF666C73),
    danger = Color(0xFFFF8F88),
    warnBg = Color(0xFF3A2324),
    warnText = Color(0xFFFFC9C4),
)

private val Light = TgColors(
    isDark = false,
    base = Color(0xFFECEEF1),
    surface = Color(0xFFFFFFFF),
    field = Color(0xFFF0F2F4),
    up = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF15171A),
    sub = Color(0xFF5D646C),
    divider = Color(0xFFE6E8EB),
    accent = Color(0xFF1C69B3),
    button = Color(0xFF2472BD),
    pill = Color(0xFFCFE3F7),
    avatar = Color(0xFFBFDBF5),
    selected = Color(0xFFDFECF9),
    bubbleIn = Color(0xFFECEEF1),
    bubbleOut = Color(0xFFD3E7FB),
    bubbleOutText = Color(0xFF14191F),
    timeOut = Color(0xFF476581),
    quiet = Color(0xFFA3ABB4),
    danger = Color(0xFFB93430),
    warnBg = Color(0xFFFBE6E4),
    warnText = Color(0xFF8C2723),
)

/** Цвета на выбор; 0 - синий, как задумано. */
val ACCENTS: List<Long> = listOf(0L, 0xFF2A8260, 0xFF7A63C9, 0xFFB4601F, 0xFFB84A83, 0xFF697480)

fun buildColors(dark: Boolean, accent: Long): TgColors {
    val base = if (dark) Dark else Light
    // цвет, выбранный в прежнем виде, мог быть и другим - тогда синий
    if (accent == 0L || accent == 0L) return base
    val a = Color(accent)
    return if (dark) base.copy(
        accent = lerp(a, Color.White, 0.45f),
        button = a,
        pill = a.copy(alpha = 0.42f).compositeOver(base.surface),
        avatar = a.copy(alpha = 0.55f).compositeOver(base.surface),
        selected = a.copy(alpha = 0.24f).compositeOver(base.surface),
        bubbleOut = lerp(a, Color.Black, 0.42f),
        timeOut = lerp(a, Color.White, 0.68f),
    ) else base.copy(
        accent = lerp(a, Color.Black, 0.18f),
        button = a,
        pill = lerp(Color.White, a, 0.24f),
        avatar = lerp(Color.White, a, 0.32f),
        selected = lerp(Color.White, a, 0.15f),
        bubbleOut = lerp(Color.White, a, 0.2f),
        timeOut = lerp(a, Color.Black, 0.45f),
    )
}

private val Md3Dark = Dark.copy(
    base = Color(0xFF1F1C18), surface = Color(0xFF292622), field = Color(0xFF38332F), up = Color(0xFF33302B),
    textPrimary = Color(0xFFEDE6E0), sub = Color(0xFFBDB2A7), divider = Color(0xFF3A3530),
    accent = Color(0xFFF5C396), button = Color(0xFF93602F), pill = Color(0xFF5A432E), avatar = Color(0xFF6E5036),
    selected = Color(0xFF42362A), bubbleIn = Color(0xFF35312D), bubbleOut = Color(0xFF5E442C), timeOut = Color(0xFFE8CDB3), quiet = Color(0xFF7D756D),
)

private val Md3Light = Light.copy(
    base = Color(0xFFFBF1E8), surface = Color(0xFFFFFBF7), field = Color(0xFFF5E9DD), up = Color(0xFFFFFBF7),
    textPrimary = Color(0xFF221A13), sub = Color(0xFF6B5C4F), divider = Color(0xFFEFE2D5),
    accent = Color(0xFF85531F), button = Color(0xFF93602F), pill = Color(0xFFF9D9BA), avatar = Color(0xFFF5C396),
    selected = Color(0xFFF8E3CF), bubbleIn = Color(0xFFF2E8DF), bubbleOut = Color(0xFFFADBBC), timeOut = Color(0xFF7A5A3C),
)

private val FluentDark = Dark.copy(
    base = Color(0xFF202020), surface = Color(0xFF2B2B2B), field = Color(0xFF323232), up = Color(0xFF2C2C2C), divider = Color(0xFF3D3D3D),
    accent = Color(0xFF60CDFF), button = Color(0xFF0F6CBD), pill = Color(0xFF383838), bubbleIn = Color(0xFF2D2D2D), bubbleOut = Color(0xFF0F4C75),
)
private val FluentLight = Light.copy(
    base = Color(0xFFF3F3F3), surface = Color(0xFFFBFBFB), field = Color(0xFFFFFFFF), divider = Color(0xFFE5E5E5),
    accent = Color(0xFF005FB8), button = Color(0xFF005FB8), pill = Color(0xFFE9E9E9), bubbleIn = Color(0xFFFFFFFF), bubbleOut = Color(0xFFCCE4F7),
)
private val GlassDark = Dark.copy(
    base = Color(0xFF0B1020), surface = Color(0xFF141B2E), field = Color(0xFF1A2338), up = Color(0xFF1C2439), divider = Color(0x26FFFFFF),
    accent = Color(0xFF8FC7FF), button = Color(0xFF2F6FD0), pill = Color(0x336FA8FF), bubbleIn = Color(0xFF1B2438), bubbleOut = Color(0xFF24508F),
)
private val GlassLight = Light.copy(
    base = Color(0xFFE6EEFA), surface = Color(0xFFF4F8FF), field = Color(0xFFF7FAFF), divider = Color(0x22000000),
    pill = Color(0x332F6FD0), bubbleIn = Color(0xFFF7FAFF), bubbleOut = Color(0xFFCFE1FF),
)

/** Палитра с учётом выбранного стиля. */
fun styled(dark: Boolean, accent: Long): TgColors {
    val c = buildColors(dark, accent)
    val m = when (AppSettings.style) {
        "md3" -> if (dark) Md3Dark else Md3Light
        "fluent" -> if (dark) FluentDark else FluentLight
        "glass" -> if (dark) GlassDark else GlassLight
        else -> return c
    }
    return if (accent == 0L || accent == 0L) m
    else c.copy(base = m.base, surface = m.surface, field = m.field, up = m.up, divider = m.divider, bubbleIn = m.bubbleIn)
}

/** Чёрный фон для AMOLED: цвета те же, меняются только подложки. */
fun TgColors.black(): TgColors = if (!isDark) this else copy(
    base = Color.Black, surface = Color.Black, field = Color(0xFF17191B), up = Color(0xFF1B1D20), divider = Color(0xFF212326), bubbleIn = Color(0xFF1D1F22),
)

/** Roboto лежит в приложении: вид одинаковый на любом телефоне, какой бы шрифт ни стоял в системе. */
val AppFont = FontFamily(
    Font(R.font.roboto_400, FontWeight.Normal),
    Font(R.font.roboto_500, FontWeight.Medium),
    Font(R.font.roboto_600, FontWeight.SemiBold),
    Font(R.font.roboto_700, FontWeight.Bold),
)

private val AppTypography: Typography = Typography().let { t ->
    // без межбуквенной разрядки (у Material она есть, из-за неё текст «рыхлый») и с интервалом самого шрифта
    fun TextStyle.app() = copy(fontFamily = AppFont, letterSpacing = 0.sp, lineHeight = TextUnit.Unspecified)
    t.copy(
        displayLarge = t.displayLarge.app(), displayMedium = t.displayMedium.app(), displaySmall = t.displaySmall.app(),
        headlineLarge = t.headlineLarge.app(), headlineMedium = t.headlineMedium.app(), headlineSmall = t.headlineSmall.app(),
        titleLarge = t.titleLarge.app(), titleMedium = t.titleMedium.app(), titleSmall = t.titleSmall.app(),
        bodyLarge = t.bodyLarge.app(), bodyMedium = t.bodyMedium.app(), bodySmall = t.bodySmall.app(),
        labelLarge = t.labelLarge.app(), labelMedium = t.labelMedium.app(), labelSmall = t.labelSmall.app(),
    )
}

private val LocalTgColors = staticCompositionLocalOf { Dark }

/** Доступ к палитре: `Tg.colors.surface`. */
object Tg {
    val colors: TgColors
        @Composable
        @ReadOnlyComposable
        get() = LocalTgColors.current
}

@Composable
fun YarthornTheme(dark: Boolean, content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val accent = if (AppSettings.materialYou && AppSettings.md3 && android.os.Build.VERSION.SDK_INT >= 31) {
        context.getColor(android.R.color.system_accent1_600).toLong() and 0xFFFFFFFFL
    } else AppSettings.accent
    val tg = styled(dark, accent).let { if (AppSettings.amoled) it.black() else it }
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = tg.accent, onPrimary = if (dark) tg.base else Color.White, background = tg.base, surface = tg.surface, onBackground = tg.textPrimary, onSurface = tg.textPrimary,
        surfaceContainer = tg.up, surfaceContainerHigh = tg.up, surfaceContainerHighest = tg.up, surfaceContainerLow = tg.surface, surfaceTint = Color.Transparent, error = tg.danger,
    )
    CompositionLocalProvider(LocalTgColors provides tg) { MaterialTheme(colorScheme = scheme, typography = AppTypography) { GlassWall(tg.base, dark, content) } }
}
