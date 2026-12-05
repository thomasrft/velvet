package io.freeflix.tv

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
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
import io.freeflix.tv.data.api.CastEnricher
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.prefs.DesktopSettingsStore
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.ui.FreeFlixApp
import io.freeflix.tv.ui.FreeFlixStateHolder
import okhttp3.OkHttpClient
import org.jetbrains.skia.Image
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
        val repository = FreeFlixRepository(
            preferences = settingsStore,
            stremioApi = StremioApiClient(okHttpClient),
            addonClient = AddonClient(okHttpClient),
            castEnricher = CastEnricher(okHttpClient)
        )
        FreeFlixStateHolder(repository)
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

    Window(
        onCloseRequest = ::exitApplication,
        title = "Velvet",
        icon = windowIcon,
        state = rememberWindowState(width = 1280.dp, height = 800.dp)
    ) {
        FreeFlixApp(
            stateHolder = stateHolder,
            okHttpClient = okHttpClient
        )
    }
}
