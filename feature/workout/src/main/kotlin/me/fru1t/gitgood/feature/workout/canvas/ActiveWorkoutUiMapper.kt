package me.fru1t.gitgood.feature.workout.canvas

import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper
import me.fru1t.gitgood.feature.workout.footer.FooterUiMapper

/** Pure mapping and formatting helpers for View 5 (Active Workout Canvas). */
object ActiveWorkoutUiMapper {

  fun map(
    draft: ActiveDraftState?,
    timer: TimerSnapshot,
    unitSystem: UnitSystem,
    flags: CanvasInteractionFlags,
  ): ActiveWorkoutUiState {
    val effectiveDraft = draft?.let { ActiveWorkoutOptimisticHelper.applyOptimisticCompletions(it, flags) }
    val footer = FooterUiMapper.map(
      draft = effectiveDraft,
      timer = timer,
      isDrawerOpen = flags.isDrawerOpen,
      isPauseDialogVisible = flags.isPauseDialogVisible,
      isDiscardConfirmVisible = flags.isDiscardConfirmVisible,
      isCommitting = flags.isCommitting,
    )

    if (effectiveDraft == null) {
      return ActiveWorkoutUiState(
        loadState = UiLoadState.Empty(
          message = "No active workout draft found.",
          actionLabel = "Return to Hub",
        ),
        isBlankSlateDraft = false,
        footerState = footer,
        unitSystem = unitSystem,
        pendingUndoToken = flags.pendingUndoToken,
        statusMessage = flags.statusMessage,
      )
    }

    if (effectiveDraft.sections.isEmpty() && effectiveDraft.muscleSlots.isEmpty()) {
      return ActiveWorkoutUiState(
        loadState = UiLoadState.Empty(
          message = "Tap a muscle chip below to stage a slot or browse exercises.",
          actionLabel = "+ Add Exercise",
        ),
        isBlankSlateDraft = true,
        footerState = footer,
        unitSystem = unitSystem,
        pendingUndoToken = flags.pendingUndoToken,
        statusMessage = flags.statusMessage,
      )
    }

    val nextUncompletedSetId = effectiveDraft.sections
      .asSequence()
      .flatMap { it.plannedSets.asSequence() }
      .firstOrNull()
      ?.setId

    val unifiedCompleted = ActiveWorkoutMutationHelpers.buildUnifiedCompletedSets(effectiveDraft)
    val finishedForRir = effectiveDraft.sections
      .flatMap { it.exercises }
      .filter { ex -> (ex.sets.isNotEmpty() && ex.sets.all { it.isCompleted }) || ex.rirFeedback != null }
    val overlay = resolveOverlay(effectiveDraft, flags.overlayTarget, unitSystem)
    val targetPropagationPrompt = ActiveWorkoutTargetPropagationHelper.resolvePropagationPrompt(
      draft = effectiveDraft,
      pending = flags.pendingTargetPropagation,
    )

    return ActiveWorkoutUiState(
      loadState = UiLoadState.Success(
        ActiveWorkoutSuccessContent(
          draftId = effectiveDraft.draftId,
          draftState = effectiveDraft.state,
          copiedFromTemplateName = effectiveDraft.copiedFromTemplateName,
          effortSlider = effectiveDraft.effortSlider,
          isEffortLocked = effectiveDraft.isEffortLocked,
          effortCascadeToken = flags.effortCascadeToken,
          propagationPopEvent = flags.propagationPopEvent,
          setCountMode = effectiveDraft.setCountMode,
          hasManualPins = effectiveDraft.hasManualPins,
          sections = effectiveDraft.sections,
          muscleSlots = effectiveDraft.muscleSlots,
          unifiedCompletedSets = unifiedCompleted,
          finishedExercisesForRir = finishedForRir,
          synergistPreFatigueWarnings = effectiveDraft.synergistPreFatigueWarnings,
          missingBodyweightForRelativeExercise = effectiveDraft.missingBodyweightForRelativeExercise,
          nextUncompletedSetId = nextUncompletedSetId,
          completedSetRowsCount = effectiveDraft.completedSetRowsCount,
          totalSetRowsCount = effectiveDraft.totalSetRowsCount,
          showDoneButton = effectiveDraft.showDoneButton,
          targetPropagationPrompt = targetPropagationPrompt,
        ),
      ),
      isBlankSlateDraft = false,
      footerState = footer,
      entryOverlay = overlay,
      unitSystem = unitSystem,
      pendingUndoToken = flags.pendingUndoToken,
      statusMessage = flags.statusMessage,
    )
  }

  fun resolveOverlay(
    draft: ActiveDraftState,
    target: OverlayTarget?,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): SetEntryOverlayState {
    if (target == null) return SetEntryOverlayState.None
    val pair = when (target) {
      is OverlayTarget.MetricEditor -> findSetAndExercise(draft, target.setId)
      is OverlayTarget.AttributesPopover -> findSetAndExercise(draft, target.setId)
    } ?: return SetEntryOverlayState.None

    val (set, exercise) = pair
    return when (target) {
      is OverlayTarget.MetricEditor -> SetEntryUiMapper.buildMetricEditor(
        set = set,
        exercise = exercise,
        isCustomAchievedCompletion = target.isCustomAchievedCompletion,
        initialField = target.initialField,
        unitSystem = unitSystem,
        bwEffKg = draft.bwEffKg,
        isEffortLocked = draft.isEffortLocked,
        effortSlider = draft.effortSlider,
        effortPreview = target.effortPreview,
      )
      is OverlayTarget.AttributesPopover -> SetEntryUiMapper.buildAttributesPopover(set, exercise)
    }
  }

  fun findSetAndExercise(
    draft: ActiveDraftState,
    setId: String,
  ): Pair<ActiveDraftSetItem, ActiveDraftExerciseItem>? {
    for (section in draft.sections) {
      for (exercise in section.exercises) {
        val set = exercise.sets.firstOrNull { it.setId == setId }
        if (set != null) return set to exercise
      }
    }
    return null
  }

  fun formatAnchorText(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): String = ActiveWorkoutFormatters.formatAnchorText(set, exercise, unitSystem)

  fun formatReactiveText(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    isEffortLocked: Boolean = true,
  ): String = ActiveWorkoutFormatters.formatReactiveText(set, exercise, isEffortLocked)

  fun formatAnchorValueOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem? = null,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): String = ActiveWorkoutFormatters.formatAnchorValueOnly(set, exercise, unitSystem)

  fun formatAnchorUnitOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): String {
    if (exercise.bodyweightFraction > 0.0 &&
      exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
    ) {
      val raw = if (set.isCompleted) set.actualAnchor ?: set.plannedAnchor else set.plannedAnchor
      if (raw == null || abs(raw) < 0.005) return ""
    }
    return SetEntryUiMapper.anchorUnitLabel(
      dimension = exercise.measurementProfile.anchorDimension,
      inputUnit = set.stationSnapshot.inputUnit,
      unitSystem = unitSystem,
      preferredSpeedUnit = exercise.preferredSpeedUnit,
    )
  }

  fun formatReactiveValueOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem? = null,
    isEffortLocked: Boolean = true,
  ): String = ActiveWorkoutFormatters.formatReactiveValueOnly(set, exercise, isEffortLocked)

  fun formatReactiveUnitOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    isEffortLocked: Boolean = true,
  ): String = ActiveWorkoutFormatters.formatReactiveUnitOnly(set, exercise, isEffortLocked)

  fun formatAchievedBoxLabel(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem? = null,
    isEffortLocked: Boolean = true,
  ): String = ActiveWorkoutFormatters.formatAchievedBoxLabel(set, exercise, isEffortLocked)

  fun formatEffectiveLoadPreview(
    effectiveLoadPreviewSi: Double,
    perSideEffectiveLoadPreviewSi: Double? = null,
    unitSystem: UnitSystem,
    anchorDimension: AnchorDimension,
  ): String? = ActiveWorkoutFormatters.formatEffectiveLoadPreview(
    effectiveLoadPreviewSi, perSideEffectiveLoadPreviewSi, unitSystem, anchorDimension,
  )

  fun formatAttributeTags(set: ActiveDraftSetItem): String =
    ActiveWorkoutFormatters.formatAttributeTags(set)
}
