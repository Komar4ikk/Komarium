package com.yarthorn.messenger

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.data.XmppClient

/**
 * Блокировка приложения кодом-паролем; отпечаток/лицо - быстрый способ разблокировки.
 * BIOMETRIC_WEAK нужен, чтобы работало и распознавание лица на Samsung (оно «слабого» класса).
 */
object AppLock {
    /** «Сразу» = через 3 секунды: чтобы не блокировалось, если на миг вышли (например, окно разрешения). */
    private const val GRACE_MS = 3_000L

    var locked by mutableStateOf(false)
        private set

    private var backgroundAt = 0L

    /** При запуске процесса: если код-пароль задан - сразу заблокировано. */
    fun init() {
        locked = AppSettings.lockEnabled
    }

    fun onBackground() {
        backgroundAt = SystemClock.elapsedRealtime()
    }

    fun onForeground() {
        val delay = maxOf(GRACE_MS, AppSettings.autoLockMs)
        if (AppSettings.lockEnabled && backgroundAt != 0L &&
            SystemClock.elapsedRealtime() - backgroundAt > delay
        ) {
            locked = true
        }
    }

    /** Заблокировать прямо сейчас (замок в шапке списка чатов). */
    fun lockNow() {
        if (AppSettings.lockEnabled) locked = true
    }

    fun isBiometricAvailable(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    /** Системное окно отпечатка/лица. Кнопка «Код-пароль» просто закрывает его. */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Разблокировать Yarthorn",
        onSuccess: () -> Unit = { unlock() },
    ) {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("Приложите палец или посмотрите на экран")
            .setAllowedAuthenticators(BIOMETRIC_WEAK)
            .setNegativeButtonText("Код-пароль")
            .build()
        prompt.authenticate(info)
    }

    fun unlock() {
        locked = false
        XmppClient.onScreenShown()
    }
}
