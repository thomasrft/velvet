package io.freeflix.tv.data.model

import io.freeflix.tv.data.api.StremioJson
import io.freeflix.tv.data.prefs.PreferredAudioMode
import io.freeflix.tv.data.prefs.PreferredLanguage
import io.freeflix.tv.data.prefs.PreferredQuality
import io.freeflix.tv.data.prefs.TrailerAutoplayMode
import io.freeflix.tv.data.prefs.UserSettings
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileSettingsTest {

    @Test
    fun `default profiles are generic and serialize cleanly`() {
        val raw = StremioJson.instance.encodeToString(DefaultProfiles.ALL)
        val decoded = StremioJson.instance.decodeFromString<List<UserProfile>>(raw)

        assertEquals(3, decoded.size)
        assertTrue(decoded.first().syncWithStremioCloud)
        assertFalse(decoded.first().isKids)
        assertTrue(decoded.last().isKids)
        assertEquals(DefaultProfiles.ALL, decoded)
    }

    @Test
    fun `user settings apply cloud defaults to primary profile and vf to kids`() {
        val settings = UserSettings(
            preferredQuality = PreferredQuality.HD_1080P,
            preferredLanguage = PreferredLanguage.SPANISH,
            preferredAudioMode = PreferredAudioMode.VF,
            autoSubtitlesFrench = false,
            trailerAutoplayMode = TrailerAutoplayMode.MUTED
        )

        val primary = settings.forProfile(DefaultProfiles.PRIMARY)
        assertEquals(PreferredQuality.HD_1080P, primary.preferredQuality)
        assertEquals(PreferredLanguage.SPANISH, primary.preferredLanguage)
        assertEquals(PreferredAudioMode.VF, primary.preferredAudioMode)
        assertFalse(primary.autoSubtitlesFrench)
        assertEquals(TrailerAutoplayMode.MUTED, settings.trailerAutoplayMode)

        val second = settings.forProfile(DefaultProfiles.SECOND)
        assertEquals(PreferredQuality.UHD_4K, second.preferredQuality)
        assertEquals(PreferredLanguage.SPANISH, second.preferredLanguage)
        assertEquals(PreferredAudioMode.VOSTFR, second.preferredAudioMode)
        assertTrue(second.autoSubtitlesFrench)

        val kids = settings.forProfile(DefaultProfiles.KIDS)
        assertEquals(PreferredQuality.UHD_4K, kids.preferredQuality)
        assertEquals(PreferredAudioMode.VF, kids.preferredAudioMode)
        assertFalse(kids.autoSubtitlesFrench)
    }
}
