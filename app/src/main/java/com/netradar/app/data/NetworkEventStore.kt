package com.netradar.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

enum class NetworkEventType { CONNECTED, DISCONNECTED, INTERNET_RESTORED, INTERNET_LOST, NETWORK_CHANGED, QUALITY_DEGRADED, QUALITY_RECOVERED }

data class NetworkEvent(
    val id: Long,
    val type: NetworkEventType,
    val networkLabel: String,
    val detail: String,
    val occurredAt: Long
)

class NetworkEventStore(context: Context) : SQLiteOpenHelper(context, "netradar_events.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE network_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type TEXT NOT NULL,
                network_label TEXT NOT NULL,
                detail TEXT NOT NULL,
                occurred_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_network_events_time ON network_events(occurred_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun record(type: NetworkEventType, snapshot: NetworkSnapshot, detail: String) {
        val values = ContentValues().apply {
            put("type", type.name)
            put("network_label", snapshot.label)
            put("detail", detail)
            put("occurred_at", System.currentTimeMillis())
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertOrThrow("network_events", null, values)
            db.execSQL("DELETE FROM network_events WHERE id NOT IN (SELECT id FROM network_events ORDER BY occurred_at DESC, id DESC LIMIT 2000)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun recent(limit: Int = 100): List<NetworkEvent> {
        val result = mutableListOf<NetworkEvent>()
        readableDatabase.query(
            "network_events",
            arrayOf("id", "type", "network_label", "detail", "occurred_at"),
            null, null, null, null, "occurred_at DESC, id DESC", limit.coerceIn(1, 2000).toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val type = runCatching { NetworkEventType.valueOf(cursor.getString(1)) }.getOrDefault(NetworkEventType.NETWORK_CHANGED)
                result += NetworkEvent(cursor.getLong(0), type, cursor.getString(2), cursor.getString(3), cursor.getLong(4))
            }
        }
        return result
    }

    fun clear() { writableDatabase.delete("network_events", null, null) }
}
