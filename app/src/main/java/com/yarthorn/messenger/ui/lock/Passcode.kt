package com.yarthorn.messenger.ui.lock

import com.yarthorn.messenger.ui.i18n.t
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val PASSCODE_LENGTH = 4

/**
 * Экран ввода кода: точки и цифровая клавиатура.
 * [errorTick] - увеличьте, чтобы «встряхнуть» точки (неверный код).
 */
@Composable
fun PasscodeEntry(
    title: String,
    subtitle: String?,
    errorTick: Int,
    onComplete: (String) -> Unit,
    enabled: Boolean = true,
    showBiometric: Boolean = false,
    onBiometric: () -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val c = Tg.colors
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    val shake = remember { Animatable(0f) }

    LaunchedEffect(errorTick) {
        if (errorTick > 0) {
            code = ""
            for (x in listOf(-18f, 18f, -12f, 12f, -6f, 6f, 0f)) shake.animateTo(x, tween(40))
        }
    }

    fun press(digit: String) {
        if (!enabled || code.length >= PASSCODE_LENGTH) return
        code += digit
        if (code.length == PASSCODE_LENGTH) {
            val entered = code
            scope.launch {
                delay(120) // чтобы успела нарисоваться последняя точка
                onComplete(entered)
                code = ""
            }
        }
    }

    Column(
        // перехватываем касания, чтобы они не доходили до экрана под блокировкой
        Modifier.fillMaxSize().background(c.base).blockTouches().systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
            if (onBack != null) IconBtn(Ico.LEFT, t("Назад"), onClick = onBack)
        }
        Spacer(Modifier.weight(1f))
        Glyph(Ico.LOCK, 36.dp, c.accent)
        Text(title, color = c.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp))
        Text(subtitle ?: " ", color = if (errorTick > 0) c.danger else c.sub, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(18.dp))
        Row(Modifier.offset { IntOffset(shake.value.dp.roundToPx(), 0) }) {
            repeat(PASSCODE_LENGTH) { i ->
                Box(
                    Modifier.padding(horizontal = 8.dp).size(14.dp).background(if (i < code.length) c.button else Color.Transparent, CircleShape)
                        .border(1.5.dp, if (i < code.length) c.button else c.quiet, CircleShape),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
            for (row in listOf("123", "456", "789")) Row(horizontalArrangement = Arrangement.spacedBy(25.dp)) {
                for (d in row) DigitKey(d.toString(), enabled) { press(d.toString()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(25.dp)) {
                if (showBiometric) KeyIcon(enabled, false, t("Отпечаток или лицо"), onBiometric) { Glyph(Ico.FACE, 28.dp, c.textPrimary) } else Spacer(Modifier.size(KEY_SIZE))
                DigitKey("0", enabled) { press("0") }
                KeyIcon(enabled, false, t("Стереть"), { if (code.isNotEmpty()) code = code.dropLast(1) }) { Glyph(Ico.LEFT, 24.dp, c.textPrimary) }
            }
        }
        Spacer(Modifier.height(44.dp))
    }
}

private val KEY_SIZE = 76.dp

@Composable
private fun DigitKey(digit: String, enabled: Boolean, onClick: () -> Unit) =
    KeyIcon(enabled, true, digit, onClick) { Text(digit, color = Tg.colors.textPrimary, fontSize = 28.sp, fontWeight = FontWeight.Medium) }

@Composable
private fun KeyIcon(enabled: Boolean, filled: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) =
    Box(
        Modifier.size(KEY_SIZE).clip(CircleShape).background(if (filled) Tg.colors.surface else Color.Transparent).clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }

/** Установка нового кода-пароля: ввести и повторить. */
@Composable
fun PasscodeSetupScreen(onDone: () -> Unit, onBack: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    var errorTick by remember { mutableIntStateOf(0) }

    BackHandler(onBack = onBack)

    PasscodeEntry(
        title = if (first == null) t("Придумайте код-пароль") else t("Повторите код-пароль"),
        subtitle = if (mismatch) t("Коды не совпадают, попробуйте ещё раз") else t("%s цифры для входа в приложение", PASSCODE_LENGTH),
        errorTick = errorTick,
        onBack = onBack,
        onComplete = { code ->
            val f = first
            when {
                f == null -> { first = code; mismatch = false }
                f == code -> { AppSettings.setPasscode(code); onDone() }
                else -> { first = null; mismatch = true; errorTick++ }
            }
        },
    )
}
