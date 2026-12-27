package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.NonagonResult
import me.fru1t.gitgood.core.contracts.datalab.NonagonVertex
import me.fru1t.gitgood.core.contracts.datalab.SubRegionBalanceView
import me.fru1t.gitgood.core.contracts.datalab.SubRegionRow
import me.fru1t.gitgood.core.contracts.datalab.SubRegionSetInput
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal object BalanceAndFloorCalculator {

  private const val MAX_NONAGON_SCORE = 2.0
  private const val MILLIS_PER_MINUTE = 60_000.0
  private const val DENSITY_PRE_SET_CREDIT_MINUTES = 0.75

  fun computeNonagon(
    capacities: Map<MajorMuscleGroup, Double>,
    targetShares: Map<MajorMuscleGroup, Double>,
    populationFloors: Map<MajorMuscleGroup, Double>,
    config: XpEconomyConfig,
  ): NonagonResult {
    val safeCaps = MajorMuscleGroup.entries.associateWith {
      (capacities[it] ?: 0.0).coerceAtLeast(0.0)
    }
    val totalCapacity = safeCaps.values.sum()
    val resolvedTargetShares = MajorMuscleGroup.entries.associateWith {
      targetShares[it] ?: it.defaultNonagonShare
    }
    val normalizedUnclamped = MajorMuscleGroup.entries.associateWith { muscle ->
      val targetShare = resolvedTargetShares.getValue(muscle)
      val cap = safeCaps.getValue(muscle)
      if (targetShare > 0.0) cap / targetShare else 0.0
    }
    val sortedAll = normalizedUnclamped.values.sorted()
    val medianAll = medianOf(sortedAll)
    val anchor = if (medianAll > 0.0) {
      medianAll
    } else {
      medianOf(sortedAll.filter { it > 0.0 })
    }

    val vertices = MajorMuscleGroup.entries.map { muscle ->
      val cap = safeCaps.getValue(muscle)
      val actualShare = if (totalCapacity > 0.0) cap / totalCapacity else 0.0
      val targetShare = resolvedTargetShares.getValue(muscle)
      val normalizedScore = if (anchor > 0.0 && targetShare > 0.0) {
        min(normalizedUnclamped.getValue(muscle) / anchor, MAX_NONAGON_SCORE)
      } else {
        0.0
      }
      val floor = populationFloors[muscle]
      val floorRatio = if (floor != null && floor > 0.0) cap / floor else null
      NonagonVertex(
        muscleId = muscle,
        capacity42d = cap,
        actualCapacityShare = actualShare,
        targetCapacityShare = targetShare,
        nonagonNormalizedScore = normalizedScore,
        populationFloorRatio = floorRatio,
        activeThresholdMet = cap >= config.activeMuscleCapacityThreshold,
      )
    }

    val shoulderCap = safeCaps.getValue(MajorMuscleGroup.SHOULDERS)
    val legCap = safeCaps.getValue(MajorMuscleGroup.LEGS)
    val backCap = safeCaps.getValue(MajorMuscleGroup.BACK)

    val pushCapacity = safeCaps.getValue(MajorMuscleGroup.CHEST) +
      safeCaps.getValue(MajorMuscleGroup.TRICEPS) +
      shoulderCap * (MuscleSubRegion.FRONT_DELT.defaultShare + MuscleSubRegion.SIDE_DELT.defaultShare)

    val pullCapacity = backCap +
      safeCaps.getValue(MajorMuscleGroup.BICEPS) +
      safeCaps.getValue(MajorMuscleGroup.FOREARMS) +
      shoulderCap * MuscleSubRegion.REAR_DELT.defaultShare

    val pushPullRatio = if (pullCapacity > 0.0) pushCapacity / pullCapacity else null

    val posteriorCapacity = legCap * (MuscleSubRegion.HAMSTRINGS.defaultShare + MuscleSubRegion.GLUTES.defaultShare) +
      backCap * MuscleSubRegion.LOWER_BACK.defaultShare
    val quadsCapacity = legCap * MuscleSubRegion.QUADS.defaultShare
    val posteriorQuadsRatio = if (quadsCapacity > 0.0) posteriorCapacity / quadsCapacity else null

    return NonagonResult(
      vertices = vertices,
      pushPullRatio = pushPullRatio,
      posteriorQuadsRatio = posteriorQuadsRatio,
    )
  }

  fun computeSubRegionBalance(
    muscleId: MajorMuscleGroup,
    sets: List<SubRegionSetInput>,
    window: SubRegionWindow,
    asOfDate: LocalDate,
    targets: Map<MuscleSubRegion, Double>,
    recentBalanceBonusEarned: Boolean,
    config: XpEconomyConfig,
  ): SubRegionBalanceView {
    val fromDate = when (window) {
      SubRegionWindow.DAYS_7 -> asOfDate.minusDays(6)
      SubRegionWindow.DAYS_42 -> asOfDate.minusDays(41)
      SubRegionWindow.SEASON -> SeasonId.fromLocalDate(asOfDate).startLocalDate
    }

    val totals = LinkedHashMap<MuscleSubRegion, Double>()
    for (input in sets) {
      if (input.localDate.isBefore(fromDate) || input.localDate.isAfter(asOfDate)) continue
      if (input.set.attributes.warmup) continue

      val muscleWeight = input.version.majorSubregionRatios.majorWeights[muscleId] ?: 0.0
      if (muscleWeight <= 0.0) continue

      val stimulus = resolveSubRegionSetStimulus(input, config)
      if (stimulus <= 0.0) continue

      val muscleCredit = stimulus * muscleWeight
      if (muscleId == MajorMuscleGroup.CARDIO) {
        val explicitZone = input.set.targetZone
        if (explicitZone != null) {
          totals[explicitZone.subRegion] = (totals[explicitZone.subRegion] ?: 0.0) + muscleCredit
        } else {
          val shares = input.version.majorSubregionRatios.effectiveSubRegionShares(MajorMuscleGroup.CARDIO)
          for ((subRegion, share) in shares) {
            val credit = muscleCredit * share
            if (credit > 0.0) {
              totals[subRegion] = (totals[subRegion] ?: 0.0) + credit
            }
          }
        }
      } else {
        val shares = input.version.majorSubregionRatios.effectiveSubRegionShares(muscleId)
        for ((subRegion, share) in shares) {
          val credit = muscleCredit * share
          if (credit > 0.0) {
            totals[subRegion] = (totals[subRegion] ?: 0.0) + credit
          }
        }
      }
    }

    val subRegions = MuscleSubRegion.forGroup(muscleId)
    val targetBySubRegion = subRegions.associateWith { targets[it] ?: it.defaultShare }
    val targetedTotalLoad = subRegions
      .filter { targetBySubRegion.getValue(it) > 0.0 }
      .sumOf { totals[it] ?: 0.0 }
    val allSubLoad = totals.values.sum()

    var l1Error = 0.0
    val rows = subRegions.map { subRegion ->
      val targetShare = targetBySubRegion.getValue(subRegion)
      val load = totals[subRegion] ?: 0.0
      if (targetShare > 0.0) {
        val actualShare = if (targetedTotalLoad > 0.0) load / targetedTotalLoad else 0.0
        val deltaShare = actualShare - targetShare
        l1Error += abs(deltaShare)
        SubRegionRow(
          subRegion = subRegion,
          targetShare = targetShare,
          actualShare = actualShare,
          deltaShare = deltaShare,
        )
      } else {
        val actualShare = if (allSubLoad > 0.0) load / allSubLoad else 0.0
        SubRegionRow(
          subRegion = subRegion,
          targetShare = targetShare,
          actualShare = actualShare,
          deltaShare = 0.0,
        )
      }
    }

    return SubRegionBalanceView(
      muscleId = muscleId,
      window = window,
      rows = rows,
      l1Error = l1Error,
      recentBalanceBonusEarned = recentBalanceBonusEarned,
    )
  }

  fun computeWorkoutDensity(
    tonnageSi: Double,
    elapsedMs: Long,
  ): Double {
    val safeTonnage = tonnageSi.coerceAtLeast(0.0)
    val elapsedMinutes = elapsedMs.coerceAtLeast(0L) / MILLIS_PER_MINUTE
    return safeTonnage / (elapsedMinutes + DENSITY_PRE_SET_CREDIT_MINUTES)
  }

  fun computePopulationFloor(
    muscleId: MajorMuscleGroup,
    age: Int?,
    sex: BiologicalSex?,
    config: XpEconomyConfig,
  ): Double {
    val baseFloor = if (muscleId.isLargeGroup) {
      config.populationFloorLargeWeekly
    } else {
      config.populationFloorSmallWeekly
    }

    val ageFactor = if (age == null || age < config.populationAgeReferenceStart) {
      1.0
    } else {
      val clampedAge = age.coerceAtMost(config.populationAgeReferenceEnd)
      val yearsAboveStart = clampedAge - config.populationAgeReferenceStart
      max(
        config.populationAgeFloorFactor,
        1.0 - config.populationAgeSlopePerYear * yearsAboveStart,
      )
    }

    val sexFactor = when (sex) {
      BiologicalSex.FEMALE -> config.populationSexFemaleFactor
      BiologicalSex.MALE, BiologicalSex.UNSPECIFIED, null -> 1.0
    }

    return baseFloor * ageFactor * sexFactor
  }

  private fun resolveSubRegionSetStimulus(
    input: SubRegionSetInput,
    config: XpEconomyConfig,
  ): Double {
    if (input.set.setStimulus > 0.0) return input.set.setStimulus
    val anchor1Rm = input.anchor1RmSi
    val calib = if (anchor1Rm != null && anchor1Rm > 0.0) {
      val primary = input.version.majorSubregionRatios.primaryMuscles().firstOrNull()
      if (primary != null) {
        CalibrationSnapshot(
          muscleScales = listOf(
            ExerciseMuscleScale(
              exerciseId = input.version.exerciseId,
              pinnedTupleKey = input.set.pinnedTupleKey,
              muscleId = primary,
              sem = 1.0,
              updatedAtUtc = 0L,
            ),
          ),
          muscleStrengthIndices = listOf(
            MuscleStrengthIndex(
              muscleId = primary,
              anchorUnitClass = input.version.measurementProfile.anchorUnitClass,
              msi = anchor1Rm,
              updatedAtUtc = 0L,
            ),
          ),
        )
      } else {
        CalibrationSnapshot()
      }
    } else {
      CalibrationSnapshot()
    }
    return StimulusAndLoadCalculator.computeSetStimulus(
      set = input.set,
      version = input.version,
      preFinalizationCalib = calib,
      effectiveRir = config.fallbackRir,
      config = config,
    )
  }

  private fun medianOf(sortedValues: List<Double>): Double {
    if (sortedValues.isEmpty()) return 0.0
    val n = sortedValues.size
    return if (n % 2 == 1) {
      sortedValues[n / 2]
    } else {
      (sortedValues[n / 2 - 1] + sortedValues[n / 2]) / 2.0
    }
  }
}
