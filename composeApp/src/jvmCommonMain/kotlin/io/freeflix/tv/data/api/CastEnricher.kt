package io.freeflix.tv.data.api

import io.freeflix.tv.data.model.CastMember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

@Serializable
private data class TvMazeShowLookup(
    val id: Long = 0L
)

@Serializable
private data class TvMazeCastEntry(
    val person: TvMazePerson? = null,
    val character: TvMazeCharacter? = null
)

@Serializable
private data class TvMazePerson(
    val name: String = "",
    val image: TvMazeImage? = null
)

@Serializable
private data class TvMazeCharacter(
    val name: String? = null
)

@Serializable
private data class TvMazeImage(
    val medium: String? = null,
    val original: String? = null
)

@Serializable
private data class WikiSummaryResponse(
    val type: String? = null,
    val thumbnail: WikiThumbnail? = null
)

@Serializable
private data class WikiThumbnail(
    val source: String? = null
)

/**
 * Enriches cast lists asynchronously with actor portraits and character names
 * using TVMaze (for IMDb-indexed series) and Wikipedia REST summaries (for movies/fallback).
 */
class CastEnricher(
    private val httpClient: OkHttpClient,
    private val json: Json = StremioJson.instance
) {
    suspend fun enrichCast(
        type: String,
        itemId: String,
        initialCast: List<CastMember>
    ): List<CastMember> = coroutineScope {
        if (type == "series" && itemId.startsWith("tt", ignoreCase = true)) {
            val tvMazeCast = withTimeoutOrNull(4_500L) {
                fetchTvMazeCastByImdb(itemId)
            }
            if (!tvMazeCast.isNullOrEmpty()) {
                return@coroutineScope tvMazeCast
            }
        }

        val capped = initialCast.take(10)
        if (capped.isEmpty()) return@coroutineScope emptyList()

        capped.map { member ->
            async(Dispatchers.IO) {
                if (!member.photoUrl.isNullOrBlank()) {
                    member
                } else {
                    val thumb = withTimeoutOrNull(3_500L) {
                        fetchWikipediaThumbnail(member.name)
                    }
                    if (!thumb.isNullOrBlank()) member.copy(photoUrl = thumb) else member
                }
            }
        }.awaitAll()
    }

    private suspend fun fetchTvMazeCastByImdb(imdbId: String): List<CastMember> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(imdbId, "UTF-8")
            val lookupBody = getString("https://api.tvmaze.com/lookup/shows?imdb=$encoded")
                ?: return@withContext emptyList()
            val showId = runCatching { json.decodeFromString<TvMazeShowLookup>(lookupBody).id }
                .getOrDefault(0L)
            if (showId <= 0L) return@withContext emptyList()

            val castBody = getString("https://api.tvmaze.com/shows/$showId/cast")
                ?: return@withContext emptyList()
            parseTvMazeCastJson(castBody, json)
        }

    private suspend fun fetchWikipediaThumbnail(actorName: String): String? =
        withContext(Dispatchers.IO) {
            val slug = URLEncoder.encode(actorName.trim().replace(' ', '_'), "UTF-8")
                .replace("+", "_")
            val body = getString("https://en.wikipedia.org/api/rest_v1/page/summary/$slug")
                ?: return@withContext null
            parseWikipediaThumbnailJson(body, json)
        }

    private suspend fun getString(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "FreeFlixTV/1.0 (Google TV Stremio Client)")
            .header("Accept", "application/json")
            .get()
            .build()
        return suspendRunCatching {
            httpClient.executeCancellable(request).use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()
            }
        }.getOrNull()
    }

    companion object {
        fun parseTvMazeCastJson(rawJson: String, json: Json = StremioJson.instance): List<CastMember> {
            val entries = runCatching { json.decodeFromString<List<TvMazeCastEntry>>(rawJson) }
                .getOrDefault(emptyList())
            return entries
                .mapNotNull { entry ->
                    val personName = entry.person?.name?.trim()?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val characterName = entry.character?.name?.trim()?.takeIf { it.isNotBlank() }
                    val photo = entry.person.image?.medium?.takeIf { it.isNotBlank() }
                        ?: entry.person.image?.original?.takeIf { it.isNotBlank() }
                    CastMember(
                        name = personName,
                        character = characterName,
                        photoUrl = photo
                    )
                }
                .distinctBy { it.name }
                .take(12)
        }

        fun parseWikipediaThumbnailJson(rawJson: String, json: Json = StremioJson.instance): String? {
            val summary = runCatching { json.decodeFromString<WikiSummaryResponse>(rawJson) }
                .getOrNull() ?: return null
            if (summary.type.equals("disambiguation", ignoreCase = true)) return null
            return summary.thumbnail?.source?.takeIf { it.isNotBlank() }
        }
    }
}
