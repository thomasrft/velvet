package io.freeflix.tv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.freeflix.tv.data.api.SkipSegment
import io.freeflix.tv.data.api.SkipSegmentClient
import io.freeflix.tv.data.api.SkipSegmentType
import io.freeflix.tv.data.api.YOUTUBE_ID_REGEX
import io.freeflix.tv.data.api.suspendRunCatching
import io.freeflix.tv.data.domain.StreamSelector
import io.freeflix.tv.data.domain.SubtitleTrackSelector
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.player.DesktopLaunchRequest
import io.freeflix.tv.player.DesktopMediaLauncher
import io.freeflix.tv.player.MpvIpcClient
import io.freeflix.tv.ui.LocalDesktopBackDispatcher
import io.freeflix.tv.ui.PlaybackSession
import io.freeflix.tv.ui.components.BadgePill
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.theme.FreeFlixColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val dispatcher = LocalDesktopBackDispatcher.current ?: return
    val currentOnBack by rememberUpdatedState(onBack)
    DisposableEffect(dispatcher, enabled) {
        if (!enabled) {
            onDispose { }
        } else {
            val callback: () -> Unit = { currentOnBack() }
            dispatcher.push(callback)
            onDispose { dispatcher.remove(callback) }
        }
    }
}

@Composable
actual fun rememberCsvFilePicker(
    onFileLoaded: (String) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    val currentOnLoaded by rememberUpdatedState(onFileLoaded)
    val currentOnError by rememberUpdatedState(onError)

    return remember {
        {
            scope.launch {
                suspendRunCatching {
                    val selectedFile = withContext(Dispatchers.Main) {
                        val dialog = FileDialog(
                            null as Frame?,
                            "Importer l'historique Netflix (CSV)",
                            FileDialog.LOAD
                        ).apply {
                            setFilenameFilter { _, name ->
                                name.endsWith(".csv", ignoreCase = true)
                            }
                        }
                        try {
                            dialog.isVisible = true
                            val dir = dialog.directory
                            val file = dialog.file
                            if (dir == null || file == null) null else File(dir, file)
                        } finally {
                            dialog.dispose()
                        }
                    }
                    if (selectedFile == null) {
                        null
                    } else {
                        withContext(Dispatchers.IO) {
                            if (selectedFile.length() > 10L * 1024L * 1024L) {
                                error("Fichier CSV trop volumineux (max 10 Mo).")
                            }
                            selectedFile.readText(Charsets.UTF_8)
                        }
                    }
                }.onSuccess { content ->
                    if (content != null) {
                        currentOnLoaded(content)
                    }
                }.onFailure { err ->
                    currentOnError(err.message ?: "Impossible de lire le fichier CSV.")
                }
            }
        }
    }
}

private enum class DesktopPlayerModal {
    NONE,
    SOURCES,
    SUBTITLES,
    EPISODES
}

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
    val target = session.target
    val options = target.streams.options
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val targetLang = settings.preferredLanguage
    val audioSubPrefs = SubtitleTrackSelector.resolveAudioSubtitlePrefs(
        preferredAudioMode = settings.preferredAudioMode,
        autoSubtitlesEnabled = settings.autoSubtitlesFrench,
        isOriginalPreferredLanguage = target.isOriginalPreferredLanguage,
        preferredLanguage = targetLang,
        seriesTrackPref = seriesTrackPref
    )
    val preferTargetAudio = audioSubPrefs.preferTargetAudio
    val shouldAutoSubTarget = audioSubPrefs.shouldAutoSubPreferred

    var activeStreamIndex by remember(target.videoId, session.initialStreamIndex) {
        mutableIntStateOf(session.initialStreamIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)))
    }
    var selectedSubtitleIdx by remember(target.videoId) {
        val disabledByPref = seriesTrackPref?.subtitlesDisabled == true
        val defaultIdx = when {
            disabledByPref -> 0
            shouldAutoSubTarget -> target.subtitles.indexOfFirst { it.isPreferred }
                .let { if (it >= 0) it + 1 else 0 }
            else -> 0
        }
        mutableIntStateOf(defaultIdx)
    }
    var launchNonce by remember { mutableIntStateOf(0) }
    var activeModal by remember { mutableStateOf(DesktopPlayerModal.NONE) }
    var copiedNotice by remember { mutableStateOf(false) }

    val detectedPlayer = remember { DesktopMediaLauncher.detectPlayer() }
    var activeProcess by remember { mutableStateOf<Process?>(null) }
    var ipcClient by remember { mutableStateOf<MpvIpcClient?>(null) }
    var activeSocketFile by remember { mutableStateOf<File?>(null) }
    var activeSubtitleFile by remember { mutableStateOf<File?>(null) }
    var statusMessage by remember { mutableStateOf("Préparation de la lecture…") }
    var isPaused by remember { mutableStateOf(false) }
    var positionMs by remember(target.videoId) { mutableLongStateOf(target.resumeOffsetMs) }
    var durationMs by remember(target.videoId) { mutableLongStateOf(0L) }
    var subtitleOffsetMs by remember(target.videoId) {
        mutableLongStateOf(seriesTrackPref?.subtitleOffsetMs ?: 0L)
    }
    var dismissedSegments by remember(target.videoId) { mutableStateOf<Set<SkipSegment>>(emptySet()) }
    var hasPrefetchedNext by remember(target.videoId) { mutableStateOf(false) }
    var autoNextCancelled by remember(target.videoId) { mutableStateOf(false) }
    var countdownSeconds by remember(target.videoId) { mutableStateOf<Int?>(null) }

    val currentOption = options.getOrNull(activeStreamIndex)
    val currentBingeGroup = currentOption?.stream?.behaviorHints?.bingeGroup
    val nextReleasedEpisode = remember(target.episodes, target.videoId) {
        WatchedStateHelper.findNextReleasedEpisode(target.episodes, target.videoId)
    }
    val currentEpisodeIndex = remember(target.episodes, target.videoId) {
        target.episodes.indexOfFirst { it.id == target.videoId }
    }
    val hasEpisodes = target.episodes.isNotEmpty()
    val hasPreviousEpisode = currentEpisodeIndex > 0
    val hasNextEpisode = nextReleasedEpisode != null

    fun stopCurrentProcess() {
        val ipc = ipcClient
        val proc = activeProcess
        val sockFile = activeSocketFile
        val subFile = activeSubtitleFile
        ipcClient = null
        activeProcess = null
        activeSocketFile = null
        activeSubtitleFile = null
        if (ipc == null && proc == null && sockFile == null && subFile == null) return
        Thread({
            runCatching { ipc?.quit() }
            runCatching { proc?.destroy() }
            runCatching { sockFile?.delete() }
            runCatching { subFile?.delete() }
        }, "velvet-mpv-stop").apply {
            isDaemon = true
        }.start()
    }

    PlatformBackHandler {
        if (activeModal != DesktopPlayerModal.NONE) {
            activeModal = DesktopPlayerModal.NONE
        } else {
            stopCurrentProcess()
            onClose()
        }
    }

    LaunchedEffect(target.videoId, activeStreamIndex, selectedSubtitleIdx, launchNonce) {
        stopCurrentProcess()
        val option = options.getOrNull(activeStreamIndex) ?: return@LaunchedEffect
        val streamUrl = option.stream.url ?: return@LaunchedEffect

        if (detectedPlayer == null) {
            statusMessage = "Aucun lecteur vidéo détecté (mpv, IINA, VLC ou ffplay). Installez mpv ou VLC, ou copiez le lien Debrid ci-dessous."
            return@LaunchedEffect
        }

        statusMessage = "Lancement dans ${detectedPlayer.kind.displayName}…"

        val subUrl = if (selectedSubtitleIdx > 0) target.subtitles.getOrNull(selectedSubtitleIdx - 1)?.url else null
        val localSubPath = subUrl?.let {
            DesktopMediaLauncher.downloadSubtitleToTemp(okHttpClient, it)
        }

        val socketFile = if (detectedPlayer.kind.supportsIpc &&
            !System.getProperty("os.name").orEmpty().lowercase().contains("win")
        ) {
            File(System.getProperty("java.io.tmpdir"), "freeflix_mpv_${System.nanoTime()}.sock").apply {
                deleteOnExit()
            }
        } else null
        val socketPath = socketFile?.absolutePath
        val subFile = localSubPath?.let(::File)

        val seriesAudioPref = seriesTrackPref?.audioLanguage?.trim()?.takeIf { it.isNotEmpty() }
        val preferredAudioArg = when {
            seriesAudioPref != null -> "$seriesAudioPref,${targetLang.mpvLangList},eng"
            preferTargetAudio -> "${targetLang.mpvLangList},eng"
            else -> "eng,en,${targetLang.mpvLangList}"
        }
        val preferredSubArg = when {
            seriesTrackPref?.subtitlesDisabled == true -> null
            shouldAutoSubTarget -> targetLang.mpvLangList
            else -> null
        }

        val cmd = DesktopMediaLauncher.buildCommand(
            player = detectedPlayer,
            request = DesktopLaunchRequest(
                streamUrl = streamUrl,
                title = listOfNotNull(target.title, target.subtitle).joinToString(" · "),
                headers = option.stream.behaviorHints?.proxyHeaders?.request.orEmpty(),
                subtitlePath = localSubPath,
                startSeconds = (positionMs / 1000L).coerceAtLeast(0L),
                preferredAudioLang = preferredAudioArg,
                preferredSubLang = preferredSubArg,
                ipcSocketPath = socketPath,
                subtitleStyle = settings.subtitleStyle,
                initialSubtitleDelaySeconds = subtitleOffsetMs / 1000.0
            )
        )

        val process = withContext(Dispatchers.IO) {
            runCatching {
                ProcessBuilder(cmd)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start()
            }.getOrNull()
        }

        if (!isActive) {
            runCatching { process?.destroy() }
            runCatching { socketFile?.delete() }
            runCatching { subFile?.delete() }
            return@LaunchedEffect
        }

        if (process == null) {
            runCatching { socketFile?.delete() }
            runCatching { subFile?.delete() }
            statusMessage = "Impossible de démarrer ${detectedPlayer.kind.displayName}."
        } else {
            activeProcess = process
            activeSocketFile = socketFile
            activeSubtitleFile = subFile
            ipcClient = socketPath?.let { MpvIpcClient(it) }
            isPaused = false
            statusMessage = "Lecture en cours dans ${detectedPlayer.kind.displayName}"
        }
    }

    // Poll mpv IPC for live pause / position / duration + sync to Stremio every 15s
    LaunchedEffect(activeProcess, ipcClient, target.videoId) {
        val proc = activeProcess ?: return@LaunchedEffect
        val ipc = ipcClient
        var tick = 0
        while (isActive && proc.isAlive) {
            delay(1_000L)
            if (ipc != null) {
                val status = withContext(Dispatchers.IO) { ipc.queryStatus() }
                if (status != null) {
                    isPaused = status.isPaused
                    positionMs = status.positionMs
                    if (status.durationMs > 0L) durationMs = status.durationMs
                }
            }
            tick++
            if (tick % 15 == 0 && positionMs > 10_000L) {
                onSyncProgress(target, positionMs, durationMs)
            }
            if (!hasPrefetchedNext &&
                nextReleasedEpisode != null &&
                durationMs > 90_000L &&
                (durationMs - positionMs) in 1L..90_000L
            ) {
                hasPrefetchedNext = true
                onPrefetchNextEpisode(target, currentBingeGroup)
            }
        }
        if (!proc.isAlive) {
            statusMessage = "Fenêtre ${detectedPlayer?.kind?.displayName ?: "lecteur"} fermée."
            if (positionMs > 10_000L) {
                onSyncProgress(target, positionMs, durationMs)
            }
        }
    }

    val shouldRunCountdown = ipcClient != null &&
        nextReleasedEpisode != null &&
        !isPaused &&
        !autoNextCancelled &&
        activeModal == DesktopPlayerModal.NONE &&
        durationMs > 60_000L &&
        (durationMs - positionMs) <= 15_000L

    LaunchedEffect(shouldRunCountdown, target.videoId) {
        if (!shouldRunCountdown) {
            countdownSeconds = null
            return@LaunchedEffect
        }
        for (sec in 10 downTo 1) {
            countdownSeconds = sec
            delay(1_000L)
        }
        countdownSeconds = 0
        onSyncProgress(target, durationMs, durationMs)
        stopCurrentProcess()
        onPlayNextEpisode(target, currentBingeGroup)
    }

    DisposableEffect(Unit) {
        onDispose {
            if (positionMs > 10_000L) {
                onSyncProgress(target, positionMs, durationMs)
            }
            stopCurrentProcess()
        }
    }

    val showCastOnPause = (isPaused || ipcClient == null) &&
        (target.cast.isNotEmpty() || target.directors.isNotEmpty())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FreeFlixColors.Background)
    ) {
        AsyncImage(
            model = target.backdropUrl ?: target.posterUrl,
            contentDescription = target.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            FreeFlixColors.Background.copy(alpha = 0.88f),
                            FreeFlixColors.Background.copy(alpha = 0.72f),
                            FreeFlixColors.Background.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 42.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    FreeFlixButton(onClick = {
                        stopCurrentProcess()
                        onClose()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retour", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = target.title,
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        target.subtitle?.let {
                            Text(
                                text = it,
                                color = FreeFlixColors.TextSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                currentOption?.let {
                    BadgePill(text = it.displayTitle, accent = false)
                }
            }

            // Center Deck Status
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(FreeFlixColors.Surface.copy(alpha = 0.84f))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        Text(
                            text = statusMessage,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (detectedPlayer?.kind?.supportsIpc == true) {
                                "Contrôle direct actif : lecture/pause, avance/retour et synchro Stremio."
                            } else {
                                "Astuce : installez mpv (brew install mpv) pour le contrôle complet + détection automatique de pause."
                            },
                            color = FreeFlixColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FreeFlixButton(
                            onClick = { launchNonce++ },
                            containerColor = FreeFlixColors.NetflixRed,
                            focusedContainerColor = FreeFlixColors.NetflixRedBright
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Relancer", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }

                        FreeFlixButton(
                            onClick = {
                                currentOption?.stream?.url?.let { url ->
                                    clipboard.setText(AnnotatedString(url))
                                    copiedNotice = true
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedNotice) "Copié !" else "Copier le lien", fontSize = 13.sp)
                        }
                    }
                }
            }

            // Bottom Pause Cast + Progress + Controls
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AnimatedVisibility(
                    visible = showCastOnPause,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    PauseCastStrip(
                        castMembers = target.cast,
                        directors = target.directors
                    )
                }

                if (ipcClient != null) {
                    PlayerTimelineBar(
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isCompact = isCompact,
                        onSeekTo = { targetMs ->
                            positionMs = targetMs
                            scope.launch(Dispatchers.IO) {
                                ipcClient?.seekToSeconds(targetMs / 1000.0)
                            }
                        },
                        onTogglePlayPause = {
                            scope.launch(Dispatchers.IO) { ipcClient?.togglePause() }
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (hasPreviousEpisode) {
                            FreeFlixButton(onClick = {
                                stopCurrentProcess()
                                onPlayPreviousEpisode(target, currentBingeGroup)
                            }) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Préc.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (ipcClient != null) {
                            FreeFlixButton(onClick = {
                                scope.launch(Dispatchers.IO) { ipcClient?.seekBySeconds(-10) }
                            }) {
                                Icon(Icons.Rounded.Replay10, contentDescription = "-10s")
                            }

                            FreeFlixButton(
                                onClick = {
                                    scope.launch(Dispatchers.IO) { ipcClient?.togglePause() }
                                },
                                containerColor = FreeFlixColors.NetflixRed,
                                focusedContainerColor = FreeFlixColors.NetflixRedBright
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (isPaused) "Lecture" else "Pause",
                                    modifier = Modifier.size(24.dp)
                                )
                            }

                            FreeFlixButton(onClick = {
                                scope.launch(Dispatchers.IO) { ipcClient?.seekBySeconds(10) }
                            }) {
                                Icon(Icons.Rounded.Forward10, contentDescription = "+10s")
                            }
                        }

                        if (hasNextEpisode) {
                            NextEpisodeButton(
                                onClick = {
                                    stopCurrentProcess()
                                    onPlayNextEpisode(target, currentBingeGroup)
                                },
                                compact = true
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (hasEpisodes) {
                            FreeFlixButton(onClick = { activeModal = DesktopPlayerModal.EPISODES }) {
                                Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Épisodes", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (target.subtitles.isNotEmpty() || ipcClient != null) {
                            FreeFlixButton(onClick = { activeModal = DesktopPlayerModal.SUBTITLES }) {
                                Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sous-titres", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        FreeFlixButton(onClick = { activeModal = DesktopPlayerModal.SOURCES }) {
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sources", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        val activeSkipSegment = if (ipcClient != null && activeModal == DesktopPlayerModal.NONE && !shouldRunCountdown) {
            SkipSegmentClient.activeSegmentAt(target.skipSegments, positionMs, durationMs, dismissedSegments)
        } else null

        if (activeSkipSegment != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 42.dp, bottom = 96.dp)
            ) {
                SkipSegmentPill(
                    segment = activeSkipSegment,
                    onSkip = {
                        dismissedSegments = dismissedSegments + activeSkipSegment
                        val end = activeSkipSegment.endMs
                        if (end != null) {
                            positionMs = end
                            scope.launch(Dispatchers.IO) {
                                ipcClient?.seekToSeconds(end / 1000.0)
                            }
                        } else if (activeSkipSegment.type == SkipSegmentType.CREDITS && nextReleasedEpisode != null) {
                            onSyncProgress(target, durationMs, durationMs)
                            stopCurrentProcess()
                            onPlayNextEpisode(target, currentBingeGroup)
                        } else if (durationMs > 0L) {
                            val targetPos = (durationMs - 1_000L).coerceAtLeast(0L)
                            positionMs = targetPos
                            scope.launch(Dispatchers.IO) {
                                ipcClient?.seekToSeconds(targetPos / 1000.0)
                            }
                        }
                    }
                )
            }
        }

        if (shouldRunCountdown) {
            nextReleasedEpisode?.let { nextEp ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 42.dp, bottom = 96.dp)
                ) {
                    NextEpisodeCountdownCard(
                        nextEpisode = nextEp,
                        countdownSeconds = countdownSeconds,
                        isCompact = false,
                        onPlayNow = {
                            onSyncProgress(target, durationMs, durationMs)
                            stopCurrentProcess()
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

        when (activeModal) {
            DesktopPlayerModal.SOURCES -> {
                SourcePickerOverlay(
                    options = options,
                    isCompact = false,
                    useSideDrawer = true,
                    onSelect = { idx ->
                        activeModal = DesktopPlayerModal.NONE
                        options.getOrNull(idx)?.let { chosen ->
                            onUpdateSeriesTrackPref(target.itemId) { pref ->
                                StreamSelector.applyChosenStreamPreference(
                                    pref,
                                    target.type,
                                    chosen,
                                    targetLang
                                )
                            }
                        }
                        activeStreamIndex = idx
                    },
                    onDismiss = { activeModal = DesktopPlayerModal.NONE }
                )
            }

            DesktopPlayerModal.SUBTITLES -> {
                val trackItems = target.subtitles.take(20).map {
                    SubtitleTrackItem(
                        label = "${it.displayLabel} · ${it.addonName}",
                        badge = "EXTERNE",
                        isEmbedded = false
                    )
                }
                SubtitleSettingsOverlay(
                    tracks = trackItems,
                    selectedIndex = selectedSubtitleIdx.coerceIn(0, trackItems.size),
                    offsetMs = subtitleOffsetMs,
                    styleConfig = settings.subtitleStyle,
                    isCompact = false,
                    supportsLiveDelay = ipcClient != null,
                    onSelectTrack = { idx ->
                        selectedSubtitleIdx = idx
                        onUpdateSeriesTrackPref(target.itemId) {
                            it.copy(subtitlesDisabled = (idx == 0))
                        }
                        activeModal = DesktopPlayerModal.NONE
                    },
                    onAdjustOffsetMs = { nextMs ->
                        val clamped = nextMs.coerceIn(-30_000L, 30_000L)
                        subtitleOffsetMs = clamped
                        onUpdateSeriesTrackPref(target.itemId) { it.copy(subtitleOffsetMs = clamped) }
                        scope.launch(Dispatchers.IO) {
                            ipcClient?.setSubtitleDelaySeconds(clamped / 1000.0)
                        }
                    },
                    onUpdateStyle = { style ->
                        onUpdateSubtitleStyle(style)
                        scope.launch(Dispatchers.IO) {
                            ipcClient?.setSubtitleStyle(style)
                        }
                    },
                    onReplayVideo10s = ipcClient?.let { client ->
                        {
                            scope.launch(Dispatchers.IO) { client.seekBySeconds(-10) }
                        }
                    },
                    onDismiss = { activeModal = DesktopPlayerModal.NONE }
                )
            }

            DesktopPlayerModal.EPISODES -> {
                EpisodePickerModal(
                    episodes = target.episodes,
                    currentVideoId = target.videoId,
                    currentSeason = target.season,
                    watchedVideoIds = watchedVideoIds,
                    onSelectEpisode = { episode ->
                        activeModal = DesktopPlayerModal.NONE
                        stopCurrentProcess()
                        onPlayEpisode(target, episode, currentBingeGroup)
                    },
                    onDismiss = { activeModal = DesktopPlayerModal.NONE }
                )
            }

            DesktopPlayerModal.NONE -> Unit
        }
    }
}

actual val supportsInlineTrailerAutoplay: Boolean = false

actual fun openExternalTrailer(youtubeId: String): Boolean {
    val cleanId = youtubeId.trim()
    if (!YOUTUBE_ID_REGEX.matches(cleanId)) return false
    return runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI("https://www.youtube.com/watch?v=$cleanId"))
            true
        } else false
    }.getOrDefault(false)
}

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
    LaunchedEffect(active, youtubeIds) {
        onPlayingChanged(false)
    }
}
