package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.model.StreamFetchResult
import io.freeflix.tv.data.model.StreamItem
import io.freeflix.tv.data.model.StreamOption
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredQuality
import java.util.Locale
import kotlin.math.roundToInt

object StreamSelector {

    private val cachedMarkers = listOf(
        "[rd+]", "[ad+]", "[tb+]", "[pm+]", "[dl+]", "[oc+]", "[ed+]",
        "⚡", "cached", "instant"
    )
    private val uncachedMarkers = listOf(
        "[rd download]", "[ad download]", "[tb download]", "[pm download]",
        "⏳", "uncached", "download to debrid"
    )
    private val badQualityRegex = Regex(
        """(?<![a-z0-9])(hdcam|camrip|cam|telesync|tsrip|hdts|telecine|workprint|screener|dvdscr|3d-sbs|hsbs)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )
    private val telesyncRegex = Regex(
        """(?<![a-z0-9])ts(?=[.\s\]\)_-](?:[a-z0-9]|$))""",
        RegexOption.IGNORE_CASE
    )
    private val frenchAudioRegex = Regex(
        """(?<![a-z0-9])(truefrench|vff|vfq|vfi|french|français|francais|vf)(?![a-z0-9])|🇫🇷""",
        RegexOption.IGNORE_CASE
    )
    private val multiVostfrRegex = Regex(
        """(?<![a-z0-9])(multi|vostfr|subfrench|subfr)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )
    private val englishRegex = Regex(
        """(?<![a-z0-9])(eng|english)(?![a-z0-9])|🇬🇧|🇺🇸""",
        RegexOption.IGNORE_CASE
    )
    private val foreignNonFrNonEnRegex = Regex(
        """(?<![a-z0-9])(italian|ita|spanish|esp|latino|castellano|german|ger|hindi|russian|rus|tamil|telugu|polish|turkish|arabic)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )

    private val sizeRegex = Regex("""(\d+(?:[.,]\d+)?)\s*(gb|gib|mb|mib)""", RegexOption.IGNORE_CASE)

    fun rankStreams(
        rawGroups: List<RawAddonStreams>,
        preferredQuality: PreferredQuality,
        preferredAudioMode: PreferredAudioMode
    ): StreamFetchResult {
        var skippedP2p = 0
        val options = mutableListOf<StreamOption>()

        for (group in rawGroups) {
            for (stream in group.streams) {
                if (!stream.isHttpPlayable) {
                    if (!stream.infoHash.isNullOrBlank()) skippedP2p++
                    continue
                }
                if (stream.behaviorHints?.notWebReady == true && stream.url.isNullOrBlank()) {
                    continue
                }
                options += scoreStream(stream, group.addonName, preferredQuality, preferredAudioMode)
            }
        }

        val deduplicated = options
            .distinctBy { it.stream.url }
            .sortedByDescending { it.score }
        val queriedAddons = rawGroups
            .map { it.addonName.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        return StreamFetchResult(
            options = deduplicated,
            skippedP2pCount = skippedP2p,
            queriedAddons = queriedAddons
        )
    }

    fun scoreStream(
        stream: StreamItem,
        addonName: String,
        preferredQuality: PreferredQuality,
        preferredAudioMode: PreferredAudioMode
    ): StreamOption {
        val rawCombined = listOfNotNull(
            stream.name,
            stream.title,
            stream.description,
            stream.behaviorHints?.filename
        ).joinToString(" ")
        val text = " ${rawCombined.lowercase(Locale.ROOT)} "

        var score = 0

        val isUncached = uncachedMarkers.any { text.contains(it) }
        val isCached = !isUncached && cachedMarkers.any { text.contains(it) }
        if (isCached) score += 120
        if (isUncached) score -= 220

        if (badQualityRegex.containsMatchIn(rawCombined) ||
            (telesyncRegex.containsMatchIn(rawCombined) && !rawCombined.trimEnd().endsWith(".ts", ignoreCase = true))
        ) {
            score -= 500
        }

        val is4k = text.contains("2160p") || text.contains("4k") || text.contains("uhd")
        val is1080p = text.contains("1080p") || text.contains("fhd")
        val is720p = text.contains("720p")
        val is480p = text.contains("480p") || text.contains("sd")

        val qualityLabel = when {
            is4k -> "4K"
            is1080p -> "1080p"
            is720p -> "720p"
            is480p -> "480p"
            else -> "HD"
        }

        score += when (preferredQuality) {
            PreferredQuality.UHD_4K -> when {
                is4k -> 100
                is1080p -> 75
                is720p -> 45
                is480p -> 15
                else -> 35
            }
            PreferredQuality.HD_1080P -> when {
                is1080p -> 100
                is720p -> 65
                is4k -> 55
                is480p -> 20
                else -> 40
            }
        }

        val hasMultiOrVostfr = multiVostfrRegex.containsMatchIn(rawCombined)
        val hasFrenchOnly = frenchAudioRegex.containsMatchIn(rawCombined) && !hasMultiOrVostfr
        val hasEnglish = englishRegex.containsMatchIn(rawCombined)
        val hasOtherForeign = foreignNonFrNonEnRegex.containsMatchIn(rawCombined) &&
            !hasMultiOrVostfr && !hasEnglish

        val languageLabel = when {
            text.contains("vostfr") || text.contains("subfrench") -> "VOSTFR"
            text.contains("multi") -> "MULTI"
            hasFrenchOnly -> "VF"
            hasEnglish -> "VO"
            hasOtherForeign -> "Autre langue"
            else -> if (preferredAudioMode == PreferredAudioMode.VOSTFR) "VO" else "Auto"
        }

        score += when (preferredAudioMode) {
            PreferredAudioMode.VOSTFR -> when {
                text.contains("vostfr") || text.contains("subfrench") -> 55
                hasMultiOrVostfr -> 45
                hasEnglish -> 40
                hasFrenchOnly -> -15
                hasOtherForeign -> -90
                else -> 20 // Most unlabeled Debrid releases are original English audio
            }
            PreferredAudioMode.VF -> when {
                hasFrenchOnly -> 70
                text.contains("multi") -> 55
                hasEnglish -> 10
                hasOtherForeign -> -90
                else -> 5
            }
        }

        if (text.contains("remux") || text.contains("bluray") || text.contains("blu-ray") ||
            text.contains("web-dl") || text.contains("webrip")
        ) {
            score += 15
        }
        if (text.contains("hdr") || text.contains("dolby vision") || text.contains(" dv ")) {
            score += 10
        }

        val sizeGb = extractSizeGb(stream, rawCombined)
        if (sizeGb != null) {
            score += when {
                sizeGb in 2.5..35.0 -> 10
                sizeGb > 80.0 -> -12
                sizeGb < 0.35 -> -15
                else -> 0
            }
        }

        val sizeLabel = sizeGb?.let { gb ->
            if (gb >= 1.0) String.format(Locale.US, "%.1f Go", gb)
            else "${(gb * 1024).roundToInt()} Mo"
        }

        val shortParts = listOfNotNull(
            qualityLabel,
            languageLabel,
            sizeLabel,
            if (isCached) "Instantané" else null
        )

        return StreamOption(
            stream = stream,
            addonName = addonName,
            score = score,
            qualityLabel = qualityLabel,
            languageLabel = languageLabel,
            sizeLabel = sizeLabel,
            isCachedDebrid = isCached,
            displayTitle = shortParts.joinToString(" · ")
        )
    }

    private fun extractSizeGb(stream: StreamItem, rawCombined: String): Double? {
        val bytes = stream.behaviorHints?.videoSize
        if (bytes != null && bytes > 0L) {
            return bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        }
        val match = sizeRegex.find(rawCombined) ?: return null
        val numeric = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase(Locale.ROOT)
        return if (unit.startsWith("m")) numeric / 1024.0 else numeric
    }
}
