package io.freeflix.tv

import android.app.Application
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecList
import android.os.Build
import android.view.Display
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.size.Precision
import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.AppUpdateChecker
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.SkipSegmentClient
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.prefs.AndroidSettingsStore
import io.freeflix.tv.data.prefs.StreamAvailabilityCache
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.data.update.AndroidAppUpdater
import io.freeflix.tv.data.watchnext.AndroidWatchNextPublisher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.TimeUnit

class AppContainer(application: Application) {
    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val settingsStore = AndroidSettingsStore(application.applicationContext)
    val stremioApiClient = StremioApiClient(okHttpClient)
    val addonClient = AddonClient(okHttpClient)
    val castEnricher = CastEnricher(okHttpClient)
    val skipSegmentClient = SkipSegmentClient(okHttpClient)
    val appUpdateChecker = AppUpdateChecker(okHttpClient)
    val appUpdater = AndroidAppUpdater(application.applicationContext, okHttpClient)
    val watchNextPublisher = AndroidWatchNextPublisher(application.applicationContext)
    val availabilityCache = StreamAvailabilityCache(
        cacheFile = resolvePersistentAvailabilityCacheFile(application)
    )
    val repository = FreeFlixRepository(
        preferences = settingsStore,
        stremioApi = stremioApiClient,
        addonClient = addonClient,
        castEnricher = castEnricher,
        availabilityCache = availabilityCache,
        skipSegmentClient = skipSegmentClient,
        deviceSupportsDolbyVision = detectDeviceDolbyVisionSupport(application.applicationContext)
    )
}

private fun resolvePersistentAvailabilityCacheFile(application: Application): File {
    val persistentFile = File(application.filesDir, "stream_availability_cache.json")
    val legacyCacheFile = File(application.cacheDir, "stream_availability_cache.json")
    runCatching {
        if (!persistentFile.exists() && legacyCacheFile.exists()) {
            persistentFile.parentFile?.mkdirs()
            if (!legacyCacheFile.renameTo(persistentFile)) {
                legacyCacheFile.copyTo(persistentFile, overwrite = false)
                legacyCacheFile.delete()
            }
        }
    }
    return persistentFile
}

@Suppress("DEPRECATION")
private fun detectDeviceDolbyVisionSupport(context: Context): Boolean {
    return runCatching {
        val hasDvCodec = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { it.equals("video/dolby-vision", ignoreCase = true) }
        }
        if (!hasDvCodec) return@runCatching false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return@runCatching false

        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            ?: return@runCatching false
        val display = displayManager.getDisplay(Display.DEFAULT_DISPLAY) ?: return@runCatching false
        val supportedTypes = display.hdrCapabilities?.supportedHdrTypes ?: return@runCatching false
        supportedTypes.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION)
    }.getOrDefault(false)
}

class FreeFlixApplication : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { container.okHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.28)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache").toOkioPath())
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .precision(Precision.INEXACT)
            .crossfade(180)
            .build()
    }
}
