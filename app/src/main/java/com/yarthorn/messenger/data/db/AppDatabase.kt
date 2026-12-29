package com.yarthorn.messenger.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "messages", indices = [Index("chatJid"), Index("stanzaId")])
data class MessageEntity(
    @PrimaryKey val id: Long,
    val chatJid: String,
    val body: String,
    val timestamp: Long,
    val outgoing: Boolean,
    /** MessageStatus.ordinal: 0 - отправляется, 1 - отправлено, 2 - доставлено, 3 - прочитано */
    val status: Int,
    val stanzaId: String?,
    /** Текст сообщения, на которое отвечаем (цитата). */
    val replyText: String? = null,
    /** Цитата - наше сообщение (true) или собеседника (false). */
    val replyOutgoing: Boolean? = null,
    @ColumnInfo(defaultValue = "0") val edited: Boolean = false,
    /** Удалённые не стираем, а помечаем - чтобы синхронизация с сервером не вернула их обратно. */
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    /** Закреплено в чате (можно закрепить сколько угодно). */
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    /** Вложение: ссылка на сервере (null - ещё не загружено), имя, размер, тип, локальная копия. */
    val fileUrl: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val fileMime: String? = null,
    val localPath: String? = null,
    /** Длительность голосового/кружочка, мс. */
    val duration: Long? = null,
    /** Сообщение было зашифровано OMEMO. */
    @ColumnInfo(defaultValue = "0") val encrypted: Boolean = false,
    /** Запись о звонке (карточка звонка, а не текст). */
    @ColumnInfo(defaultValue = "0") val isCall: Boolean = false,
    /** Реакции: «👍=me,peer|❤️=peer». */
    val reactions: String? = null,
    /** Автор в группе (ник). */
    val sender: String? = null,
    /** id станзы, на которую отвечаем. */
    val replyId: String? = null,
    /** Кто в группе не прочитает (ники по одному в строке). */
    val missed: String? = null,
    /** Когда собеседник прочитал; null - не прочитал или время неизвестно (прочитано до версии 1.2). */
    val readAt: Long? = null,
    /** Отправлено без звука. */
    @ColumnInfo(defaultValue = "0") val silent: Boolean = false,
)

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val jid: String,
    val name: String,
    val unread: Int,
    /** Устарело: с версии 3 закрепление хранится в messages.pinned. */
    val pinnedMessageId: Long? = null,
    /** SHA-1 аватарки контакта (файл avatars/<hash>.jpg). */
    val avatarHash: String? = null,
    /** Шифровать ли переписку OMEMO (если собеседник поддерживает). */
    @ColumnInfo(defaultValue = "1") val omemo: Boolean = true,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val muted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    /** Недописанное сообщение. */
    val draft: String? = null,
    /** Групповой чат (XEP-0045). */
    @ColumnInfo(defaultValue = "0") val isGroup: Boolean = false,
    /** Наш ник в группе. */
    val nick: String? = null,
    /** Запрос от незнакомого или приглашение в группу: ждёт решения. */
    @ColumnInfo(defaultValue = "0") val request: Boolean = false,
    /** Есть в списке контактов на сервере. */
    @ColumnInfo(defaultValue = "1") val isContact: Boolean = true,
)

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(m: MessageEntity)

    /** Все сообщения (для резервной копии) - вызывать не с главного потока. */
    @Query("SELECT * FROM messages ORDER BY timestamp")
    fun allNow(): List<MessageEntity>

    /** Пакетная вставка (импорт резервной копии) - вызывать не с главного потока. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAllNow(list: List<MessageEntity>)

    @Query("SELECT * FROM messages WHERE chatJid = :jid AND deleted = 0 ORDER BY timestamp ASC")
    suspend fun forChat(jid: String): List<MessageEntity>

    /** Для отсева дублей учитываем и удалённые. */
    @Query("SELECT COUNT(*) FROM messages WHERE chatJid = :jid AND stanzaId = :stanzaId")
    suspend fun countStanza(jid: String, stanzaId: String): Int

    @Query("SELECT * FROM messages WHERE chatJid = :jid AND stanzaId = :stanzaId AND deleted = 0 LIMIT 1")
    suspend fun byStanza(jid: String, stanzaId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE chatJid = :jid AND body = :body AND deleted = 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun findByBody(jid: String, body: String): MessageEntity?

    /** Повышает статус, но никогда не понижает (✓✓ не превратится обратно в ✓). */
    @Query("UPDATE messages SET status = :status WHERE id = :id AND status < :status")
    suspend fun raiseStatus(id: Long, status: Int)

    /** Снова «отправляется» - чтобы дослать после ошибки. */
    @Query("UPDATE messages SET status = 0 WHERE id = :id")
    suspend fun markPending(id: Long)

    /** Собеседник прочитал сообщение - значит, и все наши более ранние тоже. */
    @Query(
        "UPDATE messages SET status = 3, readAt = COALESCE(readAt, :at) WHERE chatJid = :jid AND outgoing = 1 " +
            "AND timestamp <= :upTo AND status BETWEEN 1 AND 2"
    )
    suspend fun markReadUpTo(jid: String, upTo: Long, at: Long)

    @Query("UPDATE messages SET body = :body, edited = 1 WHERE id = :id")
    suspend fun updateBody(id: Long, body: String)

    @Query("UPDATE messages SET reactions = :reactions WHERE id = :id")
    suspend fun setReactions(id: Long, reactions: String?)

    @Query("UPDATE messages SET missed = :missed WHERE id = :id")
    suspend fun setMissed(id: Long, missed: String?)

    @Query("UPDATE messages SET encrypted = 1 WHERE id = :id")
    suspend fun setEncrypted(id: Long)

    /** Была ли переписка зашифрованной - тогда открытым текстом молча не отправляем. */
    @Query("SELECT COUNT(*) FROM messages WHERE chatJid = :jid AND encrypted = 1")
    suspend fun countEncrypted(jid: String): Int

    /** Статус сообщения; null - его нет или удалено. */
    @Query("SELECT status FROM messages WHERE id = :id AND deleted = 0")
    suspend fun statusOf(id: Long): Int?

    @Query("UPDATE messages SET localPath = :path WHERE id = :id")
    suspend fun setLocalPath(id: Long, path: String)

    @Query("UPDATE messages SET fileUrl = :url WHERE id = :id")
    suspend fun setFileUrl(id: Long, url: String?)

    @Query("UPDATE messages SET deleted = 1, pinned = 0 WHERE chatJid = :jid")
    suspend fun clearChat(jid: String)

    /** Последняя команда закрепления этого сообщения: она и решает, закреплено ли оно. */
    @Query("SELECT body FROM messages WHERE chatJid = :chat AND replyId = :stanza AND body IN ('!pin', '!unpin') ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun lastPin(chat: String, stanza: String): String?

    @Query("SELECT silent FROM messages WHERE id = :id")
    suspend fun silentOf(id: Long): Boolean?

    @Query("UPDATE messages SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE messages SET deleted = 1, pinned = 0 WHERE id = :id")
    suspend fun markDeleted(id: Long)

    /** Последнее входящее сообщение с id - на него шлём отметку «прочитано». */
    @Query(
        "SELECT * FROM messages WHERE chatJid = :jid AND outgoing = 0 AND stanzaId IS NOT NULL " +
            "AND deleted = 0 ORDER BY timestamp DESC LIMIT 1"
    )
    suspend fun lastIncoming(jid: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE chatJid = :jid AND deleted = 0 ORDER BY timestamp DESC LIMIT 1")
    suspend fun lastForChat(jid: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE outgoing = 1 AND status = 0 AND deleted = 0 ORDER BY timestamp ASC")
    suspend fun pending(): List<MessageEntity>

    /** Для поиска: SQLite не умеет сравнивать кириллицу без учёта регистра, поэтому фильтруем в Kotlin. */
    @Query("SELECT * FROM messages WHERE deleted = 0 ORDER BY timestamp DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<MessageEntity>

    /** Журнал звонков. */
    @Query("SELECT * FROM messages WHERE isCall = 1 AND deleted = 0 ORDER BY timestamp DESC LIMIT 300")
    suspend fun callLog(): List<MessageEntity>

    @Query("SELECT MAX(timestamp) FROM messages")
    suspend fun lastTimestamp(): Long?

    @Query(
        "SELECT * FROM messages m WHERE deleted = 0 AND timestamp = " +
            "(SELECT MAX(timestamp) FROM messages WHERE chatJid = m.chatJid AND deleted = 0) GROUP BY chatJid"
    )
    suspend fun lastPerChat(): List<MessageEntity>

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Dao
interface ChatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(c: ChatEntity)

    @Query("SELECT * FROM chats")
    suspend fun all(): List<ChatEntity>

    @Query("DELETE FROM chats WHERE jid = :jid")
    suspend fun delete(jid: String)

    @Query("DELETE FROM chats")
    suspend fun clear()
}

/** v1 → v2: ответы, правки, удаление, закреплённое сообщение. История сохраняется. */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN replyText TEXT")
        db.execSQL("ALTER TABLE messages ADD COLUMN replyOutgoing INTEGER")
        db.execSQL("ALTER TABLE messages ADD COLUMN edited INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE messages ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chats ADD COLUMN pinnedMessageId INTEGER")
    }
}

/** v2 → v3: несколько закреплённых сообщений в чате. */
private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "UPDATE messages SET pinned = 1 WHERE id IN " +
                "(SELECT pinnedMessageId FROM chats WHERE pinnedMessageId IS NOT NULL)"
        )
    }
}

/** v3 → v4: картинки и файлы. */
private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN fileUrl TEXT")
        db.execSQL("ALTER TABLE messages ADD COLUMN fileName TEXT")
        db.execSQL("ALTER TABLE messages ADD COLUMN fileSize INTEGER")
        db.execSQL("ALTER TABLE messages ADD COLUMN fileMime TEXT")
        db.execSQL("ALTER TABLE messages ADD COLUMN localPath TEXT")
    }
}

/** v4 → v5: длительность голосовых и кружочков. */
private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN duration INTEGER")
    }
}

/** v5 → v6: аватарки контактов. */
private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE chats ADD COLUMN avatarHash TEXT")
    }
}

/** v6 → v7: OMEMO. */
private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN encrypted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chats ADD COLUMN omemo INTEGER NOT NULL DEFAULT 1")
    }
}

/** v7 → v8: записи о звонках отдельным типом (старые записи узнаём по значку и отсутствию id). */
private val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN isCall INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "UPDATE messages SET isCall = 1 WHERE stanzaId IS NULL AND fileName IS NULL " +
                "AND (body LIKE '📞%' OR body LIKE '📹%')"
        )
    }
}

/** v8 → v9: реакции, закреп/звук/архив чатов, черновики. */
private val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN reactions TEXT")
        db.execSQL("ALTER TABLE chats ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chats ADD COLUMN muted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chats ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chats ADD COLUMN draft TEXT")
    }
}

/** v9 → v10: группы. */
private val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN sender TEXT")
        db.execSQL("ALTER TABLE chats ADD COLUMN isGroup INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chats ADD COLUMN nick TEXT")
    }
}

/** v10 → v11: переход к исходному сообщению по нажатию на цитату. */
private val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN replyId TEXT")
    }
}

/** Версия 12: кто в группе не прочитает сообщение. */
private val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN missed TEXT")
    }
}

/** Версия 13: когда прочитали. */
private val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN readAt INTEGER")
    }
}

/** Версия 14: запросы от незнакомых и кто на самом деле в контактах. */
private val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE chats ADD COLUMN request INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE chats ADD COLUMN isContact INTEGER NOT NULL DEFAULT 1")
    }
}

/** Версия 15: сообщения без звука. */
private val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN silent INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(entities = [MessageEntity::class, ChatEntity::class], version = 15, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messages(): MessageDao
    abstract fun chats(): ChatDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "yarthorn.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15)
                .fallbackToDestructiveMigration()
                .build()
    }
}
