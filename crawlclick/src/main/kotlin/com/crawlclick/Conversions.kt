package com.crawlclick

import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.io.IOException

/** The result of [BackendConversions.send]. */
public sealed interface ConversionSendResult {
    /** Your backend answered with a `2xx` status. [body] is whatever it returned. */
    public data class Sent(val status: Int, val body: String) : ConversionSendResult

    /** Your backend answered with another status. */
    public data class Rejected(val status: Int, val body: String) : ConversionSendResult

    /** The click id is not 32 hexadecimal characters, so nothing was sent. */
    public data object InvalidClickId : ConversionSendResult

    /** The request did not reach your backend. */
    public data class TransportFailed(val message: String) : ConversionSendResult
}

/**
 * Hands a captured click to your backend's optional `POST {backendBaseUrl}/crawlclick/conversion`
 * route (`{"click_id": "…"}`). The backend reports it to CrawlClick's `POST /v1/conversions` with
 * your `cck_` key and owns the retry rules for that route.
 *
 * Use it if your conversion happens in the app and your backend does not already know the click.
 * If your order flow runs on your backend, send the click id with the order instead.
 */
public class BackendConversions(
    backendBaseUrl: String,
    private val transport: Transport = HttpUrlConnectionTransport(),
    private val timeoutMillis: Long = 10_000,
) {
    private val baseUrl = Guards.backendBaseUrl(backendBaseUrl)

    public suspend fun send(clickId: String): ConversionSendResult {
        val id = clickId.trim()
        if (!ClickCapture.isClickId(id)) return ConversionSendResult.InvalidClickId
        val body = JSONObject().put("click_id", id).toString()
        return try {
            val response = transport.postJson("$baseUrl/crawlclick/conversion", body, timeoutMillis)
            if (response.status in 200..299) {
                ConversionSendResult.Sent(response.status, response.body)
            } else {
                ConversionSendResult.Rejected(response.status, response.body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            ConversionSendResult.TransportFailed(e.message ?: e.javaClass.simpleName)
        }
    }
}
