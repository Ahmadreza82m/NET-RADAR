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
    val serverHost: String = "",
    val uploadMetricSource: String = "server",
    val tcpRetransmissionPct: Double = -1.0,
    val downloadBytes: Long = 0L,
    val uploadBytes: Long = 0L,
    val downloadVariationPct: Double = -1.0,
    val uploadVariationPct: Double = -1.0
) {
    val downloadBufferbloatMs: Double get() = if (!pingMs.isFinite() || !downloadLatencyMs.isFinite() || pingMs <= 0.0 || downloadLatencyMs <= 0.0) -1.0 else (downloadLatencyMs - pingMs).coerceAtLeast(0.0)
    val uploadBufferbloatMs: Double get() = if (!pingMs.isFinite() || !uploadLatencyMs.isFinite() || pingMs <= 0.0 || uploadLatencyMs <= 0.0) -1.0 else (uploadLatencyMs - pingMs).coerceAtLeast(0.0)
}

enum class SpeedDirection { DOWNLOAD, UPLOAD }

data class SpeedTestProgress(
    val direction: SpeedDirection,
    val speedMbps: Double,
    val elapsedMillis: Long
)
