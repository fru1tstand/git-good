package me.fru1t.gitgood.core.contracts.branches

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.model.WorkoutTemplate

/** Reusable workout template paired with its ordered [TemplateItem] list. */
@Serializable
data class WorkoutTemplateWithItems(
  val template: WorkoutTemplate,
  val items: List<TemplateItem>,
)

/** Training [Branch] bundled with its ordered `2..7` templates and completed cycle count. */
@Serializable
data class BranchWithTemplates(
  val branch: Branch,
  val templates: List<WorkoutTemplateWithItems>,
  val completedCyclesCount: Int = 0,
)

/** [BranchCycle] bundled with per-template completion/skip states. */
@Serializable
data class BranchCycleWithStates(
  val cycle: BranchCycle,
  val templateStates: List<CycleTemplateState>,
)

/** Pure persistence port for branches, templates, cycles, and template muscle baselines. */
interface BranchTemplateStore {
  fun observeBranches(): Flow<List<BranchWithTemplates>>

  fun observeStandaloneTemplates(): Flow<List<WorkoutTemplateWithItems>>

  suspend fun getBranch(branchId: String): BranchWithTemplates?

  suspend fun getTemplate(templateId: String): WorkoutTemplateWithItems?

  suspend fun upsertTemplate(template: WorkoutTemplateWithItems)

  suspend fun deleteTemplate(templateId: String)

  suspend fun upsertBranch(
    branch: Branch,
    orderedTemplateIds: List<String>,
  )

  suspend fun deleteBranch(branchId: String)

  fun observeOpenCycle(branchId: String): Flow<BranchCycleWithStates?>

  suspend fun getOpenCycle(branchId: String): BranchCycleWithStates?

  suspend fun upsertCycle(cycle: BranchCycleWithStates)

  suspend fun deleteCycle(cycleId: String)

  suspend fun clearTemplateItemStationPrompt(
    templateItemId: String,
    newStationPresetOverrideId: String?,
  )

  suspend fun getTemplateMuscleBaselines(templateId: String): List<TemplateMuscleBaseline>

  suspend fun upsertTemplateMuscleBaselines(
    templateId: String,
    baselines: List<TemplateMuscleBaseline>,
  )
}
