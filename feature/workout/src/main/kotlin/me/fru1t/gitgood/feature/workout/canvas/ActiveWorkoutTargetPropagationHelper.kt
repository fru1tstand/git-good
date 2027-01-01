package me.fru1t.gitgood.feature.workout.canvas

import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper

/** Pending inline target-propagation prompt anchored to an edited planned set card. */
data class PendingTargetPropagation(
  val sourceSetId: String,
  val anchorValue: Double?,
  val reactiveValue: Int?,
  val leftReactive: Int?,
  val rightReactive: Int?,
  val pinAnchor: Boolean,
  val pinReactive: Boolean,
  val targetReactiveMin: Int? = null,
  val targetReactiveMax: Int? = null,
)

/** Pure helpers for building and formatting inline target-propagation prompts (Views 5 & 8). */
internal object ActiveWorkoutTargetPropagationHelper {

  fun buildPendingPropagation(
    draft: ActiveDraftState?,
    event: SetEntryUiEvent.SavePlannedTarget,
  ): PendingTargetPropagation? {
    if (draft == null) return null
    val pending = PendingTargetPropagation(
      sourceSetId = event.setId,
      anchorValue = event.anchorValue,
      reactiveValue = event.reactiveValue,
      leftReactive = event.leftReactive,
      rightReactive = event.rightReactive,
      pinAnchor = event.pinAnchor,
      pinReactive = event.pinReactive,
      targetReactiveMin = event.targetReactiveMin,
      targetReactiveMax = event.targetReactiveMax,
    )
    return if (resolvePropagationPrompt(draft, pending) != null) pending else null
  }

  fun resolvePropagationPrompt(
    draft: ActiveDraftState,
    pending: PendingTargetPropagation?,
  ): TargetPropagationPromptUi? {
    if (pending == null) return null
    val (source, exercise) = ActiveWorkoutUiMapper.findSetAndExercise(draft, pending.sourceSetId) ?: return null
    if (source.isCompleted) return null

    val effectivePinAnchor = pending.pinAnchor && pending.anchorValue != null
    val effectivePinReactive = pending.pinReactive &&
      (pending.reactiveValue != null || (pending.leftReactive != null && pending.rightReactive != null))
    val effectiveReactiveRange = !pending.pinReactive &&
      pending.targetReactiveMin != null &&
      pending.targetReactiveMax != null
    if (!effectivePinAnchor && !effectivePinReactive && !effectiveReactiveRange) return null

    val remainingCount = exercise.sets.count { target ->
      target.sequenceIndex > source.sequenceIndex &&
        !target.isCompleted &&
        matchesPropagationCategory(source.attributes, target.attributes)
    }
    if (remainingCount <= 0) return null

    val summaryLabel = formatPropagationSummary(
      exercise = exercise,
      source = source,
      pending = pending,
      remainingCount = remainingCount,
    )
    return TargetPropagationPromptUi(
      sourceSetId = pending.sourceSetId,
      remainingCount = remainingCount,
      summaryLabel = summaryLabel,
    )
  }

  private fun matchesPropagationCategory(source: SetAttributes, target: SetAttributes): Boolean = when {
    source.warmup -> target.warmup
    source.dropSet -> target.dropSet && !target.warmup
    else -> !target.warmup && !target.dropSet
  }

  private fun formatPropagationSummary(
    exercise: ActiveDraftExerciseItem,
    source: ActiveDraftSetItem,
    pending: PendingTargetPropagation,
    remainingCount: Int,
  ): String {
    val anchorPart = if (pending.pinAnchor) {
      val anchorVal = pending.anchorValue ?: source.plannedAnchor
      anchorVal?.let {
        if (exercise.bodyweightFraction > 0.0 &&
          exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
        ) {
          UnitFormatters.formatBodyweightAnchorFull(
            rawAnchor = it,
            bodyweightFraction = exercise.bodyweightFraction,
            inputUnit = source.stationSnapshot.inputUnit,
          )
        } else {
          null
        } ?: UnitFormatters.formatAnchorValue(
          rawAnchor = it,
          profile = exercise.measurementProfile,
          inputUnit = source.stationSnapshot.inputUnit,
          preferredSpeedUnit = exercise.preferredSpeedUnit,
        )
      }
    } else {
      null
    }
    val dim = exercise.measurementProfile.reactiveDimension
    val unit = SetEntryUiMapper.reactiveUnitLabel(dim)
    val reactivePart = when {
      pending.pinReactive -> {
        val leftVal = pending.leftReactive ?: source.plannedReactiveLeft
        val rightVal = pending.rightReactive ?: source.plannedReactiveRight
        val reactiveVal = pending.reactiveValue ?: source.plannedReactive
        when {
          leftVal != null && rightVal != null -> "$leftVal:$rightVal L:R"
          reactiveVal != null && dim == ReactiveDimension.DURATION ->
            ActiveWorkoutFormatters.formatCompactDuration(reactiveVal)
          reactiveVal != null -> "$reactiveVal $unit"
          else -> null
        }
      }
      pending.targetReactiveMin != null && pending.targetReactiveMax != null -> {
        val minVal = pending.targetReactiveMin
        val maxVal = pending.targetReactiveMax.coerceAtLeast(minVal)
        if (dim == ReactiveDimension.DURATION) {
          val minFmt = ActiveWorkoutFormatters.formatCompactDuration(minVal)
          val maxFmt = ActiveWorkoutFormatters.formatCompactDuration(maxVal)
          if (minVal == maxVal) minFmt else "$minFmt–$maxFmt"
        } else {
          if (minVal == maxVal) "$minVal $unit" else "$minVal–$maxVal $unit"
        }
      }
      else -> null
    }
    val valueSummary = listOfNotNull(anchorPart, reactivePart).joinToString(" × ")
    val setNoun = if (remainingCount == 1) "remaining set" else "remaining sets"
    return "Apply $valueSummary to $remainingCount $setNoun?"
  }
}
