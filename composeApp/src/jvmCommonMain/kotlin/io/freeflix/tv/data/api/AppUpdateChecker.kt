package io.freeflix.tv.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Int? = null,
    val releaseNotes: String? = null,
    val apkDownloadUrl: String? = null,
    val apkSizeBytes: Long? = null,
    val desktopDownloadUrl: String? = null,
    val releasePageUrl: String? = null
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState
    data class Available(val info: AppUpdateInfo) : AppUpdateState
    data class Downloading(val info: AppUpdateInfo, val progressPercent: Int) : AppUpdateState
    data class ReadyToInstall(val info: AppUpdateInfo, val message: String) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

interface PlatformAppUpdater {
    val currentVersionName: String
    val currentVersionCode: Int
    val supportsInAppApkInstall: Boolean
    suspend fun installUpdate(info: AppUpdateInfo, onProgress: (Int) -> Unit): Result<String>
}

const val APP_VERSION_NAME = "1.3.0"
const val APP_VERSION_CODE = 6

object NoOpAppUpdater : PlatformAppUpdater {
    override val currentVersionName: String = APP_VERSION_NAME
    override val currentVersionCode: Int = APP_VERSION_CODE
    override val supportsInAppApkInstall: Boolean = false
    override suspend fun installUpdate(info: AppUpdateInfo, onProgress: (Int) -> Unit): Result<String> =
        Result.failure(UnsupportedOperationException("Mise à jour non supportée sur cette plateforme"))
}

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long? = null,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class CustomUpdateManifestDto(
    val versionName: String? = null,
    val version: String? = null,
    val versionCode: Int? = null,
    val apkUrl: String? = null,
    val apkSizeBytes: Long? = null,
    val desktopUrl: String? = null,
    val releasePageUrl: String? = null,
    val notes: String? = null
)

class AppUpdateChecker(
    private val httpClient: OkHttpClient,
    private val json: Json = StremioJson.instance
) {
    suspend fun checkForUpdate(
        source: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): Result<AppUpdateInfo?> {
        val endpoint = normalizeSourceToEndpoint(source)
            ?: return Result.failure(IllegalArgumentException("Source de mise à jour invalide."))

        return withContext(Dispatchers.IO) {
            val response = withTimeoutOrNull(12_000L) {
                suspendRunCatching {
                    val req = Request.Builder()
                        .url(endpoint)
                        .header("Accept", "application/vnd.github+json, application/json")
                        .header("User-Agent", "Velvet-Updater")
                        .get()
                        .build()
                    httpClient.executeCancellable(req).use { resp ->
                        if (!resp.isSuccessful) {
                            throw IOException("HTTP ${resp.code}")
                        }
                        resp.body?.string().orEmpty()
                    }
                }
            } ?: return@withContext Result.failure(IOException("Délai dépassé lors de la vérification."))

            response.mapCatching { body ->
                val info = parseUpdateResponse(body, json)
                    ?: throw IOException("Format de réponse de mise à jour non reconnu.")
                if (isNewerVersion(
                        remoteVersionName = info.versionName,
                        remoteVersionCode = info.versionCode,
                        currentVersionName = currentVersionName,
                        currentVersionCode = currentVersionCode
                    )
                ) {
                    info
                } else {
                    null
                }
            }
        }
    }

    companion object {
        private val ownerRepoRegex = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")
        private val githubWebRepoRegex = Regex(
            """^https?://github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/releases(?:/latest)?)?/?$""",
            RegexOption.IGNORE_CASE
        )

        fun normalizeSourceToEndpoint(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (ownerRepoRegex.matches(trimmed)) {
                return "https://api.github.com/repos/$trimmed/releases/latest"
            }
            githubWebRepoRegex.matchEntire(trimmed)?.let { match ->
                val owner = match.groupValues[1]
                val repo = match.groupValues[2].removeSuffix(".git")
                return "https://api.github.com/repos/$owner/$repo/releases/latest"
            }
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return trimmed
            }
            return null
        }

        fun isNewerVersion(
            remoteVersionName: String,
            remoteVersionCode: Int?,
            currentVersionName: String,
            currentVersionCode: Int
        ): Boolean {
            if (remoteVersionCode != null && currentVersionCode > 0) {
                if (remoteVersionCode > currentVersionCode) return true
                if (remoteVersionCode < currentVersionCode) return false
            }

            val remoteParts = parseSemverParts(remoteVersionName)
            val currentParts = parseSemverParts(currentVersionName)
            if (remoteParts.isEmpty() || currentParts.isEmpty()) return false

            val maxLen = maxOf(remoteParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (r > c) return true
                if (r < c) return false
            }
            return false
        }

        private fun parseSemverParts(raw: String): List<Int> {
            val cleaned = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
                .trim()
            if (cleaned.isEmpty()) return emptyList()
            return cleaned.split('.').mapNotNull { seg ->
                seg.takeWhile { it.isDigit() }.toIntOrNull()
            }
        }

        fun parseUpdateResponse(
            body: String,
            json: Json = StremioJson.instance,
            osName: String = System.getProperty("os.name").orEmpty()
        ): AppUpdateInfo? {
            if (body.isBlank()) return null

            val custom = runCatching { json.decodeFromString<CustomUpdateManifestDto>(body) }.getOrNull()
            val customVer = custom?.versionName?.takeIf { it.isNotBlank() }
                ?: custom?.version?.takeIf { it.isNotBlank() }
            if (custom != null && customVer != null) {
                return AppUpdateInfo(
                    versionName = customVer.removePrefix("v").removePrefix("V"),
                    versionCode = custom.versionCode,
                    releaseNotes = custom.notes?.takeIf { it.isNotBlank() },
                    apkDownloadUrl = custom.apkUrl?.takeIf { it.isNotBlank() },
                    apkSizeBytes = custom.apkSizeBytes,
                    desktopDownloadUrl = custom.desktopUrl?.takeIf { it.isNotBlank() },
                    releasePageUrl = custom.releasePageUrl?.takeIf { it.isNotBlank() }
                )
            }

            val gh = runCatching { json.decodeFromString<GitHubReleaseDto>(body) }.getOrNull()
            val ghTag = gh?.tagName?.takeIf { it.isNotBlank() }
                ?: gh?.name?.takeIf { it.isNotBlank() }
            if (gh != null && ghTag != null) {
                val apkAsset = gh.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
                }
                val lowerOs = osName.lowercase(Locale.ROOT)
                val preferredDesktopExts = when {
                    lowerOs.contains("mac") -> listOf(".dmg", ".pkg", ".zip")
                    lowerOs.contains("win") -> listOf(".msi", ".exe", ".zip")
                    else -> listOf(".deb", ".appimage", ".tar.gz")
                }
                val desktopAsset = preferredDesktopExts.firstNotNullOfOrNull { ext ->
                    gh.assets.firstOrNull {
                        it.name.endsWith(ext, ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
                    }
                }
                return AppUpdateInfo(
                    versionName = ghTag.removePrefix("v").removePrefix("V"),
                    versionCode = null,
                    releaseNotes = gh.body?.takeIf { it.isNotBlank() },
                    apkDownloadUrl = apkAsset?.browserDownloadUrl,
                    apkSizeBytes = apkAsset?.size,
                    desktopDownloadUrl = desktopAsset?.browserDownloadUrl,
                    releasePageUrl = gh.htmlUrl?.takeIf { it.isNotBlank() }
                )
            }

            return null
        }
    }
}
