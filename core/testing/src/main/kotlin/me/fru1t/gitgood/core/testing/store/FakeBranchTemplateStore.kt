package me.fru1t.gitgood.core.testing.store

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** In-memory [BranchTemplateStore] supporting branches, templates, cycles, and template muscle baselines. */
@Singleton
class FakeBranchTemplateStore(
  initialTemplates: List<WorkoutTemplateWithItems> = emptyList(),
  initialBranches: List<Pair<Branch, List<String>>> = emptyList(),
  initialCycles: List<BranchCycleWithStates> = emptyList(),
) : BranchTemplateStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList())

  private val templatesFlow = MutableStateFlow(initialTemplates.associateBy { it.template.id })
  private val branchesFlow = MutableStateFlow(initialBranches.associate { it.first.id to it.first })
  private val branchTemplateIdsFlow = MutableStateFlow(
    initialBranches.associate { it.first.id to it.second },
  )
  private val cyclesFlow = MutableStateFlow(initialCycles.associateBy { it.cycle.id })
  private val baselinesFlow = MutableStateFlow<Map<String, List<TemplateMuscleBaseline>>>(emptyMap())

  override fun observeBranches(): Flow<List<BranchWithTemplates>> =
    combine(branchesFlow, branchTemplateIdsFlow, templatesFlow, cyclesFlow) {
        branches, links, templates, cycles ->
      branches.values
        .map { branch -> buildBranchWithTemplates(branch, links, templates, cycles) }
        .sortedBy { it.branch.name.lowercase() }
    }

  override fun observeStandaloneTemplates(): Flow<List<WorkoutTemplateWithItems>> =
    combine(templatesFlow, branchTemplateIdsFlow) { templates, links ->
      val linkedIds = links.values.flatten().toSet()
      templates.values
        .filterNot { it.template.id in linkedIds }
        .sortedBy { it.template.name.lowercase() }
    }

  override suspend fun getBranch(branchId: String): BranchWithTemplates? {
    val branch = branchesFlow.value[branchId] ?: return null
    return buildBranchWithTemplates(
      branch = branch,
      links = branchTemplateIdsFlow.value,
      templates = templatesFlow.value,
      cycles = cyclesFlow.value,
    )
  }

  override suspend fun getTemplate(templateId: String): WorkoutTemplateWithItems? =
    templatesFlow.value[templateId]

  override suspend fun upsertTemplate(template: WorkoutTemplateWithItems) {
    templatesFlow.value = templatesFlow.value + (template.template.id to template)
  }

  override suspend fun deleteTemplate(templateId: String) {
    templatesFlow.value = templatesFlow.value - templateId
    branchTemplateIdsFlow.value = branchTemplateIdsFlow.value.mapValues { (_, ids) ->
      ids.filterNot { it == templateId }
    }
    baselinesFlow.value = baselinesFlow.value - templateId
  }

  override suspend fun upsertBranch(branch: Branch, orderedTemplateIds: List<String>) {
    branchesFlow.value = branchesFlow.value + (branch.id to branch)
    branchTemplateIdsFlow.value = branchTemplateIdsFlow.value + (branch.id to orderedTemplateIds)
  }

  override suspend fun deleteBranch(branchId: String) {
    branchesFlow.value = branchesFlow.value - branchId
    branchTemplateIdsFlow.value = branchTemplateIdsFlow.value - branchId
    cyclesFlow.value = cyclesFlow.value.filterValues { it.cycle.branchId != branchId }
  }

  override fun observeOpenCycle(branchId: String): Flow<BranchCycleWithStates?> =
    cyclesFlow.map { cycles ->
      cycles.values.firstOrNull {
        it.cycle.branchId == branchId && it.cycle.status == CycleStatus.OPEN
      }
    }

  override suspend fun getOpenCycle(branchId: String): BranchCycleWithStates? =
    cyclesFlow.value.values.firstOrNull {
      it.cycle.branchId == branchId && it.cycle.status == CycleStatus.OPEN
    }

  override suspend fun upsertCycle(cycle: BranchCycleWithStates) {
    cyclesFlow.value = cyclesFlow.value + (cycle.cycle.id to cycle)
  }

  override suspend fun deleteCycle(cycleId: String) {
    cyclesFlow.value = cyclesFlow.value - cycleId
  }

  override suspend fun clearTemplateItemStationPrompt(
    templateItemId: String,
    newStationPresetOverrideId: String?,
  ) {
    templatesFlow.value = templatesFlow.value.mapValues { (_, tpl) ->
      val updatedItems = tpl.items.map { item ->
        if (item.id == templateItemId) {
          item.copy(
            stationPresetOverrideId = newStationPresetOverrideId,
            needsStationDefaultPrompt = false,
          )
        } else {
          item
        }
      }
      tpl.copy(items = updatedItems)
    }
  }

  override suspend fun getTemplateMuscleBaselines(templateId: String): List<TemplateMuscleBaseline> =
    baselinesFlow.value[templateId].orEmpty()

  override suspend fun upsertTemplateMuscleBaselines(
    templateId: String,
    baselines: List<TemplateMuscleBaseline>,
  ) {
    baselinesFlow.value = baselinesFlow.value + (templateId to baselines)
  }

  private fun buildBranchWithTemplates(
    branch: Branch,
    links: Map<String, List<String>>,
    templates: Map<String, WorkoutTemplateWithItems>,
    cycles: Map<String, BranchCycleWithStates>,
  ): BranchWithTemplates {
    val orderedTemplates = links[branch.id].orEmpty().mapNotNull { templates[it] }
    val completedCycles = cycles.values.count {
      it.cycle.branchId == branch.id && it.cycle.status == CycleStatus.CLOSED
    }
    return BranchWithTemplates(
      branch = branch,
      templates = orderedTemplates,
      completedCyclesCount = completedCycles,
    )
  }

  override fun captureSnapshot(): Any = Snapshot(
    templates = templatesFlow.value,
    branches = branchesFlow.value,
    branchTemplateIds = branchTemplateIdsFlow.value,
    cycles = cyclesFlow.value,
    baselines = baselinesFlow.value,
  )

  override fun restoreSnapshot(snapshot: Any) {
    val snap = snapshot as Snapshot
    templatesFlow.value = snap.templates
    branchesFlow.value = snap.branches
    branchTemplateIdsFlow.value = snap.branchTemplateIds
    cyclesFlow.value = snap.cycles
    baselinesFlow.value = snap.baselines
  }

  private data class Snapshot(
    val templates: Map<String, WorkoutTemplateWithItems>,
    val branches: Map<String, Branch>,
    val branchTemplateIds: Map<String, List<String>>,
    val cycles: Map<String, BranchCycleWithStates>,
    val baselines: Map<String, List<TemplateMuscleBaseline>>,
  )
}
