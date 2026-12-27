package com.yarthorn.messenger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.yarthorn.messenger.data.XmppClient

/** После перезагрузки телефона (или обновления приложения) снова поднимаем фоновое подключение. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // YarthornApp.onCreate уже вызвал XmppClient.init и начал подключение
        if (XmppClient.hasAccount) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, XmppService::class.java))
            }
        }
    }
}
