package io.freeflix.tv.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

enum class SkipSegmentType(val label: String) {
    RECAP("Passer le récap"),
    INTRO("Passer l'intro"),
    CREDITS("Passer le générique"),
    PREVIEW("Passer l'aperçu")
}

data class SkipSegment(
    val type: SkipSegmentType,
    val startMs: Long,
    val endMs: Long?
)

@Serializable
private data class TheIntroDbSegmentItem(
    @SerialName("start_ms") val startMs: Long? = null,
    @SerialName("end_ms") val endMs: Long? = null
)

@Serializable
private data class TheIntroDbResponse(
    val recap: List<TheIntroDbSegmentItem> = emptyList(),
    val intro: List<TheIntroDbSegmentItem> = emptyList(),
    val credits: List<TheIntroDbSegmentItem> = emptyList(),
    val preview: List<TheIntroDbSegmentItem> = emptyList()
)

class SkipSegmentClient(
    private val httpClient: OkHttpClient,
    private val json: Json = StremioJson.instance
) {
    private val cache = object : LinkedHashMap<String, List<SkipSegment>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SkipSegment>>?): Boolean {
            return size > 60
        }
    }

    suspend fun fetchSegments(
        imdbId: String?,
        type: String,
        season: Int,
        episode: Int
    ): List<SkipSegment> {
        val cleanId = imdbId?.trim()?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: return emptyList()
        val key = "$cleanId:$type:$season:$episode"
        synchronized(cache) {
            cache[key]?.let { return it }
        }

        val encodedId = URLEncoder.encode(cleanId, "UTF-8")
        val url = buildString {
            append("https://api.theintrodb.org/v3/media?imdb_id=")
            append(encodedId)
            if (type == "series" && season > 0 && episode > 0) {
                append("&season=").append(season)
                append("&episode=").append(episode)
            }
        }

        val fetched = withContext(Dispatchers.IO) {
            withTimeoutOrNull(4_000L) {
                suspendRunCatching {
                    val req = Request.Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .get()
                        .build()
                    httpClient.executeCancellable(req).use { resp ->
                        when {
                            resp.code == 404 -> emptyList<SkipSegment>() to true
                            !resp.isSuccessful -> null
                            else -> {
                                val body = resp.body?.string().orEmpty()
                                parseTheIntroDbJson(body, json) to true
                            }
                        }
                    }
                }.getOrNull()
            }
        } ?: return emptyList()

        synchronized(cache) {
            cache[key] = fetched.first
        }
        return fetched.first
    }

    companion object {
        fun parseTheIntroDbJson(
            body: String,
            json: Json = StremioJson.instance
        ): List<SkipSegment> {
            if (body.isBlank()) return emptyList()
            val parsed = runCatching { json.decodeFromString<TheIntroDbResponse>(body) }.getOrNull()
                ?: return emptyList()

            val result = mutableListOf<SkipSegment>()
            fun appendGroup(type: SkipSegmentType, raw: List<TheIntroDbSegmentItem>) {
                for (item in raw) {
                    val start = item.startMs ?: 0L
                    val end = item.endMs
                    if (start < 0L) continue
                    if (end != null && end <= start + 2_000L) continue
                    result += SkipSegment(type = type, startMs = start, endMs = end)
                }
            }
            appendGroup(SkipSegmentType.RECAP, parsed.recap)
            appendGroup(SkipSegmentType.INTRO, parsed.intro)
            appendGroup(SkipSegmentType.CREDITS, parsed.credits)
            appendGroup(SkipSegmentType.PREVIEW, parsed.preview)

            return result.sortedBy { it.startMs }
        }

        fun activeSegmentAt(
            segments: List<SkipSegment>,
            positionMs: Long,
            durationMs: Long,
            dismissed: Set<SkipSegment>
        ): SkipSegment? {
            if (segments.isEmpty() || positionMs < 0L) return null
            return segments.firstOrNull { seg ->
                if (seg in dismissed) return@firstOrNull false
                if (positionMs < seg.startMs) return@firstOrNull false
                val end = seg.endMs
                if (end != null) {
                    positionMs < end - 1_500L
                } else {
                    durationMs > 0L && positionMs < durationMs - 2_000L
                }
            }
        }
    }
}
