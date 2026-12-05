package io.freeflix.tv.data.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KidsContentFilterTest {

    @Test
    fun `allows family and kid-friendly animated titles`() {
        assertTrue(
            KidsContentFilter.isKidSafe(
                name = "Toy Story 5",
                type = "movie",
                genres = listOf("Animation", "Adventure", "Comedy")
            )
        )
        assertTrue(
            KidsContentFilter.isKidSafe(
                name = "The Grinch",
                type = "movie",
                genres = listOf("Animation", "Comedy", "Family")
            )
        )
        assertTrue(
            KidsContentFilter.isKidSafe(
                name = "Klaus",
                type = "movie",
                genres = listOf("Animation", "Adventure", "Comedy")
            )
        )
        assertTrue(
            KidsContentFilter.isKidSafe(
                name = "SpongeBob SquarePants",
                type = "series",
                genres = listOf("Animation", "Comedy", "Family")
            )
        )
        assertTrue(
            KidsContentFilter.isKidSafe(
                name = "Home Alone",
                type = "movie",
                genres = listOf("Comedy", "Family")
            )
        )
        assertTrue(
            KidsContentFilter.isKidSafe(
                name = "Percy Jackson and the Olympians",
                type = "series",
                genres = listOf("Action", "Adventure", "Family")
            )
        )
    }

    @Test
    fun `blocks adult cartoons, anime, horror, crime, thriller, and empty genres`() {
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "South Park",
                type = "series",
                genres = listOf("Animation", "Comedy")
            )
        )
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "Rick and Morty",
                type = "series",
                genres = listOf("Animation", "Adventure", "Comedy")
            )
        )
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "Attack on Titan",
                type = "series",
                genres = listOf("Animation", "Action", "Adventure")
            )
        )
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "Cyberpunk: Edgerunners",
                type = "series",
                genres = listOf("Animation", "Action", "Adventure")
            )
        )
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "Fool Night",
                type = "series",
                genres = listOf("Animation", "Sci-Fi", "Thriller")
            )
        )
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "Saw",
                type = "movie",
                genres = listOf("Horror", "Mystery", "Thriller")
            )
        )
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "Breaking Bad",
                type = "series",
                genres = listOf("Crime", "Drama", "Thriller")
            )
        )
        assertFalse(
            KidsContentFilter.isKidSafe(
                name = "Unknown Title",
                type = "movie",
                genres = emptyList()
            )
        )
    }
}
