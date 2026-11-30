package me.fru1t.gitgood.infra.fitnotes

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal class FitNotesCsvParser {

  data class WorkoutCsvParseResult(
    val workoutRows: List<FitNotesWorkoutRow>,
    val exerciseMetadata: List<FitNotesExerciseMetadata>,
  )

  private val bodyTrackerParser = FitNotesBodyTrackerCsvParser()

  fun parseWorkoutCsv(text: String): AppResult<WorkoutCsvParseResult> {
    val rows = when (val parsed = Rfc4180CsvReader.parse(text)) {
      is AppResult.Ok -> parsed.value
      is AppResult.Err -> return parsed
    }
    if (rows.isEmpty()) {
      return AppResult.Err(AppError.StorageCorrupt("Empty FitNotes Workout CSV file"))
    }
    val headers = rows.first().map { it.trim() }
    val colIndex = headers.withIndex().associate { (idx, name) -> normalizeHeader(name) to idx }

    val dateIdx = colIndex["date"]
    val exerciseIdx = colIndex["exercise"]
    if (dateIdx == null || exerciseIdx == null) {
      return AppResult.Err(
        AppError.StorageCorrupt("Invalid FitNotes Workout CSV headers: missing Date or Exercise"),
      )
    }

    val categoryIdx = colIndex["category"]
    val (weightIdx, csvWeightUnit) = findWeightColumn(headers)
    val repsIdx = colIndex["reps"]
    val distanceIdx = colIndex["distance"]
    val distanceUnitIdx = colIndex["distance unit"] ?: colIndex["distanceunit"]
    val timeIdx = colIndex["time"]
    val commentIdx = colIndex["comment"] ?: colIndex["comments"] ?: colIndex["notes"]

    val workoutRows = mutableListOf<FitNotesWorkoutRow>()
    val seenExercises = linkedMapOf<String, String?>()
    val perDateOrder = mutableMapOf<LocalDate, Int>()

    for (rowIndex in 1 until rows.size) {
      val cells = rows[rowIndex]
      if (cells.all { it.isBlank() }) continue

      val lineNum = rowIndex + 1
      val rawDate = cells.getOrNull(dateIdx)?.trim().orEmpty()
      val localDate = FitNotesParseHelpers.parseLocalDate(rawDate)
        ?: return AppResult.Err(
          AppError.StorageCorrupt("Invalid Date '$rawDate' at Workout CSV row $lineNum"),
        )
      val exerciseName = cells.getOrNull(exerciseIdx)?.trim().orEmpty()
      if (exerciseName.isEmpty()) {
        return AppResult.Err(
          AppError.StorageCorrupt("Missing Exercise name at Workout CSV row $lineNum"),
        )
      }
      val category = categoryIdx?.let { cells.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) }
      seenExercises.putIfAbsent(exerciseName, category)

      val rawWeightStr = weightIdx?.let { cells.getOrNull(it)?.trim() }.orEmpty()
      val parsedWeight = if (rawWeightStr.isEmpty()) null else {
        rawWeightStr.toDoubleOrNull()
          ?: return AppResult.Err(
            AppError.StorageCorrupt("Invalid Weight '$rawWeightStr' at Workout CSV row $lineNum"),
          )
      }
      val kgWeight = parsedWeight?.let { SiConversions.weightToKg(it, csvWeightUnit) }

      val rawRepsStr = repsIdx?.let { cells.getOrNull(it)?.trim() }.orEmpty()
      val parsedReps = if (rawRepsStr.isEmpty()) null else {
        rawRepsStr.toIntOrNull()
          ?: return AppResult.Err(
            AppError.StorageCorrupt("Invalid Reps '$rawRepsStr' at Workout CSV row $lineNum"),
          )
      }

      val rawDistStr = distanceIdx?.let { cells.getOrNull(it)?.trim() }.orEmpty()
      val parsedDistance = if (rawDistStr.isEmpty()) null else {
        rawDistStr.toDoubleOrNull()
          ?: return AppResult.Err(
            AppError.StorageCorrupt("Invalid Distance '$rawDistStr' at Workout CSV row $lineNum"),
          )
      }
      val distUnitToken = distanceUnitIdx?.let { cells.getOrNull(it)?.trim() }
      val kmDistance = parsedDistance?.takeIf { it > 0.0 }?.let {
        FitNotesParseHelpers.normalizeDistanceToKm(it, distUnitToken)
      }

      val rawTimeStr = timeIdx?.let { cells.getOrNull(it)?.trim() }.orEmpty()
      val durationSeconds = if (rawTimeStr.isEmpty()) null else {
        FitNotesParseHelpers.parseDurationSeconds(rawTimeStr)
          ?: return AppResult.Err(
            AppError.StorageCorrupt("Invalid Time '$rawTimeStr' at Workout CSV row $lineNum"),
          )
      }

      val comment = commentIdx?.let { cells.getOrNull(it)?.trim()?.takeIf(String::isNotEmpty) }
      val order = perDateOrder.getOrDefault(localDate, 0)
      perDateOrder[localDate] = order + 1

      workoutRows.add(
        FitNotesWorkoutRow(
          sourceRowId = rowIndex.toLong(),
          localDate = localDate,
          exerciseName = exerciseName,
          category = category,
          rawWeight = kgWeight,
          weightUnit = kgWeight?.let { WeightUnit.KG },
          reps = parsedReps,
          distance = kmDistance,
          distanceUnit = kmDistance?.let { DistanceUnit.KM },
          durationSeconds = durationSeconds,
          comment = comment,
          orderInWorkout = order,
        ),
      )
    }

    val metadata = seenExercises.map { (name, category) ->
      FitNotesExerciseMetadata(name = name, category = category)
    }
    return AppResult.Ok(WorkoutCsvParseResult(workoutRows = workoutRows, exerciseMetadata = metadata))
  }

  fun parseBodyTrackerCsv(text: String) = bodyTrackerParser.parse(text)

  private fun findWeightColumn(headers: List<String>): Pair<Int?, WeightUnit> {
    for ((idx, header) in headers.withIndex()) {
      val norm = normalizeHeader(header)
      if (norm == "weight" ||
        norm.startsWith("weight ") ||
        norm.startsWith("weight(") ||
        norm.startsWith("weight_")
      ) {
        val unit = FitNotesParseHelpers.parseWeightUnitToken(norm) ?: WeightUnit.KG
        return idx to unit
      }
    }
    return null to WeightUnit.KG
  }

  companion object {
    internal fun normalizeHeader(header: String): String =
      header.trim().lowercase().replace(Regex("\\s+"), " ")
  }
}
