package io.freeflix.tv.data.domain

import io.freeflix.tv.data.api.RawAddonStreams
import io.freeflix.tv.data.api.StreamProbeResponse
import io.freeflix.tv.data.model.InstalledAddon
import io.freeflix.tv.data.model.MetaPreview
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.StreamAvailabilityCache
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong

data class AvailabilityScanSnapshot(
    val matchedKeys: Set<String>,
    val rejectedKeys: Set<String>,
    val checkedCount: Int,
    val totalCount: Int,
    val isComplete: Boolean
)

class StreamAvailabilityService(
    private val probeFn: suspend (
        addons: List<InstalledAddon>,
        type: String,
        primaryId: String,
        alternateId: String?
    ) -> StreamProbeResponse,
    private val cache: StreamAvailabilityCache,
    private val maxConcurrency: Int = 8,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val rateLimitDelayMs: Long = 4_000L
) {
    private val probeSemaphore = Semaphore(maxConcurrency)
    private val rateLimitUntilMs = AtomicLong(0L)

    fun hasStreamAddons(addons: List<InstalledAddon>): Boolean {
        return addons.any { addon ->
            if (addon.baseUrl.isBlank()) return@any false
            addon.manifest.resources.any { resource ->
                if (resource.name != "stream") return@any false
                val allowedTypes = resource.types ?: addon.manifest.types
                allowedTypes.isEmpty() || "movie" in allowedTypes || "series" in allowedTypes
            }
        }
    }

    fun addonsFingerprint(addons: List<InstalledAddon>): String {
        val streamUrls = addons
            .filter { addon ->
                addon.baseUrl.isNotBlank() &&
                    addon.manifest.resources.any { it.name == "stream" }
            }
            .map { it.baseUrl.trim() }
            .distinct()
            .sorted()
        if (streamUrls.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(streamUrls.joinToString("|").toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { byte -> "%02x".format(byte) }
    }

    suspend fun recordFreshStreams(
        type: String,
        itemId: String,
        imdbId: String?,
        rawGroups: List<RawAddonStreams>,
        addons: List<InstalledAddon>
    ) {
        if (!hasStreamAddons(addons) || rawGroups.none { it.streams.isNotEmpty() }) return
        cache.ensureLoaded()
        val key = StreamAvailabilityFilter.canonicalAvailabilityKey(type, itemId, imdbId)
        val record = TitleAvailabilityRecord(
            key = key,
            capabilities = StreamAvailabilityFilter.extractCapabilities(rawGroups),
            checkedAtMs = nowMs(),
            addonsFingerprint = addonsFingerprint(addons)
        )
        cache.put(record)
        cache.flush()
    }

    suspend fun clearCache() {
        cache.clear()
    }

    fun scanCandidates(
        candidates: List<MetaPreview>,
        addons: List<InstalledAddon>,
        audioMode: PreferredAudioMode,
        preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH
    ): Flow<AvailabilityScanSnapshot> {
        val uniqueCandidates = linkedMapOf<String, MetaPreview>()
        for (candidate in candidates) {
            val key = StreamAvailabilityFilter.canonicalAvailabilityKey(
                type = candidate.type,
                id = candidate.id,
                imdbId = candidate.imdbId
            )
            if (key !in uniqueCandidates) {
                uniqueCandidates[key] = candidate
            }
        }

        if (uniqueCandidates.isEmpty() || !hasStreamAddons(addons)) {
            val allKeys = uniqueCandidates.keys.toSet()
            return flow {
                emit(
                    AvailabilityScanSnapshot(
                        matchedKeys = allKeys,
                        rejectedKeys = emptySet(),
                        checkedCount = allKeys.size,
                        totalCount = allKeys.size,
                        isComplete = true
                    )
                )
            }
        }

        val fingerprint = addonsFingerprint(addons)
        val totalCount = uniqueCandidates.size

        return channelFlow {
            cache.ensureLoaded()
            val stateMutex = Mutex()
            val matchedKeys = linkedSetOf<String>()
            val rejectedKeys = linkedSetOf<String>()
            var checkedCount = 0
            var cacheWritesSinceFlush = 0

            val toProbe = mutableListOf<Pair<String, MetaPreview>>()
            val checkTime = nowMs()
            for ((key, preview) in uniqueCandidates) {
                val cached = cache.getFresh(key, fingerprint, checkTime)
                if (cached != null) {
                    checkedCount++
                    if (StreamAvailabilityFilter.matchesProfile(cached.capabilities, audioMode, preferredLanguage)) {
                        matchedKeys += key
                    } else {
                        rejectedKeys += key
                    }
                } else {
                    toProbe += key to preview
                }
            }

            send(
                AvailabilityScanSnapshot(
                    matchedKeys = matchedKeys.toSet(),
                    rejectedKeys = rejectedKeys.toSet(),
                    checkedCount = checkedCount,
                    totalCount = totalCount,
                    isComplete = toProbe.isEmpty()
                )
            )

            if (toProbe.isEmpty()) return@channelFlow

            var probesSinceEmit = 0
            toProbe.map { (key, preview) ->
                async {
                    val (primaryId, altId) = StreamAvailabilityFilter.probeIdsFor(preview)
                    val response = probeWithRateLimitBackoff(addons, preview.type, primaryId, altId)

                    var snapshotToEmit: AvailabilityScanSnapshot? = null
                    var shouldFlush = false

                    stateMutex.withLock {
                        checkedCount++
                        probesSinceEmit++

                        var isNewMatch = false
                        if (response.hadDefinitiveSuccess && !response.wasRateLimited) {
                            val capabilities = StreamAvailabilityFilter.extractCapabilities(response.groups)
                            cache.put(
                                TitleAvailabilityRecord(
                                    key = key,
                                    capabilities = capabilities,
                                    checkedAtMs = nowMs(),
                                    addonsFingerprint = fingerprint
                                )
                            )
                            cacheWritesSinceFlush++
                            if (cacheWritesSinceFlush >= 12) {
                                cacheWritesSinceFlush = 0
                                shouldFlush = true
                            }

                            if (StreamAvailabilityFilter.matchesProfile(capabilities, audioMode, preferredLanguage)) {
                                isNewMatch = matchedKeys.add(key)
                            } else {
                                rejectedKeys += key
                            }
                        }

                        if (checkedCount <= 8 || isNewMatch || probesSinceEmit >= 3) {
                            probesSinceEmit = 0
                            snapshotToEmit = AvailabilityScanSnapshot(
                                matchedKeys = matchedKeys.toSet(),
                                rejectedKeys = rejectedKeys.toSet(),
                                checkedCount = checkedCount,
                                totalCount = totalCount,
                                isComplete = false
                            )
                        }
                    }

                    if (shouldFlush) {
                        cache.flush()
                    }
                    snapshotToEmit?.let { send(it) }
                }
            }.awaitAll()

            cache.flush()
            val finalSnapshot = stateMutex.withLock {
                AvailabilityScanSnapshot(
                    matchedKeys = matchedKeys.toSet(),
                    rejectedKeys = rejectedKeys.toSet(),
                    checkedCount = checkedCount,
                    totalCount = totalCount,
                    isComplete = true
                )
            }
            send(finalSnapshot)
        }
    }

    private suspend fun probeWithRateLimitBackoff(
        addons: List<InstalledAddon>,
        type: String,
        primaryId: String,
        alternateId: String?
    ): StreamProbeResponse {
        val first = probeSemaphore.withPermit {
            waitForRateLimitIfNeeded()
            probeFn(addons, type, primaryId, alternateId)
        }
        if (!first.wasRateLimited) return first

        val backoffUntil = nowMs() + rateLimitDelayMs
        rateLimitUntilMs.updateAndGet { current -> maxOf(current, backoffUntil) }
        return probeSemaphore.withPermit {
            waitForRateLimitIfNeeded()
            probeFn(addons, type, primaryId, alternateId)
        }
    }

    private suspend fun waitForRateLimitIfNeeded() {
        val remaining = rateLimitUntilMs.get() - nowMs()
        if (remaining > 0L) {
            delay(remaining)
        }
    }
}
