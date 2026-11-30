package me.fru1t.gitgood.infra.fitnotes

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.time.LocalDate
import kotlin.math.max
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesSupersetGroup
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutComment
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutTimeSession
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal object FitNotesSqliteExtraReaders {

  private data class MeasurementDef(
    val isBodyweight: Boolean,
    val unit: WeightUnit,
  )

  fun tableExists(db: SQLiteDatabase, tableName: String): Boolean =
    db.rawQuery(
      "SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1",
      arrayOf(tableName),
    ).use { it.moveToFirst() }

  fun readSupersets(
    db: SQLiteDatabase,
    exerciseNamesById: Map<Long, String>,
    supersetLookup: MutableMap<Pair<LocalDate, Long>, String>,
  ): List<FitNotesSupersetGroup> {
    if (!tableExists(db, "WorkoutGroup") || !tableExists(db, "WorkoutGroupExercise")) {
      return emptyList()
    }
    val groupDatesById = mutableMapOf<Long, LocalDate>()
    db.rawQuery("SELECT _id, date FROM WorkoutGroup", null).use { cursor ->
      val idIdx = cursor.getColumnIndex("_id")
      val dateIdx = cursor.getColumnIndex("date")
      if (idIdx < 0 || dateIdx < 0) return emptyList()
      while (cursor.moveToNext()) {
        val id = cursor.getLongOrNull(idIdx) ?: continue
        val date = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx)) ?: continue
        groupDatesById[id] = date
      }
    }
    if (groupDatesById.isEmpty()) return emptyList()

    val exercisesByGroup = linkedMapOf<Long, MutableList<String>>()
    val groupDateResolved = mutableMapOf<Long, LocalDate>()
    db.rawQuery("SELECT * FROM WorkoutGroupExercise ORDER BY _id ASC", null).use { cursor ->
      val exIdIdx = cursor.getColumnIndex("exercise_id")
      val dateIdx = cursor.getColumnIndex("date")
      val groupIdIdx = cursor.getColumnIndex("workout_group_id")
      if (exIdIdx < 0 || groupIdIdx < 0) return emptyList()
      while (cursor.moveToNext()) {
        val groupId = cursor.getLongOrNull(groupIdIdx) ?: continue
        val exerciseId = cursor.getLongOrNull(exIdIdx) ?: continue
        val date = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx))
          ?: groupDatesById[groupId]
          ?: continue
        val exerciseName = exerciseNamesById[exerciseId] ?: continue
        groupDateResolved[groupId] = date
        supersetLookup[date to exerciseId] = groupId.toString()
        val list = exercisesByGroup.getOrPut(groupId) { mutableListOf() }
        if (!list.contains(exerciseName)) {
          list.add(exerciseName)
        }
      }
    }

    return exercisesByGroup.mapNotNull { (groupId, names) ->
      val date = groupDateResolved[groupId] ?: return@mapNotNull null
      if (names.isEmpty()) return@mapNotNull null
      FitNotesSupersetGroup(
        groupId = groupId.toString(),
        localDate = date,
        exerciseNamesInOrder = names,
      )
    }
  }

  fun readWorkoutTimes(db: SQLiteDatabase): List<FitNotesWorkoutTimeSession> {
    if (!tableExists(db, "WorkoutTime")) return emptyList()
    val sessions = mutableListOf<FitNotesWorkoutTimeSession>()
    db.rawQuery("SELECT * FROM WorkoutTime ORDER BY _id ASC", null).use { cursor ->
      val dateIdx = cursor.getColumnIndex("workout_date")
      val startIdx = cursor.getColumnIndex("start_date_time")
      val endIdx = cursor.getColumnIndex("end_date_time")
      if (startIdx < 0 || endIdx < 0) return emptyList()
      while (cursor.moveToNext()) {
        val startUtc = FitNotesParseHelpers.parseWorkoutTimestampUtc(cursor.getStringOrNull(startIdx))
          ?: continue
        val endUtc = FitNotesParseHelpers.parseWorkoutTimestampUtc(cursor.getStringOrNull(endIdx))
          ?: continue
        val localDate = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx))
          ?: FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(startIdx))
          ?: continue
        sessions.add(
          FitNotesWorkoutTimeSession(
            localDate = localDate,
            startedAtUtc = startUtc,
            endedAtUtc = endUtc,
            elapsedDurationMs = max(0L, endUtc - startUtc),
          ),
        )
      }
    }
    return sessions
  }

  fun readWorkoutComments(db: SQLiteDatabase): List<FitNotesWorkoutComment> {
    if (!tableExists(db, "WorkoutComment")) return emptyList()
    val comments = mutableListOf<FitNotesWorkoutComment>()
    db.rawQuery("SELECT * FROM WorkoutComment ORDER BY _id ASC", null).use { cursor ->
      val dateIdx = cursor.getColumnIndex("date")
      val commentIdx = cursor.getColumnIndex("comment")
      if (dateIdx < 0 || commentIdx < 0) return emptyList()
      while (cursor.moveToNext()) {
        val localDate = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx)) ?: continue
        val comment = cursor.getStringOrNull(commentIdx)?.trim().orEmpty()
        if (comment.isNotEmpty()) {
          comments.add(FitNotesWorkoutComment(localDate = localDate, comment = comment))
        }
      }
    }
    return comments
  }

  fun readMeasurementsAndBodyweight(db: SQLiteDatabase): Pair<List<FitNotesBodyweightRow>, Int> {
    val rows = mutableListOf<FitNotesBodyweightRow>()
    var ignoredTapeCount = 0

    if (tableExists(db, "Measurement") && tableExists(db, "MeasurementRecord")) {
      val unitLookup = readMeasurementUnits(db)
      val measurementDefs = readMeasurementDefs(db, unitLookup)

      db.rawQuery("SELECT * FROM MeasurementRecord ORDER BY date ASC, _id ASC", null).use { cursor ->
        val mIdIdx = cursor.getColumnIndex("measurement_id")
        val dateIdx = cursor.getColumnIndex("date")
        val timeIdx = cursor.getColumnIndex("time")
        val valIdx = cursor.getColumnIndex("value")
        val commentIdx = cursor.getColumnIndex("comment")
        if (mIdIdx >= 0 && dateIdx >= 0 && valIdx >= 0) {
          while (cursor.moveToNext()) {
            val mId = cursor.getLongOrNull(mIdIdx) ?: continue
            val def = measurementDefs[mId]
            if (def == null || !def.isBodyweight) {
              ignoredTapeCount++
              continue
            }
            val date = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx)) ?: continue
            val rawVal = cursor.getDoubleOrNull(valIdx) ?: continue
            val kgVal = SiConversions.weightToKg(rawVal, def.unit)
            val timestampUtc = FitNotesParseHelpers.parseTimeToUtcOnDate(
              date,
              cursor.getStringOrNull(timeIdx),
            )
            val comment = cursor.getStringOrNull(commentIdx)?.trim()?.takeIf { it.isNotEmpty() }
            rows.add(
              FitNotesBodyweightRow(
                localDate = date,
                timestampUtc = timestampUtc,
                rawValue = kgVal,
                unit = WeightUnit.KG,
                comment = comment,
              ),
            )
          }
        }
      }
    }

    if (tableExists(db, "BodyWeight")) {
      db.rawQuery("SELECT * FROM BodyWeight ORDER BY date ASC, _id ASC", null).use { cursor ->
        val dateIdx = cursor.getColumnIndex("date")
        val weightIdx = cursor.getColumnIndex("body_weight_metric")
        val commentsIdx = cursor.getColumnIndex("comments")
        if (dateIdx >= 0 && weightIdx >= 0) {
          while (cursor.moveToNext()) {
            val date = FitNotesParseHelpers.parseLocalDate(cursor.getStringOrNull(dateIdx)) ?: continue
            val kgVal = cursor.getDoubleOrNull(weightIdx)?.takeIf { it > 0.0 } ?: continue
            val comment = cursor.getStringOrNull(commentsIdx)?.trim()?.takeIf { it.isNotEmpty() }
            rows.add(
              FitNotesBodyweightRow(
                localDate = date,
                timestampUtc = null,
                rawValue = kgVal,
                unit = WeightUnit.KG,
                comment = comment,
              ),
            )
          }
        }
      }
    }

    return rows to ignoredTapeCount
  }

  private fun readMeasurementDefs(
    db: SQLiteDatabase,
    unitLookup: Map<Long, WeightUnit>,
  ): Map<Long, MeasurementDef> {
    val measurementDefs = mutableMapOf<Long, MeasurementDef>()
    db.rawQuery("SELECT * FROM Measurement", null).use { cursor ->
      val idIdx = cursor.getColumnIndex("_id")
      val nameIdx = cursor.getColumnIndex("name")
      val unitIdIdx = cursor.getColumnIndex("unit_id")
      if (idIdx >= 0 && nameIdx >= 0) {
        while (cursor.moveToNext()) {
          val id = cursor.getLongOrNull(idIdx) ?: continue
          val name = cursor.getStringOrNull(nameIdx).orEmpty()
          val unitId = cursor.getLongOrNull(unitIdIdx) ?: 0L
          val unit = unitLookup[unitId] ?: if (unitId == 3L) WeightUnit.LB else WeightUnit.KG
          measurementDefs[id] = MeasurementDef(
            isBodyweight = FitNotesParseHelpers.isBodyweightMeasurementName(name),
            unit = unit,
          )
        }
      }
    }
    return measurementDefs
  }

  private fun readMeasurementUnits(db: SQLiteDatabase): Map<Long, WeightUnit> {
    if (!tableExists(db, "MeasurementUnit")) return emptyMap()
    val result = mutableMapOf<Long, WeightUnit>()
    db.rawQuery("SELECT _id, long_name, short_name FROM MeasurementUnit", null).use { cursor ->
      val idIdx = cursor.getColumnIndex("_id")
      val longIdx = cursor.getColumnIndex("long_name")
      val shortIdx = cursor.getColumnIndex("short_name")
      if (idIdx < 0) return emptyMap()
      while (cursor.moveToNext()) {
        val id = cursor.getLongOrNull(idIdx) ?: continue
        val parsed = FitNotesParseHelpers.parseWeightUnitToken(cursor.getStringOrNull(shortIdx))
          ?: FitNotesParseHelpers.parseWeightUnitToken(cursor.getStringOrNull(longIdx))
        if (parsed != null) result[id] = parsed
      }
    }
    return result
  }
}

internal fun Cursor.getStringOrNull(index: Int): String? =
  if (index >= 0 && !isNull(index)) getString(index) else null

internal fun Cursor.getDoubleOrNull(index: Int): Double? =
  if (index >= 0 && !isNull(index)) getDouble(index) else null

internal fun Cursor.getIntOrNull(index: Int): Int? =
  if (index >= 0 && !isNull(index)) getInt(index) else null

internal fun Cursor.getLongOrNull(index: Int): Long? =
  if (index >= 0 && !isNull(index)) getLong(index) else null
