package me.fru1t.gitgood.feature.today.hub

import java.time.LocalDate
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

internal fun todayHubSparseState(): TodayHubUiState = TodayHubUiState(
  loadState = UiLoadState.Success(
    TodayHubContent(
      headerDateLabel = "WED · MAR 18 · S2026Q1",
      primaryAction = PrimaryWorkoutActionUi(DerivedDraftState.IDLE, buttonLabel = "Start", statusSubtitle = "Early season · 3 commits logged"),
      characterSummary = sampleCharacter(
        level = 3, xp = 320, xpNext = 500, lifetime = 4, lifetimeXp = 640, lifetimeXpToNext = 1_000,
        consecutiveWorkoutDays = 2, cardio = 52, balance = 42, isBalanceEarlyData = true,
      ),
      bodyweightCard = BodyweightCardUi("177.1 lb", "EWMA · 3d ago", todayCheckinLogged = false),
      contributionDays = sampleContributionDays(density = PreviewCommitDensity.SPARSE),
    ),
  ),
)

internal fun todayHubEmptyState(): TodayHubUiState = TodayHubUiState(
  loadState = UiLoadState.Empty(
    message = "Start your first workout to ignite your Commit Grid.",
    actionLabel = "Start Workout",
  ),
  emptyContent = TodayHubContent(
    headerDateLabel = "WED · MAR 18 · S2026Q1",
    primaryAction = PrimaryWorkoutActionUi(DerivedDraftState.IDLE, buttonLabel = "Start", statusSubtitle = "Choose a rotation, workout, or vibe"),
    characterSummary = sampleCharacter(level = 1, xp = 0, xpNext = 250, lifetime = 1, lifetimeXp = 0, lifetimeXpToNext = 500, consecutiveWorkoutDays = 0, cardio = 0, balance = 0, coldStart = true),
    bodyweightCard = BodyweightCardUi(null, "No check-in yet", todayCheckinLogged = false),
    contributionDays = sampleContributionDays(density = PreviewCommitDensity.EMPTY),
    isFirstLaunchEmpty = true,
  ),
)

internal fun todayHubNormalState(): TodayHubUiState = TodayHubUiState(
  loadState = UiLoadState.Success(
    TodayHubContent(
      headerDateLabel = "WED · MAR 18 · S2026Q1",
      primaryAction = PrimaryWorkoutActionUi(DerivedDraftState.IDLE, buttonLabel = "Start", statusSubtitle = "Next: Upper A"),
      activeBranch = ActiveBranchCardUi(
        branchId = "br_alpha",
        name = "Alpha Split",
        cycleId = "cy_01",
        sequenceIntact = true,
        completedCount = 2,
        totalCount = 4,
        templates = listOf(
          BranchTemplateChipUi("tpl_a", "Lower A", CycleTemplateStatus.COMPLETE, 6, 48, false, listOf(MuscleSetCount(MajorMuscleGroup.LEGS, 12), MuscleSetCount(MajorMuscleGroup.CORE, 4))),
          BranchTemplateChipUi("tpl_b", "Pull A", CycleTemplateStatus.COMPLETE, 5, 42, false, listOf(MuscleSetCount(MajorMuscleGroup.BACK, 10), MuscleSetCount(MajorMuscleGroup.BICEPS, 4))),
          BranchTemplateChipUi("tpl_c", "Upper A", CycleTemplateStatus.PENDING, 6, 45, true, listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 8), MuscleSetCount(MajorMuscleGroup.SHOULDERS, 4), MuscleSetCount(MajorMuscleGroup.TRICEPS, 4)), isTodayExpected = true),
          BranchTemplateChipUi("tpl_d", "Engine", CycleTemplateStatus.PENDING, 3, 30, false, listOf(MuscleSetCount(MajorMuscleGroup.CARDIO, 3), MuscleSetCount(MajorMuscleGroup.CORE, 3))),
        ),
        nextExpectedTemplateId = "tpl_c",
        nextExpectedTemplateName = "Upper A",
      ),
      characterSummary = sampleCharacter(level = 12, xp = 1_420, xpNext = 1_800, lifetime = 27, lifetimeXp = 3_150, lifetimeXpToNext = 4_500, consecutiveWorkoutDays = 6, cardio = 74, balance = 84),
      bodyweightCard = BodyweightCardUi("176.4 lb", "EWMA · logged today", todayCheckinLogged = true),
      pinnedCharts = listOf(
        PinnedChartCardUi("ch_bench", "Barbell Press Est 1RM", "Est. 1RM", "90D", "215 lb", 6, listOf(195f, 198f, 202f, 206f, 210f, 215f), listOf("Jan", "Feb", "Mar")),
      ),
      contributionDays = sampleContributionDays(density = PreviewCommitDensity.POPULATED),
      hasArchivedRewinds = true,
    ),
  ),
)

internal fun todayHubDenseState(): TodayHubUiState = TodayHubUiState(
  loadState = UiLoadState.Success(
    TodayHubContent(
      headerDateLabel = "WED · MAR 18 · S2026Q1",
      primaryAction = PrimaryWorkoutActionUi(DerivedDraftState.PAUSED, "draft_live", "Resume", "Upper A • 8/14 sets", "34:12 • Rest 01:15"),
      pendingLootbox = PendingLootboxBannerUi(2, "cm_prev", "seg_prev", "2 Pending Lootboxes (+310 XP)"),
      quarterlyRolloverSeasonId = SeasonId.of(2025, 4),
      activeBranch = ActiveBranchCardUi(
        branchId = "br_alpha",
        name = "Alpha Split",
        cycleId = "cy_03",
        sequenceIntact = false,
        completedCount = 3,
        totalCount = 5,
        templates = listOf(
          BranchTemplateChipUi("t1", "Lower A", CycleTemplateStatus.COMPLETE, 6, 48, false, listOf(MuscleSetCount(MajorMuscleGroup.LEGS, 12))),
          BranchTemplateChipUi("t2", "Push A", CycleTemplateStatus.COMPLETE, 5, 40, false, listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 8), MuscleSetCount(MajorMuscleGroup.TRICEPS, 4))),
          BranchTemplateChipUi("t3", "Pull A", CycleTemplateStatus.SKIPPED, 5, 42, false, listOf(MuscleSetCount(MajorMuscleGroup.BACK, 9))),
          BranchTemplateChipUi("t4", "Upper B", CycleTemplateStatus.PENDING, 6, 46, true, listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 6), MuscleSetCount(MajorMuscleGroup.BACK, 6)), isTodayExpected = true),
          BranchTemplateChipUi("t5", "Engine", CycleTemplateStatus.PENDING, 3, 28, false, listOf(MuscleSetCount(MajorMuscleGroup.CARDIO, 3))),
        ),
        nextExpectedTemplateId = "t4",
        nextExpectedTemplateName = "Upper B",
      ),
      layoffReentryActive = true,
      activeRecoveryWindows = listOf(
        RecoveryBannerItemUi("rw_1", RecoveryWindowType.DELOAD, "Deload week active · 65% target load"),
        RecoveryBannerItemUi("rw_2", RecoveryWindowType.INJURY, "Shoulder caution · swap prompts enabled"),
      ),
      pendingInjuryCheckin = InjuryCheckinBannerUi("rw_2", "14-day Injury Check-in due (Shoulders)"),
      characterSummary = sampleCharacter(level = 19, xp = 2_890, xpNext = 3_100, lifetime = 44, lifetimeXp = 5_820, lifetimeXpToNext = 6_400, consecutiveWorkoutDays = 19, cardio = 88, balance = 91, includeNeglect = true),
      bodyweightCard = BodyweightCardUi("175.8 lb", "Morning check-in", todayCheckinLogged = true),
      pinnedCharts = listOf(
        PinnedChartCardUi("c1", "Barbell Press Est 1RM", "Est 1RM", "90D", "225 lb", 6, listOf(205f, 208f, 212f, 218f, 222f, 225f)),
        PinnedChartCardUi("c2", "Weekly Capacity", "Load", "30D", "14.2k", 6, listOf(11.1f, 12.0f, 12.8f, 13.4f, 13.9f, 14.2f)),
        PinnedChartCardUi("c3", "Bodyweight Trend", "BW", "90D", "175.8 lb", 6, listOf(178.4f, 177.9f, 177.2f, 176.6f, 176.1f, 175.8f)),
      ),
      contributionDays = sampleContributionDays(density = PreviewCommitDensity.POPULATED),
      hasArchivedRewinds = true,
    ),
  ),
  catchUpErrorMessage = "Skipped delayed telemetry refresh",
)

internal fun todayHubPrReadyState(): TodayHubUiState = TodayHubUiState(
  loadState = UiLoadState.Success(
    TodayHubContent(
      headerDateLabel = "WED · MAR 18 · S2026Q1",
      primaryAction = PrimaryWorkoutActionUi(DerivedDraftState.ACTIVE, "draft_pr", "Finish", "Peak Push • 12/12 sets logged", "48:05"),
      pendingLootbox = PendingLootboxBannerUi(1, "cm_pr", "seg_pr", "1 Pending Lootbox (+245 XP)"),
      characterSummary = sampleCharacter(level = 15, xp = 2_480, xpNext = 2_500, lifetime = 33, lifetimeXp = 4_910, lifetimeXpToNext = 5_200, consecutiveWorkoutDays = 12, cardio = 92, balance = 94, peakFresh = true),
      bodyweightCard = BodyweightCardUi("176.0 lb", "Synced before session", todayCheckinLogged = true),
      pinnedCharts = listOf(
        PinnedChartCardUi("c_pr", "Back Squat Est 1RM", "PR Track", "90D", "315 lb", 6, listOf(285f, 290f, 295f, 305f, 310f, 315f)),
      ),
      contributionDays = sampleContributionDays(density = PreviewCommitDensity.POPULATED),
    ),
  ),
)

internal fun sampleCharacter(
  level: Int,
  xp: Int,
  xpNext: Int,
  lifetime: Int,
  lifetimeXp: Int,
  lifetimeXpToNext: Int,
  consecutiveWorkoutDays: Int,
  cardio: Int,
  balance: Int,
  isBalanceEarlyData: Boolean = false,
  coldStart: Boolean = false,
  includeNeglect: Boolean = false,
  peakFresh: Boolean = false,
  playerVisualMode: PlayerVisualMode = if (coldStart) PlayerVisualMode.STICK else PlayerVisualMode.MALE,
): CharacterSummaryCardUi = CharacterSummaryCardUi(
  seasonLabel = "S2026Q1", seasonalLevel = level, seasonalXp = xp, seasonalXpToNext = xpNext,
  lifetimeLevel = lifetime, lifetimeXp = lifetimeXp, lifetimeXpToNext = lifetimeXpToNext,
  consecutiveWorkoutDays = consecutiveWorkoutDays, streakLabel = "${consecutiveWorkoutDays}d streak",
  freeRestLabel = "2 rest tokens", cardioStaminaLabel = "$cardio / 100",
  cardioHpPercent = cardio, balancePercent = balance, isBalanceEarlyData = isBalanceEarlyData,
  playerVisualMode = playerVisualMode,
  muscles = sampleMuscles(coldStart, includeNeglect, peakFresh),
)

private fun sampleMuscles(
  coldStart: Boolean,
  includeNeglect: Boolean = false,
  peakFresh: Boolean = false,
): List<MuscleNodeUi> = MajorMuscleGroup.entries.mapIndexed { idx, group ->
  val baseScore = if (coldStart) 0f else (55f + (idx * 5) % 40)
  val fresh = when {
    coldStart -> 100f
    peakFresh -> 96f
    else -> (48f + (idx * 9) % 50)
  }
  val neglect = when {
    !includeNeglect -> NeglectState.NONE
    group == MajorMuscleGroup.FOREARMS -> NeglectState.NEGLECTED
    group == MajorMuscleGroup.CORE -> NeglectState.WARNING
    else -> NeglectState.NONE
  }
  val sLv = if (coldStart) 1 else 6 + (idx % 7)
  val targetShare = group.defaultNonagonShare.toFloat()
  val actualShare = if (coldStart) 0f else (targetShare * (0.75f + (idx % 4) * 0.14f)).coerceIn(0f, 1f)
  MuscleNodeUi(
    muscleId = group,
    label = group.name.lowercase().replaceFirstChar { it.uppercase() },
    nonagonScore = baseScore,
    nonagonScoreLabel = if (coldStart) "—" else "${baseScore.toInt()}",
    freshnessPct = fresh,
    freshnessLabel = "${fresh.toInt()}%",
    seasonalLevel = sLv,
    neglectState = neglect,
    isColdStart = coldStart,
    lifetimeLevel = if (coldStart) 1 else sLv + 12 + idx,
    seasonalXp = if (coldStart) 0 else 80 + idx * 24,
    seasonalXpToNext = if (coldStart) 120 else 280 + idx * 20,
    lifetimeXp = if (coldStart) 0 else 210 + idx * 45,
    lifetimeXpToNext = if (coldStart) 150 else 500 + idx * 30,
    actualShare = actualShare,
    targetShare = targetShare,
  )
}

private enum class PreviewCommitDensity { EMPTY, SPARSE, POPULATED }

private fun sampleContributionDays(density: PreviewCommitDensity): List<ContributionDayUi> {
  val end = LocalDate.of(2026, 3, 18)
  return (0 until 84).map { offset ->
    val commits = when (density) {
      PreviewCommitDensity.EMPTY -> 0
      PreviewCommitDensity.SPARSE -> if (offset in setOf(71, 76, 81)) 1 else 0
      PreviewCommitDensity.POPULATED -> if (offset % 3 != 0 && offset % 7 != 0) 1 else 0
    }
    val modes = if (density == PreviewCommitDensity.POPULATED && offset in 70..73) listOf(EffectiveRecoveryMode.DELOAD) else emptyList()
    ContributionDayUi(end.minusDays((83 - offset).toLong()), commits, commits * (110 + (offset % 5) * 35), modes)
  }
}
