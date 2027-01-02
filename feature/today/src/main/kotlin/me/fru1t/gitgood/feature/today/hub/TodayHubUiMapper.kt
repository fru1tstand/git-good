package me.fru1t.gitgood.feature.today.hub

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.ActiveBranchSummary
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.DraftSummary
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.contracts.workout.TodayHubSnapshot
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.core.ui.components.MuscleSetCount

internal object TodayHubUiMapper {

  private val HEADER_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE · MMM d", Locale.US)

  fun formatSeasonCode(date: LocalDate): String {
    val quarter = ((date.monthValue - 1) / 3) + 1
    return "S${date.year}Q$quarter"
  }

  fun isFirstLaunchEmpty(snapshot: TodayHubSnapshot): Boolean =
    snapshot.draftSummary == null &&
      snapshot.pendingLootboxes.isEmpty() &&
      snapshot.activeBranchSummary == null &&
      snapshot.activeRecoveryWindows.isEmpty() &&
      snapshot.pendingInjuryCheckins.isEmpty() &&
      !snapshot.layoffReentryActive &&
      snapshot.characterSummary.seasonalXp == 0 &&
      snapshot.characterSummary.seasonalLevel == 1 &&
      snapshot.characterSummary.lifetimeLevel == 1 &&
      snapshot.bodyweightSummary.latest == null &&
      snapshot.pinnedCharts.isEmpty() &&
      snapshot.contributionDays.none { it.commitCount > 0 } &&
      snapshot.unviewedRewindSeasonId == null &&
      !snapshot.hasArchivedRewinds

  fun map(
    snapshot: TodayHubSnapshot,
    unitSystem: UnitSystem,
    timerSnapshot: TimerSnapshot,
    todayDate: LocalDate = snapshot.contributionDays.lastOrNull()?.localDate ?: LocalDate.of(2026, 1, 15),
  ): TodayHubContent {
    val injuredMuscles = snapshot.activeRecoveryWindows
      .asSequence()
      .filter { it.type == RecoveryWindowType.INJURY }
      .flatMap { it.targetMuscleIds.asSequence() }
      .toSet()
    val seasonCode = formatSeasonCode(todayDate)
    return TodayHubContent(
      headerDateLabel = "${HEADER_DATE_FORMATTER.format(todayDate)} · $seasonCode",
      primaryAction = mapPrimaryAction(snapshot.draftSummary, timerSnapshot),
      pendingLootbox = snapshot.pendingLootboxes.firstOrNull()?.let { first ->
        PendingLootboxBannerUi(
          count = snapshot.pendingLootboxes.size,
          commitId = first.commitId,
          segmentId = first.segmentId,
          label = "${snapshot.pendingLootboxes.size} Pending Lootbox (+${first.xpDeltaTotal} XP)",
        )
      },
      quarterlyRolloverSeasonId = snapshot.unviewedRewindSeasonId,
      activeBranch = snapshot.activeBranchSummary?.let(::mapActiveBranch),
      layoffReentryActive = snapshot.layoffReentryActive,
      activeRecoveryWindows = snapshot.activeRecoveryWindows.map(::mapRecoveryWindow),
      pendingInjuryCheckin = snapshot.pendingInjuryCheckins.firstOrNull()?.let { window ->
        val targets = window.targetMuscleIds.joinToString(", ") { formatMuscleName(it) }
          .ifEmpty { "Active Injury" }
        InjuryCheckinBannerUi(
          windowId = window.id,
          summary = "14-day Injury Check-in due ($targets)",
        )
      },
      characterSummary = TodayHubMuscleMapper.mapCharacterSummary(
        summary = snapshot.characterSummary,
        seasonCode = seasonCode,
        injuredMuscles = injuredMuscles,
      ),
      bodyweightCard = mapBodyweightCard(snapshot.bodyweightSummary, unitSystem),
      pinnedCharts = snapshot.pinnedCharts.map(::mapPinnedChart),
      contributionDays = snapshot.contributionDays.map { day ->
        ContributionDayUi(
          localDate = day.localDate,
          commitCount = day.commitCount,
          xpAwarded = day.dailyXpAwarded,
          recoveryModes = day.activeRecoveryModes,
        )
      },
      todayDate = todayDate,
      isFirstLaunchEmpty = isFirstLaunchEmpty(snapshot),
    )
  }

  private fun mapPrimaryAction(
    draft: DraftSummary?,
    timerSnapshot: TimerSnapshot,
  ): PrimaryWorkoutActionUi {
    val state = draft?.derivedState ?: DerivedDraftState.IDLE
    val timerLabel = if (state == DerivedDraftState.ACTIVE || state == DerivedDraftState.PAUSED) {
      val elapsed = UnitFormatters.formatDurationMs(timerSnapshot.elapsedWorkoutMs)
      val rest = timerSnapshot.restRemainingMs?.let {
        " • Rest ${UnitFormatters.formatDurationMs(it)}"
      }.orEmpty()
      "$elapsed$rest"
    } else {
      null
    }
    return when (state) {
      DerivedDraftState.IDLE -> PrimaryWorkoutActionUi(
        derivedState = DerivedDraftState.IDLE,
        buttonLabel = "Start",
        statusSubtitle = "Choose a rotation, workout, or vibe",
      )

      DerivedDraftState.DRAFT -> PrimaryWorkoutActionUi(
        derivedState = DerivedDraftState.DRAFT,
        draftId = draft?.draftId,
        buttonLabel = "Resume",
        statusSubtitle = "${draft?.templateName ?: "Draft"} • ${draft?.completedSets ?: 0}/${draft?.totalSets ?: 0} sets",
        timerReadout = timerLabel ?: "Draft",
      )

      DerivedDraftState.ACTIVE -> PrimaryWorkoutActionUi(
        derivedState = DerivedDraftState.ACTIVE,
        draftId = draft?.draftId,
        buttonLabel = "Resume",
        statusSubtitle = "${draft?.templateName ?: "Active Session"} • ${draft?.completedSets ?: 0}/${draft?.totalSets ?: 0} sets",
        timerReadout = timerLabel,
      )

      DerivedDraftState.PAUSED -> PrimaryWorkoutActionUi(
        derivedState = DerivedDraftState.PAUSED,
        draftId = draft?.draftId,
        buttonLabel = "Resume",
        statusSubtitle = "${draft?.templateName ?: "Paused Session"} • ${draft?.completedSets ?: 0}/${draft?.totalSets ?: 0} sets",
        timerReadout = timerLabel,
      )

      DerivedDraftState.STALE -> PrimaryWorkoutActionUi(
        derivedState = DerivedDraftState.STALE,
        draftId = draft?.draftId,
        buttonLabel = "Fast-Forward",
        statusSubtitle = "Draft from ${draft?.originLocalDate} (>18h inactive)",
      )
    }
  }

  private fun mapActiveBranch(branch: ActiveBranchSummary): ActiveBranchCardUi = ActiveBranchCardUi(
    branchId = branch.branchId,
    name = branch.name,
    cycleId = branch.cycleId,
    sequenceIntact = branch.sequenceIntact,
    completedCount = branch.templates.count { it.status == CycleTemplateStatus.COMPLETE },
    totalCount = branch.templates.size,
    templates = branch.templates.map { item ->
      BranchTemplateChipUi(
        templateId = item.templateId,
        name = item.name,
        status = item.status,
        exerciseCount = item.exerciseCount,
        estimatedDurationMinutes = item.estimatedDurationMinutes,
        hasMuscleSlots = item.hasMuscleSlots,
        muscleSetCounts = item.muscleSetCounts.entries
          .filter { it.value > 0 }
          .sortedByDescending { it.value }
          .map { (muscle, count) -> MuscleSetCount(muscle = muscle, setCount = count) },
        isTodayExpected = item.templateId == branch.nextExpected?.templateId,
      )
    },
    nextExpectedTemplateId = branch.nextExpected?.templateId,
    nextExpectedTemplateName = branch.nextExpected?.name,
  )

  private fun mapRecoveryWindow(window: RecoveryWindow): RecoveryBannerItemUi {
    val endLabel = window.endLocalDate?.toString() ?: "Ongoing"
    val targets = if (window.targetMuscleIds.isNotEmpty()) {
      " • ${window.targetMuscleIds.joinToString(", ") { formatMuscleName(it) }}"
    } else {
      ""
    }
    return RecoveryBannerItemUi(
      windowId = window.id,
      type = window.type,
      summary = "${window.type.name}: ${window.startLocalDate} to $endLabel$targets",
    )
  }

  private fun mapBodyweightCard(
    summary: BodyweightSummary,
    unitSystem: UnitSystem,
  ): BodyweightCardUi {
    val formatted = summary.bwEffKg?.let { UnitFormatters.formatWeight(it, unitSystem) }
    val source = when (summary.bwEffSource) {
      BodyweightEffSource.TRAILING_7D_AVERAGE -> "7-day avg (${summary.trailing7dSampleCount} readings)"
      BodyweightEffSource.MOST_RECENT_FALLBACK -> "Last reading"
      null -> null
    }
    return BodyweightCardUi(
      formattedBwEff = formatted,
      sourceLabel = source,
      todayCheckinLogged = summary.todayCheckinLogged,
    )
  }

  private fun mapPinnedChart(chart: PinnedChartData): PinnedChartCardUi {
    val latest = chart.primaryPoints.lastOrNull()
    val latestLabel = if (latest != null) {
      String.format(Locale.US, "%.1f (%s)", latest.yValue, latest.label)
    } else {
      "No data yet"
    }
    return PinnedChartCardUi(
      chartId = chart.config.id,
      title = chart.config.title,
      metricLabel = chart.config.primarySeries.metric.name,
      timeframeLabel = chart.config.timeframe.name,
      latestValueLabel = latestLabel,
      pointCount = chart.primaryPoints.size,
      sparklineValues = chart.primaryPoints.map { it.yValue.toFloat() },
      sparklineLabels = chart.primaryPoints.map { it.label },
    )
  }

  fun toXpBaseline(summary: CharacterSummaryCardUi): XpBaselineSnapshot = XpBaselineSnapshot(
    seasonalLevel = summary.seasonalLevel,
    seasonalXp = summary.seasonalXp,
    seasonalXpToNext = summary.seasonalXpToNext,
    lifetimeLevel = summary.lifetimeLevel,
    lifetimeXp = summary.lifetimeXp,
    lifetimeXpToNext = summary.lifetimeXpToNext,
  )

  fun applyBodyweightXpReturn(
    current: TodayHubUiState,
    summary: CharacterSummaryCardUi?,
    xpAwarded: Int,
    awardId: Int,
  ): TodayHubUiState {
    if (xpAwarded <= 0) return current.copy(heldBodyweightXpBaseline = null)
    val baseline = resolveBodyweightXpBaseline(current.heldBodyweightXpBaseline, summary, xpAwarded)
      ?: return current.copy(heldBodyweightXpBaseline = null)
    return current.copy(
      heldBodyweightXpBaseline = baseline,
      pendingBodyweightXpAward = PendingBodyweightXpAwardUi(awardId, xpAwarded, baseline),
    )
  }

  fun resolveBodyweightXpBaseline(
    heldBaseline: XpBaselineSnapshot?,
    summary: CharacterSummaryCardUi?,
    xpAwarded: Int,
  ): XpBaselineSnapshot? = heldBaseline ?: summary?.let {
    toXpBaseline(it).copy(
      seasonalXp = (it.seasonalXp - xpAwarded).coerceAtLeast(0),
      lifetimeXp = (it.lifetimeXp - xpAwarded).coerceAtLeast(0),
    )
  }

  fun formatMuscleName(muscle: MajorMuscleGroup): String =
    muscle.name.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }

  fun formatAppError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    is AppError.StorageCorrupt -> error.details
    is AppError.SchemaInvalid -> error.details
    is AppError.UnsupportedSchemaVersion -> "Unsupported schema v${error.found}"
    AppError.Offline -> "Offline"
    AppError.AuthUnconfigured -> "Gemini API key not configured"
    AppError.AuthInvalid -> "Gemini API key rejected"
    AppError.RateLimited -> "Rate limited"
    AppError.Timeout20s -> "Request timed out"
  }
}
