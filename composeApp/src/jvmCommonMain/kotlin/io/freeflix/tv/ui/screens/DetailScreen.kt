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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.ui.DetailUiState
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.FreeFlixFocusableSurface
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.components.rememberKeepInViewBringIntoViewSpec
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.launch

@kotlin.OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun DetailScreen(
    state: DetailUiState,
    isCompact: Boolean,
    isPlaybackBusy: Boolean = false,
    trailerAutoplayMode: TrailerAutoplayMode = TrailerAutoplayMode.WITH_SOUND,
    onBack: () -> Unit,
    onPlayOneClick: (MetaDetail, EpisodeVideo?) -> Unit,
    onShowSourcePicker: (MetaDetail, EpisodeVideo?) -> Unit,
    onSelectSource: (MetaDetail, EpisodeVideo?, Int) -> Unit,
    onDismissSourcePicker: () -> Unit,
    onToggleMyList: (MetaDetail) -> Unit,
    onToggleWatched: (MetaDetail, EpisodeVideo?) -> Unit = { _, _ -> },
    onRemoveFromContinueWatching: (MetaDetail) -> Unit = {},
    onOpenSimilar: (MetaPreview) -> Unit
) {
    val detail = state.detail
    val backFocusRequester = remember { FocusRequester() }
    val playFocusRequester = remember { FocusRequester() }
    val seasonsFocusRequester = remember { FocusRequester() }
    val episodesFocusRequester = remember { FocusRequester() }
    val similarFocusRequester = remember { FocusRequester() }
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val scope = rememberCoroutineScope()

    LaunchedEffect(detail?.id) {
        if (detail != null && !isCompact) {
            runCatching { playFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FreeFlixColors.Background)
    ) {
        if (detail == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (state.isLoading) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                } else {
                    Text(
                        text = state.errorMessage ?: "Contenu introuvable",
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 18.sp
                    )
                }
            }
            return
        }

        val sortedEpisodes = remember(detail.videos) {
            detail.videos
                .filter { it.season > 0 }
                .sortedWith(compareBy<EpisodeVideo> { it.season }.thenBy { it.episode })
        }
        val seasons = remember(sortedEpisodes) {
            sortedEpisodes
                .map { it.season }
                .distinct()
                .sorted()
        }
        val resumeEpisode = remember(sortedEpisodes, state.libraryItem, state.watchedVideoIds) {
            WatchedStateHelper.resolveResumeEpisode(
                episodes = sortedEpisodes,
                libraryItem = state.libraryItem,
                watchedVideoIds = state.watchedVideoIds
            )
        }
        var selectedSeason by remember(detail.id, seasons) {
            val preferredSeason = resumeEpisode?.season?.takeIf { it in seasons }
            mutableIntStateOf(preferredSeason ?: seasons.firstOrNull() ?: 1)
        }
        val seasonEpisodes = remember(sortedEpisodes, selectedSeason) {
            sortedEpisodes
                .filter { it.season == selectedSeason }
                .sortedBy { it.episode }
        }

        val listState = rememberLazyListState()
        val hasSeasonsSection = detail.type == "series" && seasons.isNotEmpty()
        val hasSimilarSection = state.similarItems.isNotEmpty()
        val trailerIds = remember(detail.id, detail.trailers, detail.trailerStreams) {
            detail.trailerYoutubeIds()
        }
        var trailerPlaying by remember(detail.id) { mutableStateOf(false) }
        var trailerMuted by remember(detail.id, trailerAutoplayMode) {
            mutableStateOf(isCompact || trailerAutoplayMode == TrailerAutoplayMode.MUTED)
        }
        val heroVisible by remember {
            derivedStateOf {
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 180
            }
        }
        val trailerActive = trailerAutoplayMode != TrailerAutoplayMode.OFF &&
            heroVisible &&
            state.sourcePickerOptions == null &&
            !isPlaybackBusy &&
            trailerIds.isNotEmpty()
        val horizontalBringIntoViewSpec = LocalBringIntoViewSpec.current
        val verticalBringIntoViewSpec = rememberKeepInViewBringIntoViewSpec()

        CompositionLocalProvider(LocalBringIntoViewSpec provides verticalBringIntoViewSpec) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 48.dp)
        ) {
            item(key = "detail_hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCompact) 440.dp else 470.dp)
                ) {
                    AsyncImage(
                        model = detail.bestBackdropUrl,
                        contentDescription = detail.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (trailerIds.isNotEmpty()) {
                        TrailerBackdropPlayer(
                            youtubeIds = trailerIds,
                            active = trailerActive,
                            muted = trailerMuted,
                            dwellMs = 1_200L,
                            onPlayingChanged = { trailerPlaying = it },
                            onAutoMuted = { trailerMuted = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (!isCompact) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            FreeFlixColors.Background.copy(alpha = 0.96f),
                                            FreeFlixColors.Background.copy(alpha = 0.78f),
                                            FreeFlixColors.Background.copy(alpha = 0.25f)
                                        )
                                    )
                                )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Transparent,
                                        FreeFlixColors.Background.copy(alpha = 0.55f),
                                        FreeFlixColors.Background
                                    )
                                )
                            )
                    )

                    FreeFlixButton(
                        onClick = onBack,
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = horizontalPad, top = if (isCompact) 18.dp else 28.dp)
                            .focusRequester(backFocusRequester)
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                                    runCatching { playFocusRequester.requestFocus() }
                                    true
                                } else false
                            }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retour", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }

                    if (trailerPlaying) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = horizontalPad, top = if (isCompact) 18.dp else 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BadgePill(text = "BANDE-ANNONCE")
                            FreeFlixButton(
                                onClick = { trailerMuted = !trailerMuted },
                                containerColor = Color.Black.copy(alpha = 0.65f),
                                focusedContainerColor = Color.White,
                                contentColor = Color.White,
                                focusedContentColor = Color.Black,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (trailerMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (trailerMuted) "Activer le son" else "Couper le son",
                                    modifier = Modifier.size(18.dp)
                                )
                                if (!isCompact) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (trailerMuted) "Son coupé" else "Son activé",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = horizontalPad, vertical = 20.dp)
                            .fillMaxWidth(if (isCompact) 1f else 0.68f),
                        verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp)
                    ) {
                        if (!detail.logo.isNullOrBlank()) {
                            AsyncImage(
                                model = detail.logo,
                                contentDescription = detail.name,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .height(if (isCompact) 58.dp else 78.dp)
                                    .fillMaxWidth(0.75f)
                            )
                        } else {
                            Text(
                                text = detail.name,
                                color = FreeFlixColors.TextPrimary,
                                fontSize = if (isCompact) 28.sp else 38.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BadgePill(
                                text = if (detail.type == "series") "SÉRIE" else "FILM",
                                accent = true
                            )
                            detail.releaseInfo?.takeIf { it.isNotBlank() }?.let {
                                Text(it, color = FreeFlixColors.TextSecondary, fontSize = 13.sp)
                            }
                            detail.runtime?.takeIf { it.isNotBlank() }?.let {
                                Text(it, color = FreeFlixColors.TextSecondary, fontSize = 13.sp)
                            }
                            detail.imdbRating?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = "★ $it",
                                    color = Color(0xFFF5C518),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        detail.description?.takeIf { it.isNotBlank() }?.let { desc ->
                            Text(
                                text = desc,
                                color = FreeFlixColors.TextSecondary,
                                fontSize = if (isCompact) 13.sp else 15.sp,
                                lineHeight = if (isCompact) 19.sp else 22.sp,
                                maxLines = if (isCompact) 3 else 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!isCompact && detail.cast.isNotEmpty()) {
                            Text(
                                text = "Avec : ${detail.cast.take(4).joinToString(", ")}",
                                color = FreeFlixColors.TextMuted,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = (if (isCompact) Modifier.fillMaxWidth() else Modifier)
                                .onPreviewKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown) {
                                        when (event.key) {
                                            Key.DirectionUp -> {
                                                scope.launch {
                                                    listState.animateScrollToItem(0, 0)
                                                    withFrameNanos {}
                                                    runCatching { backFocusRequester.requestFocus() }
                                                }
                                                true
                                            }
                                            Key.DirectionDown -> {
                                                when {
                                                    hasSeasonsSection -> {
                                                        scope.launch {
                                                            listState.animateScrollToItem(1)
                                                            withFrameNanos {}
                                                            runCatching { seasonsFocusRequester.requestFocus() }
                                                        }
                                                        true
                                                    }
                                                    hasSimilarSection -> {
                                                        scope.launch {
                                                            listState.animateScrollToItem(1)
                                                            withFrameNanos {}
                                                            runCatching { similarFocusRequester.requestFocus() }
                                                        }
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
                            val savedState = state.libraryItem?.state
                            val playLabel = when {
                                detail.type == "series" && resumeEpisode != null -> {
                                    val hasEpProgress = savedState != null &&
                                        savedState.videoId == resumeEpisode.id &&
                                        savedState.timeOffset > WatchedStateHelper.MIN_PROGRESS_MS
                                    if (hasEpProgress) {
                                        "Reprendre S${resumeEpisode.season}·E${resumeEpisode.episode}"
                                    } else {
                                        "Regarder S${resumeEpisode.season}·E${resumeEpisode.episode}"
                                    }
                                }
                                detail.type == "movie" &&
                                    savedState != null &&
                                    savedState.timeOffset > WatchedStateHelper.MIN_PROGRESS_MS -> {
                                    if (isCompact) "Reprendre" else "Reprendre · ${formatTime(savedState.timeOffset)}"
                                }
                                else -> "Regarder"
                            }

                            FreeFlixButton(
                                onClick = { onPlayOneClick(detail, null) },
                                containerColor = FreeFlixColors.NetflixRed,
                                focusedContainerColor = FreeFlixColors.NetflixRedBright,
                                contentColor = Color.White,
                                focusedContentColor = Color.White,
                                modifier = Modifier.focusRequester(playFocusRequester)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = playLabel,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            FreeFlixButton(
                                onClick = { onToggleMyList(detail) },
                                containerColor = Color.White.copy(alpha = 0.14f),
                                focusedContainerColor = Color.White,
                                contentColor = Color.White,
                                focusedContentColor = Color.Black
                            ) {
                                Icon(
                                    imageVector = if (state.isInMyList) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (!isCompact) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (state.isInMyList) "Dans ma liste" else "Ma liste",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            FreeFlixButton(
                                onClick = { onShowSourcePicker(detail, null) },
                                containerColor = Color.White.copy(alpha = 0.10f),
                                focusedContainerColor = Color.White,
                                contentColor = FreeFlixColors.TextSecondary,
                                focusedContentColor = Color.Black
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (!isCompact) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Sources",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            val watchedTargetEp = if (detail.type == "series") resumeEpisode else null
                            val isTargetWatched = if (detail.type == "series") {
                                watchedTargetEp != null && watchedTargetEp.id in state.watchedVideoIds
                            } else {
                                state.isMovieWatched
                            }
                            if (detail.type != "series" || watchedTargetEp != null) {
                                FreeFlixButton(
                                    onClick = { onToggleWatched(detail, watchedTargetEp) },
                                    containerColor = if (isTargetWatched) {
                                        FreeFlixColors.SuccessGreen.copy(alpha = 0.22f)
                                    } else {
                                        Color.White.copy(alpha = 0.10f)
                                    },
                                    focusedContainerColor = Color.White,
                                    contentColor = if (isTargetWatched) FreeFlixColors.SuccessGreen else FreeFlixColors.TextSecondary,
                                    focusedContentColor = Color.Black
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DoneAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (!isCompact) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val watchedLabel = when {
                                            watchedTargetEp != null && isTargetWatched ->
                                                "S${watchedTargetEp.season}·E${watchedTargetEp.episode} vu"
                                            watchedTargetEp != null ->
                                                "Marquer S${watchedTargetEp.season}·E${watchedTargetEp.episode} vu"
                                            isTargetWatched -> "Vu"
                                            else -> "Marquer vu"
                                        }
                                        Text(
                                            text = watchedLabel,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            if (state.isInContinueWatching) {
                                FreeFlixButton(
                                    onClick = { onRemoveFromContinueWatching(detail) },
                                    containerColor = Color.White.copy(alpha = 0.10f),
                                    focusedContainerColor = Color.White,
                                    contentColor = FreeFlixColors.TextSecondary,
                                    focusedContentColor = Color.Black
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (!isCompact) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Retirer reprise",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            if (!supportsInlineTrailerAutoplay && trailerIds.isNotEmpty()) {
                                FreeFlixButton(
                                    onClick = { openExternalTrailer(trailerIds.first()) },
                                    containerColor = Color.White.copy(alpha = 0.10f),
                                    focusedContainerColor = Color.White,
                                    contentColor = FreeFlixColors.TextSecondary,
                                    focusedContentColor = Color.Black
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    if (!isCompact) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Bande-annonce",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (detail.type == "series" && seasons.isNotEmpty()) {
                item(key = "seasons_bar") {
                    Column(modifier = Modifier.padding(top = 12.dp)) {
                        Text(
                            text = "Épisodes",
                            color = FreeFlixColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 8.dp)
                        )

                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown) {
                                    when (event.key) {
                                        Key.DirectionUp -> {
                                            scope.launch {
                                                listState.animateScrollToItem(0, 0)
                                                withFrameNanos {}
                                                runCatching { playFocusRequester.requestFocus() }
                                            }
                                            true
                                        }
                                        Key.DirectionDown -> {
                                            if (seasonEpisodes.isNotEmpty()) {
                                                scope.launch {
                                                    listState.animateScrollToItem(2)
                                                    withFrameNanos {}
                                                    runCatching { episodesFocusRequester.requestFocus() }
                                                }
                                                true
                                            } else false
                                        }
                                        else -> false
                                    }
                                } else false
                            }
                        ) {
                            items(seasons.size, key = { idx -> "season_${seasons[idx]}" }) { idx ->
                                val seasonNum = seasons[idx]
                                val selected = seasonNum == selectedSeason
                                val anchorSeason = seasonNum == selectedSeason || (selectedSeason !in seasons && idx == 0)
                                FreeFlixFocusableSurface(
                                    onClick = { selectedSeason = seasonNum },
                                    modifier = if (anchorSeason) Modifier.focusRequester(seasonsFocusRequester) else Modifier,
                                    shape = RoundedCornerShape(20.dp),
                                    containerColor = if (selected) FreeFlixColors.NetflixRed else FreeFlixColors.CardSurface,
                                    focusedContainerColor = Color.White,
                                    contentColor = Color.White,
                                    focusedContentColor = Color.Black
                                ) {
                                    Text(
                                        text = "Saison $seasonNum",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        }
                    }
                }

                if (isCompact) {
                    items(seasonEpisodes.size, key = { idx -> seasonEpisodes[idx].id }) { idx ->
                        val ep = seasonEpisodes[idx]
                        val isWatched = ep.id in state.watchedVideoIds
                        val isReleased = remember(ep.released) { WatchedStateHelper.isReleased(ep) }
                        val releaseDateLabel = remember(ep.released) { WatchedStateHelper.formatReleaseDateShort(ep.released) }
                        val libState = state.libraryItem?.state
                        val progressFraction = if (libState != null &&
                            libState.videoId == ep.id &&
                            libState.timeOffset > WatchedStateHelper.MIN_PROGRESS_MS &&
                            libState.duration > 0L
                        ) {
                            (libState.timeOffset.toFloat() / libState.duration.toFloat()).coerceIn(0.03f, 0.98f)
                        } else null

                        CompactEpisodeRow(
                            episode = ep,
                            fallbackBackdrop = detail.bestBackdropUrl,
                            isWatched = isWatched,
                            progressFraction = progressFraction,
                            isReleased = isReleased,
                            releaseDateLabel = releaseDateLabel,
                            onClick = { if (isReleased) onPlayOneClick(detail, ep) },
                            modifier = Modifier
                                .padding(horizontal = horizontalPad, vertical = 6.dp)
                                .let { if (idx == 0) it.focusRequester(episodesFocusRequester) else it }
                        )
                    }
                } else {
                    item(key = "episodes_row_$selectedSeason") {
                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier.onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown) {
                                    when (event.key) {
                                        Key.DirectionUp -> {
                                            scope.launch {
                                                listState.animateScrollToItem(1)
                                                withFrameNanos {}
                                                runCatching { seasonsFocusRequester.requestFocus() }
                                            }
                                            true
                                        }
                                        Key.DirectionDown -> {
                                            if (hasSimilarSection) {
                                                scope.launch {
                                                    listState.animateScrollToItem(3)
                                                    withFrameNanos {}
                                                    runCatching { similarFocusRequester.requestFocus() }
                                                }
                                                true
                                            } else false
                                        }
                                        else -> false
                                    }
                                } else false
                            }
                        ) {
                            items(seasonEpisodes.size, key = { idx -> seasonEpisodes[idx].id }) { idx ->
                                val ep = seasonEpisodes[idx]
                                val isWatched = ep.id in state.watchedVideoIds
                                val isReleased = remember(ep.released) { WatchedStateHelper.isReleased(ep) }
                                val releaseDateLabel = remember(ep.released) { WatchedStateHelper.formatReleaseDateShort(ep.released) }
                                val libState = state.libraryItem?.state
                                val progressFraction = if (libState != null &&
                                    libState.videoId == ep.id &&
                                    libState.timeOffset > WatchedStateHelper.MIN_PROGRESS_MS &&
                                    libState.duration > 0L
                                ) {
                                    (libState.timeOffset.toFloat() / libState.duration.toFloat()).coerceIn(0.03f, 0.98f)
                                } else null

                                EpisodeCard(
                                    episode = ep,
                                    fallbackBackdrop = detail.bestBackdropUrl,
                                    isWatched = isWatched,
                                    progressFraction = progressFraction,
                                    isReleased = isReleased,
                                    releaseDateLabel = releaseDateLabel,
                                    modifier = if (idx == 0) Modifier.focusRequester(episodesFocusRequester) else Modifier,
                                    onClick = { if (isReleased) onPlayOneClick(detail, ep) }
                                )
                            }
                        }
                        }
                    }
                }
            }

            if (state.similarItems.isNotEmpty()) {
                item(key = "similar_titles") {
                    Column(
                        modifier = Modifier.onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                scope.launch {
                                    if (hasSeasonsSection) {
                                        listState.animateScrollToItem(2)
                                        withFrameNanos {}
                                        runCatching { episodesFocusRequester.requestFocus() }
                                    } else {
                                        listState.animateScrollToItem(0, 0)
                                        withFrameNanos {}
                                        runCatching { playFocusRequester.requestFocus() }
                                    }
                                }
                                true
                            } else false
                        }
                    ) {
                        Text(
                            text = "Vous aimerez aussi",
                            color = FreeFlixColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = 24.dp,
                                bottom = 8.dp
                            )
                        )
                        CompositionLocalProvider(LocalBringIntoViewSpec provides horizontalBringIntoViewSpec) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                        ) {
                            items(state.similarItems.size, key = { idx -> "sim_${state.similarItems[idx].id}" }) { idx ->
                                val sim = state.similarItems[idx]
                                PosterCard(
                                    title = sim.name,
                                    posterUrl = sim.bestPosterUrl,
                                    subtitle = sim.releaseInfo,
                                    cardWidth = if (isCompact) 124.dp else 152.dp,
                                    modifier = if (idx == 0) Modifier.focusRequester(similarFocusRequester) else Modifier,
                                    onClick = { onOpenSimilar(sim) }
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
        }

        val options = state.sourcePickerOptions
        if (options != null) {
            SourcePickerOverlay(
                options = options,
                isCompact = isCompact,
                onSelect = { idx -> onSelectSource(detail, null, idx) },
                onDismiss = onDismissSourcePicker
            )
        }
    }
}

@Composable
private fun CompactEpisodeRow(
    episode: EpisodeVideo,
    fallbackBackdrop: String?,
    isWatched: Boolean = false,
    progressFraction: Float? = null,
    isReleased: Boolean = true,
    releaseDateLabel: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FreeFlixFocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        containerColor = FreeFlixColors.Surface,
        focusedContainerColor = FreeFlixColors.CardSurface,
        contentColor = Color.White,
        focusedContentColor = Color.White,
        focusScale = 1.02f,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isReleased) 1f else 0.52f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(124.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(FreeFlixColors.CardSurface)
            ) {
                AsyncImage(
                    model = episode.thumbnail ?: fallbackBackdrop,
                    contentDescription = episode.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isReleased) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = "À venir",
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(24.dp)
                    )
                }
                if (isWatched && isReleased) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Vu",
                            tint = FreeFlixColors.SuccessGreen,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "Vu",
                            color = FreeFlixColors.SuccessGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .fillMaxHeight()
                                .background(FreeFlixColors.NetflixRed)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${episode.episode}. ${episode.displayTitle}",
                    color = FreeFlixColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!isReleased) {
                    Text(
                        text = if (releaseDateLabel != null) "À venir · $releaseDateLabel" else "À venir",
                        color = FreeFlixColors.VelvetGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                episode.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                    Text(
                        text = overview,
                        color = FreeFlixColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeCard(
    episode: EpisodeVideo,
    fallbackBackdrop: String?,
    isWatched: Boolean = false,
    progressFraction: Float? = null,
    isReleased: Boolean = true,
    releaseDateLabel: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(260.dp)
            .alpha(if (isReleased) 1f else 0.52f),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FreeFlixFocusableSurface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = RoundedCornerShape(10.dp),
            containerColor = FreeFlixColors.CardSurface,
            focusedContainerColor = FreeFlixColors.CardSurface,
            contentColor = Color.White,
            focusedContentColor = Color.White,
            focusScale = 1.06f,
            focusBorderWidth = 2.5.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = episode.thumbnail ?: fallbackBackdrop,
                    contentDescription = episode.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isReleased) Icons.Rounded.PlayArrow else Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(if (isReleased) 26.dp else 22.dp)
                    )
                }
                Text(
                    text = "E${episode.episode}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
                if (!isReleased) {
                    Text(
                        text = if (releaseDateLabel != null) "À venir · $releaseDateLabel" else "À venir",
                        color = FreeFlixColors.VelvetGold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                } else if (isWatched) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Vu",
                            tint = FreeFlixColors.SuccessGreen,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Vu",
                            color = FreeFlixColors.SuccessGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (progressFraction != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color.White.copy(alpha = 0.28f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressFraction)
                                .fillMaxHeight()
                                .background(FreeFlixColors.NetflixRed)
                        )
                    }
                }
            }
        }

        Text(
            text = "${episode.episode}. ${episode.displayTitle}",
            color = FreeFlixColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        episode.overview?.takeIf { it.isNotBlank() }?.let { overview ->
            Text(
                text = overview,
                color = FreeFlixColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
