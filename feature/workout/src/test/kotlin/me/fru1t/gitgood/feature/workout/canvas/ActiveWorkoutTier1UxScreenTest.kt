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
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSection
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import me.fru1t.gitgood.feature.workout.sampleActiveDraftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    includeWarmupSet: Boolean = false,
    includeWorkingSet: Boolean = true,
    bodyweightFraction: Double = 0.0,
    missingBodyweightForRelativeExercise: Boolean = false,
  ): ActiveWorkoutUiState {
    val completedSets = (1..completedCount).map { idx ->
      sampleActiveDraftSet(
        setId = "set_c$idx", sequenceIndex = idx - 1, isCompleted = true, completedAtUtc = idx * 1_000L,
        plannedAnchor = 135.0, plannedReactive = 8,
      )
    }
    val warmupSet = if (includeWarmupSet) {
      sampleActiveDraftSet(
        setId = "set_w1", sequenceIndex = completedCount,
        plannedAnchor = if (tier0NoBaseline) null else 95.0, plannedReactive = 8,
        predictionTier = if (tier0NoBaseline) 0 else 1, attributes = SetAttributes(warmup = true),
      )
    } else null
    val workingSet = if (includeWorkingSet) {
      sampleActiveDraftSet(
        setId = "set_p1", sequenceIndex = completedCount + if (includeWarmupSet) 1 else 0,
        plannedAnchor = if (tier0NoBaseline) null else 145.0, plannedReactive = 6,
        predictionTier = if (tier0NoBaseline) 0 else 1,
        isAnchorPinned = hasManualPins, isReactivePinned = hasManualPins,
      )
    } else null
    val plannedSets = listOfNotNull(warmupSet, workingSet)
    val ex = sampleActiveDraftExercise(bodyweightFraction = bodyweightFraction, sets = completedSets + plannedSets)
    val sections = if (withSections) listOf(sampleActiveDraftSection(exercises = listOf(ex))) else emptyList()
    val draft = sampleActiveDraftState(
      draftId = "draft_t1",
      state = if (completedCount > 0) DraftState.ACTIVE else DraftState.DRAFT,
      originLocalDate = LocalDate.of(2026, 2, 1),
      copiedFromTemplateName = "Upper Push A",
      effortSlider = 3,
      isEffortLocked = isEffortLocked,
      sections = sections,
      missingBodyweightForRelativeExercise = missingBodyweightForRelativeExercise,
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

  @Test
  fun tier0TooltipTarget_skipsWarmupsAndCompletedWorkingSets() {
    val w = sampleActiveDraftSet("set_w1", exerciseCanonicalName = "Bench", exerciseVersionId = "v1", plannedAnchor = null, plannedReactive = 8, predictionTier = 0, attributes = SetAttributes(warmup = true))
    val p1 = sampleActiveDraftSet("set_p1", exerciseCanonicalName = "Bench", exerciseVersionId = "v1", sequenceIndex = 1, plannedAnchor = null, plannedReactive = 6, predictionTier = 0)
    val c1 = p1.copy(setId = "set_c1", isCompleted = true, actualAnchor = 95.0, actualReactive = 6, completedAtUtc = 1_000L)
    val ex = sampleActiveDraftExercise(canonicalName = "Bench", exerciseVersionId = "v1", restSecondsEffective = 90, sets = listOf(w, p1))
    assertEquals("set_p1", resolveFirstTier0WorkingSetId(listOf(CanvasListItem.SectionItem(sampleActiveDraftSection("s1", exercises = listOf(ex), completedSets = emptyList(), plannedSets = listOf(w, p1))))))
    assertNull(resolveFirstTier0WorkingSetId(listOf(CanvasListItem.SectionItem(sampleActiveDraftSection("s1", exercises = listOf(ex), completedSets = emptyList(), plannedSets = listOf(w))))))
    assertNull(resolveFirstTier0WorkingSetId(listOf(CanvasListItem.SectionItem(sampleActiveDraftSection("s1", exercises = listOf(ex), completedSets = listOf(c1), plannedSets = listOf(p1.copy(setId = "set_p2")))))))

    var uiState by mutableStateOf(buildDraftState(0, isEffortLocked = false, effortCascadeToken = 0, tier0NoBaseline = true, includeWarmupSet = true, includeWorkingSet = false))
    composeRule.setContent { ActiveWorkoutContent(state = uiState, onEvent = {}) }
    uiState = buildDraftState(0, isEffortLocked = true, effortCascadeToken = 1, tier0NoBaseline = true, includeWarmupSet = true, includeWorkingSet = false)
    composeRule.mainClock.advanceTimeBy(500L); composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_tier0_tooltip_dex_1").assertDoesNotExist()
    uiState = buildDraftState(0, isEffortLocked = true, effortCascadeToken = 2, tier0NoBaseline = true, includeWarmupSet = true, includeWorkingSet = true)
    composeRule.mainClock.advanceTimeBy(500L); composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_tier0_tooltip_dex_1").assertIsDisplayed()
  }

  @Test
  fun completingLastSetOfBwSection_removesSectionHeaderAndMissingBwBannerCleanly() {
    val bwSet = sampleActiveDraftSet("set_bw_1", exerciseId = "ex_bw", exerciseCanonicalName = "Pullup", exerciseVersionId = "v1", plannedAnchor = 0.0)
    val ex2Set = sampleActiveDraftSet("set_2_1", draftExerciseId = "dex_2", exerciseId = "ex_2", exerciseCanonicalName = "Bench", exerciseVersionId = "v2", plannedAnchor = 135.0)
    val sec1 = sampleActiveDraftSection("sec_1", sortOrder = 0, exercises = listOf(sampleActiveDraftExercise(exerciseId = "ex_bw", exerciseVersionId = "v1", canonicalName = "Pullup", restSecondsEffective = 90, bodyweightFraction = 1.0, sets = listOf(bwSet))))
    val sec2 = sampleActiveDraftSection("sec_2", sortOrder = 1, exercises = listOf(sampleActiveDraftExercise("dex_2", "ex_2", "v2", "Bench", restSecondsEffective = 90, sets = listOf(ex2Set))))
    fun stateWith(s1: ActiveDraftSectionItem, completedCount: Int) = ActiveWorkoutUiMapper.map(
      sampleActiveDraftState("draft_bw", originLocalDate = LocalDate.of(2026, 2, 1), effortSlider = 3, isEffortLocked = true, completedSetRowsCount = completedCount, totalSetRowsCount = 2, totalCompletedExercises = completedCount, totalCompletedReps = completedCount * 8, sections = listOf(s1, sec2), missingBodyweightForRelativeExercise = true),
      TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags(),
    )
    var uiState by mutableStateOf(stateWith(sec1, 0))
    composeRule.setContent { ActiveWorkoutContent(state = uiState, onEvent = {}) }
    composeRule.onNodeWithTag("workout_section_sec_1_header").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_missing_bw_banner"))
    composeRule.onNodeWithTag("workout_missing_bw_banner").assertIsDisplayed()

    val doneSet = bwSet.copy(isCompleted = true, actualAnchor = 0.0, actualReactive = 8, completedAtUtc = 1_000L)
    uiState = stateWith(sec1.copy(exercises = listOf(sec1.exercises.single().copy(sets = listOf(doneSet))), completedSets = listOf(doneSet), plannedSets = emptyList()), 1)
    composeRule.mainClock.advanceTimeBy(500L); composeRule.waitForIdle()
    composeRule.onNodeWithTag("workout_section_sec_1_header").assertDoesNotExist()
    composeRule.onNodeWithTag("workout_missing_bw_banner").assertDoesNotExist()
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_section_sec_2_header"))
    composeRule.onNodeWithTag("workout_section_sec_2_header").assertIsDisplayed()
  }
}
