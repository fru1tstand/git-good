package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.datalab.CalibrationInspectorState
import me.fru1t.gitgood.core.contracts.datalab.DecayCurveData
import me.fru1t.gitgood.core.contracts.datalab.ExerciseCalibrationInspectorRow
import me.fru1t.gitgood.core.contracts.datalab.HeroChartSeries
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.datalab.SubRegionBalanceView
import me.fru1t.gitgood.core.contracts.datalab.SubRegionRow
import me.fru1t.gitgood.core.contracts.workout.RepMaxPrEntry
import me.fru1t.gitgood.core.contracts.workout.ScrimProjectionPoint
import me.fru1t.gitgood.core.contracts.workout.ScrimVersionSummary
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.formatMathFormulaText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MuscleDeepDiveScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun rendersLoadingErrorAndColdStartSuccessStates() {
    val content = buildContent(isColdStart = true, isManualOverride = false)
    var uiState by mutableStateOf(MuscleDeepDiveUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<MuscleDeepDiveUiEvent>()

    composeRule.setContent {
      MuscleDeepDiveContentView(state = uiState, onEvent = { events += it })
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = MuscleDeepDiveUiState(loadState = UiLoadState.Error("Load error", retryLabel = "Retry"))
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(MuscleDeepDiveUiEvent.RetryObserve))

    uiState = MuscleDeepDiveUiState(loadState = UiLoadState.Success(content))
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_deepdive_cold_start_banner").assertIsDisplayed()

    composeRule.onNodeWithTag("datalab_deepdive_overview_list")
      .performScrollToNode(hasTestTag("datalab_deepdive_decay_card"))
    composeRule.onNodeWithTag("datalab_deepdive_decay_boundary").assertIsDisplayed()

    composeRule.onNodeWithTag("datalab_deepdive_overview_list")
      .performScrollToNode(hasTestTag("datalab_deepdive_asymmetry_card"))
    composeRule.onNodeWithTag("datalab_deepdive_asymmetry_empty").assertIsDisplayed()
  }

  @Test
  fun subRegionEditor_enforces100PercentSumGuardAndDispatchesReset() {
    val invalidEditor = MuscleDeepDiveSubRegionHelper.validate(
      listOf(
        SubRegionTargetInputUi(MuscleSubRegion.MID_CHEST, "Mid Chest", "60"),
        SubRegionTargetInputUi(MuscleSubRegion.UPPER_CHEST, "Upper Chest", "40"),
        SubRegionTargetInputUi(MuscleSubRegion.LOWER_CHEST, "Lower Chest", "15"),
      ),
    )
    var content by mutableStateOf(buildContent(subRegionEditor = invalidEditor))
    val events = mutableListOf<MuscleDeepDiveUiEvent>()

    composeRule.setContent {
      MuscleDeepDiveContentView(
        state = MuscleDeepDiveUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("datalab_deepdive_overview_list")
      .performScrollToNode(hasTestTag("datalab_deepdive_subregion_card"))
    composeRule.onNodeWithTag("datalab_deepdive_subregion_sum_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_deepdive_subregion_save").performScrollTo().assertIsNotEnabled()

    composeRule.onNodeWithTag("datalab_deepdive_subregion_reset").performScrollTo().performClick()
    assertTrue(events.contains(MuscleDeepDiveUiEvent.ResetSubRegionTargetsToDefaults))

    val validEditor = MuscleDeepDiveSubRegionHelper.resetToDefaults(MajorMuscleGroup.CHEST)
    content = buildContent(subRegionEditor = validEditor)
    composeRule.onNodeWithTag("datalab_deepdive_subregion_save").performScrollTo().assertIsEnabled()
  }

  @Test
  fun contendersOverflowMenuAndCalibrationScrim_dispatchSetAndClearOverride() {
    val content = buildContent(isManualOverride = true, isInspectorOpen = false)
    var uiState by mutableStateOf(MuscleDeepDiveUiState(loadState = UiLoadState.Success(content)))
    val events = mutableListOf<MuscleDeepDiveUiEvent>()

    composeRule.setContent {
      MuscleDeepDiveContentView(state = uiState, onEvent = { events += it })
    }

    composeRule.onNodeWithTag("datalab_deepdive_overview_list")
      .performScrollToNode(hasTestTag("datalab_deepdive_contenders_card"))
    composeRule.onNodeWithTag("datalab_deepdive_clear_override").performScrollTo().performClick()
    assertTrue(events.contains(MuscleDeepDiveUiEvent.ClearManualReferenceOverride))

    composeRule.onNodeWithTag("datalab_deepdive_contender_ex_incline_overflow_trigger")
      .performScrollTo()
      .performClick()
    composeRule.onNodeWithTag("datalab_deepdive_contender_ex_incline_overflow_set_ref").performClick()
    assertTrue(events.contains(MuscleDeepDiveUiEvent.SetManualReferenceOverride("ex_incline")))

    uiState = MuscleDeepDiveUiState(
      loadState = UiLoadState.Success(buildContent(isManualOverride = true, isInspectorOpen = true)),
    )
    composeRule.onNodeWithTag("datalab_deepdive_calibration_scrim").assertIsDisplayed()
    val expectedCalibLine = formatMathFormulaText(
      raw = "s_{e,m}=1 • k_e=0.21 • 6 sessions",
      baseFontSize = 14.sp,
    ).text
    composeRule.onNodeWithText(expectedCalibLine).assertIsDisplayed()
    composeRule.onNodeWithText("Confidence: Steady (6) • Clamp ±5%").assertIsDisplayed()
  }

  @Test
  fun perExerciseSubTab_rendersSearchPrsCalibrationAndVersions() {
    val content = buildContent(activeTab = DeepDiveTab.PER_EXERCISE)
    val events = mutableListOf<MuscleDeepDiveUiEvent>()

    composeRule.setContent {
      MuscleDeepDiveContentView(
        state = MuscleDeepDiveUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("datalab_deepdive_exercise_search").assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_deepdive_exercise_title").performScrollTo().assertIsDisplayed()
    val expectedA1ePrefix = formatMathFormulaText("Latest A_{1,e} (Est. 1RM):", 14.sp).text
    composeRule.onNodeWithText(expectedA1ePrefix, substring = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_deepdive_exercise_calibration_card").performScrollTo().assertIsDisplayed()
    val expectedExerciseCalibLine = formatMathFormulaText("k_e: 0.21 • s_{e,m}: 1", 14.sp).text
    composeRule.onNodeWithText(expectedExerciseCalibLine).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_deepdive_exercise_prs").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("5RM: 220.5 lb (Eff 220.5 lb) • 2026-01-15").assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_deepdive_exercise_versions").performScrollTo().assertIsDisplayed()
  }

  private fun buildContent(
    isColdStart: Boolean = false,
    subRegionEditor: SubRegionEditorUi? = null,
    isManualOverride: Boolean = false,
    isInspectorOpen: Boolean = false,
    activeTab: DeepDiveTab = DeepDiveTab.MUSCLE_OVERVIEW,
  ): MuscleDeepDiveContentUi {
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(id = "ex_press_1", canonicalName = "Synthetic Bench Press")
    val deepDive = MuscleDeepDiveState(
      muscleId = MajorMuscleGroup.CHEST,
      capacity42d = 12.0,
      acute7d = 10.0,
      freshness = 0.88,
      neglectRatio = 0.83,
      neglectState = NeglectState.NONE,
      coldStartSessionsCount = if (isColdStart) 2 else 8,
      isColdStart = isColdStart,
      heroSeries = HeroChartSeries(timeframe = ChartTimeframe.DAYS_90, isNormalized = true),
      decayCurve = DecayCurveData(
        referenceExerciseId = "ex_press_1",
        referenceExerciseName = "Synthetic Bench Press",
        a1e = 115.0,
        ke = 0.21,
        curvePoints = listOf(ScrimProjectionPoint(1, 115.0), ScrimProjectionPoint(5, 82.0)),
      ),
      subRegionBalance = SubRegionBalanceView(
        muscleId = MajorMuscleGroup.CHEST,
        window = SubRegionWindow.DAYS_42,
        rows = listOf(
          SubRegionRow(MuscleSubRegion.MID_CHEST, 0.45, 0.45, 0.0),
          SubRegionRow(MuscleSubRegion.UPPER_CHEST, 0.40, 0.40, 0.0),
          SubRegionRow(MuscleSubRegion.LOWER_CHEST, 0.15, 0.15, 0.0),
        ),
        l1Error = 0.0,
      ),
      top3ReferenceContenders = listOf(
        ReferenceContender(
          muscleId = MajorMuscleGroup.CHEST,
          anchorUnitClass = AnchorUnitClass.MASS_KG,
          exerciseId = "ex_press_1",
          canonicalName = "Synthetic Bench Press",
          qualifyingSessionCount = 6,
          totalWorkingSets = 18,
          isCurrentReference = true,
          isManualOverride = isManualOverride,
          hysteresisMarginNeeded = 0,
        ),
        ReferenceContender(
          muscleId = MajorMuscleGroup.CHEST,
          anchorUnitClass = AnchorUnitClass.MASS_KG,
          exerciseId = "ex_incline",
          canonicalName = "Synthetic Incline Press",
          qualifyingSessionCount = 4,
          totalWorkingSets = 12,
          isCurrentReference = false,
          isManualOverride = false,
          hysteresisMarginNeeded = 4,
        ),
      ),
      calibrationInspector = CalibrationInspectorState(
        muscleId = MajorMuscleGroup.CHEST,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
        msi = 100.0,
        currentReferenceExerciseId = "ex_press_1",
        currentReferenceExerciseName = "Synthetic Bench Press",
        isManualOverride = isManualOverride,
        exerciseParams = listOf(
          ExerciseCalibrationInspectorRow(
            exerciseId = "ex_press_1",
            canonicalName = "Synthetic Bench Press",
            pinnedTupleKey = "",
            sem = 1.0,
            ke = 0.21,
            sessionCount = 6,
            activeClampPct = 0.05,
          ),
        ),
      ),
    )
    val perEx = PerExerciseAnalytics(
      exercise = ex,
      activeVersion = ver,
      availablePinnedTuples = listOf(""),
      selectedPinnedTupleKey = "",
      prTable = listOf(
        RepMaxPrEntry(5, 100.0, 100.0, SyntheticFixtures.DEFAULT_DATE, "c1"),
      ),
      versionHistory = listOf(
        ScrimVersionSummary(ver.id, ver.versionNum, ver.systemicCostFactor, ver.majorSubregionRatios, ver.measurementProfile, ver.createdAtUtc),
      ),
      latestA1e = 115.0,
    )
    return MuscleDeepDiveUiMapper.map(
      deepDive = deepDive,
      perExercise = perEx,
      prefs = UserPreferences(),
      activeTab = activeTab,
      activeHeroMetrics = HeroMetricToggle.entries.toSet(),
      overlayBodyweight = false,
      hasBodyweightRecords = false,
      subRegionEditor = subRegionEditor,
      allExerciseOptions = listOf(ExerciseSearchOptionUi("ex_press_1", "Synthetic Bench Press", "Primary")),
      searchQuery = "",
      debouncedQuery = "",
      selectedExerciseId = "ex_press_1",
      isCalibrationInspectorOpen = isInspectorOpen,
      isSubmitting = false,
    )
  }
}
