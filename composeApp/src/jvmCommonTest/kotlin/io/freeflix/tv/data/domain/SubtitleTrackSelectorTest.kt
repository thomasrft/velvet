package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.AddonClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleTrackSelectorTest {

    @Test
    fun `prefers embedded full french over external full french and embedded forced`() {
        val candidates = listOf(
            SubtitleTrackCandidate(
                index = 0,
                language = "fr",
                label = "Français · OpenSubtitles v3",
                mimeType = "application/x-subrip",
                isEmbedded = false,
                isForced = false,
                isDefault = false,
                isSdh = false
            ),
            SubtitleTrackCandidate(
                index = 1,
                language = "fra",
                label = "Français (Forcé)",
                mimeType = "application/x-subrip",
                isEmbedded = true,
                isForced = true,
                isDefault = true,
                isSdh = false
            ),
            SubtitleTrackCandidate(
                index = 2,
                language = "fre",
                label = "Français · Intégré",
                mimeType = "application/x-subrip",
                isEmbedded = true,
                isForced = false,
                isDefault = false,
                isSdh = false
            )
        )

        val picked = SubtitleTrackSelector.pickBestFrenchTrack(candidates)
        assertNotNull(picked)
        assertEquals(2, picked!!.first)
    }

    @Test
    fun `prefers external full french over embedded forced french when no embedded full exists`() {
        val candidates = listOf(
            SubtitleTrackCandidate(
                index = 0,
                language = "fr",
                label = "French Forced",
                mimeType = "text/vtt",
                isEmbedded = true,
                isForced = true,
                isDefault = true,
                isSdh = false
            ),
            SubtitleTrackCandidate(
                index = 1,
                language = "fr",
                label = "Français · OpenSubtitles",
                mimeType = "application/x-subrip",
                isEmbedded = false,
                isForced = false,
                isDefault = false,
                isSdh = false
            )
        )

        val picked = SubtitleTrackSelector.pickBestFrenchTrack(candidates)
        assertNotNull(picked)
        assertEquals(1, picked!!.first)
    }

    @Test
    fun `prefers embedded text over embedded pgs and clean over sdh`() {
        val candidates = listOf(
            SubtitleTrackCandidate(
                index = 0,
                language = "fre",
                label = "Français · Intégré · PGS",
                mimeType = "application/pgs",
                isEmbedded = true,
                isForced = false,
                isDefault = false,
                isSdh = false
            ),
            SubtitleTrackCandidate(
                index = 1,
                language = "fre",
                label = "Français · Intégré · SDH",
                mimeType = "text/x-ssa",
                isEmbedded = true,
                isForced = false,
                isDefault = false,
                isSdh = true
            ),
            SubtitleTrackCandidate(
                index = 2,
                language = "fre",
                label = "Français · Intégré",
                mimeType = "application/x-subrip",
                isEmbedded = true,
                isForced = false,
                isDefault = false,
                isSdh = false
            )
        )

        val picked = SubtitleTrackSelector.pickBestFrenchTrack(candidates)
        assertNotNull(picked)
        assertEquals(2, picked!!.first)

        // When only PGS vs SDH text exist, SDH text (2000+1000+150=3150) beats PGS clean (2000+1000+100=3100)
        val pickedWithoutCleanText = SubtitleTrackSelector.pickBestFrenchTrack(candidates.take(2))
        assertNotNull(pickedWithoutCleanText)
        assertEquals(1, pickedWithoutCleanText!!.first)

        assertFalse(SubtitleTrackSelector.isTextBasedSubtitle("application/pgs"))
        assertFalse(SubtitleTrackSelector.isTextBasedSubtitle("application/vobsub"))
        assertTrue(SubtitleTrackSelector.isTextBasedSubtitle("application/x-subrip"))
    }

    @Test
    fun `buildSubtitlesUrl encodes filename and videoSize extras when present`() {
        val withBoth = AddonClient.buildSubtitlesUrl(
            baseUrl = "https://opensubtitles-v3.strem.io/",
            type = "movie",
            videoId = "tt1375666",
            filename = "Inception.2010.2160p.WEB-DL.mkv",
            videoSize = 14_500_000_000L
        )
        assertEquals(
            "https://opensubtitles-v3.strem.io/subtitles/movie/tt1375666/videoSize=14500000000&filename=Inception.2010.2160p.WEB-DL.mkv.json",
            withBoth
        )

        val filenameOnly = AddonClient.buildSubtitlesUrl(
            baseUrl = "https://sub.example.com",
            type = "series",
            videoId = "tt0944947:1:1",
            filename = "Game of Thrones S01E01.mkv",
            videoSize = null
        )
        assertEquals(
            "https://sub.example.com/subtitles/series/tt0944947%3A1%3A1/filename=Game%20of%20Thrones%20S01E01.mkv.json",
            filenameOnly
        )

        val plain = AddonClient.buildSubtitlesUrl(
            baseUrl = "https://sub.example.com",
            type = "movie",
            videoId = "tt1375666"
        )
        assertEquals(
            "https://sub.example.com/subtitles/movie/tt1375666.json",
            plain
        )
    }

    @Test
    fun `formatDelayLabel and disambiguateLabels produce clear french labels`() {
        assertEquals("0,00 s", SubtitleTrackSelector.formatDelayLabel(0L))
        assertEquals("+0,50 s", SubtitleTrackSelector.formatDelayLabel(500L))
        assertEquals("-1,25 s", SubtitleTrackSelector.formatDelayLabel(-1_250L))

        val labels = listOf(
            "Français · OpenSubtitles v3",
            "Français · Intégré",
            "Français · OpenSubtitles v3",
            "Anglais · OpenSubtitles v3",
            "Français · OpenSubtitles v3"
        )
        assertEquals(
            listOf(
                "Français · OpenSubtitles v3 #1",
                "Français · Intégré",
                "Français · OpenSubtitles v3 #2",
                "Anglais · OpenSubtitles v3",
                "Français · OpenSubtitles v3 #3"
            ),
            SubtitleTrackSelector.disambiguateLabels(labels)
        )
    }
}
