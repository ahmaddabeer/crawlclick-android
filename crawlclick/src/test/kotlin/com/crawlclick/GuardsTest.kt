package com.crawlclick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GuardsTest {
    @Test fun acceptsYourOwnBackend() {
        assertEquals("https://api.your.app", Guards.backendBaseUrl("https://api.your.app/"))
        assertEquals("https://your.app/v2", Guards.backendBaseUrl("https://your.app/v2"))
        assertEquals("http://10.0.2.2:3000", Guards.backendBaseUrl("http://10.0.2.2:3000"))
        assertEquals("http://localhost:3000", Guards.backendBaseUrl("http://localhost:3000"))
    }

    @Test fun refusesCrawlClickHosts() {
        for (url in listOf("https://api.crawlclick.com", "https://CRAWLCLICK.com/", "https://decide.crawlclick.com.")) {
            assertThrows(IllegalArgumentException::class.java) { Guards.backendBaseUrl(url) }
        }
        // Lookalike hosts are someone else's, not CrawlClick's, so they are not refused as CrawlClick.
        assertEquals("https://notcrawlclick.com", Guards.backendBaseUrl("https://notcrawlclick.com"))
    }

    @Test fun refusesPlainHttpAndOddUrls() {
        assertThrows(IllegalArgumentException::class.java) { Guards.backendBaseUrl("http://your.app") }
        assertThrows(IllegalArgumentException::class.java) { Guards.backendBaseUrl("your.app") }
        assertThrows(IllegalArgumentException::class.java) { Guards.backendBaseUrl("https://your.app/?x=1") }
    }

    @Test fun refusesKeys() {
        assertThrows(IllegalArgumentException::class.java) { Guards.backendBaseUrl("https://your.app/ccp_live123") }
        assertThrows(IllegalArgumentException::class.java) { Guards.refuseKeyLike(listOf("Bearer cck_abc")) }
        Guards.refuseKeyLike(listOf("Bearer app-session-token"))
    }
}
