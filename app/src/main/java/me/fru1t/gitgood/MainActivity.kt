package me.fru1t.gitgood

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.nav.AppNavHost

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

  @Inject lateinit var runLazyCatchUpUseCase: RunLazyCatchUpUseCase
  @Inject lateinit var dispatchers: DispatcherProvider

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        withContext(dispatchers.io) {
          runLazyCatchUpUseCase.runIfNeeded()
        }
      }
    }

    setContent {
      MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
          AppNavHost(
            modifier = Modifier
              .fillMaxSize()
              .safeDrawingPadding(),
          )
        }
      }
    }
  }
}
