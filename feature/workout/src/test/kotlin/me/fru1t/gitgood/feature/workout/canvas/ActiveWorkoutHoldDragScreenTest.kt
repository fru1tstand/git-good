package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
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
    val profile = MeasurementProfile.P01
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
      isEffortLocked = true,
    )
    return ActiveWorkoutUiMapper.map(draft, TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags())
  }

  private fun intermixedSectionAndSlotState(): ActiveWorkoutUiState {
    val station = StationSnapshot()
    val p1 = ActiveDraftSetItem("set_p1", "dex_1", "ex_1", "Bench", "v1", 0, false, plannedAnchor = 100.0, plannedReactive = 8, stationSnapshot = station)
    val profile = MeasurementProfile.P01
    val ex1 = ActiveDraftExerciseItem("dex_1", "ex_1", "v1", "Bench", restSecondsEffective = 120, stationSnapshot = station, measurementProfile = profile, sets = listOf(p1))
    val draft = ActiveDraftState(
      draftId = "draft_mixed",
      state = DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 1),
      effortSlider = 5,
      completedSetRowsCount = 0,
      totalSetRowsCount = 1,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_1", 0, false, listOf(ex1), emptyList(), listOf(p1)),
      ),
      muscleSlots = listOf(
        ActiveDraftMuscleSlotItem("slot_back", MajorMuscleGroup.BACK, 3, sortOrder = 1),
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
    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_set_set_p1"))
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

    // Stationary hold-drag on section header sec_1 down past sec_2 -> CanvasItemsReordered
    events.clear()
    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_section_sec_1_header"))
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
    assertTrue(
      events.contains(
        ActiveWorkoutUiEvent.CanvasItemsReordered(
          listOf(CanvasOrderEntry.Section("sec_2"), CanvasOrderEntry.Section("sec_1")),
        ),
      ),
    )
  }

  @Test
  fun intermixedSectionAndMuscleSlotHoldDragAndQuickTapActions() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    composeRule.setContent {
      ActiveWorkoutContent(state = intermixedSectionAndSlotState(), onEvent = { events += it })
    }

    // Quick tap reaches child buttons inside MuscleSlotCard cleanly
    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_muscle_slot_slot_back"))
    composeRule.onNodeWithTag("workout_muscle_slot_slot_back_pick").performClick()
    assertEquals(ActiveWorkoutUiEvent.PickExerciseForMuscleSlot("slot_back"), events.last())

    // TalkBack customActions on slot move slot up
    val slotActions = composeRule.onNodeWithTag("workout_muscle_slot_slot_back")
      .fetchSemanticsNode().config[SemanticsActions.CustomActions]
    slotActions.first { it.label == "Move slot up" }.action()
    assertEquals(ActiveWorkoutUiEvent.MoveCanvasSlot("slot_back", -1), events.last())

    // Hold-drag on muscle slot displays collapsed slot overlay and reorders above sec_1
    events.clear()
    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("workout_muscle_slot_slot_back").performTouchInput {
      down(Offset(20f, 16f))
    }
    composeRule.mainClock.advanceTimeBy(360L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_slot_drag_overlay").assertIsDisplayed().performTouchInput {
      moveBy(Offset(0f, -220f))
      up()
    }
    composeRule.mainClock.autoAdvance = true
    composeRule.waitForIdle()
    assertTrue(
      events.contains(
        ActiveWorkoutUiEvent.CanvasItemsReordered(
          listOf(CanvasOrderEntry.MuscleSlot("slot_back"), CanvasOrderEntry.Section("sec_1")),
        ),
      ),
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "w344dp-h760dp-xxhdpi")
  fun muscleSlotCard_fits344dpFoldedAndTriggersChildClicks() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    composeRule.setContent {
      ActiveWorkoutContent(state = intermixedSectionAndSlotState(), onEvent = { events += it })
    }

    val listNode = composeRule.onNodeWithTag("workout_canvas_list")
    listNode.performScrollToNode(hasTestTag("workout_muscle_slot_slot_back_remove"))
    listNode.performScrollToNode(hasTestTag("workout_muscle_slot_slot_back_pick"))

    listOf(
      "workout_muscle_slot_slot_back",
      "workout_muscle_slot_slot_back_pick",
      "workout_muscle_slot_slot_back_autofill",
      "workout_muscle_slot_slot_back_remove",
    ).forEach { tag ->
      val rightDp = with(composeRule.density) {
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.right.toDp()
      }
      assertTrue("$tag right=$rightDp exceeds 344dp", rightDp <= 344.5.dp)
    }

    composeRule.onNodeWithTag("workout_muscle_slot_slot_back_pick").performClick()
    composeRule.onNodeWithTag("workout_muscle_slot_slot_back_autofill").performClick()
    composeRule.onNodeWithTag("workout_muscle_slot_slot_back_remove").performClick()
    assertTrue(events.contains(ActiveWorkoutUiEvent.PickExerciseForMuscleSlot("slot_back")))
    assertTrue(events.contains(ActiveWorkoutUiEvent.AutoFillMuscleSlot("slot_back")))
    assertTrue(events.contains(ActiveWorkoutUiEvent.RemoveMuscleSlot("slot_back")))
  }
}
