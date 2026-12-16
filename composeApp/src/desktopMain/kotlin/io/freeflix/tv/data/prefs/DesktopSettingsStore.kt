package io.freeflix.tv.data.prefs

import io.freeflix.tv.data.api.StremioJson
import io.freeflix.tv.data.model.DefaultProfiles
import io.freeflix.tv.data.model.ProfilePreferencesData
import io.freeflix.tv.data.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
private data class DesktopSettingsDto(
    val authKey: String? = null,
    val userEmail: String? = null,
    val preferredQuality: String = PreferredQuality.UHD_4K.name,
    val preferredLanguage: String = PreferredLanguage.FRENCH.name,
    val preferredAudioMode: String = PreferredAudioMode.VOSTFR.name,
    val autoSubtitlesFrench: Boolean = true,
    val hideUnavailableContent: Boolean = true,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val trailerAutoplayMode: String = TrailerAutoplayMode.WITH_SOUND.name,
    val profiles: List<UserProfile> = DefaultProfiles.ALL,
    val profilesData: Map<String, ProfilePreferencesData> = emptyMap(),
    val parentalPin: String = "1234",
    val parentalPinEnabled: Boolean = true,
    val dolbyVisionPolicy: String = DolbyVisionPolicy.AUTO.name,
    val autoFrameRateMode: String = AutoFrameRateMode.SEAMLESS.name,
    val nightModeEnabled: Boolean = false,
    val updateSourceUrl: String = "thomasrft/velvet"
) {
    fun toUserSettings(): UserSettings = UserSettings(
        authKey = authKey?.takeIf { it.isNotBlank() },
        userEmail = userEmail?.takeIf { it.isNotBlank() },
        preferredQuality = runCatching { PreferredQuality.valueOf(preferredQuality) }
            .getOrDefault(PreferredQuality.UHD_4K),
        preferredLanguage = runCatching { PreferredLanguage.valueOf(preferredLanguage) }
            .getOrDefault(PreferredLanguage.FRENCH),
        preferredAudioMode = runCatching { PreferredAudioMode.valueOf(preferredAudioMode) }
            .getOrDefault(PreferredAudioMode.VOSTFR),
        autoSubtitlesFrench = autoSubtitlesFrench,
        hideUnavailableContent = hideUnavailableContent,
        subtitleStyle = subtitleStyle,
        trailerAutoplayMode = runCatching { TrailerAutoplayMode.valueOf(trailerAutoplayMode) }
            .getOrDefault(TrailerAutoplayMode.WITH_SOUND),
        profiles = profiles.ifEmpty { DefaultProfiles.ALL },
        profilesData = profilesData,
        parentalPin = parentalPin.takeIf { it.length == 4 } ?: "1234",
        parentalPinEnabled = parentalPinEnabled,
        dolbyVisionPolicy = runCatching { DolbyVisionPolicy.valueOf(dolbyVisionPolicy) }
            .getOrDefault(DolbyVisionPolicy.AUTO),
        autoFrameRateMode = runCatching { AutoFrameRateMode.valueOf(autoFrameRateMode) }
            .getOrDefault(AutoFrameRateMode.SEAMLESS),
        nightModeEnabled = nightModeEnabled,
        updateSourceUrl = updateSourceUrl
    )
}

class DesktopSettingsStore(
    private val settingsFile: File = File(
        File(System.getProperty("user.home"), ".velvet"),
        "settings.json"
    )
) : SettingsStore {

    private val mutex = Mutex()
    private val _flow = MutableStateFlow(loadInitial())

    override val settingsFlow: Flow<UserSettings> = _flow.asStateFlow()

    override suspend fun current(): UserSettings = _flow.value

    override suspend fun saveSession(authKey: String, email: String?) {
        update { current ->
            current.copy(
                authKey = authKey,
                userEmail = email?.takeIf { it.isNotBlank() } ?: current.userEmail
            )
        }
    }

    override suspend fun clearSession() {
        update { current ->
            current.copy(authKey = null, userEmail = null)
        }
    }

    override suspend fun setPreferredQuality(quality: PreferredQuality) {
        update { it.copy(preferredQuality = quality) }
    }

    override suspend fun setPreferredLanguage(language: PreferredLanguage) {
        update { it.copy(preferredLanguage = language) }
    }

    override suspend fun setPreferredAudioMode(mode: PreferredAudioMode) {
        update { it.copy(preferredAudioMode = mode) }
    }

    override suspend fun setAutoSubtitlesFrench(enabled: Boolean) {
        update { it.copy(autoSubtitlesFrench = enabled) }
    }

    override suspend fun setHideUnavailableContent(enabled: Boolean) {
        update { it.copy(hideUnavailableContent = enabled) }
    }

    override suspend fun setSubtitleStyle(style: SubtitleStyleConfig) {
        update { it.copy(subtitleStyle = style) }
    }

    override suspend fun setTrailerAutoplayMode(mode: TrailerAutoplayMode) {
        update { it.copy(trailerAutoplayMode = mode) }
    }

    override suspend fun updateProfileData(
        profile: UserProfile,
        transform: (ProfilePreferencesData) -> ProfilePreferencesData
    ) {
        update { current ->
            val nextMap = current.profilesData.toMutableMap()
            val existing = nextMap[profile.id] ?: current.defaultProfileData(profile)
            nextMap[profile.id] = transform(existing)
            current.copy(profilesData = nextMap)
        }
    }

    override suspend fun saveProfiles(profiles: List<UserProfile>) {
        val safeList = profiles.ifEmpty { DefaultProfiles.ALL }
        update { it.copy(profiles = safeList) }
    }

    override suspend fun setParentalPin(pin: String) {
        val clean = pin.filter { it.isDigit() }.take(4)
        if (clean.length != 4) return
        update { it.copy(parentalPin = clean) }
    }

    override suspend fun setParentalPinEnabled(enabled: Boolean) {
        update { it.copy(parentalPinEnabled = enabled) }
    }

    override suspend fun setDolbyVisionPolicy(policy: DolbyVisionPolicy) {
        update { it.copy(dolbyVisionPolicy = policy) }
    }

    override suspend fun setAutoFrameRateMode(mode: AutoFrameRateMode) {
        update { it.copy(autoFrameRateMode = mode) }
    }

    override suspend fun setNightModeEnabled(enabled: Boolean) {
        update { it.copy(nightModeEnabled = enabled) }
    }

    override suspend fun setUpdateSourceUrl(url: String) {
        update { it.copy(updateSourceUrl = url.trim()) }
    }

    private suspend fun update(transform: (UserSettings) -> UserSettings) {
        mutex.withLock {
            val next = transform(_flow.value)
            _flow.value = next
            withContext(Dispatchers.IO) {
                runCatching {
                    settingsFile.parentFile?.mkdirs()
                    val dto = DesktopSettingsDto(
                        authKey = next.authKey,
                        userEmail = next.userEmail,
                        preferredQuality = next.preferredQuality.name,
                        preferredLanguage = next.preferredLanguage.name,
                        preferredAudioMode = next.preferredAudioMode.name,
                        autoSubtitlesFrench = next.autoSubtitlesFrench,
                        hideUnavailableContent = next.hideUnavailableContent,
                        subtitleStyle = next.subtitleStyle,
                        trailerAutoplayMode = next.trailerAutoplayMode.name,
                        profiles = next.profiles,
                        profilesData = next.profilesData,
                        parentalPin = next.parentalPin,
                        parentalPinEnabled = next.parentalPinEnabled,
                        dolbyVisionPolicy = next.dolbyVisionPolicy.name,
                        autoFrameRateMode = next.autoFrameRateMode.name,
                        nightModeEnabled = next.nightModeEnabled,
                        updateSourceUrl = next.updateSourceUrl
                    )
                    val payload = StremioJson.instance.encodeToString(dto)
                    val tmpFile = File(settingsFile.parentFile, "${settingsFile.name}.tmp")
                    tmpFile.writeText(payload)
                    try {
                        Files.move(
                            tmpFile.toPath(),
                            settingsFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE
                        )
                    } catch (_: Exception) {
                        Files.move(
                            tmpFile.toPath(),
                            settingsFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING
                        )
                    }
                }
            }
        }
    }

    private fun loadInitial(): UserSettings {
        val legacyFile = File(File(System.getProperty("user.home"), ".freeflix"), "settings.json")
        val source = when {
            settingsFile.exists() -> settingsFile
            legacyFile.exists() -> legacyFile
            else -> return UserSettings()
        }
        return runCatching {
            StremioJson.instance.decodeFromString<DesktopSettingsDto>(source.readText())
                .toUserSettings()
        }.getOrDefault(UserSettings())
    }
}
