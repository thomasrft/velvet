package io.freeflix.tv.ui

import io.freeflix.tv.data.api.LinkPollState
import io.freeflix.tv.data.domain.DiscoverMediaFilter
import io.freeflix.tv.data.domain.KidsContentFilter
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.LinkCodeResult
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.StreamOption
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.PreferredQuality
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.prefs.UserSettings
import io.freeflix.tv.data.repository.DiscoverFeedData
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.data.repository.HomeFeedData
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import io.freeflix.tv.data.watchnext.NoOpWatchNextPublisher
import io.freeflix.tv.data.watchnext.WatchNextLaunchRequest
import io.freeflix.tv.data.watchnext.WatchNextPublisher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val errorMessage: String? = null
)

data class DetailUiState(
    val isLoading: Boolean = false,
    val detail: MetaDetail? = null,
    val isInMyList: Boolean = false,
    val similarItems: List<MetaPreview> = emptyList(),
    val errorMessage: String? = null,
    val sourcePickerOptions: List<StreamOption>? = null
)

data class DiscoverUiState(
    val isLoading: Boolean = false,
    val mediaFilter: DiscoverMediaFilter = DiscoverMediaFilter.ALL,
    val selectedGenre: String? = null,
    val isLoadingGenre: Boolean = false,
    val feed: DiscoverFeedData? = null,
    val genreMovies: List<MetaPreview> = emptyList(),
    val genreSeries: List<MetaPreview> = emptyList(),
    val errorMessage: String? = null
)

data class SearchUiState(
    val query: String = "",
    val isSearching: Boolean = false,
    val movies: List<MetaPreview> = emptyList(),
    val series: List<MetaPreview> = emptyList(),
    val hasSearched: Boolean = false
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
    val activePlayback: PlaybackSession? = null
)

class FreeFlixStateHolder(
    private val repository: FreeFlixRepository,
    private val watchNextPublisher: WatchNextPublisher = NoOpWatchNextPublisher
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var linkPollingJob: Job? = null
    private var castEnrichJob: Job? = null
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

    private fun executeWatchNextLaunch(request: WatchNextLaunchRequest) {
        val configuredProfiles = _uiState.value.settings.profiles
        val profile = configuredProfiles.firstOrNull { it.id == request.profileId }
            ?: DefaultProfiles.byId(request.profileId)
            ?: configuredProfiles.firstOrNull { it.syncWithStremioCloud }
            ?: configuredProfiles.firstOrNull()
            ?: DefaultProfiles.PRIMARY
        castEnrichJob?.cancel()
        _uiState.update {
            it.copy(
                activeProfile = profile,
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

    private fun currentProfile(): UserProfile = _uiState.value.activeProfile
        ?: _uiState.value.settings.profiles.firstOrNull { it.syncWithStremioCloud }
        ?: _uiState.value.settings.profiles.firstOrNull()
        ?: DefaultProfiles.PRIMARY

    fun selectProfile(profile: UserProfile) {
        castEnrichJob?.cancel()
        _uiState.update {
            it.copy(
                activeProfile = profile,
                home = HomeUiState(isLoading = true),
                discover = DiscoverUiState(),
                detail = DetailUiState(),
                search = SearchUiState(),
                playbackBannerError = null
            )
        }
        refreshHome(forceRefresh = false)
    }

    fun openProfileSwitcher() {
        castEnrichJob?.cancel()
        _uiState.update {
            it.copy(
                activeProfile = null,
                activePlayback = null,
                detail = DetailUiState(),
                search = SearchUiState()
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
            val codeResult = runCatching { repository.createLinkCode() }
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
                when (runCatching { repository.pollLinkCode(codeResult.code) }.getOrNull()) {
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
            runCatching { repository.loginWithPassword(email, password) }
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
            castEnrichJob?.cancel()
            pendingWatchNextRequest = null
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
        scope.launch {
            _uiState.update {
                it.copy(home = it.home.copy(isLoading = true, errorMessage = null))
            }
            runCatching { repository.loadHomeFeed(profile, forceRefresh) }
                .onSuccess { feed ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(home = HomeUiState(isLoading = false, feed = feed))
                        }
                    }
                    launch {
                        watchNextPublisher.syncProfileContinueWatching(profile, feed.continueWatching)
                    }
                }
                .onFailure { err ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                home = it.home.copy(
                                    isLoading = false,
                                    errorMessage = err.message ?: "Impossible de charger votre accueil Stremio"
                                )
                            )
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
        scope.launch {
            _uiState.update {
                it.copy(search = it.search.copy(query = q, isSearching = true))
            }
            val (movies, series) = runCatching { repository.search(profile, q) }
                .getOrDefault(emptyList<MetaPreview>() to emptyList())
            if (currentProfile().id == profile.id) {
                _uiState.update {
                    it.copy(
                        search = it.search.copy(
                            isSearching = false,
                            movies = movies,
                            series = series,
                            hasSearched = true
                        )
                    )
                }
            }
        }
    }

    fun openDetail(type: String, id: String, preview: MetaPreview? = null) {
        val profile = currentProfile()
        scope.launch {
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
            _uiState.update {
                it.copy(
                    detail = DetailUiState(
                        isLoading = true,
                        detail = initialDetail,
                        isInMyList = repository.isInMyList(profile, id)
                    )
                )
            }
            val fetched = runCatching { repository.loadMetaDetail(type, id) }.getOrNull()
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

            _uiState.update {
                it.copy(
                    detail = it.detail.copy(
                        isLoading = false,
                        detail = resolvedDetail,
                        isInMyList = repository.isInMyList(profile, id),
                        errorMessage = if (resolvedDetail == null) {
                            "Détails indisponibles"
                        } else null
                    )
                )
            }
            if (resolvedDetail != null) {
                val similar = runCatching { repository.loadSimilarTitles(profile, resolvedDetail) }
                    .getOrDefault(emptyList())
                _uiState.update { state ->
                    if (state.detail.detail?.id != resolvedDetail.id) state
                    else state.copy(detail = state.detail.copy(similarItems = similar))
                }
            }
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
        scope.launch {
            _uiState.update {
                it.copy(discover = it.discover.copy(isLoading = true, errorMessage = null))
            }
            runCatching { repository.loadDiscoverFeed(profile) }
                .onSuccess { feed ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                discover = it.discover.copy(
                                    isLoading = false,
                                    feed = feed,
                                    errorMessage = null
                                )
                            )
                        }
                    }
                }
                .onFailure { err ->
                    if (currentProfile().id == profile.id) {
                        _uiState.update {
                            it.copy(
                                discover = it.discover.copy(
                                    isLoading = false,
                                    errorMessage = err.message ?: "Impossible de charger les suggestions"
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
        _uiState.update {
            it.copy(
                discover = it.discover.copy(
                    selectedGenre = genre,
                    isLoadingGenre = genre != null,
                    genreMovies = if (genre == null) emptyList() else it.discover.genreMovies,
                    genreSeries = if (genre == null) emptyList() else it.discover.genreSeries
                )
            )
        }
        if (genre == null) return
        scope.launch {
            val (movies, series) = runCatching { repository.loadGenreDiscover(profile, genre) }
                .getOrDefault(emptyList<MetaPreview>() to emptyList())
            _uiState.update { state ->
                if (state.discover.selectedGenre != genre || currentProfile().id != profile.id) state
                else state.copy(
                    discover = state.discover.copy(
                        isLoadingGenre = false,
                        genreMovies = movies,
                        genreSeries = series
                    )
                )
            }
        }
    }

    fun pickSurpriseItem(): MetaPreview? {
        val disc = _uiState.value.discover
        val feed = disc.feed ?: return null
        val pool = when {
            disc.selectedGenre != null -> when (disc.mediaFilter) {
                DiscoverMediaFilter.ALL -> disc.genreMovies + disc.genreSeries
                DiscoverMediaFilter.MOVIES -> disc.genreMovies
                DiscoverMediaFilter.SERIES -> disc.genreSeries
            }
            disc.mediaFilter == DiscoverMediaFilter.MOVIES ->
                feed.forYouItems.filter { it.type == "movie" } + feed.topMovies + feed.newReleasesMovies
            disc.mediaFilter == DiscoverMediaFilter.SERIES ->
                feed.forYouItems.filter { it.type == "series" } + feed.topSeries + feed.newReleasesSeries
            else -> feed.forYouItems + feed.topMovies + feed.topSeries + feed.newReleasesMovies
        }
        return pool.distinctBy { it.id }.randomOrNull()
    }

    fun toggleMyList(detail: MetaDetail) {
        val profile = currentProfile()
        scope.launch {
            val saved = repository.toggleMyList(profile, detail)
            _uiState.update {
                it.copy(detail = it.detail.copy(isInMyList = saved))
            }
            refreshHome(forceRefresh = false)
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
        resumeOffsetFallbackMs: Long = 0L
    ) {
        val profile = currentProfile()
        scope.launch {
            val effective = _uiState.value.settings.forProfile(profile)
            val label = "${effective.preferredQuality.label} · ${effective.preferredAudioMode.label}"
            _uiState.update {
                it.copy(
                    resolvingPlaybackMessage = "Recherche du meilleur flux ($label)…",
                    playbackBannerError = null
                )
            }
            runCatching {
                repository.resolveOneClickPlayback(
                    profile = profile,
                    itemId = itemId,
                    type = type,
                    fallbackTitle = title,
                    fallbackPoster = posterUrl,
                    fallbackBackdrop = backdropUrl,
                    explicitEpisode = episode,
                    resumeOffsetFallbackMs = resumeOffsetFallbackMs
                )
            }.onSuccess { target ->
                val options = target.streams.options
                if (options.isEmpty()) {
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
                    _uiState.update {
                        it.copy(
                            resolvingPlaybackMessage = null,
                            detail = it.detail.copy(sourcePickerOptions = options)
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            resolvingPlaybackMessage = null,
                            playbackBannerError = null,
                            detail = it.detail.copy(sourcePickerOptions = null),
                            activePlayback = PlaybackSession(target = target, initialStreamIndex = 0)
                        )
                    }
                    startCastEnrichment(target)
                }
            }.onFailure { err ->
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
        val profile = currentProfile()
        scope.launch {
            _uiState.update {
                it.copy(
                    resolvingPlaybackMessage = "Lancement de la source…",
                    detail = it.detail.copy(sourcePickerOptions = null)
                )
            }
            runCatching {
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
                val safeIdx = chosenIndex.coerceIn(0, (target.streams.options.size - 1).coerceAtLeast(0))
                _uiState.update {
                    it.copy(
                        resolvingPlaybackMessage = null,
                        activePlayback = PlaybackSession(target = target, initialStreamIndex = safeIdx)
                    )
                }
                startCastEnrichment(target)
            }.onFailure { err ->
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
        }
    }

    fun closePlayer() {
        castEnrichJob?.cancel()
        _uiState.update { it.copy(activePlayback = null) }
        refreshHome(forceRefresh = false)
    }

    fun playNextEpisode(currentTarget: ResolvedPlaybackTarget) {
        val currentIdx = currentTarget.episodes.indexOfFirst { it.id == currentTarget.videoId }
        val nextEpisode = if (currentIdx >= 0 && currentIdx + 1 < currentTarget.episodes.size) {
            currentTarget.episodes[currentIdx + 1]
        } else null

        if (nextEpisode != null) {
            playSpecificEpisode(currentTarget, nextEpisode)
        }
    }

    fun playPreviousEpisode(currentTarget: ResolvedPlaybackTarget) {
        val currentIdx = currentTarget.episodes.indexOfFirst { it.id == currentTarget.videoId }
        val prevEpisode = if (currentIdx > 0) {
            currentTarget.episodes[currentIdx - 1]
        } else null

        if (prevEpisode != null) {
            playSpecificEpisode(currentTarget, prevEpisode)
        }
    }

    fun playSpecificEpisode(currentTarget: ResolvedPlaybackTarget, episode: EpisodeVideo) {
        launchOneClickPlayback(
            itemId = currentTarget.itemId,
            type = currentTarget.type,
            title = currentTarget.title,
            posterUrl = currentTarget.posterUrl,
            backdropUrl = currentTarget.backdropUrl,
            episode = episode
        )
    }

    private fun startCastEnrichment(target: ResolvedPlaybackTarget) {
        castEnrichJob?.cancel()
        castEnrichJob = scope.launch {
            val enriched = runCatching { repository.enrichPlaybackCast(target) }.getOrNull()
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

    fun setPreferredQuality(quality: PreferredQuality) {
        val profile = currentProfile()
        scope.launch { repository.updateProfileQuality(profile, quality) }
    }

    fun setPreferredLanguage(language: PreferredLanguage) {
        val profile = currentProfile()
        scope.launch { repository.updateProfileLanguage(profile, language) }
    }

    fun setPreferredAudioMode(mode: PreferredAudioMode) {
        val profile = currentProfile()
        scope.launch { repository.updateProfileAudioMode(profile, mode) }
    }

    fun setAutoSubtitlesFrench(enabled: Boolean) {
        val profile = currentProfile()
        scope.launch { repository.updateProfileAutoSubtitlesFrench(profile, enabled) }
    }

    fun setTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        scope.launch { repository.updateTrailerAutoplayMode(mode) }
    }

    fun dispose() {
        stopLinkPolling()
        castEnrichJob?.cancel()
        scope.cancel()
    }
}
