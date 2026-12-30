package com.yarthorn.messenger.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.MessageDigest
import java.security.SecureRandom

/** Настройки приложения (хранятся отдельно от аккаунта и не сбрасываются при выходе). */
object AppSettings {
    private lateinit var prefs: SharedPreferences

    /** Задан ли код-пароль. Код-пароль = блокировка приложения включена. */
    var passcodeSet by mutableStateOf(false)
        private set

    val lockEnabled: Boolean get() = passcodeSet

    /** Разрешить разблокировку отпечатком/лицом (код-пароль всё равно остаётся запасным вариантом). */
    var biometricUnlock by mutableStateOf(true)
        private set

    /** Через сколько после сворачивания блокировать (мс). 0 - сразу. */
    var autoLockMs by mutableStateOf(0L)
        private set

    /** Варианты автоблокировки. */
    val autoLockOptions: List<Pair<Long, String>> = listOf(
        0L to "Сразу",
        60_000L to "Через 1 минуту",
        5 * 60_000L to "Через 5 минут",
        60 * 60_000L to "Через 1 час",
        5 * 60 * 60_000L to "Через 5 часов",
    )

    fun autoLockLabel(ms: Long = autoLockMs): String =
        autoLockOptions.firstOrNull { it.first == ms }?.second ?: "Сразу"

    /** Уведомления без имени и текста - только «Новое сообщение». */
    var hidePreview by mutableStateOf(true)
        private set

    /** Звук уведомлений: "default" - системный, "silent" - без звука, иначе URI мелодии. */
    var notificationSound by mutableStateOf("default")
        private set

    var vibrate by mutableStateOf(true)
        private set

    /**
     * Номер канала уведомлений. В Android звук канала нельзя поменять после создания,
     * поэтому при смене звука создаём новый канал с новым номером.
     */
    var channelVersion: Int = 0
        private set

    /**
     * Свой звук/вибрация для чата. sound: null - как во всех чатах, "silent", "default" или URI.
     * vibrate: null - как во всех чатах. version растёт при каждой смене (канал Android пересоздаётся).
     */
    data class ChatSound(val sound: String? = null, val vibrate: Boolean? = null, val version: Int = 0) {
        val isCustom: Boolean get() = sound != null || vibrate != null
    }

    private val chatSounds = HashMap<String, ChatSound>()
    /** Счётчик изменений - чтобы экраны перерисовывались после смены звука чата. */
    private var chatSoundsTick by mutableIntStateOf(0)

    fun chatSound(chatId: String): ChatSound {
        @Suppress("UNUSED_VARIABLE") val tick = chatSoundsTick // подписка на изменения
        return chatSounds[chatId] ?: run {
            if (!::prefs.isInitialized) return ChatSound()
            val raw = prefs.getString("chatSound_$chatId", null) ?: return ChatSound()
            val parts = raw.split('\u0001')
            ChatSound(
                sound = parts.getOrNull(0)?.takeIf { it.isNotEmpty() },
                vibrate = when (parts.getOrNull(1)) { "1" -> true; "0" -> false; else -> null },
                version = parts.getOrNull(2)?.toIntOrNull() ?: 0,
            ).also { chatSounds[chatId] = it }
        }
    }

    /** Сохранить звук чата. Возвращает новую запись (с увеличенной версией). */
    fun updateChatSound(chatId: String, sound: String?, vibrate: Boolean?): ChatSound {
        val next = ChatSound(sound, vibrate, chatSound(chatId).version + 1)
        chatSounds[chatId] = next
        chatSoundsTick++
        val v = when (vibrate) { true -> "1"; false -> "0"; null -> "" }
        prefs.edit().putString("chatSound_$chatId", (sound ?: "") + '\u0001' + v + '\u0001' + next.version).apply()
        return next
    }

    /** Чаты, где человек разрешил писать без шифрования, пока у собеседника нет ключей. */
    private var plainOkTick by mutableIntStateOf(0)

    fun plainOk(chatId: String): Boolean {
        @Suppress("UNUSED_VARIABLE") val tick = plainOkTick // подписка на изменения
        return ::prefs.isInitialized && prefs.getBoolean("plainOk_$chatId", false)
    }

    fun setPlainOk(chatId: String, on: Boolean) {
        if (plainOk(chatId) == on) return
        prefs.edit().apply { if (on) putBoolean("plainOk_$chatId", true) else remove("plainOk_$chatId") }.apply()
        plainOkTick++
    }

    fun clearPlainOk() {
        prefs.edit().apply { prefs.all.keys.filter { it.startsWith("plainOk_") }.forEach { remove(it) } }.apply()
        plainOkTick++
    }

    /** Уже спрашивали про звонки на экране блокировки (чтобы не надоедать). */
    val lockCallsAsked: Boolean get() = prefs.getBoolean("lockCallsAsked", false)

    fun markLockCallsAsked() {
        prefs.edit().putBoolean("lockCallsAsked", true).apply()
    }

    /** Ночная тема: null - как в системе. */
    var darkTheme by mutableStateOf<Boolean?>(null)
        private set

    /** Цвет, ARGB из ACCENTS; 0 - синий, как задумано. */
    var accent by mutableStateOf(0L)
        private set

    /** Стиль оформления: classic, md3, fluent или glass. */
    var style by mutableStateOf("classic")
        private set
    val md3: Boolean get() = style == "md3"

    fun updateStyle(value: String) {
        style = value
        prefs.edit().putString("style", value).apply()
    }

    var glassBlur by mutableStateOf(4f)
        private set
    var glassTint by mutableStateOf(0.38f)
        private set
    var materialYou by mutableStateOf(false)
        private set

    fun updateGlass(blur: Float, tint: Float) {
        glassBlur = blur
        glassTint = tint
        prefs.edit().putFloat("glassBlur", blur).putFloat("glassTint", tint).apply()
    }

    fun updateMaterialYou(on: Boolean) {
        materialYou = on
        prefs.edit().putBoolean("materialYou", on).apply()
    }

    /** Чистый чёрный фон в тёмной теме: на AMOLED такие точки не светятся. */
    var amoled by mutableStateOf(false)
        private set

    fun updateAmoled(on: Boolean) {
        amoled = on
        prefs.edit().putBoolean("amoled", on).apply()
    }

    /** Обои чата: default / color:ARGB / grad:ARGB,ARGB / image (files/wallpaper.jpg). */
    var wallpaper by mutableStateOf("default")
        private set

    /** Архив скрыт: в списке чатов не виден, появляется, если потянуть список вниз. */
    var archiveHidden by mutableStateOf(false)
        private set

    fun updateArchiveHidden(hidden: Boolean) {
        archiveHidden = hidden
        prefs.edit().putBoolean("archiveHidden", hidden).apply()
    }

    /** Показывать превью ссылок (страницу загружает телефон). */
    var linkPreviews by mutableStateOf(true)
        private set

    fun updateLinkPreviews(on: Boolean) {
        linkPreviews = on
        prefs.edit().putBoolean("linkPreviews", on).apply()
    }

    /** Язык интерфейса: "" или ru - русский, system - как в системе, en / uk. */
    var language by mutableStateOf("system")
        private set

    /** Тема как в системе. */
    fun followSystem() {
        darkTheme = null
        prefs.edit().remove("dark").apply()
    }

    fun updateAccent(argb: Long) {
        accent = argb
        prefs.edit().putLong("accent", argb).apply()
    }

    fun updateWallpaper(value: String) {
        wallpaper = value
        prefs.edit().putString("wallpaper", value).apply()
    }

    fun updateLanguage(code: String) {
        language = code
        prefs.edit().putString("language", code).apply()
    }

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        // старая блокировка «только по отпечатку» без кода - выключаем, нужен код-пароль
        prefs.edit().remove("lock").apply()
        read()
    }

    /** Перечитать настройки (после восстановления из резервной копии). */
    fun reload(context: Context) {
        if (!::prefs.isInitialized) prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        read()
    }

    private fun read() {
        chatSounds.clear(); chatSoundsTick++; plainOkTick++
        passcodeSet = prefs.getString("passcodeHash", null) != null
        biometricUnlock = prefs.getBoolean("biometric", true)
        autoLockMs = prefs.getLong("autoLockMs", 0L)
        hidePreview = prefs.getBoolean("hidePreview", true)
        notificationSound = prefs.getString("sound", "default") ?: "default"
        vibrate = prefs.getBoolean("vibrate", true)
        channelVersion = prefs.getInt("channelVersion", 0)
        darkTheme = if (prefs.contains("dark")) prefs.getBoolean("dark", false) else null
        accent = prefs.getLong("accent", 0L)
        glassBlur = prefs.getFloat("glassBlur", 4f)
        glassTint = prefs.getFloat("glassTint", 0.38f)
        materialYou = prefs.getBoolean("materialYou", false)
        amoled = prefs.getBoolean("amoled", false)
        style = prefs.getString("style", null) ?: if (prefs.getBoolean("md3", false)) "md3" else "classic"
        wallpaper = prefs.getString("wallpaper", "default") ?: "default"
        language = prefs.getString("language", null) ?: "system"
        linkPreviews = prefs.getBoolean("linkPreviews", true)
        archiveHidden = prefs.getBoolean("archiveHidden", false)
    }

    fun setPasscode(code: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        prefs.edit()
            .putString("passcodeSalt", saltB64)
            .putString("passcodeHash", hash(saltB64, code))
            .apply()
        passcodeSet = true
    }

    fun clearPasscode() {
        prefs.edit().remove("passcodeSalt").remove("passcodeHash").apply()
        passcodeSet = false
    }

    fun checkPasscode(code: String): Boolean {
        val salt = prefs.getString("passcodeSalt", null) ?: return false
        val expected = prefs.getString("passcodeHash", null) ?: return false
        return MessageDigest.isEqual(hash(salt, code).toByteArray(), expected.toByteArray())
    }

    fun updateBiometric(enabled: Boolean) {
        biometricUnlock = enabled
        prefs.edit().putBoolean("biometric", enabled).apply()
    }

    fun updateAutoLock(ms: Long) {
        autoLockMs = ms
        prefs.edit().putLong("autoLockMs", ms).apply()
    }

    fun updateHidePreview(enabled: Boolean) {
        hidePreview = enabled
        prefs.edit().putBoolean("hidePreview", enabled).apply()
    }

    /** Сохранить звук/вибрацию и перейти на новый канал. Возвращает новый номер канала. */
    fun updateSound(sound: String, vibrate: Boolean): Int {
        notificationSound = sound
        this.vibrate = vibrate
        channelVersion += 1
        prefs.edit()
            .putString("sound", sound)
            .putBoolean("vibrate", vibrate)
            .putInt("channelVersion", channelVersion)
            .apply()
        return channelVersion
    }

    fun updateDark(dark: Boolean) {
        darkTheme = dark
        prefs.edit().putBoolean("dark", dark).apply()
    }

    private fun hash(salt: String, code: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest((salt + code).toByteArray())
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }
}
