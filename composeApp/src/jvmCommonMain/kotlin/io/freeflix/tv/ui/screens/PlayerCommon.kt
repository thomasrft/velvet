package io.freeflix.tv.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.data.api.SkipSegment
import io.freeflix.tv.data.domain.SubtitleTrackSelector
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.model.StreamOption
import io.freeflix.tv.data.prefs.SubtitleBackgroundStyle
import io.freeflix.tv.data.prefs.SubtitleBottomPosition
import io.freeflix.tv.data.prefs.SubtitleSizePreset
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import io.freeflix.tv.data.prefs.SubtitleTextColor
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.ui.PlaybackSession
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.FreeFlixFocusableSurface
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
expect fun PlatformBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit
)

@Composable
expect fun FreeFlixPlayerScreen(
    session: PlaybackSession,
    settings: UserSettings,
    okHttpClient: OkHttpClient,
    isCompact: Boolean,
    watchedVideoIds: Set<String> = emptySet(),
    seriesTrackPref: SeriesTrackPreference? = null,
    onSyncProgress: (ResolvedPlaybackTarget, Long, Long) -> Unit,
    onPlayPreviousEpisode: (ResolvedPlaybackTarget, String?) -> Unit,
    onPlayNextEpisode: (ResolvedPlaybackTarget, String?) -> Unit,
    onPlayEpisode: (ResolvedPlaybackTarget, EpisodeVideo, String?) -> Unit,
    onPrefetchNextEpisode: (ResolvedPlaybackTarget, String?) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleConfig) -> Unit,
    onUpdateSeriesTrackPref: (String, (SeriesTrackPreference) -> SeriesTrackPreference) -> Unit = { _, _ -> },
    onToggleNightMode: () -> Unit = {},
    onClose: () -> Unit
)

expect val supportsInlineTrailerAutoplay: Boolean

@Composable
expect fun TrailerBackdropPlayer(
    youtubeIds: List<String>,
    active: Boolean,
    muted: Boolean,
    dwellMs: Long = 1_400L,
    onPlayingChanged: (Boolean) -> Unit,
    onAutoMuted: () -> Unit,
    modifier: Modifier = Modifier
)

expect fun openExternalTrailer(youtubeId: String): Boolean

@Composable
expect fun rememberCsvFilePicker(
    onFileLoaded: (String) -> Unit,
    onError: (String) -> Unit
): () -> Unit

@Composable
fun SourcePickerOverlay(
    options: List<StreamOption>,
    isCompact: Boolean = false,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val firstOptionFocusRequester = remember { FocusRequester() }
    val closeFocusRequester = remember { FocusRequester() }

    PlatformBackHandler { onDismiss() }

    LaunchedEffect(options.size) {
        withFrameNanos {}
        val target = if (options.isNotEmpty()) firstOptionFocusRequester else closeFocusRequester
        runCatching { target.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.92f else 0.62f)
                .clip(RoundedCornerShape(18.dp))
                .background(FreeFlixColors.Surface)
                .padding(if (isCompact) 20.dp else 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Choisir une source Debrid",
                    color = FreeFlixColors.TextPrimary,
                    fontSize = if (isCompact) 18.sp else 20.sp,
                    fontWeight = FontWeight.Bold
                )
                FreeFlixButton(
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(closeFocusRequester)
                ) {
                    Text("Fermer", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(options) { idx, option ->
                    FreeFlixFocusableSurface(
                        onClick = { onSelect(idx) },
                        modifier = if (idx == 0) Modifier.focusRequester(firstOptionFocusRequester) else Modifier,
                        shape = RoundedCornerShape(12.dp),
                        containerColor = FreeFlixColors.CardSurface,
                        focusedContainerColor = Color.White,
                        contentColor = FreeFlixColors.TextPrimary,
                        focusedContentColor = Color.Black,
                        focusScale = 1.02f
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = option.displayTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val rawDetails = listOfNotNull(
                                option.addonName,
                                option.stream.behaviorHints?.filename
                                    ?: option.stream.title?.lineSequence()?.firstOrNull()
                            ).joinToString(" — ")
                            if (rawDetails.isNotBlank()) {
                                Text(
                                    text = rawDetails,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
fun PauseCastStrip(
    castMembers: List<CastMember>,
    directors: List<String>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xCC14141B))
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "EN PAUSE · CASTING",
                color = FreeFlixColors.NetflixRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp
            )
            if (directors.isNotEmpty()) {
                Text(
                    text = "Réalisé par ${directors.joinToString(", ")}",
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (castMembers.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(castMembers, key = { it.name }) { member ->
                    CastMemberCard(member = member)
                }
            }
        }
    }
}

@Composable
fun CastMemberCard(member: CastMember) {
    FreeFlixFocusableSurface(
        onClick = {},
        shape = RoundedCornerShape(12.dp),
        containerColor = Color.White.copy(alpha = 0.08f),
        focusedContainerColor = Color.White.copy(alpha = 0.22f),
        contentColor = Color.White,
        focusedContentColor = Color.White,
        focusScale = 1.04f
    ) {
        Row(
            modifier = Modifier
                .width(210.dp)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!member.photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = member.photoUrl,
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(FreeFlixColors.CardSurface)
                )
            } else {
                val initials = remember(member.name) {
                    member.name.split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString("") { it.first().uppercaseChar().toString() }
                        .ifBlank { "?" }
                }
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(FreeFlixColors.NetflixRed.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = member.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                member.character?.takeIf { it.isNotBlank() }?.let { role ->
                    Text(
                        text = role,
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun EpisodePickerModal(
    episodes: List<EpisodeVideo>,
    currentVideoId: String,
    currentSeason: Int,
    isCompact: Boolean = false,
    watchedVideoIds: Set<String> = emptySet(),
    onSelectEpisode: (EpisodeVideo) -> Unit,
    onDismiss: () -> Unit
) {
    val seasons = remember(episodes) {
        episodes.map { it.season }.filter { it > 0 }.distinct().sorted()
    }
    var selectedSeason by remember(seasons, currentSeason) {
        mutableIntStateOf(if (currentSeason in seasons) currentSeason else (seasons.firstOrNull() ?: 1))
    }
    val seasonEpisodes = remember(episodes, selectedSeason) {
        episodes.filter { it.season == selectedSeason }.sortedBy { it.episode }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.84f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.92f else 0.68f)
                .clip(RoundedCornerShape(18.dp))
                .background(FreeFlixColors.Surface)
                .padding(if (isCompact) 20.dp else 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Épisodes",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                FreeFlixButton(onClick = onDismiss) {
                    Text("Fermer", fontSize = 13.sp)
                }
            }

            if (seasons.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(seasons, key = { "modal_s_$it" }) { seasonNum ->
                        val active = seasonNum == selectedSeason
                        FreeFlixFocusableSurface(
                            onClick = { selectedSeason = seasonNum },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = if (active) FreeFlixColors.NetflixRed else FreeFlixColors.CardSurface,
                            focusedContainerColor = Color.White,
                            contentColor = Color.White,
                            focusedContentColor = Color.Black
                        ) {
                            Text(
                                text = "Saison $seasonNum",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(seasonEpisodes, key = { it.id }) { ep ->
                    val isCurrent = ep.id == currentVideoId
                    val isWatched = ep.id in watchedVideoIds
                    val isReleased = remember(ep.released) { WatchedStateHelper.isReleased(ep) }
                    val releaseDateLabel = remember(ep.released) { WatchedStateHelper.formatReleaseDateShort(ep.released) }
                    FreeFlixFocusableSurface(
                        onClick = { if (isReleased) onSelectEpisode(ep) },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = if (isCurrent) Color(0xFF341419) else FreeFlixColors.CardSurface,
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black,
                        focusScale = 1.02f,
                        modifier = Modifier.alpha(if (isReleased) 1f else 0.52f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "S${ep.season}·E${ep.episode}  ${ep.displayTitle}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                ep.overview?.takeIf { it.isNotBlank() }?.let { ov ->
                                    Text(
                                        text = ov,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isReleased) {
                                    BadgePill(
                                        text = if (releaseDateLabel != null) "À venir · $releaseDateLabel" else "À venir",
                                        accent = false
                                    )
                                } else if (isCurrent) {
                                    BadgePill(text = "EN COURS", accent = true)
                                } else if (isWatched) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(FreeFlixColors.SuccessGreen.copy(alpha = 0.22f))
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Vu",
                                            tint = FreeFlixColors.SuccessGreen,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Vu",
                                            color = FreeFlixColors.SuccessGreen,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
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

data class SubtitleTrackItem(
    val label: String,
    val badge: String? = null,
    val isEmbedded: Boolean = false
)

private enum class SubtitleOverlayTab(val label: String) {
    TRACKS("Pistes"),
    DELAY("Décalage"),
    STYLE("Style")
}

@Composable
fun SubtitleSettingsOverlay(
    tracks: List<SubtitleTrackItem>,
    selectedIndex: Int,
    offsetMs: Long,
    styleConfig: SubtitleStyleConfig,
    isCompact: Boolean = false,
    supportsLiveDelay: Boolean = true,
    onSelectTrack: (Int) -> Unit,
    onAdjustOffsetMs: (Long) -> Unit,
    onUpdateStyle: (SubtitleStyleConfig) -> Unit,
    onReplayVideo10s: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var activeTab by remember { mutableStateOf(SubtitleOverlayTab.TRACKS) }
    val firstTabFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { firstTabFocusRequester.requestFocus() }
    }

    val scrimAlpha = when (activeTab) {
        SubtitleOverlayTab.TRACKS -> 0.80f
        SubtitleOverlayTab.DELAY -> 0.22f
        SubtitleOverlayTab.STYLE -> 0.30f
    }
    val boxAlignment = if (activeTab == SubtitleOverlayTab.TRACKS) {
        Alignment.Center
    } else {
        Alignment.TopCenter
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
            .padding(
                horizontal = if (isCompact) 14.dp else 28.dp,
                vertical = if (activeTab == SubtitleOverlayTab.TRACKS) 16.dp else 20.dp
            ),
        contentAlignment = boxAlignment
    ) {
        val cardWidthFraction = when {
            isCompact -> 0.96f
            activeTab == SubtitleOverlayTab.TRACKS -> 0.56f
            activeTab == SubtitleOverlayTab.DELAY -> 0.62f
            else -> 0.72f
        }

        Column(
            modifier = Modifier
                .fillMaxWidth(cardWidthFraction)
                .clip(RoundedCornerShape(18.dp))
                .background(FreeFlixColors.Surface.copy(alpha = if (activeTab == SubtitleOverlayTab.TRACKS) 1f else 0.94f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .padding(if (isCompact) 16.dp else 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: title + tabs + close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SubtitleOverlayTab.entries.forEachIndexed { idx, tab ->
                        if (tab == SubtitleOverlayTab.DELAY && !supportsLiveDelay) return@forEachIndexed
                        val isSelected = tab == activeTab
                        FreeFlixFocusableSurface(
                            onClick = { activeTab = tab },
                            modifier = if (idx == 0) Modifier.focusRequester(firstTabFocusRequester) else Modifier,
                            shape = RoundedCornerShape(20.dp),
                            containerColor = if (isSelected) FreeFlixColors.NetflixRed else FreeFlixColors.CardSurface,
                            focusedContainerColor = Color.White,
                            contentColor = Color.White,
                            focusedContentColor = Color.Black,
                            focusScale = 1.03f
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = if (isCompact) 13.sp else 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                FreeFlixButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Fermer", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            when (activeTab) {
                SubtitleOverlayTab.TRACKS -> {
                    val allEntries = listOf(SubtitleTrackItem(label = "Désactivés")) + tracks
                    LazyColumn(
                        modifier = Modifier.height(if (isCompact) 260.dp else 310.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(allEntries) { idx, item ->
                            val selected = idx == selectedIndex
                            FreeFlixFocusableSurface(
                                onClick = { onSelectTrack(idx) },
                                shape = RoundedCornerShape(10.dp),
                                containerColor = if (selected) FreeFlixColors.NetflixRed else FreeFlixColors.CardSurface,
                                focusedContainerColor = Color.White,
                                contentColor = Color.White,
                                focusedContentColor = Color.Black,
                                focusScale = 1.02f
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (selected) "✓  ${item.label}" else item.label,
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp)
                                    )
                                    item.badge?.let { badgeText ->
                                        val badgeBg = when {
                                            selected -> Color.White.copy(alpha = 0.24f)
                                            item.isEmbedded -> FreeFlixColors.SuccessGreen.copy(alpha = 0.24f)
                                            else -> Color.White.copy(alpha = 0.14f)
                                        }
                                        val badgeFg = when {
                                            selected -> Color.White
                                            item.isEmbedded -> FreeFlixColors.SuccessGreen
                                            else -> FreeFlixColors.TextSecondary
                                        }
                                        Text(
                                            text = badgeText,
                                            color = badgeFg,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.7.sp,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(badgeBg)
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SubtitleOverlayTab.DELAY -> {
                    val statusHint = when {
                        offsetMs > 0L -> "Sous-titres retardés (apparaissent plus tard)"
                        offsetMs < 0L -> "Sous-titres avancés (apparaissent plus tôt)"
                        else -> "Synchronisé avec la piste vidéo"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(FreeFlixColors.CardSurface)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Décalage actuel",
                                    color = FreeFlixColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = statusHint,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = SubtitleTrackSelector.formatDelayLabel(offsetMs),
                                color = if (offsetMs == 0L) FreeFlixColors.SuccessGreen else FreeFlixColors.VelvetGold,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        @kotlin.OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                -1_000L to "-1,0 s",
                                -250L to "-0,25 s",
                                0L to "0 s",
                                250L to "+0,25 s",
                                1_000L to "+1,0 s"
                            ).forEach { (delta, label) ->
                                val isReset = delta == 0L
                                FreeFlixButton(
                                    onClick = {
                                        val next = if (isReset) 0L else (offsetMs + delta).coerceIn(-30_000L, 30_000L)
                                        onAdjustOffsetMs(next)
                                    },
                                    containerColor = if (isReset && offsetMs == 0L) FreeFlixColors.NetflixRed else FreeFlixColors.CardSurface,
                                    focusedContainerColor = Color.White,
                                    contentColor = Color.White,
                                    focusedContentColor = Color.Black,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (onReplayVideo10s != null) {
                                FreeFlixButton(
                                    onClick = onReplayVideo10s,
                                    containerColor = Color.White.copy(alpha = 0.14f),
                                    focusedContainerColor = Color.White,
                                    contentColor = Color.White,
                                    focusedContentColor = Color.Black,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text("↺ -10 s vidéo", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                SubtitleOverlayTab.STYLE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { base ->
                                if (isCompact) base.height(280.dp).verticalScroll(rememberScrollState()) else base
                            },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SubtitleStylePreviewStrip(style = styleConfig)
                        SubtitleStyleControls(
                            style = styleConfig,
                            onUpdateStyle = onUpdateStyle,
                            isCompact = isCompact
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SubtitleStylePreviewStrip(
    style: SubtitleStyleConfig,
    modifier: Modifier = Modifier
) {
    val textColor = Color(style.color.argb)
    val fontSizeSp = when (style.size) {
        SubtitleSizePreset.SMALL -> 14.sp
        SubtitleSizePreset.MEDIUM -> 17.sp
        SubtitleSizePreset.LARGE -> 20.sp
        SubtitleSizePreset.EXTRA_LARGE -> 23.sp
    }
    val boxBg = when (style.background) {
        SubtitleBackgroundStyle.SHADOW, SubtitleBackgroundStyle.OUTLINE -> Color.Transparent
        SubtitleBackgroundStyle.SEMI_BOX -> Color.Black.copy(alpha = 0.65f)
        SubtitleBackgroundStyle.SOLID_BOX -> Color.Black.copy(alpha = 0.90f)
    }
    val shadow = when (style.background) {
        SubtitleBackgroundStyle.SHADOW -> Shadow(
            color = Color.Black.copy(alpha = 0.92f),
            offset = Offset(2f, 3f),
            blurRadius = 5f
        )
        SubtitleBackgroundStyle.OUTLINE -> Shadow(
            color = Color.Black,
            offset = Offset(0f, 0f),
            blurRadius = 4f
        )
        else -> null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1E2430))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Voici un aperçu de vos sous-titres Velvet.",
            color = textColor,
            fontSize = fontSizeSp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            style = TextStyle(shadow = shadow),
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(boxBg)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitleStyleControls(
    style: SubtitleStyleConfig,
    onUpdateStyle: (SubtitleStyleConfig) -> Unit,
    isCompact: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StyleOptionRow(
            label = "Taille",
            options = SubtitleSizePreset.entries.map { it to it.label },
            selected = style.size,
            isCompact = isCompact,
            onSelect = { onUpdateStyle(style.copy(size = it)) }
        )
        StyleOptionRow(
            label = "Couleur",
            options = SubtitleTextColor.entries.map { it to it.label },
            selected = style.color,
            isCompact = isCompact,
            onSelect = { onUpdateStyle(style.copy(color = it)) }
        )
        StyleOptionRow(
            label = "Lisibilité",
            options = SubtitleBackgroundStyle.entries.map { it to it.label },
            selected = style.background,
            isCompact = isCompact,
            onSelect = { onUpdateStyle(style.copy(background = it)) }
        )
        StyleOptionRow(
            label = "Position",
            options = SubtitleBottomPosition.entries.map { it to it.label },
            selected = style.position,
            isCompact = isCompact,
            onSelect = { onUpdateStyle(style.copy(position = it)) }
        )
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> StyleOptionRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    isCompact: Boolean,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            color = FreeFlixColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, text) ->
                val active = value == selected
                FreeFlixButton(
                    onClick = { onSelect(value) },
                    containerColor = if (active) FreeFlixColors.NetflixRed else Color.White.copy(alpha = 0.12f),
                    focusedContainerColor = if (active) FreeFlixColors.NetflixRedBright else Color.White,
                    contentColor = Color.White,
                    focusedContentColor = if (active) Color.White else Color.Black,
                    contentPadding = PaddingValues(
                        horizontal = if (isCompact) 10.dp else 12.dp,
                        vertical = 7.dp
                    )
                ) {
                    Text(
                        text = text,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun TrackModal(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    isCompact: Boolean = false,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isCompact) 0.9f else 0.48f)
                .clip(RoundedCornerShape(18.dp))
                .background(FreeFlixColors.Surface)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                FreeFlixButton(onClick = onDismiss) {
                    Text("Fermer", fontSize = 13.sp)
                }
            }

            LazyColumn(
                modifier = Modifier.height(300.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(items) { idx, label ->
                    val selected = idx == selectedIndex
                    FreeFlixFocusableSurface(
                        onClick = { onSelect(idx) },
                        shape = RoundedCornerShape(10.dp),
                        containerColor = if (selected) FreeFlixColors.NetflixRed else FreeFlixColors.CardSurface,
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black,
                        focusScale = 1.02f
                    ) {
                        Text(
                            text = if (selected) "✓  $label" else label,
                            fontSize = 15.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NextEpisodeButton(onClick: () -> Unit, compact: Boolean = false) {
    FreeFlixButton(
        onClick = onClick,
        containerColor = Color.White,
        focusedContainerColor = FreeFlixColors.NetflixRed,
        contentColor = Color.Black,
        focusedContentColor = Color.White
    ) {
        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = if (compact) "Suiv." else "Épisode suivant",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun NextEpisodeCountdownCard(
    nextEpisode: EpisodeVideo,
    countdownSeconds: Int?,
    isCompact: Boolean = false,
    launchFocusRequester: FocusRequester? = null,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(if (isCompact) 290.dp else 360.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xEB171115))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(if (isCompact) 14.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ÉPISODE SUIVANT",
                color = FreeFlixColors.NetflixRedBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.1.sp
            )
            if (countdownSeconds != null) {
                Text(
                    text = "Lecture dans $countdownSeconds s",
                    color = FreeFlixColors.VelvetGold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = "S${nextEpisode.season} · E${nextEpisode.episode} — ${nextEpisode.displayTitle}",
            color = Color.White,
            fontSize = if (isCompact) 14.sp else 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FreeFlixButton(
                onClick = onPlayNow,
                containerColor = FreeFlixColors.NetflixRed,
                focusedContainerColor = Color.White,
                contentColor = Color.White,
                focusedContentColor = Color.Black,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = (launchFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                    .weight(1f)
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Lancer", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            FreeFlixButton(
                onClick = onCancel,
                containerColor = Color.White.copy(alpha = 0.14f),
                focusedContainerColor = Color.White,
                contentColor = Color.White,
                focusedContentColor = Color.Black,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Annuler", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun SkipSegmentPill(
    segment: SkipSegment,
    focusRequester: FocusRequester? = null,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    FreeFlixButton(
        onClick = onSkip,
        containerColor = Color(0xEB171115),
        focusedContainerColor = Color.White,
        contentColor = Color.White,
        focusedContentColor = Color.Black,
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        modifier = (focusRequester?.let { modifier.focusRequester(it) } ?: modifier)
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(24.dp))
    ) {
        Icon(
            imageVector = Icons.Rounded.FastForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = segment.type.label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun PlayerErrorPanel(
    message: String,
    onChangeSource: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = "Lecture impossible",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = message,
                color = FreeFlixColors.TextSecondary,
                fontSize = 15.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                FreeFlixButton(
                    onClick = onChangeSource,
                    containerColor = FreeFlixColors.NetflixRed,
                    focusedContainerColor = FreeFlixColors.NetflixRedBright
                ) {
                    Text("Choisir une autre source", fontWeight = FontWeight.Bold)
                }
                FreeFlixButton(onClick = onBack) {
                    Text("Retour")
                }
            }
        }
    }
}

fun formatIsoLang(code: String): String {
    return when (code.lowercase(Locale.ROOT)) {
        "fre", "fra", "fr" -> "Français"
        "eng", "en" -> "Anglais"
        "jpn", "ja" -> "Japonais"
        "spa", "es" -> "Espagnol"
        "ger", "deu", "de" -> "Allemand"
        "ita", "it" -> "Italien"
        "kor", "ko" -> "Coréen"
        else -> code.uppercase(Locale.ROOT)
    }
}

fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun computeScrubStepMs(consecutiveSteps: Int, durationMs: Long): Long {
    if (durationMs <= 0L) return 10_000L
    val baseStep = when {
        consecutiveSteps <= 2 -> 10_000L
        consecutiveSteps <= 6 -> 30_000L
        consecutiveSteps <= 12 -> 60_000L
        consecutiveSteps <= 20 -> 120_000L
        else -> 300_000L
    }
    val maxStep = (durationMs / 25L).coerceIn(10_000L, 300_000L)
    return baseStep.coerceAtMost(maxStep)
}

fun computeNextScrubPositionMs(
    currentMs: Long,
    durationMs: Long,
    direction: Int,
    consecutiveSteps: Int
): Long {
    if (durationMs <= 0L) return 0L
    val step = computeScrubStepMs(consecutiveSteps, durationMs)
    return (currentMs + direction.coerceIn(-1, 1) * step).coerceIn(0L, durationMs)
}

fun nextScrubStreak(
    previousDirection: Int,
    newDirection: Int,
    previousStreak: Int,
    elapsedSinceLastEventMs: Long,
    resetWindowMs: Long = 500L
): Int {
    return if (previousDirection == newDirection && elapsedSinceLastEventMs in 0L..resetWindowMs) {
        previousStreak + 1
    } else {
        1
    }
}

fun formatSignedDelta(deltaMs: Long): String {
    if (abs(deltaMs) < 1_000L) return ""
    val prefix = if (deltaMs > 0L) "+" else "-"
    return prefix + formatTime(abs(deltaMs))
}

@Composable
fun PlayerTimelineBar(
    positionMs: Long,
    durationMs: Long,
    isCompact: Boolean,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onInteraction: () -> Unit = {},
    onScrubbingChanged: (Boolean) -> Unit = {},
    onTogglePlayPause: (() -> Unit)? = null
) {
    val canScrub = durationMs > 0L
    var isFocused by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    var scrubAnchorMs by remember { mutableStateOf<Long?>(null) }
    var scrubVersion by remember { mutableIntStateOf(0) }
    var lastScrubDirection by remember { mutableIntStateOf(0) }
    var scrubStreak by remember { mutableIntStateOf(0) }
    var lastScrubEventAtMs by remember { mutableLongStateOf(0L) }
    var isPointerDragging by remember { mutableStateOf(false) }

    var trackWidthPx by remember { mutableIntStateOf(0) }
    var pillWidthPx by remember { mutableIntStateOf(0) }

    val latestPositionMs = rememberUpdatedState(positionMs)
    val latestDurationMs = rememberUpdatedState(durationMs)
    val latestOnSeekTo = rememberUpdatedState(onSeekTo)
    val latestOnInteraction = rememberUpdatedState(onInteraction)
    val latestOnScrubbingChanged = rememberUpdatedState(onScrubbingChanged)

    val isScrubbing = scrubPreviewMs != null

    fun resetScrubTracking() {
        scrubPreviewMs = null
        scrubAnchorMs = null
        lastScrubDirection = 0
        scrubStreak = 0
        lastScrubEventAtMs = 0L
    }

    fun commitScrub() {
        val target = scrubPreviewMs
        resetScrubTracking()
        if (target != null && latestDurationMs.value > 0L) {
            latestOnSeekTo.value(target.coerceIn(0L, latestDurationMs.value))
            latestOnInteraction.value()
        }
    }

    fun cancelScrub() {
        resetScrubTracking()
        latestOnInteraction.value()
    }

    fun stepScrub(direction: Int) {
        val dur = latestDurationMs.value
        if (dur <= 0L) return
        val now = System.currentTimeMillis()
        val elapsed = if (lastScrubEventAtMs > 0L) now - lastScrubEventAtMs else Long.MAX_VALUE
        val streak = nextScrubStreak(
            previousDirection = lastScrubDirection,
            newDirection = direction,
            previousStreak = scrubStreak,
            elapsedSinceLastEventMs = elapsed
        )
        val anchor = scrubAnchorMs ?: latestPositionMs.value.coerceIn(0L, dur)
        val basePos = scrubPreviewMs ?: anchor
        val nextPos = computeNextScrubPositionMs(
            currentMs = basePos,
            durationMs = dur,
            direction = direction,
            consecutiveSteps = streak
        )
        scrubAnchorMs = anchor
        scrubPreviewMs = nextPos
        lastScrubDirection = direction
        scrubStreak = streak
        lastScrubEventAtMs = now
        scrubVersion++
        latestOnInteraction.value()
    }

    LaunchedEffect(isScrubbing) {
        latestOnScrubbingChanged.value(isScrubbing)
    }

    DisposableEffect(Unit) {
        onDispose {
            latestOnScrubbingChanged.value(false)
        }
    }

    LaunchedEffect(canScrub) {
        if (!canScrub) {
            resetScrubTracking()
            isPointerDragging = false
        }
    }

    LaunchedEffect(scrubVersion, isPointerDragging) {
        if (scrubPreviewMs != null && !isPointerDragging) {
            delay(500L)
            commitScrub()
        }
    }

    PlatformBackHandler(enabled = isScrubbing) {
        cancelScrub()
    }

    val effectivePosMs = (scrubPreviewMs ?: positionMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
    val progress = if (durationMs > 0L) (effectivePosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val scrubDeltaMs = if (isScrubbing && scrubAnchorMs != null) {
        effectivePosMs - scrubAnchorMs!!
    } else {
        0L
    }
    val deltaText = formatSignedDelta(scrubDeltaMs)

    val showHighlight = isFocused || isScrubbing || isPointerDragging
    val tooltipAlpha by animateFloatAsState(if (showHighlight && canScrub) 1f else 0f)
    val trackHeight by animateDpAsState(if (showHighlight) 10.dp else 6.dp)
    val thumbScale by animateFloatAsState(if (showHighlight || (isCompact && canScrub)) 1f else 0f)
    val thumbSize = when {
        isScrubbing || isPointerDragging -> 20.dp
        isFocused -> 16.dp
        else -> 12.dp
    }
    val density = LocalDensity.current
    val thumbSizePx = with(density) { thumbSize.roundToPx() }
    val originMarkerWidthPx = with(density) { 3.dp.roundToPx() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .let { base -> if (focusRequester != null) base.focusRequester(focusRequester) else base }
            .focusProperties {
                this.canFocus = canScrub
                if (downFocusRequester != null) {
                    down = downFocusRequester
                }
            }
            .onFocusChanged { focusState ->
                val nowFocused = focusState.isFocused
                if (isFocused && !nowFocused && scrubPreviewMs != null && !isPointerDragging) {
                    commitScrub()
                }
                isFocused = nowFocused
                if (nowFocused) {
                    latestOnInteraction.value()
                }
            }
            .onPreviewKeyEvent { event ->
                if (!canScrub) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft, Key.MediaRewind -> {
                        if (event.type == KeyEventType.KeyDown) stepScrub(-1)
                        true
                    }
                    Key.DirectionRight, Key.MediaFastForward -> {
                        if (event.type == KeyEventType.KeyDown) stepScrub(+1)
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (isScrubbing) {
                                commitScrub()
                                true
                            } else if (onTogglePlayPause != null) {
                                onTogglePlayPause()
                                true
                            } else {
                                false
                            }
                        } else {
                            isScrubbing || onTogglePlayPause != null
                        }
                    }
                    Key.MediaPlayPause -> {
                        if (event.type == KeyEventType.KeyDown) {
                            if (isScrubbing) commitScrub()
                            onTogglePlayPause?.invoke()
                        }
                        onTogglePlayPause != null || isScrubbing
                    }
                    Key.Back, Key.Escape -> {
                        if (isScrubbing) {
                            if (event.type == KeyEventType.KeyDown) cancelScrub()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }
            .focusable(enabled = canScrub),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Floating preview tooltip with fixed height so focus never causes vertical layout jumps
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (canScrub) {
                val pillOffsetX = if (trackWidthPx > 0 && pillWidthPx > 0) {
                    val centerPx = (trackWidthPx * progress).roundToInt()
                    (centerPx - pillWidthPx / 2).coerceIn(0, (trackWidthPx - pillWidthPx).coerceAtLeast(0))
                } else {
                    0
                }
                Row(
                    modifier = Modifier
                        .offset { IntOffset(x = pillOffsetX, y = 0) }
                        .onSizeChanged { pillWidthPx = it.width }
                        .graphicsLayer { alpha = tooltipAlpha }
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xE6171115))
                        .border(
                            width = 1.dp,
                            color = if (isScrubbing) FreeFlixColors.NetflixRedBright else Color.White.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTime(effectivePosMs),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (deltaText.isNotEmpty()) {
                        Text(
                            text = deltaText,
                            color = FreeFlixColors.VelvetGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Interactive track hit area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .onSizeChanged { trackWidthPx = it.width }
                .pointerInput(canScrub) {
                    if (!canScrub) return@pointerInput
                    detectTapGestures { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val frac = (offset.x / width).coerceIn(0f, 1f)
                        val targetMs = (latestDurationMs.value * frac).toLong().coerceIn(0L, latestDurationMs.value)
                        resetScrubTracking()
                        latestOnSeekTo.value(targetMs)
                        latestOnInteraction.value()
                    }
                }
                .pointerInput(canScrub) {
                    if (!canScrub) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val dur = latestDurationMs.value
                            if (dur <= 0L) return@detectHorizontalDragGestures
                            isPointerDragging = true
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val frac = (offset.x / width).coerceIn(0f, 1f)
                            scrubAnchorMs = latestPositionMs.value.coerceIn(0L, dur)
                            scrubPreviewMs = (dur * frac).toLong().coerceIn(0L, dur)
                            latestOnInteraction.value()
                        },
                        onHorizontalDrag = { change, _ ->
                            val dur = latestDurationMs.value
                            if (dur <= 0L) return@detectHorizontalDragGestures
                            change.consume()
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val frac = (change.position.x / width).coerceIn(0f, 1f)
                            scrubPreviewMs = (dur * frac).toLong().coerceIn(0L, dur)
                            latestOnInteraction.value()
                        },
                        onDragEnd = {
                            isPointerDragging = false
                            commitScrub()
                        },
                        onDragCancel = {
                            isPointerDragging = false
                            cancelScrub()
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = if (isFocused) 0.34f else 0.25f))
                    .let { base ->
                        if (isFocused) {
                            base.border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(50))
                        } else {
                            base
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(
                            if (isFocused || isScrubbing) FreeFlixColors.NetflixRedBright else FreeFlixColors.NetflixRed
                        )
                )
            }

            if (isScrubbing && scrubAnchorMs != null && durationMs > 0L && trackWidthPx > 0) {
                val originFraction = (scrubAnchorMs!!.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val originOffsetX = ((trackWidthPx * originFraction).roundToInt() - originMarkerWidthPx / 2)
                    .coerceIn(0, (trackWidthPx - originMarkerWidthPx).coerceAtLeast(0))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = originOffsetX, y = 0) }
                        .width(3.dp)
                        .height(trackHeight + 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.85f))
                )
            }

            if (canScrub && trackWidthPx > 0 && thumbScale > 0.01f) {
                val thumbOffsetX = ((trackWidthPx * progress).roundToInt() - thumbSizePx / 2)
                    .coerceIn(0, (trackWidthPx - thumbSizePx).coerceAtLeast(0))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(x = thumbOffsetX, y = 0) }
                        .size(thumbSize)
                        .graphicsLayer {
                            scaleX = thumbScale
                            scaleY = thumbScale
                        }
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(3.dp, FreeFlixColors.NetflixRed, CircleShape)
                )
            }
        }

        // Timestamps & TV hint row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTime(effectivePosMs),
                color = if (showHighlight) Color.White else FreeFlixColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = if (showHighlight) FontWeight.SemiBold else FontWeight.Normal
            )

            if (!isCompact && (isFocused || isScrubbing)) {
                Text(
                    text = if (isScrubbing) {
                        "◀ ▶ Maintenir pour accélérer · OK valider · Retour annuler"
                    } else {
                        "◀ ▶ Avancer / reculer"
                    },
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = formatTime(durationMs),
                color = FreeFlixColors.TextSecondary,
                fontSize = 13.sp
            )
        }
    }
}
