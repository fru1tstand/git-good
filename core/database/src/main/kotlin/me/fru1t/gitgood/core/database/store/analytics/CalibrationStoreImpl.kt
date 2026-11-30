package me.fru1t.gitgood.core.database.store.analytics

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex

/** Room-backed [CalibrationStore] persisting split `k_e`, `s_{e,m}`, and `MSI_m` tables. */
@Singleton
class CalibrationStoreImpl @Inject constructor(
  private val calibrationCacheDao: CalibrationCacheDao,
  private val transactionRunner: TransactionRunner,
  private val dispatchers: DispatcherProvider,
) : CalibrationStore {

  override suspend fun getExerciseCalibration(
    exerciseId: String,
    pinnedTupleKey: String,
  ): ExerciseCalibration? = withContext(dispatchers.io) {
    calibrationCacheDao.getExerciseCalibration(exerciseId, pinnedTupleKey)?.toDomain()
  }

  override suspend fun getMuscleScales(
    exerciseId: String,
    pinnedTupleKey: String,
  ): List<ExerciseMuscleScale> = withContext(dispatchers.io) {
    calibrationCacheDao.getMuscleScales(exerciseId, pinnedTupleKey).map { it.toDomain() }
  }

  override suspend fun getMuscleStrengthIndex(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
  ): MuscleStrengthIndex? = withContext(dispatchers.io) {
    calibrationCacheDao.getMuscleStrengthIndex(muscleId, unitClass)?.toDomain()
  }

  override suspend fun getAllCalibrationState(): CalibrationSnapshot = withContext(dispatchers.io) {
    transactionRunner.inTransaction {
      CalibrationSnapshot(
        exerciseCalibrations = calibrationCacheDao.getAllExerciseCalibrations().map { it.toDomain() },
        muscleScales = calibrationCacheDao.getAllExerciseMuscleScales().map { it.toDomain() },
        muscleStrengthIndices = calibrationCacheDao.getAllMuscleStrengthIndices().map { it.toDomain() },
      )
    }
  }

  override suspend fun upsertCalibrationState(snapshot: CalibrationSnapshot) {
    if (
      snapshot.exerciseCalibrations.isEmpty() &&
      snapshot.muscleScales.isEmpty() &&
      snapshot.muscleStrengthIndices.isEmpty()
    ) {
      return
    }
    withContext(dispatchers.io) {
      calibrationCacheDao.upsertCalibrationState(
        calibrations = snapshot.exerciseCalibrations.map { it.toEntity() },
        scales = snapshot.muscleScales.map { it.toEntity() },
        indices = snapshot.muscleStrengthIndices.map { it.toEntity() },
      )
    }
  }
}
