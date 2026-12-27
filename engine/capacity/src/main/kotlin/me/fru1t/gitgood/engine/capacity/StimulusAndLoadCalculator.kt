package me.fru1t.gitgood.engine.capacity

import kotlin.math.min
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.datalab.SessionLoadsResult
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal object StimulusAndLoadCalculator {

  fun computeSetStimulus(
    set: CommitSet,
    version: ExerciseVersion,
    preFinalizationCalib: CalibrationSnapshot,
    effectiveRir: Double,
    config: XpEconomyConfig,
  ): Double {
    if (set.attributes.warmup) return 0.0

    val profile = version.measurementProfile
    if (ReactiveScaling.bypassesRepPowerLaw(profile)) {
      return AerobicStimulusHelper.computeAerobicSetStimulus(
        set = set,
        version = version,
        rawReactiveUnits = rawReactiveUnits(set),
        config = config,
      )
    }

    val reactiveBlocks = normalizedReactiveBlocks(set, profile)
    if (reactiveBlocks <= 0.0) return 0.0

    val rEff = min(reactiveBlocks, config.maxEffectiveReps.toDouble())
    val rho = computeRelativeIntensityRho(set, version, preFinalizationCalib, config)
    val rir = when {
      set.attributes.failure -> 0.0
      !effectiveRir.isFinite() -> config.fallbackRir
      else -> effectiveRir.coerceAtLeast(0.0)
    }

    val repFactor = rEff / (1.0 + config.stimulusRepSaturationCoeff * rEff)
    val intensityFactor = config.stimulusIntensityBase +
      config.stimulusIntensityWeight * rho.pow(config.stimulusIntensityExponent)
    val rirFactor = 1.0 / (1.0 + config.stimulusRirCoeff * rir)
    val rawStimulus = repFactor * intensityFactor * rirFactor

    return rawStimulus / config.stimulusReferenceValue
  }

  fun computeSessionLoads(
    exercises: List<SessionExerciseLoadInput>,
    preFinalizationCalib: CalibrationSnapshot,
    effectiveRirBySetId: Map<String, Double>,
    config: XpEconomyConfig,
  ): SessionLoadsResult {
    val muscleLoads = LinkedHashMap<MajorMuscleGroup, Double>()
    val subRegionLoads = LinkedHashMap<MuscleSubRegion, Double>()
    var systemicLoad = 0.0
    var effectiveTonnageSi = 0.0
    var cardioDistanceSi = 0.0
    var workingSetCount = 0

    for (item in exercises) {
      val version = item.version
      val fallbackExerciseRir = item.exercise.rirFeedback?.rirValue ?: config.fallbackRir

      for (set in item.sets) {
        if (set.attributes.warmup) continue
        workingSetCount += 1

        val rir = effectiveRirBySetId[set.id] ?: fallbackExerciseRir
        val stimulus = computeSetStimulus(set, version, preFinalizationCalib, rir, config)
        val rawReactiveUnits = rawReactiveUnits(set)

        if (stimulus > 0.0) {
          systemicLoad += stimulus * version.systemicCostFactor

          for ((muscle, weight) in version.majorSubregionRatios.majorWeights) {
            val muscleCredit = stimulus * weight
            if (muscleCredit <= 0.0) continue

            muscleLoads[muscle] = (muscleLoads[muscle] ?: 0.0) + muscleCredit
            if (muscle == MajorMuscleGroup.CARDIO) {
              val explicitZone = set.targetZone
              if (explicitZone != null) {
                subRegionLoads[explicitZone.subRegion] =
                  (subRegionLoads[explicitZone.subRegion] ?: 0.0) + muscleCredit
              } else {
                val shares = version.majorSubregionRatios.effectiveSubRegionShares(MajorMuscleGroup.CARDIO)
                for ((subRegion, share) in shares) {
                  val subCredit = muscleCredit * share
                  if (subCredit > 0.0) {
                    subRegionLoads[subRegion] = (subRegionLoads[subRegion] ?: 0.0) + subCredit
                  }
                }
              }
            } else {
              val shares = version.majorSubregionRatios.effectiveSubRegionShares(muscle)
              for ((subRegion, share) in shares) {
                val subCredit = muscleCredit * share
                if (subCredit > 0.0) {
                  subRegionLoads[subRegion] = (subRegionLoads[subRegion] ?: 0.0) + subCredit
                }
              }
            }
          }
        }

        effectiveTonnageSi += computeSetEffectiveTonnage(set, version, rawReactiveUnits)
        cardioDistanceSi += computeSetCardioDistance(set, version, rawReactiveUnits)
      }
    }

    return SessionLoadsResult(
      muscleLoads = muscleLoads,
      subRegionLoads = subRegionLoads,
      systemicLoad = systemicLoad,
      effectiveTonnageSi = effectiveTonnageSi,
      cardioDistanceSi = cardioDistanceSi,
      workingSetCount = workingSetCount,
    )
  }

  fun computeRelativeIntensityRho(
    set: CommitSet,
    version: ExerciseVersion,
    preFinalizationCalib: CalibrationSnapshot,
    config: XpEconomyConfig,
  ): Double {
    val a1e = deriveLimitingA1e(
      exerciseId = version.exerciseId,
      pinnedTupleKey = set.pinnedTupleKey,
      unitClass = version.measurementProfile.anchorUnitClass,
      primaryMuscles = version.majorSubregionRatios.primaryMuscles(),
      calib = preFinalizationCalib,
    ) ?: return config.tier0RhoFallback

    val anchorSi = resolveSetAnchorSi(set, version.measurementProfile.anchorUnitClass)
    return (anchorSi / a1e).coerceIn(0.0, 1.0)
  }

  fun resolveSetAnchorSi(
    set: CommitSet,
    unitClass: AnchorUnitClass,
  ): Double = when (unitClass) {
    AnchorUnitClass.MASS_KG -> set.perSideEffectiveLoadSi.coerceAtLeast(0.0)
    else -> (if (set.rawAnchor > 0.0) set.rawAnchor else set.effectiveLoadSi).coerceAtLeast(0.0)
  }

  private fun rawReactiveUnits(set: CommitSet): Double {
    val left = set.actualReactiveLeft
    val right = set.actualReactiveRight
    return if (set.isUnilateralSplit && left != null && right != null) {
      (left + right) / 2.0
    } else {
      set.rawReactive.toDouble()
    }
  }

  private fun normalizedReactiveBlocks(
    set: CommitSet,
    profile: MeasurementProfile,
  ): Double {
    val raw = rawReactiveUnits(set)
    return when {
      ReactiveScaling.usesTenUnitBlocks(profile) -> raw / ReactiveScaling.HOLD_SECONDS_PER_BLOCK
      profile.reactiveDimension == ReactiveDimension.DURATION -> raw / ReactiveScaling.HOLD_SECONDS_PER_BLOCK
      profile.reactiveDimension == ReactiveDimension.DISTANCE -> raw / ReactiveScaling.CARRY_METERS_PER_BLOCK
      else -> raw
    }
  }

  private fun deriveLimitingA1e(
    exerciseId: String,
    pinnedTupleKey: String,
    unitClass: AnchorUnitClass,
    primaryMuscles: Set<MajorMuscleGroup>,
    calib: CalibrationSnapshot,
  ): Double? {
    if (primaryMuscles.isEmpty()) return null
    val scalesByMuscle = calib.muscleScales
      .asSequence()
      .filter {
        it.exerciseId == exerciseId &&
          it.pinnedTupleKey == pinnedTupleKey &&
          it.muscleId in primaryMuscles &&
          it.sem > 0.0
      }
      .associateBy { it.muscleId }

    val msiByMuscle = calib.muscleStrengthIndices
      .asSequence()
      .filter { it.anchorUnitClass == unitClass && it.muscleId in primaryMuscles && it.msi > 0.0 }
      .associateBy { it.muscleId }

    return primaryMuscles
      .mapNotNull { muscle ->
        val sem = scalesByMuscle[muscle]?.sem
        val msi = msiByMuscle[muscle]?.msi
        if (sem != null && msi != null) msi * sem else null
      }
      .minOrNull()
  }

  private fun computeSetEffectiveTonnage(
    set: CommitSet,
    version: ExerciseVersion,
    rawReactiveUnits: Double,
  ): Double {
    val profile = version.measurementProfile
    if (profile.anchorUnitClass != AnchorUnitClass.MASS_KG) return 0.0
    val isRepBased = profile.reactiveDimension == ReactiveDimension.REPS ||
      profile.reactiveDimension == ReactiveDimension.CYCLES
    if (!isRepBased || rawReactiveUnits <= 0.0) return 0.0
    return set.effectiveLoadSi.coerceAtLeast(0.0) * rawReactiveUnits
  }

  private fun computeSetCardioDistance(
    set: CommitSet,
    version: ExerciseVersion,
    rawReactiveUnits: Double,
  ): Double {
    val profile = version.measurementProfile
    return when {
      profile.anchorUnitClass == AnchorUnitClass.DISTANCE_M -> set.rawAnchor.coerceAtLeast(0.0)
      profile.anchorUnitClass == AnchorUnitClass.SPEED_MPS &&
        profile.reactiveDimension == ReactiveDimension.DURATION -> {
        if (set.rawAnchor > 0.0 && rawReactiveUnits > 0.0) {
          set.rawAnchor * rawReactiveUnits
        } else {
          (set.pinnedValues[MetricDimension.DISTANCE] ?: 0.0).coerceAtLeast(0.0)
        }
      }
      profile.reactiveDimension == ReactiveDimension.DISTANCE -> rawReactiveUnits.coerceAtLeast(0.0)
      MajorMuscleGroup.CARDIO in version.majorSubregionRatios.majorWeights &&
        MetricDimension.DISTANCE in set.pinnedValues -> {
        val dist = (set.pinnedValues[MetricDimension.DISTANCE] ?: 0.0).coerceAtLeast(0.0)
        if (profile.reactiveDimension == ReactiveDimension.CYCLES) {
          dist * rawReactiveUnits.coerceAtLeast(0.0)
        } else {
          dist
        }
      }
      else -> 0.0
    }
  }
}
