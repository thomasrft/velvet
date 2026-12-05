package io.freeflix.tv.data.watchnext

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.UserProfile
import io.freeflix.tv.data.repository.ResolvedPlaybackTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@SuppressLint("RestrictedApi")
class AndroidWatchNextPublisher(
    private val context: Context
) : WatchNextPublisher {

    private val mutex = Mutex()

    override suspend fun syncProfileContinueWatching(
        profile: UserProfile,
        items: List<LibraryItem>
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val desired = WatchNextMapper.fromLibraryItems(profile, items)
        val profilePrefix = WatchNextMapper.profilePrefix(profile.id)

        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val resolver = context.contentResolver
                    val existing = queryOwnPrograms()
                    val desiredIds = HashSet<String>(desired.size)

                    for (entry in desired) {
                        desiredIds += entry.providerId
                        val values = entry.toWatchNextProgram().toContentValues()
                        val existingRowId = existing[entry.providerId]
                        if (existingRowId != null) {
                            resolver.update(
                                TvContractCompat.buildWatchNextProgramUri(existingRowId),
                                values,
                                null,
                                null
                            )
                        } else {
                            resolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                        }
                    }

                    for ((providerId, rowId) in existing) {
                        if (providerId.startsWith(profilePrefix) && providerId !in desiredIds) {
                            resolver.delete(
                                TvContractCompat.buildWatchNextProgramUri(rowId),
                                null,
                                null
                            )
                        }
                    }
                }
            }
        }
    }

    override suspend fun onPlaybackProgress(
        profile: UserProfile,
        target: ResolvedPlaybackTarget,
        positionMs: Long,
        durationMs: Long
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val action = WatchNextMapper.fromPlaybackProgress(
            profile = profile,
            target = target,
            positionMs = positionMs,
            durationMs = durationMs
        )
        if (action is WatchNextProgressAction.Ignore) return

        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val resolver = context.contentResolver
                    val existing = queryOwnPrograms()
                    when (action) {
                        is WatchNextProgressAction.Upsert -> {
                            val entry = action.entry
                            val values = entry.toWatchNextProgram().toContentValues()
                            val existingRowId = existing[entry.providerId]
                            if (existingRowId != null) {
                                resolver.update(
                                    TvContractCompat.buildWatchNextProgramUri(existingRowId),
                                    values,
                                    null,
                                    null
                                )
                            } else {
                                resolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, values)
                            }
                        }
                        is WatchNextProgressAction.Remove -> {
                            val existingRowId = existing[action.providerId]
                            if (existingRowId != null) {
                                resolver.delete(
                                    TvContractCompat.buildWatchNextProgramUri(existingRowId),
                                    null,
                                    null
                                )
                            }
                        }
                        WatchNextProgressAction.Ignore -> Unit
                    }
                }
            }
        }
    }

    override suspend fun clearAll() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val resolver = context.contentResolver
                    val existing = queryOwnPrograms()
                    for ((providerId, rowId) in existing) {
                        if (providerId.startsWith(WatchNextMapper.PROVIDER_PREFIX)) {
                            resolver.delete(
                                TvContractCompat.buildWatchNextProgramUri(rowId),
                                null,
                                null
                            )
                        }
                    }
                }
            }
        }
    }

    private fun queryOwnPrograms(): Map<String, Long> {
        val result = LinkedHashMap<String, Long>()
        val projection = arrayOf(
            TvContractCompat.WatchNextPrograms._ID,
            TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
        )
        context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms._ID)
            val providerIdx = cursor.getColumnIndex(
                TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
            )
            if (idIdx < 0 || providerIdx < 0) return result

            while (cursor.moveToNext()) {
                val rowId = cursor.getLong(idIdx)
                val providerId = cursor.getString(providerIdx) ?: continue
                if (providerId.startsWith(WatchNextMapper.PROVIDER_PREFIX)) {
                    result[providerId] = rowId
                }
            }
        }
        return result
    }

    private fun WatchNextEntry.toWatchNextProgram(): WatchNextProgram {
        val builder = WatchNextProgram.Builder()
            .setType(
                if (type == "series") {
                    TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE
                } else {
                    TvContractCompat.WatchNextPrograms.TYPE_MOVIE
                }
            )
            .setWatchNextType(
                when (kind) {
                    WatchNextKind.CONTINUE -> TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE
                    WatchNextKind.NEXT_EPISODE -> TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_NEXT
                }
            )
            .setLastEngagementTimeUtcMillis(lastEngagementUtcMs)
            .setTitle(title)
            .setInternalProviderId(providerId)
            .setContentId(videoId ?: itemId)
            .setIntentUri(Uri.parse(deepLinkUri))

        description?.takeIf { it.isNotBlank() }?.let { builder.setDescription(it) }

        artworkUrl?.takeIf { it.isNotBlank() }?.let { url ->
            builder.setPosterArtUri(Uri.parse(url))
            builder.setPosterArtAspectRatio(
                if (isBackdropArtwork) {
                    TvContractCompat.WatchNextPrograms.ASPECT_RATIO_16_9
                } else {
                    TvContractCompat.WatchNextPrograms.ASPECT_RATIO_2_3
                }
            )
        }

        if (type == "series" && season > 0 && episode > 0) {
            builder.setSeasonNumber(season)
            builder.setEpisodeNumber(episode)
            episodeTitle?.takeIf { it.isNotBlank() }?.let { builder.setEpisodeTitle(it) }
        }

        if (durationMs > 0L) {
            builder.setDurationMillis(durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        }
        if (playbackPositionMs > 0L) {
            builder.setLastPlaybackPositionMillis(
                playbackPositionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            )
        }

        return builder.build()
    }
}
