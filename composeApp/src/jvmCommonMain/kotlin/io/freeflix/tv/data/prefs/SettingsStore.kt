package io.freeflix.tv.data.prefs

import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.LibraryItem
import io.freeflix.tv.data.model.ProfilePreferencesData
import io.freeflix.tv.data.model.SeriesTrackPreference
import io.freeflix.tv.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
enum class SubtitleSizePreset(val label: String, val fraction: Float, val mpvScale: Double) {
    SMALL("Petit", 0.044f, 0.82),
    MEDIUM("Normal", 0.056f, 1.0),
    LARGE("Grand", 0.068f, 1.22),
    EXTRA_LARGE("Très grand", 0.082f, 1.45)
}

@Serializable
enum class SubtitleTextColor(val label: String, val argb: Int, val mpvHex: String) {
    WHITE("Blanc", 0xFFFFFFFF.toInt(), "#FFFFFF"),
    YELLOW("Jaune", 0xFFFFE047.toInt(), "#FFE047"),
    CREAM("Crème", 0xFFF5F0DC.toInt(), "#F5F0DC")
}

@Serializable
enum class SubtitleBackgroundStyle(val label: String) {
    SHADOW("Ombre Netflix"),
    OUTLINE("Contour noir"),
    SEMI_BOX("Fond semi-opaque"),
    SOLID_BOX("Fond noir")
}

@Serializable
enum class SubtitleBottomPosition(val label: String, val bottomPaddingFraction: Float, val mpvSubPos: Int) {
    LOW("Bas", 0.05f, 96),
    MEDIUM("Standard", 0.09f, 90),
    HIGH("Relevé", 0.15f, 82)
}

@Serializable
data class SubtitleStyleConfig(
    val size: SubtitleSizePreset = SubtitleSizePreset.MEDIUM,
    val color: SubtitleTextColor = SubtitleTextColor.WHITE,
    val background: SubtitleBackgroundStyle = SubtitleBackgroundStyle.SHADOW,
    val position: SubtitleBottomPosition = SubtitleBottomPosition.MEDIUM
)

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

@Serializable
enum class DolbyVisionPolicy(val label: String) {
    AUTO("Auto (selon l'écran)"),
    AVOID("Éviter Dolby Vision"),
    ALLOW("Toujours autoriser")
}

@Serializable
enum class AutoFrameRateMode(val label: String) {
    SEAMLESS("Fluide (sans coupure)"),
    STRICT_TV("Strict (24 Hz TV)"),
    OFF("Désactivé")
}

data class ProfileEffectiveSettings(
    val preferredQuality: PreferredQuality,
    val preferredLanguage: PreferredLanguage,
    val preferredAudioMode: PreferredAudioMode,
    val autoSubtitlesFrench: Boolean,
    val hideUnavailableContent: Boolean = true,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val myList: List<LibraryItem>,
    val watchProgress: List<LibraryItem>,
    val watchedVideos: Map<String, List<String>> = emptyMap(),
    val seriesTrackPrefs: Map<String, SeriesTrackPreference> = emptyMap()
)

data class UserSettings(
    val authKey: String? = null,
    val userEmail: String? = null,
    val preferredQuality: PreferredQuality = PreferredQuality.UHD_4K,
    val preferredLanguage: PreferredLanguage = PreferredLanguage.FRENCH,
    val preferredAudioMode: PreferredAudioMode = PreferredAudioMode.VOSTFR,
    val autoSubtitlesFrench: Boolean = true,
    val hideUnavailableContent: Boolean = true,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val trailerAutoplayMode: TrailerAutoplayMode = TrailerAutoplayMode.WITH_SOUND,
    val profiles: List<UserProfile> = DefaultProfiles.ALL,
    val profilesData: Map<String, ProfilePreferencesData> = emptyMap(),
    val parentalPin: String = "1234",
    val parentalPinEnabled: Boolean = true,
    val dolbyVisionPolicy: DolbyVisionPolicy = DolbyVisionPolicy.AUTO,
    val autoFrameRateMode: AutoFrameRateMode = AutoFrameRateMode.SEAMLESS,
    val nightModeEnabled: Boolean = false,
    val updateSourceUrl: String = "thomasrft/velvet"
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
                hideUnavailableContent = stored.hideUnavailableContent,
                subtitleStyle = stored.subtitleStyle,
                myList = stored.myList.filter { !it.removed },
                watchProgress = stored.watchProgress.filter { !it.removed },
                watchedVideos = stored.watchedVideos,
                seriesTrackPrefs = stored.seriesTrackPrefs
            )
        }
        return when {
            profile.syncWithStremioCloud -> ProfileEffectiveSettings(
                preferredQuality = preferredQuality,
                preferredLanguage = preferredLanguage,
                preferredAudioMode = preferredAudioMode,
                autoSubtitlesFrench = autoSubtitlesFrench,
                hideUnavailableContent = hideUnavailableContent,
                subtitleStyle = subtitleStyle,
                myList = emptyList(),
                watchProgress = emptyList()
            )
            profile.isKids -> ProfileEffectiveSettings(
                preferredQuality = PreferredQuality.UHD_4K,
                preferredLanguage = preferredLanguage,
                preferredAudioMode = PreferredAudioMode.VF,
                autoSubtitlesFrench = false,
                hideUnavailableContent = true,
                subtitleStyle = SubtitleStyleConfig(),
                myList = emptyList(),
                watchProgress = emptyList()
            )
            else -> ProfileEffectiveSettings(
                preferredQuality = PreferredQuality.UHD_4K,
                preferredLanguage = preferredLanguage,
                preferredAudioMode = PreferredAudioMode.VOSTFR,
                autoSubtitlesFrench = true,
                hideUnavailableContent = true,
                subtitleStyle = SubtitleStyleConfig(),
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
            autoSubtitlesFrench = eff.autoSubtitlesFrench,
            hideUnavailableContent = eff.hideUnavailableContent,
            subtitleStyle = eff.subtitleStyle
        )
    }

    fun defaultProfileData(profile: UserProfile): ProfilePreferencesData {
        val eff = forProfile(profile)
        return ProfilePreferencesData(
            preferredQuality = eff.preferredQuality.name,
            preferredLanguage = eff.preferredLanguage.name,
            preferredAudioMode = eff.preferredAudioMode.name,
            autoSubtitlesFrench = eff.autoSubtitlesFrench,
            hideUnavailableContent = eff.hideUnavailableContent,
            subtitleStyle = eff.subtitleStyle,
            myList = eff.myList,
            watchProgress = eff.watchProgress,
            watchedVideos = eff.watchedVideos,
            seriesTrackPrefs = eff.seriesTrackPrefs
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
    suspend fun setHideUnavailableContent(enabled: Boolean)
    suspend fun setSubtitleStyle(style: SubtitleStyleConfig)
    suspend fun setTrailerAutoplayMode(mode: TrailerAutoplayMode)
    suspend fun updateProfileData(
        profile: UserProfile,
        transform: (ProfilePreferencesData) -> ProfilePreferencesData
    )
    suspend fun saveProfiles(profiles: List<UserProfile>)
    suspend fun setParentalPin(pin: String)
    suspend fun setParentalPinEnabled(enabled: Boolean)
    suspend fun setDolbyVisionPolicy(policy: DolbyVisionPolicy)
    suspend fun setAutoFrameRateMode(mode: AutoFrameRateMode)
    suspend fun setNightModeEnabled(enabled: Boolean)
    suspend fun setUpdateSourceUrl(url: String)
}
