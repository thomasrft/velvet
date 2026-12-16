package io.freeflix.tv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.domain.DiscoverMediaFilter
import io.freeflix.tv.data.domain.KIDS_DISCOVER_GENRES
import io.freeflix.tv.data.domain.RecommendationEngine
import io.freeflix.tv.data.domain.SUPPORTED_DISCOVER_GENRES
import io.freeflix.tv.data.domain.StreamingPlatform
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.repository.AvailabilityScanProgress
import io.freeflix.tv.ui.DiscoverUiState
import io.freeflix.tv.ui.components.AvailabilityScanPill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.FreeFlixFocusableSurface
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.components.TopTenPosterCard
import io.freeflix.tv.ui.components.rememberKeepInViewBringIntoViewSpec
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.launch

private data class DiscoverRowEntry(
    val key: String,
    val lazyColumnIndex: Int,
    val itemCount: Int
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    isCompact: Boolean,
    isKidsMode: Boolean = false,
    onRefresh: () -> Unit,
    onSelectFilter: (DiscoverMediaFilter) -> Unit,
    onSelectGenre: (String?) -> Unit,
    onSelectPlatform: (StreamingPlatform?) -> Unit = {},
    onSurpriseClick: () -> Unit,
    onOpenDetail: (MetaPreview) -> Unit,
    contentFocusRequester: FocusRequester = remember { FocusRequester() },
    onMoveUpToTopBar: (() -> Boolean)? = null
) {
    val availableGenres = if (isKidsMode) KIDS_DISCOVER_GENRES else SUPPORTED_DISCOVER_GENRES
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val posterWidth = if (isCompact) 124.dp else 152.dp
    val feed = state.feed
    val scope = rememberCoroutineScope()

    val surpriseFocusRequester = remember { FocusRequester() }
    val refreshFocusRequester = remember { FocusRequester() }
    val mediaRowFocusRequester = contentFocusRequester
    val platformRowFocusRequester = remember { FocusRequester() }
    val genreRowFocusRequester = remember { FocusRequester() }
    val retryFocusRequester = remember { FocusRequester() }

    val rowListStates = remember { mutableMapOf<String, LazyListState>() }
    val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val lastFocusedIndexByRow = remember { mutableStateMapOf<String, Int>() }

    val moveDownFromGenreRef = remember { object { var action: (() -> Boolean)? = null } }

    fun focusDiscoverRow(
        verticalState: LazyListState,
        entries: List<DiscoverRowEntry>,
        targetRowPos: Int
    ) {
        val entry = entries.getOrNull(targetRowPos) ?: return
        val targetItemIdx = (lastFocusedIndexByRow[entry.key] ?: 0)
            .coerceIn(0, (entry.itemCount - 1).coerceAtLeast(0))
        val requester = rowFocusRequesters.getOrPut(entry.key) { FocusRequester() }
        val rowState = rowListStates.getOrPut(entry.key) { LazyListState() }
        scope.launch {
            verticalState.animateScrollToItem(entry.lazyColumnIndex)
            val isVisible = rowState.layoutInfo.visibleItemsInfo.any { it.index == targetItemIdx }
            if (!isVisible) {
                rowState.scrollToItem(targetItemIdx)
            }
            withFrameNanos {}
            val moved = runCatching { requester.requestFocus() }.isSuccess
            if (!moved) {
                withFrameNanos {}
                runCatching { requester.requestFocus() }
            }
        }
    }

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
                .padding(horizontal = horizontalPad, vertical = 8.dp)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionUp -> onMoveUpToTopBar?.invoke() == true
                            Key.DirectionDown -> {
                                runCatching { mediaRowFocusRequester.requestFocus() }
                                true
                            }
                            else -> false
                        }
                    } else false
                },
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
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.focusRequester(surpriseFocusRequester)
                    ) {
                        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Surprise", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                FreeFlixButton(
                    onClick = onRefresh,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.focusRequester(refreshFocusRequester)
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
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp -> {
                            val moved = if (feed != null) {
                                runCatching { surpriseFocusRequester.requestFocus() }.isSuccess
                            } else {
                                runCatching { refreshFocusRequester.requestFocus() }.isSuccess
                            }
                            if (!moved) onMoveUpToTopBar?.invoke()
                            true
                        }
                        Key.DirectionDown -> {
                            runCatching { platformRowFocusRequester.requestFocus() }
                            true
                        }
                        else -> false
                    }
                } else false
            }
        ) {
            itemsIndexed(DiscoverMediaFilter.entries, key = { _, f -> f.name }) { idx, filter ->
                val active = filter == state.mediaFilter
                FilterPill(
                    label = filter.label,
                    selected = active,
                    isAccent = true,
                    modifier = if (idx == 0) Modifier.focusRequester(mediaRowFocusRequester) else Modifier,
                    onClick = { onSelectFilter(filter) }
                )
            }
        }

        // Streaming platform filter pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp -> {
                            runCatching { mediaRowFocusRequester.requestFocus() }
                            true
                        }
                        Key.DirectionDown -> {
                            runCatching { genreRowFocusRequester.requestFocus() }
                            true
                        }
                        else -> false
                    }
                } else false
            }
        ) {
            item(key = "platform_all") {
                FilterPill(
                    label = "Toutes les plateformes",
                    selected = state.selectedPlatform == null,
                    isAccent = false,
                    modifier = if (state.selectedPlatform == null) Modifier.focusRequester(platformRowFocusRequester) else Modifier,
                    onClick = { onSelectPlatform(null) }
                )
            }
            items(StreamingPlatform.entries, key = { "platform_${it.catalogId}" }) { platform ->
                val isSelected = state.selectedPlatform == platform
                FilterPill(
                    label = platform.displayName,
                    selected = isSelected,
                    isAccent = true,
                    accentColor = Color(platform.accentHex),
                    modifier = if (isSelected) Modifier.focusRequester(platformRowFocusRequester) else Modifier,
                    onClick = {
                        onSelectPlatform(if (state.selectedPlatform == platform) null else platform)
                    }
                )
            }
        }

        // Genre filter pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp -> {
                            runCatching { platformRowFocusRequester.requestFocus() }
                            true
                        }
                        Key.DirectionDown -> {
                            moveDownFromGenreRef.action?.invoke() == true
                        }
                        else -> false
                    }
                } else false
            }
        ) {
            item(key = "genre_all") {
                FilterPill(
                    label = "Tous les genres",
                    selected = state.selectedGenre == null,
                    isAccent = false,
                    modifier = if (state.selectedGenre == null) Modifier.focusRequester(genreRowFocusRequester) else Modifier,
                    onClick = { onSelectGenre(null) }
                )
            }
            items(availableGenres, key = { "genre_$it" }) { genre ->
                val isSelected = state.selectedGenre == genre
                FilterPill(
                    label = RecommendationEngine.localizeGenre(genre),
                    selected = isSelected,
                    isAccent = false,
                    modifier = if (isSelected) Modifier.focusRequester(genreRowFocusRequester) else Modifier,
                    onClick = {
                        onSelectGenre(if (state.selectedGenre == genre) null else genre)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when {
            (state.selectedPlatform != null && state.isLoadingPlatform) ||
                (state.selectedGenre != null && state.isLoadingGenre) -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                }
            }

            state.selectedPlatform != null -> {
                val platform = state.selectedPlatform
                FilteredMoviesSeriesDiscoverContent(
                    label = platform.displayName,
                    keyPrefix = "plat_${platform.catalogId}",
                    movies = state.platformMovies,
                    series = state.platformSeries,
                    mediaFilter = state.mediaFilter,
                    scan = state.platformAvailabilityScan,
                    activeFilterLabel = state.activeFilterLabel,
                    horizontalPad = horizontalPad,
                    posterWidth = posterWidth,
                    isCompact = isCompact,
                    rowListStates = rowListStates,
                    rowFocusRequesters = rowFocusRequesters,
                    lastFocusedIndexByRow = lastFocusedIndexByRow,
                    onFocusRow = { listState, entries, pos -> focusDiscoverRow(listState, entries, pos) },
                    onMoveUpToFilters = {
                        runCatching { genreRowFocusRequester.requestFocus() }
                        true
                    },
                    onBindMoveDownFromFilters = { callback -> moveDownFromGenreRef.action = callback },
                    onOpenDetail = onOpenDetail
                )
            }

            state.selectedGenre != null -> {
                val localized = RecommendationEngine.localizeGenre(state.selectedGenre)
                FilteredMoviesSeriesDiscoverContent(
                    label = localized,
                    keyPrefix = "gen_${state.selectedGenre}",
                    movies = state.genreMovies,
                    series = state.genreSeries,
                    mediaFilter = state.mediaFilter,
                    scan = state.genreAvailabilityScan,
                    activeFilterLabel = state.activeFilterLabel,
                    horizontalPad = horizontalPad,
                    posterWidth = posterWidth,
                    isCompact = isCompact,
                    rowListStates = rowListStates,
                    rowFocusRequesters = rowFocusRequesters,
                    lastFocusedIndexByRow = lastFocusedIndexByRow,
                    onFocusRow = { listState, entries, pos -> focusDiscoverRow(listState, entries, pos) },
                    onMoveUpToFilters = {
                        runCatching { genreRowFocusRequester.requestFocus() }
                        true
                    },
                    onBindMoveDownFromFilters = { callback -> moveDownFromGenreRef.action = callback },
                    onOpenDetail = onOpenDetail
                )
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
                moveDownFromGenreRef.action = {
                    runCatching { retryFocusRequester.requestFocus() }
                    true
                }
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
                            focusedContainerColor = FreeFlixColors.NetflixRedBright,
                            modifier = Modifier
                                .focusRequester(retryFocusRequester)
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                        runCatching { genreRowFocusRequester.requestFocus() }
                                        true
                                    } else false
                                }
                        ) {
                            Text("Réessayer", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            feed != null -> {
                val showMovies = state.mediaFilter != DiscoverMediaFilter.SERIES
                val showSeries = state.mediaFilter != DiscoverMediaFilter.MOVIES

                val filteredForYou = remember(feed, state.mediaFilter) {
                    feed.forYouItems.filter {
                        when (state.mediaFilter) {
                            DiscoverMediaFilter.ALL -> true
                            DiscoverMediaFilter.MOVIES -> it.type == "movie"
                            DiscoverMediaFilter.SERIES -> it.type == "series"
                        }
                    }
                }
                val newReleases = remember(feed, state.mediaFilter) {
                    when (state.mediaFilter) {
                        DiscoverMediaFilter.ALL ->
                            feed.newReleasesMovies.take(12).zip(feed.newReleasesSeries.take(12))
                                .flatMap { listOf(it.first, it.second) }
                                .ifEmpty { feed.newReleasesMovies + feed.newReleasesSeries }
                                .distinctBy { it.id }
                        DiscoverMediaFilter.MOVIES -> feed.newReleasesMovies
                        DiscoverMediaFilter.SERIES -> feed.newReleasesSeries
                    }
                }
                val topRated = remember(feed, state.mediaFilter) {
                    when (state.mediaFilter) {
                        DiscoverMediaFilter.ALL ->
                            feed.topRatedMovies.take(10).zip(feed.topRatedSeries.take(10))
                                .flatMap { listOf(it.first, it.second) }
                                .ifEmpty { feed.topRatedMovies + feed.topRatedSeries }
                                .distinctBy { it.id }
                        DiscoverMediaFilter.MOVIES -> feed.topRatedMovies
                        DiscoverMediaFilter.SERIES -> feed.topRatedSeries
                    }
                }

                val platformCondensed = remember(feed, state.mediaFilter) {
                    when (state.mediaFilter) {
                        DiscoverMediaFilter.ALL ->
                            feed.platformTrendingMovies.zip(feed.platformTrendingSeries)
                                .flatMap { listOf(it.first, it.second) }
                                .ifEmpty { feed.platformTrendingMovies + feed.platformTrendingSeries }
                                .distinctBy { it.id }
                        DiscoverMediaFilter.MOVIES -> feed.platformTrendingMovies
                        DiscoverMediaFilter.SERIES -> feed.platformTrendingSeries
                    }
                }

                val filteredSpotlights = remember(feed, state.mediaFilter) {
                    feed.genreSpotlights.mapNotNull { row ->
                        val itemsFiltered = row.items.filter {
                            when (state.mediaFilter) {
                                DiscoverMediaFilter.ALL -> true
                                DiscoverMediaFilter.MOVIES -> it.type == "movie"
                                DiscoverMediaFilter.SERIES -> it.type == "series"
                            }
                        }
                        if (itemsFiltered.isEmpty()) null else row.copy(items = itemsFiltered)
                    }
                }

                val feedRowEntries = remember(
                    filteredForYou,
                    platformCondensed,
                    showMovies,
                    showSeries,
                    feed.topMovies,
                    feed.topSeries,
                    newReleases,
                    filteredSpotlights,
                    topRated
                ) {
                    buildList {
                        var idx = 0
                        if (filteredForYou.isNotEmpty()) add(DiscoverRowEntry("fy", idx++, filteredForYou.size))
                        if (platformCondensed.isNotEmpty()) add(DiscoverRowEntry("pt", idx++, platformCondensed.size))
                        if (showMovies && feed.topMovies.isNotEmpty()) add(DiscoverRowEntry("t10m", idx++, feed.topMovies.size))
                        if (showSeries && feed.topSeries.isNotEmpty()) add(DiscoverRowEntry("t10s", idx++, feed.topSeries.size))
                        if (newReleases.isNotEmpty()) add(DiscoverRowEntry("nr", idx++, newReleases.size))
                        filteredSpotlights.forEach { spot -> add(DiscoverRowEntry(spot.key, idx++, spot.items.size)) }
                        if (topRated.isNotEmpty()) add(DiscoverRowEntry("tr", idx, topRated.size))
                    }
                }
                val feedPosByKey = remember(feedRowEntries) {
                    feedRowEntries.withIndex().associate { (pos, e) -> e.key to pos }
                }

                if (feedRowEntries.isEmpty()) {
                    val scan = state.availabilityScan
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (scan != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                                Text(
                                    text = "Vérification des sources (${scan.filterLabel})… (${scan.checkedCount}/${scan.totalCount})",
                                    color = FreeFlixColors.TextSecondary,
                                    fontSize = 15.sp
                                )
                            }
                        } else {
                            Text(
                                text = "Aucun contenu compatible trouvé en ${state.activeFilterLabel ?: "langue/qualité choisie"}.",
                                color = FreeFlixColors.TextSecondary,
                                fontSize = 16.sp
                            )
                        }
                    }
                } else {
                    val feedListState = rememberLazyListState()
                    moveDownFromGenreRef.action = {
                        focusDiscoverRow(feedListState, feedRowEntries, 0)
                        true
                    }
                    val horizontalBringIntoViewSpec = LocalBringIntoViewSpec.current
                    val verticalBringIntoViewSpec = rememberKeepInViewBringIntoViewSpec()

                    Box(modifier = Modifier.fillMaxSize()) {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides verticalBringIntoViewSpec) {
                        LazyColumn(
                            state = feedListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 42.dp)
                        ) {
                    if (filteredForYou.isNotEmpty()) {
                        val rowKey = "fy"
                        val rowPos = feedPosByKey[rowKey] ?: 0
                        item(key = "for_you") {
                            DiscoverPosterRowSection(
                                title = feed.forYouTitle,
                                items = filteredForYou,
                                rowKey = rowKey,
                                horizontalPad = horizontalPad,
                                posterWidth = posterWidth,
                                isCompact = isCompact,
                                rowListState = rowListStates.getOrPut(rowKey) { LazyListState() },
                                rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                                anchorIndex = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, filteredForYou.lastIndex),
                                onItemFocused = { lastFocusedIndexByRow[rowKey] = it },
                                onMoveUp = {
                                    if (rowPos == 0) runCatching { genreRowFocusRequester.requestFocus() }
                                    else focusDiscoverRow(feedListState, feedRowEntries, rowPos - 1)
                                    true
                                },
                                onMoveDown = {
                                    if (rowPos < feedRowEntries.lastIndex) {
                                        focusDiscoverRow(feedListState, feedRowEntries, rowPos + 1)
                                    }
                                    true
                                },
                                onOpenDetail = onOpenDetail,
                                horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
                            )
                        }
                    }

                    if (platformCondensed.isNotEmpty()) {
                        val rowKey = "pt"
                        val rowPos = feedPosByKey[rowKey] ?: 0
                        item(key = "platform_condensed") {
                            DiscoverPosterRowSection(
                                title = "Populaires · Toutes les plateformes",
                                items = platformCondensed,
                                rowKey = rowKey,
                                horizontalPad = horizontalPad,
                                posterWidth = posterWidth,
                                isCompact = isCompact,
                                rowListState = rowListStates.getOrPut(rowKey) { LazyListState() },
                                rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                                anchorIndex = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, platformCondensed.lastIndex),
                                badgeById = feed.platformBadges,
                                onItemFocused = { lastFocusedIndexByRow[rowKey] = it },
                                onMoveUp = {
                                    if (rowPos == 0) runCatching { genreRowFocusRequester.requestFocus() }
                                    else focusDiscoverRow(feedListState, feedRowEntries, rowPos - 1)
                                    true
                                },
                                onMoveDown = {
                                    if (rowPos < feedRowEntries.lastIndex) {
                                        focusDiscoverRow(feedListState, feedRowEntries, rowPos + 1)
                                    }
                                    true
                                },
                                onOpenDetail = onOpenDetail,
                                horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
                            )
                        }
                    }

                    if (showMovies && feed.topMovies.isNotEmpty()) {
                        val rowKey = "t10m"
                        val rowPos = feedPosByKey[rowKey] ?: 0
                        val rowListState = rowListStates.getOrPut(rowKey) { LazyListState() }
                        val rowRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() }
                        val anchorIdx = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, feed.topMovies.lastIndex)
                        item(key = "top10_movies") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown) {
                                            when (event.key) {
                                                Key.DirectionUp -> {
                                                    if (rowPos == 0) runCatching { genreRowFocusRequester.requestFocus() }
                                                    else focusDiscoverRow(feedListState, feedRowEntries, rowPos - 1)
                                                    true
                                                }
                                                Key.DirectionDown -> {
                                                    if (rowPos < feedRowEntries.lastIndex) {
                                                        focusDiscoverRow(feedListState, feedRowEntries, rowPos + 1)
                                                    }
                                                    true
                                                }
                                                else -> false
                                            }
                                        } else false
                                    }
                            ) {
                                RowSectionHeader(
                                    if (isKidsMode) "Top 10 Kids · Films" else "Top 10 du moment · Films",
                                    isCompact = isCompact
                                )
                                CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                LazyRow(
                                    state = rowListState,
                                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 22.dp)
                                ) {
                                    itemsIndexed(
                                        items = feed.topMovies,
                                        key = { _, it -> "t10m_${it.id}" }
                                    ) { idx, item ->
                                        val mod = Modifier
                                            .onFocusChanged { if (it.hasFocus) lastFocusedIndexByRow[rowKey] = idx }
                                            .let { if (idx == anchorIdx) it.focusRequester(rowRequester) else it }
                                        TopTenPosterCard(
                                            rank = idx + 1,
                                            title = item.name,
                                            posterUrl = item.bestPosterUrl,
                                            subtitle = item.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" },
                                            cardWidth = posterWidth,
                                            modifier = mod,
                                            onClick = { onOpenDetail(item) }
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }

                    if (showSeries && feed.topSeries.isNotEmpty()) {
                        val rowKey = "t10s"
                        val rowPos = feedPosByKey[rowKey] ?: 0
                        val rowListState = rowListStates.getOrPut(rowKey) { LazyListState() }
                        val rowRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() }
                        val anchorIdx = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, feed.topSeries.lastIndex)
                        item(key = "top10_series") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown) {
                                            when (event.key) {
                                                Key.DirectionUp -> {
                                                    if (rowPos == 0) runCatching { genreRowFocusRequester.requestFocus() }
                                                    else focusDiscoverRow(feedListState, feedRowEntries, rowPos - 1)
                                                    true
                                                }
                                                Key.DirectionDown -> {
                                                    if (rowPos < feedRowEntries.lastIndex) {
                                                        focusDiscoverRow(feedListState, feedRowEntries, rowPos + 1)
                                                    }
                                                    true
                                                }
                                                else -> false
                                            }
                                        } else false
                                    }
                            ) {
                                RowSectionHeader(
                                    if (isKidsMode) "Top 10 Kids · Séries" else "Top 10 du moment · Séries",
                                    isCompact = isCompact
                                )
                                CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                LazyRow(
                                    state = rowListState,
                                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 22.dp)
                                ) {
                                    itemsIndexed(
                                        items = feed.topSeries,
                                        key = { _, it -> "t10s_${it.id}" }
                                    ) { idx, item ->
                                        val mod = Modifier
                                            .onFocusChanged { if (it.hasFocus) lastFocusedIndexByRow[rowKey] = idx }
                                            .let { if (idx == anchorIdx) it.focusRequester(rowRequester) else it }
                                        TopTenPosterCard(
                                            rank = idx + 1,
                                            title = item.name,
                                            posterUrl = item.bestPosterUrl,
                                            subtitle = item.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" },
                                            cardWidth = posterWidth,
                                            modifier = mod,
                                            onClick = { onOpenDetail(item) }
                                        )
                                    }
                                }
                                }
                            }
                        }
                    }

                    if (newReleases.isNotEmpty()) {
                        val rowKey = "nr"
                        val rowPos = feedPosByKey[rowKey] ?: 0
                        item(key = "new_releases") {
                            DiscoverPosterRowSection(
                                title = "Sorties récentes (${feed.currentYear})",
                                items = newReleases,
                                rowKey = rowKey,
                                horizontalPad = horizontalPad,
                                posterWidth = posterWidth,
                                isCompact = isCompact,
                                rowListState = rowListStates.getOrPut(rowKey) { LazyListState() },
                                rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                                anchorIndex = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, newReleases.lastIndex),
                                onItemFocused = { lastFocusedIndexByRow[rowKey] = it },
                                onMoveUp = {
                                    if (rowPos == 0) runCatching { genreRowFocusRequester.requestFocus() }
                                    else focusDiscoverRow(feedListState, feedRowEntries, rowPos - 1)
                                    true
                                },
                                onMoveDown = {
                                    if (rowPos < feedRowEntries.lastIndex) {
                                        focusDiscoverRow(feedListState, feedRowEntries, rowPos + 1)
                                    }
                                    true
                                },
                                onOpenDetail = onOpenDetail,
                                horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
                            )
                        }
                    }

                    items(filteredSpotlights, key = { it.key }) { row ->
                        val rowKey = row.key
                        val rowPos = feedPosByKey[rowKey] ?: 0
                        DiscoverPosterRowSection(
                            title = row.title,
                            items = row.items,
                            rowKey = rowKey,
                            horizontalPad = horizontalPad,
                            posterWidth = posterWidth,
                            isCompact = isCompact,
                            rowListState = rowListStates.getOrPut(rowKey) { LazyListState() },
                            rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                            anchorIndex = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, row.items.lastIndex),
                            onItemFocused = { lastFocusedIndexByRow[rowKey] = it },
                            onMoveUp = {
                                if (rowPos == 0) runCatching { genreRowFocusRequester.requestFocus() }
                                else focusDiscoverRow(feedListState, feedRowEntries, rowPos - 1)
                                true
                            },
                            onMoveDown = {
                                if (rowPos < feedRowEntries.lastIndex) {
                                    focusDiscoverRow(feedListState, feedRowEntries, rowPos + 1)
                                }
                                true
                            },
                            onOpenDetail = onOpenDetail,
                            horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
                        )
                    }

                    if (topRated.isNotEmpty()) {
                        val rowKey = "tr"
                        val rowPos = feedPosByKey[rowKey] ?: 0
                        item(key = "top_rated") {
                            DiscoverPosterRowSection(
                                title = "Les mieux notés",
                                items = topRated,
                                rowKey = rowKey,
                                horizontalPad = horizontalPad,
                                posterWidth = posterWidth,
                                isCompact = isCompact,
                                rowListState = rowListStates.getOrPut(rowKey) { LazyListState() },
                                rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                                anchorIndex = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, topRated.lastIndex),
                                onItemFocused = { lastFocusedIndexByRow[rowKey] = it },
                                onMoveUp = {
                                    if (rowPos == 0) runCatching { genreRowFocusRequester.requestFocus() }
                                    else focusDiscoverRow(feedListState, feedRowEntries, rowPos - 1)
                                    true
                                },
                                onMoveDown = {
                                    if (rowPos < feedRowEntries.lastIndex) {
                                        focusDiscoverRow(feedListState, feedRowEntries, rowPos + 1)
                                    }
                                    true
                                },
                                onOpenDetail = onOpenDetail,
                                horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
                            )
                        }
                    }
                        }
                        }

                        state.availabilityScan?.let { scan ->
                            AvailabilityScanPill(
                                scan = scan,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = horizontalPad, bottom = 20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilteredMoviesSeriesDiscoverContent(
    label: String,
    keyPrefix: String,
    movies: List<MetaPreview>,
    series: List<MetaPreview>,
    mediaFilter: DiscoverMediaFilter,
    scan: AvailabilityScanProgress?,
    activeFilterLabel: String?,
    horizontalPad: androidx.compose.ui.unit.Dp,
    posterWidth: androidx.compose.ui.unit.Dp,
    isCompact: Boolean,
    rowListStates: MutableMap<String, LazyListState>,
    rowFocusRequesters: MutableMap<String, FocusRequester>,
    lastFocusedIndexByRow: MutableMap<String, Int>,
    onFocusRow: (LazyListState, List<DiscoverRowEntry>, Int) -> Unit,
    onMoveUpToFilters: () -> Boolean,
    onBindMoveDownFromFilters: ((() -> Boolean)?) -> Unit,
    onOpenDetail: (MetaPreview) -> Unit
) {
    val showMovies = mediaFilter != DiscoverMediaFilter.SERIES
    val showSeries = mediaFilter != DiscoverMediaFilter.MOVIES
    val hasVisibleItems = (showMovies && movies.isNotEmpty()) || (showSeries && series.isNotEmpty())

    if (!hasVisibleItems) {
        onBindMoveDownFromFilters(null)
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            if (scan != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                    Text(
                        text = "Vérification des sources (${scan.filterLabel})… (${scan.checkedCount}/${scan.totalCount})",
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 15.sp
                    )
                }
            } else {
                Text(
                    text = "Aucun contenu compatible trouvé en ${activeFilterLabel ?: "langue/qualité choisie"}.",
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 16.sp
                )
            }
        }
        return
    }

    val listState = rememberLazyListState()
    val rowEntries = buildList {
        var idx = 0
        if (showMovies && movies.isNotEmpty()) {
            add(DiscoverRowEntry("${keyPrefix}_m", idx++, movies.size))
        }
        if (showSeries && series.isNotEmpty()) {
            add(DiscoverRowEntry("${keyPrefix}_s", idx, series.size))
        }
    }
    val posByKey = rowEntries.withIndex().associate { (pos, e) -> e.key to pos }
    onBindMoveDownFromFilters(
        if (rowEntries.isNotEmpty()) {
            {
                onFocusRow(listState, rowEntries, 0)
                true
            }
        } else null
    )

    val horizontalBringIntoViewSpec = LocalBringIntoViewSpec.current
    val verticalBringIntoViewSpec = rememberKeepInViewBringIntoViewSpec()

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides verticalBringIntoViewSpec) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp)
        ) {
            if (showMovies && movies.isNotEmpty()) {
                val rowKey = "${keyPrefix}_m"
                val rowPos = posByKey[rowKey] ?: 0
                item(key = "${keyPrefix}_movies") {
                    DiscoverPosterRowSection(
                        title = "Films · $label",
                        items = movies,
                        rowKey = rowKey,
                        horizontalPad = horizontalPad,
                        posterWidth = posterWidth,
                        isCompact = isCompact,
                        rowListState = rowListStates.getOrPut(rowKey) { LazyListState() },
                        rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                        anchorIndex = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, movies.lastIndex),
                        onItemFocused = { lastFocusedIndexByRow[rowKey] = it },
                        onMoveUp = {
                            if (rowPos == 0) onMoveUpToFilters()
                            else {
                                onFocusRow(listState, rowEntries, rowPos - 1)
                                true
                            }
                        },
                        onMoveDown = {
                            if (rowPos < rowEntries.lastIndex) {
                                onFocusRow(listState, rowEntries, rowPos + 1)
                            }
                            true
                        },
                        onOpenDetail = onOpenDetail,
                        horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
                    )
                }
            }

            if (showSeries && series.isNotEmpty()) {
                val rowKey = "${keyPrefix}_s"
                val rowPos = posByKey[rowKey] ?: 0
                item(key = "${keyPrefix}_series") {
                    DiscoverPosterRowSection(
                        title = "Séries · $label",
                        items = series,
                        rowKey = rowKey,
                        horizontalPad = horizontalPad,
                        posterWidth = posterWidth,
                        isCompact = isCompact,
                        rowListState = rowListStates.getOrPut(rowKey) { LazyListState() },
                        rowFocusRequester = rowFocusRequesters.getOrPut(rowKey) { FocusRequester() },
                        anchorIndex = (lastFocusedIndexByRow[rowKey] ?: 0).coerceIn(0, series.lastIndex),
                        onItemFocused = { lastFocusedIndexByRow[rowKey] = it },
                        onMoveUp = {
                            if (rowPos == 0) onMoveUpToFilters()
                            else {
                                onFocusRow(listState, rowEntries, rowPos - 1)
                                true
                            }
                        },
                        onMoveDown = {
                            if (rowPos < rowEntries.lastIndex) {
                                onFocusRow(listState, rowEntries, rowPos + 1)
                            }
                            true
                        },
                        onOpenDetail = onOpenDetail,
                        horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
                    )
                }
            }
        }
        }

        scan?.let {
            AvailabilityScanPill(
                scan = it,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = horizontalPad, bottom = 20.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiscoverPosterRowSection(
    title: String,
    items: List<MetaPreview>,
    rowKey: String,
    horizontalPad: androidx.compose.ui.unit.Dp,
    posterWidth: androidx.compose.ui.unit.Dp,
    isCompact: Boolean,
    rowListState: LazyListState,
    rowFocusRequester: FocusRequester,
    anchorIndex: Int,
    onItemFocused: (Int) -> Unit,
    onMoveUp: () -> Boolean,
    onMoveDown: () -> Boolean,
    onOpenDetail: (MetaPreview) -> Unit,
    badgeById: Map<String, String> = emptyMap(),
    horizontalBringIntoViewSpec: BringIntoViewSpec = LocalBringIntoViewSpec.current
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp -> onMoveUp()
                        Key.DirectionDown -> onMoveDown()
                        else -> false
                    }
                } else false
            }
    ) {
        RowSectionHeader(title, isCompact = isCompact)
        PosterRow(
            items = items,
            horizontalPad = horizontalPad,
            posterWidth = posterWidth,
            isCompact = isCompact,
            keyPrefix = rowKey,
            listState = rowListState,
            anchorIndex = anchorIndex,
            rowFocusRequester = rowFocusRequester,
            onItemFocused = onItemFocused,
            onOpenDetail = onOpenDetail,
            badgeById = badgeById,
            horizontalBringIntoViewSpec = horizontalBringIntoViewSpec
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    isAccent: Boolean,
    modifier: Modifier = Modifier,
    accentColor: Color = FreeFlixColors.NetflixRed,
    onClick: () -> Unit
) {
    FreeFlixFocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        containerColor = when {
            selected && isAccent -> accentColor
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterRow(
    items: List<MetaPreview>,
    horizontalPad: androidx.compose.ui.unit.Dp,
    posterWidth: androidx.compose.ui.unit.Dp,
    isCompact: Boolean,
    keyPrefix: String,
    listState: LazyListState = remember { LazyListState() },
    anchorIndex: Int = 0,
    rowFocusRequester: FocusRequester? = null,
    onItemFocused: (Int) -> Unit = {},
    onOpenDetail: (MetaPreview) -> Unit,
    badgeById: Map<String, String> = emptyMap(),
    horizontalBringIntoViewSpec: BringIntoViewSpec = LocalBringIntoViewSpec.current
) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
    ) {
        itemsIndexed(items, key = { _, it -> "${keyPrefix}_${it.id}" }) { idx, item ->
            val sub = listOfNotNull(
                badgeById[item.id]?.takeIf { it.isNotBlank() },
                item.releaseInfo?.takeIf { it.isNotBlank() },
                item.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" }
            ).joinToString(" · ").ifBlank { null }

            val mod = Modifier
                .onFocusChanged { if (it.hasFocus) onItemFocused(idx) }
                .let {
                    if (rowFocusRequester != null && idx == anchorIndex) {
                        it.focusRequester(rowFocusRequester)
                    } else it
                }

            PosterCard(
                title = item.name,
                posterUrl = item.bestPosterUrl,
                subtitle = sub,
                cardWidth = posterWidth,
                modifier = mod,
                onClick = { onOpenDetail(item) }
            )
        }
    }
    }
}
