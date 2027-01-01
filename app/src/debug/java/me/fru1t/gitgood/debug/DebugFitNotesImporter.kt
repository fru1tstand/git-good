package me.fru1t.gitgood.debug

import android.content.Context
import android.net.Uri
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.ImportPlan
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.history.ImportSummaryCard
import me.fru1t.gitgood.core.contracts.history.MatchConfidence

/** Imports the most recent `X` FitNotes workout dates through production [ImportFitNotesUseCase]. */
internal class DebugFitNotesImporter(
  private val context: Context,
  private val importFitNotes: ImportFitNotesUseCase,
  private val commitStore: CommitStore,
  private val deleteCommit: DeleteCommitUseCase,
  private val clock: ClockProvider,
) {

  suspend fun importRecent(
    filePath: String,
    workoutCount: Int,
    overwriteDates: Boolean,
    requestId: String?,
    route: String?,
  ): DebugActionStatusReceipt {
    if (workoutCount < 1) {
      return errorReceipt(requestId, route, "Invalid workoutCount '$workoutCount' (expected >= 1).")
    }
    val resolvedFile = resolveDebugExternalFile(context, filePath)
    if (!resolvedFile.isFile) {
      return errorReceipt(requestId, route, "FitNotes backup not found: $filePath")
    }

    val inspectRes = importFitNotes.inspect(FitNotesSource.SqliteBackup(Uri.fromFile(resolvedFile).toString()))
    if (inspectRes is AppResult.Err) {
      return errorReceipt(requestId, route, "FitNotes inspect failed: ${formatDebugAppError(inspectRes.error)}")
    }
    val preview = (inspectRes as AppResult.Ok).value

    val selectedDates = preview.parsedBundle.workoutRows
      .asSequence().map { it.localDate }.distinct().sortedDescending()
      .take(workoutCount.coerceIn(1, 365)).toSet()
    if (selectedDates.isEmpty()) return errorReceipt(requestId, route, "No workout dates found in FitNotes backup.")

    val windowStartDate = selectedDates.min()
    val windowEndDate = selectedDates.max()
    val indexedSelected = preview.parsedBundle.workoutRows
      .withIndex()
      .filter { it.value.localDate in selectedDates }

    val slicedBundle = preview.parsedBundle.copy(
      workoutRows = indexedSelected.map { it.value },
      workoutTimes = preview.parsedBundle.workoutTimes.filter { it.localDate in selectedDates },
      workoutComments = preview.parsedBundle.workoutComments.filter { it.localDate in selectedDates },
      supersetGroups = preview.parsedBundle.supersetGroups.filter { it.localDate in selectedDates },
      bodyweightRows = preview.parsedBundle.bodyweightRows.filter { !it.localDate.isAfter(windowEndDate) },
    )

    val candidateByName = preview.exerciseCandidates.associateBy { it.importedName.trim() }
    val slicedNames = slicedBundle.workoutRows.mapTo(LinkedHashSet()) { it.exerciseName.trim() }
    val exerciseMappings = buildMap<String, ImportExerciseMapping> {
      for (name in slicedNames) {
        val cand = candidateByName[name]
        val matchedId = cand?.matchedExerciseId
        if (matchedId != null && cand.confidence != MatchConfidence.UNMATCHED) {
          put(name, ImportExerciseMapping.MapToExisting(matchedId, cand.suggestedInvertWeightSign))
        } else {
          put(name, ImportExerciseMapping.Skip)
        }
      }
    }

    val droppedByName = LinkedHashMap<String, MutableList<FitNotesWorkoutRow>>()
    for (row in slicedBundle.workoutRows) {
      val name = row.exerciseName.trim()
      if (exerciseMappings[name] !is ImportExerciseMapping.MapToExisting) {
        droppedByName.getOrPut(name) { mutableListOf() }.add(row)
      }
    }
    val droppedItems = droppedByName.entries
      .map { (name, rows) ->
        val dates = rows.map { it.localDate }.distinct().sorted().map { it.toString() }
        val category = candidateByName[name]?.importedCategory?.takeIf { it.isNotBlank() }
          ?: rows.firstNotNullOfOrNull { it.category?.takeIf(String::isNotBlank) }
        DebugDroppedExerciseItem(
          name = name,
          category = category,
          setCount = rows.size,
          workoutCount = dates.size,
          dates = dates,
          reason = "unmatched",
        )
      }
      .sortedWith(compareByDescending<DebugDroppedExerciseItem> { it.setCount }.thenBy { it.name })

    val matchedDates = slicedBundle.workoutRows
      .filter { exerciseMappings[it.exerciseName.trim()] is ImportExerciseMapping.MapToExisting }
      .mapTo(LinkedHashSet()) { it.localDate }
    if (matchedDates.isEmpty()) {
      return errorReceipt(
        requestId = requestId,
        route = route,
        message = "No catalog exercises matched across the last ${selectedDates.size} workout(s). Dropped ${droppedItems.size} exercise(s).",
        windowStartDate = windowStartDate,
        windowEndDate = windowEndDate,
        droppedItems = droppedItems,
      )
    }

    val overwrittenDates = mutableListOf<String>()
    if (overwriteDates) {
      for (date in matchedDates.sorted()) {
        val existingCommits = commitStore.getCommitsByDate(date)
        if (existingCommits.isNotEmpty()) {
          for (existing in existingCommits) {
            val delRes = deleteCommit.deleteHard(existing.commit.id)
            if (delRes is AppResult.Err) {
              return errorReceipt(
                requestId = requestId,
                route = route,
                message = "Failed overwriting existing commit on $date: ${formatDebugAppError(delRes.error)}",
                windowStartDate = windowStartDate,
                windowEndDate = windowEndDate,
                droppedItems = droppedItems,
              )
            }
          }
          overwrittenDates += date.toString()
        }
      }
    }

    val origWarmupKeys = preview.warmupCandidates
      .filter { it.inferredWarmup }
      .mapTo(HashSet()) { it.rowKey }
    val remappedWarmupKeys = indexedSelected.mapIndexedNotNull { newIdx, (origIdx, row) ->
      val trimmedName = row.exerciseName.trim()
      val origKey = "${row.localDate}_${trimmedName}_$origIdx"
      if (origKey in origWarmupKeys) "${row.localDate}_${trimmedName}_$newIdx" else null
    }.toSet()

    var summaryCard: ImportSummaryCard? = null
    val plan = ImportPlan(slicedBundle, exerciseMappings, remappedWarmupKeys, skipDuplicates = !overwriteDates)
    importFitNotes.runAtomicImport(plan).collect { progress ->
      if (progress.stage == ImportStage.COMPLETED) summaryCard = progress.summaryCard
    }
    val card = summaryCard ?: return errorReceipt(
      requestId = requestId,
      route = route,
      message = "FitNotes import completed without a summary receipt.",
      windowStartDate = windowStartDate,
      windowEndDate = windowEndDate,
      droppedItems = droppedItems,
    )

    val droppedNames = droppedItems.map { it.name }
    val droppedSetCount = droppedItems.sumOf { it.setCount }
    val overwriteNote = if (overwrittenDates.isNotEmpty()) " Overwrote ${overwrittenDates.size} date(s)." else ""
    val dropNote = if (droppedNames.isNotEmpty()) " Dropped ${droppedNames.size} unmatched." else ""
    return DebugActionStatusReceipt(
      requestId = requestId,
      action = "import_fitnotes",
      status = "ok",
      message = "Imported ${card.importedCommitsCount} workout(s) (${card.importedSetsCount} sets, $windowStartDate..$windowEndDate).$overwriteNote$dropNote",
      importedWorkoutCount = card.importedCommitsCount,
      importedSetCount = card.importedSetsCount,
      overwrittenDates = overwrittenDates,
      windowStartDate = windowStartDate.toString(),
      windowEndDate = windowEndDate.toString(),
      droppedExercises = droppedNames,
      droppedSetCount = droppedSetCount,
      droppedItems = droppedItems,
      route = route,
      clockDate = clock.currentLocalDate().toString(),
      writtenAtUtcMs = clock.nowUtcMillis(),
    )
  }

  private fun errorReceipt(
    requestId: String?,
    route: String?,
    message: String,
    windowStartDate: LocalDate? = null,
    windowEndDate: LocalDate? = null,
    droppedItems: List<DebugDroppedExerciseItem> = emptyList(),
  ): DebugActionStatusReceipt = DebugActionStatusReceipt(
    requestId = requestId,
    action = "import_fitnotes",
    status = "error",
    message = message,
    windowStartDate = windowStartDate?.toString(),
    windowEndDate = windowEndDate?.toString(),
    droppedExercises = droppedItems.map { it.name },
    droppedSetCount = droppedItems.sumOf { it.setCount },
    droppedItems = droppedItems,
    route = route,
    clockDate = clock.currentLocalDate().toString(),
    writtenAtUtcMs = clock.nowUtcMillis(),
  )
}
