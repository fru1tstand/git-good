package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.PaceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
      setId = "set_1", draftExerciseId = "dex_1", exerciseId = "ex_1",
      exerciseCanonicalName = "Pull-Up", exerciseVersionId = "ex_1_v1",
      sequenceIndex = 0, isCompleted = false, plannedAnchor = 50.0, plannedReactive = 10,
      isUnilateralSplit = isUnilateralSplit,
      actualReactiveLeft = if (isUnilateralSplit) 8 else null,
      actualReactiveRight = if (isUnilateralSplit) 7 else null,
      stationSnapshot = station, attributes = attributes,
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1", exerciseId = "ex_1", exerciseVersionId = "ex_1_v1",
      canonicalName = "Pull-Up", restSecondsEffective = 120, stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01,
      bodyweightFraction = if (isBodyweightRelative) 1.0 else 0.0, sets = listOf(set),
    )
    return set to ex
  }

  @Test
  fun metricEditorOmitsNumpadShowsAchievedRepsAndAcceptsPresetsAndSteppers() {
    val (set, ex) = sampleSetAndExercise()
    val state = SetEntryUiMapper.buildMetricEditor(
      set, ex, isCustomAchievedCompletion = true, initialField = MetricTargetField.REACTIVE, isEffortLocked = true,
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent {
      SetMetricEditorModal(state = state, onEvent = { events += it })
    }

    composeRule.onNodeWithTag("entry_metric_numpad").assertDoesNotExist()
    composeRule.onNodeWithTag("entry_open_numpad_anchor").assertDoesNotExist()
    composeRule.onNodeWithTag("entry_open_numpad_reactive").assertDoesNotExist()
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
      nonBwZeroSet, baseEx.copy(sets = listOf(nonBwZeroSet)), isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val (bwBaseSet, bwEx) = sampleSetAndExercise(isBodyweightRelative = true, isUnilateralSplit = true)
    val bwZeroSet = bwBaseSet.copy(plannedAnchor = 0.0)
    val bwState = SetEntryUiMapper.buildMetricEditor(
      bwZeroSet, bwEx.copy(sets = listOf(bwZeroSet)), isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val events = mutableListOf<SetEntryUiEvent>()
    var useBw by mutableStateOf(false)

    composeRule.setContent {
      SetMetricEditorModal(state = if (useBw) bwState else nonBwState, onEvent = { events += it })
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
      set, ex, isCustomAchievedCompletion = false, initialField = MetricTargetField.REACTIVE, isEffortLocked = true,
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent { SetMetricEditorModal(state = state, onEvent = { events += it }) }

    // Decrease reps below planned (10 -> 9) -> button text becomes "Hold to Log · [F]" with zero Auto-lights [F] pill
    composeRule.onNodeWithTag("entry_reps_minus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_auto_failure_badge").assertDoesNotExist()
    composeRule.onNodeWithText("Hold to Log · [F]", useUnmergedTree = true).assertIsDisplayed()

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
  fun attributesPopoverExposesManualFailureOverrideAndCutShort() {
    val (set, ex) = sampleSetAndExercise(
      attributes = SetAttributes(failure = true),
    )
    val attrState = SetEntryUiMapper.buildAttributesPopover(set, ex)
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent {
      SetAttributesPopover(state = attrState, onEvent = { events += it })
    }

    // Manual [F] Failure override is always toggleable
    composeRule.onNodeWithTag("entry_attr_failure").performScrollTo().performClick()
    assertEquals(SetEntryUiEvent.ToggleAttribute("set_1", SetAttribute.FAILURE), events.last())

    composeRule.onNodeWithTag("entry_attr_warmup").performScrollTo().performClick()
    assertEquals(SetEntryUiEvent.ToggleAttribute("set_1", SetAttribute.WARMUP), events.last())

    composeRule.onNodeWithTag("entry_attr_cut_short").performScrollTo().performClick()
    assertEquals(SetEntryUiEvent.ToggleCutShort("dex_1", true), events.last())
  }

  @Test
  fun metricEditorSupportsDirectNumericImeTypingForLoadRepsAndUnilateral() {
    val (baseSet, baseEx) = sampleSetAndExercise()
    val stdState = SetEntryUiMapper.buildMetricEditor(
      baseSet, baseEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val (bwSet, bwEx) = sampleSetAndExercise(isBodyweightRelative = true, isUnilateralSplit = true)
    val bwZeroSet = bwSet.copy(plannedAnchor = 30.0)
    val bwState = SetEntryUiMapper.buildMetricEditor(
      bwZeroSet, bwEx.copy(sets = listOf(bwZeroSet)), isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val events = mutableListOf<SetEntryUiEvent>()
    var useBwUnilateral by mutableStateOf(false)

    composeRule.setContent {
      SetMetricEditorModal(state = if (useBwUnilateral) bwState else stdState, onEvent = { events += it })
    }

    // Focus-only tap on anchor without text change must not mark pinAnchor = true
    composeRule.onNodeWithTag("entry_field_anchor").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_reactive").performScrollTo().performTextReplacement("8.5x")
    composeRule.onNodeWithTag("entry_field_reactive").assertTextContains("85")
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val focusOnlySave = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertFalse(focusOnlySave.pinAnchor)
    assertTrue(focusOnlySave.pinReactive)
    assertEquals(85, focusOnlySave.reactiveValue)

    // Non-numeric sanitization & valid decimal/integer IME replacement
    composeRule.onNodeWithTag("entry_field_anchor").performScrollTo().performTextReplacement("45abc.5")
    composeRule.onNodeWithTag("entry_field_anchor").assertTextContains("45.5")
    composeRule.onNodeWithTag("entry_field_anchor").performTextReplacement("135.5")
    composeRule.onNodeWithTag("entry_field_reactive").performScrollTo().performTextReplacement("12")
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val directSave = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertEquals(135.5, directSave.anchorValue!!, 0.001)
    assertEquals(12, directSave.reactiveValue)
    assertTrue(directSave.pinAnchor && directSave.pinReactive)

    // Bodyweight-relative sign toggle & direct L/R unilateral typing
    useBwUnilateral = true
    composeRule.onNodeWithTag("entry_load_sign_toggle").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_anchor").assertTextContains("-30")
    composeRule.onNodeWithTag("entry_field_left", useUnmergedTree = true).performScrollTo().performTextReplacement("11")
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).performScrollTo().performTextReplacement("10")
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val uniSave = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertEquals(-30.0, uniSave.anchorValue!!, 0.001)
    assertEquals(11, uniSave.leftReactive)
    assertEquals(10, uniSave.rightReactive)
    assertTrue(uniSave.pinAnchor && uniSave.pinReactive)
  }

  @Test
  fun metricEditorSupportsDurationMmSsPaceAndTargetZoneAndLargeSteppers() {
    val station = StationSnapshot(incrementStep = 5.0, largeIncrementStep = 50.0, inputUnit = InputUnit.LB)
    val cardioSet = ActiveDraftSetItem(
      setId = "set_cardio", draftExerciseId = "dex_run", exerciseId = "ex_run",
      exerciseCanonicalName = "Treadmill Run", exerciseVersionId = "ex_run_v1",
      sequenceIndex = 0, isCompleted = false,
      plannedAnchor = 3.218688, // ~8:20 /mi
      plannedReactive = 720, // 12:00
      stationSnapshot = station, targetZone = CardioZone.ZONE_2,
    )
    val cardioEx = ActiveDraftExerciseItem(
      draftExerciseId = "dex_run", exerciseId = "ex_run", exerciseVersionId = "ex_run_v1",
      canonicalName = "Treadmill Run", restSecondsEffective = 60, stationSnapshot = station,
      measurementProfile = MeasurementProfile.P06, defaultLoadMode = LoadMode.WHOLE_BODY,
      bodyweightFraction = 0.0, targetZone = CardioZone.ZONE_2, sets = listOf(cardioSet),
    )
    val state = SetEntryUiMapper.buildMetricEditor(
      cardioSet, cardioEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.REACTIVE, isEffortLocked = true,
    )
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent { SetMetricEditorModal(state = state, onEvent = { events += it }) }

    composeRule.onNodeWithTag("entry_pace_unit_MIN_PER_MILE").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_cardio_zone_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_zone_chip_ZONE_3_4").performClick()
    assertEquals(SetEntryUiEvent.UpdateTargetZone("set_cardio", CardioZone.ZONE_3_4), events.last())

    // Step duration +1m (12:00 -> 13:00) and switch pace unit to min/km
    composeRule.onNodeWithTag("entry_reps_large_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_reactive").assertTextContains("13:00")

    composeRule.onNodeWithTag("entry_field_anchor").performScrollTo().performTextReplacement("8:00")
    composeRule.onNodeWithTag("entry_metric_hold_to_log").performTouchInput { longClick() }
    val saved = events.last() as SetEntryUiEvent.SaveMetrics
    assertEquals(780, saved.reactiveValue)
    assertEquals(CardioZone.ZONE_3_4, saved.targetZone)
    assertEquals(PaceUnit.MIN_PER_MILE.paceSecondsToSpeedMps(480.0), saved.anchorValue!!, 0.01)
  }

  @Test
  fun metricEditorButtonsClearFocusAndInputsHaveNarrowBounds() {
    val (set, ex) = sampleSetAndExercise()
    val stdState = SetEntryUiMapper.buildMetricEditor(
      set, ex, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val (uniSet, uniEx) = sampleSetAndExercise(isBodyweightRelative = true, isUnilateralSplit = true)
    val uniState = SetEntryUiMapper.buildMetricEditor(
      uniSet, uniEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    var useUnilateral by mutableStateOf(false)

    composeRule.setContent {
      SetMetricEditorModal(state = if (useUnilateral) uniState else stdState, onEvent = {})
    }

    val anchorNode = composeRule.onNodeWithTag("entry_field_anchor").performScrollTo()
    val anchorWidthDp = with(composeRule.density) { anchorNode.fetchSemanticsNode().boundsInRoot.width.toDp() }
    assertTrue("anchorWidthDp=$anchorWidthDp", anchorWidthDp >= 55.5.dp && anchorWidthDp <= 148.5.dp)

    anchorNode.performClick()
    anchorNode.assertIsFocused()
    composeRule.onNodeWithTag("entry_load_plus").performScrollTo().performClick()
    anchorNode.assertIsNotFocused()

    // Re-focusing anchor via semantics RequestFocus (avoids Robolectric double-tap Magnifier crash) and clearing via step minus
    anchorNode.performSemanticsAction(SemanticsActions.RequestFocus)
    anchorNode.assertIsFocused()
    composeRule.onNodeWithTag("entry_load_minus").performScrollTo().performClick()
    anchorNode.assertIsNotFocused()

    val reactiveNode = composeRule.onNodeWithTag("entry_field_reactive").performScrollTo()
    val reactiveWidthDp = with(composeRule.density) { reactiveNode.fetchSemanticsNode().boundsInRoot.width.toDp() }
    assertTrue(reactiveWidthDp >= 47.5.dp && reactiveWidthDp <= 68.5.dp)

    reactiveNode.performSemanticsAction(SemanticsActions.RequestFocus)
    reactiveNode.assertIsFocused()
    composeRule.onNodeWithTag("entry_reps_plus").performScrollTo().performClick()
    reactiveNode.assertIsNotFocused()

    reactiveNode.performSemanticsAction(SemanticsActions.RequestFocus)
    reactiveNode.assertIsFocused()
    composeRule.onNodeWithTag("entry_rep_preset_0").performScrollTo().performClick()
    reactiveNode.assertIsNotFocused()

    useUnilateral = true
    val leftNode = composeRule.onNodeWithTag("entry_field_left", useUnmergedTree = true).performScrollTo()
    val leftWidthDp = with(composeRule.density) { leftNode.fetchSemanticsNode().boundsInRoot.width.toDp() }
    assertTrue("leftWidthDp=$leftWidthDp", leftWidthDp >= 31.5.dp && leftWidthDp <= 52.5.dp)
    leftNode.performClick()
    leftNode.assertIsFocused()
    composeRule.onNodeWithTag("entry_left_plus").performScrollTo().performClick()
    leftNode.assertIsNotFocused()
  }

  @Test
  fun metricEditorDisplaysColoredSetTypePillsAndLiveBwEffHint() {
    val (plainSet, plainEx) = sampleSetAndExercise(attributes = SetAttributes())
    val plainState = SetEntryUiMapper.buildMetricEditor(
      plainSet, plainEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR,
    )
    val (bwSetBase, bwExBase) = sampleSetAndExercise(
      isBodyweightRelative = true,
      attributes = SetAttributes(warmup = true, dropSet = true, failure = true, restPause = true, finisher = true),
    )
    val bwSet = bwSetBase.copy(plannedAnchor = 0.0)
    val bwState = SetEntryUiMapper.buildMetricEditor(
      bwSet, bwExBase.copy(sets = listOf(bwSet)), isCustomAchievedCompletion = false,
      initialField = MetricTargetField.ANCHOR, bwEffKg = 80.0,
    )
    var showBw by mutableStateOf(false)

    composeRule.setContent {
      SetMetricEditorModal(state = if (showBw) bwState else plainState, onEvent = {})
    }

    composeRule.onNodeWithTag("entry_metric_set_number").assertTextContains("Set 1")
    composeRule.onNodeWithTag("entry_metric_type_pill_warmup").assertDoesNotExist()
    composeRule.onNodeWithTag("entry_bw_eff_hint").assertDoesNotExist()

    showBw = true
    composeRule.onNodeWithTag("entry_metric_type_pill_warmup").assertIsDisplayed()
    composeRule.onNodeWithTag("entry_metric_type_pill_drop").assertIsDisplayed()
    composeRule.onNodeWithTag("entry_metric_type_pill_failure").assertIsDisplayed()
    composeRule.onNodeWithTag("entry_metric_type_pill_rest_pause").assertIsDisplayed()
    composeRule.onNodeWithTag("entry_metric_type_pill_finisher").assertIsDisplayed()
    composeRule.onNodeWithTag("entry_bw_eff_hint").performScrollTo().assertTextContains("(176.4 lb)")

    composeRule.onNodeWithTag("entry_load_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_bw_eff_hint").assertTextContains("(181.4 lb)")
  }

  @Test
  @Config(sdk = [35], qualifiers = "w344dp-h760dp-xxhdpi")
  fun uniform44dpFlankingSteppersAndNoClippingAt344dpFoldedWidth() {
    val station = StationSnapshot(incrementStep = 5.0, largeIncrementStep = 45.0, inputUnit = InputUnit.LB)
    val durationProfile = MeasurementProfile.P01.copy(reactiveDimension = ReactiveDimension.DURATION)
    val set4 = ActiveDraftSetItem(
      setId = "set_344", draftExerciseId = "dex_1", exerciseId = "ex_1",
      exerciseCanonicalName = "Plank", exerciseVersionId = "v1",
      sequenceIndex = 0, isCompleted = false, plannedAnchor = 135.5, plannedReactive = 630,
      stationSnapshot = station, largeIncrementStep = 45.0,
    )
    val ex4 = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1", exerciseId = "ex_1", exerciseVersionId = "v1",
      canonicalName = "Plank", restSecondsEffective = 90, stationSnapshot = station,
      measurementProfile = durationProfile, bodyweightFraction = 1.0, sets = listOf(set4),
    )
    val fourBtnState = SetEntryUiMapper.buildMetricEditor(
      set4, ex4, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val uniState = SetEntryUiMapper.buildMetricEditor(
      set4.copy(isUnilateralSplit = true, plannedReactiveLeft = 630, plannedReactiveRight = 630),
      ex4, isCustomAchievedCompletion = false, initialField = MetricTargetField.LEFT_REACTIVE, isEffortLocked = true,
    )
    var useUnilateral by mutableStateOf(false)

    composeRule.setContent {
      SetMetricEditorModal(state = if (useUnilateral) uniState else fourBtnState, onEvent = {})
    }

    fun assertButton38dpAndInside344dp(tag: String) {
      val bounds = composeRule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().fetchSemanticsNode().boundsInRoot
      val w = with(composeRule.density) { bounds.width.toDp() }
      val h = with(composeRule.density) { bounds.height.toDp() }
      val rightDp = with(composeRule.density) { bounds.right.toDp() }
      assertTrue("$tag width=$w expected ~38dp", w in 37.5.dp..38.5.dp)
      assertTrue("$tag height=$h expected ~38dp", h in 37.5.dp..38.5.dp)
      assertTrue("$tag right=$rightDp exceeds 344dp", rightDp <= 344.5.dp)
    }

    listOf(
      "entry_load_large_minus", "entry_load_minus", "entry_load_plus", "entry_load_large_plus",
      "entry_reps_large_minus", "entry_reps_minus", "entry_reps_plus", "entry_reps_large_plus",
    ).forEach(::assertButton38dpAndInside344dp)

    val loadMinusRight = composeRule.onNodeWithTag("entry_load_minus").fetchSemanticsNode().boundsInRoot.right
    val loadFieldBounds = composeRule.onNodeWithTag("entry_field_anchor").fetchSemanticsNode().boundsInRoot
    val loadPlusLeft = composeRule.onNodeWithTag("entry_load_plus").fetchSemanticsNode().boundsInRoot.left
    assertTrue(loadMinusRight <= loadFieldBounds.left + 1f)
    assertTrue(loadFieldBounds.right <= loadPlusLeft + 1f)

    useUnilateral = true
    listOf("entry_left_minus", "entry_left_plus", "entry_right_minus", "entry_right_plus")
      .forEach(::assertButton38dpAndInside344dp)
    val leftPlusBounds = composeRule.onNodeWithTag("entry_left_plus", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val leftPlusRight = leftPlusBounds.right
    val chainBounds = composeRule.onNodeWithTag("entry_lr_chain_toggle", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val rightMinusLeft = composeRule.onNodeWithTag("entry_right_minus", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
    assertTrue("Left+ ($leftPlusRight) must precede chain (${chainBounds.left})", leftPlusRight <= chainBounds.left + 1f)
    assertTrue("Chain (${chainBounds.right}) must precede Right- ($rightMinusLeft)", chainBounds.right <= rightMinusLeft + 1f)
    val chainHeightDp = with(composeRule.density) { chainBounds.height.toDp() }
    val leftPlusHeightDp = with(composeRule.density) { leftPlusBounds.height.toDp() }
    assertTrue("Chain height ($chainHeightDp) must match stepper height ($leftPlusHeightDp)", kotlin.math.abs(chainHeightDp.value - leftPlusHeightDp.value) <= 1.0f)
  }

  @Test
  fun tier0NullAnchorDefaultsToZeroOnWeightAndEmptyOnSpeed_andLrChainSyncsAndUnlocks() {
    val (baseSet, baseEx) = sampleSetAndExercise()
    val tier0Weight = SetEntryUiMapper.buildMetricEditor(
      baseSet.copy(plannedAnchor = null), baseEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR,
    )
    assertEquals("0", tier0Weight.initialAnchorText)

    val speedEx = baseEx.copy(measurementProfile = MeasurementProfile.P06)
    val tier0Speed = SetEntryUiMapper.buildMetricEditor(
      baseSet.copy(plannedAnchor = null), speedEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR,
    )
    assertEquals("", tier0Speed.initialAnchorText)

    val uniEqualSet = baseSet.copy(
      isUnilateralSplit = true, plannedReactive = 8, plannedReactiveLeft = 8, plannedReactiveRight = 8,
    )
    val uniState = SetEntryUiMapper.buildMetricEditor(
      uniEqualSet, baseEx.copy(sets = listOf(uniEqualSet)), isCustomAchievedCompletion = false, initialField = MetricTargetField.LEFT_REACTIVE, isEffortLocked = true,
    )
    val events = mutableListOf<SetEntryUiEvent>()
    composeRule.setContent { SetMetricEditorModal(state = uniState, onEvent = { events += it }) }

    // Starts chained (L == R == 8): stepping Left updates Right to 9 too
    composeRule.onNodeWithTag("entry_left_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).assertTextContains("9")

    // Unchain -> stepping Right updates Right only (9 -> 11)
    composeRule.onNodeWithTag("entry_lr_chain_toggle").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_right_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_right_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_left", useUnmergedTree = true).assertTextContains("9")
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).assertTextContains("11")

    // Re-chain when unequal -> both sync to max(9, 11) = 11
    composeRule.onNodeWithTag("entry_lr_chain_toggle").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_left", useUnmergedTree = true).assertTextContains("11")
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).assertTextContains("11")
  }

  @Test
  fun metricEditorDisplaysEffortManualResetBadgesTier0NoBaselineAndOneWayLockedCoupling() {
    val (baseSet, baseEx) = sampleSetAndExercise()
    val tier0State = SetEntryUiMapper.buildMetricEditor(
      baseSet.copy(plannedAnchor = null, predictionTier = 0), baseEx,
      isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR,
    )
    var editorState by mutableStateOf(tier0State)
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent { SetMetricEditorModal(state = editorState, onEvent = { events += it }) }

    // Q10: Tier-0 uncalibrated shows muted No baseline pill on Anchor; Reactive keeps [Effort | Manual] toggle
    composeRule.onNodeWithTag("entry_anchor_no_baseline").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_reactive_mode_toggle").performScrollTo().assertIsDisplayed()

    // Q6 & Q7: Locked Effort calibrated set -> [Effort | Manual] toggle on both cards; editing Anchor requests preview
    editorState = SetEntryUiMapper.buildMetricEditor(
      baseSet.copy(predictionTier = 1), baseEx,
      isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR,
      isEffortLocked = true,
    )
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("entry_anchor_effort_option").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_reactive_effort_option").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("entry_load_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_anchor_manual_option").performScrollTo().assertIsDisplayed()
    val previewReq = events.last() as SetEntryUiEvent.RequestEffortPreview
    assertTrue(previewReq.isAnchorManual)
    assertFalse(previewReq.isReactiveManual)

    // Delivering preview lowers reps 10 -> 8 without marking Reps manual or flashing Auto-lights [F]
    editorState = editorState.copy(
      effortPreview = MetricEffortPreviewUi(previewReq.requestId, anchor = 55.0, reactive = 8),
    )
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("entry_field_reactive").performScrollTo().assertTextContains("8")
    composeRule.onNodeWithTag("entry_reactive_effort_option").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_auto_failure_badge").assertDoesNotExist()

    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val saveAfterAnchor = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertTrue(saveAfterAnchor.pinAnchor)
    assertFalse(saveAfterAnchor.pinReactive)

    // Tapping Effort on Anchor dispatches RequestEffortPreview(isAnchorManual = false) and Save emits unpinAnchor = true
    composeRule.onNodeWithTag("entry_anchor_effort_option").performScrollTo().performClick()
    val resetReq = events.last() as SetEntryUiEvent.RequestEffortPreview
    assertFalse(resetReq.isAnchorManual)
    composeRule.onNodeWithTag("entry_anchor_effort_option").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val saveAfterReset = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertFalse(saveAfterReset.pinAnchor)
    assertTrue(saveAfterReset.unpinAnchor)

    // Editing ONLY Reps on an already-Weight-pinned set must send pinAnchor = false, pinReactive = true, and NEVER request Anchor preview
    val eventsBeforeReps = events.size
    editorState = SetEntryUiMapper.buildMetricEditor(
      baseSet.copy(predictionTier = 1, isAnchorPinned = true), baseEx,
      isCustomAchievedCompletion = false, initialField = MetricTargetField.REACTIVE,
      isEffortLocked = true,
    )
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("entry_anchor_manual_option").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_reps_minus").performScrollTo().performClick()
    assertTrue(events.drop(eventsBeforeReps).none { it is SetEntryUiEvent.RequestEffortPreview })
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val repsOnlySave = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertFalse(repsOnlySave.pinAnchor)
    assertTrue(repsOnlySave.pinReactive)
  }
}
