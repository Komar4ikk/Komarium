package com.yarthorn.messenger.ui

import androidx.compose.runtime.getValue
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import com.yarthorn.messenger.ui.theme.screenBg
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.CompositionLocalProvider
import com.yarthorn.messenger.ui.theme.liquidGlass
import com.yarthorn.messenger.ui.theme.backdropSource
import com.yarthorn.messenger.ui.theme.rememberBackdrop
import com.yarthorn.messenger.ui.theme.LocalDockInset
import com.yarthorn.messenger.ui.theme.Backdrop
import com.yarthorn.messenger.ui.theme.edge
import com.yarthorn.messenger.data.AppSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.ui.chats.ChatsTab
import com.yarthorn.messenger.ui.chats.UnreadBadge
import com.yarthorn.messenger.ui.components.Glyph
import com.yarthorn.messenger.ui.components.Ico
import com.yarthorn.messenger.ui.contacts.CallsTab
import com.yarthorn.messenger.ui.contacts.ContactsTab
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.settings.SettingsTab
import com.yarthorn.messenger.ui.theme.Tg

enum class Tab(val title: String, val ico: Ico) {
    CHATS("Чаты", Ico.CHATS), CONTACTS("Контакты", Ico.PEOPLE), CALLS("Звонки", Ico.PHONE), SETTINGS("Настройки", Ico.GEAR)
}

/** Главный экран: четыре вкладки снизу. [open] - перейти на другой экран по маршруту из MainActivity. */
@Composable
fun HomeScreen(open: (route: String) -> Unit, onOpenChat: (String) -> Unit, onOpenMessage: (String, Long) -> Unit, start: Tab = Tab.CHATS) {
    val c = Tg.colors
    var tab by rememberSaveable { mutableStateOf(start) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val saved = rememberSaveableStateHolder()
    // «Назад» с любой вкладки ведёт к чатам, и только оттуда - из приложения
    BackHandler(enabled = tab != Tab.CHATS && !searching) { tab = Tab.CHATS }
    val glass = AppSettings.style == "glass" && !searching
    val backdrop = rememberBackdrop()
    val inset = if (glass) 90.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    Box(Modifier.fillMaxSize().screenBg(c.base)) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).then(if (glass) Modifier.backdropSource(backdrop, c.base) else Modifier)) {
            CompositionLocalProvider(LocalDockInset provides inset) {
            saved.SaveableStateProvider(tab) {
                when (tab) {
                    Tab.CHATS -> ChatsTab(searching, { searching = it }, open, onOpenChat, onOpenMessage)
                    Tab.CONTACTS -> ContactsTab(searching, { searching = it }, onOpenChat)
                    Tab.CALLS -> CallsTab()
                    Tab.SETTINGS -> SettingsTab(open)
                }
            }
            }
        }
        if (!searching && !glass) BottomTabs(tab) { tab = it }
    }
    if (glass) BottomTabs(tab, Modifier.align(Alignment.BottomCenter), backdrop) { tab = it }
    }
}

@Composable
private fun BottomTabs(current: Tab, modifier: Modifier = Modifier, backdrop: Backdrop? = null, onPick: (Tab) -> Unit) {
    val c = Tg.colors
    val unread = XmppClient.chats.count { it.unread > 0 && !it.muted && !it.archived && !it.request }
    val style = AppSettings.style
    val dock = RoundedCornerShape(32.dp)
    val frame = when (style) {
        "glass" -> modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)
            .shadow(14.dp, dock).clip(dock).then(if (backdrop != null) Modifier.liquidGlass(backdrop, c.field, 32.dp) else Modifier.background(c.field)).edge(dock, c.divider).padding(vertical = 8.dp, horizontal = 6.dp)
        "md3" -> Modifier.fillMaxWidth().background(c.field).navigationBarsPadding().padding(vertical = 12.dp, horizontal = 6.dp)
        else -> Modifier.fillMaxWidth().background(c.base).navigationBarsPadding().padding(vertical = 8.dp, horizontal = 6.dp)
    }
    BoxWithConstraints(frame) {
        if (style == "glass" && backdrop != null) {
            // стеклянная капля переезжает под выбранную вкладку
            val cell = maxWidth / Tab.entries.size
            val x by animateDpAsState(cell * current.ordinal + (cell - 68.dp) / 2, spring(dampingRatio = 0.65f, stiffness = 300f), label = "drop")
            val drop = RoundedCornerShape(18.dp)
            Box(
                Modifier.offset(x = x, y = (-2).dp).size(68.dp, 36.dp).clip(drop)
                    .liquidGlass(backdrop, Color.White, 18.dp, tintAlpha = 0.16f, blurDp = 1f).edge(drop, c.divider),
            )
        }
        Row(Modifier.fillMaxWidth()) {
        Tab.entries.forEach { tab ->
            val on = tab == current
            Column(
                Modifier.weight(1f)
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onPick(tab) }
                    .semantics { selected = on },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Box(Modifier.size(60.dp, 32.dp).clip(RoundedCornerShape(16.dp)).background(if (on && style != "fluent" && style != "glass") c.pill else Color.Transparent), contentAlignment = Alignment.Center) {
                        Glyph(tab.ico, 22.dp, if (on) c.accent else c.sub)
                        if (on && style == "fluent") Box(Modifier.align(Alignment.BottomCenter).size(18.dp, 3.dp).background(c.accent, RoundedCornerShape(2.dp)))
                    }
                    if (tab == Tab.CHATS && unread > 0) UnreadBadge(unread, muted = false, Modifier.align(Alignment.TopEnd).offset(x = 1.dp, y = (-3).dp), small = true)
                }
                Text(
                    t(tab.title), color = if (on) c.textPrimary else c.sub, fontSize = 12.5.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
    }
}
