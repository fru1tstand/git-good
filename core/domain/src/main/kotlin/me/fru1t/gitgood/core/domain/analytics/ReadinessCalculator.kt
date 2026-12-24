package me.fru1t.gitgood.core.domain.analytics

/**
 * Converts a muscle's chronic 42-day capacity and 7-day acute load into a `0..100` UI readiness
 * percentage (`100%` when rested or at cold-start, scaling down with acute-to-chronic load ratio).
 */
object ReadinessCalculator {
  private const val MIN_BASELINE_CAPACITY = 6.0
  private const val ZERO_EPSILON = 1e-6

  fun computeReadinessPercent(capacity42d: Double, acute7d: Double): Float {
    val safeAcute = acute7d.coerceAtLeast(0.0)
    if (safeAcute <= ZERO_EPSILON) return 100f
    val baseline = maxOf(capacity42d.coerceAtLeast(0.0), MIN_BASELINE_CAPACITY)
    val acuteToChronicRatio = safeAcute / baseline
    return ((1.0 - (acuteToChronicRatio / 2.0)) * 100.0)
      .coerceIn(0.0, 100.0)
      .toFloat()
  }
}
