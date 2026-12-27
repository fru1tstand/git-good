package me.fru1t.gitgood.core.model

import kotlin.math.abs
import kotlinx.serialization.Serializable

/** Canonical identifier alias for a [MajorMuscleGroup]. */
typealias MuscleId = MajorMuscleGroup

/**
 * Nine canonical major muscle groups (including Cardio/Engine) with default Nonagon
 * target capacity shares summing strictly to `1.0`.
 */
@Serializable
enum class MajorMuscleGroup(
  val defaultNonagonShare: Double,
  val isLargeGroup: Boolean,
) {
  LEGS(defaultNonagonShare = 0.22, isLargeGroup = true),
  BACK(defaultNonagonShare = 0.15, isLargeGroup = true),
  CHEST(defaultNonagonShare = 0.12, isLargeGroup = true),
  SHOULDERS(defaultNonagonShare = 0.11, isLargeGroup = true),
  CARDIO(defaultNonagonShare = 0.12, isLargeGroup = true),
  CORE(defaultNonagonShare = 0.07, isLargeGroup = false),
  TRICEPS(defaultNonagonShare = 0.08, isLargeGroup = false),
  BICEPS(defaultNonagonShare = 0.08, isLargeGroup = false),
  FOREARMS(defaultNonagonShare = 0.05, isLargeGroup = false);

  companion object {
    fun defaultNonagonTargetShares(): Map<MajorMuscleGroup, Double> =
      entries.associateWith { it.defaultNonagonShare }
  }
}

/** Discrete three-tier muscle credit taxonomy (`Primary - 1.0x`, `Synergist - 0.5x`, `Stabilizer - 0.25x`). */
@Serializable
enum class MuscleCreditTier(
  val displayName: String,
  val weight: Double,
) {
  PRIMARY(displayName = "Primary", weight = 1.0),
  SYNERGIST(displayName = "Synergist", weight = 0.5),
  STABILIZER(displayName = "Stabilizer", weight = 0.25);

  companion object {
    fun fromWeight(
      weight: Double,
      epsilon: Double = MajorSubregionRatios.DEFAULT_EPSILON,
    ): MuscleCreditTier? = entries.firstOrNull { abs(it.weight - weight) <= epsilon }
  }
}

/** Explicit aerobic heart-rate zone target for steady-state cardio sets and templates. */
@Serializable
enum class CardioZone(
  val subRegion: MuscleSubRegion,
) {
  ZONE_2(MuscleSubRegion.ZONE_2),
  ZONE_3_4(MuscleSubRegion.ZONE_3_4),
  ZONE_5(MuscleSubRegion.ZONE_5);

  companion object {
    fun fromSubRegion(subRegion: MuscleSubRegion): CardioZone? =
      entries.firstOrNull { it.subRegion == subRegion }
  }
}

/**
 * Biomechanical sub-regions nested under each [MajorMuscleGroup], with default target
 * shares summing strictly to `1.0` per parent group.
 */
@Serializable
enum class MuscleSubRegion(
  val parentGroup: MajorMuscleGroup,
  val defaultShare: Double,
) {
  // Legs (0.35 + 0.25 + 0.25 + 0.10 + 0.05 + 0.0 = 1.00)
  QUADS(MajorMuscleGroup.LEGS, 0.35),
  HAMSTRINGS(MajorMuscleGroup.LEGS, 0.25),
  GLUTES(MajorMuscleGroup.LEGS, 0.25),
  CALVES(MajorMuscleGroup.LEGS, 0.10),
  ADDUCTORS(MajorMuscleGroup.LEGS, 0.05),
  ABDUCTORS(MajorMuscleGroup.LEGS, 0.0),

  // Back (0.40 + 0.30 + 0.15 + 0.15 = 1.00)
  LATS(MajorMuscleGroup.BACK, 0.40),
  UPPER_BACK(MajorMuscleGroup.BACK, 0.30),
  TRAPS(MajorMuscleGroup.BACK, 0.15),
  LOWER_BACK(MajorMuscleGroup.BACK, 0.15),

  // Chest (0.45 + 0.40 + 0.15 = 1.00)
  MID_CHEST(MajorMuscleGroup.CHEST, 0.45),
  UPPER_CHEST(MajorMuscleGroup.CHEST, 0.40),
  LOWER_CHEST(MajorMuscleGroup.CHEST, 0.15),

  // Shoulders (0.45 + 0.35 + 0.20 = 1.00)
  SIDE_DELT(MajorMuscleGroup.SHOULDERS, 0.45),
  REAR_DELT(MajorMuscleGroup.SHOULDERS, 0.35),
  FRONT_DELT(MajorMuscleGroup.SHOULDERS, 0.20),

  // Cardio / Engine (0.65 + 0.25 + 0.10 = 1.00)
  ZONE_2(MajorMuscleGroup.CARDIO, 0.65),
  ZONE_3_4(MajorMuscleGroup.CARDIO, 0.25),
  ZONE_5(MajorMuscleGroup.CARDIO, 0.10),

  // Core (0.40 + 0.30 + 0.30 = 1.00)
  UPPER_ABS(MajorMuscleGroup.CORE, 0.40),
  LOWER_ABS(MajorMuscleGroup.CORE, 0.30),
  OBLIQUES(MajorMuscleGroup.CORE, 0.30),

  // Triceps (0.45 + 0.35 + 0.20 = 1.00)
  LONG_HEAD(MajorMuscleGroup.TRICEPS, 0.45),
  LATERAL_HEAD(MajorMuscleGroup.TRICEPS, 0.35),
  MEDIAL_HEAD(MajorMuscleGroup.TRICEPS, 0.20),

  // Biceps (0.40 + 0.35 + 0.25 = 1.00)
  LONG_HEAD_BICEPS(MajorMuscleGroup.BICEPS, 0.40),
  SHORT_HEAD_BICEPS(MajorMuscleGroup.BICEPS, 0.35),
  BRACHIALIS(MajorMuscleGroup.BICEPS, 0.25),

  // Forearms (0.40 + 0.40 + 0.20 = 1.00)
  BRACHIORADIALIS(MajorMuscleGroup.FOREARMS, 0.40),
  WRIST_FLEXORS_GRIP(MajorMuscleGroup.FOREARMS, 0.40),
  WRIST_EXTENSORS(MajorMuscleGroup.FOREARMS, 0.20);

  companion object {
    fun forGroup(group: MajorMuscleGroup): List<MuscleSubRegion> =
      entries.filter { it.parentGroup == group }

    fun defaultSharesForGroup(group: MajorMuscleGroup): Map<MuscleSubRegion, Double> =
      forGroup(group).associateWith { it.defaultShare }

    fun defaultTargetShares(): Map<MuscleSubRegion, Double> =
      entries.associateWith { it.defaultShare }
  }
}

/**
 * Exercise credit weights per [MajorMuscleGroup] (`1.0` single primary, `0.5` synergist, `0.25` stabilizer)
 * and per-group sub-region shares summing to `1.0`.
 */
@Serializable
data class MajorSubregionRatios(
  val majorWeights: Map<MajorMuscleGroup, Double>,
  val subRegionShares: Map<MajorMuscleGroup, Map<MuscleSubRegion, Double>> = emptyMap(),
) {
  fun primaryMuscles(epsilon: Double = DEFAULT_EPSILON): Set<MajorMuscleGroup> =
    majorWeights.filterValues { abs(it - PRIMARY_WEIGHT) <= epsilon }.keys

  fun primaryMuscleOrNull(epsilon: Double = DEFAULT_EPSILON): MajorMuscleGroup? =
    primaryMuscles(epsilon).singleOrNull()

  fun secondaryMuscles(epsilon: Double = DEFAULT_EPSILON): Set<MajorMuscleGroup> =
    majorWeights.filterValues { it < PRIMARY_WEIGHT - epsilon }.keys

  fun effectiveSubRegionShares(group: MajorMuscleGroup): Map<MuscleSubRegion, Double> =
    subRegionShares[group]?.takeIf { it.isNotEmpty() }
      ?: MuscleSubRegion.defaultSharesForGroup(group)

  fun isValid(epsilon: Double = DEFAULT_EPSILON): Boolean {
    if (majorWeights.isEmpty()) return false
    val primaryCount = majorWeights.values.count { abs(it - PRIMARY_WEIGHT) <= epsilon }
    if (primaryCount != 1) return false
    val validWeights = majorWeights.values.all { w ->
      MuscleCreditTier.fromWeight(w, epsilon) != null
    }
    if (!validWeights) return false

    return subRegionShares.all { (group, shares) ->
      shares.isNotEmpty() &&
        shares.keys.all { it.parentGroup == group } &&
        shares.values.all { it >= -epsilon } &&
        abs(shares.values.sum() - 1.0) <= epsilon
    }
  }

  companion object {
    const val PRIMARY_WEIGHT = 1.0
    const val MIN_SECONDARY_WEIGHT = 0.25
    const val MAX_SECONDARY_WEIGHT = 0.50
    const val DEFAULT_EPSILON = 1e-6
  }
}
