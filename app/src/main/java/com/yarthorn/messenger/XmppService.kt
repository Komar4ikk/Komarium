package com.yarthorn.messenger

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat

/**
 * Foreground-сервис: пока он запущен, Android не убивает процесс,
 * и XMPP-соединение (живущее в XmppClient) остаётся открытым в фоне.
 */
class XmppService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        ServiceCompat.startForeground(
            this,
            Notifier.SERVICE_NOTIFICATION_ID,
            Notifier.serviceNotification(this),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0,
        )
        KeepAliveReceiver.schedule(this)
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    companion object {
        @Volatile var running = false
            private set
    }
}
