package com.netradar.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class IodaResponseParserTest {
    @Test
    fun alertDropPercentHandlesInvalidAndExtremeValuesSafely() {
        assertEquals(50, calculateAlertDropPercent(50.0, 100.0))
        assertEquals(100, calculateAlertDropPercent(-50.0, 100.0))
        assertEquals(null, calculateAlertDropPercent(100.0, 100.0))
        assertEquals(null, calculateAlertDropPercent(1.0, 0.0))
        assertEquals(null, calculateAlertDropPercent(Double.NaN, 100.0))
        assertEquals(null, calculateAlertDropPercent(1.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun normalizesLowercaseCountryCode() {
        IodaOutageRepository(countryCode = "ir")
    }

    @Test
    fun rejectsMalformedCountryCodeBeforeBuildingRequests() {
        assertThrows(IllegalArgumentException::class.java) {
            IodaOutageRepository(countryCode = "IR/../")
        }
    }

    @Test
    fun clippedEventEndDoesNotClaimRecoveryOrConfirmedDuration() {
        val event = parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"IR","from":900,"until":1000,"duration":100}"""),
            "IR",
            1000
        )!!
        assertEquals(0L, event.durationSeconds)
        assertEquals(null, event.isOngoing)
    }

    @Test
    fun actualEndBeforeWindowBoundaryIsReportedAsRecovered() {
        val event = parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"IR","from":900,"until":950}"""),
            "IR",
            1000
        )!!
        assertEquals(50L, event.durationSeconds)
        assertEquals(false, event.isOngoing)
    }

    @Test
    fun missingEndDoesNotInventDurationOrRecovery() {
        val event = parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"IR","from":900,"duration":25}"""),
            "IR",
            1000
        )!!
        assertEquals(0L, event.durationSeconds)
        assertEquals(null, event.isOngoing)
    }

    @Test
    fun outageDurationIsCappedAtThirtyOneDays() {
        val event = parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"IR","from":1,"until":4000000,"duration":4000000}"""),
            "IR",
            5000000
        )!!
        assertEquals(31L * 86_400L, event.durationSeconds)
    }

    @Test
    fun discardsEventWhoseEndPrecedesOrMatchesItsStart() {
        assertEquals(null, parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"IR","from":950,"until":950}"""),
            "IR",
            1000
        ))
        assertEquals(null, parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"IR","from":960,"until":950}"""),
            "IR",
            1000
        ))
    }

    @Test
    fun missingLocationNameFallsBackToTheRequestedCountryCode() {
        val event = parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"US","from":900,"until":950}"""),
            "US",
            1000
        )!!
        assertEquals("US", event.location)
    }

    @Test
    fun blankLocationNameFallsBackToTheRequestedCountryCode() {
        val event = parseIodaOutageEvent(
            JSONObject("""{"entityType":"country","entityCode":"DE","location_name":"","from":900,"until":950}"""),
            "DE",
            1000
        )!!
        assertEquals("DE", event.location)
    }

    @Test
    fun outageWithMissingOrWrongEntityIsDiscarded() {
        assertEquals(null, parseIodaOutageEvent(JSONObject("""{"from":900,"until":950}"""), "IR", 1000))
        assertEquals(null, parseIodaOutageEvent(JSONObject("""{"entityType":"country","entityCode":"US","from":900,"until":950}"""), "IR", 1000))
    }

    @Test
    fun acceptsRawArrayResponse() {
        val rows = extractIodaRows("""[{"id":1}]""", listOf("events"))
        assertEquals(1, rows.length())
        assertEquals(1, rows.getJSONObject(0).getInt("id"))
    }

    @Test
    fun acceptsEnvelopeWithArrayData() {
        val rows = extractIodaRows("""{"data":[{"id":2}]}""", listOf("events"))
        assertEquals(2, rows.getJSONObject(0).getInt("id"))
    }

    @Test
    fun acceptsEnvelopeWithNamedCollection() {
        val rows = extractIodaRows(
            """{"data":{"events":[{"id":3}]}}""",
            listOf("events", "results")
        )
        assertEquals(3, rows.getJSONObject(0).getInt("id"))
    }

    @Test
    fun acceptsRootNamedCollection() {
        val rows = extractIodaRows(
            """{"alerts":[{"id":4}]}""",
            listOf("alerts", "results")
        )
        assertEquals(4, rows.getJSONObject(0).getInt("id"))
    }

    @Test
    fun rejectsEmptyResponse() {
        assertThrows(IllegalStateException::class.java) {
            extractIodaRows("  ", listOf("events"))
        }
    }

    @Test
    fun rejectsUnknownEnvelopeInsteadOfTreatingItAsEmpty() {
        assertThrows(IllegalStateException::class.java) {
            extractIodaRows("""{"data":{"unexpected":[]}}""", listOf("events"))
        }
    }

    @Test
    fun rejectsApiErrorEnvelope() {
        assertThrows(IllegalStateException::class.java) {
            extractIodaRows("""{"error":"upstream unavailable","data":[]}""", listOf("events"))
        }
    }

    @Test
    fun acceptsEmptyArrayAsAValidEmptyFeed() {
        val rows = extractIodaRows("[]", listOf("events"))
        assertEquals(0, rows.length())
    }

    @Test
    fun acceptsEnvelopeWithNullErrorAndEmptyData() {
        val rows = extractIodaRows("""{"error":null,"data":[]}""", listOf("events"))
        assertEquals(0, rows.length())
    }

    @Test
    fun rejectsMalformedJson() {
        assertThrows(org.json.JSONException::class.java) {
            extractIodaRows("""{"data":[}""", listOf("events"))
        }
    }

    @Test
    fun rejectsEnvelopeWhenNamedCollectionHasWrongType() {
        assertThrows(IllegalStateException::class.java) {
            extractIodaRows("""{"data":{"events":"not-an-array"}}""", listOf("events"))
        }
    }
}
