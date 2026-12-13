package com.crawlclick

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PlacementsTest {
    private val clock = FakeClock()

    private fun placements(transport: Transport) =
        Placements("https://api.your.app/", transport, clock)

    @Test fun decidePostsToTheBackendAndParsesAFill() = runTest {
        val transport = FakeTransport(ok(FILL_BODY))
        val fill = placements(transport).decide(DecideRequest(query = "best crm", topics = listOf("crm")))
        assertNotNull(fill)
        val sent = transport.requests.single()
        assertEquals("https://api.your.app/crawlclick/decide", sent.url)
        assertEquals("best crm", JSONObject(sent.body).getString("query"))
        assertEquals(400L, sent.timeoutMillis)
    }

    @Test fun decideIsNullOnEveryFailureAndNeverRetries() = runTest {
        for (response in listOf<Any>(
            ok("""{"filled": false}"""),
            HttpResponse(401, """{"error":"x","code":"invalid_key"}"""),
            HttpResponse(429, ""),
            HttpResponse(503, ""),
            ok("garbage"),
            IOException("offline"),
        )) {
            val transport = FakeTransport(response)
            assertNull(placements(transport).decide())
            assertEquals(1, transport.requests.size)
        }
    }

    @Test fun decideTimesOut() = runTest {
        val slow = Transport { _, _, _ -> delay(5_000); ok(FILL_BODY) }
        assertNull(placements(slow).decide())
    }

    @Test fun decideDoesNotSendARequestOutsideTheLimits() = runTest {
        val transport = FakeTransport()
        assertNull(placements(transport).decide(DecideRequest(query = "q".repeat(501))))
        assertTrue(transport.requests.isEmpty())
    }

    @Test fun confirmPostsTheDecisionIdAndMapsTheOutcome() = runTest {
        val transport = FakeTransport(ok("""{"outcome": "recorded"}"""))
        val p = placements(transport)
        val result = p.confirm(Fill.parse(FILL_BODY)!!)
        assertEquals(ConfirmResult.Confirmed(ReceiptOutcome.RECORDED), result)
        assertEquals("https://api.your.app/crawlclick/confirm", transport.requests.single().url)
        assertEquals("ccx1.abc", JSONObject(transport.requests.single().body).getString("decision_id"))
        assertTrue(p.isConfirmed("ccx1.abc"))
    }

    @Test fun confirmIsIdempotentPerDecision() = runTest {
        val transport = FakeTransport(ok("""{"outcome": "duplicate"}"""))
        val p = placements(transport)
        val fill = Fill.parse(FILL_BODY)!!
        assertEquals(ConfirmResult.Confirmed(ReceiptOutcome.DUPLICATE), p.confirm(fill))
        assertEquals(ConfirmResult.AlreadyConfirmed, p.confirm(fill))
        assertEquals(1, transport.requests.size)
    }

    @Test fun confirmSkipsAnExpiredDecision() = runTest {
        val transport = FakeTransport()
        clock.now = 1_795_000_600_000L
        assertEquals(ConfirmResult.Expired, placements(transport).confirm(Fill.parse(FILL_BODY)!!))
        assertTrue(transport.requests.isEmpty())
    }

    @Test fun confirmRetriesOnceOnTransportFailureOnly() = runTest {
        val recovered = FakeTransport(IOException("reset"), ok("""{"outcome": "recorded"}"""))
        assertEquals(ConfirmResult.Confirmed(ReceiptOutcome.RECORDED), placements(recovered).confirm(Fill.parse(FILL_BODY)!!))
        assertEquals(2, recovered.requests.size)

        val down = FakeTransport(IOException("a"), IOException("b"))
        val p = placements(down)
        val fill = Fill.parse(FILL_BODY)!!
        assertTrue(p.confirm(fill) is ConfirmResult.TransportFailed)
        assertEquals(2, down.requests.size)
        // Nothing reached the backend, so the app may try again while the decision is live.
        assertEquals(false, p.isConfirmed(fill.decisionId))

        val error = FakeTransport(HttpResponse(500, ""))
        assertEquals(ConfirmResult.BackendError(500), placements(error).confirm(Fill.parse(FILL_BODY)!!))
        assertEquals(1, error.requests.size)
    }

    @Test fun unknownOutcomesAreKeptDistinct() = runTest {
        val transport = FakeTransport(ok("""{"outcome": "something_new"}"""))
        assertEquals(ConfirmResult.Confirmed(ReceiptOutcome.UNKNOWN), placements(transport).confirm(Fill.parse(FILL_BODY)!!))
        for (o in ReceiptOutcome.entries) assertEquals(o, ReceiptOutcome.fromWire(o.wire))
    }
}
