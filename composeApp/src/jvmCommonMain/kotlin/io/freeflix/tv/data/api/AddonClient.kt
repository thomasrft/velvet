package io.freeflix.tv.data.api

import io.freeflix.tv.data.model.CatalogDefinition
import io.freeflix.tv.data.model.CatalogResponse
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.MetaResponse
import io.freeflix.tv.data.model.StreamItem
import io.freeflix.tv.data.model.StreamResponse
import io.freeflix.tv.data.model.SubtitleOption
import io.freeflix.tv.data.model.SubtitlesResponse
import io.freeflix.tv.data.prefs.PreferredLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

data class RawAddonStreams(
    val addonName: String,
    val streams: List<StreamItem>
)

class AddonClient(
    private val httpClient: OkHttpClient,
    private val json: Json = StremioJson.instance
) {
    suspend fun fetchCatalog(
        addon: InstalledAddon,
        catalog: CatalogDefinition,
        searchQuery: String? = null
    ): List<MetaPreview> = withContext(Dispatchers.IO) {
        val base = addon.baseUrl
        if (base.isBlank()) return@withContext emptyList()

        val url = if (!searchQuery.isNullOrBlank()) {
            val encoded = encodePathSegment(searchQuery.trim())
            "$base/catalog/${catalog.type}/${catalog.id}/search=$encoded.json"
        } else {
            "$base/catalog/${catalog.type}/${catalog.id}.json"
        }

        runCatching {
            val body = getString(url) ?: return@runCatching emptyList()
            json.decodeFromString<CatalogResponse>(body).metas
        }.getOrDefault(emptyList())
    }

    suspend fun fetchCinemetaCatalog(
        type: String,
        catalogId: String,
        genre: String? = null
    ): List<MetaPreview> = withContext(Dispatchers.IO) {
        val url = if (!genre.isNullOrBlank()) {
            val encodedGenre = encodePathSegment(genre.trim())
            "https://v3-cinemeta.strem.io/catalog/$type/$catalogId/genre=$encodedGenre.json"
        } else {
            "https://v3-cinemeta.strem.io/catalog/$type/$catalogId.json"
        }
        runCatching {
            val body = getString(url) ?: return@runCatching emptyList()
            json.decodeFromString<CatalogResponse>(body).metas
        }.getOrDefault(emptyList())
    }

    suspend fun fetchMeta(
        addons: List<InstalledAddon>,
        type: String,
        id: String
    ): MetaDetail? = withContext(Dispatchers.IO) {
        val metaAddons = addons
            .filter { it.manifest.supportsResource("meta", type, id) }
            .sortedBy { if (it.manifest.id.contains("cinemeta", ignoreCase = true)) 1 else 0 }

        for (addon in metaAddons) {
            val base = addon.baseUrl
            if (base.isBlank()) continue
            val encodedId = encodePathSegment(id)
            val detail = runCatching {
                val body = getString("$base/meta/$type/$encodedId.json") ?: return@runCatching null
                json.decodeFromString<MetaResponse>(body).meta
            }.getOrNull()
            if (detail != null && detail.name.isNotBlank()) {
                val needsVideos = type == "series" && detail.videos.isEmpty()
                val needsTrailers = detail.trailerYoutubeIds().isEmpty()
                if ((needsVideos || needsTrailers) && !addon.manifest.id.contains("cinemeta", ignoreCase = true)) {
                    val fallbackId = detail.canonicalImdbId() ?: id
                    val cinemetaDetail = fetchCinemetaMeta(type, fallbackId)
                    if (cinemetaDetail != null) {
                        return@withContext detail.copy(
                            videos = if (needsVideos && cinemetaDetail.videos.isNotEmpty()) cinemetaDetail.videos else detail.videos,
                            trailers = if (needsTrailers && cinemetaDetail.trailers.isNotEmpty()) cinemetaDetail.trailers else detail.trailers,
                            trailerStreams = if (needsTrailers && cinemetaDetail.trailerStreams.isNotEmpty()) cinemetaDetail.trailerStreams else detail.trailerStreams,
                            imdbId = detail.imdbId ?: cinemetaDetail.imdbId
                        )
                    }
                }
                return@withContext detail
            }
        }

        // Fallback to official Cinemeta if the user uninstalled/moved it or addon returned empty
        fetchCinemetaMeta(type, id)
    }

    private fun fetchCinemetaMeta(type: String, id: String): MetaDetail? {
        val encodedId = encodePathSegment(id)
        return runCatching {
            val body = getString("https://v3-cinemeta.strem.io/meta/$type/$encodedId.json")
                ?: return@runCatching null
            json.decodeFromString<MetaResponse>(body).meta
        }.getOrNull()
    }

    suspend fun fetchStreams(
        addons: List<InstalledAddon>,
        type: String,
        videoId: String,
        alternateVideoId: String? = null
    ): List<RawAddonStreams> = coroutineScope {
        val candidateIds = listOfNotNull(
            videoId.takeIf { it.isNotBlank() },
            alternateVideoId?.takeIf { it.isNotBlank() && it != videoId }
        )
        if (candidateIds.isEmpty()) return@coroutineScope emptyList()

        val addonsWithCandidates = addons.mapNotNull { addon ->
            val supportedIds = candidateIds.filter { addon.manifest.supportsResource("stream", type, it) }
            if (supportedIds.isEmpty()) null else addon to supportedIds
        }

        addonsWithCandidates.map { (addon, supportedIds) ->
            async(Dispatchers.IO) {
                val addonName = addon.manifest.name.ifBlank { addon.manifest.id }
                val base = addon.baseUrl
                if (base.isBlank()) return@async null

                withTimeoutOrNull(22_000L) {
                    var bestStreams: List<StreamItem> = emptyList()
                    for (candidateId in supportedIds) {
                        val encodedId = encodePathSegment(candidateId)
                        val body = runCatching {
                            getString("$base/stream/$type/$encodedId.json")
                        }.getOrNull() ?: continue
                        val parsed = parseStreamsLenient(body, json)
                        if (parsed.isNotEmpty() && bestStreams.isEmpty()) {
                            bestStreams = parsed
                        }
                        if (parsed.any { it.isHttpPlayable }) {
                            bestStreams = parsed
                            break
                        }
                    }
                    RawAddonStreams(
                        addonName = addonName,
                        streams = bestStreams
                    )
                } ?: RawAddonStreams(addonName = addonName, streams = emptyList())
            }
        }.awaitAll().filterNotNull()
    }

    suspend fun fetchSubtitles(
        addons: List<InstalledAddon>,
        type: String,
        videoId: String,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH
    ): List<SubtitleOption> = coroutineScope {
        val subAddons = addons.filter { addon ->
            addon.manifest.supportsResource("subtitles", type, videoId)
        }
        val encodedId = encodePathSegment(videoId)

        val collected = subAddons.map { addon ->
            async(Dispatchers.IO) {
                val base = addon.baseUrl
                if (base.isBlank()) return@async emptyList()
                withTimeoutOrNull(9_000L) {
                    runCatching {
                        val body = getString("$base/subtitles/$type/$encodedId.json")
                            ?: return@runCatching emptyList()
                        val addonName = addon.manifest.name.ifBlank { "Sous-titres" }
                        json.decodeFromString<SubtitlesResponse>(body).subtitles.mapNotNull { sub ->
                            if (sub.url.isBlank()) return@mapNotNull null
                            val isFr = isFrenchLanguage(sub.lang)
                            val isPref = preferredLanguage.matchesCode(sub.lang)
                            SubtitleOption(
                                id = sub.id.ifBlank { sub.url },
                                url = sub.url,
                                langCode = sub.lang,
                                displayLabel = formatLangLabel(sub.lang),
                                addonName = addonName,
                                isFrench = isFr,
                                isPreferred = isPref
                            )
                        }
                    }.getOrDefault(emptyList())
                } ?: emptyList()
            }
        }.awaitAll().flatten()

        collected.distinctBy { it.url }.sortedWith(
            compareByDescending<SubtitleOption> { it.isPreferred }
                .thenByDescending { it.isFrench }
                .thenBy { it.displayLabel }
        )
    }

    private fun getString(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }

    companion object {
        fun encodePathSegment(raw: String): String =
            URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

        fun parseStreamsLenient(body: String, json: Json = StremioJson.instance): List<StreamItem> {
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return emptyList()
            val array = root["streams"] as? JsonArray ?: return emptyList()
            return array.mapNotNull { element ->
                runCatching { json.decodeFromJsonElement<StreamItem>(element) }.getOrNull()
            }
        }

        fun isFrenchLanguage(raw: String): Boolean {
            val lower = raw.trim().lowercase()
            return lower == "fre" || lower == "fra" || lower == "fr" ||
                lower.startsWith("fr-") || lower.startsWith("fr_") ||
                lower.contains("french") || lower.contains("français") || lower.contains("francais")
        }

        fun formatLangLabel(raw: String): String {
            return when (val lower = raw.trim().lowercase()) {
                "fre", "fra", "fr", "fr-fr", "french" -> "Français"
                "eng", "en", "en-us", "en-gb", "english" -> "Anglais"
                "spa", "es", "spanish" -> "Espagnol"
                "ger", "deu", "de", "german" -> "Allemand"
                "ita", "it", "italian" -> "Italien"
                "por", "pt", "portuguese" -> "Portugais"
                "ara", "ar", "arabic" -> "Arabe"
                else -> raw.ifBlank { "Inconnu" }.replaceFirstChar { it.uppercase() }
            }
        }
    }
}
