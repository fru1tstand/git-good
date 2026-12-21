package me.fru1t.gitgood.tools.sim

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.model.WeightUnit
import org.sqlite.SQLiteConfig

/**
 * Pure-JVM read-only `.fitnotes` SQLite reader via `sqlite-jdbc`, mirroring
 * `:infra:fitnotes` table parsing and distance/unit normalization.
 */
class FitNotesJvmSqliteReader {

  private data class ExerciseRow(
    val id: Long,
    val metadata: FitNotesExerciseMetadata,
  )

  fun read(dbFile: File): AppResult<FitNotesParsedBundle> {
    if (!dbFile.isFile) {
      return AppResult.Err(AppError.NotFound("FitNotesDb", dbFile.path))
    }
    if (!FitNotesJvmParseHelpers.hasSqliteMagicHeader(dbFile)) {
      return AppResult.Err(
        AppError.StorageCorrupt("Selected file is not a valid SQLite 3 .fitnotes backup: ${dbFile.path}"),
      )
    }

    val config = SQLiteConfig().apply {
      setReadOnly(true)
    }
    val jdbcUrl = "jdbc:sqlite:${dbFile.toPath().toAbsolutePath().normalize()}"

    return try {
      Class.forName("org.sqlite.JDBC")
      DriverManager.getConnection(jdbcUrl, config.toProperties()).use { conn ->
        parseConnection(conn)
      }
    } catch (e: SQLException) {
      AppResult.Err(AppError.StorageCorrupt("Corrupt FitNotes SQLite file: ${e.message ?: "SQLException"}"))
    } catch (e: IllegalStateException) {
      AppResult.Err(AppError.StorageCorrupt("Unreadable FitNotes SQLite file: ${e.message ?: "IllegalState"}"))
    }
  }

  private fun parseConnection(conn: Connection): AppResult<FitNotesParsedBundle> {
    val integrityOk = runCatching {
      conn.createStatement().use { stmt ->
        stmt.executeQuery("PRAGMA quick_check(1)").use { rs ->
          rs.next() && rs.getString(1).equals("ok", ignoreCase = true)
        }
      }
    }.getOrDefault(false)
    if (!integrityOk) {
      return AppResult.Err(AppError.StorageCorrupt("FitNotes SQLite database failed integrity check"))
    }

    if (!FitNotesJvmExtraReaders.tableExists(conn, "exercise") ||
      !FitNotesJvmExtraReaders.tableExists(conn, "training_log")
    ) {
      return AppResult.Err(
        AppError.StorageCorrupt("Missing required FitNotes tables (exercise/training_log)"),
      )
    }

    val settingsMetric = FitNotesJvmExtraReaders.readSettingsMetric(conn)
    val categories = FitNotesJvmExtraReaders.readCategories(conn)
    val exercisesById = readExercises(conn, categories, settingsMetric)
      ?: return AppResult.Err(AppError.StorageCorrupt("Invalid FitNotes exercise table schema"))

    val setCommentsByLogId = mutableMapOf<Long, String>()
    val exerciseDateComments = mutableMapOf<Pair<LocalDate, Long>, String>()
    readComments(conn, setCommentsByLogId, exerciseDateComments)

    val supersetLookup = mutableMapOf<Pair<LocalDate, Long>, String>()
    val exerciseNamesById = exercisesById.mapValues { it.value.metadata.name }
    val supersetGroups = FitNotesJvmExtraReaders.readSupersets(
      conn = conn,
      exerciseNamesById = exerciseNamesById,
      supersetLookup = supersetLookup,
    )

    val workoutRows = readTrainingLogs(
      conn = conn,
      exercisesById = exercisesById,
      setCommentsByLogId = setCommentsByLogId,
      exerciseDateComments = exerciseDateComments,
      supersetLookup = supersetLookup,
    ) ?: return AppResult.Err(AppError.StorageCorrupt("Invalid FitNotes training_log table schema"))

    val workoutTimes = FitNotesJvmExtraReaders.readWorkoutTimes(conn)
    val workoutComments = FitNotesJvmExtraReaders.readWorkoutComments(conn)
    val (bodyweightRows, ignoredTapeCount) = FitNotesJvmExtraReaders.readMeasurementsAndBodyweight(conn)

    return AppResult.Ok(
      FitNotesParsedBundle(
        sourceFormat = FitNotesSourceFormat.FITNOTES_SQLITE,
        workoutRows = workoutRows,
        workoutTimes = workoutTimes,
        workoutComments = workoutComments,
        supersetGroups = supersetGroups,
        exerciseMetadata = exercisesById.values.map { it.metadata },
        bodyweightRows = bodyweightRows,
        ignoredNonBodyweightRowCount = ignoredTapeCount,
      ),
    )
  }

  private fun readExercises(
    conn: Connection,
    categories: Map<Long, String>,
    settingsMetric: Int?,
  ): Map<Long, ExerciseRow>? {
    val result = linkedMapOf<Long, ExerciseRow>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT * FROM exercise ORDER BY _id ASC").use { rs ->
        val idIdx = rs.columnIndexOrNull("_id") ?: return null
        val nameIdx = rs.columnIndexOrNull("name") ?: return null
        val catIdx = rs.columnIndexOrNull("category_id")
        val notesIdx = rs.columnIndexOrNull("notes")
        val incIdx = rs.columnIndexOrNull("weight_increment")
        val restIdx = rs.columnIndexOrNull("default_rest_time")
        val unitIdx = rs.columnIndexOrNull("weight_unit_id")

        while (rs.next()) {
          val id = rs.getLongOrNull(idIdx) ?: continue
          val name = rs.getStringOrNull(nameIdx)?.trim().orEmpty()
          if (name.isEmpty()) continue
          val categoryId = rs.getLongOrNull(catIdx)
          val unitId = rs.getIntOrNull(unitIdx) ?: 0
          val weightUnit = when (unitId) {
            1 -> WeightUnit.KG
            2 -> WeightUnit.LB
            else -> when (settingsMetric) {
              1 -> WeightUnit.KG
              0 -> WeightUnit.LB
              else -> null
            }
          }
          val increment = rs.getDoubleOrNull(incIdx)?.takeIf { it > 0.0 }
          val restSeconds = rs.getIntOrNull(restIdx)?.takeIf { it > 0 }
          val notes = rs.getStringOrNull(notesIdx)?.trim()?.takeIf { it.isNotEmpty() }

          result[id] = ExerciseRow(
            id = id,
            metadata = FitNotesExerciseMetadata(
              name = name,
              category = categoryId?.let { categories[it] },
              notes = notes,
              defaultRestSeconds = restSeconds,
              weightIncrement = increment,
              weightUnit = weightUnit,
            ),
          )
        }
      }
    }
    return result
  }

  private fun readComments(
    conn: Connection,
    setCommentsByLogId: MutableMap<Long, String>,
    exerciseDateComments: MutableMap<Pair<LocalDate, Long>, String>,
  ) {
    if (!FitNotesJvmExtraReaders.tableExists(conn, "Comment")) return
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT * FROM Comment ORDER BY _id ASC").use { rs ->
        val dateIdx = rs.columnIndexOrNull("date")
        val ownerTypeIdx = rs.columnIndexOrNull("owner_type_id") ?: return
        val ownerIdIdx = rs.columnIndexOrNull("owner_id") ?: return
        val commentIdx = rs.columnIndexOrNull("comment") ?: return

        while (rs.next()) {
          val ownerType = rs.getIntOrNull(ownerTypeIdx) ?: continue
          val ownerId = rs.getLongOrNull(ownerIdIdx) ?: continue
          val comment = rs.getStringOrNull(commentIdx)?.trim().orEmpty()
          if (comment.isEmpty()) continue
          if (ownerType == 1) {
            val existing = setCommentsByLogId[ownerId]
            setCommentsByLogId[ownerId] = if (existing == null) comment else "$existing\n$comment"
          } else {
            val date = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx)) ?: continue
            val key = date to ownerId
            val existing = exerciseDateComments[key]
            exerciseDateComments[key] = if (existing == null) comment else "$existing\n$comment"
          }
        }
      }
    }
  }

  private fun readTrainingLogs(
    conn: Connection,
    exercisesById: Map<Long, ExerciseRow>,
    setCommentsByLogId: Map<Long, String>,
    exerciseDateComments: Map<Pair<LocalDate, Long>, String>,
    supersetLookup: Map<Pair<LocalDate, Long>, String>,
  ): List<FitNotesWorkoutRow>? {
    val rows = mutableListOf<FitNotesWorkoutRow>()
    val perDateOrder = mutableMapOf<LocalDate, Int>()
    val consumedExerciseDateComments = mutableSetOf<Pair<LocalDate, Long>>()

    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT * FROM training_log ORDER BY date ASC, _id ASC").use { rs ->
        val idIdx = rs.columnIndexOrNull("_id") ?: return null
        val exIdIdx = rs.columnIndexOrNull("exercise_id") ?: return null
        val dateIdx = rs.columnIndexOrNull("date") ?: return null
        val weightIdx = rs.columnIndexOrNull("metric_weight")
        val repsIdx = rs.columnIndexOrNull("reps")
        val unitIdx = rs.columnIndexOrNull("unit")
        val distanceIdx = rs.columnIndexOrNull("distance")
        val durationIdx = rs.columnIndexOrNull("duration_seconds")

        while (rs.next()) {
          val logId = rs.getLongOrNull(idIdx) ?: continue
          val exerciseId = rs.getLongOrNull(exIdIdx) ?: continue
          val localDate = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx)) ?: continue
          val exercise = exercisesById[exerciseId] ?: continue

          val metricWeight = rs.getDoubleOrNull(weightIdx) ?: 0.0
          val rawReps = rs.getIntOrNull(repsIdx) ?: 0
          val unitCode = rs.getIntOrNull(unitIdx) ?: 0
          val rawDistance = rs.getDoubleOrNull(distanceIdx) ?: 0.0
          val rawDuration = rs.getIntOrNull(durationIdx) ?: 0

          val hasDistance = rawDistance > 0.0
          val hasDuration = rawDuration > 0
          val hasWeightOrReps = metricWeight > 0.0 || rawReps > 0 || (!hasDistance && !hasDuration)

          val resolvedWeight = if (hasWeightOrReps) metricWeight else null
          val resolvedWeightUnit = if (hasWeightOrReps) WeightUnit.KG else null
          val resolvedReps = if (rawReps > 0 || (!hasDistance && !hasDuration)) rawReps else null

          val (resolvedDistance, resolvedDistanceUnit) = if (hasDistance) {
            FitNotesJvmParseHelpers.mapSqliteDistance(rawDistance, unitCode)
          } else {
            null to null
          }

          val dateExerciseKey = localDate to exerciseId
          val setComment = setCommentsByLogId[logId]
          val fallbackExComment = if (consumedExerciseDateComments.add(dateExerciseKey)) {
            exerciseDateComments[dateExerciseKey]
          } else {
            null
          }
          val combinedComment = listOfNotNull(setComment, fallbackExComment)
            .joinToString("\n")
            .takeIf { it.isNotBlank() }

          val order = perDateOrder.getOrDefault(localDate, 0)
          perDateOrder[localDate] = order + 1

          rows += FitNotesWorkoutRow(
            sourceRowId = logId,
            localDate = localDate,
            exerciseName = exercise.metadata.name,
            category = exercise.metadata.category,
            rawWeight = resolvedWeight,
            weightUnit = resolvedWeightUnit,
            reps = resolvedReps,
            distance = resolvedDistance,
            distanceUnit = resolvedDistanceUnit,
            durationSeconds = rawDuration.takeIf { it > 0 },
            comment = combinedComment,
            workoutGroupId = supersetLookup[dateExerciseKey],
            orderInWorkout = order,
          )
        }
      }
    }
    return rows
  }

}
