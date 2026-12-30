package com.yarthorn.messenger.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import com.yarthorn.messenger.ui.theme.edge
import com.yarthorn.messenger.ui.theme.liquidGlass
import com.yarthorn.messenger.ui.theme.backdropSource
import com.yarthorn.messenger.ui.theme.rememberBackdrop
import com.yarthorn.messenger.ui.components.Hint
import androidx.compose.material3.Slider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.yarthorn.messenger.data.AppSettings
import com.yarthorn.messenger.ui.components.*
import com.yarthorn.messenger.ui.i18n.t
import com.yarthorn.messenger.ui.theme.ACCENTS
import com.yarthorn.messenger.ui.theme.Tg
import com.yarthorn.messenger.ui.theme.TgColors
import com.yarthorn.messenger.ui.theme.buildColors
import java.io.File

/** Готовые обои: «grad:верх,низ» или «color:цвет». */
val WALLPAPERS = listOf(
    "default",
    "grad:FFE6D3B3,FFC9A97F",
    "grad:FFB9D4EC,FF83AAD3",
    "grad:FFEBC3D6,FFC98AAB",
    "grad:FFBFE6D3,FF83C7A6",
    "grad:FFD9CCF0,FFA996D9",
    "grad:FF2B3A4F,FF121A24",
    "grad:FF3B2B4F,FF16121F",
    "grad:FF1F3A2E,FF0D1A14",
    "color:FF000000",
)

fun wallpaperFile(context: Context) = File(context.filesDir, "wallpaper.jpg")

private fun hex(s: String): Color = Color(s.toLong(16))

/** Фон чата по настройке [value] («default» - ровный, цвета панели). */
@Composable
fun ChatWallpaper(modifier: Modifier = Modifier, value: String = AppSettings.wallpaper, colors: TgColors = Tg.colors) {
    val context = LocalContext.current
    when {
        value == "image" && wallpaperFile(context).exists() -> {
            val f = wallpaperFile(context)
            Box(modifier) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(f).memoryCacheKey("wallpaper-" + f.lastModified()).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // в ночной теме слегка затемняем - так текст читается лучше
                if (colors.isDark) Box(Modifier.fillMaxSize().background(Color(0x55000000)))
            }
        }
        value.startsWith("grad:") -> {
            val (a, b) = value.removePrefix("grad:").split(',').let { parts -> hex(parts[0]) to hex(parts.getOrElse(1) { parts[0] }) }
            Box(modifier.background(Brush.verticalGradient(listOf(a, b))))
        }
        value.startsWith("color:") -> Box(modifier.background(hex(value.removePrefix("color:"))))
        else -> Box(modifier.background(colors.surface))
    }
}

/** Скопировать картинку из галереи в обои (уменьшаем до ~1600 px). */
private fun saveWallpaper(context: Context, uri: Uri): Boolean = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    var sample = 1
    while (maxOf(opts.outWidth, opts.outHeight) / sample > 2400) sample *= 2
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return false
    wallpaperFile(context).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    true
}.getOrDefault(false)

/** «Оформление»: тема, цвет и фон чатов с живым примером сверху. */
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val c = Tg.colors
    val context = LocalContext.current
    var wallpapers by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            if (saveWallpaper(context, uri)) AppSettings.updateWallpaper("image")
            else Toast.makeText(context, t("Не удалось открыть картинку"), Toast.LENGTH_SHORT).show()
        }
    }
    CardsScreen(t("Оформление"), onBack) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))) {
            ChatWallpaper(Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PreviewBubble(t("Привет! Как тебе новая тема?"), out = false)
                PreviewBubble(t("Очень нравится"), out = true)
            }
        }
        SectionTitle(t("Тема"))
        Card(Modifier) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ThemeCard(t("Как в системе"), null, AppSettings.darkTheme == null, Modifier.weight(1f)) { AppSettings.followSystem() }
                ThemeCard(t("Тёмная"), true, AppSettings.darkTheme == true, Modifier.weight(1f)) { AppSettings.updateDark(true) }
                ThemeCard(t("Светлая"), false, AppSettings.darkTheme == false, Modifier.weight(1f)) { AppSettings.updateDark(false) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("classic" to t("Классика"), "md3" to "MD3", "fluent" to "Fluent", "glass" to "Glass").forEach { (id, name) ->
                    val on = AppSettings.style == id
                    Box(
                        Modifier.weight(1f).height(42.dp).background(if (on) Tg.colors.button else Tg.colors.pill, RoundedCornerShape(14.dp))
                            .clickable { AppSettings.updateStyle(id) },
                        contentAlignment = Alignment.Center,
                    ) { Text(name, color = if (on) Color.White else Tg.colors.textPrimary, fontSize = 13.sp, maxLines = 1) }
                }
            }
            if (AppSettings.style == "glass") {
                GlassPreview()
                Hint(t("Размытие"), Modifier.padding(horizontal = 16.dp))
                Slider(AppSettings.glassBlur, { AppSettings.updateGlass(it, AppSettings.glassTint) }, Modifier.padding(horizontal = 16.dp), valueRange = 0f..24f)
                Hint(t("Плотность стекла"), Modifier.padding(horizontal = 16.dp))
                Slider(AppSettings.glassTint, { AppSettings.updateGlass(AppSettings.glassBlur, it) }, Modifier.padding(horizontal = 16.dp), valueRange = 0.1f..0.85f)
            }
            if (AppSettings.md3 && android.os.Build.VERSION.SDK_INT >= 31) {
                SwitchRow(null, "Material You", AppSettings.materialYou) { AppSettings.updateMaterialYou(it) }
            }
            Hint(t("Свой цвет"), Modifier.padding(horizontal = 16.dp))
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(AppSettings.accent.toInt(), it) }
            Slider(
                hsv[0],
                { h -> AppSettings.updateAccent(android.graphics.Color.HSVToColor(floatArrayOf(h, 0.6f, 0.65f)).toLong() and 0xFFFFFFFFL) },
                Modifier.padding(horizontal = 16.dp),
                valueRange = 0f..359f,
            )
            SwitchRow(null, t("Чёрный фон"), AppSettings.amoled, t("В тёмной теме. Бережёт батарею на экранах AMOLED")) { AppSettings.updateAmoled(it) }
        }
        SectionTitle(t("Цвет"))
        Card {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                val current = AppSettings.accent.takeIf { it in ACCENTS } ?: 0L
                ACCENTS.forEachIndexed { i, argb ->
                    val on = current == argb
                    Box(
                        Modifier.size(42.dp).clip(CircleShape).background(buildColors(c.isDark, argb).button).border(if (on) 3.dp else 0.dp, if (on) c.textPrimary else Color.Transparent, CircleShape)
                            .clickable { AppSettings.updateAccent(argb) }.semantics { contentDescription = t("Цвет") + " " + (i + 1) },
                        contentAlignment = Alignment.Center,
                    ) { if (on) Glyph(Ico.CHECK, 20.dp, Color.White) }
                }
            }
        }
        Card {
            val name = when (AppSettings.wallpaper) { "default" -> t("Ровный"); "image" -> t("Своя картинка"); else -> t("Цветной") }
            MenuRow(Ico.PHOTO, t("Фон чатов"), value = name, onClick = { wallpapers = true })
        }
    }
    if (wallpapers) BottomPanel({ wallpapers = false }) {
        SectionTitle(t("Фон чатов"), Modifier.padding(bottom = 12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WALLPAPERS.forEach { w ->
                val on = AppSettings.wallpaper == w
                val shape = RoundedCornerShape(16.dp)
                Box(
                    Modifier.size(76.dp, 116.dp).clip(shape).clickable { AppSettings.updateWallpaper(w) }.border(if (on) 2.5.dp else 1.dp, if (on) c.accent else c.divider, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    ChatWallpaper(Modifier.fillMaxSize(), value = w)
                    if (on) CheckDot(true) else if (w == "default") Text(t("Ровный"), color = c.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        MenuRow(Ico.PHOTO, t("Выбрать из галереи"), color = c.accent, onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            if (AppSettings.wallpaper == "image") CheckDot(true)
        }
    }
}

@Composable
private fun PreviewBubble(text: String, out: Boolean) {
    val c = Tg.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (out) Arrangement.End else Arrangement.Start) {
        Text(
            text, color = if (out) c.bubbleOutText else c.textPrimary, fontSize = 16.sp,
            modifier = Modifier.background(if (out) c.bubbleOut else c.bubbleIn, RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

/** Мини-вид темы: фон и два сообщения. [dark] null - половина тёмная, половина светлая. */
@Composable
private fun ThemeCard(name: String, dark: Boolean?, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Tg.colors
    val shape = RoundedCornerShape(16.dp)
    val first = buildColors(dark ?: true, AppSettings.accent)
    val second = buildColors(dark ?: false, AppSettings.accent)
    Column(modifier.clip(shape).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(92.dp).clip(shape).border(if (on) 2.dp else 1.dp, if (on) c.accent else c.divider, shape)) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().background(first.surface))
                Box(Modifier.weight(1f).fillMaxHeight().background(second.surface))
            }
            Column(Modifier.fillMaxSize().padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(0.56f).height(15.dp).background(if (dark == null) c.quiet else first.bubbleIn, RoundedCornerShape(8.dp)))
                Box(Modifier.align(Alignment.End).fillMaxWidth(0.62f).height(15.dp).background(if (dark == null) c.button else first.bubbleOut, RoundedCornerShape(8.dp)))
            }
        }
        Text(name, color = if (on) c.accent else c.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 7.dp, bottom = 2.dp))
    }
}

/** Образец стекла на пёстром фоне: ползунки видно сразу. */
@Composable
private fun GlassPreview() {
    val c = Tg.colors
    val backdrop = rememberBackdrop()
    val pill = RoundedCornerShape(32.dp)
    Box(Modifier.fillMaxWidth().padding(12.dp).height(150.dp).clip(RoundedCornerShape(18.dp))) {
        Box(
            Modifier.fillMaxSize().backdropSource(backdrop, c.base).drawBehind {
                val colors = listOf(Color(0xFFFF6B6B), Color(0xFFFFC145), Color(0xFF3DD6A0), Color(0xFF4D9BFF), Color(0xFFB57BFF))
                val step = size.width / colors.size
                colors.forEachIndexed { i, color ->
                    drawCircle(color, step * 0.6f, Offset(step * (i + 0.5f), size.height * if (i % 2 == 0) 0.3f else 0.7f))
                }
            },
            contentAlignment = Alignment.Center,
        ) { Text("Komarium  Komarium  Komarium", color = c.textPrimary, fontSize = 18.sp, maxLines = 1) }
        Box(
            Modifier.align(Alignment.Center).size(230.dp, 68.dp).shadow(10.dp, pill).clip(pill)
                .liquidGlass(backdrop, c.field, 32.dp).edge(pill, c.divider),
        )
    }
}
