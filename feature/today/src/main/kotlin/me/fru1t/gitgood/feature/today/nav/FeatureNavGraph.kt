package me.fru1t.gitgood.feature.today.nav

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.NavSheetDialogHost
import me.fru1t.gitgood.core.ui.NavSheetDialogProperties
import me.fru1t.gitgood.feature.today.bodyweight.QuickBodyweightRoute
import me.fru1t.gitgood.feature.today.bodyweight.QuickBodyweightViewModel
import me.fru1t.gitgood.feature.today.hub.TodayHubRoute
import me.fru1t.gitgood.feature.today.hub.TodayHubViewModel
import me.fru1t.gitgood.feature.today.picker.TemplatePickerRoute
import me.fru1t.gitgood.feature.today.stale.StaleDraftRoute

fun NavGraphBuilder.todayNavGraph(
  navController: NavHostController,
  todayHubViewModelProvider: (@Composable (NavBackStackEntry) -> TodayHubViewModel)? = null,
  quickBodyweightViewModelProvider: (@Composable (NavBackStackEntry) -> QuickBodyweightViewModel)? = null,
) {
  composable<NavRoute.TodayHub> { backStackEntry ->
    val returnedXp by backStackEntry.savedStateHandle
      .getStateFlow<Int?>(NavResultKeys.RESULT_BODYWEIGHT_CHECKIN_XP, null)
      .collectAsStateWithLifecycle()
    TodayHubRoute(
      onNavigate = { route -> navController.navigate(route) },
      returnedBodyweightCheckinXp = returnedXp,
      onConsumeBodyweightCheckinXp = {
        backStackEntry.savedStateHandle[NavResultKeys.RESULT_BODYWEIGHT_CHECKIN_XP] = null
      },
      viewModel = todayHubViewModelProvider?.invoke(backStackEntry) ?: hiltViewModel(),
    )
  }

  composable<NavRoute.StaleDraftModal> {
    StaleDraftRoute(
      onNavigateToDebrief = { debriefRoute ->
        navController.navigate(debriefRoute) {
          popUpTo<NavRoute.TodayHub>()
        }
      },
      onNavigateToActiveWorkout = {
        navController.navigate(NavRoute.ActiveWorkout) {
          popUpTo<NavRoute.TodayHub>()
        }
      },
      onDismissToTodayHub = { navController.popBackStack() },
    )
  }

  composable<NavRoute.TemplatePicker> {
    TemplatePickerRoute(
      onNavigateToActiveWorkout = {
        navController.navigate(NavRoute.ActiveWorkout) {
          popUpTo<NavRoute.TodayHub>()
        }
      },
      onNavigate = { route -> navController.navigate(route) },
      onNavigateBack = { navController.popBackStack() },
    )
  }

  dialog<NavRoute.QuickBodyweightModal>(
    dialogProperties = NavSheetDialogProperties,
  ) { backStackEntry ->
    NavSheetDialogHost {
      val context = LocalContext.current
      QuickBodyweightRoute(
        onBodyweightSaved = { _, awardedCheckinXp ->
          navController.previousBackStackEntry
            ?.savedStateHandle
            ?.apply {
              set(NavResultKeys.RESULT_BODYWEIGHT_SAVED, true)
              set(NavResultKeys.RESULT_BODYWEIGHT_CHECKIN_XP, awardedCheckinXp)
            }
          navController.popBackStack()
        },
        onDismiss = {
          navController.previousBackStackEntry
            ?.savedStateHandle
            ?.set(NavResultKeys.RESULT_BODYWEIGHT_CHECKIN_XP, 0)
          navController.popBackStack()
        },
        onShowToast = { msg ->
          Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        },
        viewModel = quickBodyweightViewModelProvider?.invoke(backStackEntry) ?: hiltViewModel(),
      )
    }
  }
}
