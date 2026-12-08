package io.freeflix.tv.data.domain

import io.freeflix.tv.data.model.EpisodeVideo
import io.freeflix.tv.data.model.LibraryItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure domain helpers for watched episodes, release-date gating, and "Continue Watching" eligibility.
 */
object WatchedStateHelper {
    const val COMPLETION_RATIO = 0.92
    const val LIBRARY_COMPLETION_RATIO = 0.94
    const val MIN_PROGRESS_MS = 15_000L

    fun parseReleaseMillis(released: String?): Long? {
        val text = released?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd"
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

    fun isReleased(episode: EpisodeVideo, nowMs: Long = System.currentTimeMillis()): Boolean {
        val releaseMs = parseReleaseMillis(episode.released) ?: return true
        return releaseMs <= nowMs
    }

    fun formatReleaseDateShort(
        released: String?,
        nowMs: Long = System.currentTimeMillis()
    ): String? {
        val releaseMs = parseReleaseMillis(released) ?: return null
        val utc = TimeZone.getTimeZone("UTC")
        val releaseCal = Calendar.getInstance(utc).apply { timeInMillis = releaseMs }
        val nowCal = Calendar.getInstance(utc).apply { timeInMillis = nowMs }
        val pattern = if (releaseCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)) {
            "d MMM"
        } else {
            "d MMM yyyy"
        }
        val fmt = SimpleDateFormat(pattern, Locale.FRENCH).apply {
            timeZone = utc
        }
        return fmt.format(Date(releaseMs))
    }

    fun findNextReleasedEpisode(
        episodes: List<EpisodeVideo>,
        currentVideoId: String,
        nowMs: Long = System.currentTimeMillis()
    ): EpisodeVideo? {
        val sorted = episodes
            .filter { it.season > 0 }
            .sortedWith(compareBy<EpisodeVideo> { it.season }.thenBy { it.episode })
        val currentIdx = sorted.indexOfFirst { it.id == currentVideoId }
        if (currentIdx < 0) return null
        return sorted.drop(currentIdx + 1).firstOrNull { isReleased(it, nowMs) }
    }

    fun resolveResumeEpisode(
        episodes: List<EpisodeVideo>,
        libraryItem: LibraryItem?,
        watchedVideoIds: Set<String>,
        nowMs: Long = System.currentTimeMillis()
    ): EpisodeVideo? {
        val sorted = episodes
            .filter { it.season > 0 }
            .sortedWith(compareBy<EpisodeVideo> { it.season }.thenBy { it.episode })
        if (sorted.isEmpty()) return null

        val savedVideoId = libraryItem?.state?.videoId?.takeIf { it.isNotBlank() }
        if (savedVideoId != null) {
            val savedEp = sorted.firstOrNull { it.id == savedVideoId }
            if (savedEp != null) {
                val timeOffset = libraryItem.state.timeOffset
                if (timeOffset <= 0L && savedVideoId in watchedVideoIds) {
                    return findNextReleasedEpisode(sorted, savedVideoId, nowMs) ?: savedEp
                }
                return savedEp
            }
        }

        val released = sorted.filter { isReleased(it, nowMs) }
        return released.firstOrNull { it.id !in watchedVideoIds }
            ?: released.firstOrNull()
            ?: sorted.firstOrNull()
    }

    fun isQueuedNextEpisode(item: LibraryItem): Boolean {
        if (item.removed || item.id.isBlank()) return false
        return item.type == "series" &&
            item.state.timeOffset == 0L &&
            item.state.flaggedWatched == 0 &&
            !item.state.videoId.isNullOrBlank() &&
            item.state.season > 0 &&
            item.state.episode > 0 &&
            !item.state.lastWatched.isNullOrBlank()
    }

    fun isContinueWatchingEligible(item: LibraryItem): Boolean {
        if (item.removed || item.id.isBlank()) return false
        val offset = item.state.timeOffset
        val duration = item.state.duration
        val inProgress = offset > MIN_PROGRESS_MS &&
            (duration <= 0L || offset < (duration * LIBRARY_COMPLETION_RATIO).toLong())
        return inProgress || isQueuedNextEpisode(item)
    }

    fun extractWatchedVideoIds(
        item: LibraryItem?,
        storedProfileWatched: Collection<String>
    ): Set<String> {
        val result = LinkedHashSet<String>(storedProfileWatched.size + 2)
        for (id in storedProfileWatched) {
            val clean = id.trim()
            if (clean.isNotEmpty()) result += clean
        }
        if (item != null && !item.removed) {
            val legacyWatched = item.state.watched?.trim()
            if (!legacyWatched.isNullOrEmpty() &&
                legacyWatched.count { it == ':' } <= 2 &&
                legacyWatched.length <= 64
            ) {
                result += legacyWatched
            }
            if (item.type == "movie" &&
                (item.state.flaggedWatched > 0 || item.state.timesWatched > 0) &&
                item.id.isNotBlank()
            ) {
                result += item.id
            }
        }
        return result
    }
}
