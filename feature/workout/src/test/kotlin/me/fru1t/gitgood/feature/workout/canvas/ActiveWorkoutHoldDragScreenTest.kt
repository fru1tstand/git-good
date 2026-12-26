package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActiveWorkoutHoldDragScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun twoSectionState(): ActiveWorkoutUiState {
    val station = StationSnapshot()
    val p1 = ActiveDraftSetItem("set_p1", "dex_1", "ex_1", "Bench", "v1", 0, false, plannedAnchor = 100.0, plannedReactive = 8, stationSnapshot = station)
    val p2 = ActiveDraftSetItem("set_p2", "dex_1", "ex_1", "Bench", "v1", 1, false, plannedAnchor = 100.0, plannedReactive = 8, stationSnapshot = station)
    val p3 = ActiveDraftSetItem("set_s2_1", "dex_2", "ex_2", "Row", "v2", 0, false, plannedAnchor = 80.0, plannedReactive = 10, stationSnapshot = station)
    val profile = MeasurementProfile(AnchorDimension.LOAD, AnchorUnitClass.MASS_KG, ReactiveDimension.REPS)
    val ex1 = ActiveDraftExerciseItem("dex_1", "ex_1", "v1", "Bench", restSecondsEffective = 120, stationSnapshot = station, measurementProfile = profile, sets = listOf(p1, p2))
    val ex2 = ActiveDraftExerciseItem("dex_2", "ex_2", "v2", "Row", restSecondsEffective = 90, stationSnapshot = station, measurementProfile = profile, sets = listOf(p3))
    val draft = ActiveDraftState(
      draftId = "draft_drag",
      state = DraftState.ACTIVE,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 1),
      effortSlider = 5,
      completedSetRowsCount = 0,
      totalSetRowsCount = 3,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_1", 0, false, listOf(ex1), emptyList(), listOf(p1, p2)),
        ActiveDraftSectionItem("sec_2", 1, false, listOf(ex2), emptyList(), listOf(p3)),
      ),
    )
    return ActiveWorkoutUiMapper.map(draft, TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags())
  }

  @Test
  fun sectionAndRowHoldDragAndCustomActionsDispatchReorderEvents() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    composeRule.setContent {
      ActiveWorkoutContent(state = twoSectionState(), onEvent = { events += it })
    }

    // TalkBack customActions move section down
    val headerActions = composeRule.onNodeWithTag("workout_section_sec_1_header")
      .fetchSemanticsNode().config[SemanticsActions.CustomActions]
    headerActions.first { it.label == "Move section down" }.action()
    assertEquals(ActiveWorkoutUiEvent.MoveSection("sec_1", 1), events.last())

    // Stationary hold-drag on planned set_p1 down past set_p2 -> ReorderRowsInSection
    events.clear()
    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("workout_set_set_p1").performTouchInput {
      down(Offset(16f, centerY))
    }
    composeRule.mainClock.advanceTimeBy(360L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_set_set_p1").performTouchInput {
      moveBy(Offset(0f, 220f))
      up()
    }
    composeRule.mainClock.autoAdvance = true
    composeRule.waitForIdle()
    assertTrue(events.contains(ActiveWorkoutUiEvent.ReorderRowsInSection("sec_1", listOf("set_p2", "set_p1"))))

    // Stationary hold-drag on section header sec_1 down past sec_2 -> ReorderSections
    events.clear()
    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("workout_section_sec_1_header").performTouchInput {
      down(center)
    }
    composeRule.mainClock.advanceTimeBy(360L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_section_drag_overlay").performTouchInput {
      moveBy(Offset(0f, 220f))
      up()
    }
    composeRule.mainClock.autoAdvance = true
    composeRule.waitForIdle()
    assertTrue(events.contains(ActiveWorkoutUiEvent.ReorderSections(listOf("sec_2", "sec_1"))))
  }
}
