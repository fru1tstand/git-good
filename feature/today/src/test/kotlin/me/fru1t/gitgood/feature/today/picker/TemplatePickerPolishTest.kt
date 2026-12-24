package me.fru1t.gitgood.feature.today.picker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class TemplatePickerPolishTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun pickerPolish_pulsingDotMarqueeBadgeAnimatedTabsAndRotatingVibesPrompt() {
    val tpl = TemplatePickerItem(
      templateId = "tpl_long",
      name = "Heavy Push",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
      exerciseCount = 4,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 45,
      cycleStatus = CycleTemplateStatus.PENDING,
      muscleSetCounts = mapOf(MajorMuscleGroup.CHEST to 8),
    )
    val longBranchName = "Super Long Hypertrophy Powerbuilding Rotation"
    val pickerState = TemplatePickerState(
      activeBranchId = "b_long",
      activeBranchName = longBranchName,
      nextExpectedTemplate = tpl,
      bestFitTemplate = tpl,
      branchTemplates = listOf(tpl),
    )
    var filters by mutableStateOf(PickerUiFilterState(selectedMode = PickerDeckMode.ROTATIONS))
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        val content = TemplatePickerUiMapper.map(
          state = pickerState,
          filters = filters,
          preselectedTemplateId = null,
          isLaunching = false,
          launchError = null,
        )
        TemplatePickerScreenContent(
          state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
          onEvent = { event ->
            events += event
            if (event is TemplatePickerUiEvent.DeckModeSelected) {
              filters = filters.copy(selectedMode = event.mode)
            }
          },
        )
      }
    }

    composeRule.onNodeWithTag("picker_mode_deck").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_rotations_tab").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_active_rotation_dot", useUnmergedTree = true).assertIsDisplayed()

    // Switch to Workouts tab -> long rotation badge renders with marquee enabled.
    composeRule.onNodeWithTag("picker_tab_workouts").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText(longBranchName, useUnmergedTree = true).assertIsDisplayed()

    // Switch to Vibes tab first so AnimatedContent settles cleanly, then pause mainClock to assert prompt rotation.
    composeRule.onNodeWithTag("picker_tab_vibes").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("picker_plan_ai_local_button").assertIsDisplayed()

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("picker_vibes_rotating_prompt", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("“I want to work on my back”", useUnmergedTree = true).assertIsDisplayed()

    composeRule.mainClock.advanceTimeBy(2900L)
    composeRule.mainClock.advanceTimeBy(400L)
    composeRule.waitForIdle()
    composeRule.onNodeWithText("“leg day”", useUnmergedTree = true).assertIsDisplayed()

    composeRule.mainClock.autoAdvance = true
    composeRule.onNodeWithTag("picker_plan_ai_local_button").performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.PlanWithAiLocalClicked))
  }
}
