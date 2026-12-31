package me.fru1t.gitgood.core.contracts.datalab

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Completed set context passed into [CalibrationEngine.updateCalibration]. */
@Serializable
data class CalibrationSetInput(
  val set: CommitSet,
  val exercise: Exercise,
  val version: ExerciseVersion,
  val explicitRir: RirFeedback? = null,
  val inferredRir: Double? = null,
  val intraSessionFatigue: Double = 1.0,
  val isCutShort: Boolean = false,
)

/** Contending reference anchor exercise evaluated over the rolling 13-week window. */
@Serializable
data class ReferenceContender(
  val muscleId: MajorMuscleGroup,
  val anchorUnitClass: AnchorUnitClass,
  val exerciseId: String,
  val canonicalName: String,
  val qualifyingSessionCount: Int,
  val totalWorkingSets: Int,
  val isCurrentReference: Boolean,
  val isManualOverride: Boolean,
  val hysteresisMarginNeeded: Int,
)

/** Output of [CalibrationEngine.updateCalibration]. */
@Serializable
data class CalibrationUpdateResult(
  val updatedSnapshot: CalibrationSnapshot,
  val diff: FrozenCalibrationDiff,
  val selectedReferences: Map<MajorMuscleGroup, String> = emptyMap(),
)

/**
 * Pure stateless EMA calibration (`s_{e,m}`, `k_e`), RIR inference, and 13-week `+2` reference
 * anchor selection/rescaling engine (`:engine:calibration`).
 */
interface CalibrationEngine {
  fun updateCalibration(
    workingSets: List<CalibrationSetInput>,
    sentiment: WorkoutSentiment?,
    priorState: CalibrationSnapshot,
    refContenders13w: List<ReferenceContender>,
    nowUtcMillis: Long,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): CalibrationUpdateResult

  fun rescaleForReferenceChange(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    newReferenceExerciseId: String,
    priorState: CalibrationSnapshot,
    nowUtcMillis: Long,
  ): CalibrationSnapshot

  fun inferSetRirs(
    sets: List<CommitSet>,
    explicitRirFeedback: RirFeedback?,
    effortSlider: Int,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Map<String, Double>

  fun selectReferenceAnchor(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    currentReferenceExerciseId: String?,
    isManualOverride: Boolean,
    contenders13w: List<ReferenceContender>,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): ReferenceContender?

  companion object {
    const val DEFAULT_CALIBRATION_KE: Double = 0.18
  }
}
