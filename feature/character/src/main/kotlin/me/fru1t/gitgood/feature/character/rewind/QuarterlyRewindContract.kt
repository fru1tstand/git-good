package me.fru1t.gitgood.feature.character.rewind

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class QuarterlyRewindUiState(
  val availableSeasons: List<SeasonId> = emptyList(),
  val selectedSeason: SeasonId? = null,
  val loadState: UiLoadState<QuarterlyRewindContent> = UiLoadState.Loading,
)

@Immutable
data class RewindMuscleLevelUi(
  val muscleId: MajorMuscleGroup,
  val label: String,
  val finalSeasonalLevel: Int,
)

@Immutable
data class RewindShareUi(
  val label: String,
  val percentLabel: String,
)

@Immutable
data class QuarterlyRewindContent(
  val seasonId: SeasonId,
  val dateRangeLabel: String,
  val finalSeasonalAthleteLevel: Int,
  val totalSeasonalXp: Int,
  val muscleLevels: List<RewindMuscleLevelUi>,
  val totalCommits: Int,
  val totalWorkingSets: Int,
  val tonnageLabel: String,
  val cardioDistanceLabel: String,
  val longestStreakLabel: String,
  val completedBranchCyclesCount: Int,
  val topPrs: List<String>,
  val capacityHighLabels: List<String>,
  val nonagonShareItems: List<RewindShareUi>,
  val subRegionShareItems: List<RewindShareUi>,
  val unlockedAchievementTitles: List<String>,
)

sealed interface QuarterlyRewindUiEvent {
  data class SeasonSelected(val seasonId: SeasonId) : QuarterlyRewindUiEvent
  data object RetryObserve : QuarterlyRewindUiEvent
  data object CloseClicked : QuarterlyRewindUiEvent
}

sealed interface QuarterlyRewindUiEffect {
  data object NavigateBack : QuarterlyRewindUiEffect
}
