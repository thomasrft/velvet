package io.freeflix.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import io.freeflix.tv.data.domain.StreamingPlatform
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.repository.AvailabilityScanProgress
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlin.math.abs

/**
 * Keeps already-visible items stationary inside vertical scroll containers instead of
 * re-centering them on every horizontal D-pad focus change (which Android TV's default
 * PivotBringIntoViewSpec does).
 */
@OptIn(ExperimentalFoundationApi::class)
class KeepInViewBringIntoViewSpec(
    private val leadingPaddingPx: Float = 0f,
    private val trailingPaddingPx: Float = 0f
) : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float
    ): Float {
        if (containerSize <= 0f) return 0f
        val leadingBound = leadingPaddingPx.coerceAtLeast(0f)
        val trailingBound = (containerSize - trailingPaddingPx.coerceAtLeast(0f))
            .coerceAtLeast(leadingBound)
        val leadingEdge = offset
        val trailingEdge = offset + size
        if ((leadingEdge >= leadingBound && trailingEdge <= trailingBound) ||
            (leadingEdge < leadingBound && trailingEdge > trailingBound)
        ) {
            return 0f
        }
        val deltaToLeading = leadingEdge - leadingBound
        val deltaToTrailing = trailingEdge - trailingBound
        return if (abs(deltaToLeading) < abs(deltaToTrailing)) deltaToLeading else deltaToTrailing
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberKeepInViewBringIntoViewSpec(
    leadingPaddingPx: Float = 0f,
    trailingPaddingPx: Float = 0f
): BringIntoViewSpec = remember(leadingPaddingPx, trailingPaddingPx) {
    KeepInViewBringIntoViewSpec(leadingPaddingPx, trailingPaddingPx)
}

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
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 120)
    )
    val interactionSource = remember { MutableInteractionSource() }
    val effectiveContainerColor = when {
        !enabled -> containerColor.copy(alpha = 0.45f)
        isFocused -> focusedContainerColor
        else -> containerColor
    }
    val effectiveContentColor = when {
        !enabled -> contentColor.copy(alpha = 0.45f)
        isFocused -> focusedContentColor
        else -> contentColor
    }

    CompositionLocalProvider(LocalContentColor provides effectiveContentColor) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            Box(
                modifier = modifier
                    .zIndex(if (isFocused) 1f else 0f)
                    .onFocusChanged { isFocused = it.isFocused }
                    .clickable(
                        enabled = enabled,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .defaultMinSize(minWidth = 58.dp, minHeight = 40.dp)
                    .background(effectiveContainerColor, shape)
                    .border(
                        width = 2.dp,
                        color = if (isFocused) Color.White else Color.Transparent,
                        shape = shape
                    )
                    .clip(shape),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.padding(contentPadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    content = content
                )
            }
        }
    }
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
    val scale by animateFloatAsState(
        targetValue = if (isFocused) focusScale else 1f,
        animationSpec = tween(durationMillis = 120)
    )
    val interactionSource = remember { MutableInteractionSource() }

    CompositionLocalProvider(
        LocalContentColor provides if (isFocused) focusedContentColor else contentColor
    ) {
        Box(
            modifier = modifier
                .zIndex(if (isFocused) 1f else 0f)
                .onFocusChanged { isFocused = it.isFocused }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(if (isFocused) focusedContainerColor else containerColor, shape)
                .border(
                    width = focusBorderWidth,
                    color = if (isFocused) Color.White else Color.Transparent,
                    shape = shape
                )
                .clip(shape),
            propagateMinConstraints = true
        ) {
            content()
        }
    }
}

@Composable
fun TopNavBar(
    selectedTab: TopTab,
    visibleTabs: List<TopTab>,
    activeProfile: UserProfile,
    isPinLocked: Boolean,
    hasAppUpdate: Boolean = false,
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
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.DirectionUp -> true
                        Key.DirectionDown -> onMoveDown?.invoke() == true
                        else -> false
                    }
                } else {
                    false
                }
            }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        FreeFlixColors.Background.copy(alpha = 0.88f),
                        FreeFlixColors.Background.copy(alpha = 0.52f),
                        Color.Transparent
                    )
                )
            )
            .padding(horizontal = 48.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "VELVET",
            color = FreeFlixColors.VelvetGold,
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 4.sp
        )

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xC8140F13))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(28.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visibleTabs.forEachIndexed { idx, tab ->
                val isSelected = tab == selectedTab
                var isTabFocused by remember { mutableStateOf(false) }
                val tabScale by animateFloatAsState(
                    targetValue = if (isTabFocused) 1.03f else 1f,
                    animationSpec = tween(durationMillis = 120)
                )
                val tabBg by animateColorAsState(
                    targetValue = when {
                        isTabFocused -> Color.White
                        isSelected -> Color.White.copy(alpha = 0.16f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(durationMillis = 140)
                )
                val tabFg by animateColorAsState(
                    targetValue = when {
                        isTabFocused -> Color.Black
                        isSelected -> Color.White
                        else -> FreeFlixColors.TextSecondary
                    },
                    animationSpec = tween(durationMillis = 140)
                )
                val interactionSource = remember { MutableInteractionSource() }
                val tabShape = RoundedCornerShape(24.dp)

                CompositionLocalProvider(LocalContentColor provides tabFg) {
                    Row(
                        modifier = Modifier
                            .zIndex(if (isTabFocused) 1f else 0f)
                            .focusProperties { this.canFocus = canFocus }
                            .let { base ->
                                if (idx == selectedIdx && firstTabFocusRequester != null) {
                                    base.focusRequester(firstTabFocusRequester)
                                } else {
                                    base
                                }
                            }
                            .onFocusChanged { isTabFocused = it.isFocused }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onSelectTab(tab) }
                            )
                            .graphicsLayer {
                                scaleX = tabScale
                                scaleY = tabScale
                            }
                            .clip(tabShape)
                            .background(tabBg, tabShape)
                            .padding(horizontal = 15.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tab.label,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected || isTabFocused) FontWeight.Bold else FontWeight.Medium
                        )
                        if (tab == TopTab.SETTINGS && hasAppUpdate) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(FreeFlixColors.VelvetGold)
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
            modifier = Modifier
                .focusProperties { this.canFocus = canFocus }
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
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
        containerColor = Color(0xC8140F13),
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
    hasAppUpdate: Boolean = false,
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
                    Box {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label
                        )
                        if (tab == TopTab.SETTINGS && hasAppUpdate) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(FreeFlixColors.VelvetGold)
                            )
                        }
                    }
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
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onToggleMyList: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(470.dp)
    ) {
        AsyncImage(
            model = item.bestPosterUrl ?: item.bestBackdropUrl,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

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

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, bottom = 20.dp, end = 18.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!item.logo.isNullOrBlank()) {
                AsyncImage(
                    model = item.logo,
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier
                        .height(58.dp)
                        .fillMaxWidth(0.75f)
                )
            } else {
                Text(
                    text = item.name,
                    color = FreeFlixColors.TextPrimary,
                    fontSize = 28.sp,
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
            }

            item.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = desc,
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                FreeFlixButton(
                    onClick = onPlayClick,
                    containerColor = FreeFlixColors.NetflixRed,
                    focusedContainerColor = FreeFlixColors.NetflixRedBright,
                    contentColor = Color.White,
                    focusedContentColor = Color.White,
                    modifier = Modifier.weight(1f)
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
    badgeText: String? = null,
    badgeColor: Color = FreeFlixColors.NetflixRed,
    dimmed: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = tween(durationMillis = 120)
    )
    val contentAlpha = if (dimmed && !isFocused) 0.48f else 1f
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(11.dp)

    Column(
        modifier = modifier
            .zIndex(if (isFocused) 1f else 0f)
            .width(cardWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .onFocusChanged { isFocused = it.isFocused }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = contentAlpha
                }
                .background(FreeFlixColors.CardSurface, shape)
                .border(
                    width = 2.5.dp,
                    color = if (isFocused) Color.White else Color.Transparent,
                    shape = shape
                )
                .clip(shape)
        ) {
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

            if (!badgeText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.92f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .graphicsLayer { alpha = contentAlpha }
        ) {
            Text(
                text = title,
                color = if (isFocused) FreeFlixColors.TextPrimary else FreeFlixColors.TextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = FreeFlixColors.TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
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
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = tween(durationMillis = 120)
    )
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(11.dp)

    Row(
        modifier = modifier.zIndex(if (isFocused) 1f else 0f),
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .onFocusChanged { isFocused = it.isFocused }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .background(FreeFlixColors.CardSurface, shape)
                    .border(
                        width = 2.5.dp,
                        color = if (isFocused) Color.White else Color.Transparent,
                        shape = shape
                    )
                    .clip(shape)
            ) {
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

            Column(modifier = Modifier.padding(horizontal = 2.dp)) {
                Text(
                    text = title,
                    color = if (isFocused) FreeFlixColors.TextPrimary else FreeFlixColors.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = FreeFlixColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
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
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = tween(durationMillis = 120)
    )
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(11.dp)
    val isQueuedNext = remember(item) { WatchedStateHelper.isQueuedNextEpisode(item) }
    val progress = remember(item, isQueuedNext) {
        if (isQueuedNext) 0f
        else {
            val dur = item.state.duration
            if (dur > 0L) (item.state.timeOffset.toFloat() / dur.toFloat()).coerceIn(0.03f, 0.98f)
            else 0.25f
        }
    }
    val episodeBadge = remember(item, isQueuedNext) {
        if (item.type == "series" && item.state.season > 0) {
            if (isQueuedNext) "Suivant · S${item.state.season} · E${item.state.episode}"
            else "S${item.state.season} · E${item.state.episode}"
        } else null
    }

    Column(
        modifier = modifier
            .zIndex(if (isFocused) 1f else 0f)
            .width(cardWidth),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .onFocusChanged { isFocused = it.isFocused }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(FreeFlixColors.CardSurface, shape)
                .border(
                    width = 2.5.dp,
                    color = if (isFocused) Color.White else Color.Transparent,
                    shape = shape
                )
                .clip(shape)
        ) {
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
                        .padding(start = 10.dp, bottom = if (isQueuedNext) 10.dp else 12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isQueuedNext) FreeFlixColors.NetflixRed.copy(alpha = 0.92f)
                            else Color.Black.copy(alpha = 0.7f)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            if (!isQueuedNext) {
                val remainingMs = (item.state.duration - item.state.timeOffset).coerceAtLeast(0L)
                val remainingMin = (remainingMs / 60_000L).toInt()
                if (item.state.duration > 0L && remainingMin >= 1) {
                    Text(
                        text = "${remainingMin} min rest.",
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 8.dp, bottom = 10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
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
            lineHeight = 19.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LandscapeBackdropCard(
    title: String,
    backdropUrl: String?,
    subtitle: String? = null,
    badgeText: String? = null,
    cardWidth: Dp = 248.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = tween(durationMillis = 120)
    )
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .zIndex(if (isFocused) 1f else 0f)
            .width(cardWidth)
            .aspectRatio(16f / 9f)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(FreeFlixColors.CardSurface, shape)
            .border(
                width = 2.5.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = shape
            )
            .clip(shape)
    ) {
        if (!backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.28f),
                            Color.Black.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = FreeFlixColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PlatformHubStrip(
    isCompact: Boolean,
    listState: LazyListState = rememberLazyListState(),
    anchorIndex: Int = 0,
    rowFocusRequester: FocusRequester? = null,
    onPlatformFocused: (Int, StreamingPlatform) -> Unit = { _, _ -> },
    onSelectPlatform: (StreamingPlatform) -> Unit,
    modifier: Modifier = Modifier
) {
    val platforms = StreamingPlatform.entries
    val horizontalPad = if (isCompact) 18.dp else 48.dp
    val tileWidth = if (isCompact) 132.dp else 164.dp
    val tileHeight = if (isCompact) 46.dp else 54.dp

    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 10.dp else 14.dp)
    ) {
        itemsIndexed(platforms, key = { _, p -> "hub_${p.catalogId}" }) { idx, platform ->
            var isFocused by remember { mutableStateOf(false) }
            val scale by animateFloatAsState(
                targetValue = if (isFocused) 1.06f else 1f,
                animationSpec = tween(durationMillis = 120)
            )
            val interactionSource = remember { MutableInteractionSource() }
            val accent = Color(platform.accentHex)
            val shape = RoundedCornerShape(12.dp)
            val itemModifier = Modifier
                .zIndex(if (isFocused) 1f else 0f)
                .width(tileWidth)
                .height(tileHeight)
                .let { base ->
                    if (idx == anchorIndex && rowFocusRequester != null) {
                        base.focusRequester(rowFocusRequester)
                    } else base
                }
                .onFocusChanged { focusState ->
                    isFocused = focusState.isFocused
                    if (focusState.isFocused) {
                        onPlatformFocused(idx, platform)
                    }
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onSelectPlatform(platform) }
                )
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1A1318),
                            accent.copy(alpha = if (isFocused) 0.44f else 0.24f)
                        )
                    ),
                    shape = shape
                )
                .border(
                    width = if (isFocused) 2.5.dp else 1.dp,
                    color = if (isFocused) Color.White else accent.copy(alpha = 0.45f),
                    shape = shape
                )
                .clip(shape)

            Box(
                modifier = itemModifier,
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = platform.displayName,
                    color = Color.White,
                    fontSize = if (isCompact) 13.sp else 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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

@Composable
fun AvailabilityScanPill(
    scan: AvailabilityScanProgress,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xE618181D))
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            color = FreeFlixColors.NetflixRed,
            strokeWidth = 2.dp,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "Filtrage ${scan.filterLabel} · ${scan.checkedCount}/${scan.totalCount}",
            color = FreeFlixColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
