package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.AchievementEvalContext
import me.fru1t.gitgood.core.contracts.character.AchievementEvalResult
import me.fru1t.gitgood.core.model.AchievementCadence
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementDefinition
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure SI Achievement evaluator covering all 6 One-Off and 5 Recurring v1 achievements
 * (`v1 XP_ECONOMY.md` §7 #10). Evaluates exclusively in canonical SI (`m`, `kg`, counts)
 * so unit toggles never double-award milestones, and handles multi-step threshold jumps.
 */
object AchievementEvaluator {

  fun evaluateAchievements(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    priorProgress: List<AchievementProgress>,
    context: AchievementEvalContext,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): AchievementEvalResult {
    val priorById = priorProgress.associateBy { it.achievementId }
    val updatedProgress = mutableListOf<AchievementProgress>()
    val newlyUnlockedIds = mutableListOf<AchievementId>()
    val ledgerEntries = mutableListOf<LedgerEntry>()

    for (definition in AchievementCatalog.all) {
      val prior = priorById[definition.id] ?: AchievementProgress(
        achievementId = definition.id,
        completionCount = 0,
        currentSiProgress = 0.0,
        nextSiTarget = definition.targetSi,
        lastUnlockedAtUtc = null,
      )
      val currentValue = extractMetricValue(definition.id, context).coerceAtLeast(0.0)
      val eval = when (definition.cadence) {
        AchievementCadence.ONE_OFF -> evaluateOneOff(
          definition, prior, currentValue, localDate, seasonId, countsTowardSeasonal, context.nowUtcMillis, config,
        )
        AchievementCadence.RECURRING -> evaluateRecurring(
          definition, prior, currentValue, localDate, seasonId, countsTowardSeasonal, context.nowUtcMillis, config,
        )
      }
      updatedProgress += eval.progress
      newlyUnlockedIds += eval.unlockedIds
      ledgerEntries += eval.entries
    }

    return AchievementEvalResult(
      updatedProgress = updatedProgress,
      newlyUnlockedIds = newlyUnlockedIds,
      ledgerEntries = ledgerEntries,
    )
  }

  /**
   * Resets quarterly-scoped recurring progress (`HEAVY_HAULER`) at a new Season boundary while
   * preserving lifetime `completionCount` and `lastUnlockedAtUtc`.
   */
  fun resetQuarterlyAchievements(
    priorProgress: List<AchievementProgress>,
  ): List<AchievementProgress> {
    val heavyHaulerDef = AchievementCatalog.byId(AchievementId.HEAVY_HAULER)
    return priorProgress.map { progress ->
      if (progress.achievementId == AchievementId.HEAVY_HAULER) {
        progress.copy(currentSiProgress = 0.0, nextSiTarget = heavyHaulerDef.targetSi)
      } else {
        progress
      }
    }
  }

  private fun evaluateOneOff(
    definition: AchievementDefinition,
    prior: AchievementProgress,
    currentValue: Double,
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
  ): SingleAchievementEval {
    if (prior.completionCount >= 1) {
      return SingleAchievementEval(
        progress = prior.copy(currentSiProgress = currentValue, nextSiTarget = definition.targetSi),
      )
    }
    if (currentValue + SI_EPSILON < definition.targetSi) {
      return SingleAchievementEval(
        progress = prior.copy(currentSiProgress = currentValue, nextSiTarget = definition.targetSi),
      )
    }
    val entry = buildEntry(definition, 1, localDate, seasonId, countsTowardSeasonal, nowUtcMillis, config.achievementRewardXp)
    return SingleAchievementEval(
      progress = AchievementProgress(
        achievementId = definition.id,
        completionCount = 1,
        currentSiProgress = currentValue,
        nextSiTarget = definition.targetSi,
        lastUnlockedAtUtc = nowUtcMillis,
      ),
      unlockedIds = listOf(definition.id),
      entries = listOf(entry),
    )
  }

  private fun evaluateRecurring(
    definition: AchievementDefinition,
    prior: AchievementProgress,
    currentValue: Double,
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
  ): SingleAchievementEval {
    var count = prior.completionCount
    var nextTarget = if (prior.nextSiTarget > 0.0) prior.nextSiTarget else definition.targetSi
    var lastUnlocked = prior.lastUnlockedAtUtc
    val unlocked = mutableListOf<AchievementId>()
    val entries = mutableListOf<LedgerEntry>()

    while (currentValue + SI_EPSILON >= nextTarget) {
      count += 1
      nextTarget += definition.targetSi
      lastUnlocked = nowUtcMillis
      unlocked += definition.id
      entries += buildEntry(definition, count, localDate, seasonId, countsTowardSeasonal, nowUtcMillis, config.achievementRewardXp)
    }

    return SingleAchievementEval(
      progress = AchievementProgress(
        achievementId = definition.id,
        completionCount = count,
        currentSiProgress = currentValue,
        nextSiTarget = nextTarget,
        lastUnlockedAtUtc = lastUnlocked,
      ),
      unlockedIds = unlocked,
      entries = entries,
    )
  }

  private fun extractMetricValue(id: AchievementId, context: AchievementEvalContext): Double =
    when (id) {
      AchievementId.FIRST_COMMIT -> context.totalCommits.toDouble()
      AchievementId.FIRST_PR -> context.totalPrCount.toDouble()
      AchievementId.FIRST_BRANCH_CYCLE -> context.completedBranchCycles.toDouble()
      AchievementId.WELL_ROUNDED_DEBUT -> context.wellRoundedWeeksCount.toDouble()
      AchievementId.SUPERSET_STRATEGIST -> context.supersetEfficiencyCount.toDouble()
      AchievementId.FIRST_BODYWEIGHT_LOG -> context.totalBodyweightLogs.toDouble()
      AchievementId.IM_GONNA_BE -> context.totalCardioDistanceMeters
      AchievementId.HEAVY_HAULER -> context.quarterlyEffectiveTonnageKg
      AchievementId.CENTURY_CLUB -> context.totalCommits.toDouble()
      AchievementId.PR_HUNTER -> context.totalPrCount.toDouble()
      AchievementId.CYCLE_MASTER -> context.completedBranchCycles.toDouble()
    }

  private fun buildEntry(
    definition: AchievementDefinition,
    unlockOrdinal: Int,
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    nowUtcMillis: Long,
    xpReward: Int,
  ): LedgerEntry = LedgerEntry(
    id = "ach_${definition.id.name}_${unlockOrdinal}_$localDate",
    localDate = localDate,
    createdAtUtc = nowUtcMillis,
    seasonId = seasonId,
    countsTowardSeasonal = countsTowardSeasonal,
    sourceType = LedgerSourceType.ACHIEVEMENT,
    bucket = XpBucket.B,
    xpDelta = xpReward,
    muscleId = null,
    commitId = null,
    segmentId = null,
    description = if (definition.cadence == AchievementCadence.RECURRING) {
      "Achievement unlocked: ${definition.title} (#$unlockOrdinal)"
    } else {
      "Achievement unlocked: ${definition.title}"
    },
  )

  private data class SingleAchievementEval(
    val progress: AchievementProgress,
    val unlockedIds: List<AchievementId> = emptyList(),
    val entries: List<LedgerEntry> = emptyList(),
  )

  private const val SI_EPSILON = 1e-9
}
