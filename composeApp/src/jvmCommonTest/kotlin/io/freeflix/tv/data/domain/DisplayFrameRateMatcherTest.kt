package io.freeflix.tv.data.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayFrameRateMatcherTest {

    private val mode60 = DisplayModeCandidate(modeId = 1, physicalWidth = 3840, physicalHeight = 2160, refreshRateHz = 60.0f)
    private val mode50 = DisplayModeCandidate(modeId = 2, physicalWidth = 3840, physicalHeight = 2160, refreshRateHz = 50.0f)
    private val mode24 = DisplayModeCandidate(modeId = 3, physicalWidth = 3840, physicalHeight = 2160, refreshRateHz = 24.0f)
    private val mode23976 = DisplayModeCandidate(modeId = 4, physicalWidth = 3840, physicalHeight = 2160, refreshRateHz = 23.976f)
    private val mode120 = DisplayModeCandidate(modeId = 5, physicalWidth = 3840, physicalHeight = 2160, refreshRateHz = 119.88f)
    private val mode1080p24 = DisplayModeCandidate(modeId = 6, physicalWidth = 1920, physicalHeight = 1080, refreshRateHz = 23.976f)

    @Test
    fun `matches exact 23_976 Hz over 24_0 Hz and ignores different resolutions`() {
        val picked = DisplayFrameRateMatcher.pickBestDisplayModeId(
            videoFrameRateHz = 23.976f,
            currentMode = mode60,
            supportedModes = listOf(mode60, mode50, mode24, mode23976, mode1080p24)
        )
        assertEquals(4, picked)

        val picked1080 = DisplayFrameRateMatcher.pickBestDisplayModeId(
            videoFrameRateHz = 23.976f,
            currentMode = mode60,
            supportedModes = listOf(mode60, mode1080p24)
        )
        assertNull(picked1080)
    }

    @Test
    fun `matches integer multiple refresh rate when native 23_976 mode is absent`() {
        val picked = DisplayFrameRateMatcher.pickBestDisplayModeId(
            videoFrameRateHz = 23.976f,
            currentMode = mode60,
            supportedModes = listOf(mode60, mode50, mode120)
        )
        assertEquals(5, picked)
    }

    @Test
    fun `falls back to 24_0 Hz for 23_976 Hz when only 24_0 is available and returns null if already optimal or invalid`() {
        val fallback = DisplayFrameRateMatcher.pickBestDisplayModeId(
            videoFrameRateHz = 23.976f,
            currentMode = mode60,
            supportedModes = listOf(mode60, mode24)
        )
        assertEquals(3, fallback)

        assertNull(
            DisplayFrameRateMatcher.pickBestDisplayModeId(
                videoFrameRateHz = 23.976f,
                currentMode = mode23976,
                supportedModes = listOf(mode60, mode23976)
            )
        )
        assertNull(
            DisplayFrameRateMatcher.pickBestDisplayModeId(
                videoFrameRateHz = -1f,
                currentMode = mode60,
                supportedModes = listOf(mode60, mode23976)
            )
        )
    }
}
