package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindInputs
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaState
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/** Helper functions for [RunLazyCatchUpUseCaseImpl] keeping daily/weekly/quarterly rollovers concise. */
internal object CatchUpRolloverHelpers {

  fun buildInitialEwmaState(
    lastCatchup: LocalDate,
    priorSnapshots: List<DerivedDailySnapshot>,
    finalizedCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    prefs: UserPreferences,
  ): DailyEwmaState {
    val coldStart = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(
      commits = finalizedCommits,
      versionsById = versionsById,
      exercisesById = exercisesById,
      asOfDateInclusive = lastCatchup,
    )
    return DailyEwmaState(
      capacity42d = priorSnapshots.associate { it.muscleId to it.capacity42d },
      acute7d = priorSnapshots.associate { it.muscleId to it.acute7d },
      coldStartSessions = coldStart,
      consecutiveIdleDays = prefs.consecutiveMissedDays,
      layoffReentryStartLocalDate = prefs.layoffReentryStartLocalDate,
      subRegionWatermark = priorSnapshots.associate { it.muscleId to it.subRegionWatermark },
    )
  }

  fun buildInitialStreakState(
    lastCatchup: LocalDate,
    qualifyingCommitDates: Set<LocalDate>,
    prefs: UserPreferences,
    config: XpEconomyConfig,
  ): StreakState {
    val windowStart = lastCatchup.minusDays(42)
    val recentCount = qualifyingCommitDates.count {
      !it.isBefore(windowStart) && !it.isAfter(lastCatchup)
    }
    val freeRestAllowed = StreakCalculator.deriveFreeRestAllowed(recentCount, config)
    val freeRestRemaining = (freeRestAllowed - prefs.consecutiveMissedDays).coerceIn(0, freeRestAllowed)
    val lastActive = qualifyingCommitDates.filter { !it.isAfter(lastCatchup) }.maxOrNull()
    return StreakState(
      effectiveStreak = prefs.effectiveStreakRaw,
      consecutiveMissedDays = prefs.consecutiveMissedDays,
      freeRestAllowed = freeRestAllowed,
      freeRestRemaining = freeRestRemaining,
      lastActiveLocalDate = lastActive,
    )
  }

  fun buildDayLoadInput(
    day: LocalDate,
    finalizedCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    capacityEngine: CapacityEngine,
    config: XpEconomyConfig,
  ): DailyLoadInput {
    val dayCommits = finalizedCommits.filter { it.commit.localDate == day }
    if (dayCommits.isEmpty()) return DailyLoadInput(localDate = day)

    val muscleLoads = LinkedHashMap<MajorMuscleGroup, Double>()
    val subRegionLoads = LinkedHashMap<MuscleSubRegion, Double>()
    val qualifyingMuscles = LinkedHashSet<MajorMuscleGroup>()
    var systemicLoad = 0.0

    for (agg in dayCommits) {
      for (segAgg in agg.segments) {
        if (segAgg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        val exInputs = segAgg.sections.flatMap { it.exercises }.mapNotNull { exAgg ->
          val v = versionsById[exAgg.exercise.exerciseVersionId]
            ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion
            ?: return@mapNotNull null
          SessionExerciseLoadInput(exAgg.exercise, v, exAgg.sets)
        }
        val computed = capacityEngine.computeSessionLoads(
          segment = segAgg.segment,
          exercises = exInputs,
          preFinalizationCalib = calib,
          config = config,
        )
        val frozen = segAgg.segment.frozenLoads
        if (frozen != null) {
          for (ml in frozen.muscleLoads) {
            muscleLoads[ml.muscleId] = (muscleLoads[ml.muscleId] ?: 0.0) + ml.sessionLoad
            if (ml.sessionLoad > 0.0) qualifyingMuscles += ml.muscleId
          }
          systemicLoad += frozen.systemicLoad
        } else {
          for ((m, load) in computed.muscleLoads) {
            muscleLoads[m] = (muscleLoads[m] ?: 0.0) + load
            if (load > 0.0) qualifyingMuscles += m
          }
          systemicLoad += computed.systemicLoad
        }
        for ((sr, srLoad) in computed.subRegionLoads) {
          subRegionLoads[sr] = (subRegionLoads[sr] ?: 0.0) + srLoad
        }
      }
    }
    return DailyLoadInput(
      localDate = day,
      muscleLoads = muscleLoads,
      subRegionLoads = subRegionLoads,
      systemicLoad = systemicLoad,
      commitCount = dayCommits.size,
      qualifyingMuscles = qualifyingMuscles,
    )
  }

  suspend fun buildQuarterlyRewindInputs(
    closedSeason: SeasonId,
    lastCatchupSeason: SeasonId,
    finalizedInThisPassIds: Set<String>,
    allCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    ewmaState: DailyEwmaState,
    longestStreakInSeason: Double,
    achievements: List<AchievementProgress>,
    ledgerStore: LedgerStore,
    branchTemplateStore: BranchTemplateStore,
    capacityEngine: CapacityEngine,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
  ): QuarterlyRewindInputs {
    val seasonCommits = allCommits.filter { it.commit.seasonId == closedSeason }
    val finalizedSegAggs = seasonCommits.flatMap { agg ->
      agg.segments
        .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
        .map { agg.commit.localDate to it }
    }

    var totalWorkingSets = 0
    var totalTonnage = 0.0
    var totalCardioDistance = 0.0
    val capacityHighs = LinkedHashSet<MajorMuscleGroup>()
    val prEntries = mutableListOf<Triple<Double, String, LocalDate>>()
    val subRegionTotals = LinkedHashMap<MuscleSubRegion, Double>()

    for ((commitDate, segAgg) in finalizedSegAggs) {
      val exInputs = segAgg.sections.flatMap { it.exercises }.mapNotNull { exAgg ->
        val v = versionsById[exAgg.exercise.exerciseVersionId]
          ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion
          ?: return@mapNotNull null
        SessionExerciseLoadInput(exAgg.exercise, v, exAgg.sets)
      }
      val loads = capacityEngine.computeSessionLoads(segAgg.segment, exInputs, calib, config = config)
      totalWorkingSets += loads.workingSetCount
      totalTonnage += loads.effectiveTonnageSi
      totalCardioDistance += loads.cardioDistanceSi
      for ((sr, v) in loads.subRegionLoads) {
        subRegionTotals[sr] = (subRegionTotals[sr] ?: 0.0) + v
      }
      segAgg.segment.frozenLoads?.muscleLoads
        ?.filter { it.isCapacityHigh }
        ?.forEach { capacityHighs += it.muscleId }

      for (sec in segAgg.sections) {
        for (ex in sec.exercises) {
          for (set in ex.sets) {
            if (set.prFlags.hasAnyPr) {
              val label = "${ex.exercise.canonicalNameSnapshot}: ${set.rawAnchor} x ${set.rawReactive} ($commitDate)"
              prEntries += Triple(set.effectiveLoadSi, label, commitDate)
            }
          }
        }
      }
    }

    val rawEntries = AnalyticsSharedHelpers.loadAllLedgerEntries(
      ledgerStore = ledgerStore,
      filter = LedgerFilter(seasonId = closedSeason),
    )
    // Segments finalized during this catch-up pass before closedSeason rolled over belonged
    // to the open quarter prior to rollover, so ensure their seasonal XP is captured.
    val allowPreRolloverPromotion = closedSeason >= lastCatchupSeason
    val ledgerEntries = if (allowPreRolloverPromotion && finalizedInThisPassIds.isNotEmpty()) {
      rawEntries.map { entry ->
        if (entry.segmentId in finalizedInThisPassIds && entry.seasonId == closedSeason) {
          entry.copy(countsTowardSeasonal = true)
        } else {
          entry
        }
      }
    } else {
      rawEntries
    }

    val capSum = ewmaState.capacity42d.values.sum()
    val nonagonShares = if (capSum > 0.0) {
      MajorMuscleGroup.entries.associateWith { (ewmaState.capacity42d[it] ?: 0.0) / capSum }
    } else {
      emptyMap()
    }
    val subSum = subRegionTotals.values.sum()
    val subShares = if (subSum > 0.0) {
      subRegionTotals.mapValues { (_, v) -> v / subSum }
    } else {
      emptyMap()
    }

    val seasonStartMs = closedSeason.startLocalDate.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val seasonEndMs = closedSeason.endLocalDate.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val unlocked = achievements
      .filter { it.lastUnlockedAtUtc != null && it.lastUnlockedAtUtc!! in seasonStartMs..seasonEndMs }
      .map { it.achievementId }

    val completedCycles = branchTemplateStore.observeBranches().first().sumOf { it.completedCyclesCount }

    return QuarterlyRewindInputs(
      seasonId = closedSeason,
      commits = seasonCommits.map { it.commit },
      segments = finalizedSegAggs.map { it.second.segment },
      ledgerEntries = ledgerEntries,
      totalEffectiveTonnageSi = totalTonnage,
      totalCardioDistanceSi = totalCardioDistance,
      totalWorkingSets = totalWorkingSets,
      longestEffectiveStreak = longestStreakInSeason,
      completedBranchCyclesCount = completedCycles,
      topPrLabels = prEntries.sortedByDescending { it.first }.take(5).map { it.second },
      capacityHighMuscles = capacityHighs.toList(),
      nonagonShares = nonagonShares,
      subRegionShares = subShares,
      unlockedAchievements = unlocked,
      generatedAtUtc = nowUtcMillis,
    )
  }
}
