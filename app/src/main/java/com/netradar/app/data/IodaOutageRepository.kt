package com.netradar.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class PublicOutageEvent(
    val source: String,
    val countryCode: String,
    val location: String,
    val startedAt: Long,
    val durationSeconds: Long,
    val score: Double
) {
    val isOngoing: Boolean get() = durationSeconds <= 0L
}

sealed class OutageFeedState {
    data class Loaded(val events: List<PublicOutageEvent>, val fetchedAt: Long) : OutageFeedState()
    data class Failed(val message: String) : OutageFeedState()
}

class IodaOutageRepository(
    private val countryCode: String = "IR",
    private val baseUrl: String = "https://api.ioda.inetintel.cc.gatech.edu/v2"
) {
    suspend fun fetchRecent(days: Int = 7): OutageFeedState = withContext(Dispatchers.IO) {
        try {
            val until = System.currentTimeMillis() / 1000
            val from = until - days.coerceIn(1, 31) * 86_400L
            val url = "$baseUrl/outages/events?entityType=country&entityCode=$countryCode&from=$from&until=$until&limit=100&format=ioda"
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 18_000
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "NETRADAR-Android/1.0 (personal network diagnostics)")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                return@withContext OutageFeedState.Failed("منبع IODA پاسخ HTTP $code داد.")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            val trimmed = body.trim()
            val rootObject = if (trimmed.startsWith("{")) JSONObject(trimmed) else null
            val data = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                rootObject?.opt("data") is JSONArray -> rootObject.getJSONArray("data")
                rootObject?.opt("events") is JSONArray -> rootObject.getJSONArray("events")
                rootObject?.opt("data") is JSONObject -> {
                    val nested = rootObject.getJSONObject("data")
                    nested.optJSONArray("events") ?: nested.optJSONArray("results") ?: JSONArray()
                }
                else -> JSONArray()
            }
            val apiError = rootObject?.optString("error").orEmpty()
            if (apiError.isNotBlank() && apiError != "null") {
                return@withContext OutageFeedState.Failed("خطای منبع IODA: $apiError")
            }
            val events = buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val entityType = item.optString("entityType", "country")
                    val entityCode = item.optString("entityCode", countryCode)
                    if (!entityType.equals("country", true) || !entityCode.equals(countryCode, true)) continue
                    val start = item.optLong("from", item.optLong("start", 0L))
                    val untilTime = item.optLong("until", 0L)
                    val duration = if (untilTime > 0L && start > 0L) (untilTime - start).coerceAtLeast(0L) else 0L
                    add(PublicOutageEvent(
                        source = item.optString("datasource", "IODA"),
                        countryCode = entityCode,
                        location = item.optString("location_name", "ایران"),
                        startedAt = start,
                        durationSeconds = duration,
                        score = item.optDouble("score", 0.0)
                    ))
                }
            }.sortedByDescending { it.startedAt }
            OutageFeedState.Loaded(events, System.currentTimeMillis())
        } catch (e: Exception) {
            OutageFeedState.Failed(e.message ?: "دریافت اطلاعات IODA ناموفق بود.")
        }
    }
}
