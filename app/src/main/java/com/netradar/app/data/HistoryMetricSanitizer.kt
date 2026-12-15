package com.netradar.app.data

/**
 * Keeps unavailable measurements as the documented -1 sentinel and prevents
 * invalid floating-point values from entering SQLite history.
 */
internal object HistoryMetricSanitizer {
    fun measurement(value: Double): Double =
        value.takeIf { it.isFinite() && (it >= 0.0 || it == -1.0) } ?: -1.0

    fun percentage(value: Double, maximum: Double): Double =
        value.takeIf { it.isFinite() && (it == -1.0 || it in 0.0..maximum) } ?: -1.0
}
