package me.fru1t.gitgood.feature.workout.swap

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.SwapScope
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
enum class SmartSwapStep {
  CANDIDATE_LIST,
  CONFIRMATION,
}

@Immutable
data class SmartSwapUiState(
  val draftSetId: String = "",
  val step: SmartSwapStep = SmartSwapStep.CANDIDATE_LIST,
  val sourceExerciseName: String = "",
  val remainingUncompletedSetsCount: Int = 0,
  val inheritsSupersetGroup: Boolean = false,
  val searchQuery: String = "",
  val sameFamilyOnly: Boolean = false,
  val sameSubRegionOnly: Boolean = false,
  val equipmentFilter: EquipmentType? = null,
  val showHidden: Boolean = false,
  val hiddenMatchCount: Int = 0,
  val selectedCandidate: SwapCandidateRowUi? = null,
  val selectedScope: SwapScope? = null,
  val isApplying: Boolean = false,
  val applyError: String? = null,
  val loadState: UiLoadState<SmartSwapCandidatesContent> = UiLoadState.Loading,
) {
  val hasActiveFilters: Boolean
    get() = searchQuery.isNotBlank() ||
      sameFamilyOnly ||
      sameSubRegionOnly ||
      equipmentFilter != null
}

@Immutable
data class SmartSwapCandidatesContent(
  val candidates: List<SwapCandidateRowUi>,
  val sameFamilyCandidates: List<SwapCandidateRowUi> = emptyList(),
  val muscleSections: List<SwapMuscleSectionUi> = emptyList(),
  val hiddenMatchCount: Int = 0,
)

@Immutable
data class SwapMuscleSectionUi(
  val muscle: MajorMuscleGroup?,
  val label: String,
  val families: List<SwapFamilyGroupUi>,
)

@Immutable
data class SwapFamilyGroupUi(
  val familyId: String,
  val familyName: String,
  val primaryMuscle: MajorMuscleGroup?,
  val variants: List<SwapCandidateRowUi>,
)

@Immutable
data class SwapCandidateRowUi(
  val exerciseId: String,
  val canonicalName: String,
  val variantChipLabel: String = canonicalName,
  val familyId: String = "",
  val familyName: String = "",
  val primaryMuscle: MajorMuscleGroup? = null,
  val overlapPct: Int,
  val overlapLabel: String,
  val sameFamily: Boolean,
  val sameSubRegion: Boolean,
  val equipmentLabel: String,
  val isHidden: Boolean,
  val predictionTier: Int,
  val targetPreviewLabel: String,
  val isTier0NoBaseline: Boolean,
  val activeInjuryFlag: Boolean,
  val activeInjurySwapRecommended: Boolean,
)

sealed interface SmartSwapUiEvent {
  data object RetryLoad : SmartSwapUiEvent
  data object CloseClicked : SmartSwapUiEvent
  data object DismissApplyError : SmartSwapUiEvent
  data class SearchQueryChanged(val query: String) : SmartSwapUiEvent
  data object SameFamilyToggled : SmartSwapUiEvent
  data object SameSubRegionToggled : SmartSwapUiEvent
  data class EquipmentFilterToggled(val equipment: EquipmentType) : SmartSwapUiEvent
  data object ShowHiddenToggled : SmartSwapUiEvent
  data object ClearFiltersClicked : SmartSwapUiEvent
  data class CandidateSelected(val exerciseId: String) : SmartSwapUiEvent
  data class ScopeSelected(val scope: SwapScope) : SmartSwapUiEvent
  data object ConfirmSwapClicked : SmartSwapUiEvent
  data object BackToCandidatesClicked : SmartSwapUiEvent
  data object CreateNewExerciseClicked : SmartSwapUiEvent
}

sealed interface SmartSwapUiEffect {
  data object SwapCompleted : SmartSwapUiEffect
  data class Navigate(val route: NavRoute) : SmartSwapUiEffect
  data object NavigateBack : SmartSwapUiEffect
}
