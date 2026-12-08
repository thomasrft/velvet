package io.freeflix.tv.data.prefs

import io.freeflix.tv.data.api.StremioJson
import io.freeflix.tv.data.domain.StreamLanguageTag
import io.freeflix.tv.data.domain.StreamQualityTier
import io.freeflix.tv.data.domain.TitleAvailabilityRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Serializable
private data class AvailabilityCacheEnvelope(
    val version: Int = 1,
    val entries: Map<String, TitleAvailabilityRecord> = emptyMap()
)

class StreamAvailabilityCache(
    private val cacheFile: File? = null,
    private val maxEntries: Int = 2000
) {
    private val writeMutex = Mutex()
    private val entries = ConcurrentHashMap<String, TitleAvailabilityRecord>()

    @Volatile
    private var dirty: Boolean = false

    init {
        loadFromDisk()
    }

    fun getFresh(
        key: String,
        addonsFingerprint: String,
        nowMs: Long = System.currentTimeMillis()
    ): TitleAvailabilityRecord? {
        val record = entries[key] ?: return null
        if (record.addonsFingerprint != addonsFingerprint) return null
        val ageMs = nowMs - record.checkedAtMs
        if (ageMs < 0L || ageMs >= ttlMs(record)) return null
        return record
    }

    fun put(record: TitleAvailabilityRecord) {
        entries[record.key] = record
        dirty = true
    }

    fun entryCount(): Int = entries.size

    suspend fun flush() {
        val targetFile = cacheFile ?: return
        writeMutex.withLock {
            if (!dirty) return
            val snapshot = entries.values
                .sortedByDescending { it.checkedAtMs }
                .take(maxEntries)
                .associateBy { it.key }
            dirty = false

            withContext(Dispatchers.IO) {
                runCatching {
                    targetFile.parentFile?.mkdirs()
                    val payload = StremioJson.instance.encodeToString(
                        AvailabilityCacheEnvelope(version = 1, entries = snapshot)
                    )
                    val tmpFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
                    tmpFile.writeText(payload)
                    if (!tmpFile.renameTo(targetFile)) {
                        targetFile.writeText(payload)
                        tmpFile.delete()
                    }
                }
            }
        }
    }

    suspend fun clear() {
        writeMutex.withLock {
            entries.clear()
            dirty = false
            val targetFile = cacheFile
            if (targetFile != null) {
                withContext(Dispatchers.IO) {
                    runCatching { targetFile.delete() }
                }
            }
        }
    }

    private fun loadFromDisk() {
        val source = cacheFile?.takeIf { it.exists() } ?: return
        runCatching {
            val envelope = StremioJson.instance.decodeFromString<AvailabilityCacheEnvelope>(source.readText())
            if (envelope.version == 1) {
                entries.putAll(envelope.entries)
            }
        }
    }

    private fun ttlMs(record: TitleAvailabilityRecord): Long {
        val hasHdFrenchOrMulti = record.capabilities.any { cap ->
            !cap.isBadQuality &&
                !cap.isUncached &&
                (cap.quality == StreamQualityTier.UHD_4K || cap.quality == StreamQualityTier.HD_1080P) &&
                (cap.language == StreamLanguageTag.FRENCH || cap.language == StreamLanguageTag.MULTI)
        }
        if (hasHdFrenchOrMulti) return 72L * 3_600_000L

        val hasAnyHd = record.capabilities.any { cap ->
            !cap.isBadQuality &&
                !cap.isUncached &&
                (cap.quality == StreamQualityTier.UHD_4K || cap.quality == StreamQualityTier.HD_1080P)
        }
        if (hasAnyHd) return 48L * 3_600_000L

        return 12L * 3_600_000L
    }
}
