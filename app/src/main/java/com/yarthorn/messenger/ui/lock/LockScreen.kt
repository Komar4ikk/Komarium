package com.yarthorn.messenger.ui.lock

import com.yarthorn.messenger.ui.i18n.t
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.yarthorn.messenger.AppLock
import com.yarthorn.messenger.data.AppSettings
import kotlinx.coroutines.delay

private const val MAX_ATTEMPTS = 5
private const val BLOCK_MS = 30_000L

/** Экран блокировки: код-пароль + (если включено) отпечаток/лицо. */
@Composable
fun LockScreen(activity: FragmentActivity) {
    val biometric = AppSettings.biometricUnlock && AppLock.isBiometricAvailable(activity)
    var errorTick by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableStateOf(false) }
    var attempts by remember { mutableIntStateOf(0) }
    var blockedUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    // Тикаем раз в полсекунды, пока действует пауза после неверных попыток.
    LaunchedEffect(blockedUntil) {
        while (SystemClock.elapsedRealtime() < blockedUntil) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
        now = SystemClock.elapsedRealtime()
    }
    val blocked = now < blockedUntil

    // «Назад» на экране блокировки просто сворачивает приложение.
    BackHandler { activity.moveTaskToBack(true) }
    // Сразу показать окно отпечатка/лица.
    LaunchedEffect(Unit) { if (biometric) AppLock.authenticate(activity) }

    PasscodeEntry(
        title = if (blocked) t("Слишком много попыток") else t("Введите код-пароль"),
        subtitle = when {
            blocked -> t("Попробуйте через %s с", (blockedUntil - now) / 1000 + 1)
            wrong -> t("Неверный код-пароль")
            else -> null
        },
        errorTick = errorTick,
        enabled = !blocked,
        showBiometric = biometric,
        onBiometric = { AppLock.authenticate(activity) },
        onComplete = { code ->
            if (AppSettings.checkPasscode(code)) {
                AppLock.unlock()
            } else {
                wrong = true
                errorTick++
                attempts++
                if (attempts >= MAX_ATTEMPTS) {
                    attempts = 0
                    blockedUntil = SystemClock.elapsedRealtime() + BLOCK_MS
                }
            }
        },
    )
}
