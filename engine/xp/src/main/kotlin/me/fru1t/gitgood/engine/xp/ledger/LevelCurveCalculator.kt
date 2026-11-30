package me.fru1t.gitgood.engine.xp.ledger

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round
import me.fru1t.gitgood.core.contracts.character.ComputedLevel
import me.fru1t.gitgood.core.model.LevelCurveParams
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure infinite-leveling calculator (`v1 XP_ECONOMY.md` §3) across all 4 [LevelTrack]s.
 * Level is strictly derived from `totalXp` (`XP_to_next(L) = round(base * L^exp)`), so
 * negative delta entries from Amends or Hard Deletes immediately drop levels downward.
 */
object LevelCurveCalculator {

  /** Computes the XP required to advance from [level] (`>= 1`) to `level + 1`. */
  fun xpToAdvanceFromLevel(
    level: Int,
    track: LevelTrack,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    val safeLevel = level.coerceAtLeast(1)
    val params = config.levelCurveParams(track)
    return xpToAdvanceLong(safeLevel, params).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
  }

  /** Derives [ComputedLevel] strictly from [totalXp] for [track]. */
  fun computeLevelFromXp(
    totalXp: Int,
    track: LevelTrack,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): ComputedLevel {
    val params = config.levelCurveParams(track)
    if (totalXp <= 0) {
      val firstToNext = xpToAdvanceLong(1, params).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
      return ComputedLevel(
        track = track,
        totalXp = totalXp,
        level = 1,
        xpIntoCurrentLevel = max(0, totalXp),
        xpToNextLevel = firstToNext,
      )
    }

    var level = 1
    var remaining = totalXp.toLong()
    while (true) {
      val needed = xpToAdvanceLong(level, params)
      if (remaining < needed) {
        return ComputedLevel(
          track = track,
          totalXp = totalXp,
          level = level,
          xpIntoCurrentLevel = remaining.toInt(),
          xpToNextLevel = needed.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        )
      }
      remaining -= needed
      level += 1
    }
  }

  private fun xpToAdvanceLong(level: Int, params: LevelCurveParams): Long =
    round(params.base * level.toDouble().pow(params.exponent)).toLong().coerceAtLeast(1L)
}
