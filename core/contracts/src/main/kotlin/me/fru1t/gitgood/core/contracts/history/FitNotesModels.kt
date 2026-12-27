package me.fru1t.gitgood.core.contracts.history

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.WeightUnit

/** Source format detected or selected for external FitNotes import (`View 24`). */
@Serializable
enum class FitNotesSourceFormat {
  FITNOTES_SQLITE,
  FITNOTES_CSV,
}

/** External FitNotes import source descriptor passed to [FitNotesSourceReader]. */
@Serializable
sealed interface FitNotesSource {
  @Serializable
  data class SqliteBackup(
    val uri: String,
  ) : FitNotesSource

  @Serializable
  data class CsvExports(
    val workoutCsvUri: String? = null,
    val bodyTrackerCsvUri: String? = null,
  ) : FitNotesSource
}

/** Single parsed workout set row from FitNotes SQLite (`training_log`) or Workout CSV. */
@Serializable
data class FitNotesWorkoutRow(
  val sourceRowId: Long? = null,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val exerciseName: String,
  val category: String? = null,
  val exerciseTypeId: Int? = null,
  val rawWeight: Double? = null,
  val weightUnit: WeightUnit? = null,
  val reps: Int? = null,
  val distance: Double? = null,
  val distanceUnit: DistanceUnit? = null,
  val durationSeconds: Int? = null,
  val comment: String? = null,
  val workoutGroupId: String? = null,
  val orderInWorkout: Int = 0,
)

/** Real workout timing session parsed from `.fitnotes` `WorkoutTime` table. */
@Serializable
data class FitNotesWorkoutTimeSession(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val startedAtUtc: Long,
  val endedAtUtc: Long,
  val elapsedDurationMs: Long,
)

/** Workout-level comment parsed from `.fitnotes` `WorkoutComment` table. */
@Serializable
data class FitNotesWorkoutComment(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val comment: String,
)

/** Superset grouping parsed from `.fitnotes` `WorkoutGroup` / `WorkoutGroupExercise` tables. */
@Serializable
data class FitNotesSupersetGroup(
  val groupId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val exerciseNamesInOrder: List<String>,
)

/** Exercise metadata parsed from `.fitnotes` `exercise` table for inline creation/mapping. */
@Serializable
data class FitNotesExerciseMetadata(
  val name: String,
  val category: String? = null,
  val exerciseTypeId: Int? = null,
  val notes: String? = null,
  val defaultRestSeconds: Int? = null,
  val weightIncrement: Double? = null,
  val weightUnit: WeightUnit? = null,
)

/** Bodyweight entry parsed from `.fitnotes` `MeasurementRecord` or Body Tracker CSV. */
@Serializable
data class FitNotesBodyweightRow(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val timestampUtc: Long? = null,
  val rawValue: Double,
  val unit: WeightUnit,
  val comment: String? = null,
)

/**
 * Complete parsed FitNotes bundle produced by `:infra:fitnotes` without mutating local persistence.
 * Non-bodyweight body tape measurements are counted in [ignoredNonBodyweightRowCount] and dropped.
 */
@Serializable
data class FitNotesParsedBundle(
  val sourceFormat: FitNotesSourceFormat,
  val workoutRows: List<FitNotesWorkoutRow> = emptyList(),
  val workoutTimes: List<FitNotesWorkoutTimeSession> = emptyList(),
  val workoutComments: List<FitNotesWorkoutComment> = emptyList(),
  val supersetGroups: List<FitNotesSupersetGroup> = emptyList(),
  val exerciseMetadata: List<FitNotesExerciseMetadata> = emptyList(),
  val bodyweightRows: List<FitNotesBodyweightRow> = emptyList(),
  val ignoredNonBodyweightRowCount: Int = 0,
)

/** Android SQLite / CSV parser gateway (`:infra:fitnotes`) for FitNotes imports. */
interface FitNotesSourceReader {
  suspend fun readSource(source: FitNotesSource): AppResult<FitNotesParsedBundle>
}
