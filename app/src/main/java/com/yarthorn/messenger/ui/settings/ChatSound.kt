package com.yarthorn.messenger.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yarthorn.messenger.Notifier
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t

/** Строка «Звук» в профиле чата или группы: свои настройки уведомлений. */
@Composable
fun ChatSoundRow(chatId: String) {
    val context = LocalContext.current
    val cs = AppSettings.chatSound(chatId)
    var open by remember { mutableStateOf(false) }
    val value = if (!cs.isCustom) t("Как у всех") else buildList {
        cs.sound?.let { add(Notifier.soundTitle(context, it)) }
        cs.vibrate?.let { add(if (it) t("вибрация вкл.") else t("вибрация выкл.")) }
    }.joinToString(", ")
    MenuRow(Ico.SOUND, t("Звук"), value = value, onClick = { open = true })
    if (open) ChatSoundDialog(chatId) { open = false }
}

@Composable
private fun ChatSoundDialog(chatId: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val cs = AppSettings.chatSound(chatId)
    var sound by remember { mutableStateOf(cs.sound) }
    var vibrate by remember { mutableStateOf(cs.vibrate) }
    val pick = rememberSoundPicker { sound = it }
    AppDialog(t("Звук и вибрация"), onDismiss, buttons = {
        WideButton(t("Сохранить")) {
            if (sound != cs.sound || vibrate != cs.vibrate) Notifier.applyChatSound(context, chatId, sound, vibrate)
            onDismiss()
        }
        WideButton(t("Отмена"), kind = Kind.PLAIN, onClick = onDismiss)
    }) {
        val own = sound?.takeIf { it != "silent" }
        SectionTitle(t("Звук"), Modifier.padding(top = 8.dp), inset = 4.dp)
        ChoiceRow(t("Как во всех чатах"), sound == null) { sound = null }
        ChoiceRow(own?.let { Notifier.soundTitle(context, it) } ?: t("Выбрать мелодию…"), own != null) { pick(sound ?: AppSettings.notificationSound) }
        ChoiceRow(t("Без звука"), sound == "silent") { sound = "silent" }
        Spacer(Modifier.height(6.dp))
        SectionTitle(t("Вибрация"), inset = 4.dp)
        ChoiceRow(t("Как во всех чатах"), vibrate == null) { vibrate = null }
        ChoiceRow(t("Включена"), vibrate == true) { vibrate = true }
        ChoiceRow(t("Выключена"), vibrate == false) { vibrate = false }
    }
}
