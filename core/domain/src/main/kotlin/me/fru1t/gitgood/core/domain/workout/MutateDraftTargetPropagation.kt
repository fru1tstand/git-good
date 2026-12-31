package me.fru1t.gitgood.core.domain.workout

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.TargetPropagationResult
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
    targetReactiveMin: Int? = null,
    targetReactiveMax: Int? = null,
  ): AppResult<TargetPropagationOutcome> {
    if ((reactive != null && reactive < 0) || (left != null && left < 0) || (right != null && right < 0)) {
      return AppResult.Err(AppError.ValidationError("reactive", "Planned reactive value must be >= 0."))
    }
    if ((targetReactiveMin != null && targetReactiveMin < 1) || (targetReactiveMax != null && targetReactiveMax < 1)) {
      return AppResult.Err(AppError.ValidationError("reactive", "Target reactive range must be >= 1."))
    }
    if (anchor != null && anchor < 0.0 && !isBodyweightRelative) {
      return AppResult.Err(AppError.ValidationError("anchor", "Planned anchor cannot be negative."))
    }
    val normMin = targetReactiveMin
    val normMax = targetReactiveMax?.let { if (normMin != null) it.coerceAtLeast(normMin) else it }
    val hasRange = !pinReactive && normMin != null && normMax != null
    if (!pinAnchor && !pinReactive && !hasRange) {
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
              rangeMin = if (hasRange) normMin else null,
              rangeMax = if (hasRange) normMax else null,
            )
          }
        },
      )
    }
    return AppResult.Ok(TargetPropagationOutcome(updatedDraft = updatedDraft, updatedSetIds = updatedSetIds))
  }

  fun buildResult(
    beforeSetsById: Map<String, DraftSet>,
    finalDraft: DraftAggregate,
    draftExerciseId: String,
    updatedIds: List<String>,
  ): TargetPropagationResult {
    if (updatedIds.isEmpty()) return TargetPropagationResult()
    val afterSetsById = DraftTransformHelpers.findExerciseLocation(finalDraft, draftExerciseId)
      ?.exerciseAgg?.sets?.associateBy { it.id }.orEmpty()
    val anchorChanged = HashSet<String>()
    val reactiveChanged = HashSet<String>()
    for (id in updatedIds) {
      val before = beforeSetsById[id] ?: continue
      val after = afterSetsById[id] ?: continue
      if (before.plannedAnchor != after.plannedAnchor) anchorChanged.add(id)
      if (
        before.plannedReactive != after.plannedReactive ||
        before.plannedReactiveLeft != after.plannedReactiveLeft ||
        before.plannedReactiveRight != after.plannedReactiveRight ||
        before.targetReactiveMin != after.targetReactiveMin ||
        before.targetReactiveMax != after.targetReactiveMax
      ) {
        reactiveChanged.add(id)
      }
    }
    return TargetPropagationResult(
      updatedSetIds = updatedIds,
      anchorChangedSetIds = anchorChanged,
      reactiveChangedSetIds = reactiveChanged,
    )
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
    rangeMin: Int?,
    rangeMax: Int?,
  ): DraftSet {
    val baseAnchor = if (pinAnchor && !target.isAnchorPinned) {
      target.basePlannedAnchor ?: target.plannedAnchor
    } else {
      target.basePlannedAnchor
    }
    val baseReactive = if (pinReactive && !target.isReactivePinned) {
      target.basePlannedReactive ?: target.plannedReactive
    } else {
      target.basePlannedReactive
    }

    val nextAnchor = if (pinAnchor) (anchor ?: source.plannedAnchor) else target.plannedAnchor
    val nextAnchorPinned = if (pinAnchor) (nextAnchor != null) else target.isAnchorPinned

    val nextUnilateral: Boolean
    val nextLeft: Int?
    val nextRight: Int?
    val nextReactive: Int?
    val nextReactivePinned: Boolean
    val nextMin: Int?
    val nextMax: Int?

    if (pinReactive) {
      nextUnilateral = source.isUnilateralSplit || (left != null && right != null)
      nextLeft = if (nextUnilateral) left ?: source.plannedReactiveLeft ?: reactive ?: source.plannedReactive else null
      nextRight = if (nextUnilateral) right ?: source.plannedReactiveRight ?: reactive ?: source.plannedReactive else null
      nextReactive = when {
        reactive != null -> reactive
        nextUnilateral && nextLeft != null && nextRight != null -> (nextLeft + nextRight) / 2
        else -> source.plannedReactive
      }
      nextReactivePinned = nextReactive != null
      nextMin = target.targetReactiveMin
      nextMax = target.targetReactiveMax
    } else if (rangeMin != null && rangeMax != null) {
      nextUnilateral = target.isUnilateralSplit
      nextLeft = target.plannedReactiveLeft
      nextRight = target.plannedReactiveRight
      nextReactive = target.plannedReactive
      nextReactivePinned = false
      nextMin = rangeMin
      nextMax = rangeMax
    } else {
      nextUnilateral = target.isUnilateralSplit
      nextLeft = target.plannedReactiveLeft
      nextRight = target.plannedReactiveRight
      nextReactive = target.plannedReactive
      nextReactivePinned = target.isReactivePinned
      nextMin = target.targetReactiveMin
      nextMax = target.targetReactiveMax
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
      targetReactiveMin = nextMin,
      targetReactiveMax = nextMax,
    )
  }
}
