// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.utils

import java.util.concurrent.TimeUnit

internal object NDT7Constants {
    val MEASUREMENT_INTERVAL = TimeUnit.MICROSECONDS.convert(250, TimeUnit.MILLISECONDS)
    val MAX_RUN_TIME = TimeUnit.MICROSECONDS.convert(10, TimeUnit.SECONDS)
    const val MAX_MESSAGE_SIZE = 16_777_216
    const val MIN_MESSAGE_SIZE = 8_192
    const val TEST_MAX_WAIT_TIME = 20L
    const val MAX_QUEUE_SIZE = 16_777_216
}
