package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.SetCompletionReceipt
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Handles completing sets (as-planned or custom actuals) and un-completing sets:
 * transitions `DRAFT -> ACTIVE` on Set 1, checks PRs in canonical SI (`0.25 kg` epsilon),
 * enforces at-most-once auto-failure `[F]` inference, resequences out-of-order completed sets
 * to the bottom of the completed block, logs [PredictionTelemetry], fires Rest Timer on working
 * sets ONLY (never `[W]`), and runs [PredictionEngine.evaluateLiveAdjustment].
 */
class CompleteSetUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val commitStore: CommitStore,
  private val predictionEngine: PredictionEngine,
  private val completeSetHelper: CompleteSetHelper,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val timerServiceController: TimerServiceController,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : CompleteSetUseCase {

  override suspend fun completeAsPlanned(setId: String): AppResult<SetCompletionReceipt> =
    completeInternal(setId, null, null, null, null, usePlannedDefaults = true)

  override suspend fun completeWithCustom(
    setId: String,
    actualAnchor: Double?,
    actualReactive: Int?,
    actualReactiveLeft: Int?,
    actualReactiveRight: Int?,
  ): AppResult<SetCompletionReceipt> = completeInternal(
    setId = setId,
    actualAnchor = actualAnchor,
    actualReactive = actualReactive,
    actualReactiveLeft = actualReactiveLeft,
    actualReactiveRight = actualReactiveRight,
    usePlannedDefaults = false,
  )

  override suspend fun uncomplete(setId: String): AppResult<Unit> =
    withContext(dispatcherProvider.io) {
      val draftAgg = draftStore.getActiveDraft()
        ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
      val loc = DraftTransformHelpers.findSetLocation(draftAgg, setId)
        ?: return@withContext AppResult.Err(AppError.NotFound("DraftSet", setId))

      val nowUtc = clockProvider.nowUtcMillis()
      val updatedDraft = DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { set ->
        set.copy(isCompleted = false, completedAtUtc = null)
      }.let { d ->
        d.copy(
          draft = d.draft.copy(lastActivityAtUtc = nowUtc),
          sections = d.sections.mapIndexed { idx, secAgg ->
            if (idx == loc.sectionIndex) DraftTransformHelpers.resequenceSectionSets(secAgg) else secAgg
          },
        )
      }

      transactionRunner.inTransaction { draftStore.upsertDraft(updatedDraft) }
      AppResult.Ok(Unit)
    }

  private suspend fun completeInternal(
    setId: String,
    actualAnchor: Double?,
    actualReactive: Int?,
    actualReactiveLeft: Int?,
    actualReactiveRight: Int?,
    usePlannedDefaults: Boolean,
  ): AppResult<SetCompletionReceipt> = withContext(dispatcherProvider.io) {
    val draftAgg = draftStore.getActiveDraft()
      ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, setId)
      ?: return@withContext AppResult.Err(AppError.NotFound("DraftSet", setId))

    val targetSet = loc.set
    val draftEx = loc.exerciseAgg.exercise
    val catalog = exerciseStore.getAllExercises()
    val byExerciseId = catalog.associateBy { it.exercise.uuid }
    val byVersionId = catalog.associateBy { it.activeVersion.id }
    val exInfo = byVersionId[targetSet.exerciseVersionId] ?: byExerciseId[draftEx.exerciseId]
    val isBwRel = exInfo?.exercise?.isBodyweightRelative ?: false

    val resolvedAnchor = if (usePlannedDefaults) {
      targetSet.plannedAnchor ?: 0.0
    } else {
      actualAnchor ?: targetSet.plannedAnchor ?: 0.0
    }
    if (resolvedAnchor < 0.0 && !isBwRel) {
      return@withContext AppResult.Err(
        AppError.ValidationError("actualAnchor", "Anchor cannot be negative for non-relative exercise."),
      )
    }

    val resolvedLeft: Int?
    val resolvedRight: Int?
    val resolvedReactive: Int
    if (targetSet.isUnilateralSplit) {
      val fallbackR = actualReactive ?: targetSet.plannedReactive ?: 0
      resolvedLeft = actualReactiveLeft
        ?: (if (usePlannedDefaults) targetSet.plannedReactiveLeft else null)
        ?: targetSet.actualReactiveLeft
        ?: targetSet.plannedReactiveLeft
        ?: fallbackR
      resolvedRight = actualReactiveRight
        ?: (if (usePlannedDefaults) targetSet.plannedReactiveRight else null)
        ?: targetSet.actualReactiveRight
        ?: targetSet.plannedReactiveRight
        ?: fallbackR
      if (resolvedLeft < 0 || resolvedRight < 0) {
        return@withContext AppResult.Err(AppError.ValidationError("actualReactive", "Unilateral reps must be >= 0."))
      }
      resolvedReactive = actualReactive ?: ((resolvedLeft + resolvedRight) / 2)
    } else {
      resolvedLeft = null
      resolvedRight = null
      resolvedReactive = if (usePlannedDefaults) {
        targetSet.plannedReactive ?: 0
      } else {
        actualReactive ?: targetSet.plannedReactive ?: 0
      }
    }
    if (resolvedReactive < 0) {
      return@withContext AppResult.Err(AppError.ValidationError("actualReactive", "Reactive reps must be >= 0."))
    }

    val nowUtc = clockProvider.nowUtcMillis()
    val autoFailEval = DraftTransformHelpers.evaluateAutoFailure(
      set = targetSet,
      isCutShort = draftEx.isCutShort,
      actualReactive = resolvedReactive,
      actualReactiveLeft = resolvedLeft,
      actualReactiveRight = resolvedRight,
    )

    val completedSet = targetSet.copy(
      actualAnchor = resolvedAnchor,
      actualReactive = resolvedReactive,
      actualReactiveLeft = resolvedLeft,
      actualReactiveRight = resolvedRight,
      isCompleted = true,
      completedAtUtc = nowUtc,
      attributes = autoFailEval.attributes,
      autoFailureTriggered = autoFailEval.autoFailureTriggered,
    )

    val activatedDraft = draftAgg.draft.state == DraftState.DRAFT
    val nextDraftState = if (activatedDraft) DraftState.ACTIVE else draftAgg.draft.state
    val updatedDraft = DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { completedSet }.let { d ->
      d.copy(
        draft = d.draft.copy(
          state = nextDraftState,
          firstSetTimestampUtc = d.draft.firstSetTimestampUtc ?: nowUtc,
          lastActivityAtUtc = nowUtc,
          isEffortLocked = true,
        ),
        sections = d.sections.mapIndexed { idx, secAgg ->
          if (idx == loc.sectionIndex) {
            DraftTransformHelpers.resequenceSectionSets(secAgg, newlyCompletedSetId = setId)
          } else {
            secAgg
          }
        },
      )
    }

    val sideEffects = completeSetHelper.evaluatePrAndTelemetry(
      draftAgg = draftAgg,
      exerciseAgg = loc.exerciseAgg,
      completedSet = completedSet,
      exInfo = exInfo,
      byExerciseId = byExerciseId,
      nowUtc = nowUtc,
    )

    val restSeconds =
      draftEx.restSecondsOverride ?: exInfo?.exercise?.defaultRestSeconds ?: XpEconomyConfig.Default.fallbackRestSeconds

    transactionRunner.inTransaction {
      draftStore.upsertDraft(updatedDraft)
      sideEffects.telemetry?.let { commitStore.appendPredictionTelemetry(it) }
    }

    if (activatedDraft) {
      timerServiceController.startWorkoutTimer(draftAgg.draft.elapsedMs)
    }

    // Rest timer fires ONLY on working sets (never on [W] Warmup sets!).
    val startedRestSeconds = if (completedSet.attributes.isWorkingSet) {
      timerServiceController.startRestTimer(restSeconds)
      restSeconds
    } else {
      null
    }

    liveAdjustmentCache.removeChip(setId)
    val activeVersion = exInfo?.activeVersion
    val exerciseModel = exInfo?.exercise
    if (completedSet.attributes.isWorkingSet && !completedSet.attributes.finisher && activeVersion != null && exerciseModel != null) {
      val updatedExLoc = DraftTransformHelpers.findExerciseLocation(updatedDraft, draftEx.id)
      val remainingPlanned = updatedExLoc?.exerciseAgg?.sets?.filter { !it.isCompleted }.orEmpty()
      val chips = predictionEngine.evaluateLiveAdjustment(
        completedWorkingSet = completedSet,
        remainingPlannedSets = remainingPlanned,
        exercise = exerciseModel,
        activeVersion = activeVersion,
        exerciseCalibration = sideEffects.exCalibration,
        effortSlider = updatedDraft.draft.effortSlider,
      )
      liveAdjustmentCache.putChips(chips)
    }

    AppResult.Ok(
      SetCompletionReceipt(
        setId = setId,
        triggeredPrTypes = sideEffects.prFlags,
        triggeredAutoFailure = autoFailEval.didTriggerNow,
        restSecondsToStart = startedRestSeconds,
        triggeredDraftActivation = activatedDraft,
      ),
    )
  }
}
