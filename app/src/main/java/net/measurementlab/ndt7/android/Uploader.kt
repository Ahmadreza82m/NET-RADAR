// Modified for NETRADAR from M-Lab's ndt7-client-android (Apache-2.0).
package net.measurementlab.ndt7.android

import com.google.gson.Gson
import net.measurementlab.ndt7.android.models.CallbackRegistry
import net.measurementlab.ndt7.android.models.Measurement
import net.measurementlab.ndt7.android.utils.DataConverter.currentTimeInMicroseconds
import net.measurementlab.ndt7.android.utils.DataConverter.generateResponse
import net.measurementlab.ndt7.android.utils.NDT7Constants.MAX_QUEUE_SIZE
import net.measurementlab.ndt7.android.utils.NDT7Constants.MAX_RUN_TIME
import net.measurementlab.ndt7.android.utils.NDT7Constants.MEASUREMENT_INTERVAL
import net.measurementlab.ndt7.android.utils.NDT7Constants.MIN_MESSAGE_SIZE
import net.measurementlab.ndt7.android.utils.PayloadTransformer
import net.measurementlab.ndt7.android.utils.SocketFactory
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.lang.Error
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

internal class Uploader(
    private val callbacks: CallbackRegistry,
    private val executor: ExecutorService,
    private val speedtestLock: Semaphore
) : WebSocketListener() {
    private var startTime = 0L
    private var previous = 0L
    private var totalBytesSent = 0.0
    private val maxUploadBytes = 250L * 1024L * 1024L
    private val gson = Gson()
    @Volatile private var socket: WebSocket? = null
    private val opened = CountDownLatch(1)
    private val finished = AtomicBoolean(false)
    private val lockReleased = AtomicBoolean(false)

    override fun onOpen(webSocket: WebSocket, response: Response) {
        startTime = currentTimeInMicroseconds()
        previous = startTime
        opened.countDown()
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        runCatching { gson.fromJson(text, Measurement::class.java) }
            .getOrNull()?.let(callbacks.measurementProgressCbk)
    }

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        finish(if (code == 1000) null else Error(reason), webSocket)
        webSocket.close(1000, null)
    }

    override fun onFailure(webSocket: WebSocket, error: Throwable, response: Response?) {
        opened.countDown()
        finish(error, webSocket)
    }

    fun beginUpload(url: String, client: OkHttpClient?) {
        val ws = SocketFactory.establishSocketConnection(url, client, this)
        socket = ws
        if (!opened.await(12, TimeUnit.SECONDS) || startTime == 0L) {
            ws.cancel()
            finish(TimeoutException("NDT7 upload WebSocket handshake timed out."), ws)
            return
        }
        createPayloads(ws)
    }

    fun cancel() {
        socket?.cancel()
        opened.countDown()
        finish(java.util.concurrent.CancellationException("NDT7 upload cancelled."), socket)
    }

    private fun createPayloads(ws: WebSocket) {
        val started = currentTimeInMicroseconds()
        var bytes = ByteString.of(*ByteArray(MIN_MESSAGE_SIZE))
        while (!finished.get() &&
            currentTimeInMicroseconds() - started < MAX_RUN_TIME &&
            totalBytesSent < maxUploadBytes
        ) {
            bytes = PayloadTransformer.performDynamicTuning(bytes, ws.queueSize(), totalBytesSent)
            if (totalBytesSent + bytes.size > maxUploadBytes) {
                ws.close(1000, "NETRADAR upload data limit reached")
                break
            }
            if (ws.queueSize() + bytes.size < MAX_QUEUE_SIZE) {
                if (!ws.send(bytes)) {
                    finish(IllegalStateException("NDT7 upload socket rejected data."), ws)
                    break
                }
                totalBytesSent += bytes.size
            } else {
                Thread.sleep(2)
            }
            updateProgress(ws)
        }
        if (!finished.get()) {
            val reason = if (totalBytesSent >= maxUploadBytes) {
                "NETRADAR upload data limit reached"
            } else {
                "NETRADAR upload measurement window completed"
            }
            // Closing the socket is required to receive onClosing and finish the
            // transfer. Without this, a normal 10-second run waits for the outer timeout.
            ws.close(1000, reason)
        }
    }

    private fun updateProgress(ws: WebSocket) {
        val now = currentTimeInMicroseconds()
        if (now - previous >= MEASUREMENT_INTERVAL) {
            previous = now
            callbacks.speedtestProgressCbk(generateResponse(startTime, totalBytesSent - ws.queueSize(), NDTTest.TestType.UPLOAD))
        }
    }

    private fun finish(error: Throwable?, webSocket: WebSocket?) {
        if (!finished.compareAndSet(false, true)) return
        try {
            val queuedBytes = webSocket?.queueSize() ?: 0L
            callbacks.onFinishedCbk(
                generateResponse(startTime, (totalBytesSent - queuedBytes).coerceAtLeast(0.0), NDTTest.TestType.UPLOAD),
                error,
                NDTTest.TestType.UPLOAD
            )
        } finally {
            releaseResources()
        }
    }

    private fun releaseResources() {
        if (lockReleased.compareAndSet(false, true)) runCatching { speedtestLock.release() }
        executor.shutdown()
    }
}
