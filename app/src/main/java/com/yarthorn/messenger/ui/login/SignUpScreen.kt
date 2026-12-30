package com.yarthorn.messenger.ui.login

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.SignUp
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg

/** Новый аккаунт на выбранном сервере. [onCreated] - адрес и пароль: дальше обычный вход. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignUpScreen(onBack: () -> Unit, onCreated: (String, String) -> Unit) {
    val c = Tg.colors
    val uri = LocalUriHandler.current
    val clip = LocalClipboardManager.current
    var server by rememberSaveable { mutableStateOf(SignUp.servers.first()) }
    var picked by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val answers = remember(SignUp.picture) { mutableStateMapOf<String, String>() }
    var created by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(created) { created?.let { onCreated(it, password) } }
    fun back() { SignUp.reset(); onBack() }
    BackHandler { back() }
    fun pick(s: String) { server = s; picked = true; SignUp.reset() }
    // свежий список пришёл, а человек сервер ещё не выбирал
    LaunchedEffect(Unit) { SignUp.loadServers() }
    LaunchedEffect(SignUp.servers) { if (!picked && !SignUp.busy && server !in SignUp.servers) server = SignUp.servers.first() }

    Column(Modifier.fillMaxSize().background(c.base).imePadding()) {
        TopBar(t("Новый аккаунт"), { back() })
        Column(
            Modifier.weight(1f).fillMaxWidth().panel().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(t("Сервер хранит аккаунт, писать можно людям на любом другом. Все эти бесплатные."), color = c.sub, fontSize = 14.5.sp, lineHeight = 20.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SignUp.servers.forEach { s ->
                    val on = s == server.trim().lowercase()
                    Box(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) c.pill else c.field).clickable(enabled = !SignUp.busy) { pick(s) }.padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
                        Text(s, color = if (on) c.accent else c.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Field(server, { pick(it.trim()) }, t("Сервер"), ico = Ico.GLOBE, enabled = !SignUp.busy, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Field(name, { name = it.trim(); SignUp.error = null }, t("Имя латинскими буквами"), ico = Ico.USER, enabled = !SignUp.busy, keyboard = KeyboardOptions(keyboardType = KeyboardType.Email))
            if (name.isNotEmpty()) Text(t("Ваш адрес: %s", name.lowercase() + "@" + server.lowercase()), color = c.sub, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
            Field(password, { password = it; SignUp.error = null }, t("Пароль"), ico = Ico.LOCK, enabled = !SignUp.busy, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
            Row {
                LinkText(t("Придумать пароль"), enabled = !SignUp.busy) { password = SignUp.newPassword() }
                if (password.isNotEmpty()) LinkText(t("Скопировать")) { clip.setText(AnnotatedString(password)) }
            }
            Text(t("Сохраните пароль. Если его забыть, вернуть аккаунт нельзя."), color = c.danger, fontSize = 14.sp, lineHeight = 19.sp)
            SignUp.picture?.let { bytes ->
                val bmp = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
                if (bmp != null) Image(bmp, t("Код с картинки"), Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.White), contentScale = ContentScale.Fit)
            }
            SignUp.asks.orEmpty().forEach { a -> Field(answers[a.key].orEmpty(), { answers[a.key] = it }, a.label, enabled = !SignUp.busy) }
            SignUp.error?.let { Text(it, color = c.danger, fontSize = 14.5.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
            val site = SignUp.site
            if (site != null) {
                Text(t("Этот сервер регистрирует только на своём сайте. Создайте аккаунт там и вернитесь, чтобы войти."), color = c.textPrimary, fontSize = 14.5.sp, lineHeight = 20.sp)
                WideButton(t("Открыть сайт")) { runCatching { uri.openUri(site) } }
            } else WideButton(t("Создать аккаунт"), enabled = name.isNotEmpty() && password.isNotEmpty() && server.isNotEmpty(), busy = SignUp.busy) {
                SignUp.create(server, name, password, answers.toMap()) { created = it }
            }
        }
    }
}
