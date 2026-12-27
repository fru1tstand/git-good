package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TodayHubBody(
  content: TodayHubContent,
  emptyMessage: String?,
  onEvent: (TodayHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val listState = rememberLazyListState()
  val density = LocalDensity.current
  val squishSpanPx = remember(density) { with(density) { 90.dp.toPx() } }
  val squishRatio by remember(squishSpanPx) {
    derivedStateOf {
      val rawOffsetPx = if (listState.firstVisibleItemIndex > 0) {
        squishSpanPx
      } else {
        listState.firstVisibleItemScrollOffset.toFloat()
      }
      (rawOffsetPx / squishSpanPx).coerceIn(0f, 1f)
    }
  }
  val isIdleCta = content.primaryAction.derivedState == DerivedDraftState.IDLE &&
    content.pendingLootbox == null

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val isCompactWidth = maxWidth < 360.dp
    val headerRightClearance = when {
      isIdleCta && isCompactWidth -> 158.dp
      isIdleCta -> 166.dp
      isCompactWidth -> 198.dp
      else -> 208.dp
    }
    val brandTitleStyle = if (isCompactWidth) {
      typography.titleLg.copy(fontSize = 24.sp, lineHeight = 28.sp)
    } else {
      typography.displayLg
    }

    LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .testTag("today_hub_list"),
      contentPadding = PaddingValues(
        start = GitGoodSpacing.screenHorizontal,
        end = GitGoodSpacing.screenHorizontal,
        top = 12.dp,
        bottom = 28.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item(key = "header_greeting") {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(end = headerRightClearance, top = 2.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          if (content.headerDateLabel.isNotBlank()) {
            Text(
              text = content.headerDateLabel.uppercase(),
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = "Git Good",
            style = brandTitleStyle,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      item(key = "spoke_navigation") {
        SpokeNavigationSection(
          onSpokeClick = { route -> onEvent(TodayHubUiEvent.SpokeClicked(route)) },
        )
      }

      if (emptyMessage != null) {
        item(key = "first_launch_banner") {
          ObsidianCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("today_empty_banner"),
            containerColor = colors.card,
            borderColor = colors.xpSoftBorder,
            cornerRadius = GitGoodRadii.md,
            contentPadding = PaddingValues(14.dp),
          ) {
            Text(
              text = emptyMessage,
              style = typography.bodyMd,
              color = colors.inkSecondary,
            )
          }
        }
      }

      val lootbox = content.pendingLootbox
      if (lootbox != null) {
        item(key = "pending_lootbox") {
          PendingLootboxBanner(
            banner = lootbox,
            onClick = { onEvent(TodayHubUiEvent.PendingLootboxClicked) },
          )
        }
      }

      val rolloverSeason = content.quarterlyRolloverSeasonId
      if (rolloverSeason != null) {
        item(key = "quarterly_rollover") {
          QuarterlyRolloverBanner(
            seasonId = rolloverSeason.value,
            onViewClick = { onEvent(TodayHubUiEvent.QuarterlyRolloverClicked) },
            onDismissClick = {
              onEvent(TodayHubUiEvent.DismissQuarterlyRollover(rolloverSeason))
            },
          )
        }
      }

      if (
        content.layoffReentryActive ||
        content.activeRecoveryWindows.isNotEmpty() ||
        content.pendingInjuryCheckin != null
      ) {
        item(key = "recovery_alerts") {
          RecoveryAlertsSection(
            layoffReentryActive = content.layoffReentryActive,
            activeWindows = content.activeRecoveryWindows,
            pendingInjuryCheckin = content.pendingInjuryCheckin,
            onManageRecovery = { onEvent(TodayHubUiEvent.ManageRecoveryClicked) },
            onInjuryCheckin = { windowId ->
              onEvent(TodayHubUiEvent.InjuryCheckinClicked(windowId))
            },
          )
        }
      }

      item(key = "character_summary") {
        UnifiedCharacterCard(
          summary = content.characterSummary,
          bodyweightCard = content.bodyweightCard,
          onBodyweightClick = { onEvent(TodayHubUiEvent.BodyweightCardClicked) },
          onHeaderClick = { onEvent(TodayHubUiEvent.CharacterHeaderClicked) },
          onMuscleClick = { muscleId ->
            onEvent(TodayHubUiEvent.MuscleNodeClicked(muscleId))
          },
        )
      }

      item(key = "today_split_card") {
        TodaySplitCard(
          streakLabel = content.characterSummary.streakLabel,
          branch = content.activeBranch,
          pinnedCharts = content.pinnedCharts,
          onEvent = onEvent,
        )
      }

      item(key = "contribution_graph") {
        ContributionGraphSection(
          days = content.contributionDays,
          hasArchivedRewinds = content.hasArchivedRewinds,
          onDayClick = { day -> onEvent(TodayHubUiEvent.ContributionDayClicked(day)) },
          onPastRewindsClick = { onEvent(TodayHubUiEvent.PastQuarterlyRewindsClicked) },
          onSeasonClick = { rawSeasonId ->
            onEvent(TodayHubUiEvent.SpokeClicked(NavRoute.QuarterlyRewind(seasonId = rawSeasonId)))
          },
          todayDate = content.todayDate,
        )
      }
    }

    FloatingTopRightControls(
      action = content.primaryAction,
      pendingLootbox = content.pendingLootbox,
      squishRatio = squishRatio,
      onSettingsClick = { onEvent(TodayHubUiEvent.SpokeClicked(NavRoute.Settings())) },
      onPrimaryClick = {
        if (content.primaryAction.derivedState == DerivedDraftState.IDLE && content.pendingLootbox != null) {
          onEvent(TodayHubUiEvent.PendingLootboxClicked)
        } else {
          onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked)
        }
      },
      modifier = Modifier
        .align(Alignment.TopEnd)
        .zIndex(5f)
        .padding(top = 10.dp, end = GitGoodSpacing.screenHorizontal),
    )
  }
}

@Composable
internal fun SpokeNavigationSection(
  onSpokeClick: (NavRoute) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val pillShape = RoundedCornerShape(GitGoodRadii.full)

  val spokes = listOf(
    Triple("Branches & Templates", "today_spoke_branches", NavRoute.BranchesHub),
    Triple("Exercise Library", "today_spoke_library", NavRoute.ExerciseLibrary),
    Triple("Data Lab", "today_spoke_datalab", NavRoute.DataLabOverview),
    Triple("History", "today_spoke_history", NavRoute.WorkoutHistory()),
    Triple("Character", "today_spoke_character", NavRoute.CharacterSheet),
  )

  FadingHorizontalChipRow(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 2.dp)
      .testTag("today_spoke_nav_section"),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(spokes, key = { it.second }) { (label, tag, route) ->
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .heightIn(min = 44.dp)
          .clip(pillShape)
          .background(colors.card)
          .border(1.dp, colors.borderStrong, pillShape)
          .clickable(role = Role.Button) { onSpokeClick(route) }
          .padding(horizontal = 16.dp, vertical = 10.dp)
          .testTag(tag),
      ) {
        Text(
          text = label,
          style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
          color = colors.inkPrimary,
          maxLines = 1,
        )
      }
    }
  }
}
