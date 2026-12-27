package com.yarthorn.messenger.data

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

/** Превью ссылки: сайт, заголовок, описание, картинка (из тегов og:…). */
data class LinkPreview(
    val url: String,
    val site: String?,
    val title: String?,
    val description: String?,
    val image: String?,
)

/**
 * Загрузка превью ссылок. Страницу запрашивает сам телефон (как в Signal/Conversations),
 * поэтому в настройках это можно выключить.
 */
object LinkPreviews {
    private const val TAG = "LinkPreviews"
    private const val MAX_BYTES = 400_000

    /** url → превью. Нет ключа - ещё не загружали; ключ есть, а превью нет - у страницы нечего показать. */
    val cache = mutableStateMapOf<String, LinkPreview>()
    private val tried: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val limit = Semaphore(3)
    private val main = Handler(Looper.getMainLooper())

    fun request(url: String) {
        if (!AppSettings.linkPreviews) return
        if (!tried.add(url)) return
        scope.launch {
            limit.withPermit {
                val p = runCatching { fetch(url) }.onFailure { Log.d(TAG, "preview failed for $url: ${it.message}") }.getOrNull()
                if (p != null && (p.title != null || p.description != null || p.image != null)) main.post { cache[url] = p }
            }
        }
    }

    private fun fetch(start: String): LinkPreview? {
        var url = URL(start)
        var conn: HttpURLConnection
        var hops = 0
        while (true) {
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36")
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Language", "ru,uk;q=0.9,en;q=0.8")
            }
            val code = conn.responseCode
            if (code in 300..399 && hops < 5) {
                val loc = conn.getHeaderField("Location") ?: return null
                conn.disconnect()
                url = URL(url, loc)
                if (url.protocol != "https" && url.protocol != "http") return null
                hops++
                continue
            }
            if (code !in 200..299) return null
            break
        }
        val type = conn.contentType.orEmpty().lowercase()
        // ссылка прямо на картинку - её и показываем
        if (type.startsWith("image/")) {
            conn.disconnect()
            return LinkPreview(start, url.host?.removePrefix("www."), null, null, url.toString())
        }
        if (!type.contains("html")) {
            conn.disconnect()
            return null
        }
        val cs = Regex("""charset=([\w-]+)""").find(type)?.groupValues?.get(1) ?: "UTF-8"
        val bytes = conn.inputStream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (out.size() < MAX_BYTES) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
        conn.disconnect()
        val html = runCatching { String(bytes, charset(cs)) }.getOrDefault(String(bytes))
        val head = html.substringBefore("</head>", html)

        val metas = HashMap<String, String>()
        Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(head).forEach { m ->
            val tag = m.value
            val key = attr(tag, "property") ?: attr(tag, "name") ?: return@forEach
            val content = attr(tag, "content") ?: return@forEach
            metas.putIfAbsent(key.lowercase(), decode(content).trim())
        }
        val title = metas["og:title"] ?: metas["twitter:title"]
            ?: Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(head)?.groupValues?.get(1)?.let { decode(it).trim() }
        val desc = metas["og:description"] ?: metas["twitter:description"] ?: metas["description"]
        val image = (metas["og:image"] ?: metas["og:image:url"] ?: metas["twitter:image"])
            ?.let { runCatching { URL(url, it).toString() }.getOrNull() }
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        val site = metas["og:site_name"] ?: url.host?.removePrefix("www.")
        return LinkPreview(
            start,
            site?.take(60),
            title?.takeIf { it.isNotBlank() }?.take(200),
            desc?.takeIf { it.isNotBlank() }?.take(300),
            image,
        )
    }

    private fun attr(tag: String, name: String): String? =
        Regex("""\b$name\s*=\s*(["'])(.*?)\1""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(tag)?.groupValues?.get(2)

    private fun decode(s: String): String = s
        .replace(Regex("""&#(\d+);""")) { m -> m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value }
        .replace(Regex("""&#x([0-9a-fA-F]+);""")) { m -> m.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value }
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&")
}
