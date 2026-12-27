package com.yarthorn.messenger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.yarthorn.messenger.data.XmppClient

/** Кнопки в уведомлении о сообщении: «Ответить» (ввод прямо в шторке) и «Прочитано». */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getStringExtra(Notifier.EXTRA_CHAT) ?: return
        when (intent.action) {
            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_REPLY)?.toString()?.trim()
                if (!text.isNullOrEmpty()) XmppClient.send(chatId, text)
                XmppClient.markRead(chatId, force = true)
            }
            ACTION_READ -> XmppClient.markRead(chatId, force = true)
        }
        Notifier.cancel(context, chatId)
    }

    companion object {
        const val ACTION_REPLY = "com.yarthorn.messenger.REPLY"
        const val ACTION_READ = "com.yarthorn.messenger.READ"
        const val KEY_REPLY = "reply_text"
    }
}
