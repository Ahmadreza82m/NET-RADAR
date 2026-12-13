package com.netradar.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

data class SpeedTestResult(
    val downloadMbps: Double,
    val uploadMbps: Double,
    val pingMs: Double,
    val jitterMs: Double,
    val testedAt: Long = System.currentTimeMillis(),
    val downloadLatencyMs: Double = pingMs,
    val uploadLatencyMs: Double = pingMs
) {
    val downloadBufferbloatMs: Double get() = (downloadLatencyMs - pingMs).coerceAtLeast(0.0)
    val uploadBufferbloatMs: Double get() = (uploadLatencyMs - pingMs).coerceAtLeast(0.0)
}

class SpeedTestEngine(private val endpoint: String = "https://speed.cloudflare.com") {
    suspend fun run(onStage: (String) -> Unit): SpeedTestResult = withContext(Dispatchers.IO) {
        publish(onStage, "در حال سنجش تأخیر پایه")
        val samples = (1..5).map { latencySample() }
        val ping = samples.average()
        val jitter = samples.zipWithNext { a, b -> abs(a - b) }.average()

        publish(onStage, "در حال اندازه‌گیری دانلود و تأخیر زیر بار")
        val (download, downloadLatency) = measureUnderLoad { download(5_000_000L) }

        publish(onStage, "در حال اندازه‌گیری آپلود و تأخیر زیر بار")
        val (upload, uploadLatency) = measureUnderLoad { upload(1_000_000) }

        SpeedTestResult(
            downloadMbps = download,
            uploadMbps = upload,
            pingMs = ping,
            jitterMs = jitter,
            downloadLatencyMs = downloadLatency,
            uploadLatencyMs = uploadLatency
        )
    }

    private suspend fun publish(callback: (String) -> Unit, value: String) =
        withContext(Dispatchers.Main) { callback(value) }

    private suspend fun measureUnderLoad(transfer: () -> Double): Pair<Double, Double> = coroutineScope {
        val latency = async(Dispatchers.IO) { (1..4).map { latencySample() }.average() }
        val speed = async(Dispatchers.IO) { transfer() }
        speed.await() to latency.await()
    }

    private fun latencySample(): Double {
        val start = System.nanoTime()
        request("/__down?bytes=0", "GET").also { c ->
            c.inputStream.use { it.readBytes() }
            c.disconnect()
        }
        return (System.nanoTime() - start) / 1_000_000.0
    }

    private fun download(bytes: Long): Double {
        val start = System.nanoTime()
        var received = 0L
        request("/__down?bytes=$bytes", "GET").also { c ->
            c.inputStream.use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    received += n
                }
            }
            c.disconnect()
        }
        return mbps(received, System.nanoTime() - start)
    }

    private fun upload(bytes: Int): Double {
        val payload = ByteArray(bytes) { (it * 31).toByte() }
        val start = System.nanoTime()
        request("/__up", "POST").also { c ->
            c.doOutput = true
            c.setFixedLengthStreamingMode(payload.size)
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.outputStream.use { it.write(payload) }
            val code = c.responseCode
            if (code !in 200..299) {
                c.disconnect()
                error("سرور آپلود پاسخ HTTP $code داد")
            }
            c.inputStream.use { it.readBytes() }
            c.disconnect()
        }
        return mbps(bytes.toLong(), System.nanoTime() - start)
    }

    private fun request(path: String, method: String): HttpURLConnection {
        val c = URL(endpoint + path).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 12_000
        c.readTimeout = 20_000
        c.useCaches = false
        c.setRequestProperty("Cache-Control", "no-cache")
        c.setRequestProperty("User-Agent", "NETRADAR-Android/1.0")
        return c
    }

    private fun mbps(bytes: Long, nanos: Long) =
        if (nanos <= 0L) 0.0 else bytes * 8.0 / (nanos / 1_000_000_000.0) / 1_000_000.0
}
