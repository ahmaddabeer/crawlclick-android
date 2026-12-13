package com.crawlclick

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * One HTTP response from the app's backend. The SDK reads only the status and the body.
 */
public class HttpResponse(public val status: Int, public val body: String)

/**
 * How the SDK reaches **your app's own backend**. Never CrawlClick: every CrawlClick credential
 * (`ccp_` partner key, receipt signing key, `cck_` conversion key) is a server secret, so the
 * backend holds it and the app talks only to the backend.
 *
 * Supply your own implementation to reuse your HTTP stack (OkHttp, Ktor, Cronet) or to add your
 * app's own authentication. Throw an [IOException] for a transport failure; return any HTTP
 * status as an [HttpResponse].
 */
public fun interface Transport {
    public suspend fun postJson(url: String, body: String, timeoutMillis: Long): HttpResponse
}

/**
 * The default [Transport]: [HttpURLConnection] on [Dispatchers.IO], no dependencies.
 *
 * [headers] is called for every request, so a rotating session token can be supplied. Header
 * values that look like a CrawlClick key are refused (see [Guards]).
 */
public class HttpUrlConnectionTransport(
    private val headers: () -> Map<String, String> = { emptyMap() },
) : Transport {
    override suspend fun postJson(url: String, body: String, timeoutMillis: Long): HttpResponse =
        withContext(Dispatchers.IO) {
            val extra = headers()
            Guards.refuseKeyLike(extra.values)
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                val timeout = timeoutMillis.coerceIn(1, Int.MAX_VALUE.toLong()).toInt()
                connection.connectTimeout = timeout
                connection.readTimeout = timeout
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("content-type", "application/json")
                connection.setRequestProperty("accept", "application/json")
                for ((name, value) in extra) connection.setRequestProperty(name, value)
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status >= 400) connection.errorStream else connection.inputStream
                val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                HttpResponse(status, text)
            } finally {
                connection.disconnect()
            }
        }
}

/** Time source, injectable so tests do not wait. */
public fun interface Clock {
    public fun nowMillis(): Long

    public companion object {
        public val System: Clock = Clock { java.lang.System.currentTimeMillis() }
    }
}
