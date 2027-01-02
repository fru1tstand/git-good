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
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.WorkoutTemplate

internal fun buildStationPreset(
  id: String,
  name: String,
  pulleyRatio: Double,
  baseWeightSi: Double,
  stepsByUnit: Map<InputUnit, UnitIncrementSteps>,
  equipmentCategory: StationEquipmentCategory,
  supportedEquipmentTypes: Set<EquipmentType>,
  isHidden: Boolean,
): StationPreset = StationPreset(
  id = id,
  name = name,
  pulleyRatio = pulleyRatio,
  baseWeightSi = baseWeightSi,
  stepsByUnit = stepsByUnit,
  equipmentCategory = equipmentCategory,
  supportedEquipmentTypes = supportedEquipmentTypes,
  isHidden = isHidden,
)

internal fun buildStationSnapshot(
  presetId: String?,
  presetName: String?,
  pulleyRatio: Double,
  implementCount: Int,
  loadMode: LoadMode,
  bodyweightFraction: Double,
  baseWeightSi: Double,
  incrementStep: Double,
  largeIncrementStep: Double?,
  inputUnit: InputUnit,
): StationSnapshot = StationSnapshot(
  presetId = presetId,
  presetName = presetName,
  pulleyRatio = pulleyRatio,
  implementCount = implementCount,
  loadMode = loadMode,
  bodyweightFraction = bodyweightFraction,
  baseWeightSi = baseWeightSi,
  incrementStep = incrementStep,
  largeIncrementStep = largeIncrementStep,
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
