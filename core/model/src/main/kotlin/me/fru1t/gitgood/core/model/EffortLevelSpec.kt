package me.fru1t.gitgood.core.model

/**
 * Single source of truth for the 7-tick (`0..6`) Session Effort scale shared across
 * prediction math, domain defaults, and UI components.
 */
data class EffortLevelSpec(
  val tick: Int,
  val label: String,
  val overloadFraction: Double,
  val estimatedRir: Double,
  val rirDisplayLabel: String,
  val isToFailure: Boolean = false,
) {
  val overloadPercent: Float get() = (overloadFraction * 100.0).toFloat()

  companion object {
    const val MIN: Int = 0
    const val MAX: Int = 6
    const val NEUTRAL: Int = 2
    const val DEFAULT: Int = 3

    val LEVELS: List<EffortLevelSpec> = listOf(
      EffortLevelSpec(0, "Recovery", -0.10, 5.0, "~5 RIR"),
      EffortLevelSpec(1, "Light", -0.05, 4.0, "~4 RIR"),
      EffortLevelSpec(2, "Maintaining", 0.0, 2.5, "~2–3 RIR"),
      EffortLevelSpec(3, "Improvement", 0.015, 2.0, "~2 RIR"),
      EffortLevelSpec(4, "Hard Push", 0.030, 1.0, "~1 RIR"),
      EffortLevelSpec(5, "All-Out", 0.050, 0.5, "~0–1 RIR"),
      EffortLevelSpec(6, "To Failure", 0.065, 0.0, "To Failure", isToFailure = true),
    )

    fun clamp(value: Int): Int = value.coerceIn(MIN, MAX)
    fun resolve(value: Int): EffortLevelSpec = LEVELS[clamp(value)]
  }
}
