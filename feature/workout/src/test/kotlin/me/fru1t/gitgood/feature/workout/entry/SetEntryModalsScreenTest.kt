package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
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
  fun metricEditorAcceptsZeroAndOver30Reps120() {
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

    // Enter 0 reps
    composeRule.onNodeWithTag("numpad_clear").performScrollTo().performClick()
    composeRule.onNodeWithTag("numpad_key_0").performScrollTo().performClick()
    composeRule.onNodeWithTag("numpad_confirm").performScrollTo().performClick()
    val zeroSave = events.last() as SetEntryUiEvent.SaveMetrics
    assertEquals(0, zeroSave.reactiveValue)
    assertTrue(zeroSave.isCustomAchievedCompletion)

    // Enter 120 reps (> 30)
    composeRule.onNodeWithTag("numpad_clear").performScrollTo().performClick()
    composeRule.onNodeWithTag("numpad_key_1").performScrollTo().performClick()
    composeRule.onNodeWithTag("numpad_key_2").performScrollTo().performClick()
    composeRule.onNodeWithTag("numpad_key_0").performScrollTo().performClick()
    composeRule.onNodeWithTag("numpad_confirm").performScrollTo().performClick()
    val highRepSave = events.last() as SetEntryUiEvent.SaveMetrics
    assertEquals(120, highRepSave.reactiveValue)
  }

  @Test
  fun metricEditorAllowsNegativeAnchorOnlyForBodyweightRelativeAndSupportsUnilateralSplit() {
    val (nonBwSet, nonBwEx) = sampleSetAndExercise(isBodyweightRelative = false)
    val nonBwState = SetEntryUiMapper.buildMetricEditor(
      set = nonBwSet,
      exercise = nonBwEx,
      isCustomAchievedCompletion = false,
      initialField = MetricTargetField.ANCHOR,
    )
    val (bwSet, bwEx) = sampleSetAndExercise(isBodyweightRelative = true, isUnilateralSplit = true)
    val bwState = SetEntryUiMapper.buildMetricEditor(
      set = bwSet,
      exercise = bwEx,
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

    // Non-bodyweight exercise hides sign toggle
    composeRule.onNodeWithTag("numpad_sign").assertDoesNotExist()

    // Bodyweight-relative exercise shows sign toggle and paired L/R fields; Save Target pins changed anchor
    useBw = true
    composeRule.onNodeWithTag("numpad_sign").performScrollTo().assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("entry_field_left").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_field_right").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()

    val saved = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertEquals(-50.0, saved.anchorValue!!, 0.001)
    assertEquals(8, saved.leftReactive)
    assertEquals(7, saved.rightReactive)
    assertTrue(saved.pinAnchor)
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
