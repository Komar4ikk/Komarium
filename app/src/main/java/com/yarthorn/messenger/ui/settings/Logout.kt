package com.yarthorn.messenger.ui.settings

import androidx.compose.runtime.*
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import kotlinx.coroutines.delay

/**
 * Выход из аккаунта в три шага: «Выйти?» → «Резервная копия есть?» → «Точно?».
 * При выходе с телефона удаляются переписка, ключи шифрования и настройки аккаунта.
 */
@Composable
fun LogoutDialog(onDismiss: () -> Unit, onOpenBackup: () -> Unit) {
    var step by remember { mutableIntStateOf(1) }
    when (step) {
        1 -> AppDialog(
            t("Выйти из аккаунта?"), onDismiss,
            t("С этого телефона удалятся вся переписка, файлы, ключи шифрования OMEMO и настройки аккаунта. С сервера потом вернётся только часть истории."),
            buttons = {
                WideButton(t("Продолжить"), kind = Kind.RED) { step = 2 }
                WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
            },
        )
        2 -> AppDialog(
            t("Есть резервная копия?"), onDismiss,
            t("Без копии восстановить переписку и ключи шифрования не получится. Копия делается за минуту: Настройки → «Резервная копия»."),
            buttons = {
                WideButton(t("Сделать копию")) { onDismiss(); onOpenBackup() }
                WideButton(t("Копия есть"), kind = Kind.TONAL) { step = 3 }
                WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
            },
        )
        else -> {
            // кнопка «Выйти» оживает через 3 секунды, чтобы не нажать по инерции
            var wait by remember { mutableIntStateOf(3) }
            LaunchedEffect(Unit) { while (wait > 0) { delay(1000); wait-- } }
            AppDialog(
                t("Точно выйти?"), onDismiss, XmppClient.myJid + "\n" + t("Это нельзя отменить."),
                buttons = {
                    WideButton(if (wait > 0) t("Выйти") + " ($wait)" else t("Выйти"), kind = Kind.RED, enabled = wait == 0) { onDismiss(); XmppClient.logout() }
                    WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
                },
            )
        }
    }
}
