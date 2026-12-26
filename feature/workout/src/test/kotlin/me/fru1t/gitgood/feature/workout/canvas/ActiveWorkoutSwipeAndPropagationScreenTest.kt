package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ActiveWorkoutSwipeAndPropagationScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildCanvasState(
    prompt: TargetPropagationPromptUi? = null,
  ): ActiveWorkoutUiState {
    val station = StationSnapshot()
    val sets = (1..2).map { idx ->
      ActiveDraftSetItem(
        setId = "set_p$idx",
        draftExerciseId = "dex_1",
        exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press",
        exerciseVersionId = "ex_1_v1",
        sequenceIndex = idx - 1,
        isCompleted = false,
        plannedAnchor = 115.0,
        plannedReactive = 8,
        stationSnapshot = station,
      )
    }
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "ex_1_v1",
      canonicalName = "Bench Press",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile(
        AnchorDimension.LOAD,
        AnchorUnitClass.MASS_KG,
        ReactiveDimension.REPS,
      ),
      sets = sets,
    )
    val draft = ActiveDraftState(
      draftId = "draft_swipe",
      state = DraftState.ACTIVE,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 12),
      effortSlider = 5,
      completedSetRowsCount = 0,
      totalSetRowsCount = 2,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem(
          sectionId = "sec_1",
          sortOrder = 0,
          isSupersetGroup = false,
          exercises = listOf(ex),
          completedSets = emptyList(),
          plannedSets = sets,
        ),
      ),
    )
    val base = ActiveWorkoutUiMapper.map(draft, TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags())
    val success = (base.loadState as me.fru1t.gitgood.core.ui.UiLoadState.Success).data
    return base.copy(
      loadState = me.fru1t.gitgood.core.ui.UiLoadState.Success(
        success.copy(targetPropagationPrompt = prompt),
      ),
    )
  }

  @Test
  fun partialSwipeLeftShutsBackAndDoesNotDelete() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    composeRule.setContent {
      GitGoodTheme { ActiveWorkoutContent(state = buildCanvasState(), onEvent = { events += it }) }
    }

    val partialDistPx = with(composeRule.density) { (SET_ROW_DELETE_REVEAL_WIDTH * 0.45f).toPx() }
    composeRule.onNodeWithTag("workout_set_set_p1").performTouchInput {
      swipeLeft(startX = centerX, endX = centerX - partialDistPx, durationMillis = 150)
    }
    composeRule.waitForIdle()

    assertTrue(events.none { it is ActiveWorkoutUiEvent.DeleteSet })
    composeRule.onNodeWithTag("workout_set_set_p1_delete_button").assertDoesNotExist()
  }

  @Test
  fun fullSwipeLeftRevealsDeleteButtonWithoutAutoDeletingAndTapDeletes() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    composeRule.setContent {
      GitGoodTheme { ActiveWorkoutContent(state = buildCanvasState(), onEvent = { events += it }) }
    }

    val fullDistPx = with(composeRule.density) { (SET_ROW_DELETE_REVEAL_WIDTH + 56.dp).toPx() }
    composeRule.onNodeWithTag("workout_set_set_p1").performTouchInput {
      swipeLeft(startX = right - 12f, endX = (right - 12f) - fullDistPx, durationMillis = 200)
    }
    composeRule.waitForIdle()

    assertTrue(events.none { it is ActiveWorkoutUiEvent.DeleteSet })
    composeRule.onNodeWithTag("workout_set_set_p1_delete_button")
      .assertIsDisplayed()
      .assertIsEnabled()
      .performClick()
    composeRule.waitForIdle()

    assertTrue(events.contains(ActiveWorkoutUiEvent.DeleteSet("set_p1")))
  }

  @Test
  fun targetPropagationDrawerRendersButtonsAndDispatchesApplyAndClose() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    val prompt = TargetPropagationPromptUi(
      sourceSetId = "set_p1",
      remainingCount = 1,
      summaryLabel = "Apply 115 lb to 1 remaining set?",
    )
    composeRule.setContent {
      GitGoodTheme {
        ActiveWorkoutContent(state = buildCanvasState(prompt = prompt), onEvent = { events += it })
      }
    }

    composeRule.onNodeWithTag("workout_set_set_p1_propagate_drawer").assertIsDisplayed()
    composeRule.onNodeWithText("Apply 115 lb to 1 remaining set?").assertIsDisplayed()

    composeRule.onNodeWithTag("workout_set_set_p1_propagate_apply").performClick()
    assertEquals(ActiveWorkoutUiEvent.ApplyTargetPropagation, events.last())

    composeRule.onNodeWithTag("workout_set_set_p1_propagate_close").performClick()
    assertEquals(ActiveWorkoutUiEvent.DismissTargetPropagation, events.last())
  }
}
