package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.MetaPreview

enum class HomeRowStyle {
    POSTER,
    LANDSCAPE,
    TOP_TEN
}

data class HomeRowDraft(
    val key: String,
    val title: String,
    val items: List<MetaPreview>,
    val style: HomeRowStyle = HomeRowStyle.POSTER,
    val preserveOrder: Boolean = false
)

object HomeFeedCatalogBuilder {

    private val adultGenreRotationPool = listOf(
        "Thriller",
        "Sci-Fi",
        "Action",
        "Comedy",
        "Crime",
        "Drama",
        "Fantasy",
        "Adventure",
        "Mystery",
        "Animation",
        "Horror",
        "Documentary"
    )

    fun pickHomeGenres(
        tasteGenres: List<String>,
        dayOfYear: Int,
        count: Int = 3
    ): List<String> {
        if (count <= 0) return emptyList()
        val chosen = mutableListOf<String>()
        val validTaste = tasteGenres.filter { g ->
            SUPPORTED_DISCOVER_GENRES.any { it.equals(g, ignoreCase = true) }
        }
        for (raw in validTaste) {
            if (chosen.size >= minOf(2, count)) break
            val canonical = SUPPORTED_DISCOVER_GENRES.first { it.equals(raw, ignoreCase = true) }
            if (canonical !in chosen) chosen += canonical
        }
        val poolSize = adultGenreRotationPool.size
        val startOffset = ((dayOfYear % poolSize) + poolSize) % poolSize
        for (i in 0 until poolSize) {
            if (chosen.size >= count) break
            val candidate = adultGenreRotationPool[(startOffset + i) % poolSize]
            if (candidate !in chosen) chosen += candidate
        }
        return chosen
    }

    fun pickSpotlightPlatforms(
        availablePlatforms: List<StreamingPlatform>,
        dayOfYear: Int,
        count: Int = 2
    ): List<StreamingPlatform> {
        if (availablePlatforms.isEmpty() || count <= 0) return emptyList()
        val size = availablePlatforms.size
        val startOffset = ((dayOfYear % size) + size) % size
        val limit = minOf(count, size)
        return (0 until limit).map { i -> availablePlatforms[(startOffset + i) % size] }
    }

    fun editorialGenreTitle(englishGenre: String): String {
        return when (englishGenre.trim().lowercase()) {
            "thriller" -> "Thrillers haletants"
            "sci-fi" -> "Science-Fiction & Futurs"
            "action" -> "Action & Adrénaline"
            "comedy" -> "Comédies du moment"
            "crime" -> "Polars & Enquêtes"
            "drama" -> "Grands drames"
            "fantasy" -> "Mondes fantastiques"
            "adventure" -> "Aventures & Évasion"
            "animation" -> "Animation"
            "horror" -> "Frissons & Horreur"
            "mystery" -> "Mystères & Suspense"
            "documentary" -> "Documentaires"
            else -> "Sélection ${RecommendationEngine.localizeGenre(englishGenre)}"
        }
    }

    fun editorialPlatformTitle(platform: StreamingPlatform): String =
        "Tendances ${platform.displayName}"

    fun canonicalItemKey(item: MetaPreview): String {
        val imdb = item.imdbId?.trim()?.takeIf { it.isNotBlank() }
        return imdb ?: item.id.trim()
    }

    fun deduplicateRows(
        rows: List<HomeRowDraft>,
        maxItemsPerRow: Int = 20,
        minItemsBeforeBackfill: Int = 6
    ): List<HomeRowDraft> {
        val seenKeys = HashSet<String>()
        val result = ArrayList<HomeRowDraft>(rows.size)

        for (row in rows) {
            val rowCap = if (row.style == HomeRowStyle.TOP_TEN) minOf(maxItemsPerRow, 10) else maxItemsPerRow
            val distinctInRow = row.items
                .filter { it.id.isNotBlank() }
                .distinctBy(::canonicalItemKey)
            if (distinctInRow.isEmpty()) continue

            val chosen = if (row.preserveOrder) {
                val kept = distinctInRow.take(rowCap)
                kept.forEach { seenKeys.add(canonicalItemKey(it)) }
                kept
            } else {
                val fresh = distinctInRow.filter { canonicalItemKey(it) !in seenKeys }
                val combined = if (fresh.size >= minItemsBeforeBackfill || fresh.size == distinctInRow.size) {
                    fresh.take(rowCap)
                } else {
                    val freshKeys = fresh.mapTo(HashSet()) { canonicalItemKey(it) }
                    val backfillTarget = minOf(minItemsBeforeBackfill, distinctInRow.size, rowCap)
                    val needed = (backfillTarget - fresh.size).coerceAtLeast(0)
                    val extras = distinctInRow
                        .filter { canonicalItemKey(it) !in freshKeys }
                        .take(needed)
                    fresh + extras
                }
                combined.forEach { seenKeys.add(canonicalItemKey(it)) }
                combined
            }

            if (chosen.isNotEmpty()) {
                result += row.copy(items = chosen)
            }
        }
        return result
    }

    fun pickFeaturedHero(
        rows: List<HomeRowDraft>,
        dayOfYear: Int
    ): MetaPreview? {
        val preferredKeys = listOf("for_you", "new_releases", "kids_new_releases", "platforms_condensed")
        val preferredPool = rows
            .filter { it.key in preferredKeys }
            .flatMap { it.items }
            .filter { !it.bestBackdropUrl.isNullOrBlank() }
            .distinctBy(::canonicalItemKey)

        val fallbackPool = rows
            .flatMap { it.items }
            .filter { !it.bestBackdropUrl.isNullOrBlank() }
            .distinctBy(::canonicalItemKey)

        val pool = if (preferredPool.isNotEmpty()) preferredPool else fallbackPool
        if (pool.isNotEmpty()) {
            val topSlice = pool.take(5)
            val idx = ((dayOfYear % topSlice.size) + topSlice.size) % topSlice.size
            return topSlice[idx]
        }
        return rows.firstOrNull()?.items?.firstOrNull()
    }
}
