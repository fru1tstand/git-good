package me.fru1t.gitgood.feature.datalab.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.datalab.charts.CustomChartBuilderRoute
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveRoute
import me.fru1t.gitgood.feature.datalab.overview.DataLabOverviewRoute
import me.fru1t.gitgood.feature.datalab.recovery.RecoveryWindowManagerRoute

fun NavGraphBuilder.dataLabNavGraph(navController: NavHostController) {
  composable<NavRoute.DataLabOverview> {
    DataLabOverviewRoute(
      onNavigate = { route -> navController.navigate(route) },
      onNavigateBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.MuscleDeepDive> {
    MuscleDeepDiveRoute(
      onNavigate = { route -> navController.navigate(route) },
      onNavigateBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.CustomChartBuilder> {
    CustomChartBuilderRoute(
      onNavigateBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.RecoveryWindowManager> {
    RecoveryWindowManagerRoute(
      onNavigateBack = { navController.popBackStack() },
    )
  }
}
