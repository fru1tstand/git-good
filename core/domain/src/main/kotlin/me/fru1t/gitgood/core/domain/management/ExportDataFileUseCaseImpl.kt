package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.DataFilePortabilityGateway
import me.fru1t.gitgood.core.contracts.settings.ExportDataFileUseCase
import me.fru1t.gitgood.core.contracts.settings.ExportReceipt
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.domain.analytics.AnalyticsSharedHelpers
import me.fru1t.gitgood.core.model.SoftConsolidationDismissal

/**
 * Snapshots all non-secret stores into a versioned [FullDataSnapshot] (strictly excluding API keys),
 * writes it via [DataFilePortabilityGateway], and updates `lastExportAtUtc` in [PreferencesStore]
 * (`ADR-010`, `View 30`).
 */
class ExportDataFileUseCaseImpl @Inject constructor(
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
  private val clockProvider: ClockProvider,
) : ExportDataFileUseCase {

  override suspend fun exportToUri(destUri: String): AppResult<ExportReceipt> {
    val nowUtc = clockProvider.nowUtcMillis()
    val today = clockProvider.currentLocalDate()

    val allExercises = exerciseStore.getAllExercises()
    val families = exerciseStore.observeFamilies().first()
    val versions = allExercises.flatMap { entry ->
      exerciseStore.getExerciseWithVersions(entry.exercise.uuid)?.versions
        ?: listOf(entry.activeVersion)
    }.distinctBy { it.id }
    val dismissedExIds = exerciseStore.observeConsolidationDismissals().first()
    val dismissals = dismissedExIds.map { exId ->
      SoftConsolidationDismissal(
        id = "dismiss_$exId",
        exerciseId = exId,
        suggestedCanonicalName = "",
        dismissedAtUtc = nowUtc,
      )
    }
    val stationPresets = exerciseStore.observeStationPresets().first()

    val branchesWithTemplates = branchTemplateStore.observeBranches().first()
    val standaloneTemplates = branchTemplateStore.observeStandaloneTemplates().first()
    val (allTemplates, baselines) = PortabilitySnapshotMapper.collectAllTemplatesAndBaselines(
      branchesTemplates = branchesWithTemplates.flatMap { it.templates },
      standaloneTemplates = standaloneTemplates,
      branchTemplateStore = branchTemplateStore,
    )
    val openCycles = branchesWithTemplates.mapNotNull {
      branchTemplateStore.getOpenCycle(it.branch.id)
    }
    val (cycles, cycleStates) = PortabilitySnapshotMapper.flattenOpenCycles(openCycles)

    val draftAgg = draftStore.getActiveDraft()
    val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val allSegments = allCommits.flatMap { it.segments }
    val allSections = allSegments.flatMap { it.sections }
    val allCommitExercises = allSections.flatMap { it.exercises }
    val allCommitSets = allCommitExercises.flatMap { it.sets }

    val ledgerEntries = AnalyticsSharedHelpers.loadAllLedgerEntries(ledgerStore)
    val achievements = ledgerStore.observeAchievements().first()
    val rewinds = ledgerStore.observeArchivedRewinds().first()
      .mapNotNull { ledgerStore.observeRewind(it.seasonId).first() }
    val bodyweightRecords = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
    val recoveryWindows = recoveryStore.observeAllWindows().first()
    val calib = calibrationStore.getAllCalibrationState()
    val dailySnapshots = derivedCacheStore.observeDailySnapshots(
      fromDate = LocalDate.of(1970, 1, 1),
      toDate = today.plusDays(1),
    ).first()
    val insights = derivedCacheStore.observeInsights().first()
    val charts = analyticsChartStore.observeAllCharts().first()
    val prefs = preferencesStore.getPreferences()

    val snapshot = FullDataSnapshot(
      schemaVersion = DataFilePortabilityGateway.CURRENT_SCHEMA_VERSION,
      exportedAtUtc = nowUtc,
      appVersion = APP_VERSION,
      exerciseFamilies = families,
      exercises = allExercises.map { it.exercise },
      exerciseVersions = versions,
      softConsolidationDismissals = dismissals,
      stationPresets = stationPresets,
      branches = branchesWithTemplates.map { it.branch },
      workoutTemplates = allTemplates.map { it.template },
      branchTemplateLinks = branchesWithTemplates.flatMap { b ->
        PortabilitySnapshotMapper.flattenBranchLinks(b.branch.id, b.templates)
      },
      templateItems = allTemplates.flatMap { it.items },
      branchCycles = cycles,
      cycleTemplateStates = cycleStates,
      drafts = listOfNotNull(draftAgg?.draft),
      draftSections = draftAgg?.sections.orEmpty().map { it.section },
      draftExercises = draftAgg?.sections.orEmpty().flatMap { s -> s.exercises.map { it.exercise } },
      draftSets = draftAgg?.sections.orEmpty().flatMap { s -> s.exercises.flatMap { it.sets } },
      draftMuscleSlots = draftAgg?.muscleSlots.orEmpty(),
      commits = allCommits.map { it.commit },
      commitSegments = allSegments.map { it.segment },
      commitSections = allSections.map { it.section },
      commitExercises = allCommitExercises.map { it.exercise },
      commitSets = allCommitSets,
      predictionTelemetry = emptyList(),
      ledgerEntries = ledgerEntries,
      achievementProgress = achievements,
      quarterlyRewindSnapshots = rewinds,
      bodyweightRecords = bodyweightRecords,
      recoveryWindows = recoveryWindows,
      exerciseCalibrations = calib.exerciseCalibrations,
      exerciseMuscleScales = calib.muscleScales,
      muscleStrengthIndices = calib.muscleStrengthIndices,
      templateMuscleBaselines = baselines,
      derivedDailySnapshots = dailySnapshots,
      customChartConfigs = charts,
      cachedInsights = insights,
      userPreferences = prefs,
    )

    val result = dataFilePortabilityGateway.writeDataFile(destUri, snapshot)
    if (result is AppResult.Ok) {
      preferencesStore.updatePreferences { it.copy(lastExportAtUtc = result.value.exportedAtUtc) }
    }
    return result
  }

  private companion object {
    const val APP_VERSION = "1.0.0"
  }
}
