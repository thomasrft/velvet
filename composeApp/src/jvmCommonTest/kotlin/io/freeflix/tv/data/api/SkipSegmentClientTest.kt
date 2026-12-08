package io.freeflix.tv.data.api

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SkipSegmentClientTest {

    @Test
    fun `parseTheIntroDbJson parses recap intro credits preview sorts by startMs and filters degenerate items`() {
        val raw = """
            {
              "imdb_id": "tt0903747",
              "type": "episode",
              "intro": [
                { "start_ms": 45000, "end_ms": 95000 },
                { "start_ms": 10000, "end_ms": 11000 }
              ],
              "recap": [
                { "start_ms": null, "end_ms": 28000 }
              ],
              "credits": [
                { "start_ms": 2700000, "end_ms": null }
              ],
              "preview": [
                { "start_ms": 2800000, "end_ms": 2840000 }
              ]
            }
        """.trimIndent()

        val parsed = SkipSegmentClient.parseTheIntroDbJson(raw)
        assertEquals(4, parsed.size)
        assertEquals(SkipSegmentType.RECAP, parsed[0].type)
        assertEquals(0L, parsed[0].startMs)
        assertEquals(28_000L, parsed[0].endMs)

        assertEquals(SkipSegmentType.INTRO, parsed[1].type)
        assertEquals(45_000L, parsed[1].startMs)
        assertEquals(95_000L, parsed[1].endMs)

        assertEquals(SkipSegmentType.CREDITS, parsed[2].type)
        assertEquals(2_700_000L, parsed[2].startMs)
        assertNull(parsed[2].endMs)

        assertEquals(SkipSegmentType.PREVIEW, parsed[3].type)
    }

    @Test
    fun `activeSegmentAt respects bounds near-end buffer dismissed set and open-ended credits`() {
        val intro = SkipSegment(SkipSegmentType.INTRO, 30_000L, 90_000L)
        val credits = SkipSegment(SkipSegmentType.CREDITS, 1_500_000L, null)
        val segments = listOf(intro, credits)

        assertNull(SkipSegmentClient.activeSegmentAt(segments, 10_000L, 1_800_000L, emptySet()))
        assertEquals(intro, SkipSegmentClient.activeSegmentAt(segments, 45_000L, 1_800_000L, emptySet()))
        assertNull(SkipSegmentClient.activeSegmentAt(segments, 89_000L, 1_800_000L, emptySet()))
        assertNull(SkipSegmentClient.activeSegmentAt(segments, 45_000L, 1_800_000L, setOf(intro)))

        assertEquals(credits, SkipSegmentClient.activeSegmentAt(segments, 1_600_000L, 1_800_000L, emptySet()))
        assertNull(SkipSegmentClient.activeSegmentAt(segments, 1_799_000L, 1_800_000L, emptySet()))
    }

    @Test
    fun `fetchSegments caches responses and ignores non-tt identifiers`() = runTest {
        val hits = AtomicInteger(0)
        val httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                hits.incrementAndGet()
                val body = """{"intro":[{"start_ms":15000,"end_ms":65000}]}"""
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val client = SkipSegmentClient(httpClient)
        assertTrue(client.fetchSegments("kitsu:123", "series", 1, 1).isEmpty())
        assertEquals(0, hits.get())

        val first = client.fetchSegments("tt0903747", "series", 1, 2)
        assertEquals(1, first.size)
        assertEquals(1, hits.get())

        val second = client.fetchSegments("tt0903747", "series", 1, 2)
        assertEquals(1, second.size)
        assertEquals(1, hits.get())
    }
}
