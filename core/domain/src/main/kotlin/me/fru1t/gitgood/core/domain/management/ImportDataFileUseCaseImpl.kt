package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.DataFileMeta
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.contracts.settings.ImportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.settings.RestoreReceipt
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.domain.analytics.AnalyticsSharedHelpers

/**
 * Inspects, validates, migrates, and overwrite-restores all non-secret Room/DataStore state from a
 * SAF JSON [FullDataSnapshot], stopping any active Draft/Timer while preserving existing Tink
 * API credentials (`ADR-010`, `View 30`).
 */
class ImportDataFileUseCaseImpl @Inject constructor(
  private val dataFilePortabilityGateway: DataFilePortabilityGateway,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val draftStore: DraftStore,
  private val commitStore: CommitStore,
  private val ledgerStore: LedgerStore,
  private val bodyweightStore: BodyweightStore,
  private val recoveryStore: RecoveryStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val analyticsChartStore: AnalyticsChartStore,
  private val preferencesStore: PreferencesStore,
  private val timerServiceController: TimerServiceController,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : ImportDataFileUseCase {

  override suspend fun inspectUri(srcUri: String): AppResult<DataFileMeta> =
    dataFilePortabilityGateway.inspectDataFile(srcUri)

  override suspend fun restoreOverwrite(srcUri: String): AppResult<RestoreReceipt> {
    val metaResult = dataFilePortabilityGateway.inspectDataFile(srcUri)
    if (metaResult is AppResult.Err) return metaResult
    val sourceSchemaVersion = (metaResult as AppResult.Ok).value.schemaVersion

    val readResult = dataFilePortabilityGateway.readAndMigrateDataFile(srcUri)
    if (readResult is AppResult.Err) return readResult
    val snapshot = (readResult as AppResult.Ok).value

    PortabilitySnapshotMapper.validateSnapshot(snapshot)?.let { return AppResult.Err(it) }

    timerServiceController.stopAll()

    val restoredAtUtc = clockProvider.nowUtcMillis()
    transactionRunner.inTransaction {
      clearExistingStores()
      restoreCatalog(snapshot)
      restorePlanning(snapshot)
      restoreWorkoutAndCommits(snapshot)
      restoreProgressionAndAnalytics(snapshot, restoredAtUtc)
      preferencesStore.updatePreferences { snapshot.userPreferences }

      val earliest = PortabilitySnapshotMapper.earliestCommitDate(snapshot)
        ?: clockProvider.currentLocalDate()
      recomputeDerivedCacheUseCase.recomputeFrom(earliest)
    }

    return AppResult.Ok(
      RestoreReceipt(
        sourceSchemaVersion = sourceSchemaVersion,
        migratedToSchemaVersion = snapshot.schemaVersion,
        restoredCommitCount = snapshot.commits.size,
        restoredExerciseCount = snapshot.exercises.size,
        restoredAtUtc = restoredAtUtc,
      ),
    )
  }

  private suspend fun clearExistingStores() {
    draftStore.getActiveDraft()?.let { draftStore.deleteDraft(it.draft.id) }
    for (commit in commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))) {
      commitStore.hardDeleteCommit(commit.commit.id)
    }
    for (branch in branchTemplateStore.observeBranches().first()) {
      branchTemplateStore.deleteBranch(branch.branch.id)
    }
    for (tpl in branchTemplateStore.observeStandaloneTemplates().first()) {
      branchTemplateStore.deleteTemplate(tpl.template.id)
    }
    for (ex in exerciseStore.getAllExercises()) {
      exerciseStore.deleteExercise(ex.exercise.uuid)
    }
    for (preset in exerciseStore.observeStationPresets().first()) {
      exerciseStore.deleteStationPreset(preset.id)
    }
    for (bw in AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)) {
      bodyweightStore.deleteRecord(bw.id)
    }
    for (window in recoveryStore.observeAllWindows().first()) {
      recoveryStore.deleteWindow(window.id)
    }
    for (chart in analyticsChartStore.observeAllCharts().first()) {
      analyticsChartStore.deleteChart(chart.id)
    }
  }

  private suspend fun restoreCatalog(snapshot: FullDataSnapshot) {
    val existingFamilies = exerciseStore.observeFamilies().first()
    val familyIdMap = LinkedHashMap<String, String>()
    for (fam in snapshot.exerciseFamilies) {
      val existing = existingFamilies.firstOrNull { it.id == fam.id }
        ?: existingFamilies.firstOrNull {
          it.name.equals(fam.name, ignoreCase = true) && it.reactiveDimension == fam.reactiveDimension
        }
      val resolved = existing ?: exerciseStore.createFamily(
        name = fam.name,
        primaryMuscle = fam.primaryMuscle,
        reactiveDimension = fam.reactiveDimension,
        defaultSubRegionShares = fam.defaultSubRegionShares,
      )
      familyIdMap[fam.id] = resolved.id
    }

    val versionsByEx = snapshot.exerciseVersions.groupBy { it.exerciseId }
    for (exercise in snapshot.exercises) {
      val orderedVersions = PortabilitySnapshotMapper.sortExerciseVersions(
        versions = versionsByEx[exercise.uuid].orEmpty(),
        activeVersionId = exercise.activeVersionId,
      )
      for (version in orderedVersions) {
        val mappedVersion = version.copy(familyId = familyIdMap[version.familyId] ?: version.familyId)
        exerciseStore.upsertExerciseAndVersion(exercise, mappedVersion)
      }
    }
    for (dismissal in snapshot.softConsolidationDismissals) {
      exerciseStore.dismissConsolidation(dismissal.exerciseId, dismissal.suggestedCanonicalName)
    }
    for (preset in snapshot.stationPresets) {
      exerciseStore.upsertStationPreset(preset)
    }
  }

  private suspend fun restorePlanning(snapshot: FullDataSnapshot) {
    val itemsByTpl = snapshot.templateItems.groupBy { it.templateId }
    for (tpl in snapshot.workoutTemplates) {
      branchTemplateStore.upsertTemplate(
        WorkoutTemplateWithItems(
          template = tpl,
          items = itemsByTpl[tpl.id].orEmpty().sortedBy { it.sortOrder },
        ),
      )
    }
    val linksByBranch = snapshot.branchTemplateLinks.groupBy { it.branchId }
    for (branch in snapshot.branches) {
      val orderedIds = linksByBranch[branch.id].orEmpty()
        .sortedBy { it.sortOrder }
        .map { it.templateId }
      branchTemplateStore.upsertBranch(branch, orderedIds)
    }
    val statesByCycle = snapshot.cycleTemplateStates.groupBy { it.cycleId }
    for (cycle in snapshot.branchCycles) {
      branchTemplateStore.upsertCycle(
        BranchCycleWithStates(
          cycle = cycle,
          templateStates = statesByCycle[cycle.id].orEmpty(),
        ),
      )
    }
    val baselinesByTpl = snapshot.templateMuscleBaselines.groupBy { it.templateId }
    for ((tplId, baselines) in baselinesByTpl) {
      branchTemplateStore.upsertTemplateMuscleBaselines(tplId, baselines)
    }
  }

  private suspend fun restoreWorkoutAndCommits(snapshot: FullDataSnapshot) {
    PortabilitySnapshotMapper.rebuildDraftAggregate(snapshot)?.let {
      draftStore.upsertDraft(it)
    }
    for (commitAgg in PortabilitySnapshotMapper.rebuildCommitAggregates(snapshot)) {
      commitStore.upsertCommitAggregate(commitAgg)
    }
    for (telemetry in snapshot.predictionTelemetry) {
      commitStore.appendPredictionTelemetry(telemetry)
    }
  }

  private suspend fun restoreProgressionAndAnalytics(
    snapshot: FullDataSnapshot,
    restoredAtUtc: Long,
  ) {
    val existingLedger = AnalyticsSharedHelpers.loadAllLedgerEntries(ledgerStore)
    val snapshotIds = snapshot.ledgerEntries.mapTo(HashSet()) { it.id }
    val existingIds = existingLedger.mapTo(HashSet()) { it.id }

    val offsets = existingLedger
      .filter { it.id !in snapshotIds && it.xpDelta != 0 }
      .map { entry ->
        entry.copy(
          id = "restore_offset_${entry.id}_${UUID.randomUUID().toString().take(6)}",
          createdAtUtc = restoredAtUtc,
          xpDelta = -entry.xpDelta,
          description = "Restore overwrite offset",
        )
      }
    val toAppend = offsets + snapshot.ledgerEntries.filter { it.id !in existingIds }
    ledgerStore.appendEntries(toAppend)

    ledgerStore.upsertAchievements(snapshot.achievementProgress)
    for (rewind in snapshot.quarterlyRewindSnapshots) {
      ledgerStore.upsertRewind(rewind)
    }
    for (bw in snapshot.bodyweightRecords) {
      bodyweightStore.upsertRecord(bw)
    }
    for (window in snapshot.recoveryWindows) {
      recoveryStore.upsertWindow(window)
    }
    calibrationStore.upsertCalibrationState(
      CalibrationSnapshot(
        exerciseCalibrations = snapshot.exerciseCalibrations,
        muscleScales = snapshot.exerciseMuscleScales,
        muscleStrengthIndices = snapshot.muscleStrengthIndices,
      ),
    )
    derivedCacheStore.replaceSnapshotsFrom(LocalDate.of(1970, 1, 1), snapshot.derivedDailySnapshots)
    derivedCacheStore.replaceInsights(snapshot.cachedInsights)
    for (chart in snapshot.customChartConfigs) {
      analyticsChartStore.upsertChart(chart)
    }
  }
}
