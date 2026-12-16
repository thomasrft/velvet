package io.freeflix.tv.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.data.domain.HomeRowStyle
import io.freeflix.tv.data.domain.RecommendationEngine
import io.freeflix.tv.data.domain.StreamingPlatform
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.repository.CatalogRowData
import io.freeflix.tv.data.repository.HomeFeedData
import io.freeflix.tv.ui.HomeUiState
import io.freeflix.tv.ui.components.AvailabilityScanPill
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.ContinueWatchingCard
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.HeroBanner
import io.freeflix.tv.ui.components.LandscapeBackdropCard
import io.freeflix.tv.ui.components.PlatformHubStrip
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.components.TopTenPosterCard
import io.freeflix.tv.ui.components.rememberKeepInViewBringIntoViewSpec
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.delay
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

private sealed interface HomeStageContent {
    data class Media(
        val preview: MetaPreview,
        val contextLabel: String? = null,
        val resumeHint: String? = null,
        val platformBadge: String? = null
    ) : HomeStageContent

    data class Platform(
        val platform: StreamingPlatform
    ) : HomeStageContent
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
    onOpenPlatform: (StreamingPlatform) -> Unit = {},
    contentFocusRequester: FocusRequester = remember { FocusRequester() },
    scrollToTopTrigger: Int = 0,
    onScrollStateChanged: (isAtTop: Boolean) -> Unit = {},
    onMoveUpToTopBar: (() -> Boolean)? = null
) {
    val feed = state.feed
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val posterWidth = if (isCompact) 124.dp else 142.dp
    val landscapeWidth = if (isCompact) 216.dp else 248.dp
    val continueWidth = if (isCompact) 216.dp else 232.dp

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

            if (isCompact) {
                CompactHomeContent(
                    feed = feed,
                    availabilityScan = state.availabilityScan,
                    horizontalPad = horizontalPad,
                    posterWidth = posterWidth,
                    landscapeWidth = landscapeWidth,
                    continueWidth = continueWidth,
                    isInMyList = isInMyList,
                    onPlayOneClick = onPlayOneClick,
                    onResumeLibraryItem = onResumeLibraryItem,
                    onOpenDetail = onOpenDetail,
                    onToggleMyList = onToggleMyList,
                    onOpenPlatform = onOpenPlatform,
                    scrollToTopTrigger = scrollToTopTrigger,
                    onScrollStateChanged = onScrollStateChanged
                )
            } else {
                TvDynamicStageHomeContent(
                    feed = feed,
                    availabilityScan = state.availabilityScan,
                    isPlaybackBusy = isPlaybackBusy,
                    trailerAutoplayMode = trailerAutoplayMode,
                    horizontalPad = horizontalPad,
                    posterWidth = posterWidth,
                    landscapeWidth = landscapeWidth,
                    continueWidth = continueWidth,
                    onResumeLibraryItem = onResumeLibraryItem,
                    onOpenDetail = onOpenDetail,
                    onOpenPlatform = onOpenPlatform,
                    contentFocusRequester = contentFocusRequester,
                    scrollToTopTrigger = scrollToTopTrigger,
                    onScrollStateChanged = onScrollStateChanged,
                    onMoveUpToTopBar = onMoveUpToTopBar
                )
            }
        }
    }
}

@Composable
private fun HomeStageDebouncer(
    defaultStage: HomeStageContent?,
    focusedStageState: State<HomeStageContent?>,
    debouncedStageState: MutableState<HomeStageContent?>
) {
    val effectiveStage = focusedStageState.value ?: defaultStage
    LaunchedEffect(effectiveStage) {
        if (debouncedStageState.value == null) {
            debouncedStageState.value = effectiveStage
        } else {
            delay(130L)
            debouncedStageState.value = effectiveStage
        }
    }
}

@Composable
private fun HomeSpotlightBackdrop(
    feed: HomeFeedData,
    debouncedStageState: State<HomeStageContent?>,
    isPlaybackBusy: Boolean,
    trailerAutoplayMode: TrailerAutoplayMode,
    isAtTopState: State<Boolean>,
    modifier: Modifier = Modifier
) {
    val debouncedStage = debouncedStageState.value
    val stageBackdropUrl = when (debouncedStage) {
        is HomeStageContent.Media -> debouncedStage.preview.bestBackdropUrl ?: debouncedStage.preview.bestPosterUrl
        is HomeStageContent.Platform, null -> null
    }
    val showHeroTrailer = trailerAutoplayMode != TrailerAutoplayMode.OFF &&
        (debouncedStage as? HomeStageContent.Media)?.preview?.id == feed.hero?.id &&
        feed.heroTrailerIds.isNotEmpty() &&
        !isPlaybackBusy &&
        isAtTopState.value

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(380.dp)
    ) {
        Crossfade(
            targetState = stageBackdropUrl,
            animationSpec = tween(durationMillis = 380)
        ) { url ->
            if (!url.isNullOrBlank()) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val accentColor = (debouncedStage as? HomeStageContent.Platform)?.platform?.accentHex?.let {
                    Color(it)
                } ?: FreeFlixColors.NetflixRed
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.32f),
                                    FreeFlixColors.Background
                                ),
                                radius = 900f
                            )
                        )
                )
            }
        }

        if (showHeroTrailer) {
            TrailerBackdropPlayer(
                youtubeIds = feed.heroTrailerIds,
                active = true,
                muted = trailerAutoplayMode == TrailerAutoplayMode.MUTED,
                dwellMs = 2_200L,
                onPlayingChanged = {},
                onAutoMuted = {},
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            FreeFlixColors.Background.copy(alpha = 0.96f),
                            FreeFlixColors.Background.copy(alpha = 0.78f),
                            FreeFlixColors.Background.copy(alpha = 0.22f)
                        )
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            FreeFlixColors.Background.copy(alpha = 0.56f),
                            Color.Transparent,
                            FreeFlixColors.Background.copy(alpha = 0.72f),
                            FreeFlixColors.Background
                        )
                    )
                )
        )
    }
}

@Composable
private fun HomeSpotlightInfo(
    debouncedStageState: State<HomeStageContent?>,
    horizontalPad: Dp
) {
    val debouncedStage = debouncedStageState.value
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(254.dp)
            .padding(top = 64.dp, start = horizontalPad, end = horizontalPad, bottom = 8.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        AnimatedContent(
            targetState = debouncedStage,
            transitionSpec = {
                fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(140))
            }
        ) { stage ->
            when (stage) {
                is HomeStageContent.Media -> {
                    val item = stage.preview
                    Column(
                        modifier = Modifier.fillMaxWidth(0.64f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        stage.contextLabel?.takeIf { it.isNotBlank() }?.let { eyebrow ->
                            Text(
                                text = eyebrow,
                                color = FreeFlixColors.VelvetGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!item.logo.isNullOrBlank()) {
                            AsyncImage(
                                model = item.logo,
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .height(48.dp)
                                    .fillMaxWidth(0.70f)
                            )
                        } else {
                            Text(
                                text = item.name,
                                color = FreeFlixColors.TextPrimary,
                                fontSize = 29.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BadgePill(
                                text = if (item.type == "series") "SÉRIE" else "FILM",
                                accent = true
                            )
                            stage.platformBadge?.takeIf { it.isNotBlank() }?.let { badge ->
                                BadgePill(text = badge, accent = false)
                            }
                            item.releaseInfo?.takeIf { it.isNotBlank() }?.let { year ->
                                Text(
                                    text = year,
                                    color = FreeFlixColors.TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            item.imdbRating?.takeIf { it.isNotBlank() }?.let { rating ->
                                Text(
                                    text = "★ $rating",
                                    color = Color(0xFFF5C518),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (item.genres.isNotEmpty()) {
                                Text(
                                    text = item.genres.take(3).joinToString(" · ") {
                                        RecommendationEngine.localizeGenre(it)
                                    },
                                    color = FreeFlixColors.TextSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val summary = stage.resumeHint?.takeIf { it.isNotBlank() }
                            ?: item.description?.takeIf { it.isNotBlank() }
                        summary?.let { text ->
                            Text(
                                text = text,
                                color = FreeFlixColors.TextSecondary,
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                is HomeStageContent.Platform -> {
                    val platform = stage.platform
                    Column(
                        modifier = Modifier.fillMaxWidth(0.64f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BadgePill(text = "PLATEFORME", accent = true)
                        Text(
                            text = "Explorer ${platform.displayName}",
                            color = FreeFlixColors.TextPrimary,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Films et séries tendances sur ${platform.displayName} — Appuyez sur OK pour parcourir tout le catalogue.",
                            color = FreeFlixColors.TextSecondary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            maxLines = 2
                        )
                    }
                }

                null -> Unit
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvDynamicStageHomeContent(
    feed: HomeFeedData,
    availabilityScan: io.freeflix.tv.data.repository.AvailabilityScanProgress?,
    isPlaybackBusy: Boolean,
    trailerAutoplayMode: TrailerAutoplayMode,
    horizontalPad: Dp,
    posterWidth: Dp,
    landscapeWidth: Dp,
    continueWidth: Dp,
    onResumeLibraryItem: (LibraryItem) -> Unit,
    onOpenDetail: (MetaPreview) -> Unit,
    onOpenPlatform: (StreamingPlatform) -> Unit,
    contentFocusRequester: FocusRequester,
    scrollToTopTrigger: Int,
    onScrollStateChanged: (Boolean) -> Unit,
    onMoveUpToTopBar: (() -> Boolean)?
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }
    val rowListStates = remember { mutableMapOf<String, LazyListState>() }
    val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val lastFocusedIndexByRow = remember { mutableMapOf<String, Int>() }
    val focusTracker = remember { HomeFocusRowTracker() }

    val defaultStage: HomeStageContent? = remember(feed) {
        val cwFirst = feed.continueWatching.firstOrNull()
        when {
            cwFirst != null -> HomeStageContent.Media(
                preview = cwFirst.toMetaPreview(),
                contextLabel = "CONTINUER À REGARDER",
                resumeHint = buildResumeHint(cwFirst)
            )
            feed.hero != null -> HomeStageContent.Media(
                preview = feed.hero,
                contextLabel = "À LA UNE",
                platformBadge = feed.platformBadges[feed.hero.id]
            )
            else -> feed.catalogRows.firstOrNull()?.let { firstRow ->
                firstRow.items.firstOrNull()?.let { item ->
                    HomeStageContent.Media(
                        preview = item,
                        contextLabel = firstRow.title.uppercase(),
                        platformBadge = feed.platformBadges[item.id]
                    )
                }
            }
        }
    }

    val focusedStageState = remember { mutableStateOf<HomeStageContent?>(null) }
    val debouncedStageState = remember { mutableStateOf(defaultStage) }
    LaunchedEffect(feed) {
        focusedStageState.value = null
    }
    HomeStageDebouncer(
        defaultStage = defaultStage,
        focusedStageState = focusedStageState,
        debouncedStageState = debouncedStageState
    )

    var nextIdx = 0
    val continueIndex = if (feed.continueWatching.isNotEmpty()) nextIdx++ else -1
    val platformHubIndex = nextIdx++
    val myListIndex = if (feed.myList.isNotEmpty()) nextIdx++ else -1
    val catalogStartIndex = nextIdx

    val rowEntries = remember(
        feed.continueWatching,
        feed.myList,
        feed.catalogRows,
        continueIndex,
        platformHubIndex,
        myListIndex,
        catalogStartIndex
    ) {
        buildList {
            if (feed.continueWatching.isNotEmpty()) {
                add(HomeRowEntry("continue_watching", continueIndex, feed.continueWatching.size))
            }
            add(HomeRowEntry("platform_hub", platformHubIndex, StreamingPlatform.entries.size))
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
        return if (rowPos == 0) contentFocusRequester
        else rowFocusRequesters.getOrPut(rowKey) { FocusRequester() }
    }

    fun focusRow(targetRowPos: Int) {
        val entry = rowEntries.getOrNull(targetRowPos) ?: return
        val targetItemIdx = (lastFocusedIndexByRow[entry.key] ?: 0)
            .coerceIn(0, (entry.itemCount - 1).coerceAtLeast(0))
        val requester = requesterForRow(targetRowPos, entry.key)
        val rowListState = rowListStates.getOrPut(entry.key) { LazyListState() }
        focusTracker.activeRowKey = entry.key
        scope.launch {
            listState.animateScrollToItem(entry.lazyColumnIndex, 0)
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

    LaunchedEffect(rowEntries.isNotEmpty()) {
        if (rowEntries.isNotEmpty() && !hasRequestedInitialFocus) {
            hasRequestedInitialFocus = true
            withFrameNanos {}
            runCatching { contentFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            focusTracker.activeRowKey = rowEntries.firstOrNull()?.key
            listState.animateScrollToItem(0, 0)
            withFrameNanos {}
            runCatching { contentFocusRequester.requestFocus() }
        }
    }

    val isAtTopState = remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40
        }
    }

    val horizontalBringIntoViewSpec = LocalBringIntoViewSpec.current
    val verticalBringIntoViewSpec = rememberKeepInViewBringIntoViewSpec(leadingPaddingPx = 0f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FreeFlixColors.Background)
    ) {
        // Layer 1: Full-bleed Dynamic Preview Backdrop
        HomeSpotlightBackdrop(
            feed = feed,
            debouncedStageState = debouncedStageState,
            isPlaybackBusy = isPlaybackBusy,
            trailerAutoplayMode = trailerAutoplayMode,
            isAtTopState = isAtTopState,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Layer 2: Dynamic Stage Info + Anchored Rows
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Spotlight Stage (~254dp incl. 64dp top bar clearance)
            HomeSpotlightInfo(
                debouncedStageState = debouncedStageState,
                horizontalPad = horizontalPad
            )

            // Bottom Scrolling Rows Viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                CompositionLocalProvider(LocalBringIntoViewSpec provides verticalBringIntoViewSpec) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 44.dp)
                    ) {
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
                                                        if (rowPos == 0) {
                                                            focusTracker.activeRowKey = null
                                                            onMoveUpToTopBar?.invoke()
                                                        } else {
                                                            focusRow(rowPos - 1)
                                                        }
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
                                    RowSectionHeader(title = "Continuer à regarder", isCompact = false)
                                    CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                        LazyRow(
                                            state = rowListState,
                                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                                        ) {
                                            itemsIndexed(
                                                items = feed.continueWatching,
                                                key = { _, it -> "cw_${it.id}" }
                                            ) { idx, item ->
                                                val cardMod = Modifier
                                                    .onFocusChanged { focusState ->
                                                        if (focusState.hasFocus) {
                                                            lastFocusedIndexByRow[rowKey] = idx
                                                            focusedStageState.value = HomeStageContent.Media(
                                                                preview = item.toMetaPreview(),
                                                                contextLabel = "CONTINUER À REGARDER",
                                                                resumeHint = buildResumeHint(item)
                                                            )
                                                            if (focusTracker.activeRowKey != rowKey) {
                                                                focusTracker.activeRowKey = rowKey
                                                                scope.launch {
                                                                    listState.animateScrollToItem(continueIndex, 0)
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

                        item(key = "platform_hub", contentType = "platform_hub") {
                            val rowKey = "platform_hub"
                            val rowPos = rowPosByKey[rowKey] ?: 0
                            val rowListState = rowListStates.getOrPut(rowKey) { LazyListState() }
                            val anchorIdx = (lastFocusedIndexByRow[rowKey] ?: 0)
                                .coerceIn(0, StreamingPlatform.entries.lastIndex)
                            val rowRequester = requesterForRow(rowPos, rowKey)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onPreviewKeyEvent { event ->
                                        if (event.type == KeyEventType.KeyDown) {
                                            when (event.key) {
                                                Key.DirectionUp -> {
                                                    if (rowPos == 0) {
                                                        focusTracker.activeRowKey = null
                                                        onMoveUpToTopBar?.invoke()
                                                    } else {
                                                        focusRow(rowPos - 1)
                                                    }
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
                                RowSectionHeader(title = "Parcourir par plateforme", isCompact = false)
                                CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                    PlatformHubStrip(
                                        isCompact = false,
                                        listState = rowListState,
                                        anchorIndex = anchorIdx,
                                        rowFocusRequester = rowRequester,
                                        onPlatformFocused = { idx, platform ->
                                            lastFocusedIndexByRow[rowKey] = idx
                                            focusedStageState.value = HomeStageContent.Platform(platform)
                                            if (focusTracker.activeRowKey != rowKey) {
                                                focusTracker.activeRowKey = rowKey
                                                scope.launch {
                                                    listState.animateScrollToItem(platformHubIndex, 0)
                                                }
                                            }
                                        },
                                        onSelectPlatform = onOpenPlatform
                                    )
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
                                                        if (rowPos == 0) {
                                                            focusTracker.activeRowKey = null
                                                            onMoveUpToTopBar?.invoke()
                                                        } else {
                                                            focusRow(rowPos - 1)
                                                        }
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
                                    RowSectionHeader(title = "Ma liste", isCompact = false)
                                    CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                        LazyRow(
                                            state = rowListState,
                                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                                        ) {
                                            itemsIndexed(
                                                items = feed.myList,
                                                key = { _, it -> "ml_${it.id}" }
                                            ) { idx, item ->
                                                val preview = remember(item) { item.toMetaPreview() }
                                                val cardMod = Modifier
                                                    .onFocusChanged { focusState ->
                                                        if (focusState.hasFocus) {
                                                            lastFocusedIndexByRow[rowKey] = idx
                                                            focusedStageState.value = HomeStageContent.Media(
                                                                preview = preview,
                                                                contextLabel = "MA LISTE"
                                                            )
                                                            if (focusTracker.activeRowKey != rowKey) {
                                                                focusTracker.activeRowKey = rowKey
                                                                scope.launch {
                                                                    listState.animateScrollToItem(myListIndex, 0)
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
                                                    onClick = { onOpenDetail(preview) }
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
                            contentType = { _, row -> row.style.name }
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
                                                    if (rowPos == 0) {
                                                        focusTracker.activeRowKey = null
                                                        onMoveUpToTopBar?.invoke()
                                                    } else {
                                                        focusRow(rowPos - 1)
                                                    }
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
                                RowSectionHeader(title = row.title, isCompact = false)
                                CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                    LazyRow(
                                        state = rowListState,
                                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            if (row.style == HomeRowStyle.TOP_TEN) 22.dp else 18.dp
                                        )
                                    ) {
                                        itemsIndexed(
                                            items = row.items,
                                            key = { _, it -> "${row.key}_${it.id}" }
                                        ) { idx, item ->
                                            val platformBadge = feed.platformBadges[item.id]
                                            val cardMod = Modifier
                                                .onFocusChanged { focusState ->
                                                    if (focusState.hasFocus) {
                                                        lastFocusedIndexByRow[row.key] = idx
                                                        focusedStageState.value = HomeStageContent.Media(
                                                            preview = item,
                                                            contextLabel = row.title.uppercase(),
                                                            platformBadge = platformBadge
                                                        )
                                                        if (focusTracker.activeRowKey != row.key) {
                                                            focusTracker.activeRowKey = row.key
                                                            scope.launch {
                                                                listState.animateScrollToItem(rowIndex, 0)
                                                            }
                                                        }
                                                    }
                                                }
                                                .let { if (idx == anchorIdx) it.focusRequester(rowRequester) else it }

                                            CatalogRowItemCard(
                                                row = row,
                                                rank = idx + 1,
                                                item = item,
                                                platformBadge = platformBadge,
                                                posterWidth = posterWidth,
                                                landscapeWidth = landscapeWidth,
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

                availabilityScan?.let { scan ->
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactHomeContent(
    feed: HomeFeedData,
    availabilityScan: io.freeflix.tv.data.repository.AvailabilityScanProgress?,
    horizontalPad: Dp,
    posterWidth: Dp,
    landscapeWidth: Dp,
    continueWidth: Dp,
    isInMyList: (String) -> Boolean,
    onPlayOneClick: (MetaPreview) -> Unit,
    onResumeLibraryItem: (LibraryItem) -> Unit,
    onOpenDetail: (MetaPreview) -> Unit,
    onToggleMyList: (MetaPreview) -> Unit,
    onOpenPlatform: (StreamingPlatform) -> Unit,
    scrollToTopTrigger: Int,
    onScrollStateChanged: (Boolean) -> Unit
) {
    val listState = rememberLazyListState()
    val horizontalBringIntoViewSpec = LocalBringIntoViewSpec.current
    val verticalBringIntoViewSpec = rememberKeepInViewBringIntoViewSpec(
        leadingPaddingPx = with(LocalDensity.current) { 64.dp.roundToPx().toFloat() }
    )

    LaunchedEffect(listState) {
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 40
        }
            .distinctUntilChanged()
            .collect { isAtTop -> onScrollStateChanged(isAtTop) }
    }

    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            listState.animateScrollToItem(0, 0)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides verticalBringIntoViewSpec) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(FreeFlixColors.Background),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (feed.hero != null) {
                    item(key = "hero", contentType = "hero") {
                        HeroBanner(
                            item = feed.hero,
                            isInMyList = isInMyList(feed.hero.id),
                            onPlayClick = { onPlayOneClick(feed.hero) },
                            onDetailsClick = { onOpenDetail(feed.hero) },
                            onToggleMyList = { onToggleMyList(feed.hero) }
                        )
                    }
                } else {
                    item(key = "top_spacer") {
                        Spacer(modifier = Modifier.height(56.dp))
                    }
                }

                if (feed.continueWatching.isNotEmpty()) {
                    item(key = "continue_watching", contentType = "continue_row") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            RowSectionHeader(title = "Continuer à regarder", isCompact = true)
                            CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        items = feed.continueWatching,
                                        key = { _, it -> "cw_${it.id}" }
                                    ) { _, item ->
                                        ContinueWatchingCard(
                                            item = item,
                                            cardWidth = continueWidth,
                                            onClick = { onResumeLibraryItem(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "platform_hub", contentType = "platform_hub") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        RowSectionHeader(title = "Parcourir par plateforme", isCompact = true)
                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                            PlatformHubStrip(
                                isCompact = true,
                                onSelectPlatform = onOpenPlatform
                            )
                        }
                    }
                }

                if (feed.myList.isNotEmpty()) {
                    item(key = "my_list_row", contentType = "poster_row") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            RowSectionHeader(title = "Ma liste", isCompact = true)
                            CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        items = feed.myList,
                                        key = { _, it -> "ml_${it.id}" }
                                    ) { _, item ->
                                        val preview = remember(item) { item.toMetaPreview() }
                                        PosterCard(
                                            title = item.name,
                                            posterUrl = item.poster ?: item.background,
                                            cardWidth = posterWidth,
                                            onClick = { onOpenDetail(preview) }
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
                    contentType = { _, row -> row.style.name }
                ) { _, row ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        RowSectionHeader(title = row.title, isCompact = true)
                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(
                                    if (row.style == HomeRowStyle.TOP_TEN) 14.dp else 12.dp
                                )
                            ) {
                                itemsIndexed(
                                    items = row.items,
                                    key = { _, it -> "${row.key}_${it.id}" }
                                ) { idx, item ->
                                    CatalogRowItemCard(
                                        row = row,
                                        rank = idx + 1,
                                        item = item,
                                        platformBadge = feed.platformBadges[item.id],
                                        posterWidth = posterWidth,
                                        landscapeWidth = landscapeWidth,
                                        onClick = { onOpenDetail(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        availabilityScan?.let { scan ->
            AvailabilityScanPill(
                scan = scan,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = horizontalPad, bottom = 20.dp)
            )
        }
    }
}

@Composable
private fun CatalogRowItemCard(
    row: CatalogRowData,
    rank: Int,
    item: MetaPreview,
    platformBadge: String?,
    posterWidth: Dp,
    landscapeWidth: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ratingSub = item.imdbRating?.takeIf { it.isNotBlank() }?.let { "★ $it" }
    val cardSubtitle = listOfNotNull(
        if (row.key == "platforms_condensed") platformBadge?.takeIf { it.isNotBlank() } else null,
        item.releaseInfo?.takeIf { it.isNotBlank() },
        ratingSub
    ).joinToString(" · ").ifBlank { null }

    when (row.style) {
        HomeRowStyle.TOP_TEN -> {
            TopTenPosterCard(
                rank = rank,
                title = item.name,
                posterUrl = item.bestPosterUrl,
                subtitle = cardSubtitle,
                cardWidth = posterWidth,
                modifier = modifier,
                onClick = onClick
            )
        }

        HomeRowStyle.LANDSCAPE -> {
            LandscapeBackdropCard(
                title = item.name,
                backdropUrl = item.bestBackdropUrl,
                subtitle = cardSubtitle,
                badgeText = if (item.type == "series") "SÉRIE" else "FILM",
                cardWidth = landscapeWidth,
                modifier = modifier,
                onClick = onClick
            )
        }

        HomeRowStyle.POSTER -> {
            PosterCard(
                title = item.name,
                posterUrl = item.bestPosterUrl,
                subtitle = cardSubtitle,
                cardWidth = posterWidth,
                modifier = modifier,
                onClick = onClick
            )
        }
    }
}

private fun LibraryItem.toMetaPreview(): MetaPreview = MetaPreview(
    id = id,
    type = type,
    name = name,
    poster = poster,
    background = background,
    logo = logo
)

private fun buildResumeHint(item: LibraryItem): String {
    val isQueuedNext = WatchedStateHelper.isQueuedNextEpisode(item)
    return when {
        item.type == "series" && item.state.season > 0 && isQueuedNext ->
            "Épisode suivant prêt : S${item.state.season} · E${item.state.episode}"
        item.type == "series" && item.state.season > 0 && item.state.timeOffset > 5_000L ->
            "Reprendre S${item.state.season} · E${item.state.episode} à ${formatTime(item.state.timeOffset)}"
        item.state.timeOffset > 5_000L ->
            "Reprendre à ${formatTime(item.state.timeOffset)}"
        else -> "Reprendre la lecture"
    }
}

@Composable
fun RowSectionHeader(title: String, isCompact: Boolean = false) {
    val pad = if (isCompact) 18.dp else 48.dp
    Text(
        text = title,
        color = FreeFlixColors.TextPrimary,
        fontSize = if (isCompact) 18.sp else 19.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = pad, end = pad, top = if (isCompact) 14.dp else 14.dp, bottom = 2.dp)
    )
}
