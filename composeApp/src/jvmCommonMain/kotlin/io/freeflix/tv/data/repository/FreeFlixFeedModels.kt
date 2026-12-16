package io.freeflix.tv.data.repository

import io.freeflix.tv.data.api.SkipSegment
import io.freeflix.tv.data.domain.HomeRowStyle
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.StreamFetchResult
import io.freeflix.tv.data.model.SubtitleOption

data class CatalogRowData(
    val key: String,
    val title: String,
    val items: List<MetaPreview>,
    val style: HomeRowStyle = HomeRowStyle.POSTER
)

data class HomeFeedData(
    val hero: MetaPreview?,
    val continueWatching: List<LibraryItem>,
    val myList: List<LibraryItem>,
    val catalogRows: List<CatalogRowData>,
    val addonsCount: Int,
    val heroTrailerIds: List<String> = emptyList(),
    val platformBadges: Map<String, String> = emptyMap()
)

data class DiscoverFeedData(
    val topMovies: List<MetaPreview>,
    val topSeries: List<MetaPreview>,
    val newReleasesMovies: List<MetaPreview>,
    val newReleasesSeries: List<MetaPreview>,
    val forYouTitle: String,
    val forYouItems: List<MetaPreview>,
    val genreSpotlights: List<CatalogRowData>,
    val topRatedMovies: List<MetaPreview>,
    val topRatedSeries: List<MetaPreview>,
    val currentYear: Int,
    val platformTrendingMovies: List<MetaPreview> = emptyList(),
    val platformTrendingSeries: List<MetaPreview> = emptyList(),
    val platformBadges: Map<String, String> = emptyMap()
)

data class ResolvedPlaybackTarget(
    val itemId: String,
    val type: String,
    val title: String,
    val subtitle: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val videoId: String,
    val season: Int,
    val episode: Int,
    val resumeOffsetMs: Long,
    val streams: StreamFetchResult,
    val subtitles: List<SubtitleOption>,
    val episodes: List<EpisodeVideo>,
    val cast: List<CastMember> = emptyList(),
    val directors: List<String> = emptyList(),
    val isFrenchOriginal: Boolean = false,
    val isOriginalPreferredLanguage: Boolean = isFrenchOriginal,
    val canonicalImdbId: String? = null,
    val skipSegments: List<SkipSegment> = emptyList()
)

data class AvailabilityScanProgress(
    val checkedCount: Int,
    val totalCount: Int,
    val matchedCount: Int,
    val filterLabel: String
)

data class HomeFeedEmission(
    val feed: HomeFeedData,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class DiscoverFeedEmission(
    val feed: DiscoverFeedData,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class GenreDiscoverEmission(
    val movies: List<MetaPreview>,
    val series: List<MetaPreview>,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class PlatformDiscoverEmission(
    val movies: List<MetaPreview>,
    val series: List<MetaPreview>,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class SearchEmission(
    val movies: List<MetaPreview>,
    val series: List<MetaPreview>,
    val rawMovies: List<MetaPreview> = movies,
    val rawSeries: List<MetaPreview> = series,
    val verifiedAvailableKeys: Set<String> = emptySet(),
    val verifiedUnavailableKeys: Set<String> = emptySet(),
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null,
    val hiddenByFilterCount: Int = 0
)

data class SimilarTitlesEmission(
    val items: List<MetaPreview>,
    val scanProgress: AvailabilityScanProgress? = null
)
