package io.freeflix.tv.data.api

import io.freeflix.tv.data.domain.StreamAvailabilityFilter
import io.freeflix.tv.data.domain.StreamLanguageTag
import io.freeflix.tv.data.domain.StreamQualityTier
import io.freeflix.tv.data.domain.StreamingPlatform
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import kotlin.coroutines.resume

data class RawAddonStreams(
    val addonName: String,
    val streams: List<StreamItem>
)

data class StreamProbeResponse(
    val groups: List<RawAddonStreams>,
    val hadDefinitiveSuccess: Boolean,
    val wasRateLimited: Boolean
)

class AddonClient(
    private val httpClient: OkHttpClient,
    private val json: Json = StremioJson.instance,
    private val metaCacheTtlMs: Long = 15 * 60_000L,
    private val metaCacheMaxEntries: Int = 80,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val platformCatalogTtlMs: Long = 20 * 60_000L

    private data class CachedMeta(
        val detail: MetaDetail,
        val cachedAtMs: Long
    )

    private data class CachedPlatformCatalog(
        val metas: List<MetaPreview>,
        val cachedAtMs: Long
    )

    private val metaCache = object : LinkedHashMap<String, CachedMeta>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedMeta>?): Boolean {
            return size > metaCacheMaxEntries
        }
    }

    private val streamingPlatformCache = HashMap<String, CachedPlatformCatalog>()

    fun clearMetaCache() {
        synchronized(metaCache) {
            metaCache.clear()
        }
        synchronized(streamingPlatformCache) {
            streamingPlatformCache.clear()
        }
    }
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

    suspend fun fetchCinemetaSearch(
        type: String,
        query: String
    ): List<MetaPreview> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = encodePathSegment(trimmed)
        val url = "https://v3-cinemeta.strem.io/catalog/$type/top/search=$encoded.json"
        runCatching {
            val body = getString(url) ?: return@runCatching emptyList()
            json.decodeFromString<CatalogResponse>(body).metas
        }.getOrDefault(emptyList())
    }

    suspend fun fetchStreamingPlatformCatalog(
        type: String,
        platform: StreamingPlatform
    ): List<MetaPreview> = withContext(Dispatchers.IO) {
        val key = "$type:${platform.catalogId}"
        synchronized(streamingPlatformCache) {
            val cached = streamingPlatformCache[key]
            if (cached != null) {
                if (clockMs() - cached.cachedAtMs < platformCatalogTtlMs) {
                    return@withContext cached.metas
                } else {
                    streamingPlatformCache.remove(key)
                }
            }
        }

        val url = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/catalog/$type/${platform.catalogId}.json"
        val loaded = runCatching {
            val body = getString(url) ?: return@runCatching emptyList()
            json.decodeFromString<CatalogResponse>(body).metas
                .map { if (it.type.isBlank()) it.copy(type = type) else it }
        }.getOrDefault(emptyList())

        if (loaded.isNotEmpty()) {
            synchronized(streamingPlatformCache) {
                streamingPlatformCache[key] = CachedPlatformCatalog(
                    metas = loaded,
                    cachedAtMs = clockMs()
                )
            }
        }
        loaded
    }

    suspend fun fetchMeta(
        addons: List<InstalledAddon>,
        type: String,
        id: String
    ): MetaDetail? = withContext(Dispatchers.IO) {
        val cacheKey = "$type:$id"
        if (metaCacheMaxEntries > 0 && metaCacheTtlMs > 0L) {
            synchronized(metaCache) {
                val cached = metaCache[cacheKey]
                if (cached != null) {
                    if (clockMs() - cached.cachedAtMs < metaCacheTtlMs) {
                        return@withContext cached.detail
                    } else {
                        metaCache.remove(cacheKey)
                    }
                }
            }
        }

        val resolved = fetchMetaFromNetwork(addons, type, id)
        if (resolved != null && metaCacheMaxEntries > 0 && metaCacheTtlMs > 0L) {
            synchronized(metaCache) {
                metaCache[cacheKey] = CachedMeta(resolved, clockMs())
            }
        }
        resolved
    }

    private suspend fun fetchMetaFromNetwork(
        addons: List<InstalledAddon>,
        type: String,
        id: String
    ): MetaDetail? {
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
                        return detail.copy(
                            videos = if (needsVideos && cinemetaDetail.videos.isNotEmpty()) cinemetaDetail.videos else detail.videos,
                            trailers = if (needsTrailers && cinemetaDetail.trailers.isNotEmpty()) cinemetaDetail.trailers else detail.trailers,
                            trailerStreams = if (needsTrailers && cinemetaDetail.trailerStreams.isNotEmpty()) cinemetaDetail.trailerStreams else detail.trailerStreams,
                            imdbId = detail.imdbId ?: cinemetaDetail.imdbId
                        )
                    }
                }
                return detail
            }
        }

        // Fallback to official Cinemeta if the user uninstalled/moved it or addon returned empty
        return fetchCinemetaMeta(type, id)
    }

    private suspend fun fetchCinemetaMeta(type: String, id: String): MetaDetail? {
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

    suspend fun probeStreams(
        addons: List<InstalledAddon>,
        type: String,
        videoId: String,
        alternateVideoId: String? = null,
        perAddonTimeoutMs: Long = 3_500L,
        hdGraceWindowMs: Long = 900L
    ): StreamProbeResponse = coroutineScope {
        val candidateIds = listOfNotNull(
            videoId.takeIf { it.isNotBlank() },
            alternateVideoId?.takeIf { it.isNotBlank() && it != videoId }
        )
        if (candidateIds.isEmpty()) {
            return@coroutineScope StreamProbeResponse(
                groups = emptyList(),
                hadDefinitiveSuccess = false,
                wasRateLimited = false
            )
        }

        val addonsWithCandidates = addons.mapNotNull { addon ->
            val supportedIds = candidateIds.filter { addon.manifest.supportsResource("stream", type, it) }
            if (supportedIds.isEmpty()) null else addon to supportedIds
        }
        if (addonsWithCandidates.isEmpty()) {
            return@coroutineScope StreamProbeResponse(
                groups = emptyList(),
                hadDefinitiveSuccess = false,
                wasRateLimited = false
            )
        }

        data class AddonProbeOutcome(
            val group: RawAddonStreams,
            val succeeded: Boolean,
            val rateLimited: Boolean
        )

        val channel = Channel<AddonProbeOutcome?>(Channel.UNLIMITED)
        val jobs = addonsWithCandidates.map { (addon, supportedIds) ->
            launch(Dispatchers.IO) {
                val outcome = runCatching {
                    val addonName = addon.manifest.name.ifBlank { addon.manifest.id }
                    val base = addon.baseUrl
                    if (base.isBlank()) return@runCatching null

                    var bestStreams: List<StreamItem> = emptyList()
                    var addonSucceeded = false
                    var addonRateLimited = false

                    for (candidateId in supportedIds) {
                        val encodedId = encodePathSegment(candidateId)
                        val (code, body) = getStringWithStatus("$base/stream/$type/$encodedId.json")
                        if (code == 429) {
                            addonRateLimited = true
                            continue
                        }
                        if (body == null) continue

                        addonSucceeded = true
                        val parsed = parseStreamsLenient(body, json)
                        if (parsed.isNotEmpty() && bestStreams.isEmpty()) {
                            bestStreams = parsed
                        }
                        if (parsed.any { it.isHttpPlayable }) {
                            bestStreams = parsed
                            break
                        }
                    }

                    AddonProbeOutcome(
                        group = RawAddonStreams(addonName = addonName, streams = bestStreams),
                        succeeded = addonSucceeded,
                        rateLimited = addonRateLimited
                    )
                }.getOrNull()
                channel.trySend(outcome)
            }
        }

        val outcomes = mutableListOf<AddonProbeOutcome>()
        val wallStartMs = System.currentTimeMillis()
        var hasUniversalMatch = false
        var firstAnyHdAtMs: Long? = null
        var received = 0

        try {
            while (received < jobs.size) {
                val now = System.currentTimeMillis()
                val remainingOverall = perAddonTimeoutMs - (now - wallStartMs)
                val remaining = if (firstAnyHdAtMs != null) {
                    minOf(remainingOverall, hdGraceWindowMs - (now - firstAnyHdAtMs))
                } else {
                    remainingOverall
                }
                if (remaining <= 0L) break

                val result = withTimeoutOrNull(remaining) { channel.receiveCatching() } ?: break
                received++
                val next = result.getOrNull()
                if (next != null) {
                    outcomes += next
                    val caps = StreamAvailabilityFilter.extractCapabilities(listOf(next.group))
                    val isUniversal = caps.any { cap ->
                        !cap.isBadQuality &&
                            !cap.isUncached &&
                            (cap.quality == StreamQualityTier.UHD_4K || cap.quality == StreamQualityTier.HD_1080P) &&
                            (cap.language == StreamLanguageTag.FRENCH || cap.language == StreamLanguageTag.MULTI)
                    }
                    if (isUniversal) {
                        hasUniversalMatch = true
                        break
                    }
                    if (firstAnyHdAtMs == null && caps.any { cap ->
                            !cap.isBadQuality &&
                                !cap.isUncached &&
                                (cap.quality == StreamQualityTier.UHD_4K || cap.quality == StreamQualityTier.HD_1080P)
                        }
                    ) {
                        firstAnyHdAtMs = System.currentTimeMillis()
                    }
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
            channel.close()
        }

        StreamProbeResponse(
            groups = outcomes.map { it.group },
            hadDefinitiveSuccess = outcomes.any { it.succeeded },
            wasRateLimited = if (hasUniversalMatch) false else outcomes.any { it.rateLimited }
        )
    }

    suspend fun fetchSubtitles(
        addons: List<InstalledAddon>,
        type: String,
        videoId: String,
        filename: String? = null,
        videoSize: Long? = null,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH
    ): List<SubtitleOption> = coroutineScope {
        val subAddons = addons.filter { addon ->
            addon.manifest.supportsResource("subtitles", type, videoId)
        }
        val hasExtras = (videoSize != null && videoSize > 0L) || !filename.isNullOrBlank()

        val collected = subAddons.map { addon ->
            async(Dispatchers.IO) {
                val base = addon.baseUrl
                if (base.isBlank()) return@async emptyList()
                withTimeoutOrNull(5_000L) {
                    runCatching {
                        val primaryUrl = buildSubtitlesUrl(
                            baseUrl = base,
                            type = type,
                            videoId = videoId,
                            filename = filename,
                            videoSize = videoSize
                        )
                        val addonName = addon.manifest.name.ifBlank { "Sous-titres" }
                        val primaryItems = parseSubtitlesList(getString(primaryUrl), addonName, preferredLanguage)
                        if (primaryItems.isNotEmpty() || !hasExtras) {
                            primaryItems
                        } else {
                            val fallbackUrl = buildSubtitlesUrl(baseUrl = base, type = type, videoId = videoId)
                            parseSubtitlesList(getString(fallbackUrl), addonName, preferredLanguage)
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

    private fun parseSubtitlesList(
        body: String?,
        addonName: String,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH
    ): List<SubtitleOption> {
        if (body.isNullOrBlank()) return emptyList()
        return json.decodeFromString<SubtitlesResponse>(body).subtitles.mapNotNull { sub ->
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
    }

    private suspend fun getString(url: String): String? = getStringWithStatus(url).second

    private suspend fun getStringWithStatus(url: String): Pair<Int, String?> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()
        return suspendCancellableCoroutine { cont ->
            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) {
                        cont.resume(-1 to null)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use { res ->
                            val body = if (res.isSuccessful) res.body?.string() else null
                            res.code to body
                        }
                    }.getOrDefault(-1 to null)
                    if (cont.isActive) {
                        cont.resume(result)
                    }
                }
            })
        }
    }

    companion object {
        fun encodePathSegment(raw: String): String =
            URLEncoder.encode(raw, "UTF-8").replace("+", "%20")

        fun buildSubtitlesUrl(
            baseUrl: String,
            type: String,
            videoId: String,
            filename: String? = null,
            videoSize: Long? = null
        ): String {
            val cleanBase = baseUrl.trimEnd('/')
            val encodedId = encodePathSegment(videoId)
            val extras = buildList {
                if (videoSize != null && videoSize > 0L) {
                    add("videoSize=$videoSize")
                }
                val cleanFilename = filename?.trim()?.takeIf { it.isNotEmpty() }
                if (cleanFilename != null) {
                    add("filename=${encodePathSegment(cleanFilename)}")
                }
            }
            return if (extras.isEmpty()) {
                "$cleanBase/subtitles/$type/$encodedId.json"
            } else {
                "$cleanBase/subtitles/$type/$encodedId/${extras.joinToString("&")}.json"
            }
        }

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
