package me.fru1t.gitgood.feature.library.nav

import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.feature.library.editor.ExerciseEditorRoute
import me.fru1t.gitgood.feature.library.hub.LibraryRoute

fun NavGraphBuilder.libraryNavGraph(navController: NavHostController) {
  composable<NavRoute.Library> {
    val context = LocalContext.current
    LibraryRoute(
      onNavigateToActiveWorkout = {
        navController.navigate(NavRoute.ActiveWorkout) {
          popUpTo<NavRoute.TodayHub>()
        }
      },
      onNavigate = { route -> navController.navigate(route) },
      onNavigateBack = { navController.popBackStack() },
      onShowMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
    )
  }

  composable<NavRoute.ExerciseEditor> {
    val context = LocalContext.current
    ExerciseEditorRoute(
      onExerciseCreated = { exerciseId ->
        navController.previousBackStackEntry
          ?.savedStateHandle
          ?.set(NavResultKeys.RESULT_CREATED_EXERCISE_ID, exerciseId)
        navController.popBackStack()
      },
      onExerciseSaved = { _ -> navController.popBackStack() },
      onNavigate = { route -> navController.navigate(route) },
      onNavigateBack = { navController.popBackStack() },
      onShowMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
    )
  }
}
