package io.freeflix.tv.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import io.freeflix.tv.data.api.APP_VERSION_CODE
import io.freeflix.tv.data.api.APP_VERSION_NAME
import io.freeflix.tv.data.api.AppUpdateInfo
import io.freeflix.tv.data.api.PlatformAppUpdater
import io.freeflix.tv.data.api.suspendRunCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

class AndroidAppUpdater(
    private val context: Context,
    private val httpClient: OkHttpClient
) : PlatformAppUpdater {

    private val pkgInfo by lazy {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
    }

    override val currentVersionName: String
        get() = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: APP_VERSION_NAME

    override val currentVersionCode: Int
        get() = pkgInfo?.let { PackageInfoCompat.getLongVersionCode(it).toInt() } ?: APP_VERSION_CODE

    override val supportsInAppApkInstall: Boolean = true

    override suspend fun installUpdate(
        info: AppUpdateInfo,
        onProgress: (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val apkUrl = info.apkDownloadUrl?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.failure(IllegalStateException("Aucun fichier APK trouvé dans cette version."))

        suspendRunCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeVer = info.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(updatesDir, "velvet-$safeVer.apk")
            val tempFile = File(updatesDir, "velvet-$safeVer.apk.tmp")

            updatesDir.listFiles()?.forEach { file ->
                if (file != targetFile && file != tempFile) {
                    file.delete()
                }
            }

            val expectedSize = info.apkSizeBytes
            val alreadyCached = targetFile.exists() &&
                targetFile.length() > 100_000L &&
                (expectedSize == null || expectedSize <= 0L || targetFile.length() == expectedSize)

            if (!alreadyCached) {
                tempFile.delete()
                val req = Request.Builder()
                    .url(apkUrl)
                    .header("User-Agent", "Velvet-Updater")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("Téléchargement APK impossible (HTTP ${resp.code})")
                    }
                    val body = resp.body ?: throw IOException("Réponse vide lors du téléchargement APK")
                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: expectedSize ?: -1L
                    var downloaded = 0L
                    var lastPct = -1

                    body.byteStream().use { input ->
                        tempFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        withContext(Dispatchers.Main) {
                                            onProgress(pct)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!tempFile.exists() || tempFile.length() < 100_000L) {
                    tempFile.delete()
                    throw IOException("Le fichier APK téléchargé est invalide.")
                }
                targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
            }

            withContext(Dispatchers.Main) {
                onProgress(100)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !context.packageManager.canRequestPackageInstalls()
                ) {
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(permIntent)
                    return@withContext "Autorisez « Sources inconnues » pour Velvet puis appuyez de nouveau sur Installer."
                }

                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                "Installateur Android ouvert pour Velvet ${info.versionName}."
            }
        }
    }
}
