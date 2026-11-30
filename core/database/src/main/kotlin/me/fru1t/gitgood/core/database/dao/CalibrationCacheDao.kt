package me.fru1t.gitgood.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.database.entity.CachedInsightEntity
import me.fru1t.gitgood.core.database.entity.CustomChartConfigEntity
import me.fru1t.gitgood.core.database.entity.DerivedDailySnapshotEntity
import me.fru1t.gitgood.core.database.entity.ExerciseCalibrationEntity
import me.fru1t.gitgood.core.database.entity.ExerciseMuscleScaleEntity
import me.fru1t.gitgood.core.database.entity.MuscleStrengthIndexEntity
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.MajorMuscleGroup

@Dao
interface CalibrationCacheDao {
  @Query(
    """
    SELECT * FROM exercise_calibrations
    WHERE exercise_id = :exerciseId AND pinned_tuple_key = :pinnedTupleKey
    LIMIT 1
    """,
  )
  suspend fun getExerciseCalibration(
    exerciseId: String,
    pinnedTupleKey: String,
  ): ExerciseCalibrationEntity?

  @Query(
    """
    SELECT * FROM exercise_muscle_scales
    WHERE exercise_id = :exerciseId AND pinned_tuple_key = :pinnedTupleKey
    ORDER BY muscle_id ASC
    """,
  )
  suspend fun getMuscleScales(
    exerciseId: String,
    pinnedTupleKey: String,
  ): List<ExerciseMuscleScaleEntity>

  @Query(
    """
    SELECT * FROM muscle_strength_indices
    WHERE muscle_id = :muscleId AND anchor_unit_class = :unitClass
    LIMIT 1
    """,
  )
  suspend fun getMuscleStrengthIndex(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
  ): MuscleStrengthIndexEntity?

  @Query("SELECT * FROM exercise_calibrations")
  suspend fun getAllExerciseCalibrations(): List<ExerciseCalibrationEntity>

  @Query("SELECT * FROM exercise_muscle_scales")
  suspend fun getAllExerciseMuscleScales(): List<ExerciseMuscleScaleEntity>

  @Query("SELECT * FROM muscle_strength_indices")
  suspend fun getAllMuscleStrengthIndices(): List<MuscleStrengthIndexEntity>

  @Upsert
  suspend fun upsertExerciseCalibrations(items: List<ExerciseCalibrationEntity>)

  @Upsert
  suspend fun upsertExerciseMuscleScales(items: List<ExerciseMuscleScaleEntity>)

  @Upsert
  suspend fun upsertMuscleStrengthIndices(items: List<MuscleStrengthIndexEntity>)

  @Transaction
  suspend fun upsertCalibrationState(
    calibrations: List<ExerciseCalibrationEntity>,
    scales: List<ExerciseMuscleScaleEntity>,
    indices: List<MuscleStrengthIndexEntity>,
  ) {
    if (calibrations.isNotEmpty()) upsertExerciseCalibrations(calibrations)
    if (scales.isNotEmpty()) upsertExerciseMuscleScales(scales)
    if (indices.isNotEmpty()) upsertMuscleStrengthIndices(indices)
  }

  @Query(
    """
    SELECT * FROM derived_daily_snapshots
    WHERE local_date >= :fromDate AND local_date <= :toDate
    ORDER BY local_date ASC, muscle_id ASC
    """,
  )
  fun observeDailySnapshots(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<DerivedDailySnapshotEntity>>

  @Query(
    """
    SELECT * FROM derived_daily_snapshots
    WHERE local_date = (SELECT MAX(local_date) FROM derived_daily_snapshots)
    ORDER BY muscle_id ASC
    """,
  )
  suspend fun getLatestSnapshots(): List<DerivedDailySnapshotEntity>

  @Query("DELETE FROM derived_daily_snapshots WHERE local_date >= :fromDate")
  suspend fun deleteSnapshotsFrom(fromDate: LocalDate)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSnapshots(snapshots: List<DerivedDailySnapshotEntity>)

  @Transaction
  suspend fun replaceSnapshotsFrom(
    fromDate: LocalDate,
    snapshots: List<DerivedDailySnapshotEntity>,
  ) {
    deleteSnapshotsFrom(fromDate)
    if (snapshots.isNotEmpty()) {
      insertSnapshots(snapshots)
    }
  }

  @Query("SELECT * FROM cached_insights ORDER BY computed_at_utc DESC")
  fun observeInsights(): Flow<List<CachedInsightEntity>>

  @Query("DELETE FROM cached_insights")
  suspend fun deleteAllInsights()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertInsights(insights: List<CachedInsightEntity>)

  @Transaction
  suspend fun replaceInsights(insights: List<CachedInsightEntity>) {
    deleteAllInsights()
    if (insights.isNotEmpty()) {
      insertInsights(insights)
    }
  }

  @Query("UPDATE cached_insights SET dismissed = 1 WHERE id = :insightId")
  suspend fun dismissInsight(insightId: String)

  @Query("SELECT * FROM custom_chart_configs ORDER BY title ASC")
  fun observeAllCharts(): Flow<List<CustomChartConfigEntity>>

  @Query(
    """
    SELECT * FROM custom_chart_configs
    WHERE pinned_to_today = 1
    ORDER BY COALESCE(pin_order, 999999) ASC, title ASC
    """,
  )
  fun observePinnedCharts(): Flow<List<CustomChartConfigEntity>>

  @Query("SELECT * FROM custom_chart_configs WHERE id = :chartId LIMIT 1")
  suspend fun getChart(chartId: String): CustomChartConfigEntity?

  @Upsert
  suspend fun upsertChart(chart: CustomChartConfigEntity)

  @Query("DELETE FROM custom_chart_configs WHERE id = :chartId")
  suspend fun deleteChart(chartId: String)

  @Query("UPDATE custom_chart_configs SET pinned_to_today = 0, pin_order = NULL")
  suspend fun clearAllChartPins()

  @Query("UPDATE custom_chart_configs SET pinned_to_today = 1, pin_order = :pinOrder WHERE id = :chartId")
  suspend fun setChartPinOrder(chartId: String, pinOrder: Int)

  @Transaction
  suspend fun updatePinOrder(orderedChartIds: List<String>) {
    clearAllChartPins()
    orderedChartIds.forEachIndexed { index, chartId ->
      setChartPinOrder(chartId = chartId, pinOrder = index)
    }
  }
}
