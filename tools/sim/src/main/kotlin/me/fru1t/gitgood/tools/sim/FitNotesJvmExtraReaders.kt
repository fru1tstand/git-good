package me.fru1t.gitgood.tools.sim

import java.sql.Connection
import java.time.LocalDate
import kotlin.math.max
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesSupersetGroup
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutComment
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutTimeSession
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

/** Secondary `.fitnotes` table readers via `sqlite-jdbc`, mirroring `:infra:fitnotes`. */
internal object FitNotesJvmExtraReaders {

  private data class MeasurementDef(
    val isBodyweight: Boolean,
    val unit: WeightUnit,
  )

  fun tableExists(conn: Connection, tableName: String): Boolean =
    conn.prepareStatement("SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1").use { stmt ->
      stmt.setString(1, tableName)
      stmt.executeQuery().use { rs -> rs.next() }
    }

  fun readSettingsMetric(conn: Connection): Int? {
    if (!tableExists(conn, "settings")) return null
    return runCatching {
      conn.createStatement().use { stmt ->
        stmt.executeQuery("SELECT metric FROM settings LIMIT 1").use { rs ->
          if (rs.next()) rs.getIntOrNull(1) else null
        }
      }
    }.getOrNull()
  }

  fun readCategories(conn: Connection): Map<Long, String> {
    if (!tableExists(conn, "Category")) return emptyMap()
    val result = mutableMapOf<Long, String>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT _id, name FROM Category").use { rs ->
        val idIdx = rs.columnIndexOrNull("_id") ?: return emptyMap()
        val nameIdx = rs.columnIndexOrNull("name") ?: return emptyMap()
        while (rs.next()) {
          val id = rs.getLongOrNull(idIdx) ?: continue
          val name = rs.getStringOrNull(nameIdx)?.trim().orEmpty()
          if (name.isNotEmpty()) result[id] = name
        }
      }
    }
    return result
  }

  fun readSupersets(
    conn: Connection,
    exerciseNamesById: Map<Long, String>,
    supersetLookup: MutableMap<Pair<LocalDate, Long>, String>,
  ): List<FitNotesSupersetGroup> {
    if (!tableExists(conn, "WorkoutGroup") || !tableExists(conn, "WorkoutGroupExercise")) {
      return emptyList()
    }
    val groupDatesById = mutableMapOf<Long, LocalDate>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT _id, date FROM WorkoutGroup").use { rs ->
        val idIdx = rs.columnIndexOrNull("_id") ?: return emptyList()
        val dateIdx = rs.columnIndexOrNull("date") ?: return emptyList()
        while (rs.next()) {
          val id = rs.getLongOrNull(idIdx) ?: continue
          val date = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx)) ?: continue
          groupDatesById[id] = date
        }
      }
    }
    if (groupDatesById.isEmpty()) return emptyList()

    val exercisesByGroup = linkedMapOf<Long, MutableList<String>>()
    val groupDateResolved = mutableMapOf<Long, LocalDate>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT * FROM WorkoutGroupExercise ORDER BY _id ASC").use { rs ->
        val exIdIdx = rs.columnIndexOrNull("exercise_id") ?: return emptyList()
        val dateIdx = rs.columnIndexOrNull("date")
        val groupIdIdx = rs.columnIndexOrNull("workout_group_id") ?: return emptyList()
        while (rs.next()) {
          val groupId = rs.getLongOrNull(groupIdIdx) ?: continue
          val exerciseId = rs.getLongOrNull(exIdIdx) ?: continue
          val date = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx))
            ?: groupDatesById[groupId]
            ?: continue
          val exerciseName = exerciseNamesById[exerciseId] ?: continue
          groupDateResolved[groupId] = date
          supersetLookup[date to exerciseId] = groupId.toString()
          val list = exercisesByGroup.getOrPut(groupId) { mutableListOf() }
          if (!list.contains(exerciseName)) list.add(exerciseName)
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

  fun readWorkoutTimes(conn: Connection): List<FitNotesWorkoutTimeSession> {
    if (!tableExists(conn, "WorkoutTime")) return emptyList()
    val sessions = mutableListOf<FitNotesWorkoutTimeSession>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT * FROM WorkoutTime ORDER BY _id ASC").use { rs ->
        val dateIdx = rs.columnIndexOrNull("workout_date")
        val startIdx = rs.columnIndexOrNull("start_date_time") ?: return emptyList()
        val endIdx = rs.columnIndexOrNull("end_date_time") ?: return emptyList()
        while (rs.next()) {
          val startRaw = rs.getStringOrNull(startIdx)
          val startUtc = FitNotesJvmParseHelpers.parseWorkoutTimestampUtc(startRaw) ?: continue
          val endUtc = FitNotesJvmParseHelpers.parseWorkoutTimestampUtc(rs.getStringOrNull(endIdx)) ?: continue
          val localDate = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx))
            ?: FitNotesJvmParseHelpers.parseLocalDate(startRaw)
            ?: continue
          sessions += FitNotesWorkoutTimeSession(
            localDate = localDate,
            startedAtUtc = startUtc,
            endedAtUtc = endUtc,
            elapsedDurationMs = max(0L, endUtc - startUtc),
          )
        }
      }
    }
    return sessions
  }

  fun readWorkoutComments(conn: Connection): List<FitNotesWorkoutComment> {
    if (!tableExists(conn, "WorkoutComment")) return emptyList()
    val comments = mutableListOf<FitNotesWorkoutComment>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT * FROM WorkoutComment ORDER BY _id ASC").use { rs ->
        val dateIdx = rs.columnIndexOrNull("date") ?: return emptyList()
        val commentIdx = rs.columnIndexOrNull("comment") ?: return emptyList()
        while (rs.next()) {
          val localDate = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx)) ?: continue
          val comment = rs.getStringOrNull(commentIdx)?.trim().orEmpty()
          if (comment.isNotEmpty()) {
            comments += FitNotesWorkoutComment(localDate = localDate, comment = comment)
          }
        }
      }
    }
    return comments
  }

  fun readMeasurementsAndBodyweight(conn: Connection): Pair<List<FitNotesBodyweightRow>, Int> {
    val rows = mutableListOf<FitNotesBodyweightRow>()
    var ignoredTapeCount = 0

    if (tableExists(conn, "Measurement") && tableExists(conn, "MeasurementRecord")) {
      val unitLookup = readMeasurementUnits(conn)
      val defs = readMeasurementDefs(conn, unitLookup)
      conn.createStatement().use { stmt ->
        stmt.executeQuery("SELECT * FROM MeasurementRecord ORDER BY date ASC, _id ASC").use { rs ->
          val mIdIdx = rs.columnIndexOrNull("measurement_id")
          val dateIdx = rs.columnIndexOrNull("date")
          val timeIdx = rs.columnIndexOrNull("time")
          val valIdx = rs.columnIndexOrNull("value")
          val commentIdx = rs.columnIndexOrNull("comment")
          if (mIdIdx != null && dateIdx != null && valIdx != null) {
            while (rs.next()) {
              val mId = rs.getLongOrNull(mIdIdx) ?: continue
              val def = defs[mId]
              if (def == null || !def.isBodyweight) {
                ignoredTapeCount++
                continue
              }
              val date = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx)) ?: continue
              val rawVal = rs.getDoubleOrNull(valIdx) ?: continue
              val kgVal = SiConversions.weightToKg(rawVal, def.unit)
              val timestampUtc = FitNotesJvmParseHelpers.parseTimeToUtcOnDate(
                date,
                rs.getStringOrNull(timeIdx),
              )
              val comment = rs.getStringOrNull(commentIdx)?.trim()?.takeIf { it.isNotEmpty() }
              rows += FitNotesBodyweightRow(
                localDate = date,
                timestampUtc = timestampUtc,
                rawValue = kgVal,
                unit = WeightUnit.KG,
                comment = comment,
              )
            }
          }
        }
      }
    }

    if (tableExists(conn, "BodyWeight")) {
      conn.createStatement().use { stmt ->
        stmt.executeQuery("SELECT * FROM BodyWeight ORDER BY date ASC, _id ASC").use { rs ->
          val dateIdx = rs.columnIndexOrNull("date")
          val weightIdx = rs.columnIndexOrNull("body_weight_metric")
          val commentsIdx = rs.columnIndexOrNull("comments")
          if (dateIdx != null && weightIdx != null) {
            while (rs.next()) {
              val date = FitNotesJvmParseHelpers.parseLocalDate(rs.getStringOrNull(dateIdx)) ?: continue
              val kgVal = rs.getDoubleOrNull(weightIdx)?.takeIf { it > 0.0 } ?: continue
              val comment = rs.getStringOrNull(commentsIdx)?.trim()?.takeIf { it.isNotEmpty() }
              rows += FitNotesBodyweightRow(
                localDate = date,
                timestampUtc = null,
                rawValue = kgVal,
                unit = WeightUnit.KG,
                comment = comment,
              )
            }
          }
        }
      }
    }

    return rows to ignoredTapeCount
  }

  private fun readMeasurementDefs(
    conn: Connection,
    unitLookup: Map<Long, WeightUnit>,
  ): Map<Long, MeasurementDef> {
    val result = mutableMapOf<Long, MeasurementDef>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT * FROM Measurement").use { rs ->
        val idIdx = rs.columnIndexOrNull("_id") ?: return emptyMap()
        val nameIdx = rs.columnIndexOrNull("name") ?: return emptyMap()
        val unitIdIdx = rs.columnIndexOrNull("unit_id")
        while (rs.next()) {
          val id = rs.getLongOrNull(idIdx) ?: continue
          val name = rs.getStringOrNull(nameIdx).orEmpty()
          val unitId = rs.getLongOrNull(unitIdIdx) ?: 0L
          val unit = unitLookup[unitId] ?: if (unitId == 3L) WeightUnit.LB else WeightUnit.KG
          result[id] = MeasurementDef(
            isBodyweight = FitNotesJvmParseHelpers.isBodyweightMeasurementName(name),
            unit = unit,
          )
        }
      }
    }
    return result
  }

  private fun readMeasurementUnits(conn: Connection): Map<Long, WeightUnit> {
    if (!tableExists(conn, "MeasurementUnit")) return emptyMap()
    val result = mutableMapOf<Long, WeightUnit>()
    conn.createStatement().use { stmt ->
      stmt.executeQuery("SELECT _id, long_name, short_name FROM MeasurementUnit").use { rs ->
        val idIdx = rs.columnIndexOrNull("_id") ?: return emptyMap()
        val longIdx = rs.columnIndexOrNull("long_name")
        val shortIdx = rs.columnIndexOrNull("short_name")
        while (rs.next()) {
          val id = rs.getLongOrNull(idIdx) ?: continue
          val parsed = FitNotesJvmParseHelpers.parseWeightUnitToken(rs.getStringOrNull(shortIdx))
            ?: FitNotesJvmParseHelpers.parseWeightUnitToken(rs.getStringOrNull(longIdx))
          if (parsed != null) result[id] = parsed
        }
      }
    }
    return result
  }
}
