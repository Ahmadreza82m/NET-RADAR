// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android

import com.google.gson.Gson
import net.measurementlab.ndt7.android.models.CallbackRegistry
import net.measurementlab.ndt7.android.models.Measurement
import net.measurementlab.ndt7.android.utils.DataConverter.currentTimeInMicroseconds
import net.measurementlab.ndt7.android.utils.DataConverter.generateResponse
import net.measurementlab.ndt7.android.utils.NDT7Constants.MEASUREMENT_INTERVAL
import net.measurementlab.ndt7.android.utils.SocketFactory
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.lang.Error
import java.util.concurrent.ExecutorService
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean

internal class Downloader(
    private val callbacks: CallbackRegistry,
    private val executor: ExecutorService,
    private val speedtestLock: Semaphore
) : WebSocketListener() {
    private var startTime = 0L
    private var previous = 0L
    private var numBytes = 0.0
    private val gson = Gson()
    @Volatile private var socket: WebSocket? = null
    private val finished = AtomicBoolean(false)
    private val lockReleased = AtomicBoolean(false)

    override fun onOpen(webSocket: WebSocket, response: Response) {
        startTime = currentTimeInMicroseconds()
        previous = startTime
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        updateProgress()
        runCatching { gson.fromJson(text, Measurement::class.java) }
            .getOrNull()?.let(callbacks.measurementProgressCbk)
    }

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
        numBytes += bytes.size.toDouble()
        updateProgress()
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        finish(if (code == 1000) null else Error(reason))
        webSocket.close(1000, null)
    }

    override fun onFailure(webSocket: WebSocket, error: Throwable, response: Response?) {
        finish(error)
    }

    fun beginDownload(url: String, client: OkHttpClient?) {
        socket = SocketFactory.establishSocketConnection(url, client, this)
    }

    fun cancel() {
        socket?.cancel()
        finish(java.util.concurrent.CancellationException("NDT7 download cancelled."))
    }

    private fun finish(error: Throwable?) {
        if (!finished.compareAndSet(false, true)) return
        try {
            callbacks.onFinishedCbk(
                generateResponse(startTime, numBytes, NDTTest.TestType.DOWNLOAD),
                error,
                NDTTest.TestType.DOWNLOAD
            )
        } finally {
            releaseResources()
        }
    }

    private fun updateProgress() {
        val now = currentTimeInMicroseconds()
        if (now - previous >= MEASUREMENT_INTERVAL) {
            callbacks.speedtestProgressCbk(generateResponse(startTime, numBytes, NDTTest.TestType.DOWNLOAD))
            previous = now
        }
    }

    private fun releaseResources() {
        if (lockReleased.compareAndSet(false, true)) runCatching { speedtestLock.release() }
        executor.shutdown()
    }
}
