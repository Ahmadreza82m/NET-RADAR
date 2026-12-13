package com.netradar.app.data

import android.os.Handler
import android.os.Looper
import net.measurementlab.ndt7.android.NDTTest
import net.measurementlab.ndt7.android.models.ClientResponse
import net.measurementlab.ndt7.android.models.Measurement
import net.measurementlab.ndt7.android.utils.DataConverter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.sqrt

object MlabNdt7Engine {
    private val mutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())

    suspend fun run(onStage: (String) -> Unit, onProgress: (SpeedTestProgress) -> Unit = {}): SpeedTestResult = mutex.withLock {
        val completed = CompletableDeferred<SpeedTestResult>()
        val remaining = AtomicInteger(2)
        val downloadFinished = java.util.concurrent.atomic.AtomicBoolean(false)
        val uploadFinished = java.util.concurrent.atomic.AtomicBoolean(false)
        val startedAt = System.currentTimeMillis()
        val lastDownloadProgressAt = AtomicLong(0L)
        val lastUploadProgressAt = AtomicLong(0L)
        val lastDownloadBytes = AtomicLong(0L)
        val lastDownloadElapsed = AtomicLong(0L)
        val lastUploadBytes = AtomicLong(0L)
        val lastUploadElapsed = AtomicLong(0L)
        val download = AtomicReference<ClientResponse?>(null)
        val upload = AtomicReference<ClientResponse?>(null)
        val uploadServerMeasurement = AtomicReference<Measurement?>(null)
        val downloadServerMeasurement = AtomicReference<Measurement?>(null)
        val firstError = AtomicReference<Throwable?>(null)
        val serverLocation = AtomicReference("M-Lab")
        val serverHost = AtomicReference("")
        val baselineRtt = CopyOnWriteArrayList<Double>()
        val downloadRtt = CopyOnWriteArrayList<Double>()
        val uploadRtt = CopyOnWriteArrayList<Double>()
        val downloadSpeeds = CopyOnWriteArrayList<Double>()
        val uploadSpeeds = CopyOnWriteArrayList<Double>()

        fun recordRtt(measurement: Measurement, target: CopyOnWriteArrayList<Double>) {
            measurement.tcpInfo?.rtt?.let { if (it > 0) target.add(it / 1000.0) }
            measurement.tcpInfo?.minRtt?.let { if (it > 0) baselineRtt.add(it / 1000.0) }
        }

        val test = object : NDTTest() {
            override fun onServerSelected(result: net.measurementlab.ndt7.android.models.NdtResult) {
                val location = listOfNotNull(result.location?.city, result.location?.country).joinToString(", ")
                if (location.isNotBlank()) serverLocation.set(location)
                result.machine?.let(serverHost::set)
            }
            override fun onDownloadProgress(clientResponse: ClientResponse) {
                if (completed.isCompleted) return
                val now = System.currentTimeMillis()
                val previous = lastDownloadProgressAt.get()
                if (now - previous >= 180L && lastDownloadProgressAt.compareAndSet(previous, now)) {
                    val speed = intervalMbps(clientResponse, lastDownloadBytes, lastDownloadElapsed)
                    if (speed.isFinite() && speed > 0.0) downloadSpeeds.add(speed)
                    if (speed.isFinite() && speed > 0.0 && !completed.isCompleted) mainHandler.post {
                        if (!completed.isCompleted) {
                            onStage("سرعت لحظه‌ای دانلود: %.1f Mbps".format(speed))
                            onProgress(SpeedTestProgress(SpeedDirection.DOWNLOAD, speed, now - startedAt))
                        }
                    }
                }
            }

            override fun onUploadProgress(clientResponse: ClientResponse) {
                if (completed.isCompleted) return
                val now = System.currentTimeMillis()
                val previous = lastUploadProgressAt.get()
                if (now - previous >= 180L && lastUploadProgressAt.compareAndSet(previous, now)) {
                    val speed = intervalMbps(clientResponse, lastUploadBytes, lastUploadElapsed)
                    if (speed.isFinite() && speed > 0.0) uploadSpeeds.add(speed)
                    if (speed.isFinite() && speed > 0.0 && !completed.isCompleted) mainHandler.post {
                        if (!completed.isCompleted) {
                            onStage("تخمین لحظه‌ای آپلود: %.1f Mbps".format(speed))
                            onProgress(SpeedTestProgress(SpeedDirection.UPLOAD, speed, now - startedAt))
                        }
                    }
                }
            }

            override fun onMeasurementDownloadProgress(measurement: Measurement) {
                if (completed.isCompleted) return
                recordRtt(measurement, downloadRtt)
                if (measurement.origin?.equals("server", ignoreCase = true) == true) downloadServerMeasurement.set(measurement)
            }

            override fun onMeasurementUploadProgress(measurement: Measurement) {
                if (completed.isCompleted) return
                recordRtt(measurement, uploadRtt)
                if (measurement.origin?.equals("server", ignoreCase = true) == true) uploadServerMeasurement.set(measurement)
            }

            override fun onFinished(clientResponse: ClientResponse?, error: Throwable?, testType: NDTTest.TestType) {
                if (completed.isCompleted) return
                if (testType == NDTTest.TestType.DOWNLOAD_AND_UPLOAD) {
                    completed.completeExceptionally(error ?: IllegalStateException("اتصال به سرورهای M-Lab کامل نشد."))
                    return
                }
                if (error != null) firstError.compareAndSet(null, error)
                val firstCompletion = when (testType) {
                    NDTTest.TestType.DOWNLOAD -> downloadFinished.compareAndSet(false, true).also { if (it) download.set(clientResponse) }
                    NDTTest.TestType.UPLOAD -> uploadFinished.compareAndSet(false, true).also { if (it) upload.set(clientResponse) }
                    else -> false
                }
                if (firstCompletion && remaining.decrementAndGet() == 0) {
                    val failure = firstError.get()
                    if (failure != null) {
                        completed.completeExceptionally(failure)
                    } else {
                        val down = download.get()
                        val up = upload.get()
                        if (down == null || up == null) {
                            completed.completeExceptionally(IllegalStateException("نتیجه کامل از سرور اندازه‌گیری دریافت نشد."))
                        } else {
                            val base = median(baselineRtt.toList()).takeIf { it > 0.0 } ?: -1.0
                            val downLoaded = median(downloadRtt.toList()).takeIf { it > 0.0 } ?: -1.0
                            val upLoaded = median(uploadRtt.toList()).takeIf { it > 0.0 } ?: -1.0
                            val jitterSamples = downloadRtt.zipWithNext { a, b -> abs(a - b) } + uploadRtt.zipWithNext { a, b -> abs(a - b) }
                            val jitter = if (jitterSamples.isEmpty()) -1.0 else jitterSamples.average().takeIf { it.isFinite() } ?: -1.0
                            val downloadTcp = downloadServerMeasurement.get()?.tcpInfo
                            val retransmissionPct = downloadTcp?.let { tcp ->
                                val sent = tcp.bytesSent
                                val retransmitted = tcp.bytesRetrans
                                if (sent != null && sent > 0L && retransmitted != null) {
                                    (retransmitted.toDouble() * 100.0 / sent.toDouble()).coerceIn(0.0, 100.0)
                                } else -1.0
                            } ?: -1.0
                            val serverApp = uploadServerMeasurement.get()?.appInfo
                            val serverUploadMbps = serverApp?.let { app ->
                                val received = app.numBytes
                                val elapsed = app.elapsedTime
                                if (received != null && elapsed != null && elapsed > 0L) {
                                    (received.toDouble() * 8.0 / elapsed.toDouble()).takeIf { it.isFinite() && it > 0.0 }
                                } else null
                            }
                            val measuredDownloadMbps = DataConverter.mbps(down).takeIf { it.isFinite() && it > 0.0 } ?: -1.0
                            val measuredUploadMbps = (serverUploadMbps ?: DataConverter.mbps(up))
                                .takeIf { it.isFinite() && it > 0.0 } ?: -1.0
                            val measuredDownloadBytes = down.appInfo.numBytes
                                .takeIf { it.isFinite() && it > 0.0 }?.toLong()?.coerceAtLeast(0L) ?: 0L
                            val measuredUploadBytes = up.appInfo.numBytes
                                .takeIf { it.isFinite() && it > 0.0 }?.toLong()?.coerceAtLeast(0L) ?: 0L
                            completed.complete(
                                SpeedTestResult(
                                    downloadMbps = measuredDownloadMbps,
                                    uploadMbps = measuredUploadMbps,
                                    pingMs = base,
                                    jitterMs = jitter,
                                    downloadLatencyMs = downLoaded,
                                    uploadLatencyMs = upLoaded,
                                    serverLocation = serverLocation.get(),
                                    serverHost = serverHost.get(),
                                    uploadMetricSource = if (serverUploadMbps != null) "server" else "client-estimate",
                                    tcpRetransmissionPct = retransmissionPct,
                                    downloadBytes = measuredDownloadBytes,
                                    uploadBytes = measuredUploadBytes,
                                    downloadVariationPct = variationPct(downloadSpeeds.toList()),
                                    uploadVariationPct = variationPct(uploadSpeeds.toList())
                                )
                            )
                        }
                    }
                }
            }
        }

        mainHandler.post { onStage("در حال یافتن نزدیک‌ترین سرور اندازه‌گیری M-Lab") }
        try {
            test.startTest(NDTTest.TestType.DOWNLOAD_AND_UPLOAD)
            withTimeout(65_000) { completed.await() }
        } catch (e: Exception) {
            // Close the callback gate before stopping sockets so late SDK callbacks
            // cannot publish stale progress or complete a timed-out/cancelled run.
            completed.cancel()
            test.stopTest()
            throw e
        }
    }

    private fun intervalMbps(
        response: ClientResponse,
        previousBytes: AtomicLong,
        previousElapsed: AtomicLong
    ): Double {
        val currentBytes = response.appInfo.numBytes.toLong()
        val currentElapsed = response.appInfo.elapsedTime
        val oldBytes = previousBytes.getAndSet(currentBytes)
        val oldElapsed = previousElapsed.getAndSet(currentElapsed)
        val deltaBytes = currentBytes - oldBytes
        val deltaElapsed = currentElapsed - oldElapsed
        return if (oldElapsed > 0L && deltaBytes > 0L && deltaElapsed > 0L) {
            deltaBytes.toDouble() * 8.0 / deltaElapsed.toDouble()
        } else {
            DataConverter.mbps(response)
        }
    }

    private fun variationPct(samples: List<Double>): Double {
        val valid = samples.drop(1).filter { it.isFinite() && it > 0.0 }
        if (valid.size < 3) return -1.0
        val mean = valid.average()
        if (mean <= 0.0) return -1.0
        val variance = valid.sumOf { (it - mean) * (it - mean) } / valid.size
        return (sqrt(variance) / mean * 100.0).coerceIn(0.0, 300.0)
    }

    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[middle - 1] + sorted[middle]) / 2.0 else sorted[middle]
    }
}
