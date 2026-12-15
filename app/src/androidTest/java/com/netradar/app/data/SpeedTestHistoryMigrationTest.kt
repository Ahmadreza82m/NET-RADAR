package com.netradar.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpeedTestHistoryMigrationTest {
    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun upgradesEverySupportedSchemaVersionWithoutLosingExistingRows() {
        for (version in 1..6) {
            context.deleteDatabase("netradar_history.db")
            createLegacyDatabase(context, version).use { legacy ->
                val values = ContentValues().apply {
                    put("tested_at", 1_700_000_000_000L)
                    put("download_mbps", 84.5)
                    put("upload_mbps", 19.25)
                    put("ping_ms", 23.0)
                    put("jitter_ms", 2.5)
                    if (version >= 2) {
                        put("download_latency_ms", 48.0)
                        put("upload_latency_ms", 52.0)
                    }
                    if (version >= 3) {
                        put("server_location", "Berlin")
                        put("server_host", "ndt.example")
                    }
                    if (version >= 4) put("upload_metric_source", "server")
                    if (version >= 5) put("tcp_retransmission_pct", 1.75)
                    if (version >= 6) {
                        put("download_bytes", 12_345L)
                        put("upload_bytes", 6_789L)
                    }
                }
                assertTrue(legacy.writableDatabase.insertOrThrow("speed_tests", null, values) > 0L)
            }

            SpeedTestHistoryStore(context).use { upgraded ->
                val row = upgraded.recent().single()
                assertEquals(1_700_000_000_000L, row.testedAt)
                assertEquals(84.5, row.downloadMbps, 0.0)
                assertEquals(19.25, row.uploadMbps, 0.0)
                assertEquals(23.0, row.pingMs, 0.0)
                assertEquals(2.5, row.jitterMs, 0.0)
                assertEquals(if (version >= 2) 48.0 else 0.0, row.downloadLatencyMs, 0.0)
                assertEquals(if (version >= 2) 52.0 else 0.0, row.uploadLatencyMs, 0.0)
                assertEquals(if (version >= 3) "Berlin" else "M-Lab", row.serverLocation)
                assertEquals(if (version >= 3) "ndt.example" else "", row.serverHost)
                assertEquals(if (version >= 5) 1.75 else -1.0, row.tcpRetransmissionPct, 0.0)
                assertEquals(if (version >= 6) 12_345L else 0L, row.downloadBytes)
                assertEquals(if (version >= 6) 6_789L else 0L, row.uploadBytes)
                assertEquals(-1.0, row.downloadVariationPct, 0.0)
                assertEquals(-1.0, row.uploadVariationPct, 0.0)
            }
        }
        context.deleteDatabase("netradar_history.db")
    }

    private fun createLegacyDatabase(context: Context, version: Int): SQLiteOpenHelper =
        object : SQLiteOpenHelper(context, "netradar_history.db", null, version) {
            override fun onCreate(db: SQLiteDatabase) {
                val columns = buildList {
                    add("id INTEGER PRIMARY KEY AUTOINCREMENT")
                    add("tested_at INTEGER NOT NULL")
                    add("download_mbps REAL NOT NULL")
                    add("upload_mbps REAL NOT NULL")
                    add("ping_ms REAL NOT NULL")
                    add("jitter_ms REAL NOT NULL")
                    if (version >= 2) {
                        add("download_latency_ms REAL NOT NULL DEFAULT 0")
                        add("upload_latency_ms REAL NOT NULL DEFAULT 0")
                    }
                    if (version >= 3) {
                        add("server_location TEXT NOT NULL DEFAULT 'M-Lab'")
                        add("server_host TEXT NOT NULL DEFAULT ''")
                    }
                    if (version >= 4) add("upload_metric_source TEXT NOT NULL DEFAULT 'server'")
                    if (version >= 5) add("tcp_retransmission_pct REAL NOT NULL DEFAULT -1")
                    if (version >= 6) {
                        add("download_bytes INTEGER NOT NULL DEFAULT 0")
                        add("upload_bytes INTEGER NOT NULL DEFAULT 0")
                    }
                }
                db.execSQL("CREATE TABLE speed_tests (${columns.joinToString(",")})")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
}
