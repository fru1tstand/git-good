package me.fru1t.gitgood.core.domain.workout

import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.OriginType

/**
 * Instantiates a new active workout [Draft], strictly running the pre-start guard to finalize
 * any lingering `PENDING_DEBRIEF` segments before creating the Draft.
 */
class StartDraftUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val commitStore: CommitStore,
  private val finalizeSegmentUseCase: FinalizeSegmentUseCase,
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val recoveryStore: RecoveryStore,
  private val bodyweightStore: BodyweightStore,
  private val preferencesStore: PreferencesStore,
  private val templateBuilder: StartDraftTemplateBuilder,
  private val commitCopyHelper: CommitCopyHelper,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val deletedSetUndoBuffer: DeletedSetUndoBuffer,
  private val timerServiceController: TimerServiceController,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : StartDraftUseCase {

  override suspend fun start(source: LaunchSource, effortSlider: Int): AppResult<String> =
    withContext(dispatcherProvider.io) {
      // Pre-start guard: finalize every PENDING_DEBRIEF segment BEFORE instantiating the new Draft.
      val pendingSegments = commitStore.getPendingDebriefSegments()
      for (seg in pendingSegments) {
        val finalizeRes = finalizeSegmentUseCase.finalize(seg.segmentId)
        if (finalizeRes is AppResult.Err) return@withContext finalizeRes
      }

      val clampedEffort = EffortLevelSpec.clamp(effortSlider)
      val today = clockProvider.currentLocalDate()
      val nowUtc = clockProvider.nowUtcMillis()

      val builtResult = when (source) {
        is LaunchSource.BlankSlate -> AppResult.Ok(buildBlankDraft(clampedEffort, today, nowUtc))
        is LaunchSource.FromTemplate -> buildFromTemplate(source, clampedEffort, today, nowUtc)
        is LaunchSource.FromPlan -> {
          val ctx = loadPlanningContext(today)
          AppResult.Ok(
            templateBuilder.buildFromPlan(source.planProposal, source.originType, ctx, clampedEffort, today, nowUtc),
          )
        }
        is LaunchSource.FromCopyCommit -> buildFromCopyCommit(source.commitId, clampedEffort, today, nowUtc)
        is LaunchSource.FromMuscles -> AppResult.Ok(buildFromMuscles(source, clampedEffort, today, nowUtc))
      }

      val newDraft = when (builtResult) {
        is AppResult.Ok -> builtResult.value
        is AppResult.Err -> return@withContext builtResult
      }

      transactionRunner.inTransaction {
        draftStore.getActiveDraft()?.let { draftStore.deleteDraft(it.draft.id) }
        draftStore.upsertDraft(newDraft)
      }
      liveAdjustmentCache.clearAll()
      deletedSetUndoBuffer.clearAll()
      timerServiceController.stopAll()
      AppResult.Ok(newDraft.draft.id)
    }

  private fun buildBlankDraft(effort: Int, today: LocalDate, nowUtc: Long): DraftAggregate =
    DraftAggregate(
      draft = Draft(
        id = "draft_${UUID.randomUUID()}",
        state = DraftState.DRAFT,
        originType = OriginType.BLANK,
        originLocalDate = today,
        effortSlider = effort,
        startedAtUtc = nowUtc,
        lastActivityAtUtc = nowUtc,
      ),
      sections = emptyList(),
    )

  private fun buildFromMuscles(
    source: LaunchSource.FromMuscles,
    effort: Int,
    today: LocalDate,
    nowUtc: Long,
  ): DraftAggregate {
    val setsPerSlot = source.targetWorkingSetsPerSlot.coerceAtLeast(1)
    val slots = source.muscleIds.mapIndexed { idx, muscle ->
      DraftMuscleSlot(
        id = "mslot_${UUID.randomUUID()}",
        majorMuscleId = muscle,
        targetWorkingSets = setsPerSlot,
        sortOrder = idx,
      )
    }
    return DraftAggregate(
      draft = Draft(
        id = "draft_${UUID.randomUUID()}",
        state = DraftState.DRAFT,
        originType = OriginType.BLANK,
        originLocalDate = today,
        effortSlider = effort,
        startedAtUtc = nowUtc,
        lastActivityAtUtc = nowUtc,
      ),
      sections = emptyList(),
      muscleSlots = slots,
    )
  }

  private suspend fun buildFromTemplate(
    source: LaunchSource.FromTemplate,
    effort: Int,
    today: LocalDate,
    nowUtc: Long,
  ): AppResult<DraftAggregate> {
    val template = branchTemplateStore.getTemplate(source.templateId)
      ?: return AppResult.Err(AppError.NotFound("WorkoutTemplate", source.templateId))
    val ctx = loadPlanningContext(today)
    return AppResult.Ok(
      templateBuilder.buildFromTemplate(template, source.branchId, ctx, effort, today, nowUtc),
    )
  }

  private suspend fun buildFromCopyCommit(
    commitId: String,
    effort: Int,
    today: LocalDate,
    nowUtc: Long,
  ): AppResult<DraftAggregate> {
    val commitAgg = commitStore.observeCommitDetail(commitId).firstOrNull()
      ?: return AppResult.Err(AppError.NotFound("Commit", commitId))
    val templateId = commitAgg.segments.firstNotNullOfOrNull { it.segment.workoutTemplateId }
    val templateName = templateId?.let { branchTemplateStore.getTemplate(it)?.template?.name }
    return AppResult.Ok(
      commitCopyHelper.buildCopyDraftFromCommit(
        commitAgg = commitAgg,
        copiedFromTemplateName = templateName,
        effortSlider = effort,
        todayLocalDate = today,
        nowUtc = nowUtc,
      ),
    )
  }

  private suspend fun loadPlanningContext(today: LocalDate): DraftPlanningContext {
    val allExercises = exerciseStore.getAllExercises()
    val familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }
    val presetsById = WorkoutAnalyticsHelpers.loadPresetsById(exerciseStore)
    val prefs = preferencesStore.getPreferences()
    val windows = recoveryStore.getWindowsOverlapping(today, today)
    val snapshots = derivedCacheStore.getLatestSnapshots()
    return DraftPlanningContext(
      catalogById = allExercises.associateBy { it.exercise.uuid },
      catalogInputs = allExercises.map { CatalogExerciseInput(it.exercise, it.activeVersion) },
      familiesById = familiesById,
      presetsById = presetsById,
      unitSystem = prefs.unitSystem,
      deloadActive = WorkoutAnalyticsHelpers.isDeloadActive(windows, today),
      injuries = WorkoutAnalyticsHelpers.resolveInjuries(windows, today),
      freshness = WorkoutAnalyticsHelpers.freshnessMapFromSnapshots(snapshots),
      calib = calibrationStore.getAllCalibrationState(),
      commits = commitStore.getCommitsFromDate(today.minusDays(90)),
      bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(bodyweightStore, today),
    )
  }
}
