package com.yarthorn.messenger.ui.settings

import com.yarthorn.messenger.ui.theme.LocalDockInset
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.yarthorn.messenger.AppLock
import com.yarthorn.messenger.Notifier
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.data.Omemo
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.I18n
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg

/** Вкладка «Настройки». Каждый раздел открывается отдельным экраном. */
@SuppressLint("BatteryLife")
@Composable
fun SettingsTab(open: (String) -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    var leaving by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(false) }
    if (leaving) LogoutDialog(onDismiss = { leaving = false }, onOpenBackup = { open("backup") })
    if (language) ChoiceDialog(
        t("Язык"), I18n.LANGUAGES.map { (code, name) -> code to if (code == "system") t(name) else name },
        AppSettings.language, { language = false },
    ) { AppSettings.updateLanguage(it) }

    // разрешение работать в фоне меняют в настройках телефона: перечитываем, когда вернулись
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var batteryFree by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { batteryFree = power.isIgnoringBatteryOptimizations(context.packageName) }

    if (AppSettings.md3) {
        Md3Settings(open, batteryFree, onLanguage = { language = true }, onLeave = { leaving = true }, onBattery = {
            val intent = if (batteryFree) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName))
            runCatching { context.startActivity(intent) }
        })
        return
    }

    Column(Modifier.fillMaxSize()) {
        BigTitle(t("Настройки"))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp + LocalDockInset.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card {
                Row(Modifier.fillMaxWidth().clickable { open("profile") }.padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(XmppClient.myName.ifEmpty { t("Я") }, 58.dp, image = XmppClient.myAvatar)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(XmppClient.myName, color = c.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(XmppClient.myJid, color = c.sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                    Glyph(Ico.RIGHT, 19.dp, c.sub)
                }
            }
            Card {
                MenuRow(Ico.BELL, t("Уведомления и звук"), onClick = { open("notify") })
                MenuRow(Ico.BRUSH, t("Оформление"), onClick = { open("appearance") })
                MenuRow(Ico.GLOBE, t("Язык"), value = t(I18n.label(AppSettings.language)), onClick = { language = true })
            }
            Card {
                MenuRow(Ico.LOCK, t("Код-пароль и защита"), onClick = { open("security") })
                MenuRow(
                    Ico.BATTERY, t("Работа в фоне"), sub = if (batteryFree) null else t("Ограничена. Нажмите и разрешите, чтобы сообщения приходили сразу"),
                    value = if (batteryFree) t("Разрешена") else null, color = if (batteryFree) c.textPrimary else c.danger,
                    onClick = {
                        val intent = if (batteryFree) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + context.packageName))
                        runCatching { context.startActivity(intent) }
                    },
                )
                MenuRow(Ico.SAVE, t("Резервная копия"), onClick = { open("backup") })
            }
            Card {
                MenuRow(Ico.INFO, t("О приложении"), onClick = { open("about") })
                if (AppSettings.passcodeSet) MenuRow(Ico.LOCK, t("Заблокировать сейчас"), onClick = { AppLock.lockNow() })
                MenuRow(Ico.EXIT, t("Выйти"), color = c.danger, onClick = { leaving = true })
            }
        }
    }
}

/** Системный выбор мелодии. Возвращает запуск; [onPicked] получает "silent", "default" или адрес мелодии. */
@Composable
fun rememberSoundPicker(onPicked: (String) -> Unit): (current: String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri = res.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            onPicked(when (uri) { null -> "silent"; Settings.System.DEFAULT_NOTIFICATION_URI -> "default"; else -> uri.toString() })
        }
    }
    return { current ->
        val now = when (current) { "silent" -> null; "default" -> Settings.System.DEFAULT_NOTIFICATION_URI; else -> Uri.parse(current) }
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, t("Звук уведомлений"))
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_NOTIFICATION_URI)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, now)
        runCatching { launcher.launch(intent) }
    }
}

/** «Уведомления и звук». */
@Composable
fun NotifyScreen(onBack: () -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    var soundTitle by remember { mutableStateOf(Notifier.soundTitle(context)) }
    val pick = rememberSoundPicker { sound ->
        Notifier.applySound(context, sound, AppSettings.vibrate)
        soundTitle = Notifier.soundTitle(context)
    }
    var lockCalls by remember { mutableStateOf(Notifier.canShowCallsOnLockScreen(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { lockCalls = Notifier.canShowCallsOnLockScreen(context) }
    CardsScreen(t("Уведомления и звук"), onBack) {
        Card {
            MenuRow(Ico.SOUND, t("Звук"), value = soundTitle, onClick = { pick(AppSettings.notificationSound) })
            SwitchRow(Ico.VIBRATE, t("Вибрация"), AppSettings.vibrate) { Notifier.applySound(context, AppSettings.notificationSound, it) }
            MenuRow(Ico.CHATS, t("Дополнительно"), t("Всплывающие уведомления, на экране блокировки и др."), arrow = true, onClick = { runCatching { context.startActivity(Notifier.channelSettingsIntent(context)) } })
        }
        Hint(t("Свой звук для отдельного человека или группы ставится в профиле чата."))
        Card {
            SwitchRow(Ico.BELL, t("Скрывать текст"), AppSettings.hidePreview, t("Вместо имени и текста будет «Новое сообщение»"), slash = true) { AppSettings.updateHidePreview(it) }
        }
        Card {
            MenuRow(
                Ico.PHONE, t("Звонки на экране блокировки"),
                if (lockCalls) t("Включено: входящий звонок откроется на весь экран") else t("Выключено! Нажмите и разрешите «Полноэкранные уведомления»"),
                color = if (lockCalls) c.textPrimary else c.danger, arrow = true,
                onClick = { runCatching { context.startActivity(Notifier.lockScreenCallsSettingsIntent(context)) } },
            )
        }
    }
}

/** «Код-пароль и защита». */
@Composable
fun SecurityScreen(onBack: () -> Unit, onSetPasscode: () -> Unit, onBlocked: () -> Unit = {}) {
    val context: Context = LocalContext.current
    val activity = context as? FragmentActivity
    var note by remember { mutableStateOf<String?>(null) }
    var autoLock by remember { mutableStateOf(false) }
    var turnOff by remember { mutableStateOf(false) }
    val key = remember { Omemo.ownFingerprint() }
    note?.let { AppDialog(t("Не получилось"), { note = null }, it, buttons = { WideButton(t("Понятно")) { note = null } }) }
    if (autoLock) ChoiceDialog(t("Автоблокировка"), AppSettings.autoLockOptions.map { (ms, name) -> ms to t(name) }, AppSettings.autoLockMs, { autoLock = false }) { AppSettings.updateAutoLock(it) }
    if (turnOff) Confirm(t("Выключить код-пароль?"), t("Приложение будет открываться сразу."), t("Выключить"), { turnOff = false }) { AppSettings.clearPasscode() }
    CardsScreen(t("Код-пароль и защита"), onBack) {
        Card {
            SwitchRow(Ico.LOCK, t("Код-пароль"), AppSettings.passcodeSet) { if (it) onSetPasscode() else turnOff = true }
            if (AppSettings.passcodeSet) {
                SwitchRow(Ico.FACE, t("Отпечаток или лицо"), AppSettings.biometricUnlock, t("Код-пароль всё равно можно ввести в любой момент")) { on ->
                    when {
                        !on -> AppSettings.updateBiometric(false)
                        activity == null -> Unit
                        !AppLock.isBiometricAvailable(context) -> note = t("На телефоне не настроены отпечаток или распознавание лица. ") + t("Включите их в Настройках → Безопасность и конфиденциальность → Биометрия.")
                        else -> AppLock.authenticate(activity, t("Проверка отпечатка или лица")) { AppSettings.updateBiometric(true) }
                    }
                }
                MenuRow(Ico.CLOCK, t("Автоблокировка"), value = t(AppSettings.autoLockLabel()), onClick = { autoLock = true })
                MenuRow(Ico.EDIT, t("Сменить код-пароль"), onClick = onSetPasscode)
            }
        }
        Card { SwitchRow(Ico.LINK, t("Превью ссылок"), AppSettings.linkPreviews) { AppSettings.updateLinkPreviews(it) } }
        Hint(t("Для превью телефон сам открывает ссылку, и сайт видит ваш IP."))
        Card { MenuRow(Ico.BAN, t("Заблокированные"), value = com.yarthorn.messenger.data.Blocked.list.size.takeIf { it > 0 }?.toString(), arrow = true, onClick = onBlocked) }
        if (key != null) Card { KeyRow(t("Отпечаток этого устройства"), key) }
    }
}

/** Ключ шифрования: название и сам отпечаток, который можно выделить. */
@Composable
fun KeyRow(title: String, key: String) {
    val c = Tg.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 9.dp)) {
        Glyph(Ico.KEY, 22.dp, c.sub, Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 16.sp)
            SelectionContainer { Text(key, color = c.sub, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp)) }
        }
    }
}
