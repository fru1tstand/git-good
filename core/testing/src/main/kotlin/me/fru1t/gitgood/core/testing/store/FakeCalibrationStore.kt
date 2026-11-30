package me.fru1t.gitgood.core.testing.store

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** In-memory [CalibrationStore] backing split `k_e`, `s_{e,m}`, and `MSI` tables. */
@Singleton
class FakeCalibrationStore(
  initialSnapshot: CalibrationSnapshot = CalibrationSnapshot(),
) : CalibrationStore, SnapshotCapableFake {
  @Inject
  constructor() : this(CalibrationSnapshot())

  private val calibrationsFlow = MutableStateFlow(
    initialSnapshot.exerciseCalibrations.associateBy { it.exerciseId to it.pinnedTupleKey },
  )
  private val scalesFlow = MutableStateFlow(
    initialSnapshot.muscleScales.associateBy { Triple(it.exerciseId, it.pinnedTupleKey, it.muscleId) },
  )
  private val msiFlow = MutableStateFlow(
    initialSnapshot.muscleStrengthIndices.associateBy { it.muscleId to it.anchorUnitClass },
  )

  override suspend fun getExerciseCalibration(
    exerciseId: String,
    pinnedTupleKey: String,
  ): ExerciseCalibration? = calibrationsFlow.value[exerciseId to pinnedTupleKey]

  override suspend fun getMuscleScales(
    exerciseId: String,
    pinnedTupleKey: String,
  ): List<ExerciseMuscleScale> =
    scalesFlow.value.values.filter {
      it.exerciseId == exerciseId && it.pinnedTupleKey == pinnedTupleKey
    }

  override suspend fun getMuscleStrengthIndex(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
  ): MuscleStrengthIndex? = msiFlow.value[muscleId to unitClass]

  override suspend fun getAllCalibrationState(): CalibrationSnapshot = CalibrationSnapshot(
    exerciseCalibrations = calibrationsFlow.value.values.toList(),
    muscleScales = scalesFlow.value.values.toList(),
    muscleStrengthIndices = msiFlow.value.values.toList(),
  )

  override suspend fun upsertCalibrationState(snapshot: CalibrationSnapshot) {
    calibrationsFlow.value = calibrationsFlow.value +
      snapshot.exerciseCalibrations.associateBy { it.exerciseId to it.pinnedTupleKey }
    scalesFlow.value = scalesFlow.value +
      snapshot.muscleScales.associateBy { Triple(it.exerciseId, it.pinnedTupleKey, it.muscleId) }
    msiFlow.value = msiFlow.value +
      snapshot.muscleStrengthIndices.associateBy { it.muscleId to it.anchorUnitClass }
  }

  override fun captureSnapshot(): Any = Snapshot(
    calibrations = calibrationsFlow.value,
    scales = scalesFlow.value,
    msi = msiFlow.value,
  )

  override fun restoreSnapshot(snapshot: Any) {
    val snap = snapshot as Snapshot
    calibrationsFlow.value = snap.calibrations
    scalesFlow.value = snap.scales
    msiFlow.value = snap.msi
  }

  private data class Snapshot(
    val calibrations: Map<Pair<String, String>, ExerciseCalibration>,
    val scales: Map<Triple<String, String, MajorMuscleGroup>, ExerciseMuscleScale>,
    val msi: Map<Pair<MajorMuscleGroup, AnchorUnitClass>, MuscleStrengthIndex>,
  )
}
