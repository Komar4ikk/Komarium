package com.yarthorn.messenger.ui.chat

import com.yarthorn.messenger.ui.i18n.t
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.PhotoCamera
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yarthorn.messenger.data.Attachment
import com.yarthorn.messenger.data.Message
import com.yarthorn.messenger.data.XmppClient
import com.yarthorn.messenger.data.formatSize
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.theme.Tg
import java.io.File

/** Источник картинки: своя локальная копия, если есть, иначе ссылка на сервере. */
internal fun Attachment.model(): Any? =
    localPath?.let { File(it) }?.takeIf { it.exists() } ?: url?.takeIf { !isEncryptedUrl }

/** Картинка в пузыре: скруглённая, время поверх, кружок прогресса при отправке. */
@Composable
fun ImageContent(m: Message) {
    val att = m.file ?: return
    val context = LocalContext.current
    val progress = XmppClient.uploadProgress[m.id]
    Box {
        AsyncImage(
            model = ImageRequest.Builder(context).data(att.model()).crossfade(true).build(),
            contentDescription = t("Фото"),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(min = 150.dp, max = 270.dp)
                .heightIn(min = 100.dp, max = 340.dp)
                .background(Tg.colors.field),
        )
        if (progress != null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(52.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0.02f, 1f) },
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(38.dp),
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .background(Color(0x9E000000), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 1.5.dp),
        ) {
            MessageMeta(m, onImage = true)
        }
    }
}

/** Файл в пузыре: круглый значок, имя, размер; нажатие - скачать. */
@Composable
fun FileContent(m: Message) {
    val att = m.file ?: return
    val c = Tg.colors
    val out = m.outgoing
    val progress = XmppClient.uploadProgress[m.id]
    Column(horizontalAlignment = Alignment.End) {
        Row(
            Modifier.widthIn(min = 180.dp, max = 260.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp).background(if (out) c.button else c.pill, CircleShape), contentAlignment = Alignment.Center) {
                val tint = if (out) Color.White else c.accent
                if (progress != null) CircularProgressIndicator(progress = { progress.coerceIn(0.02f, 1f) }, color = tint, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                else Glyph(if (att.url != null && !out) Ico.SAVE else Ico.FILE, 21.dp, tint)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f, fill = false)) {
                Text(
                    att.name,
                    color = if (out) c.bubbleOutText else c.bubbleInText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val size = formatSize(att.size)
                Text(
                    when {
                        progress != null -> t("Загрузка… %s%", (progress * 100).toInt())
                        size.isNotEmpty() -> size
                        else -> t("Нажмите, чтобы открыть")
                    },
                    color = if (out) c.timeOut else c.timeIn,
                    fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        MessageMeta(m)
    }
}

/** Просмотр картинки на весь экран: щипок - масштаб, двойной тап - приблизить/вернуть. */
@Composable
fun ImageViewer(att: Attachment, onClose: () -> Unit) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    })
                },
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(att.model()).build(),
                contentDescription = t("Фото"),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(4.dp),
            ) {
                IconBtn(Ico.LEFT, t("Закрыть"), tint = Color.White, onClick = onClose)
                Spacer(Modifier.weight(1f))
                if (att.url != null) {
                    IconBtn(Ico.SAVE, t("Скачать"), tint = Color.White) { downloadAttachment(context, att) }
                }
            }
        }
    }
}

/** Выбор, что прикрепить. */
@Composable
fun AttachSheet(onDismiss: () -> Unit, onGallery: () -> Unit, onFile: () -> Unit, onCamera: (video: Boolean) -> Unit = {}) {
    BottomPanel(onDismiss) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            AttachOption(Ico.PHOTO, t("Галерея"), onGallery)
            AttachOption(Ico.CAMERA, t("Фото")) { onCamera(false) }
            AttachOption(Ico.VIDEO, t("Видео")) { onCamera(true) }
            AttachOption(Ico.FILE, t("Файл"), onFile)
        }
    }
}

@Composable
private fun AttachOption(ico: Ico, title: String, onClick: () -> Unit) =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundBtn(ico, title, 60.dp, onClick = onClick)
        Text(title, color = Tg.colors.textPrimary, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
    }

/**
 * Открыть файл в подходящем приложении (PDF-читалка, плеер, архиватор…).
 * Если файла у нас ещё нет - сначала скачиваем (в кружке виден прогресс).
 */
fun openAttachment(context: Context, chatId: String, m: Message) {
    val att = m.file ?: return
    val local = att.localPath?.let { File(it) }?.takeIf { it.exists() }
    when {
        local != null -> openLocalFile(context, local, att.mime)
        att.isEncryptedUrl -> Toast.makeText(context, t("Файл ещё расшифровывается, попробуйте через пару секунд"), Toast.LENGTH_SHORT).show()
        att.url != null -> XmppClient.downloadToLocal(chatId, m) { f -> openLocalFile(context, f, att.mime) }
    }
}

private fun openLocalFile(context: Context, file: File, mime: String) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val type = mime.takeIf { it.isNotBlank() && it != "application/octet-stream" }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
        ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, type)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, t("Нет приложения, чтобы открыть этот файл"), Toast.LENGTH_SHORT).show()
    }
}

/**
 * Сохранить во «Загрузки/Yarthorn». Если файл уже есть у нас (свой или расшифрованный) - копируем,
 * иначе скачиваем системным загрузчиком (с уведомлением о готовности).
 */
fun downloadAttachment(context: Context, att: Attachment) {
    val local = att.localPath?.let { File(it) }?.takeIf { it.exists() }
    if (local != null) {
        val ok = runCatching { saveToDownloads(context, local, att.name, att.mime) }.getOrDefault(false)
        Toast.makeText(
            context,
            if (ok) t("Сохранено: «Загрузки/Yarthorn/%s»", att.name) else t("Не удалось сохранить файл"),
            Toast.LENGTH_SHORT,
        ).show()
        return
    }
    if (att.isEncryptedUrl) {
        Toast.makeText(context, t("Файл ещё расшифровывается, попробуйте через пару секунд"), Toast.LENGTH_SHORT).show()
        return
    }
    val url = att.url ?: return
    runCatching {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(att.name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Yarthorn/" + att.name.replace('/', '_'))
        context.getSystemService(DownloadManager::class.java).enqueue(request)
        Toast.makeText(context, t("Скачивается: %s\nПапка «Загрузки/Yarthorn»", att.name), Toast.LENGTH_SHORT).show()
    }.onFailure {
        Toast.makeText(context, t("Не удалось скачать файл"), Toast.LENGTH_SHORT).show()
    }
}

private fun saveToDownloads(context: Context, file: File, name: String, mime: String): Boolean {
    val safeName = name.replace('/', '_')
    if (Build.VERSION.SDK_INT >= 29) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safeName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Yarthorn")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: return false
        return true
    }
    @Suppress("DEPRECATION")
    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Yarthorn").apply { mkdirs() }
    file.copyTo(File(dir, safeName), overwrite = true)
    return true
}
