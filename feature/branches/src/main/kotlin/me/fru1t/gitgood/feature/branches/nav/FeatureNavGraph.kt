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

  composable<NavRoute.ManualTemplateBuilder> { backStackEntry ->
    val handle = backStackEntry.savedStateHandle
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
      selectedExerciseIdFlow = handle.getStateFlow<String?>(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, null),
      onConsumeSelectedExerciseId = { handle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = null },
      selectedMuscleSlotFlow = handle.getStateFlow<String?>(NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT, null),
      onConsumeSelectedMuscleSlot = { handle[NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT] = null },
      selectedFamilySlotFlow = handle.getStateFlow<String?>(NavResultKeys.RESULT_SELECTED_FAMILY_SLOT, null),
      onConsumeSelectedFamilySlot = { handle[NavResultKeys.RESULT_SELECTED_FAMILY_SLOT] = null },
    )
  }

  composable<NavRoute.ManualBranchBuilder> { backStackEntry ->
    val handle = backStackEntry.savedStateHandle
    BranchBuilderRoute(
      onNavigate = { route -> navController.navigate(route) },
      onBranchSaved = { _, _ -> navController.popBackStack() },
      onBack = { navController.popBackStack() },
      savedTemplateIdFlow = handle.getStateFlow<String?>(NavResultKeys.RESULT_SAVED_TEMPLATE_ID, null),
      onConsumeSavedTemplateId = { handle[NavResultKeys.RESULT_SAVED_TEMPLATE_ID] = null },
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
