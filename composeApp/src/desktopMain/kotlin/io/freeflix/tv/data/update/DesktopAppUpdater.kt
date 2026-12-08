package io.freeflix.tv.data.update

import io.freeflix.tv.data.api.AppUpdateInfo
import io.freeflix.tv.data.api.PlatformAppUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.net.URI

class DesktopAppUpdater : PlatformAppUpdater {
    override val currentVersionName: String = "1.1.0"
    override val currentVersionCode: Int = 2
    override val supportsInAppApkInstall: Boolean = false

    override suspend fun installUpdate(
        info: AppUpdateInfo,
        onProgress: (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = info.desktopDownloadUrl?.takeIf { it.isNotBlank() }
            ?: info.releasePageUrl?.takeIf { it.isNotBlank() }
            ?: info.apkDownloadUrl?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Aucun lien de téléchargement disponible."))

        runCatching {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI(url))
                "Page de téléchargement ouverte dans votre navigateur."
            } else {
                error("Ouverture de navigateur non supportée sur ce système.")
            }
        }
    }
}
