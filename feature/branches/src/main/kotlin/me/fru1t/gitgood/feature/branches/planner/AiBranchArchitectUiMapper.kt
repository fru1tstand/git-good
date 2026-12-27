package me.fru1t.gitgood.feature.branches.planner

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.shortLabel

internal object AiBranchArchitectUiMapper {

  const val MIN_TEMPLATE_COUNT = 2
  const val MAX_TEMPLATE_COUNT = 7
  const val DEFAULT_TEMPLATE_COUNT = 4

  fun clampTemplateCount(count: Int): Int =
    count.coerceIn(MIN_TEMPLATE_COUNT, MAX_TEMPLATE_COUNT)

  fun buildBranchPrompt(
    outputMode: BranchOutputMode,
    templateCount: Int,
    catalogScope: CatalogScope,
    goalPrompt: String,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
    selectedEquipment: Set<EquipmentType>,
  ): BranchPrompt {
    val baseGoal = goalPrompt.trim().ifBlank {
      "Balanced $templateCount-day training split"
    }
    val fullGoal = if (selectedEquipment.isEmpty()) {
      baseGoal
    } else {
      val equipList = selectedEquipment.sortedBy { it.ordinal }.joinToString(", ") { it.name }
      "$baseGoal (Equipment: $equipList)"
    }
    return BranchPrompt(
      outputMode = outputMode,
      templateCount = clampTemplateCount(templateCount),
      catalogScope = catalogScope,
      goalPrompt = fullGoal,
      focusOverrides = focusOverrides.filterValues { it != FocusPriority.NORMAL },
    )
  }

  fun mapProposal(proposal: BranchProposal): BranchProposalUi {
    val templates = proposal.templates.mapIndexed { idx, tpl ->
      val muscles = tpl.items.mapNotNull { it.slotMajorMuscleId }.distinct()
      ArchitectTemplatePreviewUi(
        index = idx + 1,
        name = tpl.name,
        itemCountLabel = "${tpl.items.size} slots",
        itemSummaries = tpl.items.map(::formatItemSummary),
        musclesLabel = if (muscles.isNotEmpty()) {
          muscles.joinToString(", ") { it.displayName }
        } else if (tpl.items.any { it.itemType == TemplateItemType.FAMILY_SLOT }) {
          "Family Slots / Mixed"
        } else {
          "Mixed / Exact Exercises"
        },
      )
    }

    val nonagonRows = MajorMuscleGroup.entries.map { muscle ->
      val projected = (proposal.balancePreview.projectedMuscleShares[muscle] ?: 0.0) * 100.0
      val target = (proposal.balancePreview.targetMuscleShares[muscle] ?: muscle.defaultNonagonShare) * 100.0
      val score = proposal.balancePreview.nonagonProjectedScores[muscle] ?: 0.0
      ArchitectNonagonRowUi(
        muscle = muscle,
        projectedPercentLabel = String.format(Locale.US, "%.1f%%", projected),
        targetPercentLabel = String.format(Locale.US, "%.1f%%", target),
        scoreLabel = "${(score * 100.0).roundToInt()}%",
      )
    }

    return BranchProposalUi(
      branchName = proposal.branchName,
      outputMode = proposal.outputMode,
      rationale = proposal.rationale,
      templates = templates,
      nonagonSummaryRows = nonagonRows,
      suggestions = proposal.balancePreview.suggestions,
      proposedNewExerciseNames = proposal.proposedNewExercises.map { it.canonicalName },
    )
  }

  private fun formatItemSummary(item: TemplateItemDraft): String {
    val range = if (item.reactiveGoalMin == item.reactiveGoalMax) {
      "${item.reactiveGoalMin}"
    } else {
      "${item.reactiveGoalMin}–${item.reactiveGoalMax}"
    }
    val zoneSuffix = item.targetZone?.let { " · ${it.shortLabel()}" } ?: ""
    return when (item.itemType) {
      TemplateItemType.MUSCLE_SLOT -> {
        val muscle = item.slotMajorMuscleId?.displayName ?: "Slot"
        val verb = item.slotMovementVerb?.name?.let { " $it" } ?: ""
        val sub = item.slotSubRegionId?.name?.let { " ($it)" } ?: ""
        "$muscle$verb$sub · ${item.targetSetCount}×$range$zoneSuffix"
      }

      TemplateItemType.FAMILY_SLOT -> {
        val label = item.customSectionTitle ?: item.slotFamilyId ?: "Family Slot"
        "$label · ${item.targetSetCount}×$range$zoneSuffix"
      }

      TemplateItemType.EXACT_EXERCISE -> {
        val label = item.customSectionTitle ?: item.exerciseId ?: "Exercise"
        "$label · ${item.targetSetCount}×$range$zoneSuffix"
      }
    }
  }

  fun mapError(error: AppError): ArchitectErrorInfo = when (error) {
    AppError.AuthUnconfigured -> ArchitectErrorInfo(
      title = "Gemini API Key Required",
      message = "No Gemini API key is configured. Add your API key in Settings or open the Manual Branch Builder.",
      isAuthError = true,
      isOfflineOrTimeout = false,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.AuthInvalid -> ArchitectErrorInfo(
      title = "Invalid Gemini API Key",
      message = "Gemini rejected your API key. Update it in Settings and retry.",
      isAuthError = true,
      isOfflineOrTimeout = false,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.Offline -> ArchitectErrorInfo(
      title = "Offline",
      message = "You appear to be offline. Reconnect to generate with Gemini, or use the Manual Branch Builder.",
      isAuthError = false,
      isOfflineOrTimeout = true,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.Timeout20s -> ArchitectErrorInfo(
      title = "Request Timed Out (20s)",
      message = "Gemini did not respond within 20 seconds. Tap Retry or adjust your prompt.",
      isAuthError = false,
      isOfflineOrTimeout = true,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.RateLimited -> ArchitectErrorInfo(
      title = "Rate Limited",
      message = "Gemini rate limit reached. Wait a moment and Retry.",
      isAuthError = false,
      isOfflineOrTimeout = true,
      isSchemaInvalid = false,
      error = error,
    )

    is AppError.SchemaInvalid -> ArchitectErrorInfo(
      title = "Invalid AI Proposal (Schema Error)",
      message = "Gemini returned an invalid branch payload: ${error.details}. Try refining your prompt or build manually.",
      isAuthError = false,
      isOfflineOrTimeout = false,
      isSchemaInvalid = true,
      error = error,
    )

    else -> ArchitectErrorInfo(
      title = "Generation Failed",
      message = formatActionError(error),
      isAuthError = false,
      isOfflineOrTimeout = false,
      isSchemaInvalid = false,
      error = error,
    )
  }

  fun formatActionError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found."
    AppError.Offline -> "Device is offline."
    AppError.AuthUnconfigured -> "Gemini API key is not configured."
    AppError.AuthInvalid -> "Gemini API key is invalid."
    AppError.RateLimited -> "Gemini rate limit reached."
    AppError.Timeout20s -> "Gemini request timed out after 20s."
    is AppError.SchemaInvalid -> "Invalid AI payload: ${error.details}"
    is AppError.StorageCorrupt -> error.details
    is AppError.UnsupportedSchemaVersion ->
      "Unsupported schema version ${error.found} (max ${error.maxSupported})."
  }
}
