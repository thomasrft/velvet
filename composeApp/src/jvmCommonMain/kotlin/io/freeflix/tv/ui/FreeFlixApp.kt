package io.freeflix.tv.ui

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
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
    var showExitKidsPinModal by remember { mutableStateOf(false) }
    var pinError by remember { mutableStateOf<String?>(null) }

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
                    FreeFlixPlayerScreen(
                        session = session,
                        settings = state.settings.effectiveUserSettingsFor(activeProfile),
                        okHttpClient = okHttpClient,
                        isCompact = isCompact,
                        onSyncProgress = { target, pos, dur ->
                            stateHolder.syncProgress(target, pos, dur)
                        },
                        onPlayPreviousEpisode = { target ->
                            stateHolder.playPreviousEpisode(target)
                        },
                        onPlayNextEpisode = { target ->
                            stateHolder.playNextEpisode(target)
                        },
                        onPlayEpisode = { target, episode ->
                            stateHolder.playSpecificEpisode(target, episode)
                        },
                        onClose = { stateHolder.closePlayer() }
                    )
                }

                currentRoute == AppRoute.DETAIL -> {
                    PlatformBackHandler {
                        stateHolder.dismissSourcePicker()
                        currentRoute = AppRoute.MAIN_TABS
                    }
                    DetailScreen(
                        state = state.detail,
                        isCompact = isCompact,
                        isPlaybackBusy = isPlaybackBusy,
                        trailerAutoplayMode = state.settings.trailerAutoplayMode,
                        onBack = {
                            stateHolder.dismissSourcePicker()
                            currentRoute = AppRoute.MAIN_TABS
                        },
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
                        onOpenSimilar = { preview ->
                            stateHolder.openDetail(preview.type, preview.id, preview)
                        }
                    )
                }

                else -> {
                    if (selectedTab != TopTab.HOME) {
                        PlatformBackHandler { selectedTab = TopTab.HOME }
                    }

                    val isPinLocked = activeProfile.isKids && state.settings.parentalPinEnabled
                    val topNavFocusRequester = remember { FocusRequester() }
                    val homeContentFocusRequester = remember { FocusRequester() }
                    var homeIsAtTop by remember { mutableStateOf(true) }
                    var topNavHasFocus by remember { mutableStateOf(false) }

                    val handleProfileClick = {
                        if (isPinLocked) {
                            pinError = null
                            showExitKidsPinModal = true
                        } else {
                            currentRoute = AppRoute.MAIN_TABS
                            stateHolder.openProfileSwitcher()
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (selectedTab) {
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
                                        onOpenDetail = { preview ->
                                            stateHolder.openDetail(preview.type, preview.id, preview)
                                            currentRoute = AppRoute.DETAIL
                                        },
                                        onToggleMyList = { preview ->
                                            stateHolder.toggleMyListFromPreview(preview)
                                        },
                                        contentFocusRequester = homeContentFocusRequester,
                                        onScrollStateChanged = { homeIsAtTop = it },
                                        onMoveUpToTopBar = {
                                            runCatching { topNavFocusRequester.requestFocus() }.isSuccess
                                        }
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
                                        onSurpriseClick = {
                                            stateHolder.pickSurpriseItem()?.let { preview ->
                                                stateHolder.openDetail(preview.type, preview.id, preview)
                                                currentRoute = AppRoute.DETAIL
                                            }
                                        },
                                        onOpenDetail = { preview ->
                                            stateHolder.openDetail(preview.type, preview.id, preview)
                                            currentRoute = AppRoute.DETAIL
                                        }
                                    )
                                }

                                TopTab.SEARCH -> {
                                    SearchScreen(
                                        state = state.search,
                                        isCompact = isCompact,
                                        onQueryChange = { stateHolder.updateSearchQuery(it) },
                                        onSearch = { stateHolder.executeSearch() },
                                        onOpenDetail = { preview ->
                                            stateHolder.openDetail(preview.type, preview.id, preview)
                                            currentRoute = AppRoute.DETAIL
                                        }
                                    )
                                }

                                TopTab.MY_LIST -> {
                                    MyListScreen(
                                        items = state.home.feed?.myList.orEmpty(),
                                        isCompact = isCompact,
                                        onOpenDetail = { preview ->
                                            stateHolder.openDetail(preview.type, preview.id, preview)
                                            currentRoute = AppRoute.DETAIL
                                        }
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
                                        onSetAutoSubsFrench = { stateHolder.setAutoSubtitlesFrench(it) },
                                        onSetTrailerAutoplayMode = { stateHolder.setTrailerAutoplayMode(it) },
                                        onSetParentalPinEnabled = { stateHolder.setParentalPinEnabled(it) },
                                        onChangeParentalPin = { stateHolder.setParentalPin(it) },
                                        onSwitchProfile = {
                                            currentRoute = AppRoute.MAIN_TABS
                                            stateHolder.openProfileSwitcher()
                                        },
                                        onRefreshAddons = {
                                            stateHolder.refreshHome(forceRefresh = true)
                                            selectedTab = TopTab.HOME
                                        },
                                        onLogout = {
                                            currentRoute = AppRoute.MAIN_TABS
                                            selectedTab = TopTab.HOME
                                            stateHolder.logout()
                                        }
                                    )
                                }
                            }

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
                                    onSelectTab = { selectedTab = it },
                                    onProfileClick = handleProfileClick,
                                    modifier = Modifier.align(Alignment.TopCenter),
                                    firstTabFocusRequester = topNavFocusRequester,
                                    canFocus = topNavHasFocus || selectedTab != TopTab.HOME || homeIsAtTop,
                                    onFocusStateChanged = { topNavHasFocus = it },
                                    onMoveDown = if (selectedTab == TopTab.HOME && state.home.feed != null) {
                                        { runCatching { homeContentFocusRequester.requestFocus() }.isSuccess }
                                    } else null
                                )
                            }
                        }

                        if (isCompact) {
                            BottomNavBar(
                                selectedTab = selectedTab,
                                visibleTabs = visibleTabs,
                                onSelectTab = { selectedTab = it }
                            )
                        }
                    }
                }
            }

            if (showExitKidsPinModal) {
                PlatformBackHandler {
                    showExitKidsPinModal = false
                    pinError = null
                }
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

            LoadingOverlay(
                visible = state.resolvingPlaybackMessage != null,
                message = state.resolvingPlaybackMessage.orEmpty()
            )

            state.playbackBannerError?.let { errorMsg ->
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
