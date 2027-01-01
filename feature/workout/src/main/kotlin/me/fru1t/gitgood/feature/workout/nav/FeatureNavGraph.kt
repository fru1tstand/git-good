package me.fru1t.gitgood.feature.workout.nav

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.NavSheetDialogHost
import me.fru1t.gitgood.core.ui.NavSheetDialogProperties
import me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutScreen
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimRoute
import me.fru1t.gitgood.feature.workout.selector.ExerciseSelectorRoute
import me.fru1t.gitgood.feature.workout.station.StationPresetRoute
import me.fru1t.gitgood.feature.workout.swap.SmartSwapRoute

fun NavGraphBuilder.workoutNavGraph(navController: NavHostController) {
  composable<NavRoute.ActiveWorkout> { backStackEntry ->
    val context = LocalContext.current
    var activeScrimDraftExerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    var scrollToEffortNonce by rememberSaveable { mutableIntStateOf(0) }

    val selectedExerciseFlow = backStackEntry.savedStateHandle
      .getStateFlow<String?>(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, null)
    val bodyweightSavedFlow = backStackEntry.savedStateHandle
      .getStateFlow<Boolean?>(NavResultKeys.RESULT_BODYWEIGHT_SAVED, null)

    Box(modifier = Modifier.fillMaxSize()) {
      ActiveWorkoutScreen(
        onNavigate = { route ->
          when (route) {
            is NavRoute.TodayHub -> {
              navController.popBackStack<NavRoute.TodayHub>(inclusive = false)
            }
            is NavRoute.Debrief -> {
              navController.navigate(route) {
                popUpTo<NavRoute.TodayHub>()
              }
            }
            else -> navController.navigate(route)
          }
        },
        onOpenExerciseScrim = { draftExerciseId ->
          activeScrimDraftExerciseId = draftExerciseId
        },
        scrollToEffortNonce = scrollToEffortNonce,
        selectedExerciseIdFlow = selectedExerciseFlow,
        onConsumeSelectedExerciseId = {
          backStackEntry.savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = null
        },
        bodyweightSavedFlow = bodyweightSavedFlow,
        onConsumeBodyweightSaved = {
          backStackEntry.savedStateHandle[NavResultKeys.RESULT_BODYWEIGHT_SAVED] = null
        },
      )

      val scrimTargetId = activeScrimDraftExerciseId
      if (scrimTargetId != null) {
        ExerciseScrimRoute(
          draftExerciseId = scrimTargetId,
          onDismiss = { activeScrimDraftExerciseId = null },
          onGoToSessionEffort = {
            activeScrimDraftExerciseId = null
            scrollToEffortNonce++
          },
          onOpenStationPresetSheet = { mode, draftExerciseId ->
            navController.navigate(NavRoute.StationPresetSheet(mode = mode, draftExerciseId = draftExerciseId))
          },
          onOpenExerciseEditor = { exerciseId, isMidWorkout ->
            navController.navigate(NavRoute.ExerciseEditor(exerciseId = exerciseId, isMidWorkout = isMidWorkout))
          },
          onOpenBodyweightModal = { callerContext ->
            navController.navigate(NavRoute.QuickBodyweightModal(callerContext = callerContext))
          },
          onOpenSmartSwap = { draftSetId, sameFamilyOnly ->
            activeScrimDraftExerciseId = null
            navController.navigate(
              NavRoute.SmartSwap(
                draftSetId = draftSetId,
                defaultSameFamilyOnly = sameFamilyOnly,
              ),
            )
          },
          onShowToast = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
        )
      }
    }
  }

  dialog<NavRoute.StationPresetSheet>(
    dialogProperties = NavSheetDialogProperties,
  ) {
    NavSheetDialogHost {
      val context = LocalContext.current
      StationPresetRoute(
        onCompletedWithSnapshot = { resultKey, snapshotJson, _ ->
          navController.previousBackStackEntry
            ?.savedStateHandle
            ?.set(resultKey, snapshotJson)
          navController.popBackStack()
        },
        onDismiss = { navController.popBackStack() },
        onShowMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
      )
    }
  }

  composable<NavRoute.ExerciseSelector> { backStackEntry ->
    val createdExerciseFlow = backStackEntry.savedStateHandle
      .getStateFlow<String?>(NavResultKeys.RESULT_CREATED_EXERCISE_ID, null)
    ExerciseSelectorRoute(
      onAddedToActiveWorkout = { _, _ -> navController.popBackStack() },
      onSelectExerciseId = { exerciseId ->
        navController.previousBackStackEntry
          ?.savedStateHandle
          ?.set(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, exerciseId)
        navController.popBackStack()
      },
      onSelectMuscleSlotJson = { slotJson ->
        navController.previousBackStackEntry
          ?.savedStateHandle
          ?.set(NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT, slotJson)
        navController.popBackStack()
      },
      onSelectFamilySlotId = { familyId ->
        navController.previousBackStackEntry
          ?.savedStateHandle
          ?.set(NavResultKeys.RESULT_SELECTED_FAMILY_SLOT, familyId)
        navController.popBackStack()
      },
      onNavigateToExerciseEditor = { editorRoute -> navController.navigate(editorRoute) },
      onDismiss = { navController.popBackStack() },
      createdExerciseIdFlow = createdExerciseFlow,
      onConsumeCreatedExerciseId = {
        backStackEntry.savedStateHandle[NavResultKeys.RESULT_CREATED_EXERCISE_ID] = null
      },
    )
  }

  composable<NavRoute.SmartSwap> {
    SmartSwapRoute(
      onSwapCompleted = { navController.popBackStack() },
      onNavigateToExerciseEditor = { editorRoute -> navController.navigate(editorRoute) },
      onDismiss = { navController.popBackStack() },
    )
  }
}
