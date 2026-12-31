package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SetMetricEffortRangeScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildSetAndExercise(
    warmup: Boolean = false,
    tier: Int = 2,
    plannedAnchor: Double? = 85.0,
    plannedReactive: Int? = 6,
    rangeMin: Int? = 4,
    rangeMax: Int? = 8,
    duration: Boolean = false,
    unilateral: Boolean = false,
  ): Pair<ActiveDraftSetItem, ActiveDraftExerciseItem> {
    val station = StationSnapshot(incrementStep = 5.0, inputUnit = InputUnit.LB)
    val profile = if (duration) {
      MeasurementProfile.P01.copy(reactiveDimension = ReactiveDimension.DURATION)
    } else {
      MeasurementProfile.P01
    }
    val set = ActiveDraftSetItem(
      setId = "set_1",
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseCanonicalName = if (duration) "Plank" else "Bench Press",
      exerciseVersionId = "v1",
      sequenceIndex = 0,
      isCompleted = false,
      plannedAnchor = plannedAnchor,
      plannedReactive = plannedReactive,
      targetReactiveMin = rangeMin,
      targetReactiveMax = rangeMax,
      isUnilateralSplit = unilateral,
      plannedReactiveLeft = if (unilateral) plannedReactive else null,
      plannedReactiveRight = if (unilateral) plannedReactive else null,
      predictionTier = tier,
      attributes = SetAttributes(warmup = warmup),
      stationSnapshot = station,
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "v1",
      canonicalName = set.exerciseCanonicalName,
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = profile,
      sets = listOf(set),
    )
    return set to ex
  }

  @Test
  fun preLockEffortRange_disablesHoldToLog_updatesPreviewAndEmitsRangeOnSaveTarget() {
    val (set, ex) = buildSetAndExercise(rangeMin = 4, rangeMax = 8, unilateral = true)
    var modalState by mutableStateOf(
      SetEntryUiMapper.buildMetricEditor(
        set = set,
        exercise = ex,
        isCustomAchievedCompletion = false,
        initialField = MetricTargetField.REACTIVE,
        isEffortLocked = false,
      ),
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent {
      SetMetricEditorModal(state = modalState, onEvent = { events += it })
    }

    // Hold to Log disabled pre-lock; symmetric L/R range header & steppers visible
    composeRule.onNodeWithTag("entry_metric_hold_to_log").assertIsNotEnabled()
    composeRule.onNodeWithText("L/R REPS RANGE").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_reactive_min_input", useUnmergedTree = true).assertTextContains("4")
    composeRule.onNodeWithTag("entry_reactive_max_input", useUnmergedTree = true).assertTextContains("8")
    composeRule.onNodeWithTag("entry_reactive_effort_preview").performScrollTo()
      .assertTextContains("Effort preview: 85 lb × 6 reps")

    // Step max 8 -> 9 dispatches RequestEffortPreview with targetReactiveMin=4, targetReactiveMax=9
    composeRule.onNodeWithTag("entry_reactive_max_plus", useUnmergedTree = true).performScrollTo().performClick()
    val rangeReq = events.last() as SetEntryUiEvent.RequestEffortPreview
    assertEquals(4, rangeReq.targetReactiveMin)
    assertEquals(9, rangeReq.targetReactiveMax)
    assertFalse(rangeReq.isAnchorManual)
    assertFalse(rangeReq.isReactiveManual)

    // Edit Anchor -> switches to Cell 2 Est. line and dispatches preview with manual Anchor + range
    composeRule.onNodeWithTag("entry_load_minus").performScrollTo().performClick()
    val cell2Req = events.last() as SetEntryUiEvent.RequestEffortPreview
    assertTrue(cell2Req.isAnchorManual)
    assertFalse(cell2Req.isReactiveManual)
    assertEquals(80.0, cell2Req.anchorValue!!, 0.01)
    assertEquals(4, cell2Req.targetReactiveMin)
    assertEquals(9, cell2Req.targetReactiveMax)

    modalState = modalState.copy(
      effortPreview = MetricEffortPreviewUi(cell2Req.requestId, anchor = 80.0, reactive = 12),
    )
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("entry_reactive_effort_preview").performScrollTo()
      .assertTextContains("Est. 12 reps @ 80 lb")

    // Save Target emits targetReactiveMin=4, targetReactiveMax=9 and pinAnchor=true, pinReactive=false
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val saved = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertEquals(4, saved.targetReactiveMin)
    assertEquals(9, saved.targetReactiveMax)
    assertTrue(saved.pinAnchor)
    assertFalse(saved.pinReactive)
  }

  @Test
  fun toggleBetweenEffortAndManual_warmupHidesToggle_tier0ShowsNoBaselineOnAnchorOnly() {
    val (warmupSet, warmupEx) = buildSetAndExercise(warmup = true)
    val warmupState = SetEntryUiMapper.buildMetricEditor(
      warmupSet, warmupEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = false,
    )
    val (tier0Set, tier0Ex) = buildSetAndExercise(tier = 0, plannedAnchor = null, plannedReactive = 8, rangeMin = 8, rangeMax = 12)
    val tier0State = SetEntryUiMapper.buildMetricEditor(
      tier0Set, tier0Ex, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = false,
    )
    val (calSet, calEx) = buildSetAndExercise(tier = 2, plannedAnchor = 85.0, plannedReactive = 6, rangeMin = 4, rangeMax = 8)
    val calState = SetEntryUiMapper.buildMetricEditor(
      calSet, calEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.REACTIVE, isEffortLocked = false,
    )
    var mode by mutableStateOf(0)
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent {
      val s = when (mode) {
        0 -> warmupState
        1 -> tier0State
        else -> calState
      }
      SetMetricEditorModal(state = s, onEvent = { events += it })
    }

    // Q11: Warmup hides [Effort | Manual] toggle on both cards and renders discrete reps
    composeRule.onNodeWithTag("entry_anchor_mode_toggle").assertDoesNotExist()
    composeRule.onNodeWithTag("entry_reactive_mode_toggle").assertDoesNotExist()
    composeRule.onNodeWithTag("entry_reactive_range_card").assertDoesNotExist()

    // Tier-0: Anchor shows No baseline, Reactive keeps [Effort | Manual] toggle & range
    mode = 1
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("entry_anchor_no_baseline").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_reactive_mode_toggle").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_reactive_effort_preview").assertDoesNotExist()

    // Calibrated pre-lock: switching Reactive Effort -> Manual switches range to discrete + emits Cell 3 preview
    mode = 2
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("entry_reactive_manual_option").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_reactive_range_card").assertDoesNotExist()
    composeRule.onNodeWithTag("entry_field_reactive").performScrollTo().assertTextContains("6")
    val cell3Req = events.last() as SetEntryUiEvent.RequestEffortPreview
    assertFalse(cell3Req.isAnchorManual)
    assertTrue(cell3Req.isReactiveManual)
    assertEquals(6, cell3Req.reactiveValue)
    assertNull(cell3Req.targetReactiveMin)
  }

  @Test
  @Config(sdk = [35], qualifiers = "w344dp-h760dp-xxhdpi")
  fun folded344dpDurationRangeSteppersFitInsideViewportAndValidateMmSs() {
    val (durSet, durEx) = buildSetAndExercise(duration = true, rangeMin = 45, rangeMax = 60, plannedReactive = 50)
    val durState = SetEntryUiMapper.buildMetricEditor(
      durSet, durEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.REACTIVE, isEffortLocked = false,
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent { SetMetricEditorModal(state = durState, onEvent = { events += it }) }

    listOf(
      "entry_reactive_min_minus", "entry_reactive_min_input", "entry_reactive_min_plus",
      "entry_reactive_max_minus", "entry_reactive_max_input", "entry_reactive_max_plus",
    ).forEach { tag ->
      val bounds = composeRule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo()
        .fetchSemanticsNode().boundsInRoot
      val rightDp = with(composeRule.density) { bounds.right.toDp() }
      assertTrue("$tag right=$rightDp exceeds 344dp", rightDp <= 344.5.dp)
    }

    composeRule.onNodeWithTag("entry_reactive_min_input", useUnmergedTree = true)
      .performScrollTo().performTextReplacement("1:15")
    composeRule.onNodeWithTag("entry_reactive_max_input", useUnmergedTree = true)
      .performScrollTo().performTextReplacement("1:00")
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    composeRule.onNodeWithTag("entry_metric_error").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("entry_reactive_max_plus", useUnmergedTree = true).performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_reactive_max_plus", useUnmergedTree = true).performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_reactive_max_plus", useUnmergedTree = true).performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_reactive_max_plus", useUnmergedTree = true).performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val saved = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertEquals(75, saved.targetReactiveMin)
    assertEquals(80, saved.targetReactiveMax)
  }
}
