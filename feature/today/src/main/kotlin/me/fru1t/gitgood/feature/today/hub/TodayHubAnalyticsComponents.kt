package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val TOOLTIP_DATE_FORMATTER: DateTimeFormatter =
  DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContributionGraphSection(
  days: List<ContributionDayUi>,
  hasArchivedRewinds: Boolean,
  onDayClick: (ContributionDayUi) -> Unit,
  onPastRewindsClick: () -> Unit,
  onSeasonClick: (String) -> Unit = { onPastRewindsClick() },
  todayDate: LocalDate? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var scrubbedDay by remember(days) { mutableStateOf<ContributionDayUi?>(null) }

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_contribution_section"),
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "Training Commits", style = typography.titleLg, color = colors.inkPrimary)
          Box(
            contentAlignment = Alignment.CenterEnd,
            modifier = Modifier
              .heightIn(min = 44.dp)
              .clip(RoundedCornerShape(GitGoodRadii.sm))
              .clickable(role = Role.Button, onClick = onPastRewindsClick)
              .padding(horizontal = 8.dp)
              .testTag("today_past_rewinds_link"),
          ) {
            Text(
              text = if (hasArchivedRewinds) "Past Rewinds →" else "Season Rewinds →",
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.xpHi,
            )
          }
        }

        if (days.isEmpty() || days.none { it.commitCount > 0 }) {
          Text(
            text = "No commits recorded yet.",
            style = typography.bodyMd,
            color = colors.inkSecondary,
            modifier = Modifier.testTag("today_contribution_empty"),
          )
        }

        if (days.isNotEmpty() || todayDate != null) {
          ContributionScrollableGrid(
            days = days,
            scrubbedDay = scrubbedDay,
            onScrubbedDayChange = { scrubbedDay = it },
            onDayClick = onDayClick,
            onSeasonClick = onSeasonClick,
            todayDate = todayDate,
          )
        }

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          StatusLegendItem(label = "Commit", color = colors.commit)
          StatusLegendItem(label = "Deload", color = colors.deload)
          StatusLegendItem(label = "Injury", color = colors.injury)
          StatusLegendItem(label = "Vacation", color = colors.vacation)
        }
      }

      androidx.compose.animation.AnimatedVisibility(
        visible = scrubbedDay != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopCenter)
          .zIndex(10f),
      ) {
        scrubbedDay?.let { activeDay ->
          ContributionTooltipCard(
            day = activeDay,
            onInspect = {
              scrubbedDay = null
              onDayClick(activeDay)
            },
            onDismiss = { scrubbedDay = null },
          )
        }
      }
    }
  }
}

@Composable
internal fun ContributionTooltipCard(
  day: ContributionDayUi,
  onInspect: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val status = resolveDayStatus(day)
  val badgeColor = when (status) {
    DayCellStatus.COMMIT -> colors.commitHi
    DayCellStatus.DELOAD -> colors.deload
    DayCellStatus.INJURY -> colors.injury
    DayCellStatus.VACATION -> colors.vacation
    DayCellStatus.REST -> colors.inkMuted
  }
  val summaryLine = when {
    day.commitCount > 0 -> {
      val workoutWord = if (day.commitCount == 1) "commit" else "commits"
      val xpPart = if (day.xpAwarded > 0) " · +${day.xpAwarded} XP" else ""
      "${day.commitCount} $workoutWord$xpPart"
    }
    status == DayCellStatus.VACATION -> "Decay & streak frozen"
    status == DayCellStatus.INJURY -> "Recovery window active"
    status == DayCellStatus.DELOAD -> "Deload recovery day"
    else -> "No workout logged"
  }

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_contrib_tooltip"),
    containerColor = colors.elevated,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = TOOLTIP_DATE_FORMATTER.format(day.localDate),
            style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
          )
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = badgeColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
          ) {
            Text(
              text = status.badgeLabel,
              style = typography.monoLabelSm,
              color = badgeColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        Text(
          text = summaryLine,
          style = typography.monoLabelSm,
          color = if (day.commitCount > 0) colors.commitHi else colors.inkSecondary,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (day.commitCount > 0) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .heightIn(min = 44.dp)
              .clip(RoundedCornerShape(GitGoodRadii.sm))
              .clickable(role = Role.Button, onClick = onInspect)
              .padding(horizontal = 10.dp)
              .testTag("today_contrib_tooltip_inspect"),
          ) {
            Text(
              text = "Inspect →",
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.xpHi,
            )
          }
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .clickable(role = Role.Button, onClick = onDismiss)
            .testTag("today_contrib_tooltip_dismiss"),
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.CLOSE,
            contentDescription = "Dismiss tooltip",
            tint = colors.inkSecondary,
            size = 18.dp,
          )
        }
      }
    }
  }
}

@Composable
private fun StatusLegendItem(label: String, color: Color) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
    Text(
      text = label,
      style = GitGoodTheme.typography.monoLabelSm,
      color = GitGoodTheme.colors.inkSecondary,
    )
  }
}
