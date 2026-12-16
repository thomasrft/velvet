package io.freeflix.tv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.theme.FreeFlixColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AndroidPlayerOsdOverlay(
    title: String,
    subtitle: String?,
    streamBadge: String?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isCompact: Boolean,
    nightModeEnabled: Boolean,
    canEnterPip: Boolean,
    hasEpisodes: Boolean,
    hasPreviousEpisode: Boolean,
    hasNextEpisode: Boolean,
    showPauseCast: Boolean,
    castMembers: List<CastMember>,
    directors: List<String>,
    playPauseFocusRequester: FocusRequester,
    timelineFocusRequester: FocusRequester,
    subtitlesBtnFocusRequester: FocusRequester,
    audioBtnFocusRequester: FocusRequester,
    sourcesBtnFocusRequester: FocusRequester,
    episodesBtnFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onInteraction: () -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    onToggleNightMode: () -> Unit,
    onEnterPip: () -> Unit,
    onLockTouch: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit
) {
    val padH = if (isCompact) 18.dp else 42.dp

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent))
                )
                .let { base ->
                    if (isCompact) {
                        base.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    } else base
                }
                .padding(horizontal = padH, vertical = if (isCompact) 18.dp else 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                FreeFlixButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = if (isCompact) 18.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = FreeFlixColors.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!isCompact && !streamBadge.isNullOrBlank()) {
                BadgePill(text = streamBadge, accent = false)
            } else if (isCompact) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canEnterPip) {
                        FreeFlixButton(
                            onClick = onEnterPip,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "Picture-in-Picture",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    FreeFlixButton(
                        onClick = onLockTouch,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = "Verrouiller l'écran",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = if (showPauseCast) 0.82f else 0.55f),
                            Color.Black.copy(alpha = 0.94f)
                        )
                    )
                )
                .let { base ->
                    if (isCompact) {
                        base.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    } else base
                }
                .padding(horizontal = padH, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(
                visible = showPauseCast,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                PauseCastStrip(
                    castMembers = castMembers,
                    directors = directors
                )
            }

            PlayerTimelineBar(
                positionMs = positionMs,
                durationMs = durationMs,
                isCompact = isCompact,
                onSeekTo = onSeekTo,
                focusRequester = timelineFocusRequester,
                downFocusRequester = playPauseFocusRequester,
                onInteraction = onInteraction,
                onScrubbingChanged = onScrubbingChanged,
                onTogglePlayPause = onTogglePlayPause
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasPreviousEpisode) {
                        FreeFlixButton(
                            onClick = onPreviousEpisode,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Précédent", modifier = Modifier.size(18.dp))
                            if (!isCompact) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Préc.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    FreeFlixButton(
                        onClick = { onSeekBy(-10_000L) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "-10s")
                    }

                    FreeFlixButton(
                        onClick = onTogglePlayPause,
                        containerColor = FreeFlixColors.NetflixRed,
                        focusedContainerColor = FreeFlixColors.NetflixRedBright,
                        contentColor = Color.White,
                        focusedContentColor = Color.White,
                        modifier = Modifier
                            .focusRequester(playPauseFocusRequester)
                            .focusProperties {
                                if (durationMs > 0L) up = timelineFocusRequester
                            }
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Lecture",
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    FreeFlixButton(
                        onClick = { onSeekBy(10_000L) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "+10s")
                    }

                    if (hasNextEpisode) {
                        NextEpisodeButton(onClick = onNextEpisode, compact = true)
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasEpisodes) {
                        FreeFlixButton(
                            onClick = onOpenEpisodes,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.focusRequester(episodesBtnFocusRequester)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(18.dp))
                            if (!isCompact) {
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Épisodes", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    FreeFlixButton(
                        onClick = onOpenSubtitles,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.focusRequester(subtitlesBtnFocusRequester)
                    ) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                        if (!isCompact) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Sous-titres", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    FreeFlixButton(
                        onClick = onOpenAudio,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.focusRequester(audioBtnFocusRequester)
                    ) {
                        Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                        if (!isCompact) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Audio", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    FreeFlixButton(
                        onClick = onToggleNightMode,
                        containerColor = if (nightModeEnabled) FreeFlixColors.VelvetGold.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f),
                        focusedContainerColor = Color.White,
                        contentColor = if (nightModeEnabled) FreeFlixColors.VelvetGold else Color.White,
                        focusedContentColor = Color.Black,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = "Mode Nuit", modifier = Modifier.size(18.dp))
                        if (!isCompact) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Nuit", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    FreeFlixButton(
                        onClick = onOpenSources,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.focusRequester(sourcesBtnFocusRequester)
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        if (!isCompact) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Sources", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
