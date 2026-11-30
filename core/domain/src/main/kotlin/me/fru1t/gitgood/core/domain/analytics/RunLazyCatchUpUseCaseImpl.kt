package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.CatchUpSummary
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.history.CommitSegmentRef
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketb.AchievementEvaluator

/**
 * Single-flight (`Mutex`-guarded, idempotent) deterministic catch-up pass executed on app open
 * and before any workout start or analytics read (`ADR-003`).
 */
@Singleton
class RunLazyCatchUpUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val calibrationStore: CalibrationStore,
  private val ledgerStore: LedgerStore,
  private val recoveryStore: RecoveryStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val preferencesStore: PreferencesStore,
  private val finalizeSegmentUseCase: FinalizeSegmentUseCase,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val capacityEngine: CapacityEngine,
  private val xpLedgerEngine: XpLedgerEngine,
  private val clockProvider: ClockProvider,
) : RunLazyCatchUpUseCase {

  private val mutex = Mutex()
  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override suspend fun runIfNeeded(): AppResult<CatchUpSummary> = mutex.withLock {
    val today = clockProvider.currentLocalDate()
    val initialPrefs = preferencesStore.getPreferences()
    val pending = commitStore.getPendingDebriefSegments()
      .sortedWith(
        compareBy<CommitSegmentRef> { it.localDate }
          .thenBy { it.finishedAtUtc }
          .thenBy { it.segmentIndex },
      )

    if (pending.isEmpty() && initialPrefs.lastCatchupLocalDate == today) {
      return@withLock AppResult.Ok(CatchUpSummary())
    }

    // 1. Finalize all PENDING_DEBRIEF segments strictly before daily/weekly/quarterly rollovers.
    var finalizedCount = 0
    val finalizedInThisPassIds = LinkedHashSet<String>()
    var earliestFinalizedDate: LocalDate? = null

    for (ref in pending) {
      when (val res = finalizeSegmentUseCase.finalize(ref.segmentId)) {
        is AppResult.Ok -> {
          finalizedCount += 1
          finalizedInThisPassIds += ref.segmentId
          if (earliestFinalizedDate == null || ref.localDate.isBefore(earliestFinalizedDate)) {
            earliestFinalizedDate = ref.localDate
          }
        }
        is AppResult.Err -> return@withLock res
      }
    }

    val prefsAfterFinalize = preferencesStore.getPreferences()
    val lastCatchup = prefsAfterFinalize.lastCatchupLocalDate

    if (lastCatchup == null) {
      preferencesStore.updatePreferences { it.copy(lastCatchupLocalDate = today) }
      if (earliestFinalizedDate == null) {
        recomputeDerivedCacheUseCase.recomputeFrom(today)
      }
      return@withLock AppResult.Ok(CatchUpSummary(finalizedPendingSegments = finalizedCount))
    }

    if (!today.isAfter(lastCatchup)) {
      return@withLock AppResult.Ok(CatchUpSummary(finalizedPendingSegments = finalizedCount))
    }

    // 2. Chronological Missed Days, Weeks & Quarters across (lastCatchup + 1)..today.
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

    var priorSnaps = derivedCacheStore.observeDailySnapshots(lastCatchup, lastCatchup).first()
    if (priorSnaps.isEmpty() && finalizedCommits.any { !it.commit.localDate.isAfter(lastCatchup) }) {
      val earliest = finalizedCommits.minOf { it.commit.localDate }
      recomputeDerivedCacheUseCase.recomputeFrom(earliest)
      priorSnaps = derivedCacheStore.observeDailySnapshots(lastCatchup, lastCatchup).first()
    }

    var ewmaState = CatchUpRolloverHelpers.buildInitialEwmaState(
      lastCatchup = lastCatchup,
      priorSnapshots = priorSnaps,
      finalizedCommits = finalizedCommits,
      versionsById = versionsById,
      exercisesById = exercisesById,
      prefs = prefsAfterFinalize,
    )
    val qualifyingDates = AnalyticsSharedHelpers.qualifyingCommitDates(finalizedCommits)
    var streakState = CatchUpRolloverHelpers.buildInitialStreakState(
      lastCatchup = lastCatchup,
      qualifyingCommitDates = qualifyingDates,
      prefs = prefsAfterFinalize,
      config = config,
    )

    val existingWeeklyDates = AnalyticsSharedHelpers.loadAllLedgerEntries(
      ledgerStore = ledgerStore,
      filter = LedgerFilter(sourceType = LedgerSourceType.WEEKLY_CLOSE),
    ).mapTo(HashSet()) { it.localDate }

    val nowUtc = clockProvider.nowUtcMillis()
    val lastCatchupSeason = SeasonId.fromLocalDate(lastCatchup)
    val updatedPendingInjuryIds = prefsAfterFinalize.pendingInjuryCheckinIds.toMutableSet()
    val triggeredInjuryIds = LinkedHashSet<String>()
    var unviewedRewindSeasonId = prefsAfterFinalize.unviewedRewindSeasonId
    var generatedRewindSeasonId: SeasonId? = null
    var weeklyCloseCount = 0
    var expiredDeloadCount = 0
    var layoffTriggered = false
    var rolledDays = 0
    var longestStreakInSeason = streakState.effectiveStreak

    var day = lastCatchup.plusDays(1)
    while (!day.isAfter(today)) {
      val prevDay = day.minusDays(1)

      // (a) Weekly Close on crossed weekStartDay boundary (evaluating just-closed week ending prevDay).
      if (day.dayOfWeek == prefsAfterFinalize.weekStartDay && prevDay !in existingWeeklyDates) {
        val injuredAtWeekEnd = allWindows
          .filter { it.type == RecoveryWindowType.INJURY && it.isActiveOn(prevDay) }
          .flatMapTo(LinkedHashSet()) { it.targetMuscleIds }
        val weeklyEntry = xpLedgerEngine.computeWeeklyCloseBonus(
          weekEndDate = prevDay,
          seasonId = SeasonId.fromLocalDate(prevDay),
          capacities = ewmaState.capacity42d,
          injuredMuscles = injuredAtWeekEnd,
          nowUtcMillis = nowUtc,
          config = config,
        )
        if (weeklyEntry != null) {
          ledgerStore.appendEntries(listOf(weeklyEntry))
          existingWeeklyDates += prevDay
          weeklyCloseCount += 1
        }
      }

      // (b) Quarterly Rollover when crossing into a new calendar quarter.
      val daySeason = SeasonId.fromLocalDate(day)
      val prevSeason = SeasonId.fromLocalDate(prevDay)
      if (daySeason != prevSeason) {
        if (ledgerStore.observeRewind(prevSeason).first() == null) {
          val achievements = ledgerStore.observeAchievements().first()
          val rewindInputs = CatchUpRolloverHelpers.buildQuarterlyRewindInputs(
            closedSeason = prevSeason,
            lastCatchupSeason = lastCatchupSeason,
            finalizedInThisPassIds = finalizedInThisPassIds,
            allCommits = allCommits,
            versionsById = versionsById,
            exercisesById = exercisesById,
            calib = calib,
            ewmaState = ewmaState,
            longestStreakInSeason = longestStreakInSeason,
            achievements = achievements,
            ledgerStore = ledgerStore,
            branchTemplateStore = branchTemplateStore,
            capacityEngine = capacityEngine,
            nowUtcMillis = nowUtc,
            config = config,
          )
          val snapshot = xpLedgerEngine.buildQuarterlyRewindSnapshot(rewindInputs, config)
          ledgerStore.upsertRewind(snapshot)
          val resetProgress = AchievementEvaluator.resetQuarterlyAchievements(achievements)
          ledgerStore.upsertAchievements(resetProgress)
          unviewedRewindSeasonId = prevSeason
          generatedRewindSeasonId = prevSeason
        }
        longestStreakInSeason = streakState.effectiveStreak
      }

      // (c) Recovery window expirations & 14d Injury check-in prompts + daily EWMA & Streak roll.
      for (w in allWindows) {
        if (w.type == RecoveryWindowType.DELOAD && w.endLocalDate == prevDay) expiredDeloadCount += 1
        if (w.type == RecoveryWindowType.INJURY && w.isActiveOn(day) && w.checkin14dEnabled) {
          val anchor = w.lastCheckinAcknowledgedLocalDate ?: w.startLocalDate
          if (ChronoUnit.DAYS.between(anchor, day) >= INJURY_CHECKIN_DAYS && updatedPendingInjuryIds.add(w.id)) {
            triggeredInjuryIds += w.id
          }
        }
      }
      val dayInput = CatchUpRolloverHelpers.buildDayLoadInput(
        day, finalizedCommits, versionsById, exercisesById, calib, capacityEngine, config,
      )
      ewmaState = capacityEngine.rollDailyEwmas(day, day, mapOf(day to dayInput), allWindows, ewmaState, config).finalState
      val streakRoll = xpLedgerEngine.rollDailyStreak(day, day in qualifyingDates, allWindows, streakState, config)
      streakState = streakRoll.updatedState
      longestStreakInSeason = maxOf(longestStreakInSeason, streakState.effectiveStreak)
      if (streakRoll.layoffTriggered || ewmaState.layoffReentryStartLocalDate == day) layoffTriggered = true

      rolledDays += 1
      day = day.plusDays(1)
    }

    // 3. Persist updated preferences and refresh derived cache from earliest rolled date.
    preferencesStore.updatePreferences { current ->
      current.copy(
        lastCatchupLocalDate = today,
        effectiveStreakRaw = streakState.effectiveStreak,
        consecutiveMissedDays = streakState.consecutiveMissedDays,
        layoffReentryStartLocalDate = ewmaState.layoffReentryStartLocalDate,
        pendingInjuryCheckinIds = updatedPendingInjuryIds,
        unviewedRewindSeasonId = unviewedRewindSeasonId,
      )
    }

    val rollStart = lastCatchup.plusDays(1)
    val recomputeFromDate = if (earliestFinalizedDate != null && earliestFinalizedDate.isBefore(rollStart)) {
      earliestFinalizedDate
    } else {
      rollStart
    }
    recomputeDerivedCacheUseCase.recomputeFrom(recomputeFromDate)

    return@withLock AppResult.Ok(
      CatchUpSummary(
        finalizedPendingSegments = finalizedCount,
        rolledDaysCount = rolledDays,
        weeklyCloseBonusesAwarded = weeklyCloseCount,
        expiredDeloadCount = expiredDeloadCount,
        triggeredInjuryCheckinIds = triggeredInjuryIds,
        quarterlyRewindGeneratedSeasonId = generatedRewindSeasonId,
        layoffReentryTriggered = layoffTriggered,
      ),
    )
  }

  private companion object {
    const val INJURY_CHECKIN_DAYS = 14L
  }
}
