package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import java.util.Locale

enum class DiscoverMediaFilter(val label: String) {
    ALL("Tout"),
    MOVIES("Films"),
    SERIES("Séries")
}

val SUPPORTED_DISCOVER_GENRES = listOf(
    "Action",
    "Sci-Fi",
    "Thriller",
    "Comedy",
    "Drama",
    "Crime",
    "Animation",
    "Fantasy",
    "Horror",
    "Adventure",
    "Mystery",
    "Documentary"
)

data class TasteProfile(
    val topGenres: List<String>,
    val anchorTitle: String?,
    val anchorType: String?,
    val seenIds: Set<String>
)

object RecommendationEngine {

    fun buildTasteProfile(
        library: List<LibraryItem>,
        metaById: Map<String, MetaDetail>
    ): TasteProfile {
        val activeItems = library.filter { !it.removed }
        val seenIds = activeItems.map { it.id }.toSet()

        val sortedRecent = activeItems.sortedByDescending {
            it.state.lastWatched ?: it.mtime ?: it.ctime ?: ""
        }

        val genreScores = mutableMapOf<String, Int>()
        var anchorTitle: String? = null
        var anchorType: String? = null

        for (item in sortedRecent) {
            val detail = metaById[item.id] ?: continue
            val validGenres = detail.genres.filter { it in SUPPORTED_DISCOVER_GENRES }
            if (validGenres.isEmpty()) continue

            if (anchorTitle == null) {
                anchorTitle = detail.name.ifBlank { item.name }
                anchorType = detail.type
            }

            val weight = when {
                item.state.timesWatched > 0 || item.state.timeOffset > 15_000L -> 3
                !item.temp -> 2
                else -> 1
            }

            for (genre in validGenres) {
                genreScores[genre] = (genreScores[genre] ?: 0) + weight
            }
        }

        val topGenres = genreScores.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)

        return TasteProfile(
            topGenres = topGenres,
            anchorTitle = anchorTitle,
            anchorType = anchorType,
            seenIds = seenIds
        )
    }

    fun rankForUser(
        candidates: List<MetaPreview>,
        profile: TasteProfile,
        currentYear: Int,
        limit: Int = 20
    ): List<MetaPreview> {
        val yearStr = currentYear.toString()
        val prevYearStr = (currentYear - 1).toString()

        return candidates
            .asSequence()
            .filter { it.id.isNotBlank() && it.id !in profile.seenIds }
            .filter { !it.bestPosterUrl.isNullOrBlank() }
            .distinctBy { it.id }
            .sortedByDescending { item ->
                var score = 0
                profile.topGenres.forEachIndexed { idx, genre ->
                    if (item.genres.any { it.equals(genre, ignoreCase = true) }) {
                        score += when (idx) {
                            0 -> 35
                            1 -> 25
                            else -> 15
                        }
                    }
                }
                val rating = item.imdbRating?.toDoubleOrNull()
                if (rating != null) {
                    score += ((rating - 5.0) * 10.0).toInt()
                }
                val rel = item.releaseInfo.orEmpty()
                if (rel.contains(yearStr) || rel.contains(prevYearStr)) {
                    score += 12
                }
                score
            }
            .take(limit)
            .toList()
    }

    fun localizeGenre(englishGenre: String): String {
        return when (englishGenre.trim().lowercase(Locale.ROOT)) {
            "sci-fi" -> "Science-Fiction"
            "comedy" -> "Comédie"
            "drama" -> "Drame"
            "horror" -> "Horreur"
            "fantasy" -> "Fantastique"
            "documentary" -> "Documentaire"
            "adventure" -> "Aventure"
            "mystery" -> "Mystère"
            "family" -> "Famille"
            "history" -> "Histoire"
            "war" -> "Guerre"
            "biography" -> "Biopic"
            else -> englishGenre
        }
    }
}
