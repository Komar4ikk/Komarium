package com.yarthorn.messenger.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** «Резервная копия»: сохранить всё в зашифрованный файл .xgb (восстановление - на экране входа). */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    var pass by rememberSaveable { mutableStateOf("") }
    var pass2 by rememberSaveable { mutableStateOf("") }
    var withFiles by rememberSaveable { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    val progress = XmppClient.backupProgress
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) XmppClient.exportBackup(uri, pass, withFiles)
    }
    val createCeb = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) XmppClient.exportToConversations(uri)
    }
    if (moving) AppDialog(
        t("Перенос в Conversations"), { moving = false },
        t("Файл .ceb с перепиской, группами и ключами OMEMO. Он зашифрован паролем от вашего аккаунта, его и спросит Conversations при восстановлении."),
        buttons = {
            WideButton(t("Сохранить файл")) { moving = false; createCeb.launch(XmppClient.myJid + ".ceb") }
            WideButton(t("Отмена"), kind = Kind.PLAIN) { moving = false }
        },
    ) {
        Spacer(Modifier.height(12.dp))
        Warning(t("Делайте копию прямо перед переносом, а потом выйдите из аккаунта в Yarthorn: два приложения с одними ключами ломают шифрование."))
    }
    CardsScreen(t("Резервная копия"), onBack) {
        Hint(t("В файл попадут переписка, чаты и группы, настройки, ключи шифрования OMEMO, стикеры и обои. Файл шифруется вашим паролем."))
        Card {
            val keys = KeyboardOptions(keyboardType = KeyboardType.Password)
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(pass, { pass = it }, t("Пароль для копии"), ico = Ico.LOCK, password = true, keyboard = keys)
                Field(pass2, { pass2 = it }, t("Повторите пароль"), ico = Ico.LOCK, password = true, keyboard = keys)
                if (pass2.isNotEmpty() && !pass.startsWith(pass2)) Hint(t("Пароли не совпадают"), color = c.danger)
            }
            SwitchRow(Ico.PHOTO, t("Вместе с файлами"), withFiles, t("Скачанные фото, видео и голосовые. Копия будет заметно больше.")) { withFiles = it }
        }
        WideButton(progress?.let { t(it) } ?: t("Создать копию"), enabled = progress == null) {
            when {
                pass.length < 6 -> Toast.makeText(context, t("Пароль: хотя бы 6 символов"), Toast.LENGTH_SHORT).show()
                pass != pass2 -> Toast.makeText(context, t("Пароли не совпадают"), Toast.LENGTH_SHORT).show()
                else -> {
                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    create.launch("Yarthorn-" + XmppClient.myJid.substringBefore('@') + "-" + date + ".xgb")
                }
            }
        }
        Warning(t("Важно: пароль не восстановить. Без него копию открыть нельзя."))
        Hint(t("Как восстановить: на экране входа нажмите «Восстановить из резервной копии», выберите файл и введите пароль. Подходят и копии Conversations (.ceb)."))
        SectionTitle(t("Перенос"))
        Card { MenuRow(Ico.SWAP, t("Сохранить для Conversations"), t("Файл .ceb: переписка, группы и ключи"), onClick = { if (progress == null) moving = true }) }
    }
}
