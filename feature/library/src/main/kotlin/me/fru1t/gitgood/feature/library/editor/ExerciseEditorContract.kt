package me.fru1t.gitgood.feature.library.editor

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.library.ExerciseSaveReceipt
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.ui.UiLoadState

/** Discrete 3-tier muscle credit role (plus `NONE`) in View 29. */
enum class MuscleCreditRole(val tier: MuscleCreditTier?) {
  NONE(null),
  PRIMARY(MuscleCreditTier.PRIMARY),
  SYNERGIST(MuscleCreditTier.SYNERGIST),
  STABILIZER(MuscleCreditTier.STABILIZER),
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
  val originalExercise: Exercise? = null,
  val originalActiveVersion: ExerciseVersion? = null,
  val canonicalName: String = "",
  val synonymsInput: String = "",
  val movementVerb: MovementVerb = MovementVerb.PRESS,
  val equipmentType: EquipmentType = EquipmentType.BARBELL,
  val defaultLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val defaultImplementCount: Int = 1,
  val bodyweightFraction: Double = 0.0,
  val fixtures: Set<FixtureTag> = emptySet(),
  val isHidden: Boolean = false,
  val setupNotes: String = "",
  val defaultRestSeconds: Int? = 90,
  val globalDefaultRestSeconds: Int = XpEconomyConfig.Default.fallbackRestSeconds,
  val defaultStationPresetId: String? = null,
  val defaultStationLabel: String? = null,
  val needsStationDefaultPrompt: Boolean = false,
  val familyId: String? = null,
  val families: List<ExerciseFamily> = emptyList(),
  val stationPresets: List<StationPreset> = emptyList(),
  val muscleWeights: Map<MajorMuscleGroup, Double> = emptyMap(),
  val subRegionPercentages: Map<MajorMuscleGroup, Map<MuscleSubRegion, String>> = emptyMap(),
  val isCustomSubRegionsEnabled: Boolean = false,
  val selectedProfileId: String = MeasurementProfile.P01.id,
  val anchorDimension: AnchorDimension = AnchorDimension.WEIGHT,
  val anchorUnitClass: AnchorUnitClass = AnchorUnitClass.MASS_KG,
  val reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  val pinnedTrackedDimensions: Set<MetricDimension> = emptySet(),
  val isCustomProfileExpanded: Boolean = false,
  val systemicCostInput: String = "1.0",
  val freeformDescription: String = "",
  val localDuplicates: List<ExerciseListItem> = emptyList(),
  val isGeminiLoading: Boolean = false,
  val geminiRationale: String? = null,
  val geminiError: String? = null,
  val isCreateFamilyDialogVisible: Boolean = false,
  val newFamilyNameInput: String = "",
  val newFamilyPrimaryMuscle: MajorMuscleGroup = MajorMuscleGroup.CHEST,
  val newFamilyReactive: ReactiveDimension = ReactiveDimension.REPS,
  val newFamilySubRegionPercentages: Map<MuscleSubRegion, String> =
    ExerciseEditorValidation.toPercentStrings(emptyMap(), MajorMuscleGroup.CHEST),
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
  data class LoadModeSelected(val loadMode: LoadMode) : ExerciseEditorUiEvent
  data class DefaultImplementCountSelected(val count: Int) : ExerciseEditorUiEvent
  data class BodyweightFractionSelected(val fraction: Double) : ExerciseEditorUiEvent
  data class FixtureToggled(val fixture: FixtureTag) : ExerciseEditorUiEvent
  data class HiddenToggled(val hidden: Boolean) : ExerciseEditorUiEvent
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
  data class NewFamilyPrimaryMuscleSelected(val muscle: MajorMuscleGroup) : ExerciseEditorUiEvent
  data class NewFamilyReactiveSelected(val reactive: ReactiveDimension) : ExerciseEditorUiEvent
  data class NewFamilySubRegionPercentChanged(
    val subRegion: MuscleSubRegion,
    val text: String,
  ) : ExerciseEditorUiEvent

  data object ConfirmCreateFamily : ExerciseEditorUiEvent
  data object DismissCreateFamilyDialog : ExerciseEditorUiEvent

  data class MuscleRoleSelected(val muscle: MajorMuscleGroup, val role: MuscleCreditRole) : ExerciseEditorUiEvent
  data class ToggleCustomSubRegions(val enabled: Boolean) : ExerciseEditorUiEvent
  data class SubRegionPercentChanged(
    val muscle: MajorMuscleGroup,
    val subRegion: MuscleSubRegion,
    val text: String,
  ) : ExerciseEditorUiEvent

  data class MeasurementProfileSelected(val profile: MeasurementProfile) : ExerciseEditorUiEvent
  data object ToggleCustomProfileExpanded : ExerciseEditorUiEvent
  data class AnchorDimensionSelected(val anchor: AnchorDimension) : ExerciseEditorUiEvent
  data class AnchorUnitClassSelected(val unitClass: AnchorUnitClass) : ExerciseEditorUiEvent
  data class ReactiveDimensionSelected(val reactive: ReactiveDimension) : ExerciseEditorUiEvent
  data class PreferredSpeedUnitSelected(val unit: SpeedDisplayUnit?) : ExerciseEditorUiEvent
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
