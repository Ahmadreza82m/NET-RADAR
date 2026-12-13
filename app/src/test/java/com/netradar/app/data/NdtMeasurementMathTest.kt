package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NdtMeasurementMathTest {
    @Test fun intervalMbpsUsesMicrosecondDeltas() {
        assertEquals(
            16.0,
            NdtMeasurementMath.intervalMbps(
                currentBytes = 2_000_000L,
                currentElapsedMicros = 1_000_000L,
                previousBytes = 0L,
                previousElapsedMicros = 0L
            )!!,
            0.000001
        )
    }

    @Test fun intervalMbpsRejectsNonIncreasingCounters() {
        assertNull(NdtMeasurementMath.intervalMbps(100L, 2_000L, 100L, 1_000L))
        assertNull(NdtMeasurementMath.intervalMbps(200L, 1_000L, 100L, 1_000L))
        assertNull(NdtMeasurementMath.intervalMbps(-1L, 2_000L, 0L, 1_000L))
    }

    @Test fun intervalMbpsHandlesLargeCounterDeltasWithoutOverflow() {
        val result = NdtMeasurementMath.intervalMbps(
            currentBytes = Long.MAX_VALUE,
            currentElapsedMicros = Long.MAX_VALUE,
            previousBytes = 1L,
            previousElapsedMicros = 1L
        )
        assertTrue(result != null && result.isFinite() && result > 0.0)
    }

    @Test fun medianIgnoresInvalidSamples() {
        assertEquals(2.0, NdtMeasurementMath.median(listOf(Double.NaN, 1.0, 3.0)), 0.0)
        assertEquals(0.0, NdtMeasurementMath.median(listOf(Double.NaN, -1.0)), 0.0)
    }

    @Test fun medianAvoidsOverflowForLargeFiniteSamples() {
        assertTrue(NdtMeasurementMath.median(listOf(Double.MAX_VALUE, Double.MAX_VALUE)).isFinite())
    }

    @Test fun variationRequiresEnoughValidSamples() {
        assertEquals(-1.0, NdtMeasurementMath.variationPct(listOf(1.0, 2.0, 3.0)), 0.0)
    }

    @Test fun variationIsZeroForStableSamples() {
        assertEquals(0.0, NdtMeasurementMath.variationPct(listOf(9.0, 4.0, 4.0, 4.0, 4.0)), 0.0)
    }

    @Test fun variationIsBoundedForExtremeSamples() {
        assertEquals(300.0, NdtMeasurementMath.variationPct(listOf(1.0, 1.0, 1.0, 1.0e308)), 0.0)
    }
}
