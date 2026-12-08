package io.freeflix.tv.data.api

import io.freeflix.tv.data.model.AddonManifest
import io.freeflix.tv.data.model.AddonResource
import io.freeflix.tv.data.model.InstalledAddon
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AddonClientCacheTest {

    @Test
    fun `fetchMeta caches within TTL, expires after TTL, evicts LRU, and supports clearMetaCache`() = runTest {
        val networkHits = AtomicInteger(0)
        var nowMs = 1_000L

        val httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                networkHits.incrementAndGet()
                val id = url.substringAfterLast("/").removeSuffix(".json")
                val body = """{"meta":{"id":"$id","type":"movie","name":"Title $id"}}"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = AddonClient(
            httpClient = httpClient,
            metaCacheTtlMs = 10_000L,
            metaCacheMaxEntries = 2,
            clockMs = { nowMs }
        )

        val addons = listOf(
            InstalledAddon(
                transportUrl = "https://meta.example.com/manifest.json",
                manifest = AddonManifest(
                    id = "org.cinemeta.test",
                    name = "Meta",
                    types = listOf("movie"),
                    resources = listOf(AddonResource(name = "meta", types = listOf("movie"), idPrefixes = listOf("tt")))
                )
            )
        )

        val first = client.fetchMeta(addons, "movie", "tt1")
        assertNotNull(first)
        assertEquals("Title tt1", first?.name)
        assertEquals(1, networkHits.get())

        // Cached hit within TTL
        nowMs += 5_000L
        val second = client.fetchMeta(addons, "movie", "tt1")
        assertEquals("Title tt1", second?.name)
        assertEquals(1, networkHits.get())

        // Add two more entries with maxEntries = 2 -> tt1 was recently accessed, wait:
        // Insertion order after access: [tt1], insert tt2 -> [tt1, tt2], access tt1 -> [tt2, tt1], insert tt3 -> evicts tt2!
        client.fetchMeta(addons, "movie", "tt2")
        assertEquals(2, networkHits.get())

        client.fetchMeta(addons, "movie", "tt1") // refresh tt1 LRU recency
        assertEquals(2, networkHits.get())

        client.fetchMeta(addons, "movie", "tt3") // evicts tt2
        assertEquals(3, networkHits.get())

        // tt1 still cached
        client.fetchMeta(addons, "movie", "tt1")
        assertEquals(3, networkHits.get())

        // tt2 was evicted -> fetches again
        client.fetchMeta(addons, "movie", "tt2")
        assertEquals(4, networkHits.get())

        // Advance past TTL -> tt2 expires
        nowMs += 15_000L
        client.fetchMeta(addons, "movie", "tt2")
        assertEquals(5, networkHits.get())

        // clearMetaCache invalidates fresh entry
        client.clearMetaCache()
        client.fetchMeta(addons, "movie", "tt2")
        assertEquals(6, networkHits.get())
    }
}
