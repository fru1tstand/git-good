package me.fru1t.gitgood.infra.fitnotes

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal class FitNotesSqliteParser {

  private data class ExerciseRow(
    val id: Long,
    val metadata: FitNotesExerciseMetadata,
  )

  fun parse(dbFile: File): AppResult<FitNotesParsedBundle> {
    var db: SQLiteDatabase? = null
    return try {
      db = SQLiteDatabase.openDatabase(
        dbFile.path,
        null,
        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
      )
      val integrityOk = runCatching {
        db.rawQuery("PRAGMA quick_check(1)", null).use { cursor ->
          cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
        }
      }.getOrDefault(false)
      if (!integrityOk) {
        return AppResult.Err(AppError.StorageCorrupt("FitNotes SQLite database failed integrity check"))
      }

      if (!FitNotesSqliteExtraReaders.tableExists(db, "exercise") ||
        !FitNotesSqliteExtraReaders.tableExists(db, "training_log")
      ) {
        return AppResult.Err(
          AppError.StorageCorrupt("Missing required FitNotes tables (exercise/training_log)"),
        )
      }

      val settingsMetric = readSettingsMetric(db)
      val categories = readCategories(db)
      val exercisesById = readExercises(db, categories, settingsMetric)
        ?: return AppResult.Err(AppError.StorageCorrupt("Invalid FitNotes exercise table schema"))

      val setCommentsByLogId = mutableMapOf<Long, String>()
      val exerciseDateComments = mutableMapOf<Pair<LocalDate, Long>, String>()
      readComments(db, setCommentsByLogId, exerciseDateComments)

      val supersetLookup = mutableMapOf<Pair<LocalDate, Long>, String>()
      val exerciseNamesById = exercisesById.mapValues { it.value.metadata.name }
      val supersetGroups = FitNotesSqliteExtraReaders.readSupersets(
        db = db,
        exerciseNamesById = exerciseNamesById,
        supersetLookup = supersetLookup,
      )

      val workoutRows = readTrainingLogs(
        db = db,
        exercisesById = exercisesById,
        setCommentsByLogId = setCommentsByLogId,
        exerciseDateComments = exerciseDateComments,
        supersetLookup = supersetLookup,
      ) ?: return AppResult.Err(AppError.StorageCorrupt("Invalid FitNotes training_log table schema"))

      val workoutTimes = FitNotesSqliteExtraReaders.readWorkoutTimes(db)
      val workoutComments = FitNotesSqliteExtraReaders.readWorkoutComments(db)
      val (bodyweightRows, ignoredTapeCount) =
        FitNotesSqliteExtraReaders.readMeasurementsAndBodyweight(db)

      AppResult.Ok(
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
    } catch (e: SQLiteException) {
      AppResult.Err(AppError.StorageCorrupt("Corrupt FitNotes SQLite file: ${e.message ?: "SQLiteException"}"))
    } catch (e: IllegalStateException) {
      AppResult.Err(AppError.StorageCorrupt("Unreadable FitNotes SQLite file: ${e.message ?: "IllegalState"}"))
    } finally {
      runCatching { db?.close() }
    }
  }

  private fun readSettingsMetric(db: SQLiteDatabase): Int? {
    if (!FitNotesSqliteExtraReaders.tableExists(db, "settings")) return null
    return runCatching {
      db.rawQuery("SELECT metric FROM settings LIMIT 1", null).use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getInt(0) else null
      }
    }.getOrNull()
  }

  private fun readCategories(db: SQLiteDatabase): Map<Long, String> {
    if (!FitNotesSqliteExtraReaders.tableExists(db, "Category")) return emptyMap()
    val result = mutableMapOf<Long, String>()
    db.rawQuery("SELECT _id, name FROM Category", null).use { cursor ->
      val idIdx = cursor.getColumnIndex("_id")
      val nameIdx = cursor.getColumnIndex("name")
      if (idIdx < 0 || nameIdx < 0) return emptyMap()
      while (cursor.moveToNext()) {
        val id = cursor.getLongOrNull(idIdx) ?: continue
        val name = cursor.getStringOrNull(nameIdx)?.trim().orEmpty()
        if (name.isNotEmpty()) result[id] = name
      }
    }
    return result
  }

  private fun readExercises(
    db: SQLiteDatabase,
    categories: Map<Long, String>,
    settingsMetric: Int?,
  ): Map<Long, ExerciseRow>? {
    val result = linkedMapOf<Long, ExerciseRow>()
    db.rawQuery("SELECT * FROM exercise ORDER BY _id ASC", null).use { cursor ->
      val idIdx = cursor.getColumnIndex("_id")
      val nameIdx = cursor.getColumnIndex("name")
      if (idIdx < 0 || nameIdx < 0) return null
      val catIdx = cursor.getColumnIndex("category_id")
      val notesIdx = cursor.getColumnIndex("notes")
      val incIdx = cursor.getColumnIndex("weight_increment")
      val restIdx = cursor.getColumnIndex("default_rest_time")
      val unitIdx = cursor.getColumnIndex("weight_unit_id")

      while (cursor.moveToNext()) {
        val id = cursor.getLongOrNull(idIdx) ?: continue
        val name = cursor.getStringOrNull(nameIdx)?.trim().orEmpty()
        if (name.isEmpty()) continue
        val categoryId = cursor.getLongOrNull(catIdx)
        val unitId = cursor.getIntOrNull(unitIdx) ?: 0
        val weightUnit = when (unitId) {
          1 -> WeightUnit.KG
          2 -> WeightUnit.LB
          else -> when (settingsMetric) {
            1 -> WeightUnit.KG
            0 -> WeightUnit.LB
            else -> null
          }
        }
        val increment = cursor.getDoubleOrNull(incIdx)?.takeIf { it > 0.0 }
        val restSeconds = cursor.getIntOrNull(restIdx)?.takeIf { it > 0 }
        val notes = cursor.getStringOrNull(notesIdx)?.trim()?.takeIf { it.isNotEmpty() }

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
    return result
  }

  private fun readComments(
    db: SQLiteDatabase,
    setCommentsByLogId: MutableMap<Long, String>,
    exerciseDateComments: MutableMap<Pair<LocalDate, Long>, String>,
  ) {
    if (!FitNotesSqliteExtraReaders.tableExists(db, "Comment")) return
    db.rawQuery("SELECT * FROM Comment ORDER BY _id ASC", null).use { cursor ->
      val dateIdx = cursor.getColumnIndex("date")
      val ownerTypeIdx = cursor.getColumnIndex("owner_type_id")
      val ownerIdIdx = cursor.getColumnIndex("owner_id")
      val commentIdx = cursor.getColumnIndex("comment")
      if (ownerTypeIdx < 0 || ownerIdIdx < 0 || commentIdx < 0) return

      while (cursor.moveToNext()) {
        val ownerType = cursor.getIntOrNull(ownerTypeIdx) ?: continue
        val ownerId = cursor.getLongOrNull(ownerIdIdx) ?: continue
        val comment = cursor.getStringOrNull(commentIdx)?.trim().orEmpty()
        if (comment.isEmpty()) continue
        if (ownerType == 1) {
          val existing = setCommentsByLogId[ownerId]
          setCommentsByLogId[ownerId] = if (existing == null) comment else "$existing\n$comment"
        } else {
          val date = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx)) ?: continue
          val key = date to ownerId
          val existing = exerciseDateComments[key]
          exerciseDateComments[key] = if (existing == null) comment else "$existing\n$comment"
        }
      }
    }
  }

  private fun readTrainingLogs(
    db: SQLiteDatabase,
    exercisesById: Map<Long, ExerciseRow>,
    setCommentsByLogId: Map<Long, String>,
    exerciseDateComments: Map<Pair<LocalDate, Long>, String>,
    supersetLookup: Map<Pair<LocalDate, Long>, String>,
  ): List<FitNotesWorkoutRow>? {
    val rows = mutableListOf<FitNotesWorkoutRow>()
    val perDateOrder = mutableMapOf<LocalDate, Int>()
    val consumedExerciseDateComments = mutableSetOf<Pair<LocalDate, Long>>()

    db.rawQuery("SELECT * FROM training_log ORDER BY date ASC, _id ASC", null).use { cursor ->
      val idIdx = cursor.getColumnIndex("_id")
      val exIdIdx = cursor.getColumnIndex("exercise_id")
      val dateIdx = cursor.getColumnIndex("date")
      if (idIdx < 0 || exIdIdx < 0 || dateIdx < 0) return null

      val weightIdx = cursor.getColumnIndex("metric_weight")
      val repsIdx = cursor.getColumnIndex("reps")
      val unitIdx = cursor.getColumnIndex("unit")
      val distanceIdx = cursor.getColumnIndex("distance")
      val durationIdx = cursor.getColumnIndex("duration_seconds")

      while (cursor.moveToNext()) {
        val logId = cursor.getLongOrNull(idIdx) ?: continue
        val exerciseId = cursor.getLongOrNull(exIdIdx) ?: continue
        val localDate = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx)) ?: continue
        val exercise = exercisesById[exerciseId] ?: continue

        val metricWeight = cursor.getDoubleOrNull(weightIdx) ?: 0.0
        val rawReps = cursor.getIntOrNull(repsIdx) ?: 0
        val unitCode = cursor.getIntOrNull(unitIdx) ?: 0
        val rawDistance = cursor.getDoubleOrNull(distanceIdx) ?: 0.0
        val rawDuration = cursor.getIntOrNull(durationIdx) ?: 0

        val hasDistance = rawDistance > 0.0
        val hasDuration = rawDuration > 0
        val hasWeightOrReps = metricWeight > 0.0 || rawReps > 0 || (!hasDistance && !hasDuration)

        val resolvedWeight = if (hasWeightOrReps) metricWeight else null
        val resolvedWeightUnit = if (hasWeightOrReps) WeightUnit.KG else null
        val resolvedReps = if (rawReps > 0 || (!hasDistance && !hasDuration)) rawReps else null

        val (resolvedDistance, resolvedDistanceUnit) = if (hasDistance) {
          mapSqliteDistance(rawDistance, unitCode)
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

        rows.add(
          FitNotesWorkoutRow(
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
          ),
        )
      }
    }
    return rows
  }

  private fun mapSqliteDistance(rawDistance: Double, unitCode: Int): Pair<Double, DistanceUnit> =
    when (unitCode) {
      1 -> (rawDistance / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      2, 0 -> rawDistance to DistanceUnit.KM
      3 -> (SiConversions.milesToMeters(rawDistance) / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      4 -> (SiConversions.feetToMeters(rawDistance) / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      else -> rawDistance to DistanceUnit.KM
    }
}
