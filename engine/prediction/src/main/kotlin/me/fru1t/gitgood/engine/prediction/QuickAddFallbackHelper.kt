package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot

/**
 * Resolves today's fallback working anchor and prior-set clone pills for [QuickAddCalculator].
 */
internal object QuickAddFallbackHelper {

  /**
   * Resolves a working anchor from [todaySets] matching [pinnedTupleKey]:
   * latest completed working set first, otherwise first incomplete working set with a non-null `plannedAnchor`.
   */
  fun resolveFallbackWorkingAnchor(
    pinnedTupleKey: String,
    todaySets: List<DraftSet>,
  ): Double? {
    val completedWorking = todaySets
      .filter {
        it.isCompleted &&
          !it.attributes.warmup &&
          it.actualAnchor != null &&
          it.pinnedTupleKey == pinnedTupleKey
      }
      .sortedWith(compareBy<DraftSet> { it.completedAtUtc ?: 0L }.thenBy { it.sequenceIndex })
      .lastOrNull()
    if (completedWorking != null) {
      return completedWorking.actualAnchor
    }

    return todaySets
      .filter {
        !it.isCompleted &&
          !it.attributes.warmup &&
          it.plannedAnchor != null &&
          it.pinnedTupleKey == pinnedTupleKey
      }
      .minByOrNull { it.sequenceIndex }
      ?.plannedAnchor
  }

  fun computeLastSetPill(
    pinnedTupleKey: String,
    profile: MeasurementProfile,
    history: List<CommitSet>,
    todaySets: List<DraftSet>,
    stationSnapshot: StationSnapshot,
    allowNegative: Boolean,
  ): QuickAddPill {
    val todayWorking = todaySets
      .filter {
        it.isCompleted &&
          !it.attributes.warmup &&
          it.actualAnchor != null &&
          it.actualReactive != null &&
          it.pinnedTupleKey == pinnedTupleKey
      }
      .sortedWith(compareBy<DraftSet> { it.completedAtUtc ?: 0L }.thenBy { it.sequenceIndex })
      .lastOrNull()

    if (todayWorking != null) {
      return buildLastSetClone(
        rawAnchor = todayWorking.actualAnchor!!,
        rawReactive = todayWorking.actualReactive!!,
        profile = profile,
        sourceStation = todayWorking.stationSnapshot,
        targetStation = stationSnapshot,
        allowNegative = allowNegative,
      )
    }

    val historyWorking = history
      .filter { !it.attributes.warmup && it.pinnedTupleKey == pinnedTupleKey }
      .sortedWith(compareBy<CommitSet> { it.completedAtUtc }.thenBy { it.sequenceIndex })
      .lastOrNull()

    if (historyWorking != null) {
      return buildLastSetClone(
        rawAnchor = historyWorking.rawAnchor,
        rawReactive = historyWorking.rawReactive,
        profile = profile,
        sourceStation = historyWorking.stationSnapshot,
        targetStation = stationSnapshot,
        allowNegative = allowNegative,
      )
    }

    return QuickAddPill(
      type = QuickAddPillType.LAST_SET,
      label = "Last Set",
      previewSets = emptyList(),
      enabled = false,
    )
  }

  private fun buildLastSetClone(
    rawAnchor: Double,
    rawReactive: Int,
    profile: MeasurementProfile,
    sourceStation: StationSnapshot,
    targetStation: StationSnapshot,
    allowNegative: Boolean,
  ): QuickAddPill {
    val convertedAnchor = if (sourceStation.inputUnit == targetStation.inputUnit) {
      rawAnchor
    } else {
      val si = SiConversions.inputToSi(rawAnchor, sourceStation.inputUnit)
      PredictionMath.roundToIncrement(
        value = SiConversions.siToInput(si, targetStation.inputUnit),
        incrementStep = targetStation.incrementStep,
        allowNegative = allowNegative,
      )
    }
    val isInfinity = ReactiveScaling.isReactiveInfinity(rawReactive, profile)
    val clampedReactive = PredictionMath.clampRawReactiveForProfile(rawReactive, profile)
    return QuickAddPill(
      type = QuickAddPillType.LAST_SET,
      label = "Last Set",
      previewSets = listOf(
        PredictedSetTarget(
          predictedAnchor = convertedAnchor,
          predictedReactive = clampedReactive,
          isReactiveInfinity = isInfinity,
          predictionTier = 1,
          rationale = "Exact clone of prior working set",
        ),
      ),
      enabled = true,
    )
  }
}
