package io.freeflix.tv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.domain.StreamAvailabilityFilter
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.ui.SearchUiState
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.components.rememberKeepInViewBringIntoViewSpec
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    isCompact: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onToggleHideUnavailable: (Boolean) -> Unit = {},
    onOpenDetail: (MetaPreview) -> Unit,
    contentFocusRequester: FocusRequester = remember { FocusRequester() },
    onMoveUpToTopBar: (() -> Boolean)? = null
) {
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val posterWidth = if (isCompact) 124.dp else 152.dp
    val moviesRowFocusRequester = remember { FocusRequester() }
    val seriesRowFocusRequester = remember { FocusRequester() }
    val showHiddenFocusRequester = remember { FocusRequester() }
    val resultsListState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()

    val displayedMovies = state.displayedMovies
    val displayedSeries = state.displayedSeries
    val compactAvailableBadge = state.activeFilterLabel
        ?.substringBefore("·")
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?: "HD"
    val showToggleButton = state.hasSearched && state.hiddenByFilterCount > 0
    val showStatusStrip = state.hasSearched &&
        state.activeFilterLabel != null &&
        (state.availabilityScan != null || state.hiddenByFilterCount > 0) &&
        (displayedMovies.isNotEmpty() || displayedSeries.isNotEmpty())
    val showEmptyBypassButton = state.hasSearched &&
        state.hideUnavailableResults &&
        state.hiddenByFilterCount > 0 &&
        displayedMovies.isEmpty() &&
        displayedSeries.isEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FreeFlixColors.Background)
            .padding(top = if (isCompact) 58.dp else 88.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 12.dp)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionUp -> onMoveUpToTopBar?.invoke() == true
                            Key.DirectionDown -> {
                                when {
                                    (showStatusStrip && showToggleButton) || showEmptyBypassButton -> {
                                        runCatching { showHiddenFocusRequester.requestFocus() }
                                        true
                                    }
                                    displayedMovies.isNotEmpty() -> {
                                        runCatching { moviesRowFocusRequester.requestFocus() }
                                        true
                                    }
                                    displayedSeries.isNotEmpty() -> {
                                        runCatching { seriesRowFocusRequester.requestFocus() }
                                        true
                                    }
                                    else -> false
                                }
                            }
                            else -> false
                        }
                    } else false
                },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Rechercher un film ou une série…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = FreeFlixColors.NetflixRed,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                    focusedPlaceholderColor = FreeFlixColors.TextMuted,
                    unfocusedPlaceholderColor = FreeFlixColors.TextMuted,
                    cursorColor = FreeFlixColors.NetflixRed
                ),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(contentFocusRequester)
            )

            FreeFlixButton(
                onClick = onSearch,
                containerColor = FreeFlixColors.NetflixRed,
                focusedContainerColor = FreeFlixColors.NetflixRedBright,
                contentColor = Color.White,
                focusedContentColor = Color.White
            ) {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = "Rechercher")
                if (!isCompact) {
                    Text(
                        text = "Rechercher",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }

        when {
            state.isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                }
            }

            state.hasSearched && displayedMovies.isEmpty() && displayedSeries.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val emptyText = if (state.hideUnavailableResults && state.hiddenByFilterCount > 0) {
                        "Aucun résultat disponible en ${state.activeFilterLabel ?: "VF/HD"} pour « ${state.query} » (${state.hiddenByFilterCount} titre(s) masqué(s) faute de source compatible)."
                    } else {
                        "Aucun résultat pour « ${state.query} »."
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = emptyText,
                            color = FreeFlixColors.TextSecondary,
                            fontSize = 17.sp,
                            textAlign = TextAlign.Center
                        )
                        if (showEmptyBypassButton) {
                            FreeFlixButton(
                                onClick = { onToggleHideUnavailable(false) },
                                containerColor = FreeFlixColors.NetflixRed,
                                focusedContainerColor = Color.White,
                                contentColor = Color.White,
                                focusedContentColor = Color.Black,
                                modifier = Modifier
                                    .focusRequester(showHiddenFocusRequester)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                            runCatching { contentFocusRequester.requestFocus() }
                                            true
                                        } else false
                                    }
                            ) {
                                Text(
                                    text = "Afficher tous les résultats",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            !state.hasSearched -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tapez un titre ci-dessus pour explorer vos catalogues Stremio.",
                        color = FreeFlixColors.TextMuted,
                        fontSize = 15.sp
                    )
                }
            }

            else -> {
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (showStatusStrip) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad, vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(FreeFlixColors.Surface)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                val scan = state.availabilityScan
                                if (scan != null) {
                                    CircularProgressIndicator(
                                        color = FreeFlixColors.NetflixRed,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                val statusText = buildString {
                                    if (scan != null) {
                                        append("Vérification ${scan.filterLabel}… (${scan.checkedCount}/${scan.totalCount})")
                                        if (state.hiddenByFilterCount > 0) {
                                            append(" · ")
                                        }
                                    }
                                    if (state.hiddenByFilterCount > 0) {
                                        if (state.hideUnavailableResults) {
                                            append("${state.hiddenByFilterCount} résultat(s) masqué(s)")
                                        } else {
                                            append("${state.hiddenByFilterCount} indisponible(s) en ${state.activeFilterLabel}")
                                        }
                                    }
                                }
                                Text(
                                    text = statusText,
                                    color = FreeFlixColors.TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                            if (showToggleButton) {
                                FreeFlixButton(
                                    onClick = { onToggleHideUnavailable(!state.hideUnavailableResults) },
                                    containerColor = if (state.hideUnavailableResults) FreeFlixColors.NetflixRed else Color.White.copy(alpha = 0.14f),
                                    focusedContainerColor = Color.White,
                                    contentColor = Color.White,
                                    focusedContentColor = Color.Black,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                                    modifier = Modifier
                                        .focusRequester(showHiddenFocusRequester)
                                        .onPreviewKeyEvent { event ->
                                            if (event.type == KeyEventType.KeyDown) {
                                                when (event.key) {
                                                    Key.DirectionUp -> {
                                                        runCatching { contentFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    Key.DirectionDown -> {
                                                        when {
                                                            displayedMovies.isNotEmpty() -> {
                                                                runCatching { moviesRowFocusRequester.requestFocus() }
                                                                true
                                                            }
                                                            displayedSeries.isNotEmpty() -> {
                                                                runCatching { seriesRowFocusRequester.requestFocus() }
                                                                true
                                                            }
                                                            else -> false
                                                        }
                                                    }
                                                    else -> false
                                                }
                                            } else false
                                        }
                                ) {
                                    Text(
                                        text = if (state.hideUnavailableResults) {
                                            "Afficher tous les résultats"
                                        } else {
                                            "Masquer les indisponibles"
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    val horizontalBringIntoViewSpec = LocalBringIntoViewSpec.current
                    val verticalBringIntoViewSpec = rememberKeepInViewBringIntoViewSpec()

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides verticalBringIntoViewSpec) {
                        LazyColumn(
                            state = resultsListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 36.dp)
                        ) {
                            if (displayedMovies.isNotEmpty()) {
                                item(key = "search_movies") {
                                    Column(
                                        modifier = Modifier.onPreviewKeyEvent { event ->
                                            if (event.type == KeyEventType.KeyDown) {
                                                when (event.key) {
                                                    Key.DirectionUp -> {
                                                        if (showStatusStrip && showToggleButton) {
                                                            runCatching { showHiddenFocusRequester.requestFocus() }
                                                        } else {
                                                            runCatching { contentFocusRequester.requestFocus() }
                                                        }
                                                        true
                                                    }
                                                    Key.DirectionDown -> {
                                                        if (displayedSeries.isNotEmpty()) {
                                                            scope.launch {
                                                                resultsListState.animateScrollToItem(1)
                                                                runCatching { seriesRowFocusRequester.requestFocus() }
                                                            }
                                                        }
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            } else false
                                        }
                                    ) {
                                        RowSectionHeader("Films", isCompact = isCompact)
                                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                                        ) {
                                            items(displayedMovies.size, key = { idx -> "sm_${displayedMovies[idx].id}" }) { idx ->
                                                val item = displayedMovies[idx]
                                                val key = StreamAvailabilityFilter.canonicalAvailabilityKey(item.type, item.id, item.imdbId)
                                                val isAvailable = key in state.verifiedAvailableKeys
                                                val isUnavailable = key in state.verifiedUnavailableKeys
                                                PosterCard(
                                                    title = item.name,
                                                    posterUrl = item.bestPosterUrl,
                                                    subtitle = item.releaseInfo,
                                                    cardWidth = posterWidth,
                                                    badgeText = when {
                                                        isAvailable -> compactAvailableBadge
                                                        isUnavailable -> "Indispo"
                                                        else -> null
                                                    },
                                                    badgeColor = if (isAvailable) Color(0xFF1B8A5A) else Color(0xFF3A3A44),
                                                    dimmed = isUnavailable,
                                                    modifier = if (idx == 0) Modifier.focusRequester(moviesRowFocusRequester) else Modifier,
                                                    onClick = { onOpenDetail(item) }
                                                )
                                            }
                                        }
                                        }
                                    }
                                }
                            }

                            if (displayedSeries.isNotEmpty()) {
                                item(key = "search_series") {
                                    Column(
                                        modifier = Modifier.onPreviewKeyEvent { event ->
                                            if (event.type == KeyEventType.KeyDown) {
                                                when (event.key) {
                                                    Key.DirectionUp -> {
                                                        if (displayedMovies.isNotEmpty()) {
                                                            scope.launch {
                                                                resultsListState.animateScrollToItem(0)
                                                                runCatching { moviesRowFocusRequester.requestFocus() }
                                                            }
                                                        } else if (showStatusStrip && showToggleButton) {
                                                            runCatching { showHiddenFocusRequester.requestFocus() }
                                                        } else {
                                                            runCatching { contentFocusRequester.requestFocus() }
                                                        }
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            } else false
                                        }
                                    ) {
                                        RowSectionHeader("Séries", isCompact = isCompact)
                                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                                        ) {
                                            items(displayedSeries.size, key = { idx -> "ss_${displayedSeries[idx].id}" }) { idx ->
                                                val item = displayedSeries[idx]
                                                val key = StreamAvailabilityFilter.canonicalAvailabilityKey(item.type, item.id, item.imdbId)
                                                val isAvailable = key in state.verifiedAvailableKeys
                                                val isUnavailable = key in state.verifiedUnavailableKeys
                                                PosterCard(
                                                    title = item.name,
                                                    posterUrl = item.bestPosterUrl,
                                                    subtitle = item.releaseInfo,
                                                    cardWidth = posterWidth,
                                                    badgeText = when {
                                                        isAvailable -> compactAvailableBadge
                                                        isUnavailable -> "Indispo"
                                                        else -> null
                                                    },
                                                    badgeColor = if (isAvailable) Color(0xFF1B8A5A) else Color(0xFF3A3A44),
                                                    dimmed = isUnavailable,
                                                    modifier = if (idx == 0) Modifier.focusRequester(seriesRowFocusRequester) else Modifier,
                                                    onClick = { onOpenDetail(item) }
                                                )
                                            }
                                        }
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}
