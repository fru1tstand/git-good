package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.ResolveStaleDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StaleAction
import me.fru1t.gitgood.core.contracts.workout.StaleResolution
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.DraftState

/**
 * Resolves a stale workout draft (`> 18h` inactive) atomically across all 4 View 2 options.
 */
class ResolveStaleDraftUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val bodyweightStore: BodyweightStore,
  private val preferencesStore: PreferencesStore,
  private val commitCopyHelper: CommitCopyHelper,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val deletedSetUndoBuffer: DeletedSetUndoBuffer,
  private val timerServiceController: TimerServiceController,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : ResolveStaleDraftUseCase {

  override suspend fun resolve(
    draftId: String,
    action: StaleAction,
  ): AppResult<StaleResolution> = withContext(dispatcherProvider.io) {
    val draftAgg = draftStore.getActiveDraft()
      ?: return@withContext AppResult.Err(AppError.NotFound("Draft", draftId))
    if (draftAgg.draft.id != draftId) {
      return@withContext AppResult.Err(AppError.NotFound("Draft", draftId))
    }

    val allSets = draftAgg.sections.flatMap { sec -> sec.exercises.flatMap { it.sets } }
    val loggedCount = allSets.count { it.isCompleted }
    val unloggedCount = allSets.count { !it.isCompleted }

    return@withContext when (action) {
      StaleAction.COMMIT_LOGGED_AND_COPY_REMAINING -> {
        if (loggedCount == 0 || unloggedCount == 0) {
          return@withContext AppResult.Err(
            AppError.ValidationError(
              field = "action",
              reason = "COMMIT_LOGGED_AND_COPY_REMAINING requires both logged and unlogged sets.",
            ),
          )
        }
        val catalogById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
        val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(
          bodyweightStore,
          draftAgg.draft.originLocalDate,
        )
        val prefs = preferencesStore.getPreferences()
        val templateName = draftAgg.draft.workoutTemplateId
          ?.let { branchTemplateStore.getTemplate(it)?.template?.name }
          ?: draftAgg.draft.copiedFromTemplateName

        val today = clockProvider.currentLocalDate()
        val nowUtc = clockProvider.nowUtcMillis()
        val copiedDraft = commitCopyHelper.buildCopyDraftFromRemaining(
          staleDraft = draftAgg,
          copiedFromTemplateName = templateName,
          todayLocalDate = today,
          nowUtc = nowUtc,
        )

        val pendingRef = transactionRunner.inTransaction {
          val (_, ref) = commitCopyHelper.persistCompletedSetsAsPendingDebrief(
            draftAgg = draftAgg,
            catalogByExerciseId = catalogById,
            bwEffKg = bwEffKg,
            defaultRestSeconds = prefs.defaultRestSeconds,
          )
          draftStore.upsertDraft(copiedDraft)
          ref
        }
        clearVolatileCachesAndTimers()
        AppResult.Ok(StaleResolution.CommittedWithDebrief(pendingRef, copiedDraftId = copiedDraft.draft.id))
      }

      StaleAction.COMMIT_LOGGED_ONLY -> {
        if (loggedCount == 0) {
          return@withContext AppResult.Err(
            AppError.ValidationError(
              field = "action",
              reason = "COMMIT_LOGGED_ONLY requires at least 1 logged set.",
            ),
          )
        }
        val catalogById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
        val bwEffKg = WorkoutAnalyticsHelpers.computeBodyweightEffKg(
          bodyweightStore,
          draftAgg.draft.originLocalDate,
        )
        val prefs = preferencesStore.getPreferences()

        val pendingRef = transactionRunner.inTransaction {
          val (_, ref) = commitCopyHelper.persistCompletedSetsAsPendingDebrief(
            draftAgg = draftAgg,
            catalogByExerciseId = catalogById,
            bwEffKg = bwEffKg,
            defaultRestSeconds = prefs.defaultRestSeconds,
          )
          draftStore.deleteDraft(draftId)
          ref
        }
        clearVolatileCachesAndTimers()
        AppResult.Ok(StaleResolution.CommittedWithDebrief(pendingRef, copiedDraftId = null))
      }

      StaleAction.CARRY_FORWARD_PLAN -> {
        if (loggedCount != 0) {
          return@withContext AppResult.Err(
            AppError.ValidationError(
              field = "action",
              reason = "CARRY_FORWARD_PLAN is only valid when 0 sets have been logged.",
            ),
          )
        }
        val today = clockProvider.currentLocalDate()
        val nowUtc = clockProvider.nowUtcMillis()
        val carriedDraft = draftAgg.copy(
          draft = draftAgg.draft.copy(
            state = DraftState.DRAFT,
            originLocalDate = today,
            startedAtUtc = nowUtc,
            lastActivityAtUtc = nowUtc,
            firstSetTimestampUtc = null,
            elapsedMs = 0L,
          ),
        )
        transactionRunner.inTransaction {
          draftStore.upsertDraft(carriedDraft)
        }
        clearVolatileCachesAndTimers()
        AppResult.Ok(StaleResolution.CarriedForward(draftId))
      }

      StaleAction.DISCARD -> {
        transactionRunner.inTransaction {
          draftStore.deleteDraft(draftId)
        }
        clearVolatileCachesAndTimers()
        AppResult.Ok(StaleResolution.Discarded)
      }
    }
  }

  private fun clearVolatileCachesAndTimers() {
    liveAdjustmentCache.clearAll()
    deletedSetUndoBuffer.clearAll()
    timerServiceController.stopAll()
  }
}
