package me.fru1t.gitgood.core.contracts.workout

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SeasonId

/** Compact summary of the active or stale workout draft surfaced on Today Hub (`View 1`). */
@Serializable
data class DraftSummary(
  val draftId: String,
  val derivedState: DerivedDraftState,
  val templateName: String? = null,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val originLocalDate: LocalDate,
  val completedSets: Int,
  val totalSets: Int,
)

/** Reference to a finalized commit segment whose Loot Chest animation has not yet been viewed. */
@Serializable
data class PendingLootboxRef(
  val commitId: String,
  val segmentId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val originType: OriginType,
  val xpDeltaTotal: Int,
)

/** Single template row inside [ActiveBranchSummary]. */
@Serializable
data class BranchCycleTemplateItem(
  val templateId: String,
  val name: String,
  val status: CycleTemplateStatus,
  val exerciseCount: Int = 0,
  val estimatedDurationMinutes: Int = 0,
  val hasMuscleSlots: Boolean = false,
  val muscleSetCounts: Map<MajorMuscleGroup, Int> = emptyMap(),
)

/** Active branch and open cycle progress card on Today Hub (`View 1`). */
@Serializable
data class ActiveBranchSummary(
  val branchId: String,
  val name: String,
  val cycleId: String,
  val sequenceIntact: Boolean,
  val templates: List<BranchCycleTemplateItem>,
  val nextExpected: BranchCycleTemplateItem? = null,
)

/** Per-muscle capacity, Nonagon score, freshness, and neglect summary on Today Hub. */
@Serializable
data class MuscleHubSummary(
  val muscleId: MajorMuscleGroup,
  val capacity42d: Double,
  val nonagonNormalizedScore: Double,
  val acute7d: Double,
  val freshness: Double,
  val neglectState: NeglectState,
  val isColdStart: Boolean,
  val seasonalLevel: Int = 1,
  val seasonalXp: Int = 0,
  val seasonalXpToNext: Int = 120,
  val lifetimeLevel: Int = 1,
  val lifetimeXp: Int = 0,
  val lifetimeXpToNext: Int = 150,
  val readinessPct: Float? = null,
  val actualCapacityShare: Double = 0.0,
  val targetCapacityShare: Double = muscleId.defaultNonagonShare,
)

/** Athlete level, streak, and 9-muscle summary displayed on Today Hub (`View 1`). */
@Serializable
data class CharacterHubSummary(
  val seasonalLevel: Int,
  val seasonalXp: Int,
  val seasonalXpToNext: Int,
  val lifetimeLevel: Int,
  val effectiveStreakDisplay: Double,
  val freeRestAllowed: Int,
  val freeRestRemaining: Int,
  val muscleSummaries: List<MuscleHubSummary>,
  val cardioStaminaRatio: Double,
  val playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
  val lifetimeXp: Int = 0,
  val lifetimeXpToNext: Int = 500,
  val consecutiveWorkoutDays: Int = 0,
)

/** Single day cell in the Today Hub Exercise Contribution Graph. */
@Serializable
data class ContributionDaySummary(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val commitCount: Int,
  val dailySystemicLoad: Double,
  val dailyXpAwarded: Int,
  val activeRecoveryModes: List<EffectiveRecoveryMode> = emptyList(),
)

/** Computed scalar point inside a [PinnedChartData] card. */
@Serializable
data class PinnedChartPoint(
  val label: String,
  val xMillis: Long,
  val yValue: Double,
)

/** Pinned Custom Chart configuration bundled with computed primary/secondary series. */
@Serializable
data class PinnedChartData(
  val config: CustomChartConfig,
  val primaryPoints: List<PinnedChartPoint>,
  val secondaryPoints: List<PinnedChartPoint> = emptyList(),
)

/** Root reactive snapshot powering Today Hub (`View 1`). */
@Serializable
data class TodayHubSnapshot(
  val draftSummary: DraftSummary? = null,
  val pendingLootboxes: List<PendingLootboxRef> = emptyList(),
  val activeBranchSummary: ActiveBranchSummary? = null,
  val activeRecoveryWindows: List<RecoveryWindow> = emptyList(),
  val pendingInjuryCheckins: List<RecoveryWindow> = emptyList(),
  val layoffReentryActive: Boolean = false,
  val characterSummary: CharacterHubSummary,
  val bodyweightSummary: BodyweightSummary,
  val pinnedCharts: List<PinnedChartData> = emptyList(),
  val contributionDays: List<ContributionDaySummary> = emptyList(),
  val unviewedRewindSeasonId: SeasonId? = null,
  val hasArchivedRewinds: Boolean = false,
)

/** Streams the reactive Today Hub snapshot from local materialized cache and stores. */
interface ObserveTodayHubUseCase {
  fun observe(): Flow<TodayHubSnapshot>
}
