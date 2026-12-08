package io.freeflix.tv

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.freeflix.tv.data.api.AppUpdateChecker
import io.freeflix.tv.data.api.PlatformAppUpdater
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.data.watchnext.WatchNextDeepLink
import io.freeflix.tv.data.watchnext.WatchNextPublisher
import io.freeflix.tv.ui.FreeFlixApp
import io.freeflix.tv.ui.FreeFlixStateHolder
import io.freeflix.tv.ui.screens.LocalEnterPictureInPicture
import io.freeflix.tv.ui.screens.LocalIsInPictureInPictureMode

class AndroidStateViewModel(
    repository: FreeFlixRepository,
    watchNextPublisher: WatchNextPublisher,
    updateChecker: AppUpdateChecker,
    appUpdater: PlatformAppUpdater
) : ViewModel() {
    val stateHolder = FreeFlixStateHolder(
        repository = repository,
        watchNextPublisher = watchNextPublisher,
        updateChecker = updateChecker,
        appUpdater = appUpdater
    )

    override fun onCleared() {
        stateHolder.dispose()
    }

    class Factory(
        private val repository: FreeFlixRepository,
        private val watchNextPublisher: WatchNextPublisher,
        private val updateChecker: AppUpdateChecker,
        private val appUpdater: PlatformAppUpdater
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AndroidStateViewModel(repository, watchNextPublisher, updateChecker, appUpdater) as T
        }
    }
}

class MainActivity : ComponentActivity() {

    private val appContainer by lazy { (application as FreeFlixApplication).container }

    private val holderViewModel: AndroidStateViewModel by viewModels {
        AndroidStateViewModel.Factory(
            repository = appContainer.repository,
            watchNextPublisher = appContainer.watchNextPublisher,
            updateChecker = appContainer.appUpdateChecker,
            appUpdater = appContainer.appUpdater
        )
    }

    private var isInPipMode by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0D090C"))
        )
        if (savedInstanceState == null) {
            handleWatchNextIntent(intent)
        }
        setContent {
            CompositionLocalProvider(
                LocalIsInPictureInPictureMode provides isInPipMode,
                LocalEnterPictureInPicture provides (if (supportsVelvetPip()) ::enterVelvetPipMode else null)
            ) {
                FreeFlixApp(
                    stateHolder = holderViewModel.stateHolder,
                    okHttpClient = appContainer.okHttpClient
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (supportsVelvetPip() && holderViewModel.stateHolder.uiState.value.activePlayback != null) {
            enterVelvetPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }

    private fun supportsVelvetPip(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private fun enterVelvetPipMode() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWatchNextIntent(intent)
    }

    private fun handleWatchNextIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val request = WatchNextDeepLink.parse(intent.dataString) ?: return
        holderViewModel.stateHolder.handleWatchNextLaunch(request)
    }
}
