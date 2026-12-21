package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal const val CONTRIB_CELL_SIZE_DP = 14f
internal const val CONTRIB_CELL_GAP_DP = 3f
internal const val CONTRIB_COL_GAP_DP = 3f
internal const val CONTRIB_CUTOFF_EXTRA_DP = 6f
internal const val CONTRIB_MAX_ROWS = 7

private val TOOLTIP_DATE_FORMATTER: DateTimeFormatter =
  DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

internal data class ContributionWeekColumnUi(
  val weekIdx: Int,
  val weekNum: Int,
  val seasonCode: String,
  val rawSeasonId: String,
  val monthLabel: String,
  val isSeasonCutoff: Boolean,
  val days: List<ContributionDayUi>,
)

internal data class SeasonSpanUi(
  val seasonCode: String,
  val rawSeasonId: String,
  val columnCount: Int,
  val startsWithCutoff: Boolean,
)

internal enum class DayCellStatus(val badgeLabel: String) {
  COMMIT("COMMIT"),
  DELOAD("DELOAD"),
  INJURY("INJURY"),
  VACATION("VACATION"),
  REST("REST DAY"),
}

internal fun resolveDayStatus(day: ContributionDayUi): DayCellStatus = when {
  day.commitCount > 0 -> DayCellStatus.COMMIT
  EffectiveRecoveryMode.DELOAD in day.recoveryModes -> DayCellStatus.DELOAD
  EffectiveRecoveryMode.INJURY in day.recoveryModes -> DayCellStatus.INJURY
  EffectiveRecoveryMode.VACATION in day.recoveryModes -> DayCellStatus.VACATION
  else -> DayCellStatus.REST
}

internal fun buildContributionColumns(days: List<ContributionDayUi>): List<ContributionWeekColumnUi> {
  if (days.isEmpty()) return emptyList()
  val chunks = days.chunked(CONTRIB_MAX_ROWS)
  var prevMonth = -1
  var prevSeasonCode: String? = null
  return chunks.mapIndexed { idx, weekDays ->
    val anchorDate = weekDays.last().localDate
    val seasonId = SeasonId.fromLocalDate(anchorDate)
    val seasonCode = "S${seasonId.year}Q${seasonId.quarter}"
    val monthValue = anchorDate.monthValue
    val monthLabel = if (monthValue != prevMonth) {
      anchorDate.month.getDisplayName(TextStyle.SHORT, Locale.US).uppercase(Locale.US)
    } else {
      ""
    }
    val isCutoff = prevSeasonCode != null && prevSeasonCode != seasonCode
    prevMonth = monthValue
    prevSeasonCode = seasonCode
    ContributionWeekColumnUi(
      weekIdx = idx,
      weekNum = anchorDate.get(WeekFields.ISO.weekOfWeekBasedYear()),
      seasonCode = seasonCode,
      rawSeasonId = seasonId.value,
      monthLabel = monthLabel,
      isSeasonCutoff = isCutoff,
      days = weekDays,
    )
  }
}

internal fun buildSeasonSpans(columns: List<ContributionWeekColumnUi>): List<SeasonSpanUi> {
  if (columns.isEmpty()) return emptyList()
  val spans = mutableListOf<SeasonSpanUi>()
  columns.forEach { col ->
    val last = spans.lastOrNull()
    if (last != null && last.seasonCode == col.seasonCode) {
      spans[spans.lastIndex] = last.copy(columnCount = last.columnCount + 1)
    } else {
      spans += SeasonSpanUi(
        seasonCode = col.seasonCode,
        rawSeasonId = col.rawSeasonId,
        columnCount = 1,
        startsWithCutoff = col.isSeasonCutoff,
      )
    }
  }
  return spans
}

internal fun resolveContributionDayAtOffset(
  offset: Offset,
  columns: List<ContributionWeekColumnUi>,
  density: Density,
): ContributionDayUi? {
  if (columns.isEmpty() || offset.x < 0f || offset.y < 0f) return null
  val cellPx = with(density) { CONTRIB_CELL_SIZE_DP.dp.toPx() }
  val cellGapPx = with(density) { CONTRIB_CELL_GAP_DP.dp.toPx() }
  val colGapPx = with(density) { CONTRIB_COL_GAP_DP.dp.toPx() }
  val cutoffPx = with(density) { CONTRIB_CUTOFF_EXTRA_DP.dp.toPx() }

  val rowStride = cellPx + cellGapPx
  val rowIdx = (offset.y / rowStride).toInt().coerceIn(0, CONTRIB_MAX_ROWS - 1)

  var cursorX = 0f
  columns.forEachIndexed { idx, col ->
    if (idx > 0) cursorX += colGapPx
    if (col.isSeasonCutoff) cursorX += cutoffPx
    val colEnd = cursorX + cellPx
    if (offset.x <= colEnd + colGapPx * 0.5f) {
      return col.days.getOrNull(rowIdx) ?: col.days.lastOrNull()
    }
    cursorX = colEnd
  }
  return columns.last().days.getOrNull(rowIdx) ?: columns.last().days.lastOrNull()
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
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = TOOLTIP_DATE_FORMATTER.format(day.localDate),
            style = typography.monoLabelSm,
            color = colors.inkPrimary,
          )
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = badgeColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
          ) {
            Text(
              text = status.badgeLabel,
              style = typography.monoMicro,
              color = badgeColor,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
        }
        Text(
          text = summaryLine,
          style = typography.monoMicro,
          color = if (day.commitCount > 0) colors.commitHi else colors.inkSecondary,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (day.commitCount > 0) {
          Text(
            text = "Inspect →",
            style = typography.monoMicro,
            color = colors.xpHi,
            modifier = Modifier
              .clickable(role = Role.Button, onClick = onInspect)
              .padding(horizontal = 4.dp, vertical = 4.dp)
              .testTag("today_contrib_tooltip_inspect"),
          )
        }
        Spacer(modifier = Modifier.width(2.dp))
        Text(
          text = "×",
          style = typography.titleMd,
          color = colors.inkMuted,
          modifier = Modifier
            .clickable(role = Role.Button, onClick = onDismiss)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        )
      }
    }
  }
}
