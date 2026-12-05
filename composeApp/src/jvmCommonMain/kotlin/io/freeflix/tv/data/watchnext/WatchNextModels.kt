package io.freeflix.tv.data.watchnext

import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget

enum class WatchNextKind {
    CONTINUE,
    NEXT_EPISODE
}

data class WatchNextEntry(
    val providerId: String,
    val profileId: String,
    val itemId: String,
    val type: String,
    val title: String,
    val episodeTitle: String?,
    val description: String?,
    val artworkUrl: String?,
    val isBackdropArtwork: Boolean,
    val videoId: String?,
    val season: Int,
    val episode: Int,
    val playbackPositionMs: Long,
    val durationMs: Long,
    val lastEngagementUtcMs: Long,
    val kind: WatchNextKind,
    val deepLinkUri: String
)

data class WatchNextLaunchRequest(
    val profileId: String,
    val type: String,
    val itemId: String,
    val title: String,
    val videoId: String? = null,
    val season: Int = 0,
    val episode: Int = 0,
    val resumeOffsetMs: Long = 0L,
    val posterUrl: String? = null,
    val backdropUrl: String? = null
)

interface WatchNextPublisher {
    suspend fun syncProfileContinueWatching(profile: UserProfile, items: List<LibraryItem>)
    suspend fun onPlaybackProgress(
        profile: UserProfile,
        target: ResolvedPlaybackTarget,
        positionMs: Long,
        durationMs: Long
    )
    suspend fun clearAll()
}

object NoOpWatchNextPublisher : WatchNextPublisher {
    override suspend fun syncProfileContinueWatching(profile: UserProfile, items: List<LibraryItem>) = Unit
    override suspend fun onPlaybackProgress(
        profile: UserProfile,
        target: ResolvedPlaybackTarget,
        positionMs: Long,
        durationMs: Long
    ) = Unit
    override suspend fun clearAll() = Unit
}
