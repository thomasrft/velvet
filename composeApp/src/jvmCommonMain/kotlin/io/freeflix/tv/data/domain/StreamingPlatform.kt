package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.MetaPreview

enum class StreamingPlatform(
    val catalogId: String,
    val displayName: String,
    val shortBadge: String,
    val accentHex: Long
) {
    NETFLIX("nfx", "Netflix", "Netflix", 0xFFE50914L),
    DISNEY_PLUS("dnp", "Disney+", "Disney+", 0xFF113CCFL),
    PRIME_VIDEO("amp", "Prime Video", "Prime", 0xFF00A8E1L),
    APPLE_TV("atp", "Apple TV+", "Apple TV+", 0xFF8E8E93L),
    MAX("hbm", "Max", "Max", 0xFF002BE7L);

    companion object {
        fun fromCatalogId(id: String): StreamingPlatform? =
            entries.firstOrNull { it.catalogId.equals(id, ignoreCase = true) }
    }
}

data class CondensedPlatformTrending(
    val items: List<MetaPreview>,
    val platformBadgesById: Map<String, String>
)

object StreamingPlatformAggregator {

    /**
     * Condenses platform-specific trending lists into a single deduplicated ranking:
     * interleaves platforms round-robin (weighted by rank position) so every platform
     * is represented early, merges duplicates while preserving all platform badges,
     * and optionally mixes movies & series cleanly.
     */
    fun buildCondensedTrending(
        moviesByPlatform: Map<StreamingPlatform, List<MetaPreview>>,
        seriesByPlatform: Map<StreamingPlatform, List<MetaPreview>>,
        maxItems: Int = 24
    ): CondensedPlatformTrending {
        if (maxItems <= 0) {
            return CondensedPlatformTrending(emptyList(), emptyMap())
        }

        val platforms = StreamingPlatform.entries
        val seenById = LinkedHashMap<String, MetaPreview>()
        val badgesById = LinkedHashMap<String, LinkedHashSet<String>>()
        val orderedIds = ArrayList<String>()

        fun record(platform: StreamingPlatform, item: MetaPreview) {
            val id = item.id.trim()
            if (id.isEmpty()) return
            badgesById.getOrPut(id) { LinkedHashSet() }.add(platform.shortBadge)
            if (!seenById.containsKey(id)) {
                seenById[id] = item
                orderedIds.add(id)
            } else {
                // Keep whichever preview has richer metadata (poster/rating)
                val existing = seenById.getValue(id)
                if (existing.bestPosterUrl.isNullOrBlank() && !item.bestPosterUrl.isNullOrBlank()) {
                    seenById[id] = item
                }
            }
        }

        val maxMovieDepth = moviesByPlatform.values.maxOfOrNull { it.size } ?: 0
        val maxSeriesDepth = seriesByPlatform.values.maxOfOrNull { it.size } ?: 0
        val maxDepth = maxOf(maxMovieDepth, maxSeriesDepth)

        for (depth in 0 until maxDepth) {
            for (platform in platforms) {
                moviesByPlatform[platform]?.getOrNull(depth)?.let { record(platform, it) }
                seriesByPlatform[platform]?.getOrNull(depth)?.let { record(platform, it) }
            }
        }

        val items = orderedIds
            .take(maxItems)
            .mapNotNull { seenById[it] }

        val badgeTextById = items.associate { item ->
            val labels = badgesById[item.id].orEmpty().take(2)
            item.id to labels.joinToString(" · ")
        }

        return CondensedPlatformTrending(
            items = items,
            platformBadgesById = badgeTextById
        )
    }
}
