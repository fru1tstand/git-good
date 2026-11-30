package me.fru1t.gitgood.core.contracts.branches

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.BranchCycle
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup

/** Template row paired with its live status inside the active open [BranchCycle] (`View 13`). */
@Serializable
data class TemplateWithCycleStatus(
  val templateId: String,
  val name: String,
  val status: CycleTemplateStatus,
  val targetedMuscleIds: List<MajorMuscleGroup>,
  val exerciseCount: Int,
  val estimatedDurationMinutes: Int,
)

/** Expanded active branch and open cycle progress section on Branches Hub (`View 13`). */
@Serializable
data class ActiveBranchHubDetail(
  val branch: Branch,
  val openCycle: BranchCycle,
  val templatesWithStatus: List<TemplateWithCycleStatus>,
  val nextExpectedTemplateId: String? = null,
)

/** Summary row for an inactive [Branch] on Branches Hub (`View 13`). */
@Serializable
data class InactiveBranchSummary(
  val branch: Branch,
  val templateCount: Int,
  val completedCyclesCount: Int,
  val templateNames: List<String> = emptyList(),
)

/** Summary row for a standalone [WorkoutTemplate] (or template not in active branch) on `View 13`. */
@Serializable
data class StandaloneTemplateSummary(
  val templateId: String,
  val name: String,
  val targetedMuscleIds: List<MajorMuscleGroup>,
  val exerciseCount: Int,
  val estimatedDurationMinutes: Int,
)

/** Complete reactive state backing Branches & Workout Templates Hub (`View 13`). */
@Serializable
data class BranchesHubState(
  val activeBranch: ActiveBranchHubDetail? = null,
  val inactiveBranches: List<InactiveBranchSummary> = emptyList(),
  val standaloneTemplates: List<StandaloneTemplateSummary> = emptyList(),
)

/** Streams active branch cycle progress, inactive branches, and standalone templates (`View 13`). */
interface ObserveBranchesHubUseCase {
  fun observe(): Flow<BranchesHubState>
}
