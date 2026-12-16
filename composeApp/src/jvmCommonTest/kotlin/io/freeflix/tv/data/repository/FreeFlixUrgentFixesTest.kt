package io.freeflix.tv.data.repository

import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.api.StreamProbeResponse
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.api.StremioJson
import io.freeflix.tv.data.api.suspendRunCatching
import io.freeflix.tv.data.domain.StreamAvailabilityService
import io.freeflix.tv.data.domain.StreamCapability
import io.freeflix.tv.data.domain.StreamLanguageTag
import io.freeflix.tv.data.domain.StreamQualityTier
import io.freeflix.tv.data.domain.StreamSelector
import io.freeflix.tv.data.domain.SubtitleTrackSelector
import io.freeflix.tv.data.domain.TitleAvailabilityRecord
import io.freeflix.tv.data.model.AddonManifest
import io.freeflix.tv.data.model.AddonResource
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LibraryState
import io.freeflix.tv.data.model.MetaDetail
import io.freeflix.tv.data.model.ProfilePreferencesData
import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.model.StreamItem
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
import io.freeflix.tv.data.watchnext.WatchNextLaunchRequest
import io.freeflix.tv.ui.FreeFlixStateHolder
import io.freeflix.tv.ui.PlaybackSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

private class FakeSettingsStore(initial: UserSettings = UserSettings(authKey = "auth-123")) : SettingsStore {
    private val mutex = Mutex()
    private val state = MutableStateFlow(initial)
    override val settingsFlow: Flow<UserSettings> = state.asStateFlow()

    override suspend fun current(): UserSettings = state.value

    override suspend fun saveSession(authKey: String, email: String?) {
        mutex.withLock { state.update { it.copy(authKey = authKey, userEmail = email) } }
    }

    override suspend fun clearSession() {
        mutex.withLock { state.update { it.copy(authKey = null, userEmail = null) } }
    }

    override suspend fun setPreferredQuality(quality: PreferredQuality) {
        mutex.withLock { state.update { it.copy(preferredQuality = quality) } }
    }

    override suspend fun setPreferredLanguage(language: PreferredLanguage) {
        mutex.withLock { state.update { it.copy(preferredLanguage = language) } }
    }

    override suspend fun setPreferredAudioMode(mode: PreferredAudioMode) {
        mutex.withLock { state.update { it.copy(preferredAudioMode = mode) } }
    }

    override suspend fun setAutoSubtitlesFrench(enabled: Boolean) {
        mutex.withLock { state.update { it.copy(autoSubtitlesFrench = enabled) } }
    }

    override suspend fun setHideUnavailableContent(enabled: Boolean) {
        mutex.withLock { state.update { it.copy(hideUnavailableContent = enabled) } }
    }

    override suspend fun setSubtitleStyle(style: SubtitleStyleConfig) {
        mutex.withLock { state.update { it.copy(subtitleStyle = style) } }
    }

    override suspend fun setTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        mutex.withLock { state.update { it.copy(trailerAutoplayMode = mode) } }
    }

    override suspend fun updateProfileData(
        profile: UserProfile,
        transform: (ProfilePreferencesData) -> ProfilePreferencesData
    ) {
        mutex.withLock {
            state.update { current ->
                val map = current.profilesData.toMutableMap()
                val existing = map[profile.id] ?: current.defaultProfileData(profile)
                map[profile.id] = transform(existing)
                current.copy(profilesData = map)
            }
        }
    }

    override suspend fun saveProfiles(profiles: List<UserProfile>) {
        mutex.withLock { state.update { it.copy(profiles = profiles) } }
    }

    override suspend fun setParentalPin(pin: String) {
        mutex.withLock { state.update { it.copy(parentalPin = pin) } }
    }

    override suspend fun setParentalPinEnabled(enabled: Boolean) {
        mutex.withLock { state.update { it.copy(parentalPinEnabled = enabled) } }
    }

    override suspend fun setDolbyVisionPolicy(policy: DolbyVisionPolicy) {
        mutex.withLock { state.update { it.copy(dolbyVisionPolicy = policy) } }
    }

    override suspend fun setAutoFrameRateMode(mode: AutoFrameRateMode) {
        mutex.withLock { state.update { it.copy(autoFrameRateMode = mode) } }
    }

    override suspend fun setNightModeEnabled(enabled: Boolean) {
        mutex.withLock { state.update { it.copy(nightModeEnabled = enabled) } }
    }

    override suspend fun setUpdateSourceUrl(url: String) {
        mutex.withLock { state.update { it.copy(updateSourceUrl = url) } }
    }
}

class FreeFlixUrgentFixesTest {

    private fun jsonResponse(request: Request, code: Int, jsonBody: String): Response {
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("OK")
            .body(jsonBody.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun readBody(request: Request): String {
        val buf = Buffer()
        request.body?.writeTo(buf)
        return buf.readUtf8()
    }

    @Test
    fun `cloud toggleMyList preserves watch progress and survives network failure`() = runTest {
        val putPayloads = mutableListOf<String>()
        var failNextPut = false
        val libraryJson = """
            {
              "result": [
                {
                  "_id": "tt0903747",
                  "name": "Breaking Bad",
                  "type": "series",
                  "removed": false,
                  "temp": false,
                  "state": {
                    "lastWatched": "2026-12-01T20:00:00.000Z",
                    "timeOffset": 450000,
                    "duration": 2700000,
                    "video_id": "tt0903747:2:4",
                    "season": 2,
                    "episode": 4,
                    "timesWatched": 1
                  }
                }
              ]
            }
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                when {
                    req.url.encodedPath.endsWith("/datastoreGet") ->
                        jsonResponse(req, 200, libraryJson)
                    req.url.encodedPath.endsWith("/datastorePut") -> {
                        if (failNextPut) {
                            jsonResponse(req, 500, "")
                        } else {
                            putPayloads += readBody(req)
                            jsonResponse(req, 200, """{"result":{"success":true}}""")
                        }
                    }
                    else -> jsonResponse(req, 404, "{}")
                }
            })
            .build()

        val repo = FreeFlixRepository(
            preferences = FakeSettingsStore(),
            stremioApi = StremioApiClient(client),
            addonClient = AddonClient(client),
            castEnricher = CastEnricher(client)
        )
        val detail = MetaDetail(id = "tt0903747", type = "series", name = "Breaking Bad")

        // When network fails on put, toggleMyList keeps item in list and does not throw
        failNextPut = true
        val savedAfterFail = repo.toggleMyList(DefaultProfiles.PRIMARY, detail)
        assertTrue(savedAfterFail)
        assertTrue(repo.isInMyList(DefaultProfiles.PRIMARY, "tt0903747"))

        // When network succeeds, removing from My List keeps temp=true, removed=false so progress survives
        failNextPut = false
        val savedAfterSuccess = repo.toggleMyList(DefaultProfiles.PRIMARY, detail)
        assertFalse(savedAfterSuccess)
        assertFalse(repo.isInMyList(DefaultProfiles.PRIMARY, "tt0903747"))
        val progress = repo.getLibraryProgressItem(DefaultProfiles.PRIMARY, "tt0903747")
        assertNotNull(progress)
        assertEquals(450_000L, progress!!.state.timeOffset)
        assertFalse(progress.removed)
        assertTrue(progress.temp)
        assertTrue(putPayloads.isNotEmpty())
        val pushedElement = StremioJson.instance.parseToJsonElement(putPayloads.last())
            .jsonObject["changes"]!!.jsonArray[0]
        val pushedItem = StremioJson.instance.decodeFromJsonElement<LibraryItem>(pushedElement)
        assertTrue(pushedItem.temp)
        assertFalse(pushedItem.removed)
    }

    @Test
    fun `removeFromContinueWatching does not mark abandoned movie as watched`() = runTest {
        val store = FakeSettingsStore(
            UserSettings(
                authKey = "auth-123",
                profilesData = mapOf(
                    DefaultProfiles.SECOND.id to ProfilePreferencesData(
                        watchProgress = listOf(
                            LibraryItem(
                                id = "tt15239678",
                                name = "Dune 2",
                                type = "movie",
                                state = LibraryState(
                                    lastWatched = "2026-12-01T20:00:00.000Z",
                                    timeOffset = 300_000L,
                                    duration = 9_000_000L,
                                    flaggedWatched = 0
                                )
                            )
                        )
                    )
                )
            )
        )
        val client = OkHttpClient.Builder().build()
        val repo = FreeFlixRepository(
            preferences = store,
            stremioApi = StremioApiClient(client),
            addonClient = AddonClient(client),
            castEnricher = CastEnricher(client)
        )

        repo.removeFromContinueWatching(DefaultProfiles.SECOND, "tt15239678")

        assertFalse("tt15239678" in repo.getWatchedVideoIds(DefaultProfiles.SECOND, "tt15239678"))
        val item = repo.getLibraryProgressItem(DefaultProfiles.SECOND, "tt15239678")
        assertNotNull(item)
        assertEquals(0, item!!.state.flaggedWatched)
        assertEquals(0L, item.state.timeOffset)
    }

    @Test
    fun `syncPlaybackProgress increments timesWatched only once across repeated credit ticks`() = runTest {
        val store = FakeSettingsStore()
        val client = OkHttpClient.Builder().build()
        val repo = FreeFlixRepository(
            preferences = store,
            stremioApi = StremioApiClient(client),
            addonClient = AddonClient(client),
            castEnricher = CastEnricher(client)
        )
        val target = ResolvedPlaybackTarget(
            itemId = "tt1234567",
            type = "movie",
            title = "Movie",
            subtitle = null,
            posterUrl = null,
            backdropUrl = null,
            videoId = "tt1234567",
            season = 0,
            episode = 0,
            resumeOffsetMs = 0L,
            streams = io.freeflix.tv.data.model.StreamFetchResult(options = emptyList(), skippedP2pCount = 0),
            subtitles = emptyList(),
            episodes = emptyList()
        )

        repo.syncPlaybackProgress(DefaultProfiles.SECOND, target, positionMs = 9_300_000L, durationMs = 10_000_000L)
        repo.syncPlaybackProgress(DefaultProfiles.SECOND, target, positionMs = 9_500_000L, durationMs = 10_000_000L)
        repo.syncPlaybackProgress(DefaultProfiles.SECOND, target, positionMs = 9_800_000L, durationMs = 10_000_000L)

        val item = repo.getLibraryProgressItem(DefaultProfiles.SECOND, "tt1234567")
        assertNotNull(item)
        assertEquals(1, item!!.state.timesWatched)
    }

    @Test
    fun `resolveOneClickPlayback fails closed for Kids when meta is null`() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                when {
                    req.url.encodedPath.endsWith("/addonCollectionGet") ->
                        jsonResponse(req, 200, """{"result":{"addons":[]}}""")
                    else -> jsonResponse(req, 404, "{}")
                }
            })
            .build()

        val repo = FreeFlixRepository(
            preferences = FakeSettingsStore(),
            stremioApi = StremioApiClient(client),
            addonClient = AddonClient(client),
            castEnricher = CastEnricher(client)
        )

        var failed = false
        try {
            repo.resolveOneClickPlayback(
                profile = DefaultProfiles.KIDS,
                itemId = "tt9999999",
                type = "movie",
                fallbackTitle = "Adult Film",
                fallbackPoster = null,
                fallbackBackdrop = null
            )
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun `recordFreshStreams does not poison cache when all groups have empty streams`() = runTest {
        val cache = StreamAvailabilityCache(cacheFile = null)
        val service = StreamAvailabilityService(
            probeFn = { _, _, _, _ ->
                StreamProbeResponse(emptyList(), hadDefinitiveSuccess = false, wasRateLimited = false)
            },
            cache = cache,
            nowMs = { 10_000L }
        )
        val addons = listOf(
            InstalledAddon(
                transportUrl = "https://addon.example.com/manifest.json",
                manifest = AddonManifest(
                    id = "addon",
                    name = "Addon",
                    types = listOf("movie"),
                    resources = listOf(AddonResource(name = "stream", types = listOf("movie")))
                )
            )
        )

        service.recordFreshStreams(
            type = "movie",
            itemId = "tt111",
            imdbId = "tt111",
            rawGroups = listOf(RawAddonStreams("Addon", emptyList())),
            addons = addons
        )
        assertEquals(0, cache.entryCount())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `stateHolder gates Kids WatchNext behind PIN, clears activePlayback on profile switch, and rethrows CancellationException`() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val client = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain -> jsonResponse(chain.request(), 404, "{}") })
                .build()
            val repo = FreeFlixRepository(
                preferences = FakeSettingsStore(UserSettings(authKey = "auth-123", parentalPinEnabled = true)),
                stremioApi = StremioApiClient(client),
                addonClient = AddonClient(client),
                castEnricher = CastEnricher(client)
            )
            val holder = FreeFlixStateHolder(
                repository = repo,
                mainDispatcher = dispatcher
            )

            try {
                advanceUntilIdle()
                holder.selectProfile(DefaultProfiles.KIDS)
                advanceUntilIdle()

                val watchNext = WatchNextLaunchRequest(
                    profileId = DefaultProfiles.PRIMARY.id,
                    type = "movie",
                    itemId = "tt15239678",
                    title = "Dune 2"
                )
                holder.handleWatchNextLaunch(watchNext)
                advanceUntilIdle()

                assertEquals(DefaultProfiles.KIDS.id, holder.uiState.value.activeProfile?.id)
                assertNotNull(holder.uiState.value.pendingWatchNextPinRequest)

                holder.dismissPendingWatchNextLaunch()
                assertNull(holder.uiState.value.pendingWatchNextPinRequest)
                assertEquals(DefaultProfiles.KIDS.id, holder.uiState.value.activeProfile?.id)

                // selectProfile clears activePlayback
                holder.selectProfile(DefaultProfiles.SECOND)
                advanceUntilIdle()
                assertNull(holder.uiState.value.activePlayback)
            } finally {
                holder.dispose()
            }

            var caughtCancellation = false
            try {
                suspendRunCatching<Unit> { throw CancellationException("cancelled") }
            } catch (_: CancellationException) {
                caughtCancellation = true
            }
            assertTrue(caughtCancellation)
        }

    @Test
    fun `importNetflixCsv enforces Kids meta filter, skips failed series meta, and batches cloud puts`() = runTest {
        var cloudPutCount = 0
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path.endsWith("/addonCollectionGet") -> jsonResponse(
                        req,
                        200,
                        """
                        {
                          "result": {
                            "addons": [
                              {
                                "transportUrl": "https://cinemeta.example.com/manifest.json",
                                "manifest": {
                                  "id": "com.linvo.cinemeta",
                                  "name": "Cinemeta",
                                  "types": ["movie", "series"],
                                  "resources": ["catalog", "meta"]
                                }
                              }
                            ]
                          }
                        }
                        """.trimIndent()
                    )
                    path.endsWith("/datastoreGet") -> jsonResponse(req, 200, """{"result":[]}""")
                    path.endsWith("/datastorePut") -> {
                        cloudPutCount++
                        jsonResponse(req, 200, """{"result":{"success":true}}""")
                    }
                    path.contains("/catalog/movie/top/search=") -> {
                        val query = path.substringAfter("search=").substringBefore(".json")
                        when {
                            query.contains("Toy", ignoreCase = true) -> jsonResponse(
                                req,
                                200,
                                """{"metas":[{"id":"tt_toy","type":"movie","name":"Toy Story"}]}"""
                            )
                            query.contains("Saw", ignoreCase = true) -> jsonResponse(
                                req,
                                200,
                                """{"metas":[{"id":"tt_saw","type":"movie","name":"Saw"}]}"""
                            )
                            else -> jsonResponse(req, 200, """{"metas":[]}""")
                        }
                    }
                    path.contains("/catalog/series/top/search=") -> jsonResponse(
                        req,
                        200,
                        """{"metas":[{"id":"tt_broken_series","type":"series","name":"Broken Series"}]}"""
                    )
                    path.endsWith("/meta/movie/tt_toy.json") -> jsonResponse(
                        req,
                        200,
                        """{"meta":{"id":"tt_toy","type":"movie","name":"Toy Story","genres":["Animation","Family"]}}"""
                    )
                    path.endsWith("/meta/movie/tt_saw.json") -> jsonResponse(
                        req,
                        200,
                        """{"meta":{"id":"tt_saw","type":"movie","name":"Saw","genres":["Horror"]}}"""
                    )
                    path.endsWith("/meta/series/tt_broken_series.json") -> jsonResponse(req, 500, "")
                    else -> jsonResponse(req, 404, "{}")
                }
            })
            .build()
        val settings = FakeSettingsStore(UserSettings(authKey = "auth-123"))
        val repo = FreeFlixRepository(
            preferences = settings,
            stremioApi = StremioApiClient(client),
            addonClient = AddonClient(client),
            castEnricher = CastEnricher(client)
        )
        val csv = """
            Title,Date
            "Toy Story","01/10/25"
            "Saw","02/10/25"
            "Broken Series: Season 1: Pilot","03/10/25"
        """.trimIndent()

        val summary = repo.importNetflixCsv(
            profile = DefaultProfiles.KIDS,
            csvContent = csv,
            onProgress = {}
        )
        assertEquals(1, summary.matchedMovies)
        assertEquals(0, summary.matchedSeries)
        assertEquals(2, summary.skippedTitles.size)
        // Kids profile does not sync to Stremio cloud; stored locally in profile watchProgress
        assertEquals(0, cloudPutCount)
        assertEquals(listOf("tt_toy"), settings.current().forProfile(DefaultProfiles.KIDS).watchProgress.map { it.id })

        // Adult cloud-synced profile should batch datastorePut into a single call even with multiple movies
        val primarySummary = repo.importNetflixCsv(
            profile = DefaultProfiles.PRIMARY,
            csvContent = """
                Title,Date
                "Toy Story","01/10/25"
                "Saw","02/10/25"
            """.trimIndent(),
            onProgress = {}
        )
        assertEquals(2, primarySummary.matchedMovies)
        assertEquals(1, cloudPutCount)
    }

    @Test
    fun `StreamAvailabilityCache loads lazily, prunes RAM on flush, and handles write failures`() = runTest {
        val tempDir = Files.createTempDirectory("freeflix-cache-test").toFile()
        try {
            val cacheFile = File(tempDir, "availability.json")
            val seedCache = StreamAvailabilityCache(cacheFile = cacheFile, maxEntries = 5)
            val vfCap = StreamCapability(StreamQualityTier.HD_1080P, StreamLanguageTag.FRENCH)
            val vostfrCap = StreamCapability(StreamQualityTier.HD_1080P, StreamLanguageTag.VOSTFR)
            seedCache.put(
                TitleAvailabilityRecord(
                    key = "movie:tt1:tt1",
                    capabilities = listOf(vfCap),
                    checkedAtMs = 1_000L,
                    addonsFingerprint = "fp1"
                )
            )
            seedCache.flush()

            // Lazy ensureLoaded reads previously flushed entries
            val readerCache = StreamAvailabilityCache(cacheFile = cacheFile, maxEntries = 2)
            assertEquals(0, readerCache.entryCount())
            readerCache.ensureLoaded()
            assertEquals(1, readerCache.entryCount())
            assertNotNull(readerCache.getFresh("movie:tt1:tt1", "fp1", nowMs = 2_000L))

            // Adding 2 more entries exceeds maxEntries=2; flush prunes oldest in RAM too
            readerCache.put(
                TitleAvailabilityRecord("movie:tt2:tt2", listOf(vostfrCap), 2_000L, "fp1")
            )
            readerCache.put(
                TitleAvailabilityRecord("movie:tt3:tt3", listOf(vfCap), 3_000L, "fp1")
            )
            readerCache.flush()
            assertEquals(2, readerCache.entryCount())
            assertNull(readerCache.getFresh("movie:tt1:tt1", "fp1", nowMs = 3_500L))

            // When target cacheFile points to an existing directory, write fails without losing dirty state
            val brokenDirAsFile = File(tempDir, "as-dir").apply { mkdirs() }
            val failingCache = StreamAvailabilityCache(cacheFile = brokenDirAsFile, maxEntries = 5)
            failingCache.put(
                TitleAvailabilityRecord("movie:tt4:tt4", listOf(vfCap), 4_000L, "fp1")
            )
            failingCache.flush()
            assertEquals(1, failingCache.entryCount())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `toggleMyList updates home feed in place without refetching catalogs`() = runTest {
        val catalogCalls = AtomicInteger(0)
        val libraryPutBodies = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path.endsWith("/addonCollectionGet") -> jsonResponse(
                        req,
                        200,
                        """
                        {
                          "result": {
                            "addons": [
                              {
                                "transportUrl": "https://cinemeta.example.com/manifest.json",
                                "manifest": {
                                  "id": "com.linvo.cinemeta",
                                  "name": "Cinemeta",
                                  "types": ["movie", "series"],
                                  "resources": ["catalog", "meta"]
                                }
                              }
                            ]
                          }
                        }
                        """.trimIndent()
                    )
                    path.endsWith("/datastoreGet") -> jsonResponse(req, 200, """{"result":[]}""")
                    path.endsWith("/datastorePut") -> {
                        libraryPutBodies += readBody(req)
                        jsonResponse(req, 200, """{"result":{"success":true}}""")
                    }
                    path.contains("/catalog/") -> {
                        catalogCalls.incrementAndGet()
                        jsonResponse(
                            req,
                            200,
                            """{"metas":[{"id":"tt99","type":"movie","name":"Dune","poster":"https://img/p.jpg","genres":["Sci-Fi"]}]}"""
                        )
                    }
                    else -> jsonResponse(req, 404, "{}")
                }
            })
            .build()

        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = FreeFlixRepository(
            preferences = FakeSettingsStore(UserSettings(authKey = "auth-123")),
            stremioApi = StremioApiClient(client),
            addonClient = AddonClient(client),
            castEnricher = CastEnricher(client)
        )
        val holder = FreeFlixStateHolder(repository = repo, mainDispatcher = dispatcher)
        try {
            advanceUntilIdle()
            holder.selectProfile(DefaultProfiles.PRIMARY)
            val deadline = System.currentTimeMillis() + 5_000L
            while ((holder.uiState.value.home.feed == null || holder.uiState.value.home.isLoading) &&
                System.currentTimeMillis() < deadline
            ) {
                Thread.sleep(10)
                advanceUntilIdle()
            }
            val catalogsAfterInitialLoad = catalogCalls.get()
            assertTrue("Expected initial catalog fetches, got 0", catalogsAfterInitialLoad > 0)

            holder.toggleMyList(
                MetaDetail(
                    id = "tt15239678",
                    type = "movie",
                    name = "Dune: Part Two",
                    genres = listOf("Sci-Fi")
                )
            )
            val putDeadline = System.currentTimeMillis() + 3_000L
            while (libraryPutBodies.isEmpty() && System.currentTimeMillis() < putDeadline) {
                Thread.sleep(10)
                advanceUntilIdle()
            }
            advanceUntilIdle()

            assertEquals(catalogsAfterInitialLoad, catalogCalls.get())
            assertTrue(holder.uiState.value.home.feed?.myList?.any { it.id == "tt15239678" } == true)
            assertEquals(1, libraryPutBodies.size)
        } finally {
            holder.dispose()
        }
    }

    @Test
    fun `stream and subtitle preference helpers stay consistent across VOSTFR switch and profile defaults`() {
        val initial = SeriesTrackPreference(
            audioLanguage = "fre",
            audioTrackLabel = "French",
            preferredStreamAudioMode = "VF"
        )
        val vostfrOption = StreamOption(
            stream = StreamItem(url = "https://cdn.example.com/vostfr.mkv"),
            addonName = "Addon",
            score = 100,
            qualityLabel = "1080p",
            languageLabel = "VOSTFR",
            sizeLabel = "2.0 Go",
            isCachedDebrid = true,
            displayTitle = "1080p · VOSTFR"
        )
        val updated = StreamSelector.applyChosenStreamPreference(initial, "series", vostfrOption)
        assertNull(updated.audioLanguage)
        assertNull(updated.audioTrackLabel)
        assertEquals("VOSTFR", updated.preferredStreamAudioMode)

        val resolved = SubtitleTrackSelector.resolveAudioSubtitlePrefs(
            preferredAudioMode = PreferredAudioMode.VF,
            autoSubtitlesEnabled = true,
            isOriginalPreferredLanguage = false,
            seriesTrackPref = updated
        )
        assertFalse(resolved.preferFrenchAudio)
        assertTrue(resolved.shouldAutoSubFrench)

        val settings = UserSettings(
            profilesData = mapOf(
                DefaultProfiles.PRIMARY.id to ProfilePreferencesData(
                    preferredQuality = "INVALID_QUALITY",
                    preferredAudioMode = "INVALID_AUDIO",
                    autoSubtitlesFrench = false
                )
            )
        )
        val primaryEff = settings.forProfile(DefaultProfiles.PRIMARY)
        assertEquals(PreferredQuality.UHD_4K, primaryEff.preferredQuality)
        assertEquals(PreferredAudioMode.VOSTFR, primaryEff.preferredAudioMode)

        val kidsEff = settings.forProfile(DefaultProfiles.KIDS)
        assertEquals(PreferredAudioMode.VF, kidsEff.preferredAudioMode)
        assertFalse(kidsEff.autoSubtitlesFrench)

        val secondEff = settings.forProfile(DefaultProfiles.SECOND)
        assertEquals(PreferredAudioMode.VOSTFR, secondEff.preferredAudioMode)
        assertTrue(secondEff.autoSubtitlesFrench)
    }
}
