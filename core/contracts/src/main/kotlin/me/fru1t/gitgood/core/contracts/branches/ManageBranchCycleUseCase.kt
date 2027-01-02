package me.fru1t.gitgood.core.contracts.branches

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItemType

/** Editable item inside a [TemplateDraft] (`View 14`). */
@Serializable
data class TemplateItemDraft(
  val id: String? = null,
  val itemType: TemplateItemType,
  val exerciseId: String? = null,
  val slotFamilyId: String? = null,
  val slotMajorMuscleId: MajorMuscleGroup? = null,
  val slotSubRegionId: MuscleSubRegion? = null,
  val slotMovementVerb: MovementVerb? = null,
  val customSectionTitle: String? = null,
  val targetSetCount: Int,
  val reactiveGoalMin: Int,
  val reactiveGoalMax: Int,
  val warmupSetCount: Int = 0,
  val warmupFlags: List<Boolean> = emptyList(),
  val restSecondsOverride: Int? = null,
  val supersetGroupId: String? = null,
  val targetZone: CardioZone? = null,
  val stationPresetOverrideId: String? = null,
  val setupNotesOverride: String? = null,
  val needsStationDefaultPrompt: Boolean = false,
)

/** Editable template form payload (`View 14`). */
@Serializable
data class TemplateDraft(
  val templateId: String? = null,
  val name: String,
  val items: List<TemplateItemDraft>,
)

/** Editable branch form payload (`View 15`, strictly 2–7 templates). */
@Serializable
data class BranchDraft(
  val branchId: String? = null,
  val name: String,
  val orderedTemplateIds: List<String>,
  val perMuscleFocusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap(),
)

/** Severity classification for deterministic [BalanceSuggestion] alerts. */
@Serializable
enum class BalanceSuggestionSeverity {
  INFO,
  WARNING,
}

/** Deterministic balance warning or optimization suggestion for a Branch (`View 15`). */
@Serializable
data class BalanceSuggestion(
  val code: String,
  val muscleId: MajorMuscleGroup? = null,
  val subRegion: MuscleSubRegion? = null,
  val message: String,
  val severity: BalanceSuggestionSeverity = BalanceSuggestionSeverity.INFO,
)

/** Projected vs. target share for one anatomical sub-region inside a [BalancePreview]. */
@Serializable
data class SubRegionBalancePreviewItem(
  val subRegion: MuscleSubRegion,
  val projectedShare: Double,
  val targetShare: Double,
)

/** Live Nonagon, sub-region balance, and deterministic suggestions for a set of templates. */
@Serializable
data class BalancePreview(
  val nonagonProjectedScores: Map<MajorMuscleGroup, Double>,
  val projectedMuscleShares: Map<MajorMuscleGroup, Double>,
  val targetMuscleShares: Map<MajorMuscleGroup, Double>,
  val subRegionPreviews: Map<MajorMuscleGroup, List<SubRegionBalancePreviewItem>> = emptyMap(),
  val suggestions: List<BalanceSuggestion> = emptyList(),
)

/** Validated, preview-enriched branch proposal produced by AI Branch Architect (`View 17`). */
@Serializable
data class BranchProposal(
  val branchName: String,
  val outputMode: BranchOutputMode,
  val templates: List<TemplateDraft>,
  val proposedNewExercises: List<ExerciseAssistDto> = emptyList(),
  val perMuscleFocusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap(),
  val balancePreview: BalancePreview,
  val rationale: String,
)

/** Manages CRUD and cycle state transitions for Branches, Workout Templates, and Open Cycles. */
interface ManageBranchCycleUseCase {
  suspend fun saveTemplate(draft: TemplateDraft): AppResult<String>

  suspend fun duplicateTemplate(templateId: String): AppResult<String>

  suspend fun deleteTemplate(templateId: String): AppResult<Unit>

  suspend fun saveBranch(
    draft: BranchDraft,
    setActive: Boolean = false,
  ): AppResult<String>

  suspend fun saveBranchProposalAtomic(
    proposal: BranchProposal,
    setActive: Boolean = true,
  ): AppResult<String>

  suspend fun duplicateBranch(branchId: String): AppResult<String>

  suspend fun deleteBranch(branchId: String): AppResult<Unit>

  suspend fun setActiveBranch(branchId: String?): AppResult<Unit>

  suspend fun markTemplateSkipped(
    cycleId: String,
    templateId: String,
  ): AppResult<Unit>

  suspend fun resetCycle(cycleId: String): AppResult<String>

  suspend fun computeBalancePreview(
    templates: List<TemplateDraft>,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority> = emptyMap(),
  ): BalancePreview
}
