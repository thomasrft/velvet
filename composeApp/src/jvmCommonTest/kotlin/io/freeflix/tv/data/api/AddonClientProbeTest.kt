package io.freeflix.tv.data.api

import io.freeflix.tv.data.model.AddonManifest
import io.freeflix.tv.data.model.AddonResource
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.ui.SearchUiState
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class AddonClientProbeTest {

    private fun streamAddon(id: String, host: String) = InstalledAddon(
        transportUrl = "https://$host/manifest.json",
        manifest = AddonManifest(
            id = id,
            name = id,
            types = listOf("movie"),
            resources = listOf(AddonResource(name = "stream", types = listOf("movie")))
        )
    )

    private fun okJsonResponse(request: okhttp3.Request, body: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun `probeStreams early-exits immediately on 1080p FRENCH stream and cancels slow addon`() = runBlocking {
        val slowCancelled = AtomicBoolean(false)
        val httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.contains("fast.example.com")) {
                    okJsonResponse(
                        chain.request(),
                        """{"streams":[{"title":"Film.1080p.FRENCH.mkv","url":"https://cdn.example.com/fr.mkv"}]}"""
                    )
                } else {
                    val deadline = System.currentTimeMillis() + 3_000L
                    while (System.currentTimeMillis() < deadline) {
                        if (chain.call().isCanceled()) {
                            slowCancelled.set(true)
                            throw IOException("Cancelled")
                        }
                        Thread.sleep(20L)
                    }
                    okJsonResponse(chain.request(), """{"streams":[]}""")
                }
            }
            .build()

        val client = AddonClient(httpClient = httpClient)
        val addons = listOf(
            streamAddon("fast", "fast.example.com"),
            streamAddon("slow", "slow.example.com")
        )

        val startMs = System.currentTimeMillis()
        val result = client.probeStreams(
            addons = addons,
            type = "movie",
            videoId = "tt12345",
            perAddonTimeoutMs = 3_000L,
            hdGraceWindowMs = 800L
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue(result.hadDefinitiveSuccess)
        assertEquals(1, result.groups.size)
        assertEquals("fast", result.groups.first().addonName)
        assertTrue("Expected early exit well under 1500ms, took ${elapsedMs}ms", elapsedMs < 1_500L)

        // Allow OkHttp dispatcher callback thread a brief moment to observe cancellation
        val waitUntil = System.currentTimeMillis() + 300L
        while (!slowCancelled.get() && System.currentTimeMillis() < waitUntil) {
            Thread.sleep(10L)
        }
        assertTrue("Expected slow addon call to be cancelled", slowCancelled.get())
    }

    @Test
    fun `probeStreams respects hdGraceWindowMs on 1080p non-FR stream and cancels slower addon`() = runBlocking {
        val slowCancelled = AtomicBoolean(false)
        val httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.contains("fast.example.com")) {
                    okJsonResponse(
                        chain.request(),
                        """{"streams":[{"title":"Film.1080p.VOSTFR.mkv","url":"https://cdn.example.com/vostfr.mkv"}]}"""
                    )
                } else {
                    val deadline = System.currentTimeMillis() + 3_000L
                    while (System.currentTimeMillis() < deadline) {
                        if (chain.call().isCanceled()) {
                            slowCancelled.set(true)
                            throw IOException("Cancelled")
                        }
                        Thread.sleep(20L)
                    }
                    okJsonResponse(chain.request(), """{"streams":[]}""")
                }
            }
            .build()

        val client = AddonClient(httpClient = httpClient)
        val addons = listOf(
            streamAddon("fast", "fast.example.com"),
            streamAddon("slow", "slow.example.com")
        )

        val startMs = System.currentTimeMillis()
        val result = client.probeStreams(
            addons = addons,
            type = "movie",
            videoId = "tt99999",
            perAddonTimeoutMs = 3_000L,
            hdGraceWindowMs = 200L
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue(result.hadDefinitiveSuccess)
        assertEquals(1, result.groups.size)
        assertEquals("fast", result.groups.first().addonName)
        assertTrue("Expected grace-window exit under 1500ms, took ${elapsedMs}ms", elapsedMs < 1_500L)

        val waitUntil = System.currentTimeMillis() + 300L
        while (!slowCancelled.get() && System.currentTimeMillis() < waitUntil) {
            Thread.sleep(10L)
        }
        assertTrue("Expected slow addon call to be cancelled after grace window", slowCancelled.get())
    }

    @Test
    fun `SearchUiState shows raw results immediately and toggles unavailable filtering`() {
        val m1 = MetaPreview(id = "tmdb:1", imdbId = "tt1", type = "movie", name = "Film Dispo")
        val m2 = MetaPreview(id = "tt2", type = "movie", name = "Film Indispo")
        val s1 = MetaPreview(id = "tt3", type = "series", name = "Serie Dispo")
        val s2 = MetaPreview(id = "tt4", type = "series", name = "Serie Indispo")

        val immediate = SearchUiState(
            query = "test",
            rawMovies = listOf(m1, m2),
            rawSeries = listOf(s1, s2),
            verifiedAvailableKeys = setOf("movie:tt1", "series:tt3"),
            verifiedUnavailableKeys = setOf("movie:tt2", "series:tt4"),
            hideUnavailableResults = false,
            hasSearched = true
        )

        assertEquals(listOf(m1, m2), immediate.displayedMovies)
        assertEquals(listOf(s1, s2), immediate.displayedSeries)

        val filtered = immediate.copy(hideUnavailableResults = true)
        assertEquals(listOf(m1), filtered.displayedMovies)
        assertEquals(listOf(s1), filtered.displayedSeries)
    }
}
