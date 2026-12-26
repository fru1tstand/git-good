package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SetEntryModalsScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun sampleSetAndExercise(
    isBodyweightRelative: Boolean = false,
    isUnilateralSplit: Boolean = false,
    attributes: SetAttributes = SetAttributes(),
  ): Pair<ActiveDraftSetItem, ActiveDraftExerciseItem> {
    val station = StationSnapshot(incrementStep = 5.0, inputUnit = InputUnit.LB)
    val set = ActiveDraftSetItem(
      setId = "set_1",
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseCanonicalName = "Pull-Up",
      exerciseVersionId = "ex_1_v1",
      sequenceIndex = 0,
      isCompleted = false,
      plannedAnchor = 50.0,
      plannedReactive = 10,
      isUnilateralSplit = isUnilateralSplit,
      actualReactiveLeft = if (isUnilateralSplit) 8 else null,
      actualReactiveRight = if (isUnilateralSplit) 7 else null,
      stationSnapshot = station,
      attributes = attributes,
      note = "Initial cue",
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "ex_1_v1",
      canonicalName = "Pull-Up",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile(
        AnchorDimension.LOAD,
        AnchorUnitClass.MASS_KG,
        ReactiveDimension.REPS,
      ),
      isBodyweightRelative = isBodyweightRelative,
      sets = listOf(set),
    )
    return set to ex
  }

  @Test
  fun metricEditorOmitsNumpadShowsAchievedRepsAndAcceptsPresetsAndSteppers() {
    val (set, ex) = sampleSetAndExercise()
    val state = SetEntryUiMapper.buildMetricEditor(
      set = set,
      exercise = ex,
      isCustomAchievedCompletion = true,
      initialField = MetricTargetField.REACTIVE,
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent {
      SetMetricEditorModal(state = state, onEvent = { events += it })
    }

    composeRule.onNodeWithTag("entry_metric_numpad").assertDoesNotExist()
    composeRule.onNodeWithText("ACHIEVED REPS").performScrollTo().assertIsDisplayed()

    // Select preset "0" and Hold to Log -> 0 reps saved
    composeRule.onNodeWithTag("entry_rep_preset_0").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_reactive").assertTextContains("0")
    composeRule.onNodeWithTag("entry_metric_hold_to_log").performTouchInput { longClick() }
    val zeroSave = events.last() as SetEntryUiEvent.SaveMetrics
    assertEquals(0, zeroSave.reactiveValue)
    assertTrue(zeroSave.isCustomAchievedCompletion)

    // Step load up (+5) and reps up (+1) via flanked steppers
    composeRule.onNodeWithTag("entry_load_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_reps_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_metric_hold_to_log").performTouchInput { longClick() }
    val steppedSave = events.last() as SetEntryUiEvent.SaveMetrics
    assertEquals(55.0, steppedSave.anchorValue!!, 0.001)
    assertEquals(1, steppedSave.reactiveValue)
  }

  @Test
  fun metricEditorClampsNonBwLoadAtZeroAndAllowsNegativeBwLoadWithUnilateralSplit() {
    val (baseSet, baseEx) = sampleSetAndExercise(isBodyweightRelative = false)
    val nonBwZeroSet = baseSet.copy(plannedAnchor = 0.0)
    val nonBwState = SetEntryUiMapper.buildMetricEditor(
      set = nonBwZeroSet,
      exercise = baseEx.copy(sets = listOf(nonBwZeroSet)),
      isCustomAchievedCompletion = false,
      initialField = MetricTargetField.ANCHOR,
    )
    val (bwBaseSet, bwEx) = sampleSetAndExercise(isBodyweightRelative = true, isUnilateralSplit = true)
    val bwZeroSet = bwBaseSet.copy(plannedAnchor = 0.0)
    val bwState = SetEntryUiMapper.buildMetricEditor(
      set = bwZeroSet,
      exercise = bwEx.copy(sets = listOf(bwZeroSet)),
      isCustomAchievedCompletion = false,
      initialField = MetricTargetField.ANCHOR,
    )
    val events = mutableListOf<SetEntryUiEvent>()
    var useBw by mutableStateOf(false)

    composeRule.setContent {
      SetMetricEditorModal(
        state = if (useBw) bwState else nonBwState,
        onEvent = { events += it },
      )
    }

    // Non-bodyweight exercise clamps load at 0 when stepping minus
    composeRule.onNodeWithTag("entry_load_minus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_anchor").assertTextContains("0")

    // Bodyweight-relative exercise allows negative anchor and exposes paired L/R steppers
    useBw = true
    composeRule.onNodeWithTag("entry_load_minus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_left", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_left_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_right_minus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()

    val saved = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertEquals(-5.0, saved.anchorValue!!, 0.001)
    assertEquals(9, saved.leftReactive)
    assertEquals(6, saved.rightReactive)
    assertTrue(saved.pinAnchor)
    assertTrue(saved.pinReactive)
  }

  @Test
  fun incompleteSetExposesSaveTargetWithImplicitPinAndHoldToLogAndShortfallBadge() {
    val (set, ex) = sampleSetAndExercise()
    val state = SetEntryUiMapper.buildMetricEditor(
      set = set,
      exercise = ex,
      isCustomAchievedCompletion = false,
      initialField = MetricTargetField.REACTIVE,
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent {
      SetMetricEditorModal(state = state, onEvent = { events += it })
    }

    // Decrease reps below planned (10 -> 9) -> auto [F] shortfall badge appears
    composeRule.onNodeWithTag("entry_reps_minus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_auto_failure_badge").performScrollTo().assertIsDisplayed()

    // Save Target dispatches SavePlannedTarget with pinReactive = true, pinAnchor = false
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val planned = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertEquals(9, planned.reactiveValue)
    assertTrue(planned.pinReactive)
    assertTrue(!planned.pinAnchor)

    // Hold to Log completes set with custom achieved metrics
    composeRule.onNodeWithTag("entry_metric_hold_to_log").performTouchInput { longClick() }
    val logged = events.last() as SetEntryUiEvent.SaveMetrics
    assertTrue(logged.isCustomAchievedCompletion)
    assertEquals(9, logged.reactiveValue)
  }

  @Test
  fun attributesPopoverExposesManualFailureOverrideAndCutShortAndNoteModalSaves() {
    val (set, ex) = sampleSetAndExercise(
      attributes = SetAttributes(failure = true),
    )
    val attrState = SetEntryUiMapper.buildAttributesPopover(set, ex)
    val noteState = SetEntryUiMapper.buildNoteEditor(set, ex)
    val events = mutableListOf<SetEntryUiEvent>()
    var showNote by mutableStateOf(false)

    composeRule.setContent {
      if (!showNote) {
        SetAttributesPopover(state = attrState, onEvent = { events += it })
      } else {
        SetNoteModal(state = noteState, onEvent = { events += it })
      }
    }

    // Manual [F] Failure override is always toggleable
    composeRule.onNodeWithTag("entry_attr_failure").performScrollTo().performClick()
    assertEquals(SetEntryUiEvent.ToggleAttribute("set_1", SetAttribute.FAILURE), events.last())

    composeRule.onNodeWithTag("entry_attr_warmup").performScrollTo().performClick()
    assertEquals(SetEntryUiEvent.ToggleAttribute("set_1", SetAttribute.WARMUP), events.last())

    composeRule.onNodeWithTag("entry_attr_cut_short").performScrollTo().performClick()
    assertEquals(SetEntryUiEvent.ToggleCutShort("dex_1", true), events.last())

    // Note modal Clear & Save
    showNote = true
    composeRule.onNodeWithTag("entry_note_input").performTextReplacement("Felt strong")
    composeRule.onNodeWithTag("entry_note_save").performClick()
    assertEquals(SetEntryUiEvent.SaveNote("set_1", "Felt strong"), events.last())

    composeRule.onNodeWithTag("entry_note_clear").performClick()
    composeRule.onNodeWithTag("entry_note_save").performClick()
    assertEquals(SetEntryUiEvent.SaveNote("set_1", null), events.last())
  }
}
