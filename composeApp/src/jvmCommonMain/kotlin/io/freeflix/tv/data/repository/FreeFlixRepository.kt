package io.freeflix.tv.data.repository

import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.LinkPollState
import io.freeflix.tv.data.api.SkipSegment
import io.freeflix.tv.data.api.SkipSegmentClient
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.domain.CsvImportProgress
import io.freeflix.tv.data.domain.CsvImportSummary
import io.freeflix.tv.data.domain.KidsContentFilter
import io.freeflix.tv.data.domain.NetflixCsvImporter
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
import io.freeflix.tv.data.model.StreamFetchResult
import io.freeflix.tv.data.model.SubtitleOption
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
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CatalogRowData(
    val key: String,
    val title: String,
    val items: List<MetaPreview>
)

data class HomeFeedData(
    val hero: MetaPreview?,
    val continueWatching: List<LibraryItem>,
    val myList: List<LibraryItem>,
    val catalogRows: List<CatalogRowData>,
    val addonsCount: Int,
    val heroTrailerIds: List<String> = emptyList(),
    val platformBadges: Map<String, String> = emptyMap()
)

data class DiscoverFeedData(
    val topMovies: List<MetaPreview>,
    val topSeries: List<MetaPreview>,
    val newReleasesMovies: List<MetaPreview>,
    val newReleasesSeries: List<MetaPreview>,
    val forYouTitle: String,
    val forYouItems: List<MetaPreview>,
    val genreSpotlights: List<CatalogRowData>,
    val topRatedMovies: List<MetaPreview>,
    val topRatedSeries: List<MetaPreview>,
    val currentYear: Int,
    val platformTrendingMovies: List<MetaPreview> = emptyList(),
    val platformTrendingSeries: List<MetaPreview> = emptyList(),
    val platformBadges: Map<String, String> = emptyMap()
)

data class ResolvedPlaybackTarget(
    val itemId: String,
    val type: String,
    val title: String,
    val subtitle: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val videoId: String,
    val season: Int,
    val episode: Int,
    val resumeOffsetMs: Long,
    val streams: StreamFetchResult,
    val subtitles: List<SubtitleOption>,
    val episodes: List<EpisodeVideo>,
    val cast: List<CastMember> = emptyList(),
    val directors: List<String> = emptyList(),
    val isFrenchOriginal: Boolean = false,
    val isOriginalPreferredLanguage: Boolean = isFrenchOriginal,
    val canonicalImdbId: String? = null,
    val skipSegments: List<SkipSegment> = emptyList()
)

data class AvailabilityScanProgress(
    val checkedCount: Int,
    val totalCount: Int,
    val matchedCount: Int,
    val filterLabel: String
)

data class HomeFeedEmission(
    val feed: HomeFeedData,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class DiscoverFeedEmission(
    val feed: DiscoverFeedData,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class GenreDiscoverEmission(
    val movies: List<MetaPreview>,
    val series: List<MetaPreview>,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class PlatformDiscoverEmission(
    val movies: List<MetaPreview>,
    val series: List<MetaPreview>,
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null
)

data class SearchEmission(
    val movies: List<MetaPreview>,
    val series: List<MetaPreview>,
    val rawMovies: List<MetaPreview> = movies,
    val rawSeries: List<MetaPreview> = series,
    val verifiedAvailableKeys: Set<String> = emptySet(),
    val verifiedUnavailableKeys: Set<String> = emptySet(),
    val scanProgress: AvailabilityScanProgress? = null,
    val activeFilterLabel: String? = null,
    val hiddenByFilterCount: Int = 0
)

data class SimilarTitlesEmission(
    val items: List<MetaPreview>,
    val scanProgress: AvailabilityScanProgress? = null
)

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
    @Volatile
    private var latestSettings: UserSettings = UserSettings()

    val settingsFlow: Flow<UserSettings> = preferences.settingsFlow
        .onEach { latestSettings = it }

    @Volatile
    private var cachedAddons: List<InstalledAddon> = emptyList()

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
        cachedCloudLibrary = emptyList()
        addonClient.clearMetaCache()
        preferences.clearSession()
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

    fun availabilityCacheCount(): Int = availabilityService.cachedCount()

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

    suspend fun updateTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        preferences.setTrailerAutoplayMode(mode)
        latestSettings = preferences.current()
    }

    suspend fun saveProfiles(profiles: List<UserProfile>) {
        preferences.saveProfiles(profiles)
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

    suspend fun loadHomeFeed(
        profile: UserProfile,
        forceRefresh: Boolean = false
    ): HomeFeedData = observeHomeFeed(profile, forceRefresh).last().feed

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

        if (profile.isKids) {
            val (loaded, platformPools) = coroutineScope {
                val platformPoolsDef = async { fetchPlatformPools(profile) }
                val famMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top", "Family") }.orEmpty() }
                val animMoviesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("movie", "top", "Animation") }.orEmpty() }
                val famSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "top", "Family") }.orEmpty() }
                val animSeriesDef = async { withTimeoutOrNull(5_000L) { addonClient.fetchCinemetaCatalog("series", "top", "Animation") }.orEmpty() }

                val famMovies = famMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)
                val animMovies = animMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)
                val famSeries = famSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)
                val animSeries = animSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(rawRowLimit)

                val rows = buildList {
                    if (animMovies.isNotEmpty()) add(CatalogRowData("kids_anim_movies", "Films d'animation", animMovies))
                    if (famMovies.isNotEmpty()) add(CatalogRowData("kids_fam_movies", "Films en famille", famMovies))
                    if (animSeries.isNotEmpty()) add(CatalogRowData("kids_anim_series", "Dessins animés", animSeries))
                    if (famSeries.isNotEmpty()) add(CatalogRowData("kids_fam_series", "Séries en famille", famSeries))
                }
                rows to platformPoolsDef.await()
            }
            val condensed = StreamingPlatformAggregator.buildCondensedTrending(
                moviesByPlatform = platformPools.moviesByPlatform,
                seriesByPlatform = platformPools.seriesByPlatform,
                maxItems = rawRowLimit
            )
            val combinedRows = buildList {
                if (condensed.items.isNotEmpty()) {
                    add(CatalogRowData("platforms_condensed", "Populaires · Toutes les plateformes", condensed.items))
                }
                addAll(loaded)
            }
            emitHomeFeedEmissions(
                rawRows = combinedRows,
                continueWatching = filterContinueWatching(eff.watchProgress),
                myList = eff.myList.sortedByDescending { it.mtime ?: it.ctime ?: "" },
                platformBadges = condensed.platformBadgesById,
                shouldFilter = shouldFilter,
                preferredAudioMode = eff.preferredAudioMode,
                preferredLanguage = eff.preferredLanguage,
                cachedAddons = cachedAddons
            )
        } else {
            val (loadedRows, loadedLibrary, platformPools) = coroutineScope {
                val platformPoolsDef = async { fetchPlatformPools(profile) }
                val cloudLibraryDeferred = if (profile.syncWithStremioCloud) {
                    async {
                        runCatching { stremioApi.getLibraryItems(authKey) }
                            .getOrDefault(cachedCloudLibrary)
                            .also { cachedCloudLibrary = it }
                    }
                } else null

                val curatedCatalogTargets = pickCuratedCatalogs(cachedAddons)
                val rowsDeferred = curatedCatalogTargets.map { (addon, catalog) ->
                    async {
                        val items = withTimeoutOrNull(5_000L) {
                            addonClient.fetchCatalog(addon, catalog)
                        }.orEmpty()
                        if (items.isEmpty()) null
                        else CatalogRowData(
                            key = "${addon.manifest.id}_${catalog.type}_${catalog.id}",
                            title = localizeCatalogTitle(catalog, addon),
                            items = items.take(rawRowLimit)
                        )
                    }
                }
                val rows = rowsDeferred.awaitAll().filterNotNull()
                val lib = cloudLibraryDeferred?.await()
                Triple(rows, lib, platformPoolsDef.await())
            }
            val condensed = StreamingPlatformAggregator.buildCondensedTrending(
                moviesByPlatform = platformPools.moviesByPlatform,
                seriesByPlatform = platformPools.seriesByPlatform,
                maxItems = rawRowLimit
            )
            val combinedRows = buildList {
                if (condensed.items.isNotEmpty()) {
                    add(CatalogRowData("platforms_condensed", "Populaires · Toutes les plateformes", condensed.items))
                }
                addAll(loadedRows)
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
                rawRows = combinedRows,
                continueWatching = cw,
                myList = listItems,
                platformBadges = condensed.platformBadgesById,
                shouldFilter = shouldFilter,
                preferredAudioMode = eff.preferredAudioMode,
                preferredLanguage = eff.preferredLanguage,
                cachedAddons = cachedAddons
            )
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<HomeFeedEmission>.emitHomeFeedEmissions(
        rawRows: List<CatalogRowData>,
        continueWatching: List<LibraryItem>,
        myList: List<LibraryItem>,
        platformBadges: Map<String, String>,
        shouldFilter: Boolean,
        preferredAudioMode: PreferredAudioMode,
        preferredLanguage: PreferredLanguage,
        cachedAddons: List<InstalledAddon>
    ) {
        if (!shouldFilter) {
            val heroCandidate = rawRows.filter { it.key != "platforms_condensed" }
                .flatMap { it.items }
                .firstOrNull { !it.bestBackdropUrl.isNullOrBlank() }
                ?: rawRows.flatMap { it.items }.firstOrNull { !it.bestBackdropUrl.isNullOrBlank() }
                ?: rawRows.firstOrNull()?.items?.firstOrNull()
            val baseCatalogRows = rawRows.map { it.copy(items = it.items.take(24)) }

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
        val candidates = interleaveCandidates(rawRows.map { it.items }, maxUnique = 100)
        var lockedHero: MetaPreview? = null
        var lockedHeroTrailers: List<String> = emptyList()
        var lastFilteredRows: List<CatalogRowData> = emptyList()

        coroutineScope {
            var heroTrailerDeferred: Deferred<List<String>>? = null

            availabilityService.scanCandidates(candidates, cachedAddons, preferredAudioMode, preferredLanguage)
                .collect { snapshot ->
                    val filteredRows = rawRows.mapNotNull { row ->
                        val filteredItems = row.items
                            .filter { previewAvailabilityKey(it) in snapshot.matchedKeys }
                            .take(24)
                        if (filteredItems.isEmpty()) null else row.copy(items = filteredItems)
                    }
                    lastFilteredRows = filteredRows

                    if (lockedHero == null) {
                        val heroCandidate = filteredRows.firstOrNull { it.key != "platforms_condensed" }?.items
                            ?.firstOrNull { !it.bestBackdropUrl.isNullOrBlank() }
                            ?: filteredRows.flatMap { it.items }.firstOrNull { !it.bestBackdropUrl.isNullOrBlank() }
                            ?: filteredRows.firstOrNull()?.items?.firstOrNull()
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
                            scanProgress = if (snapshot.isComplete) null else AvailabilityScanProgress(
                                checkedCount = snapshot.checkedCount,
                                totalCount = snapshot.totalCount,
                                matchedCount = snapshot.matchedKeys.size,
                                filterLabel = filterLabel
                            ),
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

    suspend fun search(
        profile: UserProfile,
        query: String
    ): Pair<List<MetaPreview>, List<MetaPreview>> {
        val last = observeSearch(profile, query).last()
        return last.movies to last.series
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
                        scanProgress = if (snapshot.isComplete) null else AvailabilityScanProgress(
                            checkedCount = snapshot.checkedCount,
                            totalCount = snapshot.totalCount,
                            matchedCount = snapshot.matchedKeys.size,
                            filterLabel = filterLabel
                        ),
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
                cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == detail.id } + item
                runCatching { stremioApi.putLibraryItem(authKey, item) }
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
                val existing = cachedCloudLibrary.firstOrNull { it.id == detail.id }
                val updatedEntry = buildNextLibraryItem(existing)
                if (updatedEntry != null) {
                    cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == detail.id } + updatedEntry
                    runCatching { stremioApi.putLibraryItem(authKey, updatedEntry) }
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
                        timeOffset = 0L,
                        duration = 0L,
                        flaggedWatched = 1,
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
        val existing = cachedCloudLibrary.firstOrNull { it.id == itemId } ?: return
        val cleared = existing.copy(
            mtime = now,
            state = existing.state.copy(
                timeOffset = 0L,
                duration = 0L,
                flaggedWatched = 1,
                videoId = null,
                season = 0,
                episode = 0
            )
        )
        cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == itemId } + cleared
        runCatching { stremioApi.putLibraryItem(authKey, cleared) }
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
        val existing = cachedCloudLibrary.firstOrNull { it.id == detail.id }
        val currentlySaved = existing != null && !existing.removed && !existing.temp

        val updated = if (currentlySaved) {
            existing!!.copy(removed = true, mtime = now)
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

        cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == detail.id } + updated
        stremioApi.putLibraryItem(authKey, updated)
        return !currentlySaved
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
            cachedCloudLibrary.isEmpty() &&
            !settings.authKey.isNullOrBlank()
        ) {
            async {
                withTimeoutOrNull(3_000L) {
                    runCatching { stremioApi.getLibraryItems(settings.authKey!!) }.getOrNull()
                }
            }
        } else null

        val metaDeferred = async {
            addonClient.fetchMeta(addons, type, itemId)
        }

        cloudLibraryDeferred?.await()?.let { loaded ->
            cachedCloudLibrary = loaded
        }
        val existingLibrary = getLibraryProgressItem(profile, itemId)

        val meta = metaDeferred.await()
        if (profile.isKids && meta != null && !KidsContentFilter.isKidSafe(meta)) {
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
        availabilityService.recordFreshStreams(
            type = type,
            itemId = itemId,
            imdbId = canonicalImdb,
            rawGroups = rawStreams,
            addons = addons
        )
        val avoidDolbyVision = when (settings.dolbyVisionPolicy) {
            DolbyVisionPolicy.AVOID -> true
            DolbyVisionPolicy.ALLOW -> false
            DolbyVisionPolicy.AUTO -> !deviceSupportsDolbyVision
        }
        val effectiveRankingMode = if (isOriginalPreferred && effective.preferredAudioMode == PreferredAudioMode.VOSTFR) {
            PreferredAudioMode.VF
        } else {
            effective.preferredAudioMode
        }
        val rankedStreams = StreamSelector.rankStreams(
            rawGroups = rawStreams,
            preferredQuality = effective.preferredQuality,
            preferredAudioMode = effectiveRankingMode,
            preferredLanguage = effective.preferredLanguage,
            preferredBingeGroup = preferredBingeGroup,
            avoidDolbyVision = avoidDolbyVision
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
            return if (completed) {
                if (target.type == "series" && nextReleasedEpisode != null) {
                    base.copy(
                        lastWatched = now,
                        timeWatched = 0L,
                        timeOffset = 0L,
                        duration = 0L,
                        flaggedWatched = 0,
                        videoId = nextReleasedEpisode.id,
                        watched = target.videoId,
                        timesWatched = base.timesWatched + 1,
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
                        timesWatched = base.timesWatched + 1,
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
        val existing = cachedCloudLibrary.firstOrNull { it.id == target.itemId }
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

        cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id == target.itemId } + item
        runCatching { stremioApi.putLibraryItem(authKey, item) }
    }

    suspend fun loadDiscoverFeed(profile: UserProfile): DiscoverFeedData =
        observeDiscoverFeed(profile).last().feed

    fun observeDiscoverFeed(profile: UserProfile): Flow<DiscoverFeedEmission> = flow {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val settings = currentSettings()
        val eff = settings.forProfile(profile)
        val addons = ensureAddonsLoaded()
        val shouldFilter = eff.hideUnavailableContent && availabilityService.hasStreamAddons(addons)
        val platformPools = fetchPlatformPools(profile)
        val platformPoolLimit = if (shouldFilter) 36 else 24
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

        if (profile.isKids) {
            val (famMovies, animMovies, famSeries, animSeries, newMovies, newSeries, advMovies, fanMovies, forYouPoolRaw) =
                coroutineScope {
                    val famMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Family") }
                    val animMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Animation") }
                    val famSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", "Family") }
                    val animSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", "Animation") }
                    val yearMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "year", currentYear.toString()) }
                    val yearSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "year", currentYear.toString()) }
                    val advMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Adventure") }
                    val fanMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Fantasy") }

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
                    )
                }

            val topMoviesPool = (animMovies + famMovies).distinctBy { it.id }.take(if (shouldFilter) 30 else 10)
            val topSeriesPool = (animSeries + famSeries).distinctBy { it.id }.take(if (shouldFilter) 30 else 10)
            val newMoviesPool = newMovies.take(if (shouldFilter) 36 else 18)
            val newSeriesPool = newSeries.take(if (shouldFilter) 36 else 18)
            val advPool = advMovies.take(if (shouldFilter) 30 else 16)
            val fanPool = fanMovies.take(if (shouldFilter) 30 else 16)
            val ratedMoviesPool = (famMovies + animMovies).distinctBy { it.id }
                .sortedByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
                .take(if (shouldFilter) 36 else 16)
            val ratedSeriesPool = (famSeries + animSeries).distinctBy { it.id }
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
                    forYouItems = forYouPoolRaw.keep(18),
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
                    forYouPoolRaw, topMoviesPool, topSeriesPool,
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
                            scanProgress = if (snapshot.isComplete) null else AvailabilityScanProgress(
                                checkedCount = snapshot.checkedCount,
                                totalCount = snapshot.totalCount,
                                matchedCount = snapshot.matchedKeys.size,
                                filterLabel = filterLabel
                            ),
                            activeFilterLabel = filterLabel
                        )
                    )
                }
            return@flow
        }

        // Adult profiles
        val adultPools = coroutineScope {
            val profileLibrary = if (profile.syncWithStremioCloud) {
                if (cachedCloudLibrary.isNotEmpty()) cachedCloudLibrary
                else settings.authKey?.let { key ->
                    runCatching { stremioApi.getLibraryItems(key) }.getOrDefault(emptyList())
                        .also { cachedCloudLibrary = it }
                } ?: emptyList()
            } else {
                (eff.watchProgress + eff.myList).distinctBy { it.id }
            }

            val recentSample = profileLibrary
                .filter { !it.removed }
                .sortedByDescending { it.state.lastWatched ?: it.mtime ?: it.ctime ?: "" }
                .take(6)

            val metaByIdDeferred = recentSample.map { item ->
                async {
                    val detail = withTimeoutOrNull(4_000L) {
                        addonClient.fetchMeta(addons, item.type, item.id)
                    }
                    if (detail != null) item.id to detail else null
                }
            }

            val topMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top") }
            val topSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "top") }
            val newMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "year", currentYear.toString()) }
            val newSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "year", currentYear.toString()) }
            val ratedMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "imdbRating") }
            val ratedSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "imdbRating") }

            val metaById = metaByIdDeferred.awaitAll().filterNotNull().toMap()
            val tasteProfile = RecommendationEngine.buildTasteProfile(profileLibrary, metaById)

            val spotlightGenres = tasteProfile.topGenres.take(2).ifEmpty { listOf("Sci-Fi", "Thriller") }
            val spotlightDeferred = spotlightGenres.map { genre ->
                async {
                    val movies = addonClient.fetchCinemetaCatalog("movie", "top", genre)
                    val series = addonClient.fetchCinemetaCatalog("series", "top", genre)
                    genre to (movies to series)
                }
            }

            val topMoviesRaw = topMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val topSeriesRaw = topSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val newMoviesRaw = newMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val newSeriesRaw = newSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val ratedMoviesRaw = ratedMoviesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val ratedSeriesRaw = ratedSeriesDef.await().filter { !it.bestPosterUrl.isNullOrBlank() }
            val spotlightsRaw = spotlightDeferred.awaitAll()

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
            )
        }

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
                        scanProgress = if (snapshot.isComplete) null else AvailabilityScanProgress(
                            checkedCount = snapshot.checkedCount,
                            totalCount = snapshot.totalCount,
                            matchedCount = snapshot.matchedKeys.size,
                            filterLabel = filterLabel
                        ),
                        activeFilterLabel = filterLabel
                    )
                )
            }
    }

    suspend fun loadGenreDiscover(
        profile: UserProfile,
        genre: String
    ): Pair<List<MetaPreview>, List<MetaPreview>> {
        val last = observeGenreDiscover(profile, genre).last()
        return last.movies to last.series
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
            val moviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", genre) }
            val seriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", genre) }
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
                        scanProgress = if (snapshot.isComplete) null else AvailabilityScanProgress(
                            checkedCount = snapshot.checkedCount,
                            totalCount = snapshot.totalCount,
                            matchedCount = snapshot.matchedKeys.size,
                            filterLabel = filterLabel
                        ),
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
            val moviesDef = async { addonClient.fetchStreamingPlatformCatalog("movie", platform) }
            val seriesDef = async { addonClient.fetchStreamingPlatformCatalog("series", platform) }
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
                        scanProgress = if (snapshot.isComplete) null else AvailabilityScanProgress(
                            checkedCount = snapshot.checkedCount,
                            totalCount = snapshot.totalCount,
                            matchedCount = snapshot.matchedKeys.size,
                            filterLabel = filterLabel
                        ),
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
        val grouped = NetflixCsvImporter.parseAndGroup(csvContent)
        require(grouped.isNotEmpty()) { "Aucune entrée valide trouvée dans le fichier CSV." }

        val settings = currentSettings()
        val addons = ensureAddonsLoaded()
        val authKey = settings.authKey
        if (profile.syncWithStremioCloud && !authKey.isNullOrBlank()) {
            cachedCloudLibrary = runCatching { stremioApi.getLibraryItems(authKey) }
                .getOrDefault(cachedCloudLibrary)
        }

        val now = isoNow()
        val updatedWatchedByItem = HashMap<String, List<String>>()
        val updatedLibraryItems = LinkedHashMap<String, LibraryItem>()
        val skippedTitles = ArrayList<String>()
        var matchedMovies = 0
        var matchedSeries = 0
        var markedEpisodes = 0

        val currentEff = settings.forProfile(profile)
        val existingWatchList = if (profile.syncWithStremioCloud) cachedCloudLibrary else currentEff.watchProgress

        grouped.forEachIndexed { index, group ->
            onProgress(CsvImportProgress(processed = index, total = grouped.size, currentTitle = group.displayTitle))
            val searchType = if (group.isSeries) "series" else "movie"
            val candidates = addonClient.fetchCinemetaSearch(searchType, group.displayTitle)
                .filter { !profile.isKids || KidsContentFilter.isKidSafe(it) }
            val normTarget = NetflixCsvImporter.normalizeTitle(group.displayTitle)
            val bestMatch = candidates.firstOrNull {
                NetflixCsvImporter.normalizeTitle(it.name) == normTarget
            } ?: candidates.firstOrNull()

            if (bestMatch == null) {
                skippedTitles += group.displayTitle
                return@forEachIndexed
            }

            val existingItem = updatedLibraryItems[bestMatch.id]
                ?: existingWatchList.firstOrNull { it.id == bestMatch.id }

            if (!group.isSeries) {
                matchedMovies++
                val existingWatched = updatedWatchedByItem[bestMatch.id]
                    ?: currentEff.watchedVideos[bestMatch.id].orEmpty()
                if (bestMatch.id !in existingWatched) {
                    updatedWatchedByItem[bestMatch.id] = existingWatched + bestMatch.id
                }
                val baseState = existingItem?.state ?: LibraryState()
                val nextItem = (existingItem ?: LibraryItem(
                    id = bestMatch.id,
                    name = bestMatch.name,
                    type = "movie",
                    poster = bestMatch.bestPosterUrl,
                    background = bestMatch.bestBackdropUrl,
                    removed = false,
                    temp = true,
                    ctime = now
                )).copy(
                    name = bestMatch.name,
                    poster = bestMatch.bestPosterUrl ?: existingItem?.poster,
                    background = bestMatch.bestBackdropUrl ?: existingItem?.background,
                    removed = false,
                    mtime = now,
                    state = baseState.copy(
                        lastWatched = now,
                        timeWatched = 0L,
                        timeOffset = 0L,
                        duration = 0L,
                        flaggedWatched = 1,
                        videoId = bestMatch.id,
                        watched = bestMatch.id,
                        timesWatched = maxOf(1, baseState.timesWatched + 1)
                    )
                )
                updatedLibraryItems[bestMatch.id] = nextItem
            } else {
                val detail = addonClient.fetchMeta(addons, "series", bestMatch.id)
                val episodes = detail?.videos?.filter { it.season > 0 }.orEmpty()
                val matchedEps = NetflixCsvImporter.matchEpisodes(group.entries, episodes)
                if (matchedEps.isEmpty() && episodes.isNotEmpty()) {
                    skippedTitles += group.displayTitle
                    return@forEachIndexed
                }

                matchedSeries++
                val existingWatched = updatedWatchedByItem[bestMatch.id]
                    ?: currentEff.watchedVideos[bestMatch.id].orEmpty()
                val mergedWatched = (existingWatched + matchedEps.map { it.id }).distinct()
                updatedWatchedByItem[bestMatch.id] = mergedWatched
                markedEpisodes += matchedEps.size

                val latestWatched = matchedEps.lastOrNull()
                val nextEp = latestWatched?.let { ep ->
                    WatchedStateHelper.findNextReleasedEpisode(episodes, ep.id)
                }
                val targetEp = nextEp ?: latestWatched
                val baseState = existingItem?.state ?: LibraryState()
                val nextItem = (existingItem ?: LibraryItem(
                    id = bestMatch.id,
                    name = bestMatch.name,
                    type = "series",
                    poster = bestMatch.bestPosterUrl,
                    background = bestMatch.bestBackdropUrl,
                    removed = false,
                    temp = true,
                    ctime = now
                )).copy(
                    name = bestMatch.name,
                    poster = bestMatch.bestPosterUrl ?: existingItem?.poster,
                    background = bestMatch.bestBackdropUrl ?: existingItem?.background,
                    removed = false,
                    mtime = now,
                    state = baseState.copy(
                        lastWatched = now,
                        timeWatched = 0L,
                        timeOffset = 0L,
                        duration = 0L,
                        flaggedWatched = if (nextEp == null && latestWatched != null) 1 else 0,
                        videoId = targetEp?.id ?: baseState.videoId,
                        watched = latestWatched?.id ?: baseState.watched,
                        season = targetEp?.season ?: baseState.season,
                        episode = targetEp?.episode ?: baseState.episode
                    )
                )
                updatedLibraryItems[bestMatch.id] = nextItem
            }
        }

        onProgress(CsvImportProgress(processed = grouped.size, total = grouped.size, currentTitle = "Finalisation..."))

        if (updatedWatchedByItem.isNotEmpty() || updatedLibraryItems.isNotEmpty()) {
            preferences.updateProfileData(profile) { data ->
                val mergedMap = data.watchedVideos + updatedWatchedByItem
                if (profile.syncWithStremioCloud) {
                    data.copy(watchedVideos = mergedMap)
                } else {
                    val replacedIds = updatedLibraryItems.keys
                    val keptProgress = data.watchProgress.filterNot { it.id in replacedIds }
                    data.copy(
                        watchedVideos = mergedMap,
                        watchProgress = keptProgress + updatedLibraryItems.values
                    )
                }
            }
            latestSettings = preferences.current()
        }

        val syncedToCloud = profile.syncWithStremioCloud && !authKey.isNullOrBlank()
        if (syncedToCloud && updatedLibraryItems.isNotEmpty()) {
            val replacedIds = updatedLibraryItems.keys
            cachedCloudLibrary = cachedCloudLibrary.filterNot { it.id in replacedIds } + updatedLibraryItems.values
            for (item in updatedLibraryItems.values) {
                runCatching { stremioApi.putLibraryItem(authKey!!, item) }
            }
        }

        return CsvImportSummary(
            totalRows = grouped.sumOf { it.entries.size },
            distinctTitles = grouped.size,
            matchedMovies = matchedMovies,
            matchedSeries = matchedSeries,
            markedEpisodes = markedEpisodes,
            skippedTitles = skippedTitles,
            syncedToCloud = syncedToCloud
        )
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

    suspend fun loadSimilarTitles(
        profile: UserProfile,
        detail: MetaDetail
    ): List<MetaPreview> = observeSimilarTitles(profile, detail).last().items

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
            val fetched = addonClient.fetchCinemetaCatalog(detail.type, "top", primaryGenre)
            val fallback = if (fetched.isEmpty()) addonClient.fetchCinemetaCatalog(detail.type, "top") else fetched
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
                        scanProgress = if (snapshot.isComplete) null else AvailabilityScanProgress(
                            checkedCount = snapshot.checkedCount,
                            totalCount = snapshot.totalCount,
                            matchedCount = snapshot.matchedKeys.size,
                            filterLabel = filterLabel
                        )
                    )
                )
            }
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
