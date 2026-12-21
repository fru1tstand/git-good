package me.fru1t.gitgood.tools.sim

import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore

/** Computes replay telemetry metrics from finalized in-memory stores. */
internal object SimMetricsCollector {

  suspend fun buildSummary(
    sourceFormat: String,
    ignoredNonBodyweightRows: Int,
    seedResult: SimCatalogSeedResult,
    asOfDate: LocalDate,
    allExercises: Map<String, ExerciseWithActiveVersion>,
    commits: List<CommitAggregate>,
    telemetry: List<PredictionTelemetry>,
    calibSnapshot: CalibrationSnapshot,
    ledgerStore: FakeLedgerStore,
    dailySnapshots: List<DerivedDailySnapshot>,
    bodyweightEntriesCount: Int,
    dailyTelemetry: List<DailyReplayTelemetry>,
    xpLedgerEngine: XpLedgerEngine,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): SimReplaySummary {
    val allEntries = loadAllLedgerEntries(ledgerStore)
    val allDates = dailyTelemetry.map { LocalDate.parse(it.date) }.sorted()
    val currentSeason = SeasonId.fromLocalDate(asOfDate)

    val byTier = listOf(0, 1, 2).map { tier ->
      val subset = telemetry.filter { it.predictionTier == tier }
      buildErrorBucket("Tier $tier", subset)
    }
    val byRepRange = listOf(
      "1-5" to (1..5),
      "6-10" to (6..10),
      "11-15" to (11..15),
      "16+" to (16..Int.MAX_VALUE),
    ).map { (label, range) ->
      val subset = telemetry.filter { it.actualReactive in range }
      buildErrorBucket(label, subset)
    }
    val overallBucket = buildErrorBucket("All", telemetry)

    val bucketAXp = allEntries.filter { it.bucket == XpBucket.A }.sumOf { it.xpDelta }
    val bucketBXp = allEntries.filter { it.bucket == XpBucket.B }.sumOf { it.xpDelta }
    val totalXp = (bucketAXp + bucketBXp).coerceAtLeast(0)
    val effortShare = if (totalXp > 0) bucketAXp.toDouble() / totalXp * 100.0 else 0.0
    val nominalShare = if (totalXp > 0) bucketBXp.toDouble() / totalXp * 100.0 else 0.0

    val levelCurve = buildLevelCurve(allEntries, xpLedgerEngine, config)
    val finalLifetimeLevel = xpLedgerEngine.computeLevelFromXp(
      totalXp,
      LevelTrack.LIFETIME_ATHLETE,
      config,
    ).level
    val currentSeasonXp = allEntries
      .filter { it.seasonId == currentSeason }
      .sumOf { it.xpDelta }
      .coerceAtLeast(0)
    val finalSeasonLevel = xpLedgerEngine.computeLevelFromXp(
      currentSeasonXp,
      LevelTrack.SEASONAL_ATHLETE,
      config,
    ).level

    val scalesByKey = calibSnapshot.muscleScales.groupBy { it.exerciseId to it.pinnedTupleKey }
    val calibDrift = calibSnapshot.exerciseCalibrations
      .map { calib ->
        val scales = scalesByKey[calib.exerciseId to calib.pinnedTupleKey].orEmpty()
        val meanSem = if (scales.isNotEmpty()) scales.map { it.sem }.average() else 1.0
        val maxDev = if (scales.isNotEmpty()) scales.maxOf { abs(it.sem - 1.0) } else 0.0
        CalibrationDriftEntry(
          exerciseId = calib.exerciseId,
          canonicalName = allExercises[calib.exerciseId]?.exercise?.canonicalName ?: calib.exerciseId,
          pinnedTupleKey = calib.pinnedTupleKey,
          sessionCount = calib.sessionCount,
          ke = calib.ke,
          deltaKeFromDefault = calib.ke - 0.14,
          meanSem = meanSem,
          maxSemDeviation = maxDev,
        )
      }
      .sortedByDescending { it.sessionCount }

    val latestSnapDate = dailySnapshots.maxOfOrNull { it.localDate }
    val latestSnapsByMuscle = dailySnapshots
      .filter { it.localDate == latestSnapDate }
      .associateBy { it.muscleId }
    val coldStartCounts = countColdStartSessions(commits, allExercises, asOfDate)
    val muscleXp = allEntries
      .filter { it.muscleId != null }
      .groupBy { it.muscleId!! }
      .mapValues { (_, list) -> list.sumOf { it.xpDelta }.coerceAtLeast(0) }

    val muscleStatuses = MajorMuscleGroup.entries.map { muscle ->
      val snap = latestSnapsByMuscle[muscle]
      val cap = snap?.capacity42d ?: 0.0
      val acute = snap?.acute7d ?: 0.0
      val freshness = snap?.freshness ?: 0.0
      val neglectRatio = snap?.neglectRatio ?: if (cap > 0.0) acute / cap else 0.0
      val cs = coldStartCounts[muscle] ?: 0
      val isColdStart = cs < config.coldStartSessionThreshold
      val neglectState = when {
        isColdStart || cap < config.activeMuscleCapacityThreshold -> NeglectState.NONE
        neglectRatio < config.neglectNeglectedRatio -> NeglectState.NEGLECTED
        neglectRatio < config.neglectWarningRatio -> NeglectState.WARNING
        else -> NeglectState.NONE
      }
      val mXp = muscleXp[muscle] ?: 0
      val mLvl = xpLedgerEngine.computeLevelFromXp(mXp, LevelTrack.LIFETIME_MUSCLE, config).level
      MuscleStatusEntry(
        muscleId = muscle.name,
        capacity42d = cap,
        acute7d = acute,
        freshness = freshness,
        neglectRatio = neglectRatio,
        neglectState = neglectState.name,
        coldStartSessions = cs,
        isColdStart = isColdStart,
        lifetimeXp = mXp,
        lifetimeLevel = mLvl,
      )
    }

    val totalSets = dailyTelemetry.sumOf { it.setsLogged }
    val totalWorkingSets = dailyTelemetry.sumOf { it.workingSets }
    val totalWarmups = dailyTelemetry.sumOf { it.warmupSets }
    val totalAutoFail = dailyTelemetry.sumOf { it.autoFailureCount }
    val totalPrs = dailyTelemetry.sumOf { it.prCount }

    return SimReplaySummary(
      sourceFormat = sourceFormat,
      dateRangeStart = allDates.firstOrNull()?.toString(),
      dateRangeEnd = allDates.lastOrNull()?.toString(),
      totalWorkoutDays = dailyTelemetry.count { it.setsLogged > 0 },
      totalBodyweightEntries = bodyweightEntriesCount,
      ignoredNonBodyweightRows = ignoredNonBodyweightRows,
      totalSetsLogged = totalSets,
      totalWorkingSets = totalWorkingSets,
      totalWarmupSets = totalWarmups,
      totalAutoFailureSets = totalAutoFail,
      totalPrSets = totalPrs,
      catalogMatchedExact = seedResult.matchedExactCount,
      catalogMatchedSynonym = seedResult.matchedSynonymCount,
      catalogCreatedCustom = seedResult.createdCustomCount,
      predictionByTier = byTier,
      predictionByRepRange = byRepRange,
      overallAnchorMaeKg = overallBucket.anchorMaeKg,
      overallAnchorBiasKg = overallBucket.anchorBiasKg,
      overallReactiveMae = overallBucket.reactiveMae,
      totalXp = totalXp,
      bucketAXp = bucketAXp,
      bucketBXp = bucketBXp,
      effortXpSharePct = effortShare,
      nominalXpSharePct = nominalShare,
      finalLifetimeAthleteLevel = finalLifetimeLevel,
      finalCurrentSeasonAthleteLevel = finalSeasonLevel,
      currentSeasonId = currentSeason.value,
      levelCurve = levelCurve,
      calibrationDrift = calibDrift,
      muscleStatusSnapshot = muscleStatuses,
      coldStartExitedCount = muscleStatuses.count { !it.isColdStart },
      neglectedMuscleCount = muscleStatuses.count { it.neglectState == NeglectState.NEGLECTED.name },
      warningMuscleCount = muscleStatuses.count { it.neglectState == NeglectState.WARNING.name },
      workoutDays = dailyTelemetry,
    )
  }

  private fun buildErrorBucket(
    label: String,
    rows: List<PredictionTelemetry>,
  ): PredictionErrorBucket {
    val withAnchor = rows.filter { it.predictedAnchor > 0.0 && it.actualAnchor > 0.0 }
    val withReactive = rows.filter { it.predictedReactive > 0 && it.actualReactive > 0 }
    return PredictionErrorBucket(
      label = label,
      count = rows.size,
      anchorMaeKg = withAnchor.takeIf { it.isNotEmpty() }
        ?.map { abs(it.actualAnchor - it.predictedAnchor) }?.average(),
      anchorBiasKg = withAnchor.takeIf { it.isNotEmpty() }
        ?.map { it.actualAnchor - it.predictedAnchor }?.average(),
      reactiveMae = withReactive.takeIf { it.isNotEmpty() }
        ?.map { abs(it.actualReactive - it.predictedReactive).toDouble() }?.average(),
      reactiveBias = withReactive.takeIf { it.isNotEmpty() }
        ?.map { (it.actualReactive - it.predictedReactive).toDouble() }?.average(),
    )
  }

  private fun buildLevelCurve(
    entries: List<LedgerEntry>,
    xpLedgerEngine: XpLedgerEngine,
    config: XpEconomyConfig,
  ): List<LevelCurvePoint> {
    if (entries.isEmpty()) return emptyList()
    val byDate = entries.groupBy { it.localDate }.toSortedMap()
    var lifetimeXp = 0
    val seasonTotals = mutableMapOf<SeasonId, Int>()
    return byDate.map { (date, dayEntries) ->
      val season = SeasonId.fromLocalDate(date)
      val dayA = dayEntries.filter { it.bucket == XpBucket.A }.sumOf { it.xpDelta }
      val dayB = dayEntries.filter { it.bucket == XpBucket.B }.sumOf { it.xpDelta }
      val dayTotal = dayA + dayB
      lifetimeXp = (lifetimeXp + dayTotal).coerceAtLeast(0)
      val sTotal = ((seasonTotals[season] ?: 0) + dayTotal).coerceAtLeast(0)
      seasonTotals[season] = sTotal
      LevelCurvePoint(
        date = date.toString(),
        seasonId = season.value,
        cumulativeLifetimeXp = lifetimeXp,
        lifetimeAthleteLevel = xpLedgerEngine.computeLevelFromXp(
          lifetimeXp,
          LevelTrack.LIFETIME_ATHLETE,
          config,
        ).level,
        seasonXp = sTotal,
        seasonalAthleteLevel = xpLedgerEngine.computeLevelFromXp(
          sTotal,
          LevelTrack.SEASONAL_ATHLETE,
          config,
        ).level,
        bucketADailyXp = dayA,
        bucketBDailyXp = dayB,
      )
    }
  }

  private fun countColdStartSessions(
    commits: List<CommitAggregate>,
    allExercises: Map<String, ExerciseWithActiveVersion>,
    asOfDate: LocalDate,
  ): Map<MajorMuscleGroup, Int> {
    val datesByMuscle = MajorMuscleGroup.entries.associateWith { LinkedHashSet<LocalDate>() }
    for (agg in commits) {
      if (agg.commit.localDate.isAfter(asOfDate)) continue
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            if (ex.sets.none { it.attributes.isWorkingSet && it.rawReactive > 0 }) continue
            val version = allExercises[ex.exercise.exerciseId]?.activeVersion ?: continue
            for ((muscle, weight) in version.majorSubregionRatios.majorWeights) {
              if (weight > 0.0) datesByMuscle.getValue(muscle).add(agg.commit.localDate)
            }
          }
        }
      }
    }
    return datesByMuscle.mapValues { it.value.size }
  }

  internal suspend fun loadAllLedgerEntries(
    ledgerStore: FakeLedgerStore,
    filter: LedgerFilter = LedgerFilter(),
  ): List<LedgerEntry> {
    val out = mutableListOf<LedgerEntry>()
    var cursor: me.fru1t.gitgood.core.contracts.common.PageCursor? = null
    while (true) {
      val page = ledgerStore.getLedgerPage(filter = filter, cursor = cursor, limit = 200)
      out += page.items
      if (!page.hasMore || page.nextCursor == null) break
      cursor = page.nextCursor
    }
    return out
  }

  internal suspend fun loadDailySnapshots(
    harness: SimHarness,
    from: LocalDate,
    to: LocalDate,
  ): List<DerivedDailySnapshot> =
    harness.derivedCacheStore.observeDailySnapshots(from, to).first()
}
