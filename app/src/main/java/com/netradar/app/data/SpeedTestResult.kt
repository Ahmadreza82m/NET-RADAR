package com.netradar.app.data

data class SpeedTestResult(
    val downloadMbps: Double,
    val uploadMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    val testedAt: Long = System.currentTimeMillis(),
    val downloadLatencyMs: Double = pingMs,
    val uploadLatencyMs: Double = pingMs,
    val serverLocation: String = "M-Lab",
    val serverHost: String = ""
) {
    val downloadBufferbloatMs: Double get() = (downloadLatencyMs - pingMs).coerceAtLeast(0.0)
    val uploadBufferbloatMs: Double get() = (uploadLatencyMs - pingMs).coerceAtLeast(0.0)
}
