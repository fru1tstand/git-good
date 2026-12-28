package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SelectedMuscleSlotResult
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
enum class SelectorSlotTab {
  MUSCLE_SLOT,
  FAMILY_SLOT,
}

@Immutable
data class ExerciseSelectorUiState(
  val mode: ExerciseSelectorMode = ExerciseSelectorMode.ACTIVE_WORKOUT,
  val searchQuery: String = "",
  val selectedMuscle: MajorMuscleGroup? = null,
  val lockedMuscle: MajorMuscleGroup? = null,
  val selectedVerb: MovementVerb? = null,
  val selectedEquipment: EquipmentType? = null,
  val showHidden: Boolean = false,
  val isFiltersExpanded: Boolean = false,
  val expandedFamilyIds: Set<String> = emptySet(),
  val revealedHiddenFamilyIds: Set<String> = emptySet(),
  val collapsedMuscleGroups: Set<MajorMuscleGroup> = emptySet(),
  val hiddenMatchCount: Int = 0,
  val showMuscleSlotOption: Boolean = false,
  val isMuscleSlotPanelExpanded: Boolean = false,
  val activeSlotTab: SelectorSlotTab = SelectorSlotTab.MUSCLE_SLOT,
  val slotMajorMuscle: MajorMuscleGroup = MajorMuscleGroup.CHEST,
  val slotSubRegion: MuscleSubRegion? = null,
  val slotMovementVerb: MovementVerb? = null,
  val availableFamiliesForSlot: List<ExerciseFamily> = emptyList(),
  val isSubmitting: Boolean = false,
  val actionError: String? = null,
  val loadState: UiLoadState<ExerciseSelectorCatalogContent> = UiLoadState.Loading,
) {
  val isMuscleLocked: Boolean
    get() = lockedMuscle != null

  val activeSecondaryFilterCount: Int
    get() = (if (selectedVerb != null) 1 else 0) +
      (if (selectedEquipment != null) 1 else 0) +
      (if (showHidden) 1 else 0)

  val hasActiveFilters: Boolean
    get() = searchQuery.isNotBlank() ||
      (selectedMuscle != null && lockedMuscle == null) ||
      selectedVerb != null ||
      selectedEquipment != null
}

@Immutable
data class ExerciseSelectorCatalogContent(
  val items: List<ExerciseSelectorRowUi>,
  val families: List<ExerciseFamilyGroupUi> = emptyList(),
  val muscleSections: List<ExerciseMuscleSectionUi> = emptyList(),
  val focusSections: List<ExerciseFocusSectionUi> = emptyList(),
  val hiddenMatchCount: Int = 0,
)

@Immutable
data class ExerciseFocusSectionUi(
  val tier: MuscleCreditTier,
  val label: String,
  val families: List<ExerciseFamilyGroupUi>,
)

@Immutable
data class ExerciseMuscleSectionUi(
  val muscle: MajorMuscleGroup?,
  val label: String,
  val families: List<ExerciseFamilyGroupUi>,
)

@Immutable
data class ExerciseFamilyGroupUi(
  val familyId: String,
  val familyName: String,
  val primaryMuscle: MajorMuscleGroup?,
  val variants: List<ExerciseSelectorRowUi>,
  val hiddenVariants: List<ExerciseSelectorRowUi> = emptyList(),
  val equipmentLabels: List<String>,
  val totalCommitsCount: Int,
  val isMuscleMatch: Boolean,
  val focusTier: MuscleCreditTier? = null,
  val hasActiveInjury: Boolean,
) {
  val hiddenCount: Int get() = hiddenVariants.size
}

@Immutable
data class ExerciseSelectorRowUi(
  val exerciseId: String,
  val canonicalName: String,
  val variantChipLabel: String = canonicalName,
  val familyId: String = "",
  val familyName: String,
  val primaryMusclesLabel: String,
  val movementVerbLabel: String,
  val equipmentLabel: String,
  val isHidden: Boolean,
  val hasActiveInjury: Boolean,
  val totalCommitsCount: Int,
  val primaryMuscle: MajorMuscleGroup? = null,
  val matchedMuscles: Set<MajorMuscleGroup> = primaryMuscle?.let { setOf(it) } ?: emptySet(),
  val focusTierForSelectedMuscle: MuscleCreditTier? = null,
)

sealed interface ExerciseSelectorUiEvent {
  data object RetryLoad : ExerciseSelectorUiEvent
  data object CloseClicked : ExerciseSelectorUiEvent
  data object DismissActionError : ExerciseSelectorUiEvent
  data class SearchQueryChanged(val query: String) : ExerciseSelectorUiEvent
  data class MuscleFilterToggled(val muscle: MajorMuscleGroup) : ExerciseSelectorUiEvent
  data class MovementVerbFilterToggled(val verb: MovementVerb) : ExerciseSelectorUiEvent
  data class EquipmentFilterToggled(val equipment: EquipmentType) : ExerciseSelectorUiEvent
  data object ShowHiddenToggled : ExerciseSelectorUiEvent
  data object ToggleFiltersExpanded : ExerciseSelectorUiEvent
  data object ClearFiltersClicked : ExerciseSelectorUiEvent
  data class MuscleSectionToggled(val muscle: MajorMuscleGroup) : ExerciseSelectorUiEvent
  data class FamilyToggled(val familyId: String) : ExerciseSelectorUiEvent
  data class FamilyHiddenRevealedToggled(val familyId: String) : ExerciseSelectorUiEvent
  data class ExerciseClicked(val exerciseId: String) : ExerciseSelectorUiEvent
  data class ToggleHiddenClicked(
    val exerciseId: String,
    val currentlyHidden: Boolean,
  ) : ExerciseSelectorUiEvent

  data class EditExerciseClicked(val exerciseId: String) : ExerciseSelectorUiEvent
  data class CreatedExerciseReturned(val exerciseId: String) : ExerciseSelectorUiEvent
  data object AddNewExerciseClicked : ExerciseSelectorUiEvent
  data object ToggleMuscleSlotPanel : ExerciseSelectorUiEvent
  data class SlotTabSelected(val tab: SelectorSlotTab) : ExerciseSelectorUiEvent
  data class SlotMajorMuscleSelected(val muscle: MajorMuscleGroup) : ExerciseSelectorUiEvent
  data class SlotSubRegionSelected(val subRegion: MuscleSubRegion?) : ExerciseSelectorUiEvent
  data class SlotMovementVerbSelected(val verb: MovementVerb?) : ExerciseSelectorUiEvent
  data object ConfirmMuscleSlotClicked : ExerciseSelectorUiEvent
  data class ConfirmFamilySlotClicked(val familyId: String) : ExerciseSelectorUiEvent
}

sealed interface ExerciseSelectorUiEffect {
  data class AddedToActiveWorkout(
    val exerciseId: String,
    val draftExerciseId: String,
  ) : ExerciseSelectorUiEffect

  data class ReturnSelectedExerciseId(val exerciseId: String) : ExerciseSelectorUiEffect
  data class ReturnMuscleSlot(
    val result: SelectedMuscleSlotResult,
    val serializedJson: String,
  ) : ExerciseSelectorUiEffect

  data class ReturnFamilySlot(val familyId: String) : ExerciseSelectorUiEffect

  data class Navigate(val route: NavRoute) : ExerciseSelectorUiEffect
  data object NavigateBack : ExerciseSelectorUiEffect
}
