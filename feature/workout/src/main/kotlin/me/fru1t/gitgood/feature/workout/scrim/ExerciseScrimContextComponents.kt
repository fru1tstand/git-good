package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrimLowerContextSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_lower_context"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (content.availablePinnedTuples.size > 1) {
      Column(
        modifier = Modifier.fillMaxWidth().testTag("scrim_tuple_selector"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text("Pinned Tuple Filter")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          content.availablePinnedTuples.forEach { option ->
            val selected = option.key == content.selectedPinnedTupleKey
            if (selected) {
              Button(
                onClick = { onEvent(ExerciseScrimUiEvent.PinnedTupleSelected(option.key)) },
                modifier = Modifier.testTag("scrim_tuple_${option.key.ifEmpty { "default" }}"),
              ) { Text(option.label) }
            } else {
              OutlinedButton(
                onClick = { onEvent(ExerciseScrimUiEvent.PinnedTupleSelected(option.key)) },
                modifier = Modifier.testTag("scrim_tuple_${option.key.ifEmpty { "default" }}"),
              ) { Text(option.label) }
            }
          }
        }
      }
    }

    ScrimProjectionSection(content = content, onEvent = onEvent)
    ScrimHistorySection(days = content.multiDayHistory, onEvent = onEvent)
    ScrimPrTableSection(rows = content.prTable)
    ScrimTrendsSection(est1Rm = content.est1RmTrend, volume = content.volumeTrend)
    ScrimCalibrationCardSection(card = content.calibrationCard)
    ScrimVersionHistorySection(
      versions = content.versionHistory,
      expanded = content.versionHistoryExpanded,
      onToggle = { onEvent(ExerciseScrimUiEvent.ToggleVersionHistory) },
    )
  }
}

@Composable
private fun ScrimProjectionSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_projection_section")) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Projection Curve (R ∈ [1, 30])")
        if (content.projectionCurve.isNotEmpty()) {
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.ToggleProjectionExpanded) },
            modifier = Modifier.testTag("scrim_projection_toggle"),
          ) { Text(if (content.showAllProjectionPoints) "Show Key" else "Show All 30") }
        }
      }
      if (content.projectionCurve.isEmpty()) {
        Text("No projection baseline yet.", modifier = Modifier.testTag("scrim_projection_empty"))
      } else {
        val displayPoints = if (content.showAllProjectionPoints) {
          content.projectionCurve
        } else {
          val keyReps = setOf(1, 3, 5, 8, 10, 12, 15, 20, 30)
          content.projectionCurve.filter { it.reactive in keyReps }
        }
        displayPoints.forEach { pt ->
          Text("${pt.reactive}R → ${pt.projectedAnchorLabel}")
        }
      }
      if (content.todayScatterPoints.isNotEmpty()) {
        HorizontalDivider()
        Text("Today's Scatter Points:")
        content.todayScatterPoints.forEach { pt ->
          val status = if (pt.isCompleted) "Done" else "Planned"
          Text("Set #${pt.setNumber}: ${pt.anchorLabel} @ ${pt.reactive} ($status)")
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
  OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_history_section")) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Multi-Day History (Tap to Copy)")
      if (days.isEmpty()) {
        Text("No prior history for this tuple.", modifier = Modifier.testTag("scrim_history_empty"))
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
              Text(day.dateLabel)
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
                  .padding(vertical = 2.dp)
                  .testTag("scrim_history_set_${day.commitId}_${set.indexInDay}"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${set.summaryLabel} (${set.effectiveLoadLabel}) ${set.tagsLabel}".trim())
                  set.note?.let { Text("Note: $it") }
                }
                RowOverflowFallbackMenu(
                  actions = listOf(OverflowMenuAction("copy_set", "Copy Set to Today")),
                  onActionClick = { onEvent(ExerciseScrimUiEvent.CopyHistorySet(day.commitId, set.indexInDay)) },
                  tagPrefix = "scrim_history_set_${day.commitId}_${set.indexInDay}",
                )
              }
            }
            HorizontalDivider()
          }
        }
      }
    }
  }
}

@Composable
private fun ScrimPrTableSection(rows: List<ScrimPrRowUi>) {
  OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_pr_section")) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Rep-Max PR Table (1RM–15RM & Exact R > 30)")
      if (rows.isEmpty()) {
        Text("No PRs recorded yet.", modifier = Modifier.testTag("scrim_pr_empty"))
      } else {
        rows.forEach { row ->
          Text("${row.label}: ${row.bestAnchorLabel} (L_eff ${row.effectiveLoadLabel}) · ${row.achievedDateLabel}")
        }
      }
    }
  }
}

@Composable
private fun ScrimTrendsSection(
  est1Rm: List<ScrimTrendRowUi>,
  volume: List<ScrimTrendRowUi>,
) {
  OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_trends_section")) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Est. 1RM & Volume Trends")
      if (est1Rm.isEmpty() && volume.isEmpty()) {
        Text("No trend data yet.", modifier = Modifier.testTag("scrim_trends_empty"))
      } else {
        if (est1Rm.isNotEmpty()) {
          Text("Est. 1RM:")
          est1Rm.forEach { pt -> Text("• ${pt.dateLabel}: ${pt.valueLabel}") }
        }
        if (volume.isNotEmpty()) {
          Text("Volume:")
          volume.forEach { pt -> Text("• ${pt.dateLabel}: ${pt.valueLabel}") }
        }
      }
    }
  }
}

@Composable
private fun ScrimCalibrationCardSection(card: ScrimCalibrationUi) {
  OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_calibration_card")) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Calibration Card")
      Text("Tier: ${card.tierLabel} · Sessions: ${card.sessionCount} · Clamp: ${card.clampBandLabel}")
      Text("Primary s_em: ${card.primarySemLabel} · Decay k_e: ${card.decayKeLabel}")
      Text("Muscle Scales: ${card.muscleScalesSummary}")
      Text("MSI: ${card.msiSummary}")
    }
  }
}

@Composable
private fun ScrimVersionHistorySection(
  versions: List<ScrimVersionUi>,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("scrim_version_history_section")) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Version History (${versions.size})")
        TextButton(
          onClick = onToggle,
          modifier = Modifier.testTag("scrim_version_history_toggle"),
        ) { Text(if (expanded) "Collapse" else "Expand") }
      }
      if (expanded) {
        versions.forEach { ver ->
          Text("v${ver.versionNum} · Cost ${ver.systemicCostFactor} · ${ver.muscleSummary}")
        }
      }
    }
  }
}
