package com.netradar.app.data

import kotlin.math.sqrt

internal object NdtMeasurementMath {
    /**
     * NDT7 elapsed time is measured in microseconds. Bits per microsecond
     * therefore has the same numeric value as megabits per second.
     */
    fun intervalMbps(
        currentBytes: Long,
        currentElapsedMicros: Long,
        previousBytes: Long,
        previousElapsedMicros: Long
    ): Double? {
        if (currentBytes < 0L || previousBytes < 0L ||
            currentElapsedMicros <= previousElapsedMicros ||
            currentBytes <= previousBytes
        ) return null

        val byteDelta = currentBytes - previousBytes
        val timeDelta = currentElapsedMicros - previousElapsedMicros
        return (byteDelta.toDouble() * 8.0 / timeDelta.toDouble())
            .takeIf { it.isFinite() && it > 0.0 }
    }

    fun variationPct(samples: List<Double>): Double {
        val valid = samples.drop(1).filter { it.isFinite() && it > 0.0 }
        if (valid.size < 3) return -1.0
        var mean = 0.0
        var squaredDeltaSum = 0.0
        valid.forEachIndexed { index, value ->
            val delta = value - mean
            mean += delta / (index + 1)
            squaredDeltaSum += delta * (value - mean)
        }
        if (!mean.isFinite() || mean <= 0.0) return -1.0
        val result = sqrt((squaredDeltaSum / valid.size).coerceAtLeast(0.0)) / mean * 100.0
        return result.takeIf { it.isFinite() }?.coerceIn(0.0, 300.0) ?: 300.0
    }

    fun median(values: List<Double>): Double {
        val sorted = values.filter { it.isFinite() && it > 0.0 }.sorted()
        if (sorted.isEmpty()) return 0.0
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            sorted[middle - 1] / 2.0 + sorted[middle] / 2.0
        } else sorted[middle]
    }
}
