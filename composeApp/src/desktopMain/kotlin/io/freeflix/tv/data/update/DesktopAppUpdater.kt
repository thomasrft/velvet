package io.freeflix.tv.data.update

import io.freeflix.tv.data.api.APP_VERSION_CODE
import io.freeflix.tv.data.api.APP_VERSION_NAME
import io.freeflix.tv.data.api.AppUpdateInfo
import io.freeflix.tv.data.api.PlatformAppUpdater
import io.freeflix.tv.data.api.isHttpOrHttpsUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.net.URI

class DesktopAppUpdater : PlatformAppUpdater {
    override val currentVersionName: String = APP_VERSION_NAME
    override val currentVersionCode: Int = APP_VERSION_CODE
    override val supportsInAppApkInstall: Boolean = false

    override suspend fun installUpdate(
        info: AppUpdateInfo,
        onProgress: (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = info.desktopDownloadUrl?.takeIf { isHttpOrHttpsUrl(it) }
            ?: info.releasePageUrl?.takeIf { isHttpOrHttpsUrl(it) }
            ?: info.apkDownloadUrl?.takeIf { isHttpOrHttpsUrl(it) }
            ?: return@withContext Result.failure(IllegalStateException("Aucun lien de téléchargement valide disponible."))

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
