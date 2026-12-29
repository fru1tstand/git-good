package me.fru1t.gitgood.feature.today.common

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.displayName

@Immutable
data class MuscleNodeUi(
  val muscleId: MajorMuscleGroup,
  val label: String,
  val nonagonScore: Float = 0f,
  val nonagonScoreLabel: String,
  val freshnessPct: Float = 100f,
  val freshnessLabel: String,
  val seasonalLevel: Int = 1,
  val neglectState: NeglectState,
  val isColdStart: Boolean,
  val lifetimeLevel: Int = 1,
  val seasonalXp: Int = 0,
  val seasonalXpToNext: Int = 120,
  val lifetimeXp: Int = 0,
  val lifetimeXpToNext: Int = 150,
  val actualShare: Float = 0f,
  val targetShare: Float = muscleId.defaultNonagonShare.toFloat(),
)

/**
 * Shared mapping helpers converting domain [MuscleHubSummary] records and readiness maps into
 * [MuscleNodeUi]s and the rolled-up `Arms` (`BICEPS + TRICEPS + FOREARMS`) flank node.
 */
internal object SharedMuscleNodeMapper {

  private const val ZERO_EPSILON = 1e-6
  private const val MIN_BASELINE_CAPACITY = 6.0

  fun mapSummary(m: MuscleHubSummary): MuscleNodeUi {
    val freshPct = resolveReadinessPct(m)
    return MuscleNodeUi(
      muscleId = m.muscleId,
      label = m.muscleId.displayName,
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
      actualShare = m.actualCapacityShare.toFloat(),
      targetShare = m.targetCapacityShare.toFloat(),
    )
  }

  fun fromReadinessFallback(readinessByMuscle: Map<MajorMuscleGroup, Int>): Map<MajorMuscleGroup, MuscleNodeUi> =
    MajorMuscleGroup.entries.associateWith { group ->
      val freshPct = (readinessByMuscle[group] ?: 100).coerceIn(0, 100).toFloat()
      MuscleNodeUi(
        muscleId = group,
        label = group.displayName,
        nonagonScore = 0f,
        nonagonScoreLabel = "0.00x",
        freshnessPct = freshPct,
        freshnessLabel = "${freshPct.roundToInt()}% fresh",
        seasonalLevel = 1,
        neglectState = NeglectState.NONE,
        isColdStart = true,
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

  /** Aggregates `BICEPS`, `TRICEPS`, and `FOREARMS` into the right-flank `Arms` node. */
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
}
