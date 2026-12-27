package com.yarthorn.messenger.calls

import com.yarthorn.messenger.ui.i18n.t
import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import com.yarthorn.messenger.ui.components.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatDuration
import kotlinx.coroutines.delay

/** Идёт ли звонок, ради которого стоит показывать плашку. */
val callBarVisible: Boolean
    get() = CallManager.call?.let { it.status != CallManager.Status.ENDED } == true

/**
 * Плашка «Идёт звонок» сверху приложения:
 * нажатие - вернуться на экран звонка, справа - микрофон и «положить трубку».
 */
@Composable
fun CallBar() {
    val context = LocalContext.current
    val call = CallManager.call
    var last by remember { mutableStateOf(call) }
    if (call != null && call.status != CallManager.Status.ENDED) last = call

    AnimatedVisibility(
        visible = callBarVisible,
        enter = expandVertically(),
        exit = shrinkVertically(),
    ) {
        val c = last ?: return@AnimatedVisibility
        var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
        LaunchedEffect(c.status) {
            while (true) {
                now = SystemClock.elapsedRealtime()
                delay(1000)
            }
        }
        val name = XmppClient.chats.firstOrNull { it.id == c.peer }?.contact?.name
            ?: c.peer.substringBefore('@')
        val state = when (c.status) {
            CallManager.Status.ACTIVE ->
                if (c.startedAt > 0) formatDuration(now - c.startedAt) else t("идёт звонок")
            CallManager.Status.RINGING_IN -> t("входящий звонок")
            CallManager.Status.CONNECTING -> t("соединение…")
            else -> t("вызов…")
        }
        val bg = if (c.status == CallManager.Status.ACTIVE) Color(0xFF2E8B57) else Color(0xFF2472BD)

        Box(
            Modifier
                .fillMaxWidth()
                .background(bg)
                .statusBarsPadding()
                .clickable {
                    context.startActivity(
                        Intent(context, CallActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                    )
                },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBtn(Ico.MIC, t("Микрофон"), tint = Color.White, size = 40.dp, icon = 20.dp, slash = c.muted) { CallManager.toggleMute() }
                Spacer(Modifier.width(4.dp))
                if (c.video) Glyph(Ico.VIDEO, 18.dp, Color.White, Modifier.padding(end = 6.dp))
                Text(
                    name,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    ", $state",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                IconBtn(Ico.HANGUP, t("Завершить"), tint = Color.White, size = 40.dp, icon = 22.dp) {
                    if (c.status == CallManager.Status.RINGING_IN) CallManager.decline() else CallManager.hangup()
                }
            }
        }
    }
}
