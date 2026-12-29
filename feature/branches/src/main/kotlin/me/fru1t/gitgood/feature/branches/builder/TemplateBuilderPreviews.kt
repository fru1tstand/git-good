package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.SubRegionBalancePreviewItem
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

@Preview(name = "Workout Builder Empty (344dp)", widthDp = 344, heightDp = 800, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderEmptyFoldedPreview() {
  GitGoodTheme { TemplateBuilderScreenContent(state = emptyWorkoutState(), onEvent = {}) }
}

@Preview(name = "Workout Builder Populated (390dp)", widthDp = 390, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderPopulatedPhonePreview() {
  GitGoodTheme { TemplateBuilderScreenContent(state = populatedWorkoutState(), onEvent = {}) }
}

@Preview(name = "Workout Builder Unfolded (674dp)", widthDp = 674, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderPopulatedUnfoldedPreview() {
  GitGoodTheme { TemplateBuilderScreenContent(state = populatedWorkoutState(), onEvent = {}) }
}

@Preview(name = "Workout Drawer Workout Tab (390dp)", widthDp = 390, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderWorkoutTabPreview() {
  GitGoodTheme {
    TemplateBuilderScreenContent(
      state = populatedWorkoutState(isDrawerOpen = true, activeTab = TemplateBalanceTab.WORKOUT),
      onEvent = {},
    )
  }
}

@Preview(name = "Workout Drawer Rotation Tab (390dp)", widthDp = 390, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderRotationTabPreview() {
  GitGoodTheme {
    TemplateBuilderScreenContent(
      state = populatedWorkoutState(isDrawerOpen = true, activeTab = TemplateBalanceTab.ROTATION),
      onEvent = {},
    )
  }
}

@Preview(name = "Workout Builder Folded (344dp)", widthDp = 344, heightDp = 800, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderPopulatedFoldedPreview() {
  GitGoodTheme { TemplateBuilderScreenContent(state = populatedWorkoutState(), onEvent = {}) }
}

@Preview(name = "Workout Drawer Sub-Regions (390dp)", widthDp = 390, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderWorkoutSubRegionsPreview() {
  GitGoodTheme {
    val content = (populatedWorkoutState().loadState as UiLoadState.Success).data
    Box(modifier = Modifier.fillMaxSize().background(GitGoodTheme.colors.canvas)) {
      TemplateBuilderFooterDrawer(
        content = content,
        activeTab = TemplateBalanceTab.WORKOUT,
        focusAndSelectName = false,
        initialShowSubRegions = true,
        onEvent = {},
      )
    }
  }
}

@Preview(name = "Muscle Slot Sheet Folded (344dp)", widthDp = 344, heightDp = 800, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderMuscleSlotSheetFoldedPreview() {
  GitGoodTheme {
    TemplateBuilderScreenContent(state = populatedWorkoutState(editingItemId = "i3"), onEvent = {})
  }
}

@Preview(name = "Muscle Slot Sheet Phone (390dp)", widthDp = 390, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderMuscleSlotSheetPhonePreview() {
  GitGoodTheme {
    TemplateBuilderScreenContent(state = populatedWorkoutState(editingItemId = "i3"), onEvent = {})
  }
}

@Preview(name = "Muscle Slot Sheet Unfolded (674dp)", widthDp = 674, heightDp = 960, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TemplateBuilderMuscleSlotSheetUnfoldedPreview() {
  GitGoodTheme {
    TemplateBuilderScreenContent(state = populatedWorkoutState(editingItemId = "i3"), onEvent = {})
  }
}

private fun emptyWorkoutState(): TemplateBuilderUiState = TemplateBuilderUiState(
  loadState = UiLoadState.Success(
    TemplateBuilderUiMapper.mapContent(
      name = "",
      items = emptyList(),
      exercisesById = emptyMap(),
      defaultRestSeconds = 120,
      hasUnsavedChanges = false,
      isSubmitting = false,
    ),
  ),
)

private fun populatedWorkoutState(
  isDrawerOpen: Boolean = false,
  activeTab: TemplateBalanceTab = TemplateBalanceTab.WORKOUT,
  editingItemId: String? = null,
): TemplateBuilderUiState {
  val fam = ExerciseFamily("fam_press", "Bench Press", MajorMuscleGroup.CHEST, ReactiveDimension.REPS)
  val ex1 = Exercise(
    uuid = "ex_1",
    canonicalName = "Flat Barbell Bench Press",
    activeVersionId = "ver_1",
    movementVerb = MovementVerb.PRESS,
    equipmentType = EquipmentType.BARBELL,
    defaultRestSeconds = 120,
    createdAtUtc = 1L,
  )
  val ver1 = ExerciseVersion(
    id = "ver_1",
    exerciseId = "ex_1",
    versionNum = 1,
    majorSubregionRatios = MajorSubregionRatios(
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      subRegionShares = mapOf(MajorMuscleGroup.CHEST to mapOf(MuscleSubRegion.MID_CHEST to 1.0)),
    ),
    measurementProfile = MeasurementProfile.P01,
    familyId = "fam_press",
    systemicCostFactor = 1.0,
    createdAtUtc = 1L,
  )
  val ex2 = Exercise(
    uuid = "ex_2",
    canonicalName = "Incline Dumbbell Fly",
    activeVersionId = "ver_2",
    movementVerb = MovementVerb.FLY,
    equipmentType = EquipmentType.DUMBBELL,
    defaultRestSeconds = 90,
    createdAtUtc = 1L,
  )
  val ver2 = ExerciseVersion(
    id = "ver_2",
    exerciseId = "ex_2",
    versionNum = 1,
    majorSubregionRatios = MajorSubregionRatios(
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      subRegionShares = mapOf(MajorMuscleGroup.CHEST to mapOf(MuscleSubRegion.UPPER_CHEST to 1.0)),
    ),
    measurementProfile = MeasurementProfile.P01,
    familyId = "fam_press",
    systemicCostFactor = 1.0,
    createdAtUtc = 1L,
  )
  val exercisesById = mapOf(
    "ex_1" to ExerciseWithActiveVersion(ex1, ver1, fam),
    "ex_2" to ExerciseWithActiveVersion(ex2, ver2, fam),
  )
  val items = listOf(
    EditableTemplateItem("i1", itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_1", targetSetCount = 3, warmupSetCount = 1, warmupFlags = listOf(true, false, false, false), supersetGroupId = "ss_1"),
    EditableTemplateItem("i2", itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_2", targetSetCount = 3, supersetGroupId = "ss_1"),
    EditableTemplateItem("i3", itemType = TemplateItemType.MUSCLE_SLOT, slotMajorMuscle = MajorMuscleGroup.BACK, targetSetCount = 4, warmupSetCount = 1, warmupFlags = listOf(true, false, false, false, false)),
  )
  val workoutShares = MajorMuscleGroup.entries.associateWith {
    when (it) {
      MajorMuscleGroup.CHEST -> 0.40
      MajorMuscleGroup.BACK -> 0.35
      MajorMuscleGroup.LEGS -> 0.25
      else -> 0.0
    }
  }
  val targetShares = MajorMuscleGroup.defaultNonagonTargetShares()
  val workoutPreview = BalancePreview(
    nonagonProjectedScores = MajorMuscleGroup.entries.associateWith { (workoutShares[it] ?: 0.0) / (targetShares[it] ?: 0.1) },
    projectedMuscleShares = workoutShares,
    targetMuscleShares = targetShares,
    subRegionPreviews = mapOf(
      MajorMuscleGroup.CHEST to listOf(
        SubRegionBalancePreviewItem(MuscleSubRegion.MID_CHEST, 0.55, 0.5),
        SubRegionBalancePreviewItem(MuscleSubRegion.UPPER_CHEST, 0.45, 0.3),
      ),
      MajorMuscleGroup.BACK to listOf(
        SubRegionBalancePreviewItem(MuscleSubRegion.LATS, 0.60, 0.45),
        SubRegionBalancePreviewItem(MuscleSubRegion.UPPER_BACK, 0.40, 0.35),
      ),
      MajorMuscleGroup.LEGS to listOf(
        SubRegionBalancePreviewItem(MuscleSubRegion.QUADS, 0.52, 0.40),
        SubRegionBalancePreviewItem(MuscleSubRegion.HAMSTRINGS, 0.40, 0.35),
        SubRegionBalancePreviewItem(MuscleSubRegion.ABDUCTORS, 0.08, 0.0),
      ),
    ),
  )
  val rotationPreview = BalancePreview(
    nonagonProjectedScores = MajorMuscleGroup.entries.associateWith { 0.95 },
    projectedMuscleShares = targetShares,
    targetMuscleShares = targetShares,
  )
  val content = TemplateBuilderUiMapper.mapContent(
    name = "Push + Back",
    items = items,
    exercisesById = exercisesById,
    familiesById = mapOf("fam_press" to fam),
    defaultRestSeconds = 120,
    hasUnsavedChanges = true,
    isSubmitting = false,
    workoutBalancePreview = workoutPreview,
    rotationBalancePreview = rotationPreview,
    rotationContextName = "Upper / Lower",
    hasRotationContext = true,
  )
  return TemplateBuilderUiState(
    templateId = "tpl_preview",
    isEditMode = true,
    loadState = UiLoadState.Success(content),
    isSettingsDrawerOpen = isDrawerOpen,
    activeBalanceTab = activeTab,
    editingItemLocalId = editingItemId,
  )
}
