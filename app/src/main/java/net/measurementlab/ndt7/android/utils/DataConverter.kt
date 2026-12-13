// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android.utils

import net.measurementlab.ndt7.android.NDTTest
import net.measurementlab.ndt7.android.models.ClientAppInfo
import net.measurementlab.ndt7.android.models.ClientResponse

object DataConverter {
    fun generateResponse(startTime: Long, numBytes: Double, testType: NDTTest.TestType): ClientResponse =
        ClientResponse(ClientAppInfo(currentTimeInMicroseconds() - startTime, numBytes), test = testType.value)

    fun currentTimeInMicroseconds(): Long = System.nanoTime() / 1_000

    fun mbps(response: ClientResponse): Double {
        val elapsedSeconds = response.appInfo.elapsedTime / 1_000_000.0
        return if (elapsedSeconds <= 0.0) 0.0 else response.appInfo.numBytes * 8.0 / elapsedSeconds / 1_000_000.0
    }
}
