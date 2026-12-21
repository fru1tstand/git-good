package me.fru1t.gitgood.tools.sim

import kotlinx.serialization.Serializable

/** Top-level machine-readable report emitted by `replay --db <path> --out <dir>` (`summary.json`). */
@Serializable
data class SimReplaySummary(
  val sourceFormat: String,
  val dateRangeStart: String?,
  val dateRangeEnd: String?,
  val totalWorkoutDays: Int,
  val totalBodyweightEntries: Int,
  val ignoredNonBodyweightRows: Int,
  val totalSetsLogged: Int,
  val totalWorkingSets: Int,
  val totalWarmupSets: Int,
  val totalAutoFailureSets: Int,
  val totalPrSets: Int,
  val catalogMatchedExact: Int,
  val catalogMatchedSynonym: Int,
  val catalogCreatedCustom: Int,
  val predictionByTier: List<PredictionErrorBucket>,
  val predictionByRepRange: List<PredictionErrorBucket>,
  val overallAnchorMaeKg: Double?,
  val overallAnchorBiasKg: Double?,
  val overallReactiveMae: Double?,
  val totalXp: Int,
  val bucketAXp: Int,
  val bucketBXp: Int,
  val effortXpSharePct: Double,
  val nominalXpSharePct: Double,
  val finalLifetimeAthleteLevel: Int,
  val finalCurrentSeasonAthleteLevel: Int,
  val currentSeasonId: String,
  val levelCurve: List<LevelCurvePoint>,
  val calibrationDrift: List<CalibrationDriftEntry>,
  val muscleStatusSnapshot: List<MuscleStatusEntry>,
  val coldStartExitedCount: Int,
  val neglectedMuscleCount: Int,
  val warningMuscleCount: Int,
  val workoutDays: List<DailyReplayTelemetry>,
)

@Serializable
data class PredictionErrorBucket(
  val label: String,
  val count: Int,
  val anchorMaeKg: Double?,
  val anchorBiasKg: Double?,
  val reactiveMae: Double?,
  val reactiveBias: Double?,
)

@Serializable
data class LevelCurvePoint(
  val date: String,
  val seasonId: String,
  val cumulativeLifetimeXp: Int,
  val lifetimeAthleteLevel: Int,
  val seasonXp: Int,
  val seasonalAthleteLevel: Int,
  val bucketADailyXp: Int,
  val bucketBDailyXp: Int,
)

@Serializable
data class CalibrationDriftEntry(
  val exerciseId: String,
  val canonicalName: String,
  val pinnedTupleKey: String,
  val sessionCount: Int,
  val ke: Double,
  val deltaKeFromDefault: Double,
  val meanSem: Double,
  val maxSemDeviation: Double,
)

@Serializable
data class MuscleStatusEntry(
  val muscleId: String,
  val capacity42d: Double,
  val acute7d: Double,
  val freshness: Double,
  val neglectRatio: Double,
  val neglectState: String,
  val coldStartSessions: Int,
  val isColdStart: Boolean,
  val lifetimeXp: Int,
  val lifetimeLevel: Int,
)

@Serializable
data class DailyReplayTelemetry(
  val date: String,
  val setsLogged: Int,
  val workingSets: Int,
  val warmupSets: Int,
  val prCount: Int,
  val autoFailureCount: Int,
  val totalXpDelta: Int,
  val bucketAXp: Int,
  val bucketBXp: Int,
  val elapsedMs: Long,
  val bodyweightLogged: Boolean,
  val capacityHighMuscles: List<String>,
)

/** Step-by-step set trace captured for `trace --db <path> --date YYYY-MM-DD`. */
@Serializable
data class DayTraceReport(
  val date: String,
  val workoutNote: String?,
  val elapsedDurationMs: Long,
  val bodyweightKg: Double?,
  val sets: List<SetTraceEntry>,
  val xpDeltaTotal: Int,
  val bucketAXp: Int,
  val bucketBXp: Int,
  val prCount: Int,
  val capacityHighMuscles: List<String>,
  val levelUps: List<String>,
  val calibrationDiffEntries: List<String>,
  val lootChestLineItems: List<String>,
)

@Serializable
data class SetTraceEntry(
  val order: Int,
  val exerciseId: String,
  val exerciseName: String,
  val isWarmup: Boolean,
  val predictionTier: Int,
  val predictedWeightKg: Double?,
  val predictedReps: Int?,
  val actualWeightKg: Double,
  val actualReps: Int,
  val liveAdjustmentChip: String?,
  val prFlags: List<String>,
  val autoFailureTriggered: Boolean,
  val stimulus: Double,
  val supersetGroupId: String?,
  val note: String?,
)

/** A/B diff report emitted by `diff --db <path> --config <override.json> --out <dir>`. */
@Serializable
data class SimDiffReport(
  val configOverridePath: String,
  val overriddenKeys: List<String>,
  val baseline: SimReplaySummary,
  val modified: SimReplaySummary,
  val deltaTotalXp: Int,
  val deltaBucketAXp: Int,
  val deltaBucketBXp: Int,
  val deltaEffortSharePct: Double,
  val deltaLifetimeLevel: Int,
  val deltaCurrentSeasonLevel: Int,
  val deltaAnchorMaeKg: Double?,
  val deltaNeglectedCount: Int,
  val note: String,
)

/**
 * Paired Day-T workout queue schema (`day_workout.json`) produced by `export-snapshot`
 * and consumed by `debug-time-machine`'s `DebugWorkoutQueuePlayer`.
 */
@Serializable
data class DayWorkoutQueue(
  val schemaVersion: Int = 1,
  val date: String,
  val sourceFormat: String = "FITNOTES_SQLITE",
  val workoutNote: String? = null,
  val elapsedDurationMs: Long? = null,
  val startedAtUtc: Long? = null,
  val bodyweightKg: Double? = null,
  val exercises: List<DayWorkoutExercise> = emptyList(),
  val sets: List<DayWorkoutSet> = emptyList(),
)

@Serializable
data class DayWorkoutExercise(
  val order: Int,
  val exerciseId: String,
  val exerciseName: String,
  val supersetGroupId: String? = null,
  val restSeconds: Int? = null,
  val sets: List<DayWorkoutSet>,
)

@Serializable
data class DayWorkoutSet(
  val setIndex: Int,
  val exerciseId: String,
  val exerciseName: String,
  val exerciseOrder: Int,
  val setInExercise: Int,
  val weightKg: Double? = null,
  val rawWeight: Double? = null,
  val weightUnit: String? = null,
  val reps: Int? = null,
  val distanceMeters: Double? = null,
  val durationSeconds: Int? = null,
  val isWarmup: Boolean = false,
  val isFailure: Boolean = false,
  val supersetGroupId: String? = null,
  val note: String? = null,
)
