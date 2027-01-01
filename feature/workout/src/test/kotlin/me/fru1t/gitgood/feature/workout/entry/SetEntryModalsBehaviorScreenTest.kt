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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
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
class SetEntryModalsBehaviorScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun metricEditorButtonsClearFocusAndInputsHaveNarrowBounds() {
    val (set, ex) = sampleEntrySetAndExercise()
    val stdState = SetEntryUiMapper.buildMetricEditor(
      set, ex, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR, isEffortLocked = true,
    )
    val (uniSet, uniEx) = sampleEntrySetAndExercise(isBodyweightRelative = true, isUnilateralSplit = true)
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
    val (plainSet, plainEx) = sampleEntrySetAndExercise(attributes = SetAttributes())
    val plainState = SetEntryUiMapper.buildMetricEditor(
      plainSet, plainEx, isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR,
    )
    val (bwSetBase, bwExBase) = sampleEntrySetAndExercise(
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
    val set4 = sampleActiveDraftSet(
      setId = "set_344", exerciseCanonicalName = "Plank", exerciseVersionId = "v1",
      plannedAnchor = 135.5, plannedReactive = 630, stationSnapshot = station,
    )
    val ex4 = sampleActiveDraftExercise(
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
    val (baseSet, baseEx) = sampleEntrySetAndExercise()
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

    composeRule.onNodeWithTag("entry_left_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).assertTextContains("9")

    composeRule.onNodeWithTag("entry_lr_chain_toggle").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_right_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_right_plus").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_left", useUnmergedTree = true).assertTextContains("9")
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).assertTextContains("11")

    composeRule.onNodeWithTag("entry_lr_chain_toggle").performScrollTo().performClick()
    composeRule.onNodeWithTag("entry_field_left", useUnmergedTree = true).assertTextContains("11")
    composeRule.onNodeWithTag("entry_field_right", useUnmergedTree = true).assertTextContains("11")
  }

  @Test
  fun metricEditorDisplaysEffortManualResetBadgesTier0NoBaselineAndOneWayLockedCoupling() {
    val (baseSet, baseEx) = sampleEntrySetAndExercise()
    val tier0State = SetEntryUiMapper.buildMetricEditor(
      baseSet.copy(plannedAnchor = null, predictionTier = 0), baseEx,
      isCustomAchievedCompletion = false, initialField = MetricTargetField.ANCHOR,
    )
    var editorState by mutableStateOf(tier0State)
    val events = mutableListOf<SetEntryUiEvent>()

    composeRule.setContent { SetMetricEditorModal(state = editorState, onEvent = { events += it }) }

    composeRule.onNodeWithTag("entry_anchor_no_baseline").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_reactive_mode_toggle").performScrollTo().assertIsDisplayed()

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

    composeRule.onNodeWithTag("entry_anchor_effort_option").performScrollTo().performClick()
    val resetReq = events.last() as SetEntryUiEvent.RequestEffortPreview
    assertFalse(resetReq.isAnchorManual)
    composeRule.onNodeWithTag("entry_anchor_effort_option").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("entry_metric_save_target").performClick()
    val saveAfterReset = events.last() as SetEntryUiEvent.SavePlannedTarget
    assertFalse(saveAfterReset.pinAnchor)
    assertTrue(saveAfterReset.unpinAnchor)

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
