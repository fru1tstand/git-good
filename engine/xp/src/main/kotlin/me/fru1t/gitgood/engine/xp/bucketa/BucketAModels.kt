package me.fru1t.gitgood.engine.xp.bucketa

import kotlin.math.floor
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup

/**
 * Dampener state applied exclusively to Capacity High Crits (`v1 XP_ECONOMY.md` §1 & §7 #8).
 * Missing entries in [qualifyingSessionsByMuscle] default to `>= 6` sessions (`1.0×`).
 * A `null` [layoffReentryDay] (or `> 14`) applies no layoff ramp dampener (`1.0×`).
 */
data class CapacityHighDampenerContext(
  val qualifyingSessionsByMuscle: Map<MajorMuscleGroup, Int> = emptyMap(),
  val layoffReentryDay: Int? = null,
)

/** Per-muscle Bucket A component breakdown for auditability and testing. */
data class BucketAMuscleBreakdown(
  val muscle: MajorMuscleGroup,
  val baseSetXpRaw: Double,
  val outcomeBonusXpRaw: Double,
  val prCritXpRaw: Double,
  val capacityHighCritXpRaw: Double,
  val exactTotalXp: Double,
  val allocatedXp: Int,
)

/** Complete day-level Bucket A calculation output ready for ledger delta emission. */
data class BucketACalculationResult(
  val totalBucketAXp: Int,
  val exactTotalBucketAXp: Double,
  val capacityRatioR: Double,
  val mCapFactor: Double,
  val multiplierBreakdown: MultiplierBreakdown,
  val perMuscleXp: Map<MajorMuscleGroup, Int>,
  val muscleBreakdowns: Map<MajorMuscleGroup, BucketAMuscleBreakdown>,
  val prCritExercisesAwarded: Set<String>,
  val capacityHighMusclesAwarded: Set<MajorMuscleGroup>,
)

/**
 * Largest-remainder (Hamilton) integer apportionment across all 9 [MajorMuscleGroup]s so
 * `sum(perMuscleIntXp.values) == round(sum(exactByMuscle.values))` with zero ledger drift.
 */
internal object LargestRemainderAllocator {

  data class Allocation(
    val totalIntXp: Int,
    val exactTotalXp: Double,
    val perMuscleIntXp: Map<MajorMuscleGroup, Int>,
  )

  fun allocate(exactByMuscle: Map<MajorMuscleGroup, Double>): Allocation {
    val sanitized = MajorMuscleGroup.entries.associateWith {
      (exactByMuscle[it] ?: 0.0).let { v -> if (v.isFinite() && v > 0.0) v else 0.0 }
    }
    val exactTotal = sanitized.values.sum()
    val targetTotalInt = exactTotal.roundToInt()
    val floors = sanitized.mapValues { (_, value) -> floor(value).toInt() }
    val allocated = floors.toMutableMap()

    val remainderUnits = targetTotalInt - floors.values.sum()
    if (remainderUnits > 0) {
      val candidates = MajorMuscleGroup.entries
        .filter { sanitized.getValue(it) > 0.0 }
        .sortedWith(
          compareByDescending<MajorMuscleGroup> { muscle ->
            sanitized.getValue(muscle) - floors.getValue(muscle)
          }.thenBy { it.ordinal },
        )
      val toDistribute = minOf(remainderUnits, candidates.size)
      for (i in 0 until toDistribute) {
        val muscle = candidates[i]
        allocated[muscle] = allocated.getValue(muscle) + 1
      }
    }

    return Allocation(
      totalIntXp = allocated.values.sum(),
      exactTotalXp = exactTotal,
      perMuscleIntXp = allocated,
    )
  }
}
