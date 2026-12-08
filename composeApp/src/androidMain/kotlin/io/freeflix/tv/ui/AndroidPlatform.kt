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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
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
import io.freeflix.tv.data.domain.DisplayFrameRateMatcher
import io.freeflix.tv.data.domain.DisplayModeCandidate
import io.freeflix.tv.data.domain.SubtitleTrackCandidate
import io.freeflix.tv.data.domain.SubtitleTrackSelector
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.model.SubtitleOption
import io.freeflix.tv.data.prefs.AutoFrameRateMode
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.SubtitleBackgroundStyle
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.ui.PlaybackSession
import io.freeflix.tv.ui.components.BadgePill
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
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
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

    val initialSeriesOffsetMs = if (target.type == "series") seriesTrackPref?.subtitleOffsetMs ?: 0L else 0L
    val targetLang = settings.preferredLanguage
    val preferTargetAudio = settings.preferredAudioMode == PreferredAudioMode.VF ||
        (target.isOriginalPreferredLanguage && settings.preferredAudioMode != PreferredAudioMode.ORIGINAL_ONLY)
    val shouldAutoSubTarget = settings.autoSubtitlesFrench &&
        settings.preferredAudioMode == PreferredAudioMode.VOSTFR &&
        !preferTargetAudio
    var userOverrodeSubtitles by remember(target.videoId) {
        mutableStateOf(target.type == "series" && seriesTrackPref?.subtitlesDisabled != null)
    }
    var autoSelectedSubScore by remember(target.videoId, activeStreamIndex) { mutableIntStateOf(Int.MIN_VALUE) }
    var subtitleOffsetMs by remember(target.videoId) { mutableLongStateOf(initialSeriesOffsetMs) }
    val subtitleOffsetMsRef = remember { AtomicLong(initialSeriesOffsetMs) }

    var audioTracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }
    var textTracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val timelineFocusRequester = remember { FocusRequester() }
    var isTimelineScrubbing by remember { mutableStateOf(false) }
    var osdInitialFocus by remember { mutableStateOf(OsdInitialFocus.PLAY_PAUSE) }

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

    DisposableEffect(Unit) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && window != null) {
                val lp = window.attributes
                if (lp.preferredDisplayModeId != 0) {
                    lp.preferredDisplayModeId = 0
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

    LaunchedEffect(target.videoId, targetLang, preferTargetAudio, shouldAutoSubTarget, seriesTrackPref) {
        val seriesAudio = if (target.type == "series") {
            seriesTrackPref?.audioLanguage?.trim()?.takeIf { it.isNotEmpty() }
        } else null
        val seriesSubDisabled = if (target.type == "series") seriesTrackPref?.subtitlesDisabled else null
        val seriesSubLang = if (target.type == "series") {
            seriesTrackPref?.subtitleLanguage?.trim()?.takeIf { it.isNotEmpty() }
        } else null

        val params = trackSelector.buildUponParameters()
            .setPreferredAudioLanguage(
                seriesAudio ?: if (preferTargetAudio) targetLang.iso639_1 else "en"
            )
            .apply {
                when {
                    seriesSubDisabled == true -> {
                        userOverrodeSubtitles = true
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    }
                    seriesSubLang != null -> {
                        userOverrodeSubtitles = true
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        setPreferredTextLanguage(seriesSubLang)
                        setSelectUndeterminedTextLanguage(true)
                    }
                    shouldAutoSubTarget -> {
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
                            sub.isPreferred -> targetLang.iso639_1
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
                    val isPreferred: Boolean,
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
                            val isSdh = SubtitleTrackSelector.isSdhSubtitle(fmt.label)
                            val isDefault = (fmt.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0
                            val isBitmap = !SubtitleTrackSelector.isTextBasedSubtitle(fmt.sampleMimeType)
                            val isPref = SubtitleTrackSelector.isLanguageMatch(fmt.language, fmt.label, targetLang)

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
                                isPreferred = isPref,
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
                    compareByDescending<RawTextEntry> { it.isPreferred }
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

                val isTargetAudioSelected = selectedAudioLang != null &&
                    SubtitleTrackSelector.isLanguageMatch(selectedAudioLang, null, targetLang)
                if (!userOverrodeSubtitles &&
                    selectedAudioLang != null &&
                    settings.preferredAudioMode == PreferredAudioMode.VOSTFR
                ) {
                    val shouldDisableText = isTargetAudioSelected || !settings.autoSubtitlesFrench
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
                val targetRequester = if (osdInitialFocus == OsdInitialFocus.TIMELINE && durationMs > 0L) {
                    timelineFocusRequester
                } else {
                    playPauseFocusRequester
                }
                val granted = runCatching { targetRequester.requestFocus() }.isSuccess
                if (!granted && targetRequester != playPauseFocusRequester) {
                    runCatching { playPauseFocusRequester.requestFocus() }
                }
            } else if (!osdVisible) {
                osdInitialFocus = OsdInitialFocus.PLAY_PAUSE
                runCatching { rootFocusRequester.requestFocus() }
            } else {
                osdInitialFocus = OsdInitialFocus.PLAY_PAUSE
            }
        }
    }

    BackHandler {
        when {
            activeModal != AndroidPlayerModal.NONE -> {
                activeModal = AndroidPlayerModal.NONE
                lastInteractionMs = System.currentTimeMillis()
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
            .focusRequester(rootFocusRequester)
            .focusable()
            .let { base ->
                if (!isCompact) {
                    base.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (activeModal == AndroidPlayerModal.NONE) {
                            if (osdVisible && isPlaying) osdVisible = false else pokeOsd()
                        }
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
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val nativeCode = keyEvent.nativeKeyEvent.keyCode

                if (!osdVisible && activeModal == AndroidPlayerModal.NONE) {
                    when (nativeCode) {
                        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                        AndroidKeyEvent.KEYCODE_ENTER,
                        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            osdInitialFocus = OsdInitialFocus.PLAY_PAUSE
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            pokeOsd()
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_LEFT,
                        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                            osdInitialFocus = OsdInitialFocus.TIMELINE
                            seekToPosition((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            return@onPreviewKeyEvent true
                        }
                        AndroidKeyEvent.KEYCODE_DPAD_RIGHT,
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
    ) {
        val currentSubtitleStyle = settings.subtitleStyle
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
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
            visible = osdVisible && !isInPip && !isTouchLocked,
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
                            if (target.type == "series") {
                                onUpdateSeriesTrackPref(target.itemId) {
                                    it.copy(subtitlesDisabled = true, subtitleLanguage = null)
                                }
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
                            if (target.type == "series") {
                                onUpdateSeriesTrackPref(target.itemId) {
                                    it.copy(subtitlesDisabled = false, subtitleLanguage = choice.languageCode)
                                }
                            }
                        }
                        activeModal = AndroidPlayerModal.NONE
                        pokeOsd()
                    },
                    onAdjustOffsetMs = { nextMs ->
                        val clamped = nextMs.coerceIn(-30_000L, 30_000L)
                        subtitleOffsetMs = clamped
                        subtitleOffsetMsRef.set(clamped)
                        if (target.type == "series") {
                            onUpdateSeriesTrackPref(target.itemId) {
                                it.copy(subtitleOffsetMs = clamped)
                            }
                        }
                    },
                    onUpdateStyle = onUpdateSubtitleStyle,
                    onReplayVideo10s = {
                        seekToPosition((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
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
                            if (target.type == "series" && !choice.languageCode.isNullOrBlank()) {
                                onUpdateSeriesTrackPref(target.itemId) {
                                    it.copy(audioLanguage = choice.languageCode)
                                }
                            }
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
                    watchedVideoIds = watchedVideoIds,
                    onSelectEpisode = { episode ->
                        activeModal = AndroidPlayerModal.NONE
                        onSyncProgress(target, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
                        onPlayEpisode(target, episode, currentBingeGroup)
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
                          src="https://www.youtube.com/embed/$activeYtId?autoplay=1&mute=$initialMuteParam&controls=0&rel=0&modestbranding=1&playsinline=1&iv_load_policy=3&disablekb=1&fs=0&loop=1&playlist=$activeYtId&enablejsapi=1&origin=https%3A%2F%2Fio.freeflix.tv"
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
                            loadDataWithBaseURL("https://io.freeflix.tv/", html, "text/html", "UTF-8", null)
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
