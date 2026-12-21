package me.fru1t.gitgood.feature.today.picker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.workout.InactiveBranchPickerGroup
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TemplatePickerScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun threeModeDeck_hasNoEffortSliderAndSupportsRotationsWorkoutsAndVibesPickMuscles() {
    val tplPush = TemplatePickerItem(
      templateId = "tpl_1",
      name = "Upper Push A",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.SHOULDERS),
      exerciseCount = 4,
      hasMuscleSlots = true,
      estimatedDurationMinutes = 45,
      cycleStatus = CycleTemplateStatus.PENDING,
      muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 7, MajorMuscleGroup.SHOULDERS to 3),
    )
    val tplPull = TemplatePickerItem(
      templateId = "tpl_2",
      name = "Upper Pull A",
      targetedMuscleIds = listOf(MajorMuscleGroup.BACK),
      exerciseCount = 4,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 40,
      cycleStatus = CycleTemplateStatus.COMPLETE,
      muscleSetCounts = mapOf(MajorMuscleGroup.BACK to 9),
    )
    val tplInactive = TemplatePickerItem(
      templateId = "tpl_3",
      name = "PPL Legs",
      targetedMuscleIds = listOf(MajorMuscleGroup.LEGS),
      exerciseCount = 5,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 55,
      muscleSetCounts = mapOf(MajorMuscleGroup.LEGS to 15),
    )
    val pickerState = TemplatePickerState(
      activeBranchId = "b_active",
      activeBranchName = "Upper / Lower",
      nextExpectedTemplate = tplPush,
      bestFitTemplate = tplPull,
      branchTemplates = listOf(tplPush, tplPull),
      inactiveBranches = listOf(InactiveBranchPickerGroup("b_ppl", "Push Pull Legs", listOf(tplInactive))),
      activeDeload = true,
      injuredMuscleIds = setOf(MajorMuscleGroup.SHOULDERS),
      hasAnyCommitsForCopy = true,
    )
    var filters by mutableStateOf(PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS))
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        val content = TemplatePickerUiMapper.map(
          state = pickerState,
          filters = filters,
          preselectedTemplateId = "tpl_2",
          isLaunching = false,
          launchError = null,
        )
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
          onEvent = { event ->
            events += event
            when (event) {
              is TemplatePickerUiEvent.DeckModeSelected -> filters = filters.copy(selectedMode = event.mode)
              is TemplatePickerUiEvent.VibeMuscleToggled -> {
                val cur = filters.selectedVibeMuscles
                filters = filters.copy(
                  selectedVibeMuscles = if (event.muscle in cur) cur - event.muscle else cur + event.muscle,
                )
              }
              else -> Unit
            }
          },
        )
      }
    }

    // 1-step launcher: zero pre-launch effort slider; header badges & Copy Past visible
    composeRule.onNodeWithTag("picker_effort_slider").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_deload_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_guard_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_copy_commit_button").assertIsDisplayed()

    // Rotations tab: active rotation + expandable inactive rotation
    composeRule.onNodeWithTag("picker_active_rotation_card").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_next_expected").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_list").performScrollToNode(hasTestTag("picker_inactive_rotation_b_ppl"))
    composeRule.onNodeWithTag("picker_inactive_rotation_toggle_b_ppl").performClick()
    composeRule.onNodeWithTag("picker_list").performScrollToNode(hasTestTag("picker_inactive_tpl_tpl_3"))
    composeRule.onNodeWithTag("picker_inactive_tpl_tpl_3").assertIsDisplayed()

    // Workouts tab: search, filters drawer, and rotation choice sheet
    composeRule.onNodeWithTag("picker_list").performScrollToNode(hasTestTag("picker_mode_deck"))
    composeRule.onNodeWithTag("picker_tab_workouts").performClick()
    composeRule.onNodeWithTag("picker_workouts_search").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_filters_toggle").performClick()
    composeRule.onNodeWithTag("picker_filters_drawer").assertIsDisplayed()

    // Vibes tab: Pick Muscles -> Stage 2 Muscle Slots + Best Fit + AI/Local Plan
    composeRule.onNodeWithTag("picker_tab_vibes").performClick()
    composeRule.onNodeWithTag("picker_vibes_pick_muscles").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_blank_slate_button").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_vibe_muscle_CHEST").performClick()
    composeRule.onNodeWithTag("picker_vibe_muscle_BACK").performClick()
    composeRule.onNodeWithTag("picker_stage_muscles_button")
      .assertIsDisplayed()
      .assertTextContains("Stage 2 Muscle Slots")
      .performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.StageMuscleSlotsClicked))
    composeRule.onNodeWithTag("picker_best_fit").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_plan_ai_local_button").assertIsDisplayed()
  }

  @Test
  fun emptyTemplatesState_showsNewRotationAndAllowsVibesBlankSlate() {
    val emptyPickerState = TemplatePickerState(hasAnyCommitsForCopy = false)
    val emptyContent = TemplatePickerUiMapper.map(
      state = emptyPickerState,
      filters = PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS),
      preselectedTemplateId = null,
      isLaunching = false,
      launchError = null,
    )
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(
            loadState = UiLoadState.Empty(message = "No templates yet"),
            emptyContent = emptyContent,
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_copy_commit_button").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_new_rotation_button").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.CreateRotationClicked))
  }
}
