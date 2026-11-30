package me.fru1t.gitgood.core.testing.fixture

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesExerciseMetadata
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.FitNotesSupersetGroup
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutComment
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutTimeSession
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.WeightUnit

internal fun buildSyntheticFitNotesBundle(
  sourceFormat: FitNotesSourceFormat,
  baseDate: LocalDate,
): FitNotesParsedBundle {
  val day2 = baseDate.plusDays(2)
  val startUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS - 7 * 86_400_000L
  return FitNotesParsedBundle(
    sourceFormat = sourceFormat,
    workoutRows = listOf(
      FitNotesWorkoutRow(
        sourceRowId = 1L,
        localDate = baseDate,
        exerciseName = "Synthetic Barbell Bench Press",
        category = "Chest",
        rawWeight = 95.0,
        weightUnit = WeightUnit.LB,
        reps = 10,
        comment = "Synthetic warmup set",
        orderInWorkout = 0,
      ),
      FitNotesWorkoutRow(
        sourceRowId = 2L,
        localDate = baseDate,
        exerciseName = "Synthetic Barbell Bench Press",
        category = "Chest",
        rawWeight = 155.0,
        weightUnit = WeightUnit.LB,
        reps = 8,
        workoutGroupId = "grp_1",
        orderInWorkout = 1,
      ),
      FitNotesWorkoutRow(
        sourceRowId = 3L,
        localDate = baseDate,
        exerciseName = "Synthetic Cable Row",
        category = "Back",
        rawWeight = 120.0,
        weightUnit = WeightUnit.LB,
        reps = 10,
        workoutGroupId = "grp_1",
        orderInWorkout = 2,
      ),
      FitNotesWorkoutRow(
        sourceRowId = 4L,
        localDate = day2,
        exerciseName = "Synthetic Tempo Run",
        category = "Cardio",
        distance = 3.0,
        distanceUnit = DistanceUnit.MI,
        durationSeconds = 1500,
        orderInWorkout = 0,
      ),
    ),
    workoutTimes = listOf(
      FitNotesWorkoutTimeSession(
        localDate = baseDate,
        startedAtUtc = startUtc,
        endedAtUtc = startUtc + 2_700_000L,
        elapsedDurationMs = 2_700_000L,
      ),
    ),
    workoutComments = listOf(
      FitNotesWorkoutComment(
        localDate = baseDate,
        comment = "Synthetic steady upper-body session.",
      ),
    ),
    supersetGroups = listOf(
      FitNotesSupersetGroup(
        groupId = "grp_1",
        localDate = baseDate,
        exerciseNamesInOrder = listOf("Synthetic Barbell Bench Press", "Synthetic Cable Row"),
      ),
    ),
    exerciseMetadata = listOf(
      FitNotesExerciseMetadata(
        name = "Synthetic Barbell Bench Press",
        category = "Chest",
        notes = "Synthetic bench cue",
        defaultRestSeconds = 120,
        weightIncrement = 5.0,
        weightUnit = WeightUnit.LB,
      ),
      FitNotesExerciseMetadata(
        name = "Synthetic Cable Row",
        category = "Back",
        defaultRestSeconds = 90,
        weightIncrement = 10.0,
        weightUnit = WeightUnit.LB,
      ),
    ),
    bodyweightRows = listOf(
      FitNotesBodyweightRow(
        localDate = baseDate,
        timestampUtc = startUtc - 3_600_000L,
        rawValue = 175.4,
        unit = WeightUnit.LB,
        comment = "Synthetic morning weigh-in",
      ),
      FitNotesBodyweightRow(
        localDate = day2,
        timestampUtc = startUtc + 2 * 86_400_000L,
        rawValue = 174.8,
        unit = WeightUnit.LB,
      ),
    ),
    ignoredNonBodyweightRowCount = 2,
  )
}

internal fun buildSyntheticWorkoutCsv(baseDate: LocalDate): String = buildString {
  appendLine("Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time")
  appendLine("$baseDate,Synthetic Barbell Bench Press,Chest,95,lb,10,,,")
  appendLine("$baseDate,Synthetic Barbell Bench Press,Chest,155,lb,8,,,")
  appendLine("$baseDate,Synthetic Cable Row,Back,120,lb,10,,,")
  appendLine("${baseDate.plusDays(2)},Synthetic Tempo Run,Cardio,,,,3.0,mi,00:25:00")
}

internal fun buildSyntheticBodyTrackerCsv(baseDate: LocalDate): String = buildString {
  appendLine("Date,Time,Measurement,Value,Unit,Comment")
  appendLine("$baseDate,07:30,Bodyweight,175.4,lb,Synthetic morning weigh-in")
  appendLine("$baseDate,07:31,Waist,32.0,in,Non-bodyweight ignored measurement")
  appendLine("${baseDate.plusDays(2)},07:35,Bodyweight,174.8,lb,")
  appendLine("${baseDate.plusDays(2)},07:36,Bicep,15.0,in,Non-bodyweight ignored measurement")
}
