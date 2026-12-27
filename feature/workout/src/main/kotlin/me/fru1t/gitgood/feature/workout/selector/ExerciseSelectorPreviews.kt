package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class ExerciseSelectorPreviewProvider : PreviewParameterProvider<ExerciseSelectorUiState> {
  override val values: Sequence<ExerciseSelectorUiState> = sequenceOf(
    unlockedWithExpandedFamilyState(),
    muscleLockedPlaceholderState(),
    expandedFiltersDrawerState(),
  )
}

@Preview(
  name = "Exercise Selector States (390dp)",
  widthDp = 390,
  heightDp = 844,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun ExerciseSelectorStatesPhonePreview(
  @PreviewParameter(ExerciseSelectorPreviewProvider::class) state: ExerciseSelectorUiState,
) {
  GitGoodTheme {
    ExerciseSelectorScreenContent(state = state, onEvent = {})
  }
}

@Preview(
  name = "Exercise Selector Folded (344dp)",
  widthDp = 344,
  heightDp = 760,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun ExerciseSelectorFoldedPreview() {
  GitGoodTheme {
    ExerciseSelectorScreenContent(state = unlockedWithExpandedFamilyState(), onEvent = {})
  }
}

@Preview(
  name = "Exercise Selector Locked Unfolded (674dp)",
  widthDp = 674,
  heightDp = 844,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun ExerciseSelectorLockedUnfoldedPreview() {
  GitGoodTheme {
    ExerciseSelectorScreenContent(state = muscleLockedPlaceholderState(), onEvent = {})
  }
}

@Preview(
  name = "Exercise Selector Filters Expanded (390dp)",
  widthDp = 390,
  heightDp = 844,
  showBackground = true,
  backgroundColor = CANVAS_BG,
)
@Composable
private fun ExerciseSelectorFiltersExpandedPreview() {
  GitGoodTheme {
    ExerciseSelectorScreenContent(state = expandedFiltersDrawerState(), onEvent = {})
  }
}

private fun sampleFamilies(): List<ExerciseFamilyGroupUi> {
  val benchBarbell = ExerciseSelectorRowUi(
    exerciseId = "ex_bench_bb",
    canonicalName = "Barbell Bench Press",
    familyId = "fam_horiz_press",
    familyName = "Horizontal Press",
    primaryMusclesLabel = "Chest",
    movementVerbLabel = "Press",
    equipmentLabel = "Barbell",
    variantChipLabel = "Barbell",
    isHidden = false,
    hasActiveInjury = false,
    totalCommitsCount = 18,
    primaryMuscle = MajorMuscleGroup.CHEST,
  )
  val benchDumbbell = ExerciseSelectorRowUi(
    exerciseId = "ex_bench_db",
    canonicalName = "Dumbbell Bench Press",
    familyId = "fam_horiz_press",
    familyName = "Horizontal Press",
    primaryMusclesLabel = "Chest",
    movementVerbLabel = "Press",
    equipmentLabel = "Dumbbell",
    variantChipLabel = "Dumbbell",
    isHidden = false,
    hasActiveInjury = false,
    totalCommitsCount = 9,
    primaryMuscle = MajorMuscleGroup.CHEST,
  )
  val rowCable = ExerciseSelectorRowUi(
    exerciseId = "ex_row_cable",
    canonicalName = "Seated Cable Row",
    familyId = "fam_horiz_row",
    familyName = "Horizontal Row",
    primaryMusclesLabel = "Back",
    movementVerbLabel = "Row",
    equipmentLabel = "Cable",
    variantChipLabel = "Seated Cable",
    isHidden = false,
    hasActiveInjury = false,
    totalCommitsCount = 14,
    primaryMuscle = MajorMuscleGroup.BACK,
  )
  return listOf(
    ExerciseFamilyGroupUi(
      familyId = "fam_horiz_press",
      familyName = "Horizontal Press",
      primaryMuscle = MajorMuscleGroup.CHEST,
      variants = listOf(benchBarbell, benchDumbbell),
      equipmentLabels = listOf("Barbell", "Dumbbell"),
      totalCommitsCount = 27,
      isMuscleMatch = true,
      hasActiveInjury = false,
    ),
    ExerciseFamilyGroupUi(
      familyId = "fam_horiz_row",
      familyName = "Horizontal Row",
      primaryMuscle = MajorMuscleGroup.BACK,
      variants = listOf(rowCable),
      equipmentLabels = listOf("Cable"),
      totalCommitsCount = 14,
      isMuscleMatch = false,
      hasActiveInjury = false,
    ),
  )
}

private fun unlockedWithExpandedFamilyState(): ExerciseSelectorUiState {
  val families = sampleFamilies()
  return ExerciseSelectorUiState(
    mode = ExerciseSelectorMode.ACTIVE_WORKOUT,
    expandedFamilyIds = setOf("fam_horiz_press"),
    loadState = UiLoadState.Success(
      ExerciseSelectorCatalogContent(
        items = families.flatMap { it.variants },
        families = families,
      ),
    ),
  )
}

private fun muscleLockedPlaceholderState(): ExerciseSelectorUiState {
  val chestFamily = sampleFamilies().first()
  return ExerciseSelectorUiState(
    mode = ExerciseSelectorMode.RETRO_LOGGER,
    selectedMuscle = MajorMuscleGroup.CHEST,
    lockedMuscle = MajorMuscleGroup.CHEST,
    expandedFamilyIds = setOf(chestFamily.familyId),
    loadState = UiLoadState.Success(
      ExerciseSelectorCatalogContent(
        items = chestFamily.variants,
        families = listOf(chestFamily),
      ),
    ),
  )
}

private fun expandedFiltersDrawerState(): ExerciseSelectorUiState {
  val families = sampleFamilies()
  return ExerciseSelectorUiState(
    mode = ExerciseSelectorMode.TEMPLATE_BUILDER,
    showMuscleSlotOption = true,
    isFiltersExpanded = true,
    showHidden = true,
    loadState = UiLoadState.Success(
      ExerciseSelectorCatalogContent(
        items = families.flatMap { it.variants },
        families = families,
      ),
    ),
  )
}
