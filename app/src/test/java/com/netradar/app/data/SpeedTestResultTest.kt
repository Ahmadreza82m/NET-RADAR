package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedTestResultTest {
    @Test
    fun bufferbloatUsesLoadedLatencyMinusBaseline() {
        val result = SpeedTestResult(
            downloadMbps = 100.0,
            uploadMbps = 20.0,
            pingMs = 24.0,
            jitterMs = 2.0,
            downloadLatencyMs = 61.0,
            uploadLatencyMs = 39.0
        )

        assertEquals(37.0, result.downloadBufferbloatMs, 0.0)
        assertEquals(15.0, result.uploadBufferbloatMs, 0.0)
    }

    @Test
    fun bufferbloatNeverReturnsNegativeDeltas() {
        val result = SpeedTestResult(
            downloadMbps = 100.0,
            uploadMbps = 20.0,
            pingMs = 30.0,
            jitterMs = 2.0,
            downloadLatencyMs = 22.0,
            uploadLatencyMs = 30.0
        )

        assertEquals(0.0, result.downloadBufferbloatMs, 0.0)
        assertEquals(0.0, result.uploadBufferbloatMs, 0.0)
    }

    @Test
    fun unavailableOrNonFiniteMeasurementsReturnUnknown() {
        val unavailable = SpeedTestResult(
            downloadMbps = 100.0,
            uploadMbps = 20.0,
            pingMs = -1.0,
            jitterMs = -1.0,
            downloadLatencyMs = 80.0,
            uploadLatencyMs = 90.0
        )
        val nonFinite = SpeedTestResult(
            downloadMbps = 100.0,
            uploadMbps = 20.0,
            pingMs = 25.0,
            jitterMs = -1.0,
            downloadLatencyMs = Double.NaN,
            uploadLatencyMs = Double.POSITIVE_INFINITY
        )

        assertEquals(-1.0, unavailable.downloadBufferbloatMs, 0.0)
        assertEquals(-1.0, unavailable.uploadBufferbloatMs, 0.0)
        assertEquals(-1.0, nonFinite.downloadBufferbloatMs, 0.0)
        assertEquals(-1.0, nonFinite.uploadBufferbloatMs, 0.0)
    }

    @Test
    fun loadedLatencyDefaultsToBaselineWhenNotProvided() {
        val result = SpeedTestResult(
            downloadMbps = 100.0,
            uploadMbps = 20.0,
            pingMs = 18.0,
            jitterMs = 1.0
        )

        assertEquals(18.0, result.downloadLatencyMs, 0.0)
        assertEquals(18.0, result.uploadLatencyMs, 0.0)
        assertEquals(0.0, result.downloadBufferbloatMs, 0.0)
        assertEquals(0.0, result.uploadBufferbloatMs, 0.0)
    }
}
