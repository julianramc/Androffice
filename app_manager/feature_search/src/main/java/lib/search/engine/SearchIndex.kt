package lib.search.engine

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import lib.search.Folding
import lib.search.SearchQuery
import lib.search.Stamp

/** A document found: where it is and its text. */
internal class Found(val path: String, val name: String, val modified: Long, val text: String)

/**
 * The words of the documents on the device, in SQLite's full-text index (FTS4), folded so case
 * and accents don't matter. It stays in the app's private storage: nothing leaves the phone.
 */
internal class SearchIndex(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE files (id INTEGER PRIMARY KEY, path TEXT UNIQUE NOT NULL, name TEXT NOT NULL, " +
                "modified INTEGER NOT NULL, size INTEGER NOT NULL, scans INTEGER NOT NULL, text TEXT NOT NULL)"
        )
        // Its rows have the ids of the files' rows
        db.execSQL("CREATE VIRTUAL TABLE words USING fts4(content)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS files")
        db.execSQL("DROP TABLE IF EXISTS words")
        onCreate(db)
    }

    /**
     * When each indexed file had changed. With [readScans], photos and PDFs read without their
     * scans are left out, so they are read again.
     */
    fun stamps(readScans: Boolean): Map<String, Stamp> {
        val result = HashMap<String, Stamp>()
        readableDatabase.rawQuery("SELECT path, modified, size, scans FROM files", null).use { cursor ->
            while (cursor.moveToNext()) {
                if (readScans && cursor.getInt(3) == 0) continue
                result[cursor.getString(0)] = Stamp(cursor.getLong(1), cursor.getLong(2))
            }
        }
        return result
    }

    /** [scans]: whether its photos or scanned pages were read. */
    fun put(path: String, name: String, stamp: Stamp, scans: Boolean, text: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            removeRow(db, path)
            val id = db.insertOrThrow("files", null, ContentValues().apply {
                put("path", path)
                put("name", name)
                put("modified", stamp.modified)
                put("size", stamp.size)
                put("scans", if (scans) 1 else 0)
                put("text", text)
            })
            db.insertOrThrow("words", null, ContentValues().apply {
                put("docid", id)
                put("content", Folding.forIndex("$name\n$text"))
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun forget(paths: List<String>) {
        if (paths.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            paths.forEach { removeRow(db, it) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun removeRow(db: SQLiteDatabase, path: String) {
        db.execSQL("DELETE FROM words WHERE docid IN (SELECT id FROM files WHERE path = ?)", arrayOf(path))
        db.delete("files", "path = ?", arrayOf(path))
    }

    /** The newest documents with all the words of [query]. */
    fun search(query: SearchQuery, limit: Int = LIMIT): List<Found> {
        val found = mutableListOf<Found>()
        readableDatabase.rawQuery(
            "SELECT f.path, f.name, f.modified, f.text FROM words JOIN files f ON f.id = words.docid " +
                "WHERE words MATCH ? ORDER BY f.modified DESC LIMIT $limit",
            arrayOf(query.match)
        ).use { cursor ->
            while (cursor.moveToNext()) found += Found(cursor.getString(0), cursor.getString(1), cursor.getLong(2), cursor.getString(3))
        }
        return found
    }

    fun count(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM files", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun clear() {
        writableDatabase.execSQL("DELETE FROM words")
        writableDatabase.execSQL("DELETE FROM files")
    }

    private companion object {
        const val NAME = "document_search.db"
        const val VERSION = 1
        const val LIMIT = 100
    }
}
