package io.freeflix.tv.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.freeflix.tv.data.api.StremioJson
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.ProfilePreferencesData
import io.freeflix.tv.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

private val Context.dataStore by preferencesDataStore(name = "velvet_prefs")

class AndroidSettingsStore(private val context: Context) : SettingsStore {

    private object Keys {
        val AUTH_KEY = stringPreferencesKey("auth_key")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val PREFERRED_QUALITY = stringPreferencesKey("preferred_quality")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val PREFERRED_AUDIO = stringPreferencesKey("preferred_audio")
        val AUTO_SUBS_FR = booleanPreferencesKey("auto_subs_fr")
        val HIDE_UNAVAILABLE_CONTENT = booleanPreferencesKey("hide_unavailable_content")
        val SUBTITLE_STYLE_JSON = stringPreferencesKey("subtitle_style_json")
        val TRAILER_AUTOPLAY_MODE = stringPreferencesKey("trailer_autoplay_mode")
        val PROFILES_LIST_JSON = stringPreferencesKey("profiles_list_json")
        val PROFILES_DATA_JSON = stringPreferencesKey("profiles_data_json")
        val PARENTAL_PIN = stringPreferencesKey("parental_pin")
        val PARENTAL_PIN_ENABLED = booleanPreferencesKey("parental_pin_enabled")
        val DOLBY_VISION_POLICY = stringPreferencesKey("dolby_vision_policy")
        val AUTO_FRAME_RATE_MODE = stringPreferencesKey("auto_frame_rate_mode")
        val NIGHT_MODE_ENABLED = booleanPreferencesKey("night_mode_enabled")
        val UPDATE_SOURCE_URL = stringPreferencesKey("update_source_url")
    }

    override val settingsFlow: Flow<UserSettings> = context.dataStore.data.map(::mapPreferences)

    private fun mapPreferences(prefs: Preferences): UserSettings {
        val quality = prefs[Keys.PREFERRED_QUALITY]?.let { raw ->
            runCatching { PreferredQuality.valueOf(raw) }.getOrNull()
        } ?: PreferredQuality.UHD_4K

        val language = prefs[Keys.PREFERRED_LANGUAGE]?.let { raw ->
            runCatching { PreferredLanguage.valueOf(raw) }.getOrNull()
        } ?: PreferredLanguage.FRENCH

        val audio = prefs[Keys.PREFERRED_AUDIO]?.let { raw ->
            runCatching { PreferredAudioMode.valueOf(raw) }.getOrNull()
        } ?: PreferredAudioMode.VOSTFR

        val trailerMode = prefs[Keys.TRAILER_AUTOPLAY_MODE]?.let { raw ->
            runCatching { TrailerAutoplayMode.valueOf(raw) }.getOrNull()
        } ?: TrailerAutoplayMode.WITH_SOUND

        val profilesList = prefs[Keys.PROFILES_LIST_JSON]?.let { raw ->
            runCatching {
                StremioJson.instance.decodeFromString<List<UserProfile>>(raw)
            }.getOrNull()?.takeIf { it.isNotEmpty() }
        } ?: DefaultProfiles.ALL

        val profilesMap = prefs[Keys.PROFILES_DATA_JSON]?.let { raw ->
            runCatching {
                StremioJson.instance.decodeFromString<Map<String, ProfilePreferencesData>>(raw)
            }.getOrNull()
        } ?: emptyMap()

        val subtitleStyle = prefs[Keys.SUBTITLE_STYLE_JSON]?.let { raw ->
            runCatching {
                StremioJson.instance.decodeFromString<SubtitleStyleConfig>(raw)
            }.getOrNull()
        } ?: SubtitleStyleConfig()

        val dvPolicy = prefs[Keys.DOLBY_VISION_POLICY]?.let { raw ->
            runCatching { DolbyVisionPolicy.valueOf(raw) }.getOrNull()
        } ?: DolbyVisionPolicy.AUTO

        val afrMode = prefs[Keys.AUTO_FRAME_RATE_MODE]?.let { raw ->
            runCatching { AutoFrameRateMode.valueOf(raw) }.getOrNull()
        } ?: AutoFrameRateMode.SEAMLESS

        return UserSettings(
            authKey = prefs[Keys.AUTH_KEY]?.takeIf { it.isNotBlank() },
            userEmail = prefs[Keys.USER_EMAIL]?.takeIf { it.isNotBlank() },
            preferredQuality = quality,
            preferredLanguage = language,
            preferredAudioMode = audio,
            autoSubtitlesFrench = prefs[Keys.AUTO_SUBS_FR] ?: true,
            hideUnavailableContent = prefs[Keys.HIDE_UNAVAILABLE_CONTENT] ?: true,
            subtitleStyle = subtitleStyle,
            trailerAutoplayMode = trailerMode,
            profiles = profilesList,
            profilesData = profilesMap,
            parentalPin = prefs[Keys.PARENTAL_PIN]?.takeIf { it.length == 4 } ?: "1234",
            parentalPinEnabled = prefs[Keys.PARENTAL_PIN_ENABLED] ?: true,
            dolbyVisionPolicy = dvPolicy,
            autoFrameRateMode = afrMode,
            nightModeEnabled = prefs[Keys.NIGHT_MODE_ENABLED] ?: false,
            updateSourceUrl = prefs[Keys.UPDATE_SOURCE_URL] ?: "thomasrft/velvet"
        )
    }

    override suspend fun current(): UserSettings = settingsFlow.first()

    override suspend fun saveSession(authKey: String, email: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTH_KEY] = authKey
            if (!email.isNullOrBlank()) {
                prefs[Keys.USER_EMAIL] = email
            }
        }
    }

    override suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.AUTH_KEY)
            prefs.remove(Keys.USER_EMAIL)
        }
    }

    override suspend fun setPreferredQuality(quality: PreferredQuality) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_QUALITY] = quality.name
        }
    }

    override suspend fun setPreferredLanguage(language: PreferredLanguage) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_LANGUAGE] = language.name
        }
    }

    override suspend fun setPreferredAudioMode(mode: PreferredAudioMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PREFERRED_AUDIO] = mode.name
        }
    }

    override suspend fun setAutoSubtitlesFrench(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_SUBS_FR] = enabled
        }
    }

    override suspend fun setHideUnavailableContent(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HIDE_UNAVAILABLE_CONTENT] = enabled
        }
    }

    override suspend fun setSubtitleStyle(style: SubtitleStyleConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SUBTITLE_STYLE_JSON] = StremioJson.instance.encodeToString(style)
        }
    }

    override suspend fun setTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TRAILER_AUTOPLAY_MODE] = mode.name
        }
    }

    override suspend fun updateProfileData(
        profile: UserProfile,
        transform: (ProfilePreferencesData) -> ProfilePreferencesData
    ) {
        context.dataStore.edit { prefs ->
            val snapshot = mapPreferences(prefs)
            val currentMap = snapshot.profilesData.toMutableMap()
            val existing = currentMap[profile.id] ?: snapshot.defaultProfileData(profile)
            currentMap[profile.id] = transform(existing)
            prefs[Keys.PROFILES_DATA_JSON] = StremioJson.instance.encodeToString(currentMap)
        }
    }

    override suspend fun saveProfiles(profiles: List<UserProfile>) {
        val safeList = profiles.ifEmpty { DefaultProfiles.ALL }
        context.dataStore.edit { prefs ->
            prefs[Keys.PROFILES_LIST_JSON] = StremioJson.instance.encodeToString(safeList)
        }
    }

    override suspend fun setParentalPin(pin: String) {
        val clean = pin.filter { it.isDigit() }.take(4)
        if (clean.length != 4) return
        context.dataStore.edit { prefs ->
            prefs[Keys.PARENTAL_PIN] = clean
        }
    }

    override suspend fun setParentalPinEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PARENTAL_PIN_ENABLED] = enabled
        }
    }

    override suspend fun setDolbyVisionPolicy(policy: DolbyVisionPolicy) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DOLBY_VISION_POLICY] = policy.name
        }
    }

    override suspend fun setAutoFrameRateMode(mode: AutoFrameRateMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_FRAME_RATE_MODE] = mode.name
        }
    }

    override suspend fun setNightModeEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.NIGHT_MODE_ENABLED] = enabled
        }
    }

    override suspend fun setUpdateSourceUrl(url: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.UPDATE_SOURCE_URL] = url.trim()
        }
    }
}
