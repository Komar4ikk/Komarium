package com.yarthorn.messenger

import com.yarthorn.messenger.ui.i18n.t
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.yarthorn.messenger.data.AppSettings
import android.graphics.BitmapFactory
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import com.yarthorn.messenger.calls.CallActionReceiver
import com.yarthorn.messenger.calls.CallActivity

object Notifier {
    const val EXTRA_CHAT = "chatId"
    /** Канал сообщений; номер меняется при смене звука (см. AppSettings.channelVersion). */
    private val chMessages: String
        get() = if (AppSettings.channelVersion == 0) "messages" else "messages_" + AppSettings.channelVersion
    private const val CH_SERVICE = "service"
    private const val CH_CALLS = "calls"
    private const val INCOMING_CALL_ID = 10
    const val CALL_NOTIFICATION_ID = 11
    const val SERVICE_NOTIFICATION_ID = 1
    /** Одно общее уведомление в скрытом режиме. */
    private const val HIDDEN_NOTIFICATION_ID = 2
    private var hiddenCount = 0
    private const val BRAND_COLOR = 0xFF2472BD.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(messagesChannel())
        // Звонки: мелодию играет само приложение (Ringer), поэтому канал без звука
        nm.createNotificationChannel(
            NotificationChannel(CH_CALLS, t("Звонки"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_SERVICE, t("Фоновое подключение"), NotificationManager.IMPORTANCE_MIN).apply {
                description = t("Нужно, чтобы сообщения приходили, пока приложение свёрнуто")
                setShowBadge(false)
            }
        )
    }

    private fun messagesChannel(): NotificationChannel =
        NotificationChannel(chMessages, t("Сообщения"), NotificationManager.IMPORTANCE_HIGH).apply {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            when (val sound = AppSettings.notificationSound) {
                "silent" -> setSound(null, null)
                "default" -> setSound(Settings.System.DEFAULT_NOTIFICATION_URI, attrs)
                else -> setSound(Uri.parse(sound), attrs)
            }
            enableVibration(AppSettings.vibrate)
            if (AppSettings.vibrate) vibrationPattern = longArrayOf(0, 200, 120, 200)
        }

    /** Поменять звук/вибрацию: старый канал удаляем, создаём новый. */
    fun applySound(context: Context, sound: String, vibrate: Boolean) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel(chMessages)
        // каналы отдельных чатов берут недостающее (звук или вибрацию) из общих - пересоздадим их при следующем уведомлении
        nm.notificationChannels.filter { it.id.startsWith("chat_") }.forEach { nm.deleteNotificationChannel(it.id) }
        AppSettings.updateSound(sound, vibrate)
        nm.createNotificationChannel(messagesChannel())
    }

    private fun chatChannelId(chatId: String, cs: AppSettings.ChatSound): String =
        "chat_" + Integer.toHexString(chatId.hashCode()) + "_" + cs.version + "_" + AppSettings.channelVersion

    /**
     * Канал для уведомлений чата: если у чата свой звук/вибрация - отдельный канал
     * (в Android звук задаётся каналом), иначе общий «Сообщения».
     */
    private fun channelFor(context: Context, chatId: String?, title: String?): String {
        val cs = chatId?.let { AppSettings.chatSound(it) } ?: return chMessages
        if (!cs.isCustom) return chMessages
        val id = chatChannelId(chatId, cs)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sound = cs.sound ?: AppSettings.notificationSound
        val vibrate = cs.vibrate ?: AppSettings.vibrate
        val ch = NotificationChannel(id, t("Чат: %s", title ?: chatId), NotificationManager.IMPORTANCE_HIGH).apply {
            when (sound) {
                "silent" -> setSound(null, null)
                "default" -> setSound(Settings.System.DEFAULT_NOTIFICATION_URI, attrs)
                else -> setSound(Uri.parse(sound), attrs)
            }
            enableVibration(vibrate)
            if (vibrate) vibrationPattern = longArrayOf(0, 200, 120, 200)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        return id
    }

    /** Свой звук/вибрация для чата (null - как во всех чатах). Старый канал чата удаляется. */
    fun applyChatSound(context: Context, chatId: String, sound: String?, vibrate: Boolean?) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val prefix = "chat_" + Integer.toHexString(chatId.hashCode()) + "_"
        nm.notificationChannels.filter { it.id.startsWith(prefix) }.forEach { nm.deleteNotificationChannel(it.id) }
        AppSettings.updateChatSound(chatId, sound, vibrate)
    }

    /** Подпись мелодии: "silent"/"default"/URI. */
    fun soundTitle(context: Context, sound: String): String = when (sound) {
        "silent" -> t("Без звука")
        "default" -> t("По умолчанию")
        else -> runCatching { RingtoneManager.getRingtone(context, Uri.parse(sound))?.getTitle(context) }
            .getOrNull() ?: t("Мелодия")
    }

    /** Название текущей мелодии для экрана настроек. */
    fun soundTitle(context: Context): String = soundTitle(context, AppSettings.notificationSound)

    /** Открыть системные настройки канала сообщений (важность, всплывание, светодиод и т. п.). */
    fun channelSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, chMessages)

    fun serviceNotification(context: Context): Notification =
        NotificationCompat.Builder(context, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND_COLOR)
            .setContentTitle(t("Komarium на связи"))
            .setContentText(t("Сообщения будут приходить в фоне"))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openApp(context, null))
            .build()

    fun showMessage(context: Context, chatId: String, title: String, text: String, request: Boolean = false, silent: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val channel = channelFor(context, chatId, title)
        // Скрытый режим: ни имени, ни текста - только «Новое сообщение».
        if (AppSettings.hidePreview) {
            hiddenCount++
            val summary = if (hiddenCount == 1) t("Новое сообщение") else t("Новых сообщений: %s", hiddenCount)
            val hidden = NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(BRAND_COLOR)
                .setContentTitle("Komarium")
                .setContentText(summary)
                .setNumber(hiddenCount)
                .setSilent(silent)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openApp(context, null))
                .build()
            NotificationManagerCompat.from(context).notify(HIDDEN_NOTIFICATION_ID, hidden)
            return
        }

        // На экране блокировки телефона даже в обычном режиме показываем без текста.
        val publicVersion = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND_COLOR)
            .setContentTitle("Komarium")
            .setContentText(t("Новое сообщение"))
            .build()

        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND_COLOR)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context, chatId))
            // незнакомому не отвечаем, пока не приняли запрос
            .apply { if (!request) addAction(replyAction(context, chatId)).addAction(0, t("Прочитано"), actionIntent(context, chatId, NotificationActionReceiver.ACTION_READ, mutable = false)) }
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
        NotificationManagerCompat.from(context).notify(chatId.hashCode(), n)
    }

    /** «Ответить» с полем ввода прямо в шторке. */
    private fun replyAction(context: Context, chatId: String): NotificationCompat.Action {
        val input = RemoteInput.Builder(NotificationActionReceiver.KEY_REPLY).setLabel(t("Сообщение")).build()
        return NotificationCompat.Action.Builder(
            0, t("Ответить"),
            actionIntent(context, chatId, NotificationActionReceiver.ACTION_REPLY, mutable = true),
        )
            .addRemoteInput(input)
            .setAllowGeneratedReplies(true)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()
    }

    private fun actionIntent(context: Context, chatId: String, action: String, mutable: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            (chatId + action).hashCode(),
            Intent(context, NotificationActionReceiver::class.java).setAction(action).putExtra(EXTRA_CHAT, chatId),
            // поле ввода требует изменяемый PendingIntent (иначе система не сможет вложить текст)
            PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE,
        )

    /** Пользователь открыл приложение - общий счётчик скрытых уведомлений сбрасываем. */
    fun resetHidden(context: Context) {
        hiddenCount = 0
        NotificationManagerCompat.from(context).cancel(HIDDEN_NOTIFICATION_ID)
    }

    /** Входящий звонок: на заблокированном телефоне сразу открывается экран звонка. */
    fun showIncomingCall(context: Context, name: String, avatarPath: String?, video: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val full = PendingIntent.getActivity(
            context, 100,
            Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val answer = PendingIntent.getActivity(
            context, 101,
            Intent(context, CallActivity::class.java)
                .setAction(CallActivity.ACTION_ACCEPT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val decline = PendingIntent.getBroadcast(
            context, 102,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_DECLINE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val person = Person.Builder()
            .setName(name)
            .setImportant(true)
            .apply {
                avatarPath?.let { BitmapFactory.decodeFile(it) }?.let { setIcon(IconCompat.createWithBitmap(it)) }
            }
            .build()
        val n = NotificationCompat.Builder(context, CH_CALLS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND_COLOR)
            .setContentTitle(name)
            .setContentText(if (video) t("Входящий видеозвонок") else t("Входящий аудиозвонок"))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, answer))
            .build()
        NotificationManagerCompat.from(context).notify(INCOMING_CALL_ID, n)
    }

    /**
     * Может ли приложение показывать звонок на весь экран поверх блокировки.
     * На Android 14+ это отдельное разрешение, и для приложений не из Google Play оно часто выключено.
     */
    fun canShowCallsOnLockScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /** Экран системных настроек, где это разрешение включается. */
    fun lockScreenCallsSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= 34) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName))
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }

    fun cancelIncomingCall(context: Context) {
        NotificationManagerCompat.from(context).cancel(INCOMING_CALL_ID)
    }

    /** Уведомление «идёт звонок» с кнопкой «Завершить» (для CallService). */
    fun ongoingCallNotification(context: Context, name: String, video: Boolean = false): Notification {
        val open = PendingIntent.getActivity(
            context, 103,
            Intent(context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val hangup = PendingIntent.getBroadcast(
            context, 104,
            Intent(context, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_HANGUP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CH_CALLS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(BRAND_COLOR)
            .setContentTitle(name)
            .setContentText(if (video) t("Идёт видеозвонок") else t("Идёт звонок"))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setUsesChronometer(true)
            .setContentIntent(open)
            .addAction(0, t("Завершить"), hangup)
            .build()
    }

    fun cancel(context: Context, chatId: String) {
        NotificationManagerCompat.from(context).cancel(chatId.hashCode())
    }

    fun cancelAll(context: Context) {
        NotificationManagerCompat.from(context).cancelAll()
    }

    private fun openApp(context: Context, chatId: String?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (chatId != null) putExtra(EXTRA_CHAT, chatId)
        }
        return PendingIntent.getActivity(
            context,
            chatId?.hashCode() ?: 0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
