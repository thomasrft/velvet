package io.freeflix.tv.data.watchnext

import io.freeflix.tv.data.domain.WatchedStateHelper
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

sealed interface WatchNextProgressAction {
    data class Upsert(val entry: WatchNextEntry) : WatchNextProgressAction
    data class Remove(val providerId: String) : WatchNextProgressAction
    data object Ignore : WatchNextProgressAction
}

object WatchNextMapper {
    const val PROVIDER_PREFIX = "velvet:"
    const val MIN_PROGRESS_MS = 15_000L
    const val LIBRARY_COMPLETION_RATIO = 0.94
    const val PLAYBACK_COMPLETION_RATIO = 0.92
    const val MAX_ITEMS_PER_PROFILE = 10

    fun providerId(profileId: String, type: String, itemId: String): String =
        "$PROVIDER_PREFIX$profileId:$type:$itemId"

    fun profilePrefix(profileId: String): String =
        "$PROVIDER_PREFIX$profileId:"

    fun fromLibraryItems(
        profile: UserProfile,
        items: List<LibraryItem>,
        nowMs: Long = System.currentTimeMillis()
    ): List<WatchNextEntry> {
        return items
            .asSequence()
            .filter { item ->
                if (item.name.isBlank()) return@filter false
                WatchedStateHelper.isContinueWatchingEligible(item)
            }
            .map { item ->
                val timestamp = parseIsoUtcMillis(item.state.lastWatched ?: item.mtime ?: item.ctime) ?: nowMs
                val backdrop = item.background?.takeIf { it.isNotBlank() }
                val poster = item.poster?.takeIf { it.isNotBlank() }
                val artworkUrl = backdrop ?: poster
                val isBackdrop = backdrop != null
                val season = item.state.season.coerceAtLeast(0)
                val episode = item.state.episode.coerceAtLeast(0)
                val isQueuedNext = WatchedStateHelper.isQueuedNextEpisode(item)

                val kind = if (isQueuedNext) WatchNextKind.NEXT_EPISODE else WatchNextKind.CONTINUE
                val description = when {
                    isQueuedNext -> "Épisode suivant · S$season · E$episode"
                    item.type == "series" && season > 0 && episode > 0 ->
                        "S$season · E$episode — Reprendre sur Velvet"
                    else -> "Reprendre sur Velvet"
                }
                val episodeTitle = if (item.type == "series" && season > 0 && episode > 0) {
                    "Saison $season · Épisode $episode"
                } else null
                val playbackPosMs = if (isQueuedNext) 0L else item.state.timeOffset.coerceAtLeast(0L)
                val durMs = if (isQueuedNext) 0L else item.state.duration.coerceAtLeast(0L)

                WatchNextEntry(
                    providerId = providerId(profile.id, item.type, item.id),
                    profileId = profile.id,
                    itemId = item.id,
                    type = item.type,
                    title = item.name,
                    episodeTitle = episodeTitle,
                    description = description,
                    artworkUrl = artworkUrl,
                    isBackdropArtwork = isBackdrop,
                    videoId = item.state.videoId,
                    season = season,
                    episode = episode,
                    playbackPositionMs = playbackPosMs,
                    durationMs = durMs,
                    lastEngagementUtcMs = timestamp,
                    kind = kind,
                    deepLinkUri = WatchNextDeepLink.buildUri(
                        profileId = profile.id,
                        type = item.type,
                        itemId = item.id,
                        title = item.name,
                        videoId = item.state.videoId,
                        season = season,
                        episode = episode,
                        resumeOffsetMs = playbackPosMs,
                        posterUrl = poster,
                        backdropUrl = backdrop
                    )
                )
            }
            .sortedByDescending { it.lastEngagementUtcMs }
            .take(MAX_ITEMS_PER_PROFILE)
            .toList()
    }

    fun fromPlaybackProgress(
        profile: UserProfile,
        target: ResolvedPlaybackTarget,
        positionMs: Long,
        durationMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): WatchNextProgressAction {
        val safePos = positionMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(0L)
        val provId = providerId(profile.id, target.type, target.itemId)
        val completed = safeDur > 0L && safePos >= (safeDur * PLAYBACK_COMPLETION_RATIO).toLong()

        val backdrop = target.backdropUrl?.takeIf { it.isNotBlank() }
        val poster = target.posterUrl?.takeIf { it.isNotBlank() }
        val artworkUrl = backdrop ?: poster
        val isBackdrop = backdrop != null

        if (completed) {
            if (target.type == "series") {
                val nextEp = WatchedStateHelper.findNextReleasedEpisode(
                    episodes = target.episodes,
                    currentVideoId = target.videoId,
                    nowMs = nowMs
                )

                if (nextEp != null) {
                    return WatchNextProgressAction.Upsert(
                        WatchNextEntry(
                            providerId = provId,
                            profileId = profile.id,
                            itemId = target.itemId,
                            type = target.type,
                            title = target.title,
                            episodeTitle = nextEp.displayTitle,
                            description = "Épisode suivant · S${nextEp.season} · E${nextEp.episode}",
                            artworkUrl = artworkUrl,
                            isBackdropArtwork = isBackdrop,
                            videoId = nextEp.id,
                            season = nextEp.season,
                            episode = nextEp.episode,
                            playbackPositionMs = 0L,
                            durationMs = 0L,
                            lastEngagementUtcMs = nowMs,
                            kind = WatchNextKind.NEXT_EPISODE,
                            deepLinkUri = WatchNextDeepLink.buildUri(
                                profileId = profile.id,
                                type = target.type,
                                itemId = target.itemId,
                                title = target.title,
                                videoId = nextEp.id,
                                season = nextEp.season,
                                episode = nextEp.episode,
                                resumeOffsetMs = 0L,
                                posterUrl = poster,
                                backdropUrl = backdrop
                            )
                        )
                    )
                }
            }
            return WatchNextProgressAction.Remove(provId)
        }

        if (safePos > MIN_PROGRESS_MS) {
            val episodeTitle = if (target.type == "series" && target.season > 0 && target.episode > 0) {
                target.subtitle ?: "Saison ${target.season} · Épisode ${target.episode}"
            } else null
            val description = if (target.type == "series" && target.season > 0 && target.episode > 0) {
                "S${target.season} · E${target.episode} — Reprendre sur Velvet"
            } else {
                "Reprendre sur Velvet"
            }

            return WatchNextProgressAction.Upsert(
                WatchNextEntry(
                    providerId = provId,
                    profileId = profile.id,
                    itemId = target.itemId,
                    type = target.type,
                    title = target.title,
                    episodeTitle = episodeTitle,
                    description = description,
                    artworkUrl = artworkUrl,
                    isBackdropArtwork = isBackdrop,
                    videoId = target.videoId,
                    season = target.season,
                    episode = target.episode,
                    playbackPositionMs = safePos,
                    durationMs = safeDur,
                    lastEngagementUtcMs = nowMs,
                    kind = WatchNextKind.CONTINUE,
                    deepLinkUri = WatchNextDeepLink.buildUri(
                        profileId = profile.id,
                        type = target.type,
                        itemId = target.itemId,
                        title = target.title,
                        videoId = target.videoId,
                        season = target.season,
                        episode = target.episode,
                        resumeOffsetMs = safePos,
                        posterUrl = poster,
                        backdropUrl = backdrop
                    )
                )
            )
        }

        return WatchNextProgressAction.Ignore
    }

    internal fun parseIsoUtcMillis(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val parsed = runCatching { fmt.parse(text)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }
}
