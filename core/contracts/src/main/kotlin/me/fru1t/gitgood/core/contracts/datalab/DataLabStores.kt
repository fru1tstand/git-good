package me.fru1t.gitgood.core.contracts.datalab

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.RecoveryWindow

/** Complete persisted split-calibration state (`k_e`, `s_{e,m}`, `MSI_m`). */
@Serializable
data class CalibrationSnapshot(
  val exerciseCalibrations: List<ExerciseCalibration> = emptyList(),
  val muscleScales: List<ExerciseMuscleScale> = emptyList(),
  val muscleStrengthIndices: List<MuscleStrengthIndex> = emptyList(),
)

/** Persistence port for Deload, Injury, and Vacation [RecoveryWindow] records. */
interface RecoveryStore {
  fun observeAllWindows(): Flow<List<RecoveryWindow>>

  suspend fun getWindowsOverlapping(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<RecoveryWindow>

  suspend fun upsertWindow(window: RecoveryWindow)

  suspend fun deleteWindow(windowId: String)

  suspend fun acknowledgeInjuryCheckin(
    windowId: String,
    localDate: LocalDate,
  )
}

/** Persistence port for split calibration tables (`ExerciseCalibration`, `ExerciseMuscleScale`, `MSI`). */
interface CalibrationStore {
  suspend fun getExerciseCalibration(
    exerciseId: String,
    pinnedTupleKey: String,
  ): ExerciseCalibration?

  suspend fun getMuscleScales(
    exerciseId: String,
    pinnedTupleKey: String,
  ): List<ExerciseMuscleScale>

  suspend fun getMuscleStrengthIndex(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
  ): MuscleStrengthIndex?

  suspend fun getAllCalibrationState(): CalibrationSnapshot

  suspend fun upsertCalibrationState(snapshot: CalibrationSnapshot)
}

/** Persistence port for materialized [DerivedDailySnapshot] rows and [CachedInsight] findings. */
interface DerivedCacheStore {
  fun observeDailySnapshots(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<DerivedDailySnapshot>>

  suspend fun getLatestSnapshots(): List<DerivedDailySnapshot>

  suspend fun replaceSnapshotsFrom(
    fromDate: LocalDate,
    snapshots: List<DerivedDailySnapshot>,
  )

  fun observeInsights(): Flow<List<CachedInsight>>

  suspend fun replaceInsights(insights: List<CachedInsight>)

  suspend fun dismissInsight(insightId: String)
}

/** Persistence port for user-configured [CustomChartConfig] definitions and Today Hub pin ordering. */
interface AnalyticsChartStore {
  fun observeAllCharts(): Flow<List<CustomChartConfig>>

  fun observePinnedCharts(): Flow<List<CustomChartConfig>>

  suspend fun getChart(chartId: String): CustomChartConfig?

  suspend fun upsertChart(chart: CustomChartConfig)

  suspend fun deleteChart(chartId: String)

  suspend fun updatePinOrder(orderedChartIds: List<String>)
}
