package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.MetaPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetflixCsvImporterTest {

    @Test
    fun `parses quoted titles movies English and French series formats`() {
        val csv = """
            Title,Date
            "Stranger Things: Season 4: Chapter One: The Hellfire Club","12/06/24"
            "Arcane: Saison 1: Bienvenue dans le terrain de jeu","01/11/24"
            "The Queen's Gambit: Limited Series: Openings","03/04/24"
            "Oppenheimer","15/08/24"
            "Inception, Directors Cut","20/08/24"
        """.trimIndent()

        val grouped = NetflixCsvImporter.parseAndGroup(csv)
        assertEquals(5, grouped.size)

        val stranger = grouped[0]
        assertTrue(stranger.isSeries)
        assertEquals("Stranger Things", stranger.displayTitle)
        assertEquals(4, stranger.entries.single().season)
        assertEquals("Chapter One: The Hellfire Club", stranger.entries.single().episodeTitle)

        val arcane = grouped[1]
        assertTrue(arcane.isSeries)
        assertEquals("Arcane", arcane.displayTitle)
        assertEquals(1, arcane.entries.single().season)

        val gambit = grouped[2]
        assertTrue(gambit.isSeries)
        assertEquals("The Queen's Gambit", gambit.displayTitle)
        assertEquals(1, gambit.entries.single().season)

        val oppenheimer = grouped[3]
        assertFalse(oppenheimer.isSeries)
        assertEquals("Oppenheimer", oppenheimer.displayTitle)

        val inception = grouped[4]
        assertFalse(inception.isSeries)
        assertEquals("Inception, Directors Cut", inception.displayTitle)
    }

    @Test
    fun `groups multiple episodes under a single show key`() {
        val csv = """
            Title,Date
            "Dark: Season 1: Secrets","01/01/24"
            "Dark: Season 1: Lies","02/01/24"
            "Dark: Saison 2: Beginnings and Endings","03/01/24"
        """.trimIndent()

        val grouped = NetflixCsvImporter.parseAndGroup(csv)
        assertEquals(1, grouped.size)
        assertEquals("Dark", grouped.single().displayTitle)
        assertEquals(3, grouped.single().entries.size)
    }

    @Test
    fun `matches episodes by normalized title accent stripping and episode number hint`() {
        val episodes = listOf(
            EpisodeVideo(id = "tt1:1:1", title = "L'Éveil", season = 1, episode = 1),
            EpisodeVideo(id = "tt1:1:2", title = "Some Mysteries Are Better Left Unsolved", season = 1, episode = 2),
            EpisodeVideo(id = "tt1:1:3", title = "Chapter Three", season = 1, episode = 3)
        )

        val parsed = listOf(
            NetflixCsvImporter.parseEntry("Arcane: Saison 1: L'eveil")!!,
            NetflixCsvImporter.parseEntry("Arcane: Season 1: Episode 3")!!
        )

        val matched = NetflixCsvImporter.matchEpisodes(parsed, episodes)
        assertEquals(listOf("tt1:1:1", "tt1:1:3"), matched.map { it.id })
    }

    @Test
    fun `parses lowercase French episode markers and uppercase mini-serie case-insensitively`() {
        val grouped = NetflixCsvImporter.parseAndGroup(
            """
                Title,Date
                "Chernobyl: MINI-SÉRIE: Vichnaya Pamyat","01/05/24"
                "Dark: saison 2: épisode 3","02/05/24"
            """.trimIndent()
        )
        assertEquals(2, grouped.size)
        assertEquals("Chernobyl", grouped[0].displayTitle)
        assertEquals(1, grouped[0].entries.single().season)
        assertEquals("Vichnaya Pamyat", grouped[0].entries.single().episodeTitle)

        assertEquals("Dark", grouped[1].displayTitle)
        assertEquals(2, grouped[1].entries.single().season)
        assertEquals(3, grouped[1].entries.single().episodeNumberHint)
    }

    @Test
    fun `matchEpisodes avoids substring false positives and season mismatches`() {
        val episodes = listOf(
            EpisodeVideo(id = "tt1:1:1", title = "Épisode 1", season = 1, episode = 1),
            EpisodeVideo(id = "tt1:1:10", title = "Fin", season = 1, episode = 10)
        )
        val parsed = listOf(
            NetflixCsvImporter.parseEntry("Show: Season 2: Épisode 1")!!,
            NetflixCsvImporter.parseEntry("Show: Season 1: Episode 1: Pilot")!!
        )
        val matchedWrongSeason = NetflixCsvImporter.matchEpisodes(listOf(parsed[0]), episodes)
        assertTrue(matchedWrongSeason.isEmpty())

        // "Episode 1: Pilot" with hint=1 must match ep 1, whereas plain phrase check must not let ep 1 match ep 10
        val matchedRightSeason = NetflixCsvImporter.matchEpisodes(listOf(parsed[1]), episodes)
        assertEquals(listOf("tt1:1:1"), matchedRightSeason.map { it.id })

        val phraseOnly = listOf(
            NetflixCsvImporter.parseEntry("Show: Season 1: Épisode 10")!!
        )
        val ep1Only = listOf(EpisodeVideo(id = "tt1:1:1", title = "Épisode 1", season = 1, episode = 1))
        assertTrue(NetflixCsvImporter.matchEpisodes(phraseOnly, ep1Only).isEmpty())
    }

    @Test
    fun `findBestTitleMatch strips articles and rejects unrelated candidates`() {
        val candidates = listOf(
            MetaPreview(id = "tt1", type = "movie", name = "Other Movie"),
            MetaPreview(id = "tt2", type = "movie", name = "The Matrix"),
            MetaPreview(id = "tt3", type = "movie", name = "Le Fabuleux Destin d'Amélie Poulain")
        )
        assertEquals("tt2", NetflixCsvImporter.findBestTitleMatch("Matrix", candidates)?.id)
        assertEquals(
            "tt3",
            NetflixCsvImporter.findBestTitleMatch("Le Fabuleux Destin d'Amelie Poulain", candidates)?.id
        )
        assertNull(NetflixCsvImporter.findBestTitleMatch("Completely Different Film", candidates))
    }
}
