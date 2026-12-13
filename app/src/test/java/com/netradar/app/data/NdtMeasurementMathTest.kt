package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NdtMeasurementMathTest {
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
