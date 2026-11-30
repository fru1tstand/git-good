package me.fru1t.gitgood.feature.library.editor

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.library.ExerciseSaveReceipt
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.ui.UiLoadState

/** Role of a [MajorMuscleGroup] in an exercise's muscle credit breakdown. */
enum class MuscleCreditRole {
  NONE,
  PRIMARY,
  SECONDARY,
}

/** Conditional version-impact summary shown when editing an exercise with `>= 1` commit. */
@Immutable
data class VersionImpactInfo(
  val nextVersionNum: Int,
  val createsNewVersion: Boolean,
  val calibrationResets: Boolean,
  val isMidWorkout: Boolean,
  val summaryText: String,
)

/** Read-only version history entry rendered in View 29. */
@Immutable
data class VersionHistoryRowUi(
  val id: String,
  val versionNum: Int,
  val commitsCount: Int,
  val familyName: String,
  val profileSummary: String,
  val systemicCostFactor: Double,
  val musclesSummary: String,
  val createdAtUtc: Long,
)

/** Validation errors surfaced inline on View 29. */
@Immutable
data class EditorValidationErrors(
  val nameError: String? = null,
  val musclesError: String? = null,
  val subRegionErrors: Map<MajorMuscleGroup, String> = emptyMap(),
  val profileError: String? = null,
  val systemicCostError: String? = null,
  val restError: String? = null,
  val familyError: String? = null,
) {
  val hasErrors: Boolean
    get() = nameError != null ||
      musclesError != null ||
      subRegionErrors.isNotEmpty() ||
      profileError != null ||
      systemicCostError != null ||
      restError != null ||
      familyError != null
}

/** Full editable content for View 29 (`ExerciseEditorScreen`). */
@Immutable
data class ExerciseEditorContent(
  val exerciseId: String? = null,
  val isMidWorkout: Boolean = false,
  val totalCommitsCount: Int = 0,
  val originalActiveVersion: ExerciseVersion? = null,
  val canonicalName: String = "",
  val synonymsInput: String = "",
  val movementVerb: MovementVerb = MovementVerb.PRESS,
  val equipmentType: EquipmentType = EquipmentType.BARBELL,
  val isHidden: Boolean = false,
  val setupNotes: String = "",
  val defaultRestSeconds: Int? = null,
  val globalDefaultRestSeconds: Int = 120,
  val defaultStationPresetId: String? = null,
  val defaultStationLabel: String? = null,
  val isBodyweightRelative: Boolean = false,
  val familyId: String? = null,
  val families: List<ExerciseFamily> = emptyList(),
  val stationPresets: List<StationPreset> = emptyList(),
  val muscleWeights: Map<MajorMuscleGroup, Double> = emptyMap(),
  val subRegionPercentages: Map<MajorMuscleGroup, Map<MuscleSubRegion, String>> = emptyMap(),
  val anchorDimension: AnchorDimension = AnchorDimension.LOAD,
  val anchorUnitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
  val reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
  val pinnedTrackedDimensions: Set<MetricDimension> = emptySet(),
  val systemicCostInput: String = "1.0",
  val freeformDescription: String = "",
  val localDuplicates: List<ExerciseListItem> = emptyList(),
  val isGeminiLoading: Boolean = false,
  val geminiRationale: String? = null,
  val geminiError: String? = null,
  val isCreateFamilyDialogVisible: Boolean = false,
  val newFamilyNameInput: String = "",
  val newFamilyReactive: ReactiveDimension = ReactiveDimension.REPS,
  val newFamilyError: String? = null,
  val isRestDialogVisible: Boolean = false,
  val isVersionHistoryExpanded: Boolean = false,
  val versionHistory: List<VersionHistoryRowUi> = emptyList(),
  val versionImpact: VersionImpactInfo? = null,
  val validationErrors: EditorValidationErrors = EditorValidationErrors(),
  val isSaving: Boolean = false,
  val saveError: String? = null,
) {
  val isEditing: Boolean get() = exerciseId != null
}

/** Top-level UI state wrapper for View 29. */
@Immutable
data class ExerciseEditorUiState(
  val loadState: UiLoadState<ExerciseEditorContent> = UiLoadState.Loading,
)

/** All user interactions on View 29. */
sealed interface ExerciseEditorUiEvent {
  data object RetryLoad : ExerciseEditorUiEvent
  data object CancelClicked : ExerciseEditorUiEvent
  data object SaveClicked : ExerciseEditorUiEvent

  data class FreeformDescriptionChanged(val text: String) : ExerciseEditorUiEvent
  data object AssistWithGeminiClicked : ExerciseEditorUiEvent
  data object CancelGeminiClicked : ExerciseEditorUiEvent
  data object RetryGeminiClicked : ExerciseEditorUiEvent
  data class UseDuplicateClicked(val exerciseId: String, val isHidden: Boolean) : ExerciseEditorUiEvent

  data class CanonicalNameChanged(val text: String) : ExerciseEditorUiEvent
  data class SynonymsChanged(val text: String) : ExerciseEditorUiEvent
  data class MovementVerbSelected(val verb: MovementVerb) : ExerciseEditorUiEvent
  data class EquipmentTypeSelected(val equipment: EquipmentType) : ExerciseEditorUiEvent
  data class HiddenToggled(val hidden: Boolean) : ExerciseEditorUiEvent
  data class BodyweightRelativeToggled(val enabled: Boolean) : ExerciseEditorUiEvent
  data class SetupNotesChanged(val text: String) : ExerciseEditorUiEvent
  data class SystemicCostChanged(val text: String) : ExerciseEditorUiEvent

  data object OpenRestPickerClicked : ExerciseEditorUiEvent
  data class RestSecondsConfirmed(val seconds: Int) : ExerciseEditorUiEvent
  data object DismissRestPicker : ExerciseEditorUiEvent
  data object ClearRestOverrideClicked : ExerciseEditorUiEvent

  data object PickDefaultStationClicked : ExerciseEditorUiEvent
  data object ClearDefaultStationClicked : ExerciseEditorUiEvent

  data class FamilySelected(val familyId: String) : ExerciseEditorUiEvent
  data object OpenCreateFamilyDialog : ExerciseEditorUiEvent
  data class NewFamilyNameChanged(val text: String) : ExerciseEditorUiEvent
  data class NewFamilyReactiveSelected(val reactive: ReactiveDimension) : ExerciseEditorUiEvent
  data object ConfirmCreateFamily : ExerciseEditorUiEvent
  data object DismissCreateFamilyDialog : ExerciseEditorUiEvent

  data class MuscleRoleSelected(val muscle: MajorMuscleGroup, val role: MuscleCreditRole) : ExerciseEditorUiEvent
  data class SecondaryWeightChanged(val muscle: MajorMuscleGroup, val weight: Double) : ExerciseEditorUiEvent
  data class SubRegionPercentChanged(
    val muscle: MajorMuscleGroup,
    val subRegion: MuscleSubRegion,
    val text: String,
  ) : ExerciseEditorUiEvent

  data class AnchorDimensionSelected(val anchor: AnchorDimension) : ExerciseEditorUiEvent
  data class AnchorUnitClassSelected(val unitClass: AnchorUnitClass) : ExerciseEditorUiEvent
  data class ReactiveDimensionSelected(val reactive: ReactiveDimension) : ExerciseEditorUiEvent
  data class PinnedDimensionToggled(val dimension: MetricDimension) : ExerciseEditorUiEvent

  data object ToggleVersionHistory : ExerciseEditorUiEvent
  data object DismissSaveError : ExerciseEditorUiEvent
}

/** One-shot effects emitted by View 29. */
sealed interface ExerciseEditorUiEffect {
  data class ExerciseCreated(val exerciseId: String) : ExerciseEditorUiEffect
  data class ExerciseSaved(val receipt: ExerciseSaveReceipt) : ExerciseEditorUiEffect
  data class Navigate(val route: NavRoute) : ExerciseEditorUiEffect
  data object NavigateBack : ExerciseEditorUiEffect
  data class ShowMessage(val message: String) : ExerciseEditorUiEffect
}
