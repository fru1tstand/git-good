package me.fru1t.gitgood.feature.character.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.feature.character.overlay.SubRegionOverlayRoute
import me.fru1t.gitgood.feature.character.rewind.QuarterlyRewindRoute
import me.fru1t.gitgood.feature.character.sheet.CharacterSheetRoute

fun NavGraphBuilder.characterNavGraph(navController: NavHostController) {
  composable<NavRoute.CharacterSheet> {
    CharacterSheetRoute(
      onNavigate = { route -> navController.navigate(route) },
      onNavigateBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.SubRegionOverlay> {
    SubRegionOverlayRoute(
      onClose = { callerView ->
        val popped = when (callerView) {
          SubRegionCallerView.TODAY_HUB ->
            navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
          SubRegionCallerView.CHARACTER_SHEET ->
            navController.popBackStack<NavRoute.CharacterSheet>(inclusive = false)
        }
        if (!popped) {
          navController.popBackStack()
        }
      },
      onNavigateToDeepDive = { deepDiveRoute ->
        navController.navigate(deepDiveRoute)
      },
    )
  }

  composable<NavRoute.QuarterlyRewind> {
    QuarterlyRewindRoute(
      onClose = { navController.popBackStack() },
    )
  }
}
