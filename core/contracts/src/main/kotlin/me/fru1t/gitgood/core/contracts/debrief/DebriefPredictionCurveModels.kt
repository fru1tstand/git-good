package me.fru1t.gitgood.core.contracts.debrief

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot

/** Single `(reactive, anchorValue)` point plotted on a Debrief prediction curve. */
@Serializable
data class DebriefCurvePoint(
  val reactive: Double,
  val anchorValue: Double,
)

/**
 * Pre-computed power-law (or cardio flat-baseline) prediction curves and observed working sets
 * for one exercise in the Post-Workout Debrief (`View 12`).
 */
@Serializable
data class ExercisePredictionCurveData(
  val measurementProfile: MeasurementProfile = MeasurementProfile.P01,
  val stationSnapshot: StationSnapshot = StationSnapshot(),
  val bodyweightFraction: Double = 0.0,
  val isPowerLaw: Boolean = true,
  val isEffectiveLoadBasis: Boolean = false,
  val hasPriorBaseline: Boolean = false,
  val priorA1eSi: Double? = null,
  val updatedA1eSi: Double? = null,
  val priorA1ePlotAnchor: Double? = null,
  val updatedA1ePlotAnchor: Double? = null,
  val priorKe: Double? = null,
  val updatedKe: Double? = null,
  val priorCurvePoints: List<DebriefCurvePoint> = emptyList(),
  val updatedCurvePoints: List<DebriefCurvePoint> = emptyList(),
  val todaySetPoints: List<DebriefCurvePoint> = emptyList(),
  val priorHistoryPoints: List<DebriefCurvePoint> = emptyList(),
  val xMin: Double = 1.0,
  val xMax: Double = 30.0,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
)
