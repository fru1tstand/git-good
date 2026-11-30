package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BranchDraft
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup

@Singleton
class FakeObserveBranchesHubUseCase(
  initialState: BranchesHubState = BranchesHubState(),
) : ObserveBranchesHubUseCase {
  @Inject
  constructor() : this(BranchesHubState())

  val stateFlow = MutableStateFlow(initialState)

  override fun observe(): Flow<BranchesHubState> = stateFlow.asStateFlow()
}

@Singleton
class FakeManageBranchCycleUseCase : ManageBranchCycleUseCase {
  @Inject
  constructor()

  var nextIdResult: AppResult<String> = AppResult.Ok("tpl_or_branch_1")
  var nextUnitResult: AppResult<Unit> = AppResult.Ok(Unit)
  var nextBalancePreview: BalancePreview = defaultBalancePreview()

  val recordedCalls = mutableListOf<String>()

  override suspend fun saveTemplate(draft: TemplateDraft): AppResult<String> {
    recordedCalls.add("saveTemplate(${draft.name})")
    return nextIdResult
  }

  override suspend fun duplicateTemplate(templateId: String): AppResult<String> {
    recordedCalls.add("duplicateTemplate($templateId)")
    return nextIdResult
  }

  override suspend fun deleteTemplate(templateId: String): AppResult<Unit> {
    recordedCalls.add("deleteTemplate($templateId)")
    return nextUnitResult
  }

  override suspend fun saveBranch(draft: BranchDraft, setActive: Boolean): AppResult<String> {
    recordedCalls.add("saveBranch(${draft.name}, setActive=$setActive)")
    return nextIdResult
  }

  override suspend fun saveBranchProposalAtomic(
    proposal: BranchProposal,
    setActive: Boolean,
  ): AppResult<String> {
    recordedCalls.add("saveBranchProposalAtomic(${proposal.branchName}, setActive=$setActive)")
    return nextIdResult
  }

  override suspend fun duplicateBranch(branchId: String): AppResult<String> {
    recordedCalls.add("duplicateBranch($branchId)")
    return nextIdResult
  }

  override suspend fun deleteBranch(branchId: String): AppResult<Unit> {
    recordedCalls.add("deleteBranch($branchId)")
    return nextUnitResult
  }

  override suspend fun setActiveBranch(branchId: String?): AppResult<Unit> {
    recordedCalls.add("setActiveBranch($branchId)")
    return nextUnitResult
  }

  override suspend fun markTemplateSkipped(cycleId: String, templateId: String): AppResult<Unit> {
    recordedCalls.add("markTemplateSkipped($cycleId, $templateId)")
    return nextUnitResult
  }

  override suspend fun resetCycle(cycleId: String): AppResult<String> {
    recordedCalls.add("resetCycle($cycleId)")
    return nextIdResult
  }

  override suspend fun computeBalancePreview(
    templates: List<TemplateDraft>,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  ): BalancePreview {
    recordedCalls.add("computeBalancePreview(${templates.size})")
    return nextBalancePreview
  }

  companion object {
    fun defaultBalancePreview(): BalancePreview = BalancePreview(
      nonagonProjectedScores = MajorMuscleGroup.entries.associateWith { 0.0 },
      projectedMuscleShares = MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare },
      targetMuscleShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
  }
}

@Singleton
class FakePlanWorkoutUseCase : PlanWorkoutUseCase {
  @Inject
  constructor()

  var nextLocalProposal: WorkoutPlanProposal = defaultWorkoutProposal(isOffline = true)
  var nextGeminiProposal: AppResult<WorkoutPlanProposal> =
    AppResult.Ok(defaultWorkoutProposal(isOffline = false))
  var nextBranchProposal: AppResult<BranchProposal> = AppResult.Ok(defaultBranchProposal())

  val recordedLocalCalls = mutableListOf<PlannerConstraints>()
  val recordedGeminiCalls = mutableListOf<Pair<PlannerConstraints, String?>>()
  val recordedBranchCalls = mutableListOf<Pair<BranchPrompt, String?>>()

  override suspend fun generateLocal(constraints: PlannerConstraints): WorkoutPlanProposal {
    recordedLocalCalls.add(constraints)
    return nextLocalProposal
  }

  override suspend fun generateGemini(
    constraints: PlannerConstraints,
    refinement: String?,
  ): AppResult<WorkoutPlanProposal> {
    recordedGeminiCalls.add(constraints to refinement)
    return nextGeminiProposal
  }

  override suspend fun generateBranchGemini(
    prompt: BranchPrompt,
    refinement: String?,
  ): AppResult<BranchProposal> {
    recordedBranchCalls.add(prompt to refinement)
    return nextBranchProposal
  }

  companion object {
    fun defaultWorkoutProposal(isOffline: Boolean): WorkoutPlanProposal = WorkoutPlanProposal(
      title = if (isOffline) "Synthetic Local Plan" else "Synthetic Gemini Plan",
      estimatedDurationMinutes = 45,
      exercises = emptyList(),
      targetedMuscles = setOf(MajorMuscleGroup.CHEST),
      rationale = "Synthetic workout proposal.",
      isOfflineDeterministic = isOffline,
    )

    fun defaultBranchProposal(): BranchProposal = BranchProposal(
      branchName = "Synthetic AI Branch",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = emptyList(),
      balancePreview = FakeManageBranchCycleUseCase.defaultBalancePreview(),
      rationale = "Synthetic branch proposal.",
    )
  }
}
