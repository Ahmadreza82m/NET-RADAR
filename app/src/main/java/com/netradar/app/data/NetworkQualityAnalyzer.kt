package com.netradar.app.data

data class NetworkQualityAssessment(
    val reachableCount: Int,
    val failedCount: Int,
    val slowCount: Int,
    val serviceErrorCount: Int,
    val medianLatencyMs: Long,
    val degraded: Boolean
)

object NetworkQualityAnalyzer {
    fun assess(results: List<ProbeResult>): NetworkQualityAssessment? {
        if (results.isEmpty()) return null
        val reachable = results.count { it.state != ProbeState.UNREACHABLE }
        val failed = results.size - reachable
        val slow = results.count { it.state == ProbeState.SLOW }
        val serviceErrors = results.count { it.state == ProbeState.SERVICE_ERROR }

        // Negative latency values are invalid measurements, not real samples.
        // Keep only valid values and avoid overflow when averaging the middle pair.
        val latencies = results.mapNotNull { it.latencyMs?.takeIf { value -> value >= 0L } }.sorted()
        val median = when {
            latencies.isEmpty() -> 0L
            latencies.size % 2 == 0 -> {
                val lower = latencies[latencies.size / 2 - 1]
                val upper = latencies[latencies.size / 2]
                lower + (upper - lower) / 2L
            }
            else -> latencies[latencies.size / 2]
        }
        val degraded = failed + slow >= 2 || median >= 1_800L
        return NetworkQualityAssessment(reachable, failed, slow, serviceErrors, median, degraded)
    }
}
