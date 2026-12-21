package me.fru1t.gitgood.tools.sim

import java.time.LocalDate
import java.time.ZoneOffset
import me.fru1t.gitgood.core.contracts.character.AchievementEvalContext
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSetInput
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaState
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/**
 * Config-parameterized A/B diff runner driving the real `:engine:capacity`, `:engine:calibration`,
 * `:engine:xp`, and `:engine:prediction` implementations with arbitrary [XpEconomyConfig] overrides.
 *
 * Because `:core:domain` UseCase implementations currently bind `XpEconomyConfig.Default`, both
 * baseline and modified runs execute through this identical engine-direct pipeline so A/B deltas
 * isolate the overridden config constants cleanly.
 */
internal class SimConfigDiffRunner(
  private val catalogPath: String? = null,
) {
  suspend fun runDiff(
    bundle: FitNotesParsedBundle,
    overrideConfig: XpEconomyConfig,
    overriddenKeys: List<String>,
    configOverridePath: String,
  ): SimDiffReport {
    val baseline = runWithConfig(bundle, XpEconomyConfig.Default)
    val modified = runWithConfig(bundle, overrideConfig)
    val deltaMae = if (baseline.overallAnchorMaeKg != null && modified.overallAnchorMaeKg != null) {
      modified.overallAnchorMaeKg - baseline.overallAnchorMaeKg
    } else {
      null
    }
    return SimDiffReport(
      configOverridePath = configOverridePath,
      overriddenKeys = overriddenKeys,
      baseline = baseline,
      modified = modified,
      deltaTotalXp = modified.totalXp - baseline.totalXp,
      deltaBucketAXp = modified.bucketAXp - baseline.bucketAXp,
      deltaBucketBXp = modified.bucketBXp - baseline.bucketBXp,
      deltaEffortSharePct = modified.effortXpSharePct - baseline.effortXpSharePct,
      deltaLifetimeLevel = modified.finalLifetimeAthleteLevel - baseline.finalLifetimeAthleteLevel,
      deltaCurrentSeasonLevel = modified.finalCurrentSeasonAthleteLevel - baseline.finalCurrentSeasonAthleteLevel,
      deltaAnchorMaeKg = deltaMae,
      deltaNeglectedCount = modified.neglectedMuscleCount - baseline.neglectedMuscleCount,
      note = "Engine-direct A/B replay using identical pipelines for baseline (Default) and override. " +
        "PredictionEngineImpl constructor is internal in :engine:prediction, so prediction anchor errors reflect Default prediction math while stimulus, capacity, calibration, XP, and level curves use override values.",
    )
  }

  suspend fun runWithConfig(
    bundle: FitNotesParsedBundle,
    config: XpEconomyConfig,
  ): SimReplaySummary {
    val allDates = buildSet {
      bundle.workoutRows.forEach { add(it.localDate) }
      bundle.bodyweightRows.forEach { add(it.localDate) }
    }.sorted()
    val baseUtc = allDates.firstOrNull()?.atTime(12, 0)?.toInstant(ZoneOffset.UTC)?.toEpochMilli() ?: 0L
    val loadedSeed = SimCatalogLoader.loadSeedRecords(catalogPath, createdAtUtc = baseUtc)
    val harness = SimHarness(loadedSeed)
    val seedResult = SimCatalogLoader.mapAndCreateCustomExercises(harness.exerciseStore, loadedSeed, bundle, baseUtc)
    val exercisesById = harness.exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val versionsById = exercisesById.values.associate { it.activeVersion.id to it.activeVersion }

    val warmupKeys = SimReplayRunner.inferWarmupRowKeys(bundle.workoutRows)
    val workoutsByDate = bundle.workoutRows.withIndex().groupBy { it.value.localDate }
    val bwByDate = bundle.bodyweightRows.groupBy { it.localDate }
    val timesByDate = bundle.workoutTimes.groupBy { it.localDate }

    var calib = CalibrationSnapshot()
    var ewma = DailyEwmaState()
    var streak = StreakState()
    var lastDay: LocalDate? = null
    val commits = mutableListOf<CommitAggregate>()
    val bwRecords = mutableListOf<BodyweightRecord>()
    val allSnaps = mutableListOf<DerivedDailySnapshot>()
    val dailyTelemetry = mutableListOf<DailyReplayTelemetry>()
    val qualifyingDates = LinkedHashSet<LocalDate>()
    var priorAch = emptyList<me.fru1t.gitgood.core.model.AchievementProgress>()
    var totalPrs = 0

    for (date in allDates) {
      val dayStartUtc = date.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
      if (lastDay != null && date.isAfter(lastDay.plusDays(1))) {
        var gap = lastDay.plusDays(1)
        while (gap.isBefore(date)) {
          val roll = harness.capacityEngine.rollDailyEwmas(gap, gap, emptyMap(), emptyList(), ewma, config)
          ewma = roll.finalState
          allSnaps += roll.snapshots
          streak = harness.xpLedgerEngine.rollDailyStreak(gap, false, emptyList(), streak, config).updatedState
          gap = gap.plusDays(1)
        }
      }

      val dayBwRows = bwByDate[date].orEmpty().filter { it.rawValue > 0.0 }
      if (dayBwRows.isNotEmpty()) {
        dayBwRows.forEachIndexed { i, bw ->
          bwRecords += BodyweightRecord(
            id = "bw_${date}_$i",
            timestampUtc = bw.timestampUtc ?: dayStartUtc,
            createdAtUtc = bw.timestampUtc ?: dayStartUtc,
            utcOffsetMinutes = 0,
            ianaZoneId = "UTC",
            localDate = date,
            rawValue = bw.rawValue,
            unit = bw.unit,
          )
        }
        harness.ledgerStore.appendEntries(
          listOf(
            LedgerEntry(
              id = "xp_bw_$date",
              localDate = date,
              createdAtUtc = dayStartUtc,
              seasonId = SeasonId.fromLocalDate(date),
              countsTowardSeasonal = true,
              sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
              bucket = XpBucket.B,
              xpDelta = config.bodyweightCheckinXp,
              muscleId = null,
              description = "Bodyweight check-in",
            ),
          ),
        )
      }

      val indexedRows = workoutsByDate[date].orEmpty().sortedBy { it.value.orderInWorkout }
      if (indexedRows.isEmpty()) {
        val roll = harness.capacityEngine.rollDailyEwmas(date, date, emptyMap(), emptyList(), ewma, config)
        ewma = roll.finalState
        allSnaps += roll.snapshots
        streak = harness.xpLedgerEngine.rollDailyStreak(date, false, emptyList(), streak, config).updatedState
        lastDay = date
        dailyTelemetry += DailyReplayTelemetry(
          date = date.toString(),
          setsLogged = 0,
          workingSets = 0,
          warmupSets = 0,
          prCount = 0,
          autoFailureCount = 0,
          totalXpDelta = if (dayBwRows.isNotEmpty()) config.bodyweightCheckinXp else 0,
          bucketAXp = 0,
          bucketBXp = if (dayBwRows.isNotEmpty()) config.bodyweightCheckinXp else 0,
          elapsedMs = 0L,
          bodyweightLogged = dayBwRows.isNotEmpty(),
          capacityHighMuscles = emptyList(),
        )
        continue
      }

      val bwEffKg = BodyweightEff.compute(date, bwRecords)?.bwEffKg
      val dayTime = timesByDate[date]?.firstOrNull()
      val elapsedMs = dayTime?.elapsedDurationMs ?: (indexedRows.size * 120_000L)
      val finishedUtc = dayTime?.endedAtUtc ?: (dayStartUtc + elapsedMs)
      val commitId = "sim_commit_$date"
      val segId = "${commitId}_seg_0"

      val sections = SimConfigDiffHelpers.buildSections(indexedRows, warmupKeys, seedResult, exercisesById, bwEffKg, segId, finishedUtc)
      val rawSeg = CommitSegmentAggregate(
        segment = CommitSegment(
          id = segId,
          commitId = commitId,
          segmentIndex = 0,
          originType = OriginType.IMPORT,
          effortSlider = 5,
          startedAtUtc = dayTime?.startedAtUtc ?: dayStartUtc,
          finishedAtUtc = finishedUtc,
          elapsedDurationMs = elapsedMs,
          templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
          finalizationStatus = FinalizationStatus.FINALIZED,
          lootboxOpened = true,
        ),
        sections = sections,
      )
      val rirs = LinkedHashMap<String, Double>()
      sections.flatMap { it.exercises }.forEach { exAgg ->
        rirs += harness.calibrationEngine.inferSetRirs(exAgg.sets, null, 5, config)
      }
      val stimSections = sections.map { sec ->
        sec.copy(
          exercises = sec.exercises.map { exAgg ->
            val version = versionsById[exAgg.exercise.exerciseVersionId] ?: return@map exAgg
            val updatedSets = exAgg.sets.map { set ->
              val stim = harness.capacityEngine.computeSetStimulus(set, version, calib, rirs[set.id] ?: config.fallbackRir, config)
              val pr = if (set.attributes.isEligibleForPr && SimConfigDiffHelpers.isSimpleEstimatedMaxPr(commits, exAgg.exercise.exerciseId, set, config)) {
                PrFlags(setOf(PrType.ESTIMATED_MAX))
              } else {
                PrFlags()
              }
              set.copy(setStimulus = stim, prFlags = pr)
            }
            exAgg.copy(sets = updatedSets)
          },
        )
      }
      val sessionInputs = stimSections.flatMap { it.exercises }.mapNotNull { exAgg ->
        val v = versionsById[exAgg.exercise.exerciseVersionId] ?: return@mapNotNull null
        SessionExerciseLoadInput(exAgg.exercise, v, exAgg.sets)
      }
      val loads = harness.capacityEngine.computeSessionLoads(rawSeg.segment, sessionInputs, calib, rirs, config)
      val frozen = FrozenLoads(
        muscleLoads = loads.muscleLoads.map { (m, l) -> FrozenMuscleLoad(m, l) },
        systemicLoad = loads.systemicLoad,
      )
      val calibInputs = stimSections.flatMap { it.exercises }.flatMap { exAgg ->
        val cat = exercisesById[exAgg.exercise.exerciseId] ?: return@flatMap emptyList()
        exAgg.sets.filter { it.attributes.isWorkingSet }.map { s ->
          CalibrationSetInput(s, cat.exercise, cat.activeVersion, null, rirs[s.id])
        }
      }
      calib = harness.calibrationEngine.updateCalibration(
        workingSets = calibInputs,
        sentiment = null,
        priorState = calib,
        refContenders13w = emptyList<ReferenceContender>(),
        nowUtcMillis = finishedUtc,
        config = config,
      ).updatedSnapshot

      val finalSeg = rawSeg.copy(segment = rawSeg.segment.copy(frozenLoads = frozen), sections = stimSections)
      val commitAgg = CommitAggregate(
        commit = Commit(commitId, date, dayStartUtc, finishedUtc, 0, "UTC", SeasonId.fromLocalDate(date)),
        segments = listOf(finalSeg),
      )
      commits += commitAgg

      val allSets = stimSections.flatMap { it.exercises }.flatMap { it.sets }
      val qualifying = StreakCalculator.isQualifyingStreakDay(allSets)
      if (qualifying) qualifyingDates += date
      val dayPrs = allSets.count { it.prFlags.hasAnyPr }
      totalPrs += dayPrs

      val activeRatio = MajorMuscleGroup.entries.count { (ewma.capacity42d[it] ?: 0.0) >= config.activeMuscleCapacityThreshold }.toDouble() /
        MajorMuscleGroup.entries.size
      val xpInput = DaySegmentXpInput(
        segment = finalSeg.segment,
        exercises = stimSections.flatMap { it.exercises }.map { it.exercise },
        setsByExerciseId = stimSections.flatMap { it.exercises }.associate { it.exercise.id to it.sets },
        versionsById = versionsById,
        muscleLoads = loads.muscleLoads,
        systemicLoad = loads.systemicLoad,
      )
      val xpRes = harness.xpLedgerEngine.computeDayAggregationDelta(
        localDate = date,
        seasonId = SeasonId.fromLocalDate(date),
        countsTowardSeasonal = true,
        dayFinalizedSegments = listOf(xpInput),
        priorDayLedger = emptyList(),
        streakState = streak,
        multipliers = MultiplierInputs(activeRatio, 0),
        nowUtcMillis = finishedUtc,
        config = config,
      )
      harness.ledgerStore.appendEntries(xpRes.newLedgerEntries)
      streak = xpRes.updatedStreakState

      val achRes = harness.xpLedgerEngine.evaluateAchievements(
        localDate = date,
        seasonId = SeasonId.fromLocalDate(date),
        countsTowardSeasonal = true,
        priorProgress = priorAch,
        context = AchievementEvalContext(commits.size, totalPrs, 0, totalBodyweightLogs = bwRecords.size, nowUtcMillis = finishedUtc),
        config = config,
      )
      priorAch = achRes.updatedProgress
      harness.ledgerStore.appendEntries(achRes.ledgerEntries)

      val loadInput = DailyLoadInput(date, loads.muscleLoads, loads.subRegionLoads, loads.systemicLoad, xpRes.totalDeltaXp, 1, loads.muscleLoads.keys)
      val roll = harness.capacityEngine.rollDailyEwmas(date, date, mapOf(date to loadInput), emptyList(), ewma, config)
      ewma = roll.finalState
      allSnaps += roll.snapshots
      lastDay = date

      dailyTelemetry += DailyReplayTelemetry(
        date = date.toString(),
        setsLogged = allSets.size,
        workingSets = allSets.count { it.attributes.isWorkingSet },
        warmupSets = allSets.count { it.attributes.warmup },
        prCount = dayPrs,
        autoFailureCount = 0,
        totalXpDelta = xpRes.totalDeltaXp + achRes.ledgerEntries.sumOf { it.xpDelta } + (if (dayBwRows.isNotEmpty()) config.bodyweightCheckinXp else 0),
        bucketAXp = xpRes.bucketADeltaXp,
        bucketBXp = xpRes.bucketBDeltaXp + achRes.ledgerEntries.sumOf { it.xpDelta } + (if (dayBwRows.isNotEmpty()) config.bodyweightCheckinXp else 0),
        elapsedMs = elapsedMs,
        bodyweightLogged = dayBwRows.isNotEmpty(),
        capacityHighMuscles = emptyList(),
      )
    }

    val finalDate = lastDay ?: LocalDate.of(2026, 1, 1)
    return SimMetricsCollector.buildSummary(
      sourceFormat = bundle.sourceFormat.name,
      ignoredNonBodyweightRows = bundle.ignoredNonBodyweightRowCount,
      seedResult = seedResult,
      asOfDate = finalDate,
      allExercises = exercisesById,
      commits = commits,
      telemetry = emptyList(),
      calibSnapshot = calib,
      ledgerStore = harness.ledgerStore,
      dailySnapshots = allSnaps,
      bodyweightEntriesCount = bwRecords.size,
      dailyTelemetry = dailyTelemetry,
      xpLedgerEngine = harness.xpLedgerEngine,
      config = config,
    )
  }
}
