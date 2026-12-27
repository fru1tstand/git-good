package me.fru1t.gitgood.core.model

import kotlin.math.roundToInt

/**
 * Shared reactive-metric scaling helper used consistently across `:engine:capacity`,
 * `:engine:calibration`, and `:engine:prediction`.
 *
 * - `REPS`: raw count `r` (`1..30` power-law cap).
 * - `P02` (`Weight × Duration` isometric holds): `10s` blocks (`rawSeconds / 10.0`, capped at `30` = `300s`).
 * - `P03` (`Weight × Distance` carries/sled): `10m` blocks (`rawMeters / 10.0`, capped at `30` = `300m`).
 * - `P06`–`P10` (steady-state cardio) & `P05` (`Duration × Cycles`): bypass the `1..30` rep power-law cap.
 */
object ReactiveScaling {
  const val MAX_POWER_LAW_REACTIVE_BLOCKS: Int = 30
  const val HOLD_SECONDS_PER_BLOCK: Double = 10.0
  const val CARRY_METERS_PER_BLOCK: Double = 10.0

  /** Returns `true` when [profile] uses `10`-unit blocks (`P02` holds or `P03` loaded carries). */
  fun usesTenUnitBlocks(profile: MeasurementProfile): Boolean =
    profile.anchorUnitClass == AnchorUnitClass.MASS_KG &&
      (profile.reactiveDimension == ReactiveDimension.DURATION ||
        profile.reactiveDimension == ReactiveDimension.DISTANCE)

  /** Returns `true` when [profile] bypasses the `1..30` rep power-law curve (`P05`–`P10`). */
  fun bypassesRepPowerLaw(profile: MeasurementProfile): Boolean =
    profile.isSteadyStateCardio || profile.isCycleConditioning

  /** Converts a raw reactive integer into power-law blocks (`null` when <= 0 or cardio/cycle). */
  fun effectiveReactiveBlocks(
    rawReactive: Int,
    profile: MeasurementProfile,
  ): Double? {
    if (rawReactive <= 0 || bypassesRepPowerLaw(profile)) return null
    return when {
      profile.reactiveDimension == ReactiveDimension.REPS -> rawReactive.toDouble()
      usesTenUnitBlocks(profile) -> rawReactive / HOLD_SECONDS_PER_BLOCK
      else -> rawReactive.toDouble()
    }
  }

  /** Converts power-law [blocks] back to canonical raw SI units for [profile]. */
  fun blocksToRaw(
    blocks: Double,
    profile: MeasurementProfile,
  ): Int = when {
    usesTenUnitBlocks(profile) -> (blocks * HOLD_SECONDS_PER_BLOCK).roundToInt().coerceAtLeast(1)
    else -> blocks.roundToInt().coerceAtLeast(1)
  }

  /**
   * Returns `true` only when [profile] is governed by the `1..30` power-law cap AND
   * [rawReactive] exceeds [maxBlocks] (`30` reps for `REPS`, `300s` for `P02`, `300m` for `P03`).
   */
  fun isReactiveInfinity(
    rawReactive: Int,
    profile: MeasurementProfile,
    maxBlocks: Int = MAX_POWER_LAW_REACTIVE_BLOCKS,
  ): Boolean {
    if (bypassesRepPowerLaw(profile)) return false
    val blocks = effectiveReactiveBlocks(rawReactive, profile) ?: return false
    return blocks > maxBlocks.toDouble()
  }
}
