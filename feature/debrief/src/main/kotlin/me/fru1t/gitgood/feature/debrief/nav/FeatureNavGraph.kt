package me.fru1t.gitgood.feature.debrief.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.debrief.screen.DebriefRoute

fun NavGraphBuilder.debriefNavGraph(navController: NavHostController) {
  composable<NavRoute.Debrief> {
    DebriefRoute(
      onNavigateToTodayHub = {
        val popped = navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
        if (!popped) {
          navController.navigate(NavRoute.TodayHub) {
            popUpTo(navController.graph.id) { inclusive = true }
          }
        }
      },
      onNavigateToCommitDetail = { detailRoute ->
        navController.navigate(detailRoute)
      },
      onNavigateToMuscleDeepDive = { deepDiveRoute ->
        navController.navigate(deepDiveRoute)
      },
    )
  }
}
