package com.yarthorn.messenger.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.mutableStateListOf
import com.yarthorn.messenger.ui.i18n.t
import java.io.File
import java.security.MessageDigest

/**
 * «Мои стикеры»: картинки, которые можно отправить одним нажатием.
 * Хранятся в files/stickers (до 512 px, с прозрачностью). Отправляются как картинка «sticker_….webp» -
 * у нас и в других Yarthorn она показывается крупно и без пузыря, в остальных клиентах - обычной картинкой.
 */
object Stickers {
    val list = mutableStateListOf<File>()
    private lateinit var dir: File

    fun init(context: Context) {
        dir = File(context.filesDir, "stickers").apply { mkdirs() }
        reload()
    }

    private fun reload() {
        list.clear()
        list.addAll(dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList())
    }

    /** Уже есть такой стикер (по содержимому)? */
    fun has(m: Message): Boolean {
        val path = m.file?.localPath ?: return false
        val f = File(path)
        if (!f.exists() || !::dir.isInitialized) return false
        return File(dir, hash(f.readBytes()) + ext()).exists()
    }

    private fun ext() = if (Build.VERSION.SDK_INT >= 30) ".webp" else ".png"

    private fun hash(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }.take(20)

    /** Сохранить картинку как стикер: уменьшаем до 512 px и сохраняем с прозрачностью. */
    private fun save(bytes: ByteArray): File? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0) return null
        var sample = 1
        while (maxOf(opts.outWidth, opts.outHeight) / (sample * 2) >= 512) sample *= 2
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val scale = 512f / maxOf(src.width, src.height)
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true) else src
        val out = File(dir, hash(bytes) + ext())
        out.outputStream().use { os ->
            if (Build.VERSION.SDK_INT >= 30) bmp.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, os)
            else bmp.compress(Bitmap.CompressFormat.PNG, 100, os)
        }
        reload()
        return out
    }

    fun addFromUri(context: Context, uri: Uri) {
        val ok = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            save(bytes) != null
        }.getOrDefault(false)
        Toast.makeText(context, if (ok) t("Стикер добавлен") else t("Не удалось добавить стикер"), Toast.LENGTH_SHORT).show()
    }

    /** Картинку из чата - в стикеры (если её ещё нет на телефоне, сначала скачиваем). */
    fun addFromMessage(context: Context, chatId: String, m: Message) {
        val path = m.file?.localPath
        if (path != null && File(path).exists()) {
            val ok = runCatching { save(File(path).readBytes()) != null }.getOrDefault(false)
            Toast.makeText(context, if (ok) t("Стикер добавлен") else t("Не удалось добавить стикер"), Toast.LENGTH_SHORT).show()
            return
        }
        XmppClient.downloadToLocal(chatId, m) { f ->
            val ok = runCatching { save(f.readBytes()) != null }.getOrDefault(false)
            Toast.makeText(context, if (ok) t("Стикер добавлен") else t("Не удалось добавить стикер"), Toast.LENGTH_SHORT).show()
        }
    }

    fun remove(f: File) {
        f.delete()
        reload()
    }
}
