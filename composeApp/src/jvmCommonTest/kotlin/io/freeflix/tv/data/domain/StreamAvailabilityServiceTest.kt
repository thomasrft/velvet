package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.api.StreamProbeResponse
import io.freeflix.tv.data.model.AddonManifest
import io.freeflix.tv.data.model.AddonResource
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.StreamItem
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.StreamAvailabilityCache
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class StreamAvailabilityServiceTest {

    private fun streamAddon(url: String = "https://torrentio.example.com/manifest.json") = InstalledAddon(
        transportUrl = url,
        manifest = AddonManifest(
            id = "torrentio",
            name = "Torrentio",
            types = listOf("movie", "series"),
            resources = listOf(AddonResource(name = "stream", types = listOf("movie", "series")))
        )
    )

    private fun movie(id: String, name: String = id) = MetaPreview(
        id = id,
        type = "movie",
        name = name
    )

    @Test
    fun `disk persistence round-trip yields zero probes on warm cache`() = runTest {
        val tempDir = Files.createTempDirectory("velvet_cache_test").toFile()
        try {
            val cacheFile = tempDir.resolve("availability.json")
            val addons = listOf(streamAddon())
            val probeCalls = AtomicInteger(0)

            val service1 = StreamAvailabilityService(
                probeFn = { _, _, primaryId, _ ->
                    probeCalls.incrementAndGet()
                    val title = if (primaryId == "tt1") "Movie.1080p.FRENCH.mkv" else "Movie.1080p.ENG.mkv"
                    StreamProbeResponse(
                        groups = listOf(
                            RawAddonStreams(
                                "Torrentio",
                                listOf(StreamItem(title = title, url = "https://rd.example.com/$primaryId.mkv"))
                            )
                        ),
                        hadDefinitiveSuccess = true,
                        wasRateLimited = false
                    )
                },
                cache = StreamAvailabilityCache(cacheFile),
                nowMs = { 1_000_000L }
            )

            val candidates = listOf(movie("tt1"), movie("tt2"))
            val firstRun = service1.scanCandidates(candidates, addons, PreferredAudioMode.VF).toList()
            assertEquals(2, probeCalls.get())
            assertTrue(firstRun.last().isComplete)
            assertEquals(setOf("movie:tt1"), firstRun.last().matchedKeys)
            assertTrue(cacheFile.exists())

            // Reload from disk in a brand new cache/service instance
            val probeCalls2 = AtomicInteger(0)
            val service2 = StreamAvailabilityService(
                probeFn = { _, _, _, _ ->
                    probeCalls2.incrementAndGet()
                    StreamProbeResponse(emptyList(), hadDefinitiveSuccess = true, wasRateLimited = false)
                },
                cache = StreamAvailabilityCache(cacheFile),
                nowMs = { 1_000_000L + 60_000L }
            )
            val secondRun = service2.scanCandidates(candidates, addons, PreferredAudioMode.VF).toList()
            assertEquals(0, probeCalls2.get())
            assertEquals(1, secondRun.size)
            assertTrue(secondRun.first().isComplete)
            assertEquals(setOf("movie:tt1"), secondRun.first().matchedKeys)
            assertEquals(setOf("movie:tt2"), secondRun.first().rejectedKeys)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `progressive reveal emits cached first and deduplicates duplicate candidates`() = runTest {
        val cache = StreamAvailabilityCache(cacheFile = null)
        val addons = listOf(streamAddon())
        val svc = StreamAvailabilityService(
            probeFn = { _, _, primaryId, _ ->
                val title = when (primaryId) {
                    "tt2" -> "Film.2160p.MULTI.mkv"
                    "tt3" -> "Film.1080p.ENG.mkv"
                    else -> "Film.720p.FRENCH.mkv"
                }
                StreamProbeResponse(
                    groups = listOf(
                        RawAddonStreams(
                            "Torrentio",
                            listOf(StreamItem(title = title, url = "https://rd.example.com/$primaryId.mkv"))
                        )
                    ),
                    hadDefinitiveSuccess = true,
                    wasRateLimited = false
                )
            },
            cache = cache,
            nowMs = { 500_000L }
        )

        val fp = svc.addonsFingerprint(addons)
        cache.put(
            TitleAvailabilityRecord(
                key = "movie:tt1",
                capabilities = listOf(StreamCapability(StreamQualityTier.HD_1080P, StreamLanguageTag.FRENCH)),
                checkedAtMs = 490_000L,
                addonsFingerprint = fp
            )
        )

        val candidates = listOf(
            movie("tt1"),
            movie("tt1"), // duplicate
            movie("tt2"),
            movie("tt3")
        )
        val emissions = svc.scanCandidates(candidates, addons, PreferredAudioMode.VF).toList()
        assertTrue(emissions.size >= 2)
        // First emission already has cached tt1 and isComplete = false
        assertEquals(setOf("movie:tt1"), emissions.first().matchedKeys)
        assertFalse(emissions.first().isComplete)
        // Final emission has totalCount = 3 (deduplicated) and matched = {tt1, tt2}
        assertEquals(3, emissions.last().totalCount)
        assertEquals(3, emissions.last().checkedCount)
        assertEquals(setOf("movie:tt1", "movie:tt2"), emissions.last().matchedKeys)
        assertTrue(emissions.last().isComplete)
    }

    @Test
    fun `http 429 rate-limited probes are retried once and never cached when still 429`() = runTest {
        val cache = StreamAvailabilityCache(cacheFile = null)
        val addons = listOf(streamAddon())
        val calls = AtomicInteger(0)

        val svc = StreamAvailabilityService(
            probeFn = { _, _, _, _ ->
                calls.incrementAndGet()
                StreamProbeResponse(
                    groups = emptyList(),
                    hadDefinitiveSuccess = false,
                    wasRateLimited = true
                )
            },
            cache = cache,
            nowMs = { 100_000L },
            rateLimitDelayMs = 10L
        )

        val fp = svc.addonsFingerprint(addons)
        val emissions = svc.scanCandidates(listOf(movie("tt_429")), addons, PreferredAudioMode.VF).toList()
        assertEquals(2, calls.get()) // initial + 1 retry
        assertTrue(emissions.last().isComplete)
        assertTrue(emissions.last().matchedKeys.isEmpty())
        assertNull(cache.getFresh("movie:tt_429", fp, 100_000L))
    }

    @Test
    fun `addons fingerprint change and TTL expiration invalidate cached records`() = runTest {
        val cache = StreamAvailabilityCache(cacheFile = null)
        val addonA = listOf(streamAddon("https://addon-a.example.com/manifest.json"))
        val addonB = listOf(streamAddon("https://addon-b.example.com/manifest.json"))

        var now = 1_000_000L
        val svc = StreamAvailabilityService(
            probeFn = { _, _, _, _ ->
                StreamProbeResponse(emptyList(), hadDefinitiveSuccess = true, wasRateLimited = false)
            },
            cache = cache,
            nowMs = { now }
        )

        val fpA = svc.addonsFingerprint(addonA)
        val fpB = svc.addonsFingerprint(addonB)
        cache.put(
            TitleAvailabilityRecord(
                key = "movie:tt1",
                capabilities = listOf(StreamCapability(StreamQualityTier.HD_1080P, StreamLanguageTag.FRENCH)),
                checkedAtMs = now,
                addonsFingerprint = fpA
            )
        )

        assertNotNull(cache.getFresh("movie:tt1", fpA, now))
        assertNull(cache.getFresh("movie:tt1", fpB, now))

        // After 73 hours (> 72h TTL for VF 1080p), entry expires
        now += 73L * 3_600_000L
        assertNull(cache.getFresh("movie:tt1", fpA, now))
    }

    @Test
    fun `missing stream addons gracefully bypasses filtering`() = runTest {
        val cache = StreamAvailabilityCache(cacheFile = null)
        val catalogOnlyAddon = InstalledAddon(
            transportUrl = "https://cinemeta.example.com/manifest.json",
            manifest = AddonManifest(
                id = "cinemeta",
                name = "Cinemeta",
                types = listOf("movie"),
                resources = listOf(AddonResource(name = "catalog"), AddonResource(name = "meta"))
            )
        )

        val svc = StreamAvailabilityService(
            probeFn = { _, _, _, _ -> error("Should not probe without stream addons") },
            cache = cache
        )

        val emissions = svc.scanCandidates(
            candidates = listOf(movie("tt1"), movie("tt2")),
            addons = listOf(catalogOnlyAddon),
            audioMode = PreferredAudioMode.VF
        ).toList()

        assertEquals(1, emissions.size)
        assertTrue(emissions.first().isComplete)
        assertEquals(setOf("movie:tt1", "movie:tt2"), emissions.first().matchedKeys)
    }
}
