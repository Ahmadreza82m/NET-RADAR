// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.utils

import okio.ByteString

internal object PayloadTransformer {
    fun performDynamicTuning(data: ByteString, queueSize: Long, bytesEnqueued: Double): ByteString {
        val transmitted = bytesEnqueued - queueSize
        return if (data.size * 2 < NDT7Constants.MAX_MESSAGE_SIZE && data.size < transmitted / 16) {
            ByteString.of(*ByteArray(data.size * 2))
        } else data
    }
}
