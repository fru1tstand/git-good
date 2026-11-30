package me.fru1t.gitgood.engine.xp.ledger

import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindInputs
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.RewindHighlights
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure builder for immutable [QuarterlyRewindSnapshot] at season rollover (`DATA_MODEL.md` §2E).
 * Derives seasonal XP and levels strictly from ledger entries matching
 * `seasonId == inputs.seasonId && countsTowardSeasonal == true`.
 */
object QuarterlyRewindBuilder {

  fun build(
    inputs: QuarterlyRewindInputs,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): QuarterlyRewindSnapshot {
    val seasonalEntries = inputs.ledgerEntries.filter { entry ->
      entry.seasonId == inputs.seasonId && entry.countsTowardSeasonal
    }

    val totalSeasonalXp = seasonalEntries.sumOf { it.xpDelta }
    val athleteLevel = LevelCurveCalculator.computeLevelFromXp(
      totalXp = totalSeasonalXp,
      track = LevelTrack.SEASONAL_ATHLETE,
      config = config,
    ).level

    val muscleXp = mutableMapOf<MajorMuscleGroup, Int>()
    for (entry in seasonalEntries) {
      val muscle = entry.muscleId
      if (entry.bucket == XpBucket.A && muscle != null) {
        muscleXp[muscle] = (muscleXp[muscle] ?: 0) + entry.xpDelta
      }
    }
    val muscleFinalLevels = MajorMuscleGroup.entries.associateWith { muscle ->
      LevelCurveCalculator.computeLevelFromXp(
        totalXp = muscleXp[muscle] ?: 0,
        track = LevelTrack.SEASONAL_MUSCLE,
        config = config,
      ).level
    }

    val seasonCommits = inputs.commits.filter { it.seasonId == inputs.seasonId }
    val totalCommits = if (inputs.segments.isEmpty()) {
      seasonCommits.size
    } else {
      val finalizedCommitIds = inputs.segments
        .filter { it.finalizationStatus == FinalizationStatus.FINALIZED }
        .mapTo(mutableSetOf()) { it.commitId }
      seasonCommits.count { it.id in finalizedCommitIds }
    }

    return QuarterlyRewindSnapshot(
      seasonId = inputs.seasonId,
      startLocalDate = inputs.seasonId.startLocalDate,
      endLocalDate = inputs.seasonId.endLocalDate,
      viewed = false,
      finalSeasonalAthleteLevel = athleteLevel,
      totalSeasonalXp = totalSeasonalXp,
      muscleFinalLevels = muscleFinalLevels,
      totalCommits = totalCommits,
      totalWorkingSets = inputs.totalWorkingSets.coerceAtLeast(0),
      totalEffectiveTonnageSi = inputs.totalEffectiveTonnageSi.coerceAtLeast(0.0),
      totalCardioDistanceSi = inputs.totalCardioDistanceSi.coerceAtLeast(0.0),
      longestEffectiveStreak = inputs.longestEffectiveStreak.coerceAtLeast(0.0),
      completedBranchCyclesCount = inputs.completedBranchCyclesCount.coerceAtLeast(0),
      highlights = RewindHighlights(
        topPrs = inputs.topPrLabels,
        capacityHighMuscles = inputs.capacityHighMuscles,
        nonagonShares = inputs.nonagonShares,
        subRegionShares = inputs.subRegionShares,
        unlockedAchievements = inputs.unlockedAchievements,
      ),
      generatedAtUtc = inputs.generatedAtUtc,
    )
  }
}
