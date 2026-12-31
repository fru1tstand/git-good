package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.SetMetricEffortPreview
import me.fru1t.gitgood.core.model.DraftSet

/**
 * Pure-JVM helper for single-set effort recomputation, live View 7 drawer previews,
 * per-metric unpin restoration, and one-way `Anchor -> Reactive` locked-effort coupling.
 */
class MutateDraftEffortPreviewHelper @Inject constructor(
  private val targetHelpers: MutateDraftTargetHelpers,
  private val predictionEngine: PredictionEngine,
) {

  suspend fun recomputeSingleSetForEffort(
    draftAgg: DraftAggregate,
    setId: String,
    candidateSet: DraftSet,
  ): DraftSet {
    if (candidateSet.isCompleted || candidateSet.attributes.warmup) return candidateSet
    if (candidateSet.isAnchorPinned && candidateSet.isReactivePinned) return candidateSet
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, setId) ?: return candidateSet
    val ctx = targetHelpers.loadTargetContext(draftAgg.draft.originLocalDate)
    val info = ctx.catalog[loc.exerciseAgg.exercise.exerciseId] ?: return candidateSet
    val intraFatigue = targetHelpers.computeIntraFatigue(draftAgg, loc.exerciseAgg.exercise.exerciseId, ctx)
    val history = WorkoutAnalyticsHelpers.extractHistorySets(
      ctx.commits,
      loc.exerciseAgg.exercise.exerciseId,
      candidateSet.pinnedTupleKey,
    )
    return DraftEffortMathHelper.recomputeSetForEffort(
      set = candidateSet,
      info = info,
      history = history,
      exCalib = ctx.calibFor(loc.exerciseAgg.exercise.exerciseId, candidateSet.pinnedTupleKey),
      scales = ctx.scalesFor(loc.exerciseAgg.exercise.exerciseId, candidateSet.pinnedTupleKey),
      muscleStrengthIndices = ctx.calib.muscleStrengthIndices,
      freshness = ctx.freshness,
      intraFatigue = intraFatigue,
      newEffort = draftAgg.draft.effortSlider,
      deloadActive = ctx.deloadActive,
      bwEffKg = ctx.bwEffKg,
      predictionEngine = predictionEngine,
    )
  }

  suspend fun previewSetMetricForEffort(
    draftAgg: DraftAggregate,
    setId: String,
    anchorOverride: Double?,
    reactiveOverride: Int?,
    leftOverride: Int?,
    rightOverride: Int?,
    isAnchorManual: Boolean,
    isReactiveManual: Boolean,
  ): AppResult<SetMetricEffortPreview> {
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, setId)
      ?: return AppResult.Err(AppError.NotFound("DraftSet", setId))
    val oldSet = loc.set
    if (oldSet.isCompleted || oldSet.attributes.warmup) {
      return AppResult.Ok(
        SetMetricEffortPreview(
          anchor = anchorOverride ?: oldSet.plannedAnchor,
          reactive = reactiveOverride ?: oldSet.plannedReactive,
          leftReactive = leftOverride ?: oldSet.plannedReactiveLeft,
          rightReactive = rightOverride ?: oldSet.plannedReactiveRight,
        ),
      )
    }

    val restoredAnchor = baselineAnchor(oldSet)
    val restoredReactive = baselineReactive(oldSet)

    if (isAnchorManual && !isReactiveManual) {
      if (!draftAgg.draft.isEffortLocked && reactiveOverride != null) {
        return AppResult.Ok(
          SetMetricEffortPreview(
            anchor = anchorOverride,
            reactive = reactiveOverride,
            leftReactive = leftOverride,
            rightReactive = rightOverride,
          ),
        )
      }
      val candidate = oldSet.copy(
        plannedAnchor = anchorOverride,
        isAnchorPinned = true,
        isReactivePinned = false,
      )
      val recomputed = recomputeSingleSetForEffort(draftAgg, setId, candidate)
      return AppResult.Ok(
        SetMetricEffortPreview(
          anchor = anchorOverride,
          reactive = recomputed.plannedReactive,
          leftReactive = recomputed.plannedReactiveLeft,
          rightReactive = recomputed.plannedReactiveRight,
        ),
      )
    }

    if (!isAnchorManual && isReactiveManual) {
      if (anchorOverride != null) {
        // Strictly one-way Anchor -> Reactive: editing Reactive never mutates Anchor.
        return AppResult.Ok(
          SetMetricEffortPreview(
            anchor = anchorOverride,
            reactive = reactiveOverride,
            leftReactive = leftOverride,
            rightReactive = rightOverride,
          ),
        )
      }
      val candidate = oldSet.copy(
        plannedAnchor = restoredAnchor,
        plannedReactive = resolveReactive(oldSet, reactiveOverride, leftOverride, rightOverride),
        plannedReactiveLeft = leftOverride ?: oldSet.plannedReactiveLeft,
        plannedReactiveRight = rightOverride ?: oldSet.plannedReactiveRight,
        isUnilateralSplit = oldSet.isUnilateralSplit || (leftOverride != null && rightOverride != null),
        isAnchorPinned = false,
        isReactivePinned = true,
      )
      val recomputed = recomputeSingleSetForEffort(draftAgg, setId, candidate)
      return AppResult.Ok(
        SetMetricEffortPreview(
          anchor = recomputed.plannedAnchor,
          reactive = reactiveOverride ?: recomputed.plannedReactive,
          leftReactive = leftOverride ?: recomputed.plannedReactiveLeft,
          rightReactive = rightOverride ?: recomputed.plannedReactiveRight,
        ),
      )
    }

    if (!isAnchorManual && !isReactiveManual) {
      val candidate = oldSet.copy(
        plannedAnchor = restoredAnchor,
        plannedReactive = restoredReactive,
        plannedReactiveLeft = if (oldSet.isUnilateralSplit) restoredReactive else null,
        plannedReactiveRight = if (oldSet.isUnilateralSplit) restoredReactive else null,
        isAnchorPinned = false,
        isReactivePinned = false,
      )
      val recomputed = recomputeSingleSetForEffort(draftAgg, setId, candidate)
      return AppResult.Ok(
        SetMetricEffortPreview(
          anchor = recomputed.plannedAnchor,
          reactive = recomputed.plannedReactive,
          leftReactive = recomputed.plannedReactiveLeft,
          rightReactive = recomputed.plannedReactiveRight,
        ),
      )
    }

    return AppResult.Ok(
      SetMetricEffortPreview(
        anchor = anchorOverride,
        reactive = reactiveOverride,
        leftReactive = leftOverride,
        rightReactive = rightOverride,
      ),
    )
  }

  suspend fun resolveUpdatedSetOnSave(
    draftAgg: DraftAggregate,
    oldSet: DraftSet,
    anchor: Double?,
    reactive: Int?,
    left: Int?,
    right: Int?,
    pinAnchor: Boolean,
    pinReactive: Boolean,
    unpinAnchor: Boolean,
    unpinReactive: Boolean,
  ): DraftSet {
    val nextAnchorPinned = if (unpinAnchor) false else (oldSet.isAnchorPinned || pinAnchor)
    val nextReactivePinned = if (unpinReactive) false else (oldSet.isReactivePinned || pinReactive)
    val baseAnchor = baselineAnchor(oldSet)
    val baseReactive = baselineReactive(oldSet)

    val candidateAnchor = if (unpinAnchor) baseAnchor else (anchor ?: oldSet.plannedAnchor)
    val nextUnilateral = oldSet.isUnilateralSplit || (left != null && right != null)
    val candidateLeft: Int?
    val candidateRight: Int?
    val candidateReactive: Int?
    if (unpinReactive) {
      candidateReactive = baseReactive
      candidateLeft = if (nextUnilateral) baseReactive else null
      candidateRight = if (nextUnilateral) baseReactive else null
    } else {
      candidateLeft = left ?: oldSet.plannedReactiveLeft
      candidateRight = right ?: oldSet.plannedReactiveRight
      candidateReactive = resolveReactive(oldSet, reactive, candidateLeft, candidateRight)
    }

    val candidate = oldSet.copy(
      plannedAnchor = candidateAnchor,
      plannedReactive = candidateReactive,
      plannedReactiveLeft = candidateLeft,
      plannedReactiveRight = candidateRight,
      isUnilateralSplit = nextUnilateral,
      isAnchorPinned = nextAnchorPinned,
      isReactivePinned = nextReactivePinned,
      basePlannedAnchor = if (!nextAnchorPinned && !nextReactivePinned) null else baseAnchor,
      basePlannedReactive = if (!nextAnchorPinned && !nextReactivePinned) null else baseReactive,
    )

    if (oldSet.attributes.warmup) return candidate
    val shouldRecompute = unpinAnchor ||
      unpinReactive ||
      (draftAgg.draft.isEffortLocked && pinAnchor && !nextReactivePinned)
    if (!shouldRecompute) return candidate

    val recomputed = recomputeSingleSetForEffort(draftAgg, oldSet.id, candidate)
    return recomputed.copy(
      isAnchorPinned = nextAnchorPinned,
      isReactivePinned = nextReactivePinned,
      basePlannedAnchor = if (!nextAnchorPinned && !nextReactivePinned) null else baseAnchor,
      basePlannedReactive = if (!nextAnchorPinned && !nextReactivePinned) null else baseReactive,
    )
  }

  suspend fun recomputeUnpinnedReactiveAfterPropagation(
    draftAgg: DraftAggregate,
    updatedSetIds: Set<String>,
  ): DraftAggregate {
    if (updatedSetIds.isEmpty()) return draftAgg
    var current = draftAgg
    for (id in updatedSetIds) {
      val loc = DraftTransformHelpers.findSetLocation(current, id) ?: continue
      val set = loc.set
      if (set.isCompleted || set.attributes.warmup || set.isReactivePinned) continue
      val recomputed = recomputeSingleSetForEffort(
        draftAgg = current,
        setId = id,
        candidateSet = set.copy(isReactivePinned = false),
      )
      current = DraftTransformHelpers.updateSetInDraft(current, id) {
        recomputed.copy(isReactivePinned = false)
      }
    }
    return current
  }

  fun clearManualPinsOnDraft(draftAgg: DraftAggregate): DraftAggregate =
    draftAgg.copy(
      sections = draftAgg.sections.map { secAgg ->
        secAgg.copy(
          exercises = secAgg.exercises.map { exAgg ->
            exAgg.copy(
              sets = exAgg.sets.map { set ->
                if (set.isCompleted) {
                  set
                } else {
                  set.copy(
                    plannedAnchor = baselineAnchor(set),
                    plannedReactive = baselineReactive(set),
                    isAnchorPinned = false,
                    isReactivePinned = false,
                    basePlannedAnchor = null,
                    basePlannedReactive = null,
                  )
                }
              },
            )
          },
        )
      },
    )

  private fun baselineAnchor(oldSet: DraftSet): Double? =
    if (oldSet.isAnchorPinned) oldSet.basePlannedAnchor else (oldSet.basePlannedAnchor ?: oldSet.plannedAnchor)

  private fun baselineReactive(oldSet: DraftSet): Int? =
    if (oldSet.isReactivePinned) oldSet.basePlannedReactive else (oldSet.basePlannedReactive ?: oldSet.plannedReactive)

  private fun resolveReactive(
    oldSet: DraftSet,
    reactive: Int?,
    left: Int?,
    right: Int?,
  ): Int? = when {
    reactive != null -> reactive
    (left != null && right != null) -> (left + right) / 2
    else -> oldSet.plannedReactive
  }
}
