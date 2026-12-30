package com.yarthorn.messenger.ui.settings

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.Updates
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg

/** «О приложении»: версия, что умеет, протоколы, библиотеки и лицензии. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val uri = LocalUriHandler.current
    var licenses by remember { mutableStateOf(false) }
    var protocols by remember { mutableStateOf(false) }
    val version = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            "${info.versionName} ($code)"
        }.getOrDefault("?")
    }
    CardsScreen(t("О приложении"), onBack) {
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Logo(78.dp)
            Wordmark(32.dp, Modifier.padding(top = 14.dp))
            Text(t("Версия %s", version), color = c.sub, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
            Text(t("На базе Yarthorn %s", "1.2.1"), color = c.sub, fontSize = 13.5.sp)
        }
        Card {
            val fresh = Updates.found
            if (fresh != null) MenuRow(Ico.SAVE, t("Скачать версию %s", fresh), t("Откроется страница выпуска. Установите поверх, переписка останется."), color = c.accent, onClick = { runCatching { uri.openUri(Updates.url) } })
            else MenuRow(Ico.SWAP, if (Updates.checking) t("Проверяю…") else t("Проверить обновления"), Updates.note, onClick = { Updates.check() })
            SwitchRow(Ico.CLOCK, t("Проверять раз в день"), Updates.auto) { Updates.updateAuto(it) }
        }
        Hint(t("Проверка идёт через GitHub, он видит ваш IP. Больше ничего не отправляется."))
        Card {
            MenuRow(Ico.LOCK, t("Сквозное шифрование"), t("OMEMO для сообщений и файлов, как в Conversations; для звонков DTLS-SRTP"), onClick = null)
            MenuRow(Ico.PHONE, t("Звонки"), t("Аудио и видео, демонстрация экрана, Bluetooth, звонки на экране блокировки"), onClick = null)
            MenuRow(Ico.PEOPLE, t("Группы"), t("Закрытые группы с шифрованием, приглашения, участники и роли"), onClick = null)
            MenuRow(Ico.SWAP, t("Синхронизация"), t("История с сервера, отметки «прочитано», правка и удаление, реакции, ответы"), onClick = null)
        }
        Card {
            MenuRow(Ico.USER, XmppClient.myJid, t("Сервер: %s", XmppClient.myJid.substringAfter('@')), onClick = {
                clipboard.setText(AnnotatedString(XmppClient.myJid))
                Toast.makeText(context, t("Адрес скопирован"), Toast.LENGTH_SHORT).show()
            })
            MenuRow(Ico.GLOBE, t("Протоколы"), arrow = true, onClick = { protocols = true })
            MenuRow(Ico.FILE, t("Лицензии"), arrow = true, onClick = { licenses = true })
        }
    }
    if (protocols) AppDialog(t("Протоколы"), { protocols = false }, PROTOCOLS, buttons = { WideButton(t("Закрыть"), kind = Kind.TONAL) { protocols = false } }) {
        Text(t("Совместим с Conversations, Monocles, Gajim, Dino, Cheogram и другими XMPP-клиентами."), color = c.sub, fontSize = 15.sp, lineHeight = 20.5.sp, modifier = Modifier.padding(top = 10.dp))
    }
    if (licenses) AppDialog(t("Открытые библиотеки"), { licenses = false }, buttons = { WideButton(t("Закрыть"), kind = Kind.TONAL) { licenses = false } }) {
        Spacer(Modifier.height(6.dp))
        LIBRARIES.forEach { (name, license) ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(name, color = c.textPrimary, fontSize = 15.sp)
                Text(license, color = c.sub, fontSize = 13.5.sp)
            }
        }
        Text(t("Komarium основан на Yarthorn и распространяется под GPLv3. Код: github.com/Komar4ikk/Komarium"), color = c.sub, fontSize = 13.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

private const val PROTOCOLS = "XMPP (RFC 6120/6121), MAM 0313, Carbons 0280, HTTP Upload 0363, OMEMO 0384, MUC 0045, " +
    "Bookmarks 0402, Receipts 0184, Markers 0333, Chat States 0085, Corrections 0308, Retraction 0424, Replies 0461, " +
    "Reactions 0444, Avatars 0084, Jingle 0166/0167/0176/0320, JMI 0353"

private val LIBRARIES = listOf(
    "Smack" to "Apache 2.0",
    "libsignal-protocol-java (OMEMO)" to "GPLv3",
    "WebRTC (stream-webrtc-android)" to "BSD / Apache 2.0",
    "Jetpack Compose, Room, Media3, CameraX" to "Apache 2.0",
    "Coil" to "Apache 2.0",
    "Roboto" to "SIL Open Font License 1.1",
)
