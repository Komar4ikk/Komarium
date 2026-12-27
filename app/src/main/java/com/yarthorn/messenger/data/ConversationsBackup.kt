package com.yarthorn.messenger.data

import android.util.JsonReader
import android.util.JsonToken
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Чтение резервной копии Conversations (*.ceb).
 *
 * Файл: заголовок (версия, приложение, JID, время, IV 12 байт, соль 16 байт),
 * дальше AES-128-GCM (ключ - PBKDF2-HMAC-SHA1, 1024 раунда, из пароля аккаунта),
 * внутри gzip. В версии 1 там SQL-инструкции INSERT, с версии 2 (Conversations 2.12.9+) - JSON.
 */
object ConversationsBackup {

    class Header(
        val version: Int,
        val app: String,
        val jid: String,
        val timestamp: Long,
        val iv: ByteArray,
        val salt: ByteArray,
    )

    class WrongPasswordException : IOException("wrong password")
    class NotBackupException : IOException("not a backup")

    fun readHeader(input: InputStream): Header {
        val d = DataInputStream(input)
        try {
            val version = d.readInt()
            if (version !in 1..10) throw NotBackupException()
            val app = d.readUTF()
            val jid = d.readUTF()
            val ts = d.readLong()
            val iv = ByteArray(12).also { d.readFully(it) }
            val salt = ByteArray(16).also { d.readFully(it) }
            if (!jid.contains('@')) throw NotBackupException()
            return Header(version, app, jid, ts, iv, salt)
        } catch (e: NotBackupException) {
            throw e
        } catch (e: Exception) {
            throw NotBackupException()
        }
    }

    /** Расшифровать остаток потока (после заголовка) в файл [out]. Неверный пароль → [WrongPasswordException]. */
    fun decrypt(input: InputStream, header: Header, password: String, out: File) {
        val spec = PBEKeySpec(password.toCharArray(), header.salt, 1024, 128)
        val key = SecretKeyFactory.getInstance("PBKDF2withHmacSHA1").generateSecret(spec).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, header.iv))
        out.outputStream().buffered().use { os ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                cipher.update(buf, 0, n)?.let { os.write(it) }
            }
            try {
                os.write(cipher.doFinal())
            } catch (e: AEADBadTagException) {
                throw WrongPasswordException()
            } catch (e: javax.crypto.BadPaddingException) {
                throw WrongPasswordException()
            }
        }
    }

    /**
     * Пройти по всем строкам таблиц из расшифрованного файла.
     * [onRow] получает имя таблицы (accounts, conversations, messages, …) и значения колонок.
     */
    fun readRows(decrypted: File, onRow: (table: String, values: Map<String, Any?>) -> Unit) {
        val raw = PushbackInputStream(BufferedInputStream(decrypted.inputStream()), 2)
        val head = ByteArray(2)
        val n = raw.read(head)
        if (n > 0) raw.unread(head, 0, n)
        val gz = n == 2 && head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte()
        val stream: InputStream = if (gz) GZIPInputStream(raw, 64 * 1024) else raw
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8), 64 * 1024).use { r ->
            r.mark(4096)
            var first = r.read()
            while (first >= 0 && Character.isWhitespace(first)) first = r.read()
            r.reset()
            if (first == '['.code || first == '{'.code) readJson(r, onRow) else readSql(r, onRow)
        }
    }

    // ------------------------------------------------------------------ JSON (v2)

    private fun readJson(r: BufferedReader, onRow: (String, Map<String, Any?>) -> Unit) {
        val j = JsonReader(r)
        j.isLenient = true
        when (j.peek()) {
            // [{"table":"messages","values":{...}}, ...]
            JsonToken.BEGIN_ARRAY -> {
                j.beginArray()
                while (j.hasNext()) {
                    if (j.peek() != JsonToken.BEGIN_OBJECT) { j.skipValue(); continue }
                    val obj = readObject(j)
                    val table = obj["table"] as? String
                    @Suppress("UNCHECKED_CAST")
                    val values = obj["values"] as? Map<String, Any?>
                    if (table != null && values != null) onRow(table, values)
                }
                j.endArray()
            }
            // {"accounts":[{...}], "conversations":[...], "messages":[...]}
            JsonToken.BEGIN_OBJECT -> {
                j.beginObject()
                while (j.hasNext()) {
                    val table = j.nextName()
                    if (j.peek() != JsonToken.BEGIN_ARRAY) { j.skipValue(); continue }
                    j.beginArray()
                    while (j.hasNext()) {
                        if (j.peek() == JsonToken.BEGIN_OBJECT) onRow(table, readObject(j)) else j.skipValue()
                    }
                    j.endArray()
                }
                j.endObject()
            }
            else -> throw NotBackupException()
        }
    }

    private fun readObject(j: JsonReader): Map<String, Any?> {
        val m = HashMap<String, Any?>()
        j.beginObject()
        while (j.hasNext()) {
            val name = j.nextName()
            m[name] = readValue(j)
        }
        j.endObject()
        return m
    }

    private fun readValue(j: JsonReader): Any? = when (j.peek()) {
        JsonToken.NULL -> { j.nextNull(); null }
        JsonToken.BOOLEAN -> j.nextBoolean()
        JsonToken.NUMBER -> {
            val s = j.nextString()
            s.toLongOrNull() ?: s.toDoubleOrNull() ?: s
        }
        JsonToken.STRING -> j.nextString()
        JsonToken.BEGIN_OBJECT -> readObject(j)
        JsonToken.BEGIN_ARRAY -> {
            val l = ArrayList<Any?>()
            j.beginArray()
            while (j.hasNext()) l.add(readValue(j))
            j.endArray()
            l
        }
        else -> { j.skipValue(); null }
    }

    // ------------------------------------------------------------------ SQL (v1)

    private val INSERT = Regex("""^\s*INSERT\s+(?:OR\s+\w+\s+)?INTO\s+["`]?(\w+)["`]?\s*\(([^)]*)\)\s*VALUES\s*\(""", RegexOption.IGNORE_CASE)

    private fun readSql(r: BufferedReader, onRow: (String, Map<String, Any?>) -> Unit) {
        val sb = StringBuilder()
        var quotes = 0
        while (true) {
            val line = r.readLine() ?: break
            if (sb.isEmpty() && line.isBlank()) continue
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
            quotes += line.count { it == '\'' }
            // строка с текстом может содержать переводы строк: ждём, пока кавычки не закроются
            if (quotes % 2 != 0) continue
            val t = sb.trimEnd()
            if (!(t.endsWith(")") || t.endsWith(");"))) continue
            parseInsert(sb.toString(), onRow)
            sb.setLength(0)
            quotes = 0
        }
        if (sb.isNotEmpty()) parseInsert(sb.toString(), onRow)
    }

    private fun parseInsert(stmt: String, onRow: (String, Map<String, Any?>) -> Unit) {
        val m = INSERT.find(stmt) ?: return
        val table = m.groupValues[1]
        val cols = m.groupValues[2].split(',').map { it.trim().trim('"', '`', '[', ']') }
        val values = parseSqlValues(stmt, m.range.last + 1) ?: return
        if (values.size != cols.size) return
        onRow(table, cols.zip(values).toMap())
    }

    /** Разобрать «'текст',NULL,123,X'ab')» начиная с позиции [start]. */
    private fun parseSqlValues(s: String, start: Int): List<Any?>? {
        val out = ArrayList<Any?>()
        var i = start
        while (i < s.length) {
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length) return null
            val c = s[i]
            when {
                c == '\'' -> {
                    val sb = StringBuilder()
                    i++
                    while (i < s.length) {
                        if (s[i] == '\'') {
                            if (i + 1 < s.length && s[i + 1] == '\'') { sb.append('\''); i += 2; continue }
                            i++
                            break
                        }
                        sb.append(s[i]); i++
                    }
                    out.add(sb.toString())
                }
                (c == 'X' || c == 'x') && i + 1 < s.length && s[i + 1] == '\'' -> {
                    val end = s.indexOf('\'', i + 2)
                    if (end < 0) return null
                    out.add(s.substring(i + 2, end)) // blob в hex - нам не нужен
                    i = end + 1
                }
                else -> {
                    var e = i
                    while (e < s.length && s[e] != ',' && s[e] != ')') e++
                    val tok = s.substring(i, e).trim()
                    out.add(
                        when {
                            tok.equals("NULL", true) -> null
                            else -> tok.toLongOrNull() ?: tok.toDoubleOrNull() ?: tok
                        },
                    )
                    i = e
                }
            }
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length) return null
            when (s[i]) {
                ',' -> i++
                ')' -> return out
                else -> return null
            }
        }
        return null
    }
}

/** Помощники для значений колонок. */
internal fun Map<String, Any?>.str(k: String): String? = (this[k] ?: this[k.lowercase()])?.let {
    when (it) {
        is String -> it
        is Number, is Boolean -> it.toString()
        else -> null
    }
}

internal fun Map<String, Any?>.long(k: String): Long? = (this[k] ?: this[k.lowercase()]).let {
    when (it) {
        is Number -> it.toLong()
        is Boolean -> if (it) 1 else 0
        is String -> it.toLongOrNull()
        else -> null
    }
}
