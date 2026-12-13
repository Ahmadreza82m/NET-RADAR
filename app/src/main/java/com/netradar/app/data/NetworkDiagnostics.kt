package com.netradar.app.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

enum class ProbeState { REACHABLE, SLOW, SERVICE_ERROR, UNREACHABLE }

data class ProbeResult(
    val name: String,
    val endpoint: String,
    val state: ProbeState,
    val latencyMs: Long?,
    val detail: String
)


internal fun classifyHttpProbe(
    name: String,
    endpoint: String,
    statusCode: Int,
    latencyMs: Long
): ProbeResult {
    val safeLatency = latencyMs.coerceAtLeast(0L)
    return when {
        statusCode in 500..599 -> ProbeResult(
            name, endpoint, ProbeState.SERVICE_ERROR, safeLatency,
            "سرور پاسخ خطا داد؛ HTTP $statusCode"
        )
        statusCode !in 200..499 -> ProbeResult(
            name, endpoint, ProbeState.UNREACHABLE, safeLatency,
            "پاسخ HTTP معتبر برای دسترسی دریافت نشد؛ HTTP $statusCode"
        )
        safeLatency >= 1_500L -> ProbeResult(
            name, endpoint, ProbeState.SLOW, safeLatency,
            "پاسخ کند؛ HTTP $statusCode"
        )
        else -> ProbeResult(
            name, endpoint, ProbeState.REACHABLE, safeLatency,
            "پاسخ HTTP $statusCode"
        )
    }
}

class NetworkDiagnostics {
    suspend fun run(): List<ProbeResult> = withContext(Dispatchers.IO) {
        coroutineScope {
            probes.map { probe -> async { check(probe.first, probe.second) } }.awaitAll()
        }
    }

    private fun check(name: String, endpoint: String): ProbeResult {
        val start = System.nanoTime()
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "NETRADAR-Android/1.0")
            }
            val code = connection.responseCode
            val stream = if (code in 200..399) connection.inputStream else connection.errorStream
            stream?.use { input -> input.read(ByteArray(256)) }
            val latency = (System.nanoTime() - start) / 1_000_000
            classifyHttpProbe(name, endpoint, code, latency)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val latency = (System.nanoTime() - start) / 1_000_000
            ProbeResult(name, endpoint, ProbeState.UNREACHABLE, latency, e.message ?: "عدم دسترسی")
        } finally {
            connection?.disconnect()
        }
    }

    private val probes = listOf(
        "Cloudflare" to "https://www.cloudflare.com/cdn-cgi/trace",
        "Google" to "https://www.google.com/generate_204",
        "Quad9" to "https://www.quad9.net/"
    )
}
