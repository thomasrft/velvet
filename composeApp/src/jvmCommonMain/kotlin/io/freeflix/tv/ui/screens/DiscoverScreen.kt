package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.domain.DiscoverMediaFilter
import io.freeflix.tv.data.domain.KIDS_DISCOVER_GENRES
import io.freeflix.tv.data.domain.RecommendationEngine
import io.freeflix.tv.data.domain.SUPPORTED_DISCOVER_GENRES
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.ui.DiscoverUiState
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.FreeFlixFocusableSurface
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.components.TopTenPosterCard
import io.freeflix.tv.ui.theme.FreeFlixColors

@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    isCompact: Boolean,
    isKidsMode: Boolean = false,
    onRefresh: () -> Unit,
    onSelectFilter: (DiscoverMediaFilter) -> Unit,
    onSelectGenre: (String?) -> Unit,
    onSurpriseClick: () -> Unit,
    onOpenDetail: (MetaPreview) -> Unit
) {
    val availableGenres = if (isKidsMode) KIDS_DISCOVER_GENRES else SUPPORTED_DISCOVER_GENRES
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val posterWidth = if (isCompact) 124.dp else 152.dp
    val feed = state.feed

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FreeFlixColors.Background)
            .padding(top = if (isCompact) 58.dp else 88.dp)
    ) {
        // Header + Surprise + Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = FreeFlixColors.NetflixRed,
                    modifier = Modifier.size(if (isCompact) 22.dp else 26.dp)
                )
                Text(
                    text = "Découvrir",
                    color = FreeFlixColors.TextPrimary,
                    fontSize = if (isCompact) 22.sp else 28.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (feed != null) {
                    FreeFlixButton(
                        onClick = onSurpriseClick,
                        containerColor = FreeFlixColors.NetflixRed,
                        focusedContainerColor = FreeFlixColors.NetflixRedBright,
                        contentColor = Color.White,
                        focusedContentColor = Color.White,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Surprise", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                FreeFlixButton(
                    onClick = onRefresh,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser", modifier = Modifier.size(18.dp))
                    if (!isCompact) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Actualiser", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Media type filter pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(DiscoverMediaFilter.entries, key = { it.name }) { filter ->
                val active = filter == state.mediaFilter
                FilterPill(
                    label = filter.label,
                    selected = active,
                    isAccent = true,
                    onClick = { onSelectFilter(filter) }
                )
            }
        }

        // Genre filter pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "genre_all") {
                FilterPill(
                    label = "Tous les genres",
                    selected = state.selectedGenre == null,
                    isAccent = false,
                    onClick = { onSelectGenre(null) }
                )
            }
            items(availableGenres, key = { "genre_$it" }) { genre ->
                FilterPill(
                    label = RecommendationEngine.localizeGenre(genre),
                    selected = state.selectedGenre == genre,
                    isAccent = false,
                    onClick = {
                        onSelectGenre(if (state.selectedGenre == genre) null else genre)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            state.selectedGenre != null && state.isLoadingGenre -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                }
            }

            state.selectedGenre != null -> {
                val showMovies = state.mediaFilter != DiscoverMediaFilter.SERIES
                val showSeries = state.mediaFilter != DiscoverMediaFilter.MOVIES
                val localized = RecommendationEngine.localizeGenre(state.selectedGenre)

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 36.dp)
                ) {
                    if (showMovies && state.genreMovies.isNotEmpty()) {
                        item(key = "g_movies") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader("Films · $localized", isCompact = isCompact)
                                PosterRow(
                                    items = state.genreMovies,
                                    horizontalPad = horizontalPad,
                                    posterWidth = posterWidth,
                                    isCompact = isCompact,
                                    keyPrefix = "gm_${state.selectedGenre}",
                                    onOpenDetail = onOpenDetail
                                )
                            }
                        }
                    }

                    if (showSeries && state.genreSeries.isNotEmpty()) {
                        item(key = "g_series") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader("Séries · $localized", isCompact = isCompact)
                                PosterRow(
                                    items = state.genreSeries,
                                    horizontalPad = horizontalPad,
                                    posterWidth = posterWidth,
                                    isCompact = isCompact,
                                    keyPrefix = "gs_${state.selectedGenre}",
                                    onOpenDetail = onOpenDetail
                                )
                            }
                        }
                    }
                }
            }

            state.isLoading && feed == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                        Text(
                            text = "Préparation de vos suggestions personnalisées…",
                            color = FreeFlixColors.TextSecondary,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            feed == null && state.errorMessage != null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(state.errorMessage, color = Color.White, fontSize = 16.sp)
                        FreeFlixButton(
                            onClick = onRefresh,
                            containerColor = FreeFlixColors.NetflixRed,
                            focusedContainerColor = FreeFlixColors.NetflixRedBright
                        ) {
                            Text("Réessayer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            feed != null -> {
                val showMovies = state.mediaFilter != DiscoverMediaFilter.SERIES
                val showSeries = state.mediaFilter != DiscoverMediaFilter.MOVIES

                val filteredForYou = feed.forYouItems.filter {
                    when (state.mediaFilter) {
                        DiscoverMediaFilter.ALL -> true
                        DiscoverMediaFilter.MOVIES -> it.type == "movie"
                        DiscoverMediaFilter.SERIES -> it.type == "series"
                    }
                }
                val newReleases = when (state.mediaFilter) {
                    DiscoverMediaFilter.ALL ->
                        feed.newReleasesMovies.take(12).zip(feed.newReleasesSeries.take(12))
                            .flatMap { listOf(it.first, it.second) }
                            .ifEmpty { feed.newReleasesMovies + feed.newReleasesSeries }
                            .distinctBy { it.id }
                    DiscoverMediaFilter.MOVIES -> feed.newReleasesMovies
                    DiscoverMediaFilter.SERIES -> feed.newReleasesSeries
                }
                val topRated = when (state.mediaFilter) {
                    DiscoverMediaFilter.ALL ->
                        feed.topRatedMovies.take(10).zip(feed.topRatedSeries.take(10))
                            .flatMap { listOf(it.first, it.second) }
                            .distinctBy { it.id }
                    DiscoverMediaFilter.MOVIES -> feed.topRatedMovies
                    DiscoverMediaFilter.SERIES -> feed.topRatedSeries
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 42.dp)
                ) {
                    if (filteredForYou.isNotEmpty()) {
                        item(key = "for_you") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader(feed.forYouTitle, isCompact = isCompact)
                                PosterRow(
                                    items = filteredForYou,
                                    horizontalPad = horizontalPad,
                                    posterWidth = posterWidth,
                                    isCompact = isCompact,
                                    keyPrefix = "fy",
                                    onOpenDetail = onOpenDetail
                                )
                            }
                        }
                    }

                    if (showMovies && feed.topMovies.isNotEmpty()) {
                        item(key = "top10_movies") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader(
                                    if (isKidsMode) "Top 10 Kids · Films" else "Top 10 du moment · Films",
                                    isCompact = isCompact
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 22.dp)
                                ) {
                                    itemsIndexed(
                                        items = feed.topMovies,
                                        key = { _, it -> "t10m_${it.id}" }
                                    ) { idx, item ->
                                        TopTenPosterCard(
                                            rank = idx + 1,
                                            title = item.name,
                                            posterUrl = item.bestPosterUrl,
                                            subtitle = item.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" },
                                            cardWidth = posterWidth,
                                            onClick = { onOpenDetail(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showSeries && feed.topSeries.isNotEmpty()) {
                        item(key = "top10_series") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader(
                                    if (isKidsMode) "Top 10 Kids · Séries" else "Top 10 du moment · Séries",
                                    isCompact = isCompact
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 22.dp)
                                ) {
                                    itemsIndexed(
                                        items = feed.topSeries,
                                        key = { _, it -> "t10s_${it.id}" }
                                    ) { idx, item ->
                                        TopTenPosterCard(
                                            rank = idx + 1,
                                            title = item.name,
                                            posterUrl = item.bestPosterUrl,
                                            subtitle = item.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" },
                                            cardWidth = posterWidth,
                                            onClick = { onOpenDetail(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (newReleases.isNotEmpty()) {
                        item(key = "new_releases") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader("Sorties récentes (${feed.currentYear})", isCompact = isCompact)
                                PosterRow(
                                    items = newReleases,
                                    horizontalPad = horizontalPad,
                                    posterWidth = posterWidth,
                                    isCompact = isCompact,
                                    keyPrefix = "nr",
                                    onOpenDetail = onOpenDetail
                                )
                            }
                        }
                    }

                    items(feed.genreSpotlights, key = { it.key }) { row ->
                        val itemsFiltered = row.items.filter {
                            when (state.mediaFilter) {
                                DiscoverMediaFilter.ALL -> true
                                DiscoverMediaFilter.MOVIES -> it.type == "movie"
                                DiscoverMediaFilter.SERIES -> it.type == "series"
                            }
                        }
                        if (itemsFiltered.isNotEmpty()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader(row.title, isCompact = isCompact)
                                PosterRow(
                                    items = itemsFiltered,
                                    horizontalPad = horizontalPad,
                                    posterWidth = posterWidth,
                                    isCompact = isCompact,
                                    keyPrefix = row.key,
                                    onOpenDetail = onOpenDetail
                                )
                            }
                        }
                    }

                    if (topRated.isNotEmpty()) {
                        item(key = "top_rated") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RowSectionHeader("Les mieux notés", isCompact = isCompact)
                                PosterRow(
                                    items = topRated,
                                    horizontalPad = horizontalPad,
                                    posterWidth = posterWidth,
                                    isCompact = isCompact,
                                    keyPrefix = "tr",
                                    onOpenDetail = onOpenDetail
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    isAccent: Boolean,
    onClick: () -> Unit
) {
    FreeFlixFocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        containerColor = when {
            selected && isAccent -> FreeFlixColors.NetflixRed
            selected -> Color.White.copy(alpha = 0.24f)
            else -> FreeFlixColors.CardSurface
        },
        focusedContainerColor = Color.White,
        contentColor = Color.White,
        focusedContentColor = Color.Black,
        focusScale = 1.04f
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun PosterRow(
    items: List<MetaPreview>,
    horizontalPad: androidx.compose.ui.unit.Dp,
    posterWidth: androidx.compose.ui.unit.Dp,
    isCompact: Boolean,
    keyPrefix: String,
    onOpenDetail: (MetaPreview) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
    ) {
        items(items, key = { "${keyPrefix}_${it.id}" }) { item ->
            val sub = listOfNotNull(
                item.releaseInfo?.takeIf { it.isNotBlank() },
                item.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" }
            ).joinToString(" · ").ifBlank { null }

            PosterCard(
                title = item.name,
                posterUrl = item.bestPosterUrl,
                subtitle = sub,
                cardWidth = posterWidth,
                onClick = { onOpenDetail(item) }
            )
        }
    }
}
