package me.fru1t.gitgood.feature.workout.canvas

import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper
import me.fru1t.gitgood.feature.workout.footer.FooterUiMapper

/** Internal overlay target tracked by [ActiveWorkoutViewModel]. */
sealed interface OverlayTarget {
  data class MetricEditor(
    val setId: String,
    val isCustomAchievedCompletion: Boolean,
    val initialField: MetricTargetField,
  ) : OverlayTarget

  data class AttributesPopover(val setId: String) : OverlayTarget

  data class NoteEditor(val setId: String) : OverlayTarget
}

/** Internal ephemeral UI flags combined with domain streams. */
data class CanvasInteractionFlags(
  val isDrawerOpen: Boolean = false,
  val isPauseDialogVisible: Boolean = false,
  val isDiscardConfirmVisible: Boolean = false,
  val isCommitting: Boolean = false,
  val pendingUndoToken: UndoToken? = null,
  val statusMessage: String? = null,
  val overlayTarget: OverlayTarget? = null,
)

/** Pure mapping and formatting helpers for View 5 (Active Workout Canvas). */
object ActiveWorkoutUiMapper {

  private const val MAX_PREDICTION_REACTIVE = 30

  fun map(
    draft: ActiveDraftState?,
    timer: TimerSnapshot,
    unitSystem: UnitSystem,
    flags: CanvasInteractionFlags,
  ): ActiveWorkoutUiState {
    val footer = FooterUiMapper.map(
      draft = draft,
      timer = timer,
      isDrawerOpen = flags.isDrawerOpen,
      isPauseDialogVisible = flags.isPauseDialogVisible,
      isDiscardConfirmVisible = flags.isDiscardConfirmVisible,
      isCommitting = flags.isCommitting,
    )

    if (draft == null) {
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

    if (draft.sections.isEmpty() && draft.muscleSlots.isEmpty()) {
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

    val nextUncompletedSetId = draft.sections
      .asSequence()
      .flatMap { it.plannedSets.asSequence() }
      .firstOrNull()
      ?.setId

    val unifiedCompleted = ActiveWorkoutMutationHelpers.buildUnifiedCompletedSets(draft)
    val finishedForRir = draft.sections
      .flatMap { it.exercises }
      .filter { ex -> (ex.sets.isNotEmpty() && ex.sets.all { it.isCompleted }) || ex.rirFeedback != null }
    val overlay = resolveOverlay(draft, flags.overlayTarget)

    return ActiveWorkoutUiState(
      loadState = UiLoadState.Success(
        ActiveWorkoutSuccessContent(
          draftId = draft.draftId,
          draftState = draft.state,
          copiedFromTemplateName = draft.copiedFromTemplateName,
          effortSlider = draft.effortSlider,
          setCountMode = draft.setCountMode,
          hasManualPins = draft.hasManualPins,
          sections = draft.sections,
          muscleSlots = draft.muscleSlots,
          unifiedCompletedSets = unifiedCompleted,
          finishedExercisesForRir = finishedForRir,
          synergistPreFatigueWarnings = draft.synergistPreFatigueWarnings,
          missingBodyweightForRelativeExercise = draft.missingBodyweightForRelativeExercise,
          nextUncompletedSetId = nextUncompletedSetId,
          completedSetRowsCount = draft.completedSetRowsCount,
          totalSetRowsCount = draft.totalSetRowsCount,
          showDoneButton = draft.showDoneButton,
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
  ): SetEntryOverlayState {
    if (target == null) return SetEntryOverlayState.None
    val pair = when (target) {
      is OverlayTarget.MetricEditor -> findSetAndExercise(draft, target.setId)
      is OverlayTarget.AttributesPopover -> findSetAndExercise(draft, target.setId)
      is OverlayTarget.NoteEditor -> findSetAndExercise(draft, target.setId)
    } ?: return SetEntryOverlayState.None

    val (set, exercise) = pair
    return when (target) {
      is OverlayTarget.MetricEditor -> SetEntryUiMapper.buildMetricEditor(
        set = set,
        exercise = exercise,
        isCustomAchievedCompletion = target.isCustomAchievedCompletion,
        initialField = target.initialField,
      )
      is OverlayTarget.AttributesPopover -> SetEntryUiMapper.buildAttributesPopover(set, exercise)
      is OverlayTarget.NoteEditor -> SetEntryUiMapper.buildNoteEditor(set, exercise)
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
  ): String {
    val raw = if (set.isCompleted) {
      set.actualAnchor ?: set.plannedAnchor
    } else {
      set.plannedAnchor
    }
    if (raw == null) return "—"
    val unit = SetEntryUiMapper.anchorUnitLabel(
      exercise.measurementProfile.anchorDimension,
      set.stationSnapshot.inputUnit,
    )
    return "${NumpadValidator.formatNumber(raw)} $unit"
  }

  fun formatReactiveText(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
  ): String {
    val unit = SetEntryUiMapper.reactiveUnitLabel(exercise.measurementProfile.reactiveDimension)
    if (set.isCompleted) {
      if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
        return "L ${set.actualReactiveLeft} / R ${set.actualReactiveRight} $unit"
      }
      val r = set.actualReactive ?: set.plannedReactive ?: 0
      return "$r $unit"
    }
    val planned = set.plannedReactive
    return when {
      planned == null -> "— $unit"
      planned > MAX_PREDICTION_REACTIVE -> "∞ $unit"
      set.isUnilateralSplit -> "L $planned / R $planned $unit"
      else -> "$planned $unit"
    }
  }

  fun formatAnchorValueOnly(set: ActiveDraftSetItem): String {
    val raw = if (set.isCompleted) {
      set.actualAnchor ?: set.plannedAnchor
    } else {
      set.plannedAnchor
    }
    return raw?.let(NumpadValidator::formatNumber) ?: "—"
  }

  fun formatAnchorUnitOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
  ): String = SetEntryUiMapper.anchorUnitLabel(
    exercise.measurementProfile.anchorDimension,
    set.stationSnapshot.inputUnit,
  )

  fun formatReactiveValueOnly(set: ActiveDraftSetItem): String {
    if (set.isCompleted) {
      if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
        return "${set.actualReactiveLeft}/${set.actualReactiveRight}"
      }
      return (set.actualReactive ?: set.plannedReactive ?: 0).toString()
    }
    val planned = set.plannedReactive
    return when {
      planned == null -> "—"
      planned > MAX_PREDICTION_REACTIVE -> "∞"
      set.isUnilateralSplit -> {
        val left = set.plannedReactiveLeft ?: set.actualReactiveLeft ?: planned
        val right = set.plannedReactiveRight ?: set.actualReactiveRight ?: planned
        "$left/$right"
      }
      else -> planned.toString()
    }
  }

  fun formatReactiveUnitOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
  ): String {
    val planned = set.plannedReactive
    if (!set.isCompleted && planned != null && planned > MAX_PREDICTION_REACTIVE) {
      return "heavier!"
    }
    if (set.isUnilateralSplit) return "L / R"
    return SetEntryUiMapper.reactiveUnitLabel(exercise.measurementProfile.reactiveDimension)
  }

  fun formatAchievedBoxLabel(set: ActiveDraftSetItem): String {
    if (set.isCompleted) {
      return if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
        "✓ ${set.actualReactiveLeft}/${set.actualReactiveRight}"
      } else {
        "✓ ${set.actualReactive ?: set.plannedReactive ?: 0}"
      }
    }
    val planned = set.plannedReactive
    return when {
      planned == null -> "—"
      planned > MAX_PREDICTION_REACTIVE -> "∞"
      else -> "$planned"
    }
  }

  fun formatEffectiveLoadPreview(
    effectiveLoadPreviewSi: Double,
    unitSystem: UnitSystem,
    anchorDimension: AnchorDimension,
  ): String? {
    if (anchorDimension != AnchorDimension.LOAD) return null
    val clamped = effectiveLoadPreviewSi.coerceAtLeast(0.0)
    return "Eff: ${UnitFormatters.formatWeight(clamped, unitSystem)}"
  }

  fun formatAttributeTags(set: ActiveDraftSetItem): String {
    val tags = buildList {
      if (set.attributes.warmup) add("[W]")
      if (set.attributes.dropSet) add("[D]")
      if (set.attributes.failure) add("[F]")
      if (set.attributes.finisher) add("Finisher")
      if (set.attributes.restPause) add("[RP]")
    }
    return if (tags.isEmpty()) "+ Tags" else tags.joinToString(" ")
  }
}
