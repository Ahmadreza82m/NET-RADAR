package com.netradar.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkDiagnosticsTest {
    @Test
    fun successfulAndClientErrorResponsesConfirmReachability() {
        assertEquals(ProbeState.REACHABLE, classifyHttpProbe("x", "https://example.com", 204, 20).state)
        assertEquals(ProbeState.REACHABLE, classifyHttpProbe("x", "https://example.com", 404, 20).state)
        assertEquals(ProbeState.REACHABLE, classifyHttpProbe("x", "https://example.com", 429, 20).state)
    }

    @Test
    fun slowReachableResponseRemainsReachableButIsMarkedSlow() {
        assertEquals(ProbeState.SLOW, classifyHttpProbe("x", "https://example.com", 200, 1_500).state)
        assertEquals(ProbeState.SLOW, classifyHttpProbe("x", "https://example.com", 403, 2_000).state)
    }

    @Test
    fun serverErrorsAreNotConfusedWithNetworkUnreachability() {
        assertEquals(ProbeState.SERVICE_ERROR, classifyHttpProbe("x", "https://example.com", 500, 30).state)
        assertEquals(ProbeState.SERVICE_ERROR, classifyHttpProbe("x", "https://example.com", 599, 30).state)
    }

    @Test
    fun informationalAndInvalidStatusCodesAreNotReachable() {
        assertEquals(ProbeState.UNREACHABLE, classifyHttpProbe("x", "https://example.com", 101, 30).state)
        assertEquals(ProbeState.UNREACHABLE, classifyHttpProbe("x", "https://example.com", 600, 30).state)
        assertEquals(0L, classifyHttpProbe("x", "https://example.com", 200, -10).latencyMs)
    }
}
