package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaState
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Recomputes materialized [DerivedDailySnapshot] rows and deterministic [CachedInsight] findings
 * forward from `fromLocalDate` on [DispatcherProvider.default] (`ADR-005`).
 */
class RecomputeDerivedCacheUseCaseImpl @Inject constructor(
  private val commitStore: me.fru1t.gitgood.core.contracts.history.CommitStore,
  private val exerciseStore: ExerciseStore,
  private val recoveryStore: RecoveryStore,
  private val calibrationStore: CalibrationStore,
  private val ledgerStore: LedgerStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
) : RecomputeDerivedCacheUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override suspend fun recomputeFrom(fromLocalDate: LocalDate) {
    withContext(dispatchers.default) {
      val today = clockProvider.currentLocalDate()
      val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
      val finalizedCommits = allCommits.filter { agg ->
        agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      }
      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = AnalyticsSharedHelpers.resolveVersionsById(
        exerciseStore = exerciseStore,
        allExercises = allExercises,
        commits = finalizedCommits,
      )
      val allWindows = recoveryStore.observeAllWindows().first()
      val calib = calibrationStore.getAllCalibrationState()
      val prefs = preferencesStore.getPreferences()

      if (!fromLocalDate.isAfter(today)) {
        val earliestCommitDate = finalizedCommits.minOfOrNull { it.commit.localDate }
        val priorDay = fromLocalDate.minusDays(1)
        val priorSnaps = derivedCacheStore.observeDailySnapshots(priorDay, priorDay).first()

        val effectiveFrom = if (
          priorSnaps.isEmpty() &&
          earliestCommitDate != null &&
          earliestCommitDate.isBefore(fromLocalDate)
        ) {
          earliestCommitDate
        } else {
          fromLocalDate
        }

        val effectivePriorDay = effectiveFrom.minusDays(1)
        val effectivePriorSnaps = if (effectiveFrom == fromLocalDate) {
          priorSnaps
        } else {
          derivedCacheStore.observeDailySnapshots(effectivePriorDay, effectivePriorDay).first()
        }

        val priorState = buildPriorEwmaState(
          priorDay = effectivePriorDay,
          priorSnapshots = effectivePriorSnaps,
          finalizedCommits = finalizedCommits,
          versionsById = versionsById,
          exercisesById = exercisesById,
          windows = allWindows,
          layoffStart = prefs.layoffReentryStartLocalDate,
        )

        val xpByDate = AnalyticsSharedHelpers.loadAllLedgerEntries(ledgerStore)
          .filter { !it.localDate.isBefore(effectiveFrom) && !it.localDate.isAfter(today) }
          .groupBy { it.localDate }
          .mapValues { (_, entries) -> entries.sumOf { it.xpDelta } }

        val dailyLoads = aggregateDailyLoads(
          fromDate = effectiveFrom,
          toDate = today,
          finalizedCommits = finalizedCommits,
          versionsById = versionsById,
          exercisesById = exercisesById,
          calib = calib,
          xpByDate = xpByDate,
        )

        val rolled = capacityEngine.rollDailyEwmas(
          fromDate = effectiveFrom,
          toDate = today,
          dailyLoads = dailyLoads,
          recoveryWindows = allWindows,
          priorState = priorState,
          config = config,
        )
        derivedCacheStore.replaceSnapshotsFrom(effectiveFrom, rolled.snapshots)
      }

      val existingInsights = derivedCacheStore.observeInsights().first()
      val minedInsights = InsightsMiner.mine(
        commits = finalizedCommits,
        nowUtcMillis = clockProvider.nowUtcMillis(),
        existingInsights = existingInsights,
      )
      derivedCacheStore.replaceInsights(minedInsights)
    }
  }

  private fun buildPriorEwmaState(
    priorDay: LocalDate,
    priorSnapshots: List<DerivedDailySnapshot>,
    finalizedCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    windows: List<RecoveryWindow>,
    layoffStart: LocalDate?,
  ): DailyEwmaState {
    val capMap = priorSnapshots.associate { it.muscleId to it.capacity42d }
    val acuteMap = priorSnapshots.associate { it.muscleId to it.acute7d }
    val watermarkMap = priorSnapshots.associate { it.muscleId to it.subRegionWatermark }
    val coldStart = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(
      commits = finalizedCommits,
      versionsById = versionsById,
      exercisesById = exercisesById,
      asOfDateInclusive = priorDay,
    )
    val qualifyingDates = AnalyticsSharedHelpers.qualifyingCommitDates(finalizedCommits)
      .filter { !it.isAfter(priorDay) }
    val lastCommit = qualifyingDates.maxOrNull()
    val idleDays = if (lastCommit == null || !lastCommit.isBefore(priorDay)) {
      0
    } else {
      countIdleDaysBetween(lastCommit.plusDays(1), priorDay, windows)
    }
    val validLayoff = if (layoffStart != null && !layoffStart.isAfter(priorDay)) {
      val days = ChronoUnit.DAYS.between(layoffStart, priorDay)
      if (days < config.layoffRampDays) layoffStart else null
    } else {
      null
    }
    return DailyEwmaState(
      capacity42d = capMap,
      acute7d = acuteMap,
      coldStartSessions = coldStart,
      consecutiveIdleDays = idleDays,
      layoffReentryStartLocalDate = validLayoff,
      subRegionWatermark = watermarkMap,
    )
  }

  private fun countIdleDaysBetween(
    start: LocalDate,
    end: LocalDate,
    windows: List<RecoveryWindow>,
  ): Int {
    var idle = 0
    var d = start
    while (!d.isAfter(end)) {
      val vacations = windows.filter { it.type == RecoveryWindowType.VACATION && it.isActiveOn(d) }
      val maxVacDays = vacations.maxOfOrNull {
        ChronoUnit.DAYS.between(it.startLocalDate, d).toInt() + 1
      } ?: 0
      when {
        maxVacDays >= config.layoffThresholdDays -> idle = max(idle + 1, maxVacDays)
        vacations.isNotEmpty() -> Unit
        else -> idle += 1
      }
      d = d.plusDays(1)
    }
    return idle
  }

  private fun aggregateDailyLoads(
    fromDate: LocalDate,
    toDate: LocalDate,
    finalizedCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    xpByDate: Map<LocalDate, Int>,
  ): Map<LocalDate, DailyLoadInput> {
    val byDate = finalizedCommits
      .filter { !it.commit.localDate.isBefore(fromDate) && !it.commit.localDate.isAfter(toDate) }
      .groupBy { it.commit.localDate }

    val allDates = (byDate.keys + xpByDate.keys).distinct()
    return allDates.associateWith { date ->
      val dayCommits = byDate[date].orEmpty()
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

      DailyLoadInput(
        localDate = date,
        muscleLoads = muscleLoads,
        subRegionLoads = subRegionLoads,
        systemicLoad = systemicLoad,
        dailyXp = xpByDate[date] ?: 0,
        commitCount = dayCommits.size,
        qualifyingMuscles = qualifyingMuscles,
      )
    }
  }
}
