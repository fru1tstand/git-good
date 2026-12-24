package me.fru1t.gitgood.feature.today.hub

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.CharacterHubSummary
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle

/**
 * Pure UI mapping helpers for TodayHub character summary, readiness/freshness resolution,
 * and the 3-muscle `Arms` (`BICEPS + TRICEPS + FOREARMS`) flank rollup.
 */
internal object TodayHubMuscleMapper {

  private const val ZERO_EPSILON = 1e-6
  private const val MIN_BASELINE_CAPACITY = 6.0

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
      muscles = summary.muscleSummaries.map { m ->
        val freshPct = resolveReadinessPct(m)
        MuscleNodeUi(
          muscleId = m.muscleId,
          label = TodayHubUiMapper.formatMuscleName(m.muscleId),
          nonagonScore = m.nonagonNormalizedScore.toFloat(),
          nonagonScoreLabel = String.format(Locale.US, "%.2fx", m.nonagonNormalizedScore),
          freshnessPct = freshPct,
          freshnessLabel = "${freshPct.roundToInt()}% fresh",
          seasonalLevel = m.seasonalLevel.coerceAtLeast(1),
          neglectState = m.neglectState,
          isColdStart = m.isColdStart,
          lifetimeLevel = m.lifetimeLevel.coerceAtLeast(1),
          seasonalXp = m.seasonalXp.coerceAtLeast(0),
          seasonalXpToNext = m.seasonalXpToNext.coerceAtLeast(1),
          lifetimeXp = m.lifetimeXp.coerceAtLeast(0),
          lifetimeXpToNext = m.lifetimeXpToNext.coerceAtLeast(1),
        )
      },
    )
  }

  /**
   * Resolves `0..100%` readiness from domain [MuscleHubSummary.readinessPct], with a cold-start-safe
   * fallback for legacy synthetic fixtures (`readinessPct == null`) where `freshness == 0.0` at
   * zero load means `100%` Fresh rather than `0%` Gone.
   */
  fun resolveReadinessPct(m: MuscleHubSummary): Float {
    m.readinessPct?.let { return it.coerceIn(0f, 100f) }
    if (m.capacity42d <= ZERO_EPSILON && m.acute7d <= ZERO_EPSILON) {
      return if (m.freshness > 0.0 && m.freshness <= 1.0) {
        (m.freshness * 100.0).toFloat()
      } else {
        100f
      }
    }
    val safeAcute = m.acute7d.coerceAtLeast(0.0)
    if (safeAcute <= ZERO_EPSILON) return 100f
    val baseline = maxOf(m.capacity42d.coerceAtLeast(0.0), MIN_BASELINE_CAPACITY)
    return ((1.0 - ((safeAcute / baseline) / 2.0)) * 100.0).coerceIn(0.0, 100.0).toFloat()
  }

  /** Aggregates `BICEPS`, `TRICEPS`, and `FOREARMS` into the TodayHub right-flank `Arms` node. */
  fun aggregateArmsNode(musclesById: Map<MajorMuscleGroup, MuscleNodeUi>): MuscleNodeUi {
    val members = MajorLiftingMuscle.ARMS.memberMuscles.mapNotNull { musclesById[it] }
    if (members.isEmpty()) {
      return MuscleNodeUi(
        muscleId = MajorLiftingMuscle.ARMS.iconMuscle,
        label = MajorLiftingMuscle.ARMS.displayName,
        nonagonScoreLabel = "0.00x",
        freshnessPct = 100f,
        freshnessLabel = "100% fresh",
        seasonalLevel = 1,
        neglectState = NeglectState.NONE,
        isColdStart = true,
      )
    }
    val neglectState = when {
      members.all { it.neglectState == NeglectState.NEGLECTED } -> NeglectState.NEGLECTED
      members.any { it.neglectState == NeglectState.WARNING || it.neglectState == NeglectState.NEGLECTED } ->
        NeglectState.WARNING
      else -> NeglectState.NONE
    }
    val nonNeglected = members.filter { it.neglectState != NeglectState.NEGLECTED }
    val freshnessPct = (nonNeglected.ifEmpty { members })
      .map { it.freshnessPct }
      .average()
      .toFloat()
      .coerceIn(0f, 100f)
    val nonagonScore = members.map { it.nonagonScore }.average().toFloat()
    return MuscleNodeUi(
      muscleId = MajorLiftingMuscle.ARMS.iconMuscle,
      label = MajorLiftingMuscle.ARMS.displayName,
      nonagonScore = nonagonScore,
      nonagonScoreLabel = String.format(Locale.US, "%.2fx", nonagonScore),
      freshnessPct = freshnessPct,
      freshnessLabel = "${freshnessPct.roundToInt()}% fresh",
      seasonalLevel = members.map { it.seasonalLevel }.average().roundToInt().coerceAtLeast(1),
      neglectState = neglectState,
      isColdStart = members.all { it.isColdStart },
      lifetimeLevel = members.map { it.lifetimeLevel }.average().roundToInt().coerceAtLeast(1),
      seasonalXp = members.sumOf { it.seasonalXp },
      seasonalXpToNext = members.sumOf { it.seasonalXpToNext }.coerceAtLeast(1),
      lifetimeXp = members.sumOf { it.lifetimeXp },
      lifetimeXpToNext = members.sumOf { it.lifetimeXpToNext }.coerceAtLeast(1),
    )
  }

  /** Returns the lowest-readiness trained arm muscle, or [MajorMuscleGroup.BICEPS] at cold start. */
  fun lowestReadinessArmMuscle(musclesById: Map<MajorMuscleGroup, MuscleNodeUi>): MajorMuscleGroup =
    MajorLiftingMuscle.ARMS.memberMuscles
      .mapNotNull { musclesById[it] }
      .filter { !it.isColdStart }
      .minByOrNull { it.freshnessPct }
      ?.muscleId ?: MajorMuscleGroup.BICEPS
}
