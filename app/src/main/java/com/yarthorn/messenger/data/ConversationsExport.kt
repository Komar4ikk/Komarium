package com.yarthorn.messenger.data

import android.util.JsonWriter
import com.yarthorn.messenger.data.db.ChatEntity
import com.yarthorn.messenger.data.db.MessageEntity
import java.io.DataOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Запись резервной копии в формате Conversations (*.ceb, версия 2) - обратный перенос из Yarthorn.
 * Формат тот же, что читает [ConversationsBackup]: заголовок, AES-128-GCM, gzip, JSON
 * [{"table":"accounts","values":{…}}, …]. Conversations требует, чтобы сначала шло "table", потом "values",
 * а пароль копии совпадал с паролем аккаунта внутри неё.
 */
object ConversationsExport {

    /** Возвращает число записанных сообщений. Поток [raw] закрывает вызывающий. */
    fun write(
        raw: OutputStream,
        jid: String,
        password: String,
        chats: List<ChatEntity>,
        messages: List<MessageEntity>,
        keys: Omemo.ExportedKeys?,
    ): Int {
        val random = SecureRandom()
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val d = DataOutputStream(raw)
        d.writeInt(2)
        d.writeUTF("Conversations")
        d.writeUTF(jid)
        d.writeLong(System.currentTimeMillis())
        d.write(iv)
        d.write(salt)
        d.flush()
        val key = SecretKeyFactory.getInstance("PBKDF2withHmacSHA1")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, 1024, 128)).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val w = JsonWriter(OutputStreamWriter(GZIPOutputStream(CipherOutputStream(raw, cipher), 64 * 1024), Charsets.UTF_8))
        w.beginArray()
        val n = writeRows(w, jid, password, chats, messages, keys)
        w.endArray()
        w.close()
        return n
    }

    private fun writeRows(
        w: JsonWriter,
        jid: String,
        password: String,
        chats: List<ChatEntity>,
        messages: List<MessageEntity>,
        keys: Omemo.ExportedKeys?,
    ): Int {
        val account = UUID.randomUUID().toString()
        // порядок важен: сначала аккаунт, потом беседы, потом то, что на них ссылается
        row(
            w, "accounts",
            "uuid" to account,
            "username" to jid.substringBefore('@'),
            "server" to jid.substringAfter('@'),
            "password" to password,
            // бит «выключен»: сам Conversations тоже отдаёт аккаунт выключенным, включают его после переноса
            "options" to 2L,
            "keys" to if (keys == null) "{}" else
                """{"axolotl_reg_id":"${keys.deviceId}","axolotl_cur_prekey_id":"${keys.preKeys.maxOfOrNull { it.first } ?: 0}"}""",
            "port" to 5222L,
        )

        val byChat = messages.filter { !it.deleted }.groupBy { it.chatJid }
        val known = chats.map { it.jid }.toSet()
        val all = chats + (byChat.keys - known).map { ChatEntity(it, it.substringBefore('@'), 0) }
        val convIds = HashMap<String, String>()
        for (c in all) {
            val uuid = UUID.randomUUID().toString()
            convIds[c.jid] = uuid
            row(
                w, "conversations",
                "uuid" to uuid,
                "name" to c.name,
                "accountUuid" to account,
                "contactJid" to c.jid,
                "created" to (byChat[c.jid]?.minOf { it.timestamp } ?: System.currentTimeMillis()),
                "status" to if (c.archived) 1L else 0L,
                "mode" to if (c.isGroup) 1L else 0L,
                "attributes" to attributes(c),
            )
        }

        // чьи ключи известны однозначно (одно устройство) - подпишем ими старые зашифрованные сообщения
        val single = keys?.sessions.orEmpty().groupBy { it.jid }.filterValues { it.size == 1 }.mapValues { it.value[0].fingerprint }
        val used = HashSet<String>()
        var count = 0
        for (c in all) {
            val conv = convIds.getValue(c.jid)
            val list = byChat[c.jid].orEmpty().sortedBy { it.timestamp }
            // непрочитанные - последние [unread] входящих
            val unread = list.filter { !it.outgoing && !it.isCall }.takeLast(c.unread.coerceAtLeast(0)).map { it.id }.toSet()
            for (m in list) {
                // Conversations узнаёт свои отправленные сообщения по uuid (правки, отчёты о доставке, дубли)
                val own = m.stanzaId?.takeIf { m.outgoing && isUuid(it) && it !in used }
                val uuid = own ?: UUID.randomUUID().toString()
                used.add(uuid)
                row(
                    w, "messages",
                    "uuid" to uuid,
                    "conversationUuid" to conv,
                    "timeSent" to m.timestamp,
                    "counterpart" to if (c.isGroup && !m.outgoing && !m.sender.isNullOrEmpty()) c.jid + "/" + m.sender else c.jid,
                    "body" to body(m),
                    "encryption" to if (m.encrypted) 5L else 0L,
                    "status" to status(m),
                    "type" to if (m.isCall) 6L else 0L,
                    "remoteMsgId" to m.stanzaId,
                    "axolotl_fingerprint" to when {
                        !m.encrypted -> null
                        m.outgoing -> keys?.ownFingerprint
                        c.isGroup -> null
                        else -> single[c.jid]
                    },
                    "carbon" to 0L,
                    "read" to if (m.id in unread) 0L else 1L,
                    "oob" to if (m.fileUrl != null && !m.fileUrl.startsWith("aesgcm")) 1L else 0L,
                )
                count++
            }
        }

        if (keys != null) {
            keys.preKeys.forEach { (id, k) -> row(w, "prekeys", "account" to account, "id" to id.toLong(), "key" to k) }
            keys.signedPreKeys.forEach { (id, k) -> row(w, "signed_prekeys", "account" to account, "id" to id.toLong(), "key" to k) }
            keys.sessions.forEach { s ->
                row(w, "sessions", "account" to account, "name" to s.jid, "device_id" to s.device.toLong(), "key" to s.session)
            }
            identity(w, account, jid, true, keys.ownFingerprint, keys.identityKeyPair, "VERIFIED")
            keys.sessions.distinctBy { it.jid to it.fingerprint }
                .filter { it.fingerprint != keys.ownFingerprint }
                .forEach { identity(w, account, it.jid, false, it.fingerprint, it.identityKey, "TRUSTED") }
        }
        return count
    }

    private fun identity(w: JsonWriter, account: String, name: String, own: Boolean, fingerprint: String, key: String, trust: String) = row(
        w, "identities",
        "account" to account,
        "name" to name,
        "ownkey" to if (own) 1L else 0L,
        "fingerprint" to fingerprint,
        "trust" to trust,
        "active" to 1L,
        "last_activation" to System.currentTimeMillis(),
        "key" to key,
    )

    /** Пустые значения не пишем: в базе Conversations останется NULL или значение по умолчанию. */
    private fun row(w: JsonWriter, table: String, vararg values: Pair<String, Any?>) {
        w.beginObject()
        w.name("table").value(table)
        w.name("values").beginObject()
        for ((k, v) in values) {
            when (v) {
                null -> Unit
                is Long -> w.name(k).value(v)
                else -> w.name(k).value(v.toString())
            }
        }
        w.endObject()
        w.endObject()
    }

    private fun attributes(c: ChatEntity): String {
        val o = org.json.JSONObject()
        if (c.muted) o.put("muted_till", Long.MAX_VALUE.toString())
        if (c.pinned) o.put("pinned_on_top", "true")
        if (!c.omemo) o.put("next_encryption", "0")
        if (!c.draft.isNullOrEmpty()) o.put("next_message", c.draft)
        return o.toString()
    }

    private fun status(m: MessageEntity): Long = when {
        !m.outgoing -> 0L
        m.isCall -> 2L
        // не отправленное отдаём как «ошибка отправки», чтобы Conversations не послал его второй раз
        m.status == MessageStatus.SENDING.ordinal -> 3L
        m.status == MessageStatus.DELIVERED.ordinal -> 7L
        m.status == MessageStatus.READ.ordinal -> 8L
        else -> 2L
    }

    private fun body(m: MessageEntity): String = when {
        m.isCall -> callBody(m.body)
        m.fileUrl != null -> m.fileUrl
        m.fileName != null -> "📎 " + m.fileName
        // цитату Conversations хранит прямо в тексте
        m.replyText != null -> m.replyText.lines().joinToString("\n") { "> $it" } + "\n" + m.body
        else -> m.body
    }

    /** «📞 Исходящий звонок · 1:23» → «true:83000»; без длительности - разговора не было. */
    internal fun callBody(text: String): String {
        val t = CALL_TIME.find(text) ?: return "false:0"
        return "true:" + (t.groupValues[1].toLong() * 60 + t.groupValues[2].toLong()) * 1000
    }

    private val CALL_TIME = Regex("""(\d+):(\d\d)\s*$""")

    private fun isUuid(s: String) = UUID_FORMAT.matches(s)

    private val UUID_FORMAT = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
}
