package me.fru1t.gitgood.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Dark-mode muscle readiness styling across the continuous `100% -> 0%` scale plus the
 * dormant/neglected state (`DESIGN_TOKENS.md` §5).
 */
@Immutable
data class ReadinessStyle(
  val fill: Color,
  val stroke: Color,
  val ink: Color,
  val bandLabel: String,
) {
  companion object {
    val FreshColor: Color = Color(0xFF38BDF8)
    val RecoveringColor: Color = Color(0xFF6366F1)
    val FatiguedColor: Color = Color(0xFFEC4899)
    val GoneColor: Color = Color(0xFFEF4444)

    val NeglectedStyle: ReadinessStyle = ReadinessStyle(
      fill = ObsidianForgeColors.neglectedFill,
      stroke = ObsidianForgeColors.neglectedStroke,
      ink = ObsidianForgeColors.neglectedInk,
      bandLabel = "Neglected",
    )

    /**
     * Resolves a smooth dark-mode [ReadinessStyle] for [readinessPct] (`0f..100f`).
     *
     * Bands:
     * - `75..100%` -> `Fresh` (`#38BDF8`)
     * - `45..74%` -> `Recovering` (`#6366F1`)
     * - `20..44%` -> `Fatigued` (`#EC4899`)
     * - `0..19%` -> `Gone` (`#EF4444`)
     * - [isNeglected] -> `Neglected` (`#131720` fill / `#334155` stroke / `#64748B` ink)
     */
    fun from(readinessPct: Float, isNeglected: Boolean = false): ReadinessStyle {
      if (isNeglected) return NeglectedStyle

      val pct = readinessPct.coerceIn(0f, 100f)
      val bandLabel = when {
        pct >= 75f -> "Fresh"
        pct >= 45f -> "Recovering"
        pct >= 20f -> "Fatigued"
        else -> "Gone"
      }

      val stroke = interpolateStroke(pct)
      val fill = lerp(ObsidianForgeColors.card, stroke, 0.18f)
      val ink = lerp(stroke, ObsidianForgeColors.inkPrimary, 0.28f)
      return ReadinessStyle(
        fill = fill,
        stroke = stroke,
        ink = ink,
        bandLabel = bandLabel,
      )
    }

    private fun interpolateStroke(pct: Float): Color = when {
      pct >= 85f -> FreshColor
      pct >= 60f -> lerp(RecoveringColor, FreshColor, (pct - 60f) / 25f)
      pct >= 32f -> lerp(FatiguedColor, RecoveringColor, (pct - 32f) / 28f)
      pct >= 10f -> lerp(GoneColor, FatiguedColor, (pct - 10f) / 22f)
      else -> GoneColor
    }
  }
}
