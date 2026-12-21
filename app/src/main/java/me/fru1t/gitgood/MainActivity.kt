package me.fru1t.gitgood

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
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
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.debug.DebugLaunchHook
import me.fru1t.gitgood.nav.AppNavHost

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

  @Inject lateinit var runLazyCatchUpUseCase: RunLazyCatchUpUseCase
  @Inject lateinit var dispatchers: DispatcherProvider

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    super.onCreate(savedInstanceState)
    DebugLaunchHook.handleIntent(this, intent)

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        withContext(dispatchers.io) {
          if (DebugLaunchHook.shouldRunAutoCatchUp()) {
            runLazyCatchUpUseCase.runIfNeeded()
          }
        }
      }
    }

    setContent {
      GitGoodTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = GitGoodTheme.colors.canvas,
        ) {
          AppNavHost(
            modifier = Modifier
              .fillMaxSize()
              .safeDrawingPadding(),
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    DebugLaunchHook.handleIntent(this, intent)
  }
}
