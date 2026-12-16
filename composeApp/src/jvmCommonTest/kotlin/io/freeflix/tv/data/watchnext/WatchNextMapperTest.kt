package io.freeflix.tv.data.watchnext

import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LibraryState
import io.freeflix.tv.data.model.StreamFetchResult
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchNextMapperTest {

    @Test
    fun `fromLibraryItems filters short or completed items, sorts newest first, and caps at 10`() {
        val items = buildList {
            // Too short (< 15s) -> excluded
            add(
                LibraryItem(
                    id = "tt_short",
                    name = "Trop court",
                    type = "movie",
                    state = LibraryState(timeOffset = 10_000L, duration = 6_000_000L)
                )
            )
            // Already completed (>= 94%) -> excluded
            add(
                LibraryItem(
                    id = "tt_done",
                    name = "Déjà fini",
                    type = "movie",
                    state = LibraryState(timeOffset = 950_000L, duration = 1_000_000L)
                )
            )
            // Removed -> excluded
            add(
                LibraryItem(
                    id = "tt_removed",
                    name = "Supprimé",
                    type = "movie",
                    removed = true,
                    state = LibraryState(timeOffset = 200_000L, duration = 1_000_000L)
                )
            )
            // 12 valid items with ascending timestamps
            for (i in 1..12) {
                val day = i.toString().padStart(2, '0')
                add(
                    LibraryItem(
                        id = "tt_$i",
                        name = "Film $i",
                        type = if (i % 2 == 0) "series" else "movie",
                        poster = "https://img/$i/poster.jpg",
                        background = if (i == 12) null else "https://img/$i/bg.jpg",
                        state = LibraryState(
                            lastWatched = "2026-11-${day}T12:00:00.000Z",
                            timeOffset = 120_000L,
                            duration = 3_600_000L,
                            videoId = if (i % 2 == 0) "tt_$i:1:3" else null,
                            season = if (i % 2 == 0) 1 else 0,
                            episode = if (i % 2 == 0) 3 else 0
                        )
                    )
                )
            }
        }

        val entries = WatchNextMapper.fromLibraryItems(DefaultProfiles.PRIMARY, items, nowMs = 999_999L)
        assertEquals(10, entries.size)
        // Newest (tt_12) must be first, falling back to poster when background is null
        assertEquals("tt_12", entries.first().itemId)
        assertFalse(entries.first().isBackdropArtwork)
        assertEquals("https://img/12/poster.jpg", entries.first().artworkUrl)
        assertEquals("S1 · E3 — Reprendre sur Velvet", entries.first().description)

        // Second item (tt_11) has backdrop 16:9
        assertEquals("tt_11", entries[1].itemId)
        assertTrue(entries[1].isBackdropArtwork)
        assertEquals("https://img/11/bg.jpg", entries[1].artworkUrl)

        val parsed = WatchNextDeepLink.parse(entries.first().deepLinkUri)
        assertNotNull(parsed)
        assertEquals("primary", parsed!!.profileId)
        assertEquals("tt_12", parsed.itemId)
        assertEquals(120_000L, parsed.resumeOffsetMs)
    }

    @Test
    fun `fromPlaybackProgress ignores under 15s and upserts continue for active playback`() {
        val target = ResolvedPlaybackTarget(
            itemId = "tt1234",
            type = "movie",
            title = "Inception",
            subtitle = null,
            posterUrl = "https://img/poster.jpg",
            backdropUrl = "https://img/bg.jpg",
            videoId = "tt1234",
            season = 0,
            episode = 0,
            resumeOffsetMs = 0L,
            streams = StreamFetchResult(options = emptyList(), skippedP2pCount = 0),
            subtitles = emptyList(),
            episodes = emptyList()
        )

        val ignored = WatchNextMapper.fromPlaybackProgress(
            profile = DefaultProfiles.PRIMARY,
            target = target,
            positionMs = 12_000L,
            durationMs = 8_000_000L,
            nowMs = 5_000L
        )
        assertTrue(ignored is WatchNextProgressAction.Ignore)

        val active = WatchNextMapper.fromPlaybackProgress(
            profile = DefaultProfiles.PRIMARY,
            target = target,
            positionMs = 1_200_000L,
            durationMs = 8_000_000L,
            nowMs = 6_000L
        )
        assertTrue(active is WatchNextProgressAction.Upsert)
        val entry = (active as WatchNextProgressAction.Upsert).entry
        assertEquals(WatchNextKind.CONTINUE, entry.kind)
        assertEquals(1_200_000L, entry.playbackPositionMs)
        assertEquals(8_000_000L, entry.durationMs)
        assertEquals(1_200_000L, WatchNextDeepLink.parse(entry.deepLinkUri)?.resumeOffsetMs)
    }

    @Test
    fun `fromPlaybackProgress removes completed movie and promotes completed series episode to next`() {
        val movieTarget = ResolvedPlaybackTarget(
            itemId = "tt_mov",
            type = "movie",
            title = "Interstellar",
            subtitle = null,
            posterUrl = null,
            backdropUrl = null,
            videoId = "tt_mov",
            season = 0,
            episode = 0,
            resumeOffsetMs = 0L,
            streams = StreamFetchResult(options = emptyList(), skippedP2pCount = 0),
            subtitles = emptyList(),
            episodes = emptyList()
        )

        val movieCompleted = WatchNextMapper.fromPlaybackProgress(
            profile = DefaultProfiles.PRIMARY,
            target = movieTarget,
            positionMs = 950_000L,
            durationMs = 1_000_000L
        )
        assertTrue(movieCompleted is WatchNextProgressAction.Remove)

        val ep1 = EpisodeVideo(id = "tt_ser:1:1", title = "Pilote", season = 1, episode = 1)
        val ep2 = EpisodeVideo(id = "tt_ser:1:2", title = "L'envol", season = 1, episode = 2)
        val seriesTarget = movieTarget.copy(
            itemId = "tt_ser",
            type = "series",
            title = "Severance",
            videoId = ep1.id,
            season = 1,
            episode = 1,
            episodes = listOf(ep1, ep2)
        )

        val promoted = WatchNextMapper.fromPlaybackProgress(
            profile = DefaultProfiles.SECOND,
            target = seriesTarget,
            positionMs = 930_000L,
            durationMs = 1_000_000L
        )
        assertTrue(promoted is WatchNextProgressAction.Upsert)
        val nextEntry = (promoted as WatchNextProgressAction.Upsert).entry
        assertEquals(WatchNextKind.NEXT_EPISODE, nextEntry.kind)
        assertEquals(1, nextEntry.season)
        assertEquals(2, nextEntry.episode)
        assertEquals("L'envol", nextEntry.episodeTitle)
        assertEquals(0L, nextEntry.playbackPositionMs)
        val deepLink = WatchNextDeepLink.parse(nextEntry.deepLinkUri)!!
        assertEquals("profile_2", deepLink.profileId)
        assertEquals("tt_ser:1:2", deepLink.videoId)
        assertEquals(2, deepLink.episode)

        val finalCompleted = WatchNextMapper.fromPlaybackProgress(
            profile = DefaultProfiles.SECOND,
            target = seriesTarget.copy(videoId = ep2.id, season = 1, episode = 2),
            positionMs = 930_000L,
            durationMs = 1_000_000L
        )
        assertTrue(finalCompleted is WatchNextProgressAction.Remove)
    }

    @Test
    fun `fromLibraryItems emits NEXT_EPISODE for queued series and ignores caught-up or unreleased next`() {
        val queued = LibraryItem(
            id = "tt_queued",
            name = "The Bear",
            type = "series",
            background = "https://img/bear/bg.jpg",
            state = LibraryState(
                lastWatched = "2026-12-01T21:00:00.000Z",
                timeOffset = 0L,
                duration = 0L,
                flaggedWatched = 0,
                videoId = "tt_queued:2:3",
                season = 2,
                episode = 3
            )
        )
        val caughtUp = queued.copy(
            id = "tt_done_series",
            name = "Dark",
            state = queued.state.copy(flaggedWatched = 1)
        )

        val entries = WatchNextMapper.fromLibraryItems(DefaultProfiles.PRIMARY, listOf(queued, caughtUp))
        assertEquals(1, entries.size)
        val entry = entries.first()
        assertEquals("tt_queued", entry.itemId)
        assertEquals(WatchNextKind.NEXT_EPISODE, entry.kind)
        assertEquals(0L, entry.playbackPositionMs)
        assertEquals("Épisode suivant · S2 · E3", entry.description)

        val ep1 = EpisodeVideo(id = "tt_rel:1:1", title = "Ep 1", season = 1, episode = 1, released = "2025-01-01T00:00:00Z")
        val epFuture = EpisodeVideo(id = "tt_rel:1:2", title = "Ep 2", season = 1, episode = 2, released = "2035-01-08T00:00:00Z")
        val target = ResolvedPlaybackTarget(
            itemId = "tt_rel",
            type = "series",
            title = "Future Show",
            subtitle = "S1 · E1",
            posterUrl = null,
            backdropUrl = null,
            videoId = ep1.id,
            season = 1,
            episode = 1,
            resumeOffsetMs = 0L,
            streams = StreamFetchResult(options = emptyList(), skippedP2pCount = 0),
            subtitles = emptyList(),
            episodes = listOf(ep1, epFuture)
        )
        val action = WatchNextMapper.fromPlaybackProgress(
            profile = DefaultProfiles.PRIMARY,
            target = target,
            positionMs = 950_000L,
            durationMs = 1_000_000L,
            nowMs = 1_767_225_600_000L // 2026-01-01 UTC
        )
        assertTrue(action is WatchNextProgressAction.Remove)
    }
}
