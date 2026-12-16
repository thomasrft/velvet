package io.freeflix.tv.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import io.freeflix.tv.data.api.SkipSegment
import io.freeflix.tv.data.api.SkipSegmentClient
import io.freeflix.tv.data.api.SkipSegmentType
import io.freeflix.tv.data.api.suspendRunCatching
import io.freeflix.tv.data.domain.DisplayFrameRateMatcher
import io.freeflix.tv.data.domain.DisplayModeCandidate
import io.freeflix.tv.data.domain.StreamSelector
import io.freeflix.tv.data.domain.SubtitleTrackCandidate
import io.freeflix.tv.data.domain.SubtitleTrackSelector
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.model.SubtitleOption
import io.freeflix.tv.data.prefs.AutoFrameRateMode
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.SubtitleBackgroundStyle
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.ui.PlaybackSession
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

val LocalIsInPictureInPictureMode = compositionLocalOf { false }
val LocalEnterPictureInPicture = compositionLocalOf<(() -> Unit)?> { null }

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun rememberCsvFilePicker(
    onFileLoaded: (String) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnLoaded by rememberUpdatedState(onFileLoaded)
    val currentOnError by rememberUpdatedState(onError)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            suspendRunCatching {
                withContext(Dispatchers.IO) {
                    val maxCsvBytes = 10 * 1024 * 1024
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buf = ByteArray(maxCsvBytes + 1)
                        var total = 0
                        while (total < buf.size) {
                            val read = stream.read(buf, total, buf.size - total)
                            if (read <= 0) break
                            total += read
                        }
                        if (total > maxCsvBytes) error("Fichier CSV trop volumineux (max 10 Mo).")
                        String(buf, 0, total, Charsets.UTF_8)
                    } ?: error("Impossible de lire le fichier sélectionné.")
                }
            }.onSuccess { text ->
                currentOnLoaded(text)
            }.onFailure { err ->
                currentOnError(err.message ?: "Lecture du fichier CSV impossible.")
            }
        }
    }

    return remember(launcher) {
        {
            try {
                launcher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
            } catch (_: ActivityNotFoundException) {
                currentOnError(
                    "Aucun sélecteur de fichiers disponible sur cet appareil. Sur Google TV, importez le CSV depuis votre Mac ou téléphone avec le profil principal : l'historique est synchronisé automatiquement via Stremio Cloud."
                )
            }
        }
    }
}

private enum class AndroidPlayerModal {
    NONE,
    SOURCES,
    SUBTITLES,
    AUDIO,
    EPISODES
}

private enum class OsdInitialFocus {
    PLAY_PAUSE,
    TIMELINE
}

private data class TrackChoice(
    val label: String,
    val group: Tracks.Group?,
    val trackIndex: Int,
    val selected: Boolean,
    val isEmbedded: Boolean = true,
    val badge: String? = null,
    val languageCode: String? = null
)

private data class GestureFeedback(
    val label: String,
    val fraction: Float? = null,
    val version: Int = 0
)

@OptIn(UnstableApi::class)
private class OffsetTextRenderer(
    private val delegate: TextRenderer,
    private val offsetUsProvider: () -> Long
) : Renderer by delegate {
    override fun enable(
        configuration: RendererConfiguration,
        formats: Array<out Format>,
        stream: SampleStream,
        positionUs: Long,
        joining: Boolean,
        mayRenderStartOfStream: Boolean,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId
    ) {
        val shift = offsetUsProvider()
        delegate.enable(
            configuration,
            formats,
            stream,
            (positionUs - shift).coerceAtLeast(0L),
            joining,
            mayRenderStartOfStream,
            (startPositionUs - shift).coerceAtLeast(0L),
            offsetUs,
            mediaPeriodId
        )
    }

    override fun resetPosition(positionUs: Long) {
        delegate.resetPosition((positionUs - offsetUsProvider()).coerceAtLeast(0L))
    }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        delegate.render((positionUs - offsetUsProvider()).coerceAtLeast(0L), elapsedRealtimeUs)
    }
}

@OptIn(UnstableApi::class)
private fun applySubtitleStyle(subtitleView: SubtitleView?, config: SubtitleStyleConfig) {
    val view = subtitleView ?: return
    view.setApplyEmbeddedStyles(false)
    view.setApplyEmbeddedFontSizes(false)
    view.setFractionalTextSize(config.size.fraction)
    view.setBottomPaddingFraction(config.position.bottomPaddingFraction)

    val typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val bgColor: Int
    val edgeType: Int
    val edgeColor: Int
    when (config.background) {
        SubtitleBackgroundStyle.SHADOW -> {
            bgColor = android.graphics.Color.TRANSPARENT
            edgeType = CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            edgeColor = 0xE6000000.toInt()
        }
        SubtitleBackgroundStyle.OUTLINE -> {
            bgColor = android.graphics.Color.TRANSPARENT
            edgeType = CaptionStyleCompat.EDGE_TYPE_OUTLINE
            edgeColor = 0xFF000000.toInt()
        }
        SubtitleBackgroundStyle.SEMI_BOX -> {
            bgColor = 0xA6000000.toInt()
            edgeType = CaptionStyleCompat.EDGE_TYPE_NONE
            edgeColor = android.graphics.Color.TRANSPARENT
        }
        SubtitleBackgroundStyle.SOLID_BOX -> {
            bgColor = 0xE6000000.toInt()
            edgeType = CaptionStyleCompat.EDGE_TYPE_NONE
            edgeColor = android.graphics.Color.TRANSPARENT
        }
    }
    view.setStyle(
        CaptionStyleCompat(
            config.color.argb,
            bgColor,
            android.graphics.Color.TRANSPARENT,
            edgeType,
            edgeColor,
            typeface
        )
    )
}

@OptIn(UnstableApi::class)
@Composable
actual fun FreeFlixPlayerScreen(
    session: PlaybackSession,
    settings: UserSettings,
    okHttpClient: OkHttpClient,
    isCompact: Boolean,
    watchedVideoIds: Set<String>,
    seriesTrackPref: SeriesTrackPreference?,
    onSyncProgress: (ResolvedPlaybackTarget, Long, Long) -> Unit,
    onPlayPreviousEpisode: (ResolvedPlaybackTarget, String?) -> Unit,
    onPlayNextEpisode: (ResolvedPlaybackTarget, String?) -> Unit,
    onPlayEpisode: (ResolvedPlaybackTarget, EpisodeVideo, String?) -> Unit,
    onPrefetchNextEpisode: (ResolvedPlaybackTarget, String?) -> Unit,
    onUpdateSubtitleStyle: (SubtitleStyleConfig) -> Unit,
    onUpdateSeriesTrackPref: (String, (SeriesTrackPreference) -> SeriesTrackPreference) -> Unit,
    onToggleNightMode: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val isInPip = LocalIsInPictureInPictureMode.current
    val enterPip = LocalEnterPictureInPicture.current
    val target = session.target
    val options = target.streams.options

    var activeStreamIndex by remember(target.videoId, session.initialStreamIndex) {
        mutableIntStateOf(session.initialStreamIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)))
    }
    val currentStreamOption = options.getOrNull(activeStreamIndex)

    var isBuffering by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(false) }
    var playbackEnded by remember(target.videoId) { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(target.resumeOffsetMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var fallbackAttempts by remember(target.videoId) { mutableIntStateOf(0) }
    var hasPrefetchedNext by remember(target.videoId) { mutableStateOf(false) }
    var autoNextCancelled by remember(target.videoId) { mutableStateOf(false) }
    var countdownSeconds by remember(target.videoId) { mutableStateOf<Int?>(null) }
    var videoFrameRateHz by remember(target.videoId) { mutableFloatStateOf(0f) }
    var dismissedSegments by remember(target.videoId) { mutableStateOf<Set<SkipSegment>>(emptySet()) }
    val nextLaunchFocusRequester = remember { FocusRequester() }
    val skipFocusRequester = remember { FocusRequester() }

    var osdVisible by remember { mutableStateOf(true) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var activeModal by remember { mutableStateOf(AndroidPlayerModal.NONE) }

    var isTouchLocked by remember { mutableStateOf(false) }
    var showUnlockControl by remember { mutableStateOf(false) }
    var gestureFeedback by remember { mutableStateOf<GestureFeedback?>(null) }
    var gestureVersion by remember { mutableIntStateOf(0) }
    var playerWidthPx by remember { mutableIntStateOf(0) }
    var playerHeightPx by remember { mutableIntStateOf(0) }

    val latestTrackPref by rememberUpdatedState(seriesTrackPref)
    val initialSeriesOffsetMs = seriesTrackPref?.subtitleOffsetMs ?: 0L
    var pendingSeekPosMs by remember(target.videoId) { mutableLongStateOf(target.resumeOffsetMs) }
    var userOverrodeSubtitles by remember(target.videoId) {
        mutableStateOf(seriesTrackPref?.subtitlesDisabled != null)
    }
    var autoSelectedSubScore by remember(target.videoId, activeStreamIndex) { mutableIntStateOf(Int.MIN_VALUE) }
    var appliedSavedAudioOverride by remember(target.videoId, activeStreamIndex) { mutableStateOf(false) }
    var subtitleOffsetMs by remember(target.videoId) { mutableLongStateOf(initialSeriesOffsetMs) }
    val subtitleOffsetMsRef = remember { AtomicLong(initialSeriesOffsetMs) }

    var audioTracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val timelineFocusRequester = remember { FocusRequester() }
    val subtitlesBtnFocusRequester = remember { FocusRequester() }
    val audioBtnFocusRequester = remember { FocusRequester() }
    val sourcesBtnFocusRequester = remember { FocusRequester() }
    val episodesBtnFocusRequester = remember { FocusRequester() }
    var isTimelineScrubbing by remember { mutableStateOf(false) }
    var osdInitialFocus by remember { mutableStateOf(OsdInitialFocus.PLAY_PAUSE) }
    var lastModalOpened by remember { mutableStateOf(AndroidPlayerModal.NONE) }
    var lastModalDismissedAtMs by remember { mutableLongStateOf(0L) }
    var swallowNextCenterKeyUp by remember { mutableStateOf(false) }
    var swallowNextBackKeyUp by remember { mutableStateOf(false) }

    val nextReleasedEpisode = remember(target.episodes, target.videoId) {
        WatchedStateHelper.findNextReleasedEpisode(target.episodes, target.videoId)
    }
    val currentEpisodeIndex = remember(target.episodes, target.videoId) {
        target.episodes.indexOfFirst { it.id == target.videoId }
    }
    val hasEpisodes = target.episodes.isNotEmpty()
    val hasPreviousEpisode = currentEpisodeIndex > 0
    val hasNextEpisode = nextReleasedEpisode != null
    val currentBingeGroup = currentStreamOption?.stream?.behaviorHints?.bingeGroup

    DisposableEffect(isCompact) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insetsController = if (isCompact && window != null) {
            WindowCompat.getInsetsController(window, window.decorView)?.apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        } else null
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            if (window != null) {
                val lp = window.attributes
                var changed = false
                if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    changed = true
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && lp.preferredDisplayModeId != 0) {
                    lp.preferredDisplayModeId = 0
                    changed = true
                }
                if (changed) {
                    window.attributes = lp
                }
            }
        }
    }

    val trackSelector = remember { DefaultTrackSelector(context) }
    val exoPlayer = remember {
        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildTextRenderers(
                ctx: Context,
                output: TextOutput,
                outputLooper: Looper,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>
            ) {
                out.add(
                    OffsetTextRenderer(
                        delegate = TextRenderer(output, outputLooper),
                        offsetUsProvider = { subtitleOffsetMsRef.get() * 1_000L }
                    )
                )
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            setEnableDecoderFallback(true)
        }
        ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }
    var audioSessionId by remember(exoPlayer) { mutableIntStateOf(exoPlayer.audioSessionId) }

    LaunchedEffect(exoPlayer, settings.autoFrameRateMode) {
        exoPlayer.videoChangeFrameRateStrategy = when (settings.autoFrameRateMode) {
            AutoFrameRateMode.SEAMLESS,
            AutoFrameRateMode.STRICT_TV -> C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS
            AutoFrameRateMode.OFF -> C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
        }
    }

    LaunchedEffect(settings.autoFrameRateMode, videoFrameRateHz, isInPip) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || activity == null || isInPip) return@LaunchedEffect
        val window = activity.window ?: return@LaunchedEffect
        if (settings.autoFrameRateMode != AutoFrameRateMode.STRICT_TV || videoFrameRateHz <= 0f) {
            val lp = window.attributes
            if (lp.preferredDisplayModeId != 0) {
                lp.preferredDisplayModeId = 0
                window.attributes = lp
            }
            return@LaunchedEffect
        }
        @Suppress("DEPRECATION")
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            window.windowManager?.defaultDisplay
        } ?: return@LaunchedEffect
        val currentMode = display.mode ?: return@LaunchedEffect
        val supported = display.supportedModes.map { mode ->
            DisplayModeCandidate(
                modeId = mode.modeId,
                physicalWidth = mode.physicalWidth,
                physicalHeight = mode.physicalHeight,
                refreshRateHz = mode.refreshRate
            )
        }
        val bestModeId = DisplayFrameRateMatcher.pickBestDisplayModeId(
            videoFrameRateHz = videoFrameRateHz,
            currentMode = DisplayModeCandidate(
                modeId = currentMode.modeId,
                physicalWidth = currentMode.physicalWidth,
                physicalHeight = currentMode.physicalHeight,
                refreshRateHz = currentMode.refreshRate
            ),
            supportedModes = supported
        )
        if (bestModeId != null) {
            val lp = window.attributes
            if (lp.preferredDisplayModeId != bestModeId) {
                lp.preferredDisplayModeId = bestModeId
                window.attributes = lp
            }
        }
    }

    DisposableEffect(settings.nightModeEnabled, audioSessionId) {
        var activeEffect: AudioEffect? = null
        if (settings.nightModeEnabled &&
            audioSessionId != C.AUDIO_SESSION_ID_UNSET &&
            audioSessionId != 0
        ) {
            activeEffect = runCatching<AudioEffect?> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val config = DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2,
                        false,
                        0,
                        true,
                        1,
                        false,
                        0,
                        true
                    ).build()
                    DynamicsProcessing(0, audioSessionId, config).apply {
                        val mbc = DynamicsProcessing.Mbc(true, true, 1)
                        mbc.setBand(
                            0,
                            DynamicsProcessing.MbcBand(
                                true,
                                20_000f,
                                8f,
                                120f,
                                4.0f,
                                -18f,
                                4f,
                                -60f,
                                1f,
                                6f,
                                2f
                            )
                        )
                        setMbcAllChannelsTo(mbc)
                        setLimiterAllChannelsTo(
                            DynamicsProcessing.Limiter(
                                true,
                                true,
                                0,
                                2f,
                                60f,
                                8f,
                                -3f,
                                0f
                            )
                        )
                        enabled = true
                    }
                } else {
                    null
                }
            }.getOrNull() ?: runCatching {
                LoudnessEnhancer(audioSessionId).apply {
                    setTargetGain(650)
                    enabled = true
                }
            }.getOrNull()
        }
        onDispose {
            runCatching {
                activeEffect?.enabled = false
                activeEffect?.release()
            }
        }
    }

    DisposableEffect(exoPlayer, context, target.videoId) {
        val lifecycleOwner = context.findLifecycleOwner()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    val pos = runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
                    if (pos > 5_000L) {
                        val dur = runCatching { exoPlayer.duration.coerceAtLeast(0L) }.getOrDefault(0L)
                        onSyncProgress(target, pos, dur)
                    }
                    val currentlyInPip = activity?.isInPictureInPictureMode == true
                    if (!currentlyInPip) {
                        runCatching {
                            exoPlayer.playWhenReady = false
                            exoPlayer.pause()
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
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

    LaunchedEffect(target.videoId, activeStreamIndex) {
        val targetLang = settings.preferredLanguage
        val pref = latestTrackPref
        val resolvedAudioSub = SubtitleTrackSelector.resolveAudioSubtitlePrefs(
            preferredAudioMode = settings.preferredAudioMode,
            autoSubtitlesEnabled = settings.autoSubtitlesFrench,
            isOriginalPreferredLanguage = target.isOriginalPreferredLanguage,
            preferredLanguage = targetLang,
            seriesTrackPref = pref
        )
        val prefAudio = resolvedAudioSub.savedAudioLang
        val effectivePreferTarget = resolvedAudioSub.preferTargetAudio
        val effectiveAutoSubTarget = resolvedAudioSub.shouldAutoSubPreferred

        val prefSubDisabled = pref?.subtitlesDisabled
        val prefSubLang = pref?.subtitleLanguage?.trim()?.takeIf { it.isNotEmpty() }

        val params = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .setPreferredAudioLanguage(
                prefAudio ?: if (effectivePreferTarget) targetLang.iso639_1 else "en"
            )
            .apply {
                when {
                    prefSubDisabled == true -> {
                        userOverrodeSubtitles = true
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    }
                    prefSubLang != null -> {
                        userOverrodeSubtitles = true
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        setPreferredTextLanguage(prefSubLang)
                        setSelectUndeterminedTextLanguage(true)
                    }
                    effectiveAutoSubTarget -> {
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        setPreferredTextLanguage(targetLang.iso639_1)
                        setSelectUndeterminedTextLanguage(true)
                    }
                    else -> {
                        setPreferredTextLanguage(null)
                        setSelectUndeterminedTextLanguage(false)
                        if (!userOverrodeSubtitles) {
                            setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        }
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
        autoSelectedSubScore = Int.MIN_VALUE
        subtitleOffsetMsRef.set(subtitleOffsetMs)

        val headers = option.stream.behaviorHints?.proxyHeaders?.request.orEmpty()
        val dataSourceFactory = OkHttpDataSource.Factory(okHttpClient).apply {
            if (headers.isNotEmpty()) {
                setDefaultRequestProperties(headers)
            }
        }
        val subtitleConfigs = target.subtitles.take(16).mapIndexed { idx, sub ->
            val mime = guessSubtitleMimeType(sub)
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                .setId("ext:$idx")
                .setMimeType(mime)
                .setLanguage(
                    sub.langCode.ifBlank {
                        when {
                            sub.isPreferred -> settings.preferredLanguage.iso639_1
                            sub.isFrench -> "fr"
                            else -> "und"
                        }
                    }
                )
                .setLabel("${sub.displayLabel} · ${sub.addonName}")
                .setSelectionFlags(0)
                .build()
        }

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(streamUrl))
            .setSubtitleConfigurations(subtitleConfigs)
            .build()

        val mediaSource = DefaultMediaSourceFactory(dataSourceFactory).createMediaSource(mediaItem)
        exoPlayer.setMediaSource(mediaSource)
        if (pendingSeekPosMs > 5_000L) {
            exoPlayer.seekTo(pendingSeekPosMs)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                playbackEnded = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
                if (playbackState == Player.STATE_ENDED && durationMs > 0L) {
                    onSyncProgress(target, durationMs, durationMs)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && exoPlayer.currentPosition > 5_000L) {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                }
            }

            override fun onAudioSessionIdChanged(id: Int) {
                audioSessionId = id
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                val fps = exoPlayer.videoFormat?.frameRate ?: 0f
                if (fps > 0f && fps.isFinite()) {
                    videoFrameRateHz = fps
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val fps = exoPlayer.videoFormat?.frameRate ?: 0f
                if (fps > 0f && fps.isFinite()) {
                    videoFrameRateHz = fps
                }
                val audios = mutableListOf<TrackChoice>()
                data class RawTextEntry(
                    val originalIndex: Int,
                    val rawLabel: String,
                    val badge: String,
                    val isEmbedded: Boolean,
                    val isFrench: Boolean,
                    val isForced: Boolean,
                    val isDefault: Boolean,
                    val isSdh: Boolean,
                    val language: String?,
                    val mimeType: String?,
                    val group: Tracks.Group,
                    val trackIndex: Int,
                    val selected: Boolean
                )
                val rawTexts = mutableListOf<RawTextEntry>()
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
                            audios += TrackChoice(label, group, i, isSelected, languageCode = fmt.language)
                        }
                    } else if (group.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until group.length) {
                            if (!group.isTrackSupported(i)) continue
                            val fmt = group.getTrackFormat(i)
                            val isExternal = fmt.id?.startsWith("ext:") == true
                            val isEmbedded = !isExternal
                            val isForced = SubtitleTrackSelector.isForcedSubtitle(
                                isForcedFlag = (fmt.selectionFlags and C.SELECTION_FLAG_FORCED) != 0,
                                label = fmt.label
                            )
                            val targetLang = settings.preferredLanguage
                            val isSdh = SubtitleTrackSelector.isSdhSubtitle(fmt.label)
                            val isDefault = (fmt.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0
                            val isBitmap = !SubtitleTrackSelector.isTextBasedSubtitle(fmt.sampleMimeType)
                            val isFr = SubtitleTrackSelector.isLanguageMatch(fmt.language, fmt.label, targetLang)

                            val cleanLabel = if (isExternal) {
                                fmt.label?.takeIf { it.isNotBlank() }
                                    ?: "${fmt.language?.let { formatIsoLang(it) } ?: "Sous-titres"} · Externe"
                            } else {
                                val lang = fmt.language?.let { formatIsoLang(it) }
                                    ?: fmt.label?.takeIf { it.isNotBlank() }
                                    ?: "Sous-titres"
                                val descriptors = buildList {
                                    if (isForced) add("Forcé")
                                    if (isSdh) add("SDH")
                                    if (isBitmap) add("PGS")
                                }
                                val suffix = if (descriptors.isEmpty()) {
                                    "Intégré"
                                } else {
                                    "Intégré · ${descriptors.joinToString(", ")}"
                                }
                                "$lang · $suffix"
                            }

                            val badge = when {
                                isExternal -> "EXTERNE"
                                isForced -> "FORÇÉ"
                                isBitmap -> "PGS"
                                else -> "INTÉGRÉ"
                            }

                            rawTexts += RawTextEntry(
                                originalIndex = rawTexts.size,
                                rawLabel = cleanLabel,
                                badge = badge,
                                isEmbedded = isEmbedded,
                                isFrench = isFr,
                                isForced = isForced,
                                isDefault = isDefault,
                                isSdh = isSdh,
                                language = fmt.language,
                                mimeType = fmt.sampleMimeType,
                                group = group,
                                trackIndex = i,
                                selected = group.isTrackSelected(i)
                            )
                        }
                    }
                }

                val sortedEntries = rawTexts.sortedWith(
                    compareByDescending<RawTextEntry> { it.isFrench }
                        .thenByDescending { it.isEmbedded }
                        .thenBy { it.originalIndex }
                )
                val disambiguated = SubtitleTrackSelector.disambiguateLabels(sortedEntries.map { it.rawLabel })
                val sortedTracks = sortedEntries.mapIndexed { idx, entry ->
                        TrackChoice(
                            label = disambiguated[idx],
                            group = entry.group,
                            trackIndex = entry.trackIndex,
                            selected = entry.selected,
                            isEmbedded = entry.isEmbedded,
                            badge = entry.badge,
                            languageCode = entry.language
                        )
                }

                audioTracks = audios
                textTracks = sortedTracks

                val targetLang = settings.preferredLanguage
                val savedPref = latestTrackPref
                val savedLabel = savedPref?.audioTrackLabel?.trim()?.takeIf { it.isNotEmpty() }
                val savedLang = savedPref?.audioLanguage?.trim()?.takeIf { it.isNotEmpty() }
                if (!appliedSavedAudioOverride && audios.isNotEmpty() && (savedLabel != null || savedLang != null)) {
                    appliedSavedAudioOverride = true
                    val savedIsTarget = SubtitleTrackSelector.isLanguageMatch(savedLang, savedLabel, targetLang)
                    val matched = audios.firstOrNull { a ->
                        savedLabel != null && a.label.equals(savedLabel, ignoreCase = true)
                    } ?: audios.firstOrNull { a ->
                        if (savedIsTarget) SubtitleTrackSelector.isLanguageMatch(a.languageCode, a.label, targetLang)
                        else savedLang != null && a.languageCode?.equals(savedLang, ignoreCase = true) == true
                    }
                    if (matched != null && !matched.selected && matched.group != null) {
                        trackSelector.parameters = trackSelector.buildUponParameters()
                            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                            .addOverride(TrackSelectionOverride(matched.group.mediaTrackGroup, matched.trackIndex))
                            .build()
                        return
                    }
                }

                val normalizedAudioLang = selectedAudioLang?.trim()?.lowercase(Locale.ROOT)
                val isTargetAudioSelected = SubtitleTrackSelector.isLanguageMatch(normalizedAudioLang, null, targetLang)
                val effectivePreferTarget = SubtitleTrackSelector.resolveAudioSubtitlePrefs(
                    preferredAudioMode = settings.preferredAudioMode,
                    autoSubtitlesEnabled = settings.autoSubtitlesFrench,
                    isOriginalPreferredLanguage = target.isOriginalPreferredLanguage,
                    preferredLanguage = targetLang,
                    seriesTrackPref = savedPref
                ).preferTargetAudio
                if (!userOverrodeSubtitles &&
                    normalizedAudioLang != null &&
                    !effectivePreferTarget
                ) {
                    val shouldDisableText = isTargetAudioSelected ||
                        !settings.autoSubtitlesFrench ||
                        settings.preferredAudioMode == PreferredAudioMode.ORIGINAL_ONLY
                    val currentlyDisabled = trackSelector.parameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                    if (shouldDisableText) {
                        if (!currentlyDisabled) {
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .setPreferredTextLanguage(null)
                                .build()
                        }
                    } else {
                        val candidates = sortedEntries.mapIndexed { idx, entry ->
                            SubtitleTrackCandidate(
                                index = idx,
                                language = entry.language,
                                label = entry.rawLabel,
                                mimeType = entry.mimeType,
                                isEmbedded = entry.isEmbedded,
                                isForced = entry.isForced,
                                isDefault = entry.isDefault,
                                isSdh = entry.isSdh
                            )
                        }
                        val best = SubtitleTrackSelector.pickBestTrack(candidates, targetLang)
                        if (best != null && best.second > autoSelectedSubScore) {
                            autoSelectedSubScore = best.second
                            val chosen = sortedTracks[best.first]
                            val builder = trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setPreferredTextLanguage(targetLang.iso639_1)
                                .setSelectUndeterminedTextLanguage(true)
                            if (!chosen.selected && chosen.group != null) {
                                builder
                                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                    .addOverride(TrackSelectionOverride(chosen.group.mediaTrackGroup, chosen.trackIndex))
                            }
                            trackSelector.parameters = builder.build()
                        } else if (currentlyDisabled) {
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setPreferredTextLanguage(targetLang.iso639_1)
                                .setSelectUndeterminedTextLanguage(true)
                                .build()
                        }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (fallbackAttempts < 2 && activeStreamIndex + 1 < options.size) {
                    pendingSeekPosMs = maxOf(exoPlayer.currentPosition, pendingSeekPosMs)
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
            if (exoPlayer.currentPosition > 5_000L) {
                onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
            }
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
            if (!hasPrefetchedNext &&
                nextReleasedEpisode != null &&
                durationMs > 90_000L &&
                (durationMs - currentPosMs) in 1L..90_000L
            ) {
                hasPrefetchedNext = true
                onPrefetchNextEpisode(target, currentBingeGroup)
            }
        }
    }

    val shouldRunCountdown = nextReleasedEpisode != null &&
        !autoNextCancelled &&
        activeModal == AndroidPlayerModal.NONE &&
        playerError == null &&
        (playbackEnded || (durationMs > 60_000L && isPlaying && (durationMs - currentPosMs) in 1L..15_000L))

    val showPreviewPrompt = nextReleasedEpisode != null &&
        !autoNextCancelled &&
        !shouldRunCountdown &&
        durationMs > 60_000L &&
        (durationMs - currentPosMs) in 15_001L..35_000L &&
        !osdVisible &&
        activeModal == AndroidPlayerModal.NONE &&
        playerError == null

    LaunchedEffect(shouldRunCountdown, target.videoId) {
        if (!shouldRunCountdown) {
            countdownSeconds = null
            return@LaunchedEffect
        }
        osdVisible = false
        for (sec in 10 downTo 1) {
            countdownSeconds = sec
            delay(1_000L)
        }
        countdownSeconds = 0
        val finalPos = durationMs.takeIf { it > 0L } ?: exoPlayer.currentPosition
        onSyncProgress(target, finalPos, durationMs)
        onPlayNextEpisode(target, currentBingeGroup)
    }

    val activeSkipSegment = if (!isInPip &&
        !isTouchLocked &&
        activeModal == AndroidPlayerModal.NONE &&
        playerError == null &&
        !shouldRunCountdown
    ) {
        SkipSegmentClient.activeSegmentAt(
            segments = target.skipSegments,
            positionMs = currentPosMs,
            durationMs = durationMs,
            dismissed = dismissedSegments
        )
    } else null

    LaunchedEffect(shouldRunCountdown, showPreviewPrompt, activeSkipSegment, isCompact, isInPip) {
        if (!isCompact && !isInPip) {
            if (shouldRunCountdown || showPreviewPrompt) {
                withFrameNanos {}
                runCatching { nextLaunchFocusRequester.requestFocus() }
            } else if (activeSkipSegment != null && !osdVisible) {
                withFrameNanos {}
                runCatching { skipFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(gestureVersion) {
        if (gestureFeedback != null) {
            delay(900L)
            gestureFeedback = null
        }
    }

    LaunchedEffect(isTouchLocked, showUnlockControl) {
        if (isTouchLocked && showUnlockControl) {
            delay(3_500L)
            showUnlockControl = false
        }
    }

    LaunchedEffect(osdVisible, lastInteractionMs, activeModal, isPlaying, isTimelineScrubbing) {
        if (osdVisible && activeModal == AndroidPlayerModal.NONE && isPlaying && !isTimelineScrubbing) {
            delay(5_000L)
            if (System.currentTimeMillis() - lastInteractionMs >= 4_800L) {
                osdVisible = false
            }
        }
    }

    LaunchedEffect(osdVisible, activeModal, osdInitialFocus) {
        if (!isCompact) {
            if (osdVisible && activeModal == AndroidPlayerModal.NONE) {
                withFrameNanos { }
                val returnRequester = when (lastModalOpened) {
                    AndroidPlayerModal.SUBTITLES -> subtitlesBtnFocusRequester
                    AndroidPlayerModal.AUDIO -> audioBtnFocusRequester
                    AndroidPlayerModal.SOURCES -> sourcesBtnFocusRequester
                    AndroidPlayerModal.EPISODES -> episodesBtnFocusRequester
                    AndroidPlayerModal.NONE -> null
                }
                if (returnRequester != null) {
                    lastModalOpened = AndroidPlayerModal.NONE
                    val restored = runCatching { returnRequester.requestFocus() }.isSuccess
                    if (!restored) {
                        runCatching { playPauseFocusRequester.requestFocus() }
                    }
                } else {
                    val targetRequester = if (osdInitialFocus == OsdInitialFocus.TIMELINE && durationMs > 0L) {
                        timelineFocusRequester
                    } else {
                        playPauseFocusRequester
                    }
                    val granted = runCatching { targetRequester.requestFocus() }.isSuccess
                    if (!granted && targetRequester != playPauseFocusRequester) {
                        runCatching { playPauseFocusRequester.requestFocus() }
                    }
                }
            } else if (!osdVisible && activeModal == AndroidPlayerModal.NONE) {
                osdInitialFocus = OsdInitialFocus.PLAY_PAUSE
                runCatching { rootFocusRequester.requestFocus() }
            } else {
                osdInitialFocus = OsdInitialFocus.PLAY_PAUSE
            }
        }
    }

    fun dismissModal() {
        lastModalDismissedAtMs = System.currentTimeMillis()
        activeModal = AndroidPlayerModal.NONE
        lastInteractionMs = System.currentTimeMillis()
    }

    BackHandler {
        if (System.currentTimeMillis() - lastModalDismissedAtMs < 250L) {
            return@BackHandler
        }
        when {
            activeModal != AndroidPlayerModal.NONE -> {
                dismissModal()
            }
            isTouchLocked -> {
                showUnlockControl = true
            }
            shouldRunCountdown -> {
                autoNextCancelled = true
                countdownSeconds = null
            }
            activeSkipSegment != null && !osdVisible -> {
                dismissedSegments = dismissedSegments + activeSkipSegment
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

    fun seekToPosition(targetMs: Long) {
        val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val clamped = targetMs.coerceIn(0L, maxDur)
        exoPlayer.seekTo(clamped)
        currentPosMs = clamped
        pokeOsd()
    }

    fun showGestureFeedback(label: String, fraction: Float? = null) {
        gestureVersion++
        gestureFeedback = GestureFeedback(label = label, fraction = fraction, version = gestureVersion)
    }

    var brightnessDragValue by remember { mutableFloatStateOf(-1f) }
    var volumeDragFraction by remember { mutableFloatStateOf(-1f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                playerWidthPx = it.width
                playerHeightPx = it.height
            }
            .onPreviewKeyEvent { keyEvent ->
                val nativeCode = keyEvent.nativeKeyEvent.keyCode

                if (activeModal != AndroidPlayerModal.NONE) {
                    val isBackKey = nativeCode == AndroidKeyEvent.KEYCODE_BACK ||
                        nativeCode == AndroidKeyEvent.KEYCODE_ESCAPE ||
                        nativeCode == AndroidKeyEvent.KEYCODE_BUTTON_B
                    if (isBackKey) {
                        when (keyEvent.type) {
                            KeyEventType.KeyDown -> {
                                swallowNextBackKeyUp = true
                                dismissModal()
                                return@onPreviewKeyEvent true
                            }
                            KeyEventType.KeyUp -> {
                                if (swallowNextBackKeyUp) {
                                    swallowNextBackKeyUp = false
                                    return@onPreviewKeyEvent true
                                }
                            }
                            else -> Unit
                        }
                    }
                    return@onPreviewKeyEvent false
                }

                when (nativeCode) {
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            pokeOsd()
                            swallowNextCenterKeyUp = true
                        } else if (keyEvent.type == KeyEventType.KeyUp && swallowNextCenterKeyUp) {
                            swallowNextCenterKeyUp = false
                        }
                        return@onPreviewKeyEvent true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            exoPlayer.play()
                            pokeOsd()
                        }
                        return@onPreviewKeyEvent true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            exoPlayer.pause()
                            pokeOsd()
                        }
                        return@onPreviewKeyEvent true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                    AndroidKeyEvent.KEYCODE_ENTER,
                    AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
                    AndroidKeyEvent.KEYCODE_SPACE -> {
                        if (keyEvent.type == KeyEventType.KeyUp && swallowNextCenterKeyUp) {
                            swallowNextCenterKeyUp = false
                            return@onPreviewKeyEvent true
                        }
                    }
                }

                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                if (!osdVisible) {
                    val hasFocusedPrompt = activeSkipSegment != null ||
                        countdownSeconds != null ||
                        showPreviewPrompt
                    when (nativeCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER,
                        AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
                        AndroidKeyEvent.KEYCODE_SPACE -> {
                            if (hasFocusedPrompt) return@onPreviewKeyEvent false
                            osdInitialFocus = OsdInitialFocus.PLAY_PAUSE
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            pokeOsd()
                            swallowNextCenterKeyUp = true
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (hasFocusedPrompt) return@onPreviewKeyEvent false
                            osdInitialFocus = OsdInitialFocus.TIMELINE
                            seekToPosition((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                            osdInitialFocus = OsdInitialFocus.TIMELINE
                            seekToPosition((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (hasFocusedPrompt) return@onPreviewKeyEvent false
                            osdInitialFocus = OsdInitialFocus.TIMELINE
                            seekToPosition(exoPlayer.currentPosition + 10_000L)
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            osdInitialFocus = OsdInitialFocus.TIMELINE
                            seekToPosition(exoPlayer.currentPosition + 10_000L)
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_UP,
                        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                            osdInitialFocus = OsdInitialFocus.PLAY_PAUSE
                            pokeOsd()
                            return@onPreviewKeyEvent true
                        }
                    }
                } else {
                    lastInteractionMs = System.currentTimeMillis()
                }
                false
            }
            .focusRequester(rootFocusRequester)
            .focusable()
            .let { base ->
                if (!isCompact) {
                    base.pointerInput(activeModal, osdVisible, isPlaying) {
                        detectTapGestures(
                            onTap = {
                                if (activeModal == AndroidPlayerModal.NONE) {
                                    if (osdVisible && isPlaying) osdVisible = false else pokeOsd()
                                }
                            }
                        )
                    }
                } else if (!isInPip && activeModal == AndroidPlayerModal.NONE) {
                    base
                        .pointerInput(isTouchLocked, isPlaying, osdVisible, playerWidthPx) {
                            detectTapGestures(
                                onTap = {
                                    if (isTouchLocked) {
                                        showUnlockControl = !showUnlockControl
                                    } else if (osdVisible && isPlaying) {
                                        osdVisible = false
                                    } else {
                                        pokeOsd()
                                    }
                                },
                                onDoubleTap = { offset ->
                                    if (isTouchLocked) return@detectTapGestures
                                    val width = playerWidthPx.toFloat().coerceAtLeast(1f)
                                    val xRatio = offset.x / width
                                    when {
                                        xRatio < 0.40f -> {
                                            val nextPos = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                            exoPlayer.seekTo(nextPos)
                                            currentPosMs = nextPos
                                            showGestureFeedback("-10 s")
                                        }
                                        xRatio > 0.60f -> {
                                            val maxDur = exoPlayer.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                                            val nextPos = (exoPlayer.currentPosition + 10_000L).coerceIn(0L, maxDur)
                                            exoPlayer.seekTo(nextPos)
                                            currentPosMs = nextPos
                                            showGestureFeedback("+10 s")
                                        }
                                        else -> {
                                            if (exoPlayer.isPlaying) {
                                                exoPlayer.pause()
                                                showGestureFeedback("Pause")
                                            } else {
                                                exoPlayer.play()
                                                showGestureFeedback("Lecture")
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        .pointerInput(isTouchLocked, playerWidthPx, playerHeightPx) {
                            detectVerticalDragGestures(
                                onDragStart = { startOffset ->
                                    if (isTouchLocked) return@detectVerticalDragGestures
                                    val width = playerWidthPx.toFloat().coerceAtLeast(1f)
                                    if (startOffset.x < width * 0.5f) {
                                        val current = activity?.window?.attributes?.screenBrightness ?: -1f
                                        brightnessDragValue = if (current in 0.01f..1f) current else 0.5f
                                        volumeDragFraction = -1f
                                    } else {
                                        val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                        if (audioMgr != null) {
                                            val maxVol = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            val curVol = audioMgr.getStreamVolume(AudioManager.STREAM_MUSIC)
                                            volumeDragFraction = curVol.toFloat() / maxVol.toFloat()
                                        }
                                        brightnessDragValue = -1f
                                    }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (isTouchLocked) return@detectVerticalDragGestures
                                    change.consume()
                                    val height = playerHeightPx.toFloat().coerceAtLeast(300f)
                                    val delta = -dragAmount / (height * 0.72f)
                                    if (brightnessDragValue >= 0f && activity != null) {
                                        val nextBright = (brightnessDragValue + delta).coerceIn(0.02f, 1.0f)
                                        brightnessDragValue = nextBright
                                        val lp = activity.window.attributes
                                        lp.screenBrightness = nextBright
                                        activity.window.attributes = lp
                                        showGestureFeedback("Luminosité · ${(nextBright * 100f).roundToInt()}%", nextBright)
                                    } else if (volumeDragFraction >= 0f) {
                                        val audioMgr = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                        if (audioMgr != null) {
                                            val maxVol = audioMgr.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                            val nextFrac = (volumeDragFraction + delta).coerceIn(0f, 1f)
                                            volumeDragFraction = nextFrac
                                            val targetVol = (nextFrac * maxVol).roundToInt().coerceIn(0, maxVol)
                                            audioMgr.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                            showGestureFeedback("Volume · ${(nextFrac * 100f).roundToInt()}%", nextFrac)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    brightnessDragValue = -1f
                                    volumeDragFraction = -1f
                                },
                                onDragCancel = {
                                    brightnessDragValue = -1f
                                    volumeDragFraction = -1f
                                }
                            )
                        }
                } else base
            }
    ) {
        val currentSubtitleStyle = settings.subtitleStyle
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    applySubtitleStyle(subtitleView, currentSubtitleStyle)
                }
            },
            update = { playerView ->
                applySubtitleStyle(playerView.subtitleView, currentSubtitleStyle)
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

        if (!isInPip && activeSkipSegment != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = if (isCompact) 18.dp else 42.dp,
                        bottom = if (osdVisible) 140.dp else 32.dp
                    )
            ) {
                SkipSegmentPill(
                    segment = activeSkipSegment,
                    focusRequester = skipFocusRequester,
                    onSkip = {
                        dismissedSegments = dismissedSegments + activeSkipSegment
                        val end = activeSkipSegment.endMs
                        if (end != null) {
                            seekToPosition(end)
                        } else if (activeSkipSegment.type == SkipSegmentType.CREDITS && nextReleasedEpisode != null) {
                            val pos = durationMs.takeIf { it > 0L } ?: exoPlayer.currentPosition
                            onSyncProgress(target, pos, durationMs)
                            onPlayNextEpisode(target, currentBingeGroup)
                        } else if (durationMs > 0L) {
                            seekToPosition((durationMs - 1_000L).coerceAtLeast(0L))
                        }
                    }
                )
            }
        }

        if (!isInPip && (shouldRunCountdown || showPreviewPrompt)) {
            nextReleasedEpisode?.let { nextEp ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(if (isCompact) 16.dp else 28.dp)
                ) {
                    NextEpisodeCountdownCard(
                        nextEpisode = nextEp,
                        countdownSeconds = if (shouldRunCountdown) countdownSeconds else null,
                        isCompact = isCompact,
                        launchFocusRequester = nextLaunchFocusRequester,
                        onPlayNow = {
                            val pos = durationMs.takeIf { it > 0L } ?: exoPlayer.currentPosition
                            onSyncProgress(target, pos, durationMs)
                            onPlayNextEpisode(target, currentBingeGroup)
                        },
                        onCancel = {
                            autoNextCancelled = true
                            countdownSeconds = null
                        }
                    )
                }
            }
        }

        if (!isInPip && gestureFeedback != null) {
            val fb = gestureFeedback!!
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xD9171115))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = fb.label,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                if (fb.fraction != null) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fb.fraction.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(FreeFlixColors.NetflixRedBright)
                        )
                    }
                }
            }
        }

        if (!isInPip && isTouchLocked && showUnlockControl) {
            FreeFlixButton(
                onClick = {
                    isTouchLocked = false
                    showUnlockControl = false
                    pokeOsd()
                },
                containerColor = Color(0xEB171115),
                focusedContainerColor = Color.White,
                contentColor = Color.White,
                focusedContentColor = Color.Black,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
            ) {
                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Déverrouiller", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }

        AnimatedVisibility(
            visible = osdVisible && !isInPip && !isTouchLocked && activeModal == AndroidPlayerModal.NONE,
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
                nightModeEnabled = settings.nightModeEnabled,
                canEnterPip = isCompact && enterPip != null,
                hasEpisodes = hasEpisodes,
                hasPreviousEpisode = hasPreviousEpisode,
                hasNextEpisode = hasNextEpisode,
                showPauseCast = showPauseCast,
                castMembers = target.cast,
                directors = target.directors,
                playPauseFocusRequester = playPauseFocusRequester,
                timelineFocusRequester = timelineFocusRequester,
                subtitlesBtnFocusRequester = subtitlesBtnFocusRequester,
                audioBtnFocusRequester = audioBtnFocusRequester,
                sourcesBtnFocusRequester = sourcesBtnFocusRequester,
                episodesBtnFocusRequester = episodesBtnFocusRequester,
                onBack = {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                    onClose()
                },
                onTogglePlayPause = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    pokeOsd()
                },
                onSeekBy = { deltaMs ->
                    seekToPosition(exoPlayer.currentPosition + deltaMs)
                },
                onSeekTo = ::seekToPosition,
                onInteraction = ::pokeOsd,
                onScrubbingChanged = { isTimelineScrubbing = it },
                onToggleNightMode = {
                    pokeOsd()
                    onToggleNightMode()
                },
                onEnterPip = {
                    osdVisible = false
                    enterPip?.invoke()
                },
                onLockTouch = {
                    osdVisible = false
                    isTouchLocked = true
                    showUnlockControl = true
                },
                onOpenSubtitles = {
                    pokeOsd()
                    lastModalOpened = AndroidPlayerModal.SUBTITLES
                    activeModal = AndroidPlayerModal.SUBTITLES
                },
                onOpenAudio = {
                    pokeOsd()
                    lastModalOpened = AndroidPlayerModal.AUDIO
                    activeModal = AndroidPlayerModal.AUDIO
                },
                onOpenSources = {
                    pokeOsd()
                    lastModalOpened = AndroidPlayerModal.SOURCES
                    activeModal = AndroidPlayerModal.SOURCES
                },
                onOpenEpisodes = {
                    pokeOsd()
                    lastModalOpened = AndroidPlayerModal.EPISODES
                    activeModal = AndroidPlayerModal.EPISODES
                },
                onPreviousEpisode = {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                    onPlayPreviousEpisode(target, currentBingeGroup)
                },
                onNextEpisode = {
                    onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                    onPlayNextEpisode(target, currentBingeGroup)
                }
            )
        }

        playerError?.let { err ->
            PlayerErrorPanel(
                message = err,
                onChangeSource = {
                    lastModalOpened = AndroidPlayerModal.SOURCES
                    activeModal = AndroidPlayerModal.SOURCES
                },
                onBack = onClose
            )
        }

        when (activeModal) {
            AndroidPlayerModal.SOURCES -> {
                SourcePickerOverlay(
                    options = options,
                    isCompact = isCompact,
                    useSideDrawer = true,
                    onSelect = { idx ->
                        dismissModal()
                        options.getOrNull(idx)?.let { chosen ->
                            onUpdateSeriesTrackPref(target.itemId) { pref ->
                                StreamSelector.applyChosenStreamPreference(
                                    pref,
                                    target.type,
                                    chosen,
                                    settings.preferredLanguage
                                )
                            }
                        }
                        pendingSeekPosMs = maxOf(exoPlayer.currentPosition, pendingSeekPosMs)
                        fallbackAttempts = 0
                        activeStreamIndex = idx
                    },
                    onDismiss = ::dismissModal
                )
            }

            AndroidPlayerModal.SUBTITLES -> {
                SubtitleSettingsOverlay(
                    tracks = textTracks.map {
                        SubtitleTrackItem(
                            label = it.label,
                            badge = it.badge,
                            isEmbedded = it.isEmbedded
                        )
                    },
                    selectedIndex = textTracks.indexOfFirst { it.selected }.let { if (it >= 0) it + 1 else 0 },
                    offsetMs = subtitleOffsetMs,
                    styleConfig = settings.subtitleStyle,
                    isCompact = isCompact,
                    supportsLiveDelay = true,
                    onSelectTrack = { index ->
                        userOverrodeSubtitles = true
                        if (index == 0) {
                            trackSelector.parameters = trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .build()
                            onUpdateSeriesTrackPref(target.itemId) {
                                it.copy(subtitlesDisabled = true, subtitleLanguage = null)
                            }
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
                            onUpdateSeriesTrackPref(target.itemId) {
                                it.copy(subtitlesDisabled = false, subtitleLanguage = choice.languageCode)
                            }
                        }
                        dismissModal()
                        pokeOsd()
                    },
                    onAdjustOffsetMs = { nextMs ->
                        val clamped = nextMs.coerceIn(-30_000L, 30_000L)
                        subtitleOffsetMs = clamped
                        subtitleOffsetMsRef.set(clamped)
                        onUpdateSeriesTrackPref(target.itemId) {
                            it.copy(subtitleOffsetMs = clamped)
                        }
                    },
                    onUpdateStyle = onUpdateSubtitleStyle,
                    onReplayVideo10s = {
                        seekToPosition((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                    },
                    onDismiss = ::dismissModal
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
                            val chosenLang = choice.languageCode?.trim()?.takeIf { it.isNotEmpty() }
                            val isTargetChoice = SubtitleTrackSelector.isLanguageMatch(
                                chosenLang,
                                choice.label,
                                settings.preferredLanguage
                            )
                            onUpdateSeriesTrackPref(target.itemId) { pref ->
                                pref.copy(
                                    audioLanguage = chosenLang ?: if (isTargetChoice) settings.preferredLanguage.iso639_1 else pref.audioLanguage,
                                    audioTrackLabel = choice.label,
                                    preferredStreamAudioMode = if (isTargetChoice) "VF" else "VOSTFR"
                                )
                            }
                        }
                        dismissModal()
                        pokeOsd()
                    },
                    onDismiss = ::dismissModal
                )
            }

            AndroidPlayerModal.EPISODES -> {
                EpisodePickerModal(
                    episodes = target.episodes,
                    currentVideoId = target.videoId,
                    currentSeason = target.season,
                    isCompact = isCompact,
                    watchedVideoIds = watchedVideoIds,
                    onSelectEpisode = { episode ->
                        dismissModal()
                        onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                        onPlayEpisode(target, episode, currentBingeGroup)
                    },
                    onDismiss = ::dismissModal
                )
            }

            AndroidPlayerModal.NONE -> Unit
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
