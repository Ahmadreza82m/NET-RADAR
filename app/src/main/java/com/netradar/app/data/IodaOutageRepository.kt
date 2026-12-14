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

internal fun extractIodaRows(body: String, collectionKeys: List<String>): JSONArray {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) throw IllegalStateException("پاسخ خالی از منبع IODA دریافت شد.")
    if (trimmed.startsWith("[")) return JSONArray(trimmed)
    if (!trimmed.startsWith("{")) throw IllegalStateException("قالب پاسخ IODA معتبر نیست.")

    val root = JSONObject(trimmed)
    val apiError = root.optString("error").orEmpty()
    if (apiError.isNotBlank() && apiError != "null") {
        throw IllegalStateException("خطای منبع IODA: $apiError")
    }
    val data = root.opt("data")
    if (data is JSONArray) return data
    if (data is JSONObject) {
        for (key in collectionKeys) data.optJSONArray(key)?.let { return it }
    }
    for (key in collectionKeys) root.optJSONArray(key)?.let { return it }
    throw IllegalStateException("ساختار پاسخ با قالب شناخته‌شده IODA مطابقت ندارد.")
}


internal fun calculateAlertDropPercent(currentValue: Double, baselineValue: Double): Int? {
    if (!currentValue.isFinite() || !baselineValue.isFinite() || baselineValue <= 0.0 || currentValue >= baselineValue) {
        return null
    }
    return (((baselineValue - currentValue) / baselineValue) * 100.0)
        .takeIf { it.isFinite() }
        ?.coerceIn(0.0, 100.0)
        ?.toInt()
}

internal fun parseIodaOutageEvent(
    item: JSONObject,
    countryCode: String,
    requestedUntil: Long
): PublicOutageEvent? {
    val locationPath = item.optString("location").split("/")
    val entityType = item.optString("entityType").ifBlank { locationPath.getOrNull(0).orEmpty() }
    val entityCode = item.optString("entityCode").ifBlank { locationPath.getOrNull(1).orEmpty() }
    // Never invent a country identity when the source omits its entity metadata.
    if (!entityType.equals("country", true) || !entityCode.equals(countryCode, true)) return null

    val start = item.optLong("from", item.optLong("start", 0L))
    if (start <= 0L) return null
    val untilTime = item.optLong("until", 0L).takeIf { it > 0L } ?: 0L
    // Reject impossible chronology instead of presenting a malformed event as recovered.
    if (untilTime > 0L && untilTime <= start) return null
    // IODA may clip an event's end to the requested window's upper bound.
    // Neither the clipped end nor a supplied duration proves the outage has recovered.
    val endIsClipped = untilTime >= requestedUntil
    val isOngoing = if (untilTime > start && !endIsClipped) false else null
    val duration = if (endIsClipped || untilTime <= 0L) {
        0L
    } else {
        val sourceDuration = item.optLong("duration", 0L)
        (if (sourceDuration > 0L) sourceDuration else untilTime - start)
            .coerceIn(0L, 31L * 86_400L)
    }

    return PublicOutageEvent(
        source = item.optString("datasource", "IODA"),
        countryCode = entityCode,
        location = item.optString("location_name").takeIf { it.isNotBlank() } ?: countryCode,
        startedAt = start,
        durationSeconds = duration,
        score = item.optDouble("score", 0.0).takeIf { it.isFinite() } ?: 0.0,
        isOngoing = isOngoing
    )
}

class IodaOutageRepository(
    countryCode: String = "IR",
    private val baseUrl: String = "https://api.ioda.inetintel.cc.gatech.edu/v2"
) {
    private val countryCode = countryCode.trim().uppercase()

    init {
        require(this.countryCode.matches(Regex("[A-Z]{2}"))) {
            "کد کشور باید یک کد دوحرفی معتبر باشد."
        }
    }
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
            val data = extractIodaRows(body, listOf("alerts", "results"))
            val alerts = buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val entity = item.optJSONObject("entity")
                    val codeValue = entity?.optString("code").orEmpty().ifBlank { item.optString("entityCode") }
                    val name = entity?.optString("name").orEmpty().ifBlank { if (codeValue.isBlank()) "شبکه نامشخص" else "AS$codeValue" }
                    val type = entity?.optString("type").orEmpty().ifBlank { item.optString("entityType", "asn") }
                    val occurredAt = item.optLong("time", 0L)
                    if (!type.equals("asn", true) || codeValue.isBlank() || occurredAt <= 0L) continue
                    add(PublicNetworkAlert(
                        asn = codeValue,
                        organization = name,
                        source = item.optString("datasource", "IODA").ifBlank { "IODA" },
                        level = item.optString("level", "unknown").lowercase(),
                        occurredAt = occurredAt,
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
            val data = extractIodaRows(body, listOf("events", "results"))
            val events = buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    parseIodaOutageEvent(item, countryCode, until)?.let(::add)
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
