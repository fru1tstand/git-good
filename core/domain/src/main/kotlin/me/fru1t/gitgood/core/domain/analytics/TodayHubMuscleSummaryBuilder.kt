package me.fru1t.gitgood.core.domain.analytics

import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.character.XpTotalsSnapshot
import me.fru1t.gitgood.core.contracts.datalab.NonagonVertex
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Builds per-muscle Today Hub summaries combining Nonagon capacity, XP tracks, and readiness. */
internal object TodayHubMuscleSummaryBuilder {
  fun build(
    vertices: List<NonagonVertex>,
    snapByMuscle: Map<MajorMuscleGroup, DerivedDailySnapshot>,
    coldStartByMuscle: Map<MajorMuscleGroup, Int>,
    injuredMuscles: Set<MajorMuscleGroup>,
    totals: XpTotalsSnapshot,
    xpLedgerEngine: XpLedgerEngine,
    config: XpEconomyConfig,
  ): List<MuscleHubSummary> = vertices.map { vertex ->
    val muscle = vertex.muscleId
    val snap = snapByMuscle[muscle]
    val cap = snap?.capacity42d ?: 0.0
    val acute = snap?.acute7d ?: 0.0
    val seasonal = xpLedgerEngine.computeLevelFromXp(
      (totals.muscleSeasonalXp[muscle] ?: 0).coerceAtLeast(0),
      LevelTrack.SEASONAL_MUSCLE,
      config,
    )
    val lifetime = xpLedgerEngine.computeLevelFromXp(
      (totals.muscleLifetimeXp[muscle] ?: 0).coerceAtLeast(0),
      LevelTrack.LIFETIME_MUSCLE,
      config,
    )
    MuscleHubSummary(
      muscleId = muscle,
      capacity42d = cap,
      nonagonNormalizedScore = vertex.nonagonNormalizedScore,
      acute7d = acute,
      freshness = snap?.freshness ?: 0.0,
      neglectState = AnalyticsSharedHelpers.evaluateNeglectState(
        cap,
        acute,
        coldStartByMuscle[muscle] ?: 0,
        muscle in injuredMuscles,
        config,
      ),
      isColdStart = (coldStartByMuscle[muscle] ?: 0) < config.coldStartSessionThreshold,
      seasonalLevel = seasonal.level,
      seasonalXp = seasonal.xpIntoCurrentLevel,
      seasonalXpToNext = seasonal.xpToNextLevel,
      lifetimeLevel = lifetime.level,
      lifetimeXp = lifetime.xpIntoCurrentLevel,
      lifetimeXpToNext = lifetime.xpToNextLevel,
      readinessPct = ReadinessCalculator.computeReadinessPercent(cap, acute),
      actualCapacityShare = vertex.actualCapacityShare,
      targetCapacityShare = vertex.targetCapacityShare,
    )
  }
}
