package me.fru1t.gitgood.feature.workout.canvas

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
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftSetCountMode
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
class ActiveWorkoutTier1UxScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildDraftState(
    completedCount: Int,
    withSections: Boolean = true,
    muscleSlots: List<ActiveDraftMuscleSlotItem> = emptyList(),
    hasManualPins: Boolean = false,
    setCountMode: DraftSetCountMode = DraftSetCountMode.FIXED_3,
    isEffortLocked: Boolean = completedCount > 0,
    effortCascadeToken: Int = 0,
    tier0NoBaseline: Boolean = false,
  ): ActiveWorkoutUiState {
    val station = StationSnapshot()
    val completedSets = (1..completedCount).map { idx ->
      ActiveDraftSetItem(
        setId = "set_c$idx",
        draftExerciseId = "dex_1",
        exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press",
        exerciseVersionId = "ex_1_v1",
        sequenceIndex = idx - 1,
        isCompleted = true,
        completedAtUtc = idx * 1_000L,
        plannedAnchor = 135.0,
        plannedReactive = 8,
        actualAnchor = 135.0,
        actualReactive = 8,
        stationSnapshot = station,
      )
    }
    val plannedSet = ActiveDraftSetItem(
      setId = "set_p1",
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseCanonicalName = "Bench Press",
      exerciseVersionId = "ex_1_v1",
      sequenceIndex = completedCount,
      isCompleted = false,
      plannedAnchor = if (tier0NoBaseline) null else 145.0,
      plannedReactive = 6,
      predictionTier = if (tier0NoBaseline) 0 else 1,
      isAnchorPinned = hasManualPins,
      isReactivePinned = hasManualPins,
      stationSnapshot = station,
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "ex_1_v1",
      canonicalName = "Bench Press",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01,
      sets = completedSets + plannedSet,
    )
    val sections = if (withSections) {
      listOf(
        ActiveDraftSectionItem(
          sectionId = "sec_1",
          sortOrder = 0,
          isSupersetGroup = false,
          exercises = listOf(ex),
          completedSets = completedSets,
          plannedSets = listOf(plannedSet),
        ),
      )
    } else {
      emptyList()
    }
    val draft = ActiveDraftState(
      draftId = "draft_t1",
      state = if (completedCount > 0) DraftState.ACTIVE else DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 1),
      copiedFromTemplateName = "Upper Push A",
      effortSlider = 3,
      isEffortLocked = isEffortLocked,
      completedSetRowsCount = completedCount,
      totalSetRowsCount = if (withSections) completedCount + 1 else 0,
      totalCompletedExercises = 0,
      totalCompletedReps = completedCount * 8,
      sections = sections,
      setCountMode = setCountMode,
      hasManualPins = hasManualPins,
      muscleSlots = muscleSlots,
    )
    return ActiveWorkoutUiMapper.map(
      draft = draft,
      timer = TimerSnapshot(),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(effortCascadeToken = effortCascadeToken),
    )
  }

  @Test
  fun draftEyebrowAndTopEffortStripCollapseAfterSet1AndPinDotsRender() {
    var uiState by mutableStateOf(
      buildDraftState(completedCount = 0, hasManualPins = true, setCountMode = DraftSetCountMode.FIXED_3),
    )
    val events = mutableListOf<ActiveWorkoutUiEvent>()

    composeRule.setContent {
      ActiveWorkoutContent(state = uiState, onEvent = { events += it })
    }

    // Draft eyebrow & top CompactEffortStrip visible at 0 completed sets
    composeRule.onNodeWithTag("workout_eyebrow_title").assertTextContains("Draft · Upper Push A")
    composeRule.onNodeWithTag("workout_eyebrow_hint").assertTextContains("Timer starts on Set 1")
    composeRule.onNodeWithTag("workout_draft_effort_strip").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_draft_effort_strip_set_mode_toggle")
      .assertTextContains("Working sets: 3")
      .performClick()
    assertEquals(ActiveWorkoutUiEvent.ToggleSetCountMode, events.last())
    uiState = buildDraftState(completedCount = 0, hasManualPins = true, setCountMode = DraftSetCountMode.AUTO)
    composeRule.onNodeWithTag("workout_draft_effort_strip_set_mode_toggle")
      .assertTextContains("Working sets: Auto")
    composeRule.onNodeWithTag("workout_draft_effort_strip_reset_pins").performClick()
    assertEquals(ActiveWorkoutUiEvent.ResetManualPins, events.last())
    composeRule.onNodeWithTag("workout_draft_effort_strip_dismiss").assertIsDisplayed().performClick()
    assertEquals(ActiveWorkoutUiEvent.DismissEffortCard, events.last())
    composeRule.onNodeWithTag("workout_draft_effort_strip_lock_apply").assertIsDisplayed().performClick()
    assertEquals(ActiveWorkoutUiEvent.LockAndApplyEffortGoal(3), events.last())

    // Manual override icon appears on pinned planned set
    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_set_set_p1"))
    composeRule.onNodeWithTag("workout_set_set_p1_anchor_pin_dot", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("workout_set_set_p1_reactive_pin_dot", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("workout_set_set_p1_current_ribbon", useUnmergedTree = true).assertIsDisplayed()

    // Once Set 1 completes -> Active eyebrow + top Effort strip dims/collapses into Hold to Unlock + Unified Completed Block appears
    uiState = buildDraftState(completedCount = 1, hasManualPins = false, isEffortLocked = true)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_canvas_list")
      .performScrollToNode(hasTestTag("workout_session_eyebrow"))
    composeRule.onNodeWithTag("workout_eyebrow_title").assertTextContains("Active Workout · Upper Push A")
    composeRule.onNodeWithTag("workout_draft_effort_strip_locked").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_draft_effort_strip_hold_unlock").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_completed_block_header").assertIsDisplayed()
  }

  @Test
  fun muscleSlotOnlyDraftRendersSlotCardsAndBottomAddExerciseMuscleCard() {
    val slot = ActiveDraftMuscleSlotItem(
      slotId = "slot_chest_1",
      majorMuscleId = MajorMuscleGroup.CHEST,
      targetWorkingSets = 3,
      suggestedExerciseName = "Incline Dumbbell Press",
    )
    val state = buildDraftState(
      completedCount = 0,
      withSections = false,
      muscleSlots = listOf(slot),
    )
    val events = mutableListOf<ActiveWorkoutUiEvent>()

    composeRule.setContent {
      ActiveWorkoutContent(state = state, onEvent = { events += it })
    }

    // Must render Success canvas (not generic empty state) when Draft only has muscleSlots
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
    composeRule.scrollWorkoutNodeAboveFooter("workout_muscle_slot_slot_chest_1", "workout_muscle_slot_slot_chest_1_autofill")
      .performClick()
    assertEquals(ActiveWorkoutUiEvent.AutoFillMuscleSlot("slot_chest_1"), events.last())

    composeRule.onNodeWithTag("workout_muscle_slot_slot_chest_1_pick").performClick()
    assertEquals(ActiveWorkoutUiEvent.PickExerciseForMuscleSlot("slot_chest_1"), events.last())

    composeRule.onNodeWithTag("workout_muscle_slot_slot_chest_1_remove").performClick()
    assertEquals(ActiveWorkoutUiEvent.RemoveMuscleSlot("slot_chest_1"), events.last())

    // Unified AddExerciseMuscleCard at bottom dispatches AddMuscleSlot & AddExerciseClicked
    composeRule.scrollWorkoutNodeAboveFooter("workout_add_exercise_card", "workout_add_exercise_card_search")
    composeRule.onNodeWithTag("workout_add_exercise_card_muscle_back").performClick()
    assertEquals(ActiveWorkoutUiEvent.AddMuscleSlot(MajorMuscleGroup.BACK), events.last())

    composeRule.onNodeWithTag("workout_add_exercise_card_search").performClick()
    assertTrue(events.contains(ActiveWorkoutUiEvent.AddExerciseClicked))
  }

  @Test
  fun tier0TooltipPopupArmsStrictlyPostLockCascadeAndDismissesViaCloseButton() {
    var uiState by mutableStateOf(
      buildDraftState(completedCount = 0, isEffortLocked = false, effortCascadeToken = 0, tier0NoBaseline = true),
    )

    composeRule.setContent { ActiveWorkoutContent(state = uiState, onEvent = {}) }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_tier0_tooltip_dex_1").assertDoesNotExist()

    // Dismissing Effort now locks at 0% (NEUTRAL) and increments effortCascadeToken -> arms tooltip
    uiState = buildDraftState(completedCount = 0, isEffortLocked = true, effortCascadeToken = 1, tier0NoBaseline = true)
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_tier0_tooltip_dex_1").assertIsDisplayed()

    composeRule.onNodeWithTag("workout_tier0_tooltip_dismiss_dex_1").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_tier0_tooltip_dex_1").assertDoesNotExist()

    // Lock & Set Goal (effortCascadeToken increments again) re-arms tooltip after cascade completes
    uiState = buildDraftState(completedCount = 0, isEffortLocked = false, effortCascadeToken = 1, tier0NoBaseline = true)
    composeRule.waitForIdle()
    uiState = buildDraftState(completedCount = 0, isEffortLocked = true, effortCascadeToken = 2, tier0NoBaseline = true)
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_tier0_tooltip_dex_1").assertIsDisplayed()
  }
}
