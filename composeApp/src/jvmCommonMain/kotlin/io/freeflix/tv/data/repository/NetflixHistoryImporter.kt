package io.freeflix.tv.data.repository

import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.api.suspendRunCatching
import io.freeflix.tv.data.domain.CsvImportProgress
import io.freeflix.tv.data.domain.CsvImportSummary
import io.freeflix.tv.data.domain.GroupedCsvTitle
import io.freeflix.tv.data.domain.KidsContentFilter
import io.freeflix.tv.data.domain.NetflixCsvImporter
import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.LibraryState
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

internal class NetflixHistoryImporter(
    private val preferences: SettingsStore,
    private val stremioApi: StremioApiClient,
    private val addonClient: AddonClient
) {
    private sealed interface GroupOutcome {
        data class Skipped(val title: String) : GroupOutcome
        data class MatchedMovie(
            val itemId: String,
            val item: LibraryItem
        ) : GroupOutcome
        data class MatchedSeries(
            val itemId: String,
            val watchedEpisodeIds: List<String>,
            val item: LibraryItem
        ) : GroupOutcome
    }

    suspend fun import(
        profile: UserProfile,
        csvContent: String,
        addons: List<InstalledAddon>,
        existingCloudLibrary: List<LibraryItem>,
        authKey: String?,
        nowIso: String,
        onProgress: (CsvImportProgress) -> Unit,
        onCloudItemsSaved: suspend (List<LibraryItem>) -> Unit
    ): CsvImportSummary {
        val grouped = withContext(Dispatchers.Default) {
            NetflixCsvImporter.parseAndGroup(csvContent)
        }
        require(grouped.isNotEmpty()) { "Aucune entrée valide trouvée dans le fichier CSV." }

        val currentEff = preferences.current().forProfile(profile)
        val existingWatchList = if (profile.syncWithStremioCloud) existingCloudLibrary else currentEff.watchProgress
        val existingById = existingWatchList.associateBy { it.id }

        val semaphore = Semaphore(6)
        val processedCount = AtomicInteger(0)

        val outcomes = coroutineScope {
            grouped.map { group ->
                async {
                    semaphore.withPermit {
                        val done = processedCount.getAndIncrement()
                        onProgress(
                            CsvImportProgress(
                                processed = done,
                                total = grouped.size,
                                currentTitle = group.displayTitle
                            )
                        )
                        processGroup(group, profile, addons, existingById, nowIso)
                    }
                }
            }.awaitAll()
        }

        val addedWatchedByItem = HashMap<String, List<String>>()
        val updatedLibraryItems = LinkedHashMap<String, LibraryItem>()
        val skippedTitles = ArrayList<String>()
        var matchedMovies = 0
        var matchedSeries = 0
        var markedEpisodes = 0

        for (outcome in outcomes) {
            when (outcome) {
                is GroupOutcome.Skipped -> skippedTitles += outcome.title
                is GroupOutcome.MatchedMovie -> {
                    matchedMovies++
                    val prev = addedWatchedByItem[outcome.itemId].orEmpty()
                    if (outcome.itemId !in prev) {
                        addedWatchedByItem[outcome.itemId] = prev + outcome.itemId
                    }
                    updatedLibraryItems[outcome.itemId] = outcome.item
                }
                is GroupOutcome.MatchedSeries -> {
                    matchedSeries++
                    val prev = addedWatchedByItem[outcome.itemId].orEmpty()
                    addedWatchedByItem[outcome.itemId] = (prev + outcome.watchedEpisodeIds).distinct()
                    markedEpisodes += outcome.watchedEpisodeIds.size
                    updatedLibraryItems[outcome.itemId] = outcome.item
                }
            }
        }

        onProgress(CsvImportProgress(processed = grouped.size, total = grouped.size, currentTitle = "Finalisation..."))

        if (addedWatchedByItem.isNotEmpty() || updatedLibraryItems.isNotEmpty()) {
            preferences.updateProfileData(profile) { data ->
                val mergedMap = data.watchedVideos.toMutableMap()
                for ((itemId, addedIds) in addedWatchedByItem) {
                    val existing = mergedMap[itemId].orEmpty()
                    mergedMap[itemId] = (existing + addedIds).distinct()
                }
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
        }

        val syncedToCloud = profile.syncWithStremioCloud && !authKey.isNullOrBlank()
        if (syncedToCloud && updatedLibraryItems.isNotEmpty()) {
            val savedItems = ArrayList<LibraryItem>(updatedLibraryItems.size)
            for (chunk in updatedLibraryItems.values.chunked(50)) {
                val ok = suspendRunCatching { stremioApi.putLibraryItems(authKey!!, chunk) }.getOrDefault(false)
                if (ok) {
                    savedItems += chunk
                }
            }
            if (savedItems.isNotEmpty()) {
                onCloudItemsSaved(savedItems)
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

    private suspend fun processGroup(
        group: GroupedCsvTitle,
        profile: UserProfile,
        addons: List<InstalledAddon>,
        existingById: Map<String, LibraryItem>,
        now: String
    ): GroupOutcome {
        val searchType = if (group.isSeries) "series" else "movie"
        val candidates = addonClient.fetchCinemetaSearch(searchType, group.displayTitle)
        val bestMatch = NetflixCsvImporter.findBestTitleMatch(group.displayTitle, candidates)
            ?: return GroupOutcome.Skipped(group.displayTitle)

        val detail = if (profile.isKids || group.isSeries) {
            addonClient.fetchMeta(addons, searchType, bestMatch.id)
        } else null

        if (profile.isKids && (detail == null || !KidsContentFilter.isKidSafe(detail))) {
            return GroupOutcome.Skipped(group.displayTitle)
        }

        val existingItem = existingById[bestMatch.id]
        val baseState = existingItem?.state ?: LibraryState()

        if (!group.isSeries) {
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
            return GroupOutcome.MatchedMovie(bestMatch.id, nextItem)
        }

        val episodes = detail?.videos?.filter { it.season > 0 }.orEmpty()
        val matchedEps = NetflixCsvImporter.matchEpisodes(group.entries, episodes)
        if (episodes.isEmpty() || matchedEps.isEmpty()) {
            return GroupOutcome.Skipped(group.displayTitle)
        }

        val latestWatched = matchedEps.last()
        val nextEp = WatchedStateHelper.findNextReleasedEpisode(episodes, latestWatched.id)
        val targetEp = nextEp ?: latestWatched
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
                flaggedWatched = if (nextEp == null) 1 else 0,
                videoId = targetEp.id,
                watched = latestWatched.id,
                season = targetEp.season,
                episode = targetEp.episode
            )
        )
        return GroupOutcome.MatchedSeries(
            itemId = bestMatch.id,
            watchedEpisodeIds = matchedEps.map { it.id },
            item = nextItem
        )
    }
}
