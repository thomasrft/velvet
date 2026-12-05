package io.freeflix.tv

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.freeflix.tv.data.repository.FreeFlixRepository
import io.freeflix.tv.ui.FreeFlixApp
import io.freeflix.tv.ui.FreeFlixStateHolder

class AndroidStateViewModel(repository: FreeFlixRepository) : ViewModel() {
    val stateHolder = FreeFlixStateHolder(repository)

    override fun onCleared() {
        stateHolder.dispose()
    }

    class Factory(private val repository: FreeFlixRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AndroidStateViewModel(repository) as T
        }
    }
}

class MainActivity : ComponentActivity() {

    private val appContainer by lazy { (application as FreeFlixApplication).container }

    private val holderViewModel: AndroidStateViewModel by viewModels {
        AndroidStateViewModel.Factory(appContainer.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0D090C"))
        )
        setContent {
            FreeFlixApp(
                stateHolder = holderViewModel.stateHolder,
                okHttpClient = appContainer.okHttpClient
            )
        }
    }
}
