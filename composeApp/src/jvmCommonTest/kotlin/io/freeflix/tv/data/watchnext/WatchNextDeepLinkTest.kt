package io.freeflix.tv.data.watchnext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WatchNextDeepLinkTest {

    @Test
    fun `round trips movie deep link with accents and query-heavy artwork URLs`() {
        val uri = WatchNextDeepLink.buildUri(
            profileId = "primary",
            type = "movie",
            itemId = "tt15239678",
            title = "Dune : Deuxième Partie",
            resumeOffsetMs = 1_845_000L,
            posterUrl = "https://images.example.com/poster.jpg?w=500&fit=crop",
            backdropUrl = "https://images.example.com/bg.jpg?size=original&lang=fr"
        )

        val parsed = WatchNextDeepLink.parse(uri)
        assertNotNull(parsed)
        assertEquals("primary", parsed!!.profileId)
        assertEquals("movie", parsed.type)
        assertEquals("tt15239678", parsed.itemId)
        assertEquals("Dune : Deuxième Partie", parsed.title)
        assertNull(parsed.videoId)
        assertEquals(0, parsed.season)
        assertEquals(0, parsed.episode)
        assertEquals(1_845_000L, parsed.resumeOffsetMs)
        assertEquals("https://images.example.com/poster.jpg?w=500&fit=crop", parsed.posterUrl)
        assertEquals("https://images.example.com/bg.jpg?size=original&lang=fr", parsed.backdropUrl)
    }

    @Test
    fun `round trips series deep link with colons in videoId`() {
        val uri = WatchNextDeepLink.buildUri(
            profileId = "profile_2",
            type = "series",
            itemId = "tt0903747",
            title = "Breaking Bad",
            videoId = "tt0903747:3:10",
            season = 3,
            episode = 10,
            resumeOffsetMs = 910_000L
        )

        val parsed = WatchNextDeepLink.parse(uri)
        assertNotNull(parsed)
        assertEquals("profile_2", parsed!!.profileId)
        assertEquals("series", parsed.type)
        assertEquals("tt0903747", parsed.itemId)
        assertEquals("tt0903747:3:10", parsed.videoId)
        assertEquals(3, parsed.season)
        assertEquals(10, parsed.episode)
        assertEquals(910_000L, parsed.resumeOffsetMs)
    }

    @Test
    fun `rejects invalid schemes, hosts, missing ids, and unknown types`() {
        assertNull(WatchNextDeepLink.parse(null))
        assertNull(WatchNextDeepLink.parse(""))
        assertNull(WatchNextDeepLink.parse("https://watch?type=movie&id=tt123"))
        assertNull(WatchNextDeepLink.parse("velvet://detail?type=movie&id=tt123"))
        assertNull(WatchNextDeepLink.parse("velvet://watch?type=movie"))
        assertNull(WatchNextDeepLink.parse("velvet://watch?type=podcast&id=tt123"))
    }

    @Test
    fun `strips non-http artwork urls from deep link`() {
        val parsed = WatchNextDeepLink.parse(
            "velvet://watch?type=movie&id=tt123&poster=file%3A%2F%2F%2Fetc%2Fpasswd&backdrop=content%3A%2F%2Fmedia%2F1"
        )
        assertNotNull(parsed)
        assertNull(parsed!!.posterUrl)
        assertNull(parsed.backdropUrl)
    }
}
