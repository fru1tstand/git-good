package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.CopyCommitToDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.EffortLevelSpec

/**
 * Clones a historical [CommitAggregate] into a standalone `COPY` [DraftAggregate]
 * (`workoutTemplateId = null`), returning [AppError.Conflict] if an active draft exists and
 * `discardExistingDraft == false`.
 */
class CopyCommitToDraftUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val commitStore: CommitStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val finalizeSegmentUseCase: FinalizeSegmentUseCase,
  private val commitCopyHelper: CommitCopyHelper,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val deletedSetUndoBuffer: DeletedSetUndoBuffer,
  private val timerServiceController: TimerServiceController,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : CopyCommitToDraftUseCase {

  override suspend fun copy(
    commitId: String,
    discardExistingDraft: Boolean,
  ): AppResult<String> = withContext(dispatcherProvider.io) {
    val existing = draftStore.getActiveDraft()
    if (existing != null && !discardExistingDraft) {
      return@withContext AppResult.Err(
        AppError.Conflict(
          code = "ACTIVE_DRAFT_EXISTS",
          details = "Active draft '${existing.draft.id}' exists; pass discardExistingDraft=true to replace.",
        ),
      )
    }

    val commitAgg = commitStore.observeCommitDetail(commitId).firstOrNull()
      ?: return@withContext AppResult.Err(AppError.NotFound("Commit", commitId))

    val pendingSegments = commitStore.getPendingDebriefSegments()
    for (seg in pendingSegments) {
      val res = finalizeSegmentUseCase.finalize(seg.segmentId)
      if (res is AppResult.Err) return@withContext res
    }

    val templateId = commitAgg.segments.firstNotNullOfOrNull { it.segment.workoutTemplateId }
    val templateName = templateId?.let { branchTemplateStore.getTemplate(it)?.template?.name }
    val copiedDraft = commitCopyHelper.buildCopyDraftFromCommit(
      commitAgg = commitAgg,
      copiedFromTemplateName = templateName,
      effortSlider = commitAgg.segments.lastOrNull()?.segment?.effortSlider ?: EffortLevelSpec.DEFAULT,
      todayLocalDate = clockProvider.currentLocalDate(),
      nowUtc = clockProvider.nowUtcMillis(),
    )

    transactionRunner.inTransaction {
      if (existing != null) {
        draftStore.deleteDraft(existing.draft.id)
      }
      draftStore.upsertDraft(copiedDraft)
    }
    liveAdjustmentCache.clearAll()
    deletedSetUndoBuffer.clearAll()
    timerServiceController.stopAll()
    AppResult.Ok(copiedDraft.draft.id)
  }
}
