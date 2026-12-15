package com.netradar.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class SpeedTestHistoryStore(context: Context) : SQLiteOpenHelper(context, "netradar_history.db", null, 7) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE speed_tests (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                tested_at INTEGER NOT NULL,
                download_mbps REAL NOT NULL,
                upload_mbps REAL NOT NULL,
                ping_ms REAL NOT NULL,
                jitter_ms REAL NOT NULL,
                download_latency_ms REAL NOT NULL DEFAULT 0,
                upload_latency_ms REAL NOT NULL DEFAULT 0,
                server_location TEXT NOT NULL DEFAULT 'M-Lab',
                server_host TEXT NOT NULL DEFAULT '',
                upload_metric_source TEXT NOT NULL DEFAULT 'server',
                tcp_retransmission_pct REAL NOT NULL DEFAULT -1,
                download_bytes INTEGER NOT NULL DEFAULT 0,
                upload_bytes INTEGER NOT NULL DEFAULT 0,
                download_variation_pct REAL NOT NULL DEFAULT -1,
                upload_variation_pct REAL NOT NULL DEFAULT -1
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN download_latency_ms REAL NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN upload_latency_ms REAL NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN server_location TEXT NOT NULL DEFAULT 'M-Lab'")
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN server_host TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 4) db.execSQL("ALTER TABLE speed_tests ADD COLUMN upload_metric_source TEXT NOT NULL DEFAULT 'server'")
        if (oldVersion < 5) db.execSQL("ALTER TABLE speed_tests ADD COLUMN tcp_retransmission_pct REAL NOT NULL DEFAULT -1")
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN download_bytes INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN upload_bytes INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN download_variation_pct REAL NOT NULL DEFAULT -1")
            db.execSQL("ALTER TABLE speed_tests ADD COLUMN upload_variation_pct REAL NOT NULL DEFAULT -1")
        }
    }

    fun save(result: SpeedTestResult) {
        require(result.downloadBytes >= 0L && result.uploadBytes >= 0L) {
            "Speed-test byte counts cannot be negative."
        }
        val values = ContentValues().apply {
            put("tested_at", result.testedAt)
            put("download_mbps", HistoryMetricSanitizer.measurement(result.downloadMbps))
            put("upload_mbps", HistoryMetricSanitizer.measurement(result.uploadMbps))
            put("ping_ms", HistoryMetricSanitizer.measurement(result.pingMs))
            put("jitter_ms", HistoryMetricSanitizer.measurement(result.jitterMs))
            put("download_latency_ms", HistoryMetricSanitizer.measurement(result.downloadLatencyMs))
            put("upload_latency_ms", HistoryMetricSanitizer.measurement(result.uploadLatencyMs))
            put("server_location", result.serverLocation)
            put("server_host", result.serverHost)
            put("upload_metric_source", result.uploadMetricSource)
            put("tcp_retransmission_pct", HistoryMetricSanitizer.percentage(result.tcpRetransmissionPct, 100.0))
            put("download_bytes", result.downloadBytes)
            put("upload_bytes", result.uploadBytes)
            put("download_variation_pct", HistoryMetricSanitizer.percentage(result.downloadVariationPct, 300.0))
            put("upload_variation_pct", HistoryMetricSanitizer.percentage(result.uploadVariationPct, 300.0))
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertOrThrow("speed_tests", null, values)
            db.execSQL("DELETE FROM speed_tests WHERE id NOT IN (SELECT id FROM speed_tests ORDER BY tested_at DESC, id DESC LIMIT 1000)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clear() { writableDatabase.delete("speed_tests", null, null) }

    fun recent(limit: Int = 50): List<SpeedTestResult> {
        val items = mutableListOf<SpeedTestResult>()
        readableDatabase.query(
            "speed_tests",
            arrayOf("tested_at", "download_mbps", "upload_mbps", "ping_ms", "jitter_ms", "download_latency_ms", "upload_latency_ms", "server_location", "server_host", "upload_metric_source", "tcp_retransmission_pct", "download_bytes", "upload_bytes", "download_variation_pct", "upload_variation_pct"),
            null, null, null, null, "tested_at DESC, id DESC", limit.coerceIn(1, 1000).toString()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                items += SpeedTestResult(
                    downloadMbps = cursor.getDouble(1),
                    uploadMbps = cursor.getDouble(2),
                    pingMs = cursor.getDouble(3),
                    jitterMs = cursor.getDouble(4),
                    testedAt = cursor.getLong(0),
                    downloadLatencyMs = cursor.getDouble(5),
                    uploadLatencyMs = cursor.getDouble(6),
                    serverLocation = cursor.getString(7),
                    serverHost = cursor.getString(8),
                    uploadMetricSource = cursor.getString(9),
                    tcpRetransmissionPct = cursor.getDouble(10),
                    downloadBytes = cursor.getLong(11),
                    uploadBytes = cursor.getLong(12),
                    downloadVariationPct = cursor.getDouble(13),
                    uploadVariationPct = cursor.getDouble(14)
                )
            }
        }
        return items
    }
}
