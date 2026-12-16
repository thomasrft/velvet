package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.MetaPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedCatalogBuilderTest {

    private fun preview(id: String, name: String = "Title $id", backdrop: String? = "https://img/$id.jpg"): MetaPreview =
        MetaPreview(
            id = id,
            type = "movie",
            name = name,
            poster = "https://poster/$id.jpg",
            background = backdrop
        )

    @Test
    fun `pickHomeGenres combines up to 2 taste genres with daily rotation without duplicates`() {
        val day10 = HomeFeedCatalogBuilder.pickHomeGenres(
            tasteGenres = listOf("Sci-Fi", "Thriller", "Action"),
            dayOfYear = 10,
            count = 3
        )
        assertEquals(3, day10.size)
        assertEquals(listOf("Sci-Fi", "Thriller"), day10.take(2))
        assertEquals(3, day10.distinct().size)

        val emptyTasteDay1 = HomeFeedCatalogBuilder.pickHomeGenres(emptyList(), dayOfYear = 1, count = 3)
        val emptyTasteDay2 = HomeFeedCatalogBuilder.pickHomeGenres(emptyList(), dayOfYear = 2, count = 3)
        assertEquals(3, emptyTasteDay1.size)
        assertEquals(3, emptyTasteDay2.size)
        assertTrue(emptyTasteDay1 != emptyTasteDay2)
    }

    @Test
    fun `pickSpotlightPlatforms rotates platforms deterministically by day`() {
        val all = StreamingPlatform.entries
        val d0 = HomeFeedCatalogBuilder.pickSpotlightPlatforms(all, dayOfYear = 0, count = 2)
        val d1 = HomeFeedCatalogBuilder.pickSpotlightPlatforms(all, dayOfYear = 1, count = 2)
        assertEquals(listOf(all[0], all[1]), d0)
        assertEquals(listOf(all[1], all[2]), d1)
    }

    @Test
    fun `deduplicateRows removes repeats across rows while preserving Top 10 and backfilling sparse rows`() {
        val shared = (1..5).map { preview("shared_$it") }
        val uniqueForSecond = (1..8).map { preview("u2_$it") }
        val sparseThird = listOf(preview("shared_1"), preview("shared_2"), preview("u3_1"))

        val rows = listOf(
            HomeRowDraft(
                key = "top10_movies",
                title = "Top 10",
                items = shared + (6..12).map { preview("t_$it") },
                style = HomeRowStyle.TOP_TEN,
                preserveOrder = true
            ),
            HomeRowDraft(
                key = "genre_1",
                title = "Genre 1",
                items = shared + uniqueForSecond,
                style = HomeRowStyle.POSTER
            ),
            HomeRowDraft(
                key = "genre_2",
                title = "Genre 2",
                items = sparseThird,
                style = HomeRowStyle.POSTER
            )
        )

        val deduped = HomeFeedCatalogBuilder.deduplicateRows(rows, maxItemsPerRow = 20, minItemsBeforeBackfill = 6)
        assertEquals(10, deduped[0].items.size)
        assertEquals("shared_1", deduped[0].items.first().id)

        // Second row had 8 unique items (>= 6), so all shared items are stripped
        assertEquals(uniqueForSecond.map { it.id }, deduped[1].items.map { it.id })

        // Third row only had 1 unique item, so it backfills from its remaining original items
        assertEquals(3, deduped[2].items.size)
        assertEquals("u3_1", deduped[2].items.first().id)
    }

    @Test
    fun `pickFeaturedHero rotates among top candidates with backdrops`() {
        val candidates = (1..5).map { preview("h_$it") }
        val rows = listOf(
            HomeRowDraft(key = "for_you", title = "For you", items = candidates),
            HomeRowDraft(key = "other", title = "Other", items = listOf(preview("o_1")))
        )
        val heroDay0 = HomeFeedCatalogBuilder.pickFeaturedHero(rows, dayOfYear = 0)
        val heroDay1 = HomeFeedCatalogBuilder.pickFeaturedHero(rows, dayOfYear = 1)
        assertNotNull(heroDay0)
        assertEquals("h_1", heroDay0?.id)
        assertEquals("h_2", heroDay1?.id)
    }
}
