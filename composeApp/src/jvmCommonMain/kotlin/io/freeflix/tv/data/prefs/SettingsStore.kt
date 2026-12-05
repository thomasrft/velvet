package io.freeflix.tv.data.prefs

import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.ProfilePreferencesData
import io.freeflix.tv.data.model.UserProfile
import kotlinx.coroutines.flow.Flow

enum class PreferredQuality(val label: String) {
    UHD_4K("4K (UHD)"),
    HD_1080P("1080p (Full HD)")
}

enum class PreferredAudioMode(val label: String) {
    VOSTFR("VOSTFR"),
    VF("VF / Français")
}

data class ProfileEffectiveSettings(
    val preferredQuality: PreferredQuality,
    val preferredAudioMode: PreferredAudioMode,
    val autoSubtitlesFrench: Boolean,
    val myList: List<LibraryItem>,
    val watchProgress: List<LibraryItem>
)

data class UserSettings(
    val authKey: String? = null,
    val userEmail: String? = null,
    val preferredQuality: PreferredQuality = PreferredQuality.UHD_4K,
    val preferredAudioMode: PreferredAudioMode = PreferredAudioMode.VOSTFR,
    val autoSubtitlesFrench: Boolean = true,
    val profiles: List<UserProfile> = DefaultProfiles.ALL,
    val profilesData: Map<String, ProfilePreferencesData> = emptyMap(),
    val parentalPin: String = "1234",
    val parentalPinEnabled: Boolean = true
) {
    fun forProfile(profile: UserProfile): ProfileEffectiveSettings {
        val stored = profilesData[profile.id]
        if (stored != null) {
            return ProfileEffectiveSettings(
                preferredQuality = runCatching { PreferredQuality.valueOf(stored.preferredQuality) }
                    .getOrDefault(PreferredQuality.UHD_4K),
                preferredAudioMode = runCatching { PreferredAudioMode.valueOf(stored.preferredAudioMode) }
                    .getOrDefault(if (profile.isKids) PreferredAudioMode.VF else PreferredAudioMode.VOSTFR),
                autoSubtitlesFrench = stored.autoSubtitlesFrench,
                myList = stored.myList.filter { !it.removed },
                watchProgress = stored.watchProgress.filter { !it.removed }
            )
        }
        return when {
            profile.syncWithStremioCloud -> ProfileEffectiveSettings(
                preferredQuality = preferredQuality,
                preferredAudioMode = preferredAudioMode,
                autoSubtitlesFrench = autoSubtitlesFrench,
                myList = emptyList(),
                watchProgress = emptyList()
            )
            profile.isKids -> ProfileEffectiveSettings(
                preferredQuality = PreferredQuality.UHD_4K,
                preferredAudioMode = PreferredAudioMode.VF,
                autoSubtitlesFrench = false,
                myList = emptyList(),
                watchProgress = emptyList()
            )
            else -> ProfileEffectiveSettings(
                preferredQuality = PreferredQuality.UHD_4K,
                preferredAudioMode = PreferredAudioMode.VOSTFR,
                autoSubtitlesFrench = true,
                myList = emptyList(),
                watchProgress = emptyList()
            )
        }
    }

    fun effectiveUserSettingsFor(profile: UserProfile): UserSettings {
        val eff = forProfile(profile)
        return copy(
            preferredQuality = eff.preferredQuality,
            preferredAudioMode = eff.preferredAudioMode,
            autoSubtitlesFrench = eff.autoSubtitlesFrench
        )
    }

    fun defaultProfileData(profile: UserProfile): ProfilePreferencesData {
        val eff = forProfile(profile)
        return ProfilePreferencesData(
            preferredQuality = eff.preferredQuality.name,
            preferredAudioMode = eff.preferredAudioMode.name,
            autoSubtitlesFrench = eff.autoSubtitlesFrench,
            myList = eff.myList,
            watchProgress = eff.watchProgress
        )
    }
}

interface SettingsStore {
    val settingsFlow: Flow<UserSettings>
    suspend fun current(): UserSettings
    suspend fun saveSession(authKey: String, email: String?)
    suspend fun clearSession()
    suspend fun setPreferredQuality(quality: PreferredQuality)
    suspend fun setPreferredAudioMode(mode: PreferredAudioMode)
    suspend fun setAutoSubtitlesFrench(enabled: Boolean)
    suspend fun updateProfileData(
        profile: UserProfile,
        transform: (ProfilePreferencesData) -> ProfilePreferencesData
    )
    suspend fun saveProfiles(profiles: List<UserProfile>)
    suspend fun setParentalPin(pin: String)
    suspend fun setParentalPinEnabled(enabled: Boolean)
}
