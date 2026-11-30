package me.fru1t.gitgood.feature.settings.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.settings.screen.SettingsRoute

fun NavGraphBuilder.settingsNavGraph(navController: NavHostController) {
  composable<NavRoute.Settings> {
    SettingsRoute(
      onNavigate = { route -> navController.navigate(route) },
      onRestartAtTodayHub = {
        val popped = navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
        if (!popped) {
          navController.navigate(NavRoute.TodayHub) {
            popUpTo(navController.graph.id) { inclusive = true }
          }
        }
      },
      onNavigateBack = { navController.popBackStack() },
    )
  }
}
