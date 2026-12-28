package me.fru1t.gitgood.feature.branches.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.branches.builder.BranchBuilderRoute
import me.fru1t.gitgood.feature.branches.builder.TemplateBuilderRoute
import me.fru1t.gitgood.feature.branches.hub.BranchesHubRoute
import me.fru1t.gitgood.feature.branches.planner.AiBranchArchitectRoute
import me.fru1t.gitgood.feature.branches.planner.SingleWorkoutPlannerRoute

fun NavGraphBuilder.branchesNavGraph(navController: NavHostController) {
  composable<NavRoute.BranchesHub> {
    BranchesHubRoute(
      onNavigate = { route ->
        when (route) {
          is NavRoute.ActiveWorkout -> navController.navigate(route) {
            popUpTo<NavRoute.TodayHub>()
          }
          else -> navController.navigate(route)
        }
      },
      onBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.ManualTemplateBuilder> {
    TemplateBuilderRoute(
      onNavigate = { route -> navController.navigate(route) },
      onTemplateSaved = { savedId ->
        navController.previousBackStackEntry?.savedStateHandle?.set(
          NavResultKeys.RESULT_SAVED_TEMPLATE_ID,
          savedId,
        )
        navController.popBackStack()
      },
      onBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.ManualBranchBuilder> {
    BranchBuilderRoute(
      onNavigate = { route -> navController.navigate(route) },
      onBranchSaved = { _, _ -> navController.popBackStack() },
      onBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.CompetingPlanner> {
    SingleWorkoutPlannerRoute(
      onNavigate = { route ->
        when (route) {
          is NavRoute.ActiveWorkout -> navController.navigate(route) {
            popUpTo<NavRoute.TodayHub>()
          }
          else -> navController.navigate(route)
        }
      },
      onTemplateSaved = { _ -> navController.popBackStack() },
      onBack = { navController.popBackStack() },
    )
  }

  composable<NavRoute.AiBranchArchitect> {
    AiBranchArchitectRoute(
      onNavigate = { route -> navController.navigate(route) },
      onBranchSavedAndActivated = { _ ->
        val popped = navController.popBackStack<NavRoute.BranchesHub>(inclusive = false)
        if (!popped) {
          navController.popBackStack()
        }
      },
      onBack = { navController.popBackStack() },
    )
  }
}
