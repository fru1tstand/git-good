package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestionSeverity
import me.fru1t.gitgood.core.contracts.branches.SubRegionBalancePreviewItem
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutTemplate
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

@Preview(
  name = "Branch Builder Empty Folded (344dp)",
  widthDp = 344,
  heightDp = 800,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun BranchBuilderEmptyFoldedPreview() {
  GitGoodTheme {
    BranchBuilderScreenContent(state = emptyRotationState(), onEvent = {})
  }
}

@Preview(
  name = "Branch Builder Valid Phone (390dp)",
  widthDp = 390,
  heightDp = 960,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun BranchBuilderValidPhonePreview() {
  GitGoodTheme {
    BranchBuilderScreenContent(state = populatedRotationState(count = 3), onEvent = {})
  }
}

@Preview(
  name = "Branch Builder Max Unfolded (674dp)",
  widthDp = 674,
  heightDp = 960,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun BranchBuilderMaxUnfoldedPreview() {
  GitGoodTheme {
    BranchBuilderScreenContent(state = populatedRotationState(count = 7), onEvent = {})
  }
}

@Preview(
  name = "Branch Builder Sub-Regions (390dp)",
  widthDp = 390,
  heightDp = 960,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun BranchBuilderSubRegionsPhonePreview() {
  GitGoodTheme {
    val content = (populatedRotationState(count = 3).loadState as UiLoadState.Success).data
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(GitGoodTheme.colors.canvas)
        .padding(16.dp),
    ) {
      BranchBalancePreviewSection(
        preview = content.balancePreview,
        onSuggestionClick = {},
        initialShowSubRegions = true,
      )
    }
  }
}

private fun emptyRotationState(): BranchBuilderUiState {
  val content = BranchBuilderUiMapper.mapContent(
    name = "",
    orderedTemplateIds = emptyList(),
    templatesById = emptyMap(),
    exercisesById = emptyMap(),
    defaultRestSeconds = 120,
    isEditingActiveBranch = false,
    balancePreview = null,
    isComputingPreview = false,
    hasUnsavedChanges = false,
    isSubmitting = false,
  )
  return BranchBuilderUiState(loadState = UiLoadState.Success(content))
}

private fun populatedRotationState(count: Int): BranchBuilderUiState {
  val names = listOf(
    "Push A",
    "Pull A",
    "Legs A",
    "Push B",
    "Pull B",
    "Legs B",
    "Conditioning",
  )
  val templates = (1..count).map { idx ->
    val muscle = when ((idx - 1) % 3) {
      0 -> MajorMuscleGroup.CHEST
      1 -> MajorMuscleGroup.BACK
      else -> MajorMuscleGroup.LEGS
    }
    val id = "tpl_$idx"
    WorkoutTemplateWithItems(
      template = WorkoutTemplate(
        id = id,
        name = names[idx - 1],
        createdAtUtc = 1L,
        updatedAtUtc = 1L,
      ),
      items = listOf(
        TemplateItem(
          id = "item_$idx",
          templateId = id,
          sortOrder = 0,
          itemType = TemplateItemType.MUSCLE_SLOT,
          slotMajorMuscleId = muscle,
          targetSetCount = 4,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
      ),
    )
  }
  val templatesById = templates.associateBy { it.template.id }
  val projectedShares = mapOf(
    MajorMuscleGroup.LEGS to 0.21,
    MajorMuscleGroup.BACK to 0.20,
    MajorMuscleGroup.CHEST to 0.13,
    MajorMuscleGroup.SHOULDERS to 0.09,
    MajorMuscleGroup.CARDIO to 0.05,
    MajorMuscleGroup.CORE to 0.07,
    MajorMuscleGroup.TRICEPS to 0.10,
    MajorMuscleGroup.BICEPS to 0.09,
    MajorMuscleGroup.FOREARMS to 0.06,
  )
  val targetShares = MajorMuscleGroup.defaultNonagonTargetShares()
  val scores = MajorMuscleGroup.entries.associateWith { muscle ->
    val proj = projectedShares[muscle] ?: 0.0
    val tgt = targetShares[muscle] ?: 0.1
    (proj / tgt).coerceIn(0.0, 2.0)
  }
  val subRegionPreviews = MajorMuscleGroup.entries.associateWith { muscle ->
    MuscleSubRegion.forGroup(muscle).mapIndexed { index, sub ->
      val projected = when {
        muscle == MajorMuscleGroup.CARDIO -> 0.0
        sub == MuscleSubRegion.ABDUCTORS -> 0.08
        index == 0 -> (sub.defaultShare * 1.1).coerceAtMost(1.0)
        else -> (sub.defaultShare * 0.75).coerceAtMost(1.0)
      }
      SubRegionBalancePreviewItem(
        subRegion = sub,
        projectedShare = projected,
        targetShare = sub.defaultShare,
      )
    }
  }
  val preview = BalancePreview(
    nonagonProjectedScores = scores,
    projectedMuscleShares = projectedShares,
    targetMuscleShares = targetShares,
    subRegionPreviews = subRegionPreviews,
    suggestions = listOf(
      BalanceSuggestion(
        code = "UNDER_TARGETED_CARDIO",
        muscleId = MajorMuscleGroup.CARDIO,
        message = "Cardio projected volume is below target share.",
        severity = BalanceSuggestionSeverity.WARNING,
      ),
    ),
  )

  val content = BranchBuilderUiMapper.mapContent(
    name = "Upper / Lower",
    orderedTemplateIds = templates.map { it.template.id },
    templatesById = templatesById,
    exercisesById = emptyMap(),
    defaultRestSeconds = 120,
    isEditingActiveBranch = true,
    balancePreview = preview,
    isComputingPreview = false,
    hasUnsavedChanges = true,
    isSubmitting = false,
  )
  return BranchBuilderUiState(
    branchId = "branch_preview",
    isEditMode = true,
    loadState = UiLoadState.Success(content),
  )
}
