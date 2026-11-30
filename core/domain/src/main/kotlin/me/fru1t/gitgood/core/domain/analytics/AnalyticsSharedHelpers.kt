package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.ContributionDaySummary
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.capacity.RecoveryMaskBits
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/** Shared pure domain analytics and query helpers for `core.domain.analytics`. */
internal object AnalyticsSharedHelpers {

  fun evaluateNeglectState(
    capacity42d: Double,
    acute7d: Double,
    coldStartSessions: Int,
    isInjuryFlagged: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): NeglectState {
    if (isInjuryFlagged) return NeglectState.NONE
    if (coldStartSessions < config.coldStartSessionThreshold) return NeglectState.NONE
    if (capacity42d < config.activeMuscleCapacityThreshold) return NeglectState.NONE
    val ratio = acute7d / capacity42d
    return when {
      ratio < config.neglectNeglectedRatio -> NeglectState.NEGLECTED
      ratio < config.neglectWarningRatio -> NeglectState.WARNING
      else -> NeglectState.NONE
    }
  }

  fun decodeRecoveryModes(mask: Int): List<EffectiveRecoveryMode> = buildList {
    if ((mask and RecoveryMaskBits.LAYOFF_REENTRY) != 0) add(EffectiveRecoveryMode.LAYOFF_REENTRY)
    if ((mask and RecoveryMaskBits.VACATION) != 0) add(EffectiveRecoveryMode.VACATION)
    if ((mask and RecoveryMaskBits.INJURY) != 0) add(EffectiveRecoveryMode.INJURY)
    if ((mask and RecoveryMaskBits.DELOAD) != 0) add(EffectiveRecoveryMode.DELOAD)
  }

  fun buildContributionDays(
    snapshots: List<DerivedDailySnapshot>,
  ): List<ContributionDaySummary> = snapshots
    .groupBy { it.localDate }
    .toSortedMap()
    .map { (date, daySnaps) ->
      val combinedMask = daySnaps.fold(0) { acc, s -> acc or s.activeRecoveryMask }
      ContributionDaySummary(
        localDate = date,
        commitCount = daySnaps.maxOf { it.commitCount },
        dailySystemicLoad = daySnaps.maxOf { it.dailySystemicLoad },
        dailyXpAwarded = daySnaps.maxOf { it.dailyXp },
        activeRecoveryModes = decodeRecoveryModes(combinedMask),
      )
    }

  suspend fun loadBodyweightSummary(
    bodyweightStore: BodyweightStore,
    today: LocalDate,
    unitSystem: UnitSystem,
  ): BodyweightSummary {
    val windowRecords = bodyweightStore.getRecordsInWindow(today.minusDays(60), today)
    val firstPage = bodyweightStore.getBodyweightPage(cursor = null, limit = 50).items
    val allRecent = (windowRecords + firstPage).distinctBy { it.id }
    val eff = BodyweightEff.compute(today, allRecent)
    val latest = allRecent.maxWithOrNull(
      compareBy<BodyweightRecord> { it.localDate }
        .thenBy { it.createdAtUtc }
        .thenBy { it.id },
    )
    val trailing7dCount = allRecent.count {
      !it.localDate.isBefore(today.minusDays(6)) && !it.localDate.isAfter(today)
    }
    val todayLogged = bodyweightStore.hasTodayCheckinLedger(today)
    val preferredUnit = if (unitSystem == UnitSystem.METRIC) WeightUnit.KG else WeightUnit.LB
    return BodyweightSummary(
      bwEffKg = eff?.bwEffKg,
      bwEffSource = eff?.source,
      trailing7dSampleCount = trailing7dCount,
      latest = latest,
      todayCheckinLogged = todayLogged,
      preferredWeightUnit = preferredUnit,
    )
  }

  fun buildColdStartSessionsByMuscle(
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    asOfDateInclusive: LocalDate,
  ): Map<MajorMuscleGroup, Int> {
    val datesByMuscle = MajorMuscleGroup.entries.associateWith { LinkedHashSet<LocalDate>() }
    for (agg in commits) {
      val date = agg.commit.localDate
      if (date.isAfter(asOfDateInclusive)) continue
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val hasWork = ex.sets.any { it.attributes.isWorkingSet && it.rawReactive > 0 }
            if (!hasWork) continue
            val version = versionsById[ex.exercise.exerciseVersionId]
              ?: exercisesById[ex.exercise.exerciseId]?.activeVersion
              ?: continue
            for ((muscle, weight) in version.majorSubregionRatios.majorWeights) {
              if (weight > 0.0) {
                datesByMuscle.getValue(muscle).add(date)
              }
            }
          }
        }
      }
    }
    return datesByMuscle.mapValues { (_, dates) -> dates.size }
  }

  fun qualifyingCommitDates(
    commits: List<CommitAggregate>,
  ): Set<LocalDate> {
    val result = LinkedHashSet<LocalDate>()
    for (agg in commits) {
      val hasQualifying = agg.segments.any { seg ->
        seg.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
          StreakCalculator.isQualifyingStreakDay(
            seg.sections.flatMap { it.exercises }.flatMap { it.sets },
          )
      }
      if (hasQualifying) result += agg.commit.localDate
    }
    return result
  }

  fun computeConsecutiveOverloadCommits(
    commits: List<CommitAggregate>,
    asOfDateInclusive: LocalDate,
  ): Int = commits
    .filter { !it.commit.localDate.isAfter(asOfDateInclusive) }
    .filter { agg -> agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED } }
    .sortedWith(
      compareByDescending<CommitAggregate> { it.commit.localDate }
        .thenByDescending { it.commit.createdAtUtc },
    )
    .takeWhile { agg ->
      agg.segments.any { seg ->
        seg.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
          seg.sections.flatMap { it.exercises }.flatMap { it.sets }.any { it.prFlags.hasAnyPr }
      }
    }
    .size

  fun computeCardioStaminaRatio(
    capacities: Map<MajorMuscleGroup, Double>,
    acutes: Map<MajorMuscleGroup, Double>,
    age: Int?,
    sex: BiologicalSex?,
    capacityEngine: CapacityEngine,
    config: XpEconomyConfig,
  ): Double {
    val cardioAcute = (acutes[MajorMuscleGroup.CARDIO] ?: 0.0).coerceAtLeast(0.0)
    if (cardioAcute <= 0.0) return 0.0
    val cardioCap = (capacities[MajorMuscleGroup.CARDIO] ?: 0.0).coerceAtLeast(0.0)
    val floor = capacityEngine.computePopulationFloor(MajorMuscleGroup.CARDIO, age, sex, config)
    val denominator = max(cardioCap, floor)
    return if (denominator > 0.0) (cardioAcute / denominator).coerceIn(0.0, 2.0) else 0.0
  }

  fun isLayoffReentryActive(
    layoffReentryStartLocalDate: LocalDate?,
    consecutiveMissedDays: Int,
    latestSnapshots: List<DerivedDailySnapshot>,
    today: LocalDate,
    config: XpEconomyConfig,
  ): Boolean {
    if (layoffReentryStartLocalDate != null) {
      val daysSince = ChronoUnit.DAYS.between(layoffReentryStartLocalDate, today)
      if (daysSince in 0 until config.layoffRampDays.toLong()) return true
    }
    if (consecutiveMissedDays >= config.layoffThresholdDays) return true
    return latestSnapshots.any { (it.activeRecoveryMask and RecoveryMaskBits.LAYOFF_REENTRY) != 0 }
  }

  suspend fun loadAllLedgerEntries(
    ledgerStore: LedgerStore,
    filter: LedgerFilter = LedgerFilter(),
  ): List<LedgerEntry> {
    val result = mutableListOf<LedgerEntry>()
    var cursor: PageCursor? = null
    while (true) {
      val page = ledgerStore.getLedgerPage(filter = filter, cursor = cursor, limit = 50)
      result += page.items
      if (!page.hasMore || page.nextCursor == null) break
      cursor = page.nextCursor
    }
    return result
  }

  suspend fun loadAllBodyweightRecords(
    bodyweightStore: BodyweightStore,
  ): List<BodyweightRecord> {
    val result = mutableListOf<BodyweightRecord>()
    var cursor: PageCursor? = null
    while (true) {
      val page = bodyweightStore.getBodyweightPage(cursor = cursor, limit = 50)
      result += page.items
      if (!page.hasMore || page.nextCursor == null) break
      cursor = page.nextCursor
    }
    return result
  }

  suspend fun resolveVersionsById(
    exerciseStore: ExerciseStore,
    allExercises: List<ExerciseWithActiveVersion>,
    commits: List<CommitAggregate>,
  ): Map<String, ExerciseVersion> {
    val map = LinkedHashMap<String, ExerciseVersion>(allExercises.size * 2)
    val neededExerciseIds = LinkedHashSet<String>()
    for (item in allExercises) {
      map[item.activeVersion.id] = item.activeVersion
    }
    for (agg in commits) {
      for (seg in agg.segments) {
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            if (ex.exercise.exerciseVersionId !in map) {
              neededExerciseIds += ex.exercise.exerciseId
            }
            for (s in ex.sets) {
              if (s.exerciseVersionId !in map) {
                neededExerciseIds += ex.exercise.exerciseId
              }
            }
          }
        }
      }
    }
    for (exId in neededExerciseIds) {
      val detail = exerciseStore.getExerciseWithVersions(exId) ?: continue
      for (v in detail.versions) {
        map[v.id] = v
      }
    }
    return map
  }

  fun activeWindowsOn(
    windows: List<RecoveryWindow>,
    date: LocalDate,
  ): List<RecoveryWindow> = windows.filter { it.isActiveOn(date) }
}
