package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.ui.HomeUiState
import io.freeflix.tv.ui.components.ContinueWatchingCard
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.HeroBanner
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    state: HomeUiState,
    isCompact: Boolean,
    isPlaybackBusy: Boolean = false,
    trailerAutoplayMode: TrailerAutoplayMode = TrailerAutoplayMode.WITH_SOUND,
    isInMyList: (String) -> Boolean,
    onRetry: () -> Unit,
    onPlayOneClick: (MetaPreview) -> Unit,
    onResumeLibraryItem: (LibraryItem) -> Unit,
    onOpenDetail: (MetaPreview) -> Unit,
    onToggleMyList: (MetaPreview) -> Unit,
    contentFocusRequester: FocusRequester = remember { FocusRequester() },
    onScrollStateChanged: (isAtTop: Boolean) -> Unit = {},
    onMoveUpToTopBar: (() -> Boolean)? = null
) {
    val feed = state.feed
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val posterWidth = if (isCompact) 124.dp else 136.dp
    val continueWidth = if (isCompact) 216.dp else 224.dp
    val topBarOffsetPx = with(LocalDensity.current) {
        if (isCompact) 64.dp.roundToPx() else 86.dp.roundToPx()
    }

    when {
        state.isLoading && feed == null -> {
            LaunchedEffect(Unit) { onScrollStateChanged(true) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FreeFlixColors.Background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                    Text(
                        text = "Chargement de votre espace Stremio…",
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            }
        }

        feed == null && state.errorMessage != null -> {
            LaunchedEffect(Unit) { onScrollStateChanged(true) }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FreeFlixColors.Background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = state.errorMessage,
                        color = FreeFlixColors.TextPrimary,
                        fontSize = 18.sp
                    )
                    FreeFlixButton(
                        onClick = onRetry,
                        containerColor = FreeFlixColors.NetflixRed,
                        focusedContainerColor = FreeFlixColors.NetflixRedBright,
                        contentColor = Color.White,
                        focusedContentColor = Color.White
                    ) {
                        Text("Réessayer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        feed != null -> {
            val listState = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val firstRowFocusRequester = remember { FocusRequester() }

            var nextIdx = 1
            val continueIndex = if (feed.continueWatching.isNotEmpty()) nextIdx++ else -1
            val myListIndex = if (feed.myList.isNotEmpty()) nextIdx++ else -1
            val catalogStartIndex = nextIdx
            val hasRowsBelowHero = feed.continueWatching.isNotEmpty() ||
                feed.myList.isNotEmpty() ||
                feed.catalogRows.isNotEmpty()

            LaunchedEffect(listState) {
                snapshotFlow {
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40
                }
                    .distinctUntilChanged()
                    .collect { isAtTop -> onScrollStateChanged(isAtTop) }
            }

            LaunchedEffect(feed.hero?.id, feed.catalogRows.size, isCompact) {
                if (!isCompact) {
                    withFrameNanos {}
                    runCatching { contentFocusRequester.requestFocus() }
                }
            }

            val showBackToTop by remember(listState) {
                derivedStateOf { listState.firstVisibleItemIndex > 0 }
            }
            val heroAtTop by remember(listState) {
                derivedStateOf {
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60
                }
            }

            if (!isCompact && showBackToTop) {
                PlatformBackHandler {
                    scope.launch {
                        listState.animateScrollToItem(0, 0)
                        withFrameNanos {}
                        runCatching { contentFocusRequester.requestFocus() }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(FreeFlixColors.Background),
                contentPadding = PaddingValues(bottom = if (isCompact) 24.dp else 56.dp)
            ) {
                if (feed.hero != null) {
                    item(key = "hero", contentType = "hero") {
                        var heroHadFocus by remember { mutableStateOf(false) }
                        HeroBanner(
                            item = feed.hero,
                            isInMyList = isInMyList(feed.hero.id),
                            isCompact = isCompact,
                            onPlayClick = { onPlayOneClick(feed.hero) },
                            onDetailsClick = { onOpenDetail(feed.hero) },
                            onToggleMyList = { onToggleMyList(feed.hero) },
                            playFocusRequester = contentFocusRequester,
                            onMoveUp = onMoveUpToTopBar,
                            onMoveDown = if (hasRowsBelowHero) {
                                {
                                    val moved = runCatching { firstRowFocusRequester.requestFocus() }.isSuccess
                                    if (!moved) {
                                        scope.launch {
                                            listState.animateScrollToItem(1, -topBarOffsetPx)
                                            withFrameNanos {}
                                            runCatching { firstRowFocusRequester.requestFocus() }
                                        }
                                    }
                                    true
                                }
                            } else null,
                            trailerYoutubeIds = feed.heroTrailerIds,
                            trailerActive = !isCompact &&
                                !isPlaybackBusy &&
                                heroAtTop &&
                                trailerAutoplayMode != TrailerAutoplayMode.OFF,
                            trailerAutoplayMode = trailerAutoplayMode,
                            modifier = Modifier.onFocusChanged { focusState ->
                                if (!heroHadFocus && focusState.hasFocus) {
                                    scope.launch { listState.animateScrollToItem(0, 0) }
                                }
                                heroHadFocus = focusState.hasFocus
                            }
                        )
                    }
                } else {
                    item(key = "top_spacer") {
                        Spacer(modifier = Modifier.height(if (isCompact) 56.dp else 88.dp))
                    }
                }

                if (feed.continueWatching.isNotEmpty()) {
                    item(key = "continue_watching", contentType = "continue_row") {
                        var rowHadFocus by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (!rowHadFocus && focusState.hasFocus) {
                                        scope.launch {
                                            listState.animateScrollToItem(continueIndex, -topBarOffsetPx)
                                        }
                                    }
                                    rowHadFocus = focusState.hasFocus
                                }
                        ) {
                            RowSectionHeader(title = "Continuer à regarder", isCompact = isCompact)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                            ) {
                                itemsIndexed(
                                    items = feed.continueWatching,
                                    key = { _, it -> "cw_${it.id}" }
                                ) { idx, item ->
                                    val isFirstAnchor = continueIndex == 1 && idx == 0
                                    val cardMod = if (isFirstAnchor) {
                                        Modifier.focusRequester(
                                            if (feed.hero == null) contentFocusRequester else firstRowFocusRequester
                                        )
                                    } else {
                                        Modifier
                                    }
                                    ContinueWatchingCard(
                                        item = item,
                                        cardWidth = continueWidth,
                                        onClick = { onResumeLibraryItem(item) },
                                        modifier = cardMod
                                    )
                                }
                            }
                        }
                    }
                }

                if (feed.myList.isNotEmpty()) {
                    item(key = "my_list_row", contentType = "poster_row") {
                        var rowHadFocus by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (!rowHadFocus && focusState.hasFocus) {
                                        scope.launch {
                                            listState.animateScrollToItem(myListIndex, -topBarOffsetPx)
                                        }
                                    }
                                    rowHadFocus = focusState.hasFocus
                                }
                        ) {
                            RowSectionHeader(title = "Ma liste", isCompact = isCompact)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                            ) {
                                itemsIndexed(
                                    items = feed.myList,
                                    key = { _, it -> "ml_${it.id}" }
                                ) { idx, item ->
                                    val isFirstAnchor = myListIndex == 1 && idx == 0
                                    val cardMod = if (isFirstAnchor) {
                                        Modifier.focusRequester(
                                            if (feed.hero == null) contentFocusRequester else firstRowFocusRequester
                                        )
                                    } else {
                                        Modifier
                                    }
                                    PosterCard(
                                        title = item.name,
                                        posterUrl = item.poster ?: item.background,
                                        cardWidth = posterWidth,
                                        modifier = cardMod,
                                        onClick = {
                                            onOpenDetail(
                                                MetaPreview(
                                                    id = item.id,
                                                    type = item.type,
                                                    name = item.name,
                                                    poster = item.poster,
                                                    background = item.background,
                                                    logo = item.logo
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = feed.catalogRows,
                    key = { _, row -> row.key },
                    contentType = { _, _ -> "poster_row" }
                ) { rowOffset, row ->
                    val rowIndex = catalogStartIndex + rowOffset
                    var rowHadFocus by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                if (!rowHadFocus && focusState.hasFocus) {
                                    scope.launch {
                                        listState.animateScrollToItem(rowIndex, -topBarOffsetPx)
                                    }
                                }
                                rowHadFocus = focusState.hasFocus
                            }
                    ) {
                        RowSectionHeader(title = row.title, isCompact = isCompact)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                        ) {
                            itemsIndexed(
                                items = row.items,
                                key = { _, it -> "${row.key}_${it.id}" }
                            ) { idx, item ->
                                val isFirstAnchor = rowIndex == 1 && idx == 0
                                val cardMod = if (isFirstAnchor) {
                                    Modifier.focusRequester(
                                        if (feed.hero == null) contentFocusRequester else firstRowFocusRequester
                                    )
                                } else {
                                    Modifier
                                }
                                PosterCard(
                                    title = item.name,
                                    posterUrl = item.bestPosterUrl,
                                    subtitle = item.releaseInfo,
                                    cardWidth = posterWidth,
                                    modifier = cardMod,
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

@Composable
fun RowSectionHeader(title: String, isCompact: Boolean = false) {
    val pad = if (isCompact) 18.dp else 48.dp
    Text(
        text = title,
        color = FreeFlixColors.TextPrimary,
        fontSize = if (isCompact) 18.sp else 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = pad, end = pad, top = if (isCompact) 14.dp else 18.dp, bottom = 4.dp)
    )
}
