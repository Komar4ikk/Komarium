package com.yarthorn.messenger

import android.util.Log
import android.os.Looper
import android.app.Application
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.data.XmppClient

class YarthornApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // В Smack есть ошибка: на ответ-ошибку от группы (без ника отправителя) его поток OMEMO падает
        // с NullPointerException и роняет всё приложение. Такие падения в потоках Smack только записываем в журнал.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            val fromSmack = e.stackTrace.any { it.className.startsWith("org.jivesoftware.smack") }
            if (fromSmack && Looper.getMainLooper().thread != thread) {
                Log.e("Yarthorn", "Smack background thread failed (ignored)", e)
            } else {
                previous?.uncaughtException(thread, e)
            }
        }
        AppSettings.init(this)
        AppLock.init()
        Notifier.createChannels(this)
        XmppClient.init(this)
        com.yarthorn.messenger.data.Stickers.init(this)
    }
}
