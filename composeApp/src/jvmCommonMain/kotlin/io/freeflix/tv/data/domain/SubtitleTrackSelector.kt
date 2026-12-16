package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import java.util.Locale
import kotlin.math.abs

data class ResolvedAudioSubPrefs(
    val savedAudioLang: String?,
    val savedAudioLabel: String?,
    val preferTargetAudio: Boolean,
    val shouldAutoSubPreferred: Boolean
) {
    val preferFrenchAudio: Boolean get() = preferTargetAudio
    val shouldAutoSubFrench: Boolean get() = shouldAutoSubPreferred
}

data class SubtitleTrackCandidate(
    val index: Int,
    val language: String?,
    val label: String?,
    val mimeType: String?,
    val isEmbedded: Boolean,
    val isForced: Boolean,
    val isDefault: Boolean,
    val isSdh: Boolean
)

object SubtitleTrackSelector {

    private val FORCED_REGEX = Regex(
        """(?iu)\b(forced|forc[eé]e?s?|signs?\s*(&|and|et)?\s*songs?)\b"""
    )

    private val SDH_REGEX = Regex(
        """\b(sdh|hi|cc|hearing\s*impaired|malentendants?|sourds?)\b""",
        RegexOption.IGNORE_CASE
    )

    fun resolveAudioSubtitlePrefs(
        preferredAudioMode: PreferredAudioMode,
        autoSubtitlesEnabled: Boolean,
        isOriginalPreferredLanguage: Boolean,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH,
        seriesTrackPref: SeriesTrackPreference? = null
    ): ResolvedAudioSubPrefs {
        val savedAudioLang = seriesTrackPref?.audioLanguage?.trim()?.takeIf { it.isNotEmpty() }
        val savedAudioLabel = seriesTrackPref?.audioTrackLabel?.trim()?.takeIf { it.isNotEmpty() }
        val savedMatchesPref = isLanguageMatch(savedAudioLang, savedAudioLabel, preferredLanguage)
        val savedPrefersTarget = savedMatchesPref ||
            seriesTrackPref?.preferredStreamAudioMode.equals("VF", ignoreCase = true)
        val savedPrefersOther = ((savedAudioLang != null || savedAudioLabel != null) && !savedMatchesPref) ||
            seriesTrackPref?.preferredStreamAudioMode.equals("VOSTFR", ignoreCase = true)
        val preferTargetAudio = when {
            savedPrefersTarget -> true
            savedPrefersOther -> false
            else -> preferredAudioMode == PreferredAudioMode.VF ||
                (isOriginalPreferredLanguage && preferredAudioMode != PreferredAudioMode.ORIGINAL_ONLY)
        }
        val shouldAutoSubPreferred = preferredAudioMode != PreferredAudioMode.ORIGINAL_ONLY &&
            autoSubtitlesEnabled &&
            !preferTargetAudio
        return ResolvedAudioSubPrefs(
            savedAudioLang = savedAudioLang,
            savedAudioLabel = savedAudioLabel,
            preferTargetAudio = preferTargetAudio,
            shouldAutoSubPreferred = shouldAutoSubPreferred
        )
    }

    fun isFrenchLanguage(code: String?, label: String? = null): Boolean =
        isLanguageMatch(code, label, PreferredLanguage.FRENCH)

    fun isLanguageMatch(
        code: String?,
        label: String? = null,
        preferred: PreferredLanguage
    ): Boolean {
        if (preferred.matchesCode(code)) return true
        val normLabel = label?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normLabel.isEmpty()) return false
        return preferred.isoCodes.any { token ->
            normLabel == token ||
                (token.length >= 4 && normLabel.contains(token))
        }
    }

    fun isForcedSubtitle(isForcedFlag: Boolean, label: String?): Boolean {
        if (isForcedFlag) return true
        val text = label?.trim().orEmpty()
        if (text.isEmpty()) return false
        return FORCED_REGEX.containsMatchIn(text)
    }

    fun isSdhSubtitle(label: String?): Boolean {
        val text = label?.trim().orEmpty()
        if (text.isEmpty()) return false
        return SDH_REGEX.containsMatchIn(text)
    }

    fun isTextBasedSubtitle(mimeType: String?): Boolean {
        val lower = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (lower.isEmpty()) return true
        return !lower.contains("pgs") &&
            !lower.contains("vobsub") &&
            !lower.contains("dvbsub") &&
            !lower.contains("dvd")
    }

    fun scoreFrenchTrack(candidate: SubtitleTrackCandidate): Int =
        scorePreferredTrack(candidate, PreferredLanguage.FRENCH)

    fun scorePreferredTrack(
        candidate: SubtitleTrackCandidate,
        preferred: PreferredLanguage
    ): Int {
        if (!isLanguageMatch(candidate.language, candidate.label, preferred)) {
            return Int.MIN_VALUE
        }
        var score = 0
        if (!candidate.isForced) score += 2000
        if (candidate.isEmbedded) score += 1000
        if (isTextBasedSubtitle(candidate.mimeType)) score += 150
        if (!candidate.isSdh) score += 100
        if (candidate.isDefault && candidate.isEmbedded) score += 20
        score -= candidate.index.coerceAtMost(500)
        return score
    }

    fun pickBestFrenchTrack(candidates: List<SubtitleTrackCandidate>): Pair<Int, Int>? =
        pickBestTrack(candidates, PreferredLanguage.FRENCH)

    fun pickBestTrack(
        candidates: List<SubtitleTrackCandidate>,
        preferred: PreferredLanguage
    ): Pair<Int, Int>? {
        var bestIdx: Int? = null
        var bestScore = Int.MIN_VALUE
        for (candidate in candidates) {
            val score = scorePreferredTrack(candidate, preferred)
            if (score > Int.MIN_VALUE && score > bestScore) {
                bestScore = score
                bestIdx = candidate.index
            }
        }
        return bestIdx?.let { it to bestScore }
    }

    fun formatDelayLabel(offsetMs: Long): String {
        if (offsetMs == 0L) return "0,00 s"
        val sign = if (offsetMs > 0L) "+" else "-"
        val seconds = abs(offsetMs) / 1000.0
        val formatted = String.format(Locale.US, "%.2f", seconds).replace('.', ',')
        return "$sign$formatted s"
    }

    fun disambiguateLabels(labels: List<String>): List<String> {
        val counts = mutableMapOf<String, Int>()
        for (label in labels) {
            counts[label] = (counts[label] ?: 0) + 1
        }
        val seen = mutableMapOf<String, Int>()
        return labels.map { label ->
            val total = counts[label] ?: 1
            if (total <= 1) {
                label
            } else {
                val n = (seen[label] ?: 0) + 1
                seen[label] = n
                "$label #$n"
            }
        }
    }
}
