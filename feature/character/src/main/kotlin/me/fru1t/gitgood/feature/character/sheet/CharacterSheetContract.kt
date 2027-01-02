package me.fru1t.gitgood.feature.character.sheet

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.StreakStatus
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.AchievementCadence
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.ui.UiLoadState

enum class AchievementFilter(val label: String) {
  ALL("All"),
  UNLOCKED("Unlocked"),
  LOCKED("Locked"),
  ONE_OFF("One-Off"),
  RECURRING("Recurring"),
}

enum class LedgerBucketFilter(val label: String) {
  ALL("All Buckets"),
  BUCKET_A("Bucket A"),
  BUCKET_B("Bucket B"),
}

@Immutable
data class CharacterSheetUiState(
  val loadState: UiLoadState<CharacterSheetContent> = UiLoadState.Loading,
  val actionErrorMessage: String? = null,
  val pendingDeleteBodyweight: BodyweightRowUi? = null,
)

@Immutable
data class CharacterSheetContent(
  val athleteHero: AthleteHeroUi,
  val muscleSkillGrid: List<MuscleSkillUi>,
  val bodyweightEffLabel: String?,
  val bodyweightEffSourceLabel: String?,
  val todayCheckinLogged: Boolean,
  val bodyweightItems: List<BodyweightRowUi> = emptyList(),
  val bodyweightHasMore: Boolean = false,
  val bodyweightLoadingMore: Boolean = false,
  val bodyweightError: String? = null,
  val achievementFilter: AchievementFilter = AchievementFilter.ALL,
  val achievements: List<AchievementRowUi> = emptyList(),
  val ledgerBucketFilter: LedgerBucketFilter = LedgerBucketFilter.ALL,
  val ledgerSourceFilter: LedgerSourceType? = null,
  val ledgerItems: List<LedgerRowUi> = emptyList(),
  val ledgerHasMore: Boolean = false,
  val ledgerLoadingMore: Boolean = false,
  val ledgerError: String? = null,
  val archivedRewinds: List<QuarterlyRewindRowUi> = emptyList(),
  val emptyRewindsMessage: String,
)

@Immutable
data class AthleteHeroUi(
  val currentSeasonId: SeasonId,
  val seasonalLevel: Int,
  val seasonalXpLabel: String,
  val seasonalProgressFraction: Float,
  val lifetimeLevel: Int,
  val lifetimeXpLabel: String,
  val lifetimeProgressFraction: Float,
  val strengthTrackSummary: String,
  val consistencyTrackSummary: String,
  val streakLabel: String,
  val streakStatus: StreakStatus,
  val freeRestLabel: String,
  val multiplierLabel: String,
  val cardioStaminaLabel: String,
)

@Immutable
data class MuscleSkillUi(
  val muscleId: MajorMuscleGroup,
  val label: String,
  val seasonalLevel: Int,
  val seasonalXpLabel: String,
  val lifetimeLevel: Int,
  val lifetimeXpLabel: String,
  val capacityLabel: String,
  val freshnessLabel: String,
  val neglectState: NeglectState,
  val isColdStart: Boolean,
  val isInjuryFlagged: Boolean,
  val activeThresholdMet: Boolean,
)

@Immutable
data class BodyweightRowUi(
  val id: String,
  val localDate: LocalDate,
  val dateLabel: String,
  val valueLabel: String,
)

@Immutable
data class AchievementRowUi(
  val id: AchievementId,
  val title: String,
  val description: String,
  val progressLabel: String,
  val progressFraction: Float,
  val cadence: AchievementCadence,
  val isUnlocked: Boolean,
  val completionCount: Int,
  val xpReward: Int,
)

@Immutable
data class LedgerRowUi(
  val id: String,
  val dateLabel: String,
  val sourceLabel: String,
  val bucketLabel: String,
  val xpDeltaLabel: String,
  val muscleLabel: String?,
  val description: String,
  val commitId: String?,
  val isCommitDeleted: Boolean,
  val isClickableCommit: Boolean,
)

@Immutable
data class QuarterlyRewindRowUi(
  val seasonId: SeasonId,
  val dateRangeLabel: String,
  val summaryLabel: String,
  val viewed: Boolean,
)

sealed interface CharacterSheetUiEvent {
  data object OnForeground : CharacterSheetUiEvent
  data object RetryObserve : CharacterSheetUiEvent
  data object DismissActionError : CharacterSheetUiEvent
  data object RecoveryWindowsClicked : CharacterSheetUiEvent
  data class MuscleCardClicked(val muscleId: MajorMuscleGroup) : CharacterSheetUiEvent
  data object LogBodyweightClicked : CharacterSheetUiEvent
  data class EditBodyweightClicked(val recordId: String) : CharacterSheetUiEvent
  data class RequestDeleteBodyweight(val row: BodyweightRowUi) : CharacterSheetUiEvent
  data object ConfirmDeleteBodyweight : CharacterSheetUiEvent
  data object CancelDeleteBodyweight : CharacterSheetUiEvent
  data object LoadMoreBodyweight : CharacterSheetUiEvent
  data object RetryBodyweight : CharacterSheetUiEvent
  data class AchievementFilterSelected(val filter: AchievementFilter) : CharacterSheetUiEvent
  data class LedgerBucketFilterSelected(val filter: LedgerBucketFilter) : CharacterSheetUiEvent
  data class LedgerSourceFilterSelected(val sourceType: LedgerSourceType?) : CharacterSheetUiEvent
  data class LedgerRowClicked(val row: LedgerRowUi) : CharacterSheetUiEvent
  data object LoadMoreLedger : CharacterSheetUiEvent
  data object RetryLedger : CharacterSheetUiEvent
  data class RewindClicked(val seasonId: SeasonId) : CharacterSheetUiEvent
}

sealed interface CharacterSheetUiEffect {
  data class Navigate(val route: NavRoute) : CharacterSheetUiEffect
}
