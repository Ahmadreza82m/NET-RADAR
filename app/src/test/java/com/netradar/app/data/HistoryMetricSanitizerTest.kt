package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryMetricSanitizerTest {
    @Test
    fun keepsFiniteNonNegativeMeasurementsAndUnavailableSentinel() {
        assertEquals(12.5, HistoryMetricSanitizer.measurement(12.5), 0.0)
        assertEquals(0.0, HistoryMetricSanitizer.measurement(0.0), 0.0)
        assertEquals(-1.0, HistoryMetricSanitizer.measurement(-1.0), 0.0)
    }

    @Test
    fun replacesNegativeAndNonFiniteMeasurementsWithUnavailableSentinel() {
        listOf(-2.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach {
            assertEquals(-1.0, HistoryMetricSanitizer.measurement(it), 0.0)
        }
    }

    @Test
    fun percentageMetricsRespectTheirOwnUpperBounds() {
        assertEquals(100.0, HistoryMetricSanitizer.percentage(100.0, 100.0), 0.0)
        assertEquals(300.0, HistoryMetricSanitizer.percentage(300.0, 300.0), 0.0)
        assertEquals(-1.0, HistoryMetricSanitizer.percentage(101.0, 100.0), 0.0)
        assertEquals(-1.0, HistoryMetricSanitizer.percentage(301.0, 300.0), 0.0)
        assertEquals(-1.0, HistoryMetricSanitizer.percentage(Double.NaN, 300.0), 0.0)
        assertEquals(-1.0, HistoryMetricSanitizer.percentage(-2.0, 300.0), 0.0)
    }
}
