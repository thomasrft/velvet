package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LibraryState
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationEngineTest {

    @Test
    fun `buildTasteProfile weights watched items and selects recent anchor`() {
        val library = listOf(
            LibraryItem(
                id = "tt_watched",
                name = "Severance",
                type = "series",
                temp = true,
                state = LibraryState(
                    lastWatched = "2026-12-03T20:00:00Z",
                    timesWatched = 1,
                    timeOffset = 120_000L
                )
            ),
            LibraryItem(
                id = "tt_saved",
                name = "Dune",
                type = "movie",
                temp = false,
                mtime = "2026-12-01T10:00:00Z"
            ),
            LibraryItem(
                id = "tt_removed",
                name = "Removed Film",
                type = "movie",
                removed = true
            )
        )

        val metaById = mapOf(
            "tt_watched" to MetaDetail(
                id = "tt_watched",
                type = "series",
                name = "Severance",
                genres = listOf("Sci-Fi", "Thriller")
            ),
            "tt_saved" to MetaDetail(
                id = "tt_saved",
                type = "movie",
                name = "Dune",
                genres = listOf("Sci-Fi", "Adventure")
            ),
            "tt_removed" to MetaDetail(
                id = "tt_removed",
                type = "movie",
                name = "Removed Film",
                genres = listOf("Horror")
            )
        )

        val profile = RecommendationEngine.buildTasteProfile(library, metaById)

        assertEquals("Severance", profile.anchorTitle)
        assertEquals("Sci-Fi", profile.topGenres.first())
        assertTrue(profile.seenIds.contains("tt_watched"))
        assertTrue(profile.seenIds.contains("tt_saved"))
        assertFalse(profile.seenIds.contains("tt_removed"))
        assertFalse(profile.topGenres.contains("Horror"))
    }

    @Test
    fun `rankForUser excludes seen items, posterless entries, and prioritizes taste and recency`() {
        val profile = TasteProfile(
            topGenres = listOf("Sci-Fi", "Thriller"),
            anchorTitle = "Severance",
            anchorType = "series",
            seenIds = setOf("tt_seen")
        )

        val candidates = listOf(
            MetaPreview(
                id = "tt_seen",
                type = "series",
                name = "Already Seen",
                poster = "https://img/seen.jpg",
                genres = listOf("Sci-Fi"),
                imdbRating = "9.5"
            ),
            MetaPreview(
                id = "tt_no_poster",
                type = "movie",
                name = "No Poster",
                poster = null,
                genres = listOf("Sci-Fi"),
                imdbRating = "9.0"
            ),
            MetaPreview(
                id = "tt_comedy",
                type = "movie",
                name = "Random Comedy",
                poster = "https://img/comedy.jpg",
                genres = listOf("Comedy"),
                releaseInfo = "2020",
                imdbRating = "7.2"
            ),
            MetaPreview(
                id = "tt_best",
                type = "series",
                name = "Dark Matter",
                poster = "https://img/dm.jpg",
                genres = listOf("Sci-Fi", "Thriller"),
                releaseInfo = "2026",
                imdbRating = "8.4"
            )
        )

        val ranked = RecommendationEngine.rankForUser(
            candidates = candidates,
            profile = profile,
            currentYear = 2026
        )

        assertEquals(listOf("tt_best", "tt_comedy"), ranked.map { it.id })
    }

    @Test
    fun `localizeGenre translates key genres cleanly to French`() {
        assertEquals("Science-Fiction", RecommendationEngine.localizeGenre("Sci-Fi"))
        assertEquals("Comédie", RecommendationEngine.localizeGenre("Comedy"))
        assertEquals("Horreur", RecommendationEngine.localizeGenre("Horror"))
        assertEquals("Action", RecommendationEngine.localizeGenre("Action"))
    }
}
