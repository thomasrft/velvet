package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.model.StreamBehaviorHints
import io.freeflix.tv.data.model.StreamItem
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.PreferredQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSelectorTest {

    @Test
    fun `VOSTFR 4K mode prioritizes cached 4K VOSTFR or MULTI over VF and CAM and excludes P2P`() {
        val raw = listOf(
            RawAddonStreams(
                addonName = "Torrentio",
                streams = listOf(
                    StreamItem(
                        name = "Torrentio\n4K",
                        title = "Movie.2025.2160p.CAM.ENG.mkv",
                        url = "https://rd.example.com/cam.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n[RD+] 1080p",
                        title = "Movie.2025.1080p.TRUEFRENCH.WEB-DL.mkv\n💾 4.2 GB",
                        url = "https://rd.example.com/vf1080.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n[RD+] 4K",
                        title = "Movie.2025.2160p.MULTI.HDR.WEB-DL.mkv\n💾 14.5 GB",
                        url = "https://rd.example.com/multi4k.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n[RD download] 4K",
                        title = "Movie.2025.2160p.VOSTFR.mkv\n💾 12.0 GB",
                        url = "https://rd.example.com/uncached4k.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n4K P2P",
                        title = "Movie.2025.2160p.mkv",
                        infoHash = "abcdef1234567890abcdef1234567890abcdef12"
                    )
                )
            )
        )

        val result = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.UHD_4K,
            preferredAudioMode = PreferredAudioMode.VOSTFR
        )

        assertEquals(1, result.skippedP2pCount)
        assertEquals(4, result.options.size)
        assertEquals("https://rd.example.com/multi4k.mkv", result.options.first().stream.url)
        assertEquals("4K", result.options.first().qualityLabel)
        assertTrue(result.options.first().isCachedDebrid)
        assertEquals("https://rd.example.com/cam.mkv", result.options.last().stream.url)
    }

    @Test
    fun `VF 1080p mode prioritizes cached 1080p TRUEFRENCH over 4K ENG`() {
        val raw = listOf(
            RawAddonStreams(
                addonName = "Comet",
                streams = listOf(
                    StreamItem(
                        name = "⚡ 4K",
                        title = "Film.2024.2160p.ENG.BluRay.mkv",
                        behaviorHints = StreamBehaviorHints(videoSize = 20L * 1024 * 1024 * 1024),
                        url = "https://debrid.example.com/4k-eng.mkv"
                    ),
                    StreamItem(
                        name = "⚡ 1080p",
                        title = "Film.2024.1080p.TRUEFRENCH.WEB-DL.mkv",
                        behaviorHints = StreamBehaviorHints(videoSize = 5L * 1024 * 1024 * 1024),
                        url = "https://debrid.example.com/1080-vf.mkv"
                    )
                )
            )
        )

        val result = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.HD_1080P,
            preferredAudioMode = PreferredAudioMode.VF
        )

        assertEquals("https://debrid.example.com/1080-vf.mkv", result.options.first().stream.url)
        assertEquals("VF", result.options.first().languageLabel)
        assertEquals("1080p", result.options.first().qualityLabel)
    }

    @Test
    fun `spanish preferred language and original only mode rank streams appropriately`() {
        val raw = listOf(
            RawAddonStreams(
                addonName = "Comet",
                streams = listOf(
                    StreamItem(
                        name = "⚡ 1080p",
                        title = "Serie.S01E01.1080p.ENG.WEB-DL.mkv",
                        url = "https://debrid.example.com/eng.mkv"
                    ),
                    StreamItem(
                        name = "⚡ 1080p",
                        title = "Serie.S01E01.1080p.SPANISH.WEB-DL.mkv",
                        url = "https://debrid.example.com/spa.mkv"
                    )
                )
            )
        )

        val dubbedResult = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.HD_1080P,
            preferredAudioMode = PreferredAudioMode.VF,
            preferredLanguage = PreferredLanguage.SPANISH
        )
        assertEquals("https://debrid.example.com/spa.mkv", dubbedResult.options.first().stream.url)
        assertEquals("ES", dubbedResult.options.first().languageLabel)

        val originalResult = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.HD_1080P,
            preferredAudioMode = PreferredAudioMode.ORIGINAL_ONLY,
            preferredLanguage = PreferredLanguage.SPANISH
        )
        assertEquals("https://debrid.example.com/eng.mkv", originalResult.options.first().stream.url)
    }

    @Test
    fun `preferredBingeGroup prioritizes matching cached stream without promoting uncached or CAM`() {
        val raw = listOf(
            RawAddonStreams(
                addonName = "Torrentio",
                streams = listOf(
                    StreamItem(
                        name = "Torrentio\n[RD+] 4K",
                        title = "Show.S01E02.2160p.WEB-DL.HDR.mkv\n💾 5.0 GB",
                        behaviorHints = StreamBehaviorHints(bingeGroup = "group-other"),
                        url = "https://rd.example.com/other.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n[RD+] 4K",
                        title = "Show.S01E02.2160p.WEB-DL.mkv\n💾 4.8 GB",
                        behaviorHints = StreamBehaviorHints(bingeGroup = "group-match"),
                        url = "https://rd.example.com/match.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n[RD download] 4K",
                        title = "Show.S01E02.2160p.WEB-DL.mkv\n💾 4.9 GB",
                        behaviorHints = StreamBehaviorHints(bingeGroup = "group-uncached"),
                        url = "https://rd.example.com/uncached.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n4K",
                        title = "Show.S01E02.2160p.CAM.mkv",
                        behaviorHints = StreamBehaviorHints(bingeGroup = "group-uncached"),
                        url = "https://rd.example.com/cam.mkv"
                    )
                )
            )
        )

        val matched = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.UHD_4K,
            preferredAudioMode = PreferredAudioMode.VOSTFR,
            preferredBingeGroup = "group-match"
        )
        assertEquals("https://rd.example.com/match.mkv", matched.options.first().stream.url)

        val safeFallback = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.UHD_4K,
            preferredAudioMode = PreferredAudioMode.VOSTFR,
            preferredBingeGroup = "group-uncached"
        )
        assertEquals("https://rd.example.com/other.mkv", safeFallback.options.first().stream.url)
    }

    @Test
    fun `avoidDolbyVision penalizes DV streams so HDR10 wins while allowing DV when supported`() {
        val raw = listOf(
            RawAddonStreams(
                addonName = "Torrentio",
                streams = listOf(
                    StreamItem(
                        name = "Torrentio\n[RD+] 4K",
                        title = "Movie.2025.2160p.DV.DoVi.WEB-DL.mkv\n💾 16.0 GB",
                        url = "https://rd.example.com/dv-only.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n[RD+] 4K",
                        title = "Movie.2025.2160p.Dolby.Vision.HDR10.WEB-DL.mkv\n💾 15.0 GB",
                        url = "https://rd.example.com/dv-hdr10.mkv"
                    ),
                    StreamItem(
                        name = "Torrentio\n[RD+] 4K",
                        title = "Movie.2025.2160p.HDR10.WEB-DL.mkv\n💾 14.0 GB",
                        url = "https://rd.example.com/hdr10.mkv"
                    )
                )
            )
        )

        val avoided = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.UHD_4K,
            preferredAudioMode = PreferredAudioMode.VOSTFR,
            avoidDolbyVision = true
        )
        assertEquals("https://rd.example.com/hdr10.mkv", avoided.options[0].stream.url)
        assertEquals("https://rd.example.com/dv-hdr10.mkv", avoided.options[1].stream.url)
        assertEquals("https://rd.example.com/dv-only.mkv", avoided.options[2].stream.url)

        val allowed = StreamSelector.rankStreams(
            rawGroups = raw,
            preferredQuality = PreferredQuality.UHD_4K,
            preferredAudioMode = PreferredAudioMode.VOSTFR,
            avoidDolbyVision = false
        )
        assertEquals("https://rd.example.com/dv-only.mkv", allowed.options[0].stream.url)
    }
}
