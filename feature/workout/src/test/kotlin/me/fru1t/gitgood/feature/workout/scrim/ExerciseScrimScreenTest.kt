package me.fru1t.gitgood.feature.workout.scrim

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.OnBackPressedDispatcher
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.AttributeOption
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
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
class ExerciseScrimScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun baseContent(
    missingBw: Boolean = false,
    tier0: Boolean = false,
    isInfinity: Boolean = false,
    isAddEnabled: Boolean = false,
    allCompleted: Boolean = false,
    activeOverlay: SetEntryOverlayState = SetEntryOverlayState.None,
  ): ExerciseScrimContent {
    val station = StationSnapshot()
    val draftSet = ActiveDraftSetItem(
      setId = "set_1",
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseCanonicalName = "Synthetic Pull-Up",
      exerciseVersionId = "ex_1_v1",
      sequenceIndex = 0,
      isCompleted = allCompleted,
      plannedAnchor = 135.0,
      plannedReactive = 8,
      actualAnchor = if (allCompleted) 135.0 else null,
      actualReactive = if (allCompleted) 8 else null,
      stationSnapshot = station,
      effectiveLoadPreviewSi = 61.2,
    )
    val exerciseItem = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "ex_1_v1",
      canonicalName = "Synthetic Pull-Up",
      restSecondsEffective = 90,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01,
      bodyweightFraction = if (missingBw) 1.0 else 0.0,
      sets = listOf(draftSet),
    )
    return ExerciseScrimContent(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      title = "Synthetic Pull-Up",
      customSectionTitle = null,
      draftRestSeconds = 90,
      restLabel = "01:30",
      stationLabel = "Standard · Total · 1x · LB",
      stationSnapshot = station,
      setupNotesInput = "Full ROM",
      isCutShort = false,
      isBodyweightRelative = missingBw,
      missingBodyweight = missingBw,
      bwEffLabel = null,
      exerciseItem = exerciseItem,
      unitSystem = UnitSystem.IMPERIAL,
      todayDraftSets = listOf(draftSet),
      todaySets = listOf(
        ScrimTodaySetUi(
          setId = "set_1",
          displayNumber = 1,
          isCompleted = allCompleted,
          anchorLabel = "135 lb",
          reactiveLabel = "8 reps",
          anchorValueText = "135",
          anchorUnitText = "lb",
          reactiveValueText = "8",
          reactiveUnitText = "reps",
          achievedBoxLabel = if (allCompleted) "✓ 8" else "8",
          effectiveLoadLabel = "135 lb",
          rawAnchorValue = 135.0,
          rawReactiveValue = 8,
          isUnilateralSplit = false,
          leftReactive = null,
          rightReactive = null,
          tagsLabel = "",
          liveAdjustmentLabel = null,
          liveAdjustmentReason = null,
        ),
      ),
      quickAddPills = listOf(
        ScrimQuickAddPillUi(
          type = QuickAddPillType.WARMUP_SINGLE,
          label = "Warmup",
          previewSummary = "95 lb × 8r",
          enabled = true,
          visible = true,
          anchorValue = "95",
          anchorUnit = "lb",
          reactiveValue = "8",
          reactiveUnit = "reps",
          isWarmup = true,
        ),
        ScrimQuickAddPillUi(QuickAddPillType.LAST_SET, "Last Set", "—", enabled = false, visible = false),
      ),
      showTier0Notice = tier0,
      isAddSetEnabled = isAddEnabled,
      ghostPreview = ScrimGhostPreviewUi(
        suggestedTargetLabel = if (isInfinity) "45 lb × ∞" else "135 lb × 8 reps",
        overloadDeltaLabel = "+2.5%",
        isReactiveInfinity = isInfinity,
      ),
      availablePinnedTuples = listOf(ScrimPinnedTupleOption("", "Default (No Pinned)")),
      selectedPinnedTupleKey = "",
      projectionCurve = listOf(ScrimProjectionRowUi(1, "180 lb"), ScrimProjectionRowUi(8, "135 lb")),
      todayScatterPoints = emptyList(),
      multiDayHistory = listOf(
        ScrimHistoryDayUi(
          commitId = "c_1",
          dateLabel = "2026-01-10",
          sets = listOf(ScrimHistorySetUi(0, "135 lb × 8 reps", "135 lb", "")),
        ),
      ),
      prTable = listOf(ScrimPrRowUi("35reps (Exact)", "45 lb", "45 lb", "2026-01-05")),
      est1RmTrend = emptyList(),
      volumeTrend = emptyList(),
      calibrationCard = ScrimCalibrationUi("1.020", "CHEST: 1.020", "0.210", "CHEST: 200 lb", "Tier 2", 6, "±5%"),
      versionHistory = listOf(ScrimVersionUi("v1", 1, 1.0, "CHEST (1.00)", 1000L)),
      activeSetOverlay = activeOverlay,
    )
  }

  @Test
  fun loadingAndErrorStates_renderAndTriggerRetry() {
    val events = mutableListOf<ExerciseScrimUiEvent>()
    composeRule.setContent {
      ExerciseScrimScreenContent(
        state = ExerciseScrimUiState(UiLoadState.Error("Failed to load", retryLabel = "Retry")),
        onEvent = { events += it },
      )
    }
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.RetryLoad))
  }

  @Test
  fun successState_rendersScrimRedesignTalkBackActionsHistoryOverflowAndReplace() {
    val events = mutableListOf<ExerciseScrimUiEvent>()
    composeRule.setContent {
      ExerciseScrimScreenContent(
        state = ExerciseScrimUiState(
          UiLoadState.Success(baseContent(missingBw = true, tier0 = true, isInfinity = true, isAddEnabled = true)),
        ),
        onEvent = { events += it },
      )
    }

    // Header: Swipe down to save hint, no Done button, no 💤 pill, top-right Replace button
    composeRule.onNodeWithTag("scrim_drag_handle_hint").assertTextContains("Swipe down to save")
    composeRule.onNodeWithTag("scrim_dismiss").assertDoesNotExist()
    composeRule.onNodeWithText("💤 90s").assertDoesNotExist()
    composeRule.onNodeWithTag("scrim_replace_button").assertIsDisplayed().assertIsEnabled().performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.ReplaceExerciseClicked))

    // 2+2 Rest steppers
    composeRule.onNodeWithTag("scrim_rest_minus_30").performScrollTo().performClick()
    composeRule.onNodeWithTag("scrim_rest_plus_5").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.StepRestSeconds(-30)))
    assertTrue(events.contains(ExerciseScrimUiEvent.StepRestSeconds(5)))

    composeRule.onNodeWithTag("scrim_missing_bw_banner").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_log_bodyweight_button").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.OpenQuickBodyweight))

    composeRule.onNodeWithTag("scrim_tier0_notice").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_quick_add_WARMUP_SINGLE").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_quick_add_LAST_SET").assertDoesNotExist()
    composeRule.onNodeWithTag("scrim_ghost_summary").performScrollTo().assertTextContains("∞", substring = true)
    composeRule.onNodeWithTag("scrim_add_set_button").performScrollTo().assertIsEnabled()

    // Unified ActiveWorkoutSetRow: zero ⋮ overflow menu, TalkBack customActions, swipe-left delete
    composeRule.onNodeWithTag("scrim_set_set_1_overflow_trigger").assertDoesNotExist()
    val setRowSemantics = composeRule.onNodeWithTag("scrim_set_set_1").performScrollTo().fetchSemanticsNode().config
    val customActionLabels = setRowSemantics[SemanticsActions.CustomActions].map { it.label }
    assertTrue(
      customActionLabels.containsAll(
        listOf("Complete set as planned", "Edit metrics", "Attributes", "Split L/R", "Delete set"),
      ),
    )

    composeRule.onNodeWithTag("scrim_set_set_1").performTouchInput { swipeLeft() }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("scrim_set_set_1_delete_button").performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.DeleteSet("set_1")))

    // Curve tab renders Canvas curve and subscripted calibration math labels
    composeRule.onNodeWithTag("scrim_projection_canvas").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_calibration_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Primary se,m: 1.020 · Decay ke: 0.210", substring = true).assertIsDisplayed()

    // Switch to History tab -> Overflow parity on history row remains intact
    composeRule.onNodeWithTag("scrim_tab_history").performScrollTo().performClick()
    composeRule.onNodeWithTag("scrim_history_set_c_1_0_overflow_trigger").performScrollTo().performClick()
    composeRule.onNodeWithTag("scrim_history_set_c_1_0_overflow_copy_set").performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.CopyHistorySet("c_1", 0)))

    // Switch to Versions tab -> Version history expand toggle
    composeRule.onNodeWithTag("scrim_tab_versions").performScrollTo().performClick()
    composeRule.onNodeWithTag("scrim_version_history_toggle").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.ToggleVersionHistory))
  }

  @Test
  fun backHandler_closesOverlayFirstThenDismissesScrim_andReplaceDisabledWhenAllCompleted() {
    val events = mutableListOf<ExerciseScrimUiEvent>()
    var overlay by mutableStateOf<SetEntryOverlayState>(
      SetEntryOverlayState.AttributesPopover(
        setId = "set_1",
        draftExerciseId = "dex_1",
        exerciseName = "Synthetic Pull-Up",
        attributes = SetAttributes(),
        isCutShort = false,
        options = listOf(
          AttributeOption(
            attribute = me.fru1t.gitgood.core.contracts.workout.SetAttribute.WARMUP,
            code = "[W]",
            title = "Warmup",
            effectSummary = "Excluded from PR",
            checked = false,
          ),
        ),
      ),
    )
    var backDispatcher: OnBackPressedDispatcher? = null

    composeRule.setContent {
      backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
      ExerciseScrimScreenContent(
        state = ExerciseScrimUiState(
          UiLoadState.Success(baseContent(allCompleted = true, activeOverlay = overlay)),
        ),
        onEvent = { ev ->
          events += ev
          if (ev is ExerciseScrimUiEvent.SetEntry && ev.event is SetEntryUiEvent.Dismiss) {
            overlay = SetEntryOverlayState.None
          }
        },
      )
    }

    composeRule.onNodeWithTag("scrim_replace_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("entry_attributes_popover").assertIsDisplayed()

    // First Back closes only the inner AttributesPopover overlay
    composeRule.runOnUiThread { backDispatcher!!.onBackPressed() }
    composeRule.waitForIdle()
    assertEquals(ExerciseScrimUiEvent.SetEntry(SetEntryUiEvent.Dismiss), events.last())
    assertFalse(events.contains(ExerciseScrimUiEvent.DismissScrimClicked))

    // Second Back animates scrim close and dispatches DismissScrimClicked
    composeRule.runOnUiThread { backDispatcher!!.onBackPressed() }
    composeRule.waitForIdle()
    assertTrue(events.contains(ExerciseScrimUiEvent.DismissScrimClicked))
  }

  @Test
  fun invalidManualInput_disablesAddSetButton() {
    composeRule.setContent {
      ExerciseScrimScreenContent(
        state = ExerciseScrimUiState(
          UiLoadState.Success(baseContent(isAddEnabled = false).copy(manualInputError = "Invalid load")),
        ),
        onEvent = {},
      )
    }
    composeRule.onNodeWithTag("scrim_manual_input_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_add_set_button").performScrollTo().assertIsNotEnabled()
  }

  @Test
  fun restStepperButtons_clearInputFocus_andRestInputHasNarrowBounds() {
    val events = mutableListOf<ExerciseScrimUiEvent>()
    composeRule.setContent {
      ExerciseScrimScreenContent(
        state = ExerciseScrimUiState(UiLoadState.Success(baseContent())),
        onEvent = { events += it },
      )
    }

    val restNode = composeRule.onNodeWithTag("scrim_rest_pill").performScrollTo()
    val restWidthDp = with(composeRule.density) {
      restNode.fetchSemanticsNode().boundsInRoot.width.toDp()
    }
    assertTrue(restWidthDp >= 51.5.dp && restWidthDp <= 76.5.dp)

    restNode.performSemanticsAction(SemanticsActions.RequestFocus)
    restNode.assertIsFocused()
    composeRule.onNodeWithTag("scrim_rest_plus_5").performScrollTo().performClick()
    restNode.assertIsNotFocused()
    assertTrue(events.contains(ExerciseScrimUiEvent.StepRestSeconds(5)))

    restNode.performSemanticsAction(SemanticsActions.RequestFocus)
    restNode.assertIsFocused()
    composeRule.onNodeWithTag("scrim_rest_minus_30").performScrollTo().performClick()
    restNode.assertIsNotFocused()
    assertTrue(events.contains(ExerciseScrimUiEvent.StepRestSeconds(-30)))
  }

  @Test
  @Config(sdk = [35], qualifiers = "w344dp-h760dp-xxhdpi")
  fun restPill_acceptsNumericInputAt344dpWithoutExternalSuffixNode() {
    val events = mutableListOf<ExerciseScrimUiEvent>()
    composeRule.setContent {
      ExerciseScrimScreenContent(
        state = ExerciseScrimUiState(UiLoadState.Success(baseContent().copy(restInput = ""))),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithText("s").assertDoesNotExist()
    val restNode = composeRule.onNodeWithTag("scrim_rest_pill").performScrollTo().assertIsDisplayed()
    val restRightDp = with(composeRule.density) { restNode.fetchSemanticsNode().boundsInRoot.right.toDp() }
    assertTrue(restRightDp <= 344.5.dp)
    restNode.performTextInput("120")
    assertTrue(events.contains(ExerciseScrimUiEvent.RestInputChanged("120")))
  }
}
