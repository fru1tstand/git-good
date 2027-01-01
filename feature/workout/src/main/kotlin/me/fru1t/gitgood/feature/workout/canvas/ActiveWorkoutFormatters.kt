package me.fru1t.gitgood.feature.workout.canvas

import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper

internal object ActiveWorkoutFormatters {

  fun formatAnchorText(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    unitSystem: UnitSystem,
  ): String {
    val raw = if (set.isCompleted) set.actualAnchor ?: set.plannedAnchor else set.plannedAnchor
    if (raw == null) {
      if (exercise.bodyweightFraction > 0.0 &&
        exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
      ) {
        return UnitFormatters.formatBodyweightAnchorFull(
          rawAnchor = 0.0,
          bodyweightFraction = exercise.bodyweightFraction,
          inputUnit = set.stationSnapshot.inputUnit,
        ) ?: "BW"
      }
      return if (exercise.measurementProfile.anchorDimension == AnchorDimension.SPEED) {
        "—"
      } else {
        UnitFormatters.formatAnchorValue(
          rawAnchor = 0.0,
          profile = exercise.measurementProfile,
          inputUnit = set.stationSnapshot.inputUnit,
          unitSystem = unitSystem,
          preferredSpeedUnit = exercise.preferredSpeedUnit,
        )
      }
    }
    if (exercise.bodyweightFraction > 0.0 &&
      exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
    ) {
      UnitFormatters.formatBodyweightAnchorFull(
        rawAnchor = raw,
        bodyweightFraction = exercise.bodyweightFraction,
        inputUnit = set.stationSnapshot.inputUnit,
      )?.let { return it }
    }
    return UnitFormatters.formatAnchorValue(
      rawAnchor = raw,
      profile = exercise.measurementProfile,
      inputUnit = set.stationSnapshot.inputUnit,
      unitSystem = unitSystem,
      preferredSpeedUnit = exercise.preferredSpeedUnit,
    )
  }

  fun formatReactiveText(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    isEffortLocked: Boolean = true,
  ): String {
    val dim = exercise.measurementProfile.reactiveDimension
    val unit = SetEntryUiMapper.reactiveUnitLabel(dim)
    if (set.isCompleted) {
      resolveCompletedSplitPair(set)?.let { (left, right) ->
        val l = formatSingleReactiveScalar(left, dim)
        val r = formatSingleReactiveScalar(right, dim)
        return if (dim == ReactiveDimension.DURATION) "L $l : R $r" else "L $l : R $r $unit"
      }
      val r = set.actualReactive ?: set.plannedReactive ?: 0
      return if (dim == ReactiveDimension.DURATION) UnitFormatters.formatDurationMmSs(r) else "$r $unit"
    }
    if (shouldShowPreLockRange(set, isEffortLocked)) {
      formatRangeText(set, dim)?.let { rangeText ->
        return if (dim == ReactiveDimension.DURATION) rangeText else "$rangeText $unit"
      }
    }
    val planned = set.plannedReactive ?: return if (dim == ReactiveDimension.DURATION) "—" else "— $unit"
    return when {
      ReactiveScaling.isReactiveInfinity(planned, exercise.measurementProfile) -> "∞ $unit"
      set.isUnilateralSplit -> {
        val left = formatSingleReactiveScalar(set.plannedReactiveLeft ?: set.actualReactiveLeft ?: planned, dim)
        val right = formatSingleReactiveScalar(set.plannedReactiveRight ?: set.actualReactiveRight ?: planned, dim)
        if (dim == ReactiveDimension.DURATION) "L $left : R $right" else "L $left : R $right $unit"
      }
      dim == ReactiveDimension.DURATION -> UnitFormatters.formatDurationMmSs(planned)
      else -> "$planned $unit"
    }
  }

  fun formatAnchorValueOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem?,
    unitSystem: UnitSystem,
  ): String {
    val raw = if (set.isCompleted) set.actualAnchor ?: set.plannedAnchor else set.plannedAnchor
    if (raw == null) {
      if (exercise != null &&
        exercise.bodyweightFraction > 0.0 &&
        exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
      ) {
        return UnitFormatters.formatBodyweightAnchorValue(0.0, exercise.bodyweightFraction) ?: "BW"
      }
      return if (exercise?.measurementProfile?.anchorDimension == AnchorDimension.SPEED) "—" else "0"
    }
    if (exercise != null &&
      exercise.bodyweightFraction > 0.0 &&
      exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
    ) {
      UnitFormatters.formatBodyweightAnchorValue(
        rawAnchor = raw,
        bodyweightFraction = exercise.bodyweightFraction,
      )?.let { return it }
    }
    return when (exercise?.measurementProfile?.anchorDimension) {
      AnchorDimension.SPEED -> UnitFormatters.formatSpeedValue(raw, unitSystem, exercise.preferredSpeedUnit)
      AnchorDimension.DURATION -> UnitFormatters.formatDurationMmSs(raw.roundToInt())
      else -> NumpadValidator.formatNumber(raw)
    }
  }

  fun formatReactiveValueOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem?,
    isEffortLocked: Boolean = true,
  ): String {
    val dim = exercise?.measurementProfile?.reactiveDimension ?: ReactiveDimension.REPS
    if (set.isCompleted) {
      resolveCompletedSplitPair(set)?.let { (left, right) ->
        return "${formatSingleReactiveScalar(left, dim)}:${formatSingleReactiveScalar(right, dim)}"
      }
      return formatSingleReactiveScalar(set.actualReactive ?: set.plannedReactive ?: 0, dim)
    }
    if (shouldShowPreLockRange(set, isEffortLocked)) {
      formatRangeText(set, dim)?.let { return it }
    }
    val planned = set.plannedReactive ?: return "—"
    val isInfinity = exercise?.let {
      ReactiveScaling.isReactiveInfinity(planned, it.measurementProfile)
    } ?: (planned > ReactiveScaling.MAX_POWER_LAW_REACTIVE_BLOCKS)
    return when {
      isInfinity -> "∞"
      set.isUnilateralSplit -> {
        val left = set.plannedReactiveLeft ?: set.actualReactiveLeft ?: planned
        val right = set.plannedReactiveRight ?: set.actualReactiveRight ?: planned
        "${formatSingleReactiveScalar(left, dim)}:${formatSingleReactiveScalar(right, dim)}"
      }
      else -> formatSingleReactiveScalar(planned, dim)
    }
  }

  fun formatReactiveUnitOnly(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    isEffortLocked: Boolean = true,
  ): String {
    val showingPreLockRange = shouldShowPreLockRange(set, isEffortLocked)
    val planned = set.plannedReactive
    if (!showingPreLockRange && !set.isCompleted && planned != null &&
      ReactiveScaling.isReactiveInfinity(planned, exercise.measurementProfile)
    ) {
      return "heavier!"
    }
    if (set.isUnilateralSplit) return "L:R"
    return SetEntryUiMapper.reactiveUnitLabel(exercise.measurementProfile.reactiveDimension)
  }

  fun formatAchievedBoxLabel(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem?,
    isEffortLocked: Boolean = true,
  ): String {
    val dim = exercise?.measurementProfile?.reactiveDimension ?: ReactiveDimension.REPS
    if (set.isCompleted) {
      resolveCompletedSplitPair(set)?.let { (left, right) ->
        return "✓ ${formatSingleReactiveScalar(left, dim)}:${formatSingleReactiveScalar(right, dim)}"
      }
      return "✓ ${formatSingleReactiveScalar(set.actualReactive ?: set.plannedReactive ?: 0, dim)}"
    }
    if (!isEffortLocked) return "—"
    val planned = set.plannedReactive ?: return "—"
    val isInfinity = exercise?.let {
      ReactiveScaling.isReactiveInfinity(planned, it.measurementProfile)
    } ?: (planned > ReactiveScaling.MAX_POWER_LAW_REACTIVE_BLOCKS)
    return when {
      isInfinity -> "∞"
      set.isUnilateralSplit -> {
        val left = set.plannedReactiveLeft ?: set.actualReactiveLeft ?: planned
        val right = set.plannedReactiveRight ?: set.actualReactiveRight ?: planned
        "${formatSingleReactiveScalar(left, dim)}:${formatSingleReactiveScalar(right, dim)}"
      }
      else -> formatSingleReactiveScalar(planned, dim)
    }
  }

  fun formatEffectiveLoadPreview(
    effectiveLoadPreviewSi: Double,
    perSideEffectiveLoadPreviewSi: Double?,
    unitSystem: UnitSystem,
    anchorDimension: AnchorDimension,
  ): String? {
    if (anchorDimension != AnchorDimension.WEIGHT) return null
    val total = effectiveLoadPreviewSi.coerceAtLeast(0.0)
    val totalText = UnitFormatters.formatWeight(total, unitSystem)
    val perSide = perSideEffectiveLoadPreviewSi?.coerceAtLeast(0.0)
    return if (perSide != null && abs(perSide - total) > 0.05) {
      "Eff: $totalText (${UnitFormatters.formatWeight(perSide, unitSystem)}/side)"
    } else {
      "Eff: $totalText"
    }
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

  fun shouldShowPreLockRange(set: ActiveDraftSetItem, isEffortLocked: Boolean): Boolean =
    !isEffortLocked && !set.isCompleted && !set.attributes.warmup && !set.isReactivePinned

  fun formatCompactDuration(seconds: Int): String {
    val formatted = UnitFormatters.formatDurationMmSs(seconds)
    return if (formatted.length == 5 && formatted.startsWith("0")) formatted.drop(1) else formatted
  }

  private fun formatRangeText(set: ActiveDraftSetItem, dim: ReactiveDimension): String? {
    val minR = set.targetReactiveMin ?: set.plannedReactive ?: return null
    val maxR = set.targetReactiveMax ?: set.plannedReactive ?: return null
    if (minR >= maxR) return null
    return if (dim == ReactiveDimension.DURATION) {
      "${formatCompactDuration(minR)}–${formatCompactDuration(maxR)}"
    } else {
      "$minR–$maxR"
    }
  }

  private fun resolveCompletedSplitPair(set: ActiveDraftSetItem): Pair<Int, Int>? {
    if (!set.isUnilateralSplit) return null
    val fallback = set.actualReactive ?: set.plannedReactive ?: 0
    val left = set.actualReactiveLeft ?: set.plannedReactiveLeft ?: fallback
    val right = set.actualReactiveRight ?: set.plannedReactiveRight ?: fallback
    return left to right
  }

  private fun formatSingleReactiveScalar(value: Int, dimension: ReactiveDimension): String =
    if (dimension == ReactiveDimension.DURATION) UnitFormatters.formatDurationMmSs(value) else value.toString()
}
