package io.freeflix.tv.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CastEnricherTest {

    @Test
    fun `parses TVMaze cast entries with deduplication and portrait fallback`() {
        val raw = """
            [
              {
                "person": {
                  "name": "Bryan Cranston",
                  "image": {
                    "medium": "https://static.tvmaze.com/uploads/images/medium_portrait/195/488839.jpg",
                    "original": "https://static.tvmaze.com/uploads/images/original_untouched/195/488839.jpg"
                  }
                },
                "character": { "name": "Walter White" }
              },
              {
                "person": {
                  "name": "Bryan Cranston",
                  "image": { "medium": "https://static.tvmaze.com/other.jpg" }
                },
                "character": { "name": "Heisenberg" }
              },
              {
                "person": {
                  "name": "Aaron Paul",
                  "image": { "original": "https://static.tvmaze.com/aaron-orig.jpg" }
                },
                "character": { "name": "Jesse Pinkman" }
              }
            ]
        """.trimIndent()

        val cast = CastEnricher.parseTvMazeCastJson(raw)
        assertEquals(2, cast.size)
        assertEquals("Bryan Cranston", cast[0].name)
        assertEquals("Walter White", cast[0].character)
        assertEquals(
            "https://static.tvmaze.com/uploads/images/medium_portrait/195/488839.jpg",
            cast[0].photoUrl
        )
        assertEquals("Aaron Paul", cast[1].name)
        assertEquals("Jesse Pinkman", cast[1].character)
        assertEquals("https://static.tvmaze.com/aaron-orig.jpg", cast[1].photoUrl)
    }

    @Test
    fun `parses Wikipedia summary thumbnail and ignores disambiguation pages`() {
        val standard = """
            {
              "type": "standard",
              "thumbnail": { "source": "https://upload.wikimedia.org/keanu.jpg" }
            }
        """.trimIndent()
        assertEquals(
            "https://upload.wikimedia.org/keanu.jpg",
            CastEnricher.parseWikipediaThumbnailJson(standard)
        )

        val disambig = """
            {
              "type": "disambiguation",
              "thumbnail": { "source": "https://upload.wikimedia.org/disambig.jpg" }
            }
        """.trimIndent()
        assertNull(CastEnricher.parseWikipediaThumbnailJson(disambig))
    }
}
