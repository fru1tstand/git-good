package me.fru1t.gitgood.feature.today.picker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TemplatePickerScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun hidesNextExpectedWithoutBranchAndHighlightsPreselectedAndSliderUpdates() {
    val tpl = TemplatePickerItem(
      templateId = "tpl_1",
      name = "Push Day",
      targetedMuscleIds = listOf(MajorMuscleGroup.CHEST),
      exerciseCount = 4,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 45,
      cycleStatus = CycleTemplateStatus.PENDING,
    )
    val pickerState = TemplatePickerState(
      activeBranchId = null,
      nextExpectedTemplate = tpl,
      bestFitTemplate = tpl,
      standaloneTemplates = listOf(tpl),
      hasAnyCommitsForCopy = true,
    )
    var effort by mutableStateOf(5)
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      val content = TemplatePickerUiMapper.map(
        state = pickerState,
        effortSlider = effort,
        preselectedTemplateId = "tpl_1",
        isLaunching = false,
        launchError = null,
      )
      TemplatePickerScreenContent(
        state = TemplatePickerUiState(loadState = UiLoadState.Success(content)),
        onEvent = { event ->
          events += event
          if (event is TemplatePickerUiEvent.EffortSliderChanged) {
            effort = event.value
          }
        },
      )
    }

    composeRule.onNodeWithTag("picker_next_expected").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_best_fit").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_best_fit_name", useUnmergedTree = true)
      .assertTextContains("Push Day (Selected)")
    composeRule.onNodeWithTag("picker_effort_readout")
      .assertTextContains("Effort 5/10", substring = true)

    composeRule.onNodeWithTag("picker_effort_slider")
      .performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
    assertTrue(events.contains(TemplatePickerUiEvent.EffortSliderChanged(8)))
    composeRule.onNodeWithTag("picker_effort_readout")
      .assertTextContains("Effort 8/10", substring = true)

    composeRule.onNodeWithTag("picker_blank_slate_button").performScrollTo().performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.BlankSlateClicked))
  }

  @Test
  fun emptyTemplatesState_hidesBestFitAndShowsCreateTemplateAndBlankSlate() {
    val emptyPickerState = TemplatePickerState(hasAnyCommitsForCopy = false)
    val emptyContent = TemplatePickerUiMapper.map(
      state = emptyPickerState,
      effortSlider = 5,
      preselectedTemplateId = null,
      isLaunching = false,
      launchError = null,
    )
    val events = mutableListOf<TemplatePickerUiEvent>()

    composeRule.setContent {
      TemplatePickerScreenContent(
        state = TemplatePickerUiState(
          loadState = UiLoadState.Empty(message = "No templates yet"),
          emptyContent = emptyContent,
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("picker_best_fit").assertDoesNotExist()
    composeRule.onNodeWithTag("picker_copy_commit_button").assertDoesNotExist()
    composeRule.onNodeWithText("Create Workout Template").performScrollTo().performClick()
    assertTrue(events.contains(TemplatePickerUiEvent.CreateTemplateClicked))
  }
}
