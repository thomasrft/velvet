package io.freeflix.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.ui.DetailUiState
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.FreeFlixFocusableSurface
import io.freeflix.tv.ui.components.PosterCard
import io.freeflix.tv.ui.theme.FreeFlixColors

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
    onOpenSimilar: (MetaPreview) -> Unit
) {
    val detail = state.detail
    val playFocusRequester = remember { FocusRequester() }
    val horizontalPad = if (isCompact) 18.dp else 48.dp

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

        val seasons = remember(detail.videos) {
            detail.videos
                .map { it.season }
                .filter { it > 0 }
                .distinct()
                .sorted()
        }
        var selectedSeason by remember(detail.id, seasons) {
            mutableIntStateOf(seasons.firstOrNull() ?: 1)
        }
        val seasonEpisodes = remember(detail.videos, selectedSeason) {
            detail.videos
                .filter { it.season == selectedSeason }
                .sortedBy { it.episode }
        }
        val defaultEpisode = remember(detail.videos) {
            detail.videos
                .filter { it.season > 0 }
                .sortedWith(compareBy<EpisodeVideo> { it.season }.thenBy { it.episode })
                .firstOrNull()
        }

        val listState = rememberLazyListState()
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

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = if (isCompact) Modifier.fillMaxWidth() else Modifier
                        ) {
                            val playLabel = if (detail.type == "series" && defaultEpisode != null) {
                                "Regarder S${defaultEpisode.season}·E${defaultEpisode.episode}"
                            } else {
                                "Regarder"
                            }

                            FreeFlixButton(
                                onClick = { onPlayOneClick(detail, null) },
                                containerColor = FreeFlixColors.NetflixRed,
                                focusedContainerColor = FreeFlixColors.NetflixRedBright,
                                contentColor = Color.White,
                                focusedContentColor = Color.White,
                                modifier = Modifier
                                    .focusRequester(playFocusRequester)
                                    .then(if (isCompact) Modifier.weight(1f) else Modifier)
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

                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(seasons, key = { "season_$it" }) { seasonNum ->
                                val selected = seasonNum == selectedSeason
                                FreeFlixFocusableSurface(
                                    onClick = { selectedSeason = seasonNum },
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

                if (isCompact) {
                    items(seasonEpisodes, key = { it.id }) { ep ->
                        CompactEpisodeRow(
                            episode = ep,
                            fallbackBackdrop = detail.bestBackdropUrl,
                            onClick = { onPlayOneClick(detail, ep) },
                            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 6.dp)
                        )
                    }
                } else {
                    item(key = "episodes_row_$selectedSeason") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(seasonEpisodes, key = { it.id }) { ep ->
                                EpisodeCard(
                                    episode = ep,
                                    fallbackBackdrop = detail.bestBackdropUrl,
                                    onClick = { onPlayOneClick(detail, ep) }
                                )
                            }
                        }
                    }
                }
            }

            if (state.similarItems.isNotEmpty()) {
                item(key = "similar_titles") {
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
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 12.dp else 18.dp)
                    ) {
                        items(state.similarItems, key = { "sim_${it.id}" }) { sim ->
                            PosterCard(
                                title = sim.name,
                                posterUrl = sim.bestPosterUrl,
                                subtitle = sim.releaseInfo,
                                cardWidth = if (isCompact) 124.dp else 152.dp,
                                onClick = { onOpenSimilar(sim) }
                            )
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
        modifier = modifier.fillMaxWidth()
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
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                )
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
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier.width(260.dp),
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
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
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
