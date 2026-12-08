package io.freeflix.tv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.ui.HomeUiState
import io.freeflix.tv.ui.components.AvailabilityScanPill
import io.freeflix.tv.ui.components.ContinueWatchingCard
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.HeroBanner
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.components.rememberKeepInViewBringIntoViewSpec
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private data class HomeRowEntry(
    val key: String,
    val lazyColumnIndex: Int,
    val itemCount: Int
)

private class HomeFocusRowTracker {
    var activeRowKey: String? = null
}

@OptIn(ExperimentalFoundationApi::class)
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
    scrollToTopTrigger: Int = 0,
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
                        focusedContentColor = Color.White,
                        modifier = Modifier
                            .focusRequester(contentFocusRequester)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                    onMoveUpToTopBar?.invoke() == true
                                } else false
                            }
                    ) {
                        Text("Réessayer", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        feed != null -> {
            val hasAnyFocusableContent = feed.hero != null ||
                feed.continueWatching.isNotEmpty() ||
                feed.myList.isNotEmpty() ||
                feed.catalogRows.isNotEmpty()

            if (!hasAnyFocusableContent) {
                LaunchedEffect(Unit) { onScrollStateChanged(true) }
                val scan = state.availabilityScan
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
                        if (scan != null) {
                            CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                            Text(
                                text = "Vérification des sources (${scan.filterLabel})… (${scan.checkedCount}/${scan.totalCount})",
                                color = FreeFlixColors.TextSecondary,
                                fontSize = 16.sp
                            )
                        } else {
                            Text(
                                text = "Aucun contenu disponible en ${state.activeFilterLabel ?: "langue/qualité choisie"}.",
                                color = FreeFlixColors.TextPrimary,
                                fontSize = 18.sp
                            )
                            FreeFlixButton(
                                onClick = onRetry,
                                containerColor = FreeFlixColors.NetflixRed,
                                focusedContainerColor = FreeFlixColors.NetflixRedBright,
                                contentColor = Color.White,
                                focusedContentColor = Color.White,
                                modifier = Modifier
                                    .focusRequester(contentFocusRequester)
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                            onMoveUpToTopBar?.invoke() == true
                                        } else false
                                    }
                            ) {
                                Text("Réessayer", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                return
            }

            val listState = rememberLazyListState()
            val scope = rememberCoroutineScope()
            var hasRequestedInitialFocus by remember { mutableStateOf(false) }
            val rowListStates = remember { mutableMapOf<String, LazyListState>() }
            val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
            val lastFocusedIndexByRow = remember { mutableMapOf<String, Int>() }
            val focusTracker = remember { HomeFocusRowTracker() }

            var nextIdx = 1
            val continueIndex = if (feed.continueWatching.isNotEmpty()) nextIdx++ else -1
            val myListIndex = if (feed.myList.isNotEmpty()) nextIdx++ else -1
            val catalogStartIndex = nextIdx

            val rowEntries = remember(feed.continueWatching, feed.myList, feed.catalogRows, continueIndex, myListIndex, catalogStartIndex) {
                buildList {
                    if (feed.continueWatching.isNotEmpty()) {
                        add(HomeRowEntry("continue_watching", continueIndex, feed.continueWatching.size))
                    }
                    if (feed.myList.isNotEmpty()) {
                        add(HomeRowEntry("my_list_row", myListIndex, feed.myList.size))
                    }
                    feed.catalogRows.forEachIndexed { offset, row ->
                        add(HomeRowEntry(row.key, catalogStartIndex + offset, row.items.size))
                    }
                }
            }
            val rowPosByKey = remember(rowEntries) {
                rowEntries.withIndex().associate { (pos, entry) -> entry.key to pos }
            }

            fun requesterForRow(rowPos: Int, rowKey: String): FocusRequester {
                return if (feed.hero == null && rowPos == 0) contentFocusRequester
                else rowFocusRequesters.getOrPut(rowKey) { FocusRequester() }
            }

            fun focusHeroOrTopBar() {
                if (feed.hero != null) {
                    focusTracker.activeRowKey = "hero"
                    scope.launch {
                        listState.animateScrollToItem(0, 0)
                        withFrameNanos {}
                        runCatching { contentFocusRequester.requestFocus() }
                    }
                } else {
                    focusTracker.activeRowKey = null
                    onMoveUpToTopBar?.invoke()
                }
            }

            fun focusRow(targetRowPos: Int) {
                val entry = rowEntries.getOrNull(targetRowPos) ?: return
                val targetItemIdx = (lastFocusedIndexByRow[entry.key] ?: 0)
                    .coerceIn(0, (entry.itemCount - 1).coerceAtLeast(0))
                val requester = requesterForRow(targetRowPos, entry.key)
                val rowListState = rowListStates.getOrPut(entry.key) { LazyListState() }
                focusTracker.activeRowKey = entry.key
                scope.launch {
                    if (targetRowPos == 0 && feed.hero == null) {
                        listState.animateScrollToItem(0, 0)
                    } else {
                        listState.animateScrollToItem(entry.lazyColumnIndex, -topBarOffsetPx)
                    }
                    val isVisible = rowListState.layoutInfo.visibleItemsInfo.any { it.index == targetItemIdx }
                    if (!isVisible) {
                        rowListState.scrollToItem(targetItemIdx)
                    }
                    withFrameNanos {}
                    val moved = runCatching { requester.requestFocus() }.isSuccess
                    if (!moved) {
                        withFrameNanos {}
                        runCatching { requester.requestFocus() }
                    }
                }
            }

            LaunchedEffect(listState) {
                snapshotFlow {
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40
                }
                    .distinctUntilChanged()
                    .collect { isAtTop -> onScrollStateChanged(isAtTop) }
            }

            LaunchedEffect(hasAnyFocusableContent, isCompact) {
                if (!isCompact && hasAnyFocusableContent && !hasRequestedInitialFocus) {
                    hasRequestedInitialFocus = true
                    withFrameNanos {}
                    runCatching { contentFocusRequester.requestFocus() }
                }
            }

            LaunchedEffect(scrollToTopTrigger) {
                if (scrollToTopTrigger > 0) {
                    focusTracker.activeRowKey = if (feed.hero != null) "hero" else rowEntries.firstOrNull()?.key
                    listState.animateScrollToItem(0, 0)
                    withFrameNanos {}
                    runCatching { contentFocusRequester.requestFocus() }
                }
            }

            val heroAtTop by remember(listState) {
                derivedStateOf {
                    listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60
                }
            }
            val horizontalBringIntoViewSpec = LocalBringIntoViewSpec.current
            val verticalBringIntoViewSpec = rememberKeepInViewBringIntoViewSpec(
                leadingPaddingPx = topBarOffsetPx.toFloat()
            )

            Box(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalBringIntoViewSpec provides verticalBringIntoViewSpec) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FreeFlixColors.Background),
                    contentPadding = PaddingValues(bottom = if (isCompact) 24.dp else 56.dp)
                ) {
                if (feed.hero != null) {
                    item(key = "hero", contentType = "hero") {
                        HeroBanner(
                            item = feed.hero,
                            isInMyList = isInMyList(feed.hero.id),
                            isCompact = isCompact,
                            onPlayClick = { onPlayOneClick(feed.hero) },
                            onDetailsClick = { onOpenDetail(feed.hero) },
                            onToggleMyList = { onToggleMyList(feed.hero) },
                            playFocusRequester = contentFocusRequester,
                            onMoveUp = {
                                focusTracker.activeRowKey = null
                                scope.launch { listState.animateScrollToItem(0, 0) }
                                onMoveUpToTopBar?.invoke() == true
                            },
                            onMoveDown = if (rowEntries.isNotEmpty()) {
                                {
                                    focusRow(0)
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
                                if (focusState.hasFocus && focusTracker.activeRowKey != "hero") {
                                    focusTracker.activeRowKey = "hero"
                                    scope.launch { listState.animateScrollToItem(0, 0) }
                                }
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
                        val rowKey = "continue_watching"
                        val rowPos = rowPosByKey[rowKey] ?: 0
                        val rowListState = rowListStates.getOrPut(rowKey) { LazyListState() }
                        val anchorIdx = (lastFocusedIndexByRow[rowKey] ?: 0)
                            .coerceIn(0, feed.continueWatching.lastIndex)
                        val rowRequester = requesterForRow(rowPos, rowKey)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionUp -> {
                                                if (rowPos == 0) focusHeroOrTopBar() else focusRow(rowPos - 1)
                                                true
                                            }
                                            Key.DirectionDown -> {
                                                if (rowPos < rowEntries.lastIndex) focusRow(rowPos + 1)
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                        ) {
                            RowSectionHeader(title = "Continuer à regarder", isCompact = isCompact)
                            CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                            LazyRow(
                                state = rowListState,
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                            ) {
                                itemsIndexed(
                                    items = feed.continueWatching,
                                    key = { _, it -> "cw_${it.id}" }
                                ) { idx, item ->
                                    val cardMod = Modifier
                                        .onFocusChanged { focusState ->
                                            if (focusState.hasFocus) {
                                                lastFocusedIndexByRow[rowKey] = idx
                                                if (focusTracker.activeRowKey != rowKey) {
                                                    focusTracker.activeRowKey = rowKey
                                                    scope.launch {
                                                        listState.animateScrollToItem(continueIndex, -topBarOffsetPx)
                                                    }
                                                }
                                            }
                                        }
                                        .let { if (idx == anchorIdx) it.focusRequester(rowRequester) else it }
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
                }

                if (feed.myList.isNotEmpty()) {
                    item(key = "my_list_row", contentType = "poster_row") {
                        val rowKey = "my_list_row"
                        val rowPos = rowPosByKey[rowKey] ?: 0
                        val rowListState = rowListStates.getOrPut(rowKey) { LazyListState() }
                        val anchorIdx = (lastFocusedIndexByRow[rowKey] ?: 0)
                            .coerceIn(0, feed.myList.lastIndex)
                        val rowRequester = requesterForRow(rowPos, rowKey)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionUp -> {
                                                if (rowPos == 0) focusHeroOrTopBar() else focusRow(rowPos - 1)
                                                true
                                            }
                                            Key.DirectionDown -> {
                                                if (rowPos < rowEntries.lastIndex) focusRow(rowPos + 1)
                                                true
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                        ) {
                            RowSectionHeader(title = "Ma liste", isCompact = isCompact)
                            CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                            LazyRow(
                                state = rowListState,
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                            ) {
                                itemsIndexed(
                                    items = feed.myList,
                                    key = { _, it -> "ml_${it.id}" }
                                ) { idx, item ->
                                    val cardMod = Modifier
                                        .onFocusChanged { focusState ->
                                            if (focusState.hasFocus) {
                                                lastFocusedIndexByRow[rowKey] = idx
                                                if (focusTracker.activeRowKey != rowKey) {
                                                    focusTracker.activeRowKey = rowKey
                                                    scope.launch {
                                                        listState.animateScrollToItem(myListIndex, -topBarOffsetPx)
                                                    }
                                                }
                                            }
                                        }
                                        .let { if (idx == anchorIdx) it.focusRequester(rowRequester) else it }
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
                }

                itemsIndexed(
                    items = feed.catalogRows,
                    key = { _, row -> row.key },
                    contentType = { _, _ -> "poster_row" }
                ) { rowOffset, row ->
                    val rowIndex = catalogStartIndex + rowOffset
                    val rowPos = rowPosByKey[row.key] ?: 0
                    val rowListState = rowListStates.getOrPut(row.key) { LazyListState() }
                    val anchorIdx = (lastFocusedIndexByRow[row.key] ?: 0)
                        .coerceIn(0, (row.items.lastIndex).coerceAtLeast(0))
                    val rowRequester = requesterForRow(rowPos, row.key)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown) {
                                    when (event.key) {
                                        Key.DirectionUp -> {
                                            if (rowPos == 0) focusHeroOrTopBar() else focusRow(rowPos - 1)
                                            true
                                        }
                                        Key.DirectionDown -> {
                                            if (rowPos < rowEntries.lastIndex) focusRow(rowPos + 1)
                                            true
                                        }
                                        else -> false
                                    }
                                } else false
                            }
                    ) {
                        RowSectionHeader(title = row.title, isCompact = isCompact)
                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                        LazyRow(
                            state = rowListState,
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                        ) {
                            itemsIndexed(
                                items = row.items,
                                key = { _, it -> "${row.key}_${it.id}" }
                            ) { idx, item ->
                                val cardMod = Modifier
                                    .onFocusChanged { focusState ->
                                        if (focusState.hasFocus) {
                                            lastFocusedIndexByRow[row.key] = idx
                                            if (focusTracker.activeRowKey != row.key) {
                                                focusTracker.activeRowKey = row.key
                                                scope.launch {
                                                    listState.animateScrollToItem(rowIndex, -topBarOffsetPx)
                                                }
                                            }
                                        }
                                    }
                                    .let { if (idx == anchorIdx) it.focusRequester(rowRequester) else it }
                                val badge = if (row.key == "platforms_condensed") {
                                    feed.platformBadges[item.id]
                                } else null
                                val cardSubtitle = listOfNotNull(
                                    badge?.takeIf { it.isNotBlank() },
                                    item.releaseInfo?.takeIf { it.isNotBlank() }
                                ).joinToString(" · ").ifBlank { null }
                                PosterCard(
                                    title = item.name,
                                    posterUrl = item.bestPosterUrl,
                                    subtitle = cardSubtitle,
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
