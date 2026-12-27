package me.fru1t.gitgood.engine.capacity

import kotlin.math.ln
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Steady-state cardio (`P06`–`P10`) and cycle conditioning (`P05`) aerobic stimulus helper. */
internal object AerobicStimulusHelper {

  private const val SECONDS_PER_MINUTE = 60.0

  fun computeAerobicSetStimulus(
    set: CommitSet,
    version: ExerciseVersion,
    rawReactiveUnits: Double,
    config: XpEconomyConfig,
  ): Double {
    val durationSeconds = resolveCardioDurationSeconds(set, version.measurementProfile, rawReactiveUnits)
    if (durationSeconds <= 0.0 || !durationSeconds.isFinite()) return 0.0

    val effMinutes = effectiveCardioMinutes(durationSeconds / SECONDS_PER_MINUTE, config)
    if (effMinutes <= 0.0) return 0.0

    val explicitZone = set.targetZone
    if (explicitZone != null) {
      return effMinutes / zoneMinutesPerSetEq(explicitZone.subRegion, config)
    }

    val shares = version.majorSubregionRatios.effectiveSubRegionShares(MajorMuscleGroup.CARDIO)
    return shares.entries.sumOf { (subRegion, share) ->
      if (share > 0.0) (effMinutes * share) / zoneMinutesPerSetEq(subRegion, config) else 0.0
    }
  }

  fun effectiveCardioMinutes(
    rawMinutes: Double,
    config: XpEconomyConfig,
  ): Double {
    if (rawMinutes <= 0.0 || !rawMinutes.isFinite()) return 0.0
    val capStart = config.cardioSoftCapStartMinutes
    if (rawMinutes <= capStart) return rawMinutes
    val scale = config.cardioSoftCapLogScaleMinutes
    return capStart + scale * ln(1.0 + (rawMinutes - capStart) / scale)
  }

  private fun resolveCardioDurationSeconds(
    set: CommitSet,
    profile: MeasurementProfile,
    rawReactiveUnits: Double,
  ): Double {
    if (rawReactiveUnits <= 0.0) return 0.0
    return when {
      profile.isCycleConditioning -> {
        if (set.rawAnchor > 0.0) set.rawAnchor * rawReactiveUnits else 0.0
      }
      profile.anchorUnitClass == AnchorUnitClass.SPEED_MPS &&
        profile.reactiveDimension == ReactiveDimension.DISTANCE -> {
        if (set.rawAnchor > 0.0) rawReactiveUnits / set.rawAnchor else 0.0
      }
      profile.reactiveDimension == ReactiveDimension.DURATION -> rawReactiveUnits
      else -> 0.0
    }
  }

  private fun zoneMinutesPerSetEq(
    subRegion: MuscleSubRegion,
    config: XpEconomyConfig,
  ): Double = when (subRegion) {
    MuscleSubRegion.ZONE_2 -> config.cardioZone2MinutesPerSetEq
    MuscleSubRegion.ZONE_3_4 -> config.cardioZone34MinutesPerSetEq
    MuscleSubRegion.ZONE_5 -> config.cardioZone5MinutesPerSetEq
    else -> config.cardioZone34MinutesPerSetEq
  }
}
