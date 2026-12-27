package me.fru1t.gitgood.engine.capacity

import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Bit flags encoded in [DerivedDailySnapshot.activeRecoveryMask]. */
object RecoveryMaskBits {
  const val NONE: Int = 0
  const val DELOAD: Int = 1 shl 0
  const val INJURY: Int = 1 shl 1
  const val VACATION: Int = 1 shl 2
  const val LAYOFF_REENTRY: Int = 1 shl 3
}

internal object RecoveryAndWatermarkHelpers {

  fun evaluateNeglectState(
    capacity42d: Double,
    acute7d: Double,
    coldStartSessions: Int,
    isInjuryFlagged: Boolean,
    config: XpEconomyConfig,
  ): NeglectState {
    if (isInjuryFlagged) return NeglectState.NONE
    if (coldStartSessions < config.coldStartSessionThreshold) return NeglectState.NONE
    if (capacity42d < config.activeMuscleCapacityThreshold) return NeglectState.NONE

    val ratio = acute7d / capacity42d
    return when {
      ratio < config.neglectNeglectedRatio -> NeglectState.NEGLECTED
      ratio < config.neglectWarningRatio -> NeglectState.WARNING
      else -> NeglectState.NONE
    }
  }

  fun evaluateSubRegionBalanceEligibility(
    l1Before: Double,
    l1After: Double,
    watermark: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Boolean =
    l1After <= l1Before - config.subRegionL1ImprovementMinDelta && l1After < watermark

  fun resolveEffectiveMode(
    inLayoffIdle: Boolean,
    isVacationActive: Boolean,
    hasQualifyingCommit: Boolean,
    isInjured: Boolean,
    isDeload: Boolean,
  ): EffectiveRecoveryMode {
    val candidates = buildList {
      if (inLayoffIdle) add(EffectiveRecoveryMode.LAYOFF_REENTRY)
      if (isVacationActive && !hasQualifyingCommit) add(EffectiveRecoveryMode.VACATION)
      if (isInjured) add(EffectiveRecoveryMode.INJURY)
      if (isDeload) add(EffectiveRecoveryMode.DELOAD)
    }
    return EffectiveRecoveryMode.resolvePrecedence(candidates)
  }

  fun computeRecoveryMask(
    effectiveMode: EffectiveRecoveryMode,
    isInLayoffRamp: Boolean,
  ): Int {
    var mask = when (effectiveMode) {
      EffectiveRecoveryMode.NONE -> RecoveryMaskBits.NONE
      EffectiveRecoveryMode.DELOAD -> RecoveryMaskBits.DELOAD
      EffectiveRecoveryMode.INJURY -> RecoveryMaskBits.INJURY
      EffectiveRecoveryMode.VACATION -> RecoveryMaskBits.VACATION
      EffectiveRecoveryMode.LAYOFF_REENTRY -> RecoveryMaskBits.LAYOFF_REENTRY
    }
    if (isInLayoffRamp && effectiveMode != EffectiveRecoveryMode.VACATION) {
      mask = mask or RecoveryMaskBits.LAYOFF_REENTRY
    }
    return mask
  }

  fun updateWatermarkForDay(
    muscle: MajorMuscleGroup,
    dayInput: DailyLoadInput?,
    watermarkMap: MutableMap<MajorMuscleGroup, Double>,
    driftDaysByMuscle: MutableMap<MajorMuscleGroup, Int>,
    config: XpEconomyConfig,
  ): Double {
    val targetedSubRegions = MuscleSubRegion.forGroup(muscle).filter { it.defaultShare > 0.0 }
    val targetedTotalLoad = targetedSubRegions.sumOf {
      dayInput?.subRegionLoads?.get(it)?.coerceAtLeast(0.0) ?: 0.0
    }
    if (targetedTotalLoad <= 0.0) {
      val currentDrift = driftDaysByMuscle[muscle] ?: 0
      if (currentDrift > 0) {
        driftDaysByMuscle[muscle] = currentDrift + 1
      }
      return 0.0
    }

    val l1Error = targetedSubRegions.sumOf { subRegion ->
      val actualShare = (dayInput?.subRegionLoads?.get(subRegion)?.coerceAtLeast(0.0) ?: 0.0) / targetedTotalLoad
      abs(actualShare - subRegion.defaultShare)
    }

    val prevWatermark = watermarkMap[muscle]
    when {
      prevWatermark == null -> {
        watermarkMap[muscle] = l1Error
        driftDaysByMuscle[muscle] = 0
      }
      l1Error < prevWatermark -> {
        watermarkMap[muscle] = l1Error
        driftDaysByMuscle[muscle] = 0
      }
      l1Error >= prevWatermark + config.subRegionWatermarkUpwardDriftThreshold -> {
        val driftDays = (driftDaysByMuscle[muscle] ?: 0) + 1
        if (driftDays >= config.subRegionWatermarkResetDays) {
          watermarkMap[muscle] = l1Error
          driftDaysByMuscle[muscle] = 0
        } else {
          driftDaysByMuscle[muscle] = driftDays
        }
      }
      else -> {
        driftDaysByMuscle[muscle] = 0
      }
    }

    return l1Error
  }
}
