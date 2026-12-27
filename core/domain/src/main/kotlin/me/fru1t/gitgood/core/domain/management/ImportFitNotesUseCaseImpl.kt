package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.FitNotesSource
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceReader
import me.fru1t.gitgood.core.contracts.history.ImportExerciseMapping
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.ImportPlan
import me.fru1t.gitgood.core.contracts.history.ImportPreview
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.history.ImportSummaryCard
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.domain.analytics.AnalyticsSharedHelpers
import me.fru1t.gitgood.core.domain.workout.WorkoutAnalyticsHelpers
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Inspects `.fitnotes` SQLite backups or CSV exports and replays history inside one atomic
 * [TransactionRunner] batch (`PARSING -> DEDUPLICATING -> REPLAYING -> REBUILDING_CACHE -> COMPLETED`),
 * enforcing Closed-Season `countsTowardSeasonal = false`, `lootboxOpened = true`, `<65%` warmup
 * inference, and clean rollback on cancellation (`ADR-013`, `View 24`).
 */
class ImportFitNotesUseCaseImpl @Inject constructor(
  private val fitNotesSourceReader: FitNotesSourceReader,
  private val commitStore: CommitStore,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val calibrationStore: CalibrationStore,
  private val ledgerStore: LedgerStore,
  private val bodyweightStore: BodyweightStore,
  private val recoveryStore: RecoveryStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val calibrationEngine: CalibrationEngine,
  private val xpLedgerEngine: XpLedgerEngine,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : ImportFitNotesUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override suspend fun inspect(source: FitNotesSource): AppResult<ImportPreview> {
    val parsed = fitNotesSourceReader.readSource(source)
    if (parsed is AppResult.Err) return parsed
    val bundle = (parsed as AppResult.Ok).value

    val allExercises = exerciseStore.getAllExercises()
    val exercisesById = allExercises.associateBy { it.exercise.uuid }
    val existingCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))

    val candidates = FitNotesImportHelpers.buildMatchCandidates(bundle, allExercises)
    val candidatesByName = candidates.associateBy { it.importedName }
    val existingBag = FitNotesImportHelpers.buildExistingFingerprintBag(existingCommits, exercisesById)
    val dedup = FitNotesImportHelpers.computeDedupPreview(bundle.workoutRows, candidatesByName, existingBag)
    val suggestedMappings = candidates.mapNotNull { cand ->
      cand.matchedExerciseId?.let { exId ->
        cand.importedName to ImportExerciseMapping.MapToExisting(exId, cand.suggestedInvertWeightSign)
      }
    }.toMap()
    val existingBw = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
    val bundledBw = bundle.bodyweightRows.mapIndexed { idx, bwRow ->
      FitNotesSectionBuilder.toBodyweightRecord(bwRow, idx, 0, "UTC", 0L)
    }
    val warmups = FitNotesImportHelpers.inferWarmupCandidates(
      workoutRows = bundle.workoutRows,
      exerciseMappings = suggestedMappings,
      exercisesById = exercisesById,
      bwRecords = existingBw + bundledBw,
    )

    val allDates = bundle.workoutRows.map { it.localDate } + bundle.bodyweightRows.map { it.localDate }
    val commentsCount = bundle.workoutRows.count { !it.comment.isNullOrBlank() } +
      bundle.workoutComments.count { it.comment.isNotBlank() }

    return AppResult.Ok(
      ImportPreview(
        sourceFormat = bundle.sourceFormat,
        earliestLocalDate = allDates.minOrNull(),
        latestLocalDate = allDates.maxOrNull(),
        totalExercises = candidates.size,
        totalSets = bundle.workoutRows.size,
        totalBodyweightRows = bundle.bodyweightRows.size,
        ignoredNonBodyweightRowsCount = bundle.ignoredNonBodyweightRowCount,
        timedSessionsCount = bundle.workoutTimes.map { it.localDate }.distinct().size,
        commentsCount = commentsCount,
        exerciseCandidates = candidates,
        duplicateSetsCount = dedup.duplicateSetsCount,
        duplicateCommitsCount = dedup.duplicateCommitsCount,
        warmupCandidates = warmups,
        parsedBundle = bundle,
      ),
    )
  }

  override fun runAtomicImport(plan: ImportPlan): Flow<ImportProgress> = channelFlow {
    transactionRunner.inTransaction {
      send(ImportProgress(stage = ImportStage.PARSING))

      val nowUtc = clockProvider.nowUtcMillis()
      val today = clockProvider.currentLocalDate()
      val currentSeason = SeasonId.fromLocalDate(today)
      val offsetMin = clockProvider.currentUtcOffsetMinutes()
      val zoneId = clockProvider.currentZoneId()
      val zoneOffset = ZoneOffset.ofTotalSeconds(offsetMin * 60)

      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = allExercises.associate { it.activeVersion.id to it.activeVersion }
      val presetsById = WorkoutAnalyticsHelpers.loadPresetsById(exerciseStore)
      val prefs = preferencesStore.getPreferences()

      send(ImportProgress(stage = ImportStage.DEDUPLICATING))
      val existingBw = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
      var importedBwCount = 0
      val bwSeen = existingBw.mapTo(HashSet()) { Triple(it.localDate, it.rawValue, it.unit) }
      for ((idx, bwRow) in plan.bundle.bodyweightRows.withIndex()) {
        if (bwSeen.add(Triple(bwRow.localDate, bwRow.rawValue, bwRow.unit))) {
          bodyweightStore.upsertRecord(
            FitNotesSectionBuilder.toBodyweightRecord(bwRow, idx, offsetMin, zoneId, nowUtc),
          )
          importedBwCount += 1
        }
      }

      val existingCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).toMutableList()
      val existingBag = FitNotesImportHelpers.buildExistingFingerprintBag(existingCommits, exercisesById)
      val coldStartBefore = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(
        commits = existingCommits,
        versionsById = versionsById,
        exercisesById = exercisesById,
        asOfDateInclusive = today,
      )

      var skippedDuplicates = 0
      val mappedHiddenIds = LinkedHashSet<String>()
      val mappedRowsByDate = LinkedHashMap<LocalDate, MutableList<Pair<IndexedFitNotesRow, String>>>()
      for ((idx, row) in plan.bundle.workoutRows.withIndex()) {
        val targetExId = FitNotesSectionBuilder.resolveTargetExerciseId(row.exerciseName, plan.exerciseMappings)
        if (targetExId == null || targetExId !in exercisesById) continue
        if (exercisesById.getValue(targetExId).exercise.isHidden) {
          mappedHiddenIds.add(targetExId)
        }
        if (plan.skipDuplicates) {
          val invertSign = FitNotesSectionBuilder.resolveInvertWeightSign(row.exerciseName, plan.exerciseMappings)
          val fp = FitNotesImportHelpers.fingerprintForRow(row, targetExId, invertSign)
          val avail = existingBag[fp] ?: 0
          if (avail > 0) {
            existingBag[fp] = avail - 1
            skippedDuplicates += 1
            continue
          }
        }
        val indexed = IndexedFitNotesRow(idx, FitNotesImportHelpers.rowKey(idx, row), row)
        mappedRowsByDate.getOrPut(row.localDate) { mutableListOf() }.add(indexed to targetExId)
      }
      if (mappedHiddenIds.isNotEmpty()) {
        exerciseStore.bulkSetHidden(mappedHiddenIds, hidden = false)
      }

      val orderedDates = mappedRowsByDate.keys.sorted()
      send(ImportProgress(stage = ImportStage.REPLAYING, completedItems = 0, totalItems = orderedDates.size))

      var calibState = calibrationStore.getAllCalibrationState()
      val allBwRecords = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
      val timesByDate = plan.bundle.workoutTimes.groupBy { it.localDate }
      val commentsByDate = plan.bundle.workoutComments.groupBy { it.localDate }
      val supersetsByDate = plan.bundle.supersetGroups.groupBy { it.localDate }

      var importedCommitsCount = 0
      var importedSetsCount = 0
      var importedCommentsCount = 0
      var importedTimedSessionsCount = 0

      for ((dateIdx, date) in orderedDates.withIndex()) {
        coroutineContext.ensureActive()
        val outcome = FitNotesReplayHelper.replayDay(
          date = date,
          dayRows = mappedRowsByDate.getValue(date),
          dayTime = timesByDate[date]?.firstOrNull(),
          dayComments = commentsByDate[date].orEmpty(),
          daySupersets = supersetsByDate[date].orEmpty(),
          warmupRowKeys = plan.warmupRowKeys,
          allBwRecords = allBwRecords,
          existingCommits = existingCommits,
          exercisesById = exercisesById,
          versionsById = versionsById,
          calibState = calibState,
          currentSeason = currentSeason,
          offsetMin = offsetMin,
          zoneId = zoneId,
          zoneOffset = zoneOffset,
          prefs = prefs,
          commitStore = commitStore,
          branchTemplateStore = branchTemplateStore,
          recoveryStore = recoveryStore,
          derivedCacheStore = derivedCacheStore,
          ledgerStore = ledgerStore,
          capacityEngine = capacityEngine,
          calibrationEngine = calibrationEngine,
          xpLedgerEngine = xpLedgerEngine,
          config = config,
          presetsById = presetsById,
          exerciseMappings = plan.exerciseMappings,
        )
        calibState = outcome.updatedCalibration
        importedCommitsCount += 1
        importedSetsCount += outcome.setsCount
        importedCommentsCount += outcome.commentsCount
        if (outcome.hadTimedSession) importedTimedSessionsCount += 1

        send(
          ImportProgress(
            stage = ImportStage.REPLAYING,
            completedItems = dateIdx + 1,
            totalItems = orderedDates.size,
          ),
        )
      }

      calibrationStore.upsertCalibrationState(calibState)

      send(ImportProgress(stage = ImportStage.REBUILDING_CACHE))
      orderedDates.minOrNull()?.let { earliest ->
        recomputeDerivedCacheUseCase.recomputeFrom(earliest)
      }

      val coldStartAfter = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(
        commits = existingCommits,
        versionsById = versionsById,
        exercisesById = exercisesById,
        asOfDateInclusive = today,
      )
      val exitedColdStart = MajorMuscleGroup.entries.filter { m ->
        (coldStartBefore[m] ?: 0) < config.coldStartSessionThreshold &&
          (coldStartAfter[m] ?: 0) >= config.coldStartSessionThreshold
      }
      val totals = ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
      val lifetimeLvl = xpLedgerEngine.computeLevelFromXp(
        totals.athleteLifetimeXp.coerceAtLeast(0), LevelTrack.LIFETIME_ATHLETE, config,
      ).level
      val seasonalLvl = xpLedgerEngine.computeLevelFromXp(
        totals.athleteSeasonalXp.coerceAtLeast(0), LevelTrack.SEASONAL_ATHLETE, config,
      ).level

      send(
        ImportProgress(
          stage = ImportStage.COMPLETED,
          completedItems = orderedDates.size,
          totalItems = orderedDates.size,
          summaryCard = ImportSummaryCard(
            sourceFormat = plan.bundle.sourceFormat,
            importedCommitsCount = importedCommitsCount,
            importedSetsCount = importedSetsCount,
            importedCommentsCount = importedCommentsCount,
            importedBodyweightCount = importedBwCount,
            importedTimedSessionsCount = importedTimedSessionsCount,
            skippedDuplicatesCount = skippedDuplicates,
            ignoredNonBodyweightRowsCount = plan.bundle.ignoredNonBodyweightRowCount,
            musclesExitingColdStart = exitedColdStart,
            resultingLifetimeAthleteLevel = lifetimeLvl,
            resultingCurrentSeasonalAthleteLevel = seasonalLvl,
          ),
        ),
      )
    }
  }.buffer(Channel.RENDEZVOUS)
}
