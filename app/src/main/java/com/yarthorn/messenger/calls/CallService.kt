package com.yarthorn.messenger.calls

import android.Manifest
import android.app.Service
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import com.yarthorn.messenger.Notifier
import com.yarthorn.messenger.data.XmppClient

/** Пока идёт звонок - Android не отберёт микрофон и не усыпит приложение. */
class CallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val video = intent?.getBooleanExtra(EXTRA_VIDEO, false) == true
        val peer = CallManager.call?.peer
        val name = peer?.let { XmppClient.chat(it)?.contact?.name ?: it.substringBefore('@') } ?: "Звонок"
        var type = 0
        if (Build.VERSION.SDK_INT >= 30) {
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            // камеру указываем только при видеозвонке и только если разрешение уже дано
            if (video && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
        }
        // демонстрация экрана: Android 14+ требует, чтобы служба была «для показа экрана» до начала захвата
        val projection: Intent? = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_PROJECTION, Intent::class.java) }
        if (projection != null && Build.VERSION.SDK_INT >= 29) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        ServiceCompat.startForeground(this, Notifier.CALL_NOTIFICATION_ID, Notifier.ongoingCallNotification(this, name, video), type)
        if (projection != null) CallManager.startScreenShare(projection)
        return START_NOT_STICKY
    }

    companion object {
        const val EXTRA_VIDEO = "video"
        const val EXTRA_PROJECTION = "projection"

        /** Пользователь разрешил показ экрана - переводим службу в нужный режим и начинаем. */
        fun startProjection(context: Context, data: Intent) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, CallService::class.java)
                    .putExtra(EXTRA_VIDEO, true)
                    .putExtra(EXTRA_PROJECTION, data),
            )
        }
    }
}

/** Кнопки «Отклонить» и «Завершить» в уведомлениях. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DECLINE -> CallManager.decline()
            ACTION_HANGUP -> CallManager.hangup()
        }
    }

    companion object {
        const val ACTION_DECLINE = "com.yarthorn.messenger.call.DECLINE"
        const val ACTION_HANGUP = "com.yarthorn.messenger.call.HANGUP"
    }
}
