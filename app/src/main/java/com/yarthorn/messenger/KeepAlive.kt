package com.yarthorn.messenger

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.yarthorn.messenger.data.XmppClient

/**
 * Будильник, который проверяет связь, даже когда телефон спит.
 *
 * Foreground-сервис не даёт убить процесс, но процессор с погашенным экраном всё равно засыпает, и обычные таймеры
 * (пинг раз в минуту, паузы между попытками) замирают. Сервер помнит оборванную сессию лишь несколько минут,
 * потом закрывает её: «Disconnected: Hibernating too long».
 */
class KeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // процесс могли убить - тогда YarthornApp.onCreate уже начал подключение заново
        if (!XmppClient.hasAccount) return
        schedule(context)
        XmppClient.wakeConnection("alarm")
        if (!XmppService.running) {
            // из фона Android разрешает это, только если для приложения сняты ограничения батареи
            runCatching { ContextCompat.startForegroundService(context, Intent(context, XmppService::class.java)) }
        }
    }

    companion object {
        private const val INTERVAL_MS = 5 * 60_000L

        /** Точный будильник доступен без отдельного разрешения, если сняты ограничения батареи; иначе - примерный. */
        @SuppressLint("ScheduleExactAlarm", "MissingPermission")
        fun schedule(context: Context) {
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(
                context, 0, Intent(context, KeepAliveReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val type = AlarmManager.ELAPSED_REALTIME_WAKEUP
            val at = SystemClock.elapsedRealtime() + INTERVAL_MS
            val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
            if (exact && runCatching { am.setExactAndAllowWhileIdle(type, at, pi) }.isSuccess) return
            am.setAndAllowWhileIdle(type, at, pi)
        }
    }
}
