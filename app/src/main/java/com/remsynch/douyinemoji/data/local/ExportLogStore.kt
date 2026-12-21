package com.remsynch.douyinemoji.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.remsynch.douyinemoji.domain.model.Sticker

data class ExportLogEntry(
    val time: Long,
    val sourcePath: String,
    val sourceBytes: Long,
    val outputUri: String,
    val outputName: String,
    val outputBytes: Long,
    val beforeCompressionBytes: Long?,
    val compressed: Boolean,
)

data class SyncLogEntry(val sourcePath: String, val sourceBytes: Long, val time: Long)

class ExportLogStore(context: Context, databaseName: String = "export-history.db") : SQLiteOpenHelper(context, databaseName, null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE exports (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, source_path TEXT NOT NULL, source_bytes INTEGER NOT NULL, output_uri TEXT NOT NULL, output_name TEXT NOT NULL, output_bytes INTEGER NOT NULL, before_bytes INTEGER, compressed INTEGER NOT NULL)")
        createSyncTable(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createSyncTable(db)
    }

    private fun createSyncTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE syncs (source_path TEXT PRIMARY KEY NOT NULL, source_bytes INTEGER NOT NULL, time INTEGER NOT NULL)")
    }

    fun recordSynced(stickers: List<Sticker>, replace: Boolean = true, time: Long? = null) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            stickers.forEach { sticker ->
                db.insertWithOnConflict("syncs", null, ContentValues().apply {
                    put("source_path", sticker.localPath); put("source_bytes", sticker.byteSize); put("time", time ?: sticker.updatedAt)
                }, if (replace) SQLiteDatabase.CONFLICT_REPLACE else SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun loadSynced(): List<SyncLogEntry> {
        val result = mutableListOf<SyncLogEntry>()
        readableDatabase.rawQuery("SELECT source_path,source_bytes,time FROM syncs ORDER BY time DESC", null).use { c ->
            while (c.moveToNext()) result.add(SyncLogEntry(c.getString(0), c.getLong(1), c.getLong(2)))
        }
        return result
    }

    fun add(entry: ExportLogEntry) {
        writableDatabase.insertOrThrow("exports", null, ContentValues().apply {
            put("time", entry.time); put("source_path", entry.sourcePath); put("source_bytes", entry.sourceBytes)
            put("output_uri", entry.outputUri); put("output_name", entry.outputName); put("output_bytes", entry.outputBytes)
            if (entry.beforeCompressionBytes != null) put("before_bytes", entry.beforeCompressionBytes) else putNull("before_bytes")
            put("compressed", if (entry.compressed) 1 else 0)
        })
    }

    fun load(): List<ExportLogEntry> {
        val entries = mutableListOf<ExportLogEntry>()
        readableDatabase.rawQuery("SELECT time,source_path,source_bytes,output_uri,output_name,output_bytes,before_bytes,compressed FROM exports ORDER BY id DESC", null).use { cursor ->
            while (cursor.moveToNext()) entries.add(ExportLogEntry(
                cursor.getLong(0), cursor.getString(1), cursor.getLong(2), cursor.getString(3),
                cursor.getString(4), cursor.getLong(5), if (cursor.isNull(6)) null else cursor.getLong(6), cursor.getInt(7) != 0,
            ))
        }
        return entries
    }
}
