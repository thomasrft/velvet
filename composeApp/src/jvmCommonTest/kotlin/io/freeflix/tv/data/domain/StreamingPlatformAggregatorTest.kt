package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StreamingPlatformAggregatorTest {

    private fun preview(
        id: String,
        type: String = "movie",
        name: String = "Title $id",
        poster: String? = "https://example.com/$id.jpg"
    ) = MetaPreview(
        id = id,
        type = type,
        name = name,
        poster = poster
    )

    @Test
    fun `interleaves platforms and merges duplicate titles with combined badges`() {
        val moviesByPlatform = mapOf(
            StreamingPlatform.NETFLIX to listOf(
                preview("tt1", name = "Shared Hit"),
                preview("tt2", name = "Netflix Only")
            ),
            StreamingPlatform.DISNEY_PLUS to listOf(
                preview("tt3", name = "Disney Hit")
            ),
            StreamingPlatform.PRIME_VIDEO to listOf(
                preview("tt1", name = "Shared Hit")
            )
        )
        val seriesByPlatform = mapOf(
            StreamingPlatform.NETFLIX to listOf(
                preview("tt10", type = "series", name = "Netflix Show")
            ),
            StreamingPlatform.APPLE_TV to listOf(
                preview("tt11", type = "series", name = "Apple Show")
            ),
            StreamingPlatform.MAX to listOf(
                preview("tt12", type = "series", name = "Max Show")
            )
        )

        val condensed = StreamingPlatformAggregator.buildCondensedTrending(
            moviesByPlatform = moviesByPlatform,
            seriesByPlatform = seriesByPlatform,
            maxItems = 10
        )

        val ids = condensed.items.map { it.id }
        assertEquals(listOf("tt1", "tt10", "tt3", "tt11", "tt12", "tt2"), ids)
        assertEquals("Netflix · Prime", condensed.platformBadgesById["tt1"])
        assertEquals("Disney+", condensed.platformBadgesById["tt3"])
        assertEquals("Apple TV+", condensed.platformBadgesById["tt11"])
        assertEquals("Max", condensed.platformBadgesById["tt12"])
    }

    @Test
    fun `prefers item with valid poster when merging duplicates and honors maxItems`() {
        val condensed = StreamingPlatformAggregator.buildCondensedTrending(
            moviesByPlatform = mapOf(
                StreamingPlatform.NETFLIX to listOf(
                    preview("tt1", poster = null),
                    preview("tt2"),
                    preview("tt3")
                ),
                StreamingPlatform.PRIME_VIDEO to listOf(
                    preview("tt1", poster = "https://example.com/better.jpg"),
                    preview("tt4")
                )
            ),
            seriesByPlatform = emptyMap(),
            maxItems = 2
        )

        assertEquals(2, condensed.items.size)
        assertEquals("tt1", condensed.items[0].id)
        assertEquals("https://example.com/better.jpg", condensed.items[0].bestPosterUrl)
        assertTrue(condensed.items[1].id == "tt4" || condensed.items[1].id == "tt2")
    }

    @Test
    fun `lookup by catalogId resolves all five supported platforms`() {
        assertEquals(StreamingPlatform.NETFLIX, StreamingPlatform.fromCatalogId("nfx"))
        assertEquals(StreamingPlatform.DISNEY_PLUS, StreamingPlatform.fromCatalogId("dnp"))
        assertEquals(StreamingPlatform.PRIME_VIDEO, StreamingPlatform.fromCatalogId("amp"))
        assertEquals(StreamingPlatform.APPLE_TV, StreamingPlatform.fromCatalogId("atp"))
        assertEquals(StreamingPlatform.MAX, StreamingPlatform.fromCatalogId("hbm"))
    }
}
