package me.fru1t.gitgood.debug

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController

/** Release no-op counterpart of the debug launch extras handler and overlay hook. */
internal object DebugLaunchHook {
  fun handleIntent(activity: ComponentActivity, intent: Intent?) = Unit

  fun shouldRunAutoCatchUp(): Boolean = true

  @Composable
  fun ObserveNavigation(navController: NavHostController) = Unit

  @Composable
  fun Overlay(
    navController: NavHostController,
    modifier: Modifier = Modifier,
  ) = Unit
}
