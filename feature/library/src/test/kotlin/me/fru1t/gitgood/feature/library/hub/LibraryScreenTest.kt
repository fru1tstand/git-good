package me.fru1t.gitgood.feature.library.hub

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.WorkoutSummaryCardData
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.library.list.ExerciseLibraryUiEvent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LibraryScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun holoDeckTabs_switchBetweenRotationsWorkoutsAndExercises() {
    val hubEvents = mutableListOf<LibraryHubUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        LibraryScreenContent(
          hubState = previewHubState(LibraryTab.ROTATIONS),
          exerciseState = previewExercisesState(),
          onHubEvent = { hubEvents += it },
          onExerciseEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("library_mode_deck").assertIsDisplayed()
    composeRule.onNodeWithTag("library_tab_workouts").performClick()
    composeRule.onNodeWithTag("library_tab_exercises").performClick()

    assertTrue(hubEvents.contains(LibraryHubUiEvent.TabSelected(LibraryTab.WORKOUTS)))
    assertTrue(hubEvents.contains(LibraryHubUiEvent.TabSelected(LibraryTab.EXERCISES)))
  }

  @Test
  fun rotationsTab_rendersExpandedInactiveRotationsAndDisablesStartWorkoutWhenActiveDraftExists() {
    val base = previewHubState(LibraryTab.ROTATIONS)
    val loaded = (base.loadState as UiLoadState.Success).data.copy(hasActiveDraft = true)
    val hubEvents = mutableListOf<LibraryHubUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        LibraryScreenContent(
          hubState = base.copy(loadState = UiLoadState.Success(loaded)),
          exerciseState = previewExercisesState(),
          onHubEvent = { hubEvents += it },
          onExerciseEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("library_create_rotation_button").assertIsDisplayed()
    composeRule.onNodeWithTag("library_ai_architect_button").assertIsDisplayed()
    composeRule.onNodeWithTag("library_active_rotation_dot", useUnmergedTree = true).assertIsDisplayed()

    composeRule.onNodeWithTag("library_rotations_tab")
      .performScrollToNode(hasTestTag("library_inactive_tpl_branch_ul_tpl_upper"))
    composeRule.onNodeWithTag("library_inactive_tpl_branch_ul_tpl_upper").assertIsDisplayed()

    composeRule.onNodeWithTag("library_rotations_tab")
      .performScrollToNode(hasTestTag("library_inactive_rotation_header_branch_ul"))
    composeRule.onNodeWithTag("library_inactive_rotation_header_branch_ul").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_inactive_tpl_branch_ul_tpl_upper").assertDoesNotExist()

    composeRule.onNodeWithTag("library_rotations_tab")
      .performScrollToNode(hasTestTag("library_active_tpl_tpl_push_overflow_trigger"))
    composeRule.onNodeWithTag("library_active_tpl_tpl_push_overflow_trigger").performClick()
    composeRule.onNodeWithTag("library_active_tpl_tpl_push_overflow_start")
      .assertIsDisplayed()
      .assertIsNotEnabled()
  }

  @Test
  fun rotationsTab_activeCardCollapsesAndOverflowMenusExposeLifecycleAndConfirmDialogs() {
    val base = previewHubState(LibraryTab.ROTATIONS)
    val hubEvents = mutableListOf<LibraryHubUiEvent>()
    var pendingConfirmation by mutableStateOf<LibraryHubConfirmation?>(null)

    composeRule.setContent {
      GitGoodTheme {
        LibraryScreenContent(
          hubState = base.copy(pendingConfirmation = pendingConfirmation),
          exerciseState = previewExercisesState(),
          onHubEvent = { hubEvents += it },
          onExerciseEvent = {},
        )
      }
    }

    // Active rotation card starts expanded and collapses on header tap
    composeRule.onNodeWithTag("library_active_tpl_tpl_push").assertIsDisplayed()
    composeRule.onNodeWithTag("library_active_rotation_header").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_active_tpl_tpl_push").assertDoesNotExist()
    composeRule.onNodeWithTag("library_active_rotation_header").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_active_tpl_tpl_push").assertIsDisplayed()

    // Active overflow menu exposes Skip Next Workout, Reset Cycle, Deactivate, Delete
    composeRule.onNodeWithTag("library_active_rotation_overflow_trigger", useUnmergedTree = true).performClick()
    composeRule.onNodeWithTag("library_active_rotation_overflow_skip").assertIsDisplayed()
    composeRule.onNodeWithTag("library_active_rotation_overflow_reset").assertIsDisplayed()
    composeRule.onNodeWithTag("library_active_rotation_overflow_deactivate").performClick()
    assertTrue(hubEvents.contains(LibraryHubUiEvent.DeactivateActiveRotationClicked))

    // Inactive overflow menu exposes Activate and dispatches ActivateRotationClicked
    composeRule.onNodeWithTag("library_rotations_tab")
      .performScrollToNode(hasTestTag("library_rotation_branch_ul_overflow_trigger"))
    composeRule.onNodeWithTag("library_rotation_branch_ul_overflow_trigger", useUnmergedTree = true).performClick()
    composeRule.onNodeWithTag("library_rotation_branch_ul_overflow_activate").performClick()
    assertTrue(hubEvents.contains(LibraryHubUiEvent.ActivateRotationClicked("branch_ul")))

    // Switch and Deactivate confirmation dialogs render cleanly
    pendingConfirmation = LibraryHubConfirmation.SwitchActiveRotation("branch_ul", "Upper / Lower", "Push / Pull / Legs", 1)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_switch_rotation_dialog").assertIsDisplayed()

    pendingConfirmation = LibraryHubConfirmation.DeactivateActiveRotation("Push / Pull / Legs", 1)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_deactivate_rotation_dialog").assertIsDisplayed()
  }

  @Test
  fun workoutsTab_opensRotationLaunchChoiceSheetAndFiltersDrawer() {
    val base = previewHubState(LibraryTab.WORKOUTS)
    val push = (base.loadState as UiLoadState.Success).data.filteredWorkouts.first()
    var pendingLaunch by mutableStateOf<WorkoutSummaryCardData?>(null)
    val hubEvents = mutableListOf<LibraryHubUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        LibraryScreenContent(
          hubState = base.copy(pendingRotationLaunch = pendingLaunch),
          exerciseState = previewExercisesState(),
          onHubEvent = { hubEvents += it },
          onExerciseEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("library_create_workout_button").assertIsDisplayed()
    composeRule.onNodeWithTag("library_workout_planner_button").assertIsDisplayed()
    composeRule.onNodeWithTag("library_workouts_filters_toggle").performClick()
    composeRule.onNodeWithTag("library_workouts_filters_drawer").assertIsDisplayed()

    pendingLaunch = push
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_rotation_choice_sheet").assertIsDisplayed()
    composeRule.onNodeWithTag("library_choice_rotation").assertIsEnabled().performClick()
    assertTrue(hubEvents.contains(LibraryHubUiEvent.LaunchPendingInRotation))
  }

  @Test
  fun exercisesTab_showsUtilityStripAndMeasurementProfilesSheet() {
    var profilesOpen by mutableStateOf(false)
    val exEvents = mutableListOf<ExerciseLibraryUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        LibraryScreenContent(
          hubState = previewHubState(LibraryTab.EXERCISES),
          exerciseState = previewExercisesState(isProfilesSheetOpen = profilesOpen),
          onHubEvent = {},
          onExerciseEvent = { event ->
            exEvents += event
            if (event == ExerciseLibraryUiEvent.OpenProfilesSheet) {
              profilesOpen = true
            }
          },
        )
      }
    }

    composeRule.onNodeWithTag("library_manage_stations_button").assertIsDisplayed()
    composeRule.onNodeWithTag("library_manage_profiles_button").assertIsDisplayed().performClick()
    assertTrue(exEvents.contains(ExerciseLibraryUiEvent.OpenProfilesSheet))
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("library_profiles_sheet").assertIsDisplayed()
  }
}
