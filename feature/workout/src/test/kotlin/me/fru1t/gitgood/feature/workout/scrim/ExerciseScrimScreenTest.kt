package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.UiLoadState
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
  ): ExerciseScrimContent = ExerciseScrimContent(
    draftExerciseId = "dex_1",
    exerciseId = "ex_1",
    title = "Synthetic Pull-Up",
    customSectionTitle = null,
    draftRestSeconds = 90,
    restLabel = "01:30",
    stationLabel = "Standard · Total · 1x · LB",
    stationSnapshot = StationSnapshot(),
    setupNotesInput = "Full ROM",
    isCutShort = false,
    isBodyweightRelative = missingBw,
    missingBodyweight = missingBw,
    bwEffLabel = null,
    todaySets = listOf(
      ScrimTodaySetUi(
        setId = "set_1",
        displayNumber = 1,
        isCompleted = false,
        anchorLabel = "135 lb",
        reactiveLabel = "8 reps",
        effectiveLoadLabel = "135 lb",
        rawAnchorValue = 135.0,
        rawReactiveValue = 8,
        isUnilateralSplit = false,
        leftReactive = null,
        rightReactive = null,
        tagsLabel = "",
        isWarmup = false,
        isDropSet = false,
        isFailure = false,
        isFinisher = false,
        isRestPause = false,
        note = null,
        liveAdjustmentLabel = null,
        liveAdjustmentReason = null,
      ),
    ),
    quickAddPills = listOf(
      ScrimQuickAddPillUi(QuickAddPillType.WARMUP_SINGLE, "Warmup", "95 lb × 8", enabled = true, visible = true),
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
        sets = listOf(ScrimHistorySetUi(0, "135 lb × 8 reps", "135 lb", "", null)),
      ),
    ),
    prTable = listOf(ScrimPrRowUi("35reps (Exact)", "45 lb", "45 lb", "2026-01-05")),
    est1RmTrend = emptyList(),
    volumeTrend = emptyList(),
    calibrationCard = ScrimCalibrationUi("1.020", "CHEST: 1.020", "0.210", "CHEST: 200 lb", "Tier 2", 6, "±5%"),
    versionHistory = listOf(ScrimVersionUi("v1", 1, 1.0, "CHEST (1.00)", 1000L)),
  )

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
  fun successState_rendersTier0MissingBwInfinityOverflowMenusAndVersionToggle() {
    val events = mutableListOf<ExerciseScrimUiEvent>()
    composeRule.setContent {
      ExerciseScrimScreenContent(
        state = ExerciseScrimUiState(
          UiLoadState.Success(baseContent(missingBw = true, tier0 = true, isInfinity = true, isAddEnabled = true)),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("scrim_missing_bw_banner").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_log_bodyweight_button").performScrollTo().performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.OpenQuickBodyweight))

    composeRule.onNodeWithTag("scrim_tier0_notice").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_quick_add_LAST_SET").assertDoesNotExist()
    composeRule.onNodeWithTag("scrim_ghost_summary").performScrollTo().assertTextContains("∞", substring = true)
    composeRule.onNodeWithTag("scrim_add_set_button").performScrollTo().assertIsEnabled()

    // Overflow parity on today's set row
    composeRule.onNodeWithTag("scrim_set_set_1_overflow_trigger").performScrollTo().performClick()
    composeRule.onNodeWithTag("scrim_set_set_1_overflow_delete").performClick()
    assertTrue(events.contains(ExerciseScrimUiEvent.DeleteSet("set_1")))

    // Curve tab renders Canvas curve
    composeRule.onNodeWithTag("scrim_projection_canvas").performScrollTo().assertIsDisplayed()

    // Switch to History tab -> Overflow parity on history row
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
}
