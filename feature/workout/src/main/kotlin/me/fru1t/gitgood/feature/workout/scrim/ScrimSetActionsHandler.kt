package me.fru1t.gitgood.feature.workout.scrim

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.contracts.workout.UnilateralSplitPatch
import me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutOptimisticHelper
import me.fru1t.gitgood.feature.workout.canvas.PendingTargetPropagation
import me.fru1t.gitgood.feature.workout.canvas.TargetPropagationPromptUi
import me.fru1t.gitgood.feature.workout.entry.MetricEffortPreviewUi
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent

/**
 * Encapsulates set-row completions, View 7 overlay actions, attribute toggles, L/R unilateral
 * splitting, target propagation, and undo-delete mutations for [ExerciseScrimViewModel].
 */
internal class ScrimSetActionsHandler(
  private val mutateDraftUseCase: MutateDraftUseCase,
  private val completeSetUseCase: CompleteSetUseCase,
  private val timerServiceController: TimerServiceController,
  private val dispatchers: DispatcherProvider,
  private val scope: CoroutineScope,
  private val latestContext: () -> ExerciseScrimContext?,
  private val currentContent: () -> ExerciseScrimContent?,
  private val updateContent: ((ExerciseScrimContent) -> ExerciseScrimContent) -> Unit,
  private val setOverlayTarget: (ScrimOverlayTarget?) -> Unit,
  private val updateOverlayTarget: ((ScrimOverlayTarget?) -> ScrimOverlayTarget?) -> Unit = {},
  private val onPendingPropagationChanged: (PendingTargetPropagation?) -> Unit = {},
) {

  fun toggleSetComplete(setId: String) {
    val content = currentContent() ?: return
    val isCompleted = content.todayDraftSets.firstOrNull { it.setId == setId }?.isCompleted
      ?: content.todaySets.firstOrNull { it.setId == setId }?.isCompleted
      ?: return
    if (isCompleted) uncompleteSet(setId) else completeSetAsPlanned(setId)
  }

  fun completeSetAsPlanned(setId: String) {
    onPendingPropagationChanged(null)
    scope.launch(dispatchers.io) {
      when (val res = completeSetUseCase.completeAsPlanned(setId)) {
        is AppResult.Ok -> {
          val receipt = res.value
          if (receipt.triggeredDraftActivation) timerServiceController.startWorkoutTimer()
          receipt.restSecondsToStart?.let { timerServiceController.startRestTimer(it) }
        }
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
      }
    }
  }

  fun uncompleteSet(setId: String) {
    scope.launch(dispatchers.io) {
      when (val res = completeSetUseCase.uncomplete(setId)) {
        is AppResult.Ok -> Unit
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
      }
    }
  }

  fun openMetricEditor(setId: String, focusAnchor: Boolean, isCustomAchievedCompletion: Boolean) {
    onPendingPropagationChanged(null)
    setOverlayTarget(
      ScrimOverlayTarget.MetricEditor(
        setId = setId,
        isCustomAchievedCompletion = isCustomAchievedCompletion,
        initialField = if (focusAnchor) MetricTargetField.ANCHOR else MetricTargetField.REACTIVE,
      ),
    )
  }

  fun openAttributesPopover(setId: String) {
    setOverlayTarget(ScrimOverlayTarget.AttributesPopover(setId))
  }

  fun toggleUnilateralSplit(setId: String) {
    val set = latestContext()?.todaySets?.firstOrNull { it.setId == setId } ?: return
    val nextEnabled = !set.isUnilateralSplit
    val seedReactive = set.actualReactive ?: set.plannedReactive
    runMutation {
      mutateDraftUseCase.splitUnilateral(
        setId = setId,
        split = UnilateralSplitPatch(
          enabled = nextEnabled,
          leftReactive = if (nextEnabled) (set.actualReactiveLeft ?: seedReactive) else null,
          rightReactive = if (nextEnabled) (set.actualReactiveRight ?: seedReactive) else null,
        ),
      )
    }
  }

  fun handleSetEntryEvent(event: SetEntryUiEvent) {
    when (event) {
      SetEntryUiEvent.Dismiss -> setOverlayTarget(null)
      is SetEntryUiEvent.SaveMetrics -> saveMetrics(event)
      is SetEntryUiEvent.SavePlannedTarget -> savePlannedTarget(event)
      is SetEntryUiEvent.RequestEffortPreview -> requestEffortPreview(event)
      is SetEntryUiEvent.ToggleLrSplit -> toggleUnilateralSplit(event.setId)
      is SetEntryUiEvent.UpdateTargetZone -> runMutation {
        mutateDraftUseCase.editSetMetrics(
          event.setId,
          MetricPatch(targetZone = event.targetZone, clearTargetZone = event.targetZone == null),
        )
      }
      is SetEntryUiEvent.ToggleAttribute -> toggleSetAttribute(event.setId, event.attribute)
      is SetEntryUiEvent.ToggleCutShort -> runMutation {
        mutateDraftUseCase.setExerciseCutShort(event.draftExerciseId, event.cutShort)
      }
    }
  }

  fun toggleSetAttribute(setId: String, attribute: SetAttribute) {
    runMutation { mutateDraftUseCase.toggleSetAttribute(setId, attribute) }
  }

  fun deleteSet(setId: String) {
    onPendingPropagationChanged(null)
    scope.launch(dispatchers.io) {
      when (val res = mutateDraftUseCase.deleteSetWithUndo(setId)) {
        is AppResult.Ok -> updateContent { it.copy(pendingUndoToken = res.value, bannerMessage = "Set deleted") }
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
      }
    }
  }

  fun undoDeleteSet() {
    val token = currentContent()?.pendingUndoToken ?: return
    updateContent { it.copy(pendingUndoToken = null, bannerMessage = null) }
    runMutation { mutateDraftUseCase.restoreDeletedSet(token) }
  }

  private fun saveMetrics(event: SetEntryUiEvent.SaveMetrics) {
    scope.launch(dispatchers.io) {
      val result: AppResult<*> = if (event.isCustomAchievedCompletion) {
        if (event.targetZone != null || event.clearTargetZone) {
          mutateDraftUseCase.editSetMetrics(
            event.setId,
            MetricPatch(targetZone = event.targetZone, clearTargetZone = event.clearTargetZone),
          )
        }
        completeSetUseCase.completeWithCustom(
          setId = event.setId,
          actualAnchor = event.anchorValue,
          actualReactive = event.reactiveValue,
          actualReactiveLeft = event.leftReactive,
          actualReactiveRight = event.rightReactive,
        ).also { res ->
          if (res is AppResult.Ok) {
            if (res.value.triggeredDraftActivation) timerServiceController.startWorkoutTimer()
            res.value.restSecondsToStart?.let { timerServiceController.startRestTimer(it) }
          }
        }
      } else {
        val isCompleted = latestContext()?.todaySets?.firstOrNull { it.setId == event.setId }?.isCompleted == true
        val patch = if (isCompleted) {
          MetricPatch(
            actualAnchor = event.anchorValue,
            actualReactive = event.reactiveValue,
            actualReactiveLeft = event.leftReactive,
            actualReactiveRight = event.rightReactive,
            pinnedValues = event.pinnedValues,
            targetZone = event.targetZone,
            clearTargetZone = event.clearTargetZone,
          )
        } else {
          MetricPatch(
            plannedAnchor = event.anchorValue,
            plannedReactive = event.reactiveValue,
            actualReactiveLeft = event.leftReactive,
            actualReactiveRight = event.rightReactive,
            pinnedValues = event.pinnedValues,
            targetZone = event.targetZone,
            clearTargetZone = event.clearTargetZone,
          )
        }
        mutateDraftUseCase.editSetMetrics(event.setId, patch)
      }
      when (result) {
        is AppResult.Ok -> setOverlayTarget(null)
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(result.error))
      }
    }
  }

  private fun requestEffortPreview(event: SetEntryUiEvent.RequestEffortPreview) {
    scope.launch(dispatchers.io) {
      val res = mutateDraftUseCase.previewSetMetricForEffort(
        setId = event.setId,
        anchorOverride = event.anchorValue,
        reactiveOverride = event.reactiveValue,
        leftOverride = event.leftReactive,
        rightOverride = event.rightReactive,
        isAnchorManual = event.isAnchorManual,
        isReactiveManual = event.isReactiveManual,
      )
      if (res is AppResult.Ok) {
        val p = res.value
        updateOverlayTarget { target ->
          val editor = target as? ScrimOverlayTarget.MetricEditor
          if (editor != null && editor.setId == event.setId) {
            editor.copy(
              effortPreview = MetricEffortPreviewUi(
                requestId = event.requestId,
                anchor = p.anchor,
                reactive = p.reactive,
                leftReactive = p.leftReactive,
                rightReactive = p.rightReactive,
              ),
            )
          } else {
            target
          }
        }
      }
    }
  }

  private fun savePlannedTarget(event: SetEntryUiEvent.SavePlannedTarget) {
    scope.launch(dispatchers.io) {
      val result = mutateDraftUseCase.savePlannedSetTarget(
        setId = event.setId,
        anchor = event.anchorValue,
        reactive = event.reactiveValue,
        left = event.leftReactive,
        right = event.rightReactive,
        pinAnchor = event.pinAnchor,
        pinReactive = event.pinReactive,
        unpinAnchor = event.unpinAnchor,
        unpinReactive = event.unpinReactive,
      )
      when (result) {
        is AppResult.Ok -> {
          setOverlayTarget(null)
          val pending = if (event.pinAnchor || event.pinReactive) {
            val draftSnapshot = latestContext()?.let(ScrimSetOverlayMapper::toSyntheticDraftState)
            ActiveWorkoutOptimisticHelper.buildPendingPropagation(draftSnapshot, event)
          } else {
            null
          }
          onPendingPropagationChanged(pending)
        }
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(result.error))
      }
    }
  }

  fun applyTargetPropagation(pending: PendingTargetPropagation?) {
    if (pending == null) return
    onPendingPropagationChanged(null)
    runMutation {
      mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
        sourceSetId = pending.sourceSetId,
        anchor = pending.anchorValue,
        reactive = pending.reactiveValue,
        left = pending.leftReactive,
        right = pending.rightReactive,
        pinAnchor = pending.pinAnchor,
        pinReactive = pending.pinReactive,
      )
    }
  }

  fun dismissTargetPropagation() = onPendingPropagationChanged(null)

  companion object {
    fun resolvePropagationPrompt(
      ctx: ExerciseScrimContext,
      pending: PendingTargetPropagation?,
    ): TargetPropagationPromptUi? {
      if (pending == null) return null
      return ActiveWorkoutOptimisticHelper.resolvePropagationPrompt(
        draft = ScrimSetOverlayMapper.toSyntheticDraftState(ctx),
        pending = pending,
      )
    }
  }

  private fun runMutation(block: suspend () -> AppResult<*>) {
    scope.launch(dispatchers.io) {
      when (val res = block()) {
        is AppResult.Ok -> Unit
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
      }
    }
  }

  private fun showError(message: String) {
    updateContent { it.copy(bannerMessage = message) }
  }
}
