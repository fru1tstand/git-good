package me.fru1t.gitgood.engine.calibration

import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine

/** Default physical bounds and numerical guardrails for [CalibrationEngineImpl]. */
internal object CalibrationConstants {
  const val DEFAULT_KE: Double = CalibrationEngine.DEFAULT_CALIBRATION_KE
  const val MIN_KE: Double = 0.05
  const val MAX_KE: Double = 0.55
  const val MIN_SEM: Double = 1e-4
  const val MIN_FATIGUE_MULTIPLIER: Double = 0.1
  const val SENTIMENT_MODULATION_SLOPE: Double = 0.04
  const val REGRESSION_VARIANCE_EPSILON: Double = 1e-9
}
