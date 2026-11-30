package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketb.CycleAndWeeklyBonusCalculator

/**
 * Pure deterministic state machine governing Branch Cycle template progression, sequence
 * integrity, auto-close + fresh open cycle creation, skip transitions, and mid-cycle sync.
 */
object BranchCycleStateMachine {

  private const val THRESHOLD_EPSILON = 1e-9

  /** Evaluates [TemplateCompletionStatus] for a template-origin segment. */
  fun evaluateTemplateCompletion(
    hasTemplate: Boolean,
    isSoleZeroRep: Boolean,
    isTier0FirstRun: Boolean,
    targetedMuscles: Set<MajorMuscleGroup>,
    sessionMuscleLoads: Map<MajorMuscleGroup, Double>,
    expectedMuscleLoads: Map<MajorMuscleGroup, Double>,
    isDeloadActive: Boolean,
    injuredMuscles: Set<MajorMuscleGroup>,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): TemplateCompletionStatus {
    if (!hasTemplate) return TemplateCompletionStatus.NOT_APPLICABLE
    if (isSoleZeroRep || sessionMuscleLoads.values.sum() <= 0.0) {
      return TemplateCompletionStatus.INCOMPLETE
    }
    if (isTier0FirstRun) return TemplateCompletionStatus.COMPLETE

    val eligibleTargets = targetedMuscles - injuredMuscles
    if (eligibleTargets.isEmpty()) return TemplateCompletionStatus.COMPLETE

    val threshold = if (isDeloadActive) {
      config.templateCompletionThresholdDeload
    } else {
      config.templateCompletionThresholdNormal
    }

    val allMet = eligibleTargets.all { muscle ->
      val actual = sessionMuscleLoads[muscle] ?: 0.0
      val expected = expectedMuscleLoads[muscle]
      if (expected == null || expected <= 0.0) {
        actual > 0.0
      } else {
        actual >= expected * threshold - THRESHOLD_EPSILON
      }
    }
    return if (allMet) TemplateCompletionStatus.COMPLETE else TemplateCompletionStatus.INCOMPLETE
  }

  /**
   * Advances [openCycle] when [templateId] achieves [TemplateCompletionStatus.COMPLETE].
   * Re-completing an already-`COMPLETE` template preserves `sequenceIntact`. Auto-closes the cycle
   * and opens a fresh `OPEN` cycle when all `2..7` templates are `COMPLETE | SKIPPED`.
   */
  fun onTemplateCompleted(
    openCycle: BranchCycleWithStates,
    orderedTemplateIds: List<String>,
    templateId: String,
    segmentId: String,
    commitLocalDate: LocalDate,
    cycleStimulusByMuscle: Map<MajorMuscleGroup, Double>,
    targetNonagonShares: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
    newOpenCycleId: String,
  ): CycleCompletionTransition {
    val stateByTemplate = openCycle.templateStates.associateBy { it.templateId }
    val currentState = stateByTemplate[templateId]
      ?: return CycleCompletionTransition(updatedOpenCycle = openCycle)

    if (currentState.status == CycleTemplateStatus.COMPLETE) {
      return CycleCompletionTransition(updatedOpenCycle = openCycle)
    }

    val firstPendingId = orderedTemplateIds.firstOrNull { id ->
      stateByTemplate[id]?.status == CycleTemplateStatus.PENDING
    }
    val inSequence = (templateId == firstPendingId)
    val nextSequenceIntact = openCycle.cycle.sequenceIntact && inSequence

    val updatedStates = orderedTemplateIds.map { id ->
      val existing = stateByTemplate[id]
      if (id == templateId) {
        CycleTemplateState(
          cycleId = openCycle.cycle.id,
          templateId = id,
          status = CycleTemplateStatus.COMPLETE,
          completedSegmentId = segmentId,
        )
      } else {
        existing ?: CycleTemplateState(
          cycleId = openCycle.cycle.id,
          templateId = id,
          status = CycleTemplateStatus.PENDING,
        )
      }
    }

    val allDone = updatedStates.isNotEmpty() && updatedStates.all {
      it.status == CycleTemplateStatus.COMPLETE || it.status == CycleTemplateStatus.SKIPPED
    }
    if (!allDone) {
      return CycleCompletionTransition(
        updatedOpenCycle = openCycle.copy(
          cycle = openCycle.cycle.copy(sequenceIntact = nextSequenceIntact),
          templateStates = updatedStates,
        ),
        sequentialTemplateEarned = inSequence,
      )
    }

    val hasSkipped = updatedStates.any { it.status == CycleTemplateStatus.SKIPPED }
    val balanceScore = if (!hasSkipped) {
      CycleAndWeeklyBonusCalculator.computeBranchCycleBalanceScore(
        actualCycleStimulus = cycleStimulusByMuscle,
        targetShares = targetNonagonShares,
        injuredMuscles = injuredMuscles,
      )
    } else {
      null
    }
    val sequentialBranchEarned = !hasSkipped && nextSequenceIntact

    val closed = BranchCycleWithStates(
      cycle = openCycle.cycle.copy(
        status = CycleStatus.CLOSED,
        closedLocalDate = commitLocalDate,
        sequenceIntact = nextSequenceIntact,
      ),
      templateStates = updatedStates,
    )
    val fresh = createFreshOpenCycle(
      cycleId = newOpenCycleId,
      branchId = openCycle.cycle.branchId,
      orderedTemplateIds = orderedTemplateIds,
      startedLocalDate = commitLocalDate,
    )
    return CycleCompletionTransition(
      closedCycle = closed,
      newOpenCycle = fresh,
      sequentialTemplateEarned = inSequence,
      branchCompletionBalanceScore = balanceScore,
      sequentialBranchEarned = sequentialBranchEarned,
    )
  }

  /** Marks [templateId] as `SKIPPED`, breaking `sequenceIntact` and auto-closing if all done. */
  fun onTemplateSkipped(
    openCycle: BranchCycleWithStates,
    orderedTemplateIds: List<String>,
    templateId: String,
    today: LocalDate,
    newOpenCycleId: String,
  ): CycleSkipTransition = BranchCycleLifecycle.onTemplateSkipped(
    openCycle, orderedTemplateIds, templateId, today, newOpenCycleId,
  )

  /** Manually closes [openCycle] with `0` completion bonus and opens a fresh `OPEN` cycle. */
  fun onResetCycle(
    openCycle: BranchCycleWithStates,
    orderedTemplateIds: List<String>,
    today: LocalDate,
    newOpenCycleId: String,
  ): CycleResetTransition = BranchCycleLifecycle.onResetCycle(
    openCycle, orderedTemplateIds, today, newOpenCycleId,
  )

  /** Synchronizes an open cycle when templates are added or removed mid-cycle. */
  fun syncMidCycleTemplates(
    openCycle: BranchCycleWithStates,
    orderedTemplateIds: List<String>,
    today: LocalDate,
    newOpenCycleId: String,
  ): MidCycleSyncTransition = BranchCycleLifecycle.syncMidCycleTemplates(
    openCycle, orderedTemplateIds, today, newOpenCycleId,
  )

  fun createFreshOpenCycle(
    cycleId: String,
    branchId: String,
    orderedTemplateIds: List<String>,
    startedLocalDate: LocalDate,
  ): BranchCycleWithStates = BranchCycleLifecycle.createFreshOpenCycle(
    cycleId, branchId, orderedTemplateIds, startedLocalDate,
  )
}
