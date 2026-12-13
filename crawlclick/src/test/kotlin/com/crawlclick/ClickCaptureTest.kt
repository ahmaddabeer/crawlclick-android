package com.crawlclick

import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ClickCaptureTest {
    private val id = "3f9a0c4e1b7d42a8966e05c3d1f8ab27"
    private val clock = FakeClock()
    private val store = InMemoryClickStore()
    private val capture = ClickCapture(store, clock)

    @Test fun readsTheDocumentedLandingUrl() {
        // The docs' example: the parameter is appended to an existing query, before the fragment.
        assertEquals(id, capture.capture("https://shop.example/p?ref=ai&cc_click=$id#top"))
        assertEquals(CapturedClick(id, clock.now), store.read())
    }

    @Test fun validatesTheClickId() {
        assertTrue(ClickCapture.isClickId(id.uppercase()))
        assertNull(capture.capture("https://shop.example/p?cc_click=${id.dropLast(1)}"))
        assertNull(capture.capture("https://shop.example/p?cc_click=${id}0"))
        assertNull(capture.capture("https://shop.example/p?cc_click=${id.replaceFirst('3', 'g')}"))
        assertNull(capture.capture("https://shop.example/p?ref=ai"))
        assertNull(capture.capture("https://shop.example/p#cc_click=$id"))
        assertNull(capture.capture("not a url at all %%"))
        assertNull(store.read())
    }

    @Test fun anInvalidLinkLeavesTheStoredClickAlone() {
        capture.capture("https://shop.example/?cc_click=$id")
        capture.capture("https://shop.example/?cc_click=nope")
        assertEquals(id, store.read()!!.clickId)
    }

    @Test fun latestClickWins() {
        val other = "a".repeat(32)
        capture.capture("https://shop.example/?cc_click=$id")
        capture.capture("https://shop.example/?cc_click=$other")
        assertEquals(other, store.read()!!.clickId)
    }

    @Test fun pendingHonoursTheAttributionWindow() {
        capture.capture("https://shop.example/?cc_click=$id")
        clock.now += 1_000
        assertEquals(id, capture.pending(maxAgeMillis = 1_000)!!.clickId)
        clock.now += 1
        assertNull(capture.pending(maxAgeMillis = 1_000))
        assertNull(store.read())
    }

    @Test fun consumeClears() {
        capture.capture("https://shop.example/?cc_click=$id")
        assertEquals(id, capture.consume(60_000)!!.clickId)
        assertNull(capture.consume(60_000))
    }

    @Test fun backendConversionsSendsOnlyValidIds() = runTest {
        val transport = FakeTransport(HttpResponse(202, """{"status":"pending"}"""), HttpResponse(401, ""), IOException("down"))
        val conversions = BackendConversions("https://api.your.app", transport)
        assertEquals(ConversionSendResult.InvalidClickId, conversions.send("abc"))
        assertEquals(ConversionSendResult.Sent(202, """{"status":"pending"}"""), conversions.send(" $id "))
        assertEquals("https://api.your.app/crawlclick/conversion", transport.requests[0].url)
        assertEquals(id, JSONObject(transport.requests[0].body).getString("click_id"))
        assertEquals(ConversionSendResult.Rejected(401, ""), conversions.send(id))
        assertTrue(conversions.send(id) is ConversionSendResult.TransportFailed)
    }
}
