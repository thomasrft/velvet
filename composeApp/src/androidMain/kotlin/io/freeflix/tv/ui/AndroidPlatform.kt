package io.freeflix.tv.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.SubtitleOption
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.ui.PlaybackSession
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.Locale

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

private enum class AndroidPlayerModal {
    NONE,
    SOURCES,
    SUBTITLES,
    AUDIO,
    EPISODES
}

private data class TrackChoice(
    val label: String,
    val group: Tracks.Group?,
    val trackIndex: Int,
    val selected: Boolean
)

@OptIn(UnstableApi::class)
@Composable
actual fun FreeFlixPlayerScreen(
    session: PlaybackSession,
    settings: UserSettings,
    okHttpClient: OkHttpClient,
    isCompact: Boolean,
    onSyncProgress: (ResolvedPlaybackTarget, Long, Long) -> Unit,
    onPlayPreviousEpisode: (ResolvedPlaybackTarget) -> Unit,
    onPlayNextEpisode: (ResolvedPlaybackTarget) -> Unit,
    onPlayEpisode: (ResolvedPlaybackTarget, EpisodeVideo) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val target = session.target
    val options = target.streams.options

    var activeStreamIndex by remember(target.videoId, session.initialStreamIndex) {
        mutableIntStateOf(session.initialStreamIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)))
    }
    val currentStreamOption = options.getOrNull(activeStreamIndex)

    var isBuffering by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(target.resumeOffsetMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var fallbackAttempts by remember(target.videoId) { mutableIntStateOf(0) }

    var osdVisible by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var activeModal by remember { mutableStateOf(AndroidPlayerModal.NONE) }

    val targetLang = settings.preferredLanguage
    val preferTargetAudio = settings.preferredAudioMode == PreferredAudioMode.VF ||
        (target.isOriginalPreferredLanguage && settings.preferredAudioMode != PreferredAudioMode.ORIGINAL_ONLY)
    val shouldAutoSubTarget = settings.autoSubtitlesFrench &&
        settings.preferredAudioMode == PreferredAudioMode.VOSTFR &&
        !preferTargetAudio
    var userOverrodeSubtitles by remember(target.videoId) { mutableStateOf(false) }

    var audioTracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }

    val currentEpisodeIndex = remember(target.episodes, target.videoId) {
        target.episodes.indexOfFirst { it.id == target.videoId }
    }
    val hasEpisodes = target.episodes.isNotEmpty()
    val hasPreviousEpisode = currentEpisodeIndex > 0
    val hasNextEpisode = currentEpisodeIndex >= 0 && currentEpisodeIndex + 1 < target.episodes.size

    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val trackSelector = remember { DefaultTrackSelector(context) }
    val exoPlayer = remember {
        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    DisposableEffect(exoPlayer, context, target.videoId) {
        val lifecycleOwner = context.findLifecycleOwner()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    val pos = runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
                    if (pos > 5_000L) {
                        val dur = runCatching { exoPlayer.duration.coerceAtLeast(0L) }.getOrDefault(0L)
                        onSyncProgress(target, pos, dur)
                    }
                    runCatching {
                        exoPlayer.playWhenReady = false
                        exoPlayer.pause()
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    runCatching {
                        exoPlayer.playWhenReady = false
                        exoPlayer.stop()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
        }
    }

    LaunchedEffect(target.videoId, targetLang, preferTargetAudio, shouldAutoSubTarget) {
        val params = trackSelector.buildUponParameters()
            .setPreferredAudioLanguage(
                if (preferTargetAudio) targetLang.iso639_1 else "en"
            )
            .apply {
                if (shouldAutoSubTarget) {
                    setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    setPreferredTextLanguage(targetLang.iso639_1)
                    setSelectUndeterminedTextLanguage(true)
                } else {
                    setPreferredTextLanguage(null)
                    setSelectUndeterminedTextLanguage(false)
                    if (!userOverrodeSubtitles) {
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    }
                }
            }
            .build()
        trackSelector.parameters = params
    }

    LaunchedEffect(target.videoId, activeStreamIndex) {
        val option = options.getOrNull(activeStreamIndex) ?: return@LaunchedEffect
        val streamUrl = option.stream.url ?: return@LaunchedEffect
        playerError = null
        isBuffering = true

        val headers = option.stream.behaviorHints?.proxyHeaders?.request.orEmpty()
        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient).apply {
            if (headers.isNotEmpty()) {
                setDefaultRequestProperties(headers)
            }
        }
        val firstPreferredSubUrl = target.subtitles
            .firstOrNull { it.isPreferred || targetLang.matchesCode(it.langCode) }
            ?.url
        val subtitleConfigs = target.subtitles.take(12).map { sub ->
            val mime = guessSubtitleMimeType(sub)
            val flags = if (shouldAutoSubTarget && sub.url == firstPreferredSubUrl) {
                C.SELECTION_FLAG_DEFAULT
            } else 0
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setMimeType(mime)
                .setLanguage(
                    sub.langCode.ifBlank {
                        when {
                            sub.isPreferred -> targetLang.iso639_1
                            sub.isFrench -> "fr"
                            else -> "und"
                        }
                    }
                )
                .setLabel("${sub.displayLabel} (${sub.addonName})")
                .setSelectionFlags(flags)
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(streamUrl))
            .setSubtitleConfigurations(subtitleConfigs)
            .build()

        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(mediaItem)
        exoPlayer.setMediaSource(mediaSource)
        if (target.resumeOffsetMs > 5_000L && fallbackAttempts == 0) {
            exoPlayer.seekTo(target.resumeOffsetMs)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && exoPlayer.currentPosition > 5_000L) {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audios = mutableListOf<TrackChoice>()
                val texts = mutableListOf<TrackChoice>()
                var selectedAudioLang: String? = null

                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (i in 0 until group.length) {
                            if (!group.isTrackSupported(i)) continue
                            val fmt = group.getTrackFormat(i)
                            val isSelected = group.isTrackSelected(i)
                            if (isSelected && selectedAudioLang == null) {
                                selectedAudioLang = fmt.language
                            }
                            val lang = fmt.language?.let { formatIsoLang(it) } ?: "Piste ${audios.size + 1}"
                            val extra = listOfNotNull(
                                fmt.label?.takeIf { it.isNotBlank() },
                                fmt.codecs?.uppercase(Locale.ROOT)
                            ).joinToString(" · ")
                            val label = if (extra.isNotBlank()) "$lang ($extra)" else lang
                            audios += TrackChoice(label, group, i, isSelected)
                        }
                    } else if (group.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until group.length) {
                            if (!group.isTrackSupported(i)) continue
                            val fmt = group.getTrackFormat(i)
                            val lang = fmt.language?.let { formatIsoLang(it) } ?: "Sous-titres ${texts.size + 1}"
                            val label = fmt.label?.takeIf { it.isNotBlank() } ?: lang
                            texts += TrackChoice(label, group, i, group.isTrackSelected(i))
                        }
                    }
                }
                audioTracks = audios
                textTracks = texts

                val isTargetAudioSelected = selectedAudioLang != null && targetLang.matchesCode(selectedAudioLang)
                if (!userOverrodeSubtitles &&
                    selectedAudioLang != null &&
                    settings.preferredAudioMode == PreferredAudioMode.VOSTFR
                ) {
                    val shouldDisableText = isTargetAudioSelected || !settings.autoSubtitlesFrench
                    val currentlyDisabled = trackSelector.parameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                    if (shouldDisableText && !currentlyDisabled) {
                        trackSelector.parameters = trackSelector.buildUponParameters()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .setPreferredTextLanguage(null)
                            .build()
                    } else if (!shouldDisableText && currentlyDisabled) {
                        trackSelector.parameters = trackSelector.buildUponParameters()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setPreferredTextLanguage(targetLang.iso639_1)
                            .setSelectUndeterminedTextLanguage(true)
                            .build()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (fallbackAttempts < 2 && activeStreamIndex + 1 < options.size) {
                    fallbackAttempts++
                    activeStreamIndex++
                } else {
                    isBuffering = false
                    playerError = error.localizedMessage ?: "Impossible de lire ce flux Debrid."
                    osdVisible = true
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, target.videoId) {
        var tick = 0
        while (true) {
            delay(1_000L)
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            tick++
            if (tick % 15 == 0 && exoPlayer.isPlaying && currentPosMs > 10_000L) {
                onSyncProgress(target, currentPosMs, durationMs)
            }
        }
    }

    LaunchedEffect(osdVisible, lastInteractionMs, activeModal, isPlaying) {
        if (osdVisible && activeModal == AndroidPlayerModal.NONE && isPlaying) {
            delay(5_000L)
            if (System.currentTimeMillis() - lastInteractionMs >= 4_800L) {
                osdVisible = false
            }
        }
    }

    LaunchedEffect(osdVisible, activeModal) {
        if (!isCompact) {
            if (osdVisible && activeModal == AndroidPlayerModal.NONE) {
                runCatching { playPauseFocusRequester.requestFocus() }
            } else if (!osdVisible) {
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    BackHandler {
        when {
            activeModal != AndroidPlayerModal.NONE -> {
                activeModal = AndroidPlayerModal.NONE
                lastInteractionMs = System.currentTimeMillis()
            }
            osdVisible && isPlaying -> {
                osdVisible = false
            }
            else -> {
                onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                onClose()
            }
        }
    }

    fun pokeOsd() {
        osdVisible = true
        lastInteractionMs = System.currentTimeMillis()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (activeModal == AndroidPlayerModal.NONE) {
                    if (osdVisible && isPlaying) osdVisible = false else pokeOsd()
                }
            }
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val nativeCode = keyEvent.nativeKeyEvent.keyCode

                if (!osdVisible && activeModal == AndroidPlayerModal.NONE) {
                    when (nativeCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER,
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            pokeOsd()
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT,
                        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            pokeOsd()
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
                        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                            exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur))
                            pokeOsd()
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_UP,
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                            pokeOsd()
                            return@onPreviewKeyEvent true
                        }
                    }
                } else {
                    lastInteractionMs = System.currentTimeMillis()
                }
                false
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && playerError == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = FreeFlixColors.NetflixRed)
                    currentStreamOption?.let {
                        Text(
                            text = "Chargement · ${it.displayTitle}",
                            color = Color.White,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }

        val showNextPrompt = hasNextEpisode &&
            durationMs > 60_000L &&
            (durationMs - currentPosMs) in 1L..35_000L &&
            !osdVisible &&
            activeModal == AndroidPlayerModal.NONE

        if (showNextPrompt) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
            ) {
                NextEpisodeButton(onClick = { onPlayNextEpisode(target) })
            }
        }

        AnimatedVisibility(
            visible = osdVisible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val showPauseCast = !isPlaying &&
                !isBuffering &&
                activeModal == AndroidPlayerModal.NONE &&
                playerError == null &&
                (target.cast.isNotEmpty() || target.directors.isNotEmpty())

            AndroidPlayerOsdOverlay(
                title = target.title,
                subtitle = target.subtitle,
                streamBadge = currentStreamOption?.displayTitle,
                isPlaying = isPlaying,
                positionMs = currentPosMs,
                durationMs = durationMs,
                isCompact = isCompact,
                hasEpisodes = hasEpisodes,
                hasPreviousEpisode = hasPreviousEpisode,
                hasNextEpisode = hasNextEpisode,
                showPauseCast = showPauseCast,
                castMembers = target.cast,
                directors = target.directors,
                playPauseFocusRequester = playPauseFocusRequester,
                onBack = {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                    onClose()
                },
                onTogglePlayPause = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    pokeOsd()
                },
                onSeekBy = { deltaMs ->
                    val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                    exoPlayer.seekTo((exoPlayer.currentPosition + deltaMs).coerceIn(0L, maxDur))
                    pokeOsd()
                },
                onOpenSubtitles = {
                    pokeOsd()
                    activeModal = AndroidPlayerModal.SUBTITLES
                },
                onOpenAudio = {
                    pokeOsd()
                    activeModal = AndroidPlayerModal.AUDIO
                },
                onOpenSources = {
                    pokeOsd()
                    activeModal = AndroidPlayerModal.SOURCES
                },
                onOpenEpisodes = {
                    pokeOsd()
                    activeModal = AndroidPlayerModal.EPISODES
                },
                onPreviousEpisode = {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                    onPlayPreviousEpisode(target)
                },
                onNextEpisode = {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                    onPlayNextEpisode(target)
                }
            )
        }

        playerError?.let { err ->
            PlayerErrorPanel(
                message = err,
                onChangeSource = { activeModal = AndroidPlayerModal.SOURCES },
                onBack = onClose
            )
        }

        when (activeModal) {
            AndroidPlayerModal.SOURCES -> {
                SourcePickerOverlay(
                    options = options,
                    isCompact = isCompact,
                    onSelect = { idx ->
                        activeModal = AndroidPlayerModal.NONE
                        fallbackAttempts = 0
                        activeStreamIndex = idx
                    },
                    onDismiss = { activeModal = AndroidPlayerModal.NONE }
                )
            }

            AndroidPlayerModal.SUBTITLES -> {
                TrackModal(
                    title = "Sous-titres",
                    items = listOf("Désactivés") + textTracks.map { it.label },
                    selectedIndex = textTracks.indexOfFirst { it.selected }.let { if (it >= 0) it + 1 else 0 },
                    isCompact = isCompact,
                    onSelect = { index ->
                        userOverrodeSubtitles = true
                        if (index == 0) {
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .build()
                        } else {
                            val choice = textTracks[index - 1]
                            val group = choice.group
                            if (group != null) {
                                trackSelector.parameters = trackSelector.buildUponParameters()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .addOverride(TrackSelectionOverride(group.mediaTrackGroup, choice.trackIndex))
                                    .build()
                            }
                        }
                        activeModal = AndroidPlayerModal.NONE
                        pokeOsd()
                    },
                    onDismiss = { activeModal = AndroidPlayerModal.NONE }
                )
            }

            AndroidPlayerModal.AUDIO -> {
                TrackModal(
                    title = "Piste audio",
                    items = audioTracks.map { it.label }.ifEmpty { listOf("Piste par défaut") },
                    selectedIndex = audioTracks.indexOfFirst { it.selected }.coerceAtLeast(0),
                    isCompact = isCompact,
                    onSelect = { index ->
                        val choice = audioTracks.getOrNull(index)
                        val group = choice?.group
                        if (group != null) {
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                .addOverride(TrackSelectionOverride(group.mediaTrackGroup, choice.trackIndex))
                                .build()
                        }
                        activeModal = AndroidPlayerModal.NONE
                        pokeOsd()
                    },
                    onDismiss = { activeModal = AndroidPlayerModal.NONE }
                )
            }

            AndroidPlayerModal.EPISODES -> {
                EpisodePickerModal(
                    episodes = target.episodes,
                    currentVideoId = target.videoId,
                    currentSeason = target.season,
                    isCompact = isCompact,
                    onSelectEpisode = { episode ->
                        activeModal = AndroidPlayerModal.NONE
                        onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                        onPlayEpisode(target, episode)
                    },
                    onDismiss = { activeModal = AndroidPlayerModal.NONE }
                )
            }

            AndroidPlayerModal.NONE -> Unit
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AndroidPlayerOsdOverlay(
    title: String,
    subtitle: String?,
    streamBadge: String?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isCompact: Boolean,
    hasEpisodes: Boolean,
    hasPreviousEpisode: Boolean,
    hasNextEpisode: Boolean,
    showPauseCast: Boolean,
    castMembers: List<CastMember>,
    directors: List<String>,
    playPauseFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val padH = if (isCompact) 18.dp else 42.dp

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent))
                )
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

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .background(FreeFlixColors.NetflixRed)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(positionMs),
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = formatTime(durationMs),
                        color = FreeFlixColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }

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
                        modifier = Modifier.focusRequester(playPauseFocusRequester)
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
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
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
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                        if (!isCompact) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Sous-titres", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    FreeFlixButton(
                        onClick = onOpenAudio,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp))
                        if (!isCompact) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Audio", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    FreeFlixButton(
                        onClick = onOpenSources,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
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

private fun guessSubtitleMimeType(sub: SubtitleOption): String {
    val lower = sub.url.lowercase(Locale.ROOT)
    return when {
        lower.contains(".vtt") -> MimeTypes.TEXT_VTT
        lower.contains(".ass") || lower.contains(".ssa") -> MimeTypes.TEXT_SSA
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

actual val supportsInlineTrailerAutoplay: Boolean = true

actual fun openExternalTrailer(youtubeId: String): Boolean = false

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
actual fun TrailerBackdropPlayer(
    youtubeIds: List<String>,
    active: Boolean,
    muted: Boolean,
    dwellMs: Long,
    onPlayingChanged: (Boolean) -> Unit,
    onAutoMuted: () -> Unit,
    modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = remember(context) { context.findLifecycleOwner() }
    val latestOnPlayingChanged = rememberUpdatedState(onPlayingChanged)
    val latestOnAutoMuted = rememberUpdatedState(onAutoMuted)
    val latestMuted = rememberUpdatedState(muted)

    var appInForeground by remember(lifecycleOwner) {
        mutableStateOf(
            lifecycleOwner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true
        )
    }
    var currentIndex by remember(youtubeIds) { mutableIntStateOf(0) }
    var dwellElapsed by remember(active, appInForeground, youtubeIds) { mutableStateOf(false) }
    var isPlaying by remember(active, appInForeground, youtubeIds, currentIndex) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                Lifecycle.Event.ON_DESTROY -> {
                    appInForeground = false
                    isPlaying = false
                    latestOnPlayingChanged.value(false)
                }
                Lifecycle.Event.ON_RESUME -> {
                    appInForeground = true
                }
                else -> Unit
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            latestOnPlayingChanged.value(false)
        }
    }

    LaunchedEffect(active, appInForeground, youtubeIds) {
        if (active && appInForeground && youtubeIds.isNotEmpty()) {
            dwellElapsed = false
            delay(dwellMs)
            dwellElapsed = true
        } else {
            dwellElapsed = false
            isPlaying = false
            latestOnPlayingChanged.value(false)
        }
    }

    val currentYoutubeId = youtubeIds.getOrNull(currentIndex)
    val showVideo = active && appInForeground && dwellElapsed && currentYoutubeId != null
    val videoAlpha by animateFloatAsState(
        targetValue = if (showVideo && isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 550)
    )

    Box(modifier = modifier) {
        val activeYtId = currentYoutubeId
        if (showVideo && activeYtId != null) {
            key(activeYtId) {
                val mainHandler = remember { Handler(Looper.getMainLooper()) }
                var webViewRef by remember { mutableStateOf<WebView?>(null) }

                LaunchedEffect(muted, webViewRef) {
                    webViewRef?.evaluateJavascript(
                        "window.setVelvetMuted && window.setVelvetMuted($muted);",
                        null
                    )
                }

                DisposableEffect(webViewRef) {
                    val wv = webViewRef
                    onDispose {
                        latestOnPlayingChanged.value(false)
                        wv?.let(::destroyTrailerWebView)
                    }
                }

                val initialMuteParam = if (latestMuted.value) 1 else 0
                val initialMuteJs = if (latestMuted.value) "true" else "false"
                val html = remember(activeYtId) {
                    """
                    <!DOCTYPE html>
                    <html>
                    <head>
                      <meta name="viewport" content="width=device-width, initial-scale=1.0">
                      <style>
                        html, body {
                          margin: 0; padding: 0; width: 100%; height: 100%;
                          overflow: hidden; background: transparent;
                        }
                        #wrap {
                          position: fixed; inset: 0; width: 100%; height: 100%;
                          overflow: hidden; pointer-events: none;
                        }
                        #ytplayer {
                          width: 100%; height: 100%; border: 0;
                          transform: scale(1.24);
                          transform-origin: center center;
                          pointer-events: none;
                        }
                      </style>
                    </head>
                    <body>
                      <div id="wrap">
                        <iframe id="ytplayer"
                          src="https://www.youtube.com/embed/$activeYtId?autoplay=1&mute=$initialMuteParam&controls=0&rel=0&modestbranding=1&playsinline=1&iv_load_policy=3&disablekb=1&fs=0&loop=1&playlist=$activeYtId&enablejsapi=1&origin=https%3A%2F%2Fio.velvet.tv"
                          referrerpolicy="strict-origin-when-cross-origin"
                          allow="autoplay; encrypted-media"
                          frameborder="0"></iframe>
                      </div>
                      <script>
                        var velvetPlayer = null;
                        var velvetMuted = $initialMuteJs;
                        var velvetStartedPlaying = false;
                        window.setVelvetMuted = function(m) {
                          velvetMuted = !!m;
                          try {
                            if (velvetPlayer) {
                              if (velvetMuted) velvetPlayer.mute();
                              else velvetPlayer.unMute();
                            }
                          } catch (e) {}
                        };
                        window.velvetPause = function() {
                          try { if (velvetPlayer && velvetPlayer.pauseVideo) velvetPlayer.pauseVideo(); } catch (e) {}
                        };
                        window.velvetPlay = function() {
                          try { if (velvetPlayer && velvetPlayer.playVideo) velvetPlayer.playVideo(); } catch (e) {}
                        };
                        window.velvetStop = function() {
                          try {
                            if (velvetPlayer) {
                              if (velvetPlayer.mute) velvetPlayer.mute();
                              if (velvetPlayer.stopVideo) velvetPlayer.stopVideo();
                            }
                          } catch (e) {}
                          try {
                            var wrap = document.getElementById('wrap');
                            if (wrap) wrap.innerHTML = '';
                          } catch (e) {}
                        };
                        function onYouTubeIframeAPIReady() {
                          velvetPlayer = new YT.Player('ytplayer', {
                            events: {
                              onReady: function(ev) {
                                try {
                                  if (velvetMuted) ev.target.mute(); else ev.target.unMute();
                                  ev.target.playVideo();
                                } catch (e) {}
                                setTimeout(function() {
                                  try {
                                    if (!velvetStartedPlaying && velvetPlayer && velvetPlayer.getPlayerState && velvetPlayer.getPlayerState() !== 1) {
                                      velvetMuted = true;
                                      velvetPlayer.mute();
                                      velvetPlayer.playVideo();
                                      VelvetTrailerBridge.onAutoMuted();
                                    }
                                  } catch (e) {}
                                }, 2400);
                              },
                              onStateChange: function(ev) {
                                if (ev.data === 1) {
                                  velvetStartedPlaying = true;
                                  setTimeout(function() {
                                    try { VelvetTrailerBridge.onPlaying(); } catch (e) {}
                                  }, 350);
                                } else if (ev.data === 0) {
                                  try {
                                    ev.target.seekTo(0);
                                    ev.target.playVideo();
                                  } catch (e) {}
                                }
                              },
                              onError: function(ev) {
                                try { VelvetTrailerBridge.onError(ev.data || -1); } catch (e) {}
                              }
                            }
                          });
                        }
                        var tag = document.createElement('script');
                        tag.src = 'https://www.youtube.com/iframe_api';
                        document.head.appendChild(tag);
                      </script>
                    </body>
                    </html>
                    """.trimIndent()
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            isFocusable = false
                            isFocusableInTouchMode = false
                            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            setOnTouchListener { _, _ -> true }
                            setBackgroundColor(android.graphics.Color.TRANSPARENT)
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            alpha = 0f

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true

                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()

                            val bridge = object {
                                @JavascriptInterface
                                fun onPlaying() {
                                    mainHandler.post {
                                        if (appInForeground) {
                                            isPlaying = true
                                            latestOnPlayingChanged.value(true)
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onAutoMuted() {
                                    mainHandler.post {
                                        latestOnAutoMuted.value()
                                    }
                                }

                                @JavascriptInterface
                                fun onError(@Suppress("UNUSED_PARAMETER") code: Int) {
                                    mainHandler.post {
                                        isPlaying = false
                                        latestOnPlayingChanged.value(false)
                                        if (currentIndex + 1 < youtubeIds.size) {
                                            currentIndex++
                                        }
                                    }
                                }
                            }
                            addJavascriptInterface(bridge, "VelvetTrailerBridge")
                            loadDataWithBaseURL("https://io.velvet.tv/", html, "text/html", "UTF-8", null)
                            webViewRef = this
                        }
                    },
                    update = { view ->
                        view.alpha = videoAlpha
                    },
                    onRelease = { view ->
                        destroyTrailerWebView(view)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun destroyTrailerWebView(wv: WebView) {
    runCatching {
        wv.evaluateJavascript("window.velvetStop && window.velvetStop();", null)
        wv.stopLoading()
        wv.loadUrl("about:blank")
        wv.onPause()
        wv.removeJavascriptInterface("VelvetTrailerBridge")
        wv.removeAllViews()
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.destroy()
    }
}

private tailrec fun Context.findLifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.findLifecycleOwner()
    else -> null
}
