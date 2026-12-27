package me.fru1t.gitgood.feature.character.overlay

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class SubRegionOverlayUiState(
  val muscleId: MajorMuscleGroup,
  val muscleLabel: String,
  val callerView: SubRegionCallerView,
  val selectedWindow: SubRegionWindow = SubRegionWindow.DAYS_42,
  val loadState: UiLoadState<SubRegionOverlayContent> = UiLoadState.Loading,
)

@Immutable
data class SubRegionOverlayContent(
  val muscleId: MajorMuscleGroup,
  val window: SubRegionWindow,
  val rows: List<SubRegionRowUi>,
  val l1ErrorLabel: String,
  val recentBalanceBonusEarned: Boolean,
)

@Immutable
data class SubRegionRowUi(
  val subRegion: MuscleSubRegion,
  val label: String,
  val targetPercentLabel: String,
  val actualPercentLabel: String,
  val deltaPercentLabel: String,
  val targetFraction: Float,
  val actualFraction: Float,
  val isBonusOnly: Boolean = false,
)

sealed interface SubRegionOverlayUiEvent {
  data class WindowSelected(val window: SubRegionWindow) : SubRegionOverlayUiEvent
  data object RetryObserve : SubRegionOverlayUiEvent
  data object OpenMuscleDeepDiveClicked : SubRegionOverlayUiEvent
  data object CloseClicked : SubRegionOverlayUiEvent
}

sealed interface SubRegionOverlayUiEffect {
  data class CloseToCaller(val callerView: SubRegionCallerView) : SubRegionOverlayUiEffect
  data class NavigateToDeepDive(val route: NavRoute.MuscleDeepDive) : SubRegionOverlayUiEffect
}
