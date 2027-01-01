package me.fru1t.gitgood.feature.workout.scrim

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.workout.canvas.WorkoutSetRowCallbacks
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper

/**
 * Scrim-local mapper adapting [ExerciseScrimContext] + [ActiveDraftSetItem] to View 7 overlays
 * (`SetMetricEditorModal`, `SetAttributesPopover`) and unified set-row callbacks.
 */
internal object ScrimSetOverlayMapper {

  fun buildSetRowCallbacks(onEvent: (ExerciseScrimUiEvent) -> Unit): WorkoutSetRowCallbacks =
    WorkoutSetRowCallbacks(
      onCompleteAsPlanned = { onEvent(ExerciseScrimUiEvent.CompleteSetAsPlanned(it)) },
      onUncomplete = { onEvent(ExerciseScrimUiEvent.UncompleteSet(it)) },
      onOpenCustomAchieved = {
        onEvent(ExerciseScrimUiEvent.OpenMetricEditor(it, focusAnchor = false, isCustomAchievedCompletion = true))
      },
      onOpenInlineMetricEditor = { setId, focusAnchor ->
        onEvent(ExerciseScrimUiEvent.OpenMetricEditor(setId, focusAnchor = focusAnchor, isCustomAchievedCompletion = false))
      },
      onOpenAttributes = { onEvent(ExerciseScrimUiEvent.OpenAttributesPopover(it)) },
      onToggleUnilateralSplit = { onEvent(ExerciseScrimUiEvent.ToggleUnilateralSplit(it)) },
      onDeleteSet = { onEvent(ExerciseScrimUiEvent.DeleteSet(it)) },
      onApplyLiveAdjustment = { onEvent(ExerciseScrimUiEvent.ApplyLiveAdjustment(it)) },
      onDismissLiveAdjustment = { onEvent(ExerciseScrimUiEvent.DismissLiveAdjustment(it)) },
      onApplyTargetPropagation = { onEvent(ExerciseScrimUiEvent.ApplyTargetPropagation) },
      onDismissTargetPropagation = { onEvent(ExerciseScrimUiEvent.DismissTargetPropagation) },
      onMoveSet = null,
      onExerciseHeaderClick = null,
    )

  fun resolveOverlay(
    context: ExerciseScrimContext,
    target: ScrimOverlayTarget?,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): SetEntryOverlayState {
    if (target == null) return SetEntryOverlayState.None
    val setId = when (target) {
      is ScrimOverlayTarget.MetricEditor -> target.setId
      is ScrimOverlayTarget.AttributesPopover -> target.setId
    }
    val set = context.todaySets.firstOrNull { it.setId == setId } ?: return SetEntryOverlayState.None
    val exerciseItem = toDraftExerciseItem(context)
    return when (target) {
      is ScrimOverlayTarget.MetricEditor -> SetEntryUiMapper.buildMetricEditor(
        set = set,
        exercise = exerciseItem,
        isCustomAchievedCompletion = target.isCustomAchievedCompletion,
        initialField = target.initialField,
        unitSystem = unitSystem,
        bwEffKg = context.bwEffKg,
        isEffortLocked = context.isEffortLocked,
        effortSlider = context.effortSlider,
        effortPreview = target.effortPreview,
      )
      is ScrimOverlayTarget.AttributesPopover -> SetEntryUiMapper.buildAttributesPopover(set, exerciseItem)
    }
  }

  fun toSyntheticDraftState(ctx: ExerciseScrimContext): ActiveDraftState {
    val exItem = toDraftExerciseItem(ctx)
    val section = ActiveDraftSectionItem(
      sectionId = "scrim_${ctx.draftExerciseId}",
      sortOrder = 0,
      isSupersetGroup = false,
      exercises = listOf(exItem),
      completedSets = ctx.todaySets.filter { it.isCompleted },
      plannedSets = ctx.todaySets.filter { !it.isCompleted },
    )
    return ActiveDraftState(
      draftId = "scrim_${ctx.draftExerciseId}",
      state = DraftState.ACTIVE,
      originType = OriginType.BLANK,
      originLocalDate = LocalDate.MIN,
      effortSlider = ctx.effortSlider,
      isEffortLocked = ctx.isEffortLocked,
      completedSetRowsCount = section.completedSets.size,
      totalSetRowsCount = ctx.todaySets.size,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(section),
    )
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
      defaultLoadMode = context.defaultLoadMode,
      bodyweightFraction = context.bodyweightFraction,
      targetZone = context.targetZone,
      isCutShort = context.isCutShort,
      sets = context.todaySets,
      preferredSpeedUnit = context.preferredSpeedUnit,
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
    val anchorValStr = formatAnchorValueText(
      activeAnchor, context.bodyweightFraction, profile, unitSystem, context.preferredSpeedUnit,
    )
    val anchorUnitStr = if (context.bodyweightFraction > 0.0 &&
      profile.anchorDimension == AnchorDimension.WEIGHT &&
      (activeAnchor == null || abs(activeAnchor) < 0.005)
    ) {
      ""
    } else {
      UnitFormatters.anchorUnitLabel(
        profile.anchorDimension, item.stationSnapshot.inputUnit, unitSystem, context.preferredSpeedUnit,
      )
    }
    val isInfinity = !item.isCompleted &&
      item.plannedReactive != null &&
      ReactiveScaling.isReactiveInfinity(item.plannedReactive!!, profile)
    val reactiveUnitStr = if (isInfinity) {
      "heavier!"
    } else if (item.isUnilateralSplit) {
      "L:R"
    } else {
      SetEntryUiMapper.reactiveUnitLabel(profile.reactiveDimension)
    }
    val reactiveValStr = formatReactiveValue(item, profile)
    val achievedBox = formatAchievedBox(item, profile)
    val resolvedAnchorForLabel = activeAnchor ?: if (profile.anchorDimension != AnchorDimension.SPEED) 0.0 else null
    val anchorLabel = resolvedAnchorForLabel?.let {
      if (context.bodyweightFraction > 0.0 && profile.anchorDimension == AnchorDimension.WEIGHT) {
        UnitFormatters.formatBodyweightAnchorFull(it, context.bodyweightFraction, item.stationSnapshot.inputUnit)
      } else {
        null
      } ?: UnitFormatters.formatAnchorValue(
        it, profile, item.stationSnapshot.inputUnit, unitSystem, context.preferredSpeedUnit,
      )
    } ?: "—"
    val reactiveLabel = if (reactiveValStr == "—") "—" else "$reactiveValStr $reactiveUnitStr"
    val effectiveLoadLabel = formatDualEffectiveLoad(item, unitSystem)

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
      isTooLightReactive = isInfinity,
      effectiveLoadLabel = effectiveLoadLabel,
      rawAnchorValue = activeAnchor,
      rawReactiveValue = activeReactive,
      isUnilateralSplit = item.isUnilateralSplit,
      leftReactive = item.actualReactiveLeft,
      rightReactive = item.actualReactiveRight,
      tagsLabel = ExerciseScrimContextMapper.buildTagsLabel(item.attributes, item.isPrFlagged, item.wasSwapped),
      attributes = item.attributes,
      liveAdjustmentLabel = item.liveAdjustmentChip?.let { chip ->
        val adjAnchor = UnitFormatters.formatAnchorValue(
          chip.suggestedAnchor, profile, item.stationSnapshot.inputUnit, unitSystem, context.preferredSpeedUnit,
        )
        val adjReactive = when {
          ReactiveScaling.isReactiveInfinity(chip.suggestedReactive, profile) -> "∞"
          profile.reactiveDimension == ReactiveDimension.DURATION ->
            UnitFormatters.formatDurationMmSs(chip.suggestedReactive)
          else -> chip.suggestedReactive.toString()
        }
        "$adjAnchor × $adjReactive"
      },
      liveAdjustmentReason = item.liveAdjustmentChip?.reason,
    )
  }

  private fun formatDualEffectiveLoad(
    item: ActiveDraftSetItem,
    unitSystem: UnitSystem,
  ): String {
    val total = item.effectiveLoadPreviewSi.coerceAtLeast(0.0)
    val totalLabel = UnitFormatters.formatWeight(total, unitSystem)
    val perSide = item.perSideEffectiveLoadPreviewSi?.coerceAtLeast(0.0)
    return if (perSide != null && abs(perSide - total) > 0.05) {
      "$totalLabel (${UnitFormatters.formatWeight(perSide, unitSystem)}/side)"
    } else {
      totalLabel
    }
  }

  private fun formatAnchorValueText(
    anchor: Double?,
    bodyweightFraction: Double,
    profile: MeasurementProfile,
    unitSystem: UnitSystem,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): String {
    if (anchor == null) {
      if (bodyweightFraction > 0.0 && profile.anchorDimension == AnchorDimension.WEIGHT) {
        return UnitFormatters.formatBodyweightAnchorValue(0.0, bodyweightFraction) ?: "BW"
      }
      return if (profile.anchorDimension == AnchorDimension.SPEED) "—" else "0"
    }
    if (bodyweightFraction > 0.0 && profile.anchorDimension == AnchorDimension.WEIGHT) {
      UnitFormatters.formatBodyweightAnchorValue(anchor, bodyweightFraction)?.let { return it }
    }
    return when (profile.anchorDimension) {
      AnchorDimension.SPEED -> UnitFormatters.formatSpeedValue(anchor, unitSystem, preferredSpeedUnit)
      AnchorDimension.DURATION -> UnitFormatters.formatDurationMmSs(anchor.roundToInt())
      else -> NumpadValidator.formatNumber(anchor)
    }
  }

  private fun formatSingleReactive(value: Int, dim: ReactiveDimension): String =
    if (dim == ReactiveDimension.DURATION) UnitFormatters.formatDurationMmSs(value) else value.toString()

  private fun resolveCompletedSplitPair(set: ActiveDraftSetItem): Pair<Int, Int>? {
    if (!set.isUnilateralSplit) return null
    val fallback = set.actualReactive ?: set.plannedReactive ?: 0
    val left = set.actualReactiveLeft ?: set.plannedReactiveLeft ?: fallback
    val right = set.actualReactiveRight ?: set.plannedReactiveRight ?: fallback
    return left to right
  }

  private fun formatReactiveValue(set: ActiveDraftSetItem, profile: MeasurementProfile): String {
    val dim = profile.reactiveDimension
    if (set.isCompleted) {
      resolveCompletedSplitPair(set)?.let { (left, right) ->
        return "${formatSingleReactive(left, dim)}:${formatSingleReactive(right, dim)}"
      }
      return formatSingleReactive(set.actualReactive ?: set.plannedReactive ?: 0, dim)
    }
    val planned = set.plannedReactive ?: return "—"
    return when {
      ReactiveScaling.isReactiveInfinity(planned, profile) -> "∞"
      set.isUnilateralSplit -> {
        val left = set.plannedReactiveLeft ?: set.actualReactiveLeft ?: planned
        val right = set.plannedReactiveRight ?: set.actualReactiveRight ?: planned
        "${formatSingleReactive(left, dim)}:${formatSingleReactive(right, dim)}"
      }
      else -> formatSingleReactive(planned, dim)
    }
  }

  private fun formatAchievedBox(set: ActiveDraftSetItem, profile: MeasurementProfile): String {
    val dim = profile.reactiveDimension
    if (set.isCompleted) {
      resolveCompletedSplitPair(set)?.let { (left, right) ->
        return "✓ ${formatSingleReactive(left, dim)}:${formatSingleReactive(right, dim)}"
      }
      val r = set.actualReactive ?: set.plannedReactive ?: 0
      return "✓ ${formatSingleReactive(r, dim)}"
    }
    val planned = set.plannedReactive ?: return "—"
    return when {
      ReactiveScaling.isReactiveInfinity(planned, profile) -> "∞"
      set.isUnilateralSplit -> {
        val left = set.plannedReactiveLeft ?: set.actualReactiveLeft ?: planned
        val right = set.plannedReactiveRight ?: set.actualReactiveRight ?: planned
        "${formatSingleReactive(left, dim)}:${formatSingleReactive(right, dim)}"
      }
      else -> formatSingleReactive(planned, dim)
    }
  }
}
