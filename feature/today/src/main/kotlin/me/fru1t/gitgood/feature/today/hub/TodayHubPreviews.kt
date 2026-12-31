package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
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
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class TodayHubPreviewProvider : PreviewParameterProvider<TodayHubUiState> {
  override val values: Sequence<TodayHubUiState> = sequenceOf(
    todayHubEmptyState(),
    todayHubSparseState(),
    todayHubNormalState(),
    todayHubDenseState(),
    todayHubPrReadyState(),
  )
}

@Preview(name = "Today Hub States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubStatesPhonePreview(@PreviewParameter(TodayHubPreviewProvider::class) state: TodayHubUiState) {
  GitGoodTheme { TodayHubContentView(state = state, onEvent = {}) }
}

@Preview(name = "Today Hub Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubFoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubDenseState(), onEvent = {}) }

@Preview(name = "Today Hub Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubUnfoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubNormalState(), onEvent = {}) }

@Preview(name = "Today Hub PR Ready Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubPrReadyFoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubPrReadyState(), onEvent = {}) }

@Preview(name = "Today Hub Empty Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubEmptyUnfoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubEmptyState(), onEvent = {}) }

@Preview(name = "Holo Character Card Folded (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterHoloCardFoldedPreview() = TodayCharacterCardPreviewShell(level = 12, balance = 84, cardio = 74, todayCheckinLogged = false)

@Preview(name = "Holo Character Card Phone (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterHoloCardPhonePreview() = TodayCharacterCardPreviewShell(level = 15, balance = 94, cardio = 92, peakFresh = true, todayCheckinLogged = false)

@Preview(name = "Holo Character Card Female (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterFemalePhonePreview() = TodayCharacterCardPreviewShell(level = 15, balance = 94, cardio = 92, peakFresh = true, todayCheckinLogged = false, playerVisualMode = PlayerVisualMode.FEMALE)

@Preview(name = "Holo Character Card Stick (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterStickPhonePreview() = TodayCharacterCardPreviewShell(level = 15, balance = 94, cardio = 92, peakFresh = true, todayCheckinLogged = false, playerVisualMode = PlayerVisualMode.STICK)

@Preview(name = "Holo Character Card Unfolded (674dp)", widthDp = 674, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterHoloCardUnfoldedPreview() = TodayCharacterCardPreviewShell(level = 19, balance = 91, cardio = 88, includeNeglect = true, todayCheckinLogged = false)

@Composable
internal fun TodayCharacterCardPreviewShell(
  level: Int,
  balance: Int,
  cardio: Int,
  includeNeglect: Boolean = false,
  peakFresh: Boolean = false,
  todayCheckinLogged: Boolean = true,
  initialHudMode: HudFocusMode = HudFocusMode.OVERVIEW,
  initialSelection: HudSelection = HudSelection.Single(MajorMuscleGroup.CHEST),
  playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
) {
  GitGoodTheme {
    Box(modifier = Modifier.padding(12.dp)) {
      UnifiedCharacterCard(
        summary = sampleCharacter(level, 1_840, 2_200, level + 15, 3_420, 4_000, 19, cardio, balance, includeNeglect = includeNeglect, peakFresh = peakFresh, playerVisualMode = playerVisualMode),
        bodyweightCard = BodyweightCardUi("176.2 lb", if (todayCheckinLogged) "EWMA · logged today" else "EWMA · 2d ago", todayCheckinLogged = todayCheckinLogged),
        onBodyweightClick = {},
        onHeaderClick = {},
        onMuscleClick = {},
        initialHudMode = initialHudMode,
        initialSelection = initialSelection,
      )
    }
  }
}

private fun todayHubSparseState(): TodayHubUiState = TodayHubUiState(
  loadState = UiLoadState.Success(
    TodayHubContent(
      headerDateLabel = "WED · MAR 18 · S2026Q1",
      primaryAction = PrimaryWorkoutActionUi(DerivedDraftState.IDLE, buttonLabel = "Start", statusSubtitle = "Early season · 3 commits logged"),
      characterSummary = sampleCharacter(level = 3, xp = 320, xpNext = 500, lifetime = 4, lifetimeXp = 640, lifetimeXpToNext = 1_000, consecutiveWorkoutDays = 2, cardio = 52, balance = 61),
      bodyweightCard = BodyweightCardUi("177.1 lb", "EWMA · 3d ago", todayCheckinLogged = false),
      contributionDays = sampleContributionDays(density = PreviewCommitDensity.SPARSE),
    ),
  ),
)

private fun todayHubEmptyState(): TodayHubUiState = TodayHubUiState(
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

private fun todayHubNormalState(): TodayHubUiState = TodayHubUiState(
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
          BranchTemplateChipUi("tpl_a", "Lower A", CycleTemplateStatus.COMPLETE),
          BranchTemplateChipUi("tpl_b", "Pull A", CycleTemplateStatus.COMPLETE),
          BranchTemplateChipUi("tpl_c", "Upper A", CycleTemplateStatus.PENDING),
          BranchTemplateChipUi("tpl_d", "Engine", CycleTemplateStatus.PENDING),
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

private fun todayHubDenseState(): TodayHubUiState = TodayHubUiState(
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
          BranchTemplateChipUi("t1", "Lower A", CycleTemplateStatus.COMPLETE),
          BranchTemplateChipUi("t2", "Push A", CycleTemplateStatus.COMPLETE),
          BranchTemplateChipUi("t3", "Pull A", CycleTemplateStatus.SKIPPED),
          BranchTemplateChipUi("t4", "Upper B", CycleTemplateStatus.PENDING),
          BranchTemplateChipUi("t5", "Engine", CycleTemplateStatus.PENDING),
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

private fun todayHubPrReadyState(): TodayHubUiState = TodayHubUiState(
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

private fun sampleCharacter(
  level: Int,
  xp: Int,
  xpNext: Int,
  lifetime: Int,
  lifetimeXp: Int,
  lifetimeXpToNext: Int,
  consecutiveWorkoutDays: Int,
  cardio: Int,
  balance: Int,
  coldStart: Boolean = false,
  includeNeglect: Boolean = false,
  peakFresh: Boolean = false,
  playerVisualMode: PlayerVisualMode = if (coldStart) PlayerVisualMode.STICK else PlayerVisualMode.MALE,
): CharacterSummaryCardUi = CharacterSummaryCardUi(
  seasonLabel = "S2026Q1", seasonalLevel = level, seasonalXp = xp, seasonalXpToNext = xpNext,
  lifetimeLevel = lifetime, lifetimeXp = lifetimeXp, lifetimeXpToNext = lifetimeXpToNext,
  consecutiveWorkoutDays = consecutiveWorkoutDays, streakLabel = "${consecutiveWorkoutDays}d streak",
  freeRestLabel = "2 rest tokens", cardioStaminaLabel = "$cardio / 100",
  cardioHpPercent = cardio, balancePercent = balance, playerVisualMode = playerVisualMode,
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
