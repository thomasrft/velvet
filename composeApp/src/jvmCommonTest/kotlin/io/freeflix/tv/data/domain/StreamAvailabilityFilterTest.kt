package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.StreamBehaviorHints
import io.freeflix.tv.data.model.StreamItem
import io.freeflix.tv.data.prefs.PreferredAudioMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamAvailabilityFilterTest {

    private fun httpStream(
        name: String? = null,
        title: String? = null,
        description: String? = null,
        filename: String? = null
    ) = StreamItem(
        name = name,
        title = title,
        description = description,
        url = "https://debrid.example.com/stream.mkv",
        behaviorHints = filename?.let { StreamBehaviorHints(filename = it) }
    )

    @Test
    fun `extractCapability classifies French variants, MULTI, MULTiSUBS, VOSTFR with FR flag, ENG, OTHER and UNDEFINED`() {
        val vfTruefrench = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "⚡ 1080p", title = "Film.2024.1080p.TRUEFRENCH.WEB-DL.mkv")
        )
        assertEquals(StreamQualityTier.HD_1080P, vfTruefrench.quality)
        assertEquals(StreamLanguageTag.FRENCH, vfTruefrench.language)
        assertFalse(vfTruefrench.isBadQuality)
        assertFalse(vfTruefrench.isUncached)

        val vfBracketFr = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "Comet 4K", title = "Movie.2160p.[FR].mkv")
        )
        assertEquals(StreamQualityTier.UHD_4K, vfBracketFr.quality)
        assertEquals(StreamLanguageTag.FRENCH, vfBracketFr.language)

        val vfFlagOnly = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "TorBox", title = "Pixar.1080p.🇫🇷.mkv")
        )
        assertEquals(StreamLanguageTag.FRENCH, vfFlagOnly.language)

        val multiAudio = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "Torrentio [RD+]", title = "Movie.2025.2160p.MULTI.HDR.mkv")
        )
        assertEquals(StreamQualityTier.UHD_4K, multiAudio.quality)
        assertEquals(StreamLanguageTag.MULTI, multiAudio.language)

        // MULTiSUBS must NOT be classified as MULTI audio
        val multiSubs = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "Torrentio", title = "Anime.2024.1080p.MULTiSUBS.ENG.mkv")
        )
        assertEquals(StreamLanguageTag.ENGLISH, multiSubs.language)

        val multiSubHyphen = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "Torrentio", title = "Anime.2024.1080p.Multi-Sub.mkv")
        )
        assertEquals(StreamLanguageTag.UNDEFINED, multiSubHyphen.language)

        // VOSTFR with 🇫🇷 flag but no French dub word must stay VOSTFR (not FRENCH)
        val vostfrWithFlag = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "Torrentio", title = "Anime.2024.1080p.VOSTFR.🇫🇷.mkv")
        )
        assertEquals(StreamLanguageTag.VOSTFR, vostfrWithFlag.language)

        val otherForeign = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "Torrentio", title = "Movie.1080p.ITA.mkv")
        )
        assertEquals(StreamLanguageTag.OTHER_FOREIGN, otherForeign.language)

        val undefined = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "Torrentio", title = "Movie.1080p.BluRay.x264.mkv")
        )
        assertEquals(StreamLanguageTag.UNDEFINED, undefined.language)
    }

    @Test
    fun `extractCapability flags bad quality, telesync vs dot-ts extension, and uncached streams`() {
        val cam = StreamAvailabilityFilter.extractCapability(
            httpStream(title = "Movie.2025.1080p.HDCAM.FRENCH.mkv")
        )
        assertTrue(cam.isBadQuality)

        val telesync = StreamAvailabilityFilter.extractCapability(
            httpStream(title = "Movie.2025.1080p.TS.FRENCH.mkv")
        )
        assertTrue(telesync.isBadQuality)

        val tsFileExtension = StreamAvailabilityFilter.extractCapability(
            httpStream(title = "Movie.2025.1080p.FRENCH.ts")
        )
        assertFalse(tsFileExtension.isBadQuality)

        val uncached = StreamAvailabilityFilter.extractCapability(
            httpStream(name = "[RD download] 4K", title = "Movie.2025.2160p.FRENCH.mkv")
        )
        assertTrue(uncached.isUncached)
    }

    @Test
    fun `matchesProfile in VF mode accepts 1080p or 4K FRENCH or MULTI and rejects ENG, UNDEFINED, VOSTFR, 720p, CAM, uncached and split matches`() {
        fun capsOf(vararg streams: StreamItem) = StreamAvailabilityFilter.extractCapabilities(
            listOf(RawAddonStreams("Addon", streams.toList()))
        )

        assertTrue(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(title = "Film.1080p.TRUEFRENCH.mkv")),
                PreferredAudioMode.VF
            )
        )
        assertTrue(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(title = "Film.2160p.MULTI.mkv")),
                PreferredAudioMode.VF
            )
        )

        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(title = "Movie.2160p.ENG.mkv")),
                PreferredAudioMode.VF
            )
        )
        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(title = "Movie.2160p.BluRay.mkv")),
                PreferredAudioMode.VF
            )
        )
        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(title = "Anime.1080p.VOSTFR.🇫🇷.mkv")),
                PreferredAudioMode.VF
            )
        )
        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(title = "Film.720p.FRENCH.mkv")),
                PreferredAudioMode.VF
            )
        )
        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(title = "Film.1080p.CAM.FRENCH.mkv")),
                PreferredAudioMode.VF
            )
        )
        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(httpStream(name = "⏳ Uncached", title = "Film.1080p.FRENCH.mkv")),
                PreferredAudioMode.VF
            )
        )
        // Split quality + language across different streams must NOT match
        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(
                    httpStream(title = "Film.2160p.ENG.mkv"),
                    httpStream(title = "Film.720p.FRENCH.mkv")
                ),
                PreferredAudioMode.VF
            )
        )
        // P2P-only streams are excluded by extractCapabilities
        assertFalse(
            StreamAvailabilityFilter.matchesProfile(
                capsOf(
                    StreamItem(
                        title = "Film.1080p.FRENCH.mkv",
                        infoHash = "abcdef1234567890abcdef1234567890abcdef12"
                    )
                ),
                PreferredAudioMode.VF
            )
        )
    }

    @Test
    fun `matchesProfile in VOSTFR mode accepts 1080p+ VOSTFR, MULTI, ENG, UNDEFINED, FRENCH and rejects OTHER_FOREIGN, 720p, CAM`() {
        fun capsOf(vararg streams: StreamItem) = StreamAvailabilityFilter.extractCapabilities(
            listOf(RawAddonStreams("Addon", streams.toList()))
        )

        assertTrue(StreamAvailabilityFilter.matchesProfile(capsOf(httpStream(title = "Show.1080p.VOSTFR.mkv")), PreferredAudioMode.VOSTFR))
        assertTrue(StreamAvailabilityFilter.matchesProfile(capsOf(httpStream(title = "Show.1080p.ENG.mkv")), PreferredAudioMode.VOSTFR))
        assertTrue(StreamAvailabilityFilter.matchesProfile(capsOf(httpStream(title = "Show.2160p.WEB-DL.mkv")), PreferredAudioMode.VOSTFR))
        assertTrue(StreamAvailabilityFilter.matchesProfile(capsOf(httpStream(title = "FilmFr.1080p.FRENCH.mkv")), PreferredAudioMode.VOSTFR))

        assertFalse(StreamAvailabilityFilter.matchesProfile(capsOf(httpStream(title = "Film.1080p.SPANISH.mkv")), PreferredAudioMode.VOSTFR))
        assertFalse(StreamAvailabilityFilter.matchesProfile(capsOf(httpStream(title = "Film.720p.ENG.mkv")), PreferredAudioMode.VOSTFR))
        assertFalse(StreamAvailabilityFilter.matchesProfile(capsOf(httpStream(title = "Film.1080p.HDCAM.ENG.mkv")), PreferredAudioMode.VOSTFR))
        assertFalse(StreamAvailabilityFilter.matchesProfile(emptyList(), PreferredAudioMode.VOSTFR))
    }

    @Test
    fun `probeIdsFor handles movie and series episode 1 canonicalization`() {
        val movie = MetaPreview(id = "tmdb:123", type = "movie", name = "Film", imdbId = "tt0123456")
        assertEquals("tt0123456" to "tmdb:123", StreamAvailabilityFilter.probeIdsFor(movie))

        val series = MetaPreview(id = "tmdb:999", type = "series", name = "Show", imdbId = "tt7654321")
        assertEquals("tt7654321:1:1" to "tmdb:999:1:1", StreamAvailabilityFilter.probeIdsFor(series))

        val plainSeries = MetaPreview(id = "tt1111111", type = "series", name = "Show 2")
        assertEquals("tt1111111:1:1" to null, StreamAvailabilityFilter.probeIdsFor(plainSeries))
    }
}
