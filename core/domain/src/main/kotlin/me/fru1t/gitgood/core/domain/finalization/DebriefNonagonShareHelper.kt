package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.MajorMuscleGroup

internal data class DebriefNonagonShares(
  val beforeShares: Map<MajorMuscleGroup, Double>,
  val afterShares: Map<MajorMuscleGroup, Double>,
  val targetShares: Map<MajorMuscleGroup, Double>,
)

/**
 * Computes pre-commit (`priorDay`) and post-commit (`commitDay`) 42d Nonagon capacity shares
 * plus the user's target share polygon for finalized Debrief snapshots.
 */
internal object DebriefNonagonShareHelper {
  suspend fun computeShares(
    commitDate: LocalDate,
    derivedCacheStore: DerivedCacheStore,
    preferencesStore: PreferencesStore,
    capacityEngine: CapacityEngine,
  ): DebriefNonagonShares {
    val prefs = preferencesStore.getPreferences()
    val targetShares = MajorMuscleGroup.entries.associateWith {
      prefs.nonagonTargetSharesMap[it] ?: it.defaultNonagonShare
    }
    val priorDay = commitDate.minusDays(1)
    val priorSnaps = derivedCacheStore.observeDailySnapshots(priorDay, priorDay).first()
    val afterSnaps = derivedCacheStore.observeDailySnapshots(commitDate, commitDate).first()

    val afterShares = if (afterSnaps.isEmpty()) {
      emptyMap()
    } else {
      val caps = afterSnaps.associate { it.muscleId to it.capacity42d.coerceAtLeast(0.0) }
      capacityEngine.computeNonagon(caps, targetShares).vertices
        .associate { it.muscleId to it.actualCapacityShare }
    }

    val beforeShares = if (priorSnaps.isEmpty()) {
      emptyMap()
    } else {
      val caps = priorSnaps.associate { it.muscleId to it.capacity42d.coerceAtLeast(0.0) }
      capacityEngine.computeNonagon(caps, targetShares).vertices
        .associate { it.muscleId to it.actualCapacityShare }
    }

    return DebriefNonagonShares(
      beforeShares = beforeShares,
      afterShares = afterShares,
      targetShares = targetShares,
    )
  }
}
