package io.freeflix.tv.data.repository

import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.LinkPollState
import io.freeflix.tv.data.api.SkipSegment
import io.freeflix.tv.data.api.SkipSegmentClient
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.api.suspendRunCatching
import io.freeflix.tv.data.domain.AvailabilityScanSnapshot
import io.freeflix.tv.data.domain.CsvImportProgress
import io.freeflix.tv.data.domain.CsvImportSummary
import io.freeflix.tv.data.domain.HomeFeedCatalogBuilder
import io.freeflix.tv.data.domain.HomeRowDraft
import io.freeflix.tv.data.domain.HomeRowStyle
import io.freeflix.tv.data.domain.KidsContentFilter
import io.freeflix.tv.data.domain.PreferredStreamHint
import io.freeflix.tv.data.domain.RecommendationEngine
import io.freeflix.tv.data.domain.StreamAvailabilityFilter
import io.freeflix.tv.data.domain.StreamAvailabilityService
import io.freeflix.tv.data.domain.StreamSelector
import io.freeflix.tv.data.domain.StreamingPlatform
import io.freeflix.tv.data.domain.StreamingPlatformAggregator
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.data.model.CatalogDefinition
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LibraryState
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
import io.freeflix.tv.data.prefs.SettingsStore
import io.freeflix.tv.data.prefs.StreamAvailabilityCache
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.prefs.UserSettings
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class FreeFlixRepository(
    private val preferences: SettingsStore,
    private val stremioApi: StremioApiClient,
    private val addonClient: AddonClient,
    private val castEnricher: CastEnricher,
    private val availabilityCache: StreamAvailabilityCache = StreamAvailabilityCache(cacheFile = null),
    private val skipSegmentClient: SkipSegmentClient? = null,
    private val deviceSupportsDolbyVision: Boolean = true
) {
    private val availabilityService = StreamAvailabilityService(
        probeFn = { addons, type, primaryId, altId ->
            addonClient.probeStreams(addons, type, primaryId, altId)
        },
        cache = availabilityCache
    )
    private val netflixImporter = NetflixHistoryImporter(
        preferences = preferences,
        stremioApi = stremioApi,
        addonClient = addonClient
    )
    @Volatile
    private var latestSettings: UserSettings = UserSettings()

    val settingsFlow: Flow<UserSettings> = preferences.settingsFlow
        .onEach { latestSettings = it }

    @Volatile
    private var cachedAddons: List<InstalledAddon> = emptyList()

    private val cloudLibraryMutex = Mutex()

    @Volatile
    private var cloudLibraryLoaded: Boolean = false

    @Volatile
    private var cachedCloudLibrary: List<LibraryItem> = emptyList()

    suspend fun currentSettings(): UserSettings = preferences.current().also { latestSettings = it }

    suspend fun createLinkCode(): LinkCodeResult = stremioApi.createLinkCode()

    suspend fun pollLinkCode(code: String): LinkPollState {
        val state = stremioApi.pollLinkCode(code)
        if (state is LinkPollState.Authorized) {
            preferences.saveSession(state.authKey, state.email)
        }
        return state
    }

    suspend fun loginWithPassword(email: String, password: String): UserSettings {
        val (authKey, resolvedEmail) = stremioApi.login(email, password)
        preferences.saveSession(authKey, resolvedEmail)
        return currentSettings()
    }

    suspend fun logout() {
        cachedAddons = emptyList()
        cloudLibraryMutex.withLock {
            cachedCloudLibrary = emptyList()
            cloudLibraryLoaded = false
        }
        addonClient.clearMetaCache()
        preferences.clearSession()
    }

    private suspend fun ensureCloudLibraryLoadedLocked(authKey: String) {
        if (cloudLibraryLoaded) return
        suspendRunCatching { stremioApi.getLibraryItems(authKey) }
            .onSuccess { items ->
                cachedCloudLibrary = items
                cloudLibraryLoaded = true
            }
    }

    suspend fun updateProfileQuality(profile: UserProfile, quality: PreferredQuality) {
        preferences.updateProfileData(profile) { it.copy(preferredQuality = quality.name) }
        if (profile.syncWithStremioCloud) {
            preferences.setPreferredQuality(quality)
        }
        latestSettings = preferences.current()
    }

    suspend fun updateProfileLanguage(profile: UserProfile, language: PreferredLanguage) {
        preferences.updateProfileData(profile) { it.copy(preferredLanguage = language.name) }
        if (profile.syncWithStremioCloud) {
            preferences.setPreferredLanguage(language)
        }
        latestSettings = preferences.current()
    }

    suspend fun updateProfileAudioMode(profile: UserProfile, mode: PreferredAudioMode) {
        preferences.updateProfileData(profile) { it.copy(preferredAudioMode = mode.name) }
        if (profile.syncWithStremioCloud) {
            preferences.setPreferredAudioMode(mode)
        }
        latestSettings = preferences.current()
    }

    suspend fun updateProfileAutoSubtitlesFrench(profile: UserProfile, enabled: Boolean) {
        preferences.updateProfileData(profile) { it.copy(autoSubtitlesFrench = enabled) }
        if (profile.syncWithStremioCloud) {
            preferences.setAutoSubtitlesFrench(enabled)
        }
        latestSettings = preferences.current()
    }

    suspend fun updateProfileHideUnavailable(profile: UserProfile, enabled: Boolean) {
        preferences.updateProfileData(profile) { it.copy(hideUnavailableContent = enabled) }
        if (profile.syncWithStremioCloud) {
            preferences.setHideUnavailableContent(enabled)
        }
        latestSettings = preferences.current()
    }

    suspend fun clearAvailabilityCache() {
        availabilityService.clearCache()
        addonClient.clearMetaCache()
    }

    suspend fun updateProfileSubtitleStyle(profile: UserProfile, style: SubtitleStyleConfig) {
        preferences.updateProfileData(profile) { it.copy(subtitleStyle = style) }
        if (profile.syncWithStremioCloud) {
            preferences.setSubtitleStyle(style)
        }
        latestSettings = preferences.current()
    }

    suspend fun updateParentalPin(pin: String) {
        preferences.setParentalPin(pin)
        latestSettings = preferences.current()
    }

    suspend fun updateParentalPinEnabled(enabled: Boolean) {
        preferences.setParentalPinEnabled(enabled)
        latestSettings = preferences.current()
    }

    suspend fun updateDolbyVisionPolicy(policy: DolbyVisionPolicy) {
        preferences.setDolbyVisionPolicy(policy)
        latestSettings = preferences.current()
    }

    suspend fun updateAutoFrameRateMode(mode: AutoFrameRateMode) {
        preferences.setAutoFrameRateMode(mode)
        latestSettings = preferences.current()
    }

    suspend fun updateNightModeEnabled(enabled: Boolean) {
        preferences.setNightModeEnabled(enabled)
        latestSettings = preferences.current()
    }

    suspend fun updateUpdateSourceUrl(url: String) {
        preferences.setUpdateSourceUrl(url)
        latestSettings = preferences.current()
    }

    suspend fun updateTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        preferences.setTrailerAutoplayMode(mode)
        latestSettings = preferences.current()
    }

    suspend fun saveProfiles(profiles: List<UserProfile>) {
        preferences.saveProfiles(profiles)
        latestSettings = preferences.current()
    }

    suspend fun recordChosenStreamSource(
        profile: UserProfile,
        itemId: String,
        type: String,
        option: StreamOption
    ) {
        val prefLang = currentSettings().forProfile(profile).preferredLanguage
        updateSeriesTrackPreference(profile, itemId) { current ->
            StreamSelector.applyChosenStreamPreference(current, type, option, prefLang)
        }
    }

    suspend fun updateSeriesTrackPreference(
        profile: UserProfile,
        seriesId: String,
        transform: (SeriesTrackPreference) -> SeriesTrackPreference
    ) {
        if (seriesId.isBlank()) return
        preferences.updateProfileData(profile) { data ->
            val current = data.seriesTrackPrefs[seriesId] ?: SeriesTrackPreference()
            val updated = transform(current)
            val nextMap = LinkedHashMap<String, SeriesTrackPreference>(data.seriesTrackPrefs.size + 1)
            for ((k, v) in data.seriesTrackPrefs) {
                if (k != seriesId) nextMap[k] = v
            }
            nextMap[seriesId] = updated
            while (nextMap.size > 100) {
                val eldestKey = nextMap.keys.firstOrNull() ?: break
                nextMap.remove(eldestKey)
            }
            data.copy(seriesTrackPrefs = nextMap)
        }
        latestSettings = preferences.current()
    }

    fun currentHomeLibrarySnapshot(profile: UserProfile): Pair<List<LibraryItem>, List<LibraryItem>> {
        val eff = latestSettings.forProfile(profile)
        return if (profile.syncWithStremioCloud) {
            val active = cachedCloudLibrary.filter { !it.removed }
            filterContinueWatching(active) to active
                .filter { !it.temp }
                .sortedByDescending { it.mtime ?: it.ctime ?: "" }
        } else {
            filterContinueWatching(eff.watchProgress) to
                eff.myList.sortedByDescending { it.mtime ?: it.ctime ?: "" }
        }
    }

    fun observeHomeFeed(
        profile: UserProfile,
        forceRefresh: Boolean = false
    ): Flow<HomeFeedEmission> = flow {
        val settings = currentSettings()
        val authKey = settings.authKey ?: error("Non connecté à Stremio")
        val eff = settings.forProfile(profile)

        if (forceRefresh || cachedAddons.isEmpty()) {
            if (forceRefresh) addonClient.clearMetaCache()
            cachedAddons = stremioApi.getAddonCollection(authKey)
        }

        val shouldFilter = eff.hideUnavailableContent && availabilityService.hasStreamAddons(cachedAddons)
        val rawRowLimit = if (shouldFilter) 40 else 24
        val cal = Calendar.getInstance()
        val currentYear = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)

        if (profile.isKids) {
            val (loaded, platformPools) = coroutineScope {
                val platformPoolsDef = async { fetchPlatformPools(profile) }
                val famMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "top", "Family") }.orEmpty() }
                val animMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "top", "Animation") }.orEmpty() }
                val famSeriesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("series", "top", "Family") }.orEmpty() }
                val animSeriesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("series", "top", "Animation") }.orEmpty() }
                val newMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "year", currentYear.toString()) }.orEmpty() }
                val newSeriesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("series", "year", currentYear.toString()) }.orEmpty() }
                val advMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "top", "Adventure") }.orEmpty() }
                val fanMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "top", "Fantasy") }.orEmpty() }

                val famMovies = famMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)
                val animMovies = animMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)
                val famSeries = famSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)
                val animSeries = animSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)
                val newKids = interleaveMoviesAndSeries(
                    newMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestBackdropUrl.isNullOrBlank() },
                    newSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestBackdropUrl.isNullOrBlank() }
                ).take(rawRowLimit)
                val advMagic = interleaveMoviesAndSeries(
                    advMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestBackdropUrl.isNullOrBlank() },
                    fanMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestBackdropUrl.isNullOrBlank() }
                ).take(rawRowLimit)
                val top10Kids = interleaveMoviesAndSeries(animMovies, animSeries).take(if (shouldFilter) 24 else 10)

                val drafts = buildList {
                    if (newKids.isNotEmpty()) {
                        add(HomeRowDraft("kids_new_releases", "Nouveautés Kids ($currentYear)", newKids, HomeRowStyle.LANDSCAPE))
                    }
                    if (top10Kids.isNotEmpty()) {
                        add(HomeRowDraft("kids_top10", "Top 10 Kids", top10Kids, HomeRowStyle.TOP_TEN, preserveOrder = true))
                    }
                    if (animMovies.isNotEmpty()) {
                        add(HomeRowDraft("kids_anim_movies", "Films d'animation", animMovies))
                    }
                    if (famMovies.isNotEmpty()) {
                        add(HomeRowDraft("kids_fam_movies", "Films en famille", famMovies))
                    }
                    if (animSeries.isNotEmpty()) {
                        add(HomeRowDraft("kids_anim_series", "Dessins animés", animSeries))
                    }
                    if (advMagic.isNotEmpty()) {
                        add(HomeRowDraft("kids_adventures", "Aventures & Magie", advMagic, HomeRowStyle.LANDSCAPE))
                    }
                    if (famSeries.isNotEmpty()) {
                        add(HomeRowDraft("kids_fam_series", "Séries en famille", famSeries))
                    }
                }
                drafts to platformPoolsDef.await()
            }
            val condensed = StreamingPlatformAggregator.buildCondensedTrending(
                moviesByPlatform = platformPools.moviesByPlatform,
                seriesByPlatform = platformPools.seriesByPlatform,
                maxItems = rawRowLimit
            )
            val combinedDrafts = buildList {
                if (condensed.items.isNotEmpty()) {
                    add(HomeRowDraft("platforms_condensed", "Populaires Kids · Plateformes", condensed.items))
                }
                addAll(loaded)
            }
            emitHomeFeedEmissions(
                rawDrafts = combinedDrafts,
                continueWatching = filterContinueWatching(eff.watchProgress),
                myList = eff.myList.sortedByDescending { it.mtime ?: it.ctime ?: "" },
                platformBadges = condensed.platformBadgesById,
                shouldFilter = shouldFilter,
                preferredAudioMode = eff.preferredAudioMode,
                preferredLanguage = eff.preferredLanguage,
                cachedAddons = cachedAddons,
                dayOfYear = dayOfYear
            )
        } else {
            val (editorialDrafts, loadedLibrary, platformPools) = coroutineScope {
                val platformPoolsDef = async { fetchPlatformPools(profile) }
                val cloudLibraryDeferred = if (profile.syncWithStremioCloud) {
                    async {
                        val fetched = suspendRunCatching { stremioApi.getLibraryItems(authKey) }.getOrNull()
                        if (fetched != null) {
                            cloudLibraryMutex.withLock {
                                cachedCloudLibrary = fetched
                                cloudLibraryLoaded = true
                            }
                            fetched
                        } else {
                            cachedCloudLibrary
                        }
                    }
                } else null

                val customCatalogTargets = pickCuratedCatalogs(cachedAddons)
                    .filterNot { (addon, catalog) ->
                        addon.manifest.id.contains("cinemeta", ignoreCase = true) &&
                            (catalog.id == "top" || catalog.id == "imdbRating")
                    }
                val customRowsDef = customCatalogTargets.map { (addon, catalog) ->
                    async {
                        val items = withTimeoutOrNull(4_500L) {
                            addonClient.fetchCatalog(addon, catalog)
                        }.orEmpty()
                        if (items.isEmpty()) null
                        else HomeRowDraft(
                            key = "${addon.manifest.id}_${catalog.type}_${catalog.id}",
                            title = localizeCatalogTitle(catalog, addon),
                            items = items.take(rawRowLimit)
                        )
                    }
                }

                val topMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "top") }.orEmpty() }
                val topSeriesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("series", "top") }.orEmpty() }
                val newMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "year", currentYear.toString()) }.orEmpty() }
                val newSeriesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("series", "year", currentYear.toString()) }.orEmpty() }
                val ratedMoviesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "imdbRating") }.orEmpty() }
                val ratedSeriesDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("series", "imdbRating") }.orEmpty() }

                val lib = cloudLibraryDeferred?.await()
                val profileLibrary = if (profile.syncWithStremioCloud) {
                    lib.orEmpty()
                } else {
                    (eff.watchProgress + eff.myList).distinctBy { it.id }
                }
                val recentSample = profileLibrary
                    .filter { !it.removed }
                    .sortedByDescending { it.state.lastWatched ?: it.mtime ?: it.ctime ?: "" }
                    .take(5)
                val metaById = recentSample.map { item ->
                    async {
                        val detail = withTimeoutOrNull(2_500L) {
                            addonClient.fetchMeta(cachedAddons, item.type, item.id)
                        }
                        if (detail != null) item.id to detail else null
                    }
                }.awaitAll().filterNotNull().toMap()
                val tasteProfile = RecommendationEngine.buildTasteProfile(profileLibrary, metaById)

                val homeGenres = HomeFeedCatalogBuilder.pickHomeGenres(tasteProfile.topGenres, dayOfYear, count = 3)
                val genreRowsDef = homeGenres.map { genre ->
                    async {
                        val gmDef = async { withTimeoutOrNull(4_000L) { addonClient.fetchCinemetaCatalog("movie", "top", genre) }.orEmpty() }
                        val gsDef = async { withTimeoutOrNull(4_000L) { addonClient.fetchCinemetaCatalog("series", "top", genre) }.orEmpty() }
                        genre to (gmDef.await() to gsDef.await())
                    }
                }

                val topMovies = topMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
                val topSeries = topSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
                val newMovies = newMoviesDef.await().filter { !it.bestBackdropUrl.isNullOrBlank() }
                val newSeries = newSeriesDef.await().filter { !it.bestBackdropUrl.isNullOrBlank() }
                val ratedMovies = ratedMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
                val ratedSeries = ratedSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
                val genrePairs = genreRowsDef.awaitAll()
                val customRows = customRowsDef.awaitAll().filterNotNull()
                val pools = platformPoolsDef.await()

                val forYouCandidates = buildList {
                    genrePairs.forEach { (_, pair) ->
                        addAll(pair.first)
                        addAll(pair.second)
                    }
                    addAll(topMovies)
                    addAll(topSeries)
                    addAll(ratedMovies)
                    addAll(ratedSeries)
                }
                val forYouItems = RecommendationEngine.rankForUser(
                    candidates = forYouCandidates,
                    profile = tasteProfile,
                    currentYear = currentYear,
                    limit = if (shouldFilter) 36 else 20
                )
                val forYouTitle = if (!tasteProfile.anchorTitle.isNullOrBlank()) {
                    "Parce que vous aimez ${tasteProfile.anchorTitle}"
                } else {
                    "Sélectionné pour ${profile.name}"
                }

                val newReleases = interleaveMoviesAndSeries(newMovies, newSeries).take(rawRowLimit)
                val topRatedMixed = interleaveMoviesAndSeries(ratedMovies, ratedSeries)
                    .filter { it.id !in tasteProfile.seenIds }
                    .take(rawRowLimit)

                val condensed = StreamingPlatformAggregator.buildCondensedTrending(
                    moviesByPlatform = pools.moviesByPlatform,
                    seriesByPlatform = pools.seriesByPlatform,
                    maxItems = rawRowLimit
                )

                val spotlightPlatforms = HomeFeedCatalogBuilder.pickSpotlightPlatforms(
                    availablePlatforms = StreamingPlatform.entries.filter { p ->
                        !pools.moviesByPlatform[p].isNullOrEmpty() || !pools.seriesByPlatform[p].isNullOrEmpty()
                    },
                    dayOfYear = dayOfYear,
                    count = 2
                )

                val drafts = buildList {
                    if (forYouItems.isNotEmpty()) {
                        add(HomeRowDraft("for_you", forYouTitle, forYouItems, HomeRowStyle.POSTER, preserveOrder = true))
                    }
                    if (newReleases.isNotEmpty()) {
                        add(HomeRowDraft("new_releases", "Nouveautés $currentYear", newReleases, HomeRowStyle.LANDSCAPE))
                    }
                    if (topMovies.isNotEmpty()) {
                        add(
                            HomeRowDraft(
                                key = "top10_movies",
                                title = "Top 10 du moment · Films",
                                items = topMovies.take(if (shouldFilter) 24 else 10),
                                style = HomeRowStyle.TOP_TEN,
                                preserveOrder = true
                            )
                        )
                    }
                    if (condensed.items.isNotEmpty()) {
                        add(
                            HomeRowDraft(
                                key = "platforms_condensed",
                                title = "Tendances · Toutes les plateformes",
                                items = condensed.items,
                                style = HomeRowStyle.POSTER
                            )
                        )
                    }
                    if (topSeries.isNotEmpty()) {
                        add(
                            HomeRowDraft(
                                key = "top10_series",
                                title = "Top 10 du moment · Séries",
                                items = topSeries.take(if (shouldFilter) 24 else 10),
                                style = HomeRowStyle.TOP_TEN,
                                preserveOrder = true
                            )
                        )
                    }
                    spotlightPlatforms.forEachIndexed { idx, platform ->
                        val pItems = interleaveMoviesAndSeries(
                            pools.moviesByPlatform[platform].orEmpty(),
                            pools.seriesByPlatform[platform].orEmpty()
                        ).take(rawRowLimit)
                        if (pItems.isNotEmpty()) {
                            add(
                                HomeRowDraft(
                                    key = "platform_spotlight_${platform.catalogId}",
                                    title = HomeFeedCatalogBuilder.editorialPlatformTitle(platform),
                                    items = pItems,
                                    style = if (idx == 0) HomeRowStyle.LANDSCAPE else HomeRowStyle.POSTER
                                )
                            )
                        }
                    }
                    genrePairs.forEach { (genre, pair) ->
                        val gItems = interleaveMoviesAndSeries(
                            pair.first.filter { !it.bestPosterUrl.isNullOrBlank() },
                            pair.second.filter { !it.bestPosterUrl.isNullOrBlank() }
                        ).take(rawRowLimit)
                        if (gItems.isNotEmpty()) {
                            add(
                                HomeRowDraft(
                                    key = "genre_home_${genre.lowercase(Locale.ROOT)}",
                                    title = HomeFeedCatalogBuilder.editorialGenreTitle(genre),
                                    items = gItems,
                                    style = HomeRowStyle.POSTER
                                )
                            )
                        }
                    }
                    if (topRatedMixed.isNotEmpty()) {
                        add(HomeRowDraft("top_rated", "Pépites les mieux notées", topRatedMixed, HomeRowStyle.POSTER))
                    }
                    addAll(customRows)
                }

                Triple(drafts, lib, condensed)
            }
            val cw = if (profile.syncWithStremioCloud) {
                filterContinueWatching(loadedLibrary.orEmpty().filter { !it.removed })
            } else {
                filterContinueWatching(eff.watchProgress)
            }
            val listItems = if (profile.syncWithStremioCloud) {
                loadedLibrary.orEmpty()
                    .filter { !it.removed && !it.temp }
                    .sortedByDescending { it.mtime ?: it.ctime ?: "" }
            } else {
                eff.myList.sortedByDescending { it.mtime ?: it.ctime ?: "" }
            }
            emitHomeFeedEmissions(
                rawDrafts = editorialDrafts,
                continueWatching = cw,
                myList = listItems,
                platformBadges = platformPools.platformBadgesById,
                shouldFilter = shouldFilter,
                preferredAudioMode = eff.preferredAudioMode,
                preferredLanguage = eff.preferredLanguage,
                cachedAddons = cachedAddons,
                dayOfYear = dayOfYear
            )
        }
    }

    private fun interleaveMoviesAndSeries(
        movies: List<MetaPreview>,
        series: List<MetaPreview>
    ): List<MetaPreview> {
        if (movies.isEmpty()) return series
        if (series.isEmpty()) return movies
        val maxLen = maxOf(movies.size, series.size)
        val out = ArrayList<MetaPreview>(movies.size + series.size)
        for (i in 0 until maxLen) {
            movies.getOrNull(i)?.let(out::add)
            series.getOrNull(i)?.let(out::add)
        }
        return out.distinctBy { HomeFeedCatalogBuilder.canonicalItemKey(it) }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<HomeFeedEmission>.emitHomeFeedEmissions(
        rawDrafts: List<HomeRowDraft>,
        continueWatching: List<LibraryItem>,
        myList: List<LibraryItem>,
        platformBadges: Map<String, String>,
        shouldFilter: Boolean,
        preferredAudioMode: PreferredAudioMode,
        preferredLanguage: PreferredLanguage,
        cachedAddons: List<InstalledAddon>,
        dayOfYear: Int
    ) {
        if (!shouldFilter) {
            val deduped = HomeFeedCatalogBuilder.deduplicateRows(rawDrafts, maxItemsPerRow = 24)
            val heroCandidate = HomeFeedCatalogBuilder.pickFeaturedHero(deduped, dayOfYear)
            val baseCatalogRows = deduped.map { draft ->
                val cap = if (draft.style == HomeRowStyle.TOP_TEN) 10 else 24
                CatalogRowData(
                    key = draft.key,
                    title = draft.title,
                    items = draft.items.take(cap),
                    style = draft.style
                )
            }

            emit(
                HomeFeedEmission(
                    feed = HomeFeedData(
                        hero = heroCandidate,
                        continueWatching = continueWatching,
                        myList = myList,
                        catalogRows = baseCatalogRows,
                        addonsCount = cachedAddons.size,
                        heroTrailerIds = emptyList(),
                        platformBadges = platformBadges
                    ),
                    scanProgress = null,
                    activeFilterLabel = null
                )
            )
            if (heroCandidate != null) {
                val heroTrailerIds = withTimeoutOrNull(2_500L) {
                    addonClient.fetchMeta(cachedAddons, heroCandidate.type, heroCandidate.id)?.trailerYoutubeIds()
                }.orEmpty()
                if (heroTrailerIds.isNotEmpty()) {
                    emit(
                        HomeFeedEmission(
                            feed = HomeFeedData(
                                hero = heroCandidate,
                                continueWatching = continueWatching,
                                myList = myList,
                                catalogRows = baseCatalogRows,
                                addonsCount = cachedAddons.size,
                                heroTrailerIds = heroTrailerIds,
                                platformBadges = platformBadges
                            ),
                            scanProgress = null,
                            activeFilterLabel = null
                        )
                    )
                }
            }
            return
        }

        val filterLabel = StreamAvailabilityFilter.filterLabel(preferredAudioMode, preferredLanguage)
        val candidates = interleaveCandidates(rawDrafts.map { it.items }, maxUnique = 140)
        var lockedHero: MetaPreview? = null
        var lockedHeroTrailers: List<String> = emptyList()
        var lastFilteredRows: List<CatalogRowData> = emptyList()

        coroutineScope {
            var heroTrailerDeferred: Deferred<List<String>>? = null

            availabilityService.scanCandidates(candidates, cachedAddons, preferredAudioMode, preferredLanguage)
                .collect { snapshot ->
                    val availableDrafts = rawDrafts.mapNotNull { draft ->
                        val filteredItems = draft.items.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }
                        if (filteredItems.isEmpty()) null else draft.copy(items = filteredItems)
                    }
                    val dedupedDrafts = HomeFeedCatalogBuilder.deduplicateRows(availableDrafts, maxItemsPerRow = 24)
                    val filteredRows = dedupedDrafts.map { draft ->
                        val cap = if (draft.style == HomeRowStyle.TOP_TEN) 10 else 24
                        CatalogRowData(
                            key = draft.key,
                            title = draft.title,
                            items = draft.items.take(cap),
                            style = draft.style
                        )
                    }
                    lastFilteredRows = filteredRows

                    if (lockedHero == null) {
                        val heroCandidate = HomeFeedCatalogBuilder.pickFeaturedHero(dedupedDrafts, dayOfYear)
                        if (heroCandidate != null) {
                            lockedHero = heroCandidate
                            heroTrailerDeferred = async {
                                withTimeoutOrNull(2_500L) {
                                    addonClient.fetchMeta(cachedAddons, heroCandidate.type, heroCandidate.id)
                                        ?.trailerYoutubeIds()
                                }.orEmpty()
                            }
                        }
                    }

                    if (lockedHeroTrailers.isEmpty() && heroTrailerDeferred?.isCompleted == true) {
                        lockedHeroTrailers = heroTrailerDeferred?.await().orEmpty()
                    }

                    emit(
                        HomeFeedEmission(
                            feed = HomeFeedData(
                                hero = lockedHero,
                                continueWatching = continueWatching,
                                myList = myList,
                                catalogRows = filteredRows,
                                addonsCount = cachedAddons.size,
                                heroTrailerIds = lockedHeroTrailers,
                                platformBadges = platformBadges
                            ),
                            scanProgress = toScanProgress(snapshot, filterLabel),
                            activeFilterLabel = filterLabel
                        )
                    )
                }

            val pendingTrailerDef = heroTrailerDeferred
            if (pendingTrailerDef != null && lockedHeroTrailers.isEmpty()) {
                val resolvedTrailers = pendingTrailerDef.await()
                if (resolvedTrailers.isNotEmpty()) {
                    emit(
                        HomeFeedEmission(
                            feed = HomeFeedData(
                                hero = lockedHero,
                                continueWatching = continueWatching,
                                myList = myList,
                                catalogRows = lastFilteredRows,
                                addonsCount = cachedAddons.size,
                                heroTrailerIds = resolvedTrailers,
                                platformBadges = platformBadges
                            ),
                            scanProgress = null,
                            activeFilterLabel = filterLabel
                        )
                    )
                }
            }
        }
    }

    fun observeSearch(
        profile: UserProfile,
        query: String
    ): Flow<SearchEmission> = flow {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            emit(SearchEmission(emptyList(), emptyList()))
            return@flow
        }

        val settings = currentSettings()
        val eff = settings.forProfile(profile)
        val addons = ensureAddonsLoaded()

        val (rawMovies, rawSeries) = coroutineScope {
            val searchableCatalogs = mutableListOf<Pair<InstalledAddon, CatalogDefinition>>()
            for (addon in addons) {
                for (catalog in addon.manifest.catalogs) {
                    if (catalog.supportsSearch && (catalog.type == "movie" || catalog.type == "series")) {
                        searchableCatalogs += addon to catalog
                    }
                }
            }

            val prioritized = searchableCatalogs
                .sortedBy { if (it.first.manifest.id.contains("cinemeta", ignoreCase = true)) 1 else 0 }
                .distinctBy { it.first.manifest.id to "${it.second.type}:${it.second.id}" }
                .take(10)

            val channel = Channel<Triple<Int, String, List<MetaPreview>>>(Channel.UNLIMITED)
            val catalogJobs = prioritized.mapIndexed { index, (addon, catalog) ->
                launch {
                    val metas = withTimeoutOrNull(3_500L) {
                        addonClient.fetchCatalog(addon, catalog, cleanQuery)
                    }.orEmpty()
                    channel.trySend(Triple(index, catalog.type, metas))
                }
            }

            val batches = mutableListOf<Triple<Int, String, List<MetaPreview>>>()
            val wallStartMs = System.currentTimeMillis()
            var firstNonEmptyAtMs: Long? = null
            var received = 0
            try {
                while (received < catalogJobs.size) {
                    val now = System.currentTimeMillis()
                    val remainingOverall = 3_500L - (now - wallStartMs)
                    val remaining = if (firstNonEmptyAtMs != null) {
                        minOf(remainingOverall, 450L - (now - firstNonEmptyAtMs))
                    } else {
                        remainingOverall
                    }
                    if (remaining <= 0L) break

                    val batch = withTimeoutOrNull(remaining) { channel.receive() } ?: break
                    received++
                    batches += batch
                    if (firstNonEmptyAtMs == null && batch.third.isNotEmpty()) {
                        firstNonEmptyAtMs = System.currentTimeMillis()
                    }
                }
            } finally {
                catalogJobs.forEach { it.cancel() }
                channel.close()
            }

            val results = batches
                .sortedBy { it.first }
                .map { it.second to it.third }

            val movies = results.filter { it.first == "movie" }
                .flatMap { it.second }
                .distinctBy { it.imdbId?.takeIf { id -> id.isNotBlank() } ?: it.id }
                .take(24)

            val series = results.filter { it.first == "series" }
                .flatMap { it.second }
                .distinctBy { it.imdbId?.takeIf { id -> id.isNotBlank() } ?: it.id }
                .take(24)

            if (!profile.isKids) {
                movies to series
            } else {
                // Strict verification for Kids: Cinemeta search omits genres on previews,
                // so fetch MetaDetail for top matches and filter with KidsContentFilter.
                val verifiedMoviesDef = movies.take(8).map { preview ->
                    async {
                        val detail = withTimeoutOrNull(3_000L) {
                            addonClient.fetchMeta(addons, "movie", preview.id)
                        }
                        if (detail != null && KidsContentFilter.isKidSafe(detail)) detail.toPreview() else null
                    }
                }
                val verifiedSeriesDef = series.take(8).map { preview ->
                    async {
                        val detail = withTimeoutOrNull(3_000L) {
                            addonClient.fetchMeta(addons, "series", preview.id)
                        }
                        if (detail != null && KidsContentFilter.isKidSafe(detail)) detail.toPreview() else null
                    }
                }
                verifiedMoviesDef.awaitAll().filterNotNull() to verifiedSeriesDef.awaitAll().filterNotNull()
            }
        }

        val shouldFilter = eff.hideUnavailableContent && availabilityService.hasStreamAddons(addons)
        if (!shouldFilter || (rawMovies.isEmpty() && rawSeries.isEmpty())) {
            emit(SearchEmission(movies = rawMovies, series = rawSeries))
            return@flow
        }

        val filterLabel = StreamAvailabilityFilter.filterLabel(eff.preferredAudioMode, eff.preferredLanguage)
        val candidates = interleaveCandidates(listOf(rawMovies.take(10), rawSeries.take(10)), maxUnique = 20)

        availabilityService.scanCandidates(candidates, addons, eff.preferredAudioMode, eff.preferredLanguage)
            .collect { snapshot ->
                val filteredMovies = rawMovies.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }
                val filteredSeries = rawSeries.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }
                val unavailableCount = rawMovies.count { previewAvailabilityKey(it) in snapshot.rejectedKeys } +
                    rawSeries.count { previewAvailabilityKey(it) in snapshot.rejectedKeys }

                emit(
                    SearchEmission(
                        movies = filteredMovies,
                        series = filteredSeries,
                        rawMovies = rawMovies,
                        rawSeries = rawSeries,
                        verifiedAvailableKeys = snapshot.matchedKeys,
                        verifiedUnavailableKeys = snapshot.rejectedKeys,
                        scanProgress = toScanProgress(snapshot, filterLabel),
                        activeFilterLabel = filterLabel,
                        hiddenByFilterCount = unavailableCount
                    )
                )
            }
    }

    suspend fun loadMetaDetail(type: String, id: String): MetaDetail? {
        val addons = ensureAddonsLoaded()
        return addonClient.fetchMeta(addons, type, id)
    }

    fun isInMyList(profile: UserProfile, itemId: String): Boolean {
        return if (profile.syncWithStremioCloud) {
            cachedCloudLibrary.any { it.id == itemId && !it.removed && !it.temp }
        } else {
            latestSettings.forProfile(profile).myList.any { it.id == itemId && !it.removed }
        }
    }

    fun getLibraryProgressItem(profile: UserProfile, itemId: String): LibraryItem? {
        return if (profile.syncWithStremioCloud) {
            cachedCloudLibrary.firstOrNull { it.id == itemId && !it.removed }
        } else {
            latestSettings.forProfile(profile).watchProgress.firstOrNull { it.id == itemId && !it.removed }
        }
    }

    fun getWatchedVideoIds(profile: UserProfile, itemId: String): Set<String> {
        val stored = latestSettings.forProfile(profile).watchedVideos[itemId].orEmpty()
        val item = getLibraryProgressItem(profile, itemId)
        return WatchedStateHelper.extractWatchedVideoIds(item, stored)
    }

    suspend fun toggleMovieWatched(profile: UserProfile, detail: MetaDetail): Boolean {
        val now = isoNow()
        val currentlyWatched = detail.id in getWatchedVideoIds(profile, detail.id)
        val nowWatched = !currentlyWatched

        preferences.updateProfileData(profile) { data ->
            val currentList = data.watchedVideos[detail.id].orEmpty()
            val nextWatchedMap = if (nowWatched) {
                val updated = if (detail.id in currentList) currentList else currentList + detail.id
                data.watchedVideos + (detail.id to updated)
            } else {
                val updated = currentList.filterNot { it == detail.id }
                if (updated.isEmpty()) data.watchedVideos - detail.id else data.watchedVideos + (detail.id to updated)
            }

            if (profile.syncWithStremioCloud) {
                data.copy(watchedVideos = nextWatchedMap)
            } else {
                val existing = data.watchProgress.firstOrNull { it.id == detail.id }
                val nextState = (existing?.state ?: LibraryState()).let { base ->
                    if (nowWatched) {
                        base.copy(
                            lastWatched = now,
                            timeOffset = 0L,
                            flaggedWatched = 1,
                            watched = detail.id,
                            timesWatched = (base.timesWatched + 1).coerceAtLeast(1)
                        )
                    } else {
                        base.copy(
                            timeOffset = 0L,
                            flaggedWatched = 0,
                            watched = null,
                            timesWatched = 0
                        )
                    }
                }
                val entry = (existing ?: LibraryItem(
                    id = detail.id,
                    name = detail.name,
                    type = detail.type,
                    poster = detail.bestPosterUrl,
                    background = detail.bestBackdropUrl,
                    logo = detail.logo,
                    removed = false,
                    temp = true,
                    ctime = now
                )).copy(
                    name = detail.name,
                    poster = detail.bestPosterUrl ?: existing?.poster,
                    background = detail.bestBackdropUrl ?: existing?.background,
                    removed = false,
                    mtime = now,
                    state = nextState
                )
                data.copy(
                    watchedVideos = nextWatchedMap,
                    watchProgress = data.watchProgress.filterNot { it.id == detail.id } + entry
                )
            }
        }

        if (profile.syncWithStremioCloud) {
            val authKey = currentSettings().authKey
            if (!authKey.isNullOrBlank()) {
                cloudLibraryMutex.withLock {
                    ensureCloudLibraryLoadedLocked(authKey)
                    val existing = cachedCloudLibrary.firstOrNull { it.id == detail.id }
                    val nextState = (existing?.state ?: LibraryState()).let { base ->
                        if (nowWatched) {
                            base.copy(
                                lastWatched = now,
                                timeOffset = 0L,
                                flaggedWatched = 1,
                                watched = detail.id,
                                timesWatched = (base.timesWatched + 1).coerceAtLeast(1)
                            )
                        } else {
                            base.copy(
                                timeOffset = 0L,
                                flaggedWatched = 0,
                                watched = null,
                                timesWatched = 0
                            )
                        }
                    }
                    val item = (existing ?: LibraryItem(
                        id = detail.id,
                        name = detail.name,
                        type = detail.type,
                        poster = detail.bestPosterUrl,
                        background = detail.bestBackdropUrl,
                        logo = detail.logo,
                        removed = false,
                        temp = true,
                        ctime = now
                    )).copy(
                        name = detail.name,
                        poster = detail.bestPosterUrl ?: existing?.poster,
                        background = detail.bestBackdropUrl ?: existing?.background,
                        removed = false,
                        mtime = now,
                        state = nextState
                    )
                    if (suspendRunCatching { stremioApi.putLibraryItem(authKey, item) }.getOrDefault(false)) {
                        cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == detail.id } + item
                    }
                }
            }
        }

        latestSettings = preferences.current()
        return nowWatched
    }

    suspend fun toggleEpisodeWatched(
        profile: UserProfile,
        detail: MetaDetail,
        episode: EpisodeVideo
    ): Boolean {
        val now = isoNow()
        val currentlyWatched = episode.id in getWatchedVideoIds(profile, detail.id)
        val nowWatched = !currentlyWatched
        val nextReleased = if (nowWatched) {
            WatchedStateHelper.findNextReleasedEpisode(detail.videos, episode.id)
        } else null

        fun buildNextLibraryItem(existing: LibraryItem?): LibraryItem? {
            if (!nowWatched) {
                if (existing == null) return null
                val clearedState = if (existing.state.watched == episode.id) {
                    existing.state.copy(watched = null, flaggedWatched = 0)
                } else existing.state
                return existing.copy(mtime = now, state = clearedState)
            }
            val shouldUpdateActive = existing == null ||
                existing.state.videoId.isNullOrBlank() ||
                existing.state.videoId == episode.id
            if (!shouldUpdateActive) return existing
            val base = existing?.state ?: LibraryState()
            val nextState = if (nextReleased != null) {
                base.copy(
                    lastWatched = now,
                    timeOffset = 0L,
                    timeWatched = 0L,
                    duration = 0L,
                    flaggedWatched = 0,
                    videoId = nextReleased.id,
                    season = nextReleased.season,
                    episode = nextReleased.episode,
                    watched = episode.id,
                    timesWatched = base.timesWatched + 1
                )
            } else {
                base.copy(
                    lastWatched = now,
                    timeOffset = 0L,
                    timeWatched = 0L,
                    duration = 0L,
                    flaggedWatched = 1,
                    videoId = episode.id,
                    season = episode.season,
                    episode = episode.episode,
                    watched = episode.id,
                    timesWatched = base.timesWatched + 1
                )
            }
            return (existing ?: LibraryItem(
                id = detail.id,
                name = detail.name,
                type = detail.type,
                poster = detail.bestPosterUrl,
                background = detail.bestBackdropUrl,
                logo = detail.logo,
                removed = false,
                temp = true,
                ctime = now
            )).copy(
                name = detail.name,
                poster = detail.bestPosterUrl ?: existing?.poster,
                background = detail.bestBackdropUrl ?: existing?.background,
                removed = false,
                mtime = now,
                state = nextState
            )
        }

        preferences.updateProfileData(profile) { data ->
            val currentList = data.watchedVideos[detail.id].orEmpty()
            val nextWatchedMap = if (nowWatched) {
                val updated = if (episode.id in currentList) currentList else currentList + episode.id
                data.watchedVideos + (detail.id to updated)
            } else {
                val updated = currentList.filterNot { it == episode.id }
                if (updated.isEmpty()) data.watchedVideos - detail.id else data.watchedVideos + (detail.id to updated)
            }

            if (profile.syncWithStremioCloud) {
                data.copy(watchedVideos = nextWatchedMap)
            } else {
                val existing = data.watchProgress.firstOrNull { it.id == detail.id }
                val updatedEntry = buildNextLibraryItem(existing)
                val nextProgress = if (updatedEntry != null) {
                    data.watchProgress.filterNot { it.id == detail.id } + updatedEntry
                } else data.watchProgress
                data.copy(watchedVideos = nextWatchedMap, watchProgress = nextProgress)
            }
        }

        if (profile.syncWithStremioCloud) {
            val authKey = currentSettings().authKey
            if (!authKey.isNullOrBlank()) {
                cloudLibraryMutex.withLock {
                    ensureCloudLibraryLoadedLocked(authKey)
                    val existing = cachedCloudLibrary.firstOrNull { it.id == detail.id }
                    val updatedEntry = buildNextLibraryItem(existing)
                    if (updatedEntry != null &&
                        suspendRunCatching { stremioApi.putLibraryItem(authKey, updatedEntry) }.getOrDefault(false)
                    ) {
                        cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == detail.id } + updatedEntry
                    }
                }
            }
        }

        latestSettings = preferences.current()
        return nowWatched
    }

    suspend fun removeFromContinueWatching(profile: UserProfile, itemId: String) {
        val now = isoNow()
        if (!profile.syncWithStremioCloud) {
            preferences.updateProfileData(profile) { data ->
                val existing = data.watchProgress.firstOrNull { it.id == itemId } ?: return@updateProfileData data
                val cleared = existing.copy(
                    mtime = now,
                    state = existing.state.copy(
                        lastWatched = null,
                        timeOffset = 0L,
                        duration = 0L,
                        flaggedWatched = 0,
                        videoId = null,
                        season = 0,
                        episode = 0
                    )
                )
                data.copy(watchProgress = data.watchProgress.filterNot { it.id == itemId } + cleared)
            }
            latestSettings = preferences.current()
            return
        }

        val authKey = currentSettings().authKey ?: return
        cloudLibraryMutex.withLock {
            ensureCloudLibraryLoadedLocked(authKey)
            val existing = cachedCloudLibrary.firstOrNull { it.id == itemId } ?: return
            val cleared = existing.copy(
                mtime = now,
                state = existing.state.copy(
                    lastWatched = null,
                    timeOffset = 0L,
                    duration = 0L,
                    flaggedWatched = 0,
                    videoId = null,
                    season = 0,
                    episode = 0
                )
            )
            if (suspendRunCatching { stremioApi.putLibraryItem(authKey, cleared) }.getOrDefault(false)) {
                cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == itemId } + cleared
            }
        }
    }

    suspend fun toggleMyList(profile: UserProfile, detail: MetaDetail): Boolean {
        val now = isoNow()
        if (!profile.syncWithStremioCloud) {
            var nowSaved = false
            preferences.updateProfileData(profile) { data ->
                val currentlySaved = data.myList.any { it.id == detail.id && !it.removed }
                nowSaved = !currentlySaved
                val nextList = if (currentlySaved) {
                    data.myList.filterNot { it.id == detail.id }
                } else {
                    val entry = LibraryItem(
                        id = detail.id,
                        name = detail.name,
                        type = detail.type,
                        poster = detail.bestPosterUrl,
                        background = detail.bestBackdropUrl,
                        logo = detail.logo,
                        removed = false,
                        temp = false,
                        ctime = now,
                        mtime = now
                    )
                    data.myList.filterNot { it.id == detail.id } + entry
                }
                data.copy(myList = nextList)
            }
            latestSettings = preferences.current()
            return nowSaved
        }

        val authKey = currentSettings().authKey ?: return false
        return cloudLibraryMutex.withLock {
            ensureCloudLibraryLoadedLocked(authKey)
            val existing = cachedCloudLibrary.firstOrNull { it.id == detail.id }
            val currentlySaved = existing != null && !existing.removed && !existing.temp

            val updated = if (currentlySaved) {
                val hasHistory = existing!!.state.timeOffset > 0L ||
                    existing.state.timesWatched > 0 ||
                    existing.state.flaggedWatched > 0 ||
                    !existing.state.lastWatched.isNullOrBlank()
                if (hasHistory) {
                    existing.copy(temp = true, removed = false, mtime = now)
                } else {
                    existing.copy(removed = true, mtime = now)
                }
            } else {
                (existing ?: LibraryItem(
                    id = detail.id,
                    name = detail.name,
                    type = detail.type,
                    poster = detail.bestPosterUrl,
                    background = detail.bestBackdropUrl,
                    logo = detail.logo,
                    ctime = now
                )).copy(
                    name = detail.name,
                    poster = detail.bestPosterUrl ?: existing?.poster,
                    background = detail.bestBackdropUrl ?: existing?.background,
                    removed = false,
                    temp = false,
                    mtime = now
                )
            }

            val pushed = suspendRunCatching { stremioApi.putLibraryItem(authKey, updated) }.getOrDefault(false)
            if (pushed) {
                cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == detail.id } + updated
                !currentlySaved
            } else {
                currentlySaved
            }
        }
    }

    suspend fun resolveOneClickPlayback(
        profile: UserProfile,
        itemId: String,
        type: String,
        fallbackTitle: String,
        fallbackPoster: String?,
        fallbackBackdrop: String?,
        explicitEpisode: EpisodeVideo? = null,
        resumeOffsetFallbackMs: Long = 0L,
        preferredBingeGroup: String? = null
    ): ResolvedPlaybackTarget = coroutineScope {
        val settings = currentSettings()
        val effective = settings.forProfile(profile)
        val addons = ensureAddonsLoaded()

        val cloudLibraryDeferred = if (
            profile.syncWithStremioCloud &&
            !cloudLibraryLoaded &&
            !settings.authKey.isNullOrBlank()
        ) {
            async {
                withTimeoutOrNull(3_000L) {
                    suspendRunCatching { stremioApi.getLibraryItems(settings.authKey!!) }.getOrNull()
                }
            }
        } else null

        val metaDeferred = async {
            addonClient.fetchMeta(addons, type, itemId)
        }

        cloudLibraryDeferred?.await()?.let { loaded ->
            cloudLibraryMutex.withLock {
                cachedCloudLibrary = loaded
                cloudLibraryLoaded = true
            }
        }
        val existingLibrary = getLibraryProgressItem(profile, itemId)

        val meta = metaDeferred.await()
        if (profile.isKids && (meta == null || !KidsContentFilter.isKidSafe(meta))) {
            error("Ce contenu est restreint dans le profil Kids.")
        }

        val episodes = meta?.videos
            ?.filter { it.season > 0 }
            ?.sortedWith(compareBy<EpisodeVideo> { it.season }.thenBy { it.episode })
            .orEmpty()

        val selectedEpisode: EpisodeVideo? = when {
            explicitEpisode != null -> explicitEpisode
            type == "series" -> {
                val watchedIds = getWatchedVideoIds(profile, itemId)
                WatchedStateHelper.resolveResumeEpisode(
                    episodes = episodes,
                    libraryItem = existingLibrary,
                    watchedVideoIds = watchedIds
                )
            }
            else -> null
        }

        val videoId = selectedEpisode?.id ?: itemId
        val season = selectedEpisode?.season ?: 0
        val episodeNum = selectedEpisode?.episode ?: 0

        val libraryOffsetMs = when {
            explicitEpisode != null -> {
                if (existingLibrary?.state?.videoId == explicitEpisode.id) {
                    existingLibrary.state.timeOffset
                } else 0L
            }
            existingLibrary?.state?.videoId == videoId -> existingLibrary.state.timeOffset
            type == "movie" -> existingLibrary?.state?.timeOffset ?: 0L
            else -> 0L
        }
        val resumeOffsetMs = if (libraryOffsetMs > 0L) {
            libraryOffsetMs
        } else {
            resumeOffsetFallbackMs.coerceAtLeast(0L)
        }

        val canonicalImdb = meta?.canonicalImdbId()
        val (primaryStreamId, alternateStreamId) = when {
            type == "series" && canonicalImdb != null && season > 0 && episodeNum > 0 -> {
                val imdbEpId = "$canonicalImdb:$season:$episodeNum"
                imdbEpId to videoId.takeIf { it != imdbEpId }
            }
            type != "series" && canonicalImdb != null && canonicalImdb != videoId -> {
                canonicalImdb to videoId
            }
            else -> videoId to null
        }

        val isFrenchOriginal = meta?.isFrenchOriginal() == true
        val isOriginalPreferred = meta?.isOriginalLanguage(effective.preferredLanguage) == true
        val rawStreams = addonClient.fetchStreams(addons, type, primaryStreamId, alternateStreamId)
        if (type != "series" || (season == 1 && episodeNum == 1)) {
            availabilityService.recordFreshStreams(
                type = type,
                itemId = itemId,
                imdbId = canonicalImdb,
                rawGroups = rawStreams,
                addons = addons
            )
        }
        val avoidDolbyVision = when (settings.dolbyVisionPolicy) {
            DolbyVisionPolicy.AVOID -> true
            DolbyVisionPolicy.ALLOW -> false
            DolbyVisionPolicy.AUTO -> !deviceSupportsDolbyVision
        }
        val savedPref = effective.seriesTrackPrefs[itemId]
        val resolvedAudioMode = StreamSelector.resolveEffectiveAudioMode(
            defaultMode = effective.preferredAudioMode,
            isOriginalTargetLang = isOriginalPreferred,
            savedPref = savedPref,
            preferredLanguage = effective.preferredLanguage
        )
        val streamHint = savedPref?.let { pref ->
            PreferredStreamHint(
                url = if (type != "series") pref.preferredStreamUrl else null,
                filename = if (type != "series") pref.preferredStreamFilename else null,
                bingeGroup = pref.preferredStreamBingeGroup
            )
        }
        val rankedStreams = StreamSelector.rankStreams(
            rawGroups = rawStreams,
            preferredQuality = effective.preferredQuality,
            preferredAudioMode = resolvedAudioMode,
            preferredLanguage = effective.preferredLanguage,
            preferredBingeGroup = preferredBingeGroup ?: savedPref?.preferredStreamBingeGroup,
            avoidDolbyVision = avoidDolbyVision,
            preferredStreamHint = streamHint
        )
        val bestStream = rankedStreams.options.firstOrNull()?.stream
        val subFilename = bestStream?.behaviorHints?.filename?.takeIf { it.isNotBlank() }
            ?: bestStream?.title?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.contains('.') }
        val subVideoSize = bestStream?.behaviorHints?.videoSize
        val subtitles = addonClient.fetchSubtitles(
            addons = addons,
            type = type,
            videoId = primaryStreamId,
            filename = subFilename,
            videoSize = subVideoSize,
            preferredLanguage = effective.preferredLanguage
        )

        val episodeSubtitle = selectedEpisode?.let {
            "S${it.season} · E${it.episode} — ${it.displayTitle}"
        }

        ResolvedPlaybackTarget(
            itemId = itemId,
            type = type,
            title = meta?.name?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            subtitle = episodeSubtitle,
            posterUrl = meta?.bestPosterUrl ?: fallbackPoster,
            backdropUrl = meta?.bestBackdropUrl ?: fallbackBackdrop,
            videoId = videoId,
            season = season,
            episode = episodeNum,
            resumeOffsetMs = resumeOffsetMs,
            streams = rankedStreams,
            subtitles = subtitles,
            episodes = episodes,
            cast = meta?.initialCastMembers().orEmpty(),
            directors = meta?.director.orEmpty(),
            isFrenchOriginal = isFrenchOriginal,
            isOriginalPreferredLanguage = isOriginalPreferred,
            canonicalImdbId = canonicalImdb
        )
    }

    suspend fun fetchSkipSegments(target: ResolvedPlaybackTarget): List<SkipSegment> {
        val client = skipSegmentClient ?: return emptyList()
        val imdb = target.canonicalImdbId ?: target.itemId
        return client.fetchSegments(
            imdbId = imdb,
            type = target.type,
            season = target.season,
            episode = target.episode
        )
    }

    suspend fun enrichPlaybackCast(target: ResolvedPlaybackTarget): List<CastMember> {
        return castEnricher.enrichCast(
            type = target.type,
            itemId = target.itemId,
            initialCast = target.cast
        )
    }

    suspend fun syncPlaybackProgress(
        profile: UserProfile,
        target: ResolvedPlaybackTarget,
        positionMs: Long,
        durationMs: Long
    ) {
        val now = isoNow()
        val completed = durationMs > 0L && positionMs >= (durationMs * WatchedStateHelper.COMPLETION_RATIO).toLong()
        val watchedId = if (target.type == "series") target.videoId else target.itemId
        val nextReleasedEpisode = if (completed && target.type == "series") {
            WatchedStateHelper.findNextReleasedEpisode(target.episodes, target.videoId)
        } else null

        fun buildNextState(existing: LibraryItem?): LibraryState {
            val base = existing?.state ?: LibraryState()
            val alreadyCountedCompleted = if (target.type == "series") {
                base.watched == target.videoId
            } else {
                base.flaggedWatched > 0 && base.watched == watchedId
            }
            return if (completed) {
                val nextTimesWatched = if (alreadyCountedCompleted) {
                    base.timesWatched.coerceAtLeast(1)
                } else {
                    base.timesWatched + 1
                }
                if (target.type == "series" && nextReleasedEpisode != null) {
                    base.copy(
                        lastWatched = now,
                        timeWatched = 0L,
                        timeOffset = 0L,
                        duration = 0L,
                        flaggedWatched = 0,
                        videoId = nextReleasedEpisode.id,
                        watched = target.videoId,
                        timesWatched = nextTimesWatched,
                        season = nextReleasedEpisode.season,
                        episode = nextReleasedEpisode.episode
                    )
                } else {
                    base.copy(
                        lastWatched = now,
                        timeWatched = positionMs,
                        timeOffset = 0L,
                        duration = 0L,
                        flaggedWatched = 1,
                        videoId = target.videoId,
                        watched = watchedId,
                        timesWatched = nextTimesWatched,
                        season = target.season,
                        episode = target.episode
                    )
                }
            } else {
                base.copy(
                    lastWatched = now,
                    timeWatched = positionMs,
                    timeOffset = positionMs,
                    duration = durationMs.coerceAtLeast(0L),
                    flaggedWatched = 0,
                    videoId = target.videoId,
                    season = target.season,
                    episode = target.episode
                )
            }
        }

        if (completed || !profile.syncWithStremioCloud) {
            preferences.updateProfileData(profile) { data ->
                val nextWatchedMap = if (completed && watchedId.isNotBlank()) {
                    val prevList = data.watchedVideos[target.itemId].orEmpty()
                    val updated = if (watchedId in prevList) prevList else prevList + watchedId
                    data.watchedVideos + (target.itemId to updated)
                } else {
                    data.watchedVideos
                }

                if (profile.syncWithStremioCloud) {
                    data.copy(watchedVideos = nextWatchedMap)
                } else {
                    val existing = data.watchProgress.firstOrNull { it.id == target.itemId }
                    val nextState = buildNextState(existing)
                    val entry = (existing ?: LibraryItem(
                        id = target.itemId,
                        name = target.title,
                        type = target.type,
                        poster = target.posterUrl,
                        background = target.backdropUrl,
                        removed = false,
                        temp = true,
                        ctime = now
                    )).copy(
                        name = target.title,
                        poster = target.posterUrl ?: existing?.poster,
                        background = target.backdropUrl ?: existing?.background,
                        removed = false,
                        mtime = now,
                        state = nextState
                    )
                    data.copy(
                        watchedVideos = nextWatchedMap,
                        watchProgress = data.watchProgress.filterNot { it.id == target.itemId } + entry
                    )
                }
            }
            latestSettings = preferences.current()
        }

        if (!profile.syncWithStremioCloud) return

        val authKey = currentSettings().authKey ?: return
        cloudLibraryMutex.withLock {
            ensureCloudLibraryLoadedLocked(authKey)
            val existing = cachedCloudLibrary.firstOrNull { it.id == target.itemId }
            val alreadyPushedCompleted = completed && existing != null && if (target.type == "series") {
                existing.state.watched == target.videoId
            } else {
                existing.state.flaggedWatched > 0 && existing.state.watched == watchedId
            }
            if (alreadyPushedCompleted) return

            val nextState = buildNextState(existing)
            val item = (existing ?: LibraryItem(
                id = target.itemId,
                name = target.title,
                type = target.type,
                poster = target.posterUrl,
                background = target.backdropUrl,
                removed = false,
                temp = true,
                ctime = now
            )).copy(
                name = target.title,
                poster = target.posterUrl ?: existing?.poster,
                background = target.backdropUrl ?: existing?.background,
                removed = false,
                mtime = now,
                state = nextState
            )

            if (suspendRunCatching { stremioApi.putLibraryItem(authKey, item) }.getOrDefault(false)) {
                cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == target.itemId } + item
            }
        }
    }

    fun observeDiscoverFeed(profile: UserProfile): Flow<DiscoverFeedEmission> = flow {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val settings = currentSettings()
        val eff = settings.forProfile(profile)
        val addons = ensureAddonsLoaded()
        val shouldFilter = eff.hideUnavailableContent && availabilityService.hasStreamAddons(addons)
        val platformPoolLimit = if (shouldFilter) 36 else 24

        if (profile.isKids) {
            val (kidsPools, platformPools) = coroutineScope {
                val platformPoolsDef = async { fetchPlatformPools(profile) }
                val famMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top", "Family") }.orEmpty() }
                val animMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top", "Animation") }.orEmpty() }
                val famSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "top", "Family") }.orEmpty() }
                val animSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "top", "Animation") }.orEmpty() }
                val yearMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "year", currentYear.toString()) }.orEmpty() }
                val yearSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "year", currentYear.toString()) }.orEmpty() }
                val advMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top", "Adventure") }.orEmpty() }
                val fanMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top", "Fantasy") }.orEmpty() }

                val famM = famMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
                val animM = animMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
                val famS = famSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
                val animS = animSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
                val newM = yearMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
                val newS = yearSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
                val advM = advMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
                val fanM = fanMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }

                val kidsLibrary = eff.watchProgress + eff.myList
                val seenIds = kidsLibrary.map { it.id }.toSet()
                val forYou = (animM + famM + animS + famS + advM + fanM)
                    .filter { it.id !in seenIds }
                    .distinctBy { it.id }
                    .take(if (shouldFilter) 36 else 18)

                KidsDiscoverPools(
                    famMovies = famM,
                    animMovies = animM,
                    famSeries = famS,
                    animSeries = animS,
                    newMovies = newM,
                    newSeries = newS,
                    advMovies = advM,
                    fanMovies = fanM,
                    forYou = forYou
                ) to platformPoolsDef.await()
            }

            val condensedMovies = StreamingPlatformAggregator.buildCondensedTrending(
                moviesByPlatform = platformPools.moviesByPlatform,
                seriesByPlatform = emptyMap(),
                maxItems = platformPoolLimit
            )
            val condensedSeries = StreamingPlatformAggregator.buildCondensedTrending(
                moviesByPlatform = emptyMap(),
                seriesByPlatform = platformPools.seriesByPlatform,
                maxItems = platformPoolLimit
            )
            val platformBadges = condensedMovies.platformBadgesById + condensedSeries.platformBadgesById

            val topMoviesPool = (kidsPools.animMovies + kidsPools.famMovies).distinctBy { it.id }.take(if (shouldFilter) 30 else 10)
            val topSeriesPool = (kidsPools.animSeries + kidsPools.famSeries).distinctBy { it.id }.take(if (shouldFilter) 30 else 10)
            val newMoviesPool = kidsPools.newMovies.take(if (shouldFilter) 36 else 18)
            val newSeriesPool = kidsPools.newSeries.take(if (shouldFilter) 36 else 18)
            val advPool = kidsPools.advMovies.take(if (shouldFilter) 30 else 16)
            val fanPool = kidsPools.fanMovies.take(if (shouldFilter) 30 else 16)
            val ratedMoviesPool = (kidsPools.famMovies + kidsPools.animMovies).distinctBy { it.id }
                .sortedByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
                .take(if (shouldFilter) 36 else 16)
            val ratedSeriesPool = (kidsPools.famSeries + kidsPools.animSeries).distinctBy { it.id }
                .sortedByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
                .take(if (shouldFilter) 36 else 16)

            fun projectKids(matched: Set<String>?): DiscoverFeedData {
                fun List<MetaPreview>.keep(limit: Int): List<MetaPreview> =
                    if (matched == null) take(limit)
                    else filter { previewAvailabilityKey(it) in matched }.take(limit)

                val advFiltered = advPool.keep(16)
                val fanFiltered = fanPool.keep(16)
                val spotlights = buildList {
                    if (advFiltered.isNotEmpty()) add(CatalogRowData("kids_adv", "Aventures Kids", advFiltered))
                    if (fanFiltered.isNotEmpty()) add(CatalogRowData("kids_fan", "Magie & Fantastique", fanFiltered))
                }
                return DiscoverFeedData(
                    topMovies = topMoviesPool.keep(10),
                    topSeries = topSeriesPool.keep(10),
                    newReleasesMovies = newMoviesPool.keep(18),
                    newReleasesSeries = newSeriesPool.keep(18),
                    forYouTitle = "Sélection spéciale Kids",
                    forYouItems = kidsPools.forYou.keep(18),
                    genreSpotlights = spotlights,
                    topRatedMovies = ratedMoviesPool.keep(16),
                    topRatedSeries = ratedSeriesPool.keep(16),
                    currentYear = currentYear,
                    platformTrendingMovies = condensedMovies.items.keep(24),
                    platformTrendingSeries = condensedSeries.items.keep(24),
                    platformBadges = platformBadges
                )
            }

            if (!shouldFilter) {
                emit(DiscoverFeedEmission(projectKids(null), null, null))
                return@flow
            }

            val filterLabel = StreamAvailabilityFilter.filterLabel(eff.preferredAudioMode, eff.preferredLanguage)
            val candidates = interleaveCandidates(
                listOf(
                    condensedMovies.items, condensedSeries.items,
                    kidsPools.forYou, topMoviesPool, topSeriesPool,
                    newMoviesPool, newSeriesPool, advPool, fanPool,
                    ratedMoviesPool, ratedSeriesPool
                ),
                maxUnique = 120
            )
            availabilityService.scanCandidates(candidates, addons, eff.preferredAudioMode, eff.preferredLanguage)
                .collect { snapshot ->
                    emit(
                        DiscoverFeedEmission(
                            feed = projectKids(snapshot.matchedKeys),
                            scanProgress = toScanProgress(snapshot, filterLabel),
                            activeFilterLabel = filterLabel
                        )
                    )
                }
            return@flow
        }

        // Adult profiles
        val (adultPools, platformPools) = coroutineScope {
            val platformPoolsDef = async { fetchPlatformPools(profile) }
            val cloudLibraryDeferred = if (profile.syncWithStremioCloud && !cloudLibraryLoaded && !settings.authKey.isNullOrBlank()) {
                async {
                    val fetched = suspendRunCatching { stremioApi.getLibraryItems(settings.authKey) }.getOrNull()
                    if (fetched != null) {
                        cloudLibraryMutex.withLock {
                            cachedCloudLibrary = fetched
                            cloudLibraryLoaded = true
                        }
                        fetched
                    } else {
                        cachedCloudLibrary
                    }
                }
            } else null

            val topMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top") }.orEmpty() }
            val topSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "top") }.orEmpty() }
            val newMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "year", currentYear.toString()) }.orEmpty() }
            val newSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "year", currentYear.toString()) }.orEmpty() }
            val ratedMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "imdbRating") }.orEmpty() }
            val ratedSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "imdbRating") }.orEmpty() }

            val profileLibrary = if (profile.syncWithStremioCloud) {
                cloudLibraryDeferred?.await() ?: cachedCloudLibrary
            } else {
                (eff.watchProgress + eff.myList).distinctBy { it.id }
            }

            val recentSample = profileLibrary
                .filter { !it.removed }
                .sortedByDescending { it.state.lastWatched ?: it.mtime ?: it.ctime ?: "" }
                .take(6)

            val metaById = recentSample.map { item ->
                async {
                    val detail = withTimeoutOrNull(4_000L) {
                        addonClient.fetchMeta(addons, item.type, item.id)
                    }
                    if (detail != null) item.id to detail else null
                }
            }.awaitAll().filterNotNull().toMap()
            val tasteProfile = RecommendationEngine.buildTasteProfile(profileLibrary, metaById)

            val spotlightGenres = tasteProfile.topGenres.take(2).ifEmpty { listOf("Sci-Fi", "Thriller") }
            val spotlightDeferred = spotlightGenres.map { genre ->
                async {
                    val mDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("movie", "top", genre) }.orEmpty() }
                    val sDef = async { withTimeoutOrNull(4_500L) { addonClient.fetchCinemetaCatalog("series", "top", genre) }.orEmpty() }
                    genre to (mDef.await() to sDef.await())
                }
            }

            val topMoviesRaw = topMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val topSeriesRaw = topSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val newMoviesRaw = newMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val newSeriesRaw = newSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val ratedMoviesRaw = ratedMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val ratedSeriesRaw = ratedSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val spotlightsRaw = spotlightDeferred.awaitAll()
            val pools = platformPoolsDef.await()

            val candidatesForUser = buildList {
                spotlightsRaw.forEach { (_, pair) ->
                    addAll(pair.first)
                    addAll(pair.second)
                }
                addAll(topMoviesRaw)
                addAll(topSeriesRaw)
                addAll(ratedMoviesRaw)
                addAll(ratedSeriesRaw)
            }

            val forYouItems = RecommendationEngine.rankForUser(
                candidates = candidatesForUser,
                profile = tasteProfile,
                currentYear = currentYear,
                limit = if (shouldFilter) 36 else 20
            )

            val forYouTitle = if (!tasteProfile.anchorTitle.isNullOrBlank()) {
                "Parce que vous aimez ${tasteProfile.anchorTitle}"
            } else {
                "Recommandé pour ${profile.name}"
            }

            val genreSpotlights = spotlightsRaw.mapNotNull { (genre, pair) ->
                val pairLimit = if (shouldFilter) 18 else 10
                val combined = pair.first.take(pairLimit)
                    .zip(pair.second.take(pairLimit))
                    .flatMap { listOf(it.first, it.second) }
                    .ifEmpty { pair.first + pair.second }
                    .filter { it.id !in tasteProfile.seenIds && !it.bestPosterUrl.isNullOrBlank() }
                    .distinctBy { it.id }
                    .take(if (shouldFilter) 30 else 18)
                if (combined.isEmpty()) null
                else CatalogRowData(
                    key = "spotlight_$genre",
                    title = "Sélection ${RecommendationEngine.localizeGenre(genre)}",
                    items = combined
                )
            }

            AdultDiscoverPools(
                topMovies = topMoviesRaw.take(if (shouldFilter) 30 else 10),
                topSeries = topSeriesRaw.take(if (shouldFilter) 30 else 10),
                newMovies = newMoviesRaw.take(if (shouldFilter) 36 else 20),
                newSeries = newSeriesRaw.take(if (shouldFilter) 36 else 20),
                forYouTitle = forYouTitle,
                forYouItems = forYouItems,
                genreSpotlights = genreSpotlights,
                topRatedMovies = ratedMoviesRaw.filter { it.id !in tasteProfile.seenIds }
                    .take(if (shouldFilter) 36 else 20),
                topRatedSeries = ratedSeriesRaw.filter { it.id !in tasteProfile.seenIds }
                    .take(if (shouldFilter) 36 else 20)
            ) to pools
        }

        val condensedMovies = StreamingPlatformAggregator.buildCondensedTrending(
            moviesByPlatform = platformPools.moviesByPlatform,
            seriesByPlatform = emptyMap(),
            maxItems = platformPoolLimit
        )
        val condensedSeries = StreamingPlatformAggregator.buildCondensedTrending(
            moviesByPlatform = emptyMap(),
            seriesByPlatform = platformPools.seriesByPlatform,
            maxItems = platformPoolLimit
        )
        val platformBadges = condensedMovies.platformBadgesById + condensedSeries.platformBadgesById

        fun projectAdult(matched: Set<String>?): DiscoverFeedData {
            fun List<MetaPreview>.keep(limit: Int): List<MetaPreview> =
                if (matched == null) take(limit)
                else filter { previewAvailabilityKey(it) in matched }.take(limit)

            val spotlights = adultPools.genreSpotlights.mapNotNull { row ->
                val kept = row.items.keep(18)
                if (kept.isEmpty()) null else row.copy(items = kept)
            }
            return DiscoverFeedData(
                topMovies = adultPools.topMovies.keep(10),
                topSeries = adultPools.topSeries.keep(10),
                newReleasesMovies = adultPools.newMovies.keep(20),
                newReleasesSeries = adultPools.newSeries.keep(20),
                forYouTitle = adultPools.forYouTitle,
                forYouItems = adultPools.forYouItems.keep(20),
                genreSpotlights = spotlights,
                topRatedMovies = adultPools.topRatedMovies.keep(20),
                topRatedSeries = adultPools.topRatedSeries.keep(20),
                currentYear = currentYear,
                platformTrendingMovies = condensedMovies.items.keep(24),
                platformTrendingSeries = condensedSeries.items.keep(24),
                platformBadges = platformBadges
            )
        }

        if (!shouldFilter) {
            emit(DiscoverFeedEmission(projectAdult(null), null, null))
            return@flow
        }

        val filterLabel = StreamAvailabilityFilter.filterLabel(eff.preferredAudioMode, eff.preferredLanguage)
        val candidates = interleaveCandidates(
            listOf(
                condensedMovies.items,
                condensedSeries.items,
                adultPools.forYouItems,
                adultPools.topMovies,
                adultPools.topSeries,
                adultPools.newMovies,
                adultPools.newSeries
            ) + adultPools.genreSpotlights.map { it.items } + listOf(
                adultPools.topRatedMovies,
                adultPools.topRatedSeries
            ),
            maxUnique = 120
        )

        availabilityService.scanCandidates(candidates, addons, eff.preferredAudioMode, eff.preferredLanguage)
            .collect { snapshot ->
                emit(
                    DiscoverFeedEmission(
                        feed = projectAdult(snapshot.matchedKeys),
                        scanProgress = toScanProgress(snapshot, filterLabel),
                        activeFilterLabel = filterLabel
                    )
                )
            }
    }

    fun observeGenreDiscover(
        profile: UserProfile,
        genre: String
    ): Flow<GenreDiscoverEmission> = flow {
        val settings = currentSettings()
        val eff = settings.forProfile(profile)
        val addons = ensureAddonsLoaded()
        val shouldFilter = eff.hideUnavailableContent && availabilityService.hasStreamAddons(addons)
        val poolLimit = if (shouldFilter) 36 else 24

        val (movies, series) = coroutineScope {
            val moviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top", genre) }.orEmpty() }
            val seriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "top", genre) }.orEmpty() }
            val m = moviesDef.await()
                .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
                .distinctBy { it.id }
                .take(poolLimit)
            val s = seriesDef.await()
                .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
                .distinctBy { it.id }
                .take(poolLimit)
            m to s
        }

        if (!shouldFilter) {
            emit(GenreDiscoverEmission(movies.take(24), series.take(24), null, null))
            return@flow
        }

        val filterLabel = StreamAvailabilityFilter.filterLabel(eff.preferredAudioMode, eff.preferredLanguage)
        val candidates = interleaveCandidates(listOf(movies, series), maxUnique = 72)

        availabilityService.scanCandidates(candidates, addons, eff.preferredAudioMode, eff.preferredLanguage)
            .collect { snapshot ->
                emit(
                    GenreDiscoverEmission(
                        movies = movies.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }.take(24),
                        series = series.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }.take(24),
                        scanProgress = toScanProgress(snapshot, filterLabel),
                        activeFilterLabel = filterLabel
                    )
                )
            }
    }

    fun observePlatformDiscover(
        profile: UserProfile,
        platform: StreamingPlatform
    ): Flow<PlatformDiscoverEmission> = flow {
        val settings = currentSettings()
        val eff = settings.forProfile(profile)
        val addons = ensureAddonsLoaded()
        val shouldFilter = eff.hideUnavailableContent && availabilityService.hasStreamAddons(addons)
        val poolLimit = if (shouldFilter) 40 else 28

        val (movies, series) = coroutineScope {
            val moviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchStreamingPlatformCatalog("movie", platform) }.orEmpty() }
            val seriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchStreamingPlatformCatalog("series", platform) }.orEmpty() }
            val m = moviesDef.await()
                .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
                .distinctBy { it.id }
                .take(poolLimit)
            val s = seriesDef.await()
                .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
                .distinctBy { it.id }
                .take(poolLimit)
            m to s
        }

        if (!shouldFilter) {
            emit(PlatformDiscoverEmission(movies.take(28), series.take(28), null, null))
            return@flow
        }

        val filterLabel = StreamAvailabilityFilter.filterLabel(eff.preferredAudioMode, eff.preferredLanguage)
        val candidates = interleaveCandidates(listOf(movies, series), maxUnique = 80)

        availabilityService.scanCandidates(candidates, addons, eff.preferredAudioMode, eff.preferredLanguage)
            .collect { snapshot ->
                emit(
                    PlatformDiscoverEmission(
                        movies = movies.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }.take(28),
                        series = series.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }.take(28),
                        scanProgress = toScanProgress(snapshot, filterLabel),
                        activeFilterLabel = filterLabel
                    )
                )
            }
    }

    suspend fun importNetflixCsv(
        profile: UserProfile,
        csvContent: String,
        onProgress: (CsvImportProgress) -> Unit = {}
    ): CsvImportSummary {
        val settings = currentSettings()
        val addons = ensureAddonsLoaded()
        val authKey = settings.authKey
        val cloudSnapshot = if (profile.syncWithStremioCloud && !authKey.isNullOrBlank()) {
            cloudLibraryMutex.withLock {
                ensureCloudLibraryLoadedLocked(authKey)
                cachedCloudLibrary
            }
        } else {
            emptyList()
        }
        val summary = netflixImporter.import(
            profile = profile,
            csvContent = csvContent,
            addons = addons,
            existingCloudLibrary = cloudSnapshot,
            authKey = authKey,
            nowIso = isoNow(),
            onProgress = onProgress,
            onCloudItemsSaved = { savedItems ->
                cloudLibraryMutex.withLock {
                    val replacedIds = savedItems.map { it.id }.toSet()
                    cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id in replacedIds } + savedItems
                }
            }
        )
        latestSettings = preferences.current()
        return summary
    }

    private suspend fun fetchPlatformPools(profile: UserProfile): PlatformPools = coroutineScope {
        val movieDefs = StreamingPlatform.entries.map { platform ->
            platform to async {
                withTimeoutOrNull(5_000L) {
                    addonClient.fetchStreamingPlatformCatalog("movie", platform)
                }.orEmpty()
            }
        }
        val seriesDefs = StreamingPlatform.entries.map { platform ->
            platform to async {
                withTimeoutOrNull(5_000L) {
                    addonClient.fetchStreamingPlatformCatalog("series", platform)
                }.orEmpty()
            }
        }
        val moviesMap = movieDefs.associate { (platform, def) ->
            platform to def.await()
                .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
        }
        val seriesMap = seriesDefs.associate { (platform, def) ->
            platform to def.await()
                .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
        }
        PlatformPools(moviesMap, seriesMap)
    }

    private data class PlatformPools(
        val moviesByPlatform: Map<StreamingPlatform, List<MetaPreview>>,
        val seriesByPlatform: Map<StreamingPlatform, List<MetaPreview>>
    )

    fun observeSimilarTitles(
        profile: UserProfile,
        detail: MetaDetail
    ): Flow<SimilarTitlesEmission> = flow {
        val settings = currentSettings()
        val eff = settings.forProfile(profile)
        val addons = ensureAddonsLoaded()
        val shouldFilter = eff.hideUnavailableContent && availabilityService.hasStreamAddons(addons)
        val poolLimit = if (shouldFilter) 30 else 14

        val candidates = coroutineScope {
            val primaryGenre = if (profile.isKids) {
                detail.genres.firstOrNull { it.equals("Animation", true) || it.equals("Family", true) } ?: "Family"
            } else {
                detail.genres.firstOrNull { it.isNotBlank() } ?: "Action"
            }
            val fetched = withTimeoutOrNull(5_000L) {
                addonClient.fetchCinemetaCatalog(detail.type, "top", primaryGenre)
            }.orEmpty()
            val fallback = if (fetched.isEmpty()) {
                withTimeoutOrNull(5_000L) {
                    addonClient.fetchCinemetaCatalog(detail.type, "top")
                }.orEmpty()
            } else fetched
            fallback
                .filter {
                    it.id != detail.id &&
                        !it.bestPosterUrl.isNullOrBlank() &&
                        (!profile.isKids || KidsContentFilter.isKidSafe(it))
                }
                .distinctBy { it.id }
                .take(poolLimit)
        }

        if (!shouldFilter || candidates.isEmpty()) {
            emit(SimilarTitlesEmission(candidates.take(14), null))
            return@flow
        }

        val filterLabel = StreamAvailabilityFilter.filterLabel(eff.preferredAudioMode, eff.preferredLanguage)
        availabilityService.scanCandidates(candidates, addons, eff.preferredAudioMode, eff.preferredLanguage)
            .collect { snapshot ->
                emit(
                    SimilarTitlesEmission(
                        items = candidates.filter { previewAvailabilityKey(it) in snapshot.matchedKeys }.take(14),
                        scanProgress = toScanProgress(snapshot, filterLabel)
                    )
                )
            }
    }

    private fun toScanProgress(
        snapshot: AvailabilityScanSnapshot,
        filterLabel: String
    ): AvailabilityScanProgress? = if (snapshot.isComplete) {
        null
    } else {
        AvailabilityScanProgress(
            checkedCount = snapshot.checkedCount,
            totalCount = snapshot.totalCount,
            matchedCount = snapshot.matchedKeys.size,
            filterLabel = filterLabel
        )
    }

    private suspend fun ensureAddonsLoaded(): List<InstalledAddon> {
        if (cachedAddons.isNotEmpty()) return cachedAddons
        val authKey = currentSettings().authKey ?: return emptyList()
        return stremioApi.getAddonCollection(authKey).also { cachedAddons = it }
    }

    private fun pickCuratedCatalogs(addons: List<InstalledAddon>): List<Pair<InstalledAddon, CatalogDefinition>> {
        val candidates = mutableListOf<Pair<InstalledAddon, CatalogDefinition>>()
        for (addon in addons) {
            for (catalog in addon.manifest.catalogs) {
                if (catalog.isSearchOnly) continue
                if (catalog.type != "movie" && catalog.type != "series") continue
                if (catalog.id.equals("year", ignoreCase = true)) continue
                candidates += addon to catalog
            }
        }

        val customFirst = candidates.sortedBy { (addon, catalog) ->
            when {
                !addon.manifest.id.contains("cinemeta", ignoreCase = true) -> 0
                catalog.id == "top" -> 1
                catalog.id == "imdbRating" -> 2
                else -> 3
            }
        }
        return customFirst
            .distinctBy { it.first.manifest.id to "${it.second.type}:${it.second.id}" }
            .take(10)
    }

    private fun localizeCatalogTitle(catalog: CatalogDefinition, addon: InstalledAddon): String {
        val isMovie = catalog.type == "movie"
        val rawName = catalog.name?.trim().orEmpty()
        return when {
            addon.manifest.id.contains("cinemeta", ignoreCase = true) && catalog.id == "top" ->
                if (isMovie) "Films populaires" else "Séries populaires"
            addon.manifest.id.contains("cinemeta", ignoreCase = true) && catalog.id == "imdbRating" ->
                if (isMovie) "Films les mieux notés" else "Séries les mieux notées"
            addon.manifest.id.contains("cinemeta", ignoreCase = true) && catalog.id == "featured" ->
                if (isMovie) "À la une · Films" else "À la une · Séries"
            rawName.equals("Popular", ignoreCase = true) ->
                if (isMovie) "Films populaires" else "Séries populaires"
            rawName.equals("Featured", ignoreCase = true) ->
                if (isMovie) "À la une · Films" else "À la une · Séries"
            rawName.isNotBlank() -> {
                val suffix = if (isMovie) "Films" else "Séries"
                if (rawName.contains("movie", ignoreCase = true) ||
                    rawName.contains("series", ignoreCase = true) ||
                    rawName.contains("film", ignoreCase = true) ||
                    rawName.contains("série", ignoreCase = true)
                ) rawName else "$rawName · $suffix"
            }
            else -> if (isMovie) "Films" else "Séries"
        }
    }

    private fun filterContinueWatching(items: List<LibraryItem>): List<LibraryItem> {
        return items
            .filter { WatchedStateHelper.isContinueWatchingEligible(it) }
            .sortedByDescending { it.state.lastWatched ?: it.mtime ?: "" }
            .take(15)
    }

    private fun previewAvailabilityKey(preview: MetaPreview): String =
        StreamAvailabilityFilter.canonicalAvailabilityKey(
            type = preview.type,
            id = preview.id,
            imdbId = preview.imdbId
        )

    private fun interleaveCandidates(
        lists: List<List<MetaPreview>>,
        maxUnique: Int
    ): List<MetaPreview> {
        val result = ArrayList<MetaPreview>(maxUnique)
        val seenKeys = HashSet<String>(maxUnique * 2)
        val maxLen = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in lists) {
                val item = list.getOrNull(i) ?: continue
                val key = previewAvailabilityKey(item)
                if (seenKeys.add(key)) {
                    result += item
                    if (result.size >= maxUnique) return result
                }
            }
        }
        return result
    }

    private data class KidsDiscoverPools(
        val famMovies: List<MetaPreview>,
        val animMovies: List<MetaPreview>,
        val famSeries: List<MetaPreview>,
        val animSeries: List<MetaPreview>,
        val newMovies: List<MetaPreview>,
        val newSeries: List<MetaPreview>,
        val advMovies: List<MetaPreview>,
        val fanMovies: List<MetaPreview>,
        val forYou: List<MetaPreview>
    )

    private data class AdultDiscoverPools(
        val topMovies: List<MetaPreview>,
        val topSeries: List<MetaPreview>,
        val newMovies: List<MetaPreview>,
        val newSeries: List<MetaPreview>,
        val forYouTitle: String,
        val forYouItems: List<MetaPreview>,
        val genreSpotlights: List<CatalogRowData>,
        val topRatedMovies: List<MetaPreview>,
        val topRatedSeries: List<MetaPreview>
    )

    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }
}
