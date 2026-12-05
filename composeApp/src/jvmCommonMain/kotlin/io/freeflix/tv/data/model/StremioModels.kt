package io.freeflix.tv.data.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class LinkCreateEnvelope(
    val result: LinkCodeResult? = null,
    val error: StremioError? = null
)

@Serializable
data class LinkCodeResult(
    val success: Boolean = false,
    val code: String = "",
    val link: String = "",
    val qrcode: String = ""
)

@Serializable
data class LinkReadEnvelope(
    val result: LinkReadResult? = null,
    val authKey: String? = null,
    val error: StremioError? = null
)

@Serializable
data class LinkReadResult(
    val success: Boolean = false,
    val authKey: String? = null,
    val user: StremioUser? = null
)

@Serializable
data class LoginEnvelope(
    val result: LoginResult? = null,
    val error: StremioError? = null
)

@Serializable
data class LoginResult(
    val authKey: String = "",
    val user: StremioUser? = null
)

@Serializable
data class StremioUser(
    @SerialName("_id") val id: String = "",
    val email: String = "",
    val fullname: String? = null
)

@Serializable
data class StremioError(
    val code: Int? = null,
    val message: String? = null
)

@Serializable
data class AddonCollectionEnvelope(
    val result: AddonCollectionResult? = null,
    val error: StremioError? = null
)

@Serializable
data class AddonCollectionResult(
    val addons: List<InstalledAddon> = emptyList(),
    val lastModified: String? = null
)

@Serializable
data class InstalledAddon(
    val transportUrl: String = "",
    val manifest: AddonManifest = AddonManifest()
) {
    /** Base URL without trailing `/manifest.json` or trailing slash. */
    val baseUrl: String
        get() = transportUrl
            .trim()
            .removeSuffix("/manifest.json")
            .removeSuffix("manifest.json")
            .trimEnd('/')
}

@Serializable
data class AddonManifest(
    val id: String = "",
    val name: String = "",
    val version: String = "",
    val description: String? = null,
    val logo: String? = null,
    val types: List<String> = emptyList(),
    val idPrefixes: List<String> = emptyList(),
    val catalogs: List<CatalogDefinition> = emptyList(),
    val resources: List<AddonResource> = emptyList()
) {
    fun supportsResource(resourceName: String, type: String, itemId: String): Boolean {
        val matchingResources = resources.filter { it.name == resourceName }
        if (matchingResources.isEmpty()) return false
        return matchingResources.any { matchingResource ->
            val allowedTypes = matchingResource.types ?: types
            if (allowedTypes.isNotEmpty() && type !in allowedTypes) return@any false

            if (resourceName != "catalog") {
                val prefixes = matchingResource.idPrefixes ?: idPrefixes
                if (prefixes.isNotEmpty() && prefixes.none { itemId.startsWith(it) }) return@any false
            }

            true
        }
    }
}

/**
 * Stremio manifests mix plain string resources (`"catalog"`) and object resources
 * (`{"name":"meta","types":["movie"],"idPrefixes":["tt"]}`) inside the same JSON array.
 */
@Serializable(with = AddonResourceSerializer::class)
data class AddonResource(
    val name: String,
    val types: List<String>? = null,
    val idPrefixes: List<String>? = null
)

object AddonResourceSerializer : KSerializer<AddonResource> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("AddonResource")

    override fun deserialize(decoder: Decoder): AddonResource {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("AddonResourceSerializer only supports JSON")
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> AddonResource(name = element.content)
            is JsonObject -> {
                val obj = element.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                val types = (obj["types"] as? JsonArray)?.mapNotNull {
                    (it as? JsonPrimitive)?.content
                }
                val prefixes = (obj["idPrefixes"] as? JsonArray)?.mapNotNull {
                    (it as? JsonPrimitive)?.content
                }
                AddonResource(name = name, types = types, idPrefixes = prefixes)
            }
            else -> AddonResource(name = "")
        }
    }

    override fun serialize(encoder: Encoder, value: AddonResource) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("AddonResourceSerializer only supports JSON")
        val obj = buildJsonObject {
            put("name", value.name)
            value.types?.let { list ->
                put("types", kotlinx.serialization.json.JsonArray(list.map { JsonPrimitive(it) }))
            }
            value.idPrefixes?.let { list ->
                put("idPrefixes", kotlinx.serialization.json.JsonArray(list.map { JsonPrimitive(it) }))
            }
        }
        jsonEncoder.encodeJsonElement(obj)
    }
}

@Serializable
data class CatalogExtra(
    val name: String = "",
    val isRequired: Boolean = false,
    val options: List<String>? = null
)

@Serializable
data class CatalogDefinition(
    val type: String = "",
    val id: String = "",
    val name: String? = null,
    val extra: List<CatalogExtra> = emptyList(),
    val extraRequired: List<String> = emptyList()
) {
    val supportsSearch: Boolean
        get() = extra.any { it.name == "search" }

    val isSearchOnly: Boolean
        get() = extra.any { it.name == "search" && it.isRequired } ||
            extraRequired.contains("search")
}

@Serializable
data class DatastoreGetEnvelope(
    val result: List<LibraryItem> = emptyList(),
    val error: StremioError? = null
)

@Serializable
data class DatastorePutEnvelope(
    val result: kotlinx.serialization.json.JsonElement? = null,
    val error: StremioError? = null
)

@Serializable
data class LibraryItem(
    @SerialName("_id") val id: String = "",
    val name: String = "",
    val type: String = "movie",
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val posterShape: String? = "poster",
    val removed: Boolean = false,
    val temp: Boolean = false,
    @SerialName("_ctime") val ctime: String? = null,
    @SerialName("_mtime") val mtime: String? = null,
    val state: LibraryState = LibraryState()
)

@Serializable
data class LibraryState(
    val lastWatched: String? = null,
    val timeWatched: Long = 0L,
    val timeOffset: Long = 0L,
    val overallTimeWatched: Long = 0L,
    val timesWatched: Int = 0,
    val flaggedWatched: Int = 0,
    val duration: Long = 0L,
    @SerialName("video_id") val videoId: String? = null,
    val watched: String? = null,
    val noNotif: Boolean = false,
    val season: Int = 0,
    val episode: Int = 0
)

@Serializable
data class CatalogResponse(
    val metas: List<MetaPreview> = emptyList()
)

@Serializable
data class MetaPreview(
    val id: String = "",
    val type: String = "movie",
    val name: String = "",
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val imdbRating: String? = null,
    val genres: List<String> = emptyList(),
    @SerialName("imdb_id") val imdbId: String? = null
) {
    val bestBackdropUrl: String?
        get() = background?.takeIf { it.isNotBlank() } ?: poster?.takeIf { it.isNotBlank() }

    val bestPosterUrl: String?
        get() = poster?.takeIf { it.isNotBlank() } ?: background?.takeIf { it.isNotBlank() }
}

@Serializable
data class MetaResponse(
    val meta: MetaDetail? = null
)

data class CastMember(
    val name: String,
    val character: String? = null,
    val photoUrl: String? = null
)

@Serializable
data class CreditCastItem(
    val name: String = "",
    val character: String? = null,
    @SerialName("profile_path") val profilePath: String? = null
)

/**
 * Cinemeta / third-party meta addons can return `director` as `null`, a single `String`,
 * or an array of `String`s.
 */
object StringOrListSerializer : KSerializer<List<String>> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("StringOrList")

    override fun deserialize(decoder: Decoder): List<String> {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("StringOrListSerializer only supports JSON")
        return when (val el = jsonDecoder.decodeJsonElement()) {
            is JsonNull -> emptyList()
            is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
            is JsonArray -> el.mapNotNull { item ->
                (item as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            }
            else -> emptyList()
        }
    }

    override fun serialize(encoder: Encoder, value: List<String>) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("StringOrListSerializer only supports JSON")
        jsonEncoder.encodeJsonElement(JsonArray(value.map { JsonPrimitive(it) }))
    }
}

@Serializable
data class TrailerRef(
    val source: String = "",
    val type: String? = null
)

@Serializable
data class TrailerStreamItem(
    val title: String? = null,
    val ytId: String? = null
)

@Serializable
data class MetaDetail(
    val id: String = "",
    val type: String = "movie",
    val name: String = "",
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val imdbRating: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    val runtime: String? = null,
    val genres: List<String> = emptyList(),
    val country: String? = null,
    val language: String? = null,
    @SerialName("original_language") val originalLanguage: String? = null,
    val cast: List<String> = emptyList(),
    @Serializable(with = StringOrListSerializer::class) val director: List<String> = emptyList(),
    @SerialName("credits_cast") val creditsCast: List<CreditCastItem> = emptyList(),
    val trailers: List<TrailerRef> = emptyList(),
    val trailerStreams: List<TrailerStreamItem> = emptyList(),
    val videos: List<EpisodeVideo> = emptyList()
) {
    val bestBackdropUrl: String?
        get() = background?.takeIf { it.isNotBlank() } ?: poster?.takeIf { it.isNotBlank() }

    val bestPosterUrl: String?
        get() = poster?.takeIf { it.isNotBlank() } ?: background?.takeIf { it.isNotBlank() }

    fun canonicalImdbId(): String? {
        val fromField = imdbId?.trim()?.takeIf { it.startsWith("tt", ignoreCase = true) }
        if (fromField != null) return fromField
        return id.trim().takeIf { it.startsWith("tt", ignoreCase = true) }
    }

    fun trailerYoutubeIds(): List<String> {
        val validYtId = Regex("^[A-Za-z0-9_-]{6,20}$")
        val primaryTrailers = trailers
            .filter { it.type.equals("Trailer", ignoreCase = true) }
            .map { it.source.trim() }
        val otherTrailers = trailers
            .filterNot { it.type.equals("Trailer", ignoreCase = true) }
            .map { it.source.trim() }
        val streamTrailers = trailerStreams
            .mapNotNull { it.ytId?.trim() }

        return (primaryTrailers + otherTrailers + streamTrailers)
            .filter { validYtId.matches(it) }
            .distinct()
    }

    fun isFrenchOriginal(): Boolean {
        val orig = originalLanguage?.trim()?.takeIf { it.isNotEmpty() }
        if (orig != null) {
            return isFrenchLanguageToken(orig)
        }
        val firstLang = language?.split(',', ';', '/')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        if (firstLang != null) {
            return isFrenchLanguageToken(firstLang)
        }
        val firstCountry = country?.split(',', ';', '/')?.firstOrNull()?.trim()?.lowercase()
        return firstCountry == "france"
    }

    private fun isFrenchLanguageToken(raw: String): Boolean {
        val token = raw.trim().lowercase()
        return token == "fr" ||
            token == "fre" ||
            token == "fra" ||
            token == "french" ||
            token == "français" ||
            token == "francais" ||
            token.startsWith("fr-") ||
            token.startsWith("fr_")
    }

    fun initialCastMembers(): List<CastMember> {
        if (creditsCast.isNotEmpty()) {
            return creditsCast
                .filter { it.name.isNotBlank() }
                .distinctBy { it.name }
                .take(12)
                .map { item ->
                    val rawPath = item.profilePath?.trim()?.takeIf { it.isNotBlank() }
                    val resolvedUrl = when {
                        rawPath == null -> null
                        rawPath.startsWith("http", ignoreCase = true) -> rawPath
                        rawPath.startsWith("/") -> "https://image.tmdb.org/t/p/w185$rawPath"
                        else -> "https://image.tmdb.org/t/p/w185/$rawPath"
                    }
                    CastMember(
                        name = item.name.trim(),
                        character = item.character?.trim()?.takeIf { it.isNotBlank() },
                        photoUrl = resolvedUrl
                    )
                }
        }
        return cast
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(12)
            .map { CastMember(name = it) }
    }

    fun toPreview(): MetaPreview = MetaPreview(
        id = id,
        type = type,
        name = name,
        poster = poster,
        background = background,
        logo = logo,
        description = description,
        releaseInfo = releaseInfo,
        imdbRating = imdbRating,
        genres = genres,
        imdbId = imdbId ?: canonicalImdbId()
    )
}

@Serializable
data class EpisodeVideo(
    val id: String = "",
    val title: String? = null,
    val name: String? = null,
    val season: Int = 0,
    val episode: Int = 0,
    val released: String? = null,
    val overview: String? = null,
    val thumbnail: String? = null
) {
    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() }
            ?: name?.takeIf { it.isNotBlank() }
            ?: "Épisode $episode"
}

@Serializable
data class StreamResponse(
    val streams: List<StreamItem> = emptyList()
)

object FlexibleLongSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("FlexibleLong")

    override fun deserialize(decoder: Decoder): Long? {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("FlexibleLongSerializer only supports JSON")
        return when (val el = jsonDecoder.decodeJsonElement()) {
            is JsonNull -> null
            is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
            }
            else -> null
        }
    }

    override fun serialize(encoder: Encoder, value: Long?) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("FlexibleLongSerializer only supports JSON")
        jsonEncoder.encodeJsonElement(value?.let { JsonPrimitive(it) } ?: JsonNull)
    }
}

object FlexibleStringMapSerializer : KSerializer<Map<String, String>> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("FlexibleStringMap")

    override fun deserialize(decoder: Decoder): Map<String, String> {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("FlexibleStringMapSerializer only supports JSON")
        return when (val el = jsonDecoder.decodeJsonElement()) {
            is JsonNull -> emptyMap()
            is JsonObject -> buildMap {
                for ((k, v) in el) {
                    if (v is JsonPrimitive && v !is JsonNull) {
                        val s = v.contentOrNull
                        if (s != null) put(k, s)
                    }
                }
            }
            else -> emptyMap()
        }
    }

    override fun serialize(encoder: Encoder, value: Map<String, String>) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("FlexibleStringMapSerializer only supports JSON")
        jsonEncoder.encodeJsonElement(
            buildJsonObject {
                value.forEach { (k, v) -> put(k, v) }
            }
        )
    }
}

@Serializable
data class StreamBehaviorHints(
    val filename: String? = null,
    @Serializable(with = FlexibleLongSerializer::class) val videoSize: Long? = null,
    val notWebReady: Boolean = false,
    val bingeGroup: String? = null,
    val proxyHeaders: ProxyHeaders? = null
)

@Serializable
data class ProxyHeaders(
    @Serializable(with = FlexibleStringMapSerializer::class) val request: Map<String, String> = emptyMap(),
    @Serializable(with = FlexibleStringMapSerializer::class) val response: Map<String, String> = emptyMap()
)

@Serializable
data class StreamItem(
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val url: String? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val behaviorHints: StreamBehaviorHints? = null
) {
    val isHttpPlayable: Boolean
        get() {
            val u = url?.trim() ?: return false
            return u.startsWith("http://", ignoreCase = true) ||
                u.startsWith("https://", ignoreCase = true)
        }
}

data class StreamOption(
    val stream: StreamItem,
    val addonName: String,
    val score: Int,
    val qualityLabel: String,
    val languageLabel: String,
    val sizeLabel: String?,
    val isCachedDebrid: Boolean,
    val displayTitle: String
)

data class StreamFetchResult(
    val options: List<StreamOption>,
    val skippedP2pCount: Int,
    val queriedAddons: List<String> = emptyList()
)

@Serializable
data class SubtitlesResponse(
    val subtitles: List<SubtitleItem> = emptyList()
)

@Serializable
data class SubtitleItem(
    val id: String = "",
    val url: String = "",
    val lang: String = ""
)

data class SubtitleOption(
    val id: String,
    val url: String,
    val langCode: String,
    val displayLabel: String,
    val addonName: String,
    val isFrench: Boolean
)
