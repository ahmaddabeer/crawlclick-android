package com.crawlclick

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Decides when a placement counts as shown: on screen at [thresholdFraction] or more of its area
 * for [dwellMillis] without interruption. Fires [onShown] at most once.
 *
 * This definition is the SDK's own choice. The decision API requires only that you confirm what
 * you showed, with its disclosure intact, and never what you did not show. Waiting until the
 * passage was actually on screen keeps a placement that was fetched but scrolled past, or never
 * rendered, from being confirmed.
 *
 * Call [update] whenever the visible fraction changes, and [stop] when the placement leaves
 * composition or the screen goes to the background.
 */
public class ExposureTracker(
    private val scope: CoroutineScope,
    private val onShown: suspend () -> Unit,
    private val thresholdFraction: Float = 0.5f,
    private val dwellMillis: Long = 1_000,
) {
    private var job: Job? = null

    /** True once [onShown] has been started. */
    public var fired: Boolean = false
        private set

    init {
        require(thresholdFraction > 0f && thresholdFraction <= 1f) { "thresholdFraction must be in (0, 1]" }
        require(dwellMillis >= 0) { "dwellMillis must not be negative" }
    }

    /** Reports the fraction (0..1) of the placement's area that is visible now. */
    public fun update(visibleFraction: Float) {
        if (fired) return
        if (visibleFraction >= thresholdFraction) {
            if (job?.isActive == true) return
            job = scope.launch {
                delay(dwellMillis)
                fired = true
                onShown()
            }
        } else {
            stop()
        }
    }

    /** Cancels a dwell in progress. A later [update] starts it again from zero. */
    public fun stop() {
        if (fired) return
        job?.cancel()
        job = null
    }
}
