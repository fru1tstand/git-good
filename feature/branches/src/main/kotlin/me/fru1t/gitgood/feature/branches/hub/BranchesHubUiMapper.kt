package me.fru1t.gitgood.feature.branches.hub

import me.fru1t.gitgood.core.contracts.branches.ActiveBranchHubDetail
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.InactiveBranchSummary
import me.fru1t.gitgood.core.contracts.branches.StandaloneTemplateSummary
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup

internal object BranchesHubUiMapper {

  fun isEmpty(state: BranchesHubState): Boolean =
    state.activeBranch == null &&
      state.inactiveBranches.isEmpty() &&
      state.standaloneTemplates.isEmpty()

  fun map(state: BranchesHubState): BranchesHubContent = BranchesHubContent(
    activeBranch = state.activeBranch?.let(::mapActiveBranch),
    inactiveBranches = state.inactiveBranches.map(::mapInactiveBranch),
    standaloneTemplates = state.standaloneTemplates.map(::mapStandaloneTemplate),
  )

  private fun mapActiveBranch(detail: ActiveBranchHubDetail): ActiveBranchDetailUi {
    val doneCount = detail.templatesWithStatus.count {
      it.status == CycleTemplateStatus.COMPLETE || it.status == CycleTemplateStatus.SKIPPED
    }
    return ActiveBranchDetailUi(
      branchId = detail.branch.id,
      branchName = detail.branch.name,
      cycleId = detail.openCycle.id,
      cycleStartedLabel = "Started ${detail.openCycle.startedLocalDate}",
      sequenceIntact = detail.openCycle.sequenceIntact,
      sequenceStatusLabel = if (detail.openCycle.sequenceIntact) {
        "Sequence Intact"
      } else {
        "Sequence Broken"
      },
      completedOrSkippedCount = doneCount,
      totalTemplatesCount = detail.templatesWithStatus.size,
      nextExpectedTemplateId = detail.nextExpectedTemplateId,
      templates = detail.templatesWithStatus.map { tpl ->
        CycleTemplateRowUi(
          templateId = tpl.templateId,
          name = tpl.name,
          status = tpl.status,
          statusLabel = when (tpl.status) {
            CycleTemplateStatus.PENDING -> "Pending"
            CycleTemplateStatus.COMPLETE -> "Complete"
            CycleTemplateStatus.SKIPPED -> "Skipped"
          },
          isNextExpected = tpl.templateId == detail.nextExpectedTemplateId,
          targetedMusclesLabel = formatMuscles(tpl.targetedMuscleIds),
          exerciseCountLabel = "${tpl.exerciseCount} exercises",
          estimatedDurationLabel = "~${tpl.estimatedDurationMinutes} min",
        )
      },
    )
  }

  private fun mapInactiveBranch(summary: InactiveBranchSummary): InactiveBranchRowUi =
    InactiveBranchRowUi(
      branchId = summary.branch.id,
      name = summary.branch.name,
      templateCount = summary.templateCount,
      completedCyclesCount = summary.completedCyclesCount,
      templateNamesPreview = if (summary.templateNames.isEmpty()) {
        "No templates attached"
      } else {
        summary.templateNames.joinToString(" → ")
      },
    )

  private fun mapStandaloneTemplate(summary: StandaloneTemplateSummary): StandaloneTemplateRowUi =
    StandaloneTemplateRowUi(
      templateId = summary.templateId,
      name = summary.name,
      targetedMusclesLabel = formatMuscles(summary.targetedMuscleIds),
      exerciseCountLabel = "${summary.exerciseCount} exercises",
      estimatedDurationLabel = "~${summary.estimatedDurationMinutes} min",
    )

  fun formatMuscles(muscles: List<MajorMuscleGroup>): String =
    if (muscles.isEmpty()) {
      "General"
    } else {
      muscles.joinToString(", ") { muscle ->
        muscle.name.lowercase().replaceFirstChar { it.uppercaseChar() }
      }
    }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Branch operation failed."
  }
}
