package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MuscleSetCount

typealias MuscleNodeUi = me.fru1t.gitgood.feature.today.common.MuscleNodeUi

@Immutable
data class TodayHubUiState(
  val loadState: UiLoadState<TodayHubContent> = UiLoadState.Loading,
  val emptyContent: TodayHubContent? = null,
  val catchUpErrorMessage: String? = null,
  val actionErrorMessage: String? = null,
  val heldBodyweightXpBaseline: XpBaselineSnapshot? = null,
  val pendingBodyweightXpAward: PendingBodyweightXpAwardUi? = null,
)

@Immutable
data class XpBaselineSnapshot(
  val seasonalLevel: Int,
  val seasonalXp: Int,
  val seasonalXpToNext: Int,
  val lifetimeLevel: Int,
  val lifetimeXp: Int,
  val lifetimeXpToNext: Int,
)

@Immutable
data class PendingBodyweightXpAwardUi(
  val awardId: Int,
  val xpAmount: Int,
  val baseline: XpBaselineSnapshot,
)

@Immutable
data class TodayHubContent(
  val headerDateLabel: String = "",
  val primaryAction: PrimaryWorkoutActionUi,
  val pendingLootbox: PendingLootboxBannerUi? = null,
  val quarterlyRolloverSeasonId: SeasonId? = null,
  val activeBranch: ActiveBranchCardUi? = null,
  val layoffReentryActive: Boolean = false,
  val activeRecoveryWindows: List<RecoveryBannerItemUi> = emptyList(),
  val pendingInjuryCheckin: InjuryCheckinBannerUi? = null,
  val characterSummary: CharacterSummaryCardUi,
  val bodyweightCard: BodyweightCardUi,
  val pinnedCharts: List<PinnedChartCardUi> = emptyList(),
  val contributionDays: List<ContributionDayUi> = emptyList(),
  val todayDate: LocalDate? = null,
  val hasArchivedRewinds: Boolean = false,
  val isFirstLaunchEmpty: Boolean = false,
)

@Immutable
data class PrimaryWorkoutActionUi(
  val derivedState: DerivedDraftState,
  val draftId: String? = null,
  val buttonLabel: String,
  val statusSubtitle: String? = null,
  val timerReadout: String? = null,
)

@Immutable
data class PendingLootboxBannerUi(
  val count: Int,
  val commitId: String,
  val segmentId: String,
  val label: String,
)

@Immutable
data class BranchTemplateChipUi(
  val templateId: String,
  val name: String,
  val status: CycleTemplateStatus,
  val exerciseCount: Int = 0,
  val estimatedDurationMinutes: Int = 0,
  val hasMuscleSlots: Boolean = false,
  val muscleSetCounts: List<MuscleSetCount> = emptyList(),
  val isTodayExpected: Boolean = false,
)

@Immutable
data class ActiveBranchCardUi(
  val branchId: String,
  val name: String,
  val cycleId: String,
  val sequenceIntact: Boolean,
  val completedCount: Int,
  val totalCount: Int,
  val templates: List<BranchTemplateChipUi>,
  val nextExpectedTemplateId: String? = null,
  val nextExpectedTemplateName: String? = null,
)

@Immutable
data class RecoveryBannerItemUi(
  val windowId: String,
  val type: RecoveryWindowType,
  val summary: String,
)

@Immutable
data class InjuryCheckinBannerUi(
  val windowId: String,
  val summary: String,
)

@Immutable
data class CharacterSummaryCardUi(
  val seasonLabel: String = "S2026Q1",
  val seasonalLevel: Int,
  val seasonalXp: Int,
  val seasonalXpToNext: Int,
  val lifetimeLevel: Int,
  val streakLabel: String,
  val freeRestLabel: String,
  val cardioStaminaLabel: String,
  val cardioHpPercent: Int = 0,
  val balancePercent: Int = 0,
  val isBalanceEarlyData: Boolean = false,
  val playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
  val muscles: List<MuscleNodeUi>,
  val lifetimeXp: Int = 0,
  val lifetimeXpToNext: Int = 500,
  val consecutiveWorkoutDays: Int = 0,
)

@Immutable
data class BodyweightCardUi(
  val formattedBwEff: String?,
  val sourceLabel: String?,
  val todayCheckinLogged: Boolean,
)

@Immutable
data class PinnedChartCardUi(
  val chartId: String,
  val title: String,
  val metricLabel: String,
  val timeframeLabel: String,
  val latestValueLabel: String,
  val pointCount: Int,
  val sparklineValues: List<Float> = emptyList(),
  val sparklineLabels: List<String> = emptyList(),
)

@Immutable
data class ContributionDayUi(
  val localDate: LocalDate,
  val commitCount: Int,
  val xpAwarded: Int,
  val recoveryModes: List<EffectiveRecoveryMode>,
)

sealed interface TodayHubUiEvent {
  data object OnForeground : TodayHubUiEvent
  data object RetryObserve : TodayHubUiEvent
  data object RetryCatchUp : TodayHubUiEvent
  data object DismissActionError : TodayHubUiEvent
  data object PrimaryWorkoutActionClicked : TodayHubUiEvent
  data object PendingLootboxClicked : TodayHubUiEvent
  data object QuarterlyRolloverClicked : TodayHubUiEvent
  data class DismissQuarterlyRollover(val seasonId: SeasonId) : TodayHubUiEvent
  data object ActiveBranchCardClicked : TodayHubUiEvent
  data class NextExpectedQuickLaunchClicked(val templateId: String) : TodayHubUiEvent
  data object ManageRecoveryClicked : TodayHubUiEvent
  data class InjuryCheckinClicked(val windowId: String) : TodayHubUiEvent
  data object CharacterHeaderClicked : TodayHubUiEvent
  data class MuscleNodeClicked(val muscleId: MajorMuscleGroup) : TodayHubUiEvent
  data object BodyweightCardClicked : TodayHubUiEvent
  data class BodyweightCheckinXpReturned(val xpAwarded: Int) : TodayHubUiEvent
  data class BodyweightXpAbsorbed(val awardId: Int) : TodayHubUiEvent
  data class PinnedChartClicked(val chartId: String) : TodayHubUiEvent
  data class PinnedChartUnpinClicked(val chartId: String) : TodayHubUiEvent
  data class PinnedChartMoveUpClicked(val chartId: String) : TodayHubUiEvent
  data class PinnedChartMoveDownClicked(val chartId: String) : TodayHubUiEvent
  data class ContributionDayClicked(val day: ContributionDayUi) : TodayHubUiEvent
  data object PastQuarterlyRewindsClicked : TodayHubUiEvent
  data class SpokeClicked(val route: NavRoute) : TodayHubUiEvent
}

sealed interface TodayHubUiEffect {
  data class Navigate(val route: NavRoute) : TodayHubUiEffect
}
