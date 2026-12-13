package com.crawlclick

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/**
 * What your backend reported after posting the receipt (`{"outcome": "…"}`), using the reference
 * client's outcome names.
 */
public enum class ReceiptOutcome(public val wire: String) {
    /** Recorded as a billable serve. */
    RECORDED("recorded"),

    /** Already confirmed; nothing more happens. */
    DUPLICATE("duplicate"),

    /** The campaign ran out of budget before the receipt arrived; the serve is not billed. */
    BUDGET_EXHAUSTED("budget_exhausted"),

    /** The decision expired before it was confirmed. */
    EXPIRED("expired"),

    /** CrawlClick refused the receipt (`400`, `401` or `403`). */
    REFUSED("refused"),

    /** Your backend stopped retrying before the decision expired. */
    GAVE_UP("gave_up"),

    /** A value this SDK version does not know. */
    UNKNOWN("unknown"),
    ;

    public companion object {
        public fun fromWire(value: String): ReceiptOutcome = entries.firstOrNull { it.wire == value } ?: UNKNOWN
    }
}

/** The result of [Placements.confirm]. */
public sealed interface ConfirmResult {
    /** Your backend answered `200 {"outcome": …}`. */
    public data class Confirmed(val outcome: ReceiptOutcome) : ConfirmResult

    /** This decision was already confirmed, or a confirm for it is in flight. Nothing was sent. */
    public data object AlreadyConfirmed : ConfirmResult

    /** `expires_at` has passed, so a receipt could not be recorded. Nothing was sent. */
    public data object Expired : ConfirmResult

    /** Your backend answered something other than `200` with an outcome. */
    public data class BackendError(val status: Int) : ConfirmResult

    /**
     * The request did not reach your backend after one retry. The decision may be confirmed again
     * by calling [Placements.confirm] while it has not expired.
     */
    public data class TransportFailed(val message: String) : ConfirmResult
}

/**
 * Asks your app's backend for a CrawlClick placement and confirms the ones you showed.
 *
 * The backend implements two routes (the "app-backend contract"):
 * - `POST {backendBaseUrl}/crawlclick/decide` with a [DecideRequest], answering the decision API's
 *   `200` body unchanged;
 * - `POST {backendBaseUrl}/crawlclick/confirm` with `{"decision_id": "…"}`. The backend signs the
 *   receipt, posts it to CrawlClick with the decision API's retry rules, and answers
 *   `{"outcome": "<outcome>"}`.
 *
 * The backend holds the partner key and the receipt key. This class never sees either.
 */
public class Placements(
    backendBaseUrl: String,
    private val transport: Transport = HttpUrlConnectionTransport(),
    private val clock: Clock = Clock.System,
    /** Your latency budget for an ad. The answer is never held back longer than this. */
    private val decideTimeoutMillis: Long = 400,
    private val confirmTimeoutMillis: Long = 15_000,
) {
    private val baseUrl = Guards.backendBaseUrl(backendBaseUrl)
    private val lock = Any()
    private val confirmed = HashSet<String>()
    private val inFlight = HashSet<String>()

    init {
        require(decideTimeoutMillis > 0) { "decideTimeoutMillis must be positive" }
        require(confirmTimeoutMillis > 0) { "confirmTimeoutMillis must be positive" }
    }

    /**
     * Requests a placement. Returns null for no fill and for every failure: a timeout, a transport
     * error, a status other than `200`, an unreadable body, or a request outside the decision API's
     * limits (which is not sent). Never retries: a retry would only make your answer later.
     * Cancellation of the calling coroutine is still propagated.
     */
    public suspend fun decide(request: DecideRequest = DecideRequest()): Fill? {
        if (!request.withinLimits) return null
        return try {
            val response = withTimeout(decideTimeoutMillis) {
                transport.postJson("$baseUrl/crawlclick/decide", request.toJson(), decideTimeoutMillis)
            }
            if (response.status == 200) Fill.parse(response.body) else null
        } catch (e: TimeoutCancellationException) {
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Confirms a placement you showed with its disclosure intact. Call it only after the placement
     * was on screen; `SponsoredPassage` in `crawlclick-compose` calls it for you.
     *
     * Idempotent per decision id: a second call returns [ConfirmResult.AlreadyConfirmed] without a
     * request. Skipped once `expires_at` has passed. Retries once on a transport failure and never
     * otherwise; your backend owns the retries towards CrawlClick.
     */
    public suspend fun confirm(fill: Fill): ConfirmResult {
        val id = fill.decisionId
        synchronized(lock) {
            if (id in confirmed || id in inFlight) return ConfirmResult.AlreadyConfirmed
            if (clock.nowMillis() >= fill.expiresAt * 1000) return ConfirmResult.Expired
            inFlight += id
        }
        var answered = false
        try {
            val body = JSONObject().put("decision_id", id).toString()
            var lastError = "transport failure"
            repeat(2) {
                try {
                    val response = transport.postJson("$baseUrl/crawlclick/confirm", body, confirmTimeoutMillis)
                    answered = true
                    return parseConfirm(response)
                } catch (e: IOException) {
                    lastError = e.message ?: e.javaClass.simpleName
                }
            }
            return ConfirmResult.TransportFailed(lastError)
        } finally {
            synchronized(lock) {
                inFlight -= id
                if (answered) confirmed += id
            }
        }
    }

    /** True if [confirm] already got an answer from your backend for this decision. */
    public fun isConfirmed(decisionId: String): Boolean = synchronized(lock) { decisionId in confirmed }

    private fun parseConfirm(response: HttpResponse): ConfirmResult {
        if (response.status != 200) return ConfirmResult.BackendError(response.status)
        return try {
            ConfirmResult.Confirmed(ReceiptOutcome.fromWire(JSONObject(response.body).getString("outcome")))
        } catch (e: JSONException) {
            ConfirmResult.BackendError(response.status)
        }
    }
}
