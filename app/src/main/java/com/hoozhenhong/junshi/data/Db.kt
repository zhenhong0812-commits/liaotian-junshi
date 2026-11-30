package com.hoozhenhong.junshi.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlin.math.abs

/** who = "her" / "me"；kind = "text" / "image" / "other"（语音、贴图等） */
data class Msg(val id: Long, val who: String, val text: String, val ts: Long, val kind: String)

data class Choice(
    val id: Long, val ts: Long, val styleIndex: Int, val styleName: String,
    val original: String, val final: String, val edited: Boolean,
)

data class Sample(val id: Long, val text: String, val source: String)

data class AskMsg(val id: Long, val role: String, val text: String, val ts: Long) // role = "user" / "coach"

/**
 * 本地数据库：只有一个对象（她），所以不需要分对话。
 * 所有内容只存在 App 私有空间，30 天自动删除（见 CleanupWorker）。
 */
class Db private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "junshi.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, who TEXT NOT NULL, text TEXT NOT NULL, ts INTEGER NOT NULL, kind TEXT NOT NULL DEFAULT 'text')")
        db.execSQL("CREATE INDEX idx_messages_ts ON messages(ts)")
        db.execSQL("CREATE TABLE choices(id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, style_index INTEGER NOT NULL, style_name TEXT NOT NULL, original TEXT NOT NULL, final TEXT NOT NULL, edited INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE samples(id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL UNIQUE, source TEXT NOT NULL, ts INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE ask(id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT NOT NULL, text TEXT NOT NULL, ts INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE reviews(id INTEGER PRIMARY KEY AUTOINCREMENT, week_start INTEGER NOT NULL, json TEXT NOT NULL, ts INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    // ---------- 聊天记录 ----------

    /** 返回 true = 新消息；IG 会反复更新同一条通知，所以要去重 */
    @Synchronized
    fun addMessage(who: String, text: String, ts: Long, kind: String = "text"): Boolean {
        val window = if (who == "me") 90_000L else 3_000L
        val recent = recentMessages(20)
        if (recent.any { it.who == who && it.text == text && abs(it.ts - ts) <= window }) return false
        writableDatabase.insert("messages", null, ContentValues().apply {
            put("who", who); put("text", text); put("ts", ts); put("kind", kind)
        })
        return true
    }

    fun recentMessages(limit: Int): List<Msg> =
        readableDatabase.rawQuery("SELECT id, who, text, ts, kind FROM messages ORDER BY ts DESC, id DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Msg(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getString(4))) }
        }.reversed()

    fun messagesBetween(from: Long, to: Long): List<Msg> =
        readableDatabase.rawQuery("SELECT id, who, text, ts, kind FROM messages WHERE ts >= ? AND ts < ? ORDER BY ts", arrayOf(from.toString(), to.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Msg(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getString(4))) }
        }

    fun updateMessageText(id: Long, text: String) {
        writableDatabase.update("messages", ContentValues().apply { put("text", text) }, "id = ?", arrayOf(id.toString()))
    }

    // ---------- 他的选择 ----------

    fun addChoice(styleIndex: Int, styleName: String, original: String, final: String) {
        writableDatabase.insert("choices", null, ContentValues().apply {
            put("ts", System.currentTimeMillis()); put("style_index", styleIndex); put("style_name", styleName)
            put("original", original); put("final", final); put("edited", if (original.trim() != final.trim()) 1 else 0)
        })
    }

    fun choicesBetween(from: Long, to: Long): List<Choice> =
        readableDatabase.rawQuery("SELECT id, ts, style_index, style_name, original, final, edited FROM choices WHERE ts >= ? AND ts < ? ORDER BY ts", arrayOf(from.toString(), to.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Choice(c.getLong(0), c.getLong(1), c.getInt(2), c.getString(3), c.getString(4), c.getString(5), c.getInt(6) == 1)) }
        }

    fun recentChoices(limit: Int): List<Choice> =
        readableDatabase.rawQuery("SELECT id, ts, style_index, style_name, original, final, edited FROM choices ORDER BY ts DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Choice(c.getLong(0), c.getLong(1), c.getInt(2), c.getString(3), c.getString(4), c.getString(5), c.getInt(6) == 1)) }
        }

    // ---------- 口吻样本（最多 50 句） ----------

    fun samples(): List<Sample> =
        readableDatabase.rawQuery("SELECT id, text, source FROM samples ORDER BY ts DESC", null).use { c ->
            buildList { while (c.moveToNext()) add(Sample(c.getLong(0), c.getString(1), c.getString(2))) }
        }

    @Synchronized
    fun addSamples(lines: List<String>, source: String) {
        val db = writableDatabase
        lines.map { it.trim() }.filter { it.isNotEmpty() && it.length <= 200 }.forEach { line ->
            db.insertWithOnConflict("samples", null, ContentValues().apply {
                put("text", line); put("source", source); put("ts", System.currentTimeMillis())
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
        db.execSQL("DELETE FROM samples WHERE id NOT IN (SELECT id FROM samples ORDER BY ts DESC LIMIT 50)")
    }

    fun deleteSample(id: Long) {
        writableDatabase.delete("samples", "id = ?", arrayOf(id.toString()))
    }

    // ---------- 问军师 ----------

    fun askHistory(): List<AskMsg> =
        readableDatabase.rawQuery("SELECT id, role, text, ts FROM ask ORDER BY ts", null).use { c ->
            buildList { while (c.moveToNext()) add(AskMsg(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3))) }
        }

    fun addAsk(role: String, text: String) {
        writableDatabase.insert("ask", null, ContentValues().apply {
            put("role", role); put("text", text); put("ts", System.currentTimeMillis())
        })
    }

    fun clearAsk() { writableDatabase.delete("ask", null, null) }

    // ---------- 每周回顾 ----------

    fun latestReview(): Pair<Long, String>? =
        readableDatabase.rawQuery("SELECT week_start, json FROM reviews ORDER BY week_start DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) c.getLong(0) to c.getString(1) else null
        }

    fun saveReview(weekStart: Long, json: String) {
        writableDatabase.delete("reviews", "week_start = ?", arrayOf(weekStart.toString()))
        writableDatabase.insert("reviews", null, ContentValues().apply {
            put("week_start", weekStart); put("json", json); put("ts", System.currentTimeMillis())
        })
    }

    // ---------- 清理 ----------

    fun deleteOlderThan(cutoff: Long) {
        val args = arrayOf(cutoff.toString())
        writableDatabase.delete("messages", "ts < ?", args)
        writableDatabase.delete("choices", "ts < ?", args)
        writableDatabase.delete("ask", "ts < ?", args)
        writableDatabase.delete("reviews", "ts < ?", args)
    }

    /** 换对象时用：删掉跟她有关的一切，保留他的口吻样本 */
    fun wipeConversation() {
        listOf("messages", "choices", "ask", "reviews").forEach { writableDatabase.delete(it, null, null) }
    }

    fun wipeAll() {
        wipeConversation()
        writableDatabase.delete("samples", null, null)
    }

    companion object {
        @Volatile private var inst: Db? = null
        fun get(context: Context): Db = inst ?: synchronized(this) { inst ?: Db(context).also { inst = it } }
    }
}
