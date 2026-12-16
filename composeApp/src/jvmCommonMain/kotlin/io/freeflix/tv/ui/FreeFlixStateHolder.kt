package io.freeflix.tv.ui

import io.freeflix.tv.data.api.AppUpdateChecker
import io.freeflix.tv.data.api.AppUpdateState
import io.freeflix.tv.data.api.LinkPollState
import io.freeflix.tv.data.api.NoOpAppUpdater
import io.freeflix.tv.data.api.PlatformAppUpdater
import io.freeflix.tv.data.api.suspendRunCatching
import io.freeflix.tv.data.domain.CsvImportState
import io.freeflix.tv.data.domain.DiscoverMediaFilter
import io.freeflix.tv.data.domain.KidsContentFilter
import io.freeflix.tv.data.domain.StreamAvailabilityFilter
import io.freeflix.tv.data.domain.StreamingPlatform
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LinkCodeResult
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.model.StreamOption
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.prefs.AutoFrameRateMode
import io.freeflix.tv.data.prefs.DolbyVisionPolicy
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.PreferredQuality
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.AvailabilityScanProgress
import io.freeflix.tv.data.repository.DiscoverFeedData
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.data.repository.HomeFeedData
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.data.watchnext.NoOpWatchNextPublisher
import io.freeflix.tv.data.watchnext.WatchNextLaunchRequest
import io.freeflix.tv.data.watchnext.WatchNextPublisher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LoginUiState(
    val isLoadingCode: Boolean = false,
    val linkCode: LinkCodeResult? = null,
    val isLoggingIn: Boolean = false,
    val errorMessage: String? = null
)

data class HomeUiState(
    val isLoading: Boolean = false,
    val feed: HomeFeedData? = null,
    val availabilityScan: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null,
    val errorMessage: String? = null
)

data class DetailUiState(
    val isLoading: Boolean = false,
    val detail: MetaDetail? = null,
    val isInMyList: Boolean = false,
    val libraryItem: LibraryItem? = null,
    val watchedVideoIds: Set<String> = emptySet(),
    val isMovieWatched: Boolean = false,
    val isInContinueWatching: Boolean = false,
    val similarItems: List<MetaPreview> = emptyList(),
    val errorMessage: String? = null,
    val sourcePickerOptions: List<StreamOption>? = null
)

data class DiscoverUiState(
    val isLoading: Boolean = false,
    val mediaFilter: DiscoverMediaFilter = DiscoverMediaFilter.ALL,
    val selectedGenre: String? = null,
    val isLoadingGenre: Boolean = false,
    val selectedPlatform: StreamingPlatform? = null,
    val isLoadingPlatform: Boolean = false,
    val feed: DiscoverFeedData? = null,
    val genreMovies: List<MetaPreview> = emptyList(),
    val genreSeries: List<MetaPreview> = emptyList(),
    val platformMovies: List<MetaPreview> = emptyList(),
    val platformSeries: List<MetaPreview> = emptyList(),
    val availabilityScan: AvailabilityScanProgress? = null,
    val genreAvailabilityScan: AvailabilityScanProgress? = null,
    val platformAvailabilityScan: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null,
    val errorMessage: String? = null
)

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val movies: List<MetaPreview> = emptyList(),
    val series: List<MetaPreview> = emptyList(),
    val rawMovies: List<MetaPreview> = emptyList(),
    val rawSeries: List<MetaPreview> = emptyList(),
    val verifiedAvailableKeys: Set<String> = emptySet(),
    val verifiedUnavailableKeys: Set<String> = emptySet(),
    val hideUnavailableResults: Boolean = false,
    val hasSearched: Boolean = false,
    val availabilityScan: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null,
    val hiddenByFilterCount: Int = 0
) {
    val displayedMovies: List<MetaPreview>
        get() {
            val base = rawMovies.ifEmpty { movies }
            return if (hideUnavailableResults && verifiedUnavailableKeys.isNotEmpty()) {
                base.filterNot {
                    StreamAvailabilityFilter.canonicalAvailabilityKey(it.type, it.id, it.imdbId) in verifiedUnavailableKeys
                }
            } else {
                base
            }
        }

    val displayedSeries: List<MetaPreview>
        get() {
            val base = rawSeries.ifEmpty { series }
            return if (hideUnavailableResults && verifiedUnavailableKeys.isNotEmpty()) {
                base.filterNot {
                    StreamAvailabilityFilter.canonicalAvailabilityKey(it.type, it.id, it.imdbId) in verifiedUnavailableKeys
                }
            } else {
                base
            }
        }
}

private data class PrefetchedEpisode(
    val profileId: String,
    val itemId: String,
    val videoId: String,
    val target: ResolvedPlaybackTarget
)

data class PlaybackSession(
    val target: ResolvedPlaybackTarget,
    val initialStreamIndex: Int = 0
)

data class AppUiState(
    val isInitialized: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val activeProfile: UserProfile? = null,
    val login: LoginUiState = LoginUiState(),
    val home: HomeUiState = HomeUiState(),
    val discover: DiscoverUiState = DiscoverUiState(),
    val detail: DetailUiState = DetailUiState(),
    val search: SearchUiState = SearchUiState(),
    val resolvingPlaybackMessage: String? = null,
    val playbackBannerError: String? = null,
    val activePlayback: PlaybackSession? = null,
    val pendingWatchNextPinRequest: WatchNextLaunchRequest? = null,
    val updateState: AppUpdateState = AppUpdateState.Idle,
    val csvImportState: CsvImportState = CsvImportState.Idle
)

class FreeFlixStateHolder(
    private val repository: FreeFlixRepository,
    private val watchNextPublisher: WatchNextPublisher = NoOpWatchNextPublisher,
    private val updateChecker: AppUpdateChecker? = null,
    private val appUpdater: PlatformAppUpdater = NoOpAppUpdater,
    mainDispatcher: CoroutineDispatcher = Dispatchers.Main
) {
    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val currentAppVersionName: String
        get() = appUpdater.currentVersionName

    val supportsInAppApkInstall: Boolean
        get() = appUpdater.supportsInAppApkInstall

    private var linkPollingJob: Job? = null
    private var castEnrichJob: Job? = null
    private var skipSegmentJob: Job? = null
    private var homeJob: Job? = null
    private var discoverJob: Job? = null
    private var genreJob: Job? = null
    private var platformJob: Job? = null
    private var searchJob: Job? = null
    private var similarJob: Job? = null
    private var detailJob: Job? = null
    private var playbackResolveJob: Job? = null
    private var nextEpisodePrefetchJob: Job? = null
    private var updateJob: Job? = null
    private var csvImportJob: Job? = null
    private var hasAutoCheckedUpdates = false
    private var prefetchedNextEpisode: PrefetchedEpisode? = null
    private var pendingSourcePickerTarget: ResolvedPlaybackTarget? = null
    private var pendingWatchNextRequest: WatchNextLaunchRequest? = null

    init {
        scope.launch {
            repository.settingsFlow.collect { settings ->
                val wasLoggedIn = _uiState.value.settings.authKey != null
                val isLoggedIn = settings.authKey != null
                _uiState.update {
                    it.copy(
                        isInitialized = true,
                        settings = settings
                    )
                }
                if (!wasLoggedIn && isLoggedIn) {
                    stopLinkPolling()
                }
                if (!hasAutoCheckedUpdates && settings.updateSourceUrl.isNotBlank()) {
                    hasAutoCheckedUpdates = true
                    checkForUpdates(silent = true)
                }
                if (isLoggedIn && pendingWatchNextRequest != null) {
                    val pending = pendingWatchNextRequest
                    pendingWatchNextRequest = null
                    if (pending != null) {
                        executeWatchNextLaunch(pending)
                    }
                }
            }
        }
    }

    fun handleWatchNextLaunch(request: WatchNextLaunchRequest) {
        val state = _uiState.value
        if (state.isInitialized && !state.settings.authKey.isNullOrBlank()) {
            executeWatchNextLaunch(request)
        } else {
            pendingWatchNextRequest = request
        }
    }

    private fun executeWatchNextLaunch(request: WatchNextLaunchRequest, pinVerified: Boolean = false) {
        val state = _uiState.value
        val profile = state.settings.profiles.firstOrNull { it.id == request.profileId }
            ?: DefaultProfiles.byId(request.profileId)
            ?: DefaultProfiles.PRIMARY
        if (!pinVerified &&
            state.activeProfile?.isKids == true &&
            state.settings.parentalPinEnabled &&
            !profile.isKids
        ) {
            _uiState.update { it.copy(pendingWatchNextPinRequest = request) }
            return
        }
        cancelProfileJobs()
        _uiState.update {
            it.copy(
                activeProfile = profile,
                activePlayback = null,
                resolvingPlaybackMessage = null,
                pendingWatchNextPinRequest = null,
                home = HomeUiState(isLoading = true),
                discover = DiscoverUiState(),
                detail = DetailUiState(),
                search = SearchUiState(),
                playbackBannerError = null
            )
        }
        refreshHome(forceRefresh = false)

        val explicitEpisode = if (
            request.type == "series" &&
            !request.videoId.isNullOrBlank() &&
            request.season > 0 &&
            request.episode > 0
        ) {
            EpisodeVideo(
                id = request.videoId,
                title = null,
                season = request.season,
                episode = request.episode
            )
        } else null

        launchOneClickPlayback(
            itemId = request.itemId,
            type = request.type,
            title = request.title,
            posterUrl = request.posterUrl,
            backdropUrl = request.backdropUrl,
            episode = explicitEpisode,
            resumeOffsetFallbackMs = request.resumeOffsetMs
        )
    }

    fun approvePendingWatchNextLaunch() {
        val pending = _uiState.value.pendingWatchNextPinRequest ?: return
        _uiState.update { it.copy(pendingWatchNextPinRequest = null) }
        executeWatchNextLaunch(pending, pinVerified = true)
    }

    fun dismissPendingWatchNextLaunch() {
        _uiState.update { it.copy(pendingWatchNextPinRequest = null) }
    }

    private fun currentProfile(): UserProfile =
        _uiState.value.activeProfile
            ?: _uiState.value.settings.profiles.firstOrNull()
            ?: DefaultProfiles.PRIMARY

    fun selectProfile(profile: UserProfile) {
        cancelProfileJobs()
        _uiState.update {
            it.copy(
                activeProfile = profile,
                activePlayback = null,
                resolvingPlaybackMessage = null,
                pendingWatchNextPinRequest = null,
                home = HomeUiState(isLoading = true),
                discover = DiscoverUiState(),
                detail = DetailUiState(),
                search = SearchUiState(),
                playbackBannerError = null,
                csvImportState = CsvImportState.Idle
            )
        }
        refreshHome(forceRefresh = false)
    }

    fun openProfileSwitcher() {
        cancelProfileJobs()
        _uiState.update {
            it.copy(
                activeProfile = null,
                activePlayback = null,
                resolvingPlaybackMessage = null,
                pendingWatchNextPinRequest = null,
                detail = DetailUiState(),
                search = SearchUiState(),
                csvImportState = CsvImportState.Idle
            )
        }
    }

    fun verifyParentalPin(inputPin: String): Boolean {
        return inputPin == _uiState.value.settings.parentalPin
    }

    fun setParentalPin(pin: String) {
        scope.launch { repository.updateParentalPin(pin) }
    }

    fun setParentalPinEnabled(enabled: Boolean) {
        scope.launch { repository.updateParentalPinEnabled(enabled) }
    }

    fun addProfile(name: String, isKids: Boolean, avatarColorHex: Long) {
        val trimmed = name.trim().take(24)
        if (trimmed.isBlank()) return
        val current = _uiState.value.settings.profiles
        if (current.size >= 6) return
        val newProfile = UserProfile(
            id = "profile_${System.currentTimeMillis()}",
            name = trimmed,
            isKids = isKids,
            avatarColorHex = avatarColorHex,
            syncWithStremioCloud = false
        )
        scope.launch { repository.saveProfiles(current + newProfile) }
    }

    fun updateProfile(profileId: String, newName: String, isKids: Boolean, avatarColorHex: Long) {
        val trimmed = newName.trim().take(24)
        if (trimmed.isBlank()) return
        val current = _uiState.value.settings.profiles
        val updated = current.map { existing ->
            if (existing.id == profileId) {
                existing.copy(
                    name = trimmed,
                    isKids = if (existing.syncWithStremioCloud) false else isKids,
                    avatarColorHex = avatarColorHex
                )
            } else {
                existing
            }
        }
        scope.launch { repository.saveProfiles(updated) }
    }

    fun deleteProfile(profileId: String) {
        val current = _uiState.value.settings.profiles
        if (current.size <= 1) return
        val target = current.firstOrNull { it.id == profileId } ?: return
        if (target.syncWithStremioCloud) return
        scope.launch { repository.saveProfiles(current.filterNot { it.id == profileId }) }
    }

    fun startLinkFlow() {
        stopLinkPolling()
        linkPollingJob = scope.launch {
            _uiState.update {
                it.copy(login = it.login.copy(isLoadingCode = true, errorMessage = null))
            }
            val codeResult = suspendRunCatching { repository.createLinkCode() }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            login = it.login.copy(
                                isLoadingCode = false,
                                errorMessage = err.message ?: "Erreur de connexion à Stremio"
                            )
                        )
                    }
                }
                .getOrNull() ?: return@launch

            _uiState.update {
                it.copy(
                    login = it.login.copy(
                        isLoadingCode = false,
                        linkCode = codeResult,
                        errorMessage = null
                    )
                )
            }

            val deadlineMs = System.currentTimeMillis() + 5 * 60_000L
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(3_000L)
                when (suspendRunCatching { repository.pollLinkCode(codeResult.code) }.getOrNull()) {
                    is LinkPollState.Authorized -> return@launch
                    is LinkPollState.Expired -> {
                        _uiState.update {
                            it.copy(
                                login = it.login.copy(
                                    errorMessage = "Code expiré. Cliquez sur « Nouveau code »."
                                )
                            )
                        }
                        return@launch
                    }
                    else -> Unit
                }
            }
            if (isActive) {
                _uiState.update {
                    it.copy(
                        login = it.login.copy(
                            errorMessage = "Code expiré. Cliquez sur « Nouveau code »."
                        )
                    )
                }
            }
        }
    }

    fun stopLinkPolling() {
        linkPollingJob?.cancel()
        linkPollingJob = null
    }

    fun loginWithEmail(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _uiState.update {
                it.copy(login = it.login.copy(errorMessage = "Entrez votre email et mot de passe Stremio."))
            }
            return
        }
        scope.launch {
            _uiState.update {
                it.copy(login = it.login.copy(isLoggingIn = true, errorMessage = null))
            }
            suspendRunCatching { repository.loginWithPassword(email, password) }
                .onSuccess {
                    _uiState.update { it.copy(login = LoginUiState()) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            login = it.login.copy(
                                isLoggingIn = false,
                                errorMessage = err.message ?: "Connexion impossible"
                            )
                        )
                    }
                }
        }
    }

    fun logout() {
        scope.launch {
            stopLinkPolling()
            cancelProfileJobs()
            pendingWatchNextRequest = null
            pendingSourcePickerTarget = null
            prefetchedNextEpisode = null
            watchNextPublisher.clearAll()
            repository.logout()
            _uiState.update {
                AppUiState(
                    isInitialized = true,
                    settings = it.settings.copy(authKey = null, userEmail = null),
                    activeProfile = null
                )
            }
        }
    }

    fun refreshHome(forceRefresh: Boolean = false) {
        val profile = currentProfile()
        homeJob?.cancel()
        homeJob = scope.launch {
            _uiState.update {
                it.copy(
                    home = it.home.copy(
                        isLoading = true,
                        availabilityScan = null,
                        errorMessage = null
                    )
                )
            }
            var watchNextSynced = false
            repository.observeHomeFeed(profile, forceRefresh)
                .catch { err ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                home = it.home.copy(
                                    isLoading = false,
                                    availabilityScan = null,
                                    errorMessage = err.message ?: "Impossible de charger votre accueil Stremio"
                                )
                            )
                        }
                    }
                }
                .collect { emission ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                home = HomeUiState(
                                    isLoading = false,
                                    feed = emission.feed,
                                    availabilityScan = emission.scanProgress,
                                    activeFilterLabel = emission.activeFilterLabel
                                )
                            )
                        }
                    }
                    if (!watchNextSynced) {
                        watchNextSynced = true
                        launch {
                            watchNextPublisher.syncProfileContinueWatching(profile, emission.feed.continueWatching)
                        }
                    }
                }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(search = it.search.copy(query = query)) }
    }

    fun executeSearch(queryOverride: String? = null) {
        val profile = currentProfile()
        val q = (queryOverride ?: _uiState.value.search.query).trim()
        if (q.isBlank()) return
        searchJob?.cancel()
        searchJob = scope.launch {
            _uiState.update {
                it.copy(
                    search = it.search.copy(
                        query = q,
                        isSearching = true,
                        verifiedAvailableKeys = emptySet(),
                        verifiedUnavailableKeys = emptySet(),
                        hideUnavailableResults = false,
                        availabilityScan = null,
                        hiddenByFilterCount = 0
                    )
                )
            }
            repository.observeSearch(profile, q)
                .catch {
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                search = it.search.copy(
                                    isSearching = false,
                                    movies = emptyList(),
                                    series = emptyList(),
                                    rawMovies = emptyList(),
                                    rawSeries = emptyList(),
                                    verifiedAvailableKeys = emptySet(),
                                    verifiedUnavailableKeys = emptySet(),
                                    hideUnavailableResults = false,
                                    hasSearched = true,
                                    availabilityScan = null,
                                    hiddenByFilterCount = 0
                                )
                            )
                        }
                    }
                }
                .collect { emission ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                search = it.search.copy(
                                    isSearching = false,
                                    movies = emission.movies,
                                    series = emission.series,
                                    rawMovies = emission.rawMovies,
                                    rawSeries = emission.rawSeries,
                                    verifiedAvailableKeys = emission.verifiedAvailableKeys,
                                    verifiedUnavailableKeys = emission.verifiedUnavailableKeys,
                                    hasSearched = true,
                                    availabilityScan = emission.scanProgress,
                                    activeFilterLabel = emission.activeFilterLabel,
                                    hiddenByFilterCount = emission.hiddenByFilterCount
                                )
                            )
                        }
                    }
                }
        }
    }

    fun setSearchHideUnavailableResults(hide: Boolean) {
        _uiState.update { it.copy(search = it.search.copy(hideUnavailableResults = hide)) }
    }

    fun openDetail(type: String, id: String, preview: MetaPreview? = null) {
        val profile = currentProfile()
        similarJob?.cancel()
        detailJob?.cancel()
        pendingSourcePickerTarget = null
        detailJob = scope.launch {
            val initialDetail = preview?.let {
                MetaDetail(
                    id = it.id,
                    type = it.type,
                    name = it.name,
                    poster = it.poster,
                    background = it.background,
                    logo = it.logo,
                    description = it.description,
                    releaseInfo = it.releaseInfo,
                    imdbRating = it.imdbRating,
                    genres = it.genres
                )
            }
            val initialLib = repository.getLibraryProgressItem(profile, id)
            val initialWatched = repository.getWatchedVideoIds(profile, id)
            _uiState.update {
                it.copy(
                    detail = DetailUiState(
                        isLoading = true,
                        detail = initialDetail,
                        isInMyList = repository.isInMyList(profile, id),
                        libraryItem = initialLib,
                        watchedVideoIds = initialWatched,
                        isMovieWatched = type == "movie" && id in initialWatched,
                        isInContinueWatching = initialLib?.let { item ->
                            WatchedStateHelper.isContinueWatchingEligible(item)
                        } == true
                    )
                )
            }
            val fetched = suspendRunCatching { repository.loadMetaDetail(type, id) }.getOrNull()
            if (_uiState.value.activeProfile?.id != profile.id) return@launch
            val resolvedDetail = fetched ?: initialDetail

            if (profile.isKids && resolvedDetail != null && !KidsContentFilter.isKidSafe(resolvedDetail)) {
                _uiState.update {
                    it.copy(
                        detail = DetailUiState(
                            isLoading = false,
                            detail = null,
                            errorMessage = "Ce contenu n'est pas disponible dans le profil Kids."
                        )
                    )
                }
                return@launch
            }

            val libItem = repository.getLibraryProgressItem(profile, id)
            val watchedIds = repository.getWatchedVideoIds(profile, id)
            _uiState.update {
                it.copy(
                    detail = it.detail.copy(
                        isLoading = false,
                        detail = resolvedDetail,
                        isInMyList = repository.isInMyList(profile, id),
                        libraryItem = libItem,
                        watchedVideoIds = watchedIds,
                        isMovieWatched = type == "movie" && id in watchedIds,
                        isInContinueWatching = libItem?.let { item ->
                            WatchedStateHelper.isContinueWatchingEligible(item)
                        } == true,
                        errorMessage = if (resolvedDetail == null) {
                            "Détails indisponibles"
                        } else null
                    )
                )
            }
            if (resolvedDetail != null) {
                similarJob = launch {
                    repository.observeSimilarTitles(profile, resolvedDetail)
                        .catch { /* keep empty similar items */ }
                        .collect { emission ->
                            _uiState.update { state ->
                                if (state.detail.detail?.id != resolvedDetail.id || state.activeProfile?.id != profile.id) state
                                else state.copy(detail = state.detail.copy(similarItems = emission.items))
                            }
                        }
                }
            }
        }
    }

    fun toggleDetailWatched(detail: MetaDetail, episode: EpisodeVideo? = null) {
        val profile = currentProfile()
        scope.launch {
            if (detail.type == "series" && episode != null) {
                repository.toggleEpisodeWatched(profile, detail, episode)
            } else {
                repository.toggleMovieWatched(profile, detail)
            }
            refreshActiveDetailProgress(profile, detail.id)
            syncHomeLibraryRowsInPlace(profile)
        }
    }

    fun removeFromContinueWatching(detail: MetaDetail) {
        val profile = currentProfile()
        scope.launch {
            repository.removeFromContinueWatching(profile, detail.id)
            refreshActiveDetailProgress(profile, detail.id)
            syncHomeLibraryRowsInPlace(profile)
        }
    }

    private fun syncHomeLibraryRowsInPlace(profile: UserProfile) {
        val state = _uiState.value
        val feed = state.home.feed
        if (state.activeProfile?.id == profile.id && feed != null) {
            val (cw, list) = repository.currentHomeLibrarySnapshot(profile)
            _uiState.update { current ->
                val curFeed = current.home.feed
                if (current.activeProfile?.id == profile.id && curFeed != null) {
                    current.copy(
                        home = current.home.copy(
                            feed = curFeed.copy(
                                continueWatching = cw,
                                myList = list
                            )
                        )
                    )
                } else current
            }
            scope.launch {
                watchNextPublisher.syncProfileContinueWatching(profile, cw)
            }
        } else {
            refreshHome(forceRefresh = false)
        }
    }

    private fun refreshActiveDetailProgress(profile: UserProfile, itemId: String) {
        val libItem = repository.getLibraryProgressItem(profile, itemId)
        val watchedIds = repository.getWatchedVideoIds(profile, itemId)
        _uiState.update { state ->
            val currentDetail = state.detail.detail ?: return@update state
            if (currentDetail.id != itemId) return@update state
            state.copy(
                detail = state.detail.copy(
                    isInMyList = repository.isInMyList(profile, itemId),
                    libraryItem = libItem,
                    watchedVideoIds = watchedIds,
                    isMovieWatched = currentDetail.type == "movie" && itemId in watchedIds,
                    isInContinueWatching = libItem?.let { WatchedStateHelper.isContinueWatchingEligible(it) } == true
                )
            )
        }
    }

    fun loadDiscoverIfNeeded() {
        val current = _uiState.value.discover
        if (current.feed == null && !current.isLoading) {
            refreshDiscover()
        }
    }

    fun refreshDiscover() {
        val profile = currentProfile()
        discoverJob?.cancel()
        discoverJob = scope.launch {
            _uiState.update {
                it.copy(
                    discover = it.discover.copy(
                        isLoading = true,
                        availabilityScan = null,
                        errorMessage = null
                    )
                )
            }
            repository.observeDiscoverFeed(profile)
                .catch { err ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                discover = it.discover.copy(
                                    isLoading = false,
                                    availabilityScan = null,
                                    errorMessage = err.message ?: "Impossible de charger les suggestions"
                                )
                            )
                        }
                    }
                }
                .collect { emission ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                discover = it.discover.copy(
                                    isLoading = false,
                                    feed = emission.feed,
                                    availabilityScan = emission.scanProgress,
                                    activeFilterLabel = emission.activeFilterLabel,
                                    errorMessage = null
                                )
                            )
                        }
                    }
                }
        }
    }

    fun setDiscoverFilter(filter: DiscoverMediaFilter) {
        _uiState.update { it.copy(discover = it.discover.copy(mediaFilter = filter)) }
    }

    fun selectDiscoverGenre(genre: String?) {
        val profile = currentProfile()
        genreJob?.cancel()
        platformJob?.cancel()
        _uiState.update {
            it.copy(
                discover = it.discover.copy(
                    selectedGenre = genre,
                    isLoadingGenre = genre != null,
                    genreAvailabilityScan = null,
                    genreMovies = if (genre == null) emptyList() else it.discover.genreMovies,
                    genreSeries = if (genre == null) emptyList() else it.discover.genreSeries,
                    selectedPlatform = null,
                    isLoadingPlatform = false,
                    platformAvailabilityScan = null,
                    platformMovies = emptyList(),
                    platformSeries = emptyList()
                )
            )
        }
        if (genre == null) return
        genreJob = scope.launch {
            repository.observeGenreDiscover(profile, genre)
                .catch {
                    _uiState.update { state ->
                        if (state.discover.selectedGenre != genre || currentProfile().id != profile.id) state
                        else state.copy(
                            discover = state.discover.copy(
                                isLoadingGenre = false,
                                genreAvailabilityScan = null,
                                genreMovies = emptyList(),
                                genreSeries = emptyList()
                            )
                        )
                    }
                }
                .collect { emission ->
                    _uiState.update { state ->
                        if (state.discover.selectedGenre != genre || currentProfile().id != profile.id) state
                        else state.copy(
                            discover = state.discover.copy(
                                isLoadingGenre = false,
                                genreMovies = emission.movies,
                                genreSeries = emission.series,
                                genreAvailabilityScan = emission.scanProgress,
                                activeFilterLabel = emission.activeFilterLabel ?: state.discover.activeFilterLabel
                            )
                        )
                    }
                }
        }
    }

    fun selectDiscoverPlatform(platform: StreamingPlatform?) {
        val profile = currentProfile()
        platformJob?.cancel()
        genreJob?.cancel()
        _uiState.update {
            it.copy(
                discover = it.discover.copy(
                    selectedPlatform = platform,
                    isLoadingPlatform = platform != null,
                    platformAvailabilityScan = null,
                    platformMovies = if (platform == null) emptyList() else it.discover.platformMovies,
                    platformSeries = if (platform == null) emptyList() else it.discover.platformSeries,
                    selectedGenre = null,
                    isLoadingGenre = false,
                    genreAvailabilityScan = null,
                    genreMovies = emptyList(),
                    genreSeries = emptyList()
                )
            )
        }
        if (platform == null) return
        platformJob = scope.launch {
            repository.observePlatformDiscover(profile, platform)
                .catch {
                    _uiState.update { state ->
                        if (state.discover.selectedPlatform != platform || currentProfile().id != profile.id) state
                        else state.copy(
                            discover = state.discover.copy(
                                isLoadingPlatform = false,
                                platformAvailabilityScan = null,
                                platformMovies = emptyList(),
                                platformSeries = emptyList()
                            )
                        )
                    }
                }
                .collect { emission ->
                    _uiState.update { state ->
                        if (state.discover.selectedPlatform != platform || currentProfile().id != profile.id) state
                        else state.copy(
                            discover = state.discover.copy(
                                isLoadingPlatform = false,
                                platformMovies = emission.movies,
                                platformSeries = emission.series,
                                platformAvailabilityScan = emission.scanProgress,
                                activeFilterLabel = emission.activeFilterLabel ?: state.discover.activeFilterLabel
                            )
                        )
                    }
                }
        }
    }

    fun pickSurpriseItem(): MetaPreview? {
        val disc = _uiState.value.discover
        val feed = disc.feed
        val pool = when {
            disc.selectedPlatform != null -> when (disc.mediaFilter) {
                DiscoverMediaFilter.ALL -> disc.platformMovies + disc.platformSeries
                DiscoverMediaFilter.MOVIES -> disc.platformMovies
                DiscoverMediaFilter.SERIES -> disc.platformSeries
            }
            disc.selectedGenre != null -> when (disc.mediaFilter) {
                DiscoverMediaFilter.ALL -> disc.genreMovies + disc.genreSeries
                DiscoverMediaFilter.MOVIES -> disc.genreMovies
                DiscoverMediaFilter.SERIES -> disc.genreSeries
            }
            feed == null -> emptyList()
            disc.mediaFilter == DiscoverMediaFilter.MOVIES ->
                feed.forYouItems.filter { it.type == "movie" } +
                    feed.platformTrendingMovies + feed.topMovies + feed.newReleasesMovies
            disc.mediaFilter == DiscoverMediaFilter.SERIES ->
                feed.forYouItems.filter { it.type == "series" } +
                    feed.platformTrendingSeries + feed.topSeries + feed.newReleasesSeries
            else -> feed.forYouItems + feed.platformTrendingMovies +
                feed.platformTrendingSeries + feed.topMovies + feed.topSeries + feed.newReleasesMovies
        }
        return pool.distinctBy { it.id }.randomOrNull()
    }

    fun toggleMyList(detail: MetaDetail) {
        val profile = currentProfile()
        scope.launch {
            val saved = suspendRunCatching { repository.toggleMyList(profile, detail) }.getOrNull()
                ?: return@launch
            _uiState.update { state ->
                if (state.detail.detail?.id == detail.id && state.activeProfile?.id == profile.id) {
                    state.copy(detail = state.detail.copy(isInMyList = saved))
                } else {
                    state
                }
            }
            syncHomeLibraryRowsInPlace(profile)
        }
    }

    fun toggleMyListFromPreview(preview: MetaPreview) {
        toggleMyList(
            MetaDetail(
                id = preview.id,
                type = preview.type,
                name = preview.name,
                poster = preview.poster,
                background = preview.background,
                logo = preview.logo,
                description = preview.description,
                releaseInfo = preview.releaseInfo,
                imdbRating = preview.imdbRating,
                genres = preview.genres
            )
        )
    }

    fun isInMyList(itemId: String): Boolean = repository.isInMyList(currentProfile(), itemId)

    fun launchOneClickPlayback(
        itemId: String,
        type: String,
        title: String,
        posterUrl: String?,
        backdropUrl: String?,
        episode: EpisodeVideo? = null,
        showSourcePickerOnly: Boolean = false,
        resumeOffsetFallbackMs: Long = 0L,
        preferredBingeGroup: String? = null
    ) {
        val profile = currentProfile()
        nextEpisodePrefetchJob?.cancel()
        playbackResolveJob?.cancel()
        prefetchedNextEpisode = null
        playbackResolveJob = scope.launch {
            val effective = _uiState.value.settings.forProfile(profile)
            val label = "${effective.preferredQuality.label} · ${effective.preferredAudioMode.label}"
            _uiState.update {
                it.copy(
                    resolvingPlaybackMessage = "Recherche du meilleur flux ($label)…",
                    playbackBannerError = null
                )
            }
            suspendRunCatching {
                repository.resolveOneClickPlayback(
                    profile = profile,
                    itemId = itemId,
                    type = type,
                    fallbackTitle = title,
                    fallbackPoster = posterUrl,
                    fallbackBackdrop = backdropUrl,
                    explicitEpisode = episode,
                    resumeOffsetFallbackMs = resumeOffsetFallbackMs,
                    preferredBingeGroup = preferredBingeGroup
                )
            }.onSuccess { target ->
                if (_uiState.value.activeProfile?.id != profile.id) {
                    _uiState.update { it.copy(resolvingPlaybackMessage = null) }
                    return@launch
                }
                val options = target.streams.options
                if (options.isEmpty()) {
                    pendingSourcePickerTarget = null
                    val queriedLabel = target.streams.queriedAddons.joinToString(", ")
                    val reason = when {
                        target.streams.queriedAddons.isEmpty() ->
                            "Aucun addon de flux compatible avec cet identifiant (${target.videoId})."
                        target.streams.skippedP2pCount > 0 ->
                            "Aucun flux Debrid HTTP trouvé via $queriedLabel (${target.streams.skippedP2pCount} flux torrent P2P ignorés). Vérifiez votre addon Debrid sur Stremio."
                        else ->
                            "Aucun flux trouvé via $queriedLabel."
                    }
                    _uiState.update {
                        it.copy(
                            resolvingPlaybackMessage = null,
                            playbackBannerError = reason
                        )
                    }
                } else if (showSourcePickerOnly) {
                    pendingSourcePickerTarget = target
                    _uiState.update {
                        it.copy(
                            resolvingPlaybackMessage = null,
                            detail = it.detail.copy(sourcePickerOptions = options)
                        )
                    }
                } else {
                    pendingSourcePickerTarget = null
                    _uiState.update {
                        it.copy(
                            resolvingPlaybackMessage = null,
                            playbackBannerError = null,
                            detail = it.detail.copy(sourcePickerOptions = null),
                            activePlayback = PlaybackSession(target = target, initialStreamIndex = 0)
                        )
                    }
                    startCastEnrichment(target)
                    startSkipSegmentEnrichment(target)
                }
            }.onFailure { err ->
                pendingSourcePickerTarget = null
                if (_uiState.value.activeProfile?.id != profile.id) {
                    _uiState.update { it.copy(resolvingPlaybackMessage = null) }
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        resolvingPlaybackMessage = null,
                        playbackBannerError = err.message ?: "Erreur lors de la recherche de flux"
                    )
                }
            }
        }
    }

    fun startPlaybackWithChosenSource(
        itemId: String,
        type: String,
        title: String,
        posterUrl: String?,
        backdropUrl: String?,
        episode: EpisodeVideo?,
        chosenIndex: Int
    ) {
        val cachedTarget = pendingSourcePickerTarget
        pendingSourcePickerTarget = null
        if (cachedTarget != null &&
            cachedTarget.itemId == itemId &&
            (episode == null || cachedTarget.videoId == episode.id) &&
            cachedTarget.streams.options.isNotEmpty()
        ) {
            val safeIdx = chosenIndex.coerceIn(0, cachedTarget.streams.options.lastIndex)
            recordChosenStreamSource(itemId, type, cachedTarget.streams.options[safeIdx])
            _uiState.update {
                it.copy(
                    resolvingPlaybackMessage = null,
                    playbackBannerError = null,
                    detail = it.detail.copy(sourcePickerOptions = null),
                    activePlayback = PlaybackSession(target = cachedTarget, initialStreamIndex = safeIdx)
                )
            }
            startCastEnrichment(cachedTarget)
            startSkipSegmentEnrichment(cachedTarget)
            return
        }

        val profile = currentProfile()
        playbackResolveJob?.cancel()
        playbackResolveJob = scope.launch {
            _uiState.update {
                it.copy(
                    resolvingPlaybackMessage = "Lancement de la source…",
                    detail = it.detail.copy(sourcePickerOptions = null)
                )
            }
            suspendRunCatching {
                repository.resolveOneClickPlayback(
                    profile = profile,
                    itemId = itemId,
                    type = type,
                    fallbackTitle = title,
                    fallbackPoster = posterUrl,
                    fallbackBackdrop = backdropUrl,
                    explicitEpisode = episode
                )
            }.onSuccess { target ->
                if (_uiState.value.activeProfile?.id != profile.id) {
                    _uiState.update { it.copy(resolvingPlaybackMessage = null) }
                    return@launch
                }
                if (target.streams.options.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            resolvingPlaybackMessage = null,
                            playbackBannerError = "Aucun flux disponible pour ce titre."
                        )
                    }
                    return@launch
                }
                val safeIdx = chosenIndex.coerceIn(0, target.streams.options.lastIndex)
                recordChosenStreamSource(itemId, type, target.streams.options[safeIdx])
                _uiState.update {
                    it.copy(
                        resolvingPlaybackMessage = null,
                        activePlayback = PlaybackSession(target = target, initialStreamIndex = safeIdx)
                    )
                }
                startCastEnrichment(target)
                startSkipSegmentEnrichment(target)
            }.onFailure { err ->
                if (_uiState.value.activeProfile?.id != profile.id) {
                    _uiState.update { it.copy(resolvingPlaybackMessage = null) }
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        resolvingPlaybackMessage = null,
                        playbackBannerError = err.message ?: "Erreur de lecture"
                    )
                }
            }
        }
    }

    fun dismissSourcePicker() {
        pendingSourcePickerTarget = null
        _uiState.update { it.copy(detail = it.detail.copy(sourcePickerOptions = null)) }
    }

    fun dismissPlaybackError() {
        _uiState.update { it.copy(playbackBannerError = null) }
    }

    fun syncProgress(target: ResolvedPlaybackTarget, positionMs: Long, durationMs: Long) {
        val profile = currentProfile()
        scope.launch {
            repository.syncPlaybackProgress(profile, target, positionMs, durationMs)
            watchNextPublisher.onPlaybackProgress(profile, target, positionMs, durationMs)
            refreshActiveDetailProgress(profile, target.itemId)
        }
    }

    fun closePlayer() {
        castEnrichJob?.cancel()
        skipSegmentJob?.cancel()
        nextEpisodePrefetchJob?.cancel()
        prefetchedNextEpisode = null
        val closedItemId = _uiState.value.activePlayback?.target?.itemId
        val profile = currentProfile()
        _uiState.update { it.copy(activePlayback = null) }
        if (closedItemId != null) {
            refreshActiveDetailProgress(profile, closedItemId)
        }
        syncHomeLibraryRowsInPlace(profile)
    }

    fun prefetchNextEpisode(currentTarget: ResolvedPlaybackTarget, preferredBingeGroup: String? = null) {
        val profile = currentProfile()
        val nextEpisode = WatchedStateHelper.findNextReleasedEpisode(
            episodes = currentTarget.episodes,
            currentVideoId = currentTarget.videoId
        ) ?: return

        val existing = prefetchedNextEpisode
        if (existing != null &&
            existing.profileId == profile.id &&
            existing.itemId == currentTarget.itemId &&
            existing.videoId == nextEpisode.id
        ) {
            return
        }

        nextEpisodePrefetchJob?.cancel()
        nextEpisodePrefetchJob = scope.launch {
            val resolved = suspendRunCatching {
                repository.resolveOneClickPlayback(
                    profile = profile,
                    itemId = currentTarget.itemId,
                    type = currentTarget.type,
                    fallbackTitle = currentTarget.title,
                    fallbackPoster = currentTarget.posterUrl,
                    fallbackBackdrop = currentTarget.backdropUrl,
                    explicitEpisode = nextEpisode,
                    preferredBingeGroup = preferredBingeGroup
                )
            }.getOrNull() ?: return@launch

            if (resolved.streams.options.isNotEmpty()) {
                prefetchedNextEpisode = PrefetchedEpisode(
                    profileId = profile.id,
                    itemId = currentTarget.itemId,
                    videoId = nextEpisode.id,
                    target = resolved
                )
            }
        }
    }

    fun playNextEpisode(currentTarget: ResolvedPlaybackTarget, preferredBingeGroup: String? = null) {
        val nextEpisode = WatchedStateHelper.findNextReleasedEpisode(
            episodes = currentTarget.episodes,
            currentVideoId = currentTarget.videoId
        )
        if (nextEpisode != null) {
            playSpecificEpisode(currentTarget, nextEpisode, preferredBingeGroup)
        }
    }

    fun playPreviousEpisode(currentTarget: ResolvedPlaybackTarget, preferredBingeGroup: String? = null) {
        val currentIdx = currentTarget.episodes.indexOfFirst { it.id == currentTarget.videoId }
        val prevEpisode = if (currentIdx > 0) {
            currentTarget.episodes[currentIdx - 1]
        } else null

        if (prevEpisode != null) {
            playSpecificEpisode(currentTarget, prevEpisode, preferredBingeGroup)
        }
    }

    fun playSpecificEpisode(
        currentTarget: ResolvedPlaybackTarget,
        episode: EpisodeVideo,
        preferredBingeGroup: String? = null
    ) {
        val profile = currentProfile()
        val prefetched = prefetchedNextEpisode
        if (prefetched != null &&
            prefetched.profileId == profile.id &&
            prefetched.itemId == currentTarget.itemId &&
            prefetched.videoId == episode.id &&
            prefetched.target.streams.options.isNotEmpty()
        ) {
            nextEpisodePrefetchJob?.cancel()
            prefetchedNextEpisode = null
            _uiState.update {
                it.copy(
                    resolvingPlaybackMessage = null,
                    playbackBannerError = null,
                    detail = it.detail.copy(sourcePickerOptions = null),
                    activePlayback = PlaybackSession(target = prefetched.target, initialStreamIndex = 0)
                )
            }
            startCastEnrichment(prefetched.target)
            startSkipSegmentEnrichment(prefetched.target)
            return
        }

        launchOneClickPlayback(
            itemId = currentTarget.itemId,
            type = currentTarget.type,
            title = currentTarget.title,
            posterUrl = currentTarget.posterUrl,
            backdropUrl = currentTarget.backdropUrl,
            episode = episode,
            preferredBingeGroup = preferredBingeGroup
        )
    }

    private fun startCastEnrichment(target: ResolvedPlaybackTarget) {
        castEnrichJob?.cancel()
        castEnrichJob = scope.launch {
            val enriched = suspendRunCatching { repository.enrichPlaybackCast(target) }.getOrNull()
                ?: return@launch
            if (enriched.isEmpty()) return@launch
            _uiState.update { state ->
                val currentSession = state.activePlayback ?: return@update state
                if (currentSession.target.itemId != target.itemId) return@update state
                state.copy(
                    activePlayback = currentSession.copy(
                        target = currentSession.target.copy(cast = enriched)
                    )
                )
            }
        }
    }

    private fun startSkipSegmentEnrichment(target: ResolvedPlaybackTarget) {
        skipSegmentJob?.cancel()
        skipSegmentJob = scope.launch {
            val segments = suspendRunCatching { repository.fetchSkipSegments(target) }.getOrNull()
                ?: return@launch
            if (segments.isEmpty()) return@launch
            _uiState.update { state ->
                val currentSession = state.activePlayback ?: return@update state
                if (currentSession.target.videoId != target.videoId) return@update state
                state.copy(
                    activePlayback = currentSession.copy(
                        target = currentSession.target.copy(skipSegments = segments)
                    )
                )
            }
        }
    }

    fun setPreferredQuality(quality: PreferredQuality) {
        val profile = currentProfile()
        scope.launch { repository.updateProfileQuality(profile, quality) }
    }

    fun setPreferredLanguage(language: PreferredLanguage) {
        val profile = currentProfile()
        scope.launch {
            repository.updateProfileLanguage(profile, language)
            _uiState.update { it.copy(discover = DiscoverUiState(), search = SearchUiState()) }
            refreshHome(forceRefresh = false)
        }
    }

    fun setPreferredAudioMode(mode: PreferredAudioMode) {
        val profile = currentProfile()
        scope.launch {
            repository.updateProfileAudioMode(profile, mode)
            _uiState.update { it.copy(discover = DiscoverUiState(), search = SearchUiState()) }
            refreshHome(forceRefresh = false)
        }
    }

    fun setHideUnavailableContent(enabled: Boolean) {
        val profile = currentProfile()
        scope.launch {
            repository.updateProfileHideUnavailable(profile, enabled)
            _uiState.update { it.copy(discover = DiscoverUiState(), search = SearchUiState()) }
            refreshHome(forceRefresh = false)
        }
    }

    fun setKidsHideUnavailableContent(enabled: Boolean) {
        scope.launch {
            repository.updateProfileHideUnavailable(DefaultProfiles.KIDS, enabled)
        }
    }

    fun clearAvailabilityCache() {
        scope.launch {
            repository.clearAvailabilityCache()
            _uiState.update { it.copy(discover = DiscoverUiState(), search = SearchUiState()) }
            refreshHome(forceRefresh = false)
        }
    }

    fun setAutoSubtitlesFrench(enabled: Boolean) {
        val profile = currentProfile()
        scope.launch { repository.updateProfileAutoSubtitlesFrench(profile, enabled) }
    }

    fun setTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        scope.launch { repository.updateTrailerAutoplayMode(mode) }
    }

    fun setSubtitleStyle(style: SubtitleStyleConfig) {
        val profile = currentProfile()
        scope.launch { repository.updateProfileSubtitleStyle(profile, style) }
    }

    fun setDolbyVisionPolicy(policy: DolbyVisionPolicy) {
        scope.launch { repository.updateDolbyVisionPolicy(policy) }
    }

    fun setAutoFrameRateMode(mode: AutoFrameRateMode) {
        scope.launch { repository.updateAutoFrameRateMode(mode) }
    }

    fun setNightModeEnabled(enabled: Boolean) {
        scope.launch { repository.updateNightModeEnabled(enabled) }
    }

    fun recordChosenStreamSource(
        itemId: String,
        type: String,
        option: StreamOption
    ) {
        val profile = currentProfile()
        scope.launch { repository.recordChosenStreamSource(profile, itemId, type, option) }
    }

    fun updateSeriesTrackPreference(
        seriesId: String,
        transform: (SeriesTrackPreference) -> SeriesTrackPreference
    ) {
        val profile = currentProfile()
        scope.launch { repository.updateSeriesTrackPreference(profile, seriesId, transform) }
    }

    fun setUpdateSourceUrl(url: String) {
        val clean = url.trim()
        scope.launch {
            repository.updateUpdateSourceUrl(clean)
            _uiState.update { it.copy(updateState = AppUpdateState.Idle) }
            if (clean.isNotEmpty()) {
                checkForUpdates(silent = false)
            }
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        val checker = updateChecker ?: return
        val source = _uiState.value.settings.updateSourceUrl.trim()
        if (source.isEmpty()) {
            if (!silent) {
                _uiState.update {
                    it.copy(
                        updateState = AppUpdateState.Error(
                            "Configurez d'abord un dépôt GitHub (ex. user/velvet) ou une URL update.json."
                        )
                    )
                }
            }
            return
        }
        updateJob?.cancel()
        updateJob = scope.launch {
            if (!silent) {
                _uiState.update { it.copy(updateState = AppUpdateState.Checking) }
            }
            val res = checker.checkForUpdate(
                source = source,
                currentVersionName = appUpdater.currentVersionName,
                currentVersionCode = appUpdater.currentVersionCode
            )
            res.onSuccess { info ->
                if (info != null) {
                    _uiState.update { it.copy(updateState = AppUpdateState.Available(info)) }
                } else if (!silent) {
                    _uiState.update { it.copy(updateState = AppUpdateState.UpToDate) }
                }
            }.onFailure { err ->
                if (!silent) {
                    _uiState.update {
                        it.copy(
                            updateState = AppUpdateState.Error(
                                err.message ?: "Impossible de vérifier les mises à jour"
                            )
                        )
                    }
                }
            }
        }
    }

    fun installAvailableUpdate() {
        val info = when (val cur = _uiState.value.updateState) {
            is AppUpdateState.Available -> cur.info
            is AppUpdateState.ReadyToInstall -> cur.info
            else -> return
        }
        updateJob?.cancel()
        updateJob = scope.launch {
            _uiState.update { it.copy(updateState = AppUpdateState.Downloading(info, 0)) }
            val result = appUpdater.installUpdate(info) { pct ->
                _uiState.update { state ->
                    if (state.updateState is AppUpdateState.Downloading) {
                        state.copy(updateState = AppUpdateState.Downloading(info, pct))
                    } else state
                }
            }
            result.onSuccess { msg ->
                _uiState.update { it.copy(updateState = AppUpdateState.ReadyToInstall(info, msg)) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        updateState = AppUpdateState.Error(
                            err.message ?: "Échec du téléchargement de la mise à jour"
                        )
                    )
                }
            }
        }
    }

    fun importNetflixCsv(csvContent: String) {
        val profile = currentProfile()
        csvImportJob?.cancel()
        csvImportJob = scope.launch {
            _uiState.update {
                it.copy(
                    csvImportState = CsvImportState.Running(
                        io.freeflix.tv.data.domain.CsvImportProgress(0, 1, "Analyse du fichier CSV…")
                    )
                )
            }
            suspendRunCatching {
                repository.importNetflixCsv(profile, csvContent) { progress ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update { it.copy(csvImportState = CsvImportState.Running(progress)) }
                    }
                }
            }.onSuccess { summary ->
                if (currentProfile().id == profile.id) {
                    _uiState.update { it.copy(csvImportState = CsvImportState.Completed(summary)) }
                    refreshHome(forceRefresh = false)
                }
            }.onFailure { err ->
                if (currentProfile().id == profile.id) {
                    _uiState.update {
                        it.copy(
                            csvImportState = CsvImportState.Error(
                                err.message ?: "Impossible d'importer l'historique CSV"
                            )
                        )
                    }
                }
            }
        }
    }

    fun reportCsvPickerError(message: String) {
        _uiState.update { it.copy(csvImportState = CsvImportState.Error(message)) }
    }

    private fun cancelProfileJobs() {
        castEnrichJob?.cancel()
        skipSegmentJob?.cancel()
        nextEpisodePrefetchJob?.cancel()
        prefetchedNextEpisode = null
        pendingSourcePickerTarget = null
        homeJob?.cancel()
        discoverJob?.cancel()
        genreJob?.cancel()
        platformJob?.cancel()
        searchJob?.cancel()
        similarJob?.cancel()
        detailJob?.cancel()
        playbackResolveJob?.cancel()
        csvImportJob?.cancel()
    }

    fun dispose() {
        stopLinkPolling()
        updateJob?.cancel()
        cancelProfileJobs()
        scope.cancel()
    }
}
