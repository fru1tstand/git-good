package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.datalab.CalibrationInspectorState
import me.fru1t.gitgood.core.contracts.datalab.DecayCurveData
import me.fru1t.gitgood.core.contracts.datalab.HeroChartSeries
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.datalab.SubRegionBalanceView
import me.fru1t.gitgood.core.contracts.datalab.SubRegionRow
import me.fru1t.gitgood.core.contracts.workout.RepMaxPrEntry
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MuscleDeepDiveSsoTTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun abductorsBonusSubRegion_andNonRmPacePr_renderCleanly() {
    val (ergEx, ergVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_erg_1",
      canonicalName = "Synthetic Erg Row",
      movementVerb = MovementVerb.CONDITIONING,
      equipmentType = EquipmentType.ROWING_MACHINE,
      familyId = "fam_cardio_1",
      profile = MeasurementProfile.P06,
    )
    val deepDive = MuscleDeepDiveState(
      muscleId = MajorMuscleGroup.LEGS,
      capacity42d = 14.0,
      acute7d = 10.0,
      freshness = 0.88,
      neglectRatio = 0.80,
      neglectState = NeglectState.NONE,
      coldStartSessionsCount = 8,
      isColdStart = false,
      heroSeries = HeroChartSeries(timeframe = ChartTimeframe.DAYS_90, isNormalized = true),
      decayCurve = DecayCurveData(),
      subRegionBalance = SubRegionBalanceView(
        muscleId = MajorMuscleGroup.LEGS,
        window = SubRegionWindow.DAYS_42,
        rows = listOf(
          SubRegionRow(MuscleSubRegion.QUADS, 0.35, 0.35, 0.0),
          SubRegionRow(MuscleSubRegion.ABDUCTORS, 0.0, 0.08, 0.0),
        ),
        l1Error = 0.0,
      ),
      calibrationInspector = CalibrationInspectorState(
        muscleId = MajorMuscleGroup.LEGS,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
      ),
    )
    val pacePerEx = PerExerciseAnalytics(
      exercise = ergEx,
      activeVersion = ergVer,
      availablePinnedTuples = listOf(""),
      selectedPinnedTupleKey = "",
      prTable = listOf(RepMaxPrEntry(720, 4.0, 0.0, SyntheticFixtures.DEFAULT_DATE, "c_erg")),
    )
    val overviewContent = MuscleDeepDiveUiMapper.map(
      deepDive = deepDive,
      perExercise = pacePerEx,
      prefs = UserPreferences(unitSystem = UnitSystem.IMPERIAL),
      activeTab = DeepDiveTab.MUSCLE_OVERVIEW,
      activeHeroMetrics = HeroMetricToggle.entries.toSet(),
      overlayBodyweight = false,
      hasBodyweightRecords = false,
      subRegionEditor = null,
      allExerciseOptions = listOf(ExerciseSearchOptionUi("ex_erg_1", "Synthetic Erg Row", "Primary")),
      searchQuery = "",
      debouncedQuery = "",
      selectedExerciseId = "ex_erg_1",
      isCalibrationInspectorOpen = false,
      isSubmitting = false,
    )
    var uiState by mutableStateOf(MuscleDeepDiveUiState(loadState = UiLoadState.Success(overviewContent)))
    composeRule.setContent {
      MuscleDeepDiveContentView(state = uiState, onEvent = {})
    }

    composeRule.onNodeWithTag("datalab_deepdive_overview_list")
      .performScrollToNode(hasTestTag("datalab_deepdive_subregion_bonus_ABDUCTORS"))
    composeRule.onNodeWithTag("datalab_deepdive_subregion_bonus_ABDUCTORS").assertIsDisplayed()
    composeRule.onNodeWithText("Bonus (0%) · Actual 8%").assertIsDisplayed()

    uiState = MuscleDeepDiveUiState(
      loadState = UiLoadState.Success(overviewContent.copy(activeTab = DeepDiveTab.PER_EXERCISE)),
    )
    composeRule.onNodeWithText("CONDITIONING • Rowing Machine").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("12:00: 6:42 /mi • 2026-01-15").performScrollTo().assertIsDisplayed()

    val kmhMapped = MuscleDeepDiveExerciseMapper.mapPerExercise(
      detail = pacePerEx.copy(exercise = ergEx.copy(preferredSpeedUnit = SpeedDisplayUnit.KMH)),
      unitSystem = UnitSystem.IMPERIAL,
      calibrationRow = null,
    )
    org.junit.Assert.assertEquals("14.4 km/h", kmhMapped.prTable.single().bestAnchorLabel)
  }
}
