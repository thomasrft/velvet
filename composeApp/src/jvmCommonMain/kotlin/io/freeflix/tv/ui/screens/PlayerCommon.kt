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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.StreamOption
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.ui.PlaybackSession
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.FreeFlixFocusableSurface
import io.freeflix.tv.ui.theme.FreeFlixColors
import okhttp3.OkHttpClient
import java.util.Locale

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
    onSyncProgress: (ResolvedPlaybackTarget, Long, Long) -> Unit,
    onPlayPreviousEpisode: (ResolvedPlaybackTarget) -> Unit,
    onPlayNextEpisode: (ResolvedPlaybackTarget) -> Unit,
    onPlayEpisode: (ResolvedPlaybackTarget, EpisodeVideo) -> Unit,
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
fun SourcePickerOverlay(
    options: List<StreamOption>,
    isCompact: Boolean = false,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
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
                FreeFlixButton(onClick = onDismiss) {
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
                    FreeFlixFocusableSurface(
                        onClick = { onSelectEpisode(ep) },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = if (isCurrent) Color(0xFF341419) else FreeFlixColors.CardSurface,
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
                            if (isCurrent) {
                                BadgePill(text = "EN COURS", accent = true)
                            }
                        }
                    }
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
