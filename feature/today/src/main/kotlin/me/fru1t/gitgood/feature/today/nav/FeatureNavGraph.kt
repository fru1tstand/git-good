package me.fru1t.gitgood.feature.today.nav

import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.today.bodyweight.QuickBodyweightRoute
import me.fru1t.gitgood.feature.today.hub.TodayHubRoute
import me.fru1t.gitgood.feature.today.picker.TemplatePickerRoute
import me.fru1t.gitgood.feature.today.stale.StaleDraftRoute

fun NavGraphBuilder.todayNavGraph(navController: NavHostController) {
  composable<NavRoute.TodayHub> {
    TodayHubRoute(
      onNavigate = { route -> navController.navigate(route) },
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

  composable<NavRoute.QuickBodyweightModal> {
    val context = LocalContext.current
    QuickBodyweightRoute(
      onBodyweightSaved = {
        navController.previousBackStackEntry
          ?.savedStateHandle
          ?.set(NavResultKeys.RESULT_BODYWEIGHT_SAVED, true)
        navController.popBackStack()
      },
      onDismiss = { navController.popBackStack() },
      onShowToast = { msg ->
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
      },
    )
  }
}
