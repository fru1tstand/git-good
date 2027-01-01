package me.fru1t.gitgood.feature.today.hub

import kotlin.math.abs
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
    injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
  ): CharacterSummaryCardUi {
    val eligible = summary.muscleSummaries.filter { it.muscleId !in injuredMuscles }
    val totalEligibleCap42d = eligible.sumOf { it.capacity42d.coerceAtLeast(0.0) }
    val (balancePct, isEarlyData) = if (totalEligibleCap42d <= 0.0 || eligible.isEmpty()) {
      0 to false
    } else {
      val totalTargetShare = eligible.sumOf { it.targetCapacityShare.coerceAtLeast(0.0) }
      val fallbackTarget = 1.0 / eligible.size
      val l1 = eligible.sumOf { m ->
        val actual = m.capacity42d.coerceAtLeast(0.0) / totalEligibleCap42d
        val target = if (totalTargetShare > 0.0) {
          m.targetCapacityShare.coerceAtLeast(0.0) / totalTargetShare
        } else {
          fallbackTarget
        }
        abs(actual - target)
      }
      val pct = ((1.0 - 0.5 * l1).coerceIn(0.0, 1.0) * 100.0).roundToInt().coerceIn(0, 100)
      val early = summary.muscleSummaries.count { !it.isColdStart } < 3
      pct to early
    }

    val cardioPct = (summary.cardioStaminaRatio * 100).roundToInt().coerceIn(0, 100)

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
      cardioStaminaLabel = "$cardioPct% cardio",
      cardioHpPercent = cardioPct,
      balancePercent = balancePct,
      isBalanceEarlyData = isEarlyData,
      playerVisualMode = summary.playerVisualMode,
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
