package com.jarvis.offline

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class MemoryItem(val id: Long, val category: String, val value: String)

class MemoryStore(context: Context) : SQLiteOpenHelper(context, "jarvis_memory.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE memories (" +
            "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
            "category TEXT NOT NULL, value TEXT NOT NULL, " +
            "created_at INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 stored plaintext. Encrypt existing rows in-place during the v1 -> v2 upgrade.
        if (oldVersion < 2) {
            val rows = mutableListOf<Pair<Long, Pair<String, String>>>()
            db.rawQuery("SELECT id, category, value FROM memories", null).use { cursor ->
                while (cursor.moveToNext()) {
                    rows.add(cursor.getLong(0) to (cursor.getString(1) to cursor.getString(2)))
                }
            }
            rows.forEach { (id, fields) ->
                val values = ContentValues().apply {
                    put("category", MemoryCrypto.encrypt(fields.first))
                    put("value", MemoryCrypto.encrypt(fields.second))
                }
                db.update("memories", values, "id=?", arrayOf(id.toString()))
            }
        }
    }

    fun add(category: String, value: String) {
        val values = ContentValues().apply {
            put("category", MemoryCrypto.encrypt(category))
            put("value", MemoryCrypto.encrypt(value))
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("memories", null, values)
    }

    fun all(): List<MemoryItem> {
        val result = mutableListOf<MemoryItem>()
        readableDatabase.rawQuery(
            "SELECT id, category, value FROM memories ORDER BY id DESC", null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(MemoryItem(
                    cursor.getLong(0), MemoryCrypto.decrypt(cursor.getString(1)), MemoryCrypto.decrypt(cursor.getString(2))
                ))
            }
        }
        return result
    }

    fun update(id: Long, value: String) {
        val values = ContentValues().apply { put("value", MemoryCrypto.encrypt(value)) }
        writableDatabase.update("memories", values, "id=?", arrayOf(id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete("memories", "id=?", arrayOf(id.toString()))
    }
}
