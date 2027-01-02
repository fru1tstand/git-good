package me.fru1t.gitgood.core.database.store.planning

import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.database.entity.BranchCycleEntity
import me.fru1t.gitgood.core.database.entity.BranchEntity
import me.fru1t.gitgood.core.database.entity.BranchTemplateLinkEntity
import me.fru1t.gitgood.core.database.entity.CycleTemplateStateEntity
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.TemplateMuscleBaselineEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline
import me.fru1t.gitgood.core.model.WorkoutTemplate

internal fun BranchEntity.toDomain(): Branch = Branch(
  id = id,
  name = name,
  perMuscleFocusOverrides = perMuscleFocusOverrides,
  createdAtUtc = createdAtUtc,
  updatedAtUtc = updatedAtUtc,
)

internal fun Branch.toEntity(): BranchEntity = BranchEntity(
  id = id,
  name = name,
  perMuscleFocusOverrides = perMuscleFocusOverrides,
  createdAtUtc = createdAtUtc,
  updatedAtUtc = updatedAtUtc,
)

internal fun WorkoutTemplateEntity.toDomain(): WorkoutTemplate = WorkoutTemplate(
  id = id,
  name = name,
  createdAtUtc = createdAtUtc,
  updatedAtUtc = updatedAtUtc,
)

internal fun WorkoutTemplate.toEntity(): WorkoutTemplateEntity = WorkoutTemplateEntity(
  id = id,
  name = name,
  createdAtUtc = createdAtUtc,
  updatedAtUtc = updatedAtUtc,
)

internal fun TemplateItemEntity.toDomain(): TemplateItem = TemplateItem(
  id = id,
  templateId = templateId,
  sortOrder = sortOrder,
  itemType = itemType,
  exerciseId = exerciseId,
  slotFamilyId = slotFamilyId,
  slotMajorMuscleId = slotMajorMuscleId,
  slotSubRegionId = slotSubRegionId,
  slotMovementVerb = slotMovementVerb,
  customSectionTitle = customSectionTitle,
  targetSetCount = targetSetCount,
  reactiveGoalMin = reactiveGoalMin,
  reactiveGoalMax = reactiveGoalMax,
  warmupSetCount = warmupSetCount,
  warmupFlags = warmupFlags,
  restSecondsOverride = restSecondsOverride,
  supersetGroupId = supersetGroupId,
  targetZone = targetZone,
  stationPresetOverrideId = stationPresetOverrideId,
  setupNotesOverride = setupNotesOverride,
  needsStationDefaultPrompt = needsStationDefaultPrompt,
)

internal fun TemplateItem.toEntity(templateIdOverride: String = templateId): TemplateItemEntity =
  TemplateItemEntity(
    id = id,
    templateId = templateIdOverride,
    sortOrder = sortOrder,
    itemType = itemType,
    exerciseId = exerciseId,
    slotFamilyId = slotFamilyId,
    slotMajorMuscleId = slotMajorMuscleId,
    slotSubRegionId = slotSubRegionId,
    slotMovementVerb = slotMovementVerb,
    customSectionTitle = customSectionTitle,
    targetSetCount = targetSetCount,
    reactiveGoalMin = reactiveGoalMin,
    reactiveGoalMax = reactiveGoalMax,
    warmupSetCount = warmupSetCount,
    warmupFlags = warmupFlags,
    restSecondsOverride = restSecondsOverride,
    supersetGroupId = supersetGroupId,
    targetZone = targetZone,
    stationPresetOverrideId = stationPresetOverrideId,
    setupNotesOverride = setupNotesOverride,
  )

internal fun BranchCycleEntity.toDomain(): BranchCycle = BranchCycle(
  id = id,
  branchId = branchId,
  status = status,
  startedLocalDate = startedLocalDate,
  closedLocalDate = closedLocalDate,
  sequenceIntact = sequenceIntact,
)

internal fun BranchCycle.toEntity(): BranchCycleEntity = BranchCycleEntity(
  id = id,
  branchId = branchId,
  status = status,
  startedLocalDate = startedLocalDate,
  closedLocalDate = closedLocalDate,
  sequenceIntact = sequenceIntact,
)

internal fun CycleTemplateStateEntity.toDomain(): CycleTemplateState = CycleTemplateState(
  cycleId = cycleId,
  templateId = templateId,
  status = status,
  completedSegmentId = completedSegmentId,
)

internal fun CycleTemplateState.toEntity(cycleIdOverride: String = cycleId): CycleTemplateStateEntity =
  CycleTemplateStateEntity(
    cycleId = cycleIdOverride,
    templateId = templateId,
    status = status,
    completedSegmentId = completedSegmentId,
  )

internal fun TemplateMuscleBaselineEntity.toDomain(): TemplateMuscleBaseline =
  TemplateMuscleBaseline(
    templateId = templateId,
    muscleId = muscleId,
    expectedLoad = expectedLoad,
    qualifyingSessionCount = qualifyingSessionCount,
    updatedAtUtc = updatedAtUtc,
  )

internal fun TemplateMuscleBaseline.toEntity(
  templateIdOverride: String = templateId,
): TemplateMuscleBaselineEntity = TemplateMuscleBaselineEntity(
  templateId = templateIdOverride,
  muscleId = muscleId,
  expectedLoad = expectedLoad,
  qualifyingSessionCount = qualifyingSessionCount,
  updatedAtUtc = updatedAtUtc,
)

internal fun assembleBranchWithTemplates(
  branch: BranchEntity,
  links: List<BranchTemplateLinkEntity>,
  templatesById: Map<String, WorkoutTemplateWithItems>,
  completedCyclesCount: Int,
): BranchWithTemplates {
  val orderedTemplates = links
    .sortedBy { it.sortOrder }
    .mapNotNull { link -> templatesById[link.templateId] }
  return BranchWithTemplates(
    branch = branch.toDomain(),
    templates = orderedTemplates,
    completedCyclesCount = completedCyclesCount,
  )
}

internal fun assembleCycleWithStates(
  cycle: BranchCycleEntity,
  states: List<CycleTemplateStateEntity>,
): BranchCycleWithStates = BranchCycleWithStates(
  cycle = cycle.toDomain(),
  templateStates = states.map { it.toDomain() },
)
