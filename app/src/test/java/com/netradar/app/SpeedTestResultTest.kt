package com.netradar.app

import com.netradar.app.data.SpeedTestResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedTestResultTest {
    @Test
    fun bufferbloatIsMeasuredAsLoadedLatencyAboveIdleLatency() {
        val result = SpeedTestResult(
            downloadMbps = 80.0,
            uploadMbps = 20.0,
            pingMs = 24.0,
            jitterMs = 3.0,
            downloadLatencyMs = 92.0,
            uploadLatencyMs = 67.0
        )
        assertEquals(68.0, result.downloadBufferbloatMs, 0.001)
        assertEquals(43.0, result.uploadBufferbloatMs, 0.001)
    }

    @Test
    fun missingBaselineRttDoesNotBecomeZeroBufferbloat() {
        val result = SpeedTestResult(
            downloadMbps = 10.0,
            uploadMbps = 2.0,
            pingMs = -1.0,
            jitterMs = -1.0,
            downloadLatencyMs = 90.0,
            uploadLatencyMs = 70.0
        )
        assertEquals(-1.0, result.downloadBufferbloatMs, 0.001)
        assertEquals(-1.0, result.uploadBufferbloatMs, 0.001)
    }

    @Test
    fun negativeLatencyDeltaIsClampedToZero() {
        val result = SpeedTestResult(
            downloadMbps = 10.0,
            uploadMbps = 2.0,
            pingMs = 35.0,
            jitterMs = 4.0,
            downloadLatencyMs = 20.0,
            uploadLatencyMs = 35.0
        )
        assertEquals(0.0, result.downloadBufferbloatMs, 0.001)
        assertEquals(0.0, result.uploadBufferbloatMs, 0.001)
    }
}
