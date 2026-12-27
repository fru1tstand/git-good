package me.fru1t.gitgood.core.domain.finalization

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Aerobic set-equivalent, template duration, and median-anchored helpers for [BranchBalanceCalculator].
 */
internal object BranchBalanceAerobicHelper {

  private const val SECONDS_PER_MINUTE = 60.0
  private const val SECONDS_PER_SET = 45
  private const val TRANSITION_SECONDS_PER_EX = 120
  private const val NOMINAL_SPEED_MPS = 3.0
  private const val NOMINAL_CYCLE_ANCHOR_SEC = 30.0
  private const val MIN_CARDIO_GOAL_SECONDS_FOR_SLOT = 60

  fun accumulateExactExercise(
    item: TemplateItemDraft,
    version: ExerciseVersion,
    muscleLoad: MutableMap<MajorMuscleGroup, Double>,
    subRegionLoad: Map<MajorMuscleGroup, MutableMap<MuscleSubRegion, Double>>,
    config: XpEconomyConfig,
  ) {
    val sets = item.targetSetCount.coerceAtLeast(1).toDouble()
    val profile = version.measurementProfile
    if (profile.isSteadyStateCardio || profile.isCycleConditioning) {
      val rawMinutes = resolveCardioMinutes(item, profile, sets)
      val effMinutes = effectiveCardioMinutes(rawMinutes, config)
      val explicitZone = item.targetZone
      val cardioShares = version.majorSubregionRatios.effectiveSubRegionShares(MajorMuscleGroup.CARDIO)
      val totalAerobicSetEq = if (explicitZone != null) {
        effMinutes / zoneMinutesPerSetEq(explicitZone.subRegion, config)
      } else {
        cardioShares.entries.sumOf { (sr, share) ->
          if (share > 0.0) (effMinutes * share) / zoneMinutesPerSetEq(sr, config) else 0.0
        }
      }
      if (totalAerobicSetEq <= 0.0) return
      for ((muscle, credit) in version.majorSubregionRatios.majorWeights) {
        val amount = totalAerobicSetEq * credit
        if (amount <= 0.0) continue
        muscleLoad[muscle] = muscleLoad.getValue(muscle) + amount
        val subMap = subRegionLoad.getValue(muscle)
        if (muscle == MajorMuscleGroup.CARDIO && explicitZone != null) {
          subMap[explicitZone.subRegion] = subMap.getValue(explicitZone.subRegion) + amount
        } else {
          val shares = version.majorSubregionRatios.effectiveSubRegionShares(muscle)
          for ((sub, share) in shares) {
            if (share > 0.0) subMap[sub] = subMap.getValue(sub) + amount * share
          }
        }
      }
      return
    }

    for ((muscle, credit) in version.majorSubregionRatios.majorWeights) {
      val amount = sets * credit
      muscleLoad[muscle] = muscleLoad.getValue(muscle) + amount
      val shares = version.majorSubregionRatios.effectiveSubRegionShares(muscle)
      val subMap = subRegionLoad.getValue(muscle)
      for ((sub, share) in shares) {
        subMap[sub] = subMap.getValue(sub) + amount * share
      }
    }
  }

  fun accumulateSlot(
    item: TemplateItemDraft,
    muscle: MajorMuscleGroup,
    shares: Map<MuscleSubRegion, Double>,
    isDurationCardioSlot: Boolean,
    muscleLoad: MutableMap<MajorMuscleGroup, Double>,
    subRegionLoad: Map<MajorMuscleGroup, MutableMap<MuscleSubRegion, Double>>,
    config: XpEconomyConfig,
  ) {
    val sets = item.targetSetCount.coerceAtLeast(1).toDouble()
    val avgGoal = (item.reactiveGoalMin + item.reactiveGoalMax) / 2.0
    val treatAsAerobic = muscle == MajorMuscleGroup.CARDIO &&
      (isDurationCardioSlot || item.targetZone != null || item.reactiveGoalMin >= MIN_CARDIO_GOAL_SECONDS_FOR_SLOT)
    val effectiveSets = if (treatAsAerobic) {
      val effMinutes = effectiveCardioMinutes((sets * avgGoal) / SECONDS_PER_MINUTE, config)
      val zone = item.targetZone
      if (zone != null) {
        effMinutes / zoneMinutesPerSetEq(zone.subRegion, config)
      } else {
        shares.entries.sumOf { (sr, share) ->
          if (share > 0.0) (effMinutes * share) / zoneMinutesPerSetEq(sr, config) else 0.0
        }
      }
    } else {
      sets
    }
    muscleLoad[muscle] = muscleLoad.getValue(muscle) + effectiveSets
    val subMap = subRegionLoad.getValue(muscle)
    val explicitZone = item.targetZone
    val slotSub = item.slotSubRegionId
    when {
      muscle == MajorMuscleGroup.CARDIO && explicitZone != null ->
        subMap[explicitZone.subRegion] = subMap.getValue(explicitZone.subRegion) + effectiveSets
      slotSub != null && slotSub.parentGroup == muscle ->
        subMap[slotSub] = subMap.getValue(slotSub) + effectiveSets
      else -> for ((sub, share) in shares) {
        subMap[sub] = subMap.getValue(sub) + effectiveSets * share
      }
    }
  }

  fun estimateTemplateDurationMinutes(
    items: List<TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
  ): Int {
    if (items.isEmpty()) return 0
    var totalSeconds = 0
    val consumedIndices = HashSet<Int>()

    for (idx in items.indices) {
      if (idx in consumedIndices) continue
      val item = items[idx]
      val ssGroup = item.supersetGroupId
      if (ssGroup.isNullOrBlank()) {
        consumedIndices.add(idx)
        val totalSets = max(0, item.targetSetCount) + max(0, item.warmupSetCount)
        val workPerSet = resolveWorkSecondsPerSet(item, exercisesById, familiesById)
        val restSec = resolveRestSeconds(item, exercisesById, defaultRestSeconds)
        val restIntervals = max(0, item.targetSetCount - 1)
        totalSeconds += totalSets * workPerSet + restIntervals * restSec + TRANSITION_SECONDS_PER_EX
      } else {
        val groupIndices = items.indices.filter { items[it].supersetGroupId == ssGroup }
        consumedIndices.addAll(groupIndices)
        val groupItems = groupIndices.map { items[it] }
        val workSeconds = groupItems.sumOf { gItem ->
          val totalSets = max(0, gItem.targetSetCount) + max(0, gItem.warmupSetCount)
          totalSets * resolveWorkSecondsPerSet(gItem, exercisesById, familiesById)
        }
        val maxWorkingSets = groupItems.maxOf { max(0, it.targetSetCount) }
        val maxRestSec = groupItems.maxOf { resolveRestSeconds(it, exercisesById, defaultRestSeconds) }
        val roundRests = max(0, maxWorkingSets - 1) * maxRestSec
        totalSeconds += workSeconds + roundRests + TRANSITION_SECONDS_PER_EX
      }
    }
    return max(1, (totalSeconds / SECONDS_PER_MINUTE).roundToInt())
  }

  fun medianOf(sortedValues: List<Double>): Double {
    if (sortedValues.isEmpty()) return 0.0
    val n = sortedValues.size
    return if (n % 2 == 1) sortedValues[n / 2] else (sortedValues[n / 2 - 1] + sortedValues[n / 2]) / 2.0
  }

  private fun resolveWorkSecondsPerSet(
    item: TemplateItem,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
  ): Int {
    val reactiveDim = when (item.itemType) {
      TemplateItemType.EXACT_EXERCISE ->
        item.exerciseId?.let { exercisesById[it]?.activeVersion?.measurementProfile?.reactiveDimension }
      TemplateItemType.FAMILY_SLOT ->
        item.slotFamilyId?.let { familiesById[it]?.reactiveDimension }
      TemplateItemType.MUSCLE_SLOT ->
        if (item.slotMajorMuscleId == MajorMuscleGroup.CARDIO && item.reactiveGoalMin >= MIN_CARDIO_GOAL_SECONDS_FOR_SLOT) {
          ReactiveDimension.DURATION
        } else {
          null
        }
    }
    return if (reactiveDim == ReactiveDimension.DURATION) {
      ((item.reactiveGoalMin + item.reactiveGoalMax) / 2).coerceAtLeast(SECONDS_PER_SET)
    } else {
      SECONDS_PER_SET
    }
  }

  private fun resolveRestSeconds(
    item: TemplateItem,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
  ): Int {
    val exerciseRest = item.exerciseId?.let { exercisesById[it]?.exercise?.defaultRestSeconds }
    return (item.restSecondsOverride ?: exerciseRest ?: defaultRestSeconds).coerceAtLeast(0)
  }

  private fun resolveCardioMinutes(
    item: TemplateItemDraft,
    profile: MeasurementProfile,
    sets: Double,
  ): Double {
    val avgGoal = (item.reactiveGoalMin + item.reactiveGoalMax) / 2.0
    if (avgGoal <= 0.0) return 0.0
    val secondsPerSet = when {
      profile.isCycleConditioning -> avgGoal * NOMINAL_CYCLE_ANCHOR_SEC
      profile.reactiveDimension == ReactiveDimension.DISTANCE -> avgGoal / NOMINAL_SPEED_MPS
      else -> avgGoal
    }
    return (sets * secondsPerSet) / SECONDS_PER_MINUTE
  }

  private fun effectiveCardioMinutes(rawMinutes: Double, config: XpEconomyConfig): Double {
    if (rawMinutes <= 0.0 || !rawMinutes.isFinite()) return 0.0
    val capStart = config.cardioSoftCapStartMinutes
    if (rawMinutes <= capStart) return rawMinutes
    val scale = config.cardioSoftCapLogScaleMinutes
    return capStart + scale * ln(1.0 + (rawMinutes - capStart) / scale)
  }

  private fun zoneMinutesPerSetEq(subRegion: MuscleSubRegion, config: XpEconomyConfig): Double =
    when (subRegion) {
      MuscleSubRegion.ZONE_2 -> config.cardioZone2MinutesPerSetEq
      MuscleSubRegion.ZONE_3_4 -> config.cardioZone34MinutesPerSetEq
      MuscleSubRegion.ZONE_5 -> config.cardioZone5MinutesPerSetEq
      else -> config.cardioZone34MinutesPerSetEq
    }
}
