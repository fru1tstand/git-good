package me.fru1t.gitgood.feature.history.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.history.detail.CommitDetailRoute
import me.fru1t.gitgood.feature.history.feed.WorkoutHistoryRoute
import me.fru1t.gitgood.feature.history.importwizard.FitNotesImportWizardRoute
import me.fru1t.gitgood.feature.history.retro.RetroactiveLoggerRoute

fun NavGraphBuilder.historyNavGraph(navController: NavHostController) {
  composable<NavRoute.WorkoutHistory> {
    WorkoutHistoryRoute(
      onNavigate = { route -> navController.navigate(route) },
      onCommitPicked = { commitId ->
        navController.previousBackStackEntry
          ?.savedStateHandle
          ?.set(NavResultKeys.RESULT_PICKED_COMMIT_ID, commitId)
        navController.popBackStack()
      },
      onNavigateBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.CommitDetail> {
    CommitDetailRoute(
      onNavigate = { route ->
        when (route) {
          is NavRoute.ActiveWorkout -> navController.navigate(route) {
            popUpTo<NavRoute.TodayHub>()
          }
          else -> navController.navigate(route)
        }
      },
      onNavigateBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.RetroactiveLogger> {
    RetroactiveLoggerRoute(
      onNavigate = { route ->
        when (route) {
          is NavRoute.CommitDetail, is NavRoute.Debrief -> {
            navController.navigate(route) {
              popUpTo<NavRoute.RetroactiveLogger> { inclusive = true }
            }
          }
          else -> navController.navigate(route)
        }
      },
      onNavigateBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.FitNotesImportWizard> {
    FitNotesImportWizardRoute(
      onNavigate = { route ->
        when (route) {
          is NavRoute.WorkoutHistory -> {
            navController.navigate(route) {
              popUpTo<NavRoute.FitNotesImportWizard> { inclusive = true }
            }
          }
          else -> navController.navigate(route)
        }
      },
      onNavigateBack = { navController.popBackStack() },
    )
  }
}
