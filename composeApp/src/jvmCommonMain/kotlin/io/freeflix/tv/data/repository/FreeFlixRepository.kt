package io.freeflix.tv.data.repository

import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.LinkPollState
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.domain.KidsContentFilter
import io.freeflix.tv.data.domain.RecommendationEngine
import io.freeflix.tv.data.domain.StreamSelector
import io.freeflix.tv.data.model.CastMember
import io.freeflix.tv.data.model.CatalogDefinition
import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LibraryState
import io.freeflix.tv.data.model.LinkCodeResult
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.model.StreamFetchResult
import io.freeflix.tv.data.model.SubtitleOption
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.PreferredQuality
import io.freeflix.tv.data.prefs.SettingsStore
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.prefs.UserSettings
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach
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
    val heroTrailerIds: List<String> = emptyList()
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
    val currentYear: Int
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
    val isOriginalPreferredLanguage: Boolean = isFrenchOriginal
)

class FreeFlixRepository(
    private val preferences: SettingsStore,
    private val stremioApi: StremioApiClient,
    private val addonClient: AddonClient,
    private val castEnricher: CastEnricher
) {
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

    suspend fun updateTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        preferences.setTrailerAutoplayMode(mode)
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

    suspend fun saveProfiles(profiles: List<UserProfile>) {
        preferences.saveProfiles(profiles)
        latestSettings = preferences.current()
    }

    suspend fun loadHomeFeed(
        profile: UserProfile,
        forceRefresh: Boolean = false
    ): HomeFeedData = coroutineScope {
        val settings = currentSettings()
        val authKey = settings.authKey ?: error("Non connecté à Stremio")

        if (forceRefresh || cachedAddons.isEmpty()) {
            cachedAddons = stremioApi.getAddonCollection(authKey)
        }

        if (profile.isKids) {
            val famMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Family") }
            val animMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Animation") }
            val famSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", "Family") }
            val animSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", "Animation") }

            val famMovies = famMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(24)
            val animMovies = animMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(24)
            val famSeries = famSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(24)
            val animSeries = animSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) }.take(24)

            val rows = buildList {
                if (animMovies.isNotEmpty()) add(CatalogRowData("kids_anim_movies", "Films d'animation", animMovies))
                if (famMovies.isNotEmpty()) add(CatalogRowData("kids_fam_movies", "Films en famille", famMovies))
                if (animSeries.isNotEmpty()) add(CatalogRowData("kids_anim_series", "Dessins animés", animSeries))
                if (famSeries.isNotEmpty()) add(CatalogRowData("kids_fam_series", "Séries en famille", famSeries))
            }

            val eff = settings.forProfile(profile)
            val continueWatching = eff.watchProgress
                .filter { item ->
                    val offset = item.state.timeOffset
                    val duration = item.state.duration
                    offset > 15_000L && (duration <= 0L || offset < (duration * 0.94).toLong())
                }
                .sortedByDescending { it.state.lastWatched ?: it.mtime ?: "" }
                .take(15)

            val hero = (animMovies + famMovies).firstOrNull { !it.bestBackdropUrl.isNullOrBlank() }
                ?: rows.firstOrNull()?.items?.firstOrNull()
            val heroTrailerIds = withTimeoutOrNull(2_500L) {
                hero?.let { addonClient.fetchMeta(cachedAddons, it.type, it.id)?.trailerYoutubeIds() }.orEmpty()
            }.orEmpty()

            return@coroutineScope HomeFeedData(
                hero = hero,
                continueWatching = continueWatching,
                myList = eff.myList.sortedByDescending { it.mtime ?: it.ctime ?: "" },
                catalogRows = rows,
                addonsCount = cachedAddons.size,
                heroTrailerIds = heroTrailerIds
            )
        }

        // Standard profiles (Primary profile synced with Stremio cloud; secondary profiles keep local lists/progress)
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
                val items = addonClient.fetchCatalog(addon, catalog)
                if (items.isEmpty()) null
                else CatalogRowData(
                    key = "${addon.manifest.id}_${catalog.type}_${catalog.id}",
                    title = localizeCatalogTitle(catalog, addon),
                    items = items.take(24)
                )
            }
        }

        val catalogRows = rowsDeferred.awaitAll().filterNotNull()
        val (continueWatching, myList) = if (profile.syncWithStremioCloud) {
            val activeLibrary = cloudLibraryDeferred!!.await().filter { !it.removed }
            val cw = activeLibrary
                .filter { item ->
                    val offset = item.state.timeOffset
                    val duration = item.state.duration
                    offset > 15_000L && (duration <= 0L || offset < (duration * 0.94).toLong())
                }
                .sortedByDescending { it.state.lastWatched ?: it.mtime ?: "" }
                .take(15)
            val ml = activeLibrary
                .filter { !it.temp }
                .sortedByDescending { it.mtime ?: it.ctime ?: "" }
            cw to ml
        } else {
            val eff = settings.forProfile(profile)
            val cw = eff.watchProgress
                .filter { item ->
                    val offset = item.state.timeOffset
                    val duration = item.state.duration
                    offset > 15_000L && (duration <= 0L || offset < (duration * 0.94).toLong())
                }
                .sortedByDescending { it.state.lastWatched ?: it.mtime ?: "" }
                .take(15)
            val ml = eff.myList.sortedByDescending { it.mtime ?: it.ctime ?: "" }
            cw to ml
        }

        val heroCandidate = catalogRows.firstOrNull()?.items
            ?.firstOrNull { !it.bestBackdropUrl.isNullOrBlank() }
            ?: catalogRows.firstOrNull()?.items?.firstOrNull()
        val heroTrailerIds = withTimeoutOrNull(2_500L) {
            heroCandidate?.let { addonClient.fetchMeta(cachedAddons, it.type, it.id)?.trailerYoutubeIds() }.orEmpty()
        }.orEmpty()

        HomeFeedData(
            hero = heroCandidate,
            continueWatching = continueWatching,
            myList = myList,
            catalogRows = catalogRows,
            addonsCount = cachedAddons.size,
            heroTrailerIds = heroTrailerIds
        )
    }

    suspend fun search(
        profile: UserProfile,
        query: String
    ): Pair<List<MetaPreview>, List<MetaPreview>> = coroutineScope {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@coroutineScope emptyList<MetaPreview>() to emptyList()

        val addons = ensureAddonsLoaded()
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

        val results = prioritized.map { (addon, catalog) ->
            async { catalog.type to addonClient.fetchCatalog(addon, catalog, cleanQuery) }
        }.awaitAll()

        val rawMovies = results.filter { it.first == "movie" }
            .flatMap { it.second }
            .distinctBy { it.imdbId?.takeIf { id -> id.isNotBlank() } ?: it.id }
            .take(24)

        val rawSeries = results.filter { it.first == "series" }
            .flatMap { it.second }
            .distinctBy { it.imdbId?.takeIf { id -> id.isNotBlank() } ?: it.id }
            .take(24)

        if (!profile.isKids) {
            return@coroutineScope rawMovies to rawSeries
        }

        // Strict verification for Kids: Cinemeta search omits genres on previews,
        // so fetch MetaDetail for top matches and filter with KidsContentFilter.
        val verifiedMoviesDef = rawMovies.take(8).map { preview ->
            async {
                val detail = withTimeoutOrNull(3_000L) {
                    addonClient.fetchMeta(addons, "movie", preview.id)
                }
                if (detail != null && KidsContentFilter.isKidSafe(detail)) detail.toPreview() else null
            }
        }
        val verifiedSeriesDef = rawSeries.take(8).map { preview ->
            async {
                val detail = withTimeoutOrNull(3_000L) {
                    addonClient.fetchMeta(addons, "series", preview.id)
                }
                if (detail != null && KidsContentFilter.isKidSafe(detail)) detail.toPreview() else null
            }
        }

        verifiedMoviesDef.awaitAll().filterNotNull() to verifiedSeriesDef.awaitAll().filterNotNull()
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
        resumeOffsetFallbackMs: Long = 0L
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
                val savedVideoId = existingLibrary?.state?.videoId
                episodes.firstOrNull { it.id == savedVideoId }
                    ?: episodes.firstOrNull()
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

        val streamsDeferred = async {
            addonClient.fetchStreams(addons, type, primaryStreamId, alternateStreamId)
        }
        val subsDeferred = async {
            addonClient.fetchSubtitles(addons, type, primaryStreamId, effective.preferredLanguage)
        }

        val isFrenchOriginal = meta?.isFrenchOriginal() == true
        val isOriginalPreferred = meta?.isOriginalLanguage(effective.preferredLanguage) == true
        val rawStreams = streamsDeferred.await()
        val effectiveRankingMode = if (isOriginalPreferred && effective.preferredAudioMode == PreferredAudioMode.VOSTFR) {
            PreferredAudioMode.VF
        } else {
            effective.preferredAudioMode
        }
        val rankedStreams = StreamSelector.rankStreams(
            rawGroups = rawStreams,
            preferredQuality = effective.preferredQuality,
            preferredAudioMode = effectiveRankingMode,
            preferredLanguage = effective.preferredLanguage
        )
        val subtitles = subsDeferred.await()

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
            isOriginalPreferredLanguage = isOriginalPreferred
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
        val completed = durationMs > 0L && positionMs >= (durationMs * 0.92).toLong()

        if (!profile.syncWithStremioCloud) {
            preferences.updateProfileData(profile) { data ->
                val existing = data.watchProgress.firstOrNull { it.id == target.itemId }
                val nextState = (existing?.state ?: LibraryState()).copy(
                    lastWatched = now,
                    timeWatched = positionMs,
                    timeOffset = if (completed) 0L else positionMs,
                    duration = durationMs.coerceAtLeast(0L),
                    videoId = target.videoId,
                    watched = if (completed) target.videoId else existing?.state?.watched,
                    timesWatched = if (completed) (existing?.state?.timesWatched ?: 0) + 1 else (existing?.state?.timesWatched ?: 0),
                    season = target.season,
                    episode = target.episode
                )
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
                data.copy(watchProgress = data.watchProgress.filterNot { it.id == target.itemId } + entry)
            }
            latestSettings = preferences.current()
            return
        }

        val authKey = currentSettings().authKey ?: return
        val existing = cachedCloudLibrary.firstOrNull { it.id == target.itemId }

        val nextState = (existing?.state ?: LibraryState()).copy(
            lastWatched = now,
            timeWatched = positionMs,
            timeOffset = if (completed) 0L else positionMs,
            duration = durationMs.coerceAtLeast(0L),
            videoId = target.videoId,
            watched = if (completed) target.videoId else existing?.state?.watched,
            timesWatched = if (completed) (existing?.state?.timesWatched ?: 0) + 1 else (existing?.state?.timesWatched ?: 0),
            season = target.season,
            episode = target.episode
        )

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

    suspend fun loadDiscoverFeed(profile: UserProfile): DiscoverFeedData = coroutineScope {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val settings = currentSettings()
        val addons = ensureAddonsLoaded()

        if (profile.isKids) {
            val famMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Family") }
            val animMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Animation") }
            val famSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", "Family") }
            val animSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", "Animation") }
            val yearMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "year", currentYear.toString()) }
            val yearSeriesDef = async { addonClient.fetchCinemetaCatalog("series", "year", currentYear.toString()) }
            val advMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Adventure") }
            val fanMoviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", "Fantasy") }

            val famMovies = famMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
            val animMovies = animMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
            val famSeries = famSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
            val animSeries = animSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
            val newMovies = yearMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
            val newSeries = yearSeriesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
            val advMovies = advMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }
            val fanMovies = fanMoviesDef.await().filter { KidsContentFilter.isKidSafe(it) && !it.bestPosterUrl.isNullOrBlank() }

            val eff = settings.forProfile(profile)
            val kidsLibrary = eff.watchProgress + eff.myList
            val seenIds = kidsLibrary.map { it.id }.toSet()

            val forYouPool = (animMovies + famMovies + animSeries + famSeries + advMovies + fanMovies)
                .filter { it.id !in seenIds }
                .distinctBy { it.id }
                .take(18)

            val spotlights = buildList {
                if (advMovies.isNotEmpty()) add(CatalogRowData("kids_adv", "Aventures Kids", advMovies.take(16)))
                if (fanMovies.isNotEmpty()) add(CatalogRowData("kids_fan", "Magie & Fantastique", fanMovies.take(16)))
            }

            return@coroutineScope DiscoverFeedData(
                topMovies = (animMovies + famMovies).distinctBy { it.id }.take(10),
                topSeries = (animSeries + famSeries).distinctBy { it.id }.take(10),
                newReleasesMovies = newMovies.take(18),
                newReleasesSeries = newSeries.take(18),
                forYouTitle = "Sélection spéciale Kids",
                forYouItems = forYouPool,
                genreSpotlights = spotlights,
                topRatedMovies = (famMovies + animMovies).distinctBy { it.id }
                    .sortedByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
                    .take(16),
                topRatedSeries = (famSeries + animSeries).distinctBy { it.id }
                    .sortedByDescending { it.imdbRating?.toDoubleOrNull() ?: 0.0 }
                    .take(16),
                currentYear = currentYear
            )
        }

        // Standard profiles
        val profileLibrary = if (profile.syncWithStremioCloud) {
            if (cachedCloudLibrary.isNotEmpty()) cachedCloudLibrary
            else settings.authKey?.let { key ->
                runCatching { stremioApi.getLibraryItems(key) }.getOrDefault(emptyList())
                    .also { cachedCloudLibrary = it }
            } ?: emptyList()
        } else {
            val eff = settings.forProfile(profile)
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
            limit = 20
        )

        val forYouTitle = if (!tasteProfile.anchorTitle.isNullOrBlank()) {
            "Parce que vous aimez ${tasteProfile.anchorTitle}"
        } else {
            "Recommandé pour ${profile.name}"
        }

        val genreSpotlights = spotlightsRaw.mapNotNull { (genre, pair) ->
            val combined = pair.first.take(10)
                .zip(pair.second.take(10))
                .flatMap { listOf(it.first, it.second) }
                .ifEmpty { pair.first + pair.second }
                .filter { it.id !in tasteProfile.seenIds && !it.bestPosterUrl.isNullOrBlank() }
                .distinctBy { it.id }
                .take(18)
            if (combined.isEmpty()) null
            else CatalogRowData(
                key = "spotlight_$genre",
                title = "Sélection ${RecommendationEngine.localizeGenre(genre)}",
                items = combined
            )
        }

        DiscoverFeedData(
            topMovies = topMoviesRaw.take(10),
            topSeries = topSeriesRaw.take(10),
            newReleasesMovies = newMoviesRaw.take(20),
            newReleasesSeries = newSeriesRaw.take(20),
            forYouTitle = forYouTitle,
            forYouItems = forYouItems,
            genreSpotlights = genreSpotlights,
            topRatedMovies = ratedMoviesRaw.filter { it.id !in tasteProfile.seenIds }.take(20),
            topRatedSeries = ratedSeriesRaw.filter { it.id !in tasteProfile.seenIds }.take(20),
            currentYear = currentYear
        )
    }

    suspend fun loadGenreDiscover(
        profile: UserProfile,
        genre: String
    ): Pair<List<MetaPreview>, List<MetaPreview>> = coroutineScope {
        val moviesDef = async { addonClient.fetchCinemetaCatalog("movie", "top", genre) }
        val seriesDef = async { addonClient.fetchCinemetaCatalog("series", "top", genre) }
        val movies = moviesDef.await()
            .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
            .distinctBy { it.id }
            .take(24)
        val series = seriesDef.await()
            .filter { !it.bestPosterUrl.isNullOrBlank() && (!profile.isKids || KidsContentFilter.isKidSafe(it)) }
            .distinctBy { it.id }
            .take(24)
        movies to series
    }

    suspend fun loadSimilarTitles(
        profile: UserProfile,
        detail: MetaDetail
    ): List<MetaPreview> = coroutineScope {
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
            .take(14)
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

    private fun isoNow(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }
}
