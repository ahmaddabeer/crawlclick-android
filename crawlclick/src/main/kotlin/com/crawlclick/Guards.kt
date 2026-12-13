package com.crawlclick

import java.net.URI

/**
 * Refusals that keep CrawlClick secrets out of an app.
 *
 * Everything in an APK can be extracted, so an app must never hold a partner key (`ccp_…`), a
 * receipt signing key or a conversion key (`cck_…`), and must never call CrawlClick directly. The
 * SDK enforces the parts of that it can see: it refuses a backend URL on a CrawlClick host, and
 * any configured string that carries a CrawlClick key prefix.
 */
public object Guards {
    private val KEY_PREFIXES = listOf("ccp_", "cck_")

    /** True for `crawlclick.com` and any of its subdomains. */
    public fun isCrawlClickHost(host: String): Boolean {
        val h = host.trim().trimEnd('.').lowercase()
        return h == "crawlclick.com" || h.endsWith(".crawlclick.com")
    }

    /**
     * Validates the base URL of the app's own backend and returns it without a trailing slash.
     *
     * Requires `https`, except for loopback and the Android emulator's host alias (`10.0.2.2`),
     * where `http` is allowed for local development.
     */
    public fun backendBaseUrl(url: String): String {
        refuseKeyLike(listOf(url))
        val uri = try {
            URI(url.trim())
        } catch (e: Exception) {
            throw IllegalArgumentException("backendBaseUrl is not a valid URL", e)
        }
        val host = uri.host ?: throw IllegalArgumentException("backendBaseUrl must have a host")
        require(!isCrawlClickHost(host)) {
            "backendBaseUrl must be your own backend, never a CrawlClick host: CrawlClick keys are server secrets"
        }
        val scheme = uri.scheme?.lowercase()
        val local = host == "localhost" || host == "127.0.0.1" || host == "[::1]" || host == "::1" || host == "10.0.2.2"
        require(scheme == "https" || (scheme == "http" && local)) {
            "backendBaseUrl must use https (http is allowed only for localhost and 10.0.2.2)"
        }
        require(uri.rawQuery == null && uri.rawFragment == null) { "backendBaseUrl must not have a query or fragment" }
        return url.trim().trimEnd('/')
    }

    /** Throws if any value carries a CrawlClick key prefix. */
    public fun refuseKeyLike(values: Iterable<String>) {
        for (value in values) {
            for (prefix in KEY_PREFIXES) {
                require(!value.contains(prefix)) {
                    "a CrawlClick key ($prefix…) must never be configured in an app; keep it on your backend"
                }
            }
        }
    }
}
