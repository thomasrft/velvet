package io.freeflix.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.ui.screens.TrailerBackdropPlayer
import io.freeflix.tv.ui.theme.FreeFlixColors

enum class TopTab(val label: String, val icon: ImageVector) {
    HOME("Accueil", Icons.Rounded.Home),
    DISCOVER("Découvrir", Icons.Rounded.AutoAwesome),
    SEARCH("Recherche", Icons.Rounded.Search),
    MY_LIST("Ma liste", Icons.AutoMirrored.Rounded.List),
    SETTINGS("Réglages", Icons.Rounded.Settings)
}

/**
 * Unified adaptive button for TV D-pad focus, Desktop hover/keyboard, and Mobile touch.
 */
@Composable
fun FreeFlixButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.White.copy(alpha = 0.14f),
    focusedContainerColor: Color = Color.White,
    contentColor: Color = Color.White,
    focusedContentColor: Color = Color.Black,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) 1.05f else 1f)

    Button(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        contentPadding = contentPadding,
        border = if (isFocused) BorderStroke(2.dp, Color.White) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isFocused) focusedContainerColor else containerColor,
            contentColor = if (isFocused) focusedContentColor else contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.45f),
            disabledContentColor = contentColor.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused },
        content = content
    )
}

@Composable
fun FreeFlixFocusableSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    containerColor: Color = FreeFlixColors.CardSurface,
    focusedContainerColor: Color = Color.White,
    contentColor: Color = Color.White,
    focusedContentColor: Color = Color.Black,
    focusScale: Float = 1.04f,
    focusBorderWidth: Dp = 2.dp,
    content: @Composable () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) focusScale else 1f)

    Surface(
        onClick = onClick,
        shape = shape,
        color = if (isFocused) focusedContainerColor else containerColor,
        contentColor = if (isFocused) focusedContentColor else contentColor,
        border = if (isFocused) BorderStroke(focusBorderWidth, Color.White) else null,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused },
        content = content
    )
}

@Composable
fun TopNavBar(
    selectedTab: TopTab,
    visibleTabs: List<TopTab>,
    activeProfile: UserProfile,
    isPinLocked: Boolean,
    onSelectTab: (TopTab) -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    firstTabFocusRequester: FocusRequester? = null,
    canFocus: Boolean = true,
    onFocusStateChanged: (Boolean) -> Unit = {},
    onMoveDown: (() -> Boolean)? = null
) {
    val selectedIdx = visibleTabs.indexOf(selectedTab).let { if (it >= 0) it else 0 }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { onFocusStateChanged(it.hasFocus) }
            .focusProperties { this.canFocus = canFocus }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && onMoveDown != null) {
                    onMoveDown()
                } else {
                    false
                }
            }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        FreeFlixColors.Background.copy(alpha = 0.94f),
                        FreeFlixColors.Background.copy(alpha = 0.72f),
                        Color.Transparent
                    )
                )
            )
            .padding(horizontal = 48.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            Text(
                text = "VELVET",
                color = FreeFlixColors.VelvetGold,
                fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 4.sp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleTabs.forEachIndexed { idx, tab ->
                    val isSelected = tab == selectedTab
                    FreeFlixFocusableSurface(
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier
                            .focusProperties { this.canFocus = canFocus }
                            .let { base ->
                                if (idx == selectedIdx && firstTabFocusRequester != null) {
                                    base.focusRequester(firstTabFocusRequester)
                                } else {
                                    base
                                }
                            },
                        shape = RoundedCornerShape(24.dp),
                        containerColor = if (isSelected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                        focusedContainerColor = Color.White,
                        contentColor = if (isSelected) Color.White else FreeFlixColors.TextSecondary,
                        focusedContentColor = Color.Black,
                        focusScale = 1.05f
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = tab.label,
                                fontSize = 15.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        ProfilePillButton(
            profile = activeProfile,
            isPinLocked = isPinLocked,
            onClick = onProfileClick,
            modifier = Modifier.focusProperties { this.canFocus = canFocus }
        )
    }
}

@Composable
fun MobileHeaderBar(
    activeProfile: UserProfile,
    isPinLocked: Boolean,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        FreeFlixColors.Background.copy(alpha = 0.92f),
                        Color.Transparent
                    )
                )
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "VELVET",
            color = FreeFlixColors.VelvetGold,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 4.sp
        )

        ProfilePillButton(
            profile = activeProfile,
            isPinLocked = isPinLocked,
            onClick = onProfileClick
        )
    }
}

@Composable
fun ProfilePillButton(
    profile: UserProfile,
    isPinLocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FreeFlixFocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        containerColor = Color.White.copy(alpha = 0.12f),
        focusedContainerColor = Color.White,
        contentColor = Color.White,
        focusedContentColor = Color.Black,
        focusScale = 1.05f
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(profile.avatarColorHex)),
                contentAlignment = Alignment.Center
            ) {
                if (profile.isKids) {
                    Icon(
                        imageVector = Icons.Rounded.ChildCare,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = profile.name.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = profile.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            if (isPinLocked) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Verrouillé",
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun BottomNavBar(
    selectedTab: TopTab,
    visibleTabs: List<TopTab>,
    onSelectTab: (TopTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier,
        containerColor = FreeFlixColors.Surface.copy(alpha = 0.98f),
        contentColor = Color.White
    ) {
        visibleTabs.forEach { tab ->
            val selected = tab == selectedTab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = FreeFlixColors.NetflixRed,
                    selectedTextColor = Color.White,
                    unselectedIconColor = FreeFlixColors.TextSecondary,
                    unselectedTextColor = FreeFlixColors.TextSecondary,
                    indicatorColor = FreeFlixColors.NetflixRed.copy(alpha = 0.16f)
                )
            )
        }
    }
}

@Composable
fun HeroBanner(
    item: MetaPreview,
    isInMyList: Boolean,
    isCompact: Boolean,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onToggleMyList: () -> Unit,
    modifier: Modifier = Modifier,
    playFocusRequester: FocusRequester? = null,
    onMoveDown: (() -> Boolean)? = null,
    onMoveUp: (() -> Boolean)? = null,
    trailerYoutubeIds: List<String> = emptyList(),
    trailerActive: Boolean = false,
    trailerAutoplayMode: TrailerAutoplayMode = TrailerAutoplayMode.WITH_SOUND
) {
    val bannerHeight = if (isCompact) 470.dp else 320.dp
    var trailerPlaying by remember(item.id) { mutableStateOf(false) }
    var trailerMuted by remember(item.id, trailerAutoplayMode) {
        mutableStateOf(trailerAutoplayMode == TrailerAutoplayMode.MUTED)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(bannerHeight)
    ) {
        AsyncImage(
            model = if (isCompact) (item.bestPosterUrl ?: item.bestBackdropUrl) else item.bestBackdropUrl,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (trailerYoutubeIds.isNotEmpty()) {
            TrailerBackdropPlayer(
                youtubeIds = trailerYoutubeIds,
                active = trailerActive && !isCompact && trailerAutoplayMode != TrailerAutoplayMode.OFF,
                muted = trailerMuted,
                dwellMs = 1_800L,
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
                            colors = listOf(
                                FreeFlixColors.Background.copy(alpha = 0.96f),
                                FreeFlixColors.Background.copy(alpha = 0.72f),
                                FreeFlixColors.Background.copy(alpha = 0.18f)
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
                        colors = listOf(
                            Color.Transparent,
                            FreeFlixColors.Background.copy(alpha = 0.45f),
                            FreeFlixColors.Background
                        )
                    )
                )
        )

        val horizontalPadding = if (isCompact) 18.dp else 48.dp
        val contentFraction = if (isCompact) 1f else 0.60f

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = horizontalPadding, bottom = 20.dp, end = horizontalPadding)
                .fillMaxWidth(contentFraction),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
        ) {
            if (!item.logo.isNullOrBlank()) {
                AsyncImage(
                    model = item.logo,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier
                        .height(if (isCompact) 58.dp else 64.dp)
                        .fillMaxWidth(0.75f)
                )
            } else {
                Text(
                    text = item.name,
                    color = FreeFlixColors.TextPrimary,
                    fontSize = if (isCompact) 28.sp else 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val typeLabel = if (item.type == "series") "SÉRIE" else "FILM"
                BadgePill(text = typeLabel, accent = true)
                item.releaseInfo?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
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
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!isCompact && item.genres.isNotEmpty()) {
                    Text(
                        text = item.genres.take(3).joinToString(" · "),
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            item.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = desc,
                    color = FreeFlixColors.TextSecondary,
                    fontSize = if (isCompact) 13.sp else 14.sp,
                    lineHeight = if (isCompact) 18.sp else 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = (if (isCompact) Modifier.fillMaxWidth() else Modifier)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when (event.key) {
                                Key.DirectionDown -> onMoveDown?.invoke() == true
                                Key.DirectionUp -> onMoveUp?.invoke() == true
                                else -> false
                            }
                        } else {
                            false
                        }
                    }
            ) {
                FreeFlixButton(
                    onClick = onPlayClick,
                    containerColor = FreeFlixColors.NetflixRed,
                    focusedContainerColor = FreeFlixColors.NetflixRedBright,
                    contentColor = Color.White,
                    focusedContentColor = Color.White,
                    modifier = (if (isCompact) Modifier.weight(1f) else Modifier)
                        .let { base -> if (playFocusRequester != null) base.focusRequester(playFocusRequester) else base }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Regarder",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                FreeFlixButton(
                    onClick = onDetailsClick,
                    containerColor = Color.White.copy(alpha = 0.16f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    if (!isCompact) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Plus d'infos",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                FreeFlixButton(
                    onClick = onToggleMyList,
                    containerColor = Color.White.copy(alpha = 0.12f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black
                ) {
                    Icon(
                        imageVector = if (isInMyList) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    if (!isCompact) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isInMyList) "Dans ma liste" else "Ma liste",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (trailerPlaying && !isCompact) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = horizontalPadding, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BadgePill(text = "BANDE-ANNONCE")
                FreeFlixButton(
                    onClick = { trailerMuted = !trailerMuted },
                    containerColor = Color.Black.copy(alpha = 0.65f),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color.Black,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (trailerMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (trailerMuted) "Activer le son" else "Couper le son",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PosterCard(
    title: String,
    posterUrl: String?,
    subtitle: String? = null,
    cardWidth: Dp = 152.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) 1.07f else 1f)

    Column(
        modifier = modifier.width(cardWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .onFocusChanged { isFocused = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            border = if (isFocused) BorderStroke(2.5.dp, Color.White) else null,
            color = FreeFlixColors.CardSurface
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(FreeFlixColors.CardSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            color = FreeFlixColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = title,
                color = if (isFocused) FreeFlixColors.TextPrimary else FreeFlixColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = FreeFlixColors.TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TopTenPosterCard(
    rank: Int,
    title: String,
    posterUrl: String?,
    subtitle: String? = null,
    cardWidth: Dp = 152.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) 1.06f else 1f)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = rank.toString(),
            color = if (isFocused) FreeFlixColors.NetflixRed else Color.White.copy(alpha = 0.28f),
            fontSize = if (rank >= 10) 54.sp else 64.sp,
            fontWeight = FontWeight.Black,
            lineHeight = 64.sp,
            modifier = Modifier.padding(bottom = 26.dp, end = 2.dp)
        )

        Column(
            modifier = Modifier.width(cardWidth),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .onFocusChanged { isFocused = it.isFocused },
                shape = RoundedCornerShape(10.dp),
                border = if (isFocused) BorderStroke(2.5.dp, Color.White) else null,
                color = FreeFlixColors.CardSurface
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(FreeFlixColors.CardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                color = FreeFlixColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 2.dp)) {
                Text(
                    text = title,
                    color = if (isFocused) FreeFlixColors.TextPrimary else FreeFlixColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = FreeFlixColors.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ContinueWatchingCard(
    item: LibraryItem,
    cardWidth: Dp = 248.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (isFocused) 1.06f else 1f)
    val progress = remember(item) {
        val dur = item.state.duration
        if (dur > 0L) (item.state.timeOffset.toFloat() / dur.toFloat()).coerceIn(0.03f, 0.98f)
        else 0.25f
    }
    val episodeBadge = remember(item) {
        if (item.type == "series" && item.state.season > 0) {
            "S${item.state.season} · E${item.state.episode}"
        } else null
    }

    Column(
        modifier = modifier.width(cardWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .onFocusChanged { isFocused = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            border = if (isFocused) BorderStroke(2.5.dp, Color.White) else null,
            color = FreeFlixColors.CardSurface
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = item.background ?: item.poster,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Reprendre",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                if (episodeBadge != null) {
                    Text(
                        text = episodeBadge,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 10.dp, bottom = 12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.White.copy(alpha = 0.28f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(FreeFlixColors.NetflixRed)
                    )
                }
            }
        }

        Text(
            text = item.name,
            color = if (isFocused) FreeFlixColors.TextPrimary else FreeFlixColors.TextSecondary,
            fontSize = 14.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BadgePill(
    text: String,
    accent: Boolean = false
) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (accent) FreeFlixColors.NetflixRed else Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun LoadingOverlay(
    visible: Boolean,
    message: String
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FreeFlixColors.Background.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                CircularProgressIndicator(
                    color = FreeFlixColors.NetflixRed,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = message,
                    color = FreeFlixColors.TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
