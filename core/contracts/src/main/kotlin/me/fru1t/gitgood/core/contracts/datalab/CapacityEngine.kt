package me.fru1t.gitgood.core.contracts.datalab

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Exercise + version + sets bundle passed to [CapacityEngine.computeSessionLoads]. */
@Serializable
data class SessionExerciseLoadInput(
  val exercise: CommitExercise,
  val version: ExerciseVersion,
  val sets: List<CommitSet>,
)

/** Computed per-muscle and systemic loads for one [CommitSegment]. */
@Serializable
data class SessionLoadsResult(
  val muscleLoads: Map<MajorMuscleGroup, Double>,
  val subRegionLoads: Map<MuscleSubRegion, Double>,
  val systemicLoad: Double,
  val effectiveTonnageSi: Double,
  val cardioDistanceSi: Double,
  val workingSetCount: Int,
)

/** Aggregated physical stimulus and XP inputs for one local calendar date. */
@Serializable
data class DailyLoadInput(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val muscleLoads: Map<MajorMuscleGroup, Double> = emptyMap(),
  val subRegionLoads: Map<MuscleSubRegion, Double> = emptyMap(),
  val systemicLoad: Double = 0.0,
  val dailyXp: Int = 0,
  val commitCount: Int = 0,
  val qualifyingMuscles: Set<MajorMuscleGroup> = emptySet(),
)

/** Rolling per-muscle EWMA & Cold-Start/Layoff state carried across consecutive days. */
@Serializable
data class DailyEwmaState(
  val capacity42d: Map<MajorMuscleGroup, Double> = emptyMap(),
  val acute7d: Map<MajorMuscleGroup, Double> = emptyMap(),
  val coldStartSessions: Map<MajorMuscleGroup, Int> = emptyMap(),
  val consecutiveIdleDays: Int = 0,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val layoffReentryStartLocalDate: LocalDate? = null,
  val subRegionWatermark: Map<MajorMuscleGroup, Double> = emptyMap(),
)

/** Result of rolling daily EWMAs forward across `[fromDate, toDate]`. */
@Serializable
data class DailyEwmaRollResult(
  val snapshots: List<DerivedDailySnapshot>,
  val finalState: DailyEwmaState,
)

/** Computed Nonagon skill graph vertices and informational balance ratios. */
@Serializable
data class NonagonResult(
  val vertices: List<NonagonVertex>,
  val pushPullRatio: Double? = null,
  val posteriorQuadsRatio: Double? = null,
)

/** Completed working set paired with its exercise version for Sub-Region balance calculation. */
@Serializable
data class SubRegionSetInput(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val set: CommitSet,
  val version: ExerciseVersion,
  val anchor1RmSi: Double? = null,
)

/**
 * Pure stateless capacity, EWMA, Nonagon, Sub-Region, density, and population-floor math engine
 * (`:engine:capacity`).
 */
interface CapacityEngine {
  fun computeSetStimulus(
    set: CommitSet,
    version: ExerciseVersion,
    preFinalizationCalib: CalibrationSnapshot,
    effectiveRir: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double

  fun computeSessionLoads(
    segment: CommitSegment,
    exercises: List<SessionExerciseLoadInput>,
    preFinalizationCalib: CalibrationSnapshot,
    effectiveRirBySetId: Map<String, Double> = emptyMap(),
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): SessionLoadsResult

  fun rollDailyEwmas(
    fromDate: LocalDate,
    toDate: LocalDate,
    dailyLoads: Map<LocalDate, DailyLoadInput>,
    recoveryWindows: List<RecoveryWindow>,
    priorState: DailyEwmaState,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): DailyEwmaRollResult

  fun computeNonagon(
    capacities: Map<MajorMuscleGroup, Double>,
    targetShares: Map<MajorMuscleGroup, Double>,
    populationFloors: Map<MajorMuscleGroup, Double> = emptyMap(),
    coldStartFlags: Map<MajorMuscleGroup, Boolean> = emptyMap(),
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): NonagonResult

  fun computeSubRegionBalance(
    muscleId: MajorMuscleGroup,
    sets: List<SubRegionSetInput>,
    window: SubRegionWindow,
    asOfDate: LocalDate,
    targets: Map<MuscleSubRegion, Double>,
    recentBalanceBonusEarned: Boolean = false,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): SubRegionBalanceView

  fun computeWorkoutDensity(
    tonnageSi: Double,
    elapsedMs: Long,
  ): Double

  fun computePopulationFloor(
    muscleId: MajorMuscleGroup,
    age: Int?,
    sex: BiologicalSex?,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double
}
