package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.StreamItem
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class StreamQualityTier {
    UHD_4K,
    HD_1080P,
    HD_720P,
    SD,
    UNKNOWN
}

@Serializable
enum class StreamLanguageTag {
    FRENCH,
    MULTI,
    VOSTFR,
    ENGLISH,
    OTHER_FOREIGN,
    UNDEFINED
}

@Serializable
data class StreamCapability(
    val quality: StreamQualityTier,
    val language: StreamLanguageTag,
    val isBadQuality: Boolean = false,
    val isUncached: Boolean = false
)

@Serializable
data class TitleAvailabilityRecord(
    val key: String,
    val capabilities: List<StreamCapability>,
    val checkedAtMs: Long,
    val addonsFingerprint: String
)

object StreamAvailabilityFilter {

    internal val uncachedMarkers = listOf(
        "[rd download]", "[ad download]", "[tb download]", "[pm download]",
        "⏳", "uncached", "download to debrid"
    )

    internal val badQualityRegex = Regex(
        """(?<![a-z0-9])(hdcam|camrip|cam|telesync|tsrip|hdts|telecine|workprint|screener|dvdscr|3d-sbs|hsbs)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )

    internal val telesyncRegex = Regex(
        """(?<![a-z0-9])ts(?=[.\s\]\)_-](?:[a-z0-9]|$))""",
        RegexOption.IGNORE_CASE
    )

    internal val tsContainerExtensionRegex = Regex(
        """\.ts(?=\r?\n|$)""",
        RegexOption.IGNORE_CASE
    )

    internal val sdQualityRegex = Regex(
        """(?<![a-z0-9])(480p|sd|sdtv)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )

    internal val vostfrRegex = Regex(
        """(?<![a-z0-9])(vostfr|subfrench|subfr)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )

    // Excludes subtitle-only tags such as MULTiSUBS or Multi-Sub
    internal val multiAudioRegex = Regex(
        """(?<![a-z0-9])multi(?![a-z0-9]|[-_.\s]?subs?)""",
        RegexOption.IGNORE_CASE
    )

    internal val frenchDubWordRegex = Regex(
        """(?iu)(?<![a-z0-9])(truefrench|vff|vfq|vfi|vf2|vfb|french|français|francais|vf)(?![a-z0-9])|[\[(|/]fr[\])|/]"""
    )

    internal val englishRegex = Regex(
        """(?<![a-z0-9])(eng|english)(?![a-z0-9])|🇬🇧|🇺🇸""",
        RegexOption.IGNORE_CASE
    )

    internal val otherForeignRegex = Regex(
        """(?<![a-z0-9])(italian|ita|spanish|esp|latino|castellano|german|ger|hindi|russian|rus|tamil|telugu|polish|turkish|arabic)(?![a-z0-9])|🇪🇸|🇩🇪|🇮🇹|🇷🇺|🇵🇱|🇹🇷|🇮🇳|🇧🇷|🇵🇹""",
        RegexOption.IGNORE_CASE
    )

    fun extractCapability(stream: StreamItem): StreamCapability {
        val rawCombined = listOfNotNull(
            stream.name,
            stream.title,
            stream.description,
            stream.behaviorHints?.filename
        ).joinToString(" ")
        val text = " ${rawCombined.lowercase(Locale.ROOT)} "

        val hasTsContainerExt = listOfNotNull(
            stream.title,
            stream.description,
            stream.behaviorHints?.filename
        ).any { part -> tsContainerExtensionRegex.containsMatchIn(part.trimEnd()) }
        val isUncached = uncachedMarkers.any { text.contains(it) }
        val isBadQuality = badQualityRegex.containsMatchIn(rawCombined) ||
            (telesyncRegex.containsMatchIn(rawCombined) && !hasTsContainerExt)

        val quality = when {
            text.contains("2160p") || text.contains("4k") || text.contains("uhd") -> StreamQualityTier.UHD_4K
            text.contains("1080p") || text.contains("fhd") -> StreamQualityTier.HD_1080P
            text.contains("720p") -> StreamQualityTier.HD_720P
            sdQualityRegex.containsMatchIn(rawCombined) -> StreamQualityTier.SD
            else -> StreamQualityTier.UNKNOWN
        }

        val hasVostfr = vostfrRegex.containsMatchIn(rawCombined)
        val hasMultiAudio = multiAudioRegex.containsMatchIn(rawCombined)
        val hasFrenchDubWord = frenchDubWordRegex.containsMatchIn(rawCombined)
        val hasFrenchFlag = rawCombined.contains("🇫🇷")
        val hasFrenchAudio = hasFrenchDubWord || (hasFrenchFlag && !hasVostfr)
        val hasEnglish = englishRegex.containsMatchIn(rawCombined)
        val hasOtherForeign = otherForeignRegex.containsMatchIn(rawCombined)

        val language = when {
            hasVostfr && !hasFrenchDubWord && !hasMultiAudio -> StreamLanguageTag.VOSTFR
            hasMultiAudio && (hasFrenchAudio || !hasOtherForeign) -> StreamLanguageTag.MULTI
            hasFrenchAudio -> StreamLanguageTag.FRENCH
            hasEnglish -> StreamLanguageTag.ENGLISH
            hasOtherForeign -> StreamLanguageTag.OTHER_FOREIGN
            else -> StreamLanguageTag.UNDEFINED
        }

        return StreamCapability(
            quality = quality,
            language = language,
            isBadQuality = isBadQuality,
            isUncached = isUncached
        )
    }

    fun extractCapabilities(rawGroups: List<RawAddonStreams>): List<StreamCapability> {
        val caps = mutableListOf<StreamCapability>()
        for (group in rawGroups) {
            for (stream in group.streams) {
                if (!stream.isHttpPlayable) continue
                caps += extractCapability(stream)
            }
        }
        return caps.distinct()
    }

    fun matchesProfile(
        capabilities: List<StreamCapability>,
        audioMode: PreferredAudioMode,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH
    ): Boolean {
        return capabilities.any { cap ->
            if (cap.isBadQuality || cap.isUncached) return@any false
            val isHdOrBetter = cap.quality == StreamQualityTier.UHD_4K ||
                cap.quality == StreamQualityTier.HD_1080P
            if (!isHdOrBetter) return@any false

            when (audioMode) {
                PreferredAudioMode.VF ->
                    if (preferredLanguage == PreferredLanguage.FRENCH) {
                        cap.language == StreamLanguageTag.FRENCH ||
                            cap.language == StreamLanguageTag.MULTI
                    } else {
                        true
                    }
                PreferredAudioMode.VOSTFR,
                PreferredAudioMode.ORIGINAL_ONLY ->
                    cap.language != StreamLanguageTag.OTHER_FOREIGN
            }
        }
    }

    fun filterLabel(
        audioMode: PreferredAudioMode,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH
    ): String = when (audioMode) {
        PreferredAudioMode.VF ->
            if (preferredLanguage == PreferredLanguage.FRENCH) {
                "VF · 1080p+"
            } else {
                "${preferredLanguage.iso639_1.uppercase()} · 1080p+"
            }
        PreferredAudioMode.VOSTFR ->
            if (preferredLanguage == PreferredLanguage.FRENCH) {
                "VOSTFR · 1080p+"
            } else {
                "VO+${preferredLanguage.iso639_1.uppercase()} · 1080p+"
            }
        PreferredAudioMode.ORIGINAL_ONLY -> "VO · 1080p+"
    }

    fun canonicalAvailabilityKey(
        type: String,
        id: String,
        imdbId: String? = null
    ): String {
        val canonical = imdbId?.trim()?.takeIf { it.isNotBlank() } ?: id.trim()
        return "$type:$canonical"
    }

    fun probeIdsFor(preview: MetaPreview): Pair<String, String?> {
        val canonical = preview.imdbId?.trim()?.takeIf { it.isNotBlank() } ?: preview.id.trim()
        val alt = preview.id.trim().takeIf { it.isNotBlank() && it != canonical }
        return if (preview.type == "series") {
            "$canonical:1:1" to alt?.let { "$it:1:1" }
        } else {
            canonical to alt
        }
    }
}
