package me.fru1t.gitgood.feature.today.hub

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.CharacterHubSummary
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.feature.today.common.SharedMuscleNodeMapper

/**
 * Pure UI mapping helpers for TodayHub character summary, readiness/freshness resolution,
 * and the 3-muscle `Arms` (`BICEPS + TRICEPS + FOREARMS`) flank rollup.
 */
internal object TodayHubMuscleMapper {

  fun mapCharacterSummary(
    summary: CharacterHubSummary,
    seasonCode: String,
  ): CharacterSummaryCardUi {
    val activeMuscles = summary.muscleSummaries.filter { !it.isColdStart && it.nonagonNormalizedScore > 0.0 }
    val balancePct = if (activeMuscles.isEmpty()) {
      0
    } else {
      val avgCloseness = activeMuscles.map { m ->
        val s = m.nonagonNormalizedScore.coerceIn(0.0, 2.0)
        if (s <= 1.0) s else (1.0 / s)
      }.average()
      (avgCloseness * 100.0).roundToInt().coerceIn(0, 100)
    }

    return CharacterSummaryCardUi(
      seasonLabel = seasonCode,
      seasonalLevel = summary.seasonalLevel,
      seasonalXp = summary.seasonalXp,
      seasonalXpToNext = summary.seasonalXpToNext,
      lifetimeLevel = summary.lifetimeLevel,
      lifetimeXp = summary.lifetimeXp,
      lifetimeXpToNext = summary.lifetimeXpToNext,
      consecutiveWorkoutDays = summary.consecutiveWorkoutDays,
      streakLabel = "${summary.consecutiveWorkoutDays}d streak",
      freeRestLabel = "${summary.freeRestRemaining}/${summary.freeRestAllowed} free rest",
      cardioStaminaLabel = "${(summary.cardioStaminaRatio * 100).roundToInt()}% cardio",
      cardioHpPercent = (summary.cardioStaminaRatio * 100).roundToInt().coerceAtLeast(0),
      balancePercent = balancePct,
      stickFigureMode = summary.stickFigureMode,
      muscles = summary.muscleSummaries.map(SharedMuscleNodeMapper::mapSummary),
    )
  }

  fun resolveReadinessPct(m: MuscleHubSummary): Float =
    SharedMuscleNodeMapper.resolveReadinessPct(m)

  fun aggregateArmsNode(musclesById: Map<MajorMuscleGroup, MuscleNodeUi>): MuscleNodeUi =
    SharedMuscleNodeMapper.aggregateArmsNode(musclesById)

  /** Returns the lowest-readiness trained arm muscle, or [MajorMuscleGroup.BICEPS] at cold start. */
  fun lowestReadinessArmMuscle(musclesById: Map<MajorMuscleGroup, MuscleNodeUi>): MajorMuscleGroup =
    MajorLiftingMuscle.ARMS.memberMuscles
      .mapNotNull { musclesById[it] }
      .filter { !it.isColdStart }
      .minByOrNull { it.freshnessPct }
      ?.muscleId ?: MajorMuscleGroup.BICEPS
}
