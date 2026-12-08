package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.model.StreamFetchResult
import io.freeflix.tv.data.model.StreamItem
import io.freeflix.tv.data.model.StreamOption
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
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
    private val spanishRegex = Regex(
        """(?<![a-z0-9])(spanish|español|espanol|esp|spa|castellano|latino|lat)(?![a-z0-9])|🇪🇸|🇲🇽""",
        RegexOption.IGNORE_CASE
    )
    private val germanRegex = Regex(
        """(?<![a-z0-9])(german|deutsch|ger|deu)(?![a-z0-9])|🇩🇪|🇦🇹""",
        RegexOption.IGNORE_CASE
    )
    private val italianRegex = Regex(
        """(?<![a-z0-9])(italian|italiano|ita)(?![a-z0-9])|🇮🇹""",
        RegexOption.IGNORE_CASE
    )
    private val portugueseRegex = Regex(
        """(?<![a-z0-9])(portuguese|português|portugues|por|pt-br|ptbr|dublado)(?![a-z0-9])|🇵🇹|🇧🇷""",
        RegexOption.IGNORE_CASE
    )
    private val extraForeignRegex = Regex(
        """(?<![a-z0-9])(hindi|russian|rus|tamil|telugu|polish|turkish|arabic)(?![a-z0-9])""",
        RegexOption.IGNORE_CASE
    )

    private val sizeRegex = Regex("""(\d+(?:[.,]\d+)?)\s*(gb|gib|mb|mib)""", RegexOption.IGNORE_CASE)
    private val dvRegex = Regex("""(?<![a-z0-9])(dolby[\s._-]*vision|dovi|dv)(?![a-z0-9])""", RegexOption.IGNORE_CASE)
    private val hdr10Regex = Regex("""(?<![a-z0-9])hdr10\+?(?![a-z0-9])""", RegexOption.IGNORE_CASE)

    fun isDolbyVisionStream(rawText: String): Boolean = dvRegex.containsMatchIn(rawText)

    fun hasHdr10Fallback(rawText: String): Boolean = hdr10Regex.containsMatchIn(rawText)

    fun rankStreams(
        rawGroups: List<RawAddonStreams>,
        preferredQuality: PreferredQuality,
        preferredAudioMode: PreferredAudioMode,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH,
        preferredBingeGroup: String? = null,
        avoidDolbyVision: Boolean = false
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
                options += scoreStream(
                    stream = stream,
                    addonName = group.addonName,
                    preferredQuality = preferredQuality,
                    preferredAudioMode = preferredAudioMode,
                    preferredLanguage = preferredLanguage,
                    preferredBingeGroup = preferredBingeGroup,
                    avoidDolbyVision = avoidDolbyVision
                )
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
        preferredAudioMode: PreferredAudioMode,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH,
        preferredBingeGroup: String? = null,
        avoidDolbyVision: Boolean = false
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

        val isBadQuality = badQualityRegex.containsMatchIn(rawCombined) ||
            (telesyncRegex.containsMatchIn(rawCombined) && !rawCombined.trimEnd().endsWith(".ts", ignoreCase = true))
        if (isBadQuality) {
            score -= 500
        }

        val targetBinge = preferredBingeGroup?.trim()?.takeIf { it.isNotEmpty() }
        val streamBinge = stream.behaviorHints?.bingeGroup?.trim()?.takeIf { it.isNotEmpty() }
        if (targetBinge != null && !isUncached && !isBadQuality && streamBinge == targetBinge) {
            score += 85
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

        val hasMulti = text.contains("multi")
        val hasVostfrTag = text.contains("vostfr") || text.contains("subfrench") || text.contains("subfr")
        val hasMultiOrVostfr = hasMulti || hasVostfrTag
        val hasSubTag = text.contains("vost") || text.contains("subbed") || text.contains("hc sub")

        val hasFrench = frenchAudioRegex.containsMatchIn(rawCombined)
        val hasEnglish = englishRegex.containsMatchIn(rawCombined)
        val hasSpanish = spanishRegex.containsMatchIn(rawCombined)
        val hasGerman = germanRegex.containsMatchIn(rawCombined)
        val hasItalian = italianRegex.containsMatchIn(rawCombined)
        val hasPortuguese = portugueseRegex.containsMatchIn(rawCombined)

        val matchesTargetAudio = when (preferredLanguage) {
            PreferredLanguage.FRENCH -> hasFrench
            PreferredLanguage.ENGLISH -> hasEnglish
            PreferredLanguage.SPANISH -> hasSpanish
            PreferredLanguage.GERMAN -> hasGerman
            PreferredLanguage.ITALIAN -> hasItalian
            PreferredLanguage.PORTUGUESE -> hasPortuguese
        }
        val hasTargetDubOnly = matchesTargetAudio && !hasMulti &&
            !(preferredLanguage == PreferredLanguage.FRENCH && hasVostfrTag)

        val hasForeignMarkerOtherThanTargetAndEn = extraForeignRegex.containsMatchIn(rawCombined) ||
            (preferredLanguage != PreferredLanguage.FRENCH && hasFrench) ||
            (preferredLanguage != PreferredLanguage.SPANISH && hasSpanish) ||
            (preferredLanguage != PreferredLanguage.GERMAN && hasGerman) ||
            (preferredLanguage != PreferredLanguage.ITALIAN && hasItalian) ||
            (preferredLanguage != PreferredLanguage.PORTUGUESE && hasPortuguese)

        val hasOtherForeign = hasForeignMarkerOtherThanTargetAndEn && !hasMultiOrVostfr && !hasEnglish && !matchesTargetAudio

        val languageLabel: String
        if (preferredLanguage == PreferredLanguage.FRENCH) {
            languageLabel = when {
                hasVostfrTag -> "VOSTFR"
                hasMulti -> "MULTI"
                hasTargetDubOnly -> "VF"
                hasEnglish -> "VO"
                hasOtherForeign -> "Autre langue"
                else -> if (preferredAudioMode == PreferredAudioMode.VOSTFR ||
                    preferredAudioMode == PreferredAudioMode.ORIGINAL_ONLY
                ) "VO" else "Auto"
            }

            score += when (preferredAudioMode) {
                PreferredAudioMode.VOSTFR -> when {
                    hasVostfrTag -> 55
                    hasMultiOrVostfr -> 45
                    hasEnglish -> 40
                    hasTargetDubOnly -> -15
                    hasOtherForeign -> -90
                    else -> 20
                }
                PreferredAudioMode.VF -> when {
                    hasTargetDubOnly -> 70
                    hasMulti -> 55
                    hasEnglish -> 10
                    hasOtherForeign -> -90
                    else -> 5
                }
                PreferredAudioMode.ORIGINAL_ONLY -> when {
                    hasMulti -> 45
                    hasEnglish -> 45
                    hasVostfrTag -> 25
                    hasTargetDubOnly -> -15
                    hasOtherForeign -> -90
                    else -> 20
                }
            }
        } else {
            val targetBadge = if (preferredLanguage == PreferredLanguage.ENGLISH) {
                "VO"
            } else {
                preferredLanguage.iso639_1.uppercase(Locale.ROOT)
            }
            languageLabel = when {
                hasTargetDubOnly -> targetBadge
                hasMulti -> "MULTI"
                hasEnglish -> "VO"
                hasOtherForeign -> "Autre langue"
                else -> if (preferredAudioMode == PreferredAudioMode.VOSTFR ||
                    preferredAudioMode == PreferredAudioMode.ORIGINAL_ONLY
                ) "VO" else "Auto"
            }

            score += when (preferredAudioMode) {
                PreferredAudioMode.VF -> when {
                    hasTargetDubOnly -> 70
                    hasMulti -> 55
                    hasEnglish -> 10
                    hasOtherForeign -> -90
                    else -> 5
                }
                PreferredAudioMode.VOSTFR -> when {
                    hasMulti -> 50
                    hasTargetDubOnly -> if (preferredLanguage == PreferredLanguage.ENGLISH) 55 else -15
                    hasSubTag -> 45
                    hasEnglish -> 40
                    hasOtherForeign -> -90
                    else -> 20
                }
                PreferredAudioMode.ORIGINAL_ONLY -> when {
                    hasTargetDubOnly -> if (preferredLanguage == PreferredLanguage.ENGLISH) 55 else -15
                    hasMulti -> 45
                    hasEnglish -> 45
                    hasOtherForeign -> -90
                    else -> 20
                }
            }
        }

        if (text.contains("remux") || text.contains("bluray") || text.contains("blu-ray") ||
            text.contains("web-dl") || text.contains("webrip")
        ) {
            score += 15
        }
        val isDv = isDolbyVisionStream(rawCombined)
        val isHdr = text.contains("hdr")
        if (isDv && avoidDolbyVision) {
            score += if (hasHdr10Fallback(rawCombined)) -65 else -180
        } else if (isHdr || isDv) {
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
