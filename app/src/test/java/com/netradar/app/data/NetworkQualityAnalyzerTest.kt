package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkQualityAnalyzerTest {
    private fun probe(state: ProbeState, latency: Long?) =
        ProbeResult("test", "https://example.test", state, latency, "test")

    @Test fun healthyDestinationsAreNotDegraded() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.REACHABLE, 110),
            probe(ProbeState.REACHABLE, 140),
            probe(ProbeState.REACHABLE, 180)
        ))
        assertFalse(result!!.degraded)
        assertEquals(3, result.reachableCount)
        assertEquals(140L, result.medianLatencyMs)
    }

    @Test fun twoFailedDestinationsAreDegraded() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.UNREACHABLE, 5_000),
            probe(ProbeState.UNREACHABLE, 5_000),
            probe(ProbeState.REACHABLE, 120)
        ))
        assertTrue(result!!.degraded)
        assertEquals(2, result.failedCount)
    }

    @Test fun multipleSlowDestinationsAreDegraded() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.SLOW, 1_600),
            probe(ProbeState.SLOW, 1_700),
            probe(ProbeState.REACHABLE, 100)
        ))
        assertTrue(result!!.degraded)
    }

    @Test fun oneFailedAndOneSlowDestinationAreDegradedTogether() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.UNREACHABLE, 5_000),
            probe(ProbeState.SLOW, 1_600),
            probe(ProbeState.REACHABLE, 120)
        ))
        assertTrue(result!!.degraded)
        assertEquals(1, result.failedCount)
        assertEquals(1, result.slowCount)
    }

    @Test fun highMedianLatencyIsDegraded() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.REACHABLE, 1_500),
            probe(ProbeState.REACHABLE, 1_800),
            probe(ProbeState.REACHABLE, 1_900)
        ))
        assertTrue(result!!.degraded)
        assertEquals(1_800L, result.medianLatencyMs)
    }

    @Test fun evenSampleCountUsesTheAverageOfMiddleValues() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.REACHABLE, 100),
            probe(ProbeState.REACHABLE, 200),
            probe(ProbeState.REACHABLE, 300),
            probe(ProbeState.REACHABLE, 400)
        ))
        assertEquals(250L, result!!.medianLatencyMs)
    }

    @Test fun httpServerErrorsAreNotMisclassifiedAsNetworkLoss() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.SERVICE_ERROR, 180),
            probe(ProbeState.REACHABLE, 120),
            probe(ProbeState.REACHABLE, 140)
        ))!!
        assertEquals(3, result.reachableCount)
        assertEquals(1, result.serviceErrorCount)
        assertEquals(0, result.failedCount)
        assertFalse(result.degraded)
    }

    @Test fun negativeLatencySamplesAreIgnored() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.REACHABLE, -1),
            probe(ProbeState.REACHABLE, 200),
            probe(ProbeState.REACHABLE, 400)
        ))!!
        assertEquals(300L, result.medianLatencyMs)
        assertFalse(result.degraded)
    }

    @Test fun evenMedianDoesNotOverflowForLargeValidSamples() {
        val result = NetworkQualityAnalyzer.assess(listOf(
            probe(ProbeState.REACHABLE, Long.MAX_VALUE - 1),
            probe(ProbeState.REACHABLE, Long.MAX_VALUE)
        ))!!
        assertEquals(Long.MAX_VALUE - 1, result.medianLatencyMs)
        assertTrue(result.degraded)
    }

    @Test fun emptyProbeSetHasNoAssessment() {
        assertNull(NetworkQualityAnalyzer.assess(emptyList()))
    }
}
