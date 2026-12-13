package com.netradar.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class SpeedTestHistoryStore(context: Context) : SQLiteOpenHelper(context, "netradar_history.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE speed_tests (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tested_at INTEGER NOT NULL,
                download_mbps REAL NOT NULL,
                upload_mbps REAL NOT NULL,
                ping_ms REAL NOT NULL,
                jitter_ms REAL NOT NULL
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun save(result: SpeedTestResult) {
        val values = ContentValues().apply {
            put("tested_at", result.testedAt)
            put("download_mbps", result.downloadMbps)
            put("upload_mbps", result.uploadMbps)
            put("ping_ms", result.pingMs)
            put("jitter_ms", result.jitterMs)
        }
        writableDatabase.insertOrThrow("speed_tests", null, values)
    }

    fun recent(limit: Int = 50): List<SpeedTestResult> {
        val items = mutableListOf<SpeedTestResult>()
        readableDatabase.query(
            "speed_tests",
            arrayOf("tested_at", "download_mbps", "upload_mbps", "ping_ms", "jitter_ms"),
            null, null, null, null, "tested_at DESC", limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                items += SpeedTestResult(
                    downloadMbps = cursor.getDouble(1),
                    uploadMbps = cursor.getDouble(2),
                    pingMs = cursor.getDouble(3),
                    jitterMs = cursor.getDouble(4),
                    testedAt = cursor.getLong(0)
                )
            }
        }
        return items
    }
}
