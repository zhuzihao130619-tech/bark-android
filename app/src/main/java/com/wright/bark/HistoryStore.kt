package com.wright.bark

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

data class MessageItem(
    val id: Long, val title: String, val subtitle: String, val body: String,
    val url: String, val group: String, val icon: String, val time: Long, val pinned: Boolean,
    val type: String = "",
    val image: String = "",
    val expires: Long = 0,
    val pushId: String = ""
)

/** SQLite persistence (prompt allows SQLite instead of Room); migrates legacy SharedPreferences JSON once. */
object HistoryStore {
    private class Helper(c: Context) : SQLiteOpenHelper(c, "bark.db", null, 4) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT,title TEXT,subtitle TEXT,body TEXT,url TEXT,grp TEXT,icon TEXT,time INTEGER,pinned INTEGER DEFAULT 0,expires INTEGER DEFAULT 0,push_id TEXT DEFAULT '',msg_type TEXT DEFAULT '',image TEXT DEFAULT '')")
        }
        override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
            // v2: Bark ttl (expires) + id (push_id) support.
            try { db.execSQL("ALTER TABLE messages ADD COLUMN expires INTEGER DEFAULT 0") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE messages ADD COLUMN push_id TEXT DEFAULT ''") } catch (_: Exception) {}
            // v3: Bark markdown type.
            try { db.execSQL("ALTER TABLE messages ADD COLUMN msg_type TEXT DEFAULT ''") } catch (_: Exception) {}
            // v4: Bark image (shown in history like iOS MessageItemView).
            try { db.execSQL("ALTER TABLE messages ADD COLUMN image TEXT DEFAULT ''") } catch (_: Exception) {}
        }
    }
    private var helper: Helper? = null
    @Synchronized private fun db(c: Context): SQLiteDatabase {
        if (helper == null) { helper = Helper(c.applicationContext); migrate(c) }
        return helper!!.writableDatabase
    }
    private fun migrate(c: Context) {
        val p = c.getSharedPreferences("bark", Context.MODE_PRIVATE)
        if (p.getBoolean("migrated_sqlite", false)) return
        try {
            val arr = JSONArray(p.getString("history", "[]") ?: "[]")
            val d = helper!!.writableDatabase
            for (i in arr.length() - 1 downTo 0) {
                val o = arr.getJSONObject(i)
                d.insert("messages", null, ContentValues().apply {
                    put("title", o.optString("title")); put("subtitle", o.optString("subtitle"))
                    put("body", o.optString("body")); put("url", o.optString("url"))
                    put("grp", o.optString("group")); put("icon", o.optString("icon"))
                    put("time", o.optLong("time", System.currentTimeMillis())); put("pinned", 0)
                })
            }
        } catch (_: Exception) {}
        p.edit().putBoolean("migrated_sqlite", true).apply()
    }
    @Synchronized fun add(
        c: Context, title: String, subtitle: String, body: String, url: String,
        group: String, icon: String, ttlSeconds: Long? = null, pushId: String = "", msgType: String = "",
        image: String = ""
    ) {
        val d = db(c)
        // Same Bark id updates the previous history entry instead of stacking.
        if (pushId.isNotBlank()) d.delete("messages", "push_id=?", arrayOf(pushId))
        val now = System.currentTimeMillis()
        d.insert("messages", null, ContentValues().apply {
            put("title", title); put("subtitle", subtitle); put("body", body); put("url", url)
            put("grp", group); put("icon", icon); put("time", now); put("pinned", 0)
            put("expires", if (ttlSeconds != null && ttlSeconds > 0) now + ttlSeconds * 1000 else 0)
            put("push_id", pushId); put("msg_type", msgType); put("image", image)
        })
        pruneExpiredLocked(d)
    }
    /** Delete history entries whose Bark ttl has passed. */
    @Synchronized fun pruneExpired(c: Context) { pruneExpiredLocked(db(c)) }
    private fun pruneExpiredLocked(d: SQLiteDatabase) {
        try {
            d.delete("messages", "expires>0 AND expires<?", arrayOf(System.currentTimeMillis().toString()))
        } catch (_: Exception) { /* pre-v2 table without expires column */ }
    }
    @Synchronized fun list(c: Context): List<MessageItem> {
        pruneExpiredLocked(db(c))
        val out = mutableListOf<MessageItem>()
        db(c).rawQuery("SELECT id,title,subtitle,body,url,grp,icon,time,pinned,msg_type,image,expires,push_id FROM messages ORDER BY pinned DESC,time DESC LIMIT 500", null).use { cur ->
            while (cur.moveToNext()) out += MessageItem(cur.getLong(0), cur.getString(1) ?: "", cur.getString(2) ?: "",
                cur.getString(3) ?: "", cur.getString(4) ?: "", cur.getString(5) ?: "", cur.getString(6) ?: "",
                cur.getLong(7), cur.getInt(8) == 1, cur.getString(9) ?: "",
                cur.getString(10) ?: "", cur.getLong(11), cur.getString(12) ?: "")
        }
        return out
    }
    /** iOS MessageDeleteTimeRange: delete messages received in [from, to). */
    @Synchronized fun deleteRange(c: Context, from: Long, to: Long): Int =
        db(c).delete("messages", "time>=? AND time<?", arrayOf(from.toString(), to.toString()))
    @Synchronized fun delete(c: Context, id: Long) { db(c).delete("messages", "id=?", arrayOf(id.toString())) }
    @Synchronized fun deleteByPushId(c: Context, pushId: String) {
        try { db(c).delete("messages", "push_id=?", arrayOf(pushId)) } catch (_: Exception) {}
    }
    @Synchronized fun setPinned(c: Context, id: Long, pinned: Boolean) {
        db(c).update("messages", ContentValues().apply { put("pinned", if (pinned) 1 else 0) }, "id=?", arrayOf(id.toString()))
    }
    @Synchronized fun clear(c: Context) { db(c).delete("messages", null, null) }
    @Synchronized fun deleteGroup(c: Context, group: String) {
        if (group.isEmpty()) db(c).delete("messages", "grp='' OR grp IS NULL", null)
        else db(c).delete("messages", "grp=?", arrayOf(group))
    }
    /** JSON export of all history (settings 导入/导出 via SAF). */
    @Synchronized fun exportJson(c: Context): String {
        val arr = JSONArray()
        for (m in list(c).reversed()) {
            arr.put(JSONObject().apply {
                put("title", m.title); put("subtitle", m.subtitle); put("body", m.body)
                put("url", m.url); put("group", m.group); put("icon", m.icon)
                put("time", m.time); put("pinned", m.pinned); put("type", m.type)
                put("image", m.image); put("expires", m.expires); put("id", m.pushId)
            })
        }
        return arr.toString(2)
    }
    /** Import JSON exported above (append; preserves time/pinned). Returns count. */
    @Synchronized fun importJson(c: Context, text: String): Int {
        val arr = JSONArray(text)
        val d = db(c)
        var n = 0
        d.beginTransaction()
        try {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                d.insert("messages", null, ContentValues().apply {
                    put("title", o.optString("title")); put("subtitle", o.optString("subtitle"))
                    put("body", o.optString("body")); put("url", o.optString("url"))
                    put("grp", o.optString("group")); put("icon", o.optString("icon"))
                    put("time", o.optLong("time", System.currentTimeMillis()))
                    put("pinned", if (o.optBoolean("pinned", false)) 1 else 0)
                    put("msg_type", o.optString("type"))
                    put("image", o.optString("image")); put("expires", o.optLong("expires", 0))
                    put("push_id", o.optString("id"))
                })
                n++
            }
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
        return n
    }
    fun prefs(c: Context) = c.getSharedPreferences("bark", Context.MODE_PRIVATE)
}
