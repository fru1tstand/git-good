package me.fru1t.gitgood.engine.prediction

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure power-law, fatigue, effort-slider, layoff-ramp, and SI/station conversion helpers
 * used across `:engine:prediction`.
 */
object PredictionMath {
  const val MIN_REACTIVE: Int = 1
  const val MAX_REACTIVE: Int = 30
  const val DEFAULT_DECAY_KE: Double = 0.075

  /** Evaluates `A(R) = a1Si * R^(-ke)` strictly over `R in [1, 30]`. */
  fun anchorAtReactive(a1Si: Double, ke: Double, reactive: Int): Double {
    val boundedR = reactive.coerceIn(MIN_REACTIVE, MAX_REACTIVE).toDouble()
    val safeKe = safeDecayExponent(ke)
    return a1Si * boundedR.pow(-safeKe)
  }

  /**
   * Computes implied reactive repetitions `R = (a1Si / targetEffectiveSi)^(1 / ke)` on the curve.
   * Returns `Double.POSITIVE_INFINITY` when [targetEffectiveSi] is non-positive while [a1Si] > 0.
   */
  fun impliedReactive(a1Si: Double, ke: Double, targetEffectiveSi: Double): Double {
    if (a1Si <= 0.0) return 0.0
    if (targetEffectiveSi <= 0.0) return Double.POSITIVE_INFINITY
    val safeKe = safeDecayExponent(ke)
    return (a1Si / targetEffectiveSi).pow(1.0 / safeKe)
  }

  /** Computes `phi(F) = max(0.75, 1.0 - 0.025 * F(m))` from cumulative working stimulus. */
  fun computeIntraSessionFatigue(
    cumulativeWorkingStimulus: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    val f = max(0.0, cumulativeWorkingStimulus)
    return max(config.intraSessionFatigueFloor, 1.0 - config.intraSessionFatigueStep * f)
  }

  /**
   * Computes the Layoff 14-day gentle re-entry anchor scale:
   * `0.85 + 0.15 * (d - 1) / 13.0` for `d in 1..14`, and `1.0` otherwise.
   */
  fun computeLayoffRampScale(
    daysSinceReturn: Int,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    if (daysSinceReturn !in 1..config.layoffRampDays) return 1.0
    val denom = (config.layoffRampDays - 1).coerceAtLeast(1).toDouble()
    val progress = (daysSinceReturn - 1) / denom
    return config.layoffAnchorStartScale + (1.0 - config.layoffAnchorStartScale) * progress
  }

  /**
   * Piecewise-linear Effort Slider (`0..10`) overload fraction:
   * `0 -> 0%`, `5 -> +1.5%`, `10 -> +4.0%`.
   */
  fun effortOverloadFraction(
    effortSlider: Int,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    val clamped = effortSlider.coerceIn(0, 10)
    return if (clamped <= 5) {
      val t = clamped / 5.0
      config.effortSliderLowOverload + t * (config.effortSliderMidOverload - config.effortSliderLowOverload)
    } else {
      val t = (clamped - 5) / 5.0
      config.effortSliderMidOverload + t * (config.effortSliderHighOverload - config.effortSliderMidOverload)
    }
  }

  /** Smoothly maps inter-session muscle freshness (`C_m - A_m`) into `[0.92, 1.04]`. */
  fun freshnessMultiplier(
    primaryMuscles: Set<MajorMuscleGroup>,
    muscleFreshness: Map<MajorMuscleGroup, Double>,
  ): Double {
    if (primaryMuscles.isEmpty() || muscleFreshness.isEmpty()) return 1.0
    val minFreshness = primaryMuscles.mapNotNull { muscleFreshness[it] }.minOrNull() ?: return 1.0
    return 1.0 + (minFreshness * 0.01).coerceIn(-0.08, 0.04)
  }

  /** Returns the default [StationSnapshot] when the caller does not provide one. */
  fun defaultStationFor(unitClass: AnchorUnitClass): StationSnapshot {
    val unit = when (unitClass) {
      AnchorUnitClass.MASS_KG -> InputUnit.KG
      AnchorUnitClass.PRESSURE_PSI -> InputUnit.PSI
      AnchorUnitClass.MACHINE_LEVEL -> InputUnit.LEVEL
      else -> InputUnit.KG
    }
    return StationSnapshot(
      pulleyRatio = 1.0,
      loadMode = LoadMode.TOTAL,
      baseWeightSi = 0.0,
      incrementStep = 0.0,
      inputUnit = unit,
    )
  }

  /** Converts a raw user-entered anchor into canonical SI load/metric units. */
  fun rawAnchorToEffectiveSi(
    rawAnchor: Double,
    unitClass: AnchorUnitClass,
    station: StationSnapshot,
    isBodyweightRelative: Boolean,
    bwEffKg: Double?,
  ): Double {
    val rawSi = SiConversions.inputToSi(rawAnchor, station.inputUnit)
    return if (unitClass == AnchorUnitClass.MASS_KG) {
      EffectiveLoad.compute(
        rawInputSi = rawSi,
        pulleyRatio = station.pulleyRatio,
        baseWeightSi = station.baseWeightSi,
        loadMode = station.loadMode,
        isBodyweightRelative = isBodyweightRelative,
        bwEffKg = bwEffKg,
      )
    } else {
      max(0.0, rawSi)
    }
  }

  /** Minimum achievable effective SI load at `rawAnchor = 0.0` on [station]. */
  fun minEffectiveSi(
    exercise: Exercise,
    unitClass: AnchorUnitClass,
    station: StationSnapshot,
    bwEffKg: Double?,
  ): Double {
    if (unitClass != AnchorUnitClass.MASS_KG) return 0.0
    return EffectiveLoad.compute(
      rawInputSi = 0.0,
      pulleyRatio = station.pulleyRatio,
      baseWeightSi = station.baseWeightSi,
      loadMode = station.loadMode,
      isBodyweightRelative = exercise.isBodyweightRelative,
      bwEffKg = bwEffKg,
    )
  }

  /**
   * Converts canonical effective SI [targetEffectiveSi] to raw station input units,
   * rounded to [station.incrementStep] (`>= 0.0`).
   */
  fun effectiveSiToStationAnchor(
    targetEffectiveSi: Double,
    unitClass: AnchorUnitClass,
    station: StationSnapshot,
    isBodyweightRelative: Boolean,
    bwEffKg: Double?,
  ): Double {
    val rawInputSi = if (unitClass == AnchorUnitClass.MASS_KG) {
      val bwComponent = if (isBodyweightRelative) (bwEffKg ?: 0.0) else 0.0
      val modeMult = if (station.loadMode == LoadMode.PER_HAND) 2.0 else 1.0
      val pulley = if (station.pulleyRatio > 0.0) station.pulleyRatio else 1.0
      ((targetEffectiveSi - bwComponent) / modeMult - station.baseWeightSi) / pulley
    } else {
      targetEffectiveSi
    }
    val clampedSi = max(0.0, rawInputSi)
    val inStationUnit = SiConversions.siToInput(clampedSi, station.inputUnit)
    return roundToIncrement(inStationUnit, station.incrementStep)
  }

  /** Rounds [value] cleanly to the nearest [incrementStep] (non-negative). */
  fun roundToIncrement(value: Double, incrementStep: Double): Double {
    val safeVal = max(0.0, value)
    if (incrementStep <= 0.0 || !incrementStep.isFinite()) {
      return round(safeVal * 100.0) / 100.0
    }
    val steps = (safeVal / incrementStep).roundToInt()
    val rounded = steps * incrementStep
    return round(max(0.0, rounded) * 10000.0) / 10000.0
  }

  fun safeDecayExponent(ke: Double): Double =
    if (ke > 0.0 && ke.isFinite()) ke else DEFAULT_DECAY_KE
}
