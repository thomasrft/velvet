package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.EpisodeVideo
import java.text.Normalizer

data class ParsedCsvWatchEntry(
    val rawTitle: String,
    val showOrMovieTitle: String,
    val isSeries: Boolean,
    val season: Int? = null,
    val episodeTitle: String? = null,
    val episodeNumberHint: Int? = null,
    val rawDate: String? = null
)

data class GroupedCsvTitle(
    val normalizedKey: String,
    val displayTitle: String,
    val isSeries: Boolean,
    val entries: List<ParsedCsvWatchEntry>
)

data class CsvImportProgress(
    val processed: Int,
    val total: Int,
    val currentTitle: String = ""
)

data class CsvImportSummary(
    val totalRows: Int,
    val distinctTitles: Int,
    val matchedMovies: Int,
    val matchedSeries: Int,
    val markedEpisodes: Int,
    val skippedTitles: List<String>,
    val syncedToCloud: Boolean
)

sealed interface CsvImportState {
    data object Idle : CsvImportState
    data class Running(val progress: CsvImportProgress) : CsvImportState
    data class Completed(val summary: CsvImportSummary) : CsvImportState
    data class Error(val message: String) : CsvImportState
}

object NetflixCsvImporter {

    private val seasonRegexes = listOf(
        Regex("""^(?:Season|Saison|Temporada|Staffel|Stagione)\s+(\d+)$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:Limited Series|Mini-série|Miniserie)$""", RegexOption.IGNORE_CASE)
    )

    private val episodePrefixRegex = Regex(
        """^(?:Episode|Épisode|Episodio|Folge)\s+(\d+)\b""",
        RegexOption.IGNORE_CASE
    )

    private val trailingPartRegex = Regex("""^(?:Part|Partie)\s+(\d+)$""", RegexOption.IGNORE_CASE)

    /**
     * Parses a NetflixViewingHistory.csv file (`Title,Date`) and groups entries by normalized
     * base show/movie title. Header lines and empty rows are ignored.
     */
    fun parseAndGroup(csvContent: String): List<GroupedCsvTitle> {
        val grouped = LinkedHashMap<String, MutableList<ParsedCsvWatchEntry>>()
        val displayTitleByKey = HashMap<String, String>()

        val lines = csvContent.lineSequence()
        var isFirstNonBlank = true
        for (rawLine in lines) {
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isBlank()) continue

            val columns = parseCsvLine(line)
            if (columns.isEmpty()) continue
            val rawTitle = columns[0].trim()
            val rawDate = columns.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

            if (isFirstNonBlank) {
                isFirstNonBlank = false
                if (rawTitle.equals("Title", ignoreCase = true) ||
                    rawTitle.equals("Titre", ignoreCase = true)
                ) {
                    continue
                }
            }

            if (rawTitle.isBlank()) continue
            val parsed = parseEntry(rawTitle, rawDate) ?: continue
            val key = "${if (parsed.isSeries) "S" else "M"}:${normalizeTitle(parsed.showOrMovieTitle)}"
            if (!displayTitleByKey.containsKey(key)) {
                displayTitleByKey[key] = parsed.showOrMovieTitle
            }
            grouped.getOrPut(key) { ArrayList() }.add(parsed)
        }

        return grouped.entries.map { (key, entries) ->
            GroupedCsvTitle(
                normalizedKey = key,
                displayTitle = displayTitleByKey.getValue(key),
                isSeries = entries.first().isSeries,
                entries = entries
            )
        }
    }

    /**
     * Parses a single CSV line supporting RFC-4180 quotes and escaped double quotes (`""`).
     */
    fun parseCsvLine(line: String): List<String> {
        val result = ArrayList<String>(2)
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    /**
     * Parses Netflix title strings such as:
     * - `Stranger Things: Season 4: Chapter One: The Hellfire Club`
     * - `Arcane: Saison 1: Bienvenue dans le terrain de jeu`
     * - `The Queen's Gambit: Limited Series: Openings`
     * - `Inception`
     */
    fun parseEntry(rawTitle: String, rawDate: String? = null): ParsedCsvWatchEntry? {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) return null

        val parts = trimmed.split(":").map { it.trim() }
        if (parts.size >= 2) {
            // Find the season / limited-series segment (usually index >= 1)
            for (idx in 1 until parts.size) {
                val segment = parts[idx]
                val seasonNum = extractSeasonNumber(segment)
                if (seasonNum != null && idx > 0) {
                    val showTitle = parts.subList(0, idx).joinToString(": ").trim()
                    if (showTitle.isNotEmpty()) {
                        val epTitle = parts.drop(idx + 1).joinToString(": ").trim().takeIf { it.isNotEmpty() }
                        val epHint = epTitle?.let { extractEpisodeNumberHint(it) }
                        return ParsedCsvWatchEntry(
                            rawTitle = trimmed,
                            showOrMovieTitle = showTitle,
                            isSeries = true,
                            season = seasonNum,
                            episodeTitle = epTitle,
                            episodeNumberHint = epHint,
                            rawDate = rawDate
                        )
                    }
                }
            }

            // Fallback: handles `<Show>: Part 1: <Episode>` or `<Show>: <Episode X>`
            for (idx in 1 until parts.size) {
                val partMatch = trailingPartRegex.matchEntire(parts[idx])
                if (partMatch != null && parts.size > idx + 1) {
                    val showTitle = parts.subList(0, idx).joinToString(": ").trim()
                    val epTitle = parts.drop(idx + 1).joinToString(": ").trim().takeIf { it.isNotEmpty() }
                    val partNum = partMatch.groupValues[1].toIntOrNull() ?: 1
                    return ParsedCsvWatchEntry(
                        rawTitle = trimmed,
                        showOrMovieTitle = showTitle,
                        isSeries = true,
                        season = partNum,
                        episodeTitle = epTitle,
                        episodeNumberHint = epTitle?.let { extractEpisodeNumberHint(it) },
                        rawDate = rawDate
                    )
                }
            }

            if (parts.size == 2) {
                val secondEpHint = extractEpisodeNumberHint(parts[1])
                if (secondEpHint != null) {
                    return ParsedCsvWatchEntry(
                        rawTitle = trimmed,
                        showOrMovieTitle = parts[0],
                        isSeries = true,
                        season = 1,
                        episodeTitle = parts[1],
                        episodeNumberHint = secondEpHint,
                        rawDate = rawDate
                    )
                }
            }
        }

        return ParsedCsvWatchEntry(
            rawTitle = trimmed,
            showOrMovieTitle = trimmed,
            isSeries = false,
            rawDate = rawDate
        )
    }

    private fun extractSeasonNumber(segment: String): Int? {
        val numbered = seasonRegexes[0].matchEntire(segment)
        if (numbered != null) return numbered.groupValues[1].toIntOrNull()
        if (seasonRegexes[1].matches(segment)) return 1
        return null
    }

    private fun extractEpisodeNumberHint(episodeTitle: String): Int? {
        return episodePrefixRegex.find(episodeTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    /**
     * Matches parsed CSV episode entries against a series's Cinemeta [episodes] list.
     * Matches by exact or normalized episode title within the same season (or any season if omitted),
     * falling back to `Episode N` numbering when episode titles are generic/localized.
     */
    fun matchEpisodes(
        entries: List<ParsedCsvWatchEntry>,
        episodes: List<EpisodeVideo>
    ): List<EpisodeVideo> {
        if (entries.isEmpty() || episodes.isEmpty()) return emptyList()

        val matched = LinkedHashMap<String, EpisodeVideo>()
        val bySeasonAndNumber = episodes.associateBy { (it.season ?: 1) to (it.episode ?: -1) }
        val bySeason = episodes.groupBy { it.season ?: 1 }

        for (entry in entries) {
            val season = entry.season ?: 1
            val candidates = bySeason[season].orEmpty().ifEmpty { episodes }
            val normalizedEntryTitle = entry.episodeTitle?.let(::normalizeTitle).orEmpty()

            var hit: EpisodeVideo? = null
            if (normalizedEntryTitle.isNotEmpty()) {
                hit = candidates.firstOrNull { ep ->
                    val epNorm = normalizeTitle(ep.displayTitle)
                    epNorm == normalizedEntryTitle
                } ?: candidates.firstOrNull { ep ->
                    val epNorm = normalizeTitle(ep.displayTitle)
                    epNorm.isNotEmpty() && (
                        epNorm.contains(normalizedEntryTitle) ||
                            normalizedEntryTitle.contains(epNorm)
                        )
                }
            }

            if (hit == null && entry.episodeNumberHint != null) {
                hit = bySeasonAndNumber[season to entry.episodeNumberHint]
            }

            if (hit != null) {
                matched[hit.id] = hit
            }
        }

        return matched.values.sortedWith(
            compareBy<EpisodeVideo>({ it.season ?: Int.MAX_VALUE }, { it.episode ?: Int.MAX_VALUE })
        )
    }

    fun normalizeTitle(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("""\p{Mn}+"""), "")
            .lowercase()
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
    }
}
