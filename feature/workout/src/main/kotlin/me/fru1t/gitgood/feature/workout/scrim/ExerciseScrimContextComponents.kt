package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private enum class ScrimContextTab(val label: String, val tagSuffix: String) {
  CURVE("Curve", "curve"),
  HISTORY("History", "history"),
  PR_TABLE("PR Table", "prs"),
  VERSIONS("Versions", "versions"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrimLowerContextSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var activeTab by remember { mutableStateOf(ScrimContextTab.CURVE) }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_lower_context"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (content.availablePinnedTuples.size > 1) {
      Column(
        modifier = Modifier.fillMaxWidth().testTag("scrim_tuple_selector"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "PINNED TUPLE FILTER",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          content.availablePinnedTuples.forEach { option ->
            val selected = option.key == content.selectedPinnedTupleKey
            Surface(
              onClick = { onEvent(ExerciseScrimUiEvent.PinnedTupleSelected(option.key)) },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = if (selected) colors.xpSoftFill else colors.interactive,
              border = BorderStroke(1.dp, if (selected) colors.xp else colors.border),
              modifier = Modifier
                .heightIn(min = 34.dp)
                .testTag("scrim_tuple_${option.key.ifEmpty { "default" }}"),
            ) {
              Text(
                text = option.label,
                style = typography.monoBodyMd,
                color = if (selected) colors.xpHi else colors.inkSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().testTag("scrim_context_tabs"),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ScrimContextTab.entries.forEach { tab ->
        val selected = activeTab == tab
        Surface(
          onClick = { activeTab = tab },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (selected) colors.xpSoftFill else colors.card,
          border = BorderStroke(1.dp, if (selected) colors.xpSoftBorder else colors.border),
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 36.dp)
            .testTag("scrim_tab_${tab.tagSuffix}"),
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 8.dp),
          ) {
            Text(
              text = tab.label,
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
              color = if (selected) colors.xpHi else colors.inkSecondary,
            )
          }
        }
      }
    }

    when (activeTab) {
      ScrimContextTab.CURVE -> {
        ScrimProjectionSection(content = content, onEvent = onEvent)
        ScrimCalibrationCardSection(card = content.calibrationCard)
      }
      ScrimContextTab.HISTORY -> ScrimHistorySection(days = content.multiDayHistory, onEvent = onEvent)
      ScrimContextTab.PR_TABLE -> {
        ScrimPrTableSection(rows = content.prTable)
        ScrimTrendsSection(est1Rm = content.est1RmTrend, volume = content.volumeTrend)
      }
      ScrimContextTab.VERSIONS -> ScrimVersionHistorySection(
        versions = content.versionHistory,
        expanded = content.versionHistoryExpanded,
        onToggle = { onEvent(ExerciseScrimUiEvent.ToggleVersionHistory) },
      )
    }
  }
}

// TODO(datalab-station-curves): Surface per-station HoloDeckTabBar tabs (one tab per used StationPreset) + Total Effective Load toggle alongside this PredictionCurveChart.
@Composable
private fun ScrimProjectionSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("scrim_projection_section"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Projection Curve (1–30r)", style = typography.titleMd, color = colors.inkPrimary)
        if (content.projectionCurve.isNotEmpty()) {
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.ToggleProjectionExpanded) },
            modifier = Modifier.testTag("scrim_projection_toggle"),
          ) {
            Text(
              text = if (content.showAllProjectionPoints) "Key Pts" else "All 30",
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.xpHi,
            )
          }
        }
      }
      if (content.projectionCurve.isEmpty()) {
        Text(
          text = "No projection baseline yet.",
          style = typography.bodyMd,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("scrim_projection_empty"),
        )
      } else {
        val profile = content.exerciseItem?.measurementProfile
        val xUnitLabel = profile?.let {
          UnitFormatters.reactiveUnitLabel(it.reactiveDimension, content.unitSystem)
        } ?: "reps"
        val yUnitLabel = profile?.let {
          UnitFormatters.anchorUnitLabel(
            dimension = it.anchorDimension,
            inputUnit = content.stationSnapshot.inputUnit,
            unitSystem = content.unitSystem,
            preferredSpeedUnit = content.exerciseItem?.preferredSpeedUnit,
          )
        } ?: UnitFormatters.weightUnitLabel(content.unitSystem)
        ScrimProjectionCurveCanvas(
          curvePoints = content.projectionCurve,
          scatterPoints = content.todayScatterPoints,
          xUnitLabel = xUnitLabel,
          yUnitLabel = yUnitLabel,
        )
        HorizontalDivider(color = colors.border)
        val displayPoints = if (content.showAllProjectionPoints) {
          content.projectionCurve
        } else {
          val keyReps = setOf(1, 3, 5, 8, 10, 12, 15, 20, 30)
          content.projectionCurve.filter { it.reactive in keyReps }
        }
        displayPoints.forEach { pt ->
          Text(
            text = "${pt.reactive}R → ${pt.projectedAnchorLabel}",
            style = typography.monoBodyMd,
            color = colors.inkSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun ScrimHistorySection(
  days: List<ScrimHistoryDayUi>,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("scrim_history_section"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("History (Tap to Copy)", style = typography.titleMd, color = colors.inkPrimary)
      if (days.isEmpty()) {
        Text(
          text = "No prior history for this tuple.",
          style = typography.bodyMd,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("scrim_history_empty"),
        )
      } else {
        days.forEach { day ->
          Column(
            modifier = Modifier.fillMaxWidth().testTag("scrim_history_day_${day.commitId}"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = day.dateLabel,
                style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
                color = colors.xpHi,
              )
              RowOverflowFallbackMenu(
                actions = listOf(OverflowMenuAction("copy_day", "Copy All Sets from Day")),
                onActionClick = { onEvent(ExerciseScrimUiEvent.CopyHistoryDay(day.commitId)) },
                tagPrefix = "scrim_history_day_${day.commitId}",
              )
            }
            day.sets.forEach { set ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { onEvent(ExerciseScrimUiEvent.CopyHistorySet(day.commitId, set.indexInDay)) }
                  .padding(vertical = 4.dp)
                  .testTag("scrim_history_set_${day.commitId}_${set.indexInDay}"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${set.summaryLabel} (${set.effectiveLoadLabel}) ${set.tagsLabel}".trim(),
                  style = typography.monoBodyMd,
                  color = colors.inkPrimary,
                  modifier = Modifier.weight(1f),
                )
                RowOverflowFallbackMenu(
                  actions = listOf(OverflowMenuAction("copy_set", "Copy Set to Today")),
                  onActionClick = { onEvent(ExerciseScrimUiEvent.CopyHistorySet(day.commitId, set.indexInDay)) },
                  tagPrefix = "scrim_history_set_${day.commitId}_${set.indexInDay}",
                )
              }
            }
            HorizontalDivider(color = colors.border)
          }
        }
      }
    }
  }
}
