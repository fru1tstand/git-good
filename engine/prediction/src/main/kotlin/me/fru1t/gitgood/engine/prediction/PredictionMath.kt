package me.fru1t.gitgood.engine.prediction

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.EffectiveLoadResult
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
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
  private const val DEFAULT_HOLD_GOAL_MIN_S: Int = 45
  private const val DEFAULT_HOLD_GOAL_MAX_S: Int = 60
  private const val DEFAULT_CARRY_GOAL_M: Int = 40
  private const val DEFAULT_CARDIO_GOAL_S: Int = 720
  private const val DEFAULT_CYCLE_GOAL: Int = 3
  private const val DEFAULT_REP_GOAL_MIN: Int = 8
  private const val DEFAULT_REP_GOAL_MAX: Int = 12

  /**
   * Evaluates `A(R) = a1Si * blocks^(-ke)` for power-law profiles (`REPS`, `P02` 10s blocks,
   * `P03` 10m blocks) and returns `a1Si` directly for steady-state cardio / cycle profiles
   * (`P05`–`P10`) that bypass the `1..30` rep power law.
   */
  fun anchorAtReactive(
    a1Si: Double,
    ke: Double,
    reactive: Int,
    profile: MeasurementProfile = MeasurementProfile.P01,
  ): Double {
    if (ReactiveScaling.bypassesRepPowerLaw(profile)) return a1Si
    val blocks = ReactiveScaling.effectiveReactiveBlocks(reactive, profile) ?: MIN_REACTIVE.toDouble()
    val boundedBlocks = blocks.coerceIn(MIN_REACTIVE.toDouble(), MAX_REACTIVE.toDouble())
    val safeKe = safeDecayExponent(ke)
    return a1Si * boundedBlocks.pow(-safeKe)
  }

  /**
   * Computes implied reactive power-law blocks `R = (a1Si / targetEffectiveSi)^(1 / ke)` on the
   * curve. Returns `Double.POSITIVE_INFINITY` when [targetEffectiveSi] is non-positive while
   * [a1Si] > 0.
   */
  fun impliedReactive(a1Si: Double, ke: Double, targetEffectiveSi: Double): Double {
    if (a1Si <= 0.0) return 0.0
    if (targetEffectiveSi <= 0.0) return Double.POSITIVE_INFINITY
    val safeKe = safeDecayExponent(ke)
    return (a1Si / targetEffectiveSi).pow(1.0 / safeKe)
  }

  /** Default target reactive range `(min, max)` tailored to [profile]. */
  fun defaultReactiveRange(profile: MeasurementProfile): Pair<Int, Int> = when {
    profile.isSteadyStateCardio -> DEFAULT_CARDIO_GOAL_S to DEFAULT_CARDIO_GOAL_S
    profile.isCycleConditioning -> DEFAULT_CYCLE_GOAL to DEFAULT_CYCLE_GOAL
    profile.reactiveDimension == ReactiveDimension.DURATION ->
      DEFAULT_HOLD_GOAL_MIN_S to DEFAULT_HOLD_GOAL_MAX_S
    profile.reactiveDimension == ReactiveDimension.DISTANCE ->
      DEFAULT_CARRY_GOAL_M to DEFAULT_CARRY_GOAL_M
    else -> DEFAULT_REP_GOAL_MIN to DEFAULT_REP_GOAL_MAX
  }

  /** Clamps a raw reactive target safely for [profile] without truncating `P02`/`P03`/`P05`–`P10` at 30. */
  fun clampRawReactiveForProfile(rawReactive: Int, profile: MeasurementProfile): Int = when {
    ReactiveScaling.bypassesRepPowerLaw(profile) -> rawReactive.coerceAtLeast(MIN_REACTIVE)
    ReactiveScaling.usesTenUnitBlocks(profile) -> {
      val maxRaw = (MAX_REACTIVE * ReactiveScaling.HOLD_SECONDS_PER_BLOCK).roundToInt()
      rawReactive.coerceIn(MIN_REACTIVE, maxRaw)
    }
    else -> rawReactive.coerceIn(MIN_REACTIVE, MAX_REACTIVE)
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
   * Effort Slider (`0..6`) overload fraction sourced from [EffortLevelSpec] when using
   * [XpEconomyConfig.Default], or piecewise-linearly interpolated over `0..EffortLevelSpec.MAX`
   * (`0 -> lowOverload`, `DEFAULT -> midOverload`, `MAX -> highOverload`) for custom configs.
   */
  fun effortOverloadFraction(
    effortSlider: Int,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    val clamped = EffortLevelSpec.clamp(effortSlider)
    if (config == XpEconomyConfig.Default) {
      return EffortLevelSpec.resolve(clamped).overloadFraction
    }
    val mid = EffortLevelSpec.DEFAULT
    val max = EffortLevelSpec.MAX
    return if (clamped <= mid) {
      val t = clamped / mid.toDouble()
      config.effortSliderLowOverload + t * (config.effortSliderMidOverload - config.effortSliderLowOverload)
    } else {
      val t = (clamped - mid) / (max - mid).toDouble()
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
  fun defaultStationFor(
    unitClass: AnchorUnitClass,
    loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    bodyweightFraction: Double = 0.0,
  ): StationSnapshot {
    val unit = when (unitClass) {
      AnchorUnitClass.MASS_KG -> InputUnit.KG
      AnchorUnitClass.PRESSURE_PSI -> InputUnit.PSI
      AnchorUnitClass.INTENSITY_DIAL -> InputUnit.INTENSITY
      else -> InputUnit.KG
    }
    return StationSnapshot(
      pulleyRatio = 1.0,
      implementCount = 1,
      loadMode = loadMode,
      bodyweightFraction = bodyweightFraction,
      baseWeightSi = 0.0,
      incrementStep = 0.0,
      inputUnit = unit,
    )
  }

  /** Converts a raw user-entered anchor into dual total & per-side canonical SI load/metric units. */
  fun rawAnchorToEffectiveSi(
    rawAnchor: Double,
    unitClass: AnchorUnitClass,
    station: StationSnapshot,
    bodyweightFraction: Double,
    bwEffKg: Double?,
  ): EffectiveLoadResult {
    return if (unitClass == AnchorUnitClass.MASS_KG) {
      val rawSi = SiConversions.inputToSi(rawAnchor, station.inputUnit)
      EffectiveLoad.computeDual(
        rawInputSi = rawSi,
        pulleyRatio = station.pulleyRatio,
        implementCount = station.implementCount,
        baseWeightSi = station.baseWeightSi,
        loadMode = station.loadMode,
        bodyweightFraction = bodyweightFraction,
        bwEffKg = bwEffKg,
      )
    } else {
      val nonNegative = max(0.0, rawAnchor)
      EffectiveLoadResult(
        totalEffectiveLoadSi = nonNegative,
        perSideEffectiveLoadSi = nonNegative,
      )
    }
  }

  /** Minimum achievable per-side effective SI load at `rawAnchor = 0.0` on [station]. */
  fun minEffectiveSi(
    exercise: Exercise,
    unitClass: AnchorUnitClass,
    station: StationSnapshot,
    bwEffKg: Double?,
  ): Double {
    if (unitClass != AnchorUnitClass.MASS_KG) return 0.0
    return EffectiveLoad.computeDual(
      rawInputSi = 0.0,
      pulleyRatio = station.pulleyRatio,
      implementCount = station.implementCount,
      baseWeightSi = station.baseWeightSi,
      loadMode = station.loadMode,
      bodyweightFraction = exercise.bodyweightFraction,
      bwEffKg = bwEffKg,
    ).perSideEffectiveLoadSi
  }

  /**
   * Converts canonical per-side effective SI [targetPerSideEffectiveSi] to raw station input units,
   * rounded to [station.incrementStep]. When `unitClass == MASS_KG` and `bodyweightFraction > 0.0`,
   * permits negative counterweight predictions down to `-bwComponent`.
   */
  fun effectiveSiToStationAnchor(
    targetPerSideEffectiveSi: Double,
    unitClass: AnchorUnitClass,
    station: StationSnapshot,
    bodyweightFraction: Double,
    bwEffKg: Double?,
  ): Double {
    val allowNegative = unitClass == AnchorUnitClass.MASS_KG && bodyweightFraction > 0.0
    val clampedSi = if (unitClass == AnchorUnitClass.MASS_KG) {
      val targetTotal = targetPerSideEffectiveSi * station.loadMode.activeLimbDivisor
      val bwComponent = (bwEffKg ?: 0.0) * bodyweightFraction
      val pulley = if (station.pulleyRatio > 0.0) station.pulleyRatio else 1.0
      val implements = station.implementCount.coerceAtLeast(1)
      val rawInputSi = ((targetTotal - bwComponent) - station.baseWeightSi) / (pulley * implements)
      if (allowNegative) {
        val minOffsetSi = -(bwComponent + station.baseWeightSi) / (pulley * implements)
        max(minOffsetSi, rawInputSi)
      } else {
        max(0.0, rawInputSi)
      }
    } else {
      max(0.0, targetPerSideEffectiveSi)
    }
    val inStationUnit = SiConversions.siToInput(clampedSi, station.inputUnit)
    return roundToIncrement(inStationUnit, station.incrementStep, allowNegative = allowNegative)
  }

  /** Rounds [value] cleanly to the nearest [incrementStep] (allowing negative offsets when enabled). */
  fun roundToIncrement(
    value: Double,
    incrementStep: Double,
    allowNegative: Boolean = false,
  ): Double {
    val safeVal = if (allowNegative) value else max(0.0, value)
    val rounded = if (incrementStep <= 0.0 || !incrementStep.isFinite()) {
      round(safeVal * 100.0) / 100.0
    } else {
      val steps = (safeVal / incrementStep).roundToInt()
      val stepped = steps * incrementStep
      val clamped = if (allowNegative) stepped else max(0.0, stepped)
      round(clamped * 10000.0) / 10000.0
    }
    return if (rounded == 0.0) 0.0 else rounded
  }

  fun safeDecayExponent(ke: Double): Double =
    if (ke > 0.0 && ke.isFinite()) ke else DEFAULT_DECAY_KE
}
