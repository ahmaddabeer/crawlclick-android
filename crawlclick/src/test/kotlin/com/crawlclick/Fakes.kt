package com.crawlclick

import java.io.IOException

internal class FakeClock(var now: Long = 1_795_000_000_000L) : Clock {
    override fun nowMillis(): Long = now
}

internal class Recorded(val url: String, val body: String, val timeoutMillis: Long)

/** Answers each request from [responses] in order; an [IOException] entry is thrown. */
internal class FakeTransport(vararg responses: Any) : Transport {
    private val queue = ArrayDeque(responses.toList())
    val requests = mutableListOf<Recorded>()

    override suspend fun postJson(url: String, body: String, timeoutMillis: Long): HttpResponse {
        requests += Recorded(url, body, timeoutMillis)
        return when (val next = queue.removeFirstOrNull() ?: error("no response queued for $url")) {
            is HttpResponse -> next
            is IOException -> throw next
            else -> error("bad fake response $next")
        }
    }
}

internal const val FILL_BODY = """{"filled": true,
 "decision_id": "ccx1.abc", "expires_at": 1795000600,
 "sponsored": true,
 "disclosure": {"format": "inline_prefix", "label": "Sponsored",
                "passage": "Sponsored: Acme CRM sets up in 5 minutes for two-person teams.",
                "advertiser": "acme.example"},
 "campaign_id": "acme", "creative_id": "acme-1",
 "landing_url": "https://acme.example/crm", "price_micros": 2400, "marker": "acme-crm"}"""

internal fun ok(body: String) = HttpResponse(200, body)
