package com.crawlclick.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.crawlclick.ConfirmResult
import com.crawlclick.ExposureTracker
import com.crawlclick.Fill
import com.crawlclick.Placements

/** The two ways the decision API allows a placement to be shown. */
public enum class DisclosureStyle {
    /** `disclosure.passage` as written, with "Sponsored: " inside the sentence. */
    InlinePassage,

    /** The claim, with "Sponsored · advertiser" in a line of visible text above it. */
    LabelAndAdvertiser,
}

/**
 * Shows a CrawlClick placement under your answer and confirms it once it has been seen.
 *
 * Put it after your answer, as its own block, never between your own sentences. The text is shown
 * in full: no line limit and no ellipsis, because a cut passage can lose its label. Do not feed the
 * passage to a language model, translate it or shorten it.
 *
 * Confirmation: [placements].confirm(fill) is called once the passage has been at least half
 * visible for one second (see [ExposureTracker]). Pass `placements = null` to render without
 * confirming, for previews.
 *
 * Tapping the placement opens `landing_url` with [LocalUriHandler], or calls [onOpen] if you
 * supply it.
 */
@Composable
public fun SponsoredPassage(
    fill: Fill,
    placements: Placements?,
    modifier: Modifier = Modifier,
    style: DisclosureStyle = DisclosureStyle.InlinePassage,
    textStyle: TextStyle = TextStyle.Default,
    labelStyle: TextStyle = textStyle,
    onOpen: ((String) -> Unit)? = null,
    onConfirmed: ((ConfirmResult) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val currentOnConfirmed = rememberUpdatedState(onConfirmed)
    val tracker = remember(fill.decisionId, placements) {
        ExposureTracker(scope, onShown = {
            val result = placements?.confirm(fill) ?: return@ExposureTracker
            currentOnConfirmed.value?.invoke(result)
        })
    }
    DisposableEffect(tracker) {
        onDispose { tracker.stop() }
    }
    // A passage behind another app, or under the lock screen, is not being shown even though its
    // layout bounds have not moved. Treat anything short of RESUMED as zero visibility, so the
    // one-second timer restarts when the user comes back instead of confirming in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    val resumed = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    DisposableEffect(lifecycleOwner, tracker) {
        resumed.set(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        val observer = LifecycleEventObserver { _, _ ->
            val isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            resumed.set(isResumed)
            if (!isResumed) tracker.update(0f)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val open = { onOpen?.invoke(fill.landingUrl) ?: uriHandler.openUri(fill.landingUrl) }
    val d = fill.disclosure

    Column(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                val size = coordinates.size
                val area = size.width.toFloat() * size.height.toFloat()
                if (area <= 0f || !resumed.get()) {
                    tracker.update(0f)
                } else {
                    val visible = coordinates.boundsInWindow()
                    tracker.update((visible.width * visible.height) / area)
                }
            }
            .clickable(role = Role.Button, onClick = open)
            .semantics { contentDescription = d.passage },
    ) {
        when (style) {
            DisclosureStyle.InlinePassage ->
                BasicText(text = d.passage, style = textStyle, softWrap = true, overflow = TextOverflow.Clip)
            DisclosureStyle.LabelAndAdvertiser -> {
                BasicText(text = "${d.label} · ${d.advertiser}", style = labelStyle, softWrap = true, overflow = TextOverflow.Clip)
                BasicText(text = d.claim, style = textStyle, softWrap = true, overflow = TextOverflow.Clip)
            }
        }
    }
}
