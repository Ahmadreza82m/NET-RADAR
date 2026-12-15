package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryByteCountTest {
    @Test
    fun combinesValidDownloadAndUploadByteCounts() {
        assertEquals(3_000_000L, HistoryByteCount.totalOrUnavailable(2_000_000L, 1_000_000L))
        assertEquals(0L, HistoryByteCount.totalOrUnavailable(0L, 0L))
    }

    @Test
    fun rejectsNegativeByteCountsInsteadOfTreatingThemAsZero() {
        assertEquals(-1L, HistoryByteCount.totalOrUnavailable(-1L, 500L))
        assertEquals(-1L, HistoryByteCount.totalOrUnavailable(500L, -1L))
    }

    @Test
    fun rejectsOverflowInsteadOfWrappingOrSaturating() {
        assertEquals(-1L, HistoryByteCount.totalOrUnavailable(Long.MAX_VALUE, 1L))
        assertEquals(Long.MAX_VALUE, HistoryByteCount.totalOrUnavailable(Long.MAX_VALUE, 0L))
    }

    @Test
    fun formatsUnavailableAndValidTotals() {
        assertEquals("—", HistoryByteCount.format(-1L))
        assertEquals("0 KB", HistoryByteCount.format(0L))
        assertEquals("500 KB", HistoryByteCount.format(500_000L))
        assertEquals("1.5 MB", HistoryByteCount.format(1_500_000L))
    }
}
