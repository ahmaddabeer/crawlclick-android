package com.crawlclick

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ExposureTrackerTest {
    @Test fun firesAfterTheDwellAtTheThreshold() = runTest {
        var shown = 0
        val tracker = ExposureTracker(backgroundScope, onShown = { shown++ })
        tracker.update(0.5f)
        advanceTimeBy(999); runCurrent()
        assertEquals(0, shown)
        advanceTimeBy(1); runCurrent()
        assertEquals(1, shown)
        tracker.update(1f)
        advanceTimeBy(5_000); runCurrent()
        assertEquals(1, shown)
    }

    @Test fun belowThresholdResetsTheDwell() = runTest {
        var shown = 0
        val tracker = ExposureTracker(backgroundScope, onShown = { shown++ })
        tracker.update(0.9f)
        advanceTimeBy(800); runCurrent()
        tracker.update(0.49f)
        tracker.update(0.9f)
        advanceTimeBy(800); runCurrent()
        assertEquals(0, shown)
        advanceTimeBy(200); runCurrent()
        assertEquals(1, shown)
    }

    @Test fun repeatedVisibleUpdatesDoNotRestartTheDwell() = runTest {
        var shown = 0
        val tracker = ExposureTracker(backgroundScope, onShown = { shown++ })
        repeat(10) { tracker.update(0.8f); advanceTimeBy(100); runCurrent() }
        assertEquals(1, shown)
    }

    @Test fun stopCancels() = runTest {
        var shown = 0
        val tracker = ExposureTracker(backgroundScope, onShown = { shown++ })
        tracker.update(1f)
        tracker.stop()
        advanceTimeBy(10_000); runCurrent()
        assertEquals(0, shown)
    }
}
