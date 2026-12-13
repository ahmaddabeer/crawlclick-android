package com.crawlclick

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import java.net.URI
import java.net.URLDecoder

/** A click id kept for the visitor, with when it was captured. */
public data class CapturedClick(val clickId: String, val capturedAtMillis: Long)

/**
 * Where [ClickCapture] keeps the click id. A click id is not a secret, so ordinary app storage is
 * fine.
 */
public interface ClickStore {
    public fun read(): CapturedClick?

    public fun write(click: CapturedClick)

    public fun clear()
}

/** Keeps the click only for the life of the process. For tests and short flows. */
public class InMemoryClickStore : ClickStore {
    @Volatile private var click: CapturedClick? = null

    override fun read(): CapturedClick? = click

    override fun write(click: CapturedClick) {
        this.click = click
    }

    override fun clear() {
        click = null
    }
}

/** Keeps the click in [SharedPreferences], so it survives until the visitor converts. */
public class SharedPreferencesClickStore(private val prefs: SharedPreferences) : ClickStore {
    public constructor(context: Context) :
        this(context.getSharedPreferences("com.crawlclick.clicks", Context.MODE_PRIVATE))

    override fun read(): CapturedClick? {
        val id = prefs.getString(KEY_ID, null) ?: return null
        return CapturedClick(id, prefs.getLong(KEY_AT, 0))
    }

    override fun write(click: CapturedClick) {
        prefs.edit().putString(KEY_ID, click.clickId).putLong(KEY_AT, click.capturedAtMillis).apply()
    }

    override fun clear() {
        prefs.edit().remove(KEY_ID).remove(KEY_AT).apply()
    }

    private companion object {
        const val KEY_ID = "cc_click"
        const val KEY_AT = "cc_click_at"
    }
}

/**
 * Keeps the `cc_click` id from a CrawlClick Earn click until the visitor converts.
 *
 * When a person taps an offer in the Earn app, CrawlClick sends them to your campaign's landing URL
 * with `cc_click` added: 32 hexadecimal characters. If that URL opens your app (an Android App
 * Link), pass the link to [capture]. When the visitor converts, read the click with [pending] and
 * send it to **your backend**, which reports it to `POST /v1/conversions` with your `cck_` key.
 * The app never reports a conversion itself. Links without `cc_click` did not come from the Earn
 * app and are not reported.
 *
 * The latest captured click wins, as a first-party cookie would.
 */
public class ClickCapture(
    private val store: ClickStore,
    private val clock: Clock = Clock.System,
) {
    /**
     * Reads `cc_click` from [url]. Returns the click id and stores it if it is exactly 32
     * hexadecimal characters; otherwise returns null and leaves any stored click alone.
     */
    public fun capture(url: String): String? {
        val id = clickIdFrom(url) ?: return null
        store.write(CapturedClick(id, clock.nowMillis()))
        return id
    }

    /** [capture] for the link an App Link [Intent] opened the app with. */
    public fun capture(intent: Intent): String? = intent.dataString?.let { capture(it) }

    /**
     * The stored click if it is no older than [maxAgeMillis], your attribution window. An older
     * click is cleared and null is returned.
     */
    public fun pending(maxAgeMillis: Long): CapturedClick? {
        val click = store.read() ?: return null
        val age = clock.nowMillis() - click.capturedAtMillis
        if (age < 0 || age > maxAgeMillis) {
            store.clear()
            return null
        }
        return click
    }

    /**
     * Returns the stored click within [maxAgeMillis] and clears it. Call it once your backend has
     * accepted the conversion, so that a click is reported once.
     */
    public fun consume(maxAgeMillis: Long): CapturedClick? {
        val click = pending(maxAgeMillis)
        store.clear()
        return click
    }

    public companion object {
        private val CLICK = Regex("^[0-9a-fA-F]{32}$")

        /** True for exactly 32 hexadecimal characters, the format of a CrawlClick click id. */
        public fun isClickId(value: String): Boolean = CLICK.matches(value)

        /** The valid `cc_click` value in [url]'s query, or null. Does not store anything. */
        public fun clickIdFrom(url: String): String? {
            val query = try {
                URI(url.trim()).rawQuery
            } catch (e: Exception) {
                null
            } ?: return null
            for (pair in query.split('&')) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                if (decode(pair.substring(0, eq)) != "cc_click") continue
                val value = decode(pair.substring(eq + 1)) ?: continue
                return value.takeIf(::isClickId)
            }
            return null
        }

        private fun decode(part: String): String? = try {
            URLDecoder.decode(part, "UTF-8")
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
