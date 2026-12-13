package com.netradar.app.data

import kotlinx.coroutines.CancellationException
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
    val score: Double,
    val isOngoing: Boolean?
)

data class PublicNetworkAlert(
    val asn: String,
    val organization: String,
    val source: String,
    val level: String,
    val occurredAt: Long,
    val currentValue: Double,
    val baselineValue: Double,
    val condition: String
)

sealed class NetworkAlertFeedState {
    data class Loaded(val alerts: List<PublicNetworkAlert>, val fetchedAt: Long) : NetworkAlertFeedState()
    data class Failed(val message: String) : NetworkAlertFeedState()
}

sealed class OutageFeedState {
    data class Loaded(val events: List<PublicOutageEvent>, val fetchedAt: Long) : OutageFeedState()
    data class Failed(val message: String) : OutageFeedState()
}

class IodaOutageRepository(
    private val countryCode: String = "IR",
    private val baseUrl: String = "https://api.ioda.inetintel.cc.gatech.edu/v2"
) {
    suspend fun fetchNetworkAlerts(days: Int = 7): NetworkAlertFeedState = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val until = System.currentTimeMillis() / 1000
            val from = until - days.coerceIn(1, 31) * 86_400L
            val url = "$baseUrl/outages/alerts?entityType=asn&relatedTo=country/$countryCode&from=$from&until=$until&limit=100"
            val activeConnection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 18_000
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "NETRADAR-Android/1.0 (personal network diagnostics)")
            }
            connection = activeConnection
            val code = activeConnection.responseCode
            if (code !in 200..299) {
                return@withContext NetworkAlertFeedState.Failed("منبع هشدارهای IODA پاسخ HTTP $code داد.")
            }
            val body = activeConnection.inputStream.bufferedReader().use { it.readText() }
            val trimmed = body.trim()
            val root = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONObject()
            val data = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                root.opt("data") is JSONArray -> root.getJSONArray("data")
                root.opt("data") is JSONObject -> {
                    val nested = root.getJSONObject("data")
                    nested.optJSONArray("alerts") ?: nested.optJSONArray("results") ?: JSONArray()
                }
                root.opt("alerts") is JSONArray -> root.getJSONArray("alerts")
                else -> JSONArray()
            }
            val apiError = root.optString("error").orEmpty()
            if (apiError.isNotBlank() && apiError != "null") {
                return@withContext NetworkAlertFeedState.Failed("خطای منبع IODA: $apiError")
            }
            val alerts = buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val entity = item.optJSONObject("entity")
                    val codeValue = entity?.optString("code").orEmpty().ifBlank { item.optString("entityCode") }
                    val name = entity?.optString("name").orEmpty().ifBlank { if (codeValue.isBlank()) "شبکه نامشخص" else "AS$codeValue" }
                    val type = entity?.optString("type").orEmpty().ifBlank { item.optString("entityType", "asn") }
                    if (!type.equals("asn", true)) continue
                    add(PublicNetworkAlert(
                        asn = codeValue,
                        organization = name,
                        source = item.optString("datasource", "IODA"),
                        level = item.optString("level", "unknown").lowercase(),
                        occurredAt = item.optLong("time", 0L),
                        currentValue = item.optDouble("value", 0.0).takeIf { it.isFinite() } ?: 0.0,
                        baselineValue = item.optDouble("historyValue", 0.0).takeIf { it.isFinite() } ?: 0.0,
                        condition = item.optString("condition", "")
                    ))
                }
            }.sortedByDescending { it.occurredAt }
            NetworkAlertFeedState.Loaded(alerts, System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            NetworkAlertFeedState.Failed(e.message ?: "دریافت هشدارهای شبکه ناموفق بود.")
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun fetchRecent(days: Int = 7): OutageFeedState = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val until = System.currentTimeMillis() / 1000
            val from = until - days.coerceIn(1, 31) * 86_400L
            val url = "$baseUrl/outages/events?entityType=country&entityCode=$countryCode&from=$from&until=$until&limit=100&format=ioda"
            val activeConnection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 18_000
                useCaches = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "NETRADAR-Android/1.0 (personal network diagnostics)")
            }
            connection = activeConnection
            val code = activeConnection.responseCode
            if (code !in 200..299) {
                return@withContext OutageFeedState.Failed("منبع IODA پاسخ HTTP $code داد.")
            }
            val body = activeConnection.inputStream.bufferedReader().use { it.readText() }
            val trimmed = body.trim()
            val root = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONObject()
            val data = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                root.opt("data") is JSONArray -> root.getJSONArray("data")
                root.opt("events") is JSONArray -> root.getJSONArray("events")
                root.opt("data") is JSONObject -> {
                    val nested = root.getJSONObject("data")
                    nested.optJSONArray("events") ?: nested.optJSONArray("results") ?: JSONArray()
                }
                else -> JSONArray()
            }
            val apiError = root.optString("error").orEmpty()
            if (apiError.isNotBlank() && apiError != "null") {
                return@withContext OutageFeedState.Failed("خطای منبع IODA: $apiError")
            }
            val events = buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val locationPath = item.optString("location").split("/")
                    val entityType = item.optString("entityType").ifBlank { locationPath.getOrNull(0).orEmpty() }
                    val entityCode = item.optString("entityCode").ifBlank { locationPath.getOrNull(1).orEmpty() }
                    // Never invent a country identity when the source omits its entity metadata.
                    if (!entityType.equals("country", true) || !entityCode.equals(countryCode, true)) continue
                    val start = item.optLong("from", item.optLong("start", 0L))
                    val untilTime = item.optLong("until", 0L)
                    val nowSeconds = System.currentTimeMillis() / 1000L
                    val isOngoing = if (untilTime > 0L) untilTime > nowSeconds else null
                    val effectiveEnd = if (isOngoing == true) nowSeconds else untilTime
                    val sourceDuration = item.optLong("duration", 0L)
                    val duration = when {
                        sourceDuration > 0L -> sourceDuration.coerceAtMost(31L * 86_400L)
                        start > 0L && untilTime > 0L -> (effectiveEnd - start).coerceIn(0L, 31L * 86_400L)
                        else -> 0L
                    }
                    add(PublicOutageEvent(
                        source = item.optString("datasource", "IODA"),
                        countryCode = entityCode,
                        location = item.optString("location_name", "ایران"),
                        startedAt = start,
                        durationSeconds = duration,
                        score = item.optDouble("score", 0.0).takeIf { it.isFinite() } ?: 0.0,
                        isOngoing = isOngoing
                    ))
                }
            }.sortedByDescending { it.startedAt }
            OutageFeedState.Loaded(events, System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            OutageFeedState.Failed(e.message ?: "دریافت اطلاعات IODA ناموفق بود.")
        } finally {
            connection?.disconnect()
        }
    }
}
