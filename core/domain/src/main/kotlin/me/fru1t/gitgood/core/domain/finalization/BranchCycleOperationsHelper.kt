package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.TransactionRunner

/** Duplicate, delete, skip, and cycle-reset helpers supporting [ManageBranchCycleUseCaseImpl]. */
internal object BranchCycleOperationsHelper {

  suspend fun duplicateTemplate(
    templateId: String,
    branchTemplateStore: BranchTemplateStore,
    nowUtc: Long,
  ): AppResult<String> {
    val existing = branchTemplateStore.getTemplate(templateId)
      ?: return AppResult.Err(AppError.NotFound("WorkoutTemplate", templateId))
    val newId = newId("tpl", nowUtc)
    val copiedItems = existing.items.mapIndexed { idx, item ->
      item.copy(id = "${newId}_item_$idx", templateId = newId, sortOrder = idx)
    }
    branchTemplateStore.upsertTemplate(
      WorkoutTemplateWithItems(
        template = existing.template.copy(
          id = newId,
          name = "${existing.template.name} (Copy)",
          createdAtUtc = nowUtc,
          updatedAtUtc = nowUtc,
        ),
        items = copiedItems,
      ),
    )
    return AppResult.Ok(newId)
  }

  suspend fun deleteTemplate(
    templateId: String,
    branchTemplateStore: BranchTemplateStore,
    transactionRunner: TransactionRunner,
    today: LocalDate,
    nowUtc: Long,
  ): AppResult<Unit> {
    branchTemplateStore.getTemplate(templateId)
      ?: return AppResult.Err(AppError.NotFound("WorkoutTemplate", templateId))

    val branches = branchTemplateStore.observeBranches().first()
    val blockingBranch = branches.firstOrNull { branch ->
      branch.templates.any { it.template.id == templateId } && branch.templates.size <= 2
    }
    if (blockingBranch != null) {
      return AppResult.Err(
        AppError.InvariantBlocked(
          code = "BRANCH_MIN_TEMPLATES",
          reason = "Cannot delete template; branch '${blockingBranch.branch.name}' requires 2..7 templates.",
        ),
      )
    }

    transactionRunner.inTransaction {
      for (branch in branches) {
        if (branch.templates.none { it.template.id == templateId }) continue
        val remainingIds = branch.templates.map { it.template.id }.filterNot { it == templateId }
        val openCycle = branchTemplateStore.getOpenCycle(branch.branch.id)
        if (openCycle != null) {
          val sync = BranchCycleStateMachine.syncMidCycleTemplates(
            openCycle = openCycle,
            orderedTemplateIds = remainingIds,
            today = today,
            newOpenCycleId = newId("cycle", nowUtc),
          )
          sync.updatedOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
          sync.closedCycle?.let { branchTemplateStore.upsertCycle(it) }
          sync.newOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
        }
      }
      branchTemplateStore.deleteTemplate(templateId)
    }
    return AppResult.Ok(Unit)
  }

  suspend fun markTemplateSkipped(
    cycleId: String,
    templateId: String,
    branchTemplateStore: BranchTemplateStore,
    transactionRunner: TransactionRunner,
    today: LocalDate,
    nowUtc: Long,
  ): AppResult<Unit> {
    val (branch, openCycle) = findOpenCycleById(cycleId, branchTemplateStore)
      ?: return AppResult.Err(AppError.NotFound("BranchCycle", cycleId))
    if (openCycle.templateStates.none { it.templateId == templateId }) {
      return AppResult.Err(AppError.NotFound("CycleTemplateState", templateId))
    }

    val transition = BranchCycleStateMachine.onTemplateSkipped(
      openCycle = openCycle,
      orderedTemplateIds = branch.templates.map { it.template.id },
      templateId = templateId,
      today = today,
      newOpenCycleId = newId("cycle", nowUtc),
    )
    transactionRunner.inTransaction {
      transition.updatedOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
      transition.closedCycle?.let { branchTemplateStore.upsertCycle(it) }
      transition.newOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
    }
    return AppResult.Ok(Unit)
  }

  suspend fun resetCycle(
    cycleId: String,
    branchTemplateStore: BranchTemplateStore,
    transactionRunner: TransactionRunner,
    today: LocalDate,
    nowUtc: Long,
  ): AppResult<String> {
    val (branch, openCycle) = findOpenCycleById(cycleId, branchTemplateStore)
      ?: return AppResult.Err(AppError.NotFound("BranchCycle", cycleId))
    val reset = BranchCycleStateMachine.onResetCycle(
      openCycle = openCycle,
      orderedTemplateIds = branch.templates.map { it.template.id },
      today = today,
      newOpenCycleId = newId("cycle", nowUtc),
    )
    transactionRunner.inTransaction {
      branchTemplateStore.deleteCycle(reset.deletedCycleId)
      branchTemplateStore.upsertCycle(reset.newOpenCycle)
    }
    return AppResult.Ok(reset.newOpenCycle.cycle.id)
  }

  suspend fun replaceActiveBranchOpenCycle(
    branchTemplateStore: BranchTemplateStore,
    previousBranchId: String?,
    newBranchId: String?,
    orderedTemplateIds: List<String>,
    today: LocalDate,
    nowUtc: Long,
  ) {
    if (previousBranchId != null) {
      branchTemplateStore.getOpenCycle(previousBranchId)?.let {
        branchTemplateStore.deleteCycle(it.cycle.id)
      }
    }
    if (newBranchId != null) {
      branchTemplateStore.getOpenCycle(newBranchId)?.let {
        branchTemplateStore.deleteCycle(it.cycle.id)
      }
      branchTemplateStore.upsertCycle(
        BranchCycleStateMachine.createFreshOpenCycle(
          cycleId = newId("cycle", nowUtc),
          branchId = newBranchId,
          orderedTemplateIds = orderedTemplateIds,
          startedLocalDate = today,
        ),
      )
    }
  }

  suspend fun syncOrCreateOpenCycle(
    branchTemplateStore: BranchTemplateStore,
    branchId: String,
    orderedTemplateIds: List<String>,
    today: LocalDate,
    nowUtc: Long,
  ) {
    val openCycle = branchTemplateStore.getOpenCycle(branchId)
    if (openCycle == null) {
      branchTemplateStore.upsertCycle(
        BranchCycleStateMachine.createFreshOpenCycle(
          cycleId = newId("cycle", nowUtc),
          branchId = branchId,
          orderedTemplateIds = orderedTemplateIds,
          startedLocalDate = today,
        ),
      )
      return
    }
    val sync = BranchCycleStateMachine.syncMidCycleTemplates(
      openCycle = openCycle,
      orderedTemplateIds = orderedTemplateIds,
      today = today,
      newOpenCycleId = newId("cycle", nowUtc),
    )
    sync.updatedOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
    sync.closedCycle?.let { branchTemplateStore.upsertCycle(it) }
    sync.newOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
  }

  private suspend fun findOpenCycleById(
    cycleId: String,
    branchTemplateStore: BranchTemplateStore,
  ): Pair<BranchWithTemplates, BranchCycleWithStates>? {
    val branches = branchTemplateStore.observeBranches().first()
    for (branch in branches) {
      val cycle = branchTemplateStore.getOpenCycle(branch.branch.id)
      if (cycle != null && cycle.cycle.id == cycleId) return branch to cycle
    }
    return null
  }

  private fun newId(prefix: String, nowUtc: Long): String =
    "${prefix}_${nowUtc}_${UUID.randomUUID().toString().take(8)}"
}
