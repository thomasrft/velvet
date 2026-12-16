package io.freeflix.tv.data.watchnext

import io.freeflix.tv.data.api.isHttpOrHttpsUrl
import io.freeflix.tv.data.model.DefaultProfiles
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

object WatchNextDeepLink {
    const val SCHEME = "velvet"
    const val HOST = "watch"

    private val VALID_TYPES = setOf("movie", "series")

    fun buildUri(
        profileId: String,
        type: String,
        itemId: String,
        title: String,
        videoId: String? = null,
        season: Int = 0,
        episode: Int = 0,
        resumeOffsetMs: Long = 0L,
        posterUrl: String? = null,
        backdropUrl: String? = null
    ): String {
        val params = buildList {
            add("profile" to profileId)
            add("type" to type)
            add("id" to itemId)
            add("title" to title)
            videoId?.takeIf { it.isNotBlank() }?.let { add("videoId" to it) }
            if (season > 0) add("season" to season.toString())
            if (episode > 0) add("episode" to episode.toString())
            if (resumeOffsetMs > 0L) add("resumeMs" to resumeOffsetMs.toString())
            posterUrl?.takeIf { it.isNotBlank() }?.let { add("poster" to it) }
            backdropUrl?.takeIf { it.isNotBlank() }?.let { add("backdrop" to it) }
        }
        val query = params.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        return "$SCHEME://$HOST?$query"
    }

    fun parse(uriString: String?): WatchNextLaunchRequest? {
        if (uriString.isNullOrBlank()) return null
        val uri = runCatching { URI(uriString) }.getOrNull() ?: return null
        if (!uri.scheme.equals(SCHEME, ignoreCase = true)) return null
        if (!uri.host.equals(HOST, ignoreCase = true)) return null

        val params = parseQuery(uri.rawQuery)
        val itemId = params["id"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val type = params["type"]?.trim()?.lowercase()?.takeIf { it in VALID_TYPES } ?: return null
        val profileId = params["profile"]?.trim()?.takeIf { it.isNotEmpty() } ?: DefaultProfiles.PRIMARY.id
        val title = params["title"]?.trim()?.takeIf { it.isNotEmpty() } ?: itemId
        val videoId = params["videoId"]?.trim()?.takeIf { it.isNotEmpty() }
        val season = params["season"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val episode = params["episode"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val resumeOffsetMs = params["resumeMs"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val posterUrl = params["poster"]?.trim()?.takeIf { isHttpOrHttpsUrl(it) }
        val backdropUrl = params["backdrop"]?.trim()?.takeIf { isHttpOrHttpsUrl(it) }

        return WatchNextLaunchRequest(
            profileId = profileId,
            type = type,
            itemId = itemId,
            title = title,
            videoId = videoId,
            season = season,
            episode = episode,
            resumeOffsetMs = resumeOffsetMs,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl
        )
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) decode(pair.substring(0, idx)) else decode(pair)
            val value = if (idx >= 0) decode(pair.substring(idx + 1)) else ""
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
