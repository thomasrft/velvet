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

enum class PreferredLanguage(
    val label: String,
    val iso639_1: String,
    val isoCodes: List<String>,
    val mpvLangList: String,
    val countryMatches: Set<String>
) {
    FRENCH(
        label = "Français",
        iso639_1 = "fr",
        isoCodes = listOf("fr", "fre", "fra", "french", "français", "francais"),
        mpvLangList = "fre,fra,fr",
        countryMatches = setOf("france")
    ),
    ENGLISH(
        label = "English",
        iso639_1 = "en",
        isoCodes = listOf("en", "eng", "english", "anglais"),
        mpvLangList = "eng,en",
        countryMatches = setOf("united states", "usa", "united kingdom", "uk", "canada", "australia", "ireland", "new zealand")
    ),
    SPANISH(
        label = "Español",
        iso639_1 = "es",
        isoCodes = listOf("es", "spa", "esp", "spanish", "español", "espanol", "castellano", "latino"),
        mpvLangList = "spa,es",
        countryMatches = setOf("spain", "mexico", "argentina", "colombia")
    ),
    GERMAN(
        label = "Deutsch",
        iso639_1 = "de",
        isoCodes = listOf("de", "ger", "deu", "german", "deutsch", "allemand"),
        mpvLangList = "ger,deu,de",
        countryMatches = setOf("germany", "austria")
    ),
    ITALIAN(
        label = "Italiano",
        iso639_1 = "it",
        isoCodes = listOf("it", "ita", "italian", "italiano", "italien"),
        mpvLangList = "ita,it",
        countryMatches = setOf("italy")
    ),
    PORTUGUESE(
        label = "Português",
        iso639_1 = "pt",
        isoCodes = listOf("pt", "por", "portuguese", "português", "portugues"),
        mpvLangList = "por,pt",
        countryMatches = setOf("portugal", "brazil")
    );

    fun matchesCode(raw: String?): Boolean {
        val token = raw?.trim()?.lowercase() ?: return false
        if (token.isEmpty()) return false
        return token in isoCodes ||
            token.startsWith("$iso639_1-") ||
            token.startsWith("${iso639_1}_")
    }
}

enum class PreferredAudioMode(val label: String) {
    VOSTFR("VO + Sous-titres"),
    VF("Doublé / Langue préférée"),
    ORIGINAL_ONLY("VO sans sous-titres")
}

enum class TrailerAutoplayMode(val label: String) {
    WITH_SOUND("Avec son"),
    MUTED("Muet"),
    OFF("Désactivé")
}

data class ProfileEffectiveSettings(
    val preferredQuality: PreferredQuality,
    val preferredLanguage: PreferredLanguage,
    val preferredAudioMode: PreferredAudioMode,
    val autoSubtitlesFrench: Boolean,
    val myList: List<LibraryItem>,
    val watchProgress: List<LibraryItem>
)

data class UserSettings(
    val authKey: String? = null,
    val userEmail: String? = null,
    val preferredQuality: PreferredQuality = PreferredQuality.UHD_4K,
    val preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH,
    val preferredAudioMode: PreferredAudioMode = PreferredAudioMode.VOSTFR,
    val autoSubtitlesFrench: Boolean = true,
    val trailerAutoplayMode: TrailerAutoplayMode = TrailerAutoplayMode.WITH_SOUND,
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
                preferredLanguage = runCatching { PreferredLanguage.valueOf(stored.preferredLanguage) }
                    .getOrDefault(preferredLanguage),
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
                preferredLanguage = preferredLanguage,
                preferredAudioMode = preferredAudioMode,
                autoSubtitlesFrench = autoSubtitlesFrench,
                myList = emptyList(),
                watchProgress = emptyList()
            )
            profile.isKids -> ProfileEffectiveSettings(
                preferredQuality = PreferredQuality.UHD_4K,
                preferredLanguage = preferredLanguage,
                preferredAudioMode = PreferredAudioMode.VF,
                autoSubtitlesFrench = false,
                myList = emptyList(),
                watchProgress = emptyList()
            )
            else -> ProfileEffectiveSettings(
                preferredQuality = PreferredQuality.UHD_4K,
                preferredLanguage = preferredLanguage,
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
            preferredLanguage = eff.preferredLanguage,
            preferredAudioMode = eff.preferredAudioMode,
            autoSubtitlesFrench = eff.autoSubtitlesFrench
        )
    }

    fun defaultProfileData(profile: UserProfile): ProfilePreferencesData {
        val eff = forProfile(profile)
        return ProfilePreferencesData(
            preferredQuality = eff.preferredQuality.name,
            preferredLanguage = eff.preferredLanguage.name,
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
    suspend fun setPreferredLanguage(language: PreferredLanguage)
    suspend fun setPreferredAudioMode(mode: PreferredAudioMode)
    suspend fun setAutoSubtitlesFrench(enabled: Boolean)
    suspend fun setTrailerAutoplayMode(mode: TrailerAutoplayMode)
    suspend fun updateProfileData(
        profile: UserProfile,
        transform: (ProfilePreferencesData) -> ProfilePreferencesData
    )
    suspend fun saveProfiles(profiles: List<UserProfile>)
    suspend fun setParentalPin(pin: String)
    suspend fun setParentalPinEnabled(enabled: Boolean)
}
