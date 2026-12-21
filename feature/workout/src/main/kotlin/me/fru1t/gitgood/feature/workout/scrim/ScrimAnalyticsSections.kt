package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ScrimPrTableSection(rows: List<ScrimPrRowUi>) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("scrim_pr_section"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Rep-Max PR Table", style = typography.titleMd, color = colors.legendaryHi)
      if (rows.isEmpty()) {
        Text(
          "No PRs recorded yet.",
          style = typography.labelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("scrim_pr_empty"),
        )
      } else {
        rows.forEach { row ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(row.label, style = typography.monoLabelSm, color = colors.legendaryHi)
            Text(
              "${row.bestAnchorLabel} · ${row.achievedDateLabel}",
              style = typography.monoLabelSm,
              color = colors.inkPrimary,
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun ScrimTrendsSection(
  est1Rm: List<ScrimTrendRowUi>,
  volume: List<ScrimTrendRowUi>,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("scrim_trends_section"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Est. 1RM & Volume Trends", style = typography.titleMd, color = colors.inkPrimary)
      if (est1Rm.isEmpty() && volume.isEmpty()) {
        Text(
          "No trend data yet.",
          style = typography.labelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("scrim_trends_empty"),
        )
      } else {
        if (est1Rm.isNotEmpty()) {
          Text("EST. 1RM", style = typography.monoMicro, color = colors.xpHi)
          est1Rm.forEach { pt ->
            Text("• ${pt.dateLabel}: ${pt.valueLabel}", style = typography.monoLabelSm, color = colors.inkSecondary)
          }
        }
        if (volume.isNotEmpty()) {
          Text("VOLUME", style = typography.monoMicro, color = colors.commitHi)
          volume.forEach { pt ->
            Text("• ${pt.dateLabel}: ${pt.valueLabel}", style = typography.monoLabelSm, color = colors.inkSecondary)
          }
        }
      }
    }
  }
}

@Composable
internal fun ScrimCalibrationCardSection(card: ScrimCalibrationUi) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("scrim_calibration_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Calibration Telemetry", style = typography.titleMd, color = colors.inkPrimary)
      Text(
        "Tier: ${card.tierLabel} · Sessions: ${card.sessionCount} · Clamp: ${card.clampBandLabel}",
        style = typography.monoLabelSm,
        color = colors.xpHi,
      )
      Text(
        "Primary s_em: ${card.primarySemLabel} · Decay k_e: ${card.decayKeLabel}",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
      )
      Text("Muscle Scales: ${card.muscleScalesSummary}", style = typography.monoMicro, color = colors.inkMuted)
      Text("MSI: ${card.msiSummary}", style = typography.monoMicro, color = colors.inkMuted)
    }
  }
}

@Composable
internal fun ScrimVersionHistorySection(
  versions: List<ScrimVersionUi>,
  expanded: Boolean,
  onToggle: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("scrim_version_history_section"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Version History (${versions.size})", style = typography.titleMd, color = colors.inkPrimary)
        TextButton(
          onClick = onToggle,
          modifier = Modifier.testTag("scrim_version_history_toggle"),
        ) {
          Text(
            if (expanded) "Collapse" else "Expand",
            style = typography.monoLabelSm,
            color = colors.xpHi,
          )
        }
      }
      if (expanded) {
        versions.forEach { ver ->
          Text(
            "v${ver.versionNum} · Cost ${ver.systemicCostFactor} · ${ver.muscleSummary}",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
      }
    }
  }
}
