package me.fru1t.gitgood.core.contracts.datalab

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow

/** Summary of actions materialized during one deterministic Lazy Catch-Up pass. */
@Serializable
data class CatchUpSummary(
  val finalizedPendingSegments: Int = 0,
  val rolledDaysCount: Int = 0,
  val weeklyCloseBonusesAwarded: Int = 0,
  val expiredDeloadCount: Int = 0,
  val triggeredInjuryCheckinIds: Set<String> = emptySet(),
  val quarterlyRewindGeneratedSeasonId: SeasonId? = null,
  val layoffReentryTriggered: Boolean = false,
)

/**
 * Single-flight (`Mutex`-guarded, idempotent) catch-up pass executed on app open/foreground
 * and before any workout start or analytics read.
 */
interface RunLazyCatchUpUseCase {
  suspend fun runIfNeeded(): AppResult<CatchUpSummary>
}

/**
 * Recomputes materialized [me.fru1t.gitgood.core.model.DerivedDailySnapshot] rows, calibration,
 * and insights forward deterministically from [fromLocalDate].
 */
interface RecomputeDerivedCacheUseCase {
  suspend fun recomputeFrom(fromLocalDate: LocalDate)
}

/** Observes Data Lab Overview, Muscle Deep-Dive, Per-Exercise Detail, and Custom Chart Builder (`Views 18–20`). */
interface ObserveDataLabUseCase {
  fun observeOverview(): Flow<DataLabOverview>

  fun observeMuscleDeepDive(
    muscleId: MajorMuscleGroup,
    window: SubRegionWindow = SubRegionWindow.DAYS_42,
    normalized: Boolean = true,
    timeframe: ChartTimeframe = ChartTimeframe.DAYS_90,
  ): Flow<MuscleDeepDiveState>

  fun observePerExerciseDetail(
    exerciseId: String,
    pinnedTupleKey: String? = null,
  ): Flow<PerExerciseAnalytics?>

  suspend fun updateSubRegionTargets(
    muscleId: MajorMuscleGroup,
    sharesMap: Map<MuscleSubRegion, Double>,
  ): AppResult<Unit>

  suspend fun setManualReferenceOverride(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    exerciseId: String?,
  ): AppResult<Unit>

  suspend fun previewCustomChart(config: CustomChartConfig): AppResult<ChartSeriesData>

  suspend fun saveCustomChart(config: CustomChartConfig): AppResult<String>

  suspend fun deleteCustomChart(chartId: String): AppResult<Unit>

  suspend fun setChartPinned(
    chartId: String,
    pinned: Boolean,
  ): AppResult<Unit>

  suspend fun reorderPinnedCharts(orderedChartIds: List<String>): AppResult<Unit>

  suspend fun dismissInsight(insightId: String): AppResult<Unit>
}
