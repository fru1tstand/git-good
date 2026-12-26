package me.fru1t.gitgood.tools.sim

import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal data class ExportSnapshotResult(
  val snapshotFile: File,
  val dayWorkoutFile: File,
  val snapshot: FullDataSnapshot,
  val dayWorkout: DayWorkoutQueue,
)

internal data class ExportDayResult(
  val dayWorkoutFile: File,
  val dayWorkout: DayWorkoutQueue,
)

/**
 * Exports a `FullDataSnapshot` JSON (`snapshot.json`) byte-compatible with
 * `:infra:portability`'s `DataFilePortabilityGatewayImpl` plus the paired Day-T
 * `day_workout.json` queue for `debug-time-machine`.
 */
internal object SimSnapshotExporter {

  /** Exact JSON settings matching `infra/portability/.../DataFilePortabilityGatewayImpl.kt`. */
  val portabilityJson: Json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    allowStructuredMapKeys = true
  }

  private val prettyJson: Json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    prettyPrint = true
  }

  suspend fun export(
    harness: SimHarness,
    seedResult: SimCatalogSeedResult,
    bundle: FitNotesParsedBundle,
    targetDate: LocalDate,
    outDir: File,
  ): ExportSnapshotResult {
    outDir.mkdirs()
    val snapshot = buildFullDataSnapshot(harness, targetDate)
    val allExercises = harness.exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val dayWorkout = buildDayWorkoutQueue(allExercises, seedResult.exerciseIdByFitNotesName, bundle, targetDate)
    val snapshotFile = File(outDir, "snapshot.json")
    snapshotFile.writeText(portabilityJson.encodeToString(FullDataSnapshot.serializer(), snapshot), Charsets.UTF_8)
    val dayWorkoutFile = File(outDir, "day_workout.json")
    dayWorkoutFile.writeText(prettyJson.encodeToString(DayWorkoutQueue.serializer(), dayWorkout), Charsets.UTF_8)
    return ExportSnapshotResult(snapshotFile, dayWorkoutFile, snapshot, dayWorkout)
  }

  /** Fast single-day extractor for `export-day` (skips full T-1 simulation replay). */
  fun exportDay(
    bundle: FitNotesParsedBundle,
    targetDate: LocalDate,
    outDir: File,
    catalogPath: String? = null,
  ): ExportDayResult {
    outDir.mkdirs()
    val allExercises = SimCatalogLoader.loadSeedRecords(catalogPath, createdAtUtc = 0L).asExerciseIndex()
    val dayRows = bundle.workoutRows.filter { it.localDate == targetDate }
    val exerciseIdByName = resolveDayExerciseMapping(dayRows, allExercises)
    val dayWorkout = buildDayWorkoutQueue(allExercises, exerciseIdByName, bundle, targetDate)
    val dayWorkoutFile = File(outDir, "day_workout.json")
    dayWorkoutFile.writeText(prettyJson.encodeToString(DayWorkoutQueue.serializer(), dayWorkout), Charsets.UTF_8)
    return ExportDayResult(dayWorkoutFile, dayWorkout)
  }

  private fun resolveDayExerciseMapping(
    dayRows: List<FitNotesWorkoutRow>,
    allExercises: Map<String, ExerciseWithActiveVersion>,
  ): Map<String, String> {
    fun norm(raw: String): String = raw.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")
    val byCanonical = allExercises.values.associateBy { norm(it.exercise.canonicalName) }
    val result = LinkedHashMap<String, String>()
    for (rawName in dayRows.map { it.exerciseName.trim() }.filter { it.isNotEmpty() }.distinct()) {
      val n = norm(rawName)
      val matched = byCanonical[n] ?: allExercises.values.firstOrNull { entry ->
        entry.exercise.synonyms.any { norm(it) == n }
      }
      result[rawName] = matched?.exercise?.uuid ?: "sim_custom_${SimCatalogLoader.slugify(rawName)}"
    }
    return result
  }

  suspend fun buildFullDataSnapshot(
    harness: SimHarness,
    targetDate: LocalDate,
  ): FullDataSnapshot {
    val exportedAtUtc = harness.clock.nowUtcMillis()
    val allExercises = harness.exerciseStore.getAllExercises()
    val families = harness.exerciseStore.observeFamilies().first()
    val versions = allExercises.flatMap { entry ->
      harness.exerciseStore.getExerciseWithVersions(entry.exercise.uuid)?.versions
        ?: listOf(entry.activeVersion)
    }.distinctBy { it.id }
    val stationPresets = harness.exerciseStore.observeStationPresets().first()
    val allCommits = harness.commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val allSegments = allCommits.flatMap { it.segments }
    val allSections = allSegments.flatMap { it.sections }
    val allCommitExercises = allSections.flatMap { it.exercises }
    val allCommitSets = allCommitExercises.flatMap { it.sets }
    val validCommitSetIds = allCommitSets.mapTo(HashSet()) { it.id }
    val telemetry = harness.commitStore.telemetryRecords.map { t ->
      if (t.commitSetId != null && t.commitSetId !in validCommitSetIds) t.copy(commitSetId = null) else t
    }
    val ledgerEntries = SimMetricsCollector.loadAllLedgerEntries(harness.ledgerStore)
    val achievements = harness.ledgerStore.observeAchievements().first()
    val rewinds = harness.ledgerStore.observeArchivedRewinds().first()
      .mapNotNull { harness.ledgerStore.observeRewind(it.seasonId).first() }
    val bwRecords = harness.bodyweightStore.getRecordsInWindow(
      fromDate = LocalDate.of(1970, 1, 1),
      toDate = targetDate,
    )
    val recoveryWindows = harness.recoveryStore.observeAllWindows().first()
    val calib = harness.calibrationStore.getAllCalibrationState()
    val dailySnapshots = harness.derivedCacheStore.observeDailySnapshots(
      fromDate = LocalDate.of(1970, 1, 1),
      toDate = targetDate,
    ).first()
    val insights = harness.derivedCacheStore.observeInsights().first()
    val charts = harness.analyticsChartStore.observeAllCharts().first()
    val prefs = harness.preferencesStore.getPreferences()

    return FullDataSnapshot(
      schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      exportedAtUtc = exportedAtUtc,
      appVersion = "1.0.0",
      exerciseFamilies = families,
      exercises = allExercises.map { it.exercise },
      exerciseVersions = versions,
      softConsolidationDismissals = emptyList(),
      stationPresets = stationPresets,
      branches = emptyList(),
      workoutTemplates = emptyList(),
      branchTemplateLinks = emptyList(),
      templateItems = emptyList(),
      branchCycles = emptyList(),
      cycleTemplateStates = emptyList(),
      drafts = emptyList(),
      draftSections = emptyList(),
      draftExercises = emptyList(),
      draftSets = emptyList(),
      draftMuscleSlots = emptyList(),
      commits = allCommits.map { it.commit },
      commitSegments = allSegments.map { it.segment },
      commitSections = allSections.map { it.section },
      commitExercises = allCommitExercises.map { it.exercise },
      commitSets = allCommitSets,
      predictionTelemetry = telemetry,
      ledgerEntries = ledgerEntries,
      achievementProgress = achievements,
      quarterlyRewindSnapshots = rewinds,
      bodyweightRecords = bwRecords,
      recoveryWindows = recoveryWindows,
      exerciseCalibrations = calib.exerciseCalibrations,
      exerciseMuscleScales = calib.muscleScales,
      muscleStrengthIndices = calib.muscleStrengthIndices,
      templateMuscleBaselines = emptyList(),
      derivedDailySnapshots = dailySnapshots,
      customChartConfigs = charts,
      cachedInsights = insights,
      userPreferences = prefs,
    )
  }

  private fun buildDayWorkoutQueue(
    allExercises: Map<String, ExerciseWithActiveVersion>,
    exerciseIdByFitNotesName: Map<String, String>,
    bundle: FitNotesParsedBundle,
    targetDate: LocalDate,
  ): DayWorkoutQueue {
    val dayRows = bundle.workoutRows.filter { it.localDate == targetDate }
    val warmupKeys = SimReplayRunner.inferWarmupRowKeys(dayRows)
    val dayIndexed = dayRows.withIndex()
      .sortedBy { it.value.orderInWorkout }

    val dayTime = bundle.workoutTimes.firstOrNull { it.localDate == targetDate }
    val workoutNote = bundle.workoutComments
      .filter { it.localDate == targetDate }
      .map { it.comment.trim() }
      .filter { it.isNotEmpty() }
      .joinToString("\n")
      .takeIf { it.isNotEmpty() }
    val dayBwKg = bundle.bodyweightRows
      .filter { it.localDate == targetDate }
      .lastOrNull()
      ?.let { SiConversions.weightToKg(it.rawValue, it.unit) }

    val groupedByEx = LinkedHashMap<String, MutableList<IndexedValue<me.fru1t.gitgood.core.contracts.history.FitNotesWorkoutRow>>>()
    for (item in dayIndexed) {
      groupedByEx.getOrPut(item.value.exerciseName.trim()) { mutableListOf() }.add(item)
    }

    val exercises = mutableListOf<DayWorkoutExercise>()
    val flatSets = mutableListOf<DayWorkoutSet>()
    var globalSetIndex = 0

    groupedByEx.entries.forEachIndexed { exOrder, (rawName, items) ->
      val exId = exerciseIdByFitNotesName[rawName]
        ?: "sim_custom_${SimCatalogLoader.slugify(rawName)}"
      val catalogEntry = allExercises[exId]
      val canonicalName = catalogEntry?.exercise?.canonicalName ?: rawName
      val groupId = items.firstNotNullOfOrNull { it.value.workoutGroupId }
      val exSets = items.mapIndexed { setInEx, item ->
        val row = item.value
        val weightKg = row.rawWeight?.let { SiConversions.weightToKg(it, row.weightUnit ?: WeightUnit.KG) }
        val distanceM = row.distance?.let { SiConversions.distanceToMeters(it, row.distanceUnit ?: DistanceUnit.KM) }
        val key = SimReplayRunner.warmupRowKey(item.index, row)
        val built = DayWorkoutSet(
          setIndex = globalSetIndex++,
          exerciseId = exId,
          exerciseName = canonicalName,
          exerciseOrder = exOrder,
          setInExercise = setInEx,
          weightKg = weightKg,
          rawWeight = row.rawWeight,
          weightUnit = row.weightUnit?.name,
          reps = row.reps,
          distanceMeters = distanceM,
          durationSeconds = row.durationSeconds,
          isWarmup = key in warmupKeys,
          isFailure = false,
          supersetGroupId = row.workoutGroupId,
          note = row.comment,
        )
        flatSets += built
        built
      }
      exercises += DayWorkoutExercise(
        order = exOrder,
        exerciseId = exId,
        exerciseName = canonicalName,
        supersetGroupId = groupId,
        restSeconds = catalogEntry?.exercise?.defaultRestSeconds,
        sets = exSets,
      )
    }

    return DayWorkoutQueue(
      schemaVersion = 1,
      date = targetDate.toString(),
      sourceFormat = bundle.sourceFormat.name,
      workoutNote = workoutNote,
      elapsedDurationMs = dayTime?.elapsedDurationMs,
      startedAtUtc = dayTime?.startedAtUtc ?: targetDate.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
      bodyweightKg = dayBwKg,
      exercises = exercises,
      sets = flatSets,
    )
  }
}
