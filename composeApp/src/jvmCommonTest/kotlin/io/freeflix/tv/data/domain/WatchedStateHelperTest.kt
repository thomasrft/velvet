package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LibraryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchedStateHelperTest {

    private val refNowMs = 1_800_000_000_000L // 2027-01-15 UTC approx

    @Test
    fun `isReleased handles past future date-only and null release strings`() {
        val pastIso = EpisodeVideo(id = "s:1:1", season = 1, episode = 1, released = "2020-05-01T00:00:00.000Z")
        val futureIso = EpisodeVideo(id = "s:1:2", season = 1, episode = 2, released = "2030-05-01T00:00:00.000Z")
        val pastDateOnly = EpisodeVideo(id = "s:1:3", season = 1, episode = 3, released = "2024-01-10")
        val futureDateOnly = EpisodeVideo(id = "s:1:4", season = 1, episode = 4, released = "2030-01-10")
        val missing = EpisodeVideo(id = "s:1:5", season = 1, episode = 5, released = null)
        val invalid = EpisodeVideo(id = "s:1:6", season = 1, episode = 6, released = "TBA")

        assertTrue(WatchedStateHelper.isReleased(pastIso, refNowMs))
        assertFalse(WatchedStateHelper.isReleased(futureIso, refNowMs))
        assertTrue(WatchedStateHelper.isReleased(pastDateOnly, refNowMs))
        assertFalse(WatchedStateHelper.isReleased(futureDateOnly, refNowMs))
        assertTrue(WatchedStateHelper.isReleased(missing, refNowMs))
        assertTrue(WatchedStateHelper.isReleased(invalid, refNowMs))
    }

    @Test
    fun `findNextReleasedEpisode skips unreleased episodes and crosses season boundaries`() {
        val episodes = listOf(
            EpisodeVideo(id = "tt:1:1", season = 1, episode = 1, released = "2024-01-01T00:00:00Z"),
            EpisodeVideo(id = "tt:1:2", season = 1, episode = 2, released = "2030-01-08T00:00:00Z"),
            EpisodeVideo(id = "tt:2:1", season = 2, episode = 1, released = "2024-02-01T00:00:00Z"),
            EpisodeVideo(id = "tt:2:2", season = 2, episode = 2, released = "2030-02-08T00:00:00Z")
        )

        val nextAfterS1E1 = WatchedStateHelper.findNextReleasedEpisode(episodes, "tt:1:1", refNowMs)
        assertEquals("tt:2:1", nextAfterS1E1?.id)

        val nextAfterS2E1 = WatchedStateHelper.findNextReleasedEpisode(episodes, "tt:2:1", refNowMs)
        assertNull(nextAfterS2E1)
    }

    @Test
    fun `resolveResumeEpisode picks in-progress, queued next, or first unwatched released episode`() {
        val ep1 = EpisodeVideo(id = "tt:1:1", season = 1, episode = 1, released = "2024-01-01")
        val ep2 = EpisodeVideo(id = "tt:1:2", season = 1, episode = 2, released = "2024-01-08")
        val ep3 = EpisodeVideo(id = "tt:1:3", season = 1, episode = 3, released = "2024-01-15")
        val ep4 = EpisodeVideo(id = "tt:1:4", season = 1, episode = 4, released = "2030-01-22")
        val list = listOf(ep1, ep2, ep3, ep4)

        val inProgressLib = LibraryItem(
            id = "tt",
            type = "series",
            state = LibraryState(videoId = "tt:1:2", timeOffset = 420_000L, season = 1, episode = 2)
        )
        assertEquals("tt:1:2", WatchedStateHelper.resolveResumeEpisode(list, inProgressLib, setOf("tt:1:1"), refNowMs)?.id)

        val completedSavedLib = LibraryItem(
            id = "tt",
            type = "series",
            state = LibraryState(videoId = "tt:1:2", timeOffset = 0L, season = 1, episode = 2)
        )
        assertEquals(
            "tt:1:3",
            WatchedStateHelper.resolveResumeEpisode(list, completedSavedLib, setOf("tt:1:1", "tt:1:2"), refNowMs)?.id
        )

        assertEquals(
            "tt:1:3",
            WatchedStateHelper.resolveResumeEpisode(list, null, setOf("tt:1:1", "tt:1:2"), refNowMs)?.id
        )
    }

    @Test
    fun `isContinueWatchingEligible and isQueuedNextEpisode handle in-progress, queued next, caught-up, and movies`() {
        val inProgressMovie = LibraryItem(
            id = "m1",
            type = "movie",
            state = LibraryState(timeOffset = 300_000L, duration = 6_000_000L)
        )
        assertTrue(WatchedStateHelper.isContinueWatchingEligible(inProgressMovie))
        assertFalse(WatchedStateHelper.isQueuedNextEpisode(inProgressMovie))

        val shortMovie = LibraryItem(
            id = "m2",
            type = "movie",
            state = LibraryState(timeOffset = 10_000L, duration = 6_000_000L)
        )
        assertFalse(WatchedStateHelper.isContinueWatchingEligible(shortMovie))

        val completedMovie = LibraryItem(
            id = "m3",
            type = "movie",
            state = LibraryState(timeOffset = 0L, duration = 0L, flaggedWatched = 1)
        )
        assertFalse(WatchedStateHelper.isContinueWatchingEligible(completedMovie))

        val queuedNextSeries = LibraryItem(
            id = "s1",
            type = "series",
            state = LibraryState(
                lastWatched = "2026-12-01T20:00:00.000Z",
                timeOffset = 0L,
                duration = 0L,
                flaggedWatched = 0,
                videoId = "s1:2:4",
                season = 2,
                episode = 4
            )
        )
        assertTrue(WatchedStateHelper.isQueuedNextEpisode(queuedNextSeries))
        assertTrue(WatchedStateHelper.isContinueWatchingEligible(queuedNextSeries))

        val caughtUpSeries = queuedNextSeries.copy(
            state = queuedNextSeries.state.copy(flaggedWatched = 1)
        )
        assertFalse(WatchedStateHelper.isQueuedNextEpisode(caughtUpSeries))
        assertFalse(WatchedStateHelper.isContinueWatchingEligible(caughtUpSeries))
    }
}
