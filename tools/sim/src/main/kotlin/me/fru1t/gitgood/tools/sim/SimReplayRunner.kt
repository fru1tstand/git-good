package me.fru1t.gitgood.tools.sim

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import me.fru1t.gitgood.core.contracts.history.FitNotesBodyweightRow
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal data class SimReplayExecution(
  val harness: SimHarness,
  val seedResult: SimCatalogSeedResult,
  val summary: SimReplaySummary,
  val traceReport: DayTraceReport?,
)

/**
 * Replays a parsed [FitNotesParsedBundle] chronologically day-by-day through the real
 * `:core:domain` UseCases (`RunLazyCatchUp`, `LogBodyweight`, `StartDraft`, `MutateDraft`,
 * `CompleteSet`, `FinishWorkout`, `FinalizeSegment`).
 */
internal class SimReplayRunner(
  private val catalogPath: String? = null,
) {
  suspend fun run(
    bundle: FitNotesParsedBundle,
    stopBeforeDate: LocalDate? = null,
    traceDate: LocalDate? = null,
    verbose: Boolean = false,
  ): SimReplayExecution {
    val allDates = buildSet {
      bundle.workoutRows.forEach { add(it.localDate) }
      bundle.bodyweightRows.forEach { add(it.localDate) }
    }.filter { stopBeforeDate == null || it.isBefore(stopBeforeDate) }.sorted()

    val baseUtc = allDates.firstOrNull()
      ?.atTime(12, 0)?.toInstant(ZoneOffset.UTC)?.toEpochMilli()
      ?: 0L
    val loadedSeed = SimCatalogLoader.loadSeedRecords(catalogPath, createdAtUtc = baseUtc)
    val harness = SimHarness(loadedSeed)
    val seedResult = SimCatalogLoader.mapAndCreateCustomExercises(
      exerciseStore = harness.exerciseStore,
      loadedSeed = loadedSeed,
      bundle = bundle,
      createdAtUtc = baseUtc,
    )

    val warmupRowKeys = inferWarmupRowKeys(bundle.workoutRows)
    val workoutsByDate = bundle.workoutRows
      .filter { stopBeforeDate == null || it.localDate.isBefore(stopBeforeDate) }
      .withIndex()
      .groupBy { it.value.localDate }
    val bwByDate = bundle.bodyweightRows
      .filter { stopBeforeDate == null || it.localDate.isBefore(stopBeforeDate) }
      .groupBy { it.localDate }
    val timesByDate = bundle.workoutTimes.groupBy { it.localDate }
    val commentsByDate = bundle.workoutComments.groupBy { it.localDate }

    val dailyTelemetry = mutableListOf<DailyReplayTelemetry>()
    var capturedTrace: DayTraceReport? = null
    var lastDate = allDates.firstOrNull() ?: LocalDate.of(2026, 1, 1)

    for ((idx, date) in allDates.withIndex()) {
      if (verbose && allDates.size > 100 && (idx == 0 || (idx + 1) % 50 == 0 || idx == allDates.lastIndex)) {
        println("  Replaying day ${idx + 1}/${allDates.size}: $date")
      }
      lastDate = date
      harness.clock.setDateTime(date, hour = 7, minute = 30, newZoneId = "UTC")
      harness.runLazyCatchUpUseCase.runIfNeeded().requireOk("RunLazyCatchUp($date)")

      val dayBwRows = bwByDate[date].orEmpty()
      val dayBwKg = logBodyweightRows(harness, date, dayBwRows)

      val indexedRows = workoutsByDate[date].orEmpty().sortedBy { it.value.orderInWorkout }
      if (indexedRows.isEmpty()) {
        dailyTelemetry += DailyReplayTelemetry(
          date = date.toString(),
          setsLogged = 0,
          workingSets = 0,
          warmupSets = 0,
          prCount = 0,
          autoFailureCount = 0,
          totalXpDelta = dayBwRows.size.coerceAtMost(1) * 20,
          bucketAXp = 0,
          bucketBXp = dayBwRows.size.coerceAtMost(1) * 20,
          elapsedMs = 0L,
          bodyweightLogged = dayBwRows.isNotEmpty(),
          capacityHighMuscles = emptyList(),
        )
        continue
      }

      val dayTime = timesByDate[date]?.firstOrNull()
      val startHour = dayTime?.let { Instant.ofEpochMilli(it.startedAtUtc).atOffset(ZoneOffset.UTC).hour } ?: 12
      val startMin = dayTime?.let { Instant.ofEpochMilli(it.startedAtUtc).atOffset(ZoneOffset.UTC).minute } ?: 0
      harness.clock.setDateTime(date, hour = startHour, minute = startMin, newZoneId = "UTC")

      val targetElapsedMs = dayTime?.elapsedDurationMs ?: (indexedRows.size * 120_000L)
      val perSetMs = (targetElapsedMs / indexedRows.size.coerceAtLeast(1)).coerceAtLeast(1_000L)
      val workoutNote = commentsByDate[date].orEmpty()
        .map { it.comment.trim() }.filter { it.isNotEmpty() }.joinToString("\n").takeIf { it.isNotEmpty() }

      val (daySummary, dayTrace) = SimWorkoutDayReplayer.replayWorkoutDay(
        harness = harness,
        date = date,
        indexedRows = indexedRows,
        warmupRowKeys = warmupRowKeys,
        exerciseIdMap = seedResult.exerciseIdByFitNotesName,
        workoutNote = workoutNote,
        dayBwKg = dayBwKg,
        bodyweightLogged = dayBwRows.isNotEmpty(),
        perSetMs = perSetMs,
        targetElapsedMs = targetElapsedMs,
        captureTrace = (traceDate == date),
      )
      dailyTelemetry += daySummary
      if (dayTrace != null) capturedTrace = dayTrace
    }

    val allExercises = harness.exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val allCommits = harness.commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val earliest = allDates.firstOrNull() ?: lastDate
    val snapshots = SimMetricsCollector.loadDailySnapshots(harness, earliest, lastDate)

    val summary = SimMetricsCollector.buildSummary(
      sourceFormat = bundle.sourceFormat.name,
      ignoredNonBodyweightRows = bundle.ignoredNonBodyweightRowCount,
      seedResult = seedResult,
      asOfDate = lastDate,
      allExercises = allExercises,
      commits = allCommits,
      telemetry = harness.commitStore.telemetryRecords,
      calibSnapshot = harness.calibrationStore.getAllCalibrationState(),
      ledgerStore = harness.ledgerStore,
      dailySnapshots = snapshots,
      bodyweightEntriesCount = bundle.bodyweightRows.count { stopBeforeDate == null || it.localDate.isBefore(stopBeforeDate) },
      dailyTelemetry = dailyTelemetry,
      xpLedgerEngine = harness.xpLedgerEngine,
    )
    return SimReplayExecution(harness, seedResult, summary, capturedTrace)
  }

  private suspend fun logBodyweightRows(
    harness: SimHarness,
    date: LocalDate,
    rows: List<FitNotesBodyweightRow>,
  ): Double? {
    var latestKg: Double? = null
    for (bw in rows) {
      if (bw.rawValue <= 0.0) continue
      harness.logBodyweightUseCase.save(
        recordId = null,
        rawValue = bw.rawValue,
        unit = bw.unit,
        localDate = date,
      ).requireOk("LogBodyweight($date)")
      latestKg = SiConversions.weightToKg(bw.rawValue, bw.unit)
    }
    return latestKg
  }

  internal companion object {
    private const val WARMUP_TOP_WEIGHT_THRESHOLD = 0.65

    fun warmupRowKey(index: Int, row: FitNotesWorkoutRow): String =
      "${row.localDate}_${row.exerciseName.trim()}_$index"

    fun inferWarmupRowKeys(rows: List<FitNotesWorkoutRow>): Set<String> {
      val grouped = rows.withIndex().groupBy { it.value.localDate to it.value.exerciseName.trim().lowercase() }
      val result = LinkedHashSet<String>()
      for ((_, group) in grouped) {
        val ordered = group.sortedBy { it.value.orderInWorkout }
        val topKg = ordered.mapNotNull { item ->
          item.value.rawWeight?.let { SiConversions.weightToKg(it, item.value.weightUnit ?: WeightUnit.KG) }
        }.maxOrNull() ?: 0.0
        if (topKg <= 0.0) continue
        val threshold = topKg * WARMUP_TOP_WEIGHT_THRESHOLD
        for (item in ordered) {
          val w = item.value.rawWeight ?: break
          val wKg = SiConversions.weightToKg(w, item.value.weightUnit ?: WeightUnit.KG)
          if (wKg < threshold) {
            result += warmupRowKey(item.index, item.value)
          } else {
            break
          }
        }
      }
      return result
    }
  }
}
