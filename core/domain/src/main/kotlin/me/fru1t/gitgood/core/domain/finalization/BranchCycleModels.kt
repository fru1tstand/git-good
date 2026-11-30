package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.CycleTemplateStatus

/** Outcome of advancing an open [BranchCycle] when a template segment completes. */
data class CycleCompletionTransition(
  val closedCycle: BranchCycleWithStates? = null,
  val newOpenCycle: BranchCycleWithStates? = null,
  val updatedOpenCycle: BranchCycleWithStates? = null,
  val sequentialTemplateEarned: Boolean = false,
  val branchCompletionBalanceScore: Double? = null,
  val sequentialBranchEarned: Boolean = false,
)

/** Outcome of skipping a template inside an open [BranchCycle]. */
data class CycleSkipTransition(
  val closedCycle: BranchCycleWithStates? = null,
  val newOpenCycle: BranchCycleWithStates? = null,
  val updatedOpenCycle: BranchCycleWithStates? = null,
)

/** Outcome of manually resetting an open [BranchCycle]. */
data class CycleResetTransition(
  val closedCycle: BranchCycleWithStates,
  val newOpenCycle: BranchCycleWithStates,
)

/** Outcome of synchronizing an open [BranchCycle] after mid-cycle branch template edits. */
data class MidCycleSyncTransition(
  val closedCycle: BranchCycleWithStates? = null,
  val newOpenCycle: BranchCycleWithStates? = null,
  val updatedOpenCycle: BranchCycleWithStates? = null,
)

/** Pure lifecycle helpers for skipping, resetting, and mid-cycle template synchronization. */
internal object BranchCycleLifecycle {

  fun onTemplateSkipped(
    openCycle: BranchCycleWithStates,
    orderedTemplateIds: List<String>,
    templateId: String,
    today: LocalDate,
    newOpenCycleId: String,
  ): CycleSkipTransition {
    val stateByTemplate = openCycle.templateStates.associateBy { it.templateId }
    val updatedStates = orderedTemplateIds.map { id ->
      val existing = stateByTemplate[id]
      if (id == templateId) {
        CycleTemplateState(
          cycleId = openCycle.cycle.id,
          templateId = id,
          status = CycleTemplateStatus.SKIPPED,
          completedSegmentId = existing?.completedSegmentId,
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
      return CycleSkipTransition(
        updatedOpenCycle = openCycle.copy(
          cycle = openCycle.cycle.copy(sequenceIntact = false),
          templateStates = updatedStates,
        ),
      )
    }

    val closed = BranchCycleWithStates(
      cycle = openCycle.cycle.copy(
        status = CycleStatus.CLOSED,
        closedLocalDate = today,
        sequenceIntact = false,
      ),
      templateStates = updatedStates,
    )
    val fresh = createFreshOpenCycle(
      cycleId = newOpenCycleId,
      branchId = openCycle.cycle.branchId,
      orderedTemplateIds = orderedTemplateIds,
      startedLocalDate = today,
    )
    return CycleSkipTransition(closedCycle = closed, newOpenCycle = fresh)
  }

  fun onResetCycle(
    openCycle: BranchCycleWithStates,
    orderedTemplateIds: List<String>,
    today: LocalDate,
    newOpenCycleId: String,
  ): CycleResetTransition {
    val closed = openCycle.copy(
      cycle = openCycle.cycle.copy(
        status = CycleStatus.CLOSED,
        closedLocalDate = today,
      ),
    )
    val fresh = createFreshOpenCycle(
      cycleId = newOpenCycleId,
      branchId = openCycle.cycle.branchId,
      orderedTemplateIds = orderedTemplateIds,
      startedLocalDate = today,
    )
    return CycleResetTransition(closedCycle = closed, newOpenCycle = fresh)
  }

  fun syncMidCycleTemplates(
    openCycle: BranchCycleWithStates,
    orderedTemplateIds: List<String>,
    today: LocalDate,
    newOpenCycleId: String,
  ): MidCycleSyncTransition {
    val existingByTemplate = openCycle.templateStates.associateBy { it.templateId }
    val syncedStates = orderedTemplateIds.map { templateId ->
      existingByTemplate[templateId] ?: CycleTemplateState(
        cycleId = openCycle.cycle.id,
        templateId = templateId,
        status = CycleTemplateStatus.PENDING,
      )
    }
    val allDone = syncedStates.isNotEmpty() && syncedStates.all {
      it.status == CycleTemplateStatus.COMPLETE || it.status == CycleTemplateStatus.SKIPPED
    }
    if (!allDone) {
      return MidCycleSyncTransition(updatedOpenCycle = openCycle.copy(templateStates = syncedStates))
    }

    val closed = BranchCycleWithStates(
      cycle = openCycle.cycle.copy(
        status = CycleStatus.CLOSED,
        closedLocalDate = today,
      ),
      templateStates = syncedStates,
    )
    val fresh = createFreshOpenCycle(
      cycleId = newOpenCycleId,
      branchId = openCycle.cycle.branchId,
      orderedTemplateIds = orderedTemplateIds,
      startedLocalDate = today,
    )
    return MidCycleSyncTransition(closedCycle = closed, newOpenCycle = fresh)
  }

  fun createFreshOpenCycle(
    cycleId: String,
    branchId: String,
    orderedTemplateIds: List<String>,
    startedLocalDate: LocalDate,
  ): BranchCycleWithStates = BranchCycleWithStates(
    cycle = BranchCycle(
      id = cycleId,
      branchId = branchId,
      status = CycleStatus.OPEN,
      startedLocalDate = startedLocalDate,
      closedLocalDate = null,
      sequenceIntact = true,
    ),
    templateStates = orderedTemplateIds.map { templateId ->
      CycleTemplateState(
        cycleId = cycleId,
        templateId = templateId,
        status = CycleTemplateStatus.PENDING,
        completedSegmentId = null,
      )
    },
  )
}
