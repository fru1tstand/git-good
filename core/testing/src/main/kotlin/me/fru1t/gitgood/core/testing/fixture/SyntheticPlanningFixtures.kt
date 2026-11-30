package me.fru1t.gitgood.core.testing.fixture

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateState
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.WorkoutTemplate

internal fun buildStationPreset(
  id: String,
  name: String,
  pulleyRatio: Double,
  loadMode: LoadMode,
  baseWeight: Double,
  incrementStep: Double,
  inputUnit: InputUnit,
): StationPreset = StationPreset(
  id = id,
  name = name,
  pulleyRatio = pulleyRatio,
  loadMode = loadMode,
  baseWeight = baseWeight,
  incrementStep = incrementStep,
  inputUnit = inputUnit,
)

internal fun buildStationSnapshot(
  presetId: String?,
  presetName: String?,
  pulleyRatio: Double,
  loadMode: LoadMode,
  baseWeightSi: Double,
  incrementStep: Double,
  inputUnit: InputUnit,
): StationSnapshot = StationSnapshot(
  presetId = presetId,
  presetName = presetName,
  pulleyRatio = pulleyRatio,
  loadMode = loadMode,
  baseWeightSi = baseWeightSi,
  incrementStep = incrementStep,
  inputUnit = inputUnit,
)

internal fun buildWorkoutTemplate(
  id: String,
  name: String,
  items: List<TemplateItem>,
  createdAtUtc: Long,
): WorkoutTemplateWithItems = WorkoutTemplateWithItems(
  template = WorkoutTemplate(
    id = id,
    name = name,
    createdAtUtc = createdAtUtc,
    updatedAtUtc = createdAtUtc,
  ),
  items = items,
)

internal fun buildBranchWithTemplates(
  branchId: String,
  name: String,
  templates: List<WorkoutTemplateWithItems>,
  createdAtUtc: Long,
): BranchWithTemplates = BranchWithTemplates(
  branch = Branch(
    id = branchId,
    name = name,
    createdAtUtc = createdAtUtc,
    updatedAtUtc = createdAtUtc,
  ),
  templates = templates,
  completedCyclesCount = 0,
)

internal fun buildBranchCycle(
  cycleId: String,
  branchId: String,
  templateIds: List<String>,
  status: CycleStatus,
  startedLocalDate: LocalDate,
  closedLocalDate: LocalDate?,
  sequenceIntact: Boolean,
): BranchCycleWithStates = BranchCycleWithStates(
  cycle = BranchCycle(
    id = cycleId,
    branchId = branchId,
    status = status,
    startedLocalDate = startedLocalDate,
    closedLocalDate = closedLocalDate,
    sequenceIntact = sequenceIntact,
  ),
  templateStates = templateIds.map { tplId ->
    CycleTemplateState(
      cycleId = cycleId,
      templateId = tplId,
      status = CycleTemplateStatus.PENDING,
    )
  },
)
