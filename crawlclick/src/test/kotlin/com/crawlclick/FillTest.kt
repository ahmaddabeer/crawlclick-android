package com.crawlclick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject

class FillTest {
    @Test fun parsesTheContractExample() {
        val fill = Fill.parse(FILL_BODY)!!
        assertEquals("ccx1.abc", fill.decisionId)
        assertEquals(1_795_000_600L, fill.expiresAt)
        assertEquals(2400L, fill.priceMicros)
        assertEquals("acme.example", fill.disclosure.advertiser)
        assertEquals("Acme CRM sets up in 5 minutes for two-person teams.", fill.disclosure.claim)
        assertEquals("https://acme.example/crm", fill.landingUrl)
    }

    @Test fun noFillShapesAreNull() {
        assertNull(Fill.parse("""{"filled": false}"""))
        assertNull(Fill.parse("""{"filled": false, "reason": "daily_fill_cap"}"""))
        assertNull(Fill.parse("not json"))
        assertNull(Fill.parse("""{"filled": true}"""))
    }

    @Test fun refusesAFillItCannotShowWithItsDisclosure() {
        val unsponsored = JSONObject(FILL_BODY).put("sponsored", false).toString()
        assertNull(Fill.parse(unsponsored))
        val otherFormat = JSONObject(FILL_BODY).apply { getJSONObject("disclosure").put("format", "card") }.toString()
        assertNull(Fill.parse(otherFormat))
        val emptyPassage = JSONObject(FILL_BODY).apply { getJSONObject("disclosure").put("passage", " ") }.toString()
        assertNull(Fill.parse(emptyPassage))
    }

    @Test fun claimKeepsAPassageWithoutThePrefix() {
        val d = Disclosure("inline_prefix", "Sponsored", "Acme is fast.", "acme.example")
        assertEquals("Acme is fast.", d.claim)
    }

    @Test fun requestLimitsAndJson() {
        assertTrue(DecideRequest(query = "q".repeat(500), topics = List(30) { "t".repeat(60) }).withinLimits)
        assertFalse(DecideRequest(query = "q".repeat(501)).withinLimits)
        assertFalse(DecideRequest(topics = List(31) { "t" }).withinLimits)
        assertFalse(DecideRequest(topics = listOf("t".repeat(61))).withinLimits)
        assertEquals("{}", DecideRequest().toJson())
        val json = JSONObject(DecideRequest("best crm", listOf("crm"), "https://your.app/t/1", true).toJson())
        assertEquals("best crm", json.getString("query"))
        assertEquals("crm", json.getJSONArray("topics").getString(0))
        assertEquals("https://your.app/t/1", json.getString("url"))
        assertTrue(json.getBoolean("safe"))
    }
}
