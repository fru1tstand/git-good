package me.fru1t.gitgood.core.domain.workout

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.SetAttributes

internal data class TargetPropagationOutcome(
  val updatedDraft: DraftAggregate,
  val updatedSetIds: List<String>,
)

/**
 * Pure domain helper for propagating edited planned targets from a source set to subsequent
 * uncompleted sets of the same exercise and attribute category (working / warmup / drop set).
 */
internal object MutateDraftTargetPropagation {

  fun propagate(
    draftAgg: DraftAggregate,
    loc: SetLocation,
    isBodyweightRelative: Boolean,
    anchor: Double?,
    reactive: Int?,
    left: Int?,
    right: Int?,
    pinAnchor: Boolean,
    pinReactive: Boolean,
  ): AppResult<TargetPropagationOutcome> {
    if ((reactive != null && reactive < 0) || (left != null && left < 0) || (right != null && right < 0)) {
      return AppResult.Err(AppError.ValidationError("reactive", "Planned reactive value must be >= 0."))
    }
    if (anchor != null && anchor < 0.0 && !isBodyweightRelative) {
      return AppResult.Err(AppError.ValidationError("anchor", "Planned anchor cannot be negative."))
    }
    if (!pinAnchor && !pinReactive) {
      return AppResult.Ok(TargetPropagationOutcome(updatedDraft = draftAgg, updatedSetIds = emptyList()))
    }

    val sourceSet = loc.set
    val updatedSetIds = ArrayList<String>()
    val updatedDraft = DraftTransformHelpers.updateExerciseInDraft(draftAgg, loc.exerciseAgg.exercise.id) { exAgg ->
      exAgg.copy(
        sets = exAgg.sets.map { target ->
          val isEligible = target.sequenceIndex > sourceSet.sequenceIndex &&
            !target.isCompleted &&
            matchesPropagationCategory(sourceSet.attributes, target.attributes)
          if (!isEligible) {
            target
          } else {
            updatedSetIds.add(target.id)
            applyTargetUpdate(
              source = sourceSet,
              target = target,
              anchor = anchor,
              reactive = reactive,
              left = left,
              right = right,
              pinAnchor = pinAnchor,
              pinReactive = pinReactive,
            )
          }
        },
      )
    }
    return AppResult.Ok(TargetPropagationOutcome(updatedDraft = updatedDraft, updatedSetIds = updatedSetIds))
  }

  private fun matchesPropagationCategory(source: SetAttributes, target: SetAttributes): Boolean = when {
    source.warmup -> target.warmup
    source.dropSet -> target.dropSet && !target.warmup
    else -> !target.warmup && !target.dropSet
  }

  private fun applyTargetUpdate(
    source: DraftSet,
    target: DraftSet,
    anchor: Double?,
    reactive: Int?,
    left: Int?,
    right: Int?,
    pinAnchor: Boolean,
    pinReactive: Boolean,
  ): DraftSet {
    val baseAnchor = target.basePlannedAnchor ?: target.plannedAnchor
    val baseReactive = target.basePlannedReactive ?: target.plannedReactive

    val nextAnchor = if (pinAnchor) (anchor ?: source.plannedAnchor) else target.plannedAnchor
    val nextAnchorPinned = if (pinAnchor) (nextAnchor != null) else target.isAnchorPinned

    val nextUnilateral: Boolean
    val nextLeft: Int?
    val nextRight: Int?
    val nextReactive: Int?
    val nextReactivePinned: Boolean

    if (pinReactive) {
      nextUnilateral = source.isUnilateralSplit || (left != null && right != null)
      nextLeft = if (nextUnilateral) {
        left ?: source.plannedReactiveLeft ?: reactive ?: source.plannedReactive
      } else {
        null
      }
      nextRight = if (nextUnilateral) {
        right ?: source.plannedReactiveRight ?: reactive ?: source.plannedReactive
      } else {
        null
      }
      nextReactive = when {
        reactive != null -> reactive
        nextUnilateral && nextLeft != null && nextRight != null -> (nextLeft + nextRight) / 2
        else -> source.plannedReactive
      }
      nextReactivePinned = nextReactive != null
    } else {
      nextUnilateral = target.isUnilateralSplit
      nextLeft = target.plannedReactiveLeft
      nextRight = target.plannedReactiveRight
      nextReactive = target.plannedReactive
      nextReactivePinned = target.isReactivePinned
    }

    return target.copy(
      plannedAnchor = nextAnchor,
      plannedReactive = nextReactive,
      plannedReactiveLeft = nextLeft,
      plannedReactiveRight = nextRight,
      isUnilateralSplit = nextUnilateral,
      isAnchorPinned = nextAnchorPinned,
      isReactivePinned = nextReactivePinned,
      basePlannedAnchor = baseAnchor,
      basePlannedReactive = baseReactive,
    )
  }
}
