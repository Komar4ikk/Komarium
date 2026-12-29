package com.yarthorn.messenger.ui.login

import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import com.yarthorn.messenger.ui.i18n.tDyn
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.i18n.I18n
import com.yarthorn.messenger.data.AppSettings
import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.yarthorn.messenger.data.ConversationsBackup
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.yarthorn.messenger.data.ConnState
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg
import androidx.compose.foundation.layout.*

@Composable
fun LoginScreen() {
    val c = Tg.colors
    var jid by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    val restoring = XmppClient.restoreProgress
    val connecting = XmppClient.state == ConnState.CONNECTING || restoring != null
    val scope = rememberCoroutineScope()
    var backup by remember { mutableStateOf<Pair<Uri, ConversationsBackup.Header>?>(null) }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                backup = uri to XmppClient.readBackupHeader(uri)
                localError = null
            } catch (e: Exception) {
                localError = t("Это не резервная копия Yarthorn (.xgb) или Conversations (.ceb)")
            }
        }
    }
    val error = localError ?: XmppClient.lastError?.let { tDyn(it) }


    fun submit() {
        if (connecting) return
        localError = when {
            !jid.contains('@') -> t("Введите JID полностью, например user@jabber.de")
            password.isEmpty() -> t("Введите пароль")
            else -> null
        }
        if (localError == null) XmppClient.login(jid, password)
    }

    var signingUp by rememberSaveable { mutableStateOf(false) }
    if (signingUp) {
        SignUpScreen({ signingUp = false }) { address, pass ->
            jid = address
            password = pass
            signingUp = false
            submit()
        }
        return
    }

    val keyboardOpen = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    Column(Modifier.fillMaxSize().background(c.base).statusBarsPadding().imePadding()) {
        Segments(
            I18n.LANGUAGES.filter { it.first != "system" }, I18n.current, Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) { AppSettings.updateLanguage(it); localError = null }
        // с открытой клавиатурой на логотип места нет
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            if (!keyboardOpen) {
                Logo(78.dp)
                Wordmark(36.dp, Modifier.padding(top = 18.dp))
                Text(
                    t("Войдите с XMPP-аккаунтом. Подойдёт любой сервер."), color = c.sub, fontSize = 15.sp, lineHeight = 20.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        Column(Modifier.fillMaxWidth().panel().navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Field(
                jid, { jid = it.trim(); localError = null }, t("Адрес: user@jabber.de"), ico = Ico.USER, enabled = !connecting,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            Spacer(Modifier.height(12.dp))
            Field(
                password, { password = it; localError = null }, t("Пароль"), ico = Ico.LOCK, password = true, enabled = !connecting,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { submit() }),
            )
            if (error != null) Text(error, color = c.danger, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(14.dp))
            WideButton(t("Войти"), busy = connecting) { submit() }
            Spacer(Modifier.height(6.dp))
            if (restoring != null) Text(tDyn(restoring), color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(10.dp))
            else {
                LinkText(t("Создать аккаунт"), enabled = !connecting) { localError = null; signingUp = true }
                LinkText(t("Восстановить из резервной копии"), enabled = !connecting) { pickBackup.launch(arrayOf("*/*")) }
            }
        }
    }
    backup?.let { (uri, h) ->
        var pass by remember(uri) { mutableStateOf(if (jid.equals(h.jid, true)) password else "") }
        val date = remember(h) { SimpleDateFormat("d MMMM yyyy, HH:mm", Locale(I18n.current)).format(Date(h.timestamp)) }
        AppDialog(t("Резервная копия"), { backup = null }, h.jid + "\n" + t("от %s", date), buttons = {
            WideButton(t("Восстановить"), enabled = pass.isNotEmpty()) {
                jid = h.jid
                XmppClient.restoreFromBackup(uri, pass)
                backup = null
            }
            WideButton(t("Отмена"), kind = Kind.PLAIN) { backup = null }
        }) {
            Text(
                if (h.app == "Yarthorn") t("Введите пароль, который вы задали при создании копии. Переписка восстановится, и мы сразу войдём.")
                else t("Введите пароль от аккаунта, который был при создании копии. Переписка восстановится, и мы сразу войдём."),
                color = c.sub, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
            )
            Field(pass, { pass = it }, t("Пароль"), ico = Ico.LOCK, password = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
        }
    }
}
