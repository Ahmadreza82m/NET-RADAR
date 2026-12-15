package com.netradar.app.data

object HistoryByteCount {
    private const val UNAVAILABLE = -1L
    private const val BYTES_PER_KILOBYTE = 1_000.0
    private const val BYTES_PER_MEGABYTE = 1_000_000.0

    fun totalOrUnavailable(downloadBytes: Long, uploadBytes: Long): Long {
        if (downloadBytes < 0L || uploadBytes < 0L) return UNAVAILABLE
        if (Long.MAX_VALUE - downloadBytes < uploadBytes) return UNAVAILABLE
        return downloadBytes + uploadBytes
    }

    fun format(bytes: Long): String {
        if (bytes < 0L) return "—"
        val megabytes = bytes / BYTES_PER_MEGABYTE
        return if (megabytes >= 1.0) "%.1f MB".format(megabytes)
        else "%.0f KB".format(bytes / BYTES_PER_KILOBYTE)
    }
}
