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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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

    var swallowBackUp by remember { mutableStateOf(false) }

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
                        when (event.type) {
                            KeyEventType.KeyDown -> {
                                if (isScrubbing) {
                                    swallowBackUp = true
                                    cancelScrub()
                                    true
                                } else {
                                    false
                                }
                            }
                            KeyEventType.KeyUp -> {
                                if (swallowBackUp) {
                                    swallowBackUp = false
                                    true
                                } else {
                                    false
                                }
                            }
                            else -> false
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
