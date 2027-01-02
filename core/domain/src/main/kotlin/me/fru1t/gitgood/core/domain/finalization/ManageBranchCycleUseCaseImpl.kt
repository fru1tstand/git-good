package me.fru1t.gitgood.core.domain.finalization

import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BranchDraft
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.WorkoutTemplate

/**
 * Manages CRUD and Cycle State Machine transitions for Branches (`2..7` templates), Workout
 * Templates, and Open Cycles (`Views 13–15, 17`).
 */
class ManageBranchCycleUseCaseImpl @Inject constructor(
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : ManageBranchCycleUseCase {

  override suspend fun saveTemplate(draft: TemplateDraft): AppResult<String> {
    BranchTemplatePersistenceHelper.validateTemplateDraft(draft)?.let { return AppResult.Err(it) }
    val nowUtc = clockProvider.nowUtcMillis()

    val savedId = transactionRunner.inTransaction {
      val existing = draft.templateId?.let { branchTemplateStore.getTemplate(it) }
      val templateId = draft.templateId ?: newId("tpl")
      val items = BranchTemplatePersistenceHelper.buildTemplateItems(templateId, draft, nowUtc)
      val template = WorkoutTemplate(
        id = templateId,
        name = draft.name.trim(),
        createdAtUtc = existing?.template?.createdAtUtc ?: nowUtc,
        updatedAtUtc = nowUtc,
      )
      branchTemplateStore.upsertTemplate(WorkoutTemplateWithItems(template, items))

      if (existing != null) {
        val exercisesById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
        val familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }
        val retainedMuscles = BranchBalanceCalculator.deriveTargetedMuscles(items, exercisesById, familiesById).toSet()
        val oldBaselines = branchTemplateStore.getTemplateMuscleBaselines(templateId)
        val retained = oldBaselines.filter { it.muscleId in retainedMuscles }
        if (retained.size != oldBaselines.size) {
          branchTemplateStore.upsertTemplateMuscleBaselines(templateId, retained)
        }
      }
      templateId
    }
    return AppResult.Ok(savedId)
  }

  override suspend fun duplicateTemplate(templateId: String): AppResult<String> =
    BranchCycleOperationsHelper.duplicateTemplate(
      templateId = templateId,
      branchTemplateStore = branchTemplateStore,
      nowUtc = clockProvider.nowUtcMillis(),
    )

  override suspend fun deleteTemplate(templateId: String): AppResult<Unit> =
    BranchCycleOperationsHelper.deleteTemplate(
      templateId = templateId,
      branchTemplateStore = branchTemplateStore,
      transactionRunner = transactionRunner,
      today = clockProvider.currentLocalDate(),
      nowUtc = clockProvider.nowUtcMillis(),
    )

  override suspend fun saveBranch(
    draft: BranchDraft,
    setActive: Boolean,
  ): AppResult<String> {
    BranchTemplatePersistenceHelper.validateBranchDraft(draft)?.let { return AppResult.Err(it) }
    for (tplId in draft.orderedTemplateIds) {
      if (branchTemplateStore.getTemplate(tplId) == null) {
        return AppResult.Err(AppError.NotFound("WorkoutTemplate", tplId))
      }
    }

    val nowUtc = clockProvider.nowUtcMillis()
    val today = clockProvider.currentLocalDate()
    val previousBranchId = if (setActive) preferencesStore.getPreferences().activeBranchId else null
    val branchId = transactionRunner.inTransaction {
      val id = draft.branchId ?: newId("branch")
      val existing = draft.branchId?.let { branchTemplateStore.getBranch(it) }
      val branch = Branch(
        id = id,
        name = draft.name.trim(),
        perMuscleFocusOverrides = draft.perMuscleFocusOverrides,
        createdAtUtc = existing?.branch?.createdAtUtc ?: nowUtc,
        updatedAtUtc = nowUtc,
      )
      branchTemplateStore.upsertBranch(branch, draft.orderedTemplateIds)

      if (setActive && previousBranchId != id) {
        BranchCycleOperationsHelper.replaceActiveBranchOpenCycle(
          branchTemplateStore = branchTemplateStore,
          previousBranchId = previousBranchId,
          newBranchId = id,
          orderedTemplateIds = draft.orderedTemplateIds,
          today = today,
          nowUtc = nowUtc,
        )
      } else {
        BranchCycleOperationsHelper.syncOrCreateOpenCycle(
          branchTemplateStore = branchTemplateStore,
          branchId = id,
          orderedTemplateIds = draft.orderedTemplateIds,
          today = today,
          nowUtc = nowUtc,
        )
      }
      id
    }

    if (setActive && previousBranchId != branchId) {
      preferencesStore.updatePreferences { it.copy(activeBranchId = branchId) }
    }
    return AppResult.Ok(branchId)
  }

  override suspend fun saveBranchProposalAtomic(
    proposal: BranchProposal,
    setActive: Boolean,
  ): AppResult<String> {
    if (proposal.branchName.isBlank()) {
      return AppResult.Err(AppError.ValidationError("branchName", "Branch name cannot be blank."))
    }
    if (proposal.templates.size !in 2..7) {
      return AppResult.Err(
        AppError.ValidationError(
          field = "templates",
          reason = "Branch must contain between 2 and 7 templates (got ${proposal.templates.size}).",
        ),
      )
    }
    for (tpl in proposal.templates) {
      BranchTemplatePersistenceHelper.validateTemplateDraft(tpl)?.let { return AppResult.Err(it) }
    }

    val nowUtc = clockProvider.nowUtcMillis()
    val today = clockProvider.currentLocalDate()
    val previousBranchId = if (setActive) preferencesStore.getPreferences().activeBranchId else null
    val branchId = transactionRunner.inTransaction {
      val orderedTemplateIds = BranchTemplatePersistenceHelper.persistProposalExercisesAndTemplates(
        proposal = proposal,
        exerciseStore = exerciseStore,
        branchTemplateStore = branchTemplateStore,
        nowUtc = nowUtc,
      )
      val branchId = newId("branch")
      val branch = Branch(
        id = branchId,
        name = proposal.branchName.trim(),
        perMuscleFocusOverrides = proposal.perMuscleFocusOverrides,
        createdAtUtc = nowUtc,
        updatedAtUtc = nowUtc,
      )
      branchTemplateStore.upsertBranch(branch, orderedTemplateIds)
      BranchCycleOperationsHelper.replaceActiveBranchOpenCycle(
        branchTemplateStore = branchTemplateStore,
        previousBranchId = previousBranchId,
        newBranchId = branchId,
        orderedTemplateIds = orderedTemplateIds,
        today = today,
        nowUtc = nowUtc,
      )
      branchId
    }

    if (setActive) {
      preferencesStore.updatePreferences { it.copy(activeBranchId = branchId) }
    }
    return AppResult.Ok(branchId)
  }

  override suspend fun duplicateBranch(branchId: String): AppResult<String> {
    val existing = branchTemplateStore.getBranch(branchId)
      ?: return AppResult.Err(AppError.NotFound("Branch", branchId))
    val nowUtc = clockProvider.nowUtcMillis()
    val today = clockProvider.currentLocalDate()
    val newBranchId = newId("branch")
    val orderedIds = existing.templates.map { it.template.id }

    transactionRunner.inTransaction {
      branchTemplateStore.upsertBranch(
        branch = existing.branch.copy(
          id = newBranchId,
          name = "${existing.branch.name} (Copy)",
          createdAtUtc = nowUtc,
          updatedAtUtc = nowUtc,
        ),
        orderedTemplateIds = orderedIds,
      )
      branchTemplateStore.upsertCycle(
        BranchCycleStateMachine.createFreshOpenCycle(
          cycleId = newId("cycle"),
          branchId = newBranchId,
          orderedTemplateIds = orderedIds,
          startedLocalDate = today,
        ),
      )
    }
    return AppResult.Ok(newBranchId)
  }

  override suspend fun deleteBranch(branchId: String): AppResult<Unit> {
    branchTemplateStore.getBranch(branchId)
      ?: return AppResult.Err(AppError.NotFound("Branch", branchId))
    transactionRunner.inTransaction { branchTemplateStore.deleteBranch(branchId) }
    if (preferencesStore.getPreferences().activeBranchId == branchId) {
      preferencesStore.updatePreferences { it.copy(activeBranchId = null) }
    }
    return AppResult.Ok(Unit)
  }

  /** Switches/deactivates active rotation, deleting abandoned open cycles so re-activation starts `0/N`. */
  override suspend fun setActiveBranch(branchId: String?): AppResult<Unit> {
    val targetBranch = if (branchId != null) {
      branchTemplateStore.getBranch(branchId)
        ?: return AppResult.Err(AppError.NotFound("Branch", branchId))
    } else {
      null
    }
    val previousBranchId = preferencesStore.getPreferences().activeBranchId
    if (previousBranchId == branchId) {
      return AppResult.Ok(Unit)
    }

    val today = clockProvider.currentLocalDate()
    val nowUtc = clockProvider.nowUtcMillis()
    transactionRunner.inTransaction {
      BranchCycleOperationsHelper.replaceActiveBranchOpenCycle(
        branchTemplateStore = branchTemplateStore,
        previousBranchId = previousBranchId,
        newBranchId = targetBranch?.branch?.id,
        orderedTemplateIds = targetBranch?.templates?.map { it.template.id }.orEmpty(),
        today = today,
        nowUtc = nowUtc,
      )
    }
    preferencesStore.updatePreferences { it.copy(activeBranchId = branchId) }
    return AppResult.Ok(Unit)
  }

  override suspend fun markTemplateSkipped(cycleId: String, templateId: String): AppResult<Unit> =
    BranchCycleOperationsHelper.markTemplateSkipped(
      cycleId = cycleId,
      templateId = templateId,
      branchTemplateStore = branchTemplateStore,
      transactionRunner = transactionRunner,
      today = clockProvider.currentLocalDate(),
      nowUtc = clockProvider.nowUtcMillis(),
    )

  override suspend fun resetCycle(cycleId: String): AppResult<String> =
    BranchCycleOperationsHelper.resetCycle(
      cycleId = cycleId,
      branchTemplateStore = branchTemplateStore,
      transactionRunner = transactionRunner,
      today = clockProvider.currentLocalDate(),
      nowUtc = clockProvider.nowUtcMillis(),
    )

  override suspend fun computeBalancePreview(
    templates: List<TemplateDraft>,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  ): BalancePreview {
    val exercisesById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }
    val prefs = preferencesStore.getPreferences()
    return BranchBalanceCalculator.computeBalancePreview(
      templates = templates,
      focusOverrides = focusOverrides,
      exercisesById = exercisesById,
      baseNonagonShares = prefs.nonagonTargetSharesMap,
      targetSubRegionShares = prefs.subRegionTargetSharesMap,
      familiesById = familiesById,
    )
  }

  private fun newId(prefix: String): String =
    "${prefix}_${clockProvider.nowUtcMillis()}_${UUID.randomUUID().toString().take(8)}"
}
