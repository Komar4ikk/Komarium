package com.yarthorn.messenger.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.AppLock
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.Tg

private val big = 42.dp
private val small = 18.dp
private val leftShape = RoundedCornerShape(big, small, big, small)
private val rightShape = RoundedCornerShape(small, big, small, big)
private val Ink = Color(0xFF2B2418)

/** Крупная плитка с большим бледным значком. */
@Composable
private fun Tile(ico: Ico, title: String, color: Color, shape: RoundedCornerShape, modifier: Modifier, onClick: () -> Unit) {
    val text = if (color.red + color.green > 1.3f) Ink else Color.White
    Box(modifier.height(128.dp).clip(shape).background(color).clickable(onClick = onClick)) {
        Glyph(ico, 92.dp, text.copy(alpha = 0.16f), Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp))
        Text(title, color = text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).padding(20.dp))
    }
}

@Composable
fun Md3Settings(open: (String) -> Unit, batteryFree: Boolean, onLanguage: () -> Unit, onBattery: () -> Unit, onLeave: () -> Unit) {
    val c = Tg.colors
    val gap = Arrangement.spacedBy(10.dp)
    Column(Modifier.fillMaxSize().background(c.base)) {
        BigTitle(t("Настройки"))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = gap) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(big)).background(c.pill).clickable { open("profile") }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(XmppClient.myName.ifEmpty { t("Я") }, 58.dp, image = XmppClient.myAvatar)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(XmppClient.myName, color = c.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(XmppClient.myJid, color = c.sub, fontSize = 14.sp, maxLines = 1)
                }
            }
            Row(horizontalArrangement = gap) {
                Tile(Ico.BRUSH, t("Оформление"), Color(0xFFF5C396), leftShape, Modifier.weight(1f)) { open("appearance") }
                Tile(Ico.BELL, t("Уведомления и звук"), Color(0xFF75743A), rightShape, Modifier.weight(1f)) { open("notify") }
            }
            Row(horizontalArrangement = gap) {
                Tile(Ico.LOCK, t("Код-пароль и защита"), Color(0xFF955752), rightShape, Modifier.weight(1f)) { open("security") }
                Tile(Ico.GLOBE, t("Язык"), Color(0xFFE5D192), leftShape, Modifier.weight(1f), onLanguage)
            }
            Tile(Ico.BATTERY, t("Работа в фоне"), if (batteryFree) Color(0xFF693829) else c.button, RoundedCornerShape(small, big, small, big), Modifier.fillMaxWidth(), onBattery)
            Row(horizontalArrangement = gap) {
                Tile(Ico.SAVE, t("Резервная копия"), Color(0xFFEBCE93), leftShape, Modifier.weight(1f)) { open("backup") }
                Tile(Ico.INFO, t("О приложении"), Color(0xFF5B3522), rightShape, Modifier.weight(1f)) { open("about") }
            }
            Card {
                if (AppSettings.passcodeSet) MenuRow(Ico.LOCK, t("Заблокировать сейчас"), onClick = { AppLock.lockNow() })
                MenuRow(Ico.EXIT, t("Выйти"), color = c.danger, onClick = onLeave)
            }
        }
    }
}
