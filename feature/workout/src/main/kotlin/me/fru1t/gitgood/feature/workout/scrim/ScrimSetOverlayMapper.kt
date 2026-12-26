package me.fru1t.gitgood.feature.workout.scrim

import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper

private const val MAX_PREDICTION_REACTIVE = 30

/**
 * Scrim-local mapper adapting [ExerciseScrimContext] + [ActiveDraftSetItem] to View 7 overlays
 * (`SetMetricEditorModal`, `SetAttributesPopover`, `SetNoteModal`) and `WorkoutSetMetricPair` text,
 * keeping `feature/workout/entry/` strictly untouched.
 */
internal object ScrimSetOverlayMapper {

  fun resolveOverlay(
    context: ExerciseScrimContext,
    target: ScrimOverlayTarget?,
  ): SetEntryOverlayState {
    if (target == null) return SetEntryOverlayState.None
    val setId = when (target) {
      is ScrimOverlayTarget.MetricEditor -> target.setId
      is ScrimOverlayTarget.AttributesPopover -> target.setId
      is ScrimOverlayTarget.NoteEditor -> target.setId
    }
    val set = context.todaySets.firstOrNull { it.setId == setId } ?: return SetEntryOverlayState.None
    val exerciseItem = toDraftExerciseItem(context)
    return when (target) {
      is ScrimOverlayTarget.MetricEditor -> SetEntryUiMapper.buildMetricEditor(
        set = set,
        exercise = exerciseItem,
        isCustomAchievedCompletion = target.isCustomAchievedCompletion,
        initialField = target.initialField,
      )
      is ScrimOverlayTarget.AttributesPopover -> SetEntryUiMapper.buildAttributesPopover(set, exerciseItem)
      is ScrimOverlayTarget.NoteEditor -> SetEntryUiMapper.buildNoteEditor(set, exerciseItem)
    }
  }

  fun toDraftExerciseItem(context: ExerciseScrimContext): ActiveDraftExerciseItem =
    ActiveDraftExerciseItem(
      draftExerciseId = context.draftExerciseId,
      exerciseId = context.exerciseId,
      exerciseVersionId = context.activeVersion.id,
      canonicalName = context.canonicalName,
      customSectionTitle = context.customSectionTitle,
      setupNotes = context.setupNotes,
      restSecondsEffective = context.draftRestSeconds,
      restSecondsOverride = context.draftRestSeconds,
      stationSnapshot = context.stationSnapshot,
      measurementProfile = context.activeVersion.measurementProfile,
      isBodyweightRelative = context.isBodyweightRelative,
      isCutShort = context.isCutShort,
      sets = context.todaySets,
    )

  fun mapTodaySet(
    item: ActiveDraftSetItem,
    displayNumber: Int,
    context: ExerciseScrimContext,
    unitSystem: UnitSystem,
  ): ScrimTodaySetUi {
    val profile = context.activeVersion.measurementProfile
    val activeAnchor = if (item.isCompleted) item.actualAnchor ?: item.plannedAnchor else item.plannedAnchor
    val activeReactive = if (item.isCompleted) item.actualReactive ?: item.plannedReactive else item.plannedReactive
    val anchorValStr = activeAnchor?.let(NumpadValidator::formatNumber) ?: "—"
    val anchorUnitStr = UnitFormatters.anchorUnitLabel(
      dimension = profile.anchorDimension,
      inputUnit = item.stationSnapshot.inputUnit,
      unitSystem = unitSystem,
    )
    val reactiveUnitStr = UnitFormatters.reactiveUnitLabel(profile.reactiveDimension, unitSystem)
    val reactiveValStr = formatReactiveValue(item)
    val achievedBox = formatAchievedBox(item)
    val anchorLabel = activeAnchor?.let { UnitFormatters.formatInputValue(it, item.stationSnapshot.inputUnit) } ?: "—"
    val reactiveLabel = if (reactiveValStr == "—") "—" else "$reactiveValStr $reactiveUnitStr"

    return ScrimTodaySetUi(
      setId = item.setId,
      displayNumber = displayNumber,
      isCompleted = item.isCompleted,
      anchorLabel = anchorLabel,
      reactiveLabel = reactiveLabel,
      anchorValueText = anchorValStr,
      anchorUnitText = anchorUnitStr,
      reactiveValueText = reactiveValStr,
      reactiveUnitText = reactiveUnitStr,
      achievedBoxLabel = achievedBox,
      isAnchorPinned = item.isAnchorPinned,
      isReactivePinned = item.isReactivePinned,
      isPrFlagged = item.isPrFlagged,
      wasSwapped = item.wasSwapped,
      isTooLightReactive = !item.isCompleted && (item.plannedReactive ?: 0) > MAX_PREDICTION_REACTIVE,
      effectiveLoadLabel = UnitFormatters.formatWeight(item.effectiveLoadPreviewSi, unitSystem),
      rawAnchorValue = activeAnchor,
      rawReactiveValue = activeReactive,
      isUnilateralSplit = item.isUnilateralSplit,
      leftReactive = item.actualReactiveLeft,
      rightReactive = item.actualReactiveRight,
      tagsLabel = ExerciseScrimContextMapper.buildTagsLabel(item.attributes, item.isPrFlagged, item.wasSwapped),
      attributes = item.attributes,
      note = item.note,
      liveAdjustmentLabel = item.liveAdjustmentChip?.let {
        "${UnitFormatters.formatInputValue(it.suggestedAnchor, item.stationSnapshot.inputUnit)} × ${it.suggestedReactive}"
      },
      liveAdjustmentReason = item.liveAdjustmentChip?.reason,
    )
  }

  private fun formatReactiveValue(set: ActiveDraftSetItem): String {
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

  private fun formatAchievedBox(set: ActiveDraftSetItem): String {
    if (set.isCompleted) {
      if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
        return "✓ ${set.actualReactiveLeft}/${set.actualReactiveRight}"
      }
      val r = set.actualReactive ?: set.plannedReactive ?: 0
      return "✓ $r"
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
}
