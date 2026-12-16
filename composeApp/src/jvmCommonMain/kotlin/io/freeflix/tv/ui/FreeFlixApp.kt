package io.freeflix.tv.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.api.AppUpdateState
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.ui.components.BottomNavBar
import io.freeflix.tv.ui.components.FreeFlixButton
import io.freeflix.tv.ui.components.LoadingOverlay
import io.freeflix.tv.ui.components.MobileHeaderBar
import io.freeflix.tv.ui.components.TopNavBar
import io.freeflix.tv.ui.components.TopTab
import io.freeflix.tv.ui.screens.DetailScreen
import io.freeflix.tv.ui.screens.DiscoverScreen
import io.freeflix.tv.ui.screens.FreeFlixPlayerScreen
import io.freeflix.tv.ui.screens.HomeScreen
import io.freeflix.tv.ui.screens.LoginScreen
import io.freeflix.tv.ui.screens.MyListScreen
import io.freeflix.tv.ui.screens.ParentalPinModal
import io.freeflix.tv.ui.screens.PlatformBackHandler
import io.freeflix.tv.ui.screens.ProfilePickerScreen
import io.freeflix.tv.ui.screens.SearchScreen
import io.freeflix.tv.ui.screens.SettingsScreen
import io.freeflix.tv.ui.theme.FreeFlixColors
import io.freeflix.tv.ui.theme.FreeFlixTheme
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient

private enum class AppRoute {
    MAIN_TABS,
    DETAIL
}

@Composable
fun FreeFlixApp(
    stateHolder: FreeFlixStateHolder,
    okHttpClient: OkHttpClient
) {
    val state by stateHolder.uiState.collectAsState()
    var selectedTab by remember { mutableStateOf(TopTab.HOME) }
    var currentRoute by remember { mutableStateOf(AppRoute.MAIN_TABS) }
    var detailBackStack by remember { mutableStateOf<List<MetaPreview>>(emptyList()) }
    var showExitKidsPinModal by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var exitConfirmPending by remember { mutableStateOf(false) }

    val activeProfile = state.activeProfile
    val visibleTabs = remember(activeProfile?.isKids) {
        if (activeProfile?.isKids == true) {
            TopTab.entries.filterNot { it == TopTab.SETTINGS }
        } else {
            TopTab.entries
        }
    }

    LaunchedEffect(activeProfile?.id) {
        if (activeProfile?.isKids == true && selectedTab == TopTab.SETTINGS) {
            selectedTab = TopTab.HOME
        }
        currentRoute = AppRoute.MAIN_TABS
        detailBackStack = emptyList()
        exitConfirmPending = false
    }

    LaunchedEffect(exitConfirmPending) {
        if (exitConfirmPending) {
            delay(2_200L)
            exitConfirmPending = false
        }
    }

    fun openDetailFromRoot(preview: MetaPreview) {
        detailBackStack = emptyList()
        stateHolder.openDetail(preview.type, preview.id, preview)
        currentRoute = AppRoute.DETAIL
    }

    fun handleDetailBack() {
        if (state.detail.sourcePickerOptions != null) {
            stateHolder.dismissSourcePicker()
        } else if (detailBackStack.isNotEmpty()) {
            val previous = detailBackStack.last()
            detailBackStack = detailBackStack.dropLast(1)
            stateHolder.openDetail(previous.type, previous.id, previous)
        } else {
            currentRoute = AppRoute.MAIN_TABS
        }
    }

    FreeFlixTheme {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(FreeFlixColors.Background)
        ) {
            val isCompact = maxWidth < 640.dp
            val isPlaybackBusy = state.resolvingPlaybackMessage != null || state.activePlayback != null

            when {
                !state.isInitialized -> {
                    Box(modifier = Modifier.fillMaxSize())
                }

                state.settings.authKey.isNullOrBlank() -> {
                    LoginScreen(
                        state = state.login,
                        isCompact = isCompact,
                        onStartLinkFlow = { stateHolder.startLinkFlow() },
                        onStopLinkFlow = { stateHolder.stopLinkPolling() },
                        onEmailLogin = { email, password -> stateHolder.loginWithEmail(email, password) }
                    )
                }

                activeProfile == null -> {
                    ProfilePickerScreen(
                        profiles = state.settings.profiles,
                        isCompact = isCompact,
                        onSelectProfile = { chosen ->
                            currentRoute = AppRoute.MAIN_TABS
                            selectedTab = TopTab.HOME
                            stateHolder.selectProfile(chosen)
                        },
                        onAddProfile = { name, isKids, colorHex ->
                            stateHolder.addProfile(name, isKids, colorHex)
                        },
                        onUpdateProfile = { id, name, isKids, colorHex ->
                            stateHolder.updateProfile(id, name, isKids, colorHex)
                        },
                        onDeleteProfile = { id ->
                            stateHolder.deleteProfile(id)
                        }
                    )
                }

                state.activePlayback != null -> {
                    val session = state.activePlayback!!
                    val effectiveProfile = remember(state.settings, activeProfile.id) {
                        state.settings.forProfile(activeProfile)
                    }
                    val watchedForPlayback = remember(
                        session.target.itemId,
                        effectiveProfile.watchedVideos,
                        state.detail.watchedVideoIds
                    ) {
                        val stored = effectiveProfile
                            .watchedVideos[session.target.itemId]
                            .orEmpty()
                            .toSet()
                        if (state.detail.detail?.id == session.target.itemId) {
                            stored + state.detail.watchedVideoIds
                        } else stored
                    }
                    val seriesTrackPref = effectiveProfile.seriesTrackPrefs[session.target.itemId]
                    key(session.target.videoId) {
                        FreeFlixPlayerScreen(
                            session = session,
                            settings = state.settings.effectiveUserSettingsFor(activeProfile),
                            okHttpClient = okHttpClient,
                            isCompact = isCompact,
                            watchedVideoIds = watchedForPlayback,
                            seriesTrackPref = seriesTrackPref,
                            onSyncProgress = { target, pos, dur ->
                                stateHolder.syncProgress(target, pos, dur)
                            },
                            onPlayPreviousEpisode = { target, bingeGroup ->
                                stateHolder.playPreviousEpisode(target, bingeGroup)
                            },
                            onPlayNextEpisode = { target, bingeGroup ->
                                stateHolder.playNextEpisode(target, bingeGroup)
                            },
                            onPlayEpisode = { target, episode, bingeGroup ->
                                stateHolder.playSpecificEpisode(target, episode, bingeGroup)
                            },
                            onPrefetchNextEpisode = { target, bingeGroup ->
                                stateHolder.prefetchNextEpisode(target, bingeGroup)
                            },
                            onUpdateSubtitleStyle = { style ->
                                stateHolder.setSubtitleStyle(style)
                            },
                            onUpdateSeriesTrackPref = { seriesId, transform ->
                                stateHolder.updateSeriesTrackPreference(seriesId, transform)
                            },
                            onToggleNightMode = {
                                stateHolder.setNightModeEnabled(!state.settings.nightModeEnabled)
                            },
                            onClose = { stateHolder.closePlayer() }
                        )
                    }
                }

                currentRoute == AppRoute.DETAIL || currentRoute == AppRoute.MAIN_TABS -> {
                    val isPinLocked = activeProfile.isKids && state.settings.parentalPinEnabled
                    val topNavFocusRequester = remember { FocusRequester() }
                    val homeContentFocusRequester = remember { FocusRequester() }
                    val discoverContentFocusRequester = remember { FocusRequester() }
                    val searchContentFocusRequester = remember { FocusRequester() }
                    val myListContentFocusRequester = remember { FocusRequester() }
                    val settingsContentFocusRequester = remember { FocusRequester() }

                    var homeIsAtTop by remember { mutableStateOf(true) }
                    var myListIsAtTop by remember { mutableStateOf(true) }
                    var settingsIsAtTop by remember { mutableStateOf(true) }
                    var homeScrollToTopTrigger by remember { mutableIntStateOf(0) }
                    var topNavHasFocus by remember { mutableStateOf(false) }
                    var topNavFocusOverride by remember { mutableStateOf(false) }

                    LaunchedEffect(selectedTab) {
                        exitConfirmPending = false
                        topNavFocusOverride = false
                    }

                    val currentTabAtTop = when (selectedTab) {
                        TopTab.HOME -> homeIsAtTop
                        TopTab.MY_LIST -> myListIsAtTop
                        TopTab.SETTINGS -> settingsIsAtTop
                        else -> true
                    }
                    val topNavCanFocus = topNavHasFocus || topNavFocusOverride || currentTabAtTop

                    LaunchedEffect(topNavFocusOverride) {
                        if (topNavFocusOverride) {
                            withFrameNanos {}
                            runCatching { topNavFocusRequester.requestFocus() }
                            topNavFocusOverride = false
                        }
                    }

                    fun requestTopNavFocus(): Boolean {
                        if (topNavCanFocus && runCatching { topNavFocusRequester.requestFocus() }.isSuccess) {
                            return true
                        }
                        topNavFocusOverride = true
                        return true
                    }

                    val handleProfileClick = {
                        if (isPinLocked) {
                            pinError = null
                            showExitKidsPinModal = true
                        } else {
                            detailBackStack = emptyList()
                            currentRoute = AppRoute.MAIN_TABS
                            stateHolder.openProfileSwitcher()
                        }
                    }

                    AnimatedContent(
                        targetState = currentRoute,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(120))
                        }
                    ) { route ->
                        if (route == AppRoute.DETAIL) {
                            PlatformBackHandler { handleDetailBack() }
                            DetailScreen(
                                state = state.detail,
                                isCompact = isCompact,
                                isPlaybackBusy = isPlaybackBusy,
                                trailerAutoplayMode = state.settings.trailerAutoplayMode,
                                onBack = { handleDetailBack() },
                                onPlayOneClick = { detail, episode ->
                                    stateHolder.launchOneClickPlayback(
                                        itemId = detail.id,
                                        type = detail.type,
                                        title = detail.name,
                                        posterUrl = detail.bestPosterUrl,
                                        backdropUrl = detail.bestBackdropUrl,
                                        episode = episode
                                    )
                                },
                                onShowSourcePicker = { detail, episode ->
                                    stateHolder.launchOneClickPlayback(
                                        itemId = detail.id,
                                        type = detail.type,
                                        title = detail.name,
                                        posterUrl = detail.bestPosterUrl,
                                        backdropUrl = detail.bestBackdropUrl,
                                        episode = episode,
                                        showSourcePickerOnly = true
                                    )
                                },
                                onSelectSource = { detail, episode, idx ->
                                    stateHolder.startPlaybackWithChosenSource(
                                        itemId = detail.id,
                                        type = detail.type,
                                        title = detail.name,
                                        posterUrl = detail.bestPosterUrl,
                                        backdropUrl = detail.bestBackdropUrl,
                                        episode = episode,
                                        chosenIndex = idx
                                    )
                                },
                                onDismissSourcePicker = { stateHolder.dismissSourcePicker() },
                                onToggleMyList = { detail -> stateHolder.toggleMyList(detail) },
                                onToggleWatched = { detail, episode ->
                                    stateHolder.toggleDetailWatched(detail, episode)
                                },
                                onRemoveFromContinueWatching = { detail ->
                                    stateHolder.removeFromContinueWatching(detail)
                                },
                                onOpenSimilar = { preview ->
                                    state.detail.detail?.toPreview()?.let { current ->
                                        detailBackStack = detailBackStack + current
                                    }
                                    stateHolder.openDetail(preview.type, preview.id, preview)
                                }
                            )
                        } else {
                            val backAction = resolveMainTabBackAction(
                                selectedTab = selectedTab,
                                isCompact = isCompact,
                                topNavHasFocus = topNavHasFocus,
                                homeIsAtTop = homeIsAtTop,
                                discoverHasSelectedGenre = state.discover.selectedGenre != null,
                                exitConfirmPending = exitConfirmPending,
                                discoverHasSelectedPlatform = state.discover.selectedPlatform != null
                            )
                            PlatformBackHandler(enabled = backAction != MainTabBackAction.ALLOW_SYSTEM_EXIT) {
                                when (backAction) {
                                    MainTabBackAction.CLEAR_DISCOVER_PLATFORM -> stateHolder.selectDiscoverPlatform(null)
                                    MainTabBackAction.CLEAR_DISCOVER_GENRE -> stateHolder.selectDiscoverGenre(null)
                                    MainTabBackAction.SCROLL_HOME_TO_TOP -> homeScrollToTopTrigger++
                                    MainTabBackAction.FOCUS_TOP_NAV -> requestTopNavFocus()
                                    MainTabBackAction.SWITCH_TO_HOME -> selectedTab = TopTab.HOME
                                    MainTabBackAction.SHOW_EXIT_CONFIRM -> exitConfirmPending = true
                                    MainTabBackAction.ALLOW_SYSTEM_EXIT -> Unit
                                }
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    Crossfade(
                                        targetState = selectedTab,
                                        animationSpec = tween(durationMillis = 180)
                                    ) { tab ->
                                        when (tab) {
                                            TopTab.HOME -> {
                                                HomeScreen(
                                                    state = state.home,
                                                    isCompact = isCompact,
                                                    isPlaybackBusy = isPlaybackBusy,
                                                    trailerAutoplayMode = state.settings.trailerAutoplayMode,
                                                    isInMyList = { id -> stateHolder.isInMyList(id) },
                                                    onRetry = { stateHolder.refreshHome(forceRefresh = true) },
                                                    onPlayOneClick = { preview ->
                                                        stateHolder.launchOneClickPlayback(
                                                            itemId = preview.id,
                                                            type = preview.type,
                                                            title = preview.name,
                                                            posterUrl = preview.bestPosterUrl,
                                                            backdropUrl = preview.bestBackdropUrl
                                                        )
                                                    },
                                                    onResumeLibraryItem = { item ->
                                                        stateHolder.launchOneClickPlayback(
                                                            itemId = item.id,
                                                            type = item.type,
                                                            title = item.name,
                                                            posterUrl = item.poster,
                                                            backdropUrl = item.background
                                                        )
                                                    },
                                                    onOpenDetail = { preview -> openDetailFromRoot(preview) },
                                                    onToggleMyList = { preview ->
                                                        stateHolder.toggleMyListFromPreview(preview)
                                                    },
                                                    onOpenPlatform = { platform ->
                                                        stateHolder.loadDiscoverIfNeeded()
                                                        stateHolder.selectDiscoverPlatform(platform)
                                                        selectedTab = TopTab.DISCOVER
                                                    },
                                                    contentFocusRequester = homeContentFocusRequester,
                                                    scrollToTopTrigger = homeScrollToTopTrigger,
                                                    onScrollStateChanged = { homeIsAtTop = it },
                                                    onMoveUpToTopBar = { requestTopNavFocus() }
                                                )
                                            }

                                            TopTab.DISCOVER -> {
                                                LaunchedEffect(activeProfile.id) {
                                                    stateHolder.loadDiscoverIfNeeded()
                                                }
                                                DiscoverScreen(
                                                    state = state.discover,
                                                    isCompact = isCompact,
                                                    isKidsMode = activeProfile.isKids,
                                                    onRefresh = { stateHolder.refreshDiscover() },
                                                    onSelectFilter = { stateHolder.setDiscoverFilter(it) },
                                                    onSelectGenre = { stateHolder.selectDiscoverGenre(it) },
                                                    onSelectPlatform = { stateHolder.selectDiscoverPlatform(it) },
                                                    onSurpriseClick = {
                                                        stateHolder.pickSurpriseItem()?.let { preview ->
                                                            openDetailFromRoot(preview)
                                                        }
                                                    },
                                                    onOpenDetail = { preview -> openDetailFromRoot(preview) },
                                                    contentFocusRequester = discoverContentFocusRequester,
                                                    onMoveUpToTopBar = { requestTopNavFocus() }
                                                )
                                            }

                                            TopTab.SEARCH -> {
                                                SearchScreen(
                                                    state = state.search,
                                                    isCompact = isCompact,
                                                    onQueryChange = { stateHolder.updateSearchQuery(it) },
                                                    onSearch = { stateHolder.executeSearch() },
                                                    onToggleHideUnavailable = { stateHolder.setSearchHideUnavailableResults(it) },
                                                    onOpenDetail = { preview -> openDetailFromRoot(preview) },
                                                    contentFocusRequester = searchContentFocusRequester,
                                                    onMoveUpToTopBar = { requestTopNavFocus() }
                                                )
                                            }

                                            TopTab.MY_LIST -> {
                                                MyListScreen(
                                                    items = state.home.feed?.myList.orEmpty(),
                                                    isCompact = isCompact,
                                                    onOpenDetail = { preview -> openDetailFromRoot(preview) },
                                                    contentFocusRequester = myListContentFocusRequester,
                                                    onScrollStateChanged = { myListIsAtTop = it },
                                                    onMoveUpToTopBar = { requestTopNavFocus() }
                                                )
                                            }

                                            TopTab.SETTINGS -> {
                                                SettingsScreen(
                                                    activeProfile = activeProfile,
                                                    settings = state.settings,
                                                    addonsCount = state.home.feed?.addonsCount ?: 0,
                                                    isCompact = isCompact,
                                                    onSetQuality = { stateHolder.setPreferredQuality(it) },
                                                    onSetLanguage = { stateHolder.setPreferredLanguage(it) },
                                                    onSetAudioMode = { stateHolder.setPreferredAudioMode(it) },
                                                    onSetHideUnavailable = { stateHolder.setHideUnavailableContent(it) },
                                                    onSetKidsHideUnavailable = { stateHolder.setKidsHideUnavailableContent(it) },
                                                    onClearAvailabilityCache = { stateHolder.clearAvailabilityCache() },
                                                    onSetAutoSubsFrench = { stateHolder.setAutoSubtitlesFrench(it) },
                                                    onSetSubtitleStyle = { stateHolder.setSubtitleStyle(it) },
                                                    onSetTrailerAutoplayMode = { stateHolder.setTrailerAutoplayMode(it) },
                                                    onSetDolbyVisionPolicy = { stateHolder.setDolbyVisionPolicy(it) },
                                                    onSetAutoFrameRateMode = { stateHolder.setAutoFrameRateMode(it) },
                                                    onSetNightModeEnabled = { stateHolder.setNightModeEnabled(it) },
                                                    onSetParentalPinEnabled = { stateHolder.setParentalPinEnabled(it) },
                                                    onChangeParentalPin = { stateHolder.setParentalPin(it) },
                                                    onSwitchProfile = {
                                                        detailBackStack = emptyList()
                                                        currentRoute = AppRoute.MAIN_TABS
                                                        stateHolder.openProfileSwitcher()
                                                    },
                                                    onRefreshAddons = {
                                                        stateHolder.refreshHome(forceRefresh = true)
                                                        selectedTab = TopTab.HOME
                                                    },
                                                    onLogout = {
                                                        detailBackStack = emptyList()
                                                        currentRoute = AppRoute.MAIN_TABS
                                                        selectedTab = TopTab.HOME
                                                        stateHolder.logout()
                                                    },
                                                    currentVersionName = stateHolder.currentAppVersionName,
                                                    updateState = state.updateState,
                                                    supportsInAppApkInstall = stateHolder.supportsInAppApkInstall,
                                                    onSetUpdateSourceUrl = { stateHolder.setUpdateSourceUrl(it) },
                                                    onCheckForUpdates = { stateHolder.checkForUpdates(silent = false) },
                                                    onInstallUpdate = { stateHolder.installAvailableUpdate() },
                                                    csvImportState = state.csvImportState,
                                                    onImportNetflixCsv = { stateHolder.importNetflixCsv(it) },
                                                    onCsvPickerError = { stateHolder.reportCsvPickerError(it) },
                                                    contentFocusRequester = settingsContentFocusRequester,
                                                    onScrollStateChanged = { settingsIsAtTop = it },
                                                    onMoveUpToTopBar = { requestTopNavFocus() }
                                                )
                                            }
                                        }
                                    }

                                    val hasAppUpdate = state.updateState is AppUpdateState.Available ||
                                        state.updateState is AppUpdateState.ReadyToInstall
                                    if (isCompact) {
                                        MobileHeaderBar(
                                            activeProfile = activeProfile,
                                            isPinLocked = isPinLocked,
                                            onProfileClick = handleProfileClick,
                                            modifier = Modifier.align(Alignment.TopCenter)
                                        )
                                    } else {
                                        TopNavBar(
                                            selectedTab = selectedTab,
                                            visibleTabs = visibleTabs,
                                            activeProfile = activeProfile,
                                            isPinLocked = isPinLocked,
                                            hasAppUpdate = hasAppUpdate,
                                            onSelectTab = { selectedTab = it },
                                            onProfileClick = handleProfileClick,
                                            modifier = Modifier.align(Alignment.TopCenter),
                                            firstTabFocusRequester = topNavFocusRequester,
                                            canFocus = topNavCanFocus,
                                            onFocusStateChanged = { topNavHasFocus = it },
                                            onMoveDown = {
                                                val targetRequester = when (selectedTab) {
                                                    TopTab.HOME -> homeContentFocusRequester
                                                    TopTab.DISCOVER -> discoverContentFocusRequester
                                                    TopTab.SEARCH -> searchContentFocusRequester
                                                    TopTab.MY_LIST -> myListContentFocusRequester
                                                    TopTab.SETTINGS -> settingsContentFocusRequester
                                                }
                                                runCatching { targetRequester.requestFocus() }.isSuccess
                                            }
                                        )
                                    }
                                }

                                if (isCompact) {
                                    val hasAppUpdate = state.updateState is AppUpdateState.Available ||
                                        state.updateState is AppUpdateState.ReadyToInstall
                                    BottomNavBar(
                                        selectedTab = selectedTab,
                                        visibleTabs = visibleTabs,
                                        hasAppUpdate = hasAppUpdate,
                                        onSelectTab = { selectedTab = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showExitKidsPinModal) {
                ParentalPinModal(
                    title = "Sortir du profil Kids",
                    subtitle = "Entrez le code PIN à 4 chiffres (1234 par défaut).",
                    errorMessage = pinError,
                    isCompact = isCompact,
                    onCompletePin = { entered ->
                        if (stateHolder.verifyParentalPin(entered)) {
                            showExitKidsPinModal = false
                            pinError = null
                            currentRoute = AppRoute.MAIN_TABS
                            stateHolder.openProfileSwitcher()
                        } else {
                            pinError = "Code PIN incorrect"
                        }
                    },
                    onDismiss = {
                        showExitKidsPinModal = false
                        pinError = null
                    }
                )
            }

            if (state.pendingWatchNextPinRequest != null) {
                var watchNextPinError by remember(state.pendingWatchNextPinRequest) { mutableStateOf<String?>(null) }
                ParentalPinModal(
                    title = "Sortir du profil Kids",
                    subtitle = "Entrez le code PIN à 4 chiffres pour lancer ce titre.",
                    errorMessage = watchNextPinError,
                    isCompact = isCompact,
                    onCompletePin = { entered ->
                        if (stateHolder.verifyParentalPin(entered)) {
                            watchNextPinError = null
                            stateHolder.approvePendingWatchNextLaunch()
                        } else {
                            watchNextPinError = "Code PIN incorrect"
                        }
                    },
                    onDismiss = {
                        watchNextPinError = null
                        stateHolder.dismissPendingWatchNextLaunch()
                    }
                )
            }

            LoadingOverlay(
                visible = state.resolvingPlaybackMessage != null,
                message = state.resolvingPlaybackMessage.orEmpty()
            )

            if (exitConfirmPending && currentRoute == AppRoute.MAIN_TABS && state.activePlayback == null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (isCompact) 76.dp else 28.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xE618181D))
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Appuyez à nouveau sur Retour pour quitter",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            state.playbackBannerError?.let { errorMsg ->
                PlatformBackHandler { stateHolder.dismissPlaybackError() }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(if (isCompact) 16.dp else 32.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF2B1216))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorMsg,
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    FreeFlixButton(
                        onClick = { stateHolder.dismissPlaybackError() },
                        containerColor = FreeFlixColors.NetflixRed,
                        focusedContainerColor = Color.White,
                        contentColor = Color.White,
                        focusedContentColor = Color.Black
                    ) {
                        Text("OK", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
