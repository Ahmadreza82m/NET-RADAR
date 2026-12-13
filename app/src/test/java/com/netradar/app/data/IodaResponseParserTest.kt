package com.netradar.app.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class IodaResponseParserTest {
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
