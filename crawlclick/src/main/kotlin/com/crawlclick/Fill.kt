package com.crawlclick

import org.json.JSONArray
import org.json.JSONObject

/**
 * A request for a placement, forwarded unchanged by your backend to `POST /v1/decide`.
 *
 * Every field is optional. The decision API's limits apply: at most [MAX_TOPICS] topics of at most
 * [MAX_TOPIC_LENGTH] characters, and a [query] of at most [MAX_QUERY_LENGTH] characters. [url] is
 * your own reference to where the answer appears. `safe = false` keeps campaigns that exclude
 * unsafe contexts out.
 */
public data class DecideRequest(
    val query: String? = null,
    val topics: List<String> = emptyList(),
    val url: String? = null,
    val safe: Boolean? = null,
) {
    /** True when the request is within the decision API's documented limits. */
    public val withinLimits: Boolean
        get() = (query == null || query.length <= MAX_QUERY_LENGTH) &&
            topics.size <= MAX_TOPICS &&
            topics.all { it.length <= MAX_TOPIC_LENGTH }

    internal fun toJson(): String {
        val json = JSONObject()
        if (query != null) json.put("query", query)
        if (topics.isNotEmpty()) json.put("topics", JSONArray(topics))
        if (url != null) json.put("url", url)
        if (safe != null) json.put("safe", safe)
        return json.toString()
    }

    public companion object {
        public const val MAX_QUERY_LENGTH: Int = 500
        public const val MAX_TOPICS: Int = 30
        public const val MAX_TOPIC_LENGTH: Int = 60
    }
}

/**
 * How a placement is labelled. CrawlClick never returns a fill without one.
 *
 * [passage] is the sentence to show, with the label already inside it
 * (`"Sponsored: Acme CRM sets up in 5 minutes for two-person teams."`). [advertiser] is who is
 * paying: the host of the landing URL.
 */
public data class Disclosure(
    val format: String,
    val label: String,
    val passage: String,
    val advertiser: String,
) {
    /**
     * The claim without its `"<label>: "` prefix, for showing with [label] and [advertiser]
     * visibly attached instead of showing [passage]. The API does not send the claim separately.
     */
    public val claim: String
        get() {
            val prefix = "$label: "
            return if (passage.startsWith(prefix)) passage.substring(prefix.length) else passage
        }
}

/**
 * A filled placement, mirroring the decision API's `200` body. Money is integer micro-dollars.
 *
 * [expiresAt] is in Unix seconds: confirm before then, and only if you showed the placement.
 */
public data class Fill(
    val decisionId: String,
    val expiresAt: Long,
    val sponsored: Boolean,
    val disclosure: Disclosure,
    val campaignId: String,
    val creativeId: String,
    val landingUrl: String,
    val priceMicros: Long,
    val marker: String,
) {
    public companion object {
        /**
         * Parses a decision body. Returns null for `{"filled": false}`, and for anything the SDK
         * cannot show with its disclosure intact: a missing field, `sponsored` not true, or a
         * disclosure format other than `inline_prefix`.
         */
        public fun parse(body: String): Fill? = try {
            val json = JSONObject(body)
            if (json.optBoolean("filled", false) && json.optBoolean("sponsored", false)) {
                val d = json.getJSONObject("disclosure")
                val disclosure = Disclosure(
                    format = d.getString("format"),
                    label = d.getString("label"),
                    passage = d.getString("passage"),
                    advertiser = d.getString("advertiser"),
                )
                val fill = Fill(
                    decisionId = json.getString("decision_id"),
                    expiresAt = json.getLong("expires_at"),
                    sponsored = true,
                    disclosure = disclosure,
                    campaignId = json.getString("campaign_id"),
                    creativeId = json.getString("creative_id"),
                    landingUrl = json.getString("landing_url"),
                    priceMicros = json.getLong("price_micros"),
                    marker = json.getString("marker"),
                )
                fill.takeIf {
                    disclosure.format == "inline_prefix" &&
                        disclosure.passage.isNotBlank() &&
                        disclosure.label.isNotBlank() &&
                        it.decisionId.isNotEmpty()
                }
            } else {
                null
            }
        } catch (e: org.json.JSONException) {
            null
        }
    }
}
