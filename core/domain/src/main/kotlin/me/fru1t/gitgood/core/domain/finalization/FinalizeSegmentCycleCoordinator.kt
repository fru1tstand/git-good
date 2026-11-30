package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import java.util.UUID
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal data class CycleEvaluationOutcome(
  val templateCompletionStatus: TemplateCompletionStatus,
  val expectedMuscleLoads: Map<MajorMuscleGroup, Double>,
  val expectedSystemicLoad: Double?,
  val resolvedCycleId: String?,
  val newActiveBranchId: String?,
  val sequentialTemplateEarned: Boolean,
  val branchCompletionBalanceScore: Double?,
  val sequentialBranchEarned: Boolean,
)

/** Evaluates template completion, updates template baselines, and advances [BranchCycle] state. */
internal object FinalizeSegmentCycleCoordinator {

  suspend fun evaluateAndAdvance(
    segAgg: CommitSegmentAggregate,
    localDate: LocalDate,
    sessionMuscleLoads: Map<MajorMuscleGroup, Double>,
    isSoleZeroRep: Boolean,
    recovery: ActiveRecoveryContext,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    allCommits: List<CommitAggregate>,
    prefs: UserPreferences,
    branchTemplateStore: BranchTemplateStore,
    nowUtc: Long,
    config: XpEconomyConfig,
  ): CycleEvaluationOutcome {
    val seg = segAgg.segment
    val templateWithItems = seg.workoutTemplateId?.let { branchTemplateStore.getTemplate(it) }
    val priorBaselines = seg.workoutTemplateId?.let {
      branchTemplateStore.getTemplateMuscleBaselines(it)
    }.orEmpty()
    val expectedMuscleLoads = priorBaselines.associate { it.muscleId to it.expectedLoad }
    val expectedSystemicLoad = expectedMuscleLoads.values.sum().takeIf { it > 0.0 }
    val targetedMuscles = templateWithItems?.let {
      BranchBalanceCalculator.deriveTargetedMuscles(it.items, exercisesById).toSet()
    }.orEmpty()

    val isTemplateOrigin = seg.originType == OriginType.TEMPLATE && templateWithItems != null
    val templateStatus = BranchCycleStateMachine.evaluateTemplateCompletion(
      hasTemplate = isTemplateOrigin,
      isSoleZeroRep = isSoleZeroRep,
      isTier0FirstRun = priorBaselines.isEmpty(),
      targetedMuscles = targetedMuscles,
      sessionMuscleLoads = sessionMuscleLoads,
      expectedMuscleLoads = expectedMuscleLoads,
      isDeloadActive = recovery.isDeloadActive,
      injuredMuscles = recovery.injuredMuscles,
      config = config,
    )
    if (seg.originType == OriginType.TEMPLATE && templateWithItems != null) {
      FinalizeSegmentHelpers.updateTemplateBaselines(
        templateId = templateWithItems.template.id,
        targetedMuscles = targetedMuscles,
        sessionMuscleLoads = sessionMuscleLoads,
        existingBaselines = priorBaselines,
        isDeloadActive = recovery.isDeloadActive,
        isSoleZeroRep = isSoleZeroRep,
        branchTemplateStore = branchTemplateStore,
        nowUtcMillis = nowUtc,
      )
    }

    var resolvedCycleId = seg.cycleId
    var newActiveBranchId = prefs.activeBranchId
    var sequentialTemplateEarned = false
    var branchCompletionBalanceScore: Double? = null
    var sequentialBranchEarned = false

    val committedBranchId = seg.branchId
    if (seg.originType == OriginType.TEMPLATE && templateWithItems != null && committedBranchId != null) {
      val committedBranch = branchTemplateStore.getBranch(committedBranchId)
      if (committedBranch != null) {
        val orderedTemplateIds = committedBranch.templates.map { it.template.id }
        val openCycle = branchTemplateStore.getOpenCycle(committedBranchId)
          ?: BranchCycleStateMachine.createFreshOpenCycle(
            cycleId = "cycle_${committedBranchId}_${nowUtc}_${UUID.randomUUID().toString().take(6)}",
            branchId = committedBranchId,
            orderedTemplateIds = orderedTemplateIds,
            startedLocalDate = localDate,
          ).also { branchTemplateStore.upsertCycle(it) }

        if (!localDate.isBefore(openCycle.cycle.startedLocalDate)) {
          if (prefs.activeBranchId != null && prefs.activeBranchId != committedBranchId) {
            val oldCycle = branchTemplateStore.getOpenCycle(prefs.activeBranchId!!)
            if (oldCycle != null && oldCycle.cycle.sequenceIntact) {
              branchTemplateStore.upsertCycle(
                oldCycle.copy(cycle = oldCycle.cycle.copy(sequenceIntact = false)),
              )
            }
          }
          newActiveBranchId = committedBranchId
          resolvedCycleId = openCycle.cycle.id

          if (templateStatus == TemplateCompletionStatus.COMPLETE) {
            val cycleStimulus = computeCycleStimulusByMuscle(openCycle, sessionMuscleLoads, allCommits)
            val transition = BranchCycleStateMachine.onTemplateCompleted(
              openCycle = openCycle,
              orderedTemplateIds = orderedTemplateIds,
              templateId = templateWithItems.template.id,
              segmentId = seg.id,
              commitLocalDate = localDate,
              cycleStimulusByMuscle = cycleStimulus,
              targetNonagonShares = prefs.nonagonTargetSharesMap,
              injuredMuscles = recovery.injuredMuscles,
              newOpenCycleId = "cycle_${committedBranchId}_${nowUtc}_${UUID.randomUUID().toString().take(6)}",
            )
            transition.updatedOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
            transition.closedCycle?.let { branchTemplateStore.upsertCycle(it) }
            transition.newOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
            sequentialTemplateEarned = transition.sequentialTemplateEarned
            branchCompletionBalanceScore = transition.branchCompletionBalanceScore
            sequentialBranchEarned = transition.sequentialBranchEarned
          }
        }
      }
    }

    return CycleEvaluationOutcome(
      templateCompletionStatus = templateStatus,
      expectedMuscleLoads = expectedMuscleLoads,
      expectedSystemicLoad = expectedSystemicLoad,
      resolvedCycleId = resolvedCycleId,
      newActiveBranchId = newActiveBranchId,
      sequentialTemplateEarned = sequentialTemplateEarned,
      branchCompletionBalanceScore = branchCompletionBalanceScore,
      sequentialBranchEarned = sequentialBranchEarned,
    )
  }

  private fun computeCycleStimulusByMuscle(
    openCycle: BranchCycleWithStates,
    currentMuscleLoads: Map<MajorMuscleGroup, Double>,
    allCommits: List<CommitAggregate>,
  ): Map<MajorMuscleGroup, Double> {
    val totals = LinkedHashMap<MajorMuscleGroup, Double>()
    val priorSegmentIds = openCycle.templateStates.mapNotNullTo(HashSet()) { it.completedSegmentId }
    for (commitAgg in allCommits) {
      for (seg in commitAgg.segments) {
        if (seg.segment.id in priorSegmentIds) {
          for (load in seg.segment.frozenLoads?.muscleLoads.orEmpty()) {
            totals[load.muscleId] = (totals[load.muscleId] ?: 0.0) + load.sessionLoad
          }
        }
      }
    }
    for ((muscle, load) in currentMuscleLoads) {
      totals[muscle] = (totals[muscle] ?: 0.0) + load
    }
    return totals
  }
}
