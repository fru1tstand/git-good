package me.fru1t.gitgood.feature.library.list

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.contracts.library.MergePreview
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.UiLoadState

/** Display row for an exercise inside Library Exercises (`View 13` / `View 28`). */
@Immutable
data class ExerciseLibraryRowUi(
  val id: String,
  val canonicalName: String,
  val variantChipLabel: String,
  val familyId: String,
  val familyName: String,
  val primaryMuscle: MajorMuscleGroup,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val equipmentLabel: String,
  val loadMode: LoadMode,
  val loadModeLabel: String,
  val bodyweightFraction: Double,
  val primaryMusclesLabel: String,
  val isHidden: Boolean,
  val activeVersionNum: Int,
  val totalCommitsCount: Int,
  val referencedByTemplateIds: List<String>,
)

/** Family accordion section nested under a [ExerciseLibraryMuscleGroupUi]. */
@Immutable
data class ExerciseLibraryFamilyGroupUi(
  val familyId: String,
  val familyName: String,
  val primaryMuscle: MajorMuscleGroup,
  val reactiveDimension: ReactiveDimension,
  val variants: List<ExerciseLibraryRowUi>,
  val hiddenVariantCount: Int = 0,
)

/** Top-level muscle group section (`Muscle -> ExerciseFamily -> Variant`). */
@Immutable
data class ExerciseLibraryMuscleGroupUi(
  val muscle: MajorMuscleGroup,
  val families: List<ExerciseLibraryFamilyGroupUi>,
  val visibleVariantCount: Int,
  val hiddenVariantCount: Int = 0,
)

/** State for the Merge Confirmation Modal. */
@Immutable
data class MergeModalState(
  val sourceExerciseId: String,
  val sourceName: String,
  val candidates: List<ExerciseLibraryRowUi>,
  val targetQuery: String = "",
  val selectedTargetId: String? = null,
  val isPreviewLoading: Boolean = false,
  val preview: MergePreview? = null,
  val isMerging: Boolean = false,
  val errorMessage: String? = null,
)

/** Guardrail-enforced delete modal states. */
@Immutable
sealed interface DeleteModalState {
  val exerciseId: String
  val exerciseName: String

  data class BlockedHasCommits(
    override val exerciseId: String,
    override val exerciseName: String,
    val commitCount: Int,
  ) : DeleteModalState

  data class NeedsTemplateReplacement(
    override val exerciseId: String,
    override val exerciseName: String,
    val templateCount: Int,
    val replacementCandidates: List<ExerciseLibraryRowUi>,
    val selectedReplacementId: String? = null,
    val isDeleting: Boolean = false,
    val errorMessage: String? = null,
  ) : DeleteModalState

  data class ConfirmImmediate(
    override val exerciseId: String,
    override val exerciseName: String,
    val isDeleting: Boolean = false,
    val errorMessage: String? = null,
  ) : DeleteModalState
}

/** UI state for the Library Exercises tab (`ExerciseLibraryViewModel`). */
@Immutable
data class ExerciseLibraryUiState(
  val searchQuery: String = "",
  val selectedMuscle: MajorMuscleGroup? = null,
  val selectedVerb: MovementVerb? = null,
  val selectedEquipment: EquipmentType? = null,
  val selectedFamilyId: String? = null,
  val families: List<ExerciseFamily> = emptyList(),
  val muscleGroups: List<ExerciseLibraryMuscleGroupUi> = emptyList(),
  val collapsedMuscles: Set<MajorMuscleGroup> = emptySet(),
  val expandedFamilyIds: Set<String> = emptySet(),
  val showHidden: Boolean = false,
  val hiddenMatchCount: Int = 0,
  val totalHiddenCount: Int = 0,
  val totalVisibleCount: Int = 0,
  val stationPresetsCount: Int = 0,
  val isProfilesSheetOpen: Boolean = false,
  val isBulkMode: Boolean = false,
  val selectedExerciseIds: Set<String> = emptySet(),
  val consolidationSuggestions: List<ConsolidationSuggestion> = emptyList(),
  val loadState: UiLoadState<List<ExerciseLibraryRowUi>> = UiLoadState.Loading,
  val mergeModal: MergeModalState? = null,
  val deleteModal: DeleteModalState? = null,
  val isMutating: Boolean = false,
  val actionError: String? = null,
) {
  val hasActiveDiscoveryFilters: Boolean
    get() = searchQuery.isNotBlank() ||
      selectedMuscle != null ||
      selectedVerb != null ||
      selectedEquipment != null ||
      selectedFamilyId != null

  val activeSecondaryFilterCount: Int
    get() = (if (selectedVerb != null) 1 else 0) +
      (if (selectedEquipment != null) 1 else 0) +
      (if (showHidden) 1 else 0)
}

/** All user interactions on the Library Exercises tab. */
sealed interface ExerciseLibraryUiEvent {
  data object RetryLoad : ExerciseLibraryUiEvent
  data object BackClicked : ExerciseLibraryUiEvent
  data object CreateExerciseClicked : ExerciseLibraryUiEvent
  data object ManageStationPresetsClicked : ExerciseLibraryUiEvent
  data object OpenProfilesSheet : ExerciseLibraryUiEvent
  data object DismissProfilesSheet : ExerciseLibraryUiEvent
  data class ProfileItemClicked(val profileId: String) : ExerciseLibraryUiEvent

  data class SearchQueryChanged(val query: String) : ExerciseLibraryUiEvent
  data class MuscleFilterToggled(val muscle: MajorMuscleGroup) : ExerciseLibraryUiEvent
  data class VerbFilterToggled(val verb: MovementVerb) : ExerciseLibraryUiEvent
  data class EquipmentFilterToggled(val equipment: EquipmentType) : ExerciseLibraryUiEvent
  data class FamilyFilterToggled(val familyId: String) : ExerciseLibraryUiEvent
  data class ToggleMuscleExpanded(val muscle: MajorMuscleGroup) : ExerciseLibraryUiEvent
  data class ToggleFamilyExpanded(val familyId: String) : ExerciseLibraryUiEvent
  data object ShowHiddenToggled : ExerciseLibraryUiEvent
  data object ClearFiltersClicked : ExerciseLibraryUiEvent

  data object ToggleBulkMode : ExerciseLibraryUiEvent
  data class ToggleSelectExercise(val exerciseId: String) : ExerciseLibraryUiEvent
  data object BulkHideSelectedClicked : ExerciseLibraryUiEvent
  data object BulkUnhideSelectedClicked : ExerciseLibraryUiEvent
  data object ClearBulkSelectionClicked : ExerciseLibraryUiEvent

  data class ConsolidationIgnoreClicked(
    val exerciseId: String,
    val suggestedCanonicalName: String,
  ) : ExerciseLibraryUiEvent

  data class ConsolidationRenameMineClicked(
    val exerciseId: String,
    val newCanonicalName: String,
  ) : ExerciseLibraryUiEvent

  data class ConsolidationBatchRenameFamilyClicked(val familyId: String) : ExerciseLibraryUiEvent

  data class ExerciseRowClicked(val exerciseId: String) : ExerciseLibraryUiEvent
  data class ToggleExerciseHiddenClicked(
    val exerciseId: String,
    val currentlyHidden: Boolean,
  ) : ExerciseLibraryUiEvent

  data class OpenMergeModal(val sourceExerciseId: String) : ExerciseLibraryUiEvent
  data class MergeTargetQueryChanged(val query: String) : ExerciseLibraryUiEvent
  data class MergeTargetSelected(val targetExerciseId: String) : ExerciseLibraryUiEvent
  data object ConfirmMergeClicked : ExerciseLibraryUiEvent
  data object DismissMergeModal : ExerciseLibraryUiEvent

  data class RequestDeleteExercise(val exerciseId: String) : ExerciseLibraryUiEvent
  data class DeleteBlockedHideClicked(val exerciseId: String) : ExerciseLibraryUiEvent
  data class DeleteBlockedMergeClicked(val exerciseId: String) : ExerciseLibraryUiEvent
  data class DeleteReplacementSelected(val replacementId: String) : ExerciseLibraryUiEvent
  data object ConfirmDeleteClicked : ExerciseLibraryUiEvent
  data object DismissDeleteModal : ExerciseLibraryUiEvent

  data object DismissActionError : ExerciseLibraryUiEvent
}

/** One-shot navigation & message effects from [ExerciseLibraryViewModel]. */
sealed interface ExerciseLibraryUiEffect {
  data class Navigate(val route: NavRoute) : ExerciseLibraryUiEffect
  data object NavigateBack : ExerciseLibraryUiEffect
  data class ShowMessage(val message: String) : ExerciseLibraryUiEffect
}
