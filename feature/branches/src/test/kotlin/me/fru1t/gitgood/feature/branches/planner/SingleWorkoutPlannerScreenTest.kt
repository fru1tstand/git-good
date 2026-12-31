package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EffortLevelSpec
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
class SingleWorkoutPlannerScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun baseContent(
    geminiPanelState: GeminiPlanPanelState,
    lockedIds: Set<String> = emptySet(),
  ): SingleWorkoutPlannerContent {
    val localProposal = WorkoutPlanProposalUi(
      source = PlanSource.LOCAL,
      title = "Neglect & Freshness Plan",
      estimatedDurationMinutes = 45,
      targetedMuscles = listOf(MajorMuscleGroup.CHEST),
      rationale = "Local deterministic rationale",
      exercises = listOf(
        PlannedExerciseRowUi(
          exerciseId = "ex_1",
          canonicalName = "Synthetic Barbell Bench",
          setsAndRepRangeLabel = "3×8–12",
          predictedTargetLabel = "135 lb × 10",
          restLabel = "Rest 02:00",
          rationale = null,
          isLocked = "ex_1" in lockedIds,
          isSupersetPartner = false,
          supersetGroupIndex = null,
        ),
      ),
    )
    return SingleWorkoutPlannerContent(
      targetDurationMinutes = 45,
      selectedMuscles = emptySet(),
      selectedEquipment = emptySet(),
      effortSlider = EffortLevelSpec.DEFAULT,
      catalogScope = CatalogScope.ENABLED_ONLY,
      refinementPrompt = "",
      displayMode = PlannerDisplayMode.SIDE_BY_SIDE,
      isGeminiKeyConfigured = false,
      lockedExerciseIds = lockedIds,
      localPlanState = UiLoadState.Success(localProposal),
      geminiPlanState = geminiPanelState,
    )
  }

  @Test
  fun schemaInvalidGeminiError_keepsLocalPlanUsableAndExposesOverflowActions() {
    val events = mutableListOf<SingleWorkoutPlannerUiEvent>()
    val content = baseContent(
      geminiPanelState = SingleWorkoutPlannerUiMapper.mapGeminiError(
        AppError.SchemaInvalid("invalid JSON field"),
      ),
    )

    composeRule.setContent {
      SingleWorkoutPlannerScreenContent(
        state = SingleWorkoutPlannerUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithText("Effort Readiness: Improvement (3/6)").assertIsDisplayed()
    composeRule.onNodeWithTag("planner_scroll_list")
      .performScrollToNode(hasTestTag("planner_local_panel"))
    composeRule.onNodeWithTag("planner_local_title").assertIsDisplayed()
    composeRule.onNodeWithTag("planner_local_start_button").assertIsEnabled()

    // Lock and overflow parity on exercise slot
    composeRule.onNodeWithTag("planner_local_slot_ex_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("planner_local_slot_ex_1_overflow_toggle_lock").performClick()
    assertTrue(events.contains(SingleWorkoutPlannerUiEvent.ToggleLockExercise("ex_1")))

    composeRule.onNodeWithTag("planner_local_reroll_button").performClick()
    assertTrue(events.contains(SingleWorkoutPlannerUiEvent.RerollUnlocked(PlanSource.LOCAL)))

    // Gemini panel shows non-blocking SchemaInvalid banner + Retry
    composeRule.onNodeWithTag("planner_scroll_list")
      .performScrollToNode(hasTestTag("planner_gemini_error_banner"))
    composeRule.onNodeWithTag("planner_gemini_error_banner").assertIsDisplayed()
    composeRule.onNodeWithText("invalid JSON field", substring = true).assertIsDisplayed()
    composeRule.onNodeWithTag("planner_gemini_retry_button").performClick()
    assertTrue(events.contains(SingleWorkoutPlannerUiEvent.RetryGeminiGeneration))
  }

  @Test
  fun geminiLoadingState_showsCancelButtonAndDispatchesCancelEvent() {
    val events = mutableListOf<SingleWorkoutPlannerUiEvent>()
    val content = baseContent(geminiPanelState = GeminiPlanPanelState.Loading)

    composeRule.setContent {
      SingleWorkoutPlannerScreenContent(
        state = SingleWorkoutPlannerUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("planner_scroll_list")
      .performScrollToNode(hasTestTag("planner_gemini_cancel_button"))
    composeRule.onNodeWithTag("planner_gemini_loading").assertIsDisplayed()
    composeRule.onNodeWithTag("planner_gemini_cancel_button").performClick()
    assertTrue(events.contains(SingleWorkoutPlannerUiEvent.CancelGeminiGeneration))
  }
}
