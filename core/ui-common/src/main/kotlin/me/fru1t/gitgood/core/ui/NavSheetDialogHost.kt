package me.fru1t.gitgood.core.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/** Debug-only design review modifier propagated into Compose Dialog windows by `:app`. */
val LocalDesignReviewDialogModifier = staticCompositionLocalOf<Modifier> { Modifier }

/**
 * Full-bleed edge-to-edge [DialogProperties] for Navigation Compose `dialog<NavRoute.*>`
 * bottom sheets hosted via [ModalScrimScaffold]. Uses `dismissOnBackPress = false` so
 * Compose Dialog's raw `onDismissRequest` never bypasses exit animation or result cleanup
 * (e.g. releasing `TodayHubViewModel.heldBodyweightXpBaseline`); child `BackHandler`s placed
 * outside `StateHost` intercept Back via `ComponentDialog`'s dispatcher instead.
 */
val NavSheetDialogProperties: DialogProperties = DialogProperties(
  dismissOnBackPress = false,
  dismissOnClickOutside = false,
  usePlatformDefaultWidth = false,
  decorFitsSystemWindows = false,
)

/**
 * Configures a Navigation Compose `dialog<...>` window so [ModalScrimScaffold] owns the full
 * edge-to-edge dimming scrim with zero duplicate Android `FLAG_DIM_BEHIND` flash and preserves
 * debug `testTagsAsResourceId` / `gg_route:*` semantics inside the separate dialog window.
 */
@Composable
fun NavSheetDialogHost(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val view = LocalView.current
  val dialogWindow = (view.parent as? DialogWindowProvider)?.window

  DisposableEffect(view, dialogWindow) {
    dialogWindow?.let { window ->
      window.setDimAmount(0f)
      window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
      window.setBackgroundDrawableResource(android.R.color.transparent)
      window.setLayout(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
      )
      WindowCompat.setDecorFitsSystemWindows(window, false)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
      }
      WindowCompat.getInsetsController(window, view).apply {
        isAppearanceLightStatusBars = false
        isAppearanceLightNavigationBars = false
      }
    }
    onDispose {}
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .then(LocalDesignReviewDialogModifier.current),
  ) {
    content()
  }
}
