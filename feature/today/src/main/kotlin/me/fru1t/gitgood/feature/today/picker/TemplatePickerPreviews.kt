package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.today.common.MuscleNodeUi
import me.fru1t.gitgood.feature.today.common.SharedMuscleNodeMapper

private const val CANVAS_BG = 0xFF0B0E14

internal class TemplatePickerPreviewProvider : PreviewParameterProvider<TemplatePickerUiState> {
  override val values: Sequence<TemplatePickerUiState> = sequenceOf(
    pickerEmptyState(),
    pickerNormalRotationsState(),
    pickerDenseWorkoutsState(),
    pickerVibesState(),
  )
}

@Preview(name = "Template Picker States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerStatesPhonePreview(
  @PreviewParameter(TemplatePickerPreviewProvider::class) state: TemplatePickerUiState,
) {
  GitGoodTheme {
    TemplatePickerScreenContent(state = state, onEvent = {})
  }
}

@Preview(name = "Template Picker Empty Rotations (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerEmptyFoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerEmptyState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Empty Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerEmptyUnfoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerEmptyState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerFoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerDenseWorkoutsState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerUnfoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerNormalRotationsState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Vibes Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerVibesFoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerVibesState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Vibes Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerVibesPhonePreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerVibesState(), onEvent = {})
  }
}

@Preview(name = "Template Picker Vibes Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplatePickerVibesUnfoldedPreview() {
  GitGoodTheme {
    TemplatePickerScreenContent(state = pickerVibesState(), onEvent = {})
  }
}

@Preview(name = "Workouts Table Filter Drawer (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutsFilterDrawerPreview() {
  GitGoodTheme {
    Box(modifier = Modifier.padding(12.dp)) {
      WorkoutsFilterDrawer(
        sortBy = WorkoutSortBy.SETS_DESC,
        sortDirection = WorkoutSortDirection.DESC,
        setRangeFilter = WorkoutSetRange.STANDARD_13_18,
        onSortSelect = {},
        onSetRangeSelect = {},
      )
    }
  }
}

private fun pickerEmptyState(): TemplatePickerUiState = TemplatePickerUiState(
  loadState = UiLoadState.Empty(
    message = "No templates yet. Create a rotation or jump into a blank session.",
    actionLabel = "Start Blank Slate",
  ),
  emptyContent = TemplatePickerContent(
    selectedMode = PickerDeckMode.ROTATIONS,
    totalWorkoutsCount = 0,
    hasAnyCommitsForCopy = false,
  ),
)

private fun pickerNormalRotationsState(): TemplatePickerUiState {
  val branchCards = listOf(
    TemplateCardUi(
      templateId = "tpl_upper_a",
      name = "Upper A",
      musclesLabel = "Chest · Back · Shoulders",
      targetedMuscles = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK, MajorMuscleGroup.SHOULDERS),
      muscleSetCounts = listOf(
        MuscleSetCount(MajorMuscleGroup.CHEST, 6),
        MuscleSetCount(MajorMuscleGroup.BACK, 6),
        MuscleSetCount(MajorMuscleGroup.SHOULDERS, 3),
      ),
      totalWorkingSets = 15,
      exerciseCount = 5,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 52,
      cycleStatus = CycleTemplateStatus.PENDING,
      isPreselected = true,
      branchId = "br_alpha",
      branchName = "Alpha Split",
      isTodayExpected = true,
    ),
    TemplateCardUi(
      templateId = "tpl_lower_a",
      name = "Lower A",
      musclesLabel = "Legs · Core",
      targetedMuscles = listOf(MajorMuscleGroup.LEGS, MajorMuscleGroup.CORE),
      muscleSetCounts = listOf(
        MuscleSetCount(MajorMuscleGroup.LEGS, 11),
        MuscleSetCount(MajorMuscleGroup.CORE, 3),
      ),
      totalWorkingSets = 14,
      exerciseCount = 4,
      hasMuscleSlots = false,
      estimatedDurationMinutes = 48,
      cycleStatus = CycleTemplateStatus.COMPLETE,
      branchId = "br_alpha",
      branchName = "Alpha Split",
    ),
  )
  return TemplatePickerUiState(
    loadState = UiLoadState.Success(
      TemplatePickerContent(
        selectedMode = PickerDeckMode.ROTATIONS,
        activeBranchId = "br_alpha",
        activeBranchName = "Alpha Split",
        activeRotationMuscleCounts = listOf(
          MuscleSetCount(MajorMuscleGroup.LEGS, 11),
          MuscleSetCount(MajorMuscleGroup.CHEST, 6),
          MuscleSetCount(MajorMuscleGroup.BACK, 6),
          MuscleSetCount(MajorMuscleGroup.SHOULDERS, 4),
          MuscleSetCount(MajorMuscleGroup.BICEPS, 3),
          MuscleSetCount(MajorMuscleGroup.TRICEPS, 3),
          MuscleSetCount(MajorMuscleGroup.CORE, 3),
        ),
        preselectedTemplateId = "tpl_upper_a",
        nextExpectedTemplate = branchCards.first(),
        bestFitTemplate = branchCards.first(),
        branchTemplates = branchCards,
        inactiveBranches = listOf(
          InactiveBranchUi(
            branchId = "br_ppl",
            branchName = "Push Pull Legs",
            templates = listOf(sampleWorkoutCard("tpl_ppl_push", "PPL Push", 15, 48, MajorMuscleGroup.CHEST, MajorMuscleGroup.SHOULDERS)),
            aggregatedMuscleCounts = listOf(
              MuscleSetCount(MajorMuscleGroup.CHEST, 9), MuscleSetCount(MajorMuscleGroup.BACK, 9),
              MuscleSetCount(MajorMuscleGroup.LEGS, 12), MuscleSetCount(MajorMuscleGroup.SHOULDERS, 6),
              MuscleSetCount(MajorMuscleGroup.BICEPS, 4), MuscleSetCount(MajorMuscleGroup.TRICEPS, 4),
            ),
          ),
        ),
        standaloneTemplates = listOf(sampleWorkoutCard("tpl_express", "Express Arms", 10, 32)),
        totalWorkoutsCount = 3,
        hasAnyCommitsForCopy = true,
      ),
    ),
  )
}

private fun pickerDenseWorkoutsState(): TemplatePickerUiState {
  val cards = listOf(
    sampleWorkoutCard("w1", "Upper A Strength", 16, 56, MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK, isExpected = true),
    sampleWorkoutCard("w2", "Lower A Quad Focus", 18, 62, MajorMuscleGroup.LEGS, MajorMuscleGroup.CORE),
    sampleWorkoutCard("w3", "Pull B Volume", 15, 50, MajorMuscleGroup.BACK, MajorMuscleGroup.BICEPS),
    sampleWorkoutCard("w4", "Push B Hypertrophy", 14, 46, MajorMuscleGroup.CHEST, MajorMuscleGroup.TRICEPS),
    sampleWorkoutCard("w5", "Zone 2 Engine Run", 6, 38, MajorMuscleGroup.CARDIO),
  )
  return TemplatePickerUiState(
    loadState = UiLoadState.Success(
      TemplatePickerContent(
        selectedMode = PickerDeckMode.WORKOUTS,
        activeBranchId = "br_alpha",
        activeBranchName = "Alpha Split",
        filteredWorkouts = cards,
        totalWorkoutsCount = cards.size,
        searchQuery = "",
        selectedFilterMuscles = setOf(WorkoutFilterMuscle.CHEST, WorkoutFilterMuscle.BACK),
        sortBy = WorkoutSortBy.SETS_DESC,
        setRangeFilter = WorkoutSetRange.STANDARD_13_18,
        activeDeload = true,
        injuredMuscleLabels = listOf("Shoulders"),
        hasAnyCommitsForCopy = true,
      ),
    ),
  )
}

private fun pickerVibesState(): TemplatePickerUiState {
  val bestFit = sampleWorkoutCard(
    id = "w_fit",
    name = "Fresh Pull Express",
    sets = 12,
    minutes = 35,
    MajorMuscleGroup.BACK,
    MajorMuscleGroup.BICEPS,
    isExpected = false,
  )
  val vibeNodes = MajorMuscleGroup.entries.mapIndexed { idx, group ->
    val fresh = when (group) {
      MajorMuscleGroup.BACK -> 85f
      MajorMuscleGroup.LEGS -> 55f
      MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS -> 38f
      MajorMuscleGroup.FOREARMS -> 62f
      else -> 96f
    }
    group to MuscleNodeUi(
      muscleId = group, label = group.displayName, nonagonScore = 0.85f + idx * 0.03f,
      nonagonScoreLabel = "0.90x", freshnessPct = fresh, freshnessLabel = "${fresh.toInt()}% fresh",
      seasonalLevel = 6 + idx, lifetimeLevel = 18 + idx,
      neglectState = if (group == MajorMuscleGroup.FOREARMS) NeglectState.WARNING else NeglectState.NONE,
      isColdStart = false,
    )
  }.toMap()
  return TemplatePickerUiState(
    loadState = UiLoadState.Success(
      TemplatePickerContent(
        selectedMode = PickerDeckMode.VIBES,
        bestFitTemplate = bestFit,
        selectedVibeMuscles = listOf(MajorLiftingMuscle.BACK, MajorLiftingMuscle.ARMS, MajorLiftingMuscle.CORE),
        vibeMuscleReadinessPct = mapOf(
          MajorLiftingMuscle.CHEST to 96, MajorLiftingMuscle.BACK to 85, MajorLiftingMuscle.LEGS to 55,
          MajorLiftingMuscle.SHOULDERS to 96, MajorLiftingMuscle.ARMS to 46, MajorLiftingMuscle.CORE to 96,
        ),
        vibeMuscleNodes = vibeNodes,
        vibeArmsNode = SharedMuscleNodeMapper.aggregateArmsNode(vibeNodes),
        totalWorkoutsCount = 6,
        hasAnyCommitsForCopy = true,
      ),
    ),
  )
}

private fun sampleWorkoutCard(
  id: String,
  name: String,
  sets: Int,
  minutes: Int,
  vararg muscles: MajorMuscleGroup = arrayOf(MajorMuscleGroup.BICEPS, MajorMuscleGroup.TRICEPS),
  isExpected: Boolean = false,
): TemplateCardUi = TemplateCardUi(
  templateId = id,
  name = name,
  musclesLabel = muscles.joinToString(" · ") { it.name.lowercase().replaceFirstChar { c -> c.uppercase() } },
  targetedMuscles = muscles.toList(),
  muscleSetCounts = muscles.mapIndexed { i, m -> MuscleSetCount(m, (sets / muscles.size) + if (i == 0) sets % muscles.size else 0) },
  totalWorkingSets = sets,
  exerciseCount = (sets / 3).coerceAtLeast(2),
  hasMuscleSlots = id == "w3",
  estimatedDurationMinutes = minutes,
  isTodayExpected = isExpected,
)
