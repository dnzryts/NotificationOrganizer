package com.notificationorganizer.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.notificationorganizer.domain.AppPref
import com.notificationorganizer.domain.Category
import com.notificationorganizer.domain.NotificationRecord

/** Plain SQLite storage — small, dependency-free and fast enough for a few thousand rows a day. */
class NotificationDatabase(context: Context) :
    SQLiteOpenHelper(context, "notifications.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notifications (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                notif_key TEXT NOT NULL,
                package TEXT NOT NULL,
                app_label TEXT NOT NULL,
                title TEXT,
                body TEXT,
                posted_at INTEGER NOT NULL,
                category TEXT NOT NULL,
                sys_category TEXT,
                is_done INTEGER NOT NULL DEFAULT 0,
                is_starred INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_posted ON notifications(posted_at)")
        db.execSQL("CREATE INDEX idx_package ON notifications(package)")
        db.execSQL(
            """
            CREATE TABLE app_prefs (
                package TEXT PRIMARY KEY,
                app_label TEXT NOT NULL,
                category_override TEXT,
                ignored INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun insert(r: NotificationRecord): Long = writableDatabase.insert("notifications", null, ContentValues().apply {
        put("notif_key", r.key)
        put("package", r.packageName)
        put("app_label", r.appLabel)
        put("title", r.title)
        put("body", r.text)
        put("posted_at", r.postedAt)
        put("category", r.category.name)
        put("sys_category", r.systemCategory)
        put("is_done", if (r.isDone) 1 else 0)
        put("is_starred", if (r.isStarred) 1 else 0)
    })

    /** True when the same notification content was stored recently (apps often re-post on update). */
    fun isDuplicate(key: String, title: String?, text: String?, since: Long): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM notifications WHERE notif_key = ? AND IFNULL(title,'') = ? AND IFNULL(body,'') = ? AND posted_at >= ? LIMIT 1",
            arrayOf(key, title.orEmpty(), text.orEmpty(), since.toString()),
        ).use { return it.moveToFirst() }
    }

    fun between(start: Long, end: Long): List<NotificationRecord> =
        readableDatabase.rawQuery(
            "SELECT * FROM notifications WHERE posted_at >= ? AND posted_at < ? ORDER BY posted_at DESC",
            arrayOf(start.toString(), end.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.toRecord()) } }

    fun setDone(id: Long, done: Boolean) = update(id, "is_done", done)
    fun setStarred(id: Long, starred: Boolean) = update(id, "is_starred", starred)

    private fun update(id: Long, column: String, value: Boolean) {
        writableDatabase.update("notifications", ContentValues().apply { put(column, if (value) 1 else 0) }, "id = ?", arrayOf(id.toString()))
    }

    fun recategorizeApp(pkg: String, category: Category) {
        writableDatabase.update("notifications", ContentValues().apply { put("category", category.name) }, "package = ?", arrayOf(pkg))
    }

    fun deleteById(id: Long) {
        writableDatabase.delete("notifications", "id = ?", arrayOf(id.toString()))
    }

    fun deleteApp(pkg: String) {
        writableDatabase.delete("notifications", "package = ?", arrayOf(pkg))
    }

    fun deleteOlderThan(cutoff: Long): Int =
        writableDatabase.delete("notifications", "posted_at < ?", arrayOf(cutoff.toString()))

    fun deleteAll() {
        writableDatabase.delete("notifications", null, null)
    }

    // ---- app preferences ----

    fun appPrefs(): List<AppPref> =
        readableDatabase.rawQuery(
            """
            SELECT n.package, MAX(n.app_label), p.category_override, IFNULL(p.ignored, 0)
            FROM (SELECT package, app_label FROM notifications UNION SELECT package, app_label FROM app_prefs) n
            LEFT JOIN app_prefs p ON p.package = n.package
            GROUP BY n.package ORDER BY MAX(n.app_label) COLLATE NOCASE
            """.trimIndent(),
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    AppPref(
                        packageName = c.getString(0),
                        appLabel = c.getString(1),
                        categoryOverride = c.getString(2)?.let { Category.fromName(it) },
                        ignored = c.getInt(3) == 1,
                    )
                )
            }
        }

    fun upsertAppPref(pref: AppPref) {
        writableDatabase.insertWithOnConflict("app_prefs", null, ContentValues().apply {
            put("package", pref.packageName)
            put("app_label", pref.appLabel)
            put("category_override", pref.categoryOverride?.name)
            put("ignored", if (pref.ignored) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun Cursor.toRecord() = NotificationRecord(
        id = getLong(getColumnIndexOrThrow("id")),
        key = getString(getColumnIndexOrThrow("notif_key")),
        packageName = getString(getColumnIndexOrThrow("package")),
        appLabel = getString(getColumnIndexOrThrow("app_label")),
        title = getString(getColumnIndexOrThrow("title")),
        text = getString(getColumnIndexOrThrow("body")),
        postedAt = getLong(getColumnIndexOrThrow("posted_at")),
        category = Category.fromName(getString(getColumnIndexOrThrow("category"))),
        systemCategory = getString(getColumnIndexOrThrow("sys_category")),
        isDone = getInt(getColumnIndexOrThrow("is_done")) == 1,
        isStarred = getInt(getColumnIndexOrThrow("is_starred")) == 1,
    )
}
