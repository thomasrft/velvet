package io.freeflix.tv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.size.Precision
import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.prefs.AndroidSettingsStore
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.data.watchnext.AndroidWatchNextPublisher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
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
    val watchNextPublisher = AndroidWatchNextPublisher(application.applicationContext)
    val repository = FreeFlixRepository(
        preferences = settingsStore,
        stremioApi = stremioApiClient,
        addonClient = addonClient,
        castEnricher = castEnricher
    )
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
