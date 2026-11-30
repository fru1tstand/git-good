package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataLabAndChartsUseCaseTest {

  @Test
  fun customChartRejectsIncompatibleScopeMetricEmptyTitleAndMoreThanFivePinned() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    // Empty title rejected on save
    val blankTitle = CustomChartConfig(
      id = "c_blank",
      title = "   ",
      primarySeries = ChartSeriesSpec(ChartMetric.CAPACITY, ChartScopeType.MUSCLE, MajorMuscleGroup.CHEST.name),
    )
    val titleErr = h.observeDataLabUseCase.saveCustomChart(blankTitle) as AppResult.Err
    assertEquals("title", (titleErr.error as AppError.ValidationError).field)

    // Incompatible scope-metric pairs rejected
    val est1RmMuscle = CustomChartConfig(
      id = "c_bad1",
      title = "Invalid 1RM",
      primarySeries = ChartSeriesSpec(ChartMetric.EST_1RM, ChartScopeType.MUSCLE, MajorMuscleGroup.CHEST.name),
    )
    assertTrue(h.observeDataLabUseCase.saveCustomChart(est1RmMuscle) is AppResult.Err)
    assertTrue(h.observeDataLabUseCase.previewCustomChart(est1RmMuscle) is AppResult.Err)

    val msiExercise = CustomChartConfig(
      id = "c_bad2",
      title = "Invalid MSI",
      primarySeries = ChartSeriesSpec(ChartMetric.MSI, ChartScopeType.EXERCISE, "ex_press_1"),
    )
    assertTrue(h.observeDataLabUseCase.saveCustomChart(msiExercise) is AppResult.Err)

    val rawAthlete = CustomChartConfig(
      id = "c_bad3",
      title = "Invalid Raw",
      primarySeries = ChartSeriesSpec(ChartMetric.RAW_WEIGHT_REPS, ChartScopeType.ATHLETE),
    )
    assertTrue(h.observeDataLabUseCase.saveCustomChart(rawAthlete) is AppResult.Err)

    // Pin 5 valid charts -> 6th pinned rejected
    for (i in 1..5) {
      val okChart = CustomChartConfig(
        id = "pin_$i",
        title = "Chart $i",
        primarySeries = ChartSeriesSpec(ChartMetric.EST_1RM, ChartScopeType.EXERCISE, "ex_press_1"),
        pinnedToToday = true,
      )
      assertTrue(h.observeDataLabUseCase.saveCustomChart(okChart) is AppResult.Ok)
    }

    val sixthPinned = CustomChartConfig(
      id = "pin_6",
      title = "Chart 6",
      primarySeries = ChartSeriesSpec(ChartMetric.MSI, ChartScopeType.MUSCLE, MajorMuscleGroup.CHEST.name),
      pinnedToToday = true,
    )
    val sixthErr = h.observeDataLabUseCase.saveCustomChart(sixthPinned) as AppResult.Err
    assertEquals("pinnedToToday", (sixthErr.error as AppError.ValidationError).field)

    // Unpinned chart saves ok, then pinning it fails
    assertTrue(h.observeDataLabUseCase.saveCustomChart(sixthPinned.copy(pinnedToToday = false)) is AppResult.Ok)
    assertTrue(h.observeDataLabUseCase.setChartPinned("pin_6", true) is AppResult.Err)
  }

  @Test
  fun subRegionTargetsMustSumToOneAndManualReferenceRescalesCalibration() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    // Invalid sum != 1.0 rejected
    val badMap = mapOf(
      MuscleSubRegion.MID_CHEST to 0.50,
      MuscleSubRegion.UPPER_CHEST to 0.30,
      MuscleSubRegion.LOWER_CHEST to 0.10,
    )
    assertTrue(h.observeDataLabUseCase.updateSubRegionTargets(MajorMuscleGroup.CHEST, badMap) is AppResult.Err)

    val goodMap = mapOf(
      MuscleSubRegion.MID_CHEST to 0.50,
      MuscleSubRegion.UPPER_CHEST to 0.35,
      MuscleSubRegion.LOWER_CHEST to 0.15,
    )
    assertTrue(h.observeDataLabUseCase.updateSubRegionTargets(MajorMuscleGroup.CHEST, goodMap) is AppResult.Ok)
    assertEquals(0.35, h.preferencesStore.getPreferences().subRegionTargetSharesMap[MuscleSubRegion.UPPER_CHEST]!!, 1e-6)

    // Manual reference override rescales s_{e,m} and MSI_m
    h.calibrationStore.upsertCalibrationState(
      me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot(
        exerciseCalibrations = listOf(
          ExerciseCalibration("ex_press_1", "", 0.075, 4, 100L),
          ExerciseCalibration("ex_incline_1", "", 0.08, 4, 100L),
        ),
        muscleScales = listOf(
          ExerciseMuscleScale("ex_press_1", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 100L),
          ExerciseMuscleScale("ex_incline_1", "", MajorMuscleGroup.CHEST, sem = 0.8, updatedAtUtc = 100L),
        ),
        muscleStrengthIndices = listOf(
          MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex_press_1", msi = 100.0, updatedAtUtc = 100L),
        ),
      ),
    )

    val overrideRes = h.observeDataLabUseCase.setManualReferenceOverride(
      MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex_incline_1",
    )
    assertTrue(overrideRes is AppResult.Ok)
    val post = h.calibrationStore.getAllCalibrationState()
    val msi = post.muscleStrengthIndices.single { it.muscleId == MajorMuscleGroup.CHEST }
    assertTrue(msi.isManualOverride)
    assertEquals("ex_incline_1", msi.referenceExerciseId)
    assertEquals(80.0, msi.msi, 1e-4)
  }

  @Test
  fun deepDiveDecayCurveExcludesRepsAboveThirtyFromFit() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val d = LocalDate.of(2026, 1, 10)
    h.clock.setDateTime(d)
    h.commitStore.upsertCommitAggregate(h.buildCommit("c1", d.minusDays(2), reps = 8, loadKg = 100.0))
    h.commitStore.upsertCommitAggregate(h.buildCommit("c2", d, reps = 35, loadKg = 40.0))
    h.recomputeUseCase.recomputeFrom(d.minusDays(2))

    val deepDive = h.observeDataLabUseCase.observeMuscleDeepDive(
      MajorMuscleGroup.CHEST, timeframe = ChartTimeframe.DAYS_30,
    ).first()
    assertTrue(deepDive.decayCurve.curvePoints.all { it.reactive in 1..30 })
    assertEquals(30, deepDive.decayCurve.curvePoints.size)
    assertTrue(deepDive.decayCurve.scatterPoints.any { it.reactive == 35 && it.excludedFromCurveFit })
    assertTrue(deepDive.decayCurve.scatterPoints.any { it.reactive == 8 && !it.excludedFromCurveFit })
  }
}
