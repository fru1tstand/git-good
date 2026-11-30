package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExerciseSelectorScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun sampleRow(
    id: String = "ex_1",
    name: String = "Synthetic Barbell Bench",
    hasActiveInjury: Boolean = false,
  ) = ExerciseSelectorRowUi(
    exerciseId = id,
    canonicalName = name,
    familyName = "Horizontal Press",
    primaryMusclesLabel = "Chest",
    movementVerbLabel = "Press",
    equipmentLabel = "Barbell",
    isHidden = false,
    hasActiveInjury = hasActiveInjury,
    totalCommitsCount = 3,
  )

  @Test
  fun addMuscleSlotVisibleOnlyInTemplateBuilderAndHiddenInOtherFourModes() {
    var mode by mutableStateOf(ExerciseSelectorMode.ACTIVE_WORKOUT)
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          mode = mode,
          showMuscleSlotOption = mode == ExerciseSelectorMode.TEMPLATE_BUILDER,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = listOf(sampleRow())),
          ),
        ),
        onEvent = {},
      )
    }

    listOf(
      ExerciseSelectorMode.ACTIVE_WORKOUT,
      ExerciseSelectorMode.RETRO_LOGGER,
      ExerciseSelectorMode.AMEND_COMMIT,
      ExerciseSelectorMode.FITNOTES_MAP,
    ).forEach { nonTemplateMode ->
      mode = nonTemplateMode
      composeRule.waitForIdle()
      composeRule.onNodeWithTag("selector_add_muscle_slot_button").assertDoesNotExist()
      composeRule.onNodeWithTag("selector_muscle_slot_panel").assertDoesNotExist()
    }

    mode = ExerciseSelectorMode.TEMPLATE_BUILDER
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("selector_list")
      .performScrollToNode(hasTestTag("selector_add_muscle_slot_button"))
    composeRule.onNodeWithTag("selector_add_muscle_slot_button").assertIsDisplayed()
  }

  @Test
  fun templateBuilderMuscleSlotFlowEmitsExpectedEvents() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          mode = ExerciseSelectorMode.TEMPLATE_BUILDER,
          showMuscleSlotOption = true,
          isMuscleSlotPanelExpanded = true,
          slotMajorMuscle = MajorMuscleGroup.BACK,
          slotSubRegion = MuscleSubRegion.LATS,
          slotMovementVerb = MovementVerb.PULLDOWN,
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(items = listOf(sampleRow())),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("selector_add_muscle_slot_button").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_muscle_slot_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_slot_subregion_UPPER_BACK").performClick()
    composeRule.onNodeWithTag("selector_insert_muscle_slot_button").performScrollTo().performClick()

    assertTrue(events.contains(ExerciseSelectorUiEvent.SlotSubRegionSelected(MuscleSubRegion.UPPER_BACK)))
    assertTrue(events.contains(ExerciseSelectorUiEvent.ConfirmMuscleSlotClicked))
  }

  @Test
  fun emptyHiddenMatchesDisplaysCountAndShowHiddenAction() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          hiddenMatchCount = 2,
          loadState = UiLoadState.Empty(
            message = "No visible exercises match (2 hidden matches).",
            actionLabel = "Show Hidden (2)",
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("selector_empty_message")
      .performScrollTo()
      .assertTextContains("2 hidden matches", substring = true)
    composeRule.onNodeWithTag("selector_empty_show_hidden_button").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ShowHiddenToggled))

    composeRule.onNodeWithTag("selector_empty_add_new_button").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.AddNewExerciseClicked))
  }

  @Test
  fun successRowShowsInjuryBadgeAndOverflowActionsWork() {
    val events = mutableListOf<ExerciseSelectorUiEvent>()
    composeRule.setContent {
      ExerciseSelectorScreenContent(
        state = ExerciseSelectorUiState(
          loadState = UiLoadState.Success(
            ExerciseSelectorCatalogContent(
              items = listOf(sampleRow(id = "ex_bench", hasActiveInjury = true)),
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("selector_search_input").performTextInput("Bench")
    assertTrue(events.contains(ExerciseSelectorUiEvent.SearchQueryChanged("Bench")))

    composeRule.onNodeWithTag("selector_list")
      .performScrollToNode(hasTestTag("selector_row_ex_bench"))
    composeRule.onNodeWithTag("selector_row_ex_bench_injury_badge", useUnmergedTree = true)
      .assertIsDisplayed()

    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_trigger").performClick()
    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_toggle_hidden").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.ToggleHiddenClicked("ex_bench", false)))

    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_trigger").performClick()
    composeRule.onNodeWithTag("selector_row_ex_bench_overflow_edit").performClick()
    assertTrue(events.contains(ExerciseSelectorUiEvent.EditExerciseClicked("ex_bench")))
  }
}
