package io.freeflix.tv.data.domain

import kotlin.math.abs

data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRateHz: Float
)

object DisplayFrameRateMatcher {

    fun pickBestDisplayModeId(
        videoFrameRateHz: Float,
        currentMode: DisplayModeCandidate,
        supportedModes: List<DisplayModeCandidate>
    ): Int? {
        if (videoFrameRateHz <= 0f || !videoFrameRateHz.isFinite()) return null

        val sameResModes = supportedModes.filter {
            it.physicalWidth == currentMode.physicalWidth &&
                it.physicalHeight == currentMode.physicalHeight &&
                it.refreshRateHz > 0f
        }
        if (sameResModes.isEmpty()) return null

        val strict = findBestCandidate(videoFrameRateHz, sameResModes, maxRelativeError = 0.005f)
        val best = strict ?: findBestCandidate(videoFrameRateHz, sameResModes, maxRelativeError = 0.015f)
        return best?.modeId?.takeIf { it != currentMode.modeId }
    }

    private fun findBestCandidate(
        videoFrameRateHz: Float,
        candidates: List<DisplayModeCandidate>,
        maxRelativeError: Float
    ): DisplayModeCandidate? {
        var bestMode: DisplayModeCandidate? = null
        var bestError = Float.MAX_VALUE
        var bestMultiplier = Int.MAX_VALUE

        for (mode in candidates) {
            for (multiplier in 1..5) {
                val targetHz = videoFrameRateHz * multiplier
                val relErr = abs(mode.refreshRateHz - targetHz) / targetHz
                if (relErr <= maxRelativeError) {
                    val isBetter = relErr < bestError - 0.0005f ||
                        (abs(relErr - bestError) <= 0.0005f && multiplier < bestMultiplier)
                    if (isBetter) {
                        bestMode = mode
                        bestError = relErr
                        bestMultiplier = multiplier
                    }
                }
            }
        }
        return bestMode
    }
}
