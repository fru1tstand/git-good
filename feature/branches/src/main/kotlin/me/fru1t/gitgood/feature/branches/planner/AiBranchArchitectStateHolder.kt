package me.fru1t.gitgood.feature.branches.planner

import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState

internal class AiBranchArchitectStateHolder {
  var templateCount: Int = AiBranchArchitectUiMapper.DEFAULT_TEMPLATE_COUNT
  var outputMode: BranchOutputMode = BranchOutputMode.COMPLETE_BRANCH
  var catalogScope: CatalogScope = CatalogScope.ENABLED_ONLY
  var focusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap()
  var selectedEquipment: Set<EquipmentType> = emptySet()
  var goalPrompt: String = ""
  var refinementPrompt: String = ""
  var isGeminiConfigured: Boolean = false

  var latestProposal: BranchProposal? = null
  var proposalState: UiLoadState<BranchProposalUi> = emptyProposalState()
  var lastErrorInfo: ArchitectErrorInfo? = null

  fun toggleFocusMuscle(muscle: MajorMuscleGroup) {
    val next = if (focusOverrides[muscle] == FocusPriority.FOCUS) {
      FocusPriority.NORMAL
    } else {
      FocusPriority.FOCUS
    }
    setMusclePriority(muscle, next)
  }

  fun setMusclePriority(muscle: MajorMuscleGroup, priority: FocusPriority) {
    focusOverrides = if (priority == FocusPriority.NORMAL) {
      focusOverrides - muscle
    } else {
      focusOverrides + (muscle to priority)
    }
  }

  fun toggleEquipment(equipment: EquipmentType) {
    selectedEquipment = if (equipment in selectedEquipment) {
      selectedEquipment - equipment
    } else {
      selectedEquipment + equipment
    }
  }

  fun buildPrompt(): BranchPrompt = AiBranchArchitectUiMapper.buildBranchPrompt(
    outputMode = outputMode,
    templateCount = templateCount,
    catalogScope = catalogScope,
    goalPrompt = goalPrompt,
    focusOverrides = focusOverrides,
    selectedEquipment = selectedEquipment,
  )

  fun markLoading() {
    lastErrorInfo = null
    proposalState = UiLoadState.Loading
  }

  fun applyProposalSuccess(proposal: BranchProposal) {
    latestProposal = proposal
    lastErrorInfo = null
    proposalState = UiLoadState.Success(AiBranchArchitectUiMapper.mapProposal(proposal))
  }

  fun applyProposalError(error: AppError) {
    val info = AiBranchArchitectUiMapper.mapError(error)
    lastErrorInfo = info
    proposalState = UiLoadState.Error(message = info.message, retryLabel = "Retry")
  }

  fun cancelOrRestorePrior() {
    val prior = latestProposal
    proposalState = if (prior != null) {
      UiLoadState.Success(AiBranchArchitectUiMapper.mapProposal(prior))
    } else {
      UiLoadState.Empty(message = "Generation cancelled. Adjust your brief and tap Generate.")
    }
  }

  fun discard() {
    latestProposal = null
    lastErrorInfo = null
    refinementPrompt = ""
    proposalState = emptyProposalState()
  }

  fun toContent(): AiBranchArchitectContent {
    val authWarning = if (!isGeminiConfigured) {
      "Gemini API key is not configured. Configure it in Settings before generating."
    } else {
      null
    }
    return AiBranchArchitectContent(
      templateCount = templateCount,
      canDecrementTemplateCount = templateCount > AiBranchArchitectUiMapper.MIN_TEMPLATE_COUNT,
      canIncrementTemplateCount = templateCount < AiBranchArchitectUiMapper.MAX_TEMPLATE_COUNT,
      outputMode = outputMode,
      catalogScope = catalogScope,
      focusOverrides = focusOverrides,
      selectedEquipment = selectedEquipment,
      goalPrompt = goalPrompt,
      refinementPrompt = refinementPrompt,
      isGeminiKeyConfigured = isGeminiConfigured,
      authConfigWarning = authWarning,
      proposalState = proposalState,
      lastErrorInfo = lastErrorInfo,
    )
  }

  private fun emptyProposalState(): UiLoadState<BranchProposalUi> =
    UiLoadState.Empty(message = "Configure your 2–7 day split brief above and tap Generate.")
}
