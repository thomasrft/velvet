package io.freeflix.tv

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.size.Precision
import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.AppUpdateChecker
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.SkipSegmentClient
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.prefs.DesktopSettingsStore
import io.freeflix.tv.data.prefs.StreamAvailabilityCache
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.data.update.DesktopAppUpdater
import io.freeflix.tv.ui.BackPressDispatcher
import io.freeflix.tv.ui.FreeFlixApp
import io.freeflix.tv.ui.FreeFlixStateHolder
import io.freeflix.tv.ui.LocalDesktopBackDispatcher
import okhttp3.OkHttpClient
import org.jetbrains.skia.Image
import java.io.File
import java.util.concurrent.TimeUnit

fun main() = application {
    val okHttpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    remember(okHttpClient) {
        SingletonImageLoader.setSafe { ctx ->
            ImageLoader.Builder(ctx)
                .components {
                    add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
                }
                .precision(Precision.INEXACT)
                .crossfade(180)
                .build()
        }
        true
    }

    val stateHolder = remember {
        val settingsStore = DesktopSettingsStore()
        val availabilityCache = StreamAvailabilityCache(
            cacheFile = File(File(System.getProperty("user.home"), ".velvet"), "stream_availability_cache.json")
        )
        val repository = FreeFlixRepository(
            preferences = settingsStore,
            stremioApi = StremioApiClient(okHttpClient),
            addonClient = AddonClient(okHttpClient),
            castEnricher = CastEnricher(okHttpClient),
            availabilityCache = availabilityCache,
            skipSegmentClient = SkipSegmentClient(okHttpClient),
            deviceSupportsDolbyVision = true
        )
        FreeFlixStateHolder(
            repository = repository,
            updateChecker = AppUpdateChecker(okHttpClient),
            appUpdater = DesktopAppUpdater()
        )
    }

    val windowIcon = remember {
        runCatching {
            val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
                ?: ClassLoader.getSystemResourceAsStream("icon.png")
            stream?.use { bytes ->
                BitmapPainter(Image.makeFromEncoded(bytes.readBytes()).toComposeImageBitmap())
            }
        }.getOrNull()
    }

    DisposableEffect(Unit) {
        onDispose { stateHolder.dispose() }
    }

    val backDispatcher = remember { BackPressDispatcher() }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Velvet",
        icon = windowIcon,
        state = rememberWindowState(width = 1280.dp, height = 800.dp),
        onPreviewKeyEvent = { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown &&
                (keyEvent.key == Key.Escape || keyEvent.key == Key.Back)
            ) {
                backDispatcher.dispatch()
            } else {
                false
            }
        }
    ) {
        CompositionLocalProvider(LocalDesktopBackDispatcher provides backDispatcher) {
            FreeFlixApp(
                stateHolder = stateHolder,
                okHttpClient = okHttpClient
            )
        }
    }
}
