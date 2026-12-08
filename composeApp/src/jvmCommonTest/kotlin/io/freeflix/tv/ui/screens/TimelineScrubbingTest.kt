package io.freeflix.tv.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineScrubbingTest {

    @Test
    fun `computeScrubStepMs scales across tiers for long movies and caps proportionally for short videos`() {
        val twoHoursMs = 2L * 60L * 60L * 1000L // 7,200,000 ms -> maxStep = 288,000 ms (4m48s)
        assertEquals(10_000L, computeScrubStepMs(1, twoHoursMs))
        assertEquals(10_000L, computeScrubStepMs(2, twoHoursMs))
        assertEquals(30_000L, computeScrubStepMs(3, twoHoursMs))
        assertEquals(30_000L, computeScrubStepMs(6, twoHoursMs))
        assertEquals(60_000L, computeScrubStepMs(7, twoHoursMs))
        assertEquals(60_000L, computeScrubStepMs(12, twoHoursMs))
        assertEquals(120_000L, computeScrubStepMs(13, twoHoursMs))
        assertEquals(120_000L, computeScrubStepMs(20, twoHoursMs))
        assertEquals(288_000L, computeScrubStepMs(21, twoHoursMs))

        // 3h movie hits 5-minute ceiling
        val threeHoursMs = 3L * 60L * 60L * 1000L
        assertEquals(300_000L, computeScrubStepMs(21, threeHoursMs))
        assertEquals(300_000L, computeScrubStepMs(35, threeHoursMs))

        // 5-minute video: duration/25 = 12,000 ms -> step caps at 12s
        val fiveMinMs = 5L * 60L * 1000L
        assertEquals(10_000L, computeScrubStepMs(1, fiveMinMs))
        assertEquals(12_000L, computeScrubStepMs(5, fiveMinMs))
        assertEquals(12_000L, computeScrubStepMs(25, fiveMinMs))

        // 20-minute episode: duration/25 = 48,000 ms -> step caps at 48s
        val twentyMinMs = 20L * 60L * 1000L
        assertEquals(10_000L, computeScrubStepMs(2, twentyMinMs))
        assertEquals(30_000L, computeScrubStepMs(4, twentyMinMs))
        assertEquals(48_000L, computeScrubStepMs(10, twentyMinMs))

        // Unknown / zero duration falls back safely to 10s
        assertEquals(10_000L, computeScrubStepMs(10, 0L))
        assertEquals(10_000L, computeScrubStepMs(10, -5_000L))
    }

    @Test
    fun `computeNextScrubPositionMs clamps within 0 and durationMs`() {
        val durationMs = 1_000_000L
        assertEquals(510_000L, computeNextScrubPositionMs(500_000L, durationMs, direction = 1, consecutiveSteps = 1))
        assertEquals(490_000L, computeNextScrubPositionMs(500_000L, durationMs, direction = -1, consecutiveSteps = 1))
        assertEquals(0L, computeNextScrubPositionMs(5_000L, durationMs, direction = -1, consecutiveSteps = 1))
        assertEquals(durationMs, computeNextScrubPositionMs(995_000L, durationMs, direction = 1, consecutiveSteps = 1))
        assertEquals(0L, computeNextScrubPositionMs(120_000L, 0L, direction = 1, consecutiveSteps = 3))
    }

    @Test
    fun `nextScrubStreak increments within window and resets on direction change or timeout`() {
        assertEquals(1, nextScrubStreak(previousDirection = 0, newDirection = 1, previousStreak = 0, elapsedSinceLastEventMs = 100L))
        assertEquals(2, nextScrubStreak(previousDirection = 1, newDirection = 1, previousStreak = 1, elapsedSinceLastEventMs = 120L))
        assertEquals(5, nextScrubStreak(previousDirection = -1, newDirection = -1, previousStreak = 4, elapsedSinceLastEventMs = 500L))
        assertEquals(1, nextScrubStreak(previousDirection = 1, newDirection = -1, previousStreak = 6, elapsedSinceLastEventMs = 80L))
        assertEquals(1, nextScrubStreak(previousDirection = 1, newDirection = 1, previousStreak = 6, elapsedSinceLastEventMs = 501L))
    }

    @Test
    fun `formatSignedDelta formats positive, negative, and near-zero deltas`() {
        assertEquals("", formatSignedDelta(0L))
        assertEquals("", formatSignedDelta(999L))
        assertEquals("", formatSignedDelta(-999L))
        assertEquals("+00:30", formatSignedDelta(30_000L))
        assertEquals("-01:20", formatSignedDelta(-80_000L))
        assertEquals("+1:05:00", formatSignedDelta(3_900_000L))
    }
}
